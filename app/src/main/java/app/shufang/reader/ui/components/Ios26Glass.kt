@file:Suppress("MagicNumber")
package app.shufang.reader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.shufang.reader.shufang.design.ShufangGlassTokens
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.LocalLiquidGlassCapability
import app.shufang.reader.ui.theme.LocalReduceTransparency

// Modified by 随身书房 (2026-12-22): iOS 26 / iOS 27.2 Liquid Glass 统一表面 Token。
// 浅色为通透冷白（90%），深色 / OLED 为纯黑玻璃（#1C1C1E / #000000 基底）；
// 配 LiquidGlassSurface(forceGlass = true, controlEdge = true) 得到渐变高光 + 0.5dp 光学棱边。

/** 液态玻璃底板色：保证阅读器浮层防透字死线（≥ 88% 覆盖）。 */
@Composable
internal fun ios26GlassBase(): Color = when {
    LocalEInkMode.current -> AppColors.CardBg
    LocalReduceTransparency.current -> if (LocalIsDarkTheme.current) Color(0xFF1C1C1E) else Color.White
    LocalIsDarkTheme.current -> ShufangGlassTokens.SurfaceGlassDark
    else -> ShufangGlassTokens.SurfaceGlassLight
}

/** 叠在底板上的顶部高光渐变，让静态玻璃也有通透的液面感。 */
@Composable
internal fun ios26GlassHighlight(): Color = when {
    LocalEInkMode.current -> Color.Transparent
    LocalIsDarkTheme.current -> Color.White.copy(alpha = 0.06f)
    else -> Color.White.copy(alpha = 0.22f)
}

/**
 * 2026-12-23：无背景源时主 Tab 顶栏 / 目录工具条统一的「清透冷灰浅玻璃」底板。
 * [ios26GlassBase] 的 90% 实白要守住阅读器浮层与确认框的 ≥88% 防透字死线，不能下调；
 * 而主 Tab 顶栏与 TocSheet 工具条压在纯色画布 / 白卡上、背后没有正文，专走本 token：
 * 冷灰半透明底（浅色 78% 冷灰 #E9ECF2 / 深色 80% #2C2C2E）+ [ios26ChromeGlassHighlight]
 * 顶部高光 + LiquidGlassSurface(controlEdge = true) 的 0.5dp 控制棱边，
 * 在 #F2F2F7 画布与白色 Sheet 上呈现通透冷灰玻璃，而不是叠成 #FEFFFF 的实白塑料块。
 */
@Composable
internal fun ios26ChromeGlassBase(): Color = when {
    LocalEInkMode.current -> AppColors.CardBg
    LocalReduceTransparency.current -> if (LocalIsDarkTheme.current) Color(0xFF1C1C1E) else Color.White
    LocalIsDarkTheme.current -> Color(0xCC2C2C2E)
    else -> Color(0xC7E9ECF2)
}

/** 冷灰浅玻璃的顶部高光：浅色更亮形成液面渐变，深色克制提亮。 */
@Composable
internal fun ios26ChromeGlassHighlight(): Color = when {
    LocalEInkMode.current -> Color.Transparent
    LocalIsDarkTheme.current -> Color.White.copy(alpha = 0.08f)
    else -> Color.White.copy(alpha = 0.26f)
}

/**
 * 2026-12-23（R6 硬伤二连清）：确认框专用「冷白 / 深色」静态玻璃底。
 * - 浅色：95% 冷白 #F8F9FB（不再用纯白叠成生硬实白）；深色：94% OLED #1C1C1E；
 * - 透明度 94–95%，严守 ≥88% 防透字可读性底线；墨水屏 / 降低透明度退回不透明卡片色。
 */
@Composable
internal fun ios26AlertGlassBase(): Color = when {
    LocalEInkMode.current -> AppColors.CardBg
    LocalReduceTransparency.current -> if (LocalIsDarkTheme.current) Color(0xFF1C1C1E) else Color.White
    LocalIsDarkTheme.current -> Color(0xF01C1C1E)
    else -> Color(0xF2F8F9FB)
}

/** 确认框顶部液面高光色：浅色冷白提亮、深色克制。 */
@Composable
internal fun ios26AlertGlassHighlight(): Color = when {
    LocalEInkMode.current -> Color.Transparent
    LocalIsDarkTheme.current -> Color.White.copy(alpha = 0.08f)
    else -> Color.White.copy(alpha = 0.62f)
}

/** 确认框底部极淡冷灰压边，让静态玻璃也有上下层次（零暖黄、零投影）。 */
@Composable
internal fun ios26AlertGlassShade(): Color = when {
    LocalEInkMode.current -> Color.Transparent
    LocalIsDarkTheme.current -> Color.Black.copy(alpha = 0.16f)
    else -> Color(0xFF9BA0A8).copy(alpha = 0.10f)
}

