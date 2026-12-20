package com.huangder.lumibooks.shufang.feature.diagnostics

import java.security.MessageDigest
import java.util.Locale

/**
 * 诊断日志脱敏器（兼容上游 `com.huangder.lumibooks.util.diagnostics.DiagnosticRedactor`）。
 *
 * 兼容性说明：
 * - [hashIdentifier] 与上游完全一致：`sha256("$salt:$value").take(16)`；
 * - [sanitizeText] 沿用上游的 Bearer / token= / URL / 邮箱 / IP 规则；
 * - 额外新增网络日志专用规则：[sanitizeUrl] 只抹掉 query 里敏感参数的值（保留域名与路径供 UI 展示），
 *   [redactHeaders] 处理 `Authorization` / `Cookie` / `Set-Cookie` / `X-API-Key` 等敏感头；
 *   [sanitizeBody] 清理 JSON 响应体里的 token/password 等字段；
 *   [sanitizeStackTrace] 保留**完整**堆栈帧（不截断、不抹掉源码路径），只清洗凭据/邮箱/IP。
 *
 * 盐值优先与上游共用 `filesDir/diagnostics/redaction.salt`（见 `LogCenter.kt`），
 * 因此同一个标识（如 bookId）在旧诊断面板与新日志中心里哈希一致。
 */
class LogRedactor(private val salt: String = DEFAULT_SALT) {

    companion object {
        const val DEFAULT_SALT: String = "shufang-diagnostic"
        const val MAX_HEADER_VALUE_LENGTH: Int = 512

        private val BEARER_REGEX = Regex("(?i)bearer\\s+[A-Za-z0-9._~+/=-]+")
        private val INLINE_SECRET_REGEX = Regex(
            "(?i)(token|password|passwd|secret|api[-_]?key|cookie)\\s*[:=]\\s*[^,;\\s]+"
        )
        private val URL_IN_TEXT_REGEX = Regex("https?://([^/\\s]+)([^\\s]*)")
        private val PATH_IN_TEXT_REGEX = Regex("(?i)(?<![:\\w/])([A-Z]:\\\\|/)(?:[^\\s\\\"'/]+[\\\\/])+[^\\s\\\"']+")
        private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
        private val IPV4_REGEX = Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b")
        private val JSON_SECRET_REGEX = Regex(
            "(?i)(\"(?:access_token|refresh_token|id_token|token|password|passwd|secret|api[-_]?key|apikey|cookie|authorization|session|sessionid)\"\\s*:\\s*)\"[^\"]*\""
        )
        private val QUERY_SENSITIVE_KEY_REGEX = Regex(
            "(?i)(token|auth|api[-_]?key|apikey|secret|passw|passwd|signature|session|credential|jwt|ticket)"
        )
        private val EXACT_SENSITIVE_QUERY_KEYS = setOf(
            "sig", "sid", "code", "key", "k", "pwd", "pin", "nonce", "access_key"
        )
        private val LONG_QUERY_VALUE_THRESHOLD = 128
        private val SENSITIVE_HEADER_NAMES = setOf(
            "authorization",
            "proxy-authorization",
            "cookie",
            "set-cookie",
            "x-api-key",
            "api-key",
            "apikey",
            "x-auth-token",
            "x-session-token",
            "x-access-token",
            "x-csrf-token",
            "x-xsrf-token",
            "x-goog-api-key",
            "www-authenticate",
            "proxy-authenticate"
        )
    }

    /** 与上游 `DiagnosticRedactor.hashIdentifier` 同算法。 */
    fun hashIdentifier(value: String): String = sha256("$salt:$value").take(16)

    /** 通用短文本清洗（与上游 `sanitize` 规则一致，上限默认 256 字符）。 */
    fun sanitizeText(value: String, maxLength: Int = 256): String {
        val cleaned = value
            .replace(BEARER_REGEX, "Bearer [REDACTED]")
            .replace(INLINE_SECRET_REGEX, "$1=[REDACTED]")
            .replace(URL_IN_TEXT_REGEX, "https://$1/[REDACTED]")
            .replace(PATH_IN_TEXT_REGEX, "[PATH]")
            .replace(EMAIL_REGEX, "[EMAIL]")
            .replace(IPV4_REGEX, "[IP]")
        return if (cleaned.length > maxLength) cleaned.take(maxLength) else cleaned
    }

    /**
     * URL 脱敏：保留 `scheme://host[:port]/path` 供列表展示，只把 query 中敏感参数的
     * 值（token / key / signature / session / 超长不透明串等）替换为 `[REDACTED]`。
     * 同时去掉 `user:pass@` 形式的用户信息与 `#fragment`。
     */
    fun sanitizeUrl(rawUrl: String): String {
        val hashIndex = rawUrl.indexOf('#')
        val withoutFragment = if (hashIndex >= 0) rawUrl.substring(0, hashIndex) else rawUrl
        if (!withoutFragment.startsWith("http://") && !withoutFragment.startsWith("https://")) {
            return sanitizeText(withoutFragment, 1024)
        }
        val schemeEnd = withoutFragment.indexOf("://")
        val scheme = withoutFragment.substring(0, schemeEnd)
        val rest = withoutFragment.substring(schemeEnd + 3)
        val queryIndex = rest.indexOf('?')
        val authorityAndPath = if (queryIndex >= 0) rest.substring(0, queryIndex) else rest
        val rawQuery = if (queryIndex >= 0) rest.substring(queryIndex + 1) else null

        val cleanedAuthorityAndPath = stripUserInfo(authorityAndPath)
        if (rawQuery == null) return "$scheme://$cleanedAuthorityAndPath"

        val cleanedQuery = rawQuery.split('&').joinToString("&") { pair ->
            if (pair.isEmpty()) pair else sanitizeQueryPair(pair)
        }
        return "$scheme://$cleanedAuthorityAndPath?$cleanedQuery"
    }

