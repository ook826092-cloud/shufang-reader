@file:Suppress("DEPRECATION", "MagicNumber")

package app.shufang.reader.shufang.feature.markdowneditor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenSyntaxParser
import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenToken
import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenTokenKind

/**
 * 编辑态实时语法高亮：使用 Hyphen 纯逻辑扫描器得到的 Token 区间给原文上色，
 * 文本与选区偏移 1:1 不变（[OffsetMapping.Identity]），不会干扰输入法与光标。
 */
internal class MarkdownHighlightTransformation(private val isDark: Boolean) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val source = text.text
        val tokens = HyphenSyntaxParser.parse(source)
        val highlighted = buildAnnotatedString {
            append(source)
            tokens.forEach { token ->
                val start = token.start.coerceIn(0, source.length)
                val end = token.end.coerceIn(start, source.length)
                if (start >= end) return@forEach
                val style = styleFor(token)
                if (style != null) addStyle(style, start, end)
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean =
        other is MarkdownHighlightTransformation && other.isDark == isDark

    override fun hashCode(): Int = isDark.hashCode()

    private fun styleFor(token: HyphenToken): SpanStyle? = when (token.kind) {
        HyphenTokenKind.HEADING_1 -> SpanStyle(color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        HyphenTokenKind.HEADING_2 -> SpanStyle(color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 19.sp)
        HyphenTokenKind.HEADING_3 -> SpanStyle(color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        HyphenTokenKind.HEADING_4,
        HyphenTokenKind.HEADING_5,
        HyphenTokenKind.HEADING_6 -> SpanStyle(color = textPrimary, fontWeight = FontWeight.SemiBold)
        HyphenTokenKind.BOLD -> SpanStyle(color = textPrimary, fontWeight = FontWeight.Bold)
        HyphenTokenKind.ITALIC -> SpanStyle(color = textPrimary, fontStyle = FontStyle.Italic)
        HyphenTokenKind.STRIKETHROUGH -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        HyphenTokenKind.INLINE_CODE -> SpanStyle(
            color = codeForeground,
            background = codeBackground,
            fontFamily = FontFamily.Monospace,
            fontSize = 15.sp
        )
        HyphenTokenKind.LINK,
        HyphenTokenKind.IMAGE -> SpanStyle(color = accent)
        HyphenTokenKind.BLOCKQUOTE -> SpanStyle(color = secondary)
        HyphenTokenKind.CHECKBOX_CHECKED -> SpanStyle(
            color = secondary,
            textDecoration = TextDecoration.LineThrough
        )
        HyphenTokenKind.FENCED_CODE -> SpanStyle(
            color = codeForeground,
            background = codeBackground,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp
        )
        HyphenTokenKind.TABLE -> SpanStyle(
            color = secondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp
        )
        HyphenTokenKind.HORIZONTAL_RULE -> SpanStyle(color = secondary)
        HyphenTokenKind.BULLET_LIST,
        HyphenTokenKind.ORDERED_LIST,
        HyphenTokenKind.CHECKBOX_UNCHECKED -> null
    }

    private val textPrimary: Color = if (isDark) Color(0xFFF5F5F7) else Color(0xFF111113)
    private val secondary: Color = if (isDark) Color(0xFF98989F) else Color(0xFF6E6E73)
    private val codeBackground: Color = if (isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
    private val codeForeground: Color = if (isDark) Color(0xFFF5F5F7) else Color(0xFF3A3A3C)
    private val accent: Color = if (isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
}
