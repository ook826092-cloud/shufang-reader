@file:Suppress(
    "ComplexCondition",
    "CyclomaticComplexMethod",
    "FunctionNaming",
    "LongMethod",
    "LongParameterList",
    "MagicNumber",
    "MaxLineLength",
    "NestedBlockDepth",
    "ReturnCount",
    "TooManyFunctions",
    "UnusedParameter"
)

package app.shufang.reader.shufang.feature.foliate

// Created by 随身书房 (2026-12-22): M3 Issue #50 —— foliate-js 实验备用渲染内核（真实可切换 + 可回退）。
//
// 纪律：
// - 只复用共享安全配置 configureEpubWebViewSettings，绝不新写裸 javaScriptEnabled / allowContentAccess；
// - 不用 addJavascriptInterface，事件经 WebViewCompat.addWebMessageListener 回传；
// - WebView 持有在 Java 公共字段容器 WebViewHolder，避免 CodeQL 误判；
// - 资源只从 appassets.androidplatform.net 虚拟源读取（assets/foliate_fallback/ 目录与当前这一本书）。

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.shufang.reader.R
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.ReaderSystemBarStyle
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.reader.ReaderChromeCircleButton
import app.shufang.reader.ui.reader.ReaderViewModel
import app.shufang.reader.ui.reader.WebViewHolder
import app.shufang.reader.ui.reader.blockedResponse
import app.shufang.reader.ui.reader.configureEpubWebViewSettings
import app.shufang.reader.ui.reader.readerChromeContent
import app.shufang.reader.ui.reader.readerChromeFill
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.util.epub.BookRenderSession
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.json.JSONObject
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.effect.glow.mochiPressIndication
import ui.feice.mochi.shape.MochiRoundedRectangle

private const val FOLIATE_LOAD_TIMEOUT_MS = 10_000L

/**
 * M3 #50：foliate-js 实验备用渲染内核的独立阅读屏。
 *
 * 只在实验室开关开启且书籍格式受支持时由 NavGraph 路由进入；关闭开关或打开失败点击「改用默认内核」
 * 即写入偏好、路由立即回退默认阅读内核（进度经 onEpubPageCommitted 正常落库，书签/笔记数据不触碰）。
 */
