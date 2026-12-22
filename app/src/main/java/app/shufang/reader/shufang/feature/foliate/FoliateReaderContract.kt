@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.foliate

// Modified by 随身书房 (2026-12-20): 第三引擎备用接入包（foliate-js，MIT）—— Kotlin 侧接口契约草案。
//
// 本文件只是「以后真要启用时」的清晰契约，不绑定任何上游类：
// - 不 import Compose / WebView / org.json / ReaderScreen；
// - 不接线到 ReaderScreen.kt，也不进入当前阅读主链路；
// - 真正的 WebView 适配器（注入 JsBridge、解析 JSON 信封、调用本接口实现）留待启用时新增。
//
// 对应网页薄桥接：app/src/main/assets/foliate_fallback/foliate-bridge.js
// 宿主协议对齐随身书房既有的 window.ShufangBridge / window.ShufangNative.postMessage 信封：
//   reader:ready / reader:relocate / reader:footnoteTap / reader:linkExternal / reader:error

/** 备用渲染核支持的电子书格式（基础识别；PDF 故意不纳入，保持包体精简）。 */
enum class FoliateBookFormat(val extension: String, val aliases: Set<String>) {
    EPUB("epub", setOf("epub")),
    MOBI("mobi", setOf("mobi", "azw", "prc")),
    AZW3("azw3", setOf("azw3", "kf8")),
    CBZ("cbz", setOf("cbz")),
    FB2("fb2", setOf("fb2", "fb2.zip", "fbz"));

    companion object {
        /** 按文件名（含 .fb2.zip）或显式格式提示做基础识别；未知返回 null。 */
        fun fromNameOrHint(value: String?): FoliateBookFormat? {
            val lower = value?.trim()?.lowercase().orEmpty()
            if (lower.isEmpty()) return null
            return entries.firstOrNull { format ->
                format.aliases.any { lower == it || lower.endsWith(".$it") }
            }
        }
    }
}

/** 版式流向：分页翻页 / 连续滚动。固定版式（CBZ 等 pre-paginated）由 foliate-fxl 接管，忽略此值。 */
enum class FoliateFlow { PAGINATED, SCROLLED }

/**
 * 受控主题令牌（与 md-engine 同一套冷白 / OLED，禁米黄）。
 *
 * 默认：[Light]（纯白 #FFFFFF / 正文 #0B0B0D / 链接 #0066CC）；
 * 夜间：[Oled]（纯黑 #000000 / 正文 #EDEDED / 链接 #409CFF）。
 *
 * 注意：网页桥接会把暖色米黄背景（如 #F5E6D3 / #FFF8EE）拒绝并回退到当前受控主题，
 * 同时通过 [FoliateThemeResult.warmColorRejected] 留痕；原生侧请只从上表两套令牌取值。
 */
data class FoliateTheme(
    val bg: String = "#FFFFFF",
    val fg: String = "#0B0B0D",
    val link: String = "#0066CC",
    val fontSize: Int = 18,
    val lineHeight: Float = 1.75f,
    val fontFamily: String = "serif",
    val flow: FoliateFlow = FoliateFlow.PAGINATED
) {
    companion object {
        const val LIGHT_BG = "#FFFFFF"
        const val LIGHT_FG = "#0B0B0D"
        const val LIGHT_LINK = "#0066CC"
        const val OLED_BG = "#000000"
        const val OLED_FG = "#EDEDED"
        const val OLED_LINK = "#409CFF"

        const val DEFAULT_FONT_SIZE = 18
        const val MIN_FONT_SIZE = 12
        const val MAX_FONT_SIZE = 30
        const val DEFAULT_LINE_HEIGHT = 1.75f
        const val MIN_LINE_HEIGHT = 1.2f
        const val MAX_LINE_HEIGHT = 2.6f
        const val DEFAULT_FONT_FAMILY = "serif" // serif / sans / kai 或受控字体栈

        val Light = FoliateTheme(
            bg = LIGHT_BG, fg = LIGHT_FG, link = LIGHT_LINK,
            fontSize = DEFAULT_FONT_SIZE, lineHeight = DEFAULT_LINE_HEIGHT,
            fontFamily = DEFAULT_FONT_FAMILY, flow = FoliateFlow.PAGINATED
        )
        val Oled = FoliateTheme(
            bg = OLED_BG, fg = OLED_FG, link = OLED_LINK,
            fontSize = DEFAULT_FONT_SIZE, lineHeight = DEFAULT_LINE_HEIGHT,
            fontFamily = DEFAULT_FONT_FAMILY, flow = FoliateFlow.PAGINATED
        )
    }
}

