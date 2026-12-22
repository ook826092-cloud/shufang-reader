@file:Suppress(
    "CyclomaticComplexMethod",
    "FunctionNaming",
    "LongMethod",
    "LongParameterList",
    "MagicNumber",
    "MaxLineLength"
)

package app.shufang.reader.ui.reader

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import app.shufang.reader.R
import app.shufang.reader.ui.components.AppToastBus
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.webkit.WebViewAssetLoader
import app.shufang.reader.shufang.feature.diagnostics.ShufangLogCenter
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownEditEntry
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownEditMode
import app.shufang.reader.shufang.net.SsrfGuard
import app.shufang.reader.shufang.net.SsrfUrlSafetyResult
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.util.epub.BookRenderSession
import app.shufang.reader.util.markdown.MarkdownEngineAssetPathHandler
import app.shufang.reader.util.markdown.MarkdownEnginePolicy
import app.shufang.reader.util.markdown.MarkdownSnapshotStore
import app.shufang.reader.util.markdown.MarkdownTaskStateStore
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Thin command queue between Compose and the md-engine WebView.
 * Commands issued before the engine reports ready are executed in order after `onReady`.
 */
internal class MarkdownEngineController {
    private var webView: WebView? = null
    private var pageLoaded = false
    private var ready = false
    private val pending = ArrayDeque<String>()

    internal fun attach(view: WebView) {
        webView = view
        pageLoaded = false
        ready = false
        pending.clear()
    }

    internal fun detach(view: WebView) {
        if (webView === view) {
            webView = null
            pageLoaded = false
            ready = false
            pending.clear()
        }
    }

    /** Called from onPageFinished after the bridge shim is injected; flushes queued commands. */
    internal fun markPageLoaded() {
        pageLoaded = true
        while (pending.isNotEmpty()) {
            val js = pending.removeFirst()
            eval(js)
        }
    }

    internal fun markReady() {
        ready = true
    }

    internal fun reset() {
        ready = false
        pending.clear()
    }

    internal fun openDocument(payload: JSONObject) {
        queue("window.__shufangMd && window.__shufangMd.invoke('open', ${JSONObject.quote(payload.toString())})")
    }

    internal fun applyStyle(styleJson: String) {
        queue("window.ShufangMd && window.ShufangMd.applyStyle(${JSONObject.quote(styleJson)})")
    }

    internal fun setExternalImages(enabled: Boolean) {
        queue("window.ShufangMd && window.ShufangMd.setExternalImages($enabled)")
    }

    internal fun goToAnchor(anchor: String?, headingIndex: Int) {
        val js = markdownAnchorNavigationJs(anchor, headingIndex) ?: return
        queue(js)
    }

    internal fun goToRatio(ratio: Float) {
        val clamped = ratio.coerceIn(0f, 1f)
        queue("window.ShufangMd && window.ShufangMd.restore({scrollRatio:$clamped})")
    }

    internal fun evaluate(js: String) {
        val view = webView ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) view.evaluateJavascript(js, null)
        else view.post { view.evaluateJavascript(js, null) }
    }

    private fun queue(js: String) {
        if (pageLoaded && webView != null) eval(js) else pending.addLast(js)
    }

    private fun eval(js: String) {
        val view = webView ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) view.evaluateJavascript(js, null)
        else view.post { view.evaluateJavascript(js, null) }
    }
}

/**
 * Builds the JS that navigates a TOC entry. The anchor is tried first (it may match the
 * engine's own slug or a legacy parser slug); when the engine cannot resolve it the
 * heading index fallback is always evaluated instead of being shadowed by a non-null anchor.
 */
internal fun markdownAnchorNavigationJs(anchor: String?, headingIndex: Int): String? {
    val opts = "{smooth:true,flash:true}"
    val anchorCall = anchor?.takeIf { it.isNotBlank() }?.let {
        "window.ShufangMd && window.ShufangMd.goToAnchor(${JSONObject.quote(it)},$opts)"
    }
    val headingCall = headingIndex.takeIf { it >= 0 }?.let {
        "window.ShufangMd && window.ShufangMd.goToHeading($it,$opts)"
    }
    return when {
        anchorCall != null && headingCall != null -> "($anchorCall) || $headingCall"
        anchorCall != null -> anchorCall
        headingCall != null -> headingCall
        else -> null
    }
}

