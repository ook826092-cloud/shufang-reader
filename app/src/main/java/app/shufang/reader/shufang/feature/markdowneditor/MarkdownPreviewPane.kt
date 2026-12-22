@file:Suppress(
    "MagicNumber",
    "SetJavaScriptEnabled",
    "DEPRECATION",
    "FunctionNaming",
    "LongMethod",
    "CyclomaticComplexMethod",
    "NestedBlockDepth",
    "ReturnCount"
)

package app.shufang.reader.shufang.feature.markdowneditor

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Resources
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.shufang.reader.R
import app.shufang.reader.shufang.feature.diagnostics.ShufangLogCenter
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.reader.WebViewHolder
import app.shufang.reader.ui.reader.configureEpubWebViewSettings
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.util.markdown.MarkdownEngineAssetPathHandler
import app.shufang.reader.util.markdown.MarkdownEnginePolicy
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import org.json.JSONObject

private const val PREVIEW_ASSET_DOMAIN = "appassets.androidplatform.net"
private const val PREVIEW_BRIDGE_NAME = "MdEditorPreviewBridge"
private const val PREVIEW_ENGINE_PREFIX = "/assets/md_engine/"
private const val PREVIEW_EDITOR_ASSETS_PREFIX = "/assets/md_editor_assets/"
private val PREVIEW_PAGE_URL = "https://$PREVIEW_ASSET_DOMAIN${PREVIEW_ENGINE_PREFIX}reader.html"
private val PREVIEW_EDITOR_ASSET_BASE_URL = "https://$PREVIEW_ASSET_DOMAIN$PREVIEW_EDITOR_ASSETS_PREFIX"
private val PREVIEW_ALLOWED_ORIGINS = setOf("https://$PREVIEW_ASSET_DOMAIN")

/**
 * 只读桥接：只接宿主真正需要的事件；**故意不实现** onSvgTap / onImageTap / onFootnoteTap，
 * 让 md-engine 使用自带页内灯箱与脚注卡（纯只读浮层）。
 */
private val PREVIEW_BRIDGE_SHIM = """
window.ShufangBridge = (function () {
  function post(method, payload) {
    var bridge = window.$PREVIEW_BRIDGE_NAME;
    if (bridge && typeof bridge.postMessage === 'function') {
      bridge.postMessage(JSON.stringify({ method: method, payload: payload || {} }));
    }
  }
  return {
    onReady: function (p) { post('onReady', p); },
    onRelocate: function (p) { post('onRelocate', p); },
    onExternalLink: function (p) { post('onExternalLink', p); },
    onCopyText: function (p) { post('onCopyText', p); },
    onTaskToggle: function (p) { post('onTaskToggle', p); }
  };
})();
true;
""".trimIndent()

/** 预览态彻底只读：任务勾选框禁用点击，并隐藏阅读器右侧页轨细线（预览不需要章节刻度）。 */
private val PREVIEW_READONLY_CSS_JS = """
(function () {
  var style = document.createElement('style');
  style.textContent = '.sf-task { pointer-events: none !important; }' +
    '.sf-rail, .sf-rail-bubble { display: none !important; }';
  if (document.head) document.head.appendChild(style);
})();
true;
""".trimIndent()