/** 跳转目标：CFI 字符串 / 总进度分数（0..1）/ 章节 href / 章节序号。 */
sealed interface FoliateLocator {
    data class Cfi(val cfi: String) : FoliateLocator
    data class Fraction(val value: Float) : FoliateLocator
    data class Href(val href: String) : FoliateLocator
    data class Section(val index: Int) : FoliateLocator
}

/** 打开参数（与网页侧 openBook(url, options) 一一对应）。 */
data class FoliateOpenOptions(
    val formatHint: FoliateBookFormat? = null,
    /** 覆盖文件名（用于无扩展名的本地虚拟源路径，帮助识别 CBZ / FB2 / AZW3）。 */
    val displayName: String? = null,
    val theme: FoliateTheme = FoliateTheme.Light,
    /** 打开后立即恢复到的位置（书签 / 上次进度）。 */
    val initialLocation: FoliateLocator? = null,
    /** 是否启用语义化 + 私有脚注识别（默认开启）。 */
    val detectFootnotes: Boolean = true,
    /** 是否启用薄预处理（清除回流章节 position: fixed、压住写死像素宽；默认开启）。 */
    val hygiene: Boolean = true
)

data class FoliateTocItem(
    val id: Int,
    val label: String,
    val href: String,
    val level: Int,
    val children: List<FoliateTocItem> = emptyList()
)

/** reader:ready —— 书名 / 作者 / 语言 / 目录 TOC / 格式能力。 */
data class FoliateReadyEvent(
    val engine: String = "foliate-js",
    val engineVersion: String,
    val foliateCommit: String,
    val format: FoliateBookFormat,
    val title: String,
    val author: String,
    val language: String,
    val fixedLayout: Boolean,
    val sectionCount: Int,
    val tocCount: Int,
    val toc: List<FoliateTocItem>,
    val source: String,
    val capabilities: List<String> = emptyList()
)

/** reader:relocate —— 章节 / 进度 / CFI。 */
data class FoliateRelocateEvent(
    val cfi: String,
    val fraction: Float,
    /** 0..100 的百分比，便于直接显示「已读 xx%」。 */
    val percent100: Float,
    val sectionIndex: Int,
    val sectionTotal: Int,
    val chapterIndex: Int,
    val chapterId: Int?,
    val chapterTitle: String,
    val chapterHref: String,
    val page: Int,
    val totalPages: Int,
    val remainingMinutes: Int,
    val atStart: Boolean,
    val atEnd: Boolean
)

/** reader:footnoteTap —— 脚注弹层数据（已清洗 html / 纯文本 text 双轨）。 */
data class FoliateFootnoteEvent(
    val href: String,
    val label: String,
    val title: String,
    val html: String,
    val text: String,
    /** footnote / endnote / note / biblioentry / definition */
    val type: String,
    val hidden: Boolean,
    /** foliate / duokan-alt / weread-attr */
    val source: String,
    val sectionIndex: Int,
    val cfi: String
)

/** reader:linkExternal —— 外链统一交给 MochiBrowserSheet，不在阅读 WebView 内打开。 */
data class FoliateExternalLinkEvent(
    val href: String,
    val text: String,
    val title: String,
    val source: String = "foliate"
)

/** reader:error —— 结构化失败（打开 / 跳转 / 脚注提取），绝不吞异常。 */
data class FoliateErrorEvent(
    val stage: String,
    val code: String,
    val message: String,
    val url: String
)

/** 网页桥接回传的全部事件总和。 */
sealed interface FoliateReaderEvent {
    val event: String

    data class Ready(val payload: FoliateReadyEvent) : FoliateReaderEvent {
        override val event: String = "ready"
    }
    data class Relocate(val payload: FoliateRelocateEvent) : FoliateReaderEvent {
        override val event: String = "relocate"
    }
    data class Footnote(val payload: FoliateFootnoteEvent) : FoliateReaderEvent {
        override val event: String = "footnote"
    }
    data class ExternalLink(val payload: FoliateExternalLinkEvent) : FoliateReaderEvent {
        override val event: String = "externalLink"
    }
    data class Error(val payload: FoliateErrorEvent) : FoliateReaderEvent {
        override val event: String = "error"
    }
}

fun interface FoliateEventListener {
    fun onEvent(event: FoliateReaderEvent)
}

/** openBook 结果：成功携带 ready 载荷；失败携带结构化 error。 */
sealed interface FoliateOpenResult {
    data class Opened(val ready: FoliateReadyEvent) : FoliateOpenResult
    data class Failed(val error: FoliateErrorEvent) : FoliateOpenResult
}

/** goTo / prev / next 结果。 */
sealed interface FoliateNavigateResult {
    data class Moved(val sectionIndex: Int?, val cfi: String) : FoliateNavigateResult
    data class Failed(val error: FoliateErrorEvent) : FoliateNavigateResult
}

