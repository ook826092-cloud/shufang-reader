@file:Suppress("MagicNumber", "MaxLineLength", "LongMethod", "LongParameterList", "CyclomaticComplexMethod", "TooManyFunctions")

package app.shufang.reader.shufang.feature.toolbox

import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.Note
import kotlin.math.roundToInt

/**
 * AI 上下文块的纯逻辑筛选、排序与出处拼装（无 Android 依赖，便于 JVM 单元测试）。
 *
 * 约定：
 * - 墨迹（PDF / 漫画手绘）不是文字标记，始终排除；
 * - 排序固定为 章节 → 起始位置 → 创建时间 → id，保证同一本书每次生成的上下文块完全一致；
 * - 章节标题优先取书内解析出的目录标题，缺失时回退为「第 N 章」或栅格页的「第 N 页」。
 */
object AiContextBlockComposer {

    /** 过滤隐藏书，并把带有笔记或高亮的书排在前面（按最近一条笔记时间倒序），其余按书名排序。 */
    fun buildBookOptions(books: List<Book>, notes: List<Note>): List<AiContextBookOption> {
        val notesByBook = notes.filterNot { it.isInkStroke }.groupBy { it.bookId }
        return books
            .asSequence()
            .filterNot { it.isHidden }
            .map { book ->
                val bookNotes = notesByBook[book.id].orEmpty()
                AiContextBookOption(
                    book = book,
                    noteCount = bookNotes.size,
                    latestNoteAt = bookNotes.maxOfOrNull { it.createdAt } ?: Long.MIN_VALUE
                )
            }
            .sortedWith(
                compareByDescending<AiContextBookOption> { it.noteCount > 0 }
                    .thenByDescending { it.latestNoteAt }
                    .thenBy { it.book.title.lowercase() }
                    .thenBy { it.book.id }
            )
            .toList()
    }

    /** 按范围筛出要写入上下文块的笔记，并按固定顺序返回。 */
    fun selectNotes(
        notes: List<Note>,
        scope: AiContextScope,
        chapterIndex: Int?,
        selectedNoteIds: Set<Long>
    ): List<Note> {
        val textNotes = notes.filterNot { it.isInkStroke }
        val scoped = when (scope) {
            AiContextScope.BOOK -> textNotes
            AiContextScope.CHAPTER -> if (chapterIndex == null) {
                emptyList()
            } else {
                textNotes.filter { it.chapterIndex == chapterIndex }
            }
            AiContextScope.SELECTION -> textNotes.filter { it.id in selectedNoteIds }
        }
        return orderNotes(scoped)
    }

    /** 固定排序：章节 → 起始位置 → 创建时间 → id。 */
    fun orderNotes(notes: List<Note>): List<Note> = notes.sortedWith(
        compareBy<Note>({ it.chapterIndex }, { it.startPosition }, { it.createdAt }, { it.id })
    )

    /** 只列出带笔记或高亮的章节，并附上标题与条数。 */
    fun buildChapterOptions(
        notes: List<Note>,
        chapterTitles: Map<Int, String>,
        isRasterPages: Boolean,
        labels: AiContextBlockLabels
    ): List<AiContextChapterOption> {
        return notes
            .filterNot { it.isInkStroke }
            .groupBy { it.chapterIndex }
            .toSortedMap()
            .map { (chapterIndex, chapterNotes) ->
                AiContextChapterOption(
                    chapterIndex = chapterIndex,
                    title = resolveChapterTitle(chapterIndex, chapterTitles, isRasterPages, labels),
                    count = chapterNotes.size
                )
            }
    }

    /** 章节标题：目录标题优先，缺失时按书籍格式回退为「第 N 章」或「第 N 页」。 */
    fun resolveChapterTitle(
        chapterIndex: Int,
        chapterTitles: Map<Int, String>,
        isRasterPages: Boolean,
        labels: AiContextBlockLabels
    ): String {
        val fromTitles = chapterTitles[chapterIndex]?.trim().orEmpty()
        if (fromTitles.isNotEmpty()) return fromTitles
        val oneBased = chapterIndex.coerceAtLeast(0) + 1
        return if (isRasterPages) labels.pageNumber(oneBased) else labels.chapterNumber(oneBased)
    }

    /** 条目类型标签：高亮 / 划线 / 笔记 / 标注。 */
    fun markKindLabel(note: Note, labels: AiContextBlockLabels): String = when {
        note.type == "frame" && note.note.isBlank() -> labels.markAnnotation
        note.isNoteEntry -> labels.markNote
        note.type == "underline" -> labels.markUnderline
        else -> labels.markHighlight
    }

    /** 单条出处行：书名 · 作者 · 章节 · 位置范围 · 全书进度（缺失的字段自动省略）。 */
    fun citationLine(
        book: Book,
        note: Note,
        chapterTitle: String,
        labels: AiContextBlockLabels
    ): String {
        val title = book.title.trim().ifEmpty { labels.untitledBook }
        val author = book.author.trim().ifEmpty { labels.unknownAuthor }
        return buildString {
            append(labels.labelCitation).append("：")
            append("《").append(title).append("》")
            append(" · ").append(author)
            append(" · ").append(chapterTitle)
            if (note.endPosition > note.startPosition) {
                append(" · ").append(labels.positionRange(note.startPosition, note.endPosition))
            }
            val progress = note.bookProgress
            if (progress != null && progress.isFinite() && progress in 0f..1f) {
                append(" · ").append(labels.progress((progress * 100f).roundToInt().coerceIn(0, 100)))
            }
        }
    }
}
