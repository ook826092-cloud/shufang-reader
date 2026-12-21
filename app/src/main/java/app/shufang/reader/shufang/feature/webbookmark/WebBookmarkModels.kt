package app.shufang.reader.shufang.feature.webbookmark

// Modified by 随身书房 (2026-12-20): 轨道 B —— OG 网页收藏卡片 + 必应轻搜核心模型。
// 包路径占位：当前与主仓一致使用 app.shufang.reader.shufang.feature.webbookmark；
// M0-2 全局包重命名（app.shufang.reader → app.shufang.reader）时随源码一并迁移，禁止手改半截。
//
// 设计纪律：
// - 实体 / 抓取结果 / UI 状态三层分开，解析失败一律返回带原因与细节的结构化结果，绝不静默吞异常；
// - 本文件不引入 Android 资源或 UI 依赖（仅 SharedIntentUrlReader 读取 Intent 纯文本），可在 JVM 单测直接运行；
// - 所有外部输入（分享文本、Intent extra）一律视为不可信数据：只做只读文本抽取，不转发 Intent、不启动嵌套 Intent。

import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.net.URLEncoder
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 模块共用上限与超时（与 plan.md 安全底线一一对应，修改前先读 INTEGRATION.md 的安全说明）。 */
object WebBookmarkLimits {
    /** 最多只读取前 128 KB 响应体；超出部分直接截断，不抛错、不继续下载。 */
    const val MAX_RESPONSE_BYTES: Int = 128 * 1024

    /** 连接超时 5 秒。 */
    const val CONNECT_TIMEOUT_SECONDS: Long = 5L

    /** 读取超时 8 秒。 */
    const val READ_TIMEOUT_SECONDS: Long = 8L

    /** 整个调用（含逐跳重定向）硬上限，防止慢速重定向拖住分享流程。 */
    const val CALL_TIMEOUT_SECONDS: Long = 15L

    /** 最多跟随 5 次重定向，每一跳都重新做 SSRF 校验。 */
    const val MAX_REDIRECTS: Int = 5

    /** 链接最大长度，防止恶意超长字符串拖垮解析或数据库。 */
    const val MAX_URL_LENGTH: Int = 4096

    /** 卡片标题最多保留的 Unicode 码点数（超出以「…」收尾，不劈开代理对）。 */
    const val MAX_TITLE_CODE_POINTS: Int = 120

    /** 卡片摘要最多保留的 Unicode 码点数。 */
    const val MAX_DESCRIPTION_CODE_POINTS: Int = 240

    /** 站点名最多保留的 Unicode 码点数。 */
    const val MAX_SITE_NAME_CODE_POINTS: Int = 60

    /** 必应轻搜关键词最多保留的字符数。 */
    const val MAX_QUERY_LENGTH: Int = 400

    /** 首段摘要兜底时，段落最少需要多少码点才值得当作摘要。 */
    const val MIN_PARAGRAPH_FALLBACK_CODE_POINTS: Int = 24

    /** 分享文本只分析前 16K 字符，避免异常巨大的剪贴板内容。 */
    const val MAX_SHARED_TEXT_LENGTH: Int = 16_384

    /** 页面未声明 icon 时回落到同源默认 favicon 路径。 */
    const val FALLBACK_FAVICON_PATH: String = "/favicon.ico"
}

/** 网页收藏删除墓碑的同步命名空间；墓碑 itemId 为规范化后的 url。 */
const val WEB_BOOKMARK_TOMBSTONE_NAMESPACE: String = "web_bookmark"

/** 网页收藏的阅读状态（Room 以字符串持久化，与主仓 BookEntity.format 的既有风格保持一致）。 */
enum class WebBookmarkReadingState(val stored: String) {
    UNREAD("UNREAD"),
    READING("READING"),
    READ("READ");

    companion object {
        /** 未知值（旧库 / 损坏数据）保守回落为未读，不抛异常。 */
        fun fromStored(value: String?): WebBookmarkReadingState =
            entries.firstOrNull { it.stored.equals(value, ignoreCase = true) } ?: UNREAD
    }
}

/** 抓取失败的结构化原因：界面据此显示明确文案，不出现「加载失败」这种敷衍提示。 */
enum class OpenGraphFailureReason {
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
    PARSE_ERROR,
    UNEXPECTED
}

/**
 * 网页收藏 Room 实体。
 *
 * 字段对应 docs/DEVELOPMENT_PLAN.md §2.6「OG 网页收藏卡片」：
 * 标题、摘要、URL、图、站点名、favicon、阅读状态、添加时间、最近打开时间。
 * `url` 唯一索引：同一链接重复分享时由仓库层合并更新，不产生重复卡片。
 */
