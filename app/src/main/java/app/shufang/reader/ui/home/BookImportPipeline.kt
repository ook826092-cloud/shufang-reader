package app.shufang.reader.ui.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.domain.model.FolderNameValidator
import app.shufang.reader.domain.repository.BookRepository
import app.shufang.reader.domain.repository.FolderRepository
import app.shufang.reader.shufang.feature.pwa.PackageImportResult
import app.shufang.reader.shufang.feature.pwa.PackageImportRouter
import app.shufang.reader.shufang.feature.pwa.PwaZipKind
import app.shufang.reader.shufang.feature.pwa.containsLocalImages
import app.shufang.reader.shufang.feature.pwa.packageImportError
import app.shufang.reader.util.AuthorizedStorageManager
import app.shufang.reader.util.FileUtils
import app.shufang.reader.util.markdown.MarkdownEnginePolicy
import app.shufang.reader.util.markdown.MarkdownSnapshotStore
import app.shufang.reader.util.markdown.MarkdownZipPackage
import app.shufang.reader.util.parser.BookFilenameMetadata
import app.shufang.reader.util.parser.BookNameMetadata
import app.shufang.reader.util.parser.BookParserFactory
import app.shufang.reader.util.parser.readEmbeddedBookMetadata
import app.shufang.reader.util.word.WordEpubCache
import app.shufang.reader.util.word.WordException
import app.shufang.reader.util.word.userMessage
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The one place that turns documents into library books: duplicate detection, copying or
 * referencing the file, cover extraction, the database insert and folder placement.
 * Callers run it off the main thread.
 */
