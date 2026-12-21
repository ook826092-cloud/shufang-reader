@file:Suppress("MagicNumber", "MaxLineLength", "LongMethod")

package app.shufang.reader.shufang.feature.toolbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #41：AI 上下文块筛选 / 排序 / 章节标题回退 / 出处拼装纯逻辑单测。 */
class AiContextBlockComposerTest {

    @Test
    fun buildBookOptionsSkipsHiddenBooksAndPutsAnnotatedBooksFirst() {
        val books = listOf(
            testBook(id = "b1", title = "乙", createdAt = 1L),
            testBook(id = "b2", title = "甲", createdAt = 2L),
            testBook(id = "b3", title = "隐藏", hidden = true, createdAt = 3L),
            testBook(id = "b4", title = "丙", createdAt = 4L),
            testBook(id = "b5", title = "丁", createdAt = 5L)
        )
        val notes = listOf(
            testNote(1, bookId = "b4", createdAt = 100L),
            testNote(2, bookId = "b4", createdAt = 300L),
            testNote(3, bookId = "b2", createdAt = 200L),
            testNote(4, bookId = "b3", createdAt = 400L),
            testNote(5, bookId = "b4", type = "pdf_ink_stroke", createdAt = 500L)
        )

        val options = AiContextBlockComposer.buildBookOptions(books, notes)

        assertEquals(listOf("b4", "b2", "b5", "b1"), options.map { it.book.id })
        assertEquals(2, options[0].noteCount)
        assertEquals(300L, options[0].latestNoteAt)
        assertEquals(1, options[1].noteCount)
        assertEquals(0, options[2].noteCount)
        assertEquals(Long.MIN_VALUE, options[2].latestNoteAt)
        assertFalse(options.any { it.book.id == "b3" })
    }

    @Test
    fun selectNotesForBookScopeOrdersByChapterPositionAndDropsInk() {
        val notes = listOf(
            testNote(1, chapterIndex = 1, start = 5, end = 9, createdAt = 10L),
            testNote(2, chapterIndex = 0, start = 30, end = 40, createdAt = 20L),
            testNote(3, chapterIndex = 0, start = 10, end = 20, createdAt = 30L),
            testNote(4, chapterIndex = 0, start = 10, end = 12, type = "pdf_ink_stroke", createdAt = 5L)
        )

        val selected = AiContextBlockComposer.selectNotes(
            notes = notes,
            scope = AiContextScope.BOOK,
            chapterIndex = null,
            selectedNoteIds = emptySet()
        )

        assertEquals(listOf(3L, 2L, 1L), selected.map { it.id })
    }

    @Test
    fun selectNotesForChapterScopeOnlyKeepsThatChapter() {
        val notes = listOf(
            testNote(1, chapterIndex = 0),
            testNote(2, chapterIndex = 2),
            testNote(3, chapterIndex = 2, start = 8)
        )

        val selected = AiContextBlockComposer.selectNotes(
            notes = notes,
            scope = AiContextScope.CHAPTER,
            chapterIndex = 2,
            selectedNoteIds = setOf(1L)
        )

        assertEquals(listOf(2L, 3L), selected.map { it.id })
        assertTrue(
            AiContextBlockComposer.selectNotes(
                notes = notes,
                scope = AiContextScope.CHAPTER,
                chapterIndex = null,
                selectedNoteIds = emptySet()
            ).isEmpty()
        )
    }

    @Test
    fun selectNotesForSelectionScopeKeepsChosenIdsAndIgnoresUnknown() {
        val notes = listOf(
            testNote(1, chapterIndex = 0),
            testNote(2, chapterIndex = 0, start = 8),
            testNote(3, chapterIndex = 1)
        )

        val selected = AiContextBlockComposer.selectNotes(
            notes = notes,
            scope = AiContextScope.SELECTION,
            chapterIndex = 0,
            selectedNoteIds = setOf(3L, 1L, 999L)
        )

        assertEquals(listOf(1L, 3L), selected.map { it.id })
    }

