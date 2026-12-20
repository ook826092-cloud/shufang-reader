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

enum class LumiBackgroundScene { HOME, BOOKSHELF, SECONDARY }

val LocalLumiBackgroundPresent = staticCompositionLocalOf { false }
val LocalLumiBackgroundBackdrop = staticCompositionLocalOf<Backdrop?> { null }
internal val LocalProgressiveBlurBackgroundBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Modified by 随身书房 (2026-12-20): 默认浅色外观彻底改为纯净冷灰白 `#F2F2F7`（深色纯黑）。
 * 上游吉祥物旧图（lumi_chan_background / lumi_chan_secondary_background）已在深度瘦身中删除，
 * 不再绘制暖渐变插画背景；自定义版背景（[CustomBackgroundHost]）仍按原逻辑叠加。
 */
@Composable
fun LumiBackgroundHost(
    scene: LumiBackgroundScene,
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
    val glass = LocalAppTheme.current == "liquid_glass"
    val progressiveBackground = progressiveBlurEnabled(
        LocalLiquidGlassCapability.current.supported, LocalEInkMode.current, LocalReduceTransparency.current
    )
    // Content cards frost from a pre-blurred copy; recording is only needed for glass controls
    // and the progressive edge blur.
    val capture = glass || progressiveBackground
    Box(modifier) {
        background.Layer(Modifier.matchParentSize().then(if (capture) Modifier.layerBackdrop(backdrop) else Modifier))
        CompositionLocalProvider(
            LocalLumiBackgroundPresent provides true,
            LocalLumiBackgroundBackdrop provides backdrop.takeIf { glass },
            LocalProgressiveBlurBackgroundBackdrop provides backdrop.takeIf { progressiveBackground },
            LocalAppSurfaceBackground provides background
        ) { content() }
    }
}
