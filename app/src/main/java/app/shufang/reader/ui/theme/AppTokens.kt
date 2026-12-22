package app.shufang.reader.ui.theme

import android.annotation.SuppressLint
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.domain.model.DEFAULT_APP_ACCENT_HEX
import app.shufang.reader.domain.model.parseAppAccentArgb
import app.shufang.reader.domain.model.LiquidGlassStyle
import app.shufang.reader.shufang.feature.themepalette.ResolvedCustomPaletteColors
import app.shufang.reader.util.DownloadedFonts

/** 全局深色模式状态，由 MainActivity 根据 DataStore 设置注入 */
val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalUseMaterial3Theme = staticCompositionLocalOf { false }
val LocalAppTheme = staticCompositionLocalOf { "lumi" }
/** Raw persisted theme id, retained when a theme resolves to liquid glass. */
val LocalAppThemeVariant = staticCompositionLocalOf { "lumi" }

@Composable
internal fun usesFlatLumiChrome(): Boolean = LocalAppThemeVariant.current == "lumi" && !LocalEInkMode.current
val LocalAppAccentHex = staticCompositionLocalOf { DEFAULT_APP_ACCENT_HEX }
val LocalAppAccentColor = staticCompositionLocalOf { Color(parseAppAccentArgb(DEFAULT_APP_ACCENT_HEX)) }
val LocalOnAppAccentColor = staticCompositionLocalOf { Color.White }
/** Disables decorative blur and optical distortion while preserving glass frosting. */
val LocalReduceTransparency = staticCompositionLocalOf { false }
val LocalLiquidGlassStyle = staticCompositionLocalOf { LiquidGlassStyle.DEFAULT }
val LocalLiquidGlassTransparency = staticCompositionLocalOf { 0.55f }
val LocalLiquidGlassHdrHighlightEnabled = staticCompositionLocalOf { false }
val LocalLiquidGlassCapability = staticCompositionLocalOf {
    LiquidGlassCapability(supported = false, hdrSupported = false)
}
val LocalEInkMode = staticCompositionLocalOf { false }
val LocalMotionEnabled = staticCompositionLocalOf { true }
val LocalCardOutlinesEnabled = staticCompositionLocalOf { false }
val LocalCoverReadingProgressEnabled = staticCompositionLocalOf { false }

/** 已应用的自定义主题色板（Issue #45）推导色；为 null 时全 App 走默认三态 Token。 */
@SuppressLint("ComposeCompositionLocalUsage")
val LocalResolvedCustomPalette = staticCompositionLocalOf<ResolvedCustomPaletteColors?> { null }

/** Adds the optional high-contrast edge. */
@Composable
@Suppress("UnusedParameter")
fun Modifier.cardOutline(
    shape: Shape,
    includeLiquidGlass: Boolean = false,
    fallback: Color = Color.Unspecified
): Modifier {
    val enabled = LocalCardOutlinesEnabled.current
    val color = if (enabled) {
        if (LocalIsDarkTheme.current) Color.White else Color.Black
    } else fallback
    return if (color == Color.Unspecified) this else border(width = 0.5.dp, color = color, shape = shape)
}

enum class MotionPreference {
    STANDARD,
    FAST,
    REDUCED;

    companion object {
        fun fromStoredValue(value: String?): MotionPreference =
            when (value) {
                "fast" -> FAST
                "reduced" -> REDUCED
                else -> STANDARD
            }
    }

    val visualDurationScale: Float
        get() = if (this == FAST) 2f / 3f else 1f

    val motionEnabled: Boolean
        get() = this != REDUCED
}

val LocalMotionPreference = staticCompositionLocalOf { MotionPreference.STANDARD }
val LocalMenuAnimationStyle = staticCompositionLocalOf {
    app.shufang.reader.domain.model.MenuAnimationStyle.LIQUID
}

object GlobalFontMode {
    const val DEFAULT = "default"
    const val SYSTEM = "system"
    const val CUSTOM_PREFIX = "custom:"

    fun normalize(value: String): String = when {
        value == SYSTEM -> SYSTEM
        value.startsWith(CUSTOM_PREFIX) && value.removePrefix(CUSTOM_PREFIX).isNotBlank() -> value
        else -> DEFAULT
    }
}

private const val GLOBAL_CUSTOM_FONT_WEIGHT = 400f

