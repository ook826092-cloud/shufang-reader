@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.markdowneditor

import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenEditSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownEditCommandsTest {

    private fun apply(
        text: String,
        start: Int,
        end: Int,
        command: MarkdownToolbarCommand
    ): HyphenEditSnapshot = MarkdownEditCommands.apply(HyphenEditSnapshot(text, start, end), command)

    @Test
    fun boldWrapsSelectedText() {
        val result = apply("hello world", 6, 11, MarkdownToolbarCommand.BOLD)
        assertEquals("hello **world**", result.text)
        assertEquals(8, result.selectionStart)
        assertEquals(13, result.selectionEnd)
    }

    @Test
    fun boldTogglesOffWhenSelectionSurroundsOrIncludesMarkers() {
        val inside = apply("**bold**", 2, 6, MarkdownToolbarCommand.BOLD)
        assertEquals("bold", inside.text)
        assertEquals(0, inside.selectionStart)
        assertEquals(4, inside.selectionEnd)

        val whole = apply("**bold**", 0, 8, MarkdownToolbarCommand.BOLD)
        assertEquals("bold", whole.text)
        assertEquals(0, whole.selectionStart)
        assertEquals(4, whole.selectionEnd)
    }

    @Test
    fun boldWithCollapsedCursorInsertsPairAndCentersCursor() {
        val result = apply("ab", 1, 1, MarkdownToolbarCommand.BOLD)
        assertEquals("a****b", result.text)
        assertEquals(3, result.selectionStart)
        assertEquals(3, result.selectionEnd)
    }

    @Test
    fun italicAndInlineCodeWrap() {
        val italic = apply("hello world", 6, 11, MarkdownToolbarCommand.ITALIC)
        assertEquals("hello *world*", italic.text)
        assertEquals(7, italic.selectionStart)
        assertEquals(12, italic.selectionEnd)

        val code = apply("a x b", 2, 3, MarkdownToolbarCommand.INLINE_CODE)
        assertEquals("a `x` b", code.text)
        assertEquals(3, code.selectionStart)
        assertEquals(4, code.selectionEnd)
    }

    @Test
    fun linkWrapsSelectionAndSelectsUrlPlaceholder() {
        val result = apply("see docs", 4, 8, MarkdownToolbarCommand.LINK)
        assertEquals("see [docs](url)", result.text)
        assertEquals(11, result.selectionStart)
        assertEquals(14, result.selectionEnd)

        val empty = apply("", 0, 0, MarkdownToolbarCommand.LINK)
        assertEquals("[](url)", empty.text)
        assertEquals(3, empty.selectionStart)
        assertEquals(6, empty.selectionEnd)
    }

    @Test
    fun headingCyclesH1ToH2ToH3ToPlain() {
        val h1 = apply("Title", 2, 2, MarkdownToolbarCommand.HEADING)
        assertEquals("# Title", h1.text)
        assertEquals(4, h1.selectionStart)

        val h2 = apply(h1.text, h1.selectionStart, h1.selectionEnd, MarkdownToolbarCommand.HEADING)
        assertEquals("## Title", h2.text)
        assertEquals(5, h2.selectionStart)

        val h3 = apply(h2.text, h2.selectionStart, h2.selectionEnd, MarkdownToolbarCommand.HEADING)
        assertEquals("### Title", h3.text)
        assertEquals(6, h3.selectionStart)

        val plain = apply(h3.text, h3.selectionStart, h3.selectionEnd, MarkdownToolbarCommand.HEADING)
        assertEquals("Title", plain.text)
        assertEquals(2, plain.selectionStart)
    }

    @Test
    fun headingAppliesToAllSelectedLines() {
        val result = apply("a\nb", 0, 3, MarkdownToolbarCommand.HEADING)
        assertEquals("# a\n# b", result.text)
        assertEquals(2, result.selectionStart)
        assertEquals(7, result.selectionEnd)
    }

    @Test
    fun headingKeepsLeadingIndent() {
        val result = apply("  Title", 7, 7, MarkdownToolbarCommand.HEADING)
        assertEquals("  # Title", result.text)
        assertEquals(9, result.selectionStart)
    }

    @Test
    fun quoteTogglesOnAndOff() {
        val on = apply("hello", 2, 2, MarkdownToolbarCommand.QUOTE)
        assertEquals("> hello", on.text)
        assertEquals(4, on.selectionStart)

        val off = apply(on.text, on.selectionStart, on.selectionEnd, MarkdownToolbarCommand.QUOTE)
        assertEquals("hello", off.text)
        assertEquals(2, off.selectionStart)
    }

    @Test
    fun quoteAppliesToEverySelectedLine() {
        val result = apply("a\nb", 0, 3, MarkdownToolbarCommand.QUOTE)
        assertEquals("> a\n> b", result.text)
        assertEquals(2, result.selectionStart)
        assertEquals(7, result.selectionEnd)
    }

    @Test
    fun bulletListTogglesOnAndOff() {
        val on = apply("item", 4, 4, MarkdownToolbarCommand.BULLET_LIST)
        assertEquals("- item", on.text)
        assertEquals(6, on.selectionStart)

        val off = apply(on.text, on.selectionStart, on.selectionEnd, MarkdownToolbarCommand.BULLET_LIST)
        assertEquals("item", off.text)
        assertEquals(4, off.selectionStart)
    }

    @Test
    fun taskListTogglesOnAndOff() {
        val on = apply("todo", 0, 0, MarkdownToolbarCommand.TASK_LIST)
        assertEquals("- [ ] todo", on.text)
        assertEquals(6, on.selectionStart)

        val off = apply(on.text, on.selectionStart, on.selectionEnd, MarkdownToolbarCommand.TASK_LIST)
        assertEquals("todo", off.text)
        assertEquals(0, off.selectionStart)

        val checkedOff = apply("- [x] done", 6, 6, MarkdownToolbarCommand.TASK_LIST)
        assertEquals("done", checkedOff.text)
    }

    @Test
    fun bulletConvertsTaskItemAndHandlesMixedLines() {
        val fromTask = apply("- [ ] todo", 3, 3, MarkdownToolbarCommand.BULLET_LIST)
        assertEquals("- todo", fromTask.text)

        val mixed = apply("- a\nb", 0, 5, MarkdownToolbarCommand.BULLET_LIST)
        assertEquals("- a\n- b", mixed.text)
    }

    @Test
    fun blankLinesInsideMultiLineSelectionStayUntouched() {
        val result = apply("a\n\nb", 0, 4, MarkdownToolbarCommand.BULLET_LIST)
        assertEquals("- a\n\n- b", result.text)
    }

    @Test
    fun currentHeadingLevelInspectsCursorLine() {
        assertEquals(0, MarkdownEditCommands.currentHeadingLevel("plain", 2))
        assertEquals(2, MarkdownEditCommands.currentHeadingLevel("## Sub", 3))
        assertEquals(3, MarkdownEditCommands.currentHeadingLevel("  ### Deep", 5))
        assertEquals(0, MarkdownEditCommands.currentHeadingLevel("", 0))
    }

    @Test
    fun characterAndLineCounts() {
        assertEquals(3, MarkdownEditCommands.countCharacters("a b\nc"))
        assertEquals(0, MarkdownEditCommands.countCharacters("   \n"))
        assertEquals(1, MarkdownEditCommands.countLines(""))
        assertEquals(1, MarkdownEditCommands.countLines("one line"))
        assertEquals(2, MarkdownEditCommands.countLines("a\nb"))
        assertEquals(2, MarkdownEditCommands.countLines("a\n"))
    }
}