@Entity(
    tableName = "web_bookmarks",
    indices = [
        Index(value = ["url"], unique = true, name = "index_web_bookmarks_url"),
        Index(value = ["createdAt"], name = "index_web_bookmarks_createdAt")
    ]
)
data class WebBookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    /** 规范化后的 http/https 链接（OkHttp HttpUrl.toString() 结果）。 */
    val url: String,
    /** 展示标题；抓取失败时回落为域名，永不为空白。 */
    val title: String,
    val description: String? = null,
    val imageUrl: String? = null,
    val siteName: String? = null,
    val faviconUrl: String? = null,
    /** 去掉 `www.` 的展示域名。 */
    val domain: String,
    /** [WebBookmarkReadingState.stored]。 */
    val readState: String = WebBookmarkReadingState.UNREAD.stored,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val lastOpenedAt: Long? = null,
    /** 最近一次抓取的失败原因（字符串）；成功时为 null。 */
    val fetchError: String? = null,
    /** 收藏 Tab 的「喜欢」红心；持久化到数据库并随备份/WebDAV 同步。 */
    val isFavorite: Boolean = false
)

/** 只读扩展属性，不是 Room 列（避免生成多余的 readingState 列）。 */
val WebBookmarkEntity.readingState: WebBookmarkReadingState
    get() = WebBookmarkReadingState.fromStored(readState)

/**
 * Open Graph / Twitter Cards / HTML 兜底解析后的网页预览。
 * 所有文本都已折叠空白并按上限截断；图片与 favicon 都经过 http/https 与 SSRF 校验。
 */
@Immutable
data class OpenGraphPreview(
    val url: String,
    val title: String,
    val description: String? = null,
    val imageUrl: String? = null,
    val siteName: String? = null,
    val faviconUrl: String? = null,
    val domain: String,
    /** 响应体是否在读满 128 KB 时被截断（界面无需展示，供日志与单测确认上限生效）。 */
    val truncated: Boolean = false
)

/** 抓取结果：成功带预览，失败带原因 / 细节 / HTTP 状态 / 底层异常（不吞）。 */
sealed interface OpenGraphFetchResult {
    data class Success(val preview: OpenGraphPreview) : OpenGraphFetchResult

    data class Failure(
        val url: String,
        val reason: OpenGraphFailureReason,
        val message: String,
        val httpStatus: Int? = null,
        val cause: Throwable? = null
    ) : OpenGraphFetchResult
}

/** 卡片墙 / 预览卡直接消费的不可变 UI 模型。 */
@Immutable
data class WebBookmarkCardUiModel(
    val id: Long = 0L,
    val url: String,
    val title: String,
    val description: String? = null,
    val imageUrl: String? = null,
    val siteName: String? = null,
    val faviconUrl: String? = null,
    val domain: String,
    val readingState: WebBookmarkReadingState = WebBookmarkReadingState.UNREAD,
    val createdAt: Long = 0L,
    val lastOpenedAt: Long? = null,
    val fetchError: String? = null,
    val isFavorite: Boolean = false
)

/** 分享 -> 抓取 -> 入库 的页面级状态。 */
@Immutable
sealed interface WebBookmarkShareUiState {
    data object Idle : WebBookmarkShareUiState

    data class Fetching(val url: String, val domain: String) : WebBookmarkShareUiState

    data class Ready(
        val bookmark: WebBookmarkCardUiModel,
        /** true 表示命中已有 URL，只刷新了元数据并保留原 id / 收藏时间。 */
        val reusedExisting: Boolean = false
    ) : WebBookmarkShareUiState

    data class Failed(
        val url: String?,
        val reason: OpenGraphFailureReason,
        val message: String
    ) : WebBookmarkShareUiState
}

/** 必应轻搜的请求载体：界面拿到后直接 `browser.open(request.url)`。 */
@Immutable
data class BingSearchRequest(
    val query: String,
    val url: String
)

fun WebBookmarkEntity.toUiModel(): WebBookmarkCardUiModel = WebBookmarkCardUiModel(
    id = id,
    url = url,
    title = title,
    description = description,
    imageUrl = imageUrl,
    siteName = siteName,
    faviconUrl = faviconUrl,
    domain = domain,
    readingState = readingState,
    createdAt = createdAt,
    lastOpenedAt = lastOpenedAt,
    fetchError = fetchError,
    isFavorite = isFavorite
)

