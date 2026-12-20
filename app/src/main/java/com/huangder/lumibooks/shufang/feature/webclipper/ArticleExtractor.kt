package com.huangder.lumibooks.shufang.feature.webclipper

// Modified by 随身书房 (2026-12-20): 轨道 F —— 纯 Kotlin + Jsoup 正文提取与干净 HTML → Markdown 转换器。
//
// 能力（plan.md）：
// 1. 剥除 <script>/<style>/<iframe>/<noscript>/nav/footer/aside/广告节点/隐藏节点/跟踪像素/评论/相关推荐；
// 2. 类 Readability 的正文打分（段落长度 + 标点密度 + 正负 class/id 权重 + 链接密度 + 结构容器提升），
//    选中主内容节点并做容器内二次清洗；
// 3. 提取标题 / 作者 / 站点名 / 发布时间 / 摘要 / 头图，支持 OpenGraph、Twitter Cards、JSON-LD；
// 4. 干净 HTML → Markdown：标题层级（h1 降为 h2，唯一 H1 留给文章标题）、段落、引用、代码块（保留语言）、
//    GFM 表格（含 colspan/rowspan 网格展开与对齐）、有序/无序/任务列表、图片（绝对 URL 清洗、懒加载属性、
//    srcset、figure 题注）、外链（仅 http/https/mailto/tel，javascript:/data: 一律剥掉）；
// 5. 阅读时长估算、Unicode 码点安全截断、文件名安全清洗（防路径穿越 / 非法字符 / Windows 保留名）。
//
// 设计纪律：零空 catch 吞异常（每个 catch 都有明确回落或结构化失败）、不依赖 Android API，可在纯 JVM 单测运行。

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/** 提取结果的两种形态：成功带 [ClippedArticle]，失败带原因与具体 Message。 */
sealed interface ArticleExtractionResult {
    data class Success(val article: ClippedArticle) : ArticleExtractionResult

    data class Failure(
        val reason: WebClipFailureReason,
        val message: String
    ) : ArticleExtractionResult
}

/** 文件名安全清洗：保留中文 / emoji，剔除路径分隔符、控制字符与 Windows 保留名，按码点截断。 */
object SafeFileName {
    private val ILLEGAL_CHARS = Regex("[\\\\/:*?\"<>|\\[\\]\\u0000-\\u001F\\u007F]")
    private val WHITESPACE = Regex("[\\s\\u00A0\\u3000]+")
    private val MULTI_DOTS = Regex("\\.{2,}")
    private val RESERVED_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )

    fun sanitizeStem(
        raw: String?,
        fallback: String = "网页剪藏",
        maxCodePoints: Int = WebClipLimits.MAX_FILENAME_CODE_POINTS
    ): String {
        val safeFallback = fallback.replace(ILLEGAL_CHARS, " ").replace(WHITESPACE, " ").trim().ifEmpty { "clip" }
        var value = (raw ?: "")
            .replace('\uFEFF', ' ')
            .replace(ILLEGAL_CHARS, " ")
            .replace(WHITESPACE, " ")
            .replace(MULTI_DOTS, ".")
            .trim()
        value = value.trim('.', ' ', '\u3000')
        if (value.isEmpty() || value == "." || value == "..") value = safeFallback
        if (value.substringBefore('.').uppercase(Locale.ROOT) in RESERVED_NAMES) {
            value = "_$value"
        }
        val limit = maxCodePoints.coerceAtLeast(1)
        if (value.codePointCount(0, value.length) > limit) {
            val end = value.offsetByCodePoints(0, limit)
            value = value.substring(0, end).trimEnd('.', ' ')
            if (value.isEmpty()) value = safeFallback
        }
        return value.ifEmpty { safeFallback }
    }

    fun fileName(stemRaw: String?, extension: String = "md", fallback: String = "网页剪藏"): String {
        val cleanExtension = extension.trim().trimStart('.')
            .filter { it.isLetterOrDigit() }
            .take(8)
            .ifEmpty { "md" }
        return "${sanitizeStem(stemRaw, fallback)}.$cleanExtension"
    }
}

/** 阅读时长估算：中文按 400 字/分钟、拉丁词按 220 词/分钟，最少 1 分钟。 */
object ReadingTime {
    private val LATIN_WORD_REGEX = Regex("[A-Za-z0-9]+(?:['’-][A-Za-z0-9]+)*")
    private const val CJK_PER_MINUTE = 400.0
    private const val LATIN_WORDS_PER_MINUTE = 220.0

    fun estimateMinutes(text: String): Int {
        if (text.isBlank()) return 1
        var cjkCount = 0
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            if (isCjkCodePoint(codePoint)) cjkCount += 1
            index += Character.charCount(codePoint)
        }
        val latinWords = LATIN_WORD_REGEX.findAll(text).count()
        val minutes = cjkCount / CJK_PER_MINUTE + latinWords / LATIN_WORDS_PER_MINUTE
        return maxOf(1, kotlin.math.ceil(minutes).toInt())
    }

    private fun isCjkCodePoint(codePoint: Int): Boolean =
        codePoint in 0x3400..0x4DBF ||
            codePoint in 0x4E00..0x9FFF ||
            codePoint in 0xF900..0xFAFF ||
            codePoint in 0x3040..0x30FF ||
            codePoint in 0xAC00..0xD7AF ||
            codePoint in 0x20000..0x2A6DF
}

/** URL 清洗：绝对化、仅 http/https、拒绝内网字面量与凭据、去除 fragment 与常见跟踪参数。 */
internal object ArticleUrls {
    private val IPV4_LITERAL_REGEX = Regex(
        "^(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(?:\\.(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}$"
    )
    private val IPV6_LITERAL_REGEX = Regex("^[0-9a-fA-F:.]+$")
    private val BLOCKED_HOST_SUFFIXES = listOf(".local", ".localhost", ".internal", ".lan", ".home.arpa")
    private val TRACKING_PARAMS = setOf(
        "fbclid", "gclid", "dclid", "msclkid", "yclid", "mc_cid", "mc_eid", "igshid",
        "spm", "scm", "ref_src", "ref_url", "_hsenc", "_hsmi", "vero_id", "oly_anon_id",
        "oly_enc_id", "mkt_tok"
    )
    private val TRACKING_URL_REGEX = Regex(
        "(?:doubleclick\\.net|googlesyndication\\.com|google-analytics\\.com|googletagmanager\\.com|" +
            "scorecardresearch\\.com|quantserve\\.com|pixel\\.wp\\.com|facebook\\.com/tr|" +
            "amazon-adsystem\\.com|ads\\.yahoo\\.com|taboola\\.com|outbrain\\.com|mgid\\.com|dable\\.io)"
    )
    private val TRACKING_FILE_REGEX = Regex(
        "(?:^|[/_.-])(?:pixel|spacer|blank|transparent|tracking|beacon|1x1|clear\\.gif|loading\\.gif)(?:[/_.-]|$)"
    )
    private val DISALLOWED_PREFIXES = listOf(
        "data:", "javascript:", "vbscript:", "file:", "blob:", "about:", "content:", "intent:", "chrome:", "android-app:"
    )
    private val MAILTO_REGEX = Regex("^mailto:[^\\s<>\"']+@[^\\s<>\"']+$", RegexOption.IGNORE_CASE)
    private val TEL_REGEX = Regex("^tel:[0-9+\\-().\\s]{3,32}$", RegexOption.IGNORE_CASE)

    fun cleanHttpUrl(baseUrl: String, raw: String?): String? {
        val reference = raw?.trim().orEmpty()
        if (reference.isEmpty() || reference.length > WebClipLimits.MAX_URL_LENGTH) return null
        if (reference.any { it.isISOControl() || it == ' ' }) return null
        val lower = reference.lowercase(Locale.ROOT)
        if (DISALLOWED_PREFIXES.any { lower.startsWith(it) }) return null
        val base = baseUrl.trim().toHttpUrlOrNull() ?: return null
        val resolved = try {
            base.resolve(reference)
        } catch (e: IllegalArgumentException) {
            // 畸形 URL（非法端口 / 括号 / 转义）：按不可信输入直接丢弃。
            null
        } ?: return null
        return sanitizeResolvedHttpUrl(resolved)
    }

    fun sanitizeResolvedHttpUrl(url: HttpUrl): String? {
        if (url.scheme != "http" && url.scheme != "https") return null
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        val host = normalizeHost(url.host)
        if (host.isEmpty()) return null
        if (isStaticallyBlockedHost(host)) return null
        return buildSanitizedHttpUrl(url)
    }

    /** 来源链接规范化：保留站点主机（真正的 SSRF 校验由服务层 guard 负责），去掉 fragment 与跟踪参数。 */
    fun canonicalSourceUrl(url: HttpUrl): String? {
        if (url.scheme != "http" && url.scheme != "https") return null
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        if (normalizeHost(url.host).isEmpty()) return null
        return buildSanitizedHttpUrl(url)
    }

    private fun buildSanitizedHttpUrl(url: HttpUrl): String? {
        val builder = url.newBuilder().fragment(null)
        val namesToRemove = url.queryParameterNames.filter { name ->
            val key = name.lowercase(Locale.ROOT)
            key.startsWith("utm_") || key in TRACKING_PARAMS
        }
        for (name in namesToRemove) builder.removeAllQueryParameters(name)
        val built = builder.build()
        val value = built.toString()
        if (value.length > WebClipLimits.MAX_URL_LENGTH) return null
        return value
    }

    fun cleanLinkUrl(baseUrl: String, raw: String?): String? {
        val reference = raw?.trim().orEmpty()
        if (reference.isEmpty() || reference.length > WebClipLimits.MAX_URL_LENGTH) return null
        if (reference.startsWith("#")) return null
        val lower = reference.lowercase(Locale.ROOT)
        if (lower.startsWith("mailto:") || lower.startsWith("tel:")) {
            if (reference.any { it.isISOControl() }) return null
            if (MAILTO_REGEX.matches(reference) || TEL_REGEX.matches(reference)) return reference
            return null
        }
        return cleanHttpUrl(baseUrl, reference)
    }

    fun cleanMediaUrl(baseUrl: String, raw: String?): String? {
        val cleaned = cleanHttpUrl(baseUrl, raw) ?: return null
        if (isTrackingPixelUrl(cleaned)) return null
        return cleaned
    }

