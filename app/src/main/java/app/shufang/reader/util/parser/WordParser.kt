package app.shufang.reader.util.parser

import android.content.Context
import app.shufang.reader.util.BookFileAccess
import app.shufang.reader.util.cache.ReaderMirrorLease
import app.shufang.reader.util.epub.BookRenderSource
import app.shufang.reader.util.epub.BookSearchSource
import app.shufang.reader.util.word.WordEpubCache
import app.shufang.reader.util.word.WordException
import app.shufang.reader.util.word.userMessage
import java.io.IOException

internal class WordParser(
    private val context: Context,
    private val extension: String,
    internal val epubParser: EpubParser = EpubParser(context)
) : BookParser by epubParser, BookRenderSource by epubParser, BookSearchSource by epubParser {
    private var publication: ReaderMirrorLease? = null

    override fun parse(filePath: String): BookContent {
        close()
        try {
            val lease = WordEpubCache.acquire(context, filePath, extension)
            publication = lease
            val content = epubParser.parse(lease.file.absolutePath)
            if (content.title != lease.file.nameWithoutExtension) return content
            val title = BookFileAccess.displayName(context, filePath)?.substringBeforeLast('.').orEmpty()
            return content.copy(title = title)
        } catch (error: Throwable) {
            close()
            if (error is WordException) throw IOException(error.userMessage(context), error)
            throw error
        }
    }

    // Word has no book-cover field. The bookshelf uses its normal generated or catalog cover.
    override fun extractCoverPath(filePath: String): String? = null

    override fun close() {
        try {
            epubParser.close()
        } finally {
            publication?.close()
            publication = null
        }
    }
}
