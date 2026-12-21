@file:Suppress("MagicNumber", "ReturnCount", "TooManyFunctions")

package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— 纯 Kotlin 色彩与 WCAG 对比度。
// 不依赖 Android framework，可在纯 JVM 单测直接验证亮度、对比度、HSV 与十六进制换算。

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** WCAG 2.1 对比度等级（正文按 AA 4.5:1 作为温和提示线）。 */
enum class PaletteContrastLevel(val minRatio: Double) {
    /** 增强级：正文与背景对比度 ≥ 7:1。 */
    AAA(7.0),

    /** 标准级：≥ 4.5:1。 */
    AA(4.5),

    /** 仅大号文字可用：≥ 3:1。 */
    AA_LARGE(3.0),

    /** 不足 3:1，正文可读性存在风险。 */
    INSUFFICIENT(0.0);

    companion object {
        fun fromRatio(ratio: Double): PaletteContrastLevel {
            if (!ratio.isFinite()) return INSUFFICIENT
            return entries.firstOrNull { ratio >= it.minRatio } ?: INSUFFICIENT
        }
    }
}

/** HSV（色相 0..360，饱和度 0..1，明度 0..1），与滑块控件一一对应。 */
data class PaletteHsv(
    val hue: Float,
    val saturation: Float,
    val brightness: Float
)

/** 纯函数色彩工具：WCAG 相对亮度 / 对比度、ARGB↔HSV、Hex 解析。 */
object PaletteColorMath {
    private val FULL_ALPHA = 0xFF000000.toInt()
    private const val RGB_MASK = 0xFFFFFF
    private const val DARK_BACKGROUND_LUMINANCE = 0.42
    private const val SRGB_GAMMA_OFFSET = 0.055
    private const val SRGB_GAMMA_SCALE = 1.055
    private const val SRGB_GAMMA_EXPONENT = 2.4
    private const val SRGB_LINEAR_THRESHOLD = 0.04045
    private const val SRGB_LINEAR_DIVISOR = 12.92
    private const val RED_LUMINANCE_WEIGHT = 0.2126
    private const val GREEN_LUMINANCE_WEIGHT = 0.7152
    private const val BLUE_LUMINANCE_WEIGHT = 0.0722
    private const val WCAG_OFFSET = 0.05
    private const val MAX_CHANNEL_F = 255f
    private const val HUE_SECTOR_DEGREES = 60f
    private const val HEX_RADIX = 16
    private const val HEX_SHORT_LENGTH = 3
    private const val HEX_FULL_LENGTH = 6

    private val READABLE_TEXT_ON_LIGHT = 0xFF111113.toInt()
    private val READABLE_TEXT_ON_DARK = 0xFFF5F5F7.toInt()

    fun opaque(color: Int): Int = color or FULL_ALPHA

    fun red(color: Int): Int = (color ushr 16) and 0xFF

    fun green(color: Int): Int = (color ushr 8) and 0xFF

    fun blue(color: Int): Int = color and 0xFF

    /** sRGB 单通道线性化（WCAG 2.1 定义）。 */
    fun linearChannel(channel: Int): Double {
        val normalized = channel.coerceIn(0, 255) / MAX_CHANNEL_F.toDouble()
        return if (normalized <= SRGB_LINEAR_THRESHOLD) {
            normalized / SRGB_LINEAR_DIVISOR
        } else {
            ((normalized + SRGB_GAMMA_OFFSET) / SRGB_GAMMA_SCALE).pow(SRGB_GAMMA_EXPONENT)
        }
    }

    /** WCAG 2.1 相对亮度，范围 0..1。 */
    fun relativeLuminance(color: Int): Double {
        val r = linearChannel(red(color))
        val g = linearChannel(green(color))
        val b = linearChannel(blue(color))
        return RED_LUMINANCE_WEIGHT * r + GREEN_LUMINANCE_WEIGHT * g + BLUE_LUMINANCE_WEIGHT * b
    }

