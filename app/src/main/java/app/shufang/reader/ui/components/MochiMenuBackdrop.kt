@file:Suppress("MaxLineLength", "MagicNumber", "FunctionNaming", "MatchingDeclarationName")

package app.shufang.reader.ui.components

// 随身书房 2026-12-22：为 mochi-compose 液态玻璃弹出菜单提供页面背景源。
// - 主题根（EBookReaderTheme）与导航宿主（NavGraph）各有一份背景源：菜单展开时把「页面录制层」交给
//   菜单浮层采样，菜单未展开时零录制开销；
// - 关键安全边界：菜单的**弹出面板**并不画在页面的录制层里，真正会回到录制层内的只有**触发锚点**。
//   因此背景源只给浮层/入口用，锚点子树一律用 MochiMenuAnchorContent 屏蔽为 null。
//
// ── RenderNode 不可能自引用成环的证明（基于 mochi-compose 0.6.6 源码）────────────────────────────
// 记使用背景源 B 的页面录制层为 L（mochiBackdropSource(B) 里 captureLayer.record { drawContent() } 录出的
// GraphicsLayer / RenderNode），记主 ComposeView 中 L 所录制的页面内容节点集合为 V_page，记弹出菜单所在
// 浮层节点集合为 V_menu。RenderNode 自引用环 ⇔ 引用图中存在从 L 出发经过 ≥1 条边回到 L 的路径。
//   1) V_menu ∩ V_page = ∅：MochiPopoverBox / MochiDropdown（MenuEngine.Overlay）在 Android 上走
//      InWindowOverlay → PlatformWindowOverlay（InWindowOverlay.android.kt），把独立的 OverlayHost
//      (FrameLayout + 自己的 ComposeView) addView 到 DecorView，与主 ComposeView 是**兄弟 View**；
//      既不是 Compose Popup 子窗口，也不是页面 Box 的布局/绘制子孙。L 的 record 只遍历主 ComposeView 里
//      该 Box 的合成子树，物理上不可能录到 OverlayHost 的菜单节点。
//   2) 浮层 → L 的边是单向的：InWindowOverlay 在主合成里调用 overlayBackdropSource()，读到本文件提供的
//      LocalMochiBackdrop（= B），把 GlassSource 存进 OverlaySlot；OverlayHost 自己的 ComposeView 里
//      GlassRole.Menu 的 GlassBody 对 B.layer = L 做 drawLayer(L)。即 V_menu → L。
//   3) L 内部没有任何节点引用 L 或 V_menu（V_page ↛ L）：主合成里只有本函数 content 能读到非空
//      LocalMochiBackdrop；其中只有锚点（anchor/buttonContent）会真正画进页面树，而 MochiMenuAnchorContent
//      在锚点子树强制 LocalMochiBackdrop = null。mochi 0.6.6 里 MochiBarIconButton / MochiBarGroup /
//      MochiGlassCapsule 等玻璃控件经 barGlass() → rememberGlassFill(GlassRole.Control) → barGlassSource()
//      → LocalMochiBackdrop.current?.source 取源；锚点被屏蔽后返回 null，rememberGlassFill 返回 null，
//      GlassBody 走实底 fallback，不会调用 backdrop.drawBackdrop / drawLayer(L)。主合成 LocalGlassSources.bar
//      为 null，页面其余部分也没有任何 LocalMochiBackdrop 提供者；其余玻璃（kyant backdrop / haze）与 B 无关。
//   4) 故引用图只有 V_menu → L → V_page 的单向边，且 V_menu 与 V_page 不相交、V_page 内无指向 L 的边，
//      从 L 出发的任何路径只能停留在 V_page 内 → 严格 DAG，自引用环不可能存在。∎
// 反例即故障根因：e5ef717 之前 ProvideMochiMenuBackdrop 会把非空 LocalMochiBackdrop 直接传给页面里的锚点，
// 书架「…」锚点正是玻璃控件 MochiBarIconButton：展开瞬间 L.record { drawContent() } 内锚点又 drawLayer(L)，
// 形成 L → L 自引用，HWUI 原生闪退；菜单浮层本身从来没有自引用（我们显式给锚点加 MochiMenuAnchorContent
// 守卫，就是让这条不变量在代码结构上不可被调用方绕过）。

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
 *
 * [content] 里只能放 MochiPopoverBox / MochiDropdown 这类浮层入口本身；它们画进页面树的锚点/按钮内容
 * 必须再包一层 [MochiMenuAnchorContent]，否则锚点里的玻璃控件会采到正在录制的自身图层（见文件头证明）。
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
        // 2026-12-22 根治（取代 e5ef717 的 null 热修）：
        // mochi 0.6.6 的 MochiPopoverBox / MochiDropdown 面板画在 DecorView 下的兄弟 OverlayHost
        // （独立 ComposeView）里，不在页面录制层内；把背景源交到这里，InWindowOverlay 会把它带进浮层
        // 合成，菜单玻璃因此能实时采样页面又不被页面录制。页面录制层内的锚点由 MochiMenuAnchorContent
        // 单独屏蔽为 null，保证 L.record 内绝不出现 drawLayer(L) 自引用（完整证明见文件头）。
        CompositionLocalProvider(LocalMochiBackdrop provides pageBackdrop) {
            content()
        }
    } else {
        content()
    }
}

/**
 * 菜单触发锚点作用域：强制 [LocalMochiBackdrop] = null。
 *
 * 锚点与页面同处 [mochiBackdropSource] 的录制子树内；若这里沿用页面背景源，锚点里的 mochi 玻璃控件
 * （MochiBarIconButton / MochiBarGroup / MochiJoinedGlassCapsule 等）会在页面录制层 record 期间再次
 * drawLayer 同一层，形成 RenderNode 自引用环（HWUI 原生闪退）。在锚点出口屏蔽背景源，玻璃控件按实底
 * fallback 绘制；菜单浮层本身拿到的是 [ProvideMochiMenuBackdrop] 在调用点捕获的页面源，不受影响。
 */
@Composable
internal fun MochiMenuAnchorContent(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMochiBackdrop provides null) {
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