/** 书架长按菜单分组卡底：浅色 90% 冷白 #F4F5F8、深色 90% #1C1C1E（≥88% 防透字底线）。 */
@Composable
internal fun ios26ColdGlassBase(): Color = when {
    LocalEInkMode.current -> AppColors.CardBg
    LocalReduceTransparency.current -> if (LocalIsDarkTheme.current) Color(0xFF1C1C1E) else Color.White
    LocalIsDarkTheme.current -> Color(0xE61C1C1E)
    else -> Color(0xE6F4F5F8)
}

/** 书架长按菜单分组卡顶部高光色。 */
@Composable
internal fun ios26ColdGlassHighlight(): Color = when {
    LocalEInkMode.current -> Color.Transparent
    LocalIsDarkTheme.current -> Color.White.copy(alpha = 0.08f)
    else -> Color.White.copy(alpha = 0.55f)
}

/** 书架长按菜单分组卡底部冷灰压边。 */
@Composable
internal fun ios26ColdGlassShade(): Color = when {
    LocalEInkMode.current -> Color.Transparent
    LocalIsDarkTheme.current -> Color.Black.copy(alpha = 0.14f)
    else -> Color(0xFF9BA0A8).copy(alpha = 0.08f)
}

/** 无能光学棱边（shader）时的 0.5dp 冷白 / 深色渐变描边：左上高光 → 右下暗棱。 */
internal fun ios26OpticalEdgeBrush(isDark: Boolean): Brush = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = if (isDark) 0.34f else 0.85f),
        Color.White.copy(alpha = if (isDark) 0.06f else 0.16f),
        Color.Black.copy(alpha = if (isDark) 0.50f else 0.10f)
    )
)

/**
 * 静态玻璃填充层（不裁剪、不画棱边）：底色 + 顶部高光 → 透明 → 底部压边渐变 + 可选高对比遮罩。
 * 集中在本文件（不导入 mochi）统一维护渐变绘制，供 [ios26StaticGlassSurface] 与阅读器 HUD 共用。
 */
internal fun Modifier.ios26StaticGlassLayers(
    shape: Shape,
    baseColor: Color,
    highlightColor: Color,
    shadeColor: Color,
    contrastColor: Color = Color.Transparent
): Modifier {
    val layered = this
        .background(baseColor, shape)
        .background(
            Brush.verticalGradient(
                0f to highlightColor,
                0.46f to highlightColor.copy(alpha = 0f),
                1f to shadeColor
            ),
            shape
        )
    return if (contrastColor.alpha > 0f) layered.background(contrastColor, shape) else layered
}

/**
 * 无 backdrop 的静态玻璃表面（确认框 / 书架长按菜单共用）：
 * 1. 高覆盖冷白 / 深色底（≥88% 防透字）；
 * 2. 顶部液面高光 → 透明 → 底部极淡压边的竖向渐变，形成细腻层次；
 * 3. 高对比模式叠加中性遮罩（[liquidGlassContrastScrim]）；
 * 4. 0.5dp 光学棱边（[liquidGlassControlEdge]：外侧暗棱 + 内侧高光棱，冷白 / 深色都清晰可辨）；
 *    光学能力不可用 / 关闭时退回 [ios26OpticalEdgeBrush] 渐变描边；墨水屏 / 降低透明度退回 0.5dp 细线。
 * 只读绘制，不捕获、不提供任何 backdrop，不触碰 MochiMenuAnchorContent 无环守卫。
 */
@Composable
internal fun Modifier.ios26StaticGlassSurface(
    shape: Shape,
    baseColor: Color,
    highlightColor: Color,
    shadeColor: Color = Color.Transparent,
    isDark: Boolean = LocalIsDarkTheme.current
): Modifier {
    val decorative = !LocalEInkMode.current && !LocalReduceTransparency.current
    val clipped = this.clip(shape)
    if (!decorative) return clipped.background(baseColor, shape).border(0.5.dp, AppColors.Divider, shape)
    val contrast = liquidGlassContrastScrim(LocalLiquidGlassContrastEnabled.current, baseColor)
    val withContrast = clipped.ios26StaticGlassLayers(shape, baseColor, highlightColor, shadeColor, contrast)
    val opticalEdge = LocalLiquidGlassControlEdgeEnabled.current && LocalLiquidGlassCapability.current.supported
    return withContrast.then(
        if (opticalEdge) {
            Modifier.liquidGlassControlEdge(shape, baseColor, isDark, LocalLiquidGlassControlEdgeForceCanvas.current)
        } else {
            Modifier.border(0.5.dp, ios26OpticalEdgeBrush(isDark), shape)
        }
    )
}

/** iOS 26 细线分隔色：浅色 #E5E5EA、深色 #38383A。 */
@Composable
internal fun ios26Hairline(): Color = AppColors.Divider

/** iOS 26 强调红：删除操作 #FF3B30（深色 #FF453A）。 */
@Composable
internal fun ios26Destructive(): Color = AppColors.Destructive
