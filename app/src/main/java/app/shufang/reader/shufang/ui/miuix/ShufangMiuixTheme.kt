@file:Suppress("FunctionNaming", "MagicNumber", "MatchingDeclarationName")

// Created by 随身书房 (2026-12-22): MIUI X 双引擎底座 —— 主题桥接层。
// 把 ShufangTheme 的三态 Token（纯白 #FFFFFF / 冷灰 #F2F2F7 / OLED 纯黑 #000000）
// 映射到 miuix 的 Colors / TextStyles，强调色 Apple 蓝 #007AFF（深色 #0A84FF），警示红 #FF3B30。

package app.shufang.reader.shufang.ui.miuix

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.sp
import app.shufang.reader.shufang.design.ShufangPalette
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.design.ShufangThemeColors
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import top.yukonga.miuix.kmp.theme.lightColorScheme

/** MIUI X 兜底层的品牌色：Apple 蓝主强调 + iOS 警示红，适配浅色与 OLED 深色。 */
object ShufangMiuixPalette {
    val AccentLight: Color = Color(0xFF007AFF)
    val AccentDark: Color = Color(0xFF0A84FF)
    val WarningLight: Color = Color(0xFFFF3B30)
    val WarningDark: Color = Color(0xFFFF453A)

    val ErrorContainerLight: Color = Color(0xFFFFE9E7)
    val OnErrorContainerLight: Color = Color(0xFFD70015)
    val ErrorContainerDark: Color = Color(0xFF3A1512)
    val OnErrorContainerDark: Color = Color(0xFFFFB4AB)

    val DisabledBlueLight: Color = Color(0xFFB3D6FF)
    val DisabledBlueDark: Color = Color(0xFF1E3A5F)
    val DisabledOnBlueLight: Color = Color(0xFFF2F8FF)
    val DisabledOnBlueDark: Color = Color(0xFF7A8BA3)
    val DisabledLabelLight: Color = Color(0xFFAEAEB2)
    val DisabledLabelDark: Color = Color(0xFF636366)
    val UncheckedTrackLight: Color = Color(0xFFE5E5EA)
    val UncheckedTrackDark: Color = Color(0xFF3A3A3C)
    val TonalContainerLight: Color = Color(0xFFEAF3FF)
    val TonalContainerDark: Color = Color(0xFF102D4F)
    val SecondaryContainerVariantLight: Color = Color(0xFFE5E5EA)
    val SecondaryContainerVariantDark: Color = Color(0xFF3A3A3C)
}

/** 把随身书房语义色板转换成 miuix [Colors]：浅色走纯白/冷灰，深色走 OLED 纯黑 + #1C1C1E 容器。 */
fun shufangMiuixColors(colors: ShufangThemeColors): Colors =
    if (colors.isDark) shufangMiuixDarkColors(colors) else shufangMiuixLightColors(colors)