private data class MarkdownEngineCallbacks(
    val onRelocate: (percent: Float, headingId: String, chapterIndex: Int) -> Unit,
    val onExternalLink: (String) -> Unit,
    val onExternalImagesEnabled: () -> Unit,
    val onReady: () -> Unit,
    val onError: (String) -> Unit
)

private class MarkdownJsBridge(private val callback: (String, JSONObject) -> Unit) {
    @JavascriptInterface
    fun emit(method: String, payloadJson: String) {
        val payload = runCatching { JSONObject(payloadJson.ifBlank { "{}" }) }.getOrDefault(JSONObject())
        callback(method, payload)
    }
}

/** Serves `assets/md_engine/assets/<relative>` from the book's immutable snapshot assets directory. */
internal class SnapshotAssetsPathHandler(private val rootDir: File?) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val decoded = Uri.decode(path.substringBefore('?').substringBefore('#'))
        val relative = MarkdownEnginePolicy.normalizeSnapshotPath(decoded) ?: return null
        val root = rootDir?.let { runCatching { it.canonicalFile }.getOrNull() } ?: return null
        if (!root.isDirectory) return null
        val file = runCatching { File(root, relative).canonicalFile }.getOrNull() ?: return null
        if (!file.toPath().startsWith(root.toPath()) || !file.isFile) return null
        if (file.length() <= 0L || file.length() > MAX_ASSET_BYTES) return null
        val mime = MarkdownEnginePolicy.mimeTypeFor(relative) ?: return null
        if (relative.substringAfterLast('.', "").equals("svg", ignoreCase = true)) {
            if (file.length() > MarkdownEnginePolicy.MAX_SVG_BYTES) return null
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
            if (MarkdownEnginePolicy.isDynamicSvg(text)) return null
        }
        return WebResourceResponse(mime, null, FileInputStream(file)).apply {
            responseHeaders = mapOf(
                "X-Content-Type-Options" to "nosniff",
                "Cache-Control" to "private, max-age=300",
                "Content-Security-Policy" to "default-src 'none'; style-src 'unsafe-inline'"
            )
        }
    }

    private companion object {
        const val MAX_ASSET_BYTES = 32L * 1024L * 1024L
    }
}

/**
 * Builds the asset loader for md-engine. The snapshot handler is registered **before** the
 * APK asset handler because `WebViewAssetLoader` returns the first non-null match and
 * `AssetsPathHandler` answers missing files with an empty 404 response instead of null.
 * The APK handler is also narrowed to `/assets/md_engine/` so no other packaged asset is exposed.
 */
internal fun buildMarkdownEngineAssetLoader(
    context: Context,
    assetsDirectory: File?,
    documentFile: File?
): WebViewAssetLoader = WebViewAssetLoader.Builder()
    .setDomain(BookRenderSession.ASSET_DOMAIN)
    .addPathHandler("/assets/md_engine/assets/", SnapshotAssetsPathHandler(assetsDirectory))
    .addPathHandler("/assets/md_engine/", MarkdownEngineAssetPathHandler(context))
    .addPathHandler("/md-document/", MarkdownDocumentPathHandler(documentFile))
    .build()

/** Serves the snapshot `document.md` to `ShufangMd.openUrl` so large books never cross the JS bridge. */
private class MarkdownDocumentPathHandler(private val documentFile: File?) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val relative = Uri.decode(path.substringBefore('?').substringBefore('#'))
        if (relative.trimStart('/') != "document.md") return null
        val file = documentFile?.takeIf {
            it.isFile && it.length() in 1L..MarkdownEnginePolicy.MAX_MARKDOWN_BYTES
        } ?: return null
        return WebResourceResponse("text/markdown", "utf-8", FileInputStream(file)).apply {
            responseHeaders = mapOf(
                "X-Content-Type-Options" to "nosniff",
                "Cache-Control" to "no-store"
            )
        }
    }
}

/** SSRF-guarded external static SVG fetcher. No cookies, no redirects, bounded size. */
internal object MarkdownExternalSvgFetcher {
    internal sealed interface Result {
        data class Ok(val text: String) : Result
        data class Rejected(val reason: String) : Result
    }

    private val guard = SsrfGuard()

    /** Lazy so the client is built after Application.onCreate initializes ShufangLogCenter. */
    private val client: OkHttpClient by lazy { buildClient() }

