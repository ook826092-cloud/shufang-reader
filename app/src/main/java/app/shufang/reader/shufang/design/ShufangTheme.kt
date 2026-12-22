package app.shufang.reader.shufang.design

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.shufang.feature.themepalette.ResolvedCustomPaletteColors
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalResolvedCustomPalette
import ui.feice.mochi.theme.MochiColorScheme
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassStyle
import ui.feice.mochi.theme.MochiTextStyles
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme
import ui.feice.mochi.theme.mochiGlassMaterials

// Modified by 随身书房 (2026-12-20): M0 设计地基 —— mochi-compose:0.6.6 主题桥接与三态 Token。

/**
 * 随身书房外观模式（见 docs/DEVELOPMENT_PLAN.md §2.1）：
 * - [FOLLOW_SYSTEM]：跟随系统；浅色走晨白，深色走 OLED 纯黑（符合 iOS 原生 pureBlackDark 默认）。
 * - [MORNING_WHITE]：晨白 —— 画布纯白 `#FFFFFF`，分组底极浅冷灰白 `#F2F2F7`。
 * - [COOL_GRAY]：冷灰 —— 画布 `#F2F2F7`，卡片纯白 `#FFFFFF`。
 * - [OLED_BLACK]：OLED 纯黑 —— 画布/分组底 `#000000`，层级由冷灰容器承担。
 */
enum class ShufangThemeMode {
    FOLLOW_SYSTEM,
    MORNING_WHITE,
    COOL_GRAY,
    OLED_BLACK
}

/**
 * 视觉铁律色值（docs/DEVELOPMENT_PLAN.md §2.1）：
 * 纯白 / 冷灰白 / OLED 纯黑；**严禁米黄、暖黄、灰纸壳、陶土红**。
 */
object ShufangPalette {
    /** 晨白画布 / 卡片 */
    val MorningWhite: Color = Color(0xFFFFFFFF)

    /** 冷灰白分组底 / 备用画布 */
    val CoolGray: Color = Color(0xFFF2F2F7)

    /** OLED 纯黑画布 */
    val OledBlack: Color = Color(0xFF000000)

    /** 深色容器层级（非画布，仅用于卡片 / 浮层分层） */
    val DarkContainerLow: Color = Color(0xFF111113)
    val DarkContainer: Color = Color(0xFF1C1C1E)
    val DarkContainerHigh: Color = Color(0xFF2C2C2E)
    val DarkContainerHighest: Color = Color(0xFF3A3A3C)

    val TextPrimaryLight: Color = Color(0xFF111113)
    val TextSecondaryLight: Color = Color(0xFF6B6B70)
    val TextPrimaryDark: Color = Color(0xFFF5F5F7)
    val TextSecondaryDark: Color = Color(0xFF98989F)

    val SeparatorLight: Color = Color(0xFFE5E5EA)
    val SeparatorDark: Color = Color(0xFF2C2C2E)
    val OutlineLight: Color = Color(0xFFC6C6C8)
    val OutlineDark: Color = Color(0xFF48484A)

    /** 主强调色（Apple 蓝），自定义主题调色器未启用时使用。 */
    @Suppress("MagicNumber")
    val AccentLight: Color = Color(0xFF007AFF)
    @Suppress("MagicNumber")
    val AccentDark: Color = Color(0xFF0A84FF)

    /** 主按钮：纯黑胶囊（深色下反转为纯白胶囊） */
    val PillLight: Color = Color(0xFF000000)
    val PillDark: Color = Color(0xFFFFFFFF)

    /**
     * mochi-compose 动态配色种子（仅用于生成未显式覆盖的语义角色）。
     * 必须保持中性冷灰：旧种子的青绿色会把未覆盖的 secondaryContainer / tertiary* 染成薄荷绿，
     * 让 Tonal 胶囊按钮和头像圆钮在真机纯白卡片上泛绿（2026-12-22 小米真机截图实锤）。
     */
    @Suppress("MagicNumber")
    val MochiKeyColor: Color = Color(0xFF8E8E93)
}

/**
 * 防透字磨砂浮层 Token（docs/DEVELOPMENT_PLAN.md §2.7 死线）：
 * 阅读器浮层覆盖在 WebView 正文上时，**禁止实时折射采样玻璃**，必须用高可读磨砂底：
 * - 浅色：`white 88%–92%` + `0.5dp` 细描边 + 轻投影；
 * - OLED / 深色：`black 84%–90%` + `0.5dp` 浅描边；
 * - 浮层内文字 / 图标对比度 ≥ 4.5:1（WCAG AA）。
 */
