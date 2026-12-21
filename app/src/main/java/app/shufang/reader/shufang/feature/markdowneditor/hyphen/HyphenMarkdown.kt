@file:Suppress("MagicNumber", "ReturnCount", "CyclomaticComplexMethod", "NestedBlockDepth")

package app.shufang.reader.shufang.feature.markdowneditor.hyphen

// Adapted from DenserMeerkat/hyphen v0.7.1-alpha03 (Apache-2.0):
// https://github.com/DenserMeerkat/hyphen — markdown/MarkdownConstants.kt and the span rules in
// markdown/MarkdownProcessor.kt. 随身书房 keeps only the pure syntax logic (no Compose UI, no
// WYSIWYG state machine) so the outer shell can stay 100 % mochi-compose. See ATTRIBUTION.md.

/** 语法高亮 Token 类型（对标 Hyphen 的 MarkupStyle 子集，纯数据）。 */
enum class HyphenTokenKind {
    HEADING_1,
    HEADING_2,
    HEADING_3,
    HEADING_4,
    HEADING_5,
    HEADING_6,
    BOLD,
    ITALIC,
    STRIKETHROUGH,
    INLINE_CODE,
    LINK,
    IMAGE,
    BLOCKQUOTE,
    BULLET_LIST,
    ORDERED_LIST,
    CHECKBOX_UNCHECKED,
    CHECKBOX_CHECKED,
    FENCED_CODE,
    TABLE,
    HORIZONTAL_RULE
}

/** 半开区间 `[start, end)` 的语法 Token。 */
data class HyphenToken(
    val kind: HyphenTokenKind,
    val start: Int,
    val end: Int
)

/**
 * 纯 Kotlin 的原始 Markdown 语法扫描器。
 *
 * 与 Hyphen 的 WYSIWYG Processor 不同：**不改写原文**，只返回原文中的 Token 区间，
 * 供编辑态做语法着色；原文即唯一事实源，保存/序列化天然无损。
 */
object HyphenSyntaxParser {

    private const val FENCE_CHAR_NONE = '\u0000'

    private val FENCE_OPEN = Regex("^[ \\t]*(`{3,}|~{3,})")
    private val HEADING = Regex("^(#{1,6})[ \\t]+")
    private val TASK = Regex("^[ \\t]*[-*+][ \\u00A0]\\[([ xX])\\][ \\u00A0]")
    private val BULLET = Regex("^[ \\t]*[-*+][ \\u00A0]")
    private val ORDERED = Regex("^[ \\t]*\\d+\\.[ \\u00A0]")
    private val QUOTE = Regex("^[ \\t]{0,3}>")
    private val HORIZONTAL_RULE = Regex("^[ \\t]*([*\\-_][ \\t]*){3,}$")
    private val TABLE_ROW = Regex("^[ \\t]*\\|.*\\|[ \\t]*$")

    private class InlineRule(val regex: Regex, val kind: HyphenTokenKind, val priority: Int)

    private class InlineCandidate(
        val kind: HyphenTokenKind,
        val start: Int,
        val end: Int,
        val priority: Int
    )

    // 从 Hyphen MarkdownConstants 的 inline 正则改写为 per-line 扫描；priority 越小越先占位。
    private val INLINE_RULES = listOf(
        InlineRule(Regex("`([^`\\n]+)`"), HyphenTokenKind.INLINE_CODE, 0),
        InlineRule(Regex("!\\[[^\\]\\n]*\\]\\([^)\\n]*\\)"), HyphenTokenKind.IMAGE, 1),
        InlineRule(Regex("\\[[^\\]\\n]+\\]\\([^)\\n]*\\)"), HyphenTokenKind.LINK, 2),
        InlineRule(Regex("\\*\\*(.+?)\\*\\*"), HyphenTokenKind.BOLD, 3),
        InlineRule(Regex("~~(.+?)~~"), HyphenTokenKind.STRIKETHROUGH, 3),
        InlineRule(Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)"), HyphenTokenKind.ITALIC, 4),
        InlineRule(Regex("(?<![\\w_])_(?!_)(.+?)(?<!_)_(?![\\w_])"), HyphenTokenKind.ITALIC, 4)
    )

