@file:Suppress("MagicNumber", "MaxLineLength", "LongMethod", "LongParameterList")

package app.shufang.reader.shufang.feature.toolbox

import app.shufang.reader.domain.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #41：AI 上下文块 Markdown 排版 —— 书名 / 作者 / 章节 / 原文摘录 / 笔记 / 标签 / 出处与边界。 */
class AiContextBlockFormatterTest {

    @Test
    fun bookScopeFormatsMetaChaptersExcerptsNotesTagsAndCitations() {
        val notes = listOf(
            testNote(2, chapterIndex = 1, start = 40, end = 52, selectedText = "第二章的高亮", createdAt = 20),
            testNote(
                id = 1,
                chapterIndex = 0,
                start = 12,
                end = 30,
                selectedText = "第一行\r\n第二行\n\n第三行",
                noteText = "核心一问",
                tags = listOf(" 科幻 ", "信仰", ""),
                progress = 0.24f,
                createdAt = 10
            ),
            testNote(3, chapterIndex = 0, start = 60, end = 70, selectedText = "同一章靠后的高亮", createdAt = 30)
        )

        val text = AiContextBlockFormatter.format(
            book = testBook(),
            scope = AiContextScope.BOOK,
            chapterIndex = null,
            notes = notes,
            chapterTitles = mapOf(0 to "第一章 真理祭坛", 1 to "第二章 走向祭坛"),
            isRasterPages = false,
            labels = testLabels
        )

        assertTrue(text.startsWith("# AI 上下文块 · 《朝闻道》\n"))
        assertTrue(text.contains("> **书名：** 朝闻道"))
        assertTrue(text.contains("> **作者：** 刘慈欣"))
        assertTrue(text.contains("> **范围：** 整本书 · 共 3 条"))
        assertTrue(text.contains("> **说明：** 以下内容由「随身书房」在本地整理"))
        assertTrue(text.contains("> 第一行\n> 第二行\n>\n> 第三行"))
        assertTrue(text.contains("**我的笔记：** 核心一问"))
        assertTrue(text.contains("**标签：** 科幻、信仰"))
        assertTrue(text.contains("**出处：《朝闻道》 · 刘慈欣 · 第一章 真理祭坛 · 位置 12–30 · 全书进度 24%**"))
        assertTrue(text.contains("**出处：《朝闻道》 · 刘慈欣 · 第二章 走向祭坛 · 位置 40–52**"))
        assertTrue(text.contains("### 1. 笔记"))
        assertTrue(text.contains("### 2. 高亮"))
        assertTrue(text.contains("### 3. 高亮"))

        val firstChapter = text.indexOf("## 第一章 真理祭坛")
        val secondChapter = text.indexOf("## 第二章 走向祭坛")
        assertTrue(firstChapter in 0 until secondChapter)
        val firstEntry = text.indexOf("第一行")
        val laterEntry = text.indexOf("同一章靠后的高亮")
        assertTrue(firstEntry in 0 until laterEntry)
        assertTrue(laterEntry < secondChapter)
        assertTrue(text.trimEnd().endsWith("（以上为 AI 上下文块的全部内容，纯本地生成。）"))
        assertEquals(1, Regex("^## 第一章 真理祭坛$", RegexOption.MULTILINE).findAll(text).count())
    }

    @Test
    fun chapterScopeUsesSelectedChapterTitleAndAuthorFallback() {
        val notes = listOf(testNote(1, chapterIndex = 1, start = 5, end = 9, selectedText = "章节摘录"))

        val text = AiContextBlockFormatter.format(
            book = testBook(author = "   "),
            scope = AiContextScope.CHAPTER,
            chapterIndex = 1,
            notes = notes,
            chapterTitles = mapOf(1 to "第二章 走向祭坛"),
            isRasterPages = false,
            labels = testLabels
        )

        assertTrue(text.contains("> **范围：** 当前章节 第二章 走向祭坛 · 共 1 条"))
        assertTrue(text.contains("> **作者：** 未知作者"))
        assertTrue(text.contains("**出处：《朝闻道》 · 未知作者 · 第二章 走向祭坛 · 位置 5–9**"))
        assertFalse(text.contains("全书进度"))
        assertFalse(text.contains("我的笔记"))
    }

    @Test
    fun selectionScopeReportsSelectedCountAndGroupsByChapter() {
        val notes = listOf(
            testNote(1, chapterIndex = 0, start = 2, end = 6, selectedText = "第一章摘录"),
            testNote(2, chapterIndex = 1, start = 3, end = 8, selectedText = "第二章摘录"),
            testNote(3, chapterIndex = 1, start = 9, end = 14, selectedText = "第二章摘录二")
        )

        val text = AiContextBlockFormatter.format(
            book = testBook(title = "书/名"),
            scope = AiContextScope.SELECTION,
            chapterIndex = null,
            notes = notes,
            chapterTitles = mapOf(0 to "开篇", 1 to "转折"),
            isRasterPages = false,
            labels = testLabels
        )

        assertTrue(text.contains("# AI 上下文块 · 《书/名》"))
        assertTrue(text.contains("> **范围：** 所选笔记与高亮 · 共 3 条"))
        assertTrue(text.contains("## 开篇"))
        assertTrue(text.contains("## 转折"))
        assertEquals(1, Regex("^## 转折$", RegexOption.MULTILINE).findAll(text).count())
        assertTrue(text.indexOf("## 开篇") < text.indexOf("## 转折"))
        assertTrue(text.indexOf("第二章摘录\n") < text.indexOf("第二章摘录二"))
    }

