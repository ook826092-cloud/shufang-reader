package app.shufang.reader.shufang.feature.bundled

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.domain.repository.BookRepository
import app.shufang.reader.util.AuthorizedStorageManager
import app.shufang.reader.util.FileUtils
import app.shufang.reader.util.parser.BookParserFactory
import app.shufang.reader.util.parser.readEmbeddedBookMetadata
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 随应用内置的两本原创纯简体中文样书（零上游预置内容）。
 * 资源位于 `app/src/main/assets/bundled_books/`，索引固定，安装后不随网络更新。
 */
internal enum class BundledBook(
    val id: String,
    val assetPath: String,
    val libraryFileName: String,
    @StringRes val fallbackTitle: Int
) {
    SHUFANG_GUIDE(
        id = "bundled-shufang-guide-v1",
        assetPath = "bundled_books/shufang_guide.epub",
        libraryFileName = "shufang_guide.epub",
        fallbackTitle = R.string.bundled_book_guide_title
    ),
    XU_MINGYUAN(
        id = "bundled-xumingyuan-v1",
        assetPath = "bundled_books/xumingyuan.epub",
        libraryFileName = "xumingyuan.epub",
        fallbackTitle = R.string.bundled_book_xumingyuan_title
    )
}

/**
 * 首次安装时把内置样书复制进应用书库并写入 Room，做到离线可读。
 *
 * 播种状态按书 ID 记在 [DataStoreManager.bundledBooksSeededIds]：
 * - 每本书成功入库一次就记下 ID，之后即使被用户删除也绝不复活；
 * - 复制或入库失败不会记下 ID，下次进程启动自动重试；
 * - 书库里已存在同 ID 的记录（例如手动恢复备份）时直接跳过，不覆盖阅读进度。
 */
@Singleton
class BundledBooksInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bookRepository: BookRepository,
    private val dataStoreManager: DataStoreManager
) {
    private val mutex = Mutex()
    private val storage = AuthorizedStorageManager()

    suspend fun installMissing() = mutex.withLock {
        val seeded = dataStoreManager.bundledBooksSeededIds.first()
        BundledBook.entries.forEach { definition ->
            if (definition.id in seeded) return@forEach
            val installed = withContext(Dispatchers.IO) { install(definition) }
            if (installed) dataStoreManager.markBundledBookSeeded(definition.id)
        }
    }

    private suspend fun install(definition: BundledBook): Boolean {
        if (runCatching { bookRepository.getBookById(definition.id) }.getOrNull() != null) return true
        var copiedFile: File? = null
        var coverPath: String? = null
        return try {
            val libraryFile = copyAssetToLibrary(definition)
            copiedFile = libraryFile
            val location = libraryFile.absolutePath
            val metadata = readEmbeddedBookMetadata(context, location, BookFormat.EPUB)
            val title = metadata?.title?.takeIf { it.isNotBlank() }
                ?: context.getString(definition.fallbackTitle)
            val author = metadata?.author?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.bundled_book_author)
            coverPath = extractCoverPath(location)
            val now = System.currentTimeMillis()
            val seededAt = now - definition.ordinal
            bookRepository.insertBook(
                Book(
                    id = definition.id,
                    title = title,
                    author = author,
                    filePath = location,
                    coverPath = coverPath,
                    format = BookFormat.EPUB,
                    lastReadTime = seededAt,
                    readingProgress = 0f,
                    createdAt = seededAt,
                    sourceUri = null,
                    sourceDocumentKey = SOURCE_KEY_PREFIX + definition.id,
                    sourceSha256 = runCatching { storage.sha256(context, location) }.getOrNull(),
                    sourceDisplayName = definition.libraryFileName,
                    sourceLastModified = 0L,
                    isMissing = false
                )
            )
            true
        } catch (cancelled: CancellationException) {
            cleanup(definition, copiedFile, coverPath)
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Failed to install bundled book ${definition.id}", error)
            withContext(NonCancellable) { cleanup(definition, copiedFile, coverPath) }
            false
        }
    }

    private fun cleanup(definition: BundledBook, copiedFile: File?, coverPath: String?) {
        if (copiedFile != null) {
            runCatching { FileUtils.deleteAppManagedBookFile(context, copiedFile.absolutePath) }
                .onFailure { Log.w(TAG, "Failed to clean ${definition.id} file", it) }
        }
        if (coverPath != null) {
            runCatching { FileUtils.deleteAppOwnedFile(context, coverPath) }
                .onFailure { Log.w(TAG, "Failed to clean ${definition.id} cover", it) }
        }
    }

    private fun copyAssetToLibrary(definition: BundledBook): File {
        val booksDir = FileUtils.getBooksDirectory(context)
        val destination = uniqueDestination(booksDir, definition.libraryFileName)
        try {
            context.assets.open(definition.assetPath).use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
        } catch (error: Exception) {
            destination.delete()
            throw error
        }
        return destination
    }

    private fun uniqueDestination(directory: File, fileName: String): File {
        val requested = File(directory, fileName)
        if (!requested.exists()) return requested
        val base = fileName.substringBeforeLast('.', fileName)
        val extension = fileName.substringAfterLast('.', "")
        return generateSequence(2) { it + 1 }
            .map { index ->
                File(directory, if (extension.isBlank()) "$base ($index)" else "$base ($index).$extension")
            }
            .first { !it.exists() }
    }

    private fun extractCoverPath(location: String): String? {
        val parser = BookParserFactory.createParser(BookFormat.EPUB, context)
        return try {
            parser.extractCoverPath(location)
        } catch (error: Exception) {
            Log.w(TAG, "Failed to extract bundled book cover", error)
            null
        } finally {
            runCatching { parser.close() }
        }
    }

    private companion object {
        const val TAG = "BundledBooksInstaller"
        const val SOURCE_KEY_PREFIX = "bundled:"
    }
}
