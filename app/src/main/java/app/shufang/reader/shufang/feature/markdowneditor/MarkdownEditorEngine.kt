@file:Suppress("MagicNumber", "ReturnCount")

package app.shufang.reader.shufang.feature.markdowneditor

import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenEditSnapshot
import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenHistory

/** 编辑 / 预览两种互斥状态；预览态彻底只读。 */
enum class MarkdownEditorMode { EDIT, PREVIEW }

/** 退出请求结论：直接退出，或需要弹出未保存确认。 */
enum class MarkdownExitRequest { ALLOW, CONFIRM_UNSAVED }

/** 单一不可变状态，由 [MarkdownEditorEngine] 产出，供 Compose 驱动重组。 */
data class MarkdownEditorState(
    val text: String = "",
    val selectionStart: Int = 0,
    val selectionEnd: Int = 0,
    val mode: MarkdownEditorMode = MarkdownEditorMode.EDIT,
    val savedText: String = "",
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val savedAtMillis: Long? = null
) {
    /** 与最近一次保存/打开时的基线不同即视为有未保存修改。 */
    val isDirty: Boolean get() = text != savedText
    val hasUnsavedChanges: Boolean get() = isDirty
    val isEditable: Boolean get() = mode == MarkdownEditorMode.EDIT
    val isPreview: Boolean get() = mode == MarkdownEditorMode.PREVIEW
    val characterCount: Int get() = MarkdownEditCommands.countCharacters(text)
    val lineCount: Int get() = MarkdownEditCommands.countLines(text)
}

/**
 * 原生 Markdown 编辑器状态机（纯 Kotlin，可单测）：
 * - 原文即唯一事实源：`text` 从不被改写或重排，往返天然无损；
 * - 撤销/重做复用 Hyphen 的纯逻辑历史栈（debounce 聚合打字，离散命令逐步）；
 * - 预览态为硬锁：任何文本变更 / 工具栏命令 / 撤销重做都被拒绝，直到切回编辑态；
 * - 未保存退出保护与草稿恢复策略也在这一层闭环。
 */
class MarkdownEditorEngine(
    initialText: String = "",
    savedText: String = initialText,
    private val history: HyphenHistory = HyphenHistory(),
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    var state: MarkdownEditorState = MarkdownEditorState(
        text = initialText,
        savedText = savedText
    )
        private set

    fun snapshot(): HyphenEditSnapshot =
        HyphenEditSnapshot(state.text, state.selectionStart, state.selectionEnd)

    fun updateSelection(selectionStart: Int, selectionEnd: Int) {
        val length = state.text.length
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(start, length)
        if (start != state.selectionStart || end != state.selectionEnd) {
            state = state.copy(selectionStart = start, selectionEnd = end)
        }
    }

    /** 编辑态接收文本变更；预览态返回 false 且不改任何状态（只读锁死）。 */
    fun onTextChanged(newText: String, selectionStart: Int, selectionEnd: Int): Boolean {
        if (!state.isEditable) return false
        val length = newText.length
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(start, length)
        if (newText != state.text) {
            history.recordBeforeChange(snapshot(), force = false)
            history.clearRedo()
            state = state.copy(
                text = newText,
                selectionStart = start,
                selectionEnd = end,
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        } else if (start != state.selectionStart || end != state.selectionEnd) {
            state = state.copy(selectionStart = start, selectionEnd = end)
        }
        return true
    }

    /** 执行工具栏格式命令；预览态返回 false 且不改任何状态。 */
    fun perform(command: MarkdownToolbarCommand): Boolean {
        if (!state.isEditable) return false
        val before = snapshot()
        val result = MarkdownEditCommands.apply(before, command).normalized()
        val textChanged = result.text != state.text
        if (!textChanged && result.selectionStart == state.selectionStart && result.selectionEnd == state.selectionEnd) {
            return true
        }
        if (textChanged) {
            history.recordBeforeChange(before, force = true)
            history.clearRedo()
        }
        state = state.copy(
            text = result.text,
            selectionStart = result.selectionStart,
            selectionEnd = result.selectionEnd,
            canUndo = history.canUndo,
            canRedo = history.canRedo
        )
        return true
    }

    /** 在光标 / 选区处插入附件 Markdown（图片 / 文件链接）；预览态返回 false。 */
    fun insertSnippet(snippet: String): Boolean {
        if (!state.isEditable || snippet.isEmpty()) return false
        val before = snapshot()
        val result = MarkdownEditCommands.insertAtSelection(before, snippet)
        if (result.text == state.text) return true
        history.recordBeforeChange(before, force = true)
        history.clearRedo()
        state = state.copy(
            text = result.text,
            selectionStart = result.selectionStart,
            selectionEnd = result.selectionEnd,
            canUndo = history.canUndo,
            canRedo = history.canRedo
        )
        return true
    }

    /** 撤销；预览态返回 false（只读，不允许改字）。 */
    fun undo(): Boolean {
        if (!state.isEditable) return false
        val previous = history.undo(snapshot()) ?: return false
        applySnapshot(previous)
        return true
    }

    /** 重做；预览态返回 false。 */
    fun redo(): Boolean {
        if (!state.isEditable) return false
        val next = history.redo(snapshot()) ?: return false
        applySnapshot(next)
        return true
    }

    fun setMode(mode: MarkdownEditorMode): Boolean {
        if (state.mode == mode) return false
        state = state.copy(mode = mode)
        return true
    }

    fun markSaved(savedText: String = state.text, savedAtMillis: Long = clock()) {
        state = state.copy(savedText = savedText, savedAtMillis = savedAtMillis)
    }

    fun markSaved(savedAtMillis: Long) {
        markSaved(state.text, savedAtMillis)
    }

    fun requestExit(): MarkdownExitRequest =
        if (state.hasUnsavedChanges) MarkdownExitRequest.CONFIRM_UNSAVED else MarkdownExitRequest.ALLOW

    /** 用草稿恢复当前编辑内容（不覆盖保存基线，因此恢复后仍标记为未保存）。 */
    fun restoreDraft(draft: MarkdownDraft): Boolean {
        if (!state.isEditable) return false
        if (draft.text == state.text) return false
        history.recordBeforeChange(snapshot(), force = true)
        history.clearRedo()
        val length = draft.text.length
        val start = minOf(draft.selectionStart, draft.selectionEnd).coerceIn(0, length)
        val end = maxOf(draft.selectionStart, draft.selectionEnd).coerceIn(start, length)
        state = state.copy(
            text = draft.text,
            selectionStart = start,
            selectionEnd = end,
            canUndo = history.canUndo,
            canRedo = history.canRedo
        )
        return true
    }

    /** 打开 / 新建文档时重置整条会话（清空撤销栈与脏标记基线）。 */
    fun loadDocument(text: String, savedText: String = text) {
        history.clear()
        state = MarkdownEditorState(
            text = text,
            savedText = savedText,
            mode = MarkdownEditorMode.EDIT
        )
    }

    private fun applySnapshot(snapshot: HyphenEditSnapshot) {
        state = state.copy(
            text = snapshot.text,
            selectionStart = snapshot.selectionStart,
            selectionEnd = snapshot.selectionEnd,
            canUndo = history.canUndo,
            canRedo = history.canRedo
        )
    }
}
