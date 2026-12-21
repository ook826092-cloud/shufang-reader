@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.markdowneditor.hyphen

// Adapted from DenserMeerkat/hyphen v0.7.1-alpha03 (Apache-2.0):
// https://github.com/DenserMeerkat/hyphen — state/HistoryManager.kt.
// 随身书房改写为纯 Kotlin（无 Compose runtime），记录“变更前”的快照、可注入时钟，
// 并将连续输入按 debounce 聚合为一步撤销；撤销/重做语义与 Hyphen 保持一致。

/** 一次编辑快照：原文与选区（半开区间 / 光标折叠）。 */
data class HyphenEditSnapshot(
    val text: String,
    val selectionStart: Int,
    val selectionEnd: Int
) {
    fun normalized(): HyphenEditSnapshot {
        val length = text.length
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(start, length)
        return if (start == selectionStart && end == selectionEnd) this else copy(selectionStart = start, selectionEnd = end)
    }
}

/**
 * 纯 Kotlin 撤销/重做栈。
 *
 * - `undo` 栈保存“进入某次编辑前”的状态；第一次变更一定落栈，随后 [debounceMillis] 内的连续输入合并；
 * - 工具栏等离散操作由调用方传 `force = true`，一步一栈；
 * - 任何新变更都会清空 redo 栈（由调用方在记录后调用 [clearRedo]）。
 */
class HyphenHistory(
    private val maxHistorySize: Int = DEFAULT_MAX_HISTORY,
    private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS,
    private val clock: () -> Long = { System.nanoTime() / NANOS_PER_MILLI }
) {
    private val undoStack = ArrayDeque<HyphenEditSnapshot>()
    private val redoStack = ArrayDeque<HyphenEditSnapshot>()
    private var lastRecordAtMillis: Long? = null

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoSize: Int get() = undoStack.size
    val redoSize: Int get() = redoStack.size

    fun recordBeforeChange(before: HyphenEditSnapshot, force: Boolean = false) {
        val snapshot = before.normalized()
        val now = clock()
        if (undoStack.lastOrNull() == snapshot) {
            lastRecordAtMillis = now
            return
        }
        val withinDebounce = !force && lastRecordAtMillis?.let { now - it < debounceMillis } == true
        if (withinDebounce) {
            lastRecordAtMillis = now
            return
        }
        undoStack.addLast(snapshot)
        while (undoStack.size > maxHistorySize) undoStack.removeFirst()
        lastRecordAtMillis = now
    }

    fun clearRedo() {
        redoStack.clear()
    }

    fun undo(current: HyphenEditSnapshot): HyphenEditSnapshot? {
        val previous = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current.normalized())
        lastRecordAtMillis = null
        return previous
    }

    fun redo(current: HyphenEditSnapshot): HyphenEditSnapshot? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current.normalized())
        while (undoStack.size > maxHistorySize) undoStack.removeFirst()
        lastRecordAtMillis = null
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        lastRecordAtMillis = null
    }

    companion object {
        const val DEFAULT_MAX_HISTORY: Int = 100
        const val DEFAULT_DEBOUNCE_MILLIS: Long = 500L
        private const val NANOS_PER_MILLI: Long = 1_000_000L
    }
}