    private fun stripUserInfo(authorityAndPath: String): String {
        val slashIndex = authorityAndPath.indexOf('/')
        val authority = if (slashIndex >= 0) authorityAndPath.substring(0, slashIndex) else authorityAndPath
        val path = if (slashIndex >= 0) authorityAndPath.substring(slashIndex) else ""
        val atIndex = authority.lastIndexOf('@')
        val cleanedAuthority = if (atIndex >= 0) authority.substring(atIndex + 1) else authority
        return cleanedAuthority + path
    }

    private fun sanitizeQueryPair(pair: String): String {
        val equalsIndex = pair.indexOf('=')
        if (equalsIndex <= 0) return pair
        val rawKey = pair.substring(0, equalsIndex)
        val rawValue = pair.substring(equalsIndex + 1)
        if (rawValue.isEmpty()) return pair
        val lowerKey = rawKey.lowercase(Locale.ROOT)
        val sensitive = EXACT_SENSITIVE_QUERY_KEYS.contains(lowerKey) ||
            QUERY_SENSITIVE_KEY_REGEX.containsMatchIn(lowerKey) ||
            rawValue.length > LONG_QUERY_VALUE_THRESHOLD
        return if (sensitive) "$rawKey=[REDACTED]" else pair
    }

    /** 敏感请求/响应头脱敏：Authorization 保留方案名，Cookie/Set-Cookie/X-API-Key 一律 `[REDACTED]`。 */
    fun redactHeaders(headers: Map<String, String>): Map<String, String> {
        if (headers.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>(headers.size)
        for ((name, value) in headers) {
            result[name] = redactHeaderValue(name, value)
        }
        return result
    }

    fun redactHeaderValue(name: String, value: String): String {
        val lower = name.lowercase(Locale.ROOT)
        if (isSensitiveHeader(lower)) {
            if (lower == "authorization" || lower == "proxy-authorization") {
                val scheme = value.trim().substringBefore(' ', "")
                return if (scheme.equals("bearer", true) || scheme.equals("basic", true) || scheme.equals("digest", true)) {
                    "$scheme [REDACTED]"
                } else {
                    "[REDACTED]"
                }
            }
            if (lower == "cookie" || lower == "set-cookie") {
                return "[REDACTED]"
            }
            return "[REDACTED]"
        }
        // Referer / Location 可能携带带 token 的 URL：按 URL 规则清洗，保留可读的域名路径。
        if (lower == "referer" || lower == "location" || lower == "origin") {
            return sanitizeUrl(value.trim())
        }
        return sanitizeText(value, MAX_HEADER_VALUE_LENGTH)
    }

    private fun isSensitiveHeader(lowerName: String): Boolean {
        if (SENSITIVE_HEADER_NAMES.contains(lowerName)) return true
        return lowerName.contains("token") ||
            lowerName.contains("secret") ||
            lowerName.contains("password") ||
            lowerName.contains("passwd") ||
            lowerName.contains("cookie") ||
            lowerName.contains("api-key") ||
            lowerName.contains("apikey") ||
            lowerName.contains("auth")
    }

    /** 请求/响应体摘要脱敏：JSON 敏感字段置空、Bearer/邮箱/IP 清洗。 */
    fun sanitizeBody(body: String, maxLength: Int = Int.MAX_VALUE): String {
        val cleaned = body
            .replace(JSON_SECRET_REGEX, "$1\"[REDACTED]\"")
            .replace(BEARER_REGEX, "Bearer [REDACTED]")
            .replace(EMAIL_REGEX, "[EMAIL]")
            .replace(IPV4_REGEX, "[IP]")
        return if (cleaned.length > maxLength) cleaned.take(maxLength) else cleaned
    }

    /**
     * 堆栈清洗：保留完整堆栈（不截断、不删除帧与路径），只去掉可能与凭据、邮箱、IP 有关的内容。
     */
    fun sanitizeStackTrace(stackTrace: String): String = stackTrace
        .replace(BEARER_REGEX, "Bearer [REDACTED]")
        .replace(INLINE_SECRET_REGEX, "$1=[REDACTED]")
        .replace(EMAIL_REGEX, "[EMAIL]")
        .replace(IPV4_REGEX, "[IP]")

    /** 导出前二次兜底：请求日志条目整体再过一遍脱敏规则。 */
    fun redactRequestEntry(entry: RequestLogEntry): RequestLogEntry = entry.copy(
        url = sanitizeUrl(entry.url),
        host = sanitizeText(entry.host, 255),
        path = entry.path,
        requestHeaders = redactHeaders(entry.requestHeaders),
        responseHeaders = redactHeaders(entry.responseHeaders),
        requestBodySummary = entry.requestBodySummary?.let { sanitizeBody(it) },
        responseBodySummary = entry.responseBodySummary?.let { sanitizeBody(it) },
        error = entry.error?.let { sanitizeText(it, 512) }
    )

    /** 导出前二次兜底：报错日志条目整体再过一遍脱敏规则。 */
    fun redactErrorEntry(entry: ErrorLogEntry): ErrorLogEntry = entry.copy(
        tag = sanitizeText(entry.tag, 64),
        message = sanitizeText(entry.message, 1024),
        stackTrace = sanitizeStackTrace(entry.stackTrace),
        breadcrumbs = entry.breadcrumbs.map { it.copy(action = sanitizeText(it.action, 160)) },
        extra = entry.extra.mapValues { (_, value) -> sanitizeText(value, 256) }
    )

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}
