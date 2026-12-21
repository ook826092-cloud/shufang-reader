package app.shufang.reader.ui.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookshelfFilterCodecTest {
    @Test fun `every filter survives being stored and read back`() {
        val filters = listOf(
            BookshelfFilter.All, BookshelfFilter.EpubMobi, BookshelfFilter.Pdf, BookshelfFilter.Markdown,
            BookshelfFilter.Txt, BookshelfFilter.Comic, BookshelfFilter.Favorites, BookshelfFilter.Tag("tag-1")
        )
        filters.forEach { assertEquals(it, BookshelfFilter.decode(it.encode())) }
    }

    @Test fun `unknown or empty values fall back to all books`() {
        assertEquals(BookshelfFilter.All, BookshelfFilter.decode(null))
        assertEquals(BookshelfFilter.All, BookshelfFilter.decode(""))
        assertEquals(BookshelfFilter.All, BookshelfFilter.decode("something-new"))
        assertEquals(BookshelfFilter.All, BookshelfFilter.decode("tag:"))
    }
}
