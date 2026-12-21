package app.shufang.reader.ui.bookshelf

import app.shufang.reader.domain.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookDetailsStatsTest {
    @Test
    fun countsChineseCharactersIndividually() {
        assertEquals(4, countWords("随身书房"))
        assertEquals(0, countWords("，。！？ \n\t"))
    }

    @Test
    fun countsLatinWordsAsRuns() {
        assertEquals(3, countWords("hello, world! again"))
        assertEquals(0, countWords("   "))
        assertEquals(2, countWords("dont stop"))
    }

    @Test
    fun countsMixedChineseAndEnglish() {
        // 阅读(2) + Kotlin(1) + 和(1) + Jetpack(1) + Compose(1) = 6
        assertEquals(6, countWords("阅读 Kotlin 和 Jetpack Compose"))
    }

    @Test
    fun estimatesRemainingMinutesFromProgress() {
        // 400 chars/min, 1000 words, 0% progress = 2.5 → 3 minutes
        assertEquals(3, estimateRemainingReadingMinutes(1_000, 0f))
        assertEquals(2, estimateRemainingReadingMinutes(1_000, 0.5f))
        assertEquals(0, estimateRemainingReadingMinutes(1_000, 1f))
        assertEquals(0, estimateRemainingReadingMinutes(0, 0.3f))
    }

    @Test
    fun estimateIsRobustToInvalidProgress() {
        assertEquals(1, estimateRemainingReadingMinutes(800, 0.5f))
        // Invalid progress is treated as 0% (full book remaining) instead of propagating NaN.
        assertEquals(2, estimateRemainingReadingMinutes(800, Float.NaN))
        assertTrue(estimateRemainingReadingMinutes(800, 2f) == 0)
    }

    @Test
    fun displaysMarkdownAsMdAndKeepsOtherFormats() {
        assertEquals("MD", displayBookFormat(BookFormat.MARKDOWN))
        assertEquals("EPUB", displayBookFormat(BookFormat.EPUB))
        assertEquals("PDF", displayBookFormat(BookFormat.PDF))
        assertEquals("FB2", displayBookFormat(BookFormat.FB2))
    }
}
