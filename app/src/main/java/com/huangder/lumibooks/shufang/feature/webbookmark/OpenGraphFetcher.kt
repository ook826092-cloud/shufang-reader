package com.huangder.lumibooks.shufang.feature.webbookmark

// Modified by 随身书房 (2026-12-20): 轨道 B —— OG 网页收藏抓取器（防 SSRF + 128 KB 上限 + 逐跳重定向校验）。
//
// 安全底线（plan.md）：
// 1. 仅允许 http / https，拒绝带凭据链接、超长链接与畸形 URL；
// 2. 解析 DNS 后拒绝内网 / 回环 / 链路本地 / 组播 / 保留地址（IPv4 与 IPv6，含 IPv4-mapped IPv6）；
// 3. 关闭 OkHttp 自动重定向，手动逐跳校验 Location 后再跟随，最多 5 跳；
// 4. 最多读取前 128 KB 响应体（按解压后的流计），connect 5s / read 8s；
// 5. ResponseBody 与输入流全部 use 关闭；任何失败都返回结构化 OpenGraphFetchResult.Failure，不吞异常；
// 6. og:image / favicon 同样过一遍 SSRF 校验，防止恶意页面借卡片图片让客户端访问内网（Coil 二次请求）。

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/** OkHttp 连接阶段触发的 SSRF 拦截（继承 UnknownHostException 以兼容 Dns 接口语义）。 */
class BlockedHostException(message: String) : UnknownHostException(message)

/** 可注入的域名解析器：生产用系统 DNS，单测用确定性假数据。 */
fun interface HostAddressResolver {
    fun resolve(host: String): List<InetAddress>
}

private object SystemHostAddressResolver : HostAddressResolver {
    override fun resolve(host: String): List<InetAddress> = InetAddress.getAllByName(host).toList()
}

/** 地址安全校验结果。 */
sealed interface UrlSafetyResult {
    data class Allowed(val host: String, val addresses: List<InetAddress>) : UrlSafetyResult

    data class Blocked(val reason: OpenGraphFailureReason, val message: String) : UrlSafetyResult
}

/**
 * 严格 SSRF 防护：静态主机名规则 + DNS 解析结果逐地址校验 + OkHttp 连接期 DNS 二次防线。
 *
 * 生产代码只使用无参构造 [SsrfGuard]；带 `allowLoopbackForLocalTests` 的构造器为 `internal`，
 * 仅供同模块单测连接 MockWebServer（localhost）使用，不会暴露到主仓。
 */
