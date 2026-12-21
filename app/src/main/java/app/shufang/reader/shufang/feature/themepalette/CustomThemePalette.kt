@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— 纯逻辑数据层。

/**
 * 一条用户自定义主题色板（Issue #45 极简版）。
 *
 * - 颜色统一为不透明 ARGB 整数；[isDark] 始终由背景色相对亮度推导。
 * - [id] 为空表示尚未保存的新草稿，保存时由仓库生成稳定 id。
 */
data class CustomThemePalette(
    val id: String,
    val name: String,
    val backgroundArgb: Int,
    val textArgb: Int,
    val accentArgb: Int,
    val isDark: Boolean
) {
    /** 正文与背景的 WCAG 对比度（1..21）。 */
    val contrastRatio: Double
        get() = PaletteColorMath.contrastRatio(textArgb, backgroundArgb)

    val contrastLevel: PaletteContrastLevel
        get() = PaletteContrastLevel.fromRatio(contrastRatio)

    /** 正文对比度不足 4.5:1 时需要温和提示用户。 */
    val hasLowContrast: Boolean
        get() = contrastRatio < PaletteContrastLevel.AA.minRatio

    fun normalized(): CustomThemePalette = copy(
        name = normalizeName(name),
        backgroundArgb = PaletteColorMath.opaque(backgroundArgb),
        textArgb = PaletteColorMath.opaque(textArgb),
        accentArgb = PaletteColorMath.opaque(accentArgb),
        isDark = PaletteColorMath.isDarkBackground(backgroundArgb)
    )

    fun withBackground(argb: Int): CustomThemePalette = copy(
        backgroundArgb = PaletteColorMath.opaque(argb),
        isDark = PaletteColorMath.isDarkBackground(argb)
    )

    fun withText(argb: Int): CustomThemePalette = copy(textArgb = PaletteColorMath.opaque(argb))

    fun withAccent(argb: Int): CustomThemePalette = copy(accentArgb = PaletteColorMath.opaque(argb))

    companion object {
        const val MAX_NAME_LENGTH: Int = 24

        fun normalizeName(raw: String): String = raw.trim().take(MAX_NAME_LENGTH)
    }
}

/** 调色器持久化快照：已保存色板列表 + 当前已应用色板 id。 */
data class ThemePaletteState(
    val palettes: List<CustomThemePalette> = emptyList(),
    val activeId: String? = null
) {
    val activePalette: CustomThemePalette?
        get() = activeId?.let { id -> palettes.firstOrNull { it.id == id } }

    fun find(id: String): CustomThemePalette? = palettes.firstOrNull { it.id == id }
}
