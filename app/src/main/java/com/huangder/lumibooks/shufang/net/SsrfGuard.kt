package com.huangder.lumibooks.shufang.net

// Modified by 随身书房 (2026-12-20): 轨道 B / 轨道 F 唯一权威 SSRF 防护共享类。
//
// 合并来源：webbookmark/OpenGraphFetcher.kt 的 SsrfGuard 与 webclipper/WebClipperService.kt 的
// WebClipSsrfGuard。两份规则表逐条比对后取更严格者，此后业务侧只允许调用本类，禁止再复制规则。
//
// 安全底线：
// 1. 仅允许 http / https，拒绝带凭据链接、超长链接与畸形 URL；
// 2. 手工解析 IPv4 / IPv6 字面量，拒绝内网 / 回环 / 链路本地 / 组播 / 保留段，
//    覆盖 IPv4-mapped、IPv4-compatible、6to4、Teredo、NAT64 与 192.88.99.0/24；
// 3. 域名先做静态后缀拦截，再解析 DNS 并对全部返回地址逐地址校验（任一命中内网即拦截）；
// 4. OkHttp 连接期通过 resolveForConnection 再做一次 DNS 校验，防御 DNS rebinding。

import java.net.InetAddress
import java.net.UnknownHostException
import java.util.Locale
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** OkHttp 连接阶段触发的 SSRF 拦截（继承 UnknownHostException 以兼容 Dns 接口语义）。 */
class SsrfBlockedHostException(message: String) : UnknownHostException(message)

/** 可注入的域名解析器：生产用系统 DNS，单测用确定性假数据。 */
fun interface HostAddressResolver {
    fun resolve(host: String): List<InetAddress>
}

private object SystemHostAddressResolver : HostAddressResolver {
    override fun resolve(host: String): List<InetAddress> = InetAddress.getAllByName(host).toList()
}

/** SSRF 拦截原因（中性枚举，由各业务模块映射到自己的失败原因）。 */
enum class SsrfBlockReason {
    INVALID_URL,
    UNSUPPORTED_SCHEME,
    BLOCKED_HOST,
    DNS_FAILURE
}

/** SSRF 地址校验结果。 */
sealed interface SsrfUrlSafetyResult {
    data class Allowed(val host: String, val addresses: List<InetAddress>) : SsrfUrlSafetyResult

    data class Blocked(val reason: SsrfBlockReason, val message: String) : SsrfUrlSafetyResult
}

/**
 * 唯一权威 SSRF 防护实现：静态主机名规则 + DNS 解析结果逐地址校验 + OkHttp 连接期 DNS 二次防线。
 *
 * 生产代码只使用无参构造 [SsrfGuard]；带 `allowLoopbackForLocalTests` 的构造器为 `internal`，
 * 仅供单测连接 MockWebServer（localhost）使用，不会暴露到业务代码。
 */
