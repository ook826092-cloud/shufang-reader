package app.shufang.reader.shufang.feature.webclipper

// Modified by 随身书房 (2026-12-20): 轨道 F —— 网页剪藏「存为纯净离线文章」核心模型。
//
// 设计纪律（plan.md）：
// - 序号 / 文本 / 结果三层分开：提取结果、落盘结果、失败原因都是显式结构，绝不静默吞异常；
// - 本文件不引入 Android / Compose / Room 依赖，可在纯 JVM 单测直接运行；
// - 输出 Markdown 带固定 6 项 YAML frontmatter（title / author / source_url / site / saved_at / reading_minutes），
//   所有字段一律双引号转义并抹平换行，杜绝 frontmatter 注入；main 仓 MarkdownNativeParser 的
//   YamlFrontMatterVisitor 可直接读出 title / author。

import java.io.File
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import app.shufang.reader.shufang.net.ShufangUserAgent
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 网页剪藏模块统一上限与超时（与 plan.md 安全底线一一对应）。 */
object WebClipLimits {
    /** 网页 HTML 响应体硬上限：5 MB（按解压后字节计）。 */
    const val MAX_RESPONSE_BYTES: Int = 5 * 1024 * 1024

    /** WebView 传入的 DOM 序列化 HTML 上限：12M 字符（防止异常巨大字符串拖垮解析）。 */
    const val MAX_WEBVIEW_HTML_CHARS: Int = 12 * 1024 * 1024

    /** 输出 Markdown 正文上限：4M 字符（与 md-engine.open 的安全边界一致，超出截断并标记）。 */
    const val MAX_MARKDOWN_CHARS: Int = 4 * 1024 * 1024

    /** 链接最大长度，防止超长字符串拖垮解析或数据库。 */
    const val MAX_URL_LENGTH: Int = 4096

    /** 连接超时 5 秒。 */
    const val CONNECT_TIMEOUT_SECONDS: Long = 5L

    /** 读取超时 12 秒（文章页普遍大于 OG 预览页）。 */
    const val READ_TIMEOUT_SECONDS: Long = 12L

    /** 单次调用总时限 25 秒（含逐跳重定向）。 */
    const val CALL_TIMEOUT_SECONDS: Long = 25L

    /** 最多跟随 5 次重定向，每一跳都重新做 SSRF 校验。 */
    const val MAX_REDIRECTS: Int = 5

    /** 备选/正文最多保留的标题码点数。 */
    const val MAX_TITLE_CODE_POINTS: Int = 160

    /** 作者最多保留的码点数。 */
    const val MAX_AUTHOR_CODE_POINTS: Int = 80

    /** 站点名最多保留的码点数。 */
    const val MAX_SITE_NAME_CODE_POINTS: Int = 60

    /** 摘要最多保留的码点数。 */
    const val MAX_EXCERPT_CODE_POINTS: Int = 300

    /** 文件名主体最多保留的码点数（按 Unicode 码点截断，不劈开 emoji）。 */
    const val MAX_FILENAME_CODE_POINTS: Int = 80

    /** 正文纯文本少于此码点数时，认为没有提取到有效文章。 */
    const val MIN_ARTICLE_TEXT_CODE_POINTS: Int = 40

    /** 单篇文章最多处理的图片数（含头图）。 */
    const val MAX_IMAGE_COUNT: Int = 32

    /** 单张离线图片最大字节数：2 MB。 */
    const val MAX_IMAGE_BYTES: Int = 2 * 1024 * 1024

    /** 单篇文章离线图片总预算：12 MB。 */
    const val MAX_TOTAL_IMAGE_BYTES: Int = 12 * 1024 * 1024

    /** 抓网页 / 下载离线图片时使用的 User-Agent（Android / App 版本动态拼装）。 */
    val USER_AGENT: String
        get() = ShufangUserAgent.current("WebClipper")
}

/** 剪藏失败的结构化原因：界面据此显示明确文案，不出现「加载失败」这种敷衍提示。 */
enum class WebClipFailureReason {
    INVALID_URL,
    UNSUPPORTED_SCHEME,
    BLOCKED_HOST,
    DNS_FAILURE,
    TIMEOUT,
    NETWORK_ERROR,
    HTTP_ERROR,
    INVALID_REDIRECT,
    TOO_MANY_REDIRECTS,
    UNSUPPORTED_CONTENT_TYPE,
    EMPTY_BODY,
    RESPONSE_TOO_LARGE,
    PARSE_ERROR,
    EXTRACTION_FAILED,
    SAVE_FAILED,
    UNEXPECTED
}

/** 文章内容的来源：安全网络抓取，或 MochiBrowserSheet WebView 当前渲染后的 DOM。 */
enum class WebClipSource {
    NETWORK_FETCH,
    WEBVIEW_HTML
}