class SsrfGuard internal constructor(
    private val resolver: HostAddressResolver,
    private val allowLoopbackForLocalTests: Boolean
) {
    constructor() : this(SystemHostAddressResolver, false)

    fun validate(rawUrl: String): UrlSafetyResult {
        if (rawUrl.isBlank()) {
            return UrlSafetyResult.Blocked(OpenGraphFailureReason.INVALID_URL, "链接为空")
        }
        if (rawUrl.length > WebBookmarkLimits.MAX_URL_LENGTH) {
            return UrlSafetyResult.Blocked(OpenGraphFailureReason.INVALID_URL, "链接超过 ${WebBookmarkLimits.MAX_URL_LENGTH} 字符上限")
        }
        val trimmedUrl = rawUrl.trim()
        val schemeMatch = SCHEME_PREFIX_REGEX.find(trimmedUrl)
            ?: return UrlSafetyResult.Blocked(OpenGraphFailureReason.INVALID_URL, "缺少协议头（需要 http:// 或 https://）")
        val scheme = schemeMatch.groupValues[1].lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") {
            return UrlSafetyResult.Blocked(OpenGraphFailureReason.UNSUPPORTED_SCHEME, "只允许 http/https 链接（实际：$scheme）")
        }
        val url = trimmedUrl.toHttpUrlOrNull()
            ?: return UrlSafetyResult.Blocked(OpenGraphFailureReason.INVALID_URL, "无法解析链接格式")
        return validateHttpUrl(url)
    }

    fun validateHttpUrl(url: HttpUrl): UrlSafetyResult {
        if (url.scheme != "http" && url.scheme != "https") {
            return UrlSafetyResult.Blocked(OpenGraphFailureReason.UNSUPPORTED_SCHEME, "只允许 http/https 链接（实际：${url.scheme}）")
        }
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
            return UrlSafetyResult.Blocked(OpenGraphFailureReason.INVALID_URL, "链接不能包含用户名或密码")
        }
        if (url.toString().length > WebBookmarkLimits.MAX_URL_LENGTH) {
            return UrlSafetyResult.Blocked(OpenGraphFailureReason.INVALID_URL, "链接超过 ${WebBookmarkLimits.MAX_URL_LENGTH} 字符上限")
        }
        val host = normalizeHost(url.host)
        if (host.isEmpty()) {
            return UrlSafetyResult.Blocked(OpenGraphFailureReason.INVALID_URL, "链接缺少主机名")
        }
        if (isBlockedHostname(host) && !isLocalHostnameAllowed(host)) {
            return UrlSafetyResult.Blocked(OpenGraphFailureReason.BLOCKED_HOST, "拒绝访问本机或内网域名：$host")
        }
        val literal = parseIpLiteral(host)
        if (literal != null) {
            if (!isAddressAllowed(literal)) {
                return UrlSafetyResult.Blocked(
                    OpenGraphFailureReason.BLOCKED_HOST,
                    "拒绝访问内网/回环/链路本地地址：${literal.hostAddress}"
                )
            }
            return UrlSafetyResult.Allowed(host, listOf(literal))
        }
        val addresses = try {
            resolver.resolve(host)
        } catch (e: Exception) {
            return UrlSafetyResult.Blocked(
                OpenGraphFailureReason.DNS_FAILURE,
                "无法解析域名 $host（${e.message ?: e.javaClass.simpleName}）"
            )
        }
        if (addresses.isEmpty()) {
            return UrlSafetyResult.Blocked(OpenGraphFailureReason.DNS_FAILURE, "域名 $host 没有可用地址")
        }
        val blockedAddress = addresses.firstOrNull { !isAddressAllowed(it) }
        if (blockedAddress != null) {
            return UrlSafetyResult.Blocked(
                OpenGraphFailureReason.BLOCKED_HOST,
                "域名 $host 解析到内网/回环/链路本地地址 ${blockedAddress.hostAddress}，已拦截"
            )
        }
        return UrlSafetyResult.Allowed(host, addresses)
    }

    /** OkHttp 连接期 DNS 查询：再次校验，防御首次校验后 DNS 记录变化。 */
    internal fun resolveForConnection(hostname: String): List<InetAddress> {
        val host = normalizeHost(hostname)
        if (isBlockedHostname(host) && !isLocalHostnameAllowed(host)) {
            throw BlockedHostException("SSRF guard blocked host: $host")
        }
        parseIpLiteral(host)?.let { address ->
            if (!isAddressAllowed(address)) {
                throw BlockedHostException("SSRF guard blocked address: ${address.hostAddress}")
            }
            return listOf(address)
        }
        val addresses = resolver.resolve(host)
        if (addresses.isEmpty()) {
            throw UnknownHostException("No addresses for $host")
        }
        val blockedAddress = addresses.firstOrNull { !isAddressAllowed(it) }
        if (blockedAddress != null) {
            throw BlockedHostException("SSRF guard blocked address ${blockedAddress.hostAddress} for $host")
        }
        return addresses
    }

    internal fun isStaticallyBlockedHost(host: String): Boolean {
        val normalized = normalizeHost(host)
        if (isBlockedHostname(normalized) && !isLocalHostnameAllowed(normalized)) return true
        val literal = parseIpLiteral(normalized) ?: return false
        return !isAddressAllowed(literal)
    }

    private fun isLocalHostnameAllowed(host: String): Boolean =
        allowLoopbackForLocalTests && (host == "localhost" || host.endsWith(".localhost"))

    private fun normalizeHost(rawHost: String): String =
        rawHost.trim().trimEnd('.').lowercase(Locale.ROOT).removePrefix("[").removeSuffix("]")

    private fun isBlockedHostname(host: String): Boolean {
        if (host.isEmpty()) return true
        if (host.contains('%')) return true // IPv6 zone id（如 fe80::1%wlan0）一律拒绝
        if (host == "localhost" || host.endsWith(".localhost")) return true
        if (host == "localhost.localdomain" || host == "ip6-localhost" || host == "ip6-loopback") return true
        if (host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".lan") || host.endsWith(".home.arpa")) {
            return true
        }
        return false
    }

    private fun parseIpLiteral(host: String): InetAddress? {
        if (IPV4_LITERAL_REGEX.matches(host)) {
            val parts = host.split('.')
            val bytes = ByteArray(4) { index -> parts[index].toInt().toByte() }
            return try {
                InetAddress.getByAddress(bytes)
            } catch (e: UnknownHostException) {
                null // 正则已保证 4 段合法 0..255，理论上不可达
            }
        }
        if (host.contains(':') && IPV6_LITERAL_REGEX.matches(host)) {
            return try {
                // 只含十六进制 / 冒号 / 点，InetAddress 直接按 IPv6 字面量解析，不会发起 DNS。
                InetAddress.getByName(host)
            } catch (e: UnknownHostException) {
                null
            }
        }
        return null
    }

    private fun isAddressAllowed(address: InetAddress): Boolean {
        val bytes = address.address
        return when (bytes.size) {
            4 -> isPublicIpv4(bytes, allowLoopbackForLocalTests)
            16 -> isPublicIpv6(bytes, allowLoopbackForLocalTests)
            else -> false
        }
    }

    private fun isPublicIpv4(bytes: ByteArray, allowLoopback: Boolean): Boolean {
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        if (b0 == 127) return allowLoopback // 127.0.0.0/8 回环
        if (b0 == 0) return false // 0.0.0.0/8
        if (b0 == 10) return false // 10.0.0.0/8
        if (b0 == 100 && b1 in 64..127) return false // 100.64.0.0/10 CGNAT
        if (b0 == 169 && b1 == 254) return false // 169.254.0.0/16 链路本地
        if (b0 == 172 && b1 in 16..31) return false // 172.16.0.0/12
        if (b0 == 192 && b1 == 168) return false // 192.168.0.0/16
        if (b0 == 192 && b1 == 0 && b2 == 0) return false // 192.0.0.0/24 IETF 协议分配
        if (b0 == 192 && b1 == 0 && b2 == 2) return false // 192.0.2.0/24 TEST-NET-1
        if (b0 == 198 && b1 == 51 && b2 == 100) return false // 198.51.100.0/24 TEST-NET-2
        if (b0 == 203 && b1 == 0 && b2 == 113) return false // 203.0.113.0/24 TEST-NET-3
        if (b0 == 198 && (b1 == 18 || b1 == 19)) return false // 198.18.0.0/15 基准测试
        if (b0 >= 224) return false // 224.0.0.0/4 组播 + 240.0.0.0/4 保留 + 广播
        return true
    }

    private fun isPublicIpv6(raw: ByteArray, allowLoopback: Boolean): Boolean {
        val bytes = IntArray(16) { index -> raw[index].toInt() and 0xFF }
        // ::ffff:a.b.c.d（IPv4-mapped IPv6）
        if (bytes.sliceArray(0 until 10).all { it == 0 } && bytes[10] == 0xFF && bytes[11] == 0xFF) {
            return isPublicIpv4(ByteArray(4) { index -> raw[12 + index] }, allowLoopback)
        }
        // ::a.b.c.d（IPv4-compatible，已废弃）与 :: / ::1
        if (bytes.sliceArray(0 until 12).all { it == 0 }) {
            val isLoopback = bytes[12] == 0 && bytes[13] == 0 && bytes[14] == 0 && bytes[15] == 1
            if (isLoopback) return allowLoopback
            val isUnspecified = bytes[12] == 0 && bytes[13] == 0 && bytes[14] == 0 && bytes[15] == 0
            if (isUnspecified) return false
            if (bytes[12] == 0xFF) return false
            return isPublicIpv4(ByteArray(4) { index -> raw[12 + index] }, allowLoopback)
        }
        if (bytes[0] == 0xFF) return false // ff00::/8 组播
        if ((bytes[0] and 0xFE) == 0xFC) return false // fc00::/7 唯一本地
        if (bytes[0] == 0xFE && (bytes[1] and 0xC0) == 0x80) return false // fe80::/10 链路本地
        if (bytes[0] == 0xFE && (bytes[1] and 0xC0) == 0xC0) return false // fec0::/10 已废弃站点本地
        if (bytes[0] == 0x20 && bytes[1] == 0x01 && bytes[2] == 0x0D && bytes[3] == 0xB8) return false // 2001:db8::/32 文档
        if (bytes[0] == 0x20 && bytes[1] == 0x02) return false // 2002::/16 6to4（可内嵌私网 IPv4）
        if (bytes[0] == 0x20 && bytes[1] == 0x01 && bytes[2] == 0x00 && bytes[3] == 0x00) return false // 2001::/32 Teredo
        if (bytes[0] == 0x00 && bytes[1] == 0x64 && bytes[2] == 0xFF && bytes[3] == 0x9B) {
            // 64:ff9b::/96 NAT64，按内嵌 IPv4 判断
            return isPublicIpv4(ByteArray(4) { index -> raw[12 + index] }, allowLoopback)
        }
        return true
    }

    companion object {
        private val IPV4_LITERAL_REGEX = Regex(
            "^(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(?:\\.(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}$"
        )
        private val IPV6_LITERAL_REGEX = Regex("^[0-9a-fA-F:.]+$")
        private val SCHEME_PREFIX_REGEX = Regex("^([A-Za-z][A-Za-z0-9+.\\-]*):")

        /** 仅供同模块单测连接 localhost 上的 MockWebServer；生产禁止调用。 */
        internal fun forLocalTest(resolver: HostAddressResolver = SystemHostAddressResolver): SsrfGuard =
            SsrfGuard(resolver = resolver, allowLoopbackForLocalTests = true)
    }
}