@Singleton
class BookImportPipeline @Inject constructor(
    private val bookRepository: BookRepository,
    private val folderRepository: FolderRepository,
    private val authorizedStorageManager: AuthorizedStorageManager
) {
    private val importMutex = Mutex()
    data class Document(
        val uri: Uri,
        val name: String,
        val sourceDirectoryUri: String? = null,
        val sourceDirectoryName: String? = null,
        val sourceRelativeDirectory: String? = null,
        val sourceDirectoryDocumentUri: String? = null,
        val sourceDocumentKey: String? = null,
        val sourceLastModified: Long = 0L,
        val sourceSize: Long = 0L,
        val sourceDirectoryBindings: List<FolderRepository.StorageBinding> = emptyList(),
        /** A downloaded file in app-private storage; moved instead of copied into the library. */
        val localFile: File? = null,
        /** False for transient sources (remote downloads) whose URI must not be kept. */
        val persistSourceUri: Boolean = true,
        val titleOverride: String? = null,
        val authorOverride: String? = null,
        /** App-private cover snapshot used when the file itself has no extractable cover. */
        val fallbackCoverPath: String? = null,
        /** The original download name when a destination adds a collision suffix. */
        val metadataFileName: String = name,
        /** Main Markdown entry inside a `.zip` package when the user picked one explicitly. */
        val markdownZipEntry: String? = null,
        /** 编辑器附件资源目录：当 SAF 源旁拿不到相对图片时用于补齐 Markdown 快照资源。 */
        val assetSourceDirectory: File? = null
    )

    enum class Status { IMPORTED, DUPLICATE, UNSUPPORTED, FAILED }

    data class Outcome(
        val document: Document,
        val status: Status,
        val bookId: String? = null,
        val failureMessage: String? = null,
        /** 导入的是网页迷你应用 / Markdown 图文包时的安装结果（不入书库，归属迷你应用页）。 */
        val packageResult: PackageImportResult? = null
    )

    data class Result(val outcomes: List<Outcome>) {
        val imported: Int get() = outcomes.count { it.status == Status.IMPORTED }
        val skipped: Int get() = outcomes.count { it.status == Status.DUPLICATE || it.status == Status.UNSUPPORTED }
        val failed: Int get() = outcomes.count { it.status == Status.FAILED }
    }

    suspend fun import(
        context: Context,
        documents: List<Document>,
        copyIntoApp: Boolean,
        targetFolderId: String?,
        groupByAuthorizedSource: Boolean,
        inheritHighlightSwitches: Boolean = false
    ): Result = importMutex.withLock {
        val outcomes = mutableListOf<Outcome>()
        var knownBooks = bookRepository.getAllBooks().first()
        var missingHashesChecked = false
        documents.forEach { document ->
            currentCoroutineContext().ensureActive()
            val extension = FileUtils.getFileExtension(document.name)
            val directFormat = BookFormat.fromExtension(extension)?.takeIf { extension in BookFormat.importExtensions }
            if (directFormat == null) {
                val packageOutcome = importPackagedApp(context, document, extension)
                if (packageOutcome != null) {
                    outcomes += packageOutcome
                    return@forEach
                }
            }
            var zipFormat: BookFormat? = null
            var zipEntry: String? = document.markdownZipEntry
            if (directFormat == null && MarkdownZipPackage.isZipName(document.name)) {
                val location = document.localFile?.absolutePath ?: document.uri.toString()
                val inspection = withContext(Dispatchers.IO) { MarkdownZipPackage.inspect(context, location) }
                if (inspection.isMarkdownZip) {
                    val chosen = zipEntry?.let {
                        MarkdownEnginePolicy.normalizeSnapshotPath(it, requireImageExtension = false)
                    } ?: inspection.preferredEntry
                    if (chosen == null) {
                        val names = inspection.candidates.take(6).joinToString("、") { it.entryName }
                        outcomes += Outcome(
                            document, Status.FAILED,
                            failureMessage = "ZIP 内有多个 Markdown 文件（$names），请选择主入口"
                        )
                        return@forEach
                    }
                    zipFormat = BookFormat.MARKDOWN
                    zipEntry = chosen
                }
            }
            val format = directFormat ?: zipFormat
            if (format == null) {
                outcomes += Outcome(document, Status.UNSUPPORTED)
                return@forEach
            }
            val incomingKey = document.sourceDocumentKey
                ?: authorizedStorageManager.documentKey(document.uri)
            val incomingUri = document.uri.toString()
            val readableLocation = document.localFile?.absolutePath ?: incomingUri
            val directDuplicate = findMatchingAuthorizedBook(
                documentKey = incomingKey,
                uri = incomingUri,
                sha256 = null,
                books = knownBooks
            )
            if (format.isWord && directDuplicate != null && !directDuplicate.isCloudOnly) {
                outcomes += Outcome(document, Status.DUPLICATE, directDuplicate.id)
                return@forEach
            }
            val incomingHash = if (format.isWord) {
                try {
                    runInterruptible { WordEpubCache.sourceHash(context, readableLocation) }
                } catch (error: WordException) {
                    outcomes += Outcome(document, Status.FAILED, failureMessage = error.userMessage(context))
                    return@forEach
                }
            } else {
                runCatching { authorizedStorageManager.sha256(context, readableLocation) }.getOrNull()
            }
            if (directDuplicate == null && incomingHash != null && !missingHashesChecked) {
                knownBooks = repairMissingSourceHashes(context, knownBooks)
                missingHashesChecked = true
            }
            val duplicate = directDuplicate ?: findMatchingAuthorizedBook(
                documentKey = incomingKey,
                uri = incomingUri,
                sha256 = incomingHash,
                books = knownBooks
            )
            val cloudBook = if (duplicate == null || duplicate.isCloudOnly) {
                findCloudBookForImport(incomingHash, format, knownBooks)
                    ?.takeIf { duplicate == null || it.id == duplicate.id }
            } else null
            if (duplicate != null && cloudBook == null) {
                outcomes += Outcome(document, Status.DUPLICATE, duplicate.id)
                return@forEach
            }
            var importedLocation: String? = null
            var extractedCoverPath: String? = null
            var insertedBook: Book? = null
            runCatching {
                val bookId = cloudBook?.id ?: FileUtils.generateBookId()
                // ACTION_GET_CONTENT 返回的 URI 没有可持久化的读权限：这种单文件 Markdown 只保留
                // 快照，不保存 sourceUri，避免权限过期后每次打开都误报「源文件不可用」。
                val persistedSourceGrant = if (format == BookFormat.MARKDOWN && document.localFile == null &&
                    document.persistSourceUri
                ) {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(document.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }.isSuccess
                } else {
                    document.persistSourceUri
                }
                val markdownSnapshot = if (format == BookFormat.MARKDOWN) {
                    MarkdownSnapshotStore.createWithMetadata(
                        context, bookId, readableLocation, document.sourceDirectoryDocumentUri, zipEntry = zipEntry,
                        fallbackAssetDirectory = document.assetSourceDirectory
                    )
                } else null
                val location = when {
                    markdownSnapshot != null -> markdownSnapshot.file.absolutePath
                    copyIntoApp && document.localFile != null ->
                        FileUtils.moveFileToInternal(context, document.localFile, document.name)?.absolutePath
                        ?: error("Unable to move ${document.name}")
                    copyIntoApp -> FileUtils.copyFileToInternal(context, document.uri, document.name)?.absolutePath
                        ?: error("Unable to copy ${document.name}")
                    else -> incomingUri
                }
                importedLocation = location
                val embeddedMetadata = when {
                    markdownSnapshot != null -> markdownSnapshot.metadata
                    format.isWord -> runInterruptible {
                        val word = WordEpubCache.metadata(context, location, extension, checkNotNull(incomingHash))
                        BookNameMetadata(word.title, word.author)
                    }
                    format == BookFormat.TXT -> BookNameMetadata()
                    else -> readEmbeddedBookMetadata(context, location, format) ?: BookNameMetadata()
                }
                val metadata = embeddedMetadata
                    .withFallback(BookNameMetadata(document.titleOverride, document.authorOverride))
                    .withFallback(BookFilenameMetadata.read(document.metadataFileName))
                val parser = BookParserFactory.createParser(format, context)
                val coverPath = try {
                    parser.extractCoverPath(location)
                } catch (_: Exception) {
                    null
                } finally {
                    runCatching { parser.close() }
                } ?: document.fallbackCoverPath?.let { snapshotCover(context, it) }
                extractedCoverPath = coverPath
                val now = System.currentTimeMillis()
                val markdownMetadata = markdownSnapshot?.file?.let(MarkdownSnapshotStore::manifest)
                val importedBook = Book(
                        id = bookId,
                        title = metadata.title ?: BookFilenameMetadata.stem(document.name),
                        author = metadata.author ?: context.getString(R.string.book_author_unknown),
                        filePath = location,
                        coverPath = coverPath,
                        format = format,
                        lastReadTime = now,
                        readingProgress = 0f,
                        createdAt = now,
                        sourceUri = incomingUri.takeIf { persistedSourceGrant },
                        sourceDocumentKey = incomingKey,
                        sourceParentUri = document.sourceDirectoryDocumentUri,
                        sourceSha256 = markdownMetadata?.optString("sourceSha256")?.takeIf { it.isNotBlank() } ?: incomingHash,
                        sourceDisplayName = document.name,
                        sourceLastModified = document.sourceLastModified,
                        isMissing = false
                    )
                val book = cloudBook?.let { attachImportedCloudBook(it, importedBook) } ?: importedBook
                insertedBook = book
                when {
                    cloudBook != null -> bookRepository.updateBook(book)
                    inheritHighlightSwitches -> bookRepository.insertExternalBook(book)
                    else -> bookRepository.insertBook(book)
                }
                val destinationFolderId = if (cloudBook != null) {
                    null // Keep existing cloud organization when attaching its local body.
                } else if (groupByAuthorizedSource) {
                    document.sourceDirectoryName
                        ?.let(FolderNameValidator::clean)
                        ?.take(FolderNameValidator.MAX_LENGTH)
                        ?.takeIf(FolderNameValidator::isValid)
                        ?.let {
                            folderRepository.getOrCreateFolderPath(
                                rootName = it,
                                relativeDirectory = document.sourceRelativeDirectory,
                                storageBindings = document.sourceDirectoryBindings
                            ).id
                        }
                } else {
                    targetFolderId
                }
                if (destinationFolderId != null) {
                    folderRepository.moveBooks(setOf(bookId), destinationFolderId)
                }
            }.onSuccess {
                outcomes += Outcome(document, Status.IMPORTED, insertedBook?.id)
                insertedBook?.let { updated -> knownBooks = knownBooks.filterNot { it.id == updated.id } + updated }
            }.onFailure { error ->
                withContext(NonCancellable) {
                    insertedBook?.let { book -> runCatching {
                        if (cloudBook != null) bookRepository.updateBook(cloudBook) else bookRepository.deleteBook(book)
                    } }
                    if (copyIntoApp || format == BookFormat.MARKDOWN) {
                        importedLocation?.let { FileUtils.deleteAppManagedBookFile(context, it) }
                    }
                    FileUtils.deleteAppOwnedFile(context, extractedCoverPath)
                }
                if (error is CancellationException) throw error
                outcomes += Outcome(document, Status.FAILED, failureMessage = (error as? WordException)?.userMessage(context))
            }
        }
        Result(outcomes)
    }

    /**
     * 书架主导入流的统一自动识别：
     * - `.html` / `.htm` → 单个网页页面装为网页迷你应用；
     * - `.zip` 含根 `manifest.json` / 根 HTML → 网页迷你应用（PWA）；
     * - `.zip` 含 `.md` 与本地图片 → Markdown 图文包（保留目录与图片）；
     * - 其余 `.zip` 返回 null，继续走旧的 Markdown 书 / 不支持分支。
     */
    @Suppress("ReturnCount")
    private suspend fun importPackagedApp(context: Context, document: Document, extension: String): Outcome? {
        val isHtml = extension == "html" || extension == "htm"
        val isZip = extension == "zip"
        if (!isHtml && !isZip) return null
        val localFile = document.localFile
        val tempFile = withContext(Dispatchers.IO) { preparePackageFile(context, document) }
        if (tempFile == null) {
            return Outcome(
                document,
                Status.FAILED,
                failureMessage = context.getString(R.string.pwa_home_import_failed)
            )
        }
        try {
            val router = PackageImportRouter.forApp(context)
            if (isHtml) {
                return packageOutcome(context, document, router.importHtml(tempFile, document.name))
            }
            val inspection = router.inspectZip(tempFile)
            if (inspection.error != null) {
                return Outcome(
                    document,
                    Status.FAILED,
                    failureMessage = packageImportError(context, inspection.error)
                )
            }
            val shouldInstall = inspection.kind == PwaZipKind.PWA || inspection.containsLocalImages()
            if (!shouldInstall) return null
            return packageOutcome(context, document, router.importZip(tempFile, document.name))
        } finally {
            if (tempFile != localFile) runCatching { tempFile.delete() }
        }
    }

    private fun packageOutcome(
        context: Context,
        document: Document,
        result: PackageImportResult
    ): Outcome = when (result) {
        is PackageImportResult.PwaInstalled, is PackageImportResult.MarkdownPackInstalled ->
            Outcome(document, Status.IMPORTED, packageResult = result)
        is PackageImportResult.Rejected -> Outcome(
            document,
            Status.FAILED,
            failureMessage = packageImportError(context, result.error)
        )
    }

    /** 分流器与安装器都要求本地 ZIP / HTML 文件；内容 URI 先限大小拷到 cache 临时文件。 */
    @Suppress("ReturnCount", "MagicNumber", "LoopWithTooManyJumpStatements")
    private fun preparePackageFile(context: Context, document: Document): File? {
        document.localFile?.takeIf { it.isFile }?.let { return it }
        val uri = document.uri
        if (uri.scheme == "file") {
            return uri.path?.let(::File)?.takeIf { it.isFile }
        }
        val temp = runCatching { File(context.cacheDir, "package-import-${UUID.randomUUID()}.tmp") }.getOrNull()
            ?: return null
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        total += read
                        if (total > MAX_PACKAGE_IMPORT_BYTES) return@use false
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                    true
                }
            } ?: false
        }.getOrDefault(false)
        if (!copied || !temp.isFile || temp.length() <= 0L) {
            runCatching { temp.delete() }
            return null
        }
        return temp
    }

    /**
     * The library book a download would duplicate: by the remembered remote import, the document
     * key, or (after the one-time hash backfill) identical content.
     */
    suspend fun findExisting(
        context: Context,
        rememberedBookId: String?,
        documentKey: String?,
        sha256: String?
    ): Book? {
        rememberedBookId?.let { id -> bookRepository.getBookById(id)?.let { return it } }
        var books = bookRepository.getAllBooks().first()
        findMatchingAuthorizedBook(documentKey, NO_URI, sha256 = null, books = books)?.let { return it }
        if (sha256.isNullOrBlank()) return null
        books = repairMissingSourceHashes(context, books)
        return findMatchingAuthorizedBook(documentKey, NO_URI, sha256 = sha256, books = books)
    }

    suspend fun repairMissingSourceHashes(
        context: Context,
        books: List<Book>
    ): List<Book> = backfillMissingSourceHashes(
        books = books,
        hashLocation = { location ->
            runCatching { authorizedStorageManager.sha256(context, location) }.getOrNull()
        },
        persist = bookRepository::updateSourceSha256
    )

    /** Copies a cache cover into the persistent covers directory so it survives cache clears. */
    private fun snapshotCover(context: Context, source: String): String? = runCatching {
        val file = File(source)
        if (!file.isFile || file.length() <= 0L) return null
        val target = File(FileUtils.getCoversDirectory(context), "remote_${FileUtils.generateBookId()}.jpg")
        file.copyTo(target, overwrite = true)
        target.absolutePath
    }.getOrNull()

    companion object {
        private const val NO_URI = "shufang:no-uri"
        private const val MAX_PACKAGE_IMPORT_BYTES = 384L * 1024L * 1024L
    }
}
