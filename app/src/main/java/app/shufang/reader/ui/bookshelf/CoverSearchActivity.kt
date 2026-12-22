@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 封面网络搜索页：
// Apple HIG 外壳：44dp 圆钮顶栏 + 纯白胶囊搜索框 + MochiSegmentedControl 搜索引擎切换，
// 网页区域通底无边框、裁剪模式 48dp 圆形确认钮；彻底移除 CollapsingPageScaffold / LiquidGlass* / shadow(。

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.PixelCopy
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.ui.animation.finishWithPush
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.reader.WebViewHolder
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.normalizeShufangAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import app.shufang.reader.util.LaunchThemeController
import app.shufang.reader.util.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiSegmentedControl
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * 封面网络搜索页：内嵌轻量浏览器（Bing、百度、Google 图片搜索），
 * 「选取封面」开关 3:4 固定比例裁剪框，勾选确认后以 PixelCopy 截取屏幕区域保存为自定义封面。
 */
@AndroidEntryPoint
class CoverSearchActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_BOOK_ID = "bookId"
        private const val EXTRA_TITLE = "title"

        fun start(context: Context, bookId: String, title: String) {
            context.startActivity(
                Intent(context, CoverSearchActivity::class.java)
                    .putExtra(EXTRA_BOOK_ID, bookId)
                    .putExtra(EXTRA_TITLE, title)
            )
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLanguage(newBase))
    }

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val bookId = intent.getStringExtra(EXTRA_BOOK_ID)
        val bookTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (bookId == null) {
            finish()
            return
        }

        val launchTheme = LaunchThemeController.themeSnapshot(this)
        val isSystemDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val isDark = when (launchTheme.darkMode) {
            "dark" -> true
            "light" -> false
            else -> isSystemDark
        }

        setContent {
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val capability = rememberLiquidGlassCapability(view = LocalView.current)
            val resolvedAppTheme = effectiveAppTheme(launchTheme.appTheme, capability)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle.collectAsState(initial = launchTheme.menuAnimationStyle)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle.collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality.collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled.collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            EBookReaderTheme(
                liquidGlassStyle = liquidGlassStyle,
                liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                reduceTransparencyEnabled = reduceTransparencyEnabled,
                menuAnimationStyle = app.shufang.reader.domain.model.MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                darkTheme = isDark,
                dynamicColor = resolvedAppTheme == "material3",
                appTheme = normalizeShufangAppTheme(launchTheme.appTheme),
                eInkMode = launchTheme.eInkModeEnabled,
                motionPreference = app.shufang.reader.ui.theme.MotionPreference.fromStoredValue(launchTheme.motionPreference),
                shufangBackgroundScene = app.shufang.reader.ui.theme.ShufangBackgroundScene.SECONDARY,
                appAccentColor = launchTheme.appAccentColor,
                liquidGlassTransparency = launchTheme.liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = launchTheme.liquidGlassHdrHighlightEnabled,
                appFontSize = appFontSize,
                globalFontMode = launchTheme.globalFontMode
            ) {
                app.shufang.reader.ui.components.AppMochiToastHost()
                CoverSearchScreen(
                    bookId = bookId,
                    bookTitle = bookTitle,
                    onExit = { finishWithPush() }
                )
            }
        }
    }
}

/** 封面宽高比（宽/高），与应用书架封面卡片一致 */
private const val COVER_ASPECT_RATIO = 0.75f

