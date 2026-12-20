package app.shufang.reader.ui.bookshelf

import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class BookshelfBookFiltersTest {
    @Test
    fun epubMobiIncludesEpubAndAllKindleBooks() {
        val books = BookFormat.entries.map { format -> book(format) }

        assertEquals(
            listOf(BookFormat.EPUB, BookFormat.MOBI, BookFormat.AZW, BookFormat.AZW3),
            books.filter(Book::isEpubMobi).map { it.format }
        )
    }

    private fun book(format: BookFormat) = Book(
        id = format.name,
        title = format.name,
        author = "Author",
        filePath = "/book.${format.name.lowercase()}",
        coverPath = null,
        format = format,
        lastReadTime = 0L,
        readingProgress = 0f,
        createdAt = 0L
    )
}
