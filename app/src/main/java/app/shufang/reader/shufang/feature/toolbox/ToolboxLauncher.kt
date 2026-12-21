@file:Suppress("MagicNumber", "MaxLineLength", "LongMethod", "LongParameterList", "CyclomaticComplexMethod", "TooManyFunctions")

package app.shufang.reader.shufang.feature.toolbox

import android.content.Context
import android.content.Intent

/**
 * 小工具箱的统一入口契约（Issue #41）。
 *
 * 当前不接线主导航与设置页，由后续入口收口统一调用 [createIntent]；阅读页 / 笔记页也可以带上
 * [bookId]、[chapterIndex] 或 [noteIds] 直接深链到对应的上下文块范围。
 */
object ToolboxLauncher {
    const val EXTRA_BOOK_ID = "toolbox_book_id"
    const val EXTRA_CHAPTER_INDEX = "toolbox_chapter_index"
    const val EXTRA_NOTE_IDS = "toolbox_note_ids"

    fun createIntent(
        context: Context,
        bookId: String? = null,
        chapterIndex: Int? = null,
        noteIds: LongArray? = null
    ): Intent = Intent(context, ToolboxActivity::class.java).apply {
        bookId?.trim()?.takeIf { it.isNotEmpty() }?.let { putExtra(EXTRA_BOOK_ID, it) }
        chapterIndex?.takeIf { it >= 0 }?.let { putExtra(EXTRA_CHAPTER_INDEX, it) }
        noteIds?.takeIf { it.isNotEmpty() }?.let { putExtra(EXTRA_NOTE_IDS, it) }
    }

    /** 一键复制选中笔记 / 高亮的上下文块（供笔记页多选后调用）。 */
    fun forSelectedNotesIntent(context: Context, bookId: String, noteIds: LongArray): Intent =
        createIntent(context = context, bookId = bookId, noteIds = noteIds)

    /** 复制当前章节的上下文块（供阅读页当前章节入口调用）。 */
    fun forChapterIntent(context: Context, bookId: String, chapterIndex: Int): Intent =
        createIntent(context = context, bookId = bookId, chapterIndex = chapterIndex)
}