    /** 前景 / 背景对比度，范围 1..21，与参数顺序无关。 */
    fun contrastRatio(foreground: Int, background: Int): Double {
        val first = relativeLuminance(foreground)
        val second = relativeLuminance(background)
        val lighter = max(first, second)
        val darker = min(first, second)
        return (lighter + WCAG_OFFSET) / (darker + WCAG_OFFSET)
    }

    /** 与既有阅读主题判定保持一致的深色底阈值（相对亮度 < 0.42）。 */
    fun isDarkBackground(color: Int): Boolean = relativeLuminance(color) < DARK_BACKGROUND_LUMINANCE

    /** 给定底色时对比度更高的正文色（近黑 / 近白）。 */
    fun suggestedTextColor(background: Int): Int {
        val darkContrast = contrastRatio(READABLE_TEXT_ON_LIGHT, background)
        val lightContrast = contrastRatio(READABLE_TEXT_ON_DARK, background)
        return if (darkContrast >= lightContrast) READABLE_TEXT_ON_LIGHT else READABLE_TEXT_ON_DARK
    }

    /** 格式化为 CSS 风格大写 Hex：`#RRGGBB`。 */
    fun hex(color: Int): String = String.format(Locale.US, "#%06X", opaque(color) and RGB_MASK)

    /** 解析 `#RGB`、`#RRGGBB`（`#` 可省略），非法输入返回 null。 */
    fun parseHex(raw: String): Int? {
        val trimmed = raw.trim().removePrefix("#")
        val expanded = when (trimmed.length) {
            HEX_SHORT_LENGTH -> trimmed.map { "$it$it" }.joinToString(separator = "")
            HEX_FULL_LENGTH -> trimmed
            else -> return null
        }
        if (!expanded.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return opaque(expanded.toLong(HEX_RADIX).toInt())
    }

    fun normalizeHue(hue: Float): Float {
        if (!hue.isFinite()) return 0f
        val wrapped = ((hue % 360f) + 360f) % 360f
        return wrapped
    }

    fun hsvToArgb(hsv: PaletteHsv): Int = hsvToArgb(hsv.hue, hsv.saturation, hsv.brightness)

    fun hsvToArgb(hue: Float, saturation: Float, brightness: Float): Int {
        val normalizedHue = normalizeHue(hue)
        val s = if (saturation.isFinite()) saturation.coerceIn(0f, 1f) else 0f
        val v = if (brightness.isFinite()) brightness.coerceIn(0f, 1f) else 0f
        val chroma = v * s
        val sector = normalizedHue / HUE_SECTOR_DEGREES
        val secondary = chroma * (1f - abs(sector % 2f - 1f))
        val (r1, g1, b1) = when (sector.toInt().coerceIn(0, 5)) {
            0 -> Triple(chroma, secondary, 0f)
            1 -> Triple(secondary, chroma, 0f)
            2 -> Triple(0f, chroma, secondary)
            3 -> Triple(0f, secondary, chroma)
            4 -> Triple(secondary, 0f, chroma)
            else -> Triple(chroma, 0f, secondary)
        }
        val match = v - chroma
        val r = ((r1 + match) * MAX_CHANNEL_F).roundToInt().coerceIn(0, 255)
        val g = ((g1 + match) * MAX_CHANNEL_F).roundToInt().coerceIn(0, 255)
        val b = ((b1 + match) * MAX_CHANNEL_F).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun argbToHsv(color: Int): PaletteHsv {
        val r = red(color) / MAX_CHANNEL_F
        val g = green(color) / MAX_CHANNEL_F
        val b = blue(color) / MAX_CHANNEL_F
        val maxChannel = max(r, max(g, b))
        val minChannel = min(r, min(g, b))
        val delta = maxChannel - minChannel
        val hue = when {
            delta == 0f -> 0f
            maxChannel == r -> HUE_SECTOR_DEGREES * (((g - b) / delta) % 6f)
            maxChannel == g -> HUE_SECTOR_DEGREES * (((b - r) / delta) + 2f)
            else -> HUE_SECTOR_DEGREES * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        val saturation = if (maxChannel == 0f) 0f else delta / maxChannel
        return PaletteHsv(hue = normalizeHue(hue), saturation = saturation, brightness = maxChannel)
    }
}