    internal fun buildClient(): OkHttpClient = ShufangLogCenter.attachNetworkInterceptor(OkHttpClient.Builder())
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = guard.resolveForConnection(hostname)
        })
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    fun fetch(rawUrl: String): Result {
        if (!MarkdownEnginePolicy.isSafeExternalImageUrl(rawUrl)) return Result.Rejected("blocked")
        if (guard.validate(rawUrl, resolveDns = true) is SsrfUrlSafetyResult.Blocked) {
            return Result.Rejected("blocked")
        }
        return try {
            val request = Request.Builder()
                .url(rawUrl)
                .header("Accept", "image/svg+xml,image/*;q=0.8")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.code in 300..399) return Result.Rejected("blocked")
                if (!response.isSuccessful) return Result.Rejected("error")
                val body = response.body ?: return Result.Rejected("error")
                if (body.contentLength() > MarkdownEnginePolicy.MAX_SVG_BYTES) return Result.Rejected("too_large")
                val bytes = body.byteStream().use { readBounded(it, MarkdownEnginePolicy.MAX_SVG_BYTES) }
                    ?: return Result.Rejected("too_large")
                val text = bytes.toString(Charsets.UTF_8)
                if (!text.contains("<svg", ignoreCase = true)) return Result.Rejected("error")
                if (MarkdownEnginePolicy.isDynamicSvg(text)) return Result.Rejected("dynamic")
                Result.Ok(text)
            }
        } catch (_: Exception) {
            Result.Rejected("error")
        }
    }

    private fun readBounded(input: java.io.InputStream, limit: Int): ByteArray? {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (output.size() + count > limit) return null
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}

/**
 * SSRF-guarded external raster image fetcher. WebView never performs the external request
 * itself: resolving/validating and connecting happen through the same guarded OkHttp DNS,
 * redirects are re-validated hop by hop, and the body is bounded and type-checked here.
 */
internal object MarkdownExternalImageFetcher {
    private const val MAX_REDIRECTS = 3
    private const val MAX_BYTES = 8L * 1024L * 1024L
    private const val CONNECT_TIMEOUT_SECONDS = 6L
    private const val READ_TIMEOUT_SECONDS = 10L
    private const val CALL_TIMEOUT_SECONDS = 15L
    private const val REDIRECT_CODE_MIN = 300
    private const val REDIRECT_CODE_MAX = 399
    private const val WEBP_TAG_START = 8
    private const val WEBP_TAG_END = 12
    private val PNG_PREFIX = byteArrayOf(0x89.toByte()) + "PNG".toByteArray(Charsets.US_ASCII)
    private val JPEG_PREFIX = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val GIF_PREFIX = "GIF8".toByteArray(Charsets.US_ASCII)
    private val RIFF_PREFIX = "RIFF".toByteArray(Charsets.US_ASCII)
    private val WEBP_TAG = "WEBP".toByteArray(Charsets.US_ASCII)
    private val BMP_PREFIX = "BM".toByteArray(Charsets.US_ASCII)

    private val guard = SsrfGuard()

    /** Lazy so the client is built after Application.onCreate initializes ShufangLogCenter. */
    private val client: OkHttpClient by lazy { buildClient() }

    internal fun buildClient(): OkHttpClient = ShufangLogCenter.attachNetworkInterceptor(OkHttpClient.Builder())
        .dns(Dns { hostname -> guard.resolveForConnection(hostname) })
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    private sealed interface HopResult {
        data class Redirect(val next: String) : HopResult
        data class Done(val response: WebResourceResponse) : HopResult
        data object Reject : HopResult
    }

    fun fetch(rawUrl: String): WebResourceResponse? {
        var current = rawUrl.trim().takeIf { MarkdownEnginePolicy.isSafeExternalImageUrl(it) } ?: return null
        var redirects = 0
        var result: WebResourceResponse? = null
        var finished = false
        while (!finished) {
            when (val hop = fetchHop(current)) {
                is HopResult.Done -> { result = hop.response; finished = true }
                HopResult.Reject -> finished = true
                is HopResult.Redirect -> {
                    val allowed = redirects < MAX_REDIRECTS &&
                        MarkdownEnginePolicy.isSafeExternalImageUrl(hop.next)
                    if (allowed) {
                        current = hop.next
                        redirects++
                    } else {
                        finished = true
                    }
                }
            }
        }
        return result
    }

