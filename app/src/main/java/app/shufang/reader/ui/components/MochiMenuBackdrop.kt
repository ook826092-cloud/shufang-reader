@file:Suppress("MaxLineLength", "MagicNumber", "FunctionNaming", "MatchingDeclarationName")

package app.shufang.reader.ui.components

// 随身书房 2026-12-22：为 mochi-compose 液态玻璃弹出菜单提供页面背景源。
// - 主题根（EBookReaderTheme）放一份「按需录制」的宿主：只有菜单展开时才启用 mochiBackdropSource，
//   平时零录制开销，且只把背景源提供给菜单浮层，不改变正文页 / MochiSheet 的既有实底策略；
// - 导航宿主（NavGraph）已有常驻的 mochiDockBackdrop，直接覆盖 LocalShufangMochiBackdrop 并关闭重复录制。

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import app.shufang.reader.ui.theme.AppColors

/** 菜单背景需求计数：展开菜单时 +1，收起时 -1；主题宿主据此按需开启页面录制。 */
internal class MochiMenuBackdropState {
    var activeCount by mutableIntStateOf(0)
        private set

    val active: Boolean get() = activeCount > 0

    fun acquire() {
        activeCount += 1
    }

    fun release() {
        activeCount = (activeCount - 1).coerceAtLeast(0)
    }
}

/** 页面 / 导航宿主提供的 mochi 菜单取样背景（供菜单浮层取样，正文自身不读取）。 */
@SuppressLint("ComposeCompositionLocalUsage")
internal val LocalShufangMochiBackdrop = staticCompositionLocalOf<MochiBackdrop?> { null }

/** 主题宿主的需求状态；导航宿主传入 null 表示已有常驻背景源，无需按需录制。 */
@SuppressLint("ComposeCompositionLocalUsage")
internal val LocalShufangMenuBackdropState = compositionLocalOf<MochiMenuBackdropState?> { null }

/**
 * 仅在 [expanded] 为真时向 mochi 的 [LocalMochiBackdrop] 提供页面背景源，
 * 让 [ui.feice.mochi.basic.MochiPopoverBox] / [ui.feice.mochi.basic.MochiDropdown] 画成真正的液态玻璃。
 */
@Composable
internal fun ProvideMochiMenuBackdrop(
    expanded: Boolean,
    content: @Composable () -> Unit
) {
    val state = LocalShufangMenuBackdropState.current
    DisposableEffect(state, expanded) {
        if (expanded) state?.acquire()
        onDispose { if (expanded) state?.release() }
    }
    val pageBackdrop = LocalShufangMochiBackdrop.current
    if (pageBackdrop != null) {
        CompositionLocalProvider(LocalMochiBackdrop provides pageBackdrop) {
            content()
        }
    } else {
        content()
    }
}

/**
 * 主题根宿主：按需录制整页内容，供本 Activity 内所有 mochi 玻璃弹出菜单取样。
 * 菜单未展开时不会挂载 mochiBackdropSource，零额外绘制层开销。
 */
@Composable
internal fun ShufangMochiBackdropHost(content: @Composable () -> Unit) {
    val state = remember { MochiMenuBackdropState() }
    val backdrop = rememberMochiBackdrop(background = AppColors.WindowBg)
    CompositionLocalProvider(
        LocalShufangMochiBackdrop provides backdrop,
        LocalShufangMenuBackdropState provides state
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (state.active) Modifier.mochiBackdropSource(backdrop) else Modifier)
        ) {
            content()
        }
    }
}