fun WebBookmarkCardUiModel.toEntity(now: Long = System.currentTimeMillis()): WebBookmarkEntity = WebBookmarkEntity(
    id = id,
    url = url,
    title = title,
    description = description,
    imageUrl = imageUrl,
    siteName = siteName,
    faviconUrl = faviconUrl,
    domain = domain,
    readState = readingState.stored,
    createdAt = createdAt,
    updatedAt = now,
    lastOpenedAt = lastOpenedAt,
    fetchError = fetchError,
    isFavorite = isFavorite
)

/**
 * 把抓取成功的预览映射到实体。
 * 传入 [existing] 时保留原 id、原收藏时间与最近打开时间，只刷新元数据并清除旧错误。
 */
fun OpenGraphPreview.toEntity(
    existing: WebBookmarkEntity? = null,
    now: Long = System.currentTimeMillis(),
    readState: WebBookmarkReadingState? = null
): WebBookmarkEntity = WebBookmarkEntity(
    id = existing?.id ?: 0L,
    url = url,
    title = title.ifBlank { domain },
    description = description,
    imageUrl = imageUrl,
    siteName = siteName,
    faviconUrl = faviconUrl,
    domain = domain,
    readState = (readState ?: existing?.readingState ?: WebBookmarkReadingState.UNREAD).stored,
    createdAt = existing?.createdAt ?: now,
    updatedAt = now,
    lastOpenedAt = existing?.lastOpenedAt,
    fetchError = null,
    isFavorite = existing?.isFavorite ?: false
)

/** 文本规范化 / 截断工具：折叠所有空白与零宽字符，按 Unicode 码点截断，绝不劈开 emoji 代理对。 */
object WebBookmarkText {
    private val WHITESPACE_REGEX = Regex("[\\s\\p{Z}\\uFEFF]+")
    private val CONTROL_REGEX = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]")

    fun normalize(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        val withoutZeroWidth = raw.replace("\u200B", "")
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
        if (ellipsisCodePoints >= maxCodePoints) {
            return normalized.takeCodePoints(maxCodePoints)
        }
        val headEnd = normalized.offsetByCodePoints(0, maxCodePoints - ellipsisCodePoints)
        val head = normalized.substring(0, headEnd).trimEnd()
        return head + ellipsis
    }

    private fun String.takeCodePoints(count: Int): String {
        if (count <= 0) return ""
        val total = codePointCount(0, length)
        if (total <= count) return this
        return substring(0, offsetByCodePoints(0, count))
    }
}

/**
 * 从分享文本中提取 http/https 链接。
 *
 * 规则：
 * - 只接受 `http://` / `https://`，`javascript:`、`file:`、`content:`、`intent:` 等一律忽略；
 * - 用 OkHttp 解析并规范化（域名小写、补齐路径 `/`、百分号编码），解析失败即跳过；
 * - 拒绝带用户名 / 密码的链接（避免把凭据写进收藏或发往错误主机）；
 * - 自动剥掉句末中英文标点，但保留成对括号内的合法括号（如维基百科 `Foo_(bar)`）。
 */
object SharedTextUrlExtractor {
    private val CANDIDATE_REGEX = Regex("https?://[^\\s<>\"'`]+", RegexOption.IGNORE_CASE)
    private const val TRAILING_PUNCTUATION = ".,;:!?)]}，。；：！？、）】》」』”’…"

    fun extractAll(text: CharSequence?): List<String> {
        if (text == null) return emptyList()
        val raw = text.toString().take(WebBookmarkLimits.MAX_SHARED_TEXT_LENGTH)
        if (raw.isEmpty()) return emptyList()
        val urls = LinkedHashSet<String>()
        for (match in CANDIDATE_REGEX.findAll(raw)) {
            val candidate = trimTrailingPunctuation(match.value)
            if (candidate.length > WebBookmarkLimits.MAX_URL_LENGTH) continue
            val parsed = candidate.toHttpUrlOrNull() ?: continue
            if (parsed.scheme != "http" && parsed.scheme != "https") continue
            if (parsed.host.isBlank()) continue
            if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) continue
            val normalized = parsed.toString()
            if (normalized.length > WebBookmarkLimits.MAX_URL_LENGTH) continue
            urls.add(normalized)
        }
        return urls.toList()
    }

    fun extractFirst(text: CharSequence?): String? = extractAll(text).firstOrNull()

    private fun trimTrailingPunctuation(candidate: String): String {
        var end = candidate.length
        while (end > 0 && candidate[end - 1] in TRAILING_PUNCTUATION) {
            if (candidate[end - 1] == ')' && trailingParenBelongsToUrl(candidate, end)) break
            end--
        }
        return candidate.substring(0, end)
    }

    /** 判断当前 `)` 是否用于闭合链接内部先出现的 `(`（只在 scheme 之后计数）。 */
    private fun trailingParenBelongsToUrl(candidate: String, endExclusive: Int): Boolean {
        val schemeIndex = candidate.indexOf("://")
        val start = if (schemeIndex >= 0) schemeIndex + 3 else 0
        var open = 0
        var close = 0
        for (index in start until endExclusive) {
            when (candidate[index]) {
                '(' -> open++
                ')' -> close++
            }
        }
        return open >= close
    }
}