/**
 * 预览态宿主：在 `https://appassets.androidplatform.net` 下通过 WebViewAssetLoader
 * 加载离线 `md-engine`（KaTeX / Pele / Callout / 代码高亮全齐），并做硬性只读锁死：
 * WebView 不可聚焦、无输入连接；任何外网请求一律 403。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun MarkdownPreviewPane(
    markdown: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    assetRootDirectory: File? = null
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val currentMarkdown = rememberUpdatedState(markdown)
    val currentDark = rememberUpdatedState(isDark)
    val currentAssetBase = remember(assetRootDirectory?.absolutePath) {
        if (assetRootDirectory != null) PREVIEW_EDITOR_ASSET_BASE_URL else null
    }
    var loadFailed by remember { mutableStateOf(false) }
    val webViewHolder = remember(assetRootDirectory?.absolutePath) {
        val view = WebView(context)
        val settings = view.getSettings()
        // 复用仓库共享安全配置；再直接关闭 content:// 与 file://（CodeQL 数据流需与构造同链）
        settings.setAllowContentAccess(false)
        settings.setAllowFileAccess(false)
        configureEpubWebViewSettings(view)
        applyReadOnlyPreviewTweaks(view, isDark)
        val assetLoader = buildPreviewAssetLoader(context, assetRootDirectory)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(
                view,
                PREVIEW_BRIDGE_NAME,
                PREVIEW_ALLOWED_ORIGINS,
                object : WebViewCompat.WebMessageListener {
                    override fun onPostMessage(
                        sourceView: WebView,
                        message: WebMessageCompat,
                        sourceOrigin: Uri,
                        isMainFrame: Boolean,
                        replyProxy: JavaScriptReplyProxy
                    ) {
                        if (sourceView !== view || !isMainFrame) return
                        if (sourceOrigin.scheme != "https" ||
                            sourceOrigin.host != PREVIEW_ASSET_DOMAIN ||
                            sourceOrigin.port != -1
                        ) {
                            return
                        }
                        val raw = message.data ?: return
                        val envelope = runCatching { JSONObject(raw) }.getOrNull() ?: return
                        val method = envelope.optString("method")
                        val payload = envelope.optJSONObject("payload") ?: JSONObject()
                        mainHandler.post { handlePreviewEvent(context, resources, method, payload) }
                    }
                }
            )
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url
                val trustedHost = url.host.equals(PREVIEW_ASSET_DOMAIN, ignoreCase = true)
                val path = url.path.orEmpty()
                val allowedPath = path.startsWith(PREVIEW_ENGINE_PREFIX) ||
                    path.startsWith(PREVIEW_EDITOR_ASSETS_PREFIX)
                if (!trustedHost || !allowedPath) {
                    return blockedResponse(403, "Forbidden")
                }
                return assetLoader.shouldInterceptRequest(url) ?: blockedResponse(404, "Not Found")
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return true
            }

            override fun onPageFinished(view: WebView, url: String?) {
                view.evaluateJavascript(PREVIEW_READONLY_CSS_JS, null)
                view.evaluateJavascript(PREVIEW_BRIDGE_SHIM, null)
                val payload = buildPreviewOpenPayload(
                    currentMarkdown.value,
                    currentDark.value,
                    currentAssetBase
                )
                view.evaluateJavascript(
                    "window.__shufangMd && window.__shufangMd.invoke('open', ${JSONObject.quote(payload)})",
                    null
                )
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    loadFailed = true
                    logPreviewLoadFailure(
                        "主框架加载失败（${error.errorCode}）：${error.description?.toString().orEmpty()} @ ${request.url}"
                    )
                }
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                errorResponse: WebResourceResponse
            ) {
                if (request.isForMainFrame) {
                    loadFailed = true
                    logPreviewLoadFailure(
                        "主框架 HTTP ${errorResponse.statusCode}：${errorResponse.reasonPhrase.orEmpty()} @ ${request.url}"
                    )
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                loadFailed = true
                logPreviewLoadFailure("WebView 渲染进程已退出（didCrash=${detail.didCrash()}）")
                return true
            }
        }
        view.loadUrl(PREVIEW_PAGE_URL)
        WebViewHolder(view)
    }
    val webView = webViewHolder.value

    DisposableEffect(webView) {
        onDispose {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                runCatching { WebViewCompat.removeWebMessageListener(webView, PREVIEW_BRIDGE_NAME) }
            }
            runCatching { webView.destroy() }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { webView },
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = false }
        )
        if (loadFailed) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.md_editor_preview_failed),
                    color = AppColors.TextSecondary,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
private fun applyReadOnlyPreviewTweaks(view: WebView, isDark: Boolean) {
    view.setBackgroundColor(if (isDark) AndroidColor.BLACK else AndroidColor.WHITE)
    view.overScrollMode = View.OVER_SCROLL_NEVER
    // 只读硬锁：不可聚焦、不接收触摸态焦点、不弹出文本选择/键盘
    view.isFocusable = false
    view.isFocusableInTouchMode = false
    view.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
    view.isLongClickable = false
    view.setOnLongClickListener { true }
    val settings = view.settings
    settings.textZoom = 100
    settings.useWideViewPort = false
    settings.loadWithOverviewMode = false
    settings.setGeolocationEnabled(false)
    settings.cacheMode = WebSettings.LOAD_NO_CACHE
    CookieManager.getInstance().setAcceptThirdPartyCookies(view, false)
}

/**
 * 仅暴露 APK 内 `assets/md_engine/` 与当前文稿资源目录 `assets/md_editor_assets/` 下的文件，
 * 其余路径一律 404；彻底离线。具体路径 Handler 必须注册在宽泛前缀之前。
 */