@Composable
private fun CoverSearchScreen(
    bookId: String,
    bookTitle: String,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val rootView = LocalView.current
    val isDark = LocalIsDarkTheme.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val viewModel: CoverSearchViewModel = hiltViewModel()

    val books by viewModel.books.collectAsState()
    val book = remember(books, bookId) { books.firstOrNull { it.id == bookId } }

    val captureFailedText = stringResource(R.string.cover_capture_failed)
    val saveFailedText = stringResource(R.string.cover_save_failed)
    val querySuffix = stringResource(R.string.cover_search_query_suffix)

    var cropMode by remember { mutableStateOf(false) }
    var cropFrame by remember { mutableStateOf<Rect?>(null) }
    var containerSize by remember { mutableStateOf(Size.Zero) }
    var areaOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var pageProgress by remember { mutableStateOf(100) }
    var isLoading by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var showSuccess by remember { mutableStateOf(false) }
    var queryText by remember { mutableStateOf(bookTitle) }
    var selectedEngine by remember { mutableStateOf(CoverSearchEngine.BING) }
    var loadFailed by remember { mutableStateOf(false) }
    var rendererGone by remember { mutableStateOf(false) }
    var reloadToken by remember { mutableIntStateOf(0) }
    var lastUrl by remember { mutableStateOf(CoverSearchEngine.BING.buildImageSearchUrl("$bookTitle $querySuffix")) }

    val webViewHolder = remember(context, isDark, reloadToken) {
        val webViewTheme = if (isDark) {
            R.style.Theme_EBookReader_WebView_Dark
        } else {
            R.style.Theme_EBookReader_WebView_Light
        }
        val view = WebView(ContextThemeWrapper(context, webViewTheme))
        val settings = view.settings
        // 该 WebView 会加载搜索引擎结果页：显式关闭 content://、file:// 与混合内容。
        settings.setAllowContentAccess(false)
        settings.setAllowFileAccess(false)
        settings.setAllowFileAccessFromFileURLs(false)
        settings.setAllowUniversalAccessFromFileURLs(false)
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        view.setBackgroundColor(if (isDark) 0xFF000000.toInt() else 0xFFFBFBFC.toInt())
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.defaultTextEncodingName = "UTF-8"
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, isDark)
        } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            @Suppress("DEPRECATION")
            WebSettingsCompat.setForceDark(
                settings,
                if (isDark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
            )
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme
                return scheme != "http" && scheme != "https"
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                isLoading = true
                loadFailed = false
                lastUrl = url
            }

            override fun onPageFinished(view: WebView, url: String) {
                isLoading = false
                CoverSearchEngine.fromUrl(url)?.let { engine ->
                    selectedEngine = engine
                    engine.queryFromUrl(url)?.let { query -> queryText = query }
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    isLoading = false
                    loadFailed = true
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                isLoading = false
                capturing = false
                rendererGone = true
                loadFailed = true
                runCatching { view.destroy() }
                return true
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                pageProgress = newProgress
            }
        }
        view.loadUrl(lastUrl)
        WebViewHolder(view)
    }
    val webView = webViewHolder.value
    DisposableEffect(webView) {
        onDispose { runCatching { webView.destroy() } }
    }

    fun reloadPage() {
        rendererGone = false
        loadFailed = false
        isLoading = true
        pageProgress = 0
        reloadToken++
    }

    fun openUrl(url: String) {
        lastUrl = url
        if (rendererGone) {
            reloadPage()
        } else {
            webView.loadUrl(url)
        }
    }

    LaunchedEffect(cropMode, containerSize) {
        if (!cropMode) {
            delay(200L)
            if (!cropMode) cropFrame = null
        } else if (containerSize != Size.Zero) {
            val current = cropFrame
            val desiredWidth = current?.width ?: (containerSize.height * 0.62f * COVER_ASPECT_RATIO)
            val width = minOf(desiredWidth, containerSize.width, containerSize.height * COVER_ASPECT_RATIO)
            val height = width / COVER_ASPECT_RATIO
            val left = ((current?.center?.x ?: (containerSize.width / 2f)) - width / 2f)
                .coerceIn(0f, (containerSize.width - width).coerceAtLeast(0f))
            val top = ((current?.center?.y ?: (containerSize.height / 2f)) - height / 2f)
                .coerceIn(0f, (containerSize.height - height).coerceAtLeast(0f))
            cropFrame = Rect(left, top, left + width, top + height)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.saveResult.collect { result ->
            when (result) {
                CoverSearchViewModel.SaveResult.Success -> {
                    capturing = false
                    showSuccess = true
                    delay(500L)
                    onExit()
                }
                is CoverSearchViewModel.SaveResult.Error -> {
                    capturing = false
                    val detail = result.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""
                    AppToastBus.show(saveFailedText + detail)
                }
            }
        }
    }

    val confirmCrop = confirm@{
        if (capturing || showSuccess || loadFailed) return@confirm
        val currentFrame = cropFrame ?: return@confirm
        val currentBook = book
        val activity = context.findActivity() ?: return@confirm
        if (currentBook == null) {
            AppToastBus.show(saveFailedText)
            return@confirm
        }
        capturing = true
        scope.launch {
            withFrameNanos { }
            withFrameNanos { }
            val bitmap = suspendCancellableCoroutine { continuation ->
                captureWindowRegion(
                    activity = activity,
                    rootView = rootView,
                    areaOriginInRoot = areaOriginInRoot,
                    frame = currentFrame
                ) { captured ->
                    if (continuation.isActive) continuation.resumeWith(Result.success(captured))
                }
            }
            if (bitmap == null) {
                capturing = false
                AppToastBus.show(captureFailedText)
            } else {
                viewModel.updateCustomCoverFromBitmap(currentBook, bitmap)
            }
        }
    }

    BackHandler {
        when {
            cropMode -> cropMode = false
            !rendererGone && webView.canGoBack() -> webView.goBack()
            else -> onExit()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.PageBg)
            .imePadding()
    ) {
        ShelfPageHeader(
            title = stringResource(R.string.cover_source_web_search),
            onBack = onExit
        )
        CoverSearchTopBar(
            query = queryText,
            onQueryChange = { queryText = it },
            onSearch = {
                keyboardController?.hide()
                val trimmed = queryText.trim()
                if (trimmed.isNotEmpty()) openUrl(selectedEngine.buildImageSearchUrl(trimmed))
            },
            onReload = { reloadPage() }
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(AppColors.BgGray)
                .onGloballyPositioned { coordinates ->
                    containerSize = Size(
                        coordinates.size.width.toFloat(),
                        coordinates.size.height.toFloat()
                    )
                    areaOriginInRoot = coordinates.positionInRoot()
                }
        ) {
            if (!rendererGone) {
                key(reloadToken) {
                    AndroidView(
                        factory = { webView },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            if (isLoading && !capturing) {
                val fraction = (pageProgress / 100f).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color.Transparent)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .height(2.dp)
                            .background(AppColors.Accent)
                    )
                }
            }

            CoverCropOverlay(
                visible = cropMode,
                frame = cropFrame,
                containerSize = containerSize,
                onFrameChange = { cropFrame = it },
                decorationsHidden = capturing,
                modifier = Modifier.fillMaxSize()
            )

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
                        text = stringResource(
                            if (rendererGone) R.string.cover_search_render_failed else R.string.web_search_load_failed
                        ),
                        color = AppColors.TextPrimary,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    MochiButton(
                        onClick = { reloadPage() },
                        style = MochiButtonStyle.Tonal,
                        minHeight = 44.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.retry),
                            color = AppColors.TextPrimary,
                            fontSize = 15.sp
                        )
                    }
                }
            }

            if (showSuccess) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(AppColors.Accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    ControlIcon(
                        imageVector = AppIcons.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }
        if (!capturing) {
            CoverSearchBottomBar(
                selectedEngine = selectedEngine,
                cropMode = cropMode,
                showConfirm = cropMode && !showSuccess && !loadFailed,
                onEngineSelected = { engine ->
                    selectedEngine = engine
                    keyboardController?.hide()
                    queryText.trim().takeIf { it.isNotEmpty() }?.let { query ->
                        openUrl(engine.buildImageSearchUrl(query))
                    }
                },
                onToggleCrop = {
                    keyboardController?.hide()
                    cropMode = !cropMode
                },
                onConfirmCrop = confirmCrop
            )
        }
    }
}

