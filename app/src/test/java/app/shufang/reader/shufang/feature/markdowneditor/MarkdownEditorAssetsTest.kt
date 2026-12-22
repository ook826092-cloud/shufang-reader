@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.markdowneditor

import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenEditSnapshot
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 草稿键 / 草稿序列化 / 附件资源命名去重 / 光标插入的纯 JVM 单测。 */
class MarkdownEditorAssetsTest {

    @Test
    fun draftKeysDistinguishSavedUriFromNewDocumentDraft() {
        assertEquals("new_doc_draft", MarkdownDraftPolicy.NEW_DOCUMENT_DRAFT_KEY)
        assertEquals(
            "uri:content://docs/note.md",
            MarkdownDraftPolicy.draftKeyForUri("content://docs/note.md")
        )
        assertNotEquals(
            MarkdownDraftPolicy.draftKeyForUri("content://docs/a.md"),
            MarkdownDraftPolicy.draftKeyForUri("content://docs/b.md")
        )
        assertEquals(
            MarkdownDraftPolicy.NEW_DOCUMENT_DRAFT_KEY,
            MarkdownEditorAssetStore.assetKeyFor(null)
        )
    }

    @Test
    fun draftCodecRoundTripsTitleAndReadsLegacyJsonWithoutTitle() {
        val draft = MarkdownDraft(
            documentKey = MarkdownDraftPolicy.NEW_DOCUMENT_DRAFT_KEY,
            text = "正文\n![图片](photo.png)",
            savedText = "",
            selectionStart = 1,
            selectionEnd = 2,
            updatedAtMillis = 42L,
            title = "我的笔记"
        )
        assertEquals(draft, MarkdownDraftCodec.decode(MarkdownDraftCodec.encode(draft)))

        val legacy = JSONObject()
            .put("documentKey", "new_doc_draft")
            .put("text", "旧稿")
            .put("savedText", "")
            .toString()
        val decoded = MarkdownDraftCodec.decode(legacy)
        assertNotNull(decoded)
        assertEquals("旧稿", decoded!!.text)
        assertEquals("", decoded.title)
    }

    @Test
    fun sanitizeFileNameStripsPathsControlsAndReservedChars() {
        assertEquals("photo.png", MarkdownAssetNames.sanitizeFileName("photo.png"))
        assertEquals("evil.png", MarkdownAssetNames.sanitizeFileName("../../etc/evil.png"))
        assertEquals("a-b.png", MarkdownAssetNames.sanitizeFileName("C:\\dir\\a:b.png"))
        assertEquals("a-b--c.png", MarkdownAssetNames.sanitizeFileName("a b*?c.PNG"))
        assertEquals("file", MarkdownAssetNames.sanitizeFileName(".."))
        assertEquals("file", MarkdownAssetNames.sanitizeFileName("   "))
        assertEquals("image.png", MarkdownAssetNames.sanitizeFileName("image.heic", "image/png", preferImageExt = true))
        assertEquals("shot.jpg", MarkdownAssetNames.sanitizeFileName("shot", "image/jpeg", preferImageExt = true))
        val longName = MarkdownAssetNames.sanitizeFileName("长".repeat(300) + ".png")
        assertTrue(longName.length <= 100)
        assertTrue(longName.endsWith(".png"))
    }

    @Test
    fun uniqueFileNameAddsNumericSuffixBeforeExtension() {
        val existing = setOf("photo.png", "photo-1.png", "notes")
        val exists: (String) -> Boolean = { it in existing }
        assertEquals("photo-2.png", MarkdownAssetNames.uniqueFileName("photo.png", exists))
        assertEquals("notes-1", MarkdownAssetNames.uniqueFileName("notes", exists))
        assertEquals("fresh.png", MarkdownAssetNames.uniqueFileName("fresh.png", exists))
    }

    @Test
    fun normalizeRelativePathRejectsTraversalAndNonImages() {
        assertEquals("photo.png", MarkdownAssetNames.normalizeRelativePath("photo.png"))
        assertEquals("图-片.png", MarkdownAssetNames.normalizeRelativePath("图-片.png"))
        assertNull(MarkdownAssetNames.normalizeRelativePath("../photo.png"))
        assertNull(MarkdownAssetNames.normalizeRelativePath("/etc/passwd"))
        assertNull(MarkdownAssetNames.normalizeRelativePath("dir/photo.png"))
        assertNull(MarkdownAssetNames.normalizeRelativePath("photo.png\u0000"))
        assertNull(MarkdownAssetNames.normalizeRelativePath("secret.txt"))
        assertNull(MarkdownAssetNames.normalizeRelativePath(".hidden.png"))
        assertNull(MarkdownAssetNames.normalizeRelativePath(""))
    }

    @Test
    fun markdownSnippetsEscapeLabelsAndWrapSpecialDestinations() {
        assertEquals("![图片](photo.png)", MarkdownEditCommands.imageMarkdown("图片", "photo.png"))
        assertEquals("[报告.pdf](报告.pdf)", MarkdownEditCommands.linkMarkdown("报告.pdf", "报告.pdf"))
        assertEquals("[a\\[1\\]](b.png)", MarkdownEditCommands.linkMarkdown("a[1]", "b.png"))
        assertEquals("![图片](<my (1).png>)", MarkdownEditCommands.imageMarkdown("图片", "my (1).png"))
    }

    @Test
    fun insertAtSelectionReplacesSelectionAndPlacesCursorAfterSnippet() {
        val snippet = "![图片](photo.png)"
        val inserted = MarkdownEditCommands.insertAtSelection(HyphenEditSnapshot("前文后文", 2, 2), snippet)
        assertEquals("前文${snippet}后文", inserted.text)
        assertEquals(2 + snippet.length, inserted.selectionStart)
        assertEquals(inserted.selectionStart, inserted.selectionEnd)

        val replaced = MarkdownEditCommands.insertAtSelection(HyphenEditSnapshot("前旧文后", 1, 3), "[x](x.png)")
        assertEquals("前[x](x.png)后", replaced.text)
        assertEquals(1 + "[x](x.png)".length, replaced.selectionStart)
    }

    @Test
    fun engineInsertSnippetIsUndoableAndBlockedInPreview() {
        val engine = MarkdownEditorEngine(initialText = "正文")
        engine.onTextChanged("正文", 2, 2)
        assertTrue(engine.insertSnippet("[a](a.png)"))
        assertEquals("正文[a](a.png)", engine.state.text)
        assertTrue(engine.undo())
        assertEquals("正文", engine.state.text)
        engine.setMode(MarkdownEditorMode.PREVIEW)
        assertFalse(engine.insertSnippet("x"))
    }

    @Test
    fun previewPayloadCarriesAssetBaseOnlyWhenProvided() {
        val base = "https://appassets.androidplatform.net/assets/md_editor_assets/"
        val payload = JSONObject(
            buildPreviewOpenPayload("![图](a.png)", isDark = false, assetBaseUrl = base)
        )
        assertEquals(base, payload.getString("assetBase"))
        assertFalse(payload.getBoolean("externalImages"))
        val withoutBase = JSONObject(buildPreviewOpenPayload("x", isDark = false))
        assertFalse(withoutBase.has("assetBase"))
    }
}
