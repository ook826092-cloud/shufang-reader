package app.shufang.reader.ui.home

import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeScreenLogicTest {
    private fun book(id: String, lastReadTime: Long) = Book(
        id = id,
        title = "书 $id",
        author = "作者",
        filePath = "/books/$id.epub",
        coverPath = null,
        format = BookFormat.EPUB,
        lastReadTime = lastReadTime,
        readingProgress = 0.25f,
        createdAt = 0L
    )

    @Test
    fun recentBooksDropUnreadEntriesAndKeepOrder() {
        val recent = listOf(book("a", 30L), book("b", 0L), book("c", 20L))
        assertEquals(listOf("a", "c"), homeRecentBooks(recent).map { it.id })
    }

    @Test
    fun recentBooksAreLimitedToTheShelfCap() {
        val recent = (1..20).map { book("b$it", 100L - it) }
        val shelf = homeRecentBooks(recent)
        assertEquals(HOME_RECENT_BOOKS_LIMIT, shelf.size)
        assertEquals("b1", shelf.first().id)
        assertEquals("b8", shelf.last().id)
    }

    @Test
    fun goalProgressIsZeroWithoutGoal() {
        assertEquals(0f, readingGoalProgress(todayReadingTime = 600_000L, dailyGoal = 0), 0.0001f)
        assertEquals(0f, readingGoalProgress(todayReadingTime = 600_000L, dailyGoal = -5), 0.0001f)
    }

    @Test
    fun goalProgressClampsToUnitRange() {
        assertEquals(0f, readingGoalProgress(todayReadingTime = 0L, dailyGoal = 30), 0.0001f)
        assertEquals(0.5f, readingGoalProgress(todayReadingTime = 15 * 60_000L, dailyGoal = 30), 0.0001f)
        assertEquals(1f, readingGoalProgress(todayReadingTime = 90 * 60_000L, dailyGoal = 30), 0.0001f)
    }

    @Test
    fun topBarCollapsesOnlyAfterLargeTitleScrollsOut() {
        assertFalse(shouldCollapseHomeTopBar(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 40, thresholdPx = 120f))
        assertFalse(shouldCollapseHomeTopBar(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 120, thresholdPx = 120f))
        assertTrue(shouldCollapseHomeTopBar(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 121, thresholdPx = 120f))
        assertTrue(shouldCollapseHomeTopBar(firstVisibleItemIndex = 1, firstVisibleItemScrollOffset = 0, thresholdPx = 120f))
        assertFalse(shouldCollapseHomeTopBar(firstVisibleItemIndex = 2, firstVisibleItemScrollOffset = 200, thresholdPx = 0f))
    }
}