/** 限流读取到的响应体。 */
internal data class LimitedBody(val bytes: ByteArray, val truncated: Boolean)

/**
 * 最多读取 [maxBytes] 字节后立即停止；流由 `use` 关闭。
 * `truncated` 表示读满上限时尚未遇到 EOF（可能还有更多内容）。
 */
internal fun readBodyLimited(input: InputStream?, maxBytes: Int): LimitedBody {
    if (input == null || maxBytes <= 0) return LimitedBody(ByteArray(0), truncated = false)
    val output = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
    val buffer = ByteArray(8 * 1024)
    var total = 0
    var eof = false
    input.use { stream ->
        while (total < maxBytes) {
            val remaining = maxBytes - total
            val read = stream.read(buffer, 0, minOf(buffer.size, remaining))
            if (read < 0) {
                eof = true
                break
            }
            if (read == 0) {
                // 极少数流可能对 len > 0 返回 0；改读单字节避免忙等死循环。
                val single = stream.read()
                if (single < 0) {
                    eof = true
                    break
                }
                output.write(single)
                total += 1
                continue
            }
            output.write(buffer, 0, read)
            total += read
        }
    }
    return LimitedBody(output.toByteArray(), truncated = !eof && total >= maxBytes)
}

/** OG / Twitter Cards / HTML 解析器（无网络访问，纯输入 -> 预览模型）。 */
internal class OpenGraphParser {
    fun decodeHtml(bytes: ByteArray, headerCharset: String?): String {
        if (bytes.isEmpty()) return ""
        val bom = detectBom(bytes)
        val header = headerCharset?.trim()?.takeIf { it.isNotEmpty() }?.let(::resolveCharset)
        val meta = if (bom.charset == null && header == null) sniffMetaCharset(bytes)?.let(::resolveCharset) else null
        val charset = bom.charset ?: header ?: meta ?: Charsets.UTF_8
        val offset = if (bom.charset != null) bom.length else 0
        return decodeWithReplacement(bytes, offset, charset)
    }