    private fun fetchHop(rawUrl: String): HopResult {
        val blocked = guard.validate(rawUrl, resolveDns = false) is SsrfUrlSafetyResult.Blocked
        val httpUrl = if (blocked) null else rawUrl.toHttpUrlOrNull()
        return if (httpUrl == null) {
            HopResult.Reject
        } else {
            val request = Request.Builder().url(httpUrl).header("Accept", "image/*;q=0.8").build()
            try {
                client.newCall(request).execute().use { response -> classify(httpUrl, response) }
            } catch (_: Exception) {
                HopResult.Reject
            }
        }
    }

    private fun classify(httpUrl: okhttp3.HttpUrl, response: okhttp3.Response): HopResult = when {
        response.code in REDIRECT_CODE_MIN..REDIRECT_CODE_MAX -> {
            val location = response.header("Location")?.trim().orEmpty()
            val next = if (location.isEmpty()) null else httpUrl.resolve(location)?.toString()
            if (next != null && MarkdownEnginePolicy.isSafeExternalImageUrl(next)) {
                HopResult.Redirect(next)
            } else {
                HopResult.Reject
            }
        }
        !response.isSuccessful -> HopResult.Reject
        else -> buildImageResponse(response) ?: HopResult.Reject
    }

    private fun buildImageResponse(response: okhttp3.Response): HopResult? {
        val mime = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        val body = response.body ?: return null
        val allowed = mime.startsWith("image/") && !mime.contains("svg") && body.contentLength() <= MAX_BYTES
        val bytes = if (allowed) readBounded(body.byteStream(), MAX_BYTES.toInt()) else null
        return bytes?.takeIf(::looksLikeRasterImage)?.let { imageBytes ->
            HopResult.Done(WebResourceResponse(mime, null, ByteArrayInputStream(imageBytes)).apply {
                responseHeaders = mapOf(
                    "X-Content-Type-Options" to "nosniff",
                    "Cache-Control" to "private, max-age=300"
                )
            })
        }
    }

    private fun looksLikeRasterImage(bytes: ByteArray): Boolean {
        fun startsWith(prefix: ByteArray): Boolean =
            bytes.size >= prefix.size && prefix.indices.all { bytes[it] == prefix[it] }
        return startsWith(PNG_PREFIX) || startsWith(JPEG_PREFIX) || startsWith(GIF_PREFIX) ||
            (startsWith(RIFF_PREFIX) && bytes.size >= WEBP_TAG_END &&
                bytes.copyOfRange(WEBP_TAG_START, WEBP_TAG_END).contentEquals(WEBP_TAG)) ||
            startsWith(BMP_PREFIX)
    }

