@file:Suppress("MagicNumber", "MaxLineLength", "LongMethod", "LongParameterList", "CyclomaticComplexMethod", "TooManyFunctions")

package app.shufang.reader.shufang.feature.toolbox

import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.Note

/**
 * 把一本书 / 一个章节 / 选中笔记与高亮排版成带出处的 Markdown 上下文块。
 *
 * 纯 Kotlin、零网络、零 Android 依赖；输出边界清晰：标题 + 元信息引用 + `---` + 按章节分组条目 +
 * `---` + 结束语，直接粘贴给任意 AI 助手即可获得书名、作者、章节与原文出处。
 */
object AiContextBlockFormatter {

    /** 没有任何可写条目时返回空字符串（由调用方展示空态并禁用复制）。 */
    fun format(
        book: Book,
        scope: AiContextScope,
        chapterIndex: Int?,
        notes: List<Note>,
        chapterTitles: Map<Int, String>,
        isRasterPages: Boolean,
        labels: AiContextBlockLabels
    ): String {
        val ordered = AiContextBlockComposer.orderNotes(notes.filterNot { it.isInkStroke })
        if (ordered.isEmpty()) return ""

        val bookTitle = book.title.trim().ifEmpty { labels.untitledBook }
        val author = book.author.trim().ifEmpty { labels.unknownAuthor }
        val scopeLine = when (scope) {
            AiContextScope.BOOK -> labels.scopeBook(ordered.size)
            AiContextScope.CHAPTER -> labels.scopeChapter(
                AiContextBlockComposer.resolveChapterTitle(
                    chapterIndex ?: ordered.first().chapterIndex,
                    chapterTitles,
                    isRasterPages,
                    labels
                ),
                ordered.size
            )
            AiContextScope.SELECTION -> labels.scopeSelection(ordered.size)
        }

        return buildString {
            appendLine("# ${labels.docTitle} · 《$bookTitle》")
            appendLine()
            appendLine("> **${labels.fieldBook}：** $bookTitle")
            appendLine("> **${labels.fieldAuthor}：** $author")
            appendLine("> **${labels.fieldScope}：** $scopeLine")
            appendLine("> **${labels.fieldNotice}：** ${labels.notice}")
            appendLine()
            appendLine("---")

            var currentChapter: Int? = null
            var ordinal = 0
            ordered.forEach { note ->
                if (note.chapterIndex != currentChapter) {
                    currentChapter = note.chapterIndex
                    appendLine()
                    appendLine(
                        "## " + AiContextBlockComposer.resolveChapterTitle(
                            note.chapterIndex,
                            chapterTitles,
                            isRasterPages,
                            labels
                        )
                    )
                }
                ordinal += 1
                appendLine()
                appendLine("### $ordinal. ${AiContextBlockComposer.markKindLabel(note, labels)}")
                appendLine()
                appendBlockquote(note.selectedText, labels)

                val noteText = normalizeNewlines(note.note).trim()
                if (noteText.isNotEmpty()) {
                    appendLine()
                    appendLine("**${labels.labelMyNote}：** $noteText")
                }
                if (note.photos.isNotEmpty()) {
                    appendLine()
                    appendLine("**${labels.labelPhotos}：** ${labels.photoCount(note.photos.size)}")
                }
                val tags = note.tags.map { it.trim() }.filter { it.isNotEmpty() }
                if (tags.isNotEmpty()) {
                    appendLine()
                    appendLine("**${labels.labelTags}：** ${tags.joinToString("、")}")
                }
                appendLine()
                val chapterTitle = AiContextBlockComposer.resolveChapterTitle(
                    note.chapterIndex,
                    chapterTitles,
                    isRasterPages,
                    labels
                )
                appendLine("**${AiContextBlockComposer.citationLine(book, note, chapterTitle, labels)}**")
            }
            appendLine()
            appendLine("---")
            appendLine()
            appendLine("（${labels.endNotice}）")
        }.trimEnd() + "\n"
    }

    private fun StringBuilder.appendBlockquote(text: String, labels: AiContextBlockLabels) {
        val lines = normalizeNewlines(text)
            .lines()
            .map { it.trimEnd() }
            .dropWhile { it.isBlank() }
            .dropLastWhile { it.isBlank() }
        if (lines.isEmpty()) {
            appendLine("> ${labels.emptyExcerpt}")
            return
        }
        lines.forEach { line ->
            if (line.isBlank()) appendLine(">") else appendLine("> $line")
        }
    }

    private fun normalizeNewlines(text: String): String = text.replace("\r\n", "\n").replace('\r', '\n')
}
