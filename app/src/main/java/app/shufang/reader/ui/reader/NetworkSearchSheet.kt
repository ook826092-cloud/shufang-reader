@file:Suppress(
    "FunctionNaming",
    "MagicNumber",
    "LongMethod",
    "CyclomaticComplexMethod",
    "TooManyFunctions",
    "UnusedParameter",
    "LongParameterList",
    "ReturnCount",
    "NestedBlockDepth",
    "ComplexCondition"
)

package app.shufang.reader.ui.reader

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.RenderProcessGoneDetail
import android.view.ContextThemeWrapper
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import app.shufang.reader.R
import app.shufang.reader.ui.bookshelf.CoverSearchEngine
import app.shufang.reader.ui.components.ConfigurableBottomSheetBackHandler
import app.shufang.reader.ui.components.animateBottomSheetIn
import app.shufang.reader.ui.components.animateBottomSheetOut
import app.shufang.reader.ui.components.materialBottomSheetMotion
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState

/**
 * In-reader web search drawer. Pure-white top-rounded bottom sheet with a centred title,
 * 44dp circular buttons, a quiet search capsule and a segmented engine picker.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun NetworkSearchSheet(
    visible: Boolean,
    initialQuery: String,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(sheetState) { sheetState.show() }
    val closeSheet = { sheetState.hide() }

    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isDark = LocalIsDarkTheme.current
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var selectedEngine by remember { mutableStateOf(CoverSearchEngine.BING) }
    var pageProgress by remember { mutableIntStateOf(100) }
    var isLoading by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var rendererGone by remember { mutableStateOf(false) }
    var reloadToken by remember { mutableIntStateOf(0) }
    var lastUrl by remember { mutableStateOf(selectedEngine.buildWebSearchUrl(initialQuery)) }
    val webView = remember(context, isDark, reloadToken) { // lgtm[java/android/websettings-allow-content-access]
        val webViewTheme = if (isDark) R.style.Theme_EBookReader_WebView_Dark
        else R.style.Theme_EBookReader_WebView_Light
        WebView(ContextThemeWrapper(context, webViewTheme)).apply { // lgtm[java/android/websettings-allow-content-access]
            setBackgroundColor(if (isDark) 0xFF000000.toInt() else 0xFFFBFBFC.toInt())
            // Hardening: search pages never need local content/files; block content:// and file:// access.
            settings.setAllowContentAccess(false)
            settings.setAllowFileAccess(false)
            settings.setAllowFileAccessFromFileURLs(false)
            settings.setAllowUniversalAccessFromFileURLs(false)
            settings.setJavaScriptCanOpenWindowsAutomatically(false)
            settings.setGeolocationEnabled(false)
            // Search engines require JavaScript; navigation is restricted to http(s) by WebViewClient.
            settings.setJavaScriptEnabled(true) // lgtm[java/android/websettings-javascript-enabled]
            settings.setDomStorageEnabled(true)
            settings.setDefaultTextEncodingName("UTF-8")
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, isDark)
            } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                @Suppress("DEPRECATION")
                WebSettingsCompat.setForceDark(
                    settings,
                    if (isDark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
                )
            }
            webViewClient = object : WebViewClient() {
                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                    isLoading = false
                    loadFailed = true
                    rendererGone = true
                    destroy()
                    return true
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.url.scheme != "http" && request.url.scheme != "https"

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    isLoading = true
                    loadFailed = false
                    lastUrl = url
                }

                override fun onPageFinished(view: WebView, url: String) {
                    isLoading = false
                    CoverSearchEngine.fromUrl(url)?.let { engine ->
                        selectedEngine = engine
                        engine.queryFromUrl(url)?.let { query = it }
                    }
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    if (request.isForMainFrame) {
                        isLoading = false
                        loadFailed = true
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    pageProgress = newProgress
                }
            }
            loadUrl(lastUrl)
        }
    }
    DisposableEffect(webView) { onDispose { runCatching { webView.destroy() } } }

    fun reloadWebView() {
        rendererGone = false
        loadFailed = false
        isLoading = true
        pageProgress = 0
        reloadToken++
    }

    fun openUrl(url: String) {
        lastUrl = url
        if (rendererGone) {
            reloadWebView()
        } else {
            webView.loadUrl(url)
        }
    }

    fun submitQuery() {
        val value = query.trim()
        if (value.isBlank()) return
        keyboardController?.hide()
        val hasScheme = value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true)
        val looksLikeHost = value.matches(Regex("^[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(:[0-9]+)?(/.*)?$"))
        val url = when {
            hasScheme -> value
            looksLikeHost -> "https://$value"
            else -> selectedEngine.buildWebSearchUrl(value)
        }
        openUrl(url)
    }

    fun goBackOrDismiss() {
        if (!rendererGone && webView.canGoBack()) webView.goBack() else sheetState.hide()
    }

    val engineLabels = mapOf(
        CoverSearchEngine.BING to stringResource(R.string.cover_search_engine_bing),
        CoverSearchEngine.BAIDU to stringResource(R.string.cover_search_engine_baidu),
        CoverSearchEngine.GOOGLE to stringResource(R.string.cover_search_engine_google)
    )
    val engines = CoverSearchEngine.entries

    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        color = AppColors.CardBg,
        grabber = true
    ) {
        MochiSheetHeader(
            title = stringResource(R.string.menu_web_search),
            navigationIcon = {
                MochiBarIconButton(onClick = { closeSheet() }) {
                    ControlIcon(
                        imageVector = AppIcons.X,
                        contentDescription = stringResource(R.string.close),
                        modifier = Modifier.size(18.dp),
                        tint = AppColors.TextPrimary
                    )
                }
            }
        )
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(AppRoundedCornerShape(22.dp))
                            .background(AppColors.BgGray)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlIcon(
                            imageVector = AppIcons.MagnifyingGlass,
                            contentDescription = null,
                            tint = AppColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = AppType.BodySmall),
                            cursorBrush = SolidColor(AppColors.Accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submitQuery() }),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    SheetCircleButton(
                        icon = AppIcons.ArrowClockwise,
                        contentDescription = stringResource(R.string.reload_page),
                        onClick = {
                            if (rendererGone) reloadWebView() else webView.reload()
                        }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(AppRoundedCornerShape(14.dp))
                        .background(AppColors.BgGray)
                        .border(0.5.dp, AppColors.Divider, AppRoundedCornerShape(14.dp))
                ) {
                    key(reloadToken) {
                        AndroidView(
                            factory = { webView },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (isLoading) {
                        MochiProgressBar(
                            progress = pageProgress / 100f,
                            modifier = Modifier.fillMaxWidth(),
                            color = AppColors.Accent,
                            trackColor = Color.Transparent,
                            height = 3.dp
                        )
                    }
                    if (loadFailed) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(AppColors.BgGray)
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.web_search_load_failed),
                                color = AppColors.TextPrimary,
                                fontSize = AppType.BodySmall,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(12.dp))
                            MochiButton(
                                onClick = { reloadWebView() },
                                style = MochiButtonStyle.Tonal,
                                minHeight = 44.dp,
                                contentPadding = PaddingValues(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.retry),
                                    color = AppColors.TextPrimary,
                                    fontSize = AppType.BodySmall
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                MochiSegmentedControl(
                    selectedIndex = engines.indexOf(selectedEngine).coerceAtLeast(0),
                    onSelect = { index ->
                        val engine = engines.getOrElse(index) { CoverSearchEngine.BING }
                        selectedEngine = engine
                        val value = query.trim()
                        if (value.isNotEmpty()) {
                            keyboardController?.hide()
                            openUrl(engine.buildWebSearchUrl(value))
                        }
                    },
                    items = engines.map { engineLabels.getValue(it) }.toImmutableList(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
            }
    }
}