object ShufangGlassTokens {
    /** 浅色高可读磨砂底：white 90%（0xE6 ≈ 90.2%） */
    val SurfaceGlassLight: Color = Color(0xE6FFFFFF)

    /** 浅色高对比磨砂底：white 92%（0xEB ≈ 92.2%） */
    val SurfaceGlassContrastLight: Color = Color(0xEBFFFFFF)

    /** 深色 / OLED 高可读磨砂底：black 88%（0xE0 ≈ 87.8%） */
    val SurfaceGlassDark: Color = Color(0xE0000000)

    /** 深色 / OLED 高对比磨砂底：black 90%（0xE6 ≈ 90.2%） */
    val SurfaceGlassContrastDark: Color = Color(0xE6000000)

    /** 防透字浮层实底与 92% / 94% 叠加色（浅色纯白、OLED #1C1C1E） */
    val OverlaySolidLight: Color = Color(0xFFFFFFFF)
    val OverlayTintLight: Color = Color(0xEBFFFFFF) // white 92%
    val OverlaySolidDark: Color = Color(0xFF1C1C1E)
    val OverlayTintDark: Color = Color(0xF01C1C1E) // #1C1C1E 94%

    /** 0.5dp 细描边 */
    val BorderLight: Color = Color(0x14000000)
    val BorderDark: Color = Color(0x33FFFFFF)

    /** 浮层轻投影（禁止脏阴影 / 大扩散） */
    val ShadowLight: Color = Color(0x1F000000)
    val ShadowDark: Color = Color(0x66000000)

    val BorderWidth = 0.5.dp
}

/**
 * 语义色板：供 `shufang/feature/` 下的页面直接读取，不写散落魔数。
 */
@Immutable
data class ShufangThemeColors(
    val mode: ShufangThemeMode,
    val isDark: Boolean,
    val canvas: Color,
    val groupedBackground: Color,
    val card: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val separator: Color,
    val outline: Color,
    val pillButton: Color,
    val onPillButton: Color,
    val glassSurface: Color,
    val glassSurfaceContrast: Color,
    val glassBorder: Color,
    val glassShadow: Color
)

private val MorningWhiteColors = ShufangThemeColors(
    mode = ShufangThemeMode.MORNING_WHITE,
    isDark = false,
    canvas = ShufangPalette.MorningWhite,
    groupedBackground = ShufangPalette.CoolGray,
    card = ShufangPalette.MorningWhite,
    textPrimary = ShufangPalette.TextPrimaryLight,
    textSecondary = ShufangPalette.TextSecondaryLight,
    accent = ShufangPalette.AccentLight,
    separator = ShufangPalette.SeparatorLight,
    outline = ShufangPalette.OutlineLight,
    pillButton = ShufangPalette.PillLight,
    onPillButton = Color.White,
    glassSurface = ShufangGlassTokens.SurfaceGlassLight,
    glassSurfaceContrast = ShufangGlassTokens.SurfaceGlassContrastLight,
    glassBorder = ShufangGlassTokens.BorderLight,
    glassShadow = ShufangGlassTokens.ShadowLight
)

private val CoolGrayColors = MorningWhiteColors.copy(
    mode = ShufangThemeMode.COOL_GRAY,
    canvas = ShufangPalette.CoolGray,
    groupedBackground = ShufangPalette.CoolGray,
    card = ShufangPalette.MorningWhite
)

private val OledBlackColors = ShufangThemeColors(
    mode = ShufangThemeMode.OLED_BLACK,
    isDark = true,
    canvas = ShufangPalette.OledBlack,
    groupedBackground = ShufangPalette.OledBlack,
    card = ShufangPalette.DarkContainer,
    textPrimary = ShufangPalette.TextPrimaryDark,
    textSecondary = ShufangPalette.TextSecondaryDark,
    accent = ShufangPalette.AccentDark,
    separator = ShufangPalette.SeparatorDark,
    outline = ShufangPalette.OutlineDark,
    pillButton = ShufangPalette.PillDark,
    onPillButton = Color.Black,
    glassSurface = ShufangGlassTokens.SurfaceGlassDark,
    glassSurfaceContrast = ShufangGlassTokens.SurfaceGlassContrastDark,
    glassBorder = ShufangGlassTokens.BorderDark,
    glassShadow = ShufangGlassTokens.ShadowDark
)