/** 文章中的一张图片（头图或正文插图）。 */
data class ArticleImage(
    /** 清洗后的绝对 http/https 图片地址（去掉 fragment 与跟踪参数）。 */
    val url: String,
    /** 替代文本（来自 alt / 题注）。 */
    val alt: String = "",
    /** 题注（figcaption），没有则为 null。 */
    val caption: String? = null,
    /** 是否为头图（og:image / twitter:image / JSON-LD image 或正文首图）。 */
    val isHero: Boolean = false,
    /** 离线化成功后相对 Markdown 文件的本地路径，例如 `assets/标题-01.jpg`；未下载则为 null。 */
    val localAssetPath: String? = null
)

/**
 * 结构化提取结果：干净正文 + 元数据。
 *
 * [markdownBody] 是**不含** YAML frontmatter 的正文（以 `# 标题` 开头），可直接交给
 * 轨道 D md-engine 的 `ShufangMd.open(markdownBody)`（md-engine 使用 marked，不解析 YAML frontmatter）；
 * [toMarkdown] 则把 frontmatter 与正文拼成落盘 `.md` 文件内容。
 */
data class ClippedArticle(
    val title: String,
    val author: String? = null,
    val sourceUrl: String,
    val site: String? = null,
    /** ISO-8601 带时区偏移，例如 `2026-12-20T18:30:05+08:00`。 */
    val savedAt: String,
    val readingMinutes: Int,
    /** 文章发布时间（规范化为 ISO-8601；无法解析时为清洗后的原始文本）。 */
    val publishedAt: String? = null,
    val excerpt: String? = null,
    val heroImageUrl: String? = null,
    val images: List<ArticleImage> = emptyList(),
    val markdownBody: String,
    /** 正文纯文本码点数（用于统计与测试）。 */
    val characterCount: Int = 0,
    /** 源 HTML / 正文超过上限被截断时为 true。 */
    val sourceTruncated: Boolean = false,
    val source: WebClipSource = WebClipSource.NETWORK_FETCH
) {
    /** 落盘 `.md` 文件全文：YAML frontmatter（固定 6 项）+ 正文。 */
    fun toMarkdown(): String = YamlFrontMatter.render(
        title = title,
        author = author.orEmpty(),
        sourceUrl = sourceUrl,
        site = site.orEmpty(),
        savedAt = savedAt,
        readingMinutes = readingMinutes,
        body = markdownBody
    )

    /** 交给 md-engine 阅读的正文（不含 frontmatter，避免被 marked 当成分割线 + 普通段落）。 */
    fun markdownForReader(): String = markdownBody.trim()

    /** 建议的文件名主体（已做路径穿越与非法字符清洗）。 */
    fun suggestedFileStem(): String = SafeFileName.sanitizeStem(title)

    /** 离线化后的头图本地路径（相对 Markdown 文件）。 */
    fun heroLocalAssetPath(): String? =
        images.firstOrNull { it.isHero && !it.localAssetPath.isNullOrBlank() }?.localAssetPath
}

/**
 * 一次剪藏请求。
 *
 * - 联网模式：`html == null`，由 [WebClipperService] 用 OkHttp 安全抓取 [url]；
 * - WebView 模式：`html != null`（MochiBrowserSheet / Readability 桥接脚本拿到的 DOM），不再联网拉 HTML，
 *   但 [url] 仍会做语法与静态内网校验，并作为 `source_url` 写入 frontmatter；
 * - [outputDirectory] 非空时把 `.md`（以及可选的 `assets/` 离线图片）原子写入该目录；
 *   为兼容主仓 `MarkdownSnapshotStore`，建议每次剪藏传**独立的临时目录**。
 */
data class WebClipRequest(
    val url: String,
    val html: String? = null,
    val outputDirectory: File? = null,
    val fileNameStem: String? = null,
    /** 有保存目录时，是否把正文图片经 SSRF 校验后下载到 `assets/` 并改写为相对路径。 */
    val downloadImagesOffline: Boolean = true,
    val savedAtEpochMillis: Long = System.currentTimeMillis(),
    val zoneId: String = ZoneId.systemDefault().id
) {
    val isFromWebViewHtml: Boolean get() = !html.isNullOrBlank()
}

/** 离线化保存下来的图片资产。 */
data class SavedAsset(
    val sourceUrl: String,
    /** 相对 Markdown 文件的路径，例如 `assets/标题-01.jpg`。 */
    val relativePath: String,
    val file: File,
    val byteCount: Long,
    val mediaType: String
)

