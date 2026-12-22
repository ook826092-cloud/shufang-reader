@file:Suppress("MagicNumber", "ReturnCount", "TooManyFunctions", "UnusedParameter")

package app.shufang.reader.shufang.feature.foliate

import android.content.Context
import android.content.Intent
import android.webkit.WebResourceResponse
import androidx.core.net.toUri
import androidx.webkit.WebViewAssetLoader
import app.shufang.reader.domain.model.Book
import app.shufang.reader.util.AppBrowser
import app.shufang.reader.util.epub.BookRenderSession
import java.io.File
import java.io.FileInputStream
import org.json.JSONArray
import org.json.JSONObject

internal const val FOLIATE_ORIGIN = "https://${BookRenderSession.ASSET_DOMAIN}"
internal const val FOLIATE_INDEX_URL = "$FOLIATE_ORIGIN/assets/foliate_fallback/index.html"
private const val FOLIATE_BOOK_PREFIX = "/foliate-book/"

/** 只读暴露 assets/foliate_fallback/ 目录内资源，不带外路径；其余路径一律拒绝。 */
internal class FoliateAssetPathHandler(private val context: Context) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val relative = path.substringBefore('?').substringBefore('#').trimStart('/')
        if (relative.isEmpty() || relative.contains("..") || relative.contains('\\')) return null
        val stream = runCatching {
            context.applicationContext.assets.open("foliate_fallback/$relative")
        }.getOrNull() ?: return null
        val mime = foliateAssetMimeType(relative)
        val encoding = if (mime.startsWith("text/") || mime.contains("javascript")) "utf-8" else null
        return WebResourceResponse(mime, encoding, stream).apply {
            responseHeaders = mapOf(
                "X-Content-Type-Options" to "nosniff",
                "Cache-Control" to "no-store"
            )
        }
    }
}

private fun foliateAssetMimeType(relative: String): String = when (relative.substringAfterLast('.', "").lowercase()) {
    "html" -> "text/html"
    "js", "mjs" -> "application/javascript"
    "css" -> "text/css"
    "txt", "md" -> "text/plain"
    "json" -> "application/json"
    else -> "application/octet-stream"
}

/** 只服务当前这一本书的字节流；请求路径不参与文件定位，杜绝目录穿越。 */
internal class FoliateBookPathHandler(
    private val bookFile: File?,
    private val mimeType: String
) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val relative = path.substringBefore('?').substringBefore('#').trimStart('/')
        if (!relative.startsWith("book")) return null
        val file = bookFile?.takeIf { it.isFile && it.length() > 0L } ?: return null
        return WebResourceResponse(mimeType, null, FileInputStream(file)).apply {
            responseHeaders = mapOf(
                "X-Content-Type-Options" to "nosniff",
                "Cache-Control" to "no-store"
            )
        }
    }
}

internal fun buildFoliateAssetLoader(
    context: Context,
    bookFile: File?,
    mimeType: String
): WebViewAssetLoader = WebViewAssetLoader.Builder()
    .setDomain(BookRenderSession.ASSET_DOMAIN)
    .addPathHandler("/assets/foliate_fallback/", FoliateAssetPathHandler(context))
    .addPathHandler(FOLIATE_BOOK_PREFIX, FoliateBookPathHandler(bookFile, mimeType))
    .build()

internal fun foliateBookUrl(formatHint: String): String = "$FOLIATE_ORIGIN${FOLIATE_BOOK_PREFIX}book.$formatHint"

/**
 * 页面内注入：把 foliate 桥接优先查找的 `window.ShufangNative.postMessage`
 * 转到 WebViewCompat.addWebMessageListener 注入的 `window.shufangNative`（不引入 addJavascriptInterface）。
 */
internal val FOLIATE_BRIDGE_SHIM_JS = """
window.ShufangNative = window.ShufangNative || {
  postMessage: function (message) {
    try { window.shufangNative.postMessage(String(message)); } catch (error) {}
  }
};
true;
""".trimIndent()

internal fun buildFoliateThemeJson(
    dark: Boolean,
    fontSize: Float,
    lineHeight: Float,
    fontFamily: String,
    flow: String
): JSONObject = JSONObject().apply {
    put("bg", if (dark) FoliateTheme.OLED_BG else FoliateTheme.LIGHT_BG)
    put("fg", if (dark) FoliateTheme.OLED_FG else FoliateTheme.LIGHT_FG)
    put("link", if (dark) FoliateTheme.OLED_LINK else FoliateTheme.LIGHT_LINK)
    put("fontSize", fontSize.coerceIn(12f, 30f).toDouble())
    put("lineHeight", lineHeight.coerceIn(1.2f, 2.6f).toDouble())
    put("fontFamily", fontFamily)
    put("flow", flow)
}

internal fun buildFoliateOpenPayloadJson(
    book: Book?,
    initialFraction: Float,
    theme: JSONObject
): String {
    val format = book?.format
    val formatHint = FoliateReaderLabPrefs.formatHint(format)
    val extension = FoliateReaderLabPrefs.extensionFor(format)
    val safeTitle = book?.title.orEmpty()
        .replace(Regex("[\\u0000-\\u001f<>\"/\\\\|*]"), "_")
        .trim()
        .take(80)
        .ifBlank { "book" }
    return JSONObject().apply {
        put("url", foliateBookUrl(formatHint))
        put("name", "$safeTitle.$extension")
        put("format", formatHint)
        put("theme", theme)
        if (initialFraction > 0.0005f) put("initialLocation", initialFraction.toDouble())
        put("detectFootnotes", true)
        put("hygiene", true)
    }.toString()
}

internal data class FoliateTocRow(val label: String, val href: String, val level: Int)

