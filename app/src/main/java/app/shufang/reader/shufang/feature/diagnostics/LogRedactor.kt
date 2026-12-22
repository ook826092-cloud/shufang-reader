package app.shufang.reader.shufang.feature.diagnostics

import java.security.MessageDigest
import java.util.Locale

/**
 * 诊断日志脱敏器（兼容上游 `app.shufang.reader.util.diagnostics.DiagnosticRedactor`）。
 *
 * 兼容性说明：
 * - [hashIdentifier] 与上游完全一致：`sha256("$salt:$value").take(16)`；
 * - [sanitizeText] 沿用上游的 Bearer / token= / URL / 邮箱 / IP 规则，并补齐 IPv6、独立 JWT、
 *   常见裸密钥前缀（GitHub / OpenAI / Anthropic / Google / Slack / AWS 等）；
 * - 额外新增网络日志专用规则：[sanitizeUrl] 只抹掉 query 里敏感参数的值（保留域名与路径供 UI 展示），
 *   [redactHeaders] 处理 `Authorization` / `Cookie` / `Set-Cookie` / `X-API-Key` 等敏感头；
 *   [sanitizeBody] 清理 JSON 响应体里的 token/password 等字段；
 *   [sanitizeStackTrace] 保留**完整**堆栈帧（不截断、不抹掉源码路径），只清洗凭据/邮箱/IP。
 *
 * 盐值优先与上游共用 `filesDir/diagnostics/redaction.salt`（见 `LogCenter.kt`），
 * 因此同一个标识（如 bookId）在旧诊断面板与新日志中心里哈希一致。
 *
 * @param redact `true`（默认）执行脱敏；`false` 时所有清洗方法原样返回，供用户明确选择
 *   「显示敏感原文（仅本地）」或关闭「分享/导出时自动脱敏」时使用。
 */