/** 剪藏结果：成功带文章（及可能的落盘文件），失败带原因 / 细节 / HTTP 状态 / 底层异常。 */
sealed interface WebClipResult {
    data class Success(
        val article: ClippedArticle,
        val savedFile: File? = null,
        val savedAssets: List<SavedAsset> = emptyList(),
        /** 可选步骤（如某张插图下载失败）的非致命提示，便于日志中心记录，不静默吞掉。 */
        val warnings: List<String> = emptyList()
    ) : WebClipResult {
        /** 落盘 `.md` 全文（未带 outputDirectory 时也可用于分享 / 预览）。 */
        val markdown: String get() = article.toMarkdown()
    }

    data class Failure(
        val url: String,
        val reason: WebClipFailureReason,
        val message: String,
        val httpStatus: Int? = null,
        val cause: Throwable? = null
    ) : WebClipResult
}

/** 文本规范化与码点安全截断（全模块共用，绝不劈开 emoji 代理对）。 */
object WebClipText {
    private val WHITESPACE_REGEX = Regex("[\\s\\p{Z}\\uFEFF]+")
    private val CONTROL_REGEX = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]")

    fun normalize(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        val withoutZeroWidth = raw.replace("\u200B", "").replace("\u200C", "").replace("\u200D", "")
        return withoutZeroWidth
            .replace(WHITESPACE_REGEX, " ")
            .replace(CONTROL_REGEX, "")
            .trim()
    }

    fun normalizeAndTruncate(raw: String?, maxCodePoints: Int): String? {
        val normalized = normalize(raw)
        if (normalized.isEmpty()) return null
        return truncate(normalized, maxCodePoints)
    }

    fun truncate(normalized: String, maxCodePoints: Int, ellipsis: String = "…"): String {
        if (maxCodePoints <= 0) return ""
        val codePointCount = normalized.codePointCount(0, normalized.length)
        if (codePointCount <= maxCodePoints) return normalized
        val ellipsisCodePoints = ellipsis.codePointCount(0, ellipsis.length)
        if (ellipsisCodePoints >= maxCodePoints) return normalized.takeCodePoints(maxCodePoints)
        val headEnd = normalized.offsetByCodePoints(0, maxCodePoints - ellipsisCodePoints)
        val head = normalized.substring(0, headEnd).trimEnd()
        return head + ellipsis
    }

    fun codePointCount(text: String): Int = text.codePointCount(0, text.length)

    private fun String.takeCodePoints(count: Int): String {
        if (count <= 0) return ""
        val total = codePointCount(0, length)
        if (total <= count) return this
        return substring(0, offsetByCodePoints(0, count))
    }
}

/**
 * YAML frontmatter 生成器与最小解析器（仅供本模块测试 / 调试）。
 *
 * - 所有字符串值一律双引号包裹，转义 `\` 与 `"`，并把 CR/LF/TAB/控制字符压成单个空格：
 *   既满足 YAML 规范，又杜绝 `title: "x"\nreading_minutes: 1` 这类注入；
 * - 主仓 `YamlFrontMatterVisitor` 会去掉外层双引号并还原 `\"` 与 `\\`，所以 `title` / `author`
 *   可以被 `MarkdownNativeParser.inspect()` 直接读成干净文本。
 */
object YamlFrontMatter {
    private val MULTI_SPACE_REGEX = Regex("[\\s\\u3000]+")
    private val CONTROL_REGEX = Regex("[\\u0000-\\u001F\\u007F]")

