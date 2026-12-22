@file:Suppress(
    "MagicNumber",
    "ReturnCount",
    "CyclomaticComplexMethod",
    "LongMethod",
    "NestedBlockDepth",
    "TooManyFunctions",
    "ComplexCondition"
)

package app.shufang.reader.shufang.feature.markdowneditor

import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenEditSnapshot

/** 编辑态工具栏格式命令（撤销/重做由引擎单独处理）。 */
enum class MarkdownToolbarCommand {
    HEADING,
    BOLD,
    ITALIC,
    INLINE_CODE,
    QUOTE,
    BULLET_LIST,
    TASK_LIST,
    LINK
}

/**
 * 纯 Kotlin 的 Markdown 快捷插入 / 包裹 / 行前缀切换。
 * 所有命令返回新的原文与选区；不触碰 Android 与 Compose，可完整单测。
 */
internal object MarkdownEditCommands {

    private const val LINK_PLACEHOLDER = "url"

    private val HEADING_PREFIX = Regex("^#{1,6}[ \\t]+")
    private val QUOTE_PREFIX = Regex("^>[ \\u00A0]?")
    private val TASK_PREFIX = Regex("^[-*+][ \\u00A0]\\[[ xX]\\][ \\u00A0]?")
    private val BULLET_PREFIX = Regex("^[-*+][ \\u00A0]")
    private val ORDERED_PREFIX = Regex("^\\d+\\.[ \\u00A0]")

    private enum class LinePrefixKind { QUOTE, BULLET, TASK }

    private data class LineSpan(val start: Int, val end: Int)

    fun apply(snapshot: HyphenEditSnapshot, command: MarkdownToolbarCommand): HyphenEditSnapshot {
        val normalized = snapshot.normalized()
        val result = when (command) {
            MarkdownToolbarCommand.HEADING -> toggleHeading(normalized)
            MarkdownToolbarCommand.BOLD -> wrap(normalized, "**")
            MarkdownToolbarCommand.ITALIC -> wrap(normalized, "*")
            MarkdownToolbarCommand.INLINE_CODE -> wrap(normalized, "`")
            MarkdownToolbarCommand.LINK -> insertLink(normalized)
            MarkdownToolbarCommand.QUOTE -> toggleLinePrefix(normalized, LinePrefixKind.QUOTE)
            MarkdownToolbarCommand.BULLET_LIST -> toggleLinePrefix(normalized, LinePrefixKind.BULLET)
            MarkdownToolbarCommand.TASK_LIST -> toggleLinePrefix(normalized, LinePrefixKind.TASK)
        }
        return result.normalized()
    }

    /** 当前光标所在行（去掉缩进后）的标题级别 0–6；没有标题前缀时为 0。 */
    fun currentHeadingLevel(text: String, offset: Int): Int {
        if (text.isEmpty()) return 0
        val clamped = offset.coerceIn(0, text.length)
        val lineStart = findLineStart(text, clamped)
        val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        val body = stripIndent(text.substring(lineStart, lineEnd)).second
        return headingLevelOf(body)
    }

    /** 在光标 / 选区处原样插入一段 Markdown（附件链接等），插入后光标落在新文本末尾。 */
    fun insertAtSelection(snapshot: HyphenEditSnapshot, snippet: String): HyphenEditSnapshot {
        val normalized = snapshot.normalized()
        val text = normalized.text
        val start = normalized.selectionStart.coerceIn(0, text.length)
        val end = normalized.selectionEnd.coerceIn(start, text.length)
        val inserted = text.substring(0, start) + snippet + text.substring(end)
        val cursor = (start + snippet.length).coerceIn(0, inserted.length)
        return HyphenEditSnapshot(inserted, cursor, cursor)
    }

    /** 生成 `![图片](相对路径)`：alt 与路径都做安全转义。 */
    fun imageMarkdown(alt: String, relativePath: String): String =
        "![${MarkdownAssetNames.escapeLinkLabel(alt)}](${formatDestination(relativePath)})"

    /** 生成 `[原文件名](相对路径)`。 */
    fun linkMarkdown(label: String, relativePath: String): String =
        "[${MarkdownAssetNames.escapeLinkLabel(label)}](${formatDestination(relativePath)})"

    private fun formatDestination(path: String): String {
        val needsBrackets = path.any { it.isWhitespace() || it == '(' || it == ')' || it == '<' || it == '>' }
        if (!needsBrackets) return path
        return "<" + path.replace("<", "%3C").replace(">", "%3E") + ">"
    }