    @Test
    fun missingChapterTitleFallsBackToChapterOrPageLabels() {
        val rasterText = AiContextBlockFormatter.format(
            book = testBook(title = "  ", format = BookFormat.PDF),
            scope = AiContextScope.BOOK,
            chapterIndex = null,
            notes = listOf(testNote(1, chapterIndex = 3, start = 0, end = 0, selectedText = "扫描页摘录")),
            chapterTitles = emptyMap(),
            isRasterPages = true,
            labels = testLabels
        )

        assertTrue(rasterText.contains("# AI 上下文块 · 《未命名书籍》"))
        assertTrue(rasterText.contains("## 第 4 页"))
        assertTrue(rasterText.contains("**出处：《未命名书籍》 · 刘慈欣 · 第 4 页**"))
        assertFalse(rasterText.contains("位置"))
        assertFalse(rasterText.contains("全书进度"))

        val chapterText = AiContextBlockFormatter.format(
            book = testBook(title = "书"),
            scope = AiContextScope.BOOK,
            chapterIndex = null,
            notes = listOf(testNote(2, chapterIndex = 2, start = 10, end = 10, selectedText = "章节摘录")),
            chapterTitles = mapOf(2 to "   "),
            isRasterPages = false,
            labels = testLabels
        )

        assertTrue(chapterText.contains("## 第 3 章"))
        assertTrue(chapterText.contains("**出处：《书》 · 刘慈欣 · 第 3 章**"))
        assertFalse(chapterText.contains("位置"))
    }

    @Test
    fun markKindsPhotosAndEmptyExcerptAreRendered() {
        val notes = listOf(
            testNote(1, chapterIndex = 0, start = 0, end = 4, selectedText = "划线原文", type = "underline"),
            testNote(2, chapterIndex = 0, start = 5, end = 9, selectedText = "框选原文", type = "frame"),
            testNote(
                id = 3,
                chapterIndex = 0,
                start = 10,
                end = 14,
                selectedText = "",
                noteText = "带图笔记",
                photos = listOf("p1")
            ),
            testNote(4, chapterIndex = 0, start = 15, end = 19, selectedText = "带笔记的高亮", noteText = "解读")
        )

        val text = AiContextBlockFormatter.format(
            book = testBook(),
            scope = AiContextScope.BOOK,
            chapterIndex = null,
            notes = notes,
            chapterTitles = emptyMap(),
            isRasterPages = false,
            labels = testLabels
        )

        assertTrue(text.contains("### 1. 划线"))
        assertTrue(text.contains("### 2. 标注"))
        assertTrue(text.contains("### 3. 笔记"))
        assertTrue(text.contains("### 4. 笔记"))
        assertTrue(text.contains("> 划线原文"))
        assertTrue(text.contains("> 框选原文"))
        assertTrue(text.contains("> （无摘录文字）"))
        assertTrue(text.contains("**我的笔记：** 带图笔记"))
        assertTrue(text.contains("**照片：** 1 张"))
        assertTrue(text.contains("> 带笔记的高亮"))
        assertTrue(text.contains("**我的笔记：** 解读"))
    }

    @Test
    fun emptyNotesAndInkStrokesProduceBlankDocument() {
        assertEquals(
            "",
            AiContextBlockFormatter.format(
                book = testBook(),
                scope = AiContextScope.BOOK,
                chapterIndex = null,
                notes = emptyList(),
                chapterTitles = emptyMap(),
                isRasterPages = false,
                labels = testLabels
            )
        )
        val inkOnly = listOf(testNote(9, chapterIndex = 0, selectedText = "墨迹", type = "pdf_ink_stroke"))
        assertEquals(
            "",
            AiContextBlockFormatter.format(
                book = testBook(),
                scope = AiContextScope.BOOK,
                chapterIndex = null,
                notes = inkOnly,
                chapterTitles = emptyMap(),
                isRasterPages = false,
                labels = testLabels
            )
        )
    }

    @Test
    fun progressIsClampedToWholePercentAndOutOfRangeValuesAreIgnored() {
        val text = AiContextBlockFormatter.format(
            book = testBook(),
            scope = AiContextScope.BOOK,
            chapterIndex = null,
            notes = listOf(
                testNote(1, start = 0, end = 2, selectedText = "满格", progress = 1f),
                testNote(2, start = 3, end = 5, selectedText = "越界", progress = 1.5f)
            ),
            chapterTitles = emptyMap(),
            isRasterPages = false,
            labels = testLabels
        )

        assertTrue(text.contains("全书进度 100%"))
        assertFalse(text.contains("全书进度 150%"))
        assertEquals(1, Regex("全书进度").findAll(text).count())
    }
}