    fun parse(html: String, finalUrl: String): OpenGraphPreview {
        val document = Jsoup.parse(html, finalUrl)
        val explicitBaseRaw = document.selectFirst("base[href]")?.attr("href")?.trim()?.takeIf { it.isNotEmpty() }
        val effectiveBase = explicitBaseRaw?.let { resolveUrl(finalUrl, it) } ?: finalUrl
        document.setBaseUri(effectiveBase)

        val meta = collectMeta(document)
        val pageUrl = finalUrl.toHttpUrlOrNull()
        val pageHost = pageUrl?.host?.lowercase(Locale.ROOT)?.trimEnd('.')?.removePrefix("[")?.removeSuffix("]").orEmpty()
        val domain = pageHost.removePrefix("www.").ifBlank { pageHost.ifBlank { finalUrl } }

        val titleRaw = firstNonBlank(
            meta["og:title"],
            meta["twitter:title"],
            document.selectFirst("title")?.text(),
            meta["og:site_name"],
            domain
        )
        val title = WebBookmarkText.normalizeAndTruncate(titleRaw, WebBookmarkLimits.MAX_TITLE_CODE_POINTS) ?: domain

        val descriptionCandidate = firstNonBlank(
            meta["og:description"],
            meta["twitter:description"],
            meta["description"],
            firstMeaningfulParagraph(document)
        )
        var description = WebBookmarkText.normalizeAndTruncate(
            descriptionCandidate,
            WebBookmarkLimits.MAX_DESCRIPTION_CODE_POINTS
        )
        if (description != null && description == title) description = null

        val siteName = WebBookmarkText.normalizeAndTruncate(
            firstNonBlank(meta["og:site_name"], meta["application-name"], domain),
            WebBookmarkLimits.MAX_SITE_NAME_CODE_POINTS
        )

        val imageRaw = firstNonBlank(
            meta["og:image"],
            meta["og:image:url"],
            meta["og:image:secure_url"],
            meta["twitter:image"],
            meta["twitter:image:src"],
            meta["twitter:image:url"],
            document.selectFirst("link[rel=image_src]")?.attr("href")
        )
        val imageUrl = imageRaw?.let { resolveUrl(effectiveBase, it) }

        val faviconUrl = pickFavicon(document, effectiveBase) ?: defaultFaviconUrl(pageUrl)

        return OpenGraphPreview(
            url = finalUrl,
            title = title,
            description = description,
            imageUrl = imageUrl,
            siteName = siteName,
            faviconUrl = faviconUrl,
            domain = domain
        )
    }

