@file:Suppress("FunctionNaming", "LongMethod")
package app.shufang.reader.shufang.ui

// Modified by 随身书房 (2026-12-21): M2-A —— 全 App 唯一内置浏览器宿主（MochiBrowserSheet）。
// - 表面强制关玻璃（MochiMaterialsScope(MochiMaterials())），使用白色 / OLED 实底，防透字；
// - 右下叠层悬浮胶囊「存为离线文章」→ WebClipViewModel → BookImportPipeline 入库为 MARKDOWN 书籍。

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.feature.webclipper.WebClipOutcome
import app.shufang.reader.shufang.feature.webclipper.WebClipViewModel
import ui.feice.mochi.basic.MochiBrowserDefaults
import ui.feice.mochi.basic.MochiBrowserDismissStyle
import ui.feice.mochi.basic.MochiBrowserExternalPolicy
import ui.feice.mochi.basic.MochiBrowserSheet
import ui.feice.mochi.basic.MochiBrowserState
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

    CompositionLocalProvider(LocalShufangBrowserState provides state) {
        Box(modifier.fillMaxSize()) {
            // 防透字死线：内置浏览器不使用实时折射玻璃，统一磨砂 / 纯色实底。
            MochiMaterialsScope(MochiMaterials()) {
                MochiBrowserSheet(
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                    onDismiss = { state.dismiss() },
                    colors = MochiBrowserDefaults.colors(
                        container = colors.canvas,
                        topBar = colors.canvas,
                        title = colors.textPrimary,
                        securityIcon = colors.textSecondary,
                        progress = ShufangBrowserAccent,
                        divider = colors.separator
                    ),
                    behavior = MochiBrowserDefaults.behavior(
                        dismissStyle = MochiBrowserDismissStyle.Close,
                        externalPolicy = MochiBrowserExternalPolicy.Ask,
                        showBottomBar = true,
                        collapseBarsOnScroll = true,
                        grabber = true,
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

/** Apple 蓝：与 ShufangTheme 默认强调色 #007AFF 一致。 */
private val ShufangBrowserAccent = androidx.compose.ui.graphics.Color(0xFF007AFF)
