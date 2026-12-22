@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.pageflip

import java.io.File
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** M3 第三枪：页面墙空状态 / 骨架占位 / 排序 / 当前页高亮 / 定位回调。 */
class PageFlipGridStateTest {
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "shufang-pageflip-grid-${UUID.randomUUID()}")
        tempDir.mkdirs()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun entry(
        page: Int,
        title: String = "第${page + 1}章",
        thumb: String? = null,
        updated: Long = page.toLong()
    ): PageFlipEntry = PageFlipEntry(page, title, "cfi-$page", page * 100, thumb, updated)

    @Test
    fun emptyEntriesAndZeroPagesYieldEmptyState() {
        assertTrue(buildPageFlipCells(emptyList(), totalPages = 0, currentPageIndex = 0).isEmpty())
        assertTrue(buildPageFlipCells(emptyList(), totalPages = -3, currentPageIndex = 0).isEmpty())
    }

    @Test
    fun unvisitedPagesBecomeSkeletonPlaceholdersWithPageNumbers() {
        val cells = buildPageFlipCells(
            entries = listOf(entry(0, title = "序章")),
            totalPages = 3,
            currentPageIndex = 0,
            hasThumbnail = { false }
        )
        assertEquals(listOf(0, 1, 2), cells.map { it.pageIndex })
        assertEquals(listOf(1, 2, 3), cells.map { it.pageNumber })
        assertTrue(cells[0].isCurrent)
        assertTrue(cells[0].isPlaceholder)
        assertEquals("序章", cells[0].chapterTitle)
        assertTrue(cells[1].isPlaceholder)
        assertNull(cells[1].chapterTitle)
        assertNull(cells[1].thumbnailPath)
        assertEquals(1, cells[1].entry.pageIndex)
        assertNull(cells[1].entry.locator)
        assertTrue(cells[0].isNavigable)
        assertFalse(cells[1].isNavigable)
        assertFalse(cells[2].isNavigable)
    }

    @Test
    fun existingThumbnailTurnsPlaceholderOffAndMissingFileStaysPlaceholder() {
        val goodFile = File(tempDir, "0.webp").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val missingPath = File(tempDir, "missing.webp").absolutePath
        val emptyFile = File(tempDir, "empty.webp").apply { writeBytes(ByteArray(0)) }
        val cells = buildPageFlipCells(
            entries = listOf(
                entry(0, title = "有图", thumb = goodFile.absolutePath),
                entry(1, title = "丢图", thumb = missingPath),
                entry(2, title = "空图", thumb = emptyFile.absolutePath)
            ),
            totalPages = 3,
            currentPageIndex = 1
        )
        assertFalse(cells[0].isPlaceholder)
        assertEquals(goodFile.absolutePath, cells[0].thumbnailPath)
        assertTrue(cells[1].isPlaceholder)
        assertNull(cells[1].thumbnailPath)
        assertEquals("丢图", cells[1].chapterTitle)
        assertTrue(cells[1].isCurrent)
        assertFalse(cells[0].isCurrent)
        assertTrue(cells[2].isPlaceholder)
        assertEquals("空图", cells[2].chapterTitle)
    }

    @Test
    fun sortsOutOfOrderEntriesAndKeepsNewestDuplicate() {
        val cells = buildPageFlipCells(
            entries = listOf(
                entry(2, title = "后页", updated = 20L),
                entry(0, title = "第零页", updated = 10L),
                entry(2, title = "后页·新", updated = 30L),
                entry(5, title = "末页", updated = 40L)
            ),
            totalPages = 0,
            currentPageIndex = 2,
            hasThumbnail = { false }
        )
        assertEquals(listOf(0, 1, 2, 3, 4, 5), cells.map { it.pageIndex })
        assertEquals("后页·新", cells[2].chapterTitle)
        assertTrue(cells[2].isCurrent)
        assertEquals("末页", cells[5].chapterTitle)
    }

    @Test
    fun presenterReportsSelectedEntryThenDismisses() {
        var selected: PageFlipEntry? = null
        var dismissed = 0
        val presenter = PageFlipGridPresenter(
            onSelectPage = { selected = it },
            onDismiss = { dismissed += 1 }
        )
        val cells = buildPageFlipCells(
            listOf(entry(4, title = "第五章")),
            totalPages = 6,
            currentPageIndex = 0,
            hasThumbnail = { false }
        )
        presenter.onCellClicked(cells[4])
        assertNotNull(selected)
        assertEquals(4, selected?.pageIndex)
        assertEquals("第五章", selected?.chapterTitle)
        assertEquals("cfi-4", selected?.locator)
        assertEquals(400, selected?.charOffset)
        assertEquals(1, dismissed)

        // 未访问骨架页（locator=null）不得回调跳页，也不得虚假关闭总览面板
        selected = null
        presenter.onCellClicked(cells[1])
        assertNull(selected)
        assertEquals(1, dismissed)
    }

    @Test
    fun blankLocatorIsNotNavigableEvenWhenThumbnailExists() {
        val cells = buildPageFlipCells(
            entries = listOf(
                PageFlipEntry(0, "空定位", "  ", 0, null, 1L),
                PageFlipEntry(1, "可定位", "{\"chapter\":0,\"page\":1}", 0, null, 2L)
            ),
            totalPages = 2,
            currentPageIndex = 0,
            hasThumbnail = { false }
        )
        assertFalse(cells[0].isNavigable)
        assertTrue(cells[1].isNavigable)
        var dismissed = 0
        val presenter = PageFlipGridPresenter(onSelectPage = {}, onDismiss = { dismissed += 1 })
        presenter.onCellClicked(cells[0])
        assertEquals(0, dismissed)
        presenter.onCellClicked(cells[1])
        assertEquals(1, dismissed)
    }

    @Test
    fun accentUsesAppleBlueWithDarkHighContrastVariant() {
        assertEquals(0xFF007AFFL, pageFlipAccentArgb(isDark = false))
        assertEquals(0xFF0A84FFL, pageFlipAccentArgb(isDark = true))
    }
}