    private fun collectMeta(document: Document): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (meta in document.select("meta")) {
            val content = meta.attr("content").trim()
            if (content.isEmpty()) continue
            for (attribute in META_KEY_ATTRIBUTES) {
                val key = meta.attr(attribute).trim().lowercase(Locale.ROOT)
                if (key.isNotEmpty() && !result.containsKey(key)) {
                    result[key] = content
                }
            }
        }
        return result
    }

    private fun firstMeaningfulParagraph(document: Document): String? {
        for (paragraph in document.select("p")) {
            val inNonContent = paragraph.parents().any { parent ->
                parent.tagName().lowercase(Locale.ROOT) in NON_CONTENT_TAGS
            }
            if (inNonContent) continue
            val text = WebBookmarkText.normalize(paragraph.text())
            if (text.codePointCount(0, text.length) >= WebBookmarkLimits.MIN_PARAGRAPH_FALLBACK_CODE_POINTS) {
                return text
            }
        }
        return null
    }

    private fun pickFavicon(document: Document, base: String): String? {
        var bestUrl: String? = null
        var bestScore = Int.MIN_VALUE
        for (link in document.select("link[rel]")) {
            val rels = link.attr("rel").lowercase(Locale.ROOT).split(WHITESPACE_SPLIT).filter { it.isNotEmpty() }
            if (rels.isEmpty()) continue
            val isApple = rels.any { it == "apple-touch-icon" || it == "apple-touch-icon-precomposed" }
            val isIcon = rels.any { it == "icon" }
            if (!isApple && !isIcon) continue
            val href = link.attr("href").trim()
            if (href.isEmpty()) continue
            val resolved = resolveUrl(base, href) ?: continue
            val type = link.attr("type").lowercase(Locale.ROOT)
            val sizes = link.attr("sizes").lowercase(Locale.ROOT)
            val largestSide = FAVICON_SIZE_REGEX.findAll(sizes)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .maxOrNull() ?: 0
            val isVector = type.contains("svg") || sizes.contains("any")
            val score = when {
                isApple && largestSide >= 120 -> 50
                isVector -> 45
                isApple -> 40
                isIcon -> 30 + (largestSide / 16).coerceAtMost(9)
                else -> 10
            }
            if (score > bestScore) {
                bestScore = score
                bestUrl = resolved
            }
        }
        return bestUrl
    }

    private fun defaultFaviconUrl(pageUrl: HttpUrl?): String? {
        val url = pageUrl ?: return null
        return url.newBuilder()
            .encodedPath(WebBookmarkLimits.FALLBACK_FAVICON_PATH)
            .query(null)
            .fragment(null)
            .build()
            .toString()
    }

    private fun firstNonBlank(vararg values: String?): String? =
        values.firstOrNull { !WebBookmarkText.normalize(it).isEmpty() }

    private fun sniffMetaCharset(bytes: ByteArray): String? {
        val prefixLength = minOf(bytes.size, META_SNIFF_BYTES)
        val prefix = String(bytes, 0, prefixLength, Charsets.ISO_8859_1)
        val match = CHARSET_VALUE_REGEX.find(prefix) ?: return null
        return match.groupValues[1].trim().takeIf { it.isNotEmpty() }
    }

    private fun detectBom(bytes: ByteArray): Bom {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            return Bom(Charsets.UTF_8, 3)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return Bom(Charsets.UTF_16LE, 2)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return Bom(Charsets.UTF_16BE, 2)
        }
        return Bom(null, 0)
    }

    private fun resolveCharset(name: String): Charset? = try {
        if (Charset.isSupported(name)) Charset.forName(name) else null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun decodeWithReplacement(bytes: ByteArray, offset: Int, charset: Charset): String {
        if (offset >= bytes.size) return ""
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
        } catch (e: CharacterCodingException) {
            // REPLACE 模式理论上不会抛；万一抛也不静默吞掉：退回同样带替换字符的 String 构造。
            String(bytes, offset, bytes.size - offset, charset)
        }
    }

    private data class Bom(val charset: Charset?, val length: Int)

    private companion object {
        const val META_SNIFF_BYTES = 8192
        val META_KEY_ATTRIBUTES = listOf("property", "name", "itemprop", "http-equiv")
        val NON_CONTENT_TAGS = setOf("nav", "footer", "header", "aside", "form")
        val WHITESPACE_SPLIT = Regex("\\s+")
        val FAVICON_SIZE_REGEX = Regex("(\\d+)\\s*x\\s*\\d+")
        val CHARSET_VALUE_REGEX = Regex("(?i)charset\\s*=\\s*[\"']?\\s*([a-z0-9][a-z0-9._:\\-]*)")
    }
}