    fun isTrackingPixelUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        if (TRACKING_URL_REGEX.containsMatchIn(lower)) return true
        // 只检查 host 之后的部分，避免域名含 pixel 被误杀（如 pixelme.com 的合法图片）
        val pathPart = lower.substringAfter("://", lower).substringAfter('/', "")
        return TRACKING_FILE_REGEX.containsMatchIn(pathPart)
    }

    fun isStaticallyBlockedHost(rawHost: String): Boolean {
        val host = normalizeHost(rawHost)
        if (host.isEmpty()) return true
        if (host.contains('%')) return true
        if (host == "localhost" || host.endsWith(".localhost")) return true
        if (host == "localhost.localdomain" || host == "ip6-localhost" || host == "ip6-loopback") return true
        if (BLOCKED_HOST_SUFFIXES.any { host.endsWith(it) }) return true
        val literal = parseIpLiteral(host) ?: return false
        val bytes = literal.address
        return when (bytes.size) {
            4 -> !isPublicIpv4(bytes)
            16 -> !isPublicIpv6(bytes)
            else -> true
        }
    }

    fun normalizeHost(rawHost: String): String =
        rawHost.trim().trimEnd('.').lowercase(Locale.ROOT).removePrefix("[").removeSuffix("]")

    private fun parseIpLiteral(host: String): java.net.InetAddress? {
        if (IPV4_LITERAL_REGEX.matches(host)) {
            val parts = host.split('.')
            val bytes = ByteArray(4) { index -> parts[index].toInt().toByte() }
            return try {
                java.net.InetAddress.getByAddress(bytes)
            } catch (e: java.net.UnknownHostException) {
                null // 正则已保证 0..255 四段，理论上不可达
            }
        }
        if (host.contains(':') && IPV6_LITERAL_REGEX.matches(host)) {
            return try {
                java.net.InetAddress.getByName(host)
            } catch (e: java.net.UnknownHostException) {
                null
            }
        }
        return null
    }

    private fun isPublicIpv4(bytes: ByteArray): Boolean {
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        if (b0 == 0) return false
        if (b0 == 10) return false
        if (b0 == 100 && b1 in 64..127) return false
        if (b0 == 127) return false
        if (b0 == 169 && b1 == 254) return false
        if (b0 == 172 && b1 in 16..31) return false
        if (b0 == 192 && b1 == 168) return false
        if (b0 == 192 && b1 == 0 && b2 == 0) return false
        if (b0 == 192 && b1 == 0 && b2 == 2) return false
        if (b0 == 192 && b1 == 88 && b2 == 99) return false
        if (b0 == 198 && b1 in 18..19) return false
        if (b0 == 198 && b1 == 51 && b2 == 100) return false
        if (b0 == 203 && b1 == 0 && b2 == 113) return false
        if (b0 >= 224) return false
        return true
    }

    private fun isPublicIpv6(raw: ByteArray): Boolean {
        val bytes = IntArray(16) { index -> raw[index].toInt() and 0xFF }
        if (bytes.sliceArray(0 until 10).all { it == 0 } && bytes[10] == 0xFF && bytes[11] == 0xFF) {
            return isPublicIpv4(ByteArray(4) { index -> raw[12 + index] })
        }
        if (bytes.sliceArray(0 until 12).all { it == 0 }) {
            val isLoopback = bytes[12] == 0 && bytes[13] == 0 && bytes[14] == 0 && bytes[15] == 1
            val isUnspecified = bytes[12] == 0 && bytes[13] == 0 && bytes[14] == 0 && bytes[15] == 0
            if (isLoopback || isUnspecified) return false
            if (bytes[12] == 0xFF) return false
            return isPublicIpv4(ByteArray(4) { index -> raw[12 + index] })
        }
        if (bytes[0] == 0xFF) return false
        if ((bytes[0] and 0xFE) == 0xFC) return false
        if (bytes[0] == 0xFE && (bytes[1] and 0xC0) == 0x80) return false
        if (bytes[0] == 0xFE && (bytes[1] and 0xC0) == 0xC0) return false
        if (bytes[0] == 0x20 && bytes[1] == 0x01 && bytes[2] == 0x0D && bytes[3] == 0xB8) return false
        if (bytes[0] == 0x20 && bytes[1] == 0x02) return false
        if (bytes[0] == 0x20 && bytes[1] == 0x01 && bytes[2] == 0x00 && bytes[3] == 0x00) return false
        if (bytes[0] == 0x00 && bytes[1] == 0x64 && bytes[2] == 0xFF && bytes[3] == 0x9B) {
            return isPublicIpv4(ByteArray(4) { index -> raw[12 + index] })
        }
        return true
    }
}

/** 极简 JSON 解析器（JSON-LD 用）：只产出 Map / List / String / Double / Boolean / null。 */
internal object MiniJson {
    fun parse(text: String): Any? {
        val parser = Parser(text)
        val value = parser.parseValue()
        parser.skipWhitespace()
        if (parser.position != text.length) {
            throw IllegalArgumentException("JSON 尾部存在多余字符（位置 ${parser.position}）")
        }
        return value
    }

    private class Parser(private val source: String) {
        var position = 0
            private set

