@file:Suppress("FunctionNaming", "LongMethod", "MagicNumber")
package app.shufang.reader.shufang.ui

// Modified by 随身书房 (2026-12-22): 内置浏览器全屏净化
// - 去掉 MochiSheet 圆角大弹层 / 抓手，直接嵌入 MochiBrowserView 占满全屏（状态栏以下）；
// - 顶栏改为自绘极简全屏栏：左侧唯一关闭 ×、居中锁标 + 域名、右侧刷新 / 停止（停止为小方块，
//   彻底杜绝库内「关闭 ×」与「停止加载 ×」左右双胞胎）；
// - 底部工具栏由 MochiBrowserView 自行贴齐导航栏安全区；右下叠层胶囊「存为离线文章」不变。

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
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
import app.shufang.reader.shufang.feature.webclipper.WebClipOutcome
import app.shufang.reader.shufang.feature.webclipper.WebClipViewModel
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.LocalMotionEnabled
import ui.feice.mochi.basic.MochiBrowserDefaults
import ui.feice.mochi.basic.MochiBrowserExternalPolicy
import ui.feice.mochi.basic.MochiBrowserSecurity
import ui.feice.mochi.basic.MochiBrowserState
import ui.feice.mochi.basic.MochiBrowserView
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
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
                                showBottomBar = true,
                                collapseBarsOnScroll = true,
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
                    }
                }
            }
            val currentUrl = state.currentUrl
            if (state.isVisible && currentUrl.isNotBlank() &&
                (currentUrl.startsWith("http://", true) || currentUrl.startsWith("https://", true))
            ) {
                MochiButton(
                    onClick = { clipViewModel.clip(currentUrl) },
                    enabled = !clipping,
                    style = MochiButtonStyle.Filled,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 16.dp, bottom = 86.dp),
                    minHeight = 44.dp,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (clipping) R.string.browser_clip_in_progress else R.string.browser_clip_offline
                        ),
                        style = ui.feice.mochi.theme.MochiTheme.textStyles.labelLarge
                    )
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
    val title = state.displayHost.ifBlank { state.pageTitle.ifBlank { fallbackTitle } }
    val securityIcon = when (state.security) {
        MochiBrowserSecurity.Https, MochiBrowserSecurity.Internal -> AppIcons.Lock
        MochiBrowserSecurity.Cleartext -> AppIcons.LockOpen
        MochiBrowserSecurity.Untrusted -> AppIcons.Warning
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MochiBrowserDefaults.HeaderHeight)
            .background(colors.canvas)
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
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrowserChromeButton(
                icon = AppIcons.X,
                contentDescription = stringResource(R.string.close),
                colors = colors,
                onClick = { state.dismiss() }
            )
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ControlIcon(
                    imageVector = securityIcon,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = colors.textSecondary
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
            .background(colors.canvas)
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
