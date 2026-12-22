package app.shufang.reader.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import app.shufang.reader.ui.components.progressiveBlurEnabled
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

enum class ShufangBackgroundScene { HOME, BOOKSHELF, SECONDARY }

val LocalShufangBackgroundPresent = staticCompositionLocalOf { false }
val LocalShufangBackgroundBackdrop = staticCompositionLocalOf<Backdrop?> { null }
internal val LocalProgressiveBlurBackgroundBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Modified by 随身书房 (2026-12-20): 默认浅色外观彻底改为纯净冷灰白 `#F2F2F7`（深色纯黑）。
 * 旧版吉祥物插画背景已在深度瘦身中删除，不再绘制暖渐变插画背景；
 * 自定义版背景（[CustomBackgroundHost]）仍按原逻辑叠加。
 */
@Composable
fun ShufangBackgroundHost(
    scene: ShufangBackgroundScene,
    modifier: Modifier = Modifier,
    bookshelfHeaderBottom: Float = 0f,
    backgroundBackdrop: LayerBackdrop? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val customBackground = rememberResolvedCustomBackground()
    if (customBackground != null) {
        CustomBackgroundHost(customBackground, modifier, backgroundBackdrop, content)
        return
    }
    // 2026-12-23（R6-P0 评估结论）：默认纯色画布分支刻意不提供 backdrop。
    // - 主 Tab 顶栏位于静态画布之上，下面没有滚动内容可采样，录一个 layer 只会得到纯色；
    // - 主 Tab 内容在底栏可见时已处于 mochiBackdropSource(mochiDockBackdrop) 录制层内，
    //   再叠一层 backdrop 只会多出每帧 RenderEffect 开销与嵌套录制风险；
    // - 顶栏 / 目录工具条改走无 backdrop 的静态清透冷灰玻璃 ios26ChromeGlassBase()
    //   + ios26ChromeGlassHighlight() + controlEdge 0.5dp 棱边，保持 MochiMenuAnchorContent 无环守卫不动。
    Box(modifier.background(AppColors.WindowBg), content = content)
}

/** Edition-supplied background for the current page group and appearance, or null. */
@Composable
fun rememberResolvedCustomBackground(): AppSurfaceBackground? {
    if (LocalEInkMode.current) return null
    return LocalAppSurfaceCustomization.current?.background(LocalAppPageGroup.current, LocalIsDarkTheme.current)
}

/** Same layering as the page background: only the background sibling is recorded for glass. */
@Composable
private fun CustomBackgroundHost(
    background: AppSurfaceBackground,
    modifier: Modifier,
    backgroundBackdrop: LayerBackdrop?,
    content: @Composable BoxScope.() -> Unit
) {
    val localBackdrop = rememberLayerBackdrop()
    val backdrop = backgroundBackdrop ?: localBackdrop
    val progressiveBackground = progressiveBlurEnabled(
        LocalLiquidGlassCapability.current.supported, LocalEInkMode.current, LocalReduceTransparency.current
    )
    // Recording is only needed for the progressive edge blur.
    Box(modifier) {
        background.Layer(Modifier.matchParentSize().then(if (progressiveBackground) Modifier.layerBackdrop(backdrop) else Modifier))
        CompositionLocalProvider(
            LocalShufangBackgroundPresent provides true,
            LocalShufangBackgroundBackdrop provides null,
            LocalProgressiveBlurBackgroundBackdrop provides backdrop.takeIf { progressiveBackground },
            LocalAppSurfaceBackground provides background
        ) { content() }
    }
}
