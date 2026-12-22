package app.shufang.reader.pdfconversion

import android.content.Context
import app.shufang.reader.domain.model.Book
import app.shufang.reader.util.FileUtils
import java.io.File

object PdfConversionContract {
    const val KEY_SOURCE_BOOK_ID = "source_book_id"
    const val KEY_REPLACE_EXISTING = "replace_existing"
    const val KEY_ENGINE = "engine"
    const val KEY_CURRENT_PAGE = "current_page"
    const val KEY_TOTAL_PAGES = "total_pages"
    const val KEY_PROGRESS = "progress"
    const val KEY_CONVERTED_BOOK_ID = "converted_book_id"
    const val KEY_TEXT_PAGES = "text_pages"
    const val KEY_IMAGE_COUNT = "image_count"
    const val KEY_TABLE_COUNT = "table_count"
    const val KEY_TOC_COUNT = "toc_count"
    const val KEY_LOW_CONFIDENCE = "low_confidence"
    const val KEY_ERROR_CODE = "error_code"

    const val ERROR_NO_TEXT = "no_text"
    const val ERROR_ENCRYPTED = "encrypted"
    const val ERROR_FILE_MISSING = "file_missing"
    const val ERROR_STORAGE = "storage"
    const val ERROR_UNKNOWN = "unknown"

    private const val CONVERTED_ID_SUFFIX = "__pdf_parsed"
    private const val CONVERTED_DIRECTORY = "converted_pdf"

    fun convertedBookId(sourceBookId: String): String = sourceBookId + CONVERTED_ID_SUFFIX

    fun isConvertedBookId(bookId: String): Boolean = bookId.endsWith(CONVERTED_ID_SUFFIX)

    /** Original PDF book id for a reflowed book id, or null when [bookId] is not a reflowed book. */
    fun sourcePdfBookId(bookId: String): String? =
        if (isConvertedBookId(bookId)) bookId.removeSuffix(CONVERTED_ID_SUFFIX).takeIf { it.isNotEmpty() } else null

    fun uniqueWorkName(sourceBookId: String): String = "pdf_text_conversion_$sourceBookId"

    fun progressNotificationId(sourceBookId: String): Int {
        return 12_000 + positiveHash(sourceBookId) % 10_000
    }

    fun resultNotificationId(sourceBookId: String): Int {
        return 22_000 + positiveHash(sourceBookId) % 10_000
    }

    fun outputFile(context: Context, sourceBookId: String): File {
        val directory = File(FileUtils.getBooksDirectory(context), CONVERTED_DIRECTORY).apply { mkdirs() }
        return File(directory, "${safeFilePart(sourceBookId)}.epub")
    }

    fun temporaryFile(context: Context, sourceBookId: String): File {
        return File(outputFile(context, sourceBookId).absolutePath + ".tmp")
    }

    fun isManagedConvertedFile(context: Context, file: File): Boolean {
        val directory = File(FileUtils.getBooksDirectory(context), CONVERTED_DIRECTORY)
        return runCatching { file.canonicalFile.parentFile == directory.canonicalFile }.getOrDefault(false)
    }

    fun backupFile(context: Context, sourceBookId: String): File {
        return File(outputFile(context, sourceBookId).absolutePath + ".bak")
    }

    fun isConvertedBook(context: Context, book: Book): Boolean {
        if (!book.id.endsWith(CONVERTED_ID_SUFFIX)) return false
        val convertedDirectory = File(FileUtils.getBooksDirectory(context), CONVERTED_DIRECTORY)
        return runCatching {
            File(book.filePath).canonicalFile.parentFile == convertedDirectory.canonicalFile
        }.getOrDefault(false)
    }

    private fun safeFilePart(value: String): String {
        return value.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    private fun positiveHash(value: String): Int = value.hashCode() and Int.MAX_VALUE
}

enum class PdfConversionEngine(val key: String) {
    LOCAL("local")
}

sealed interface PdfConversionState {
    data object Idle : PdfConversionState

    data class Running(
        val currentPage: Int,
        val totalPages: Int,
        val progress: Int
    ) : PdfConversionState

    data class Succeeded(
        val bookId: String,
        val textPages: Int,
        val totalPages: Int,
        val imageCount: Int = 0,
        val tableCount: Int = 0,
        val tocCount: Int = 0,
        val lowConfidence: Boolean = false
    ) : PdfConversionState

    data class Failed(val errorCode: String) : PdfConversionState
    data object Cancelled : PdfConversionState
}
