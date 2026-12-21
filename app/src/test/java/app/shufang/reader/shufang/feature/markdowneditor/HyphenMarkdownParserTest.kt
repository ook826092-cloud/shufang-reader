@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.markdowneditor

import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenSyntaxParser
import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenTokenKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HyphenMarkdownParserTest {

    @Test
    fun plainTextHasNoTokens() {
        assertTrue(HyphenSyntaxParser.parse("just plain words").isEmpty())
        assertTrue(HyphenSyntaxParser.parse("").isEmpty())
    }

    @Test
    fun headingsAreDetectedByLevel() {
        val h1 = HyphenSyntaxParser.parse("# Title")
        assertEquals(1, h1.size)
        assertEquals(HyphenTokenKind.HEADING_1, h1[0].kind)
        assertEquals(0, h1[0].start)
        assertEquals(7, h1[0].end)

        val h2 = HyphenSyntaxParser.parse("## Sub")
        assertEquals(HyphenTokenKind.HEADING_2, h2[0].kind)
        assertEquals(6, h2[0].end)

        val h3 = HyphenSyntaxParser.parse("### Deep")
        assertEquals(HyphenTokenKind.HEADING_3, h3[0].kind)
    }

    @Test
    fun headingCanContainInlineBold() {
        val tokens = HyphenSyntaxParser.parse("# **Hi**")
        val heading = tokens.first { it.kind == HyphenTokenKind.HEADING_1 }
        val bold = tokens.first { it.kind == HyphenTokenKind.BOLD }
        assertEquals(0, heading.start)
        assertEquals(8, heading.end)
        assertEquals(2, bold.start)
        assertEquals(8, bold.end)
    }

    @Test
    fun inlineStylesAreDetectedWithoutOverlap() {
        val bold = HyphenSyntaxParser.parse("a **b** c")
        assertEquals(listOf(HyphenTokenKind.BOLD), bold.map { it.kind })
        assertEquals(2, bold[0].start)
        assertEquals(7, bold[0].end)

        val italic = HyphenSyntaxParser.parse("a *b* c")
        assertEquals(listOf(HyphenTokenKind.ITALIC), italic.map { it.kind })
        assertEquals(2, italic[0].start)
        assertEquals(5, italic[0].end)

        val underscore = HyphenSyntaxParser.parse("a _b_ c")
        assertEquals(listOf(HyphenTokenKind.ITALIC), underscore.map { it.kind })

        val code = HyphenSyntaxParser.parse("use `x` here")
        assertEquals(listOf(HyphenTokenKind.INLINE_CODE), code.map { it.kind })
        assertEquals(4, code[0].start)
        assertEquals(7, code[0].end)

        val strike = HyphenSyntaxParser.parse("~~gone~~")
        assertEquals(listOf(HyphenTokenKind.STRIKETHROUGH), strike.map { it.kind })
    }

    @Test
    fun linksAndImagesWinOverItalic() {
        val link = HyphenSyntaxParser.parse("[site](https://a.b)")
        assertEquals(1, link.size)
        assertEquals(HyphenTokenKind.LINK, link[0].kind)
        assertEquals(0, link[0].start)
        assertEquals(19, link[0].end)

        val image = HyphenSyntaxParser.parse("![alt](pic.png)")
        assertEquals(1, image.size)
        assertEquals(HyphenTokenKind.IMAGE, image[0].kind)
        assertEquals(0, image[0].start)
        assertEquals(15, image[0].end)
    }

    @Test
    fun blockPrefixesAreDetected() {
        assertEquals(
            listOf(HyphenTokenKind.BLOCKQUOTE),
            HyphenSyntaxParser.parse("> quoted").map { it.kind }
        )
        assertEquals(
            listOf(HyphenTokenKind.BULLET_LIST),
            HyphenSyntaxParser.parse("- item").map { it.kind }
        )
        assertEquals(
            listOf(HyphenTokenKind.ORDERED_LIST),
            HyphenSyntaxParser.parse("1. item").map { it.kind }
        )
        assertEquals(
            listOf(HyphenTokenKind.CHECKBOX_UNCHECKED),
            HyphenSyntaxParser.parse("- [ ] todo").map { it.kind }
        )
        assertEquals(
            listOf(HyphenTokenKind.CHECKBOX_CHECKED),
            HyphenSyntaxParser.parse("- [x] done").map { it.kind }
        )
        assertEquals(
            listOf(HyphenTokenKind.HORIZONTAL_RULE),
            HyphenSyntaxParser.parse("---").map { it.kind }
        )
    }

    @Test
    fun fencedCodeIsOpaqueToInlineRules() {
        val source = "```kotlin\nval bold = \"**not bold**\"\n```\n**real**"
        val tokens = HyphenSyntaxParser.parse(source)
        val fence = tokens.first { it.kind == HyphenTokenKind.FENCED_CODE }
        assertEquals(0, fence.start)
        assertEquals(source.indexOf("\n**real**"), fence.end)
        val bold = tokens.filter { it.kind == HyphenTokenKind.BOLD }
        assertEquals(1, bold.size)
        assertTrue(bold[0].start > fence.end)
        assertFalse(tokens.any { it.kind != HyphenTokenKind.FENCED_CODE && it.start < fence.end })
    }

    @Test
    fun unclosedFenceCoversToEnd() {
        val source = "```\ncode"
        val tokens = HyphenSyntaxParser.parse(source)
        assertEquals(1, tokens.size)
        assertEquals(HyphenTokenKind.FENCED_CODE, tokens[0].kind)
        assertEquals(0, tokens[0].start)
        assertEquals(source.length, tokens[0].end)
    }

    @Test
    fun tableRowsAreDetected() {
        val source = "| a | b |\n| - | - |\nplain"
        val tokens = HyphenSyntaxParser.parse(source)
        assertEquals(2, tokens.count { it.kind == HyphenTokenKind.TABLE })
        assertTrue(tokens.all { it.start >= 0 && it.end <= source.length && it.start < it.end })
    }

    @Test
    fun allTokensStayInBounds() {
        val source = "# H1\n- [ ] task\n> quote *it*\n| t | u |\n---\n\n`code` [l](u)\n```\nfence\n```"
        val tokens = HyphenSyntaxParser.parse(source)
        assertTrue(tokens.isNotEmpty())
        tokens.forEach { token ->
            assertTrue(token.start >= 0)
            assertTrue(token.end <= source.length)
            assertTrue(token.start < token.end)
        }
    }
}