private fun shufangMiuixLightColors(colors: ShufangThemeColors): Colors = lightColorScheme().copy(
    primary = ShufangMiuixPalette.AccentLight,
    onPrimary = Color.White,
    primaryVariant = ShufangMiuixPalette.AccentLight,
    onPrimaryVariant = Color(0xFFAECDFF),
    error = ShufangMiuixPalette.WarningLight,
    onError = Color.White,
    errorContainer = ShufangMiuixPalette.ErrorContainerLight,
    onErrorContainer = ShufangMiuixPalette.OnErrorContainerLight,
    disabledPrimary = ShufangMiuixPalette.DisabledBlueLight,
    disabledOnPrimary = ShufangMiuixPalette.DisabledOnBlueLight,
    disabledPrimaryButton = ShufangMiuixPalette.DisabledBlueLight,
    disabledOnPrimaryButton = Color.White,
    disabledPrimarySlider = ShufangMiuixPalette.DisabledBlueLight,
    primaryContainer = ShufangMiuixPalette.TonalContainerLight,
    onPrimaryContainer = ShufangMiuixPalette.AccentLight,
    secondary = ShufangMiuixPalette.UncheckedTrackLight,
    onSecondary = Color.White,
    secondaryVariant = ShufangPalette.CoolGray,
    onSecondaryVariant = colors.textPrimary,
    disabledSecondary = ShufangPalette.CoolGray,
    disabledOnSecondary = Color(0xFFC7C7CC),
    disabledSecondaryVariant = ShufangPalette.CoolGray,
    disabledOnSecondaryVariant = ShufangMiuixPalette.DisabledLabelLight,
    secondaryContainer = ShufangPalette.CoolGray,
    onSecondaryContainer = colors.textSecondary,
    secondaryContainerVariant = ShufangMiuixPalette.SecondaryContainerVariantLight,
    onSecondaryContainerVariant = colors.textSecondary,
    tertiaryContainer = ShufangMiuixPalette.TonalContainerLight,
    onTertiaryContainer = ShufangMiuixPalette.AccentLight,
    tertiaryContainerVariant = ShufangMiuixPalette.TonalContainerLight,
    background = colors.groupedBackground,
    onBackground = colors.textPrimary,
    onBackgroundVariant = colors.textSecondary,
    surface = colors.groupedBackground,
    onSurface = colors.textPrimary,
    surfaceVariant = colors.card,
    onSurfaceSecondary = colors.textPrimary,
    onSurfaceVariantSummary = colors.textSecondary,
    onSurfaceVariantActions = colors.textSecondary,
    disabledOnSurface = ShufangMiuixPalette.DisabledLabelLight,
    surfaceContainer = colors.card,
    onSurfaceContainer = colors.textPrimary,
    onSurfaceContainerVariant = colors.textSecondary,
    surfaceContainerHigh = colors.card,
    onSurfaceContainerHigh = colors.textPrimary,
    surfaceContainerHighest = colors.card,
    onSurfaceContainerHighest = colors.textPrimary,
    outline = colors.outline,
    dividerLine = colors.separator,
    windowDimming = Color(0x4D000000),
    sliderKeyPoint = Color(0x4DA3B3CD),
    sliderKeyPointForeground = ShufangMiuixPalette.AccentLight,
    sliderBackground = Color(0x0F000000)
)

private fun shufangMiuixDarkColors(colors: ShufangThemeColors): Colors = darkColorScheme().copy(
    primary = ShufangMiuixPalette.AccentDark,
    onPrimary = Color.White,
    primaryVariant = ShufangMiuixPalette.AccentDark,
    onPrimaryVariant = Color(0xFF99C7F1),
    error = ShufangMiuixPalette.WarningDark,
    onError = Color.White,
    errorContainer = ShufangMiuixPalette.ErrorContainerDark,
    onErrorContainer = ShufangMiuixPalette.OnErrorContainerDark,
    disabledPrimary = ShufangMiuixPalette.DisabledBlueDark,
    disabledOnPrimary = ShufangMiuixPalette.DisabledLabelDark,
    disabledPrimaryButton = ShufangMiuixPalette.DisabledBlueDark,
    disabledOnPrimaryButton = ShufangMiuixPalette.DisabledOnBlueDark,
    disabledPrimarySlider = ShufangMiuixPalette.DisabledBlueDark,
    primaryContainer = ShufangMiuixPalette.TonalContainerDark,
    onPrimaryContainer = Color.White,
    secondary = ShufangMiuixPalette.UncheckedTrackDark,
    onSecondary = ShufangPalette.TextPrimaryDark,
    secondaryVariant = ShufangPalette.DarkContainerHigh,
    onSecondaryVariant = colors.textPrimary,
    disabledSecondary = ShufangPalette.DarkContainerHigh,
    disabledOnSecondary = ShufangMiuixPalette.DisabledLabelDark,
    disabledSecondaryVariant = ShufangPalette.DarkContainerHigh,
    disabledOnSecondaryVariant = ShufangMiuixPalette.DisabledLabelDark,
    secondaryContainer = ShufangPalette.DarkContainerHigh,
    onSecondaryContainer = colors.textSecondary,
    secondaryContainerVariant = ShufangMiuixPalette.SecondaryContainerVariantDark,
    onSecondaryContainerVariant = colors.textSecondary,
    tertiaryContainer = ShufangMiuixPalette.TonalContainerDark,
    onTertiaryContainer = ShufangMiuixPalette.AccentDark,
    tertiaryContainerVariant = ShufangPalette.DarkContainerHigh,
    background = colors.canvas,
    onBackground = colors.textPrimary,
    onBackgroundVariant = colors.textSecondary,
    surface = colors.canvas,
    onSurface = colors.textPrimary,
    surfaceVariant = colors.card,
    onSurfaceSecondary = colors.textPrimary,
    onSurfaceVariantSummary = colors.textSecondary,
    onSurfaceVariantActions = colors.textSecondary,
    disabledOnSurface = ShufangMiuixPalette.DisabledLabelDark,
    surfaceContainer = colors.card,
    onSurfaceContainer = colors.textPrimary,
    onSurfaceContainerVariant = colors.textSecondary,
    surfaceContainerHigh = ShufangPalette.DarkContainerHigh,
    onSurfaceContainerHigh = colors.textPrimary,
    surfaceContainerHighest = ShufangPalette.DarkContainerHighest,
    onSurfaceContainerHighest = colors.textPrimary,
    outline = colors.outline,
    dividerLine = colors.separator,
    windowDimming = Color(0x99000000),
    sliderKeyPoint = Color(0x4D7A8AA6),
    sliderKeyPointForeground = ShufangMiuixPalette.AccentDark,
    sliderBackground = Color(0x26FFFFFF)
)