@Composable
private fun CoverSearchBottomBar(
    selectedEngine: CoverSearchEngine,
    cropMode: Boolean,
    showConfirm: Boolean,
    onEngineSelected: (CoverSearchEngine) -> Unit,
    onToggleCrop: () -> Unit,
    onConfirmCrop: () -> Unit
) {
    val engineLabels = persistentListOf(
        *CoverSearchEngine.entries.map { engine ->
            when (engine) {
                CoverSearchEngine.BING -> stringResource(R.string.cover_search_engine_bing)
                CoverSearchEngine.BAIDU -> stringResource(R.string.cover_search_engine_baidu)
                CoverSearchEngine.GOOGLE -> stringResource(R.string.cover_search_engine_google)
            }
        }.toTypedArray()
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MochiSegmentedControl(
            selectedIndex = CoverSearchEngine.entries.indexOf(selectedEngine).coerceAtLeast(0),
            onSelect = { index -> CoverSearchEngine.entries.getOrNull(index)?.let(onEngineSelected) },
            items = engineLabels,
            modifier = Modifier.weight(1f)
        )
        if (showConfirm) {
            Spacer(Modifier.width(8.dp))
            val confirmInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .shelfPress(confirmInteraction, pressedScale = 0.95f, label = "coverConfirmPress")
                    .clip(CircleShape)
                    .background(AppColors.Accent, CircleShape)
                    .combinedClickable(
                        interactionSource = confirmInteraction,
                        indication = null,
                        onClick = onConfirmCrop
                    ),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(
                    imageVector = AppIcons.Check,
                    contentDescription = stringResource(R.string.confirm),
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        val cropInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(48.dp)
                .shelfPress(cropInteraction, pressedScale = 0.95f, label = "coverCropPress")
                .clip(CircleShape)
                .background(if (cropMode) AppColors.Accent else AppColors.CardBg, CircleShape)
                .combinedClickable(
                    interactionSource = cropInteraction,
                    indication = null,
                    onClick = onToggleCrop
                ),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(
                imageVector = AppIcons.CornersOut,
                contentDescription = stringResource(R.string.cover_pick_region),
                tint = if (cropMode) Color.White else AppColors.TextPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun CoverSearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onReload: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .clip(CircleShape)
                .background(AppColors.BgGray, CircleShape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlIcon(
                imageVector = AppIcons.MagnifyingGlass,
                contentDescription = null,
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 16.sp),
                cursorBrush = SolidColor(AppColors.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.width(8.dp))
        ShelfCircleButton(
            icon = AppIcons.ArrowClockwise,
            contentDescription = stringResource(R.string.reload_page),
            onClick = onReload
        )
    }
}

private tailrec fun Context.findActivity(): Activity? {
    return when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}

/**
 * 以窗口坐标截取裁剪框区域（所见即所得）
 * 坐标映射：compose 根视图在窗口中的位置 + 网页区域在根中的位置 + 框在网页区域中的偏移
 */
private fun captureWindowRegion(
    activity: Activity,
    rootView: View,
    areaOriginInRoot: Offset,
    frame: Rect,
    onResult: (Bitmap?) -> Unit
) {
    val viewLocation = IntArray(2)
    rootView.getLocationInWindow(viewLocation)
    val areaX = viewLocation[0] + areaOriginInRoot.x
    val areaY = viewLocation[1] + areaOriginInRoot.y

    val left = (areaX + frame.left).roundToInt().coerceIn(0, rootView.width - 1)
    val top = (areaY + frame.top).roundToInt().coerceIn(0, rootView.height - 1)
    val right = (areaX + frame.right).roundToInt().coerceIn(left + 1, rootView.width)
    val bottom = (areaY + frame.bottom).roundToInt().coerceIn(top + 1, rootView.height)
    val srcRect = android.graphics.Rect(left, top, right, bottom)

    val bitmap = Bitmap.createBitmap(srcRect.width(), srcRect.height(), Bitmap.Config.ARGB_8888)
    try {
        PixelCopy.request(
            activity.window,
            srcRect,
            bitmap,
            { result ->
                if (result == PixelCopy.SUCCESS) {
                    onResult(bitmap)
                } else {
                    bitmap.recycle()
                    onResult(null)
                }
            },
            Handler(Looper.getMainLooper())
        )
    } catch (error: Exception) {
        bitmap.recycle()
        onResult(null)
    }
}