    private fun readBounded(input: java.io.InputStream, limit: Int): ByteArray? {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (output.size() + count > limit) return null
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}

internal fun buildMarkdownEngineStyleJson(
    dark: Boolean,
    fontSize: Float,
    lineHeight: Float,
    marginX: Float,
    firstLineIndent: Float,
    fontFamily: String = "serif"
): String = JSONObject()
    .put("theme", if (dark) "oled" else "morning")
    .put("fontSize", fontSize.coerceIn(14f, 26f).toDouble())
    .put("lineHeight", lineHeight.coerceIn(1.4f, 2.4f).toDouble())
    .put("marginX", marginX.coerceIn(12f, 64f).toDouble())
    .put("indent", if (firstLineIndent > 0f) firstLineIndent.coerceIn(0f, 3f).toDouble() else false)
    .put("fontFamily", fontFamily)
    .toString()

private val ENGINE_ORIGIN = "https://${BookRenderSession.ASSET_DOMAIN}"
private val READER_URL = "$ENGINE_ORIGIN/assets/md_engine/reader.html"
private val DOCUMENT_URL = "$ENGINE_ORIGIN/md-document/document.md"
private val ASSET_BASE_URL = "$ENGINE_ORIGIN/assets/md_engine/assets/"

/**
 * Injected before `ShufangMd.open`. Only the events native actually owns are bridged;
 * SVG/image lightbox and footnote preview keep md-engine's built-in overlays because
 * this shim intentionally omits `onSvgTap`, `onImageTap` and `onFootnoteTap`.
 */
private val BRIDGE_SHIM_JS = """
window.ShufangBridge = {
  onReady: function (p) { window.MarkdownNativeBridge.emit('onReady', JSON.stringify(p || {})); },
  onToc: function (p) { window.MarkdownNativeBridge.emit('onToc', JSON.stringify(p || {})); },
  onRelocate: function (p) { window.MarkdownNativeBridge.emit('onRelocate', JSON.stringify(p || {})); },
  onExternalLink: function (p) { window.MarkdownNativeBridge.emit('onExternalLink', JSON.stringify(p || {})); },
  onCopyText: function (p) { window.MarkdownNativeBridge.emit('onCopyText', JSON.stringify(p || {})); },
  onTaskToggle: function (p) { window.MarkdownNativeBridge.emit('onTaskToggle', JSON.stringify(p || {})); },
  onRequestExternalImages: function (p) { window.MarkdownNativeBridge.emit('onRequestExternalImages', JSON.stringify(p || {})); },
  onExternalSvgRequest: function (p) { window.MarkdownNativeBridge.emit('onExternalSvgRequest', JSON.stringify(p || {})); },
  onError: function (p) { window.MarkdownNativeBridge.emit('onError', JSON.stringify(p || {})); }
};
true;
""".trimIndent()

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun MarkdownEngineReader(
    bookId: String,
    documentPath: String,
    contentRevision: Long,
    controller: MarkdownEngineController,
    dark: Boolean,
    fontSize: Float,
    lineHeight: Float,
    marginX: Float,
    firstLineIndent: Float,
    initialRestoreRatio: Float?,
    externalImages: Boolean,
    onExternalImagesEnabled: () -> Unit,
    onRelocate: (percent: Float, headingId: String, chapterIndex: Int) -> Unit,
    onExternalLink: (String) -> Unit,
    onReady: () -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val viewedKey = Triple(bookId, documentPath, contentRevision)
    val taskStates = remember(bookId) {
        mutableStateMapOf<String, Boolean>().apply { putAll(MarkdownTaskStateStore.load(context, bookId)) }
    }
    val callbacksState = rememberUpdatedState(
        MarkdownEngineCallbacks(
            onRelocate = onRelocate,
            onExternalLink = onExternalLink,
            onExternalImagesEnabled = onExternalImagesEnabled,
            onReady = onReady,
            onError = onError
        )
    )
    val styleState = rememberUpdatedState(
        buildMarkdownEngineStyleJson(dark, fontSize, lineHeight, marginX, firstLineIndent)
    )
    val externalImagesState = rememberUpdatedState(externalImages)
    val documentFile = remember(documentPath, contentRevision) { File(documentPath) }
    val assetsDirectory = remember(documentPath, contentRevision) { documentFile.parentFile?.let { File(it, "assets") } }
    var openedOnce by remember(viewedKey) { mutableStateOf(false) }
    var pageFinished by remember(viewedKey) { mutableStateOf(false) }

    fun openPayload(): JSONObject = JSONObject().apply {
        put("url", DOCUMENT_URL)
        put("theme", if (dark) "oled" else "morning")
        put("style", JSONObject(styleState.value))
        put("assetBase", ASSET_BASE_URL)
        put("externalImages", externalImagesState.value)
        put("taskStates", JSONObject().apply {
            taskStates.forEach { (key, checked) -> put(key, checked) }
        })
        if (initialRestoreRatio != null && initialRestoreRatio > 0.001f) {
            put("restore", JSONObject().put("scrollRatio", initialRestoreRatio.coerceIn(0f, 1f).toDouble()))
        }
    }

    val webViewHolder = remember(viewedKey) {
        val view = WebView(context)
        val webSettings = view.getSettings()
        webSettings.setAllowFileAccess(false)
        webSettings.setAllowContentAccess(false)
        with(view) {
            setBackgroundColor(if (dark) Color.BLACK else Color.WHITE)
            overScrollMode = View.OVER_SCROLL_NEVER
            webSettings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                mediaPlaybackRequiresUserGesture = true
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
                textZoom = 100
                loadWithOverviewMode = false
                useWideViewPort = true
                cacheMode = WebSettings.LOAD_NO_CACHE
                setGeolocationEnabled(false)
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            val assetLoader = buildMarkdownEngineAssetLoader(context, assetsDirectory, documentFile)
            addJavascriptInterface(
                MarkdownJsBridge { method, payload ->
                    mainHandler.post {
                        when (method) {
                            "onReady" -> {
                                openedOnce = true
                                controller.markReady()
                                callbacksState.value.onReady()
                            }
                            "onToc" -> Unit
                            "onRelocate" -> callbacksState.value.onRelocate(
                                payload.optDouble("percent", 0.0).toFloat(),
                                payload.optString("headingId"),
                                payload.optInt("chapterIndex", 0)
                            )
                            "onExternalLink" -> payload.optString("href")
                                .takeIf(String::isNotBlank)
                                ?.let(callbacksState.value.onExternalLink)
                            "onCopyText" -> copyMarkdownText(context, payload.optString("text"))
                            "onTaskToggle" -> {
                                val key = payload.optString("key").takeIf { it.isNotBlank() }
                                    ?: payload.optInt("id", -1).takeIf { it >= 0 }?.let { "t:legacy#$it" }
                                if (key != null) {
                                    val checked = payload.optBoolean("checked", false)
                                    taskStates[key] = checked
                                    MarkdownTaskStateStore.save(context, bookId, taskStates)
                                }
                            }
                            "onRequestExternalImages" -> callbacksState.value.onExternalImagesEnabled()
                            "onExternalSvgRequest" -> {
                                val requestId = payload.optString("id")
                                val url = payload.optString("url")
                                if (requestId.isNotBlank() && url.isNotBlank()) {
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            MarkdownExternalSvgFetcher.fetch(url)
                                        }
                                        val status = when (result) {
                                            is MarkdownExternalSvgFetcher.Result.Ok -> "ok"
                                            is MarkdownExternalSvgFetcher.Result.Rejected -> result.reason
                                        }
                                        val text = (result as? MarkdownExternalSvgFetcher.Result.Ok)?.text.orEmpty()
                                        controller.evaluate(
                                            "window.ShufangMd && window.ShufangMd.receiveExternalSvg(" +
                                                "${JSONObject.quote(requestId)}, ${JSONObject.quote(status)}, " +
                                                "${JSONObject.quote(text)})"
                                        )
                                    }
                                }
                            }
                            "onError" -> {
                                val detail = payload.optString("message").ifBlank { "md-engine 渲染失败" }
                                val stage = payload.optString("stage")
                                val message = if (stage.isBlank()) {
                                    "md-engine 失败：$detail"
                                } else {
                                    "md-engine 失败（$stage）：$detail"
                                }
                                callbacksState.value.onError(message)
                            }
                        }
                    }
                },
                "MarkdownNativeBridge"
            )
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    val url = request.url
                    if (url.host.equals(BookRenderSession.ASSET_DOMAIN, ignoreCase = true)) {
                        return assetLoader.shouldInterceptRequest(url)
                            ?: blockedResponse(404, "Not Found")
                    }
                    if (!externalImagesState.value) return blockedResponse(403, "External images disabled")
                    if (!request.method.equals("GET", ignoreCase = true)) return blockedResponse(403, "Forbidden")
                    val raw = url.toString()
                    if (!MarkdownEnginePolicy.isSafeExternalImageUrl(raw)) return blockedResponse(403, "Forbidden")
                    return MarkdownExternalImageFetcher.fetch(raw) ?: blockedResponse(403, "Forbidden")
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    return !request.url.host.equals(BookRenderSession.ASSET_DOMAIN, ignoreCase = true)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    if (pageFinished) return
                    pageFinished = true
                    view.evaluateJavascript(BRIDGE_SHIM_JS, null)
                    controller.markPageLoaded()
                    // 延迟脚本（marked / purify / katex / md-engine）若有任一 404，__shufangMd 不会挂载；
                    // 主动探一次并把具体原因交给 onError → LogCenter，而不是静默白屏或莫名回退。
                    view.evaluateJavascript(
                        "(typeof window.__shufangMd === 'object' && typeof window.ShufangMd === 'object') ? 'ok' : 'missing'"
                    ) { result ->
                        if (result != null && !result.contains("ok")) {
                            callbacksState.value.onError("md-engine 脚本未就绪：离线内核或 vendor 资源加载失败")
                        } else {
                            controller.openDocument(openPayload())
                        }
                    }
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: android.webkit.WebResourceError
                ) {
                    if (request.isForMainFrame) {
                        val description = error.description?.toString().orEmpty().ifBlank { "未知错误" }
                        callbacksState.value.onError(
                            "主框架加载失败（${error.errorCode}）：$description @ ${request.url}"
                        )
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    errorResponse: WebResourceResponse
                ) {
                    if (request.isForMainFrame) {
                        val reason = errorResponse.reasonPhrase.orEmpty().ifBlank { "HTTP 错误" }
                        callbacksState.value.onError(
                            "主框架 HTTP ${errorResponse.statusCode}：$reason @ ${request.url}"
                        )
                    }
                }

                override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                    callbacksState.value.onError("WebView 渲染进程已退出（didCrash=${detail.didCrash()}）")
                    return true
                }
            }
            controller.attach(this)
            loadUrl(READER_URL)
        }
        WebViewHolder(view)
    }
    val webView = webViewHolder.value

    DisposableEffect(webView) {
        onDispose {
            controller.detach(webView)
            runCatching { webView.destroy() }
        }
    }

    val styleJson = styleState.value
    LaunchedEffect(webView, styleJson, pageFinished) {
        if (pageFinished) controller.applyStyle(styleJson)
    }

    LaunchedEffect(webView, externalImages, pageFinished) {
        if (pageFinished) {
            webView.setBackgroundColor(if (dark) Color.BLACK else Color.WHITE)
            if (openedOnce) controller.setExternalImages(externalImages)
        }
    }

    LaunchedEffect(webView, dark) {
        webView.setBackgroundColor(if (dark) Color.BLACK else Color.WHITE)
    }

    // 2026-12-22 P0 真机热修：如果 md-engine 在 3.5 秒内既没触发 onReady 也没报 onError，
    // 绝不让用户无限转圈卡死——自动记录进 LogCenter 并切回原生 MarkdownNativeReader 渲染。
    LaunchedEffect(viewedKey) {
        kotlinx.coroutines.delay(3_500L)
        if (!openedOnce) {
            callbacksState.value.onError("md-engine 打开超时（3.5s 未收到 onReady），自动切回原生渲染")
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        key(webView) {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize()
            )
        }
        // 书内中频入口：一键回到原生 Markdown 编辑器（书为可写源则就地保存，否则编辑后另存）。
        MarkdownReaderEditButton(
            bookId = bookId,
            documentPath = documentPath,
            dark = dark,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 92.dp)
        )
    }
}