/** 苹果味中文排版：系统无衬线、CJK 字距归零、行高按 1.42–1.50 收紧。 */
private fun shufangMiuixTextStyle(
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    motion: TextMotion = TextMotion.Static
): TextStyle = TextStyle(
    textMotion = motion,
    fontFamily = FontFamily.SansSerif,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = 0.sp,
    lineHeightStyle = LineHeightStyle(
        LineHeightStyle.Alignment.Center,
        LineHeightStyle.Trim.None
    )
)

/** 把随身书房字阶映射到 miuix [TextStyles]。 */
fun shufangMiuixTextStyles(): TextStyles = defaultTextStyles(
    main = shufangMiuixTextStyle(16, 22, FontWeight.Normal),
    paragraph = shufangMiuixTextStyle(15, 23, FontWeight.Normal),
    body1 = shufangMiuixTextStyle(16, 22, FontWeight.Normal),
    body2 = shufangMiuixTextStyle(14, 20, FontWeight.Normal),
    button = shufangMiuixTextStyle(15, 20, FontWeight.Medium),
    footnote1 = shufangMiuixTextStyle(13, 18, FontWeight.Normal),
    footnote2 = shufangMiuixTextStyle(12, 17, FontWeight.Normal),
    headline1 = shufangMiuixTextStyle(15, 21, FontWeight.Medium),
    headline2 = shufangMiuixTextStyle(17, 23, FontWeight.SemiBold),
    subtitle = shufangMiuixTextStyle(13, 18, FontWeight.Medium),
    title1 = shufangMiuixTextStyle(22, 28, FontWeight.SemiBold),
    title2 = shufangMiuixTextStyle(17, 23, FontWeight.SemiBold),
    title3 = shufangMiuixTextStyle(16, 22, FontWeight.SemiBold),
    title4 = shufangMiuixTextStyle(15, 21, FontWeight.SemiBold)
)

/**
 * MIUI X 主题根：必须挂在 [ShufangTheme] 之内使用，读取其当前三态 Token 并桥接给 miuix 组件。
 * 只在需要用 miuix 兜底组件的子树里包一层，避免其 LocalIndication 影响旧页面既有的无涟漪按压反馈。
 */
@Composable
fun ShufangMiuixTheme(content: @Composable () -> Unit) {
    val colors = ShufangTheme.colors
    val miuixColors = remember(colors) { shufangMiuixColors(colors) }
    val miuixTextStyles = remember { shufangMiuixTextStyles() }
    MiuixTheme(
        colors = miuixColors,
        textStyles = miuixTextStyles,
        content = content
    )
}
