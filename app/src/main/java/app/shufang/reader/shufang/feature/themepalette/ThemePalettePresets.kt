@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— 底纸与 Apple 经典预设色点。

import androidx.annotation.StringRes
import app.shufang.reader.R

/** 预设色点：色值 + 简体中文无障碍名称。 */
data class ThemePaletteColorPreset(
    @StringRes val labelRes: Int,
    val argb: Int
)

object ThemePalettePresets {
    val PureWhite: Int = 0xFFFFFFFF.toInt()
    val CoolGray: Int = 0xFFF2F2F7.toInt()
    val OledBlack: Int = 0xFF000000.toInt()
    val InkText: Int = 0xFF111113.toInt()
    val SystemBlue: Int = 0xFF007AFF.toInt()

    /** 书页底纸：纯白 / 冷灰白 / OLED 纯黑 / 深灰。 */
    val paperPresets: List<ThemePaletteColorPreset> = listOf(
        ThemePaletteColorPreset(R.string.theme_palette_preset_white, PureWhite),
        ThemePaletteColorPreset(R.string.theme_palette_preset_cool_gray, CoolGray),
        ThemePaletteColorPreset(R.string.theme_palette_preset_oled_black, OledBlack),
        ThemePaletteColorPreset(R.string.theme_palette_preset_dark_gray, 0xFF1C1C1E.toInt())
    )

    /** Apple HIG 经典系统色（浅色外观取值），用于快速给任一颜色通道取色。 */
    val appleSystemPresets: List<ThemePaletteColorPreset> = listOf(
        ThemePaletteColorPreset(R.string.theme_palette_preset_red, 0xFFFF3B30.toInt()),
        ThemePaletteColorPreset(R.string.theme_palette_preset_orange, 0xFFFF9500.toInt()),
        ThemePaletteColorPreset(R.string.theme_palette_preset_yellow, 0xFFFFCC00.toInt()),
        ThemePaletteColorPreset(R.string.theme_palette_preset_green, 0xFF34C759.toInt()),
        ThemePaletteColorPreset(R.string.theme_palette_preset_mint, 0xFF00C7BE.toInt()),
        ThemePaletteColorPreset(R.string.theme_palette_preset_teal, 0xFF30B0C7.toInt()),
        ThemePaletteColorPreset(R.string.theme_palette_preset_cyan, 0xFF32ADE6.toInt()),
        ThemePaletteColorPreset(R.string.theme_palette_preset_blue, SystemBlue),
        ThemePaletteColorPreset(R.string.theme_palette_preset_indigo, 0xFF5856D6.toInt()),
        ThemePaletteColorPreset(R.string.theme_palette_preset_purple, 0xFFAF52DE.toInt()),
        ThemePaletteColorPreset(R.string.theme_palette_preset_pink, 0xFFFF2D55.toInt()),
        ThemePaletteColorPreset(R.string.theme_palette_preset_brown, 0xFFA2845E.toInt()),
        ThemePaletteColorPreset(R.string.theme_palette_preset_gray, 0xFF8E8E93.toInt())
    )

    /** Apple 经典色点按 5 + 4 + 4 三行排布：360dp 窄屏也不挤，视觉居中。 */
    fun applePresetRows(): List<List<ThemePaletteColorPreset>> = listOf(
        appleSystemPresets.take(5),
        appleSystemPresets.drop(5).take(4),
        appleSystemPresets.drop(9)
    )

    /** 默认空白草稿：纯白纸面 + 墨色正文 + Apple 蓝强调。 */
    fun defaultDraft(name: String): CustomThemePalette = CustomThemePalette(
        id = "",
        name = CustomThemePalette.normalizeName(name),
        backgroundArgb = PureWhite,
        textArgb = InkText,
        accentArgb = SystemBlue,
        isDark = PaletteColorMath.isDarkBackground(PureWhite)
    )
}