    @Test
    fun buildChapterOptionsSortsChaptersAndResolvesFallbackTitles() {
        val notes = listOf(
            testNote(1, chapterIndex = 2, start = 0),
            testNote(2, chapterIndex = 0, start = 5),
            testNote(3, chapterIndex = 2, start = 12),
            testNote(4, chapterIndex = 1, type = "pdf_ink_stroke")
        )

        val options = AiContextBlockComposer.buildChapterOptions(
            notes = notes,
            chapterTitles = mapOf(0 to " 第一章 ", 2 to "   "),
            isRasterPages = false,
            labels = testLabels
        )

        assertEquals(listOf(0, 2), options.map { it.chapterIndex })
        assertEquals("第一章", options[0].title)
        assertEquals(1, options[0].count)
        assertEquals("第 3 章", options[1].title)
        assertEquals(2, options[1].count)
    }

    @Test
    fun resolveChapterTitleUsesPageLabelForRasterFormats() {
        assertEquals(
            "第 4 页",
            AiContextBlockComposer.resolveChapterTitle(3, emptyMap(), true, testLabels)
        )
        assertEquals(
            "第 4 章",
            AiContextBlockComposer.resolveChapterTitle(3, emptyMap(), false, testLabels)
        )
        assertEquals(
            "序章",
            AiContextBlockComposer.resolveChapterTitle(3, mapOf(3 to " 序章 "), true, testLabels)
        )
        assertEquals(
            "第 1 章",
            AiContextBlockComposer.resolveChapterTitle(-5, emptyMap(), false, testLabels)
        )
    }

    @Test
    fun markKindLabelFollowsNoteFlagsAndType() {
        assertEquals(
            "高亮",
            AiContextBlockComposer.markKindLabel(testNote(1), testLabels)
        )
        assertEquals(
            "划线",
            AiContextBlockComposer.markKindLabel(testNote(2, type = "underline"), testLabels)
        )
        assertEquals(
            "笔记",
            AiContextBlockComposer.markKindLabel(testNote(3, noteText = "想法"), testLabels)
        )
        assertEquals(
            "笔记",
            AiContextBlockComposer.markKindLabel(testNote(4, photos = listOf("p1")), testLabels)
        )
        assertEquals(
            "标注",
            AiContextBlockComposer.markKindLabel(testNote(5, type = "frame"), testLabels)
        )
        assertEquals(
            "笔记",
            AiContextBlockComposer.markKindLabel(testNote(6, type = "frame", noteText = "框选笔记"), testLabels)
        )
    }

    @Test
    fun citationLineIncludesOnlyAvailableFields() {
        val book = testBook(title = "朝闻道", author = "刘慈欣")
        val full = AiContextBlockComposer.citationLine(
            book = book,
            note = testNote(1, start = 12, end = 30, progress = 0.24f),
            chapterTitle = "第一章 真理祭坛",
            labels = testLabels
        )
        assertEquals(
            "出处：《朝闻道》 · 刘慈欣 · 第一章 真理祭坛 · 位置 12–30 · 全书进度 24%",
            full
        )

        val minimal = AiContextBlockComposer.citationLine(
            book = testBook(title = "", author = ""),
            note = testNote(2, start = 5, end = 5, progress = null),
            chapterTitle = "第 1 章",
            labels = testLabels
        )
        assertEquals("出处：《未命名书籍》 · 未知作者 · 第 1 章", minimal)

        val negativeProgress = AiContextBlockComposer.citationLine(
            book = book,
            note = testNote(3, start = 0, end = 2, progress = -0.1f),
            chapterTitle = "第 1 章",
            labels = testLabels
        )
        assertEquals("出处：《朝闻道》 · 刘慈欣 · 第 1 章 · 位置 0–2", negativeProgress)
    }
}