/** 当前子树的随身书房语义色板；由 [ShufangTheme] 在 MochiTheme 内提供。 */
val LocalShufangThemeColors = staticCompositionLocalOf { MorningWhiteColors }

/** Issue #45：已应用自定义主题调色器时，把推导色投射到随身书房语义色板。 */
private fun ShufangThemeColors.withResolvedCustomPalette(
    palette: ResolvedCustomPaletteColors
): ShufangThemeColors = copy(
    mode = if (palette.isDark) ShufangThemeMode.OLED_BLACK else ShufangThemeMode.COOL_GRAY,
    isDark = palette.isDark,
    canvas = palette.background,
    groupedBackground = palette.background,
    card = palette.card,
    textPrimary = palette.textPrimary,
    textSecondary = palette.textSecondary,
    accent = palette.accent,
    separator = palette.separator,
    outline = palette.outline,
    pillButton = palette.accent,
    onPillButton = palette.onAccent
)

/**
 * M2：全 App 摒弃老安卓大圆 Ripple —— 点击反馈交给行底色浅淡（lumiRowClickable）、
 * 按压态与触觉；这里提供一个不画任何涟漪的 IndicationNodeFactory。
 */
private class ShufangEmptyIndicationNode : Modifier.Node()

private object ShufangPressIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = ShufangEmptyIndicationNode()

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = 0
}

object ShufangTheme {
    /** 当前语义色板，随明暗模式与外观模式变化。 */
    val colors: ShufangThemeColors
        @Composable
        get() = LocalShufangThemeColors.current

    /** 当前 Mochi 配色令牌。 */
    val colorScheme: MochiColorScheme
        @Composable
        get() = MochiTheme.colorScheme

    /** 当前字阶（系统无衬线 + 苹果味中文排版精调）。 */
    val textStyles: MochiTextStyles
        @Composable
        get() = MochiTheme.textStyles
}

/** 解析实际生效的外观模式（FOLLOW_SYSTEM 落到晨白 / OLED 纯黑）。 */
fun ShufangThemeMode.resolveMode(systemInDarkTheme: Boolean): ShufangThemeMode = when (this) {
    ShufangThemeMode.FOLLOW_SYSTEM -> if (systemInDarkTheme) ShufangThemeMode.OLED_BLACK else ShufangThemeMode.MORNING_WHITE
    else -> this
}

fun shufangThemeColorsFor(mode: ShufangThemeMode, systemInDarkTheme: Boolean = false): ShufangThemeColors =
    when (mode.resolveMode(systemInDarkTheme)) {
        ShufangThemeMode.COOL_GRAY -> CoolGrayColors
        ShufangThemeMode.OLED_BLACK -> OledBlackColors
        else -> MorningWhiteColors
    }

/**
 * 构建随身书房的 [MochiColorScheme]：以 mochi-compose 的 `lightColorScheme` / `darkColorScheme` 为底，
 * 再用已冻结的随身书房三态 Token 覆盖画布 / 分组底 / 卡片 / 文字 / 胶囊主按钮。
 */
fun shufangMochiColorScheme(mode: ShufangThemeMode, systemInDarkTheme: Boolean = false): MochiColorScheme =
    shufangMochiColorScheme(shufangThemeColorsFor(mode, systemInDarkTheme))