/**
 * 分享 Intent 的只读文本适配器（遵循 android-intent-security 要点）。
 *
 * - 只处理 `ACTION_SEND` 且 MIME 以 `text/` 开头的显式文本分享；不是分享 Intent 或缺失参数一律返回 null；
 * - 只读取纯文本 `EXTRA_TEXT` / `ClipData` 文本 / `EXTRA_SUBJECT`，绝不读取或启动嵌套 Intent，
 *   也不消费 `EXTRA_STREAM` 的 URI 授权；
 * - 调用方（见 INTEGRATION.md）必须在 `onCreate` 与 `onNewIntent`（`setIntent` 之后）走同一套校验；
 * - 异常类型的 extra 视为恶意/损坏输入并回落到下一文本来源，不让页面崩溃。
 */
object SharedIntentUrlReader {
    fun extractSharedUrl(intent: Intent?): String? {
        if (intent == null) return null
        if (intent.action != Intent.ACTION_SEND) return null
        val mime = intent.type?.lowercase(Locale.ROOT).orEmpty()
        if (mime.isNotEmpty() && !mime.startsWith("text/")) return null
        val text = readSharedText(intent) ?: return null
        return SharedTextUrlExtractor.extractFirst(text)
    }

    private fun readSharedText(intent: Intent): String? {
        // EXTRA_TEXT 可能被恶意 App 塞成非字符串类型：getCharSequenceExtra 会抛 ClassCastException，按不可信输入回落。
        val extraText = try {
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        } catch (e: RuntimeException) {
            null
        }
        if (!extraText.isNullOrBlank()) return extraText

        val clipData = intent.clipData
        if (clipData != null && clipData.itemCount > 0) {
            val item = clipData.getItemAt(0)
            val clipText = item.text?.toString() ?: item.htmlText
            if (!clipText.isNullOrBlank()) return clipText
        }

        val subject = try {
            intent.getStringExtra(Intent.EXTRA_SUBJECT)
        } catch (e: RuntimeException) {
            null
        }
        return subject?.takeIf { it.isNotBlank() }
    }
}

/**
 * 必应轻搜工具：把搜索框关键词规范化为 `https://cn.bing.com/search?q=...`。
 *
 * - 空白查询返回 null（不打开空白搜索页）；
 * - 折叠连续空白、去掉首尾空白、超过 400 字符截断；
 * - UTF-8 百分号编码，空格用 `%20`（不是 `+`），中文与 `&` / `=` / `+` 均正确转义。
 */
object BingSearchHelper {
    const val HOST: String = "cn.bing.com"
    const val SEARCH_PATH: String = "/search"
    const val BASE_URL: String = "https://$HOST$SEARCH_PATH"

    fun normalizeQuery(rawQuery: String): String {
        val collapsed = WebBookmarkText.normalize(rawQuery)
        if (collapsed.length <= WebBookmarkLimits.MAX_QUERY_LENGTH) return collapsed
        return collapsed.substring(0, WebBookmarkLimits.MAX_QUERY_LENGTH).trimEnd()
    }

    fun buildSearchUrl(rawQuery: String): String? {
        val query = normalizeQuery(rawQuery)
        if (query.isEmpty()) return null
        return "$BASE_URL?q=${encodeQuery(query)}"
    }

    fun buildRequest(rawQuery: String): BingSearchRequest? {
        val query = normalizeQuery(rawQuery)
        val url = buildSearchUrl(query) ?: return null
        return BingSearchRequest(query = query, url = url)
    }

    fun encodeQuery(query: String): String =
        URLEncoder.encode(query, "UTF-8")
            .replace("+", "%20")
            .replace("*", "%2A")
            .replace("%7E", "~")

    fun isBingSearchUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        if (parsed.scheme != "https") return false
        if (!parsed.host.equals(HOST, ignoreCase = true)) return false
        if (parsed.encodedPath != SEARCH_PATH) return false
        return !parsed.queryParameter("q").isNullOrBlank()
    }
}