/** 把相对引用解析成绝对 http/https 链接；非 http(s)（data/blob/javascript/file/...）一律返回 null。 */
internal fun resolveUrl(base: String, reference: String): String? {
    val ref = reference.trim()
    if (ref.isEmpty()) return null
    val lower = ref.lowercase(Locale.ROOT)
    if (lower.startsWith("data:") ||
        lower.startsWith("javascript:") ||
        lower.startsWith("blob:") ||
        lower.startsWith("file:") ||
        lower.startsWith("intent:") ||
        lower.startsWith("content:")
    ) {
        return null
    }
    val baseUrl = base.toHttpUrlOrNull() ?: return null
    val resolved = baseUrl.resolve(ref) ?: return null
    if (resolved.scheme != "http" && resolved.scheme != "https") return null
    if (resolved.host.isBlank()) return null
    return resolved.toString()
}

internal fun parseCharsetFromContentType(contentType: String?): String? {
    if (contentType.isNullOrBlank()) return null
    val match = CONTENT_TYPE_CHARSET_REGEX.find(contentType) ?: return null
    return match.groupValues[1].trim().takeIf { it.isNotEmpty() }
}

private val CONTENT_TYPE_CHARSET_REGEX = Regex("(?i)charset\\s*=\\s*[\"']?\\s*([a-z0-9][a-z0-9._:\\-]*)")

/**
 * OG 网页收藏抓取器。
 *
 * 用法：
 * - 协程里调用 [fetchAsync]（内部切 Dispatchers.IO）；或自行在 IO 线程调用阻塞的 [fetch]。
 * - 任何网络 / 解析失败都不会抛出到调用方，而是返回 [OpenGraphFetchResult.Failure]。
 */
