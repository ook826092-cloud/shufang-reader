package app.shufang.reader.util.parser

import android.content.Context
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.util.BookFileAccess
import app.shufang.reader.util.epub.EpubPackageReader
import app.shufang.reader.util.epub.MobiFile
import app.shufang.reader.util.kindle.KindleEpubCache
import app.shufang.reader.util.kindle.KindleProbe
import app.shufang.reader.util.markdown.native.MarkdownNativeParser
import app.shufang.reader.util.word.WordEpubCache
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runInterruptible

/** Reads stored fields without opening a reader session or generating a library cover. */
internal suspend fun readEmbeddedBookMetadata(
    context: Context,
    location: String,
    format: BookFormat
): BookNameMetadata? = try {
    runInterruptible {
        when (format) {
            BookFormat.TXT -> {
                // Verify availability for existing books without reading or indexing the text.
                BookFileAccess.openInputStream(context, location).use { BookNameMetadata() }
            }
            BookFormat.EPUB -> BookFileAccess.openSeekable(context, location).use {
                EpubPackageReader.readMetadata(it.path)
            }
            BookFormat.CBZ -> CbzArchiveOpener.open(context, location).use {
                val info = it.comicInfo
                BookNameMetadata(info?.resolveTitle(""), info?.resolveAuthor(""))
            }
            BookFormat.PDF -> BookFileAccess.openSeekable(context, location).use { source ->
                val memory = MemoryUsageSetting.setupMixed(32L * 1024 * 1024).apply {
                    tempDir = context.cacheDir
                }
                PDDocument.load(File(source.path), memory).use { pdf ->
                    BookNameMetadata(pdf.documentInformation.title, pdf.documentInformation.author)
                }
            }
            BookFormat.MOBI, BookFormat.AZW, BookFormat.AZW3 -> readKindleMetadata(context, location)
            BookFormat.DOC, BookFormat.DOCX -> WordEpubCache.acquire(context, location, format.name.lowercase()).use {
                EpubPackageReader.readMetadata(it.file.absolutePath)
            }
            BookFormat.MARKDOWN -> {
                val source = File(location)
                require(source.isFile && source.length() <= 64L * 1024 * 1024)
                val metadata = MarkdownNativeParser.inspect(source.readText())
                BookNameMetadata(metadata.title, metadata.author)
            }
            BookFormat.FB2 -> BookFileAccess.openInputStream(context, location).use { input ->
                val book = Fb2Converter.parse(input)
                BookNameMetadata(book.title.takeIf(String::isNotBlank), book.author.takeIf(String::isNotBlank))
            }
        }
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
} catch (_: LinkageError) {
    null
}

private fun readKindleMetadata(context: Context, location: String): BookNameMetadata =
    BookFileAccess.openSeekable(context, location).use { source ->
        val probe = KindleProbe.read(File(source.path))
        if (probe.needsReconstruction) {
            KindleEpubCache.acquire(context, source.path).use { EpubPackageReader.readMetadata(it.file.absolutePath) }
        } else {
            MobiFile.open(source.path).use { mobi ->
                val header = mobi.header
                BookNameMetadata(header.titleOverride.ifBlank { header.fullName }, header.author)
            }
        }
    }
