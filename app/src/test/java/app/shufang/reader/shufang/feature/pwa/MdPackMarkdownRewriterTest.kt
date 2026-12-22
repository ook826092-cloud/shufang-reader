@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.pwa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Markdown 图文包预览重写：`![[wiki.png]]` 与相对路径图片的安全解析。 */
class MdPackMarkdownRewriterTest {

    @Test
    fun rewritesWikiEmbedByUniqueBasenameWithAltOrSizeOption() {
        val files = setOf("assets/photo one.png", "notes/page.md")

        val withAlt = MdPackMarkdownRewriter.rewrite("![[photo one.png|封面]]", "notes/a.md", files)
        assertEquals("![封面](<assets/photo one.png>)", withAlt)

        val withWidth = MdPackMarkdownRewriter.rewrite("![[assets/photo one.png|300]]", "notes/a.md", files)
        assertEquals("![photo one](<assets/photo one.png>)", withWidth)
    }

    @Test
    fun relativeImageResolvesFromMarkdownDirectoryAndFenceIsUntouched() {
        val files = setOf("notes/images/x.png", "images/y.png")
        val markdown = listOf(
            "![](images/x.png)",
            "![](images/y.png)",
            "![](../../etc/passwd)",
            "![](https://example.com/a.png)",
            "```",
            "![](images/x.png)",
            "```",
            "![alt](images/x.png \"标题\")"
        ).joinToString("\n")

        val rewritten = MdPackMarkdownRewriter.rewrite(markdown, "notes/a.md", files)
        val lines = rewritten.split("\n")

        assertEquals("![](notes/images/x.png)", lines[0])
        assertEquals("![](images/y.png)", lines[1])
        assertEquals("![](../../etc/passwd)", lines[2])
        assertEquals("![](https://example.com/a.png)", lines[3])
        assertEquals("```", lines[4])
        assertEquals("![](images/x.png)", lines[5])
        assertEquals("```", lines[6])
        assertEquals("![alt](notes/images/x.png \"标题\")", lines[7])
    }

    @Test
    fun unresolvedWikiNonImageWikiAndTraversalStayUnchanged() {
        val files = setOf("notes/a.md", "assets/not-image.txt")
        val markdown = listOf(
            "![[missing.png]]",
            "![[a.md]]",
            "![[../secret.png]]",
            "![[not-image.txt]]"
        ).joinToString("\n")

        val rewritten = MdPackMarkdownRewriter.rewrite(markdown, "notes/a.md", files)

        assertEquals(markdown, rewritten)
        assertFalse(rewritten.contains("![]("))
    }

    @Test
    fun relativeImageWithPercentEncodedSpaceUsesAngleDestination() {
        val files = setOf("my pic.png")
        val rewritten = MdPackMarkdownRewriter.rewrite(
            "![alt](my%20pic.png \"标题\")",
            "index.md",
            files
        )

        assertEquals("![alt](<my pic.png> \"标题\")", rewritten)
    }

    @Test
    fun duplicateBasenameWikiIsLeftForPlaceholderInsteadOfGuessing() {
        val files = setOf("a/pic.png", "b/pic.png")
        val rewritten = MdPackMarkdownRewriter.rewrite("![[pic.png]]", "notes/a.md", files)

        assertTrue(rewritten == "![[pic.png]]")
    }
}