@Composable
fun FoliateReaderScreen(
    bookId: String,
    viewModel: ReaderViewModel,
    readerActive: Boolean,
    onNavigateBack: () -> Unit,
    onFirstContentDrawn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val latestState = rememberUpdatedState(uiState)
    val latestOnFirstContentDrawn = rememberUpdatedState(onFirstContentDrawn)
    val book = uiState.book

    val appIsDark = LocalIsDarkTheme.current
    val eInkMode = LocalEInkMode.current || uiState.eInkModeEnabled
    val nightDisplay = if (eInkMode) false else when (uiState.readerDisplayMode) {
        "day" -> false
        "night" -> true
        else -> appIsDark
    }
    val paperColor = if (nightDisplay) Color(AndroidColor.BLACK) else Color(AndroidColor.WHITE)
    val paperArgb = if (nightDisplay) AndroidColor.BLACK else AndroidColor.WHITE
    val chromeFill = readerChromeFill(paper = paperColor)
    val chromeInk = readerChromeContent(paper = paperColor)
    val flow = if (uiState.readerWritingMode.usesContinuousScroll(uiState.pageTransition, uiState.eInkModeEnabled)) {
        "scrolled"
    } else {
        "paginated"
    }
    val fontFamily = when (uiState.fontType.lowercase()) {
        "serif", "song" -> "serif"
        "sans", "system" -> "sans"
        "kai" -> "kai"
        else -> "serif"
    }
    val themeJson = remember(nightDisplay, uiState.fontSize, uiState.lineHeight, fontFamily, flow) {
        buildFoliateThemeJson(nightDisplay, uiState.fontSize, uiState.lineHeight, fontFamily, flow)
    }
    val themeJsonString = themeJson.toString()
    val initialFraction = remember(bookId, book?.readingProgress, uiState.epubLocatorJson) {
        val progression = runCatching {
            JSONObject(uiState.epubLocatorJson ?: "{}").optDouble("progression", Double.NaN)
        }.getOrNull()
        val fraction = if (progression != null && progression.isFinite()) {
            progression.toFloat()
        } else {
            book?.readingProgress ?: 0f
        }
        fraction.coerceIn(0f, 1f)
    }
    val bookFile = remember(book?.filePath) { book?.filePath?.let(::File) }
    val bookMimeType = remember(book?.format) { FoliateReaderLabPrefs.mimeTypeFor(book?.format) }
    val webMessageSupported = remember { WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) }
    val webViewHolder = remember(bookId) { WebViewHolder<WebView>() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var opened by remember(bookId) { mutableStateOf(false) }
    var errorMessage by remember(bookId) { mutableStateOf<String?>(null) }
    var rendererGone by remember(bookId) { mutableStateOf(false) }
    var pageLoaded by remember(bookId) { mutableStateOf(false) }
    var reloadToken by remember(bookId) { mutableIntStateOf(0) }
    var progressPercent by remember(bookId) { mutableIntStateOf(0) }
    var chapterTitle by remember(bookId) { mutableStateOf("") }
    var documentTitle by remember(bookId) { mutableStateOf(book?.title.orEmpty()) }
    var tocRows by remember(bookId) { mutableStateOf<List<FoliateTocRow>>(emptyList()) }
    var showToc by remember(bookId) { mutableStateOf(false) }
    var footnoteLabel by remember(bookId) { mutableStateOf<String?>(null) }
    var footnoteText by remember(bookId) { mutableStateOf<String?>(null) }
    var lastCommittedKey by remember(bookId) { mutableStateOf<Pair<Int, Int>?>(null) }

    val openPayloadJson = remember(bookId, reloadToken, bookFile, bookMimeType, initialFraction) {
        buildFoliateOpenPayloadJson(book, initialFraction, themeJson)
    }

    val backLabel = stringResource(R.string.back)
    val tocLabel = stringResource(R.string.reader_toc)
    val closeLabel = stringResource(R.string.close)
    val prevLabel = stringResource(R.string.reader_control_previous_page)
    val nextLabel = stringResource(R.string.reader_control_next_page)
    val retryLabel = stringResource(R.string.retry)
    val loadingLabel = stringResource(R.string.reader_engine_foliate_loading)
    val failedTitle = stringResource(R.string.reader_engine_foliate_failed_title)
    val fallbackLabel = stringResource(R.string.reader_engine_foliate_failed_fallback)
    val footnoteTitle = stringResource(R.string.reader_engine_foliate_footnote_title)
    val badgeLabel = stringResource(R.string.reader_engine_foliate_badge)
    val tocEmptyLabel = stringResource(R.string.reader_engine_foliate_toc_empty)
    val unsupportedWebViewLabel = stringResource(R.string.reader_engine_foliate_unsupported_webview)
    val rendererGoneLabel = stringResource(R.string.reader_engine_foliate_renderer_gone)
    val loadTimeoutLabel = stringResource(R.string.reader_engine_foliate_timeout)
    val disabledToast = stringResource(R.string.reader_engine_foliate_disabled_toast)

    fun handleEvent(type: String, payload: JSONObject) {
        when (val event = FoliateEventParser.parse(type, payload)) {
            null -> Unit
            is FoliateReaderEvent.Ready -> {
                documentTitle = event.payload.title.ifBlank { latestState.value.book?.title.orEmpty() }
                val rows = mutableListOf<FoliateTocRow>()
                flattenToc(event.payload.toc, rows)
                tocRows = rows
                errorMessage = null
                if (!opened) {
                    opened = true
                    latestOnFirstContentDrawn.value()
                }
            }
            is FoliateReaderEvent.Relocate -> {
                val relocate = event.payload
                progressPercent = relocate.percent100.roundToInt().coerceIn(0, 100)
                chapterTitle = relocate.chapterTitle
                val section = relocate.sectionIndex.coerceAtLeast(0)
                val page = relocate.page.coerceAtLeast(0)
                val commitKey = section to page
                if (lastCommittedKey != commitKey) {
                    lastCommittedKey = commitKey
                    val chapterCount = latestState.value.chapterCount
                    val chapter = if (chapterCount > 0) section.coerceIn(0, chapterCount - 1) else 0
                    viewModel.onEpubPageCommitted(
                        chapterIndex = chapter,
                        pageIndex = page,
                        pageCount = relocate.totalPages.coerceAtLeast(1),
                        locatorJson = null
                    )
                }
            }
            is FoliateReaderEvent.Footnote -> {
                val footnote = event.payload
                footnoteLabel = footnote.label
                footnoteText = footnote.text.ifBlank {
                    footnote.html.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
                }.ifBlank { null }
            }
            is FoliateReaderEvent.ExternalLink -> openFoliateExternalLink(context, event.payload.href)
            is FoliateReaderEvent.Error -> {
                val error = event.payload
                errorMessage = listOf(error.code, error.message).filter(String::isNotBlank).joinToString(" · ")
                    .ifBlank { failedTitle }
            }
        }
    }

    fun invokeFoliate(method: String, payloadJson: String = "{}") {
        val view = webViewHolder.value ?: return
        view.evaluateJavascript(FoliateBridgeProtocol.invokeScript(method, payloadJson), null)
    }

    LaunchedEffect(themeJsonString, opened) {
        if (opened) invokeFoliate(FoliateBridgeProtocol.METHOD_SET_THEME, themeJsonString)
    }

    val effectiveError = errorMessage ?: if (!webMessageSupported) unsupportedWebViewLabel else null

    // 兜底：Ready 消息丢失 / 解析卡住时，10 秒后转入可重试 / 可回退的错误态，绝不让遮罩永久转圈。
    LaunchedEffect(bookId, reloadToken, opened) {
        if (opened || rendererGone) return@LaunchedEffect
        delay(FOLIATE_LOAD_TIMEOUT_MS)
        if (!opened && errorMessage == null && !rendererGone) {
            errorMessage = loadTimeoutLabel
        }
    }

    BackHandler {
        when {
            showToc -> showToc = false
            footnoteText != null -> {
                footnoteText = null
                footnoteLabel = null
            }
            else -> onNavigateBack()
        }
    }
    Box(modifier = modifier.fillMaxSize().background(paperColor)) {
        if (readerActive) {
            ReaderSystemBarStyle(backgroundColor = paperColor, useDarkIcons = !nightDisplay)
        }
        if (webMessageSupported && !rendererGone) {
            key(reloadToken) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        val created = WebView(viewContext)
                        // 与 PWA 容器同款：构造同链显式关闭 content:// / file://，再复用共享安全配置。
                        created.settings.setAllowContentAccess(false)
                        created.settings.setAllowFileAccess(false)
                        configureEpubWebViewSettings(created)
                        created.setBackgroundColor(paperArgb)
                        val assetLoader = buildFoliateAssetLoader(
                            context = viewContext.applicationContext,
                            bookFile = bookFile,
                            mimeType = bookMimeType
                        )
                        // Lint RequiresFeature 要求在调用点直接做 isFeatureSupported 守卫。
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                            WebViewCompat.addWebMessageListener(
                                created,
                                "shufangNative",
                                setOf(FOLIATE_ORIGIN),
                                object : WebViewCompat.WebMessageListener {
                                    override fun onPostMessage(
                                        sourceView: WebView,
                                        message: WebMessageCompat,
                                        sourceOrigin: Uri,
                                        isMainFrame: Boolean,
                                        replyProxy: JavaScriptReplyProxy
                                    ) {
                                        if (!isMainFrame || sourceOrigin.scheme != "https" ||
                                            sourceOrigin.host != BookRenderSession.ASSET_DOMAIN ||
                                            sourceOrigin.port != -1
                                        ) return
                                        val raw = message.data ?: return
                                        mainHandler.post {
                                            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return@post
                                            val type = root.optString("type")
                                            val payload = root.optJSONObject("payload") ?: JSONObject()
                                            handleEvent(type, payload)
                                        }
                                    }
                                }
                            )
                        }
                        created.webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest
                            ): WebResourceResponse? {
                                val url = request.url
                                if (url.scheme == "https" && url.host == BookRenderSession.ASSET_DOMAIN) {
                                    return assetLoader.shouldInterceptRequest(url) ?: blockedResponse()
                                }
                                return blockedResponse()
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest
                            ): Boolean {
                                val url = request.url
                                if (url.scheme == "https" && url.host == BookRenderSession.ASSET_DOMAIN) return false
                                openFoliateExternalLink(context, url.toString())
                                return true
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                if (pageLoaded) return
                                pageLoaded = true
                                view.evaluateJavascript(FOLIATE_BRIDGE_SHIM_JS, null)
                                view.evaluateJavascript(
                                    FoliateBridgeProtocol.invokeScript(
                                        FoliateBridgeProtocol.METHOD_OPEN_BOOK,
                                        openPayloadJson
                                    ),
                                    null
                                )
                            }

                            override fun onReceivedError(
                                view: WebView,
                                request: WebResourceRequest,
                                error: WebResourceError
                            ) {
                                if (!request.isForMainFrame) return
                                errorMessage = error.description?.toString().orEmpty().ifBlank { failedTitle }
                            }

                            override fun onReceivedHttpError(
                                view: WebView,
                                request: WebResourceRequest,
                                errorResponse: WebResourceResponse
                            ) {
                                if (request.isForMainFrame) errorMessage = "HTTP ${errorResponse.statusCode}"
                            }

                            override fun onRenderProcessGone(
                                view: WebView,
                                detail: RenderProcessGoneDetail
                            ): Boolean {
                                if (webViewHolder.value === view) webViewHolder.value = null
                                rendererGone = true
                                errorMessage = rendererGoneLabel
                                return true
                            }
                        }
                        webViewHolder.value = created
                        created.loadUrl(FOLIATE_INDEX_URL)
                        created
                    },
                    onRelease = { view ->
                        if (webViewHolder.value === view) webViewHolder.value = null
                        runCatching { view.destroy() }
                    }
                )
            }
        }

        // 顶部栏：返回 + 书名/内核徽标 + 目录。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReaderChromeCircleButton(
                icon = AppIcons.ArrowLeft,
                contentDescription = backLabel,
                onClick = onNavigateBack,
                container = chromeFill,
                contentColor = chromeInk
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = documentTitle.ifBlank { book?.title.orEmpty() },
                    color = chromeInk,
                    fontSize = AppType.Subhead,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = badgeLabel,
                    color = chromeInk.copy(alpha = 0.62f),
                    fontSize = AppType.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ReaderChromeCircleButton(
                icon = AppIcons.ListBullets,
                contentDescription = tocLabel,
                onClick = { showToc = true },
                container = chromeFill,
                contentColor = chromeInk,
                enabled = opened && tocRows.isNotEmpty()
            )
        }

        // 底部翻页栏：上一页 / 章节与进度 / 下一页（正文区域本身支持 foliate 原生左右滑动）。
        if (opened && effectiveError == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ReaderChromeCircleButton(
                    icon = AppIcons.CaretLeft,
                    contentDescription = prevLabel,
                    onClick = { invokeFoliate(FoliateBridgeProtocol.METHOD_PREV) },
                    container = chromeFill,
                    contentColor = chromeInk
                )
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (chapterTitle.isNotBlank()) {
                        Text(
                            text = chapterTitle,
                            color = chromeInk,
                            fontSize = AppType.Footnote,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = stringResource(R.string.reader_engine_foliate_progress, progressPercent),
                        color = chromeInk.copy(alpha = 0.62f),
                        fontSize = AppType.Caption,
                        maxLines = 1
                    )
                }
                ReaderChromeCircleButton(
                    icon = AppIcons.CaretRight,
                    contentDescription = nextLabel,
                    onClick = { invokeFoliate(FoliateBridgeProtocol.METHOD_NEXT) },
                    container = chromeFill,
                    contentColor = chromeInk
                )
            }
        }

        if (!opened && effectiveError == null) {
            FoliateLoadingOverlay(
                label = loadingLabel,
                ink = chromeInk,
                modifier = Modifier.fillMaxSize()
            )
        }
        effectiveError?.let { message ->
            FoliateErrorOverlay(
                title = failedTitle,
                message = message,
                fallbackLabel = fallbackLabel,
                retryLabel = retryLabel,
                ink = chromeInk,
                onFallback = {
                    FoliateReaderLabPrefs.setEnabled(context, false)
                    AppToastBus.show(disabledToast)
                },
                onRetry = {
                    errorMessage = null
                    rendererGone = false
                    opened = false
                    pageLoaded = false
                    lastCommittedKey = null
                    tocRows = emptyList()
                    progressPercent = 0
                    chapterTitle = ""
                    footnoteText = null
                    footnoteLabel = null
                    showToc = false
                    reloadToken++
                },
                modifier = Modifier.align(Alignment.Center)
            )
        }
        if (showToc) {
            FoliateTocOverlay(
                rows = tocRows,
                title = tocLabel,
                closeLabel = closeLabel,
                emptyLabel = tocEmptyLabel,
                paperColor = paperColor,
                chromeFill = chromeFill,
                chromeInk = chromeInk,
                onSelect = { row ->
                    showToc = false
                    if (row.href.isNotBlank()) {
                        invokeFoliate(
                            FoliateBridgeProtocol.METHOD_GO_TO,
                            JSONObject().put("href", row.href).toString()
                        )
                    }
                },
                onDismiss = { showToc = false },
                modifier = Modifier.fillMaxSize()
            )
        }
        footnoteText?.let { text ->
            FoliateFootnoteCard(
                title = footnoteTitle,
                label = footnoteLabel,
                text = text,
                closeLabel = closeLabel,
                paperColor = paperColor,
                chromeFill = chromeFill,
                chromeInk = chromeInk,
                onClose = {
                    footnoteText = null
                    footnoteLabel = null
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun FoliateLoadingOverlay(label: String, ink: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MochiActivityIndicator(size = 26.dp, color = ink)
            Spacer(Modifier.height(10.dp))
            Text(
                text = label,
                color = ink,
                fontSize = AppType.Footnote,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FoliateErrorOverlay(
    title: String,
    message: String,
    fallbackLabel: String,
    retryLabel: String,
    ink: Color,
    onFallback: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                color = ink,
                fontSize = AppType.Body,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                color = ink.copy(alpha = 0.68f),
                fontSize = AppType.Footnote,
                textAlign = TextAlign.Center,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MochiButton(
                    onClick = onFallback,
                    style = MochiButtonStyle.Tonal,
                    minHeight = 44.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Text(text = fallbackLabel, color = ink, fontSize = AppType.Footnote)
                }
                MochiButton(
                    onClick = onRetry,
                    style = MochiButtonStyle.Text,
                    minHeight = 44.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Text(text = retryLabel, color = ink, fontSize = AppType.Footnote)
                }
            }
        }
    }
}

@Composable
private fun FoliateTocOverlay(
    rows: List<FoliateTocRow>,
    title: String,
    closeLabel: String,
    emptyLabel: String,
    paperColor: Color,
    chromeFill: Color,
    chromeInk: Color,
    onSelect: (FoliateTocRow) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = remember { MochiRoundedRectangle(20.dp) }
    Box(modifier = modifier.background(Color(0x66000000)), contentAlignment = Alignment.BottomCenter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .clip(shape)
                .background(paperColor)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = chromeInk,
                    fontSize = AppType.Subhead,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                ReaderChromeCircleButton(
                    icon = AppIcons.X,
                    contentDescription = closeLabel,
                    onClick = onDismiss,
                    container = chromeFill,
                    contentColor = chromeInk
                )
            }
            if (rows.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emptyLabel, color = chromeInk.copy(alpha = 0.62f), fontSize = AppType.Footnote)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(rows) { row ->
                        Text(
                            text = row.label.ifBlank { row.href },
                            color = chromeInk,
                            fontSize = AppType.Subhead,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = mochiPressIndication(),
                                    onClick = { onSelect(row) }
                                )
                                .padding(
                                    start = (20 + row.level.coerceIn(0, 6) * 14).dp,
                                    end = 20.dp,
                                    top = 12.dp,
                                    bottom = 12.dp
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FoliateFootnoteCard(
    title: String,
    label: String?,
    text: String,
    closeLabel: String,
    paperColor: Color,
    chromeFill: Color,
    chromeInk: Color,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = remember { MochiRoundedRectangle(20.dp) }
    val shownTitle = if (label.isNullOrBlank()) title else "$title · $label"
    Box(modifier = modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(paperColor)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = shownTitle,
                    color = chromeInk,
                    fontSize = AppType.Subhead,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ReaderChromeCircleButton(
                    icon = AppIcons.X,
                    contentDescription = closeLabel,
                    onClick = onClose,
                    container = chromeFill,
                    contentColor = chromeInk
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = text,
                color = chromeInk,
                fontSize = AppType.Footnote,
                modifier = Modifier
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState())
            )
        }
    }
}