@Composable
private fun MarkdownReaderEditButton(
    bookId: String,
    documentPath: String,
    dark: Boolean,
    modifier: Modifier = Modifier,
    readerViewModel: ReaderViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val editLabel = stringResource(R.string.md_editor_entry_edit)
    val openFailedMessage = stringResource(R.string.md_editor_open_failed)
    var pendingInPlaceSource by remember { mutableStateOf<String?>(null) }
    val editLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        val sourceUri = pendingInPlaceSource
        pendingInPlaceSource = null
        if (sourceUri != null) {
            scope.launch {
                val changed = withContext(Dispatchers.IO) {
                    runCatching {
                        MarkdownSnapshotStore.sourceChanged(context, File(documentPath), sourceUri)
                    }.getOrDefault(false)
                }
                if (changed) readerViewModel.updateMarkdownSource()
            }
        }
    }
    val paper = if (dark) ComposeColor.Black else ComposeColor.White
    ReaderChromeCircleButton(
        icon = AppIcons.PencilSimple,
        contentDescription = editLabel,
        onClick = {
            scope.launch {
                val book = MarkdownEditEntry.loadBook(context, bookId)
                val title = book?.title?.takeIf { it.isNotBlank() }
                    ?: MarkdownEditEntry.displayTitle(documentPath, "")
                val plan = withContext(Dispatchers.IO) {
                    MarkdownEditEntry.buildPlan(context, title, book?.sourceUri, documentPath)
                }
                val intent = plan.intent
                if (intent == null) {
                    AppToastBus.show(openFailedMessage)
                } else {
                    pendingInPlaceSource = book?.sourceUri?.takeIf { plan.mode == MarkdownEditMode.IN_PLACE }
                    editLauncher.launch(intent)
                }
            }
        },
        container = readerChromeFill(paper = paper),
        contentColor = readerChromeContent(paper = paper),
        modifier = modifier
    )
}

private fun blockedResponse(status: Int, reason: String): WebResourceResponse =
    WebResourceResponse(
        "text/plain", "utf-8", status, reason, emptyMap(),
        ByteArrayInputStream(ByteArray(0))
    )

private fun copyMarkdownText(context: Context, text: String) {
    if (text.isEmpty()) return
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    manager?.setPrimaryClip(ClipData.newPlainText("Shufang", text))
    AppToastBus.show(context.getString(app.shufang.reader.R.string.markdown_text_copied))
}
