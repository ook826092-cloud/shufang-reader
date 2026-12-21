@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.markdowneditor

import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownEditorEngineTest {

    private val richSample = buildString {
        append("---\n")
        append("title: 随身书房 · 测试\n")
        append("---\n\n")
        append("# 第一章　公式与秩序\n\n")
        append("行内 `code`、**粗体**、*斜体*、~~删除~~、[链接](https://example.com)\n\n")
        append("$$\nE = mc^2\n$$\n\n")
        append("| 列 A | 列 B |\n| --- | --- |\n| 1 | 2 |\n\n")
        append("- [ ] 未完成\n- [x] 已完成\n\n")
        append("> [!tip] 提示\n> 五色 Callout\n\n")
        append("emoji 😀👨‍👩‍👧‍👦 与生僻字 𠮷  \r\n")
        append("结尾保留两个空格  \n")
    }

    @Test
    fun markdownRoundTripIsByteForByteLossless() {
        val engine = MarkdownEditorEngine("", "")
        assertTrue(engine.onTextChanged(richSample, richSample.length, richSample.length))
        assertEquals(richSample, engine.state.text)
        engine.markSaved(1234L)
        assertEquals(richSample, engine.state.savedText)
        assertEquals(1234L, engine.state.savedAtMillis)
        assertFalse(engine.state.isDirty)
        assertFalse(engine.requestExit() == MarkdownExitRequest.CONFIRM_UNSAVED)
    }

    @Test
    fun previewModeLocksEveryEditingPath() {
        val engine = MarkdownEditorEngine("hello", "hello")
        assertTrue(engine.onTextChanged("hello!", 6, 6))
        assertTrue(engine.setMode(MarkdownEditorMode.PREVIEW))
        assertTrue(engine.state.isPreview)
        assertFalse(engine.state.isEditable)

        val frozenText = engine.state.text
        val frozenSelection = engine.state.selectionStart to engine.state.selectionEnd

        assertFalse(engine.onTextChanged("tampered", 8, 8))
        assertEquals(frozenText, engine.state.text)
        assertEquals(frozenSelection, engine.state.selectionStart to engine.state.selectionEnd)

        assertFalse(engine.perform(MarkdownToolbarCommand.BOLD))
        assertFalse(engine.perform(MarkdownToolbarCommand.HEADING))
        assertFalse(engine.undo())
        assertFalse(engine.redo())
        assertEquals(frozenText, engine.state.text)

        assertTrue(engine.setMode(MarkdownEditorMode.EDIT))
        assertTrue(engine.state.isEditable)
        assertTrue(engine.onTextChanged("hello!!", 7, 7))
        assertEquals("hello!!", engine.state.text)
        assertFalse(engine.setMode(MarkdownEditorMode.EDIT))
    }

    @Test
    fun modeSwitchPreservesContentAndDirtyFlag() {
        val engine = MarkdownEditorEngine("base", "base")
        engine.onTextChanged("base+", 5, 5)
        assertTrue(engine.setMode(MarkdownEditorMode.PREVIEW))
        assertEquals("base+", engine.state.text)
        assertTrue(engine.state.isDirty)
        engine.setMode(MarkdownEditorMode.EDIT)
        assertEquals("base+", engine.state.text)
        assertTrue(engine.state.isDirty)
    }

    @Test
    fun dirtyFlagAndExitProtectionFollowSaveBaseline() {
        val engine = MarkdownEditorEngine("hi", "hi", clock = { 777L })
        assertEquals(MarkdownExitRequest.ALLOW, engine.requestExit())
        engine.onTextChanged("hi there", 8, 8)
        assertTrue(engine.state.isDirty)
        assertEquals(MarkdownExitRequest.CONFIRM_UNSAVED, engine.requestExit())
        engine.markSaved()
        assertFalse(engine.state.isDirty)
        assertEquals(777L, engine.state.savedAtMillis)
        assertEquals("hi there", engine.state.savedText)
        assertEquals(MarkdownExitRequest.ALLOW, engine.requestExit())

        // 撤销回保存前的文本后，再次出现未保存修改
        assertTrue(engine.undo())
        assertEquals("hi", engine.state.text)
        assertTrue(engine.state.isDirty)
    }

    @Test
    fun undoAndRedoGroupTypingAndKeepToolbarStepsSeparate() {
        var now = 0L
        val history = HyphenHistory(debounceMillis = 500, clock = { now })
        val engine = MarkdownEditorEngine("", "", history)
        engine.onTextChanged("a", 1, 1)
        now = 100L
        engine.onTextChanged("ab", 2, 2)
        assertTrue(engine.undo())
        assertEquals("", engine.state.text)
        assertFalse(engine.state.canUndo)
        assertTrue(engine.state.canRedo)
        assertTrue(engine.redo())
        assertEquals("ab", engine.state.text)
        assertEquals(2, engine.state.selectionStart)

        now = 1000L
        engine.updateSelection(0, 2)
        assertTrue(engine.perform(MarkdownToolbarCommand.BOLD))
        assertEquals("**ab**", engine.state.text)
        assertEquals(2, engine.state.selectionStart)
        assertEquals(4, engine.state.selectionEnd)
        assertTrue(engine.undo())
        assertEquals("ab", engine.state.text)
        assertEquals(0, engine.state.selectionStart)
        assertEquals(2, engine.state.selectionEnd)
        assertTrue(engine.redo())
        assertEquals("**ab**", engine.state.text)
    }

    @Test
    fun newTextChangeClearsRedoHistory() {
        val engine = MarkdownEditorEngine("", "")
        engine.onTextChanged("a", 1, 1)
        engine.undo()
        assertTrue(engine.state.canRedo)
        engine.onTextChanged("b", 1, 1)
        assertFalse(engine.state.canRedo)
        assertFalse(engine.redo())
        assertEquals("b", engine.state.text)
    }

    @Test
    fun draftRestoreMarksDirtyAndIsBlockedInPreview() {
        val engine = MarkdownEditorEngine("saved", "saved")
        engine.onTextChanged("edited", 6, 6)
        val draft = MarkdownDraft(
            documentKey = "new:test",
            text = "recovered draft",
            savedText = "saved",
            selectionStart = 2,
            selectionEnd = 4,
            updatedAtMillis = 1L
        )
        engine.setMode(MarkdownEditorMode.PREVIEW)
        assertFalse(engine.restoreDraft(draft))
        engine.setMode(MarkdownEditorMode.EDIT)
        assertTrue(engine.restoreDraft(draft))
        assertEquals("recovered draft", engine.state.text)
        assertEquals(2, engine.state.selectionStart)
        assertEquals(4, engine.state.selectionEnd)
        assertEquals("saved", engine.state.savedText)
        assertTrue(engine.state.isDirty)
        assertFalse(engine.restoreDraft(draft))

        assertTrue(engine.undo())
        assertEquals("edited", engine.state.text)
    }

    @Test
    fun loadDocumentResetsSessionAndHistory() {
        val engine = MarkdownEditorEngine("draft", "saved")
        engine.onTextChanged("draft!", 6, 6)
        engine.loadDocument("opened", "opened")
        assertEquals("opened", engine.state.text)
        assertEquals("opened", engine.state.savedText)
        assertFalse(engine.state.isDirty)
        assertFalse(engine.state.canUndo)
        assertFalse(engine.state.canRedo)
        assertEquals(MarkdownEditorMode.EDIT, engine.state.mode)
    }

    @Test
    fun selectionIsNormalizedAndClamped() {
        val engine = MarkdownEditorEngine("abc", "abc")
        engine.updateSelection(10, -3)
        assertEquals(0, engine.state.selectionStart)
        assertEquals(3, engine.state.selectionEnd)
    }

    @Test
    fun statsTrackText() {
        val engine = MarkdownEditorEngine("", "")
        engine.onTextChanged("# 标题\n两行", 6, 6)
        assertEquals(MarkdownEditCommands.countCharacters("# 标题\n两行"), engine.state.characterCount)
        assertEquals(2, engine.state.lineCount)
    }
}