class SsrfGuard internal constructor(
    private val resolver: HostAddressResolver,
    private val allowLoopbackForLocalTests: Boolean,
    private val maxUrlLength: Int = DEFAULT_MAX_URL_LENGTH
) {
    constructor() : this(SystemHostAddressResolver, false)

    /** 完整校验：格式 + 静态规则 + DNS 解析（联网抓取前使用）。 */
    fun validate(rawUrl: String, resolveDns: Boolean = true): SsrfUrlSafetyResult =
        validateInternal(rawUrl, resolveDns)

    /** 语法/静态校验：不发起 DNS（用于 WebView 已提供 HTML 的离线剪藏场景）。 */
    fun validateSyntax(rawUrl: String): SsrfUrlSafetyResult = validateInternal(rawUrl, resolveDns = false)

    private fun validateInternal(rawUrl: String, resolveDns: Boolean): SsrfUrlSafetyResult {
        if (rawUrl.isBlank()) {
            return SsrfUrlSafetyResult.Blocked(SsrfBlockReason.INVALID_URL, "链接为空")
        }
        if (rawUrl.length > maxUrlLength) {
            return SsrfUrlSafetyResult.Blocked(
                SsrfBlockReason.INVALID_URL,
                "链接超过 $maxUrlLength 字符上限"
            )
        }
        val trimmedUrl = rawUrl.trim()
        val schemeMatch = SCHEME_PREFIX_REGEX.find(trimmedUrl)
            ?: return SsrfUrlSafetyResult.Blocked(SsrfBlockReason.INVALID_URL, "缺少协议头（需要 http:// 或 https://）")
        val scheme = schemeMatch.groupValues[1].lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") {
            return SsrfUrlSafetyResult.Blocked(
                SsrfBlockReason.UNSUPPORTED_SCHEME,
                "只允许 http/https 链接（实际：$scheme）"
            )
        }
        val url = try {
            trimmedUrl.toHttpUrlOrNull()
        } catch (e: IllegalArgumentException) {
            null
        } ?: return SsrfUrlSafetyResult.Blocked(SsrfBlockReason.INVALID_URL, "无法解析链接格式")
        return validateHttpUrlInternal(url, resolveDns)
    }

    fun validateHttpUrl(url: HttpUrl, resolveDns: Boolean = true): SsrfUrlSafetyResult =
        validateHttpUrlInternal(url, resolveDns)

    /** 语法/静态校验 HttpUrl（不发起 DNS）。 */
    fun validateHttpUrlSyntax(url: HttpUrl): SsrfUrlSafetyResult = validateHttpUrlInternal(url, resolveDns = false)

    private fun validateHttpUrlInternal(url: HttpUrl, resolveDns: Boolean): SsrfUrlSafetyResult {
        if (url.scheme != "http" && url.scheme != "https") {
            return SsrfUrlSafetyResult.Blocked(
                SsrfBlockReason.UNSUPPORTED_SCHEME,
                "只允许 http/https 链接（实际：${url.scheme}）"
            )
        }
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
            return SsrfUrlSafetyResult.Blocked(SsrfBlockReason.INVALID_URL, "链接不能包含用户名或密码")
        }
        if (url.toString().length > maxUrlLength) {
            return SsrfUrlSafetyResult.Blocked(
                SsrfBlockReason.INVALID_URL,
                "链接超过 $maxUrlLength 字符上限"
            )
        }
        val host = normalizeHost(url.host)
        if (host.isEmpty()) {
            return SsrfUrlSafetyResult.Blocked(SsrfBlockReason.INVALID_URL, "链接缺少主机名")
        }
        if (isBlockedHostname(host) && !isLocalHostnameAllowed(host)) {
            return SsrfUrlSafetyResult.Blocked(SsrfBlockReason.BLOCKED_HOST, "拒绝访问本机或内网域名：$host")
        }
        val literal = parseIpLiteral(host)
        if (literal != null) {
            if (!isAddressAllowed(literal)) {
                return SsrfUrlSafetyResult.Blocked(
                    SsrfBlockReason.BLOCKED_HOST,
                    "拒绝访问内网/回环/链路本地地址：${literal.hostAddress}"
                )
            }
            return SsrfUrlSafetyResult.Allowed(host, listOf(literal))
        }
        if (!resolveDns) return SsrfUrlSafetyResult.Allowed(host, emptyList())
        val addresses = try {
            resolver.resolve(host)
        } catch (e: Exception) {
            return SsrfUrlSafetyResult.Blocked(
                SsrfBlockReason.DNS_FAILURE,
                "无法解析域名 $host（${e.message ?: e.javaClass.simpleName}）"
            )
        }
        if (addresses.isEmpty()) {
            return SsrfUrlSafetyResult.Blocked(SsrfBlockReason.DNS_FAILURE, "域名 $host 没有可用地址")
        }
        val blockedAddress = addresses.firstOrNull { !isAddressAllowed(it) }
        if (blockedAddress != null) {
            return SsrfUrlSafetyResult.Blocked(
                SsrfBlockReason.BLOCKED_HOST,
                "域名 $host 解析到内网/回环/链路本地地址 ${blockedAddress.hostAddress}，已拦截"
            )
        }
        return SsrfUrlSafetyResult.Allowed(host, addresses)
    }

    /** OkHttp 连接期 DNS 查询：再次校验，防御首次校验后 DNS 记录变化（DNS rebinding）。 */
    internal fun resolveForConnection(hostname: String): List<InetAddress> {
        val host = normalizeHost(hostname)
        if (isBlockedHostname(host) && !isLocalHostnameAllowed(host)) {
            throw SsrfBlockedHostException("SSRF guard blocked host: $host")
        }
        parseIpLiteral(host)?.let { address ->
            if (!isAddressAllowed(address)) {
                throw SsrfBlockedHostException("SSRF guard blocked address: ${address.hostAddress}")
            }
            return listOf(address)
        }
        val addresses = resolver.resolve(host)
        if (addresses.isEmpty()) {
            throw UnknownHostException("No addresses for $host")
        }
        val blockedAddress = addresses.firstOrNull { !isAddressAllowed(it) }
        if (blockedAddress != null) {
            throw SsrfBlockedHostException("SSRF guard blocked address ${blockedAddress.hostAddress} for $host")
        }
        return addresses
    }

    /** 仅做静态规则校验（不发起 DNS）：供离线媒体 URL 过滤等场景使用。 */
    fun isStaticallyBlockedHost(host: String): Boolean {
        val normalized = normalizeHost(host)
        if (isBlockedHostname(normalized) && !isLocalHostnameAllowed(normalized)) return true
        val literal = parseIpLiteral(normalized) ?: return false
        return !isAddressAllowed(literal)
    }

    private fun isLocalHostnameAllowed(host: String): Boolean =
        allowLoopbackForLocalTests &&
            (host == "localhost" || host.endsWith(".localhost") || host == "127.0.0.1")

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
        if (b0 == 192 && b1 == 88 && b2 == 99) return false // 192.88.99.0/24 6to4 中继
        if (b0 == 198 && (b1 == 18 || b1 == 19)) return false // 198.18.0.0/15 基准测试
        if (b0 == 198 && b1 == 51 && b2 == 100) return false // 198.51.100.0/24 TEST-NET-2
        if (b0 == 203 && b1 == 0 && b2 == 113) return false // 203.0.113.0/24 TEST-NET-3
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
        const val DEFAULT_MAX_URL_LENGTH: Int = 4096
        private val IPV4_LITERAL_REGEX = Regex(
            "^(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(?:\\.(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}$"
        )
        private val IPV6_LITERAL_REGEX = Regex("^[0-9a-fA-F:.]+$")
        private val SCHEME_PREFIX_REGEX = Regex("^([A-Za-z][A-Za-z0-9+.\\-]*):")

        /** 仅供同模块单测连接 localhost 上的 MockWebServer；生产禁止调用。 */
        internal fun forLocalTest(
            resolver: HostAddressResolver = SystemHostAddressResolver
        ): SsrfGuard = SsrfGuard(resolver = resolver, allowLoopbackForLocalTests = true)
    }
}
