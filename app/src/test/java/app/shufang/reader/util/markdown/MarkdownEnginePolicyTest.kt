package app.shufang.reader.util.markdown

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownEnginePolicyTest {
    @Test fun snapshotPathsAcceptNestedImagesAndRejectTraversal() {
        assertEquals("images/pic.png", MarkdownEnginePolicy.normalizeSnapshotPath("./images/pic.png"))
        assertEquals("a/b/c.JPG", MarkdownEnginePolicy.normalizeSnapshotPath("a/b/c.JPG?raw=1#x"))
        assertNull(MarkdownEnginePolicy.normalizeSnapshotPath("../secret.png"))
        assertNull(MarkdownEnginePolicy.normalizeSnapshotPath("images/../../secret.png"))
        assertNull(MarkdownEnginePolicy.normalizeSnapshotPath("/etc/passwd"))
        assertNull(MarkdownEnginePolicy.normalizeSnapshotPath("C:\\images\\pic.png"))
        assertNull(MarkdownEnginePolicy.normalizeSnapshotPath("images/evil.html"))
        assertNull(MarkdownEnginePolicy.normalizeSnapshotPath(""))
        assertEquals("notes/a.md", MarkdownEnginePolicy.normalizeSnapshotPath("notes/a.md", requireImageExtension = false))
    }

    @Test fun svgPolicyBlocksDynamicContentAndAllowsStatic() {
        val static = """<svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"><rect fill="#007AFF" width="10" height="10"/></svg>"""
        assertFalse(MarkdownEnginePolicy.isDynamicSvg(static))
        assertTrue(MarkdownEnginePolicy.isDynamicSvg("""<svg><script>alert(1)</script></svg>"""))
        assertTrue(MarkdownEnginePolicy.isDynamicSvg("""<svg><animate attributeName="x"/></svg>"""))
        assertTrue(MarkdownEnginePolicy.isDynamicSvg("""<svg><animateTransform/></svg>"""))
        assertTrue(MarkdownEnginePolicy.isDynamicSvg("""<svg onload="alert(1)"></svg>"""))
        assertTrue(MarkdownEnginePolicy.isDynamicSvg("""<svg><foreignObject><body/></foreignObject></svg>"""))
        assertTrue(MarkdownEnginePolicy.isDynamicSvg("""<svg><a href="javascript:alert(1)"></a></svg>"""))
        assertTrue(MarkdownEnginePolicy.isDynamicSvg("""<!DOCTYPE svg [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><svg/>"""))
    }

    @Test fun externalImageUrlsMustBeHttpsAndPublic() {
        assertTrue(MarkdownEnginePolicy.isSafeExternalImageUrl("https://example.com/a.png"))
        assertFalse(MarkdownEnginePolicy.isSafeExternalImageUrl("http://example.com/a.png"))
        assertFalse(MarkdownEnginePolicy.isSafeExternalImageUrl("https://user:pass@example.com/a.png"))
        assertFalse(MarkdownEnginePolicy.isSafeExternalImageUrl("https://localhost/a.png"))
        assertFalse(MarkdownEnginePolicy.isSafeExternalImageUrl("https://127.0.0.1/a.png"))
        assertFalse(MarkdownEnginePolicy.isSafeExternalImageUrl("https://192.168.1.5/a.png"))
        assertFalse(MarkdownEnginePolicy.isSafeExternalImageUrl("https://printer.local/a.png"))
        assertFalse(MarkdownEnginePolicy.isSafeExternalImageUrl("https://169.254.169.254/latest/meta-data/"))
        assertFalse(MarkdownEnginePolicy.isSafeExternalImageUrl("file:///sdcard/a.png"))
        assertFalse(MarkdownEnginePolicy.isSafeExternalImageUrl(""))
    }

    @Test fun markdownZipPrefersRootIndexThenSingleEntryThenPicker() {
        fun zipOf(vararg entries: Pair<String, String>): ByteArray {
            val bytes = ByteArrayOutputStream()
            ZipOutputStream(bytes).use { zip ->
                entries.forEach { (name, content) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(content.toByteArray())
                    zip.closeEntry()
                }
            }
            return bytes.toByteArray()
        }

        val indexed = MarkdownZipPackage.inspect(zipOf("index.md" to "x").inputStream())
        assertTrue(indexed.isMarkdownZip)
        assertEquals("index.md", indexed.preferredEntry)
        assertFalse(indexed.needsPicker)

        val nestedIndex = MarkdownZipPackage.inspect(
            zipOf("notes/a.md" to "# note", "vault/index.md" to "# main", "__MACOSX/._index.md" to "junk").inputStream()
        )
        assertEquals("vault/index.md", nestedIndex.preferredEntry)
        assertEquals(listOf("notes/a.md", "vault/index.md"), nestedIndex.candidates.map { it.entryName })

        val single = MarkdownZipPackage.inspect(zipOf("book/readme.md" to "# one", "book/images/a.png" to "x").inputStream())
        assertEquals("book/readme.md", single.preferredEntry)

        val ambiguous = MarkdownZipPackage.inspect(zipOf("a.md" to "a", "b.md" to "b").inputStream())
        assertTrue(ambiguous.isMarkdownZip)
        assertNull(ambiguous.preferredEntry)
        assertTrue(ambiguous.needsPicker)
        assertEquals(listOf("a.md", "b.md"), ambiguous.candidates.map { it.entryName })

        val notMarkdown = MarkdownZipPackage.inspect(zipOf("images/a.png" to "x", "readme.txt" to "t").inputStream())
        assertFalse(notMarkdown.isMarkdownZip)
        assertTrue(!notMarkdown.needsPicker)
    }
}