private fun buildPreviewAssetLoader(context: Context, assetRootDirectory: File?): WebViewAssetLoader =
    WebViewAssetLoader.Builder()
        .setDomain(PREVIEW_ASSET_DOMAIN)
        .addPathHandler(PREVIEW_EDITOR_ASSETS_PREFIX, EditorAssetsPathHandler(assetRootDirectory))
        .addPathHandler(PREVIEW_ENGINE_PREFIX, MarkdownEngineAssetPathHandler(context))
        .build()

/**
 * 当前文稿附件资源 Handler：只放行资源目录内的静态图片（规范路径防穿越 + 扩展名白名单 +
 * 动态 SVG 拦截 + 32MB 上限），其余一律返回 null → 404。
 */
private class EditorAssetsPathHandler(private val rootDir: File?) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val decoded = Uri.decode(path.substringBefore('?').substringBefore('#'))
        val relative = MarkdownAssetNames.normalizeRelativePath(decoded) ?: return null
        val root = rootDir?.let { runCatching { it.canonicalFile }.getOrNull() } ?: return null
        if (!root.isDirectory) return null
        val file = runCatching { File(root, relative).canonicalFile }.getOrNull() ?: return null
        if (!file.toPath().startsWith(root.toPath()) || !file.isFile) return null
        if (file.length() <= 0L || file.length() > MarkdownEditorAssetStore.MAX_ASSET_BYTES) return null
        val mime = MarkdownEnginePolicy.mimeTypeFor(relative) ?: return null
        if (relative.substringAfterLast('.', "").equals("svg", ignoreCase = true)) {
            if (file.length() > MarkdownEnginePolicy.MAX_SVG_BYTES) return null
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
            if (MarkdownEnginePolicy.isDynamicSvg(text)) return null
        }
        return WebResourceResponse(mime, null, FileInputStream(file)).apply {
            responseHeaders = mapOf(
                "X-Content-Type-Options" to "nosniff",
                "Cache-Control" to "private, max-age=60",
                "Content-Security-Policy" to "default-src 'none'; style-src 'unsafe-inline'"
            )
        }
    }
}

private fun logPreviewLoadFailure(message: String) {
    android.util.Log.w("MarkdownPreview", message)
    ShufangLogCenter.peek()?.errorLogger?.recordError(
        tag = "MarkdownPreview",
        message = message,
        extra = mapOf("surface" to "markdown_editor_preview")
    )
}
private fun handlePreviewEvent(context: Context, resources: Resources, method: String, payload: JSONObject) {
    when (method) {
        "onExternalLink" -> AppToastBus.show(resources.getString(R.string.md_editor_preview_link_blocked))
        "onCopyText" -> {
            val text = payload.optString("text")
            if (text.isNotEmpty()) {
                val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                manager?.setPrimaryClip(ClipData.newPlainText("Shufang", text))
                AppToastBus.show(resources.getString(R.string.md_editor_copied))
            }
        }
        else -> Unit
    }
}

private fun blockedResponse(status: Int, reason: String): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "utf-8",
    status,
    reason,
    emptyMap(),
    ByteArrayInputStream(ByteArray(0))
)