val LocalGlobalFontMode = staticCompositionLocalOf { GlobalFontMode.DEFAULT }

// ─── 字体 ───
// 仿宋为按需下载字体（远程配置驱动，见 FontDownloadManager）；未下载时回退系统字体
@Composable
fun fangSongFamily(): FontFamily = DownloadedFonts.familyOrDefault("fangsong")

val KaiTi = FontFamily(Font(R.font.lxgw_wenkai, FontWeight.Normal))
val SansSerif = FontFamily.Default

/**
 * Resolves app typography without affecting the reader's own font setting.
 * The default mode preserves the bundled font; system mode uses the platform font;
 * `custom:<id>` uses the user-imported local font when its file is available.
 */
@Composable
fun resolveAppFontFamily(defaultFontFamily: FontFamily): FontFamily {
    val mode = LocalGlobalFontMode.current
    return when {
        mode == GlobalFontMode.SYSTEM -> FontFamily.Default
        mode.startsWith(GlobalFontMode.CUSTOM_PREFIX) -> rememberGlobalCustomFontFamily(mode) ?: defaultFontFamily
        else -> defaultFontFamily
    }
}

/**
 * Loads the selected global custom font file (`.ttf` / `.otf`) once per selection for the theme tree.
 * Reuses the reader's cached file-font resolver so variable fonts and weights behave the same way.
 */
@Composable
fun rememberGlobalCustomFontFamily(mode: String): FontFamily? {
    val context = LocalContext.current.applicationContext
    val path = remember(mode, context) {
        if (mode.startsWith(GlobalFontMode.CUSTOM_PREFIX)) {
            app.shufang.reader.util.GlobalFontMarker.pathFor(context, mode)
        } else null
    }
    val family by androidx.compose.runtime.produceState<FontFamily?>(null, context, path) {
        value = if (path == null) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                app.shufang.reader.ui.reader.engine.readerFileFont(java.io.File(path))
                    .resolve(GLOBAL_CUSTOM_FONT_WEIGHT)?.typeface?.let { typeface -> FontFamily(typeface) }
            }.getOrNull()
        }
    }
    return family
}

// ─── 颜色（自动适配深色模式）───
internal val ShufangLightWindowBackground = Color(0xFFF2F2F7)

object AppColors {
    // 浅色
    private val LightWindowBg = Color(0xFFF2F2F7)
    private val LightCardBg = Color.White
    private val LightTextPrimary = Color(0xFF000000)
    private val LightTextSecondary = Color(0xFF6E6E73)
    private val LightBgGray = Color(0xFFF2F2F7)
    private val LightDivider = Color(0xFFE5E5EA)

    // 深色
    private val DarkWindowBg = Color(0xFF000000)
    private val DarkCardBg = Color(0xFF1C1C1E)
    private val DarkTextPrimary = Color(0xFFFFFFFF)
    private val DarkTextSecondary = Color(0xFF98989D)
    private val DarkBgGray = Color(0xFF2C2C2E)
    private val DarkDivider = Color(0xFF38383A)

    val Accent: Color @Composable get() = LocalAppAccentColor.current
    val Destructive: Color @Composable get() = if (LocalEInkMode.current) Color.Black
        else if (LocalUseMaterial3Theme.current) MaterialTheme.colorScheme.error
        else if (LocalIsDarkTheme.current) Color(0xFFFF453A) else Color(0xFFFF3B30)
    @Suppress("MagicNumber")
    val Warning: Color @Composable get() = when {
        LocalEInkMode.current -> Color(0xFF444444)
        LocalIsDarkTheme.current -> Color(0xFFFF9F0A)
        else -> Color(0xFFFF9500)
    }
    val OnAccent: Color @Composable get() = LocalOnAppAccentColor.current
    val ControlActive: Color @Composable get() = if (LocalEInkMode.current) {
        Color.Black
    } else if (LocalUseMaterial3Theme.current) {
        MaterialTheme.colorScheme.primary
    } else if (LocalIsDarkTheme.current) DarkTextPrimary else LightTextPrimary
    val Scrim: Color @Composable get() = if (LocalUseMaterial3Theme.current) {
        MaterialTheme.colorScheme.scrim
    } else Color.Black
    val Shadow = Color(0x08000000)
    val CardShadow: Color @Composable get() = if (LocalEInkMode.current) {
        Color.Transparent
    } else if (LocalUseMaterial3Theme.current) {
        Color.Black.copy(alpha = 0.18f)
    } else Color(0x06000000)

