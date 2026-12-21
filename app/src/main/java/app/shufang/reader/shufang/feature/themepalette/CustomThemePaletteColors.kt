@file:Suppress("MagicNumber", "MatchingDeclarationName")

package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— 主题层颜色推导。
// 把用户选的三枚颜色（纸面 / 正文 / 强调）展开成全 App 外壳与 MIUI X 兜底层的语义色。

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** 一条已应用自定义色板推导出的完整语义色（不含任何具体页面状态）。 */
@Immutable
data class ResolvedCustomPaletteColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val subtleFill: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val separator: Color,
    val outline: Color,
    val accent: Color,
    val onAccent: Color
)

/**
 * 由背景 / 正文 / 强调三色推导卡片、次级文字、分隔线与强调前景：
 * - 浅色：卡片朝纯白提亮，深色：卡片朝纯白轻抬 8% 制造层级；
 * - 次级文字与细线全部由正文色向背景色回混，保证同一色板下仍有一致的层次与对比度。
 */
fun CustomThemePalette.resolveThemeColors(): ResolvedCustomPaletteColors {
    val normalized = normalized()
    val background = Color(normalized.backgroundArgb)
    val text = Color(normalized.textArgb)
    val accent = Color(normalized.accentArgb)
    val dark = normalized.isDark
    val card = lerp(background, Color.White, if (dark) 0.08f else 0.62f)
    val subtleFill = lerp(background, text, if (dark) 0.10f else 0.06f)
    val textSecondary = lerp(text, background, 0.34f)
    val separator = lerp(background, text, if (dark) 0.16f else 0.12f)
    val outline = lerp(background, text, 0.28f)
    val onAccent = if (PaletteColorMath.relativeLuminance(normalized.accentArgb) > 0.5) {
        Color(0xFF111113)
    } else {
        Color.White
    }
    return ResolvedCustomPaletteColors(
        isDark = dark,
        background = background,
        card = card,
        subtleFill = subtleFill,
        textPrimary = text,
        textSecondary = textSecondary,
        separator = separator,
        outline = outline,
        accent = accent,
        onAccent = onAccent
    )
}
