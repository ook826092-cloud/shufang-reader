@file:Suppress("FunctionNaming", "LongMethod", "MagicNumber")
package app.shufang.reader.shufang.ui

// Modified by 随身书房 (2026-12-22): 内置浏览器全屏净化
// - 去掉 MochiSheet 圆角大弹层 / 抓手，直接嵌入 MochiBrowserView 占满全屏（状态栏以下）；
// - 顶栏改为自绘极简全屏栏：左侧唯一关闭 ×、居中锁标 + 域名（44dp 热区地址栏，44dp 提交箭头）、
//   右侧刷新 / 停止（停止为小方块，彻底杜绝库内「关闭 ×」与「停止加载 ×」左右双胞胎）；
// - 底部自绘工具栏（后退 / 前进 / 分享 / 外部打开 / 更多菜单，含「存为离线文章」与服务端复制链接），
//   贴齐导航栏安全区。

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.design.ShufangThemeColors
import app.shufang.reader.shufang.feature.webbookmark.BingSearchHelper
import app.shufang.reader.shufang.feature.webclipper.WebClipOutcome
import app.shufang.reader.shufang.feature.webclipper.WebClipViewModel
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.util.AppBrowser
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupDropdownItem
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiBottomToolbar
import ui.feice.mochi.basic.MochiBrowserDefaults
import ui.feice.mochi.basic.MochiBrowserExternalPolicy
import ui.feice.mochi.basic.MochiBrowserSecurity
import ui.feice.mochi.basic.MochiBrowserState
import ui.feice.mochi.basic.MochiBrowserView
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.theme.MochiMaterials
import ui.feice.mochi.theme.MochiMaterialsScope

/** 全 App 共享的内置浏览器状态；仅由 MainNavGraph 提供。 */
val LocalShufangBrowserState = staticCompositionLocalOf<MochiBrowserState?> { null }

/**
 * 内置浏览器宿主：放在 MainNavGraph 根 Box 最上层即可被全 App 复用。
 * 任何页面调用 [app.shufang.reader.util.AppBrowser.open] 或 [MochiBrowserState.open] 都会弹出同一面板。
 */
@Composable
fun ShufangBrowserHost(
    state: MochiBrowserState,
    modifier: Modifier = Modifier,
    clipViewModel: WebClipViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = ShufangTheme.colors
    val toastState = rememberMochiToastState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val clipping by clipViewModel.clipping.collectAsStateWithLifecycle()
    val outcome by clipViewModel.lastOutcome.collectAsStateWithLifecycle()

    LaunchedEffect(outcome) {
        val current = outcome ?: return@LaunchedEffect
        val (title, subtitle) = when (current) {
            is WebClipOutcome.Success ->
                if (current.imported) resources.getString(R.string.browser_clip_saved) to current.title
                else resources.getString(R.string.browser_clip_exists) to current.title
            is WebClipOutcome.Failure -> resources.getString(R.string.browser_clip_failed) to current.message
        }
        toastState.show(title = title, subtitle = subtitle, durationMillis = 2600)
        clipViewModel.consumeOutcome()
    }

    // 网页历史优先后退；没有历史可退时一次返回键直接收起全屏浏览器（与系统返回一致）。
    BackHandler(enabled = state.isVisible && !state.canGoBack) { state.dismiss() }

    CompositionLocalProvider(LocalShufangBrowserState provides state) {
        Box(modifier.fillMaxSize()) {
            // 防透字死线：内置浏览器不使用实时折射玻璃，统一磨砂 / 纯色实底。
            MochiMaterialsScope(MochiMaterials()) {
                if (state.isVisible) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.canvas)
                            .statusBarsPadding()
                    ) {
                        MochiBrowserView(
                            state = state,
                            modifier = Modifier.fillMaxSize(),
                            // 顶栏由自绘全屏栏接管；传 null 后库内不再画关闭钮，也与右侧停止图标无关。
                            onClose = null,
                            colors = MochiBrowserDefaults.colors(
                                container = colors.canvas,
                                topBar = colors.canvas,
                                title = colors.textPrimary,
                                securityIcon = colors.textSecondary,
                                progress = ShufangBrowserAccent,
                                divider = colors.separator
                            ),
                            behavior = MochiBrowserDefaults.behavior(
                                externalPolicy = MochiBrowserExternalPolicy.Ask,
                                // 2026-12-22：底栏由本宿主自绘（含「存为离线文章」入口菜单），不再随滚动自动收起。
                                showBottomBar = false,
                                collapseBarsOnScroll = false,
                                grabber = false,
                                hideNavigationBar = true,
                                javaScriptEnabled = true,
                                domStorageEnabled = true,
                                supportZoom = true
                            ),
                            onExternalUri = { uri: Uri ->
                                val scheme = uri.scheme?.lowercase().orEmpty()
                                if (scheme == "http" || scheme == "https") {
                                    false
                                } else {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                    true
                                }
                            }
                        )
                        BrowserTopBar(
                            state = state,
                            colors = colors,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        BrowserBottomBar(
                            state = state,
                            colors = colors,
                            clipping = clipping,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            onCopyUrl = {
                                clipboard.setText(AnnotatedString(state.currentUrl))
                                scope.launch {
                                    toastState.show(
                                        title = resources.getString(R.string.web_bookmark_copy_link_success),
                                        durationMillis = 2000
                                    )
                                }
                            },
                            onOpenExternal = {
                                if (state.currentUrl.isNotBlank()) {
                                    AppBrowser.openExternally(context, state.currentUrl)
                                }
                            },
                            onClip = { clipViewModel.clip(state.currentUrl) }
                        )
                    }
                }
            }
            MochiToastHost(state = toastState)
        }
    }
}