    fun quote(raw: String?): String {
        val flattened = (raw ?: "")
            .replace(CONTROL_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        val escaped = StringBuilder(flattened.length + 8)
        for (ch in flattened) {
            when (ch) {
                '\\' -> escaped.append("\\\\")
                '"' -> escaped.append("\\\"")
                else -> escaped.append(ch)
            }
        }
        return "\"$escaped\""
    }

    fun render(
        title: String,
        author: String,
        sourceUrl: String,
        site: String,
        savedAt: String,
        readingMinutes: Int,
        body: String
    ): String {
        val safeMinutes = readingMinutes.coerceAtLeast(1)
        return buildString {
            append("---\n")
            append("title: ").append(quote(title)).append('\n')
            append("author: ").append(quote(author)).append('\n')
            append("source_url: ").append(quote(sourceUrl)).append('\n')
            append("site: ").append(quote(site)).append('\n')
            append("saved_at: ").append(quote(savedAt)).append('\n')
            append("reading_minutes: ").append(safeMinutes).append('\n')
            append("---\n\n")
            append(body.trim()).append('\n')
        }
    }

    /**
     * 解析本模块生成的 frontmatter（只支持单行 `key: "value"` / `key: 数字`，用于单测与自检）。
     * 返回 null 表示没有合法 frontmatter 或闭合 `---` 缺失。
     */
    fun parse(markdown: String): Map<String, String>? {
        val normalized = markdown.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        if (!normalized.startsWith("---\n")) return null
        val end = normalized.indexOf("\n---", 4)
        if (end < 0) return null
        val block = normalized.substring(4, end)
        val result = LinkedHashMap<String, String>()
        for (line in block.split('\n')) {
            if (line.isBlank()) continue
            val separator = line.indexOf(':')
            if (separator <= 0) return null
            val key = line.substring(0, separator).trim()
            val rawValue = line.substring(separator + 1).trim()
            if (key.isEmpty()) return null
            result[key] = unquote(rawValue) ?: return null
        }
        return result
    }

    /** 去掉 frontmatter，只保留正文（用于把落盘 `.md` 直接喂给 md-engine）。 */
    fun strip(markdown: String): String {
        val normalized = markdown.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        if (!normalized.startsWith("---\n")) return normalized.trim()
        val end = normalized.indexOf("\n---", 4)
        if (end < 0) return normalized.trim()
        return normalized.substring(end + 4).trimStart('\n').trim()
    }

    private fun unquote(raw: String): String? {
        if (raw.isEmpty()) return ""
        if (!raw.startsWith("\"")) {
            // 数字 / 裸字符串（例如 reading_minutes: 5）
            if (raw.contains(':')) return null
            return raw
        }
        if (raw.length < 2 || !raw.endsWith("\"")) return null
        val inner = raw.substring(1, raw.length - 1)
        val out = StringBuilder(inner.length)
        var index = 0
        while (index < inner.length) {
            val ch = inner[index]
            if (ch == '\\') {
                if (index + 1 >= inner.length) return null
                val next = inner[index + 1]
                when (next) {
                    '\\', '"' -> out.append(next)
                    else -> return null
                }
                index += 2
            } else if (ch == '"') {
                return null
            } else {
                out.append(ch)
                index += 1
            }
        }
        return out.toString()
    }
}

/**
 * WebView `evaluateJavascript` 返回值解包器：Android 会把 JS 字符串结果再包一层 JSON 字符串字面量，
 * 例如 JS 返回 `{"ok":true}` 时，回调里拿到的是 `"\"{\\\"ok\\\":true}\""`。
 * 这里把它还原成原始字符串；还原失败返回 null（调用方据此提示「网页结构读取失败」）。
 */
object WebViewBridgeResultDecoder {
    fun decodeEvaluatedString(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed == "null") return null
        if (!trimmed.startsWith("\"")) return trimmed
        if (trimmed.length < 2 || !trimmed.endsWith("\"")) return null
        val inner = trimmed.substring(1, trimmed.length - 1)
        val out = StringBuilder(inner.length)
        var index = 0
        while (index < inner.length) {
            val ch = inner[index]
            if (ch != '\\') {
                out.append(ch)
                index += 1
                continue
            }
            if (index + 1 >= inner.length) return null
            when (val next = inner[index + 1]) {
                '"', '\\', '/' -> { out.append(next); index += 2 }
                'b' -> { out.append('\b'); index += 2 }
                'f' -> { out.append('\u000C'); index += 2 }
                'n' -> { out.append('\n'); index += 2 }
                'r' -> { out.append('\r'); index += 2 }
                't' -> { out.append('\t'); index += 2 }
                'u' -> {
                    if (index + 5 >= inner.length) return null
                    val hex = inner.substring(index + 2, index + 6)
                    val code = hex.toIntOrNull(16) ?: return null
                    out.append(code.toChar())
                    index += 6
                }
                else -> return null
            }
        }
        return out.toString()
    }
}

/** 安全格式化保存时间：按请求时区输出 ISO-8601 带偏移；时区非法时回落到系统时区并记录在返回值里。 */
object SavedAtClock {
    data class Formatted(val iso: String, val usedZoneId: String, val zoneFallbackUsed: Boolean)

    fun format(epochMillis: Long, requestedZoneId: String?): Formatted {
        val requested = requestedZoneId?.trim().orEmpty()
        val parsedZone = if (requested.isEmpty()) null else try {
            ZoneId.of(requested)
        } catch (e: RuntimeException) {
            // 非法时区 ID 属于调用方数据问题：回落系统时区，并通知调用方记录 warning。
            null
        }
        val fallbackUsed = parsedZone == null && requested.isNotEmpty()
        val zone = parsedZone ?: ZoneId.systemDefault()
        val formatted = OffsetDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), zone)
            .withNano(0)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        return Formatted(formatted, zone.id, fallbackUsed)
    }

    fun defaultHostName(url: String): String = try {
        val host = url.trim().toHttpUrlOrNull()?.host
        host?.lowercase(Locale.ROOT)?.removePrefix("www.")?.trimEnd('.')?.removePrefix("[")?.removeSuffix("]").orEmpty()
    } catch (e: RuntimeException) {
        // 仅用于展示兜底，格式化失败不影响主流程。
        ""
    }
}