fun shufangMochiColorScheme(colors: ShufangThemeColors): MochiColorScheme {
    return if (!colors.isDark) {
        lightColorScheme(keyColor = ShufangPalette.MochiKeyColor).copy(
            isDark = false,
            // iOS 26 / 27.2：主强调控件（确定按钮 / 开关轨道 / 滑块激活段）统一用主题强调色，
            // 不再用刺眼的纯黑胶囊（2026-12-22 真机截图反馈）。
            primary = colors.accent,
            onPrimary = if (colors.pillButton == colors.accent) colors.onPillButton else Color.White,
            primaryContainer = colors.groupedBackground,
            onPrimaryContainer = colors.textPrimary,
            secondary = ShufangPalette.DarkContainerHighest,
            onSecondary = Color.White,
            // Tonal 按钮 / 圆形图标钮（主页头像、设置目标、统计等）统一冷灰白胶囊，绝不走种子绿。
            secondaryContainer = ShufangPalette.CoolGray,
            onSecondaryContainer = colors.textPrimary,
            tertiary = ShufangPalette.DarkContainerHighest,
            onTertiary = Color.White,
            tertiaryContainer = colors.groupedBackground,
            onTertiaryContainer = colors.textPrimary,
            background = colors.canvas,
            onBackground = colors.textPrimary,
            surface = colors.card,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.groupedBackground,
            onSurfaceVariant = colors.textSecondary,
            surfaceTint = colors.card,
            inverseSurface = ShufangPalette.DarkContainer,
            inverseOnSurface = ShufangPalette.TextPrimaryDark,
            outline = colors.outline,
            outlineVariant = colors.separator,
            surfaceBright = colors.card,
            surfaceDim = colors.groupedBackground,
            surfaceContainerLowest = colors.card,
            surfaceContainerLow = colors.groupedBackground,
            surfaceContainer = colors.groupedBackground,
            surfaceContainerHigh = colors.card,
            surfaceContainerHighest = colors.card
        )
    } else {
        darkColorScheme(keyColor = ShufangPalette.MochiKeyColor, pureBlackDark = true).copy(
            isDark = true,
            primary = colors.accent,
            onPrimary = if (colors.pillButton == colors.accent) colors.onPillButton else Color.White,
            primaryContainer = ShufangPalette.DarkContainerHigh,
            onPrimaryContainer = colors.textPrimary,
            secondary = ShufangPalette.DarkContainerHighest,
            onSecondary = colors.textPrimary,
            secondaryContainer = ShufangPalette.DarkContainerHigh,
            onSecondaryContainer = colors.textPrimary,
            tertiary = ShufangPalette.DarkContainerHighest,
            onTertiary = Color.White,
            tertiaryContainer = ShufangPalette.DarkContainerHigh,
            onTertiaryContainer = colors.textPrimary,
            background = colors.canvas,
            onBackground = colors.textPrimary,
            surface = colors.card,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.card,
            onSurfaceVariant = colors.textSecondary,
            surfaceTint = colors.card,
            inverseSurface = colors.textPrimary,
            inverseOnSurface = colors.card,
            outline = colors.outline,
            outlineVariant = colors.separator,
            surfaceBright = ShufangPalette.DarkContainerHighest,
            surfaceDim = colors.canvas,
            surfaceContainerLowest = colors.canvas,
            surfaceContainerLow = ShufangPalette.DarkContainerLow,
            surfaceContainer = colors.card,
            surfaceContainerHigh = ShufangPalette.DarkContainerHigh,
            surfaceContainerHighest = ShufangPalette.DarkContainerHighest
        )
    }
}

/** 苹果味中文排版：默认系统无衬线（中文回落系统思源黑体 / Noto Sans SC），紧致字距与利落行高。 */
private fun shufangTextStyle(
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    tracking: Float = 0f,
    motion: TextMotion = TextMotion.Static
): TextStyle = TextStyle(
    textMotion = motion,
    fontFamily = FontFamily.SansSerif,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = tracking.sp,
    lineHeightStyle = LineHeightStyle(
        LineHeightStyle.Alignment.Center,
        LineHeightStyle.Trim.None
    )
)

/**
 * 随身书房字阶：
 * - 标题 600 SemiBold；
 * - 按钮 / 标签 500 Medium；
 * - CJK 字距一律归零（Apple 规范：中文不做负字距），行高按 1.42–1.50 收紧，
 *   列表 / 正文保留静态字形图集缓存（[TextMotion.Static]）。
 */