    fun parse(source: String): List<HyphenToken> {
        if (source.isEmpty()) return emptyList()
        val tokens = ArrayList<HyphenToken>()
        var fenceChar = FENCE_CHAR_NONE
        var fenceLength = 0
        var fenceStart = -1
        var cursor = 0
        while (cursor < source.length) {
            val lineEnd = source.indexOf('\n', cursor).let { if (it < 0) source.length else it }
            val line = source.substring(cursor, lineEnd)
            if (fenceLength > 0) {
                if (isFenceClose(line, fenceChar, fenceLength)) {
                    tokens.add(HyphenToken(HyphenTokenKind.FENCED_CODE, fenceStart, lineEnd))
                    fenceLength = 0
                    fenceStart = -1
                }
            } else {
                val open = FENCE_OPEN.find(line)
                if (open != null) {
                    val marker = open.groupValues.getOrNull(1).orEmpty()
                    fenceChar = marker.firstOrNull() ?: FENCE_CHAR_NONE
                    fenceLength = marker.length
                    fenceStart = cursor
                } else {
                    parseLine(line, cursor, tokens)
                }
            }
            if (lineEnd >= source.length) break
            cursor = lineEnd + 1
        }
        if (fenceLength > 0 && fenceStart >= 0) {
            tokens.add(HyphenToken(HyphenTokenKind.FENCED_CODE, fenceStart, source.length))
        }
        return tokens.sortedWith(compareBy({ it.start }, { it.end }))
    }

    private fun isFenceClose(line: String, fenceChar: Char, fenceLength: Int): Boolean {
        val trimmed = line.trim()
        if (trimmed.length < fenceLength) return false
        var count = 0
        while (count < trimmed.length && trimmed[count] == fenceChar) count++
        return count >= fenceLength && trimmed.substring(count).isBlank()
    }

    private fun parseLine(line: String, lineStart: Int, tokens: MutableList<HyphenToken>) {
        if (line.isEmpty()) return
        val lineEnd = lineStart + line.length
        if (HORIZONTAL_RULE.matches(line)) {
            tokens.add(HyphenToken(HyphenTokenKind.HORIZONTAL_RULE, lineStart, lineEnd))
            return
        }
        if (TABLE_ROW.matches(line)) {
            tokens.add(HyphenToken(HyphenTokenKind.TABLE, lineStart, lineEnd))
            return
        }
        val heading = HEADING.find(line)
        if (heading != null) {
            val level = heading.groupValues[1].length
            tokens.add(HyphenToken(headingKind(level), lineStart, lineEnd))
            parseInline(line, lineStart, tokens)
            return
        }
        val task = TASK.find(line)
        if (task != null) {
            val checked = task.groupValues[1].equals("x", ignoreCase = true)
            val kind = if (checked) HyphenTokenKind.CHECKBOX_CHECKED else HyphenTokenKind.CHECKBOX_UNCHECKED
            tokens.add(HyphenToken(kind, lineStart, lineEnd))
            parseInline(line, lineStart, tokens)
            return
        }
        when {
            BULLET.find(line) != null -> tokens.add(HyphenToken(HyphenTokenKind.BULLET_LIST, lineStart, lineEnd))
            ORDERED.find(line) != null -> tokens.add(HyphenToken(HyphenTokenKind.ORDERED_LIST, lineStart, lineEnd))
            QUOTE.find(line) != null -> tokens.add(HyphenToken(HyphenTokenKind.BLOCKQUOTE, lineStart, lineEnd))
        }
        parseInline(line, lineStart, tokens)
    }

    private fun headingKind(level: Int): HyphenTokenKind = when (level) {
        1 -> HyphenTokenKind.HEADING_1
        2 -> HyphenTokenKind.HEADING_2
        3 -> HyphenTokenKind.HEADING_3
        4 -> HyphenTokenKind.HEADING_4
        5 -> HyphenTokenKind.HEADING_5
        else -> HyphenTokenKind.HEADING_6
    }

    private fun parseInline(line: String, lineStart: Int, tokens: MutableList<HyphenToken>) {
        val candidates = ArrayList<InlineCandidate>()
        for (rule in INLINE_RULES) {
            for (match in rule.regex.findAll(line)) {
                if (match.range.isEmpty()) continue
                candidates.add(
                    InlineCandidate(
                        kind = rule.kind,
                        start = match.range.first,
                        end = match.range.last + 1,
                        priority = rule.priority
                    )
                )
            }
        }
        candidates.sortWith(compareBy<InlineCandidate>({ it.priority }, { it.start }, { -(it.end - it.start) }))
        val accepted = ArrayList<InlineCandidate>()
        candidates.forEach { candidate ->
            val overlaps = accepted.any { existing ->
                candidate.start < existing.end && existing.start < candidate.end
            }
            if (!overlaps) accepted.add(candidate)
        }
        accepted.sortedBy { it.start }.forEach { token ->
            tokens.add(HyphenToken(token.kind, lineStart + token.start, lineStart + token.end))
        }
    }
}
