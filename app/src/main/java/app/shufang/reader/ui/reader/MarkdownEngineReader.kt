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
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import app.shufang.reader.shufang.net.SsrfGuard
import app.shufang.reader.shufang.net.SsrfUrlSafetyResult
import app.shufang.reader.util.epub.BookRenderSession
import app.shufang.reader.util.markdown.MarkdownEnginePolicy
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
        val js = when {
            !anchor.isNullOrBlank() ->
                "window.ShufangMd && window.ShufangMd.goToAnchor(${JSONObject.quote(anchor)},{smooth:true,flash:true})"
            headingIndex >= 0 ->
                "window.ShufangMd && window.ShufangMd.goToHeading($headingIndex,{smooth:true,flash:true})"
            else -> return
        }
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
private class SnapshotAssetsPathHandler(private val rootDir: File?) : WebViewAssetLoader.PathHandler {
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
    private val client: OkHttpClient = OkHttpClient.Builder()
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
  onExternalSvgRequest: function (p) { window.MarkdownNativeBridge.emit('onExternalSvgRequest', JSON.stringify(p || {})); }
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
    val taskStates = remember(bookId) {
        mutableStateMapOf<Int, Boolean>().apply { putAll(MarkdownTaskStateStore.load(context, bookId)) }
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
    val assetsDirectory = remember(documentPath) { documentFile.parentFile?.let { File(it, "assets") } }
    var openedOnce by remember(bookId) { mutableStateOf(false) }
    var pageFinished by remember(bookId) { mutableStateOf(false) }

    fun openPayload(): JSONObject = JSONObject().apply {
        put("url", DOCUMENT_URL)
        put("theme", if (dark) "oled" else "morning")
        put("style", JSONObject(styleState.value))
        put("assetBase", ASSET_BASE_URL)
        put("externalImages", externalImagesState.value)
        put("taskStates", JSONObject().apply {
            taskStates.forEach { (id, checked) -> put(id.toString(), checked) }
        })
        if (initialRestoreRatio != null && initialRestoreRatio > 0.001f) {
            put("restore", JSONObject().put("scrollRatio", initialRestoreRatio.coerceIn(0f, 1f).toDouble()))
        }
    }

    val webView = remember(bookId) {
        WebView(context).apply {
            setBackgroundColor(if (dark) Color.BLACK else Color.WHITE)
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = false
                allowFileAccess = false
                allowContentAccess = false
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
            val guard = SsrfGuard()
            val assetLoader = WebViewAssetLoader.Builder()
                .setDomain(BookRenderSession.ASSET_DOMAIN)
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
                .addPathHandler("/assets/md_engine/assets/", SnapshotAssetsPathHandler(assetsDirectory))
                .addPathHandler("/md-document/", MarkdownDocumentPathHandler(documentFile))
                .build()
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
                                val id = payload.optInt("id", -1)
                                if (id >= 0) {
                                    val checked = payload.optBoolean("checked", false)
                                    taskStates[id] = checked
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
                    if (guard.validate(raw, resolveDns = true) is SsrfUrlSafetyResult.Blocked) {
                        return blockedResponse(403, "Forbidden")
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    return !request.url.host.equals(BookRenderSession.ASSET_DOMAIN, ignoreCase = true)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    if (pageFinished) return
                    pageFinished = true
                    view.evaluateJavascript(BRIDGE_SHIM_JS, null)
                    controller.markPageLoaded()
                    controller.openDocument(openPayload())
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: android.webkit.WebResourceError
                ) {
                    if (request.isForMainFrame) {
                        callbacksState.value.onError(error.description?.toString() ?: "WebView 加载失败")
                    }
                }

                override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                    callbacksState.value.onError("WebView 渲染进程已退出")
                    return true
                }
            }
            controller.attach(this)
            loadUrl(READER_URL)
        }
    }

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

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize()
        )
    }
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
    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
}