fun shufangTextStyles(): MochiTextStyles = MochiTextStyles(
    displayLarge = shufangTextStyle(57, 62, FontWeight.SemiBold, 0f, TextMotion.Animated),
    displayMedium = shufangTextStyle(45, 50, FontWeight.SemiBold, 0f, TextMotion.Animated),
    displaySmall = shufangTextStyle(36, 42, FontWeight.SemiBold, 0f, TextMotion.Animated),
    headlineLarge = shufangTextStyle(32, 38, FontWeight.SemiBold, 0f),
    headlineMedium = shufangTextStyle(28, 34, FontWeight.SemiBold, 0f),
    headlineSmall = shufangTextStyle(24, 30, FontWeight.SemiBold, 0f),
    titleLarge = shufangTextStyle(22, 28, FontWeight.SemiBold, 0f),
    titleMedium = shufangTextStyle(17, 23, FontWeight.SemiBold, 0f),
    titleSmall = shufangTextStyle(15, 21, FontWeight.SemiBold, 0f),
    bodyLarge = shufangTextStyle(17, 25, FontWeight.Normal, 0f),
    bodyMedium = shufangTextStyle(15, 22, FontWeight.Normal, 0f),
    bodySmall = shufangTextStyle(13, 18, FontWeight.Normal, 0f),
    labelLarge = shufangTextStyle(15, 20, FontWeight.Medium, 0f),
    labelMedium = shufangTextStyle(13, 18, FontWeight.Medium, 0f),
    labelSmall = shufangTextStyle(11, 15, FontWeight.Medium, 0f),
    largeTitle = shufangTextStyle(34, 40, FontWeight.SemiBold, 0f, TextMotion.Animated),
    navTitle = shufangTextStyle(17, 22, FontWeight.SemiBold, 0f),
    body = shufangTextStyle(17, 24, FontWeight.Normal, 0f),
    subhead = shufangTextStyle(15, 20, FontWeight.Normal, 0f),
    footnote = shufangTextStyle(13, 18, FontWeight.Normal, 0f)
)

/** 进程级字阶单例（不可变，可安全复用）。 */
val ShufangTypography: MochiTextStyles by lazy { shufangTextStyles() }

/**
 * 随身书房主题根（M0 设计地基）：
 * 基于 `mochi-compose:0.6.6` 的 [MochiTheme] 桥接三态 Token（晨白 / 冷灰 / OLED 纯黑）与苹果味中文排版。
 * `mochi-ios` 的 iOS 外观材质（液态玻璃 / 磨砂）已随依赖就位；但阅读器浮层必须遵守
 * [ShufangGlassTokens] 的防透字死线，不得在 WebView 正文上使用实时折射采样玻璃。
 *
 * M0 阶段仅提供地基与 Token，旧页面（`ui/theme/` 目录）保持原状，待 M1 逐页换装到 `shufang/feature/` 目录。
 */
@Composable
fun ShufangTheme(
    mode: ShufangThemeMode = ShufangThemeMode.FOLLOW_SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val resolvedMode = mode.resolveMode(systemDark)
    val resolvedCustomPalette = LocalResolvedCustomPalette.current?.takeUnless { LocalEInkMode.current }
    val baseColors = shufangThemeColorsFor(resolvedMode, systemDark)
    val colors = if (resolvedCustomPalette != null) {
        baseColors.withResolvedCustomPalette(resolvedCustomPalette)
    } else {
        baseColors
    }
    val scheme = remember(colors) { shufangMochiColorScheme(colors) }
    val pureBlackDark = colors.mode == ShufangThemeMode.OLED_BLACK

    // 宿主（EBookReaderTheme）负责系统栏与 Material 主题；这里只提供 Shufang / Mochi 令牌，
    // 避免 MochiTheme 改动系统栏样式。M2 起把 LocalIndication 换成无涟漪实现，
    // 不再透传宿主 Material 的大圆 Ripple。
    val outerIndication = LocalIndication.current
    val iosIndication = outerIndication.takeIf { LocalEInkMode.current } ?: ShufangPressIndication
    // Modified by 随身书房 (2026-12-20): 原生页面恢复真通透 Liquid Glass 材质（MochiTabBar 官方玻璃管线）。
    // adaptive = false 让标签栏严格采用随身书房配色里的选中高亮胶囊与深色图标/文字，
    // 不再被自适应灰阶压到看不见；阅读器 WebView 浮层继续使用防透字磨砂实底。
    val glassMaterials = remember {
        mochiGlassMaterials(glass = MochiGlass(style = MochiGlassStyle.Regular, adaptive = false))
    }
    MochiTheme(
        colors = scheme,
        textStyles = ShufangTypography,
        pureBlackDark = pureBlackDark,
        systemBarAppearance = false,
        materials = glassMaterials
    ) {
        CompositionLocalProvider(
            LocalShufangThemeColors provides colors,
            LocalIndication provides iosIndication,
            content = content
        )
    }
}