    /** 按字符统计（不计空白），供底部统计栏使用。 */
    fun countCharacters(text: String): Int = text.count { !it.isWhitespace() }

    /** 行数：空文档算 1 行。 */
    fun countLines(text: String): Int = if (text.isEmpty()) 1 else text.count { it == '\n' } + 1

    private fun headingLevelOf(body: String): Int {
        val match = HEADING_PREFIX.find(body) ?: return 0
        val hashes = match.value.takeWhile { it == '#' }.length
        return hashes.coerceIn(0, 6)
    }

    private fun wrap(snapshot: HyphenEditSnapshot, marker: String): HyphenEditSnapshot {
        val text = snapshot.text
        val start = snapshot.selectionStart
        val end = snapshot.selectionEnd
        val length = marker.length
        if (start == end) {
            val inserted = text.substring(0, start) + marker + marker + text.substring(start)
            val cursor = start + length
            return HyphenEditSnapshot(inserted, cursor, cursor)
        }
        val selectionIncludesMarkers = end - start >= length * 2 &&
            text.startsWith(marker, start) &&
            text.regionMatches(end - length, marker, 0, length)
        if (selectionIncludesMarkers) {
            val without = text.removeRange(end - length, end).removeRange(start, start + length)
            return HyphenEditSnapshot(without, start, end - length * 2)
        }
        val markersSurroundSelection = start >= length && end + length <= text.length &&
            text.regionMatches(start - length, marker, 0, length) &&
            text.regionMatches(end, marker, 0, length)
        if (markersSurroundSelection) {
            val without = text.removeRange(end, end + length).removeRange(start - length, start)
            return HyphenEditSnapshot(without, start - length, end - length)
        }
        val wrapped = text.substring(0, start) + marker + text.substring(start, end) + marker + text.substring(end)
        return HyphenEditSnapshot(wrapped, start + length, end + length)
    }

    private fun insertLink(snapshot: HyphenEditSnapshot): HyphenEditSnapshot {
        val text = snapshot.text
        val start = snapshot.selectionStart
        val end = snapshot.selectionEnd
        val label = if (end > start) text.substring(start, end) else ""
        val inserted = "[$label]($LINK_PLACEHOLDER)"
        val updated = text.substring(0, start) + inserted + text.substring(end)
        val urlStart = start + label.length + 3
        return HyphenEditSnapshot(updated, urlStart, urlStart + LINK_PLACEHOLDER.length)
    }

    private fun toggleHeading(snapshot: HyphenEditSnapshot): HyphenEditSnapshot {
        val text = snapshot.text
        val lines = selectedLines(text, snapshot.selectionStart, snapshot.selectionEnd)
        val firstBody = stripIndent(text.substring(lines[0].start, lines[0].end)).second
        val nextLevel = when (headingLevelOf(firstBody)) {
            0 -> 1
            1 -> 2
            2 -> 3
            else -> 0
        }
        val prefix = when (nextLevel) {
            1 -> "# "
            2 -> "## "
            3 -> "### "
            else -> ""
        }
        val newLines = lines.map { span ->
            val oldLine = text.substring(span.start, span.end)
            val (indent, body) = stripIndent(oldLine)
            val stripped = body.replaceFirst(HEADING_PREFIX, "")
            indent + prefix + stripped
        }
        return rebuild(text, lines, newLines, snapshot.selectionStart, snapshot.selectionEnd)
    }

    private fun toggleLinePrefix(snapshot: HyphenEditSnapshot, kind: LinePrefixKind): HyphenEditSnapshot {
        val text = snapshot.text
        val lines = selectedLines(text, snapshot.selectionStart, snapshot.selectionEnd)
        val eligible = lines.indices.filter { lines.size == 1 || text.substring(lines[it].start, lines[it].end).isNotBlank() }
        val allHavePrefix = eligible.isNotEmpty() && eligible.all { index ->
            val body = stripIndent(text.substring(lines[index].start, lines[index].end)).second
            when (kind) {
                LinePrefixKind.QUOTE -> QUOTE_PREFIX.containsMatchIn(body)
                LinePrefixKind.BULLET -> isBulletBody(body)
                LinePrefixKind.TASK -> TASK_PREFIX.containsMatchIn(body)
            }
        }
        val newLines = lines.map { span ->
            val oldLine = text.substring(span.start, span.end)
            if (lines.size > 1 && oldLine.isBlank()) return@map oldLine
            val (indent, body) = stripIndent(oldLine)
            val updatedBody = when (kind) {
                LinePrefixKind.QUOTE -> when {
                    allHavePrefix -> body.replaceFirst(QUOTE_PREFIX, "")
                    else -> "> " + stripLeadingBlocks(body)
                }
                LinePrefixKind.BULLET -> when {
                    allHavePrefix -> body.replaceFirst(BULLET_PREFIX, "")
                    else -> "- " + stripLeadingBlocks(body)
                }
                LinePrefixKind.TASK -> when {
                    allHavePrefix -> body.replaceFirst(TASK_PREFIX, "")
                    else -> "- [ ] " + stripLeadingBlocks(body)
                }
            }
            indent + updatedBody
        }
        return rebuild(text, lines, newLines, snapshot.selectionStart, snapshot.selectionEnd)
    }