data class FoliateThemeResult(
    val applied: FoliateTheme,
    val warmColorRejected: Boolean
)

/** getState 快照：给原生 chrome（进度条、目录高亮、恢复进度）读取。 */
data class FoliateState(
    val ready: Boolean,
    val opening: Boolean,
    val format: FoliateBookFormat?,
    val url: String,
    val title: String,
    val author: String,
    val language: String,
    val fixedLayout: Boolean,
    val sectionCount: Int,
    val tocCount: Int,
    val cfi: String,
    val fraction: Float,
    val percent100: Float,
    val chapterTitle: String,
    val sectionIndex: Int,
    val theme: FoliateTheme,
    val warmColorRejected: Boolean,
    val detectFootnotes: Boolean,
    val hygiene: Boolean,
    val hooks: List<String>
)

/**
 * 第三引擎备胎接口。未来启用时由单独的 `FoliateReaderAdapter`（WebView + JsBridge）实现；
 * 当前只定义契约，不接入 ReaderScreen。
 */
interface FoliateReaderEngine {
    val isReady: Boolean

    /** 订阅桥接回传事件；返回注销函数。 */
    fun addListener(listener: FoliateEventListener): () -> Unit

    suspend fun openBook(url: String, options: FoliateOpenOptions = FoliateOpenOptions()): FoliateOpenResult

    suspend fun goTo(target: FoliateLocator): FoliateNavigateResult

    suspend fun prev(): FoliateNavigateResult

    suspend fun next(): FoliateNavigateResult

    suspend fun setTheme(theme: FoliateTheme): FoliateThemeResult

    suspend fun getState(): FoliateState

    suspend fun getToc(): List<FoliateTocItem>

    fun close()
}

/**
 * 网页桥接协议常量 + 单一入口脚本构造。
 *
 * 网页侧同时提供 window.FoliateReader / window.__shufangFoliate.invoke(method, payloadJsonString)；
 * Native 只需一个 evaluateJavascript 即可调用：
 *
 * ```kotlin
 * webView.evaluateJavascript(
 *     FoliateBridgeProtocol.invokeScript("openBook", """{"url":"…","theme":"oled"}"""),
 *     null
 * )
 * ```
 */
object FoliateBridgeProtocol {
    const val ASSETS_DIR = "foliate_fallback"
    const val INDEX_ASSET = "foliate_fallback/index.html"
    const val VIRTUAL_ORIGIN_INDEX = "https://reader.local/foliate_fallback/index.html"

    const val JS_API = "FoliateReader"
    const val JS_SINGLE_ENTRY = "__shufangFoliate"
    const val JS_BRIDGE = "ShufangBridge"
    const val JS_NATIVE = "ShufangNative"

    // Web → Native 事件信封 type（与 md-engine / 主文档 §6.8 保持一致）
    const val TYPE_READY = "reader:ready"
    const val TYPE_RELOCATE = "reader:relocate"
    const val TYPE_FOOTNOTE = "reader:footnoteTap"
    const val TYPE_EXTERNAL_LINK = "reader:linkExternal"
    const val TYPE_ERROR = "reader:error"

    // 对应的 ShufangBridge 直接方法名
    const val BRIDGE_READY = "onReady"
    const val BRIDGE_RELOCATE = "onRelocate"
    const val BRIDGE_FOOTNOTE = "onFootnoteTap" // 兼容别名 onFootnote
    const val BRIDGE_EXTERNAL_LINK = "onExternalLink"
    const val BRIDGE_ERROR = "onError"

    // Native → Web 方法名（window.__shufangFoliate.invoke(method, payloadJsonString)）
    const val METHOD_OPEN_BOOK = "openBook"
    const val METHOD_GO_TO = "goTo"
    const val METHOD_PREV = "prev"
    const val METHOD_NEXT = "next"
    const val METHOD_SET_THEME = "setTheme"
    const val METHOD_GET_STATE = "getState"
    const val METHOD_GET_TOC = "getToc"
    const val METHOD_CLOSE_BOOK = "closeBook"

    /** 生成单一入口调用脚本：第二个参数始终是 JSON 字符串（不是裸对象）。 */
    fun invokeScript(method: String, payloadJson: String): String =
        "window.$JS_SINGLE_ENTRY && window.$JS_SINGLE_ENTRY.invoke(${jsonQuote(method)}, ${jsonQuote(payloadJson)})"

    /** 最小 JSON 字符串转义（不引入 org.json，保持契约纯净）。 */
    fun jsonQuote(value: String): String {
        val sb = StringBuilder(value.length + 16)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (ch.code < 0x20) sb.append("\\u").append(ch.code.toString(16).padStart(4, '0')) else sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }
}