/**
 * 全屏极简顶栏：覆盖 [MochiBrowserView] 自带的 56dp 顶栏。
 *
 * - 左：唯一关闭按钮（×）；
 * - 中：安全锁标 + 域名（长域名自动省略）；
 * - 右：刷新；加载中切为停止（实心小方块，绝不再出现第二个 ×）。
 */
@Composable
private fun BrowserTopBar(
    state: MochiBrowserState,
    colors: ShufangThemeColors,
    modifier: Modifier = Modifier
) {
    val progress by animateFloatAsState(
        targetValue = state.progress.coerceIn(0f, 1f),
        label = "shufangBrowserProgress"
    )
    val fallbackTitle = stringResource(R.string.browser_page_untitled)
    val confirmLabel = stringResource(R.string.confirm)
    val title = state.displayHost.ifBlank { state.pageTitle.ifBlank { fallbackTitle } }
    val securityIcon = when (state.security) {
        MochiBrowserSecurity.Https, MochiBrowserSecurity.Internal -> AppIcons.Lock
        MochiBrowserSecurity.Cleartext -> AppIcons.LockOpen
        MochiBrowserSecurity.Untrusted -> AppIcons.Warning
    }
    var editing by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    fun submit() {
        val text = input.trim()
        if (text.isEmpty()) return
        state.loadUrl(resolveBrowserInput(text))
        editing = false
        keyboard?.hide()
    }
    LaunchedEffect(editing) {
        if (editing) {
            input = state.currentUrl.ifBlank { state.displayHost }
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MochiBrowserDefaults.HeaderHeight)
            .background(colors.canvas.copy(alpha = 0.92f))
    ) {
        // 触摸屏障：空白区域也不让事件穿透到下层被遮住的库内旧顶栏按钮。
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                }
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BrowserChromeButton(
                icon = AppIcons.X,
                contentDescription = stringResource(R.string.close),
                colors = colors,
                onClick = { state.dismiss() }
            )
            val addressInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .shelfPress(
                        interactionSource = addressInteraction,
                        enabled = !editing,
                        pressedScale = 0.98f,
                        label = "browserAddressBar"
                    )
                    .clip(CircleShape)
                    .background(colors.card.copy(alpha = 0.88f))
                    .border(0.5.dp, colors.separator, CircleShape)
                    .clickable(
                        interactionSource = addressInteraction,
                        indication = null,
                        enabled = !editing,
                        role = Role.Button
                    ) { editing = true }
                    .semantics { contentDescription = title },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (editing) {
                    Spacer(Modifier.width(14.dp))
                    ControlIcon(
                        imageVector = securityIcon,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = colors.textSecondary
                    )
                    Spacer(Modifier.width(6.dp))
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester),
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary
                        ),
                        cursorBrush = SolidColor(ShufangBrowserAccent),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(onGo = { submit() })
                    )
                    val submitInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .shelfPress(
                                interactionSource = submitInteraction,
                                pressedScale = 0.94f,
                                label = "browserSubmit"
                            )
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = submitInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = { submit() }
                            )
                            .semantics { contentDescription = confirmLabel },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(ShufangBrowserAccent),
                            contentAlignment = Alignment.Center
                        ) {
                            ControlIcon(
                                imageVector = AppIcons.ArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = Color.White
                            )
                        }
                    }
                    Spacer(Modifier.width(2.dp))
                } else {
                    Spacer(Modifier.width(14.dp))
                    ControlIcon(
                        imageVector = securityIcon,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = colors.textSecondary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    ControlIcon(
                        imageVector = AppIcons.MagnifyingGlass,
                        contentDescription = stringResource(R.string.browser_address_hint),
                        modifier = Modifier.size(15.dp),
                        tint = colors.textSecondary
                    )
                    Spacer(Modifier.width(12.dp))
                }
            }
            BrowserChromeButton(
                icon = if (state.isLoading) AppIcons.Stop else AppIcons.ArrowClockwise,
                contentDescription = stringResource(
                    if (state.isLoading) R.string.browser_stop_loading else R.string.browser_reload
                ),
                colors = colors,
                iconSize = if (state.isLoading) 12.dp else 17.dp,
                onClick = { if (state.isLoading) state.stopLoading() else state.reload() }
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(0.5.dp)
                .background(colors.separator)
        )
        if (state.isLoading) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(progress)
                    .height(2.dp)
                    .background(ShufangBrowserAccent)
            )
        }
    }
}