class OpenGraphFetcher(
    private val guard: SsrfGuard = SsrfGuard(),
    private val maxResponseBytes: Int = WebBookmarkLimits.MAX_RESPONSE_BYTES,
    private val connectTimeoutSeconds: Long = WebBookmarkLimits.CONNECT_TIMEOUT_SECONDS,
    private val readTimeoutSeconds: Long = WebBookmarkLimits.READ_TIMEOUT_SECONDS,
    callTimeoutSeconds: Long = WebBookmarkLimits.CALL_TIMEOUT_SECONDS
) {
    private val parser = OpenGraphParser()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
        .writeTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
        .callTimeout(callTimeoutSeconds, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .cache(null)
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = guard.resolveForConnection(hostname)
        })
        .build()

    suspend fun fetchAsync(rawUrl: String): OpenGraphFetchResult = withContext(Dispatchers.IO) {
        fetch(rawUrl)
    }

    /** 阻塞抓取（调用方确保不在主线程）。 */
    fun fetch(rawUrl: String): OpenGraphFetchResult {
        val trimmed = rawUrl.trim()
        val initialSafety = try {
            guard.validate(trimmed)
        } catch (e: RuntimeException) {
            return OpenGraphFetchResult.Failure(
                trimmed,
                OpenGraphFailureReason.UNEXPECTED,
                "校验链接时发生意外错误：${e.message ?: e.javaClass.simpleName}",
                cause = e
            )
        }
        if (initialSafety is UrlSafetyResult.Blocked) {
            return OpenGraphFetchResult.Failure(trimmed, initialSafety.reason, initialSafety.message)
        }
        var currentUrl = trimmed.toHttpUrlOrNull()
            ?: return OpenGraphFetchResult.Failure(trimmed, OpenGraphFailureReason.INVALID_URL, "无法解析链接格式")
        val visited = LinkedHashSet<String>()
        var redirectCount = 0
        while (true) {
            val currentKey = currentUrl.toString()
            if (!visited.add(currentKey)) {
                return OpenGraphFetchResult.Failure(
                    currentKey,
                    OpenGraphFailureReason.INVALID_REDIRECT,
                    "检测到重定向循环：$currentKey"
                )
            }
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.6")
                // 不手动设置 Accept-Encoding：由 OkHttp 透明处理 gzip，128 KB 上限按解压后的字节计。
                .build()

            val response = try {
                client.newCall(request).execute()
            } catch (e: SocketTimeoutException) {
                return OpenGraphFetchResult.Failure(
                    currentKey,
                    OpenGraphFailureReason.TIMEOUT,
                    "请求超时（连接 ${connectTimeoutSeconds}s / 读取 ${readTimeoutSeconds}s）",
                    cause = e
                )
            } catch (e: InterruptedIOException) {
                // OkHttp callTimeout 抛出 InterruptedIOException("timeout")，同样归类为超时。
                return OpenGraphFetchResult.Failure(
                    currentKey,
                    OpenGraphFailureReason.TIMEOUT,
                    "请求超时（总时限 / IO 中断）：${e.message ?: e.javaClass.simpleName}",
                    cause = e
                )
            } catch (e: BlockedHostException) {
                return OpenGraphFetchResult.Failure(
                    currentKey,
                    OpenGraphFailureReason.BLOCKED_HOST,
                    e.message ?: "目标地址被 SSRF 防护拦截",
                    cause = e
                )
            } catch (e: UnknownHostException) {
                return OpenGraphFetchResult.Failure(
                    currentKey,
                    OpenGraphFailureReason.DNS_FAILURE,
                    "无法解析域名 ${currentUrl.host}：${e.message ?: "未知原因"}",
                    cause = e
                )
            } catch (e: SSLException) {
                return OpenGraphFetchResult.Failure(
                    currentKey,
                    OpenGraphFailureReason.NETWORK_ERROR,
                    "TLS 握手失败：${e.message ?: "证书或连接错误"}",
                    cause = e
                )
            } catch (e: IOException) {
                return OpenGraphFetchResult.Failure(
                    currentKey,
                    OpenGraphFailureReason.NETWORK_ERROR,
                    "网络请求失败：${e.message ?: e.javaClass.simpleName}",
                    cause = e
                )
            } catch (e: RuntimeException) {
                return OpenGraphFetchResult.Failure(
                    currentKey,
                    OpenGraphFailureReason.UNEXPECTED,
                    "请求阶段意外错误：${e.message ?: e.javaClass.simpleName}",
                    cause = e
                )
            }

            val outcome: OpenGraphFetchResult? = response.use { resp ->
                val status = resp.code
                if (status in REDIRECT_STATUS_CODES) {
                    val location = resp.header("Location")?.trim().orEmpty()
                    if (location.isEmpty()) {
                        return@use OpenGraphFetchResult.Failure(
                            currentKey,
                            OpenGraphFailureReason.INVALID_REDIRECT,
                            "HTTP $status 重定向缺少 Location 头",
                            httpStatus = status
                        )
                    }
                    if (redirectCount >= WebBookmarkLimits.MAX_REDIRECTS) {
                        return@use OpenGraphFetchResult.Failure(
                            currentKey,
                            OpenGraphFailureReason.TOO_MANY_REDIRECTS,
                            "重定向超过 ${WebBookmarkLimits.MAX_REDIRECTS} 跳",
                            httpStatus = status
                        )
                    }
                    val nextUrl = currentUrl.resolve(location)
                    if (nextUrl == null) {
                        return@use OpenGraphFetchResult.Failure(
                            currentKey,
                            OpenGraphFailureReason.INVALID_REDIRECT,
                            "无法解析重定向目标：$location",
                            httpStatus = status
                        )
                    }
                    val hopSafety = try {
                        guard.validateHttpUrl(nextUrl)
                    } catch (e: RuntimeException) {
                        return@use OpenGraphFetchResult.Failure(
                            nextUrl.toString(),
                            OpenGraphFailureReason.UNEXPECTED,
                            "校验重定向目标时发生意外错误：${e.message ?: e.javaClass.simpleName}",
                            httpStatus = status,
                            cause = e
                        )
                    }
                    if (hopSafety is UrlSafetyResult.Blocked) {
                        return@use OpenGraphFetchResult.Failure(
                            nextUrl.toString(),
                            hopSafety.reason,
                            "重定向第 ${redirectCount + 1} 跳被拦截：${hopSafety.message}",
                            httpStatus = status
                        )
                    }
                    redirectCount += 1
                    currentUrl = nextUrl
                    return@use null
                }
                if (status !in 200..299) {
                    return@use OpenGraphFetchResult.Failure(
                        currentKey,
                        OpenGraphFailureReason.HTTP_ERROR,
                        "服务器返回 HTTP $status ${resp.message}".trim(),
                        httpStatus = status
                    )
                }
                val contentType = resp.header("Content-Type")
                val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
                if (mime.isNotEmpty() && mime != "text/html" && mime != "application/xhtml+xml") {
                    return@use OpenGraphFetchResult.Failure(
                        currentKey,
                        OpenGraphFailureReason.UNSUPPORTED_CONTENT_TYPE,
                        "不是 HTML 网页（Content-Type: $mime）",
                        httpStatus = status
                    )
                }
                val body = resp.body
                if (body == null) {
                    return@use OpenGraphFetchResult.Failure(
                        currentKey,
                        OpenGraphFailureReason.EMPTY_BODY,
                        "响应没有正文",
                        httpStatus = status
                    )
                }
                val limited = try {
                    readBodyLimited(body.byteStream(), maxResponseBytes)
                } catch (e: IOException) {
                    return@use OpenGraphFetchResult.Failure(
                        currentKey,
                        OpenGraphFailureReason.NETWORK_ERROR,
                        "读取响应正文失败：${e.message ?: e.javaClass.simpleName}",
                        httpStatus = status,
                        cause = e
                    )
                }
                if (limited.bytes.isEmpty()) {
                    return@use OpenGraphFetchResult.Failure(
                        currentKey,
                        OpenGraphFailureReason.EMPTY_BODY,
                        "响应正文为空",
                        httpStatus = status
                    )
                }
                val preview = try {
                    val html = parser.decodeHtml(limited.bytes, parseCharsetFromContentType(contentType))
                    parser.parse(html, currentKey)
                } catch (e: Exception) {
                    return@use OpenGraphFetchResult.Failure(
                        currentKey,
                        OpenGraphFailureReason.PARSE_ERROR,
                        "解析网页元数据失败：${e.message ?: e.javaClass.simpleName}",
                        httpStatus = status,
                        cause = e
                    )
                }
                OpenGraphFetchResult.Success(
                    preview.copy(
                        imageUrl = sanitizeMediaUrl(preview.imageUrl),
                        faviconUrl = sanitizeMediaUrl(preview.faviconUrl),
                        truncated = limited.truncated
                    )
                )
            }
            if (outcome != null) return outcome
            // outcome == null 表示已把 currentUrl/redirectCount 更新到下一跳，继续 while 循环。
        }
    }

    /**
     * 图片 / favicon 的二次 SSRF 校验：返回 null 表示丢弃该媒体地址（绝不交给 Coil 请求内网）。
     * DNS 暂时解析失败不丢弃（可能只是瞬态），仍允许 Coil 尝试；内网 / 本机 / 链路本地立即丢弃。
     */
    private fun sanitizeMediaUrl(candidate: String?): String? {
        if (candidate.isNullOrBlank()) return null
        val parsed = candidate.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "http" && parsed.scheme != "https") return null
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        if (parsed.toString().length > WebBookmarkLimits.MAX_URL_LENGTH) return null
        if (guard.isStaticallyBlockedHost(parsed.host)) return null
        return when (val result = guard.validateHttpUrl(parsed)) {
            is UrlSafetyResult.Allowed -> parsed.toString()
            is UrlSafetyResult.Blocked -> if (result.reason == OpenGraphFailureReason.DNS_FAILURE) parsed.toString() else null
        }
    }

    private companion object {
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 15) ShufangReader/0.1 WebBookmarkFetcher"
        val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)
    }
}