internal fun flattenToc(items: List<FoliateTocItem>, into: MutableList<FoliateTocRow> = mutableListOf()) {
    for (item in items) {
        into.add(FoliateTocRow(label = item.label, href = item.href, level = item.level))
        if (item.children.isNotEmpty()) flattenToc(item.children, into)
    }
}

internal fun openFoliateExternalLink(context: Context, href: String) {
    val uri = runCatching { href.trim().toUri() }.getOrNull() ?: return
    val scheme = uri.scheme?.lowercase() ?: return
    if (scheme == "http" || scheme == "https") {
        AppBrowser.open(context, uri.toString())
        return
    }
    if (scheme == "mailto" || scheme == "tel") {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
    }
}

/** 把网页桥接 `{v,type,payload}` 信封解析成 [FoliateReaderContract.kt] 的强类型事件。 */
internal object FoliateEventParser {
    fun parse(type: String, payload: JSONObject): FoliateReaderEvent? = when (type) {
        FoliateBridgeProtocol.TYPE_READY -> FoliateReaderEvent.Ready(parseReady(payload))
        FoliateBridgeProtocol.TYPE_RELOCATE -> FoliateReaderEvent.Relocate(parseRelocate(payload))
        FoliateBridgeProtocol.TYPE_FOOTNOTE -> FoliateReaderEvent.Footnote(parseFootnote(payload))
        FoliateBridgeProtocol.TYPE_EXTERNAL_LINK -> FoliateReaderEvent.ExternalLink(parseExternal(payload))
        FoliateBridgeProtocol.TYPE_ERROR -> FoliateReaderEvent.Error(parseError(payload))
        else -> null
    }

    private fun parseReady(payload: JSONObject): FoliateReadyEvent {
        val capabilities = mutableListOf<String>()
        val capabilityArray = payload.optJSONArray("capabilities") ?: JSONArray()
        for (index in 0 until capabilityArray.length()) {
            capabilities.add(capabilityArray.optString(index))
        }
        val idSource = intArrayOf(0)
        val toc = parseTocList(payload.optJSONArray("toc"), 0, idSource)
        return FoliateReadyEvent(
            engine = payload.optString("engine", "foliate-js"),
            engineVersion = payload.optString("engineVersion"),
            foliateCommit = payload.optString("foliateCommit"),
            format = FoliateBookFormat.fromNameOrHint(payload.optString("format")) ?: FoliateBookFormat.EPUB,
            title = payload.optString("title"),
            author = payload.optString("author"),
            language = payload.optString("language"),
            fixedLayout = payload.optBoolean("fixedLayout"),
            sectionCount = payload.optInt("sectionCount"),
            tocCount = payload.optInt("tocCount"),
            toc = toc,
            source = payload.optString("source"),
            capabilities = capabilities
        )
    }

    private fun parseTocList(array: JSONArray?, depth: Int, idSource: IntArray): List<FoliateTocItem> {
        if (array == null) return emptyList()
        val result = ArrayList<FoliateTocItem>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = idSource[0]++
            val children = parseTocList(item.optJSONArray("children"), depth + 1, idSource)
            result.add(
                FoliateTocItem(
                    id = id,
                    label = item.optString("label").ifBlank { item.optString("href") },
                    href = item.optString("href"),
                    level = item.optInt("level", depth),
                    children = children
                )
            )
        }
        return result
    }

    private fun parseRelocate(payload: JSONObject): FoliateRelocateEvent {
        val rawChapterId = payload.opt("chapterId")
        val chapterId = when (rawChapterId) {
            null -> null
            is Number -> rawChapterId.toInt()
            is String -> rawChapterId.toIntOrNull()
            else -> null
        }
        return FoliateRelocateEvent(
            cfi = payload.optString("cfi"),
            fraction = payload.optDouble("fraction", 0.0).toFloat().coerceIn(0f, 1f),
            percent100 = payload.optDouble("percent100", payload.optDouble("percent", 0.0) * 100.0)
                .toFloat().coerceIn(0f, 100f),
            sectionIndex = payload.optInt("sectionIndex", 0),
            sectionTotal = payload.optInt("sectionTotal", 0),
            chapterIndex = payload.optInt("chapterIndex", 0),
            chapterId = chapterId,
            chapterTitle = payload.optString("chapterTitle"),
            chapterHref = payload.optString("chapterHref"),
            page = payload.optInt("page", 0),
            totalPages = payload.optInt("totalPages", 0),
            remainingMinutes = payload.optInt("remainingMinutes", 0),
            atStart = payload.optBoolean("atStart"),
            atEnd = payload.optBoolean("atEnd")
        )
    }

    private fun parseFootnote(payload: JSONObject): FoliateFootnoteEvent = FoliateFootnoteEvent(
        href = payload.optString("href"),
        label = payload.optString("label"),
        title = payload.optString("title"),
        html = payload.optString("html"),
        text = payload.optString("text"),
        type = payload.optString("type", "footnote"),
        hidden = payload.optBoolean("hidden"),
        source = payload.optString("source", "foliate"),
        sectionIndex = payload.optInt("sectionIndex", 0),
        cfi = payload.optString("cfi")
    )

    private fun parseExternal(payload: JSONObject): FoliateExternalLinkEvent = FoliateExternalLinkEvent(
        href = payload.optString("href"),
        text = payload.optString("text"),
        title = payload.optString("title"),
        source = payload.optString("source", "foliate")
    )

    private fun parseError(payload: JSONObject): FoliateErrorEvent = FoliateErrorEvent(
        stage = payload.optString("stage"),
        code = payload.optString("code", "READER_ERROR"),
        message = payload.optString("message"),
        url = payload.optString("url")
    )
}