    private fun isBulletBody(body: String): Boolean =
        BULLET_PREFIX.containsMatchIn(body) && !TASK_PREFIX.containsMatchIn(body)

    private fun stripLeadingBlocks(body: String): String {
        var current = body
        while (true) {
            val next = when {
                TASK_PREFIX.containsMatchIn(current) -> current.replaceFirst(TASK_PREFIX, "")
                BULLET_PREFIX.containsMatchIn(current) -> current.replaceFirst(BULLET_PREFIX, "")
                ORDERED_PREFIX.containsMatchIn(current) -> current.replaceFirst(ORDERED_PREFIX, "")
                HEADING_PREFIX.containsMatchIn(current) -> current.replaceFirst(HEADING_PREFIX, "")
                QUOTE_PREFIX.containsMatchIn(current) -> current.replaceFirst(QUOTE_PREFIX, "")
                else -> current
            }
            if (next == current) return current
            current = next
        }
    }

    private fun stripIndent(line: String): Pair<String, String> {
        val indentLength = line.takeWhile { it == ' ' || it == '\t' }.length
        return line.substring(0, indentLength) to line.substring(indentLength)
    }

    private fun findLineStart(text: String, offset: Int): Int {
        if (offset <= 0) return 0
        return text.lastIndexOf('\n', offset - 1) + 1
    }

    private fun selectedLines(text: String, start: Int, end: Int): List<LineSpan> {
        val s = start.coerceIn(0, text.length)
        val e = end.coerceIn(s, text.length)
        val effectiveEnd = if (e > s && text[e - 1] == '\n') e - 1 else e
        var lineStart = findLineStart(text, s)
        val lines = ArrayList<LineSpan>()
        while (true) {
            val newline = text.indexOf('\n', lineStart)
            val lineEnd = if (newline < 0) text.length else newline
            lines.add(LineSpan(lineStart, lineEnd))
            if (newline < 0 || newline >= effectiveEnd) break
            lineStart = newline + 1
        }
        return lines
    }

    private fun rebuild(
        text: String,
        lines: List<LineSpan>,
        newLines: List<String>,
        selectionStart: Int,
        selectionEnd: Int
    ): HyphenEditSnapshot {
        val builder = StringBuilder(text.length + 32)
        var sourceCursor = 0
        val newStarts = IntArray(lines.size)
        val deltas = IntArray(lines.size)
        lines.forEachIndexed { index, span ->
            builder.append(text, sourceCursor, span.start)
            newStarts[index] = builder.length
            val oldLength = span.end - span.start
            val newLine = newLines[index]
            deltas[index] = newLine.length - oldLength
            builder.append(newLine)
            sourceCursor = span.end
        }
        builder.append(text, sourceCursor, text.length)
        val mappedStart = mapOffset(lines, newStarts, deltas, selectionStart, text.length)
        val mappedEnd = mapOffset(lines, newStarts, deltas, selectionEnd, text.length)
        return HyphenEditSnapshot(builder.toString(), mappedStart, mappedEnd)
    }

    private fun mapOffset(
        lines: List<LineSpan>,
        newStarts: IntArray,
        deltas: IntArray,
        offset: Int,
        textLength: Int
    ): Int {
        val clamped = offset.coerceIn(0, textLength)
        val index = lines.indexOfFirst { clamped >= it.start && clamped <= it.end }
        if (index >= 0) {
            val span = lines[index]
            val lineNewStart = newStarts[index]
            val delta = deltas[index]
            val lineNewEnd = lineNewStart + (span.end - span.start + delta)
            return (lineNewStart + delta + (clamped - span.start)).coerceIn(lineNewStart, lineNewEnd)
        }
        var shift = 0
        lines.forEachIndexed { i, span -> if (span.end < clamped) shift += deltas[i] }
        return clamped + shift
    }
}