class LogRedactor(
    private val salt: String = DEFAULT_SALT,
    private val redact: Boolean = true
) {

    companion object {
        const val DEFAULT_SALT: String = "shufang-diagnostic"
        const val MAX_HEADER_VALUE_LENGTH: Int = 512
        const val DEFAULT_DISK_MAX_LENGTH: Int = 2048

        private val BEARER_REGEX = Regex("(?i)bearer\\s+[A-Za-z0-9._~+/=-]+")
        private val INLINE_SECRET_REGEX = Regex(
            "(?i)(token|password|passwd|secret|api[-_]?key|cookie)\\s*[:=]\\s*[^,;\\s]+"
        )
        private val URL_IN_TEXT_REGEX = Regex("https?://([^/\\s]+)([^\\s]*)")
        private val PATH_IN_TEXT_REGEX = Regex("(?i)(?<![:\\w/])([A-Z]:\\\\|/)(?:[^\\s\\\"'/]+[\\\\/])+[^\\s\\\"']+")
        private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
        private val IPV4_REGEX = Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b")

        /**
         * IPv6 候选串：至少两个冒号段，最后一段可以是 IPv4（如 `::ffff:192.168.1.1`）。
         * 命中后仍交给 [isValidIpv6] 校验，只有合法的 8 段完整形式或带 `::` 的压缩形式才会被替换，
         * 因此 `12:34:56`、版本号 `1:2:3:4` 之类不会误伤。
         */
        private val IPV6_CANDIDATE_REGEX = Regex(
            "(?<![0-9A-Za-z:.])(?:[0-9A-Fa-f]{0,4}:){2,7}" +
                "(?:[0-9A-Fa-f]{0,4}|(?:\\d{1,3}\\.){3}\\d{1,3})(?![0-9A-Za-z:.])"
        )
        private val IPV4_LITERAL_REGEX = Regex("(?:\\d{1,3}\\.){3}\\d{1,3}")

        private val JWT_REGEX = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*")
        private val GITHUB_TOKEN_REGEX = Regex("\\bgh[pousr]_[A-Za-z0-9_]{20,}\\b")
        private val GITHUB_FINE_GRAINED_PAT_REGEX = Regex("\\bgithub_pat_[A-Za-z0-9_]{20,}\\b")
        private val OPENAI_ANTHROPIC_KEY_REGEX = Regex("\\bsk-[A-Za-z0-9_-]{16,}\\b")
        private val GOOGLE_API_KEY_REGEX = Regex("\\bAIza[0-9A-Za-z_-]{20,}\\b")
        private val SLACK_TOKEN_REGEX = Regex("\\bxox[baprs]-[A-Za-z0-9-]{10,}\\b")
        private val AWS_ACCESS_KEY_REGEX = Regex("\\bAKIA[0-9A-Z]{16}\\b")
        private val BARE_SECRET_REGEXES = listOf(
            JWT_REGEX,
            GITHUB_FINE_GRAINED_PAT_REGEX,
            GITHUB_TOKEN_REGEX,
            OPENAI_ANTHROPIC_KEY_REGEX,
            GOOGLE_API_KEY_REGEX,
            SLACK_TOKEN_REGEX,
            AWS_ACCESS_KEY_REGEX
        )

        private val JSON_SECRET_REGEX = Regex(
            "(?i)(\"(?:access_token|refresh_token|id_token|token|password|passwd|secret|api[-_]?key|apikey|cookie|authorization|session|sessionid)\"\\s*:\\s*)\"[^\"]*\""
        )
        private val URL_LIKE_IN_TEXT_REGEX = Regex("https?://[^\\s\"'<>\\\\]+")
        private val DISK_JSON_SECRET_REGEX = Regex(
            "(?i)(\"[A-Za-z0-9_-]*(?:token|password|passwd|secret|api[-_]?key|apikey|cookie|" +
                "authorization|credential|session|signature)[A-Za-z0-9_-]*\"\\s*:\\s*)\"[^\"]*\""
        )
        private val DISK_HEADER_SECRET_REGEX = Regex(
            "(?i)\\b(authorization|proxy-authorization|x-api-key|api-key|apikey|x-auth-token|" +
                "x-session-token|x-access-token|x-csrf-token|x-xsrf-token|x-goog-api-key|cookie|set-cookie|" +
                "www-authenticate|proxy-authenticate)\\s*:\\s*[^\\r\\n]+"
        )
        private val DISK_KEY_VALUE_SECRET_REGEX = Regex(
            "(?i)\\b(access_token|refresh_token|id_token|token|password|passwd|secret|api[-_]?key|apikey|" +
                "cookie|session|sessionid)\\b\\s*([:=])\\s*(?:\"(?:[^\"\\\\]|\\\\.)*\"|[^,;\\s\"&}]+)"
        )
        private val BASIC_AUTH_REGEX = Regex(
            "(?i)\\b(basic|digest)\\s+(?=[A-Za-z0-9+/=._~-]{8,})" +
                "(?=[A-Za-z0-9+/=._~-]*[=+/0-9])[A-Za-z0-9+/=._~-]{8,}"
        )
        private val QUERY_SENSITIVE_KEY_REGEX = Regex(
            "(?i)(token|auth|api[-_]?key|apikey|secret|passw|passwd|signature|session|credential|jwt|ticket)"
        )
        private val EXACT_SENSITIVE_QUERY_KEYS = setOf(
            "sig", "sid", "code", "key", "k", "pwd", "pin", "nonce", "access_key"
        )
        private const val LONG_QUERY_VALUE_THRESHOLD = 128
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

        private fun hasBareSecret(value: String): Boolean =
            BARE_SECRET_REGEXES.any { it.containsMatchIn(value) }

        private fun redactBareSecrets(value: String): String {
            var result = value
            for (regex in BARE_SECRET_REGEXES) {
                result = result.replace(regex, "[REDACTED]")
            }
            return result
        }

        private fun isHexGroup(group: String): Boolean =
            group.length in 1..4 && group.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

        private fun isValidIpv4Literal(value: String): Boolean {
            if (!IPV4_LITERAL_REGEX.matches(value)) return false
            return value.split('.').all { octet ->
                val number = octet.toIntOrNull() ?: return false
                number in 0..255
            }
        }

        /** 校验候选串是否为合法 IPv6（完整 8 组或含 `::` 压缩形式），避免误伤时间与版本号。 */
        private fun isValidIpv6(candidate: String): Boolean {
            if (candidate.none { it.isLetterOrDigit() }) return false
            if (candidate.contains(":::")) return false
            var normalized = candidate
            if (candidate.contains('.')) {
                val lastColon = candidate.lastIndexOf(':')
                if (lastColon < 0) return false
                val ipv4Tail = candidate.substring(lastColon + 1)
                if (!isValidIpv4Literal(ipv4Tail)) return false
                normalized = candidate.substring(0, lastColon) + ":0000:0000"
            }
            val colonCount = normalized.count { it == ':' }
            if (colonCount < 2) return false
            if (!normalized.contains("::")) {
                val groups = normalized.split(':')
                return groups.size == 8 && groups.all(::isHexGroup)
            }
            val parts = normalized.split("::")
            if (parts.size != 2) return false
            val left = if (parts[0].isEmpty()) emptyList() else parts[0].split(':')
            val right = if (parts[1].isEmpty()) emptyList() else parts[1].split(':')
            if (!left.all(::isHexGroup) || !right.all(::isHexGroup)) return false
            val totalGroups = left.size + right.size
            return totalGroups in 1..7
        }
    }

    /** 与上游 `DiagnosticRedactor.hashIdentifier` 同算法。 */
    fun hashIdentifier(value: String): String = sha256("$salt:$value").take(16)

    /** 通用短文本清洗（与上游 `sanitize` 规则一致，上限默认 256 字符）。 */
    fun sanitizeText(value: String, maxLength: Int = 256): String {
        if (!redact) return value
        val cleaned = value
            .replace(BEARER_REGEX, "Bearer [REDACTED]")
            .replace(INLINE_SECRET_REGEX, "$1=[REDACTED]")
            .replace(URL_IN_TEXT_REGEX, "https://$1/[REDACTED]")
            .replace(PATH_IN_TEXT_REGEX, "[PATH]")
            .replace(EMAIL_REGEX, "[EMAIL]")
            .let(::redactBareSecrets)
            .replace(IPV6_CANDIDATE_REGEX) { match ->
                if (isValidIpv6(match.value)) "[IP]" else match.value
            }
            .replace(IPV4_REGEX, "[IP]")
        return if (cleaned.length > maxLength) cleaned.take(maxLength) else cleaned
    }

    /**
     * URL 脱敏：保留 `scheme://host[:port]/path` 供列表展示，只把 query 中敏感参数的
     * 值（token / key / signature / session / 超长不透明串 / 独立密钥等）替换为 `[REDACTED]`。
     * 同时去掉 `user:pass@` 形式的用户信息与 `#fragment`。
     */
    fun sanitizeUrl(rawUrl: String): String {
        if (!redact) return rawUrl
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
            rawValue.length > LONG_QUERY_VALUE_THRESHOLD ||
            hasBareSecret(rawValue)
        return if (sensitive) "$rawKey=[REDACTED]" else pair
    }

    /** 敏感请求/响应头脱敏：Authorization 保留方案名，Cookie/Set-Cookie/X-API-Key 一律 `[REDACTED]`。 */
    fun redactHeaders(headers: Map<String, String>): Map<String, String> {
        if (headers.isEmpty()) return emptyMap()
        if (!redact) return headers
        val result = LinkedHashMap<String, String>(headers.size)
        for ((name, value) in headers) {
            result[name] = redactHeaderValue(name, value)
        }
        return result
    }

    fun redactHeaderValue(name: String, value: String): String {
        if (!redact) return value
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

    /** 请求/响应体摘要脱敏：JSON 敏感字段置空、Bearer/邮箱/IP/JWT/裸密钥清洗。 */
    fun sanitizeBody(body: String, maxLength: Int = Int.MAX_VALUE): String {
        if (!redact) return body
        val cleaned = body
            .replace(JSON_SECRET_REGEX, "$1\"[REDACTED]\"")
            .replace(BEARER_REGEX, "Bearer [REDACTED]")
            .replace(EMAIL_REGEX, "[EMAIL]")
            .let(::redactBareSecrets)
            .replace(IPV6_CANDIDATE_REGEX) { match ->
                if (isValidIpv6(match.value)) "[IP]" else match.value
            }
            .replace(IPV4_REGEX, "[IP]")
        return if (cleaned.length > maxLength) cleaned.take(maxLength) else cleaned
    }

    /**
     * 堆栈清洗：保留完整堆栈（不截断、不删除帧与路径），只去掉可能与凭据、邮箱、IP 有关的内容。
     */
    fun sanitizeStackTrace(stackTrace: String): String {
        if (!redact) return stackTrace
        return stackTrace
            .replace(BEARER_REGEX, "Bearer [REDACTED]")
            .replace(INLINE_SECRET_REGEX, "$1=[REDACTED]")
            .replace(EMAIL_REGEX, "[EMAIL]")
            .let(::redactBareSecrets)
            .replace(IPV6_CANDIDATE_REGEX) { match ->
                if (isValidIpv6(match.value)) "[IP]" else match.value
            }
            .replace(IPV4_REGEX, "[IP]")
    }

    /**
     * 写磁盘纯文本日志前使用的严格脱敏入口（[DailyLogRotator] 默认调用）。
     *
     * 与 [sanitizeText] 的区别：不整条抹掉 URL，而是保留 `scheme://host/path` 并逐参数清洗 query
     * （敏感参数值 / 超长值 / 裸密钥统一替换为 `[REDACTED]`，同时去掉 `user:pass@` 用户信息），
     * 因此可直接处理 JSON 行而不破坏结构；随后再做 JSON 敏感字段、请求头、`token=...`、
     * Bearer/Digest、邮箱、IP、JWT 与各类裸密钥兜底，最后按 [maxLength] 截断。
     */
    fun sanitizeForDisk(value: String, maxLength: Int = DEFAULT_DISK_MAX_LENGTH): String {
        if (!redact) return truncate(value, maxLength)
        val withUrls = URL_LIKE_IN_TEXT_REGEX.replace(value) { match -> sanitizeUrl(match.value) }
        val withJsonSecrets = DISK_JSON_SECRET_REGEX.replace(withUrls, "$1\"[REDACTED]\"")
        val withHeaders = DISK_HEADER_SECRET_REGEX.replace(withJsonSecrets, "$1: [REDACTED]")
        val withBasic = BASIC_AUTH_REGEX.replace(withHeaders, "$1 [REDACTED]")
        val withKeyValues = DISK_KEY_VALUE_SECRET_REGEX.replace(withBasic, "$1$2[REDACTED]")
        val cleaned = sanitizeBody(withKeyValues, Int.MAX_VALUE)
        return truncate(cleaned, maxLength)
    }

    private fun truncate(value: String, maxLength: Int): String =
        if (value.length > maxLength) value.take(maxLength) else value

    /**
     * 导出/展示前处理请求日志条目：
     * - `redact=true`（默认）：对已存字段再做一次脱敏兜底，并丢弃 `raw`；
     * - `redact=false`：合并私有 `raw` 原始字段（旧日志没有 `raw` 时回退到已存字段）。
     */
    fun redactRequestEntry(entry: RequestLogEntry): RequestLogEntry {
        if (!redact) return entry.withRawView()
        return entry.copy(
            url = sanitizeUrl(entry.url),
            host = sanitizeText(entry.host, 255),
            path = entry.path,
            requestHeaders = redactHeaders(entry.requestHeaders),
            responseHeaders = redactHeaders(entry.responseHeaders),
            requestBodySummary = entry.requestBodySummary?.let { sanitizeBody(it) },
            responseBodySummary = entry.responseBodySummary?.let { sanitizeBody(it) },
            error = entry.error?.let { sanitizeText(it, 512) },
            raw = null
        )
    }

    /**
     * 导出/展示前处理报错日志条目：
     * - `redact=true`（默认）：对已存字段再做一次脱敏兜底，并丢弃 `raw`；
     * - `redact=false`：合并私有 `raw` 原始字段（旧日志没有 `raw` 时回退到已存字段）。
     */
    fun redactErrorEntry(entry: ErrorLogEntry): ErrorLogEntry {
        if (!redact) return entry.withRawView()
        return entry.copy(
            tag = sanitizeText(entry.tag, 64),
            message = sanitizeText(entry.message, 1024),
            stackTrace = sanitizeStackTrace(entry.stackTrace),
            breadcrumbs = entry.breadcrumbs.map { it.copy(action = sanitizeText(it.action, 160), rawAction = null) },
            extra = entry.extra.mapValues { (_, value) -> sanitizeText(value, 256) },
            raw = null
        )
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}