    // Material 3 uses the system palette; Default and Liquid Glass use the configured accent.
    val WindowBg: Color @Composable get() = windowBackground(LocalIsDarkTheme.current)
    internal @Composable fun windowBackground(
        dark: Boolean,
        scheme: ColorScheme = MaterialTheme.colorScheme
    ): Color = LocalResolvedCustomPalette.current.let { custom ->
        when {
            LocalEInkMode.current -> Color.White
            custom != null -> custom.background
            LocalUseMaterial3Theme.current -> scheme.background
            dark -> DarkWindowBg
            LocalAppThemeVariant.current == "lumi" -> ShufangLightWindowBackground
            else -> LightWindowBg
        }
    }
    /**
     * Colour for fades, scrims and reduced-transparency bands over the page. Follows a
     * customized background (its visible colour) and otherwise equals [WindowBg].
     */
    val ChromeTint: Color @Composable get() = LocalAppSurfaceBackground.current?.chromeTint?.takeUnless { LocalEInkMode.current } ?: WindowBg
    val PageBg: Color @Composable get() = if (LocalShufangBackgroundPresent.current) Color.Transparent else WindowBg
    val CardBg: Color @Composable get() = cardBackground(LocalIsDarkTheme.current)
    internal @Composable fun cardBackground(
        dark: Boolean,
        scheme: ColorScheme = MaterialTheme.colorScheme
    ): Color = LocalResolvedCustomPalette.current.let { custom ->
        when {
            LocalEInkMode.current -> Color.White
            custom != null -> custom.card
            LocalUseMaterial3Theme.current -> scheme.surfaceContainerLow
            dark -> DarkCardBg
            else -> LightCardBg
        }
    }
    val TextPrimary: Color @Composable get() = LocalResolvedCustomPalette.current.let { custom ->
        when {
            LocalEInkMode.current -> Color.Black
            custom != null -> custom.textPrimary
            LocalUseMaterial3Theme.current -> MaterialTheme.colorScheme.onBackground
            LocalIsDarkTheme.current -> DarkTextPrimary
            else -> LightTextPrimary
        }
    }
    val TextSecondary: Color @Composable get() = LocalResolvedCustomPalette.current.let { custom ->
        when {
            LocalEInkMode.current -> Color(0xFF444444)
            custom != null -> custom.textSecondary
            LocalUseMaterial3Theme.current -> MaterialTheme.colorScheme.onSurfaceVariant
            LocalIsDarkTheme.current -> DarkTextSecondary
            else -> LightTextSecondary
        }
    }
    val BgGray: Color @Composable get() = LocalResolvedCustomPalette.current.let { custom ->
        when {
            LocalEInkMode.current -> Color(0xFFF4F4F4)
            custom != null -> custom.subtleFill
            LocalUseMaterial3Theme.current -> MaterialTheme.colorScheme.surfaceVariant
            LocalIsDarkTheme.current -> DarkBgGray
            else -> LightBgGray
        }
    }
    val Divider: Color @Composable get() = LocalResolvedCustomPalette.current.let { custom ->
        when {
            LocalEInkMode.current -> Color(0xFFBDBDBD)
            custom != null -> custom.separator
            LocalUseMaterial3Theme.current -> MaterialTheme.colorScheme.outlineVariant
            LocalIsDarkTheme.current -> DarkDivider
            else -> LightDivider
        }
    }
}

// ─── 字阶 ───
object AppType {
    val Display = 32.sp
    val Title = 28.sp
    val Section = 20.sp
    // iOS-style intermediate steps; use these instead of literal sizes.
    val Headline = 17.sp
    val Body = 16.sp
    val Subhead = 15.sp
    val BodySmall = 14.sp
    val Footnote = 13.sp
    val Caption = 12.sp
    val Caption2 = 11.sp
    val Huge = 36.sp
}

// ─── 间距 ───
object AppSpace {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    // Horizontal page margin shared by large titles, cards and grouped lists.
    val page = 24.dp
}

// ─── 圆角 ───
object AppRadius {
    val sm = 8.dp
    // Softer card corners without turning compact controls into pills.
    val md = 14.dp
    val lg = 18.dp
    val xl = 22.dp
    val full = 999.dp
    val capsule = 28.dp
}
