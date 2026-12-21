@file:Suppress("MagicNumber")
package app.shufang.reader.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.shufang.reader.shufang.design.ShufangGlassTokens
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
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

/** iOS 26 细线分隔色：浅色 #E5E5EA、深色 #38383A。 */
@Composable
internal fun ios26Hairline(): Color = AppColors.Divider

/** iOS 26 强调红：删除操作 #FF3B30（深色 #FF453A）。 */
@Composable
internal fun ios26Destructive(): Color = AppColors.Destructive