        fun skipWhitespace() {
            while (position < source.length) {
                val ch = source[position]
                if (ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r') position += 1 else break
            }
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (position >= source.length) throw IllegalArgumentException("JSON 提前结束")
            return when (val ch = source[position]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                else -> if (ch == '-' || ch.isDigit()) parseNumber() else {
                    throw IllegalArgumentException("JSON 非法字符：$ch")
                }
            }
        }

        private fun parseLiteral(literal: String, value: Any?): Any? {
            if (!source.startsWith(literal, position)) {
                throw IllegalArgumentException("JSON 非法字面量（位置 $position）")
            }
            position += literal.length
            return value
        }

        private fun parseObject(): Map<String, Any?> {
            position += 1 // {
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (position < source.length && source[position] == '}') {
                position += 1
                return map
            }
            while (true) {
                skipWhitespace()
                if (position >= source.length || source[position] != '"') {
                    throw IllegalArgumentException("JSON 对象缺少键（位置 $position）")
                }
                val key = parseString()
                skipWhitespace()
                if (position >= source.length || source[position] != ':') {
                    throw IllegalArgumentException("JSON 对象缺少冒号（位置 $position）")
                }
                position += 1
                map[key] = parseValue()
                skipWhitespace()
                if (position >= source.length) throw IllegalArgumentException("JSON 对象未闭合")
                when (source[position]) {
                    ',' -> position += 1
                    '}' -> { position += 1; return map }
                    else -> throw IllegalArgumentException("JSON 对象分隔符非法（位置 $position）")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            position += 1 // [
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (position < source.length && source[position] == ']') {
                position += 1
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (position >= source.length) throw IllegalArgumentException("JSON 数组未闭合")
                when (source[position]) {
                    ',' -> position += 1
                    ']' -> { position += 1; return list }
                    else -> throw IllegalArgumentException("JSON 数组分隔符非法（位置 $position）")
                }
            }
        }

        private fun parseString(): String {
            position += 1 // "
            val builder = StringBuilder()
            while (true) {
                if (position >= source.length) throw IllegalArgumentException("JSON 字符串未闭合")
                val ch = source[position]
                when (ch) {
                    '"' -> { position += 1; return builder.toString() }
                    '\\' -> {
                        position += 1
                        if (position >= source.length) throw IllegalArgumentException("JSON 转义不完整")
                        when (val escaped = source[position]) {
                            '"', '\\', '/' -> { builder.append(escaped); position += 1 }
                            'b' -> { builder.append('\b'); position += 1 }
                            'f' -> { builder.append('\u000C'); position += 1 }
                            'n' -> { builder.append('\n'); position += 1 }
                            'r' -> { builder.append('\r'); position += 1 }
                            't' -> { builder.append('\t'); position += 1 }
                            'u' -> {
                                if (position + 4 >= source.length) throw IllegalArgumentException("JSON \\u 转义不完整")
                                val hex = source.substring(position + 1, position + 5)
                                val code = hex.toIntOrNull(16) ?: throw IllegalArgumentException("JSON \\u 转义非法：$hex")
                                builder.append(code.toChar())
                                position += 5
                            }
                            else -> throw IllegalArgumentException("JSON 未知转义：\\$escaped")
                        }
                    }
                    else -> { builder.append(ch); position += 1 }
                }
            }
        }

        private fun parseNumber(): Double {
            val start = position
            if (source[position] == '-') position += 1
            while (position < source.length && source[position].isDigit()) position += 1
            if (position < source.length && source[position] == '.') {
                position += 1
                while (position < source.length && source[position].isDigit()) position += 1
            }
            if (position < source.length && (source[position] == 'e' || source[position] == 'E')) {
                position += 1
                if (position < source.length && (source[position] == '+' || source[position] == '-')) position += 1
                while (position < source.length && source[position].isDigit()) position += 1
            }
            val token = source.substring(start, position)
            return token.toDoubleOrNull() ?: throw IllegalArgumentException("JSON 数字非法：$token")
        }
    }
}

/** JSON-LD 中与文章元数据相关的字段。 */
internal data class JsonLdMetadata(
    val headline: String? = null,
    val author: String? = null,
    val publishedAt: String? = null,
    val siteName: String? = null,
    val imageUrl: String? = null,
    val description: String? = null,
    val articleBody: String? = null
)

/** 从 `<script type="application/ld+json">` 中读取 Article / NewsArticle / BlogPosting 元数据。 */
internal object JsonLdScanner {
    private val ARTICLE_TYPES = setOf(
        "article", "newsarticle", "blogposting", "techarticle", "scholarlyarticle",
        "reportagenewsarticle", "analysisnewsarticle", "opinionnewsarticle", "liveblogposting",
        "reviewarticle", "socialmediaposting", "howto", "recipe"
    )

    fun scan(document: Document): JsonLdMetadata {
        val objects = ArrayList<Map<String, Any?>>()
        for (script in document.select("script[type=application/ld+json]")) {
            val raw = script.data().ifBlank { script.html() }.trim()
            if (raw.isEmpty()) continue
            val parsed = try {
                MiniJson.parse(raw)
            } catch (e: IllegalArgumentException) {
                // 第三方页面里的 JSON-LD 经常带注释或尾逗号：单个块解析失败不影响 DOM / meta 提取。
                null
            }
            collectObjects(parsed, objects)
        }
        var best: Map<String, Any?>? = null
        var bestRank = -1
        for (candidate in objects) {
            val types = stringValues(candidate["@type"]).map { it.lowercase(Locale.ROOT) }
            val isArticle = types.any { it in ARTICLE_TYPES }
            val isWebPage = types.any { it == "webpage" || it == "itempage" }
            val hasBody = !stringField(candidate["articleBody"]).isNullOrBlank()
            val hasHeadline = !stringField(candidate["headline"]).isNullOrBlank() || !stringField(candidate["name"]).isNullOrBlank()
            if (!isArticle && !isWebPage && !hasBody) continue
            val rank = when {
                isArticle && (hasBody || hasHeadline) -> 30
                isArticle -> 20
                hasBody -> 15
                isWebPage && hasHeadline -> 10
                else -> 5
            }
            if (rank > bestRank) {
                bestRank = rank
                best = candidate
            }
        }
        val chosen = best ?: return JsonLdMetadata()
        return JsonLdMetadata(
            headline = stringField(chosen["headline"]) ?: stringField(chosen["name"]),
            author = extractAuthor(chosen["author"]),
            publishedAt = stringField(chosen["datePublished"]) ?: stringField(chosen["dateModified"]),
            siteName = extractSiteName(chosen),
            imageUrl = extractImage(chosen["image"]),
            description = stringField(chosen["description"]),
            articleBody = stringField(chosen["articleBody"])
        )
    }

    private fun collectObjects(value: Any?, out: MutableList<Map<String, Any?>>) {
        when (value) {
            is Map<*, *> -> {
                val typed = LinkedHashMap<String, Any?>()
                for ((key, item) in value) if (key is String) typed[key] = item
                out.add(typed)
                for (item in typed.values) collectObjects(item, out)
                val graph = typed["@graph"]
                if (graph != null) collectObjects(graph, out)
            }
            is List<*> -> for (item in value) collectObjects(item, out)
        }
    }

    private fun extractAuthor(value: Any?): String? {
        val names = ArrayList<String>()
        fun addAuthor(item: Any?) {
            when (item) {
                is String -> if (item.isNotBlank()) names.add(item.trim())
                is Map<*, *> -> {
                    val name = stringField(item["name"])
                    if (name.isNullOrBlank()) {
                        val given = stringField(item["givenName"])
                        val family = stringField(item["familyName"])
                        val combined = listOfNotNull(given, family).joinToString(" ").trim()
                        if (combined.isNotEmpty()) names.add(combined)
                    } else {
                        names.add(name)
                    }
                }
                is List<*> -> item.forEach(::addAuthor)
            }
        }
        addAuthor(value)
        val distinct = names.filter { it.isNotBlank() }.distinct()
        return distinct.take(3).joinToString(", ").takeIf { it.isNotBlank() }
    }

    private fun extractSiteName(chosen: Map<String, Any?>): String? {
        val publisher = chosen["publisher"]
        if (publisher is Map<*, *>) {
            stringField(publisher["name"])?.let { return it }
        }
        val isPartOf = chosen["isPartOf"]
        if (isPartOf is Map<*, *>) {
            stringField(isPartOf["name"])?.let { return it }
        }
        return null
    }

    private fun extractImage(value: Any?): String? = when (value) {
        is String -> value.takeIf { it.isNotBlank() }
        is Map<*, *> -> stringField(value["url"]) ?: stringField(value["contentUrl"])
        is List<*> -> value.firstNotNullOfOrNull { extractImage(it) }
        else -> null
    }

    private fun stringField(value: Any?): String? = when (value) {
        is String -> value
        is Double -> if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
        else -> null
    }

    private fun stringValues(value: Any?): List<String> = when (value) {
        is String -> listOf(value)
        is List<*> -> value.mapNotNull { it as? String }
        else -> emptyList()
    }
}

/** 页面元数据收集结果（DOM 清洗前先采集）。 */
internal data class PageMeta(
    val ogTitle: String? = null,
    val twitterTitle: String? = null,
    val docTitle: String? = null,
    val siteName: String? = null,
    val metaAuthor: String? = null,
    val metaPublishedAt: String? = null,
    val metaHeroImage: String? = null,
    val metaDescription: String? = null,
    val lang: String? = null,
    val jsonLd: JsonLdMetadata = JsonLdMetadata()
)

/**
 * 网页剪藏正文提取器。
 *
 * 用法：
 * ```kotlin
 * when (val outcome = ArticleExtractor().extract(html, "https://example.com/post/1")) {
 *     is ArticleExtractionResult.Success -> outcome.article.toMarkdown()
 *     is ArticleExtractionResult.Failure -> showError(outcome.reason, outcome.message)
 * }
 * ```
 */
class ArticleExtractor {

    fun extract(
        html: String,
        sourceUrl: String,
        savedAtEpochMillis: Long = System.currentTimeMillis(),
        zoneId: String = ZoneId.systemDefault().id
    ): ArticleExtractionResult {
        val rawUrl = sourceUrl.trim()
        val sourceHttpUrl = rawUrl.toHttpUrlOrNull()
            ?: return ArticleExtractionResult.Failure(WebClipFailureReason.INVALID_URL, "无法解析来源链接：$rawUrl")
        if (sourceHttpUrl.scheme != "http" && sourceHttpUrl.scheme != "https") {
            return ArticleExtractionResult.Failure(
                WebClipFailureReason.UNSUPPORTED_SCHEME,
                "只允许 http/https 来源链接（实际：${sourceHttpUrl.scheme}）"
            )
        }
        if (sourceHttpUrl.username.isNotEmpty() || sourceHttpUrl.password.isNotEmpty()) {
            return ArticleExtractionResult.Failure(WebClipFailureReason.INVALID_URL, "来源链接不能包含用户名或密码")
        }
        val canonicalUrl = ArticleUrls.canonicalSourceUrl(sourceHttpUrl)
            ?: return ArticleExtractionResult.Failure(WebClipFailureReason.INVALID_URL, "来源链接格式无效或超过上限")
        if (html.isBlank()) {
            return ArticleExtractionResult.Failure(WebClipFailureReason.EMPTY_BODY, "网页 HTML 内容为空")
        }
        if (html.length > WebClipLimits.MAX_WEBVIEW_HTML_CHARS) {
            return ArticleExtractionResult.Failure(
                WebClipFailureReason.RESPONSE_TOO_LARGE,
                "网页 HTML 超过 ${WebClipLimits.MAX_WEBVIEW_HTML_CHARS / (1024 * 1024)}M 字符上限，无法提取"
            )
        }

        val document = try {
            Jsoup.parse(html, canonicalUrl)
        } catch (e: RuntimeException) {
            return ArticleExtractionResult.Failure(
                WebClipFailureReason.PARSE_ERROR,
                "解析 HTML 失败：${e.message ?: e.javaClass.simpleName}"
            )
        }
        val effectiveBase = resolveEffectiveBase(document, canonicalUrl)
        document.setBaseUri(effectiveBase)
        document.outputSettings().prettyPrint(false)

        val meta = collectMeta(document, effectiveBase, canonicalUrl)
        val cleanupReport = CleanupReport()
        cleanDocument(document, cleanupReport)

        val contentRootInitial = selectContentRoot(document, meta.jsonLd)
        val hostDomain = canonicalUrl.toHttpUrlOrNull()?.host
            ?.lowercase(Locale.ROOT)?.removePrefix("www.")?.trimEnd('.').orEmpty()
        val siteName = WebClipText.normalizeAndTruncate(
            firstNonBlank(meta.siteName, meta.jsonLd.siteName, hostDomain),
            WebClipLimits.MAX_SITE_NAME_CODE_POINTS
        )

        val contentRoot = contentRootInitial.clone()
        contentRoot.setBaseUri(effectiveBase)
        cleanInsideContent(contentRoot, effectiveBase, cleanupReport)

        val title = resolveTitle(meta, siteName, hostDomain, contentRoot, document) ?: "网页剪藏"
        stripTitleHeading(contentRoot, title)
        normalizeImagesInside(contentRoot, effectiveBase)
        demoteH1(contentRoot)

        val plainText = WebClipText.normalize(contentRoot.text())
        var usedJsonLdBodyFallback = false
        val conversion = if (WebClipText.codePointCount(plainText) >= WebClipLimits.MIN_ARTICLE_TEXT_CODE_POINTS) {
            MarkdownConverter(effectiveBase).convert(contentRoot)
        } else {
            val jsonLdBody = meta.jsonLd.articleBody?.let(::plainTextToMarkdownBlocks)
            if (!jsonLdBody.isNullOrBlank() && WebClipText.codePointCount(jsonLdBody) >= WebClipLimits.MIN_ARTICLE_TEXT_CODE_POINTS) {
                usedJsonLdBodyFallback = true
                MarkdownConversion(markdown = jsonLdBody, images = emptyList())
            } else {
                // 最后再试一次整页 body（清理后）——有些短讯页面正文没有包裹在候选容器里。
                val bodyClone = document.body()?.clone()
                if (bodyClone != null) {
                    bodyClone.setBaseUri(effectiveBase)
                    cleanInsideContent(bodyClone, effectiveBase, cleanupReport)
                    normalizeImagesInside(bodyClone, effectiveBase)
                    demoteH1(bodyClone)
                    val bodyText = WebClipText.normalize(bodyClone.text())
                    if (WebClipText.codePointCount(bodyText) >= WebClipLimits.MIN_ARTICLE_TEXT_CODE_POINTS) {
                        MarkdownConverter(effectiveBase).convert(bodyClone)
                    } else {
                        null
                    }
                } else {
                    null
                }
            }
        } ?: return ArticleExtractionResult.Failure(
            WebClipFailureReason.EXTRACTION_FAILED,
            "未能从网页中识别出有效正文（页面可能需要登录、由 JS 动态渲染，或不是文章页）"
        )

        val bodyPlainText = if (usedJsonLdBodyFallback) {
            WebClipText.normalize(conversion.markdown.replace(Regex("[#*`\\[\\]()>|~\\-]"), " "))
        } else {
            plainText
        }
        val imageList = buildImageList(conversion.images, effectiveBase, meta)
        val heroImageUrl = imageList.firstOrNull { it.isHero }?.url

        val finalTitle = WebClipText.normalizeAndTruncate(title, WebClipLimits.MAX_TITLE_CODE_POINTS) ?: "网页剪藏"
        val authorRaw = resolveAuthor(meta, document, contentRoot)
        val author = authorRaw?.let { WebClipText.normalizeAndTruncate(it, WebClipLimits.MAX_AUTHOR_CODE_POINTS) }
        val publishedAt = resolvePublishedAt(meta, contentRoot, document)
        val excerpt = resolveExcerpt(meta, bodyPlainText)
        val savedAt = SavedAtClock.format(savedAtEpochMillis, zoneId)

        val markdownBody = assembleMarkdownBody(finalTitle, imageList, heroImageUrl, conversion.markdown)
        val truncated = markdownBody.length > WebClipLimits.MAX_MARKDOWN_CHARS
        val safeBody = if (truncated) truncateMarkdownAtBoundary(markdownBody, WebClipLimits.MAX_MARKDOWN_CHARS) else markdownBody
        val characterCount = WebClipText.codePointCount(if (usedJsonLdBodyFallback) bodyPlainText else plainText)
        val readingMinutes = ReadingTime.estimateMinutes(bodyPlainText)

        return ArticleExtractionResult.Success(
            ClippedArticle(
                title = finalTitle,
                author = author,
                sourceUrl = canonicalUrl,
                site = siteName,
                savedAt = savedAt.iso,
                readingMinutes = readingMinutes,
                publishedAt = publishedAt,
                excerpt = excerpt,
                heroImageUrl = heroImageUrl,
                images = imageList,
                markdownBody = safeBody,
                characterCount = characterCount,
                sourceTruncated = truncated,
                source = WebClipSource.NETWORK_FETCH
            )
        )
    }

    // ------------------------------------------------------------------
    // 基础工具
    // ------------------------------------------------------------------

    private class CleanupReport {
        var removedNoiseCount: Int = 0
        var removedTrackingPixels: Int = 0
        var removedHiddenCount: Int = 0
    }

    private fun resolveEffectiveBase(document: Document, sourceUrl: String): String {
        val baseHref = document.selectFirst("base[href]")?.attr("href")?.trim().orEmpty()
        if (baseHref.isEmpty()) return sourceUrl
        return ArticleUrls.cleanHttpUrl(sourceUrl, baseHref) ?: sourceUrl
    }

    private fun collectMeta(document: Document, baseUrl: String, sourceUrl: String): PageMeta {
        val metaMap = LinkedHashMap<String, String>()
        for (meta in document.select("meta")) {
            val content = meta.attr("content").trim()
            if (content.isEmpty()) continue
            for (attribute in listOf("property", "name", "itemprop", "http-equiv")) {
                val key = meta.attr(attribute).trim().lowercase(Locale.ROOT)
                if (key.isNotEmpty() && !metaMap.containsKey(key)) metaMap[key] = content
            }
        }
        val jsonLd = JsonLdScanner.scan(document)
        val heroRaw = firstNonBlank(
            metaMap["og:image"],
            metaMap["og:image:url"],
            metaMap["og:image:secure_url"],
            metaMap["twitter:image"],
            metaMap["twitter:image:src"],
            metaMap["twitter:image:url"],
            document.selectFirst("link[rel=image_src]")?.attr("href"),
            jsonLd.imageUrl
        )
        val publishedRaw = firstNonBlank(
            metaMap["article:published_time"],
            metaMap["og:published_time"],
            metaMap["datepublished"],
            metaMap["pubdate"],
            metaMap["publishdate"],
            metaMap["publish_date"],
            metaMap["date"],
            metaMap["dc.date.issued"],
            metaMap["dcterms.created"],
            metaMap["parsely-pub-date"],
            metaMap["sailthru.date"],
            jsonLd.publishedAt
        )
        val authorRaw = firstNonBlank(
            metaMap["author"],
            metaMap["article:author"]?.takeIf { !looksLikeUrl(it) },
            metaMap["parsely-author"],
            metaMap["sailthru.author"],
            jsonLd.author
        )
        return PageMeta(
            ogTitle = metaMap["og:title"],
            twitterTitle = metaMap["twitter:title"],
            docTitle = document.selectFirst("title")?.text(),
            siteName = firstNonBlank(
                metaMap["og:site_name"],
                metaMap["application-name"],
                metaMap["apple-mobile-web-app-title"],
                metaMap["twitter:site"]?.trimStart('@')
            ),
            metaAuthor = authorRaw,
            metaPublishedAt = publishedRaw,
            metaHeroImage = heroRaw?.let { ArticleUrls.cleanMediaUrl(baseUrl, it) },
            metaDescription = firstNonBlank(
                metaMap["og:description"],
                metaMap["twitter:description"],
                metaMap["description"],
                jsonLd.description
            ),
            lang = document.selectFirst("html[lang]")?.attr("lang")?.trim()?.takeIf { it.isNotEmpty() },
            jsonLd = jsonLd
        )
    }

    private fun firstNonBlank(vararg values: String?): String? {
        for (value in values) {
            val normalized = WebClipText.normalize(value)
            if (normalized.isNotEmpty()) return normalized
        }
        return null
    }

    private fun looksLikeUrl(value: String): Boolean {
        val lower = value.trim().lowercase(Locale.ROOT)
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    // ------------------------------------------------------------------
    // 噪声剥除
    // ------------------------------------------------------------------

    private fun cleanDocument(document: Document, report: CleanupReport) {
        convertAmpImages(document)
        val bodyTextLength = WebClipText.normalize(document.body()?.text()).length
        val snapshot = document.getAllElements().filter {
            it !== document && it !== document.body() && it.tagName().lowercase(Locale.ROOT) != "html"
        }
        for (element in snapshot) {
            if (element.parent() == null) continue
            val tag = element.tagName().lowercase(Locale.ROOT)
            if (tag in REMOVE_TAG_NAMES) {
                if (tag == "input" && element.attr("type").equals("checkbox", ignoreCase = true) && hasAncestorTag(element, "li")) {
                    continue
                }
                element.remove()
                report.removedNoiseCount += 1
                continue
            }
            if (isHiddenElement(element)) {
                element.remove()
                report.removedHiddenCount += 1
                continue
            }
            if (isNoiseElement(element, bodyTextLength)) {
                element.remove()
                report.removedNoiseCount += 1
                continue
            }
            if (hasStrongAdMarker(element)) {
                element.remove()
                report.removedNoiseCount += 1
            }
        }
        removeTrackingPixels(document, report)
        removeEmptyElements(document)
    }

    private fun convertAmpImages(scope: Element) {
        for (ampImg in scope.select("amp-img").toList()) {
            if (ampImg.parent() == null) continue
            val img = Element("img")
            for (attribute in listOf("src", "data-src", "data-original", "srcset", "alt", "width", "height")) {
                val value = ampImg.attr(attribute)
                if (value.isNotBlank()) img.attr(attribute, value)
            }
            ampImg.replaceWith(img)
        }
    }

    private fun isHiddenElement(element: Element): Boolean {
        if (element.hasAttr("hidden")) return true
        val ariaHidden = element.attr("aria-hidden").trim().lowercase(Locale.ROOT)
        if (ariaHidden == "true") return true
        val style = element.attr("style").lowercase(Locale.ROOT).replace(Regex("\\s+"), "")
        return style.contains("display:none") || style.contains("visibility:hidden")
    }

    private fun isNoiseElement(element: Element, bodyTextLength: Int): Boolean {
        val tag = element.tagName().lowercase(Locale.ROOT)
        if (tag == "body" || tag == "html" || tag == "article" || tag == "main") return false
        val role = element.attr("role").trim().lowercase(Locale.ROOT)
        if (role in NOISE_ROLES) return true
        val classId = (element.className() + " " + element.id()).lowercase(Locale.ROOT).trim()
        if (classId.isEmpty()) return false
        if (!NOISE_TOKEN_REGEX.containsMatchIn(classId)) return false
        if (POSITIVE_CLASS_REGEX.containsMatchIn(classId)) return false
        if (element.selectFirst("article, main") != null) return false
        if (element.attr("itemprop").equals("articleBody", ignoreCase = true)) return false
        if (!STRONG_NOISE_REGEX.containsMatchIn(classId) && WRAPPER_HINT_REGEX.containsMatchIn(classId)) {
            return false
        }
        // 极端保守：一个包住整页大半正文、且包含多个段落的容器不因为单个可疑 token 被整体删掉。
        if (bodyTextLength > 0 && element.select("p").size >= 4 &&
            WebClipText.normalize(element.text()).length >= bodyTextLength * 0.6
        ) {
            return false
        }
        return true
    }

    private fun hasStrongAdMarker(element: Element): Boolean {
        val attrs = listOf("data-ad", "data-ad-slot", "data-google-query-id", "data-ad-client", "data-ad-unit")
        if (attrs.any { element.hasAttr(it) }) return true
        val id = element.id().lowercase(Locale.ROOT)
        return id.startsWith("google_ads_iframe") || id.startsWith("div-gpt-ad") || id.contains("adsbygoogle")
    }

    private fun removeTrackingPixels(scope: Element, report: CleanupReport) {
        for (img in scope.select("img").toList()) {
            if (img.parent() == null) continue
            val width = parseDimension(img.attr("width"), img.attr("style"), "width")
            val height = parseDimension(img.attr("height"), img.attr("style"), "height")
            val isTiny = (width != null && width <= 2) || (height != null && height <= 2)
            val src = firstNonBlank(
                img.attr("data-src"), img.attr("data-original"), img.attr("src")
            ).orEmpty()
            val resolved = ArticleUrls.cleanHttpUrl(img.baseUri().ifBlank { "https://invalid.local/" }, src)
            val tracking = resolved != null && ArticleUrls.isTrackingPixelUrl(resolved)
            if (isTiny || tracking) {
                img.remove()
                report.removedTrackingPixels += 1
            }
        }
    }

    private fun parseDimension(attrValue: String, styleValue: String, property: String): Double? {
        val attr = attrValue.trim().removeSuffix("px").toDoubleOrNull()
        if (attr != null) return attr
        val match = Regex("(?:^|;)\\s*$property\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)\\s*px", RegexOption.IGNORE_CASE)
            .find(styleValue) ?: return null
        return match.groupValues[1].toDoubleOrNull()
    }

    private fun removeEmptyElements(scope: Element) {
        val candidates = scope.getAllElements()
            .filter { it !== scope && it.tagName().lowercase(Locale.ROOT) in EMPTY_REMOVABLE_TAGS }
            .reversed()
        for (element in candidates) {
            if (element.parent() == null) continue
            if (element.text().isNotBlank()) continue
            if (element.selectFirst("img, pre, table, hr, video, audio, canvas, svg, iframe, input[type=checkbox]") != null) continue
            element.remove()
        }
    }

    private fun hasAncestorTag(element: Element, tagName: String): Boolean {
        var current = element.parent()
        while (current != null) {
            if (current.tagName().equals(tagName, ignoreCase = true)) return true
            current = current.parent()
        }
        return false
    }

    // ------------------------------------------------------------------
    // 正文打分与容器内二次清洗
    // ------------------------------------------------------------------

    private fun selectContentRoot(document: Document, jsonLd: JsonLdMetadata): Element {
        val body = document.body() ?: document
        val scores = LinkedHashMap<Element, Double>()
        fun addScore(element: Element?, value: Double) {
            if (element == null) return
            val tag = element.tagName().lowercase(Locale.ROOT)
            if (tag == "body" || tag == "html") return
            scores[element] = (scores[element] ?: 0.0) + value
        }
        val paragraphLike = body.select("p, pre, blockquote, td")
        for (node in paragraphLike) {
            val text = WebClipText.normalize(node.text())
            val length = text.length
            if (length < 20) continue
            val commas = text.count { it == ',' || it == '，' || it == '、' || it == ';' || it == '；' }
            val score = 1.0 + minOf(length / 100.0, 3.0) + minOf(commas, 5)
            val parent = node.parent()
            addScore(parent, score)
            addScore(parent?.parent(), score / 2.0)
        }
        val candidates = LinkedHashSet<Element>()
        candidates.addAll(scores.keys)
        for (selector in listOf("article", "main", "[role=main]", "[itemprop=articleBody]", "div", "section")) {
            for (element in body.select(selector)) {
                if (element !== body) candidates.add(element)
            }
        }
        val scored = ArrayList<Pair<Element, Double>>(candidates.size)
        for (element in candidates) {
            if (element.parent() == null) continue
            val text = WebClipText.normalize(element.text())
            val textLength = text.length
            if (textLength < 60) continue
            var score = scores[element] ?: 0.0
            val tag = element.tagName().lowercase(Locale.ROOT)
            val idClass = (element.className() + " " + element.id()).lowercase(Locale.ROOT)
            when (tag) {
                "article" -> score += 25.0
                "main" -> score += 20.0
                "section" -> score += 1.0
            }
            if (element.attr("itemprop").equals("articleBody", ignoreCase = true)) score += 50.0
            if (element.attr("role").equals("main", ignoreCase = true)) score += 20.0
            if (POSITIVE_CLASS_REGEX.containsMatchIn(idClass)) score += 20.0
            if (NOISE_TOKEN_REGEX.containsMatchIn(idClass) && !POSITIVE_CLASS_REGEX.containsMatchIn(idClass)) score -= 25.0
            val linkTextLength = element.select("a").sumOf { WebClipText.normalize(it.text()).length }
            val linkDensity = if (textLength == 0) 0.0 else linkTextLength.toDouble() / textLength.toDouble()
            if (linkDensity > 0.5) score *= (1.0 - linkDensity).coerceAtLeast(0.05)
            if (linkDensity > 0.75 && textLength < 500) score -= 30.0
            score += minOf(textLength / 500.0, 10.0)
            scored.add(element to score)
        }
        if (scored.isEmpty()) return body
        scored.sortWith(
            compareByDescending<Pair<Element, Double>> { it.second }
                .thenByDescending { WebClipText.normalize(it.first.text()).length }
        )
        var best = scored.first().first
        // 结构容器提升：正文常被拆成多个 <section>，依次向上提升到 <article>/<main>/[itemprop=articleBody]。
        var current = best
        repeat(4) {
            val parent = current.parent() ?: return@repeat
            val parentTag = parent.tagName().lowercase(Locale.ROOT)
            if (parentTag == "body" || parentTag == "html") return@repeat
            val currentLength = WebClipText.normalize(current.text()).length
            val parentLength = WebClipText.normalize(parent.text()).length
            if (currentLength <= 0 || parentLength <= 0) return@repeat
            val parentIdClass = (parent.className() + " " + parent.id()).lowercase(Locale.ROOT)
            val isStructural = parentTag == "article" || parentTag == "main" ||
                parent.attr("itemprop").equals("articleBody", ignoreCase = true) ||
                parent.attr("role").equals("main", ignoreCase = true) ||
                POSITIVE_CLASS_REGEX.containsMatchIn(parentIdClass)
            if (!isStructural) return@repeat
            val maxGrowth = if (parentTag == "article" || parentTag == "main" ||
                parent.attr("itemprop").equals("articleBody", ignoreCase = true)
            ) 12.0 else 3.0
            if (parentLength > currentLength * maxGrowth) return@repeat
            val linkTextLength = parent.select("a").sumOf { WebClipText.normalize(it.text()).length }
            val linkDensity = linkTextLength.toDouble() / parentLength.toDouble()
            if (linkDensity > 0.4) return@repeat
            current = parent
            if (WebClipText.normalize(current.text()).length >= WebClipText.normalize(best.text()).length) {
                best = current
            }
        }
        return best
    }

    private fun cleanInsideContent(contentRoot: Element, baseUrl: String, report: CleanupReport) {
        contentRoot.setBaseUri(baseUrl)
        convertAmpImages(contentRoot)
        val snapshot = contentRoot.getAllElements().filter { it !== contentRoot }
        for (element in snapshot) {
            if (element.parent() == null) continue
            val tag = element.tagName().lowercase(Locale.ROOT)
            if (tag in REMOVE_TAG_NAMES) {
                if (tag == "input" && element.attr("type").equals("checkbox", ignoreCase = true) && hasAncestorTag(element, "li")) {
                    continue
                }
                element.remove()
                report.removedNoiseCount += 1
                continue
            }
            if (isHiddenElement(element)) {
                element.remove()
                report.removedHiddenCount += 1
                continue
            }
            if (isNoiseElement(element, 0)) {
                element.remove()
                report.removedNoiseCount += 1
                continue
            }
        }
        // 二次去掉高链接密度的残留区块（分享条 / 标签云 / 相关推荐 / 面包屑）。
        for (element in contentRoot.select("div, section, ul, ol, p, span").toList()) {
            if (element.parent() == null) continue
            if (element === contentRoot) continue
            val text = WebClipText.normalize(element.text())
            if (text.isEmpty() || text.length > 400) continue
            if (element.selectFirst("img, pre, table, h1, h2, h3, h4") != null) continue
            val linkTextLength = element.select("a").sumOf { WebClipText.normalize(it.text()).length }
            if (linkTextLength > 0 && linkTextLength.toDouble() / text.length.toDouble() >= 0.85) {
                element.remove()
                report.removedNoiseCount += 1
            }
        }
        removeTrackingPixels(contentRoot, report)
        removeEmptyElements(contentRoot)
    }

    private fun normalizeImagesInside(contentRoot: Element, baseUrl: String) {
        for (img in contentRoot.select("img").toList()) {
            val resolved = resolveImageSource(img, baseUrl)
            if (resolved == null) {
                img.remove()
                continue
            }
            img.attr("src", resolved)
            for (attribute in LAZY_IMAGE_ATTRIBUTES + "srcset") img.removeAttr(attribute)
        }
    }

    private fun resolveImageSource(img: Element, baseUrl: String): String? {
        val width = parseDimension(img.attr("width"), img.attr("style"), "width")
        val height = parseDimension(img.attr("height"), img.attr("style"), "height")
        if ((width != null && width <= 2) || (height != null && height <= 2)) return null
        val lazyAttributes = listOf(
            "data-src", "data-original", "data-lazy-src", "data-actualsrc", "data-original-src",
            "data-url", "data-image", "data-echo", "data-lazyload", "data-lazy"
        )
        for (attribute in lazyAttributes) {
            val raw = img.attr(attribute).trim()
            if (isUsableImageCandidate(raw)) {
                val cleaned = ArticleUrls.cleanMediaUrl(baseUrl, raw)
                if (cleaned != null) return cleaned
            }
        }
        val srcRaw = img.attr("src").trim()
        if (isUsableImageCandidate(srcRaw)) {
            val cleaned = ArticleUrls.cleanMediaUrl(baseUrl, srcRaw)
            if (cleaned != null) return cleaned
        }
        for (attribute in listOf("data-srcset", "srcset")) {
            val best = pickSrcsetUrl(img.attr(attribute))
            if (isUsableImageCandidate(best)) {
                val cleaned = ArticleUrls.cleanMediaUrl(baseUrl, best)
                if (cleaned != null) return cleaned
            }
        }
        return null
    }

    private fun isUsableImageCandidate(raw: String?): Boolean {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.length > WebClipLimits.MAX_URL_LENGTH) return false
        val lower = value.lowercase(Locale.ROOT)
        if (lower.startsWith("data:") || lower.startsWith("javascript:") || lower.startsWith("about:") ||
            lower.startsWith("blob:") || lower.startsWith("file:")
        ) {
            return false
        }
        if (PLACEHOLDER_IMAGE_REGEX.containsMatchIn(lower)) return false
        return true
    }

    private fun pickSrcsetUrl(srcset: String?): String? {
        val raw = srcset?.trim().orEmpty()
        if (raw.isEmpty()) return null
        var bestUrl: String? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (entry in raw.split(',')) {
            val tokens = entry.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (tokens.isEmpty()) continue
            val url = tokens[0]
            val descriptor = tokens.getOrNull(1)?.lowercase(Locale.ROOT).orEmpty()
            val score = when {
                descriptor.endsWith("w") -> descriptor.dropLast(1).toDoubleOrNull() ?: 0.0
                descriptor.endsWith("x") -> (descriptor.dropLast(1).toDoubleOrNull() ?: 1.0) * 1000.0
                else -> 0.0
            }
            if (score > bestScore) {
                bestScore = score
                bestUrl = url
            }
        }
        return bestUrl
    }

    // ------------------------------------------------------------------
    // 标题 / 作者 / 时间 / 摘要 / 图片
    // ------------------------------------------------------------------

    private fun resolveTitle(
        meta: PageMeta,
        siteName: String?,
        hostDomain: String,
        contentRoot: Element,
        document: Document
    ): String? {
        val contentH1 = contentRoot.select("h1").firstOrNull()?.text()
            ?: if (contentRoot.tagName().equals("h1", ignoreCase = true)) contentRoot.text() else null
        val cleanedContentH1 = WebClipText.normalize(contentH1)
        val ogTitle = stripSiteSuffix(meta.ogTitle, siteName, hostDomain)
        val twitterTitle = stripSiteSuffix(meta.twitterTitle, siteName, hostDomain)
        val jsonLdTitle = stripSiteSuffix(meta.jsonLd.headline, siteName, hostDomain)
        val docTitle = cleanDocumentTitle(meta.docTitle, siteName, hostDomain)
        val firstH1 = documentFirstH1(document)
        val candidates = listOf(
            cleanedContentH1.takeIf(::isPlausibleTitle),
            ogTitle?.takeIf(::isPlausibleTitle),
            jsonLdTitle?.takeIf(::isPlausibleTitle),
            twitterTitle?.takeIf(::isPlausibleTitle),
            docTitle?.takeIf(::isPlausibleTitle),
            firstH1?.takeIf(::isPlausibleTitle),
            siteName?.takeIf(::isPlausibleTitle),
            hostDomain.takeIf(::isPlausibleTitle)
        )
        return candidates.firstOrNull { it != null }
    }

    private fun documentFirstH1(document: Document): String? {
        val h1 = document.select("h1").firstOrNull() ?: return null
        return WebClipText.normalize(h1.text())
    }

    private fun isPlausibleTitle(raw: String?): Boolean {
        val value = WebClipText.normalize(raw)
        if (value.length < 2) return false
        val lower = value.lowercase(Locale.ROOT)
        if (lower in GENERIC_TITLES) return false
        if (lower.startsWith("http://") || lower.startsWith("https://")) return false
        return true
    }

    private fun stripSiteSuffix(raw: String?, siteName: String?, hostDomain: String): String? {
        val normalized = WebClipText.normalize(raw)
        if (normalized.isEmpty()) return null
        val suffixes = listOfNotNull(siteName, hostDomain).map { WebClipText.normalize(it).lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
        if (suffixes.isEmpty()) return normalized
        val lower = normalized.lowercase(Locale.ROOT)
        for (suffix in suffixes) {
            for (separator in listOf(" - ", " — ", " – ", " | ", "｜", " _ ", " · ", "•")) {
                val tail = separator + suffix
                if (lower.endsWith(tail) && normalized.length > tail.length + 1) {
                    return normalized.substring(0, normalized.length - tail.length).trim()
                }
            }
            if (lower.endsWith("_$suffix") && normalized.length > suffix.length + 1) {
                return normalized.substring(0, normalized.length - suffix.length - 1).trim()
            }
        }
        return normalized
    }

    private fun cleanDocumentTitle(raw: String?, siteName: String?, hostDomain: String): String? {
        val normalized = WebClipText.normalize(raw)
        if (normalized.isEmpty()) return null
        val parts = normalized.split(Regex("\\s*[|｜—–\\-_:：·•]\\s+|\\s*_\\s*"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.size <= 1) return normalized
        val siteLower = siteName?.lowercase(Locale.ROOT)
        val domainLower = hostDomain.lowercase(Locale.ROOT)
        val filtered = parts.filter { part ->
            val lower = part.lowercase(Locale.ROOT)
            lower != siteLower && lower != domainLower && lower != "首页" && lower != "home" && lower != "主页"
        }
        val pool = if (filtered.isEmpty()) parts else filtered
        return pool.maxByOrNull { WebClipText.codePointCount(it) } ?: normalized
    }

    private fun stripTitleHeading(contentRoot: Element, title: String) {
        val normalizedTitle = normalizeForCompare(title)
        // Readability 输出的正文常把文章标题改写成开头的 <h2>，所以 h1 / h2 都要检查。
        val heading = contentRoot.select("h1, h2").firstOrNull() ?: return
        val headingText = normalizeForCompare(heading.text())
        val shouldRemove = headingText.isNotEmpty() && (
            headingText == normalizedTitle ||
                (headingText.length >= 4 && normalizedTitle.length >= 4 && (normalizedTitle.contains(headingText) || headingText.contains(normalizedTitle)))
            )
        if (shouldRemove) heading.remove()
    }

    private fun normalizeForCompare(raw: String): String =
        WebClipText.normalize(raw).lowercase(Locale.ROOT).replace(Regex("[\\s\\p{Punct}，。！？：；、“”‘’（）【】《》]+"), "")

    private fun demoteH1(contentRoot: Element) {
        for (h1 in contentRoot.select("h1").toList()) h1.tagName("h2")
        if (contentRoot.tagName().equals("h1", ignoreCase = true)) contentRoot.tagName("h2")
    }

    private fun resolveAuthor(meta: PageMeta, document: Document, contentRoot: Element): String? {
        val candidates = ArrayList<String?>()
        candidates.add(meta.metaAuthor)
        candidates.add(meta.jsonLd.author)
        candidates.add(findDomByline(contentRoot))
        candidates.add(findDomByline(document))
        for (candidate in candidates) {
            val cleaned = cleanAuthor(candidate) ?: continue
            return cleaned
        }
        return null
    }

    private fun findDomByline(scope: Element): String? {
        val selectors = listOf(
            "[rel=author]", "[itemprop=author] [itemprop=name]", "[itemprop=author]",
            "[class*=byline]", "[class*=author-name]", "[class*=authorName]", "[class*=article-author]",
            "[class*=writer]", ".author", ".byline"
        )
        for (selector in selectors) {
            val elements = try {
                scope.select(selector)
            } catch (e: RuntimeException) {
                // 极少数畸形 DOM 让选择器异常：跳到下一个选择器，不影响主流程。
                continue
            }
            for (element in elements.take(4)) {
                val text = WebClipText.normalize(element.text())
                if (text.isNotEmpty() && text.length <= WebClipLimits.MAX_AUTHOR_CODE_POINTS * 2) {
                    return text
                }
            }
        }
        return null
    }

    private fun cleanAuthor(raw: String?): String? {
        var value = WebClipText.normalize(raw)
        if (value.isEmpty()) return null
        if (looksLikeUrl(value)) return null
        value = value.replace(AUTHOR_PREFIX_REGEX, "").trim()
        value = value.substringBefore('|').substringBefore('｜').substringBefore('·').substringBefore('•').trim()
        if (value.isEmpty()) return null
        if (DATE_LIKE_REGEX.containsMatchIn(value) && WebClipText.codePointCount(value) <= 24) return null
        if (value.any { it.isISOControl() }) return null
        val truncated = WebClipText.truncate(value, WebClipLimits.MAX_AUTHOR_CODE_POINTS)
        return truncated.ifEmpty { null }
    }

    private fun resolvePublishedAt(meta: PageMeta, contentRoot: Element, document: Document): String? {
        val raw = firstNonBlank(
            meta.metaPublishedAt,
            meta.jsonLd.publishedAt,
            findTimeElement(contentRoot),
            findTimeElement(document)
        ) ?: return null
        return normalizePublishedTime(raw)
    }

    private fun findTimeElement(scope: Element): String? {
        for (time in scope.select("time").take(6)) {
            val datetime = time.attr("datetime").trim()
            val candidate = if (datetime.isNotEmpty() && DATE_HINT_REGEX.containsMatchIn(datetime)) datetime else time.text()
            if (DATE_HINT_REGEX.containsMatchIn(candidate)) return WebClipText.normalize(candidate)
        }
        return null
    }

    private fun normalizePublishedTime(raw: String): String {
        val text = WebClipText.normalize(raw)
        if (text.isEmpty()) return ""
        val parsedIso = try {
            OffsetDateTime.parse(text).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        } catch (e: DateTimeParseException) {
            null
        }
        if (parsedIso != null) return parsedIso
        val parsedInstant = try {
            Instant.parse(text).toString()
        } catch (e: DateTimeParseException) {
            null
        }
        if (parsedInstant != null) return parsedInstant
        val parsedLocal = try {
            LocalDateTime.parse(text).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        } catch (e: DateTimeParseException) {
            null
        }
        if (parsedLocal != null) return parsedLocal
        val parsedDate = try {
            LocalDate.parse(text).toString()
        } catch (e: DateTimeParseException) {
            null
        }
        if (parsedDate != null) return parsedDate
        val match = DATE_HINT_REGEX.find(text)
        if (match != null) {
            val groups = match.groupValues
            val year = groups[1]
            val month = groups[2].padStart(2, '0')
            val day = groups[3].padStart(2, '0')
            val hour = groups.getOrNull(4).orEmpty()
            val minute = groups.getOrNull(5).orEmpty()
            return if (hour.isNotEmpty()) {
                "${year}-${month}-${day}T${hour.padStart(2, '0')}:${minute.ifEmpty { "00" }.padStart(2, '0')}:00"
            } else {
                "${year}-${month}-${day}"
            }
        }
        return WebClipText.truncate(text, 64)
    }

    private fun resolveExcerpt(meta: PageMeta, plainText: String): String? {
        val fromMeta = WebClipText.normalizeAndTruncate(meta.metaDescription, WebClipLimits.MAX_EXCERPT_CODE_POINTS)
        if (!fromMeta.isNullOrBlank()) return fromMeta
        val normalized = WebClipText.normalize(plainText)
        if (normalized.isEmpty()) return null
        return WebClipText.normalizeAndTruncate(WebClipText.truncate(normalized, 160), WebClipLimits.MAX_EXCERPT_CODE_POINTS)
    }

    private fun buildImageList(
        contentImages: List<ArticleImage>,
        baseUrl: String,
        meta: PageMeta
    ): List<ArticleImage> {
        val result = ArrayList<ArticleImage>()
        val seen = LinkedHashSet<String>()
        val metaHero = meta.metaHeroImage?.let { ArticleUrls.cleanMediaUrl(baseUrl, it) }
        var heroUrl: String? = metaHero
        if (heroUrl == null) {
            heroUrl = contentImages.firstOrNull()?.url
        }
        if (heroUrl != null && seen.add(heroUrl) && result.size < WebClipLimits.MAX_IMAGE_COUNT) {
            val existing = contentImages.firstOrNull { it.url == heroUrl }
            result.add(
                ArticleImage(
                    url = heroUrl,
                    alt = existing?.alt ?: "头图",
                    caption = existing?.caption,
                    isHero = true
                )
            )
        }
        for (image in contentImages) {
            if (result.size >= WebClipLimits.MAX_IMAGE_COUNT) break
            if (!seen.add(image.url)) continue
            result.add(image.copy(isHero = false))
        }
        return result
    }

    private fun assembleMarkdownBody(
        title: String,
        images: List<ArticleImage>,
        heroImageUrl: String?,
        convertedBody: String
    ): String {
        val builder = StringBuilder()
        builder.append("# ").append(escapeHeadingText(title)).append("\n\n")
        val hero = images.firstOrNull { it.isHero }
        if (hero != null && hero.url == heroImageUrl) {
            val heroInline = "![${escapeImageAlt(hero.alt.ifBlank { "头图" })}](${formatMarkdownDestination(hero.url)})"
            // 只有当头图尚未出现在正文里（通过检查转换结果是否已包含该 URL）时，才置顶补一行。
            if (!convertedBody.contains(hero.url)) {
                builder.append(heroInline).append("\n\n")
            }
        }
        val trimmed = convertedBody.trim()
        if (trimmed.isNotEmpty()) builder.append(trimmed).append('\n')
        return builder.toString().trimEnd() + "\n"
    }

    private fun escapeHeadingText(raw: String): String =
        WebClipText.normalize(raw).replace("#", "\\#").replace("\n", " ")

    private fun truncateMarkdownAtBoundary(markdown: String, maxChars: Int): String {
        if (markdown.length <= maxChars) return markdown
        val cut = markdown.lastIndexOf('\n', maxChars).let { if (it > maxChars / 2) it else maxChars }
        return markdown.substring(0, cut).trimEnd() + "\n\n> （文章过长，已按离线阅读上限截断）\n"
    }

    private fun escapePlainInline(raw: String): String {
        if (raw.isEmpty()) return ""
        val builder = StringBuilder(raw.length + 8)
        for (ch in raw) {
            when (ch) {
                '\\', '*', '_', '`', '[', ']', '<', '>' -> builder.append('\\').append(ch)
                else -> builder.append(ch)
            }
        }
        return builder.toString()
    }

    private fun escapePlainBlockStart(text: String): String {
        if (text.isEmpty()) return text
        val first = text[0]
        return if (first == '#' || first == '-' || first == '+' || first == '=' || first == '|') {
            "\\$text"
        } else {
            val ordered = Regex("^(\\d+)\\.").find(text)
            if (ordered != null) {
                val number = ordered.groupValues[1]
                number + "\\." + text.substring(number.length + 1)
            } else {
                text
            }
        }
    }

    private fun plainTextToMarkdownBlocks(raw: String): String? {
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (normalized.isEmpty()) return null
        val paragraphs = normalized.split(Regex("\\n\\s*\\n")).flatMap { block ->
            val lines = block.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size <= 1) listOf(lines.joinToString(" ")) else lines
        }.map { escapePlainInline(WebClipText.normalize(it)) }.filter { it.isNotEmpty() }
        if (paragraphs.isEmpty()) return null
        return paragraphs.joinToString("\n\n") { escapePlainBlockStart(it) }
    }

    private fun escapeImageAlt(raw: String): String =
        WebClipText.normalize(raw)
            .replace("\\", "\\\\")
            .replace("]", "\\]")
            .replace("[", "\\[")

    private fun formatMarkdownDestination(url: String): String =
        if (url.any { it == '(' || it == ')' || it == '<' || it == '>' || it.isWhitespace() }) "<$url>" else url

    private companion object {
        val REMOVE_TAG_NAMES = setOf(
            "script", "style", "noscript", "template", "iframe", "frame", "frameset", "object", "embed",
            "applet", "form", "input", "button", "select", "textarea", "option", "optgroup", "svg", "canvas",
            "video", "audio", "source", "track", "map", "area", "link", "meta", "base", "dialog", "title",
            "amp-ad", "amp-embed", "amp-sticky-ad", "amp-auto-ads"
        )

        val NOISE_ROLES = setOf(
            "navigation", "banner", "contentinfo", "complementary", "search", "menu", "menubar",
            "toolbar", "dialog", "alertdialog", "marquee"
        )

        val NOISE_TOKEN_REGEX = Regex(
            "(?:^|[\\s_-])(?:" +
                "ad|ads|adv|advert(?:isement|ising|orial)?|adsbygoogle|adbox|adwrap|ad-slot|ad-unit|ad-container|" +
                "sponsor(?:ed|ship)?|promo(?:ted|tion)?|banner|coupon|" +
                "popup|modal|overlay-mask|lightbox|cookie|consent|gdpr|ccpa|" +
                "newsletter|subscribe|subscription|paywall|" +
                "share|sharing|social|socials|sns|follow|" +
                "comment|comments|commentlist|disqus|reply|respond|" +
                "related|relate|recommend(?:ed|ation)?|trending|popular|hot-list|read-more|more-stories|" +
                "sidebar|widget|breadcrumb(?:s)?|pagination|pager|paging|toolbar|navbar|navigation|nav|menu|" +
                "footer|site-footer|masthead|" +
                "outbrain|taboola|mgid|dable|" +
                "qrcode|download-app|app-download|livechat|chat-widget|" +
                "author-bio|about-author|tags|tag-list|post-tags" +
                ")(?:$|[\\s_-])"
        )

        val STRONG_NOISE_REGEX = Regex(
            "(?:" +
                "ad|ads|advert|adsbygoogle|ad-slot|ad-unit|ad-container|sponsor|promo|" +
                "comment|comments|disqus|related|recommend|share|sharing|social|" +
                "newsletter|subscribe|cookie|consent|popup|modal|widget|outbrain|taboola|mgid|dable|" +
                "banner|paywall|coupon" +
                ")"
        )

        val WRAPPER_HINT_REGEX = Regex("(?:^|[\\s_-])(?:layout|wrapper|container|shell|page|site|root|app|has|with|main)(?:$|[\\s_-])")

        val POSITIVE_CLASS_REGEX = Regex(
            "(?:^|[\\s_-])(?:" +
                "article|post|entry|content|contents|main|story|prose|markdown|rich_media|richmedia|" +
                "articlebody|article-body|post-content|entry-content|blog-post|post-body|detail|text-body|body-text" +
                ")(?:$|[\\s_-])"
        )

        val EMPTY_REMOVABLE_TAGS = setOf(
            "p", "div", "section", "span", "li", "ul", "ol", "blockquote", "figure", "figcaption",
            "h1", "h2", "h3", "h4", "h5", "h6", "td", "th", "tr", "tbody", "thead", "table", "article",
            "main", "header", "footer", "aside", "nav", "dl", "dt", "dd", "em", "strong", "b", "i", "a"
        )

        val LAZY_IMAGE_ATTRIBUTES = listOf(
            "data-src", "data-original", "data-lazy-src", "data-actualsrc", "data-original-src",
            "data-url", "data-image", "data-echo", "data-lazyload", "data-lazy", "data-srcset"
        )

        val PLACEHOLDER_IMAGE_REGEX = Regex(
            "(?:^|[/_.-])(?:blank|spacer|pixel|transparent|placeholder|loading|grey|gray|empty)(?:[/_.-]|$)"
        )

        val AUTHOR_PREFIX_REGEX = Regex(
            "^(?i)(?:(?:by|written\\s+by|posted\\s+by|author)\\s*[:：]?\\s*|" +
                "(?:作者|撰文)\\s*[:：]?\\s*|" +
                "(?:文|图|编辑|责编|来源)\\s*[/|:：]\\s*)"
        )

        val DATE_LIKE_REGEX = Regex("\\d{4}\\s*[-/.年]\\s*\\d{1,2}\\s*[-/.月]\\s*\\d{1,2}")

        val DATE_HINT_REGEX = Regex("(\\d{4})\\s*[-/.年]\\s*(\\d{1,2})\\s*[-/.月]\\s*(\\d{1,2})日?(?:[T\\s]+(\\d{1,2})[:：时](\\d{1,2})?)?")

        val GENERIC_TITLES = setOf(
            "home", "首页", "主页", "index", "untitled", "无标题", "网页", "article", "文章"
        )
    }
}

/** 一次 Markdown 转换的产物。 */
private data class MarkdownConversion(
    val markdown: String,
    val images: List<ArticleImage>
)

/**
 * 干净 HTML → Markdown 转换器。
 * 只处理已经过正文提取与噪声剥除的 [contentRoot]，但依然假设输入可被恶意构造。
 */
private class MarkdownConverter(
    private val baseUrl: String,
    private val maxImages: Int = WebClipLimits.MAX_IMAGE_COUNT
) {
    private val imagesByUrl = LinkedHashMap<String, ArticleImage>()

    fun convert(root: Element): MarkdownConversion {
        val rootTag = root.tagName().lowercase(Locale.ROOT)
        val blocks = if (rootTag in TRANSPARENT_CONTAINERS) {
            convertNodes(root.childNodes())
        } else {
            convertBlockElement(root)
        }
        val merged = blocks.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
        val cleaned = cleanupMarkdown(merged)
        return MarkdownConversion(cleaned, imagesByUrl.values.toList())
    }

    private fun convertNodes(nodes: List<Node>): List<String> {
        val blocks = ArrayList<String>()
        val inlineBuffer = StringBuilder()
        fun flushInline() {
            if (inlineBuffer.isEmpty()) return
            val raw = inlineBuffer.toString()
            inlineBuffer.setLength(0)
            val paragraph = finishParagraph(raw)
            if (paragraph.isNotEmpty()) blocks.add(escapeBlockStart(paragraph))
        }
        for (node in nodes) {
            when (node) {
                is TextNode -> {
                    val text = normalizeTextNode(node.wholeText)
                    if (text.isNotEmpty()) inlineBuffer.append(escapeInlineText(text))
                }
                is Element -> {
                    val tag = node.tagName().lowercase(Locale.ROOT)
                    if (tag in BLOCK_TAGS) {
                        flushInline()
                        when (tag) {
                            "figure" -> blocks.addAll(convertFigure(node))
                            "figcaption" -> {
                                val text = finishParagraph(inlineChildren(node))
                                if (text.isNotEmpty()) blocks.add("*${escapeInlineText(text)}*")
                            }
                            else -> blocks.addAll(convertBlockElement(node))
                        }
                    } else {
                        val inline = inlineNode(node)
                        if (inline.isNotEmpty()) inlineBuffer.append(inline)
                    }
                }
                else -> Unit // Comment / DataNode / DocumentType：直接忽略
            }
        }
        flushInline()
        return blocks
    }

    private fun convertBlockElement(element: Element): List<String> {
        val tag = element.tagName().lowercase(Locale.ROOT)
        return when (tag) {
            "p" -> {
                val text = finishParagraph(inlineChildren(element))
                if (text.isEmpty()) emptyList() else listOf(escapeBlockStart(text))
            }
            "h1", "h2", "h3", "h4", "h5", "h6" -> convertHeading(element)
            "blockquote" -> convertBlockquote(element)
            "pre" -> convertPre(element)
            "ul", "ol" -> convertList(element, "").takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList()
            "table" -> convertTable(element)
            "figure" -> convertFigure(element)
            "figcaption" -> {
                val text = finishParagraph(inlineChildren(element))
                if (text.isEmpty()) emptyList() else listOf("*${escapeInlineText(text)}*")
            }
            "hr" -> listOf("---")
            "dl" -> convertDefinitionList(element)
            "div", "section", "article", "main", "header", "hgroup", "details", "summary",
            "center", "fieldset", "address", "td", "th", "body", "html", "li" -> convertNodes(element.childNodes())
            "br" -> emptyList()
            else -> {
                val inline = finishParagraph(inlineChildren(element))
                if (inline.isNotEmpty()) {
                    listOf(escapeBlockStart(inline))
                } else {
                    convertNodes(element.childNodes())
                }
            }
        }
    }

    private fun convertHeading(element: Element): List<String> {
        val rawLevel = element.tagName().lowercase(Locale.ROOT).removePrefix("h").toIntOrNull() ?: 2
        val level = rawLevel.coerceIn(1, 6).coerceAtLeast(2) // 唯一 H1 留给文章标题
        val text = finishParagraph(inlineChildren(element)).replace("\n", " ").trim()
        if (text.isEmpty()) return emptyList()
        return listOf("#".repeat(level) + " " + text)
    }

    private fun convertBlockquote(element: Element): List<String> {
        val inner = convertNodes(element.childNodes())
        if (inner.isEmpty()) return emptyList()
        val quoted = inner.joinToString("\n\n").split('\n').joinToString("\n") { line ->
            if (line.isEmpty()) ">" else "> $line"
        }
        return listOf(quoted)
    }

    private fun convertPre(element: Element): List<String> {
        val codeElement = element.selectFirst("code")
        val source = codeElement ?: element
        var code = preformattedText(source).replace("\r\n", "\n").replace('\r', '\n')
        code = code.trimStart('\n').trimEnd('\n', ' ', '\t')
        if (code.isBlank()) return emptyList()
        val classHints = listOf(
            codeElement?.className().orEmpty(),
            element.className(),
            element.attr("data-lang"),
            element.attr("data-language"),
            codeElement?.attr("data-lang").orEmpty()
        ).joinToString(" ")
        val language = detectCodeLanguage(classHints)
        val longestBacktickRun = Regex("`+").findAll(code).maxOfOrNull { it.value.length } ?: 0
        val fence = "`".repeat(maxOf(3, longestBacktickRun + 1))
        return listOf(buildString {
            append(fence).append(language).append('\n')
            append(code).append('\n')
            append(fence)
        })
    }

    /** 读取 `<pre>` 原文：保留空白，块级 `<br>` 转成换行，避免语法高亮 span 打乱缩进。 */
    private fun preformattedText(node: Node): String = when (node) {
        is TextNode -> node.wholeText
        is Element -> if (node.tagName().equals("br", ignoreCase = true)) {
            "\n"
        } else {
            buildString { for (child in node.childNodes()) append(preformattedText(child)) }
        }
        else -> ""
    }

    private fun detectCodeLanguage(hints: String): String {
        if (hints.isBlank()) return ""
        val patterns = listOf(
            Regex("(?:^|\\s)(?:language|lang)-([A-Za-z0-9_+#.-]{1,24})", RegexOption.IGNORE_CASE),
            Regex("(?:^|\\s)highlight-(?:source-)?([A-Za-z0-9_+#.-]{1,24})", RegexOption.IGNORE_CASE),
            Regex("(?:^|\\s)brush:\\s*([A-Za-z0-9_+#.-]{1,24})", RegexOption.IGNORE_CASE),
            Regex("(?:^|\\s)(?:data-lang|data-language)[=:\\s]+([A-Za-z0-9_+#.-]{1,24})", RegexOption.IGNORE_CASE)
        )
        for (pattern in patterns) {
            val match = pattern.find(hints) ?: continue
            val language = match.groupValues[1].lowercase(Locale.ROOT)
            if (language in IGNORED_CODE_LABELS) continue
            return language
        }
        return ""
    }

    private fun convertList(element: Element, indentPrefix: String): String {
        val ordered = element.tagName().equals("ol", ignoreCase = true)
        var index = if (ordered) element.attr("start").toIntOrNull() ?: 1 else 1
        val items = element.children().filter { it.tagName().equals("li", ignoreCase = true) }
        if (items.isEmpty()) {
            val fallback = convertNodes(element.childNodes())
            return fallback.joinToString("\n") { line -> if (indentPrefix.isEmpty()) line else line.prependIndent(indentPrefix) }
        }
        val rendered = ArrayList<String>()
        for (item in items) {
            val checkbox = item.selectFirst("input[type=checkbox]")
            val checked = checkbox != null && checkbox.hasAttr("checked")
            val marker = when {
                checkbox != null -> if (checked) "- [x]" else "- [ ]"
                ordered -> "${index++}."
                else -> "-"
            }
            val nestedLists = item.children().filter {
                val tag = it.tagName().lowercase(Locale.ROOT)
                tag == "ul" || tag == "ol"
            }
            val bodyNodes = item.childNodes().filterNot { node ->
                node is Element && node.tagName().lowercase(Locale.ROOT) in setOf("ul", "ol")
            }
            val itemBlocks = convertNodes(bodyNodes)
            val contentIndent = indentPrefix + " ".repeat(marker.length + 1)
            val builder = StringBuilder()
            builder.append(indentPrefix).append(marker)
            if (itemBlocks.isEmpty()) {
                // 只有嵌套列表的 li：标记单独一行
            } else {
                val firstBlock = itemBlocks.first().replace("\n", "\n$contentIndent")
                builder.append(' ').append(firstBlock)
                for (block in itemBlocks.drop(1)) {
                    builder.append("\n\n").append(contentIndent).append(block.replace("\n", "\n$contentIndent"))
                }
            }
            for (nested in nestedLists) {
                val nestedMarkdown = convertList(nested, contentIndent)
                if (nestedMarkdown.isNotBlank()) {
                    if (itemBlocks.isNotEmpty()) builder.append('\n')
                    builder.append(nestedMarkdown)
                }
            }
            rendered.add(builder.toString())
        }
        return rendered.joinToString("\n").trimEnd()
    }

    private fun convertDefinitionList(element: Element): List<String> {
        val blocks = ArrayList<String>()
        for (child in element.children()) {
            when (child.tagName().lowercase(Locale.ROOT)) {
                "dt" -> {
                    val text = finishParagraph(inlineChildren(child))
                    if (text.isNotEmpty()) blocks.add("**$text**")
                }
                "dd" -> blocks.addAll(convertNodes(child.childNodes()))
            }
        }
        return blocks
    }

    private fun convertFigure(element: Element): List<String> {
        val imgs = element.select("img")
        if (imgs.isEmpty()) return convertNodes(element.childNodes())
        val caption = element.selectFirst("figcaption")?.let { WebClipText.normalize(it.text()) }
        val blocks = ArrayList<String>()
        for (img in imgs) {
            val markdown = imageMarkdown(img)
            if (markdown.isNotEmpty()) blocks.add(markdown)
        }
        if (!caption.isNullOrBlank()) {
            val firstAlt = WebClipText.normalize(imgs.firstOrNull()?.attr("alt"))
            if (caption != firstAlt) blocks.add("*${escapeInlineText(caption)}*")
        }
        return blocks
    }

    private fun convertTable(table: Element): List<String> {
        val rows = table.select("tr").filter { tr ->
            tr.parents().firstOrNull { it.tagName().equals("table", ignoreCase = true) } === table
        }
        if (rows.isEmpty()) return convertNodes(table.childNodes())
        val firstRowCells = rows.first().children().filter { it.tagName().equals("td", true) || it.tagName().equals("th", true) }
        val hasHeaderCell = firstRowCells.any { it.tagName().equals("th", ignoreCase = true) } ||
            table.selectFirst("thead") != null
        val maxCellsInAnyRow = rows.maxOf { row ->
            row.children().count { it.tagName().equals("td", true) || it.tagName().equals("th", true) }
        }
        // 单列布局表格：直接把单元格内的块级内容吐出来。
        if (!hasHeaderCell && maxCellsInAnyRow <= 1) {
            val unwrapped = ArrayList<String>()
            for (row in rows) {
                for (cell in row.children().filter { it.tagName().equals("td", true) || it.tagName().equals("th", true) }) {
                    unwrapped.addAll(convertNodes(cell.childNodes()))
                }
            }
            if (unwrapped.isNotEmpty()) return unwrapped
        }
        val grid = ArrayList<MutableList<String?>>()
        val carry = HashMap<Int, LinkedHashMap<Int, String>>()
        val columnAligns = HashMap<Int, String>()
        var maxColumns = 0
        for ((rowIndex, rowElement) in rows.withIndex()) {
            val row = ArrayList<String?>()
            var column = 0
            val cells = rowElement.children().filter { it.tagName().equals("td", true) || it.tagName().equals("th", true) }
            val carried = carry[rowIndex]
            for (cell in cells) {
                while (carried != null && carried.containsKey(column)) {
                    while (row.size <= column) row.add(null)
                    row[column] = carried[column]
                    column += 1
                }
                val colspan = (cell.attr("colspan").toIntOrNull() ?: 1).coerceIn(1, 20)
                val rowspan = (cell.attr("rowspan").toIntOrNull() ?: 1).coerceIn(1, 50)
                val content = convertTableCell(cell)
                val align = detectCellAlign(cell)
                for (offset in 0 until colspan) {
                    val targetColumn = column + offset
                    while (row.size <= targetColumn) row.add(null)
                    row[targetColumn] = if (offset == 0) content else ""
                    if (align != null && !columnAligns.containsKey(targetColumn)) columnAligns[targetColumn] = align
                    if (rowspan > 1) {
                        for (extraRow in 1 until rowspan) {
                            val targetRow = carry.getOrPut(rowIndex + extraRow) { LinkedHashMap() }
                            targetRow[targetColumn] = if (offset == 0) content else ""
                        }
                    }
                }
                column += colspan
            }
            if (carried != null) {
                for (carriedColumn in carried.keys.sorted()) {
                    if (carriedColumn >= row.size) {
                        while (row.size < carriedColumn) row.add(null)
                        row.add(carried[carriedColumn])
                    }
                }
            }
            if (row.any { !it.isNullOrBlank() }) {
                maxColumns = maxOf(maxColumns, row.size)
                grid.add(row)
            }
        }
        if (grid.isEmpty() || maxColumns == 0) return convertNodes(table.childNodes())
        if (grid.size == 1 && grid.first().all { it.isNullOrBlank() }) return emptyList()
        fun renderRow(cells: List<String?>): String {
            val padded = (0 until maxColumns).map { index -> cells.getOrNull(index).orEmpty() }
            return "| " + padded.joinToString(" | ") + " |"
        }
        val builder = StringBuilder()
        val header = grid.first()
        builder.append(renderRow(header)).append('\n')
        val alignRow = (0 until maxColumns).joinToString(" | ") { index ->
            when (columnAligns[index]) {
                "left" -> ":---"
                "center" -> ":---:"
                "right" -> "---:"
                else -> "---"
            }
        }
        builder.append("| ").append(alignRow).append(" |")
        for (rowIndex in 1 until grid.size) {
            builder.append('\n').append(renderRow(grid[rowIndex]))
        }
        return listOf(builder.toString())
    }

    private fun convertTableCell(cell: Element): String {
        val hasBlockChild = cell.children().any { child ->
            child.tagName().lowercase(Locale.ROOT) in setOf(
                "p", "div", "section", "ul", "ol", "pre", "blockquote", "table",
                "h1", "h2", "h3", "h4", "h5", "h6"
            )
        }
        val raw = if (hasBlockChild) {
            convertNodes(cell.childNodes()).joinToString("<br>")
        } else {
            finishParagraph(inlineChildren(cell))
        }
        return raw
            .replace("\\\n", "<br>")
            .replace("\n", "<br>")
            .trim()
            .replace("|", "\\|")
    }

    private fun detectCellAlign(cell: Element): String? {
        val align = cell.attr("align").trim().lowercase(Locale.ROOT)
        if (align in setOf("left", "center", "right")) return align
        val style = cell.attr("style").lowercase(Locale.ROOT)
        val match = Regex("text-align\\s*:\\s*(left|center|right)").find(style) ?: return null
        return match.groupValues[1]
    }

    private fun inlineChildren(element: Element): String {
        val builder = StringBuilder()
        for (node in element.childNodes()) {
            val piece = inlineNode(node)
            if (piece.isNotEmpty()) builder.append(piece)
        }
        return builder.toString()
    }

    private fun inlineNode(node: Node): String = when (node) {
        is TextNode -> escapeInlineText(normalizeTextNode(node.wholeText))
        is Element -> inlineElement(node)
        else -> ""
    }

    private fun inlineElement(element: Element): String {
        val tag = element.tagName().lowercase(Locale.ROOT)
        return when (tag) {
            "br" -> "\\\n"
            "strong", "b" -> wrapMarker(inlineChildren(element), "**")
            "em", "i", "cite", "dfn", "var" -> wrapMarker(inlineChildren(element), "*")
            "del", "s", "strike" -> wrapMarker(inlineChildren(element), "~~")
            "code", "kbd", "samp", "tt" -> codeSpan(element.wholeText())
            "a" -> inlineLink(element)
            "img" -> imageMarkdown(element)
            "input" -> ""
            "sup", "sub", "mark", "u", "ins", "span", "font", "small", "big", "abbr", "q",
            "time", "bdi", "bdo", "ruby", "rt", "rp", "wbr", "label" -> inlineChildren(element)
            else -> inlineChildren(element)
        }
    }

    private fun wrapMarker(rawInner: String, marker: String): String {
        val trimmed = rawInner.trim()
        if (trimmed.isEmpty()) return ""
        val leading = if (rawInner.isNotEmpty() && rawInner.first().isWhitespace()) " " else ""
        val trailing = if (rawInner.isNotEmpty() && rawInner.last().isWhitespace()) " " else ""
        return "$leading$marker$trimmed$marker$trailing"
    }

    private fun codeSpan(raw: String): String {
        val content = raw.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').trim()
        if (content.isEmpty()) return ""
        val longestRun = Regex("`+").findAll(content).maxOfOrNull { it.value.length } ?: 0
        val fence = "`".repeat(longestRun + 1)
        val needsPadding = content.startsWith("`") || content.endsWith("`") ||
            (content.startsWith(" ") && content.endsWith(" ") && content.length > 1)
        return if (needsPadding) "$fence $content $fence" else "$fence$content$fence"
    }

    private fun inlineLink(element: Element): String {
        val href = element.attr("href").trim()
        val inner = inlineChildren(element).trim()
        if (href.isEmpty()) return inner
        val url = ArticleUrls.cleanLinkUrl(baseUrl, href) ?: return inner
        if (inner.isEmpty()) return ""
        val destination = if (url.any { it == '(' || it == ')' || it == '<' || it == '>' || it.isWhitespace() }) "<$url>" else url
        return "[$inner]($destination)"
    }

    private fun imageMarkdown(img: Element): String {
        val url = resolveImageSource(img, baseUrl) ?: return ""
        if (imagesByUrl.size >= maxImages && !imagesByUrl.containsKey(url)) return ""
        val altRaw = WebClipText.normalize(img.attr("alt")).ifBlank {
            WebClipText.normalize(img.attr("title")).ifBlank { "图片" }
        }
        val alt = escapeImageAlt(altRaw)
        if (!imagesByUrl.containsKey(url)) {
            imagesByUrl[url] = ArticleImage(url = url, alt = altRaw, isHero = false)
        }
        val destination = formatDestination(url)
        return "![$alt]($destination)"
    }

    private fun resolveImageSource(img: Element, baseUrl: String): String? {
        val width = parseDimensionAttr(img.attr("width"), img.attr("style"), "width")
        val height = parseDimensionAttr(img.attr("height"), img.attr("style"), "height")
        if ((width != null && width <= 2) || (height != null && height <= 2)) return null
        val lazyAttributes = listOf(
            "data-src", "data-original", "data-lazy-src", "data-actualsrc", "data-original-src",
            "data-url", "data-image", "data-echo", "data-lazyload", "data-lazy"
        )
        for (attribute in lazyAttributes) {
            val raw = img.attr(attribute).trim()
            if (isUsableImageCandidate(raw)) {
                val cleaned = ArticleUrls.cleanMediaUrl(baseUrl, raw)
                if (cleaned != null) return cleaned
            }
        }
        val srcRaw = img.attr("src").trim()
        if (isUsableImageCandidate(srcRaw)) {
            val cleaned = ArticleUrls.cleanMediaUrl(baseUrl, srcRaw)
            if (cleaned != null) return cleaned
        }
        for (attribute in listOf("data-srcset", "srcset")) {
            val best = pickSrcset(img.attr(attribute))
            if (isUsableImageCandidate(best)) {
                val cleaned = ArticleUrls.cleanMediaUrl(baseUrl, best)
                if (cleaned != null) return cleaned
            }
        }
        return null
    }

    private fun isUsableImageCandidate(raw: String?): Boolean {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.length > WebClipLimits.MAX_URL_LENGTH) return false
        val lower = value.lowercase(Locale.ROOT)
        if (lower.startsWith("data:") || lower.startsWith("javascript:") || lower.startsWith("about:") ||
            lower.startsWith("blob:") || lower.startsWith("file:")
        ) {
            return false
        }
        if (PLACEHOLDER_IMAGE_REGEX.containsMatchIn(lower)) return false
        return true
    }

    private fun pickSrcset(srcset: String?): String? {
        val raw = srcset?.trim().orEmpty()
        if (raw.isEmpty()) return null
        var bestUrl: String? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (entry in raw.split(',')) {
            val tokens = entry.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (tokens.isEmpty()) continue
            val url = tokens[0]
            val descriptor = tokens.getOrNull(1)?.lowercase(Locale.ROOT).orEmpty()
            val score = when {
                descriptor.endsWith("w") -> descriptor.dropLast(1).toDoubleOrNull() ?: 0.0
                descriptor.endsWith("x") -> (descriptor.dropLast(1).toDoubleOrNull() ?: 1.0) * 1000.0
                else -> 0.0
            }
            if (score > bestScore) {
                bestScore = score
                bestUrl = url
            }
        }
        return bestUrl
    }

    private fun parseDimensionAttr(attrValue: String, styleValue: String, property: String): Double? {
        val attr = attrValue.trim().removeSuffix("px").toDoubleOrNull()
        if (attr != null) return attr
        val match = Regex("(?:^|;)\\s*$property\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)\\s*px", RegexOption.IGNORE_CASE)
            .find(styleValue) ?: return null
        return match.groupValues[1].toDoubleOrNull()
    }

    private fun normalizeTextNode(raw: String): String {
        if (raw.isEmpty()) return ""
        return raw
            .replace("\u00A0", " ")
            .replace("\u200B", "")
            .replace("\u200C", "")
            .replace("\u200D", "")
            .replace(Regex("[\\t\\n\\r\\f ]+"), " ")
    }

    private fun escapeInlineText(raw: String): String {
        if (raw.isEmpty()) return ""
        val builder = StringBuilder(raw.length + 8)
        for (ch in raw) {
            when (ch) {
                '\\', '*', '_', '`', '[', ']', '<', '>' -> builder.append('\\').append(ch)
                else -> builder.append(ch)
            }
        }
        return builder.toString()
    }

    private fun escapeImageAlt(raw: String): String =
        WebClipText.normalize(raw)
            .replace("\\", "\\\\")
            .replace("]", "\\]")
            .replace("[", "\\[")

    private fun formatDestination(url: String): String =
        if (url.any { it == '(' || it == ')' || it == '<' || it == '>' || it.isWhitespace() }) "<$url>" else url

    /** 折叠段落内的多余空格（不碰行内代码），并整理 `<br>` 硬换行。 */
    private fun finishParagraph(raw: String): String {
        if (raw.isBlank()) return ""
        val builder = StringBuilder(raw.length)
        var inCode = false
        var previousWasSpace = false
        var index = 0
        while (index < raw.length) {
            val ch = raw[index]
            // 反斜杠转义（如逃逸的 `\*` / `` \` ``）：成对原样保留，不参与行内代码围栏切换。
            if (ch == '\\' && index + 1 < raw.length && raw[index + 1] != '\n') {
                builder.append(ch).append(raw[index + 1])
                previousWasSpace = false
                index += 2
                continue
            }
            if (ch == '`') {
                builder.append(ch)
                previousWasSpace = false
                // 连续反引号围栏整体视为行内代码边界切换
                var run = 1
                while (index + run < raw.length && raw[index + run] == '`') {
                    builder.append('`')
                    run += 1
                }
                inCode = !inCode
                index += run
                continue
            }
            if (!inCode && (ch == ' ' || ch == '\t')) {
                if (!previousWasSpace) builder.append(' ')
                previousWasSpace = true
                index += 1
                continue
            }
            if (!inCode && ch == '\n') {
                // 去掉行尾空格；保留换行（硬换行由反斜杠 + \n 表示）
                while (builder.isNotEmpty() && builder.last() == ' ') builder.setLength(builder.length - 1)
                builder.append('\n')
                previousWasSpace = true
                index += 1
                while (index < raw.length && (raw[index] == ' ' || raw[index] == '\t')) index += 1
                continue
            }
            builder.append(ch)
            previousWasSpace = false
            index += 1
        }
        var result = builder.toString().trim()
        result = result.replace(Regex("\\n{3,}"), "\n\n")
        result = result.replace(Regex("\\n(\\s*\\n)+"), "\n\n")
        return result
    }

    private fun escapeBlockStart(text: String): String {
        if (text.isEmpty()) return text
        val lines = text.split('\n')
        val escaped = lines.mapIndexed { lineIndex, line ->
            if (line.isEmpty()) return@mapIndexed line
            var result = line
            if (lineIndex == 0) {
                val first = result[0]
                if (first == '#' || first == '-' || first == '+' || first == '=' || first == '|') {
                    result = "\\$result"
                } else {
                    val ordered = Regex("^(\\d+)\\.").find(result)
                    if (ordered != null) {
                        val number = ordered.groupValues[1]
                        result = number + "\\." + result.substring(number.length + 1)
                    }
                }
            }
            result
        }
        return escaped.joinToString("\n")
    }

    private fun cleanupMarkdown(markdown: String): String {
        if (markdown.isEmpty()) return ""
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = ArrayList<String>(lines.size)
        var inFence = false
        var fenceChar = '`'
        var fenceLength = 0
        val fenceOpenRegex = Regex("^\\s*(`{3,}|~{3,})")
        for (line in lines) {
            val open = fenceOpenRegex.find(line)
            if (!inFence && open != null) {
                inFence = true
                fenceChar = open.groupValues[1][0]
                fenceLength = open.groupValues[1].length
                out.add(line)
                continue
            }
            if (inFence) {
                out.add(line)
                val trimmed = line.trim()
                if (trimmed.length >= fenceLength && trimmed.all { it == fenceChar }) inFence = false
            } else {
                out.add(line.trimEnd(' ', '\t'))
            }
        }
        // 只在代码围栏之外折叠多余空行，保证代码块内部的空行原样保留。
        val result = ArrayList<String>(out.size)
        inFence = false
        var blankRun = 0
        for (line in out) {
            val open = fenceOpenRegex.find(line)
            if (!inFence && open != null) {
                inFence = true
                fenceChar = open.groupValues[1][0]
                fenceLength = open.groupValues[1].length
                blankRun = 0
                result.add(line)
                continue
            }
            if (inFence) {
                result.add(line)
                val trimmed = line.trim()
                if (trimmed.length >= fenceLength && trimmed.all { it == fenceChar }) inFence = false
                continue
            }
            if (line.isEmpty()) {
                blankRun += 1
                if (blankRun <= 1) result.add(line)
            } else {
                blankRun = 0
                result.add(line)
            }
        }
        return result.joinToString("\n").trim()
    }

    private companion object {
        val TRANSPARENT_CONTAINERS = setOf(
            "div", "section", "article", "main", "header", "hgroup", "details", "summary",
            "center", "fieldset", "address", "td", "th", "body", "html"
        )

        val BLOCK_TAGS = setOf(
            "p", "div", "section", "article", "main", "header", "hgroup", "footer", "aside",
            "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "pre", "ul", "ol", "li",
            "table", "thead", "tbody", "tfoot", "tr", "td", "th", "hr", "figure", "figcaption",
            "dl", "dt", "dd", "center", "details", "summary", "address", "fieldset", "nav"
        )

        val IGNORED_CODE_LABELS = setOf(
            "sourcecode", "source-code", "hljs", "highlight", "code", "pre", "plaintext", "plain"
        )

        val PLACEHOLDER_IMAGE_REGEX = Regex(
            "(?:^|[/_.-])(?:blank|spacer|pixel|transparent|placeholder|loading|grey|gray|empty)(?:[/_.-]|$)"
        )
    }
}
