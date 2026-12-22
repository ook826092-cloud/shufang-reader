@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.markdowneditor

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownDraftTest {

    private fun sampleDraft(text: String = "草稿正文\n**加粗** \"引号\" 😀", saved: String = "已保存正文") = MarkdownDraft(
        documentKey = "uri:content://docs/note.md",
        text = text,
        savedText = saved,
        selectionStart = 3,
        selectionEnd = 8,
        updatedAtMillis = 1_700_000_000_000L
    )

    @Test
    fun codecRoundTripsUnicodeAndSpecialCharacters() {
        val draft = sampleDraft()
        val encoded = MarkdownDraftCodec.encode(draft)
        assertEquals(draft, MarkdownDraftCodec.decode(encoded))
    }

    @Test
    fun codecReturnsNullForBrokenOrIncompleteInput() {
        assertNull(MarkdownDraftCodec.decode(""))
        assertNull(MarkdownDraftCodec.decode("   "))
        assertNull(MarkdownDraftCodec.decode("{not valid json"))
        assertNull(MarkdownDraftCodec.decode("{}"))
        assertNull(MarkdownDraftCodec.decode("{\"documentKey\":\"k\"}"))
    }

    @Test
    fun restorePolicyOnlyOffersGenuinelyDifferentDrafts() {
        val saved = "baseline"
        assertFalse(MarkdownDraftPolicy.shouldOfferRestore(null, saved))
        assertFalse(MarkdownDraftPolicy.shouldOfferRestore(sampleDraft(text = "", saved = saved), saved))
        assertFalse(MarkdownDraftPolicy.shouldOfferRestore(sampleDraft(text = saved, saved = saved), saved))
        assertFalse(MarkdownDraftPolicy.shouldOfferRestore(sampleDraft(text = "draft", saved = "other"), "draft"))
        assertTrue(MarkdownDraftPolicy.shouldOfferRestore(sampleDraft(text = "draft", saved = saved), saved))
        assertTrue(MarkdownDraftPolicy.shouldOfferRestore(sampleDraft(text = "draft", saved = saved), "another baseline"))
    }

    @Test
    fun autoSavePolicyTracksDirtyState() {
        assertFalse(MarkdownDraftPolicy.shouldAutoSave("same", "same"))
        assertTrue(MarkdownDraftPolicy.shouldAutoSave("changed", "same"))
    }

    @Test
    fun keyTokenIsStableSha256Hex() {
        val token = MarkdownDraftStore.keyToken("uri:content://docs/note.md")
        assertEquals(64, token.length)
        assertTrue(token.all { it in "0123456789abcdef" })
        assertEquals(token, MarkdownDraftStore.keyToken("uri:content://docs/note.md"))
        assertNotEquals(token, MarkdownDraftStore.keyToken("uri:content://docs/other.md"))
    }

    @Test
    fun storeSavesLoadsOverwritesAndDeletes() {
        val dir = Files.createTempDirectory("md-draft-store-test").toFile()
        try {
            val store = MarkdownDraftStore(dir)
            val draft = sampleDraft()
            assertTrue(store.save(draft))
            assertTrue(store.fileFor(draft.documentKey).name.endsWith(".json"))
            assertEquals(draft, store.load(draft.documentKey))

            val updated = draft.copy(text = "更新后的草稿", selectionStart = 0, selectionEnd = 0)
            assertTrue(store.save(updated))
            assertEquals(updated, store.load(draft.documentKey))

            assertTrue(store.delete(draft.documentKey))
            assertNull(store.load(draft.documentKey))
            assertTrue(store.delete(draft.documentKey))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun storeReplacesDraftAtomicallyWithoutLeavingTempFiles() {
        val dir = Files.createTempDirectory("md-draft-atomic-test").toFile()
        try {
            val store = MarkdownDraftStore(dir)
            val first = sampleDraft(text = "第一版")
            val second = first.copy(text = "第二版")
            assertTrue(store.save(first))
            assertTrue(store.save(second))
            assertEquals(second, store.load(first.documentKey))
            val tempFiles = dir.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }
            assertTrue(tempFiles.isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun storeReturnsNullForCorruptFile() {
        val dir = Files.createTempDirectory("md-draft-corrupt-test").toFile()
        try {
            val store = MarkdownDraftStore(dir)
            val key = "new:corrupt"
            val file = store.fileFor(key)
            file.writeText("not-json", Charsets.UTF_8)
            assertNull(store.load(key))
            assertNull(store.load("new:missing"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun suggestedFileNamesAreSafeMarkdownNames() {
        assertEquals("note.md", MarkdownFileNames.suggestedFileName("note"))
        assertEquals("note.md", MarkdownFileNames.suggestedFileName("note.md"))
        assertEquals("NOTE.MD", MarkdownFileNames.suggestedFileName("NOTE.MD"))
        assertEquals("a-b-c.md", MarkdownFileNames.suggestedFileName("a/b\\c"))
        assertEquals("untitled.md", MarkdownFileNames.suggestedFileName("   "))
        assertEquals("未命名.md", MarkdownFileNames.suggestedFileName("未命名"))
        val longName = MarkdownFileNames.suggestedFileName("长".repeat(300))
        assertTrue(longName.length <= 120)
        assertTrue(longName.endsWith(".md"))
        assertNotNull(File(".").absolutePath)
    }

    @Test
    fun previewPayloadCarriesMarkdownThemeAndReadOnlyStyle() {
        val payload = buildPreviewOpenPayload("# 标题\n正文", isDark = true)
        val json = org.json.JSONObject(payload)
        assertEquals("# 标题\n正文", json.getString("markdown"))
        assertEquals("oled", json.getString("theme"))
        assertFalse(json.getBoolean("externalImages"))
        val style = json.getJSONObject("style")
        assertEquals("oled", style.getString("theme"))
        assertEquals("sans", style.getString("fontFamily"))
        assertFalse(style.getBoolean("indent"))

        val light = org.json.JSONObject(buildPreviewOpenPayload("x", isDark = false))
        assertEquals("morning", light.getString("theme"))
    }
}
