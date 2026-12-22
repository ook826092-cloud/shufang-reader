@file:Suppress(
    "MagicNumber", "FunctionNaming", "MaxLineLength", "LongMethod",
    "LongParameterList", "CyclomaticComplexMethod", "NestedBlockDepth", "ComplexCondition"
)

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— 全屏安全沙箱 WebView 容器（无地址栏 / 离线 / 浮钮克制）。

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.reader.WebViewHolder
import app.shufang.reader.ui.reader.configureEpubWebViewSettings
import java.io.File
import ui.feice.mochi.basic.MochiActivityIndicator

/**
 * 全屏承载网页迷你应用：
 * - `configureEpubWebViewSettings` 复用共享安全配置，并就地显式关闭 `allowFileAccess` / `allowContentAccess`；
 * - 资源仅经 `WebViewAssetLoader` + [PwaAppPathHandler] 从 `filesDir/pwa/<id>/` 供给，非本域请求一律 403；
 * - 外部链接 / 新窗口 / 权限请求 / 文件选择全部拦截，保持离线沙箱；
 * - 返回键优先 `webView.goBack()`，到底关闭；顶部悬浮半透明关闭 / 刷新小圆钮。
 */
@Composable
internal fun PwaContainerScreen(
    pwa: InstalledPwa?,
    appDir: File?,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (pwa == null || appDir == null) {
            PwaContainerMissingScreen(onFinish = onFinish, modifier = Modifier.fillMaxSize())
        } else {
            PwaContainerContent(pwa = pwa, appDir = appDir, onFinish = onFinish, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun PwaContainerMissingScreen(onFinish: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    val missingLabel = stringResource(R.string.pwa_home_missing)
    Box(modifier = modifier.fillMaxSize().background(colors.groupedBackground)) {
        Column(Modifier.fillMaxSize()) {
            PwaTopBar(title = "", onBack = onFinish)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = missingLabel,
                    color = colors.textSecondary,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun PwaContainerContent(
    pwa: InstalledPwa,
    appDir: File,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val closeLabel = stringResource(R.string.pwa_container_close)
    val refreshLabel = stringResource(R.string.pwa_container_refresh)
    val loadingLabel = stringResource(R.string.pwa_container_loading)
    val errorTitle = stringResource(R.string.pwa_container_error_title)
    val retryLabel = stringResource(R.string.pwa_container_error_retry)
    val externalBlocked = stringResource(R.string.pwa_container_external_blocked)
    val rendererGoneLabel = stringResource(R.string.pwa_container_renderer_gone)

    val backgroundArgb = PwaPathPolicy.parseColorArgb(pwa.backgroundColor)
        ?: PwaPathPolicy.parseColorArgb(pwa.themeColor)
        ?: if (colors.isDark) AndroidColor.BLACK else AndroidColor.WHITE
    val overlayInk = if (PwaPathPolicy.isDarkArgb(backgroundArgb)) Color.White else Color.Black
    val entryUrl = PwaWebOrigin.entryUrl(pwa.id, pwa.startUrl)

    var loading by remember(pwa.id) { mutableStateOf(true) }
    var loadError by remember(pwa.id) { mutableStateOf(false) }
    var rendererGone by remember(pwa.id) { mutableStateOf(false) }
    var generation by remember(pwa.id) { mutableIntStateOf(0) }
    val webViewHolder = remember(pwa.id) { WebViewHolder<WebView>() }

    val retry: () -> Unit = {
        if (rendererGone) webViewHolder.value = null
        rendererGone = false
        loadError = false
        loading = true
        generation++
    }

    BackHandler {
        val view = webViewHolder.value
        if (!rendererGone && !loadError && view != null && view.canGoBack()) {
            view.goBack()
        } else {
            onFinish()
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color(backgroundArgb))) {
        when {
            rendererGone -> PwaContainerError(
                title = rendererGoneLabel,
                retryLabel = retryLabel,
                onRetry = retry,
                modifier = Modifier.fillMaxSize()
            )
            loadError -> PwaContainerError(
                title = errorTitle,
                retryLabel = retryLabel,
                onRetry = retry,
                modifier = Modifier.fillMaxSize()
            )
            else -> {
                key(generation) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding(),
                        factory = { viewContext ->
                            val created = WebView(viewContext)
                            // 复用仓库共享安全配置；再直接链式关闭 content:// 与 file://（CodeQL 数据流需与构造同链）
                            created.settings.setAllowContentAccess(false)
                            created.settings.setAllowFileAccess(false)
                            configureEpubWebViewSettings(created)
                            val createdSettings = created.settings
                            createdSettings.domStorageEnabled = true
                            createdSettings.useWideViewPort = true
                            createdSettings.loadWithOverviewMode = false
                            createdSettings.setGeolocationEnabled(false)
                            createdSettings.textZoom = 100
                            createdSettings.cacheMode = WebSettings.LOAD_DEFAULT
                            created.setBackgroundColor(backgroundArgb)
                            val assetLoader = buildPwaAssetLoader(pwa.id, appDir)
                            created.webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView,
                                    request: WebResourceRequest
                                ): WebResourceResponse? {
                                    val url = request.url
                                    if (!isSameAppUrl(pwa.id, url)) return blockedWebResponse(403, "Forbidden")
                                    return assetLoader.shouldInterceptRequest(url) ?: blockedWebResponse(404, "Not Found")
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest
                                ): Boolean {
                                    if (isSameAppUrl(pwa.id, request.url)) return false
                                    AppToastBus.show(externalBlocked)
                                    return true
                                }

                                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                    loading = true
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    loading = false
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: WebResourceError
                                ) {
                                    if (request.isForMainFrame) loadError = true
                                }

                                override fun onReceivedHttpError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    errorResponse: WebResourceResponse
                                ) {
                                    if (request.isForMainFrame) loadError = true
                                }

                                override fun onRenderProcessGone(
                                    view: WebView,
                                    detail: RenderProcessGoneDetail
                                ): Boolean {
                                    webViewHolder.value = null
                                    rendererGone = true
                                    return true
                                }
                            }
                            created.webChromeClient = object : WebChromeClient() {
                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    request?.deny()
                                }

                                override fun onGeolocationPermissionsShowPrompt(
                                    origin: String?,
                                    callback: GeolocationPermissions.Callback?
                                ) {
                                    callback?.invoke(origin, false, false)
                                }

                                override fun onShowFileChooser(
                                    webView: WebView?,
                                    filePathCallback: ValueCallback<Array<Uri>>?,
                                    fileChooserParams: FileChooserParams?
                                ): Boolean {
                                    filePathCallback?.onReceiveValue(null)
                                    return false
                                }
                            }
                            CookieManager.getInstance().setAcceptThirdPartyCookies(created, false)
                            webViewHolder.value = created
                            created.loadUrl(entryUrl)
                            created
                        },
                        onRelease = { view ->
                            if (webViewHolder.value === view) webViewHolder.value = null
                            runCatching { view.destroy() }
                        }
                    )
                }
                if (loading) {
                    PwaLoadingCover(label = loadingLabel, ink = overlayInk, modifier = Modifier.fillMaxSize())
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PwaRoundIconButton(
                icon = AppIcons.X,
                contentDescription = closeLabel,
                onClick = onFinish,
                glass = true,
                pressLabel = "pwaClose"
            )
            PwaRoundIconButton(
                icon = AppIcons.ArrowClockwise,
                contentDescription = refreshLabel,
                onClick = {
                    val view = webViewHolder.value
                    if (rendererGone || loadError) {
                        retry()
                    } else if (view != null) {
                        loading = true
                        view.reload()
                    }
                },
                glass = true,
                pressLabel = "pwaRefresh"
            )
        }
    }
}

private fun isSameAppUrl(pwaId: String, url: Uri): Boolean =
    PwaWebOrigin.isInAppUrl(pwaId, url.scheme, url.host, url.port, url.path)

@Composable
private fun PwaLoadingCover(label: String, ink: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MochiActivityIndicator(size = 26.dp, color = ink)
            Spacer(Modifier.height(10.dp))
            Text(
                text = label,
                color = ink,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PwaContainerError(
    title: String,
    retryLabel: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 17.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            PwaPillButton(
                label = retryLabel,
                onClick = onRetry,
                icon = AppIcons.ArrowClockwise,
                pressLabel = "pwaRetry"
            )
        }
    }
}