@Composable
private fun BrowserBottomBar(
    state: MochiBrowserState,
    colors: ShufangThemeColors,
    clipping: Boolean,
    onCopyUrl: () -> Unit,
    onOpenExternal: () -> Unit,
    onClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var moreExpanded by remember { mutableStateOf(false) }
    val menuItems = persistentListOf(
        MochiItem(
            label = stringResource(if (state.isLoading) R.string.browser_stop_loading else R.string.browser_reload),
            icon = { tint ->
                ControlIcon(
                    imageVector = if (state.isLoading) AppIcons.Stop else AppIcons.ArrowClockwise,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = tint
                )
            }
        ),
        MochiItem(
            label = stringResource(R.string.browser_menu_copy_link),
            icon = { tint ->
                ControlIcon(AppIcons.Link, null, Modifier.size(17.dp), tint)
            }
        ),
        MochiItem(
            label = stringResource(R.string.browser_menu_desktop),
            icon = { tint ->
                ControlIcon(AppIcons.Globe, null, Modifier.size(17.dp), tint)
            }
        ),
        MochiItem(
            label = stringResource(R.string.browser_menu_open_external),
            icon = { tint ->
                ControlIcon(AppIcons.ArrowSquareOut, null, Modifier.size(17.dp), tint)
            }
        ),
        MochiItem(
            label = stringResource(
                if (clipping) R.string.browser_clip_in_progress else R.string.browser_clip_offline
            ),
            icon = { tint ->
                ControlIcon(AppIcons.DownloadSimple, null, Modifier.size(17.dp), tint)
            }
        )
    )
    MochiBottomToolbar(modifier = modifier, edgeColor = colors.canvas) {
        MochiBarGroup {
            MochiBarGroupItem(onClick = { state.goBack() }, enabled = state.canGoBack) {
                ControlIcon(
                    imageVector = AppIcons.CaretLeft,
                    contentDescription = stringResource(R.string.back),
                    modifier = Modifier.size(18.dp),
                    tint = colors.textPrimary
                )
            }
            MochiBarGroupItem(onClick = { state.goForward() }, enabled = state.canGoForward) {
                ControlIcon(
                    imageVector = AppIcons.CaretRight,
                    contentDescription = stringResource(R.string.browser_menu_forward),
                    modifier = Modifier.size(18.dp),
                    tint = colors.textPrimary
                )
            }
        }
        Spacer(Modifier.weight(1f))
        MochiBarGroup {
            MochiBarGroupItem(
                onClick = { shareCurrentUrl(context, state.currentUrl) },
                enabled = state.currentUrl.isNotBlank()
            ) {
                ControlIcon(
                    imageVector = AppIcons.ShareNetwork,
                    contentDescription = stringResource(R.string.browser_menu_share),
                    modifier = Modifier.size(18.dp),
                    tint = colors.textPrimary
                )
            }
            MochiBarGroupItem(
                onClick = onOpenExternal,
                enabled = state.currentUrl.isNotBlank()
            ) {
                ControlIcon(
                    imageVector = AppIcons.ArrowSquareOut,
                    contentDescription = stringResource(R.string.browser_menu_open_external),
                    modifier = Modifier.size(18.dp),
                    tint = colors.textPrimary
                )
            }
            MochiBarGroupDropdownItem(
                expanded = moreExpanded,
                onExpandedChange = { moreExpanded = it },
                items = menuItems,
                onItemClick = { index ->
                    when (index) {
                        0 -> if (state.isLoading) state.stopLoading() else state.reload()
                        1 -> onCopyUrl()
                        2 -> state.toggleDesktopMode()
                        3 -> onOpenExternal()
                        4 -> if (state.currentUrl.isNotBlank() && !clipping) onClip()
                    }
                }
            ) {
                ControlIcon(
                    imageVector = AppIcons.DotsThreeVertical,
                    contentDescription = stringResource(R.string.more_options),
                    modifier = Modifier.size(18.dp),
                    tint = colors.textPrimary
                )
            }
        }
    }
}

private fun resolveBrowserInput(raw: String): String {
    val text = raw.trim()
    if (text.startsWith("http://", true) || text.startsWith("https://", true)) return text
    val hostLike = text.none { it.isWhitespace() } &&
        (text.contains('.') || text.equals("localhost", true))
    return if (hostLike) "https://$text" else BingSearchHelper.buildSearchUrl(text) ?: text
}

private fun shareCurrentUrl(context: Context, url: String) {
    if (url.isBlank()) return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

/** 44dp 热区圆形顶栏钮：纯白圆底 + 0.5dp 细线 + 0.94f 克制的按压回弹。 */
@Composable
private fun BrowserChromeButton(
    icon: ImageVector,
    contentDescription: String,
    colors: ShufangThemeColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 18.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motionEnabled = LocalMotionEnabled.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && motionEnabled) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 900f),
        label = "shufangBrowserChromePress"
    )
    Box(
        modifier = modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(colors.card.copy(alpha = 0.86f))
            .border(0.5.dp, colors.separator, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = colors.textPrimary
        )
    }
}

/** Apple 蓝：与 ShufangTheme 默认强调色 #007AFF 一致。 */
private val ShufangBrowserAccent = androidx.compose.ui.graphics.Color(0xFF007AFF)
