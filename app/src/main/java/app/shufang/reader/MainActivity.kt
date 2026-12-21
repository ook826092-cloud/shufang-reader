package app.shufang.reader

import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.design.ShufangThemeMode

import app.shufang.reader.util.diagnostics.StartupTrace
import app.shufang.reader.data.local.StartupNavigationSnapshot
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import android.view.ActionMode
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.runtime.withFrameNanos
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.ViewModelProvider
import app.shufang.reader.ui.home.HomeViewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.data.sync.LocalNetworkAccessManager
import app.shufang.reader.data.sync.WebdavAutoSyncScheduler
import app.shufang.reader.data.sync.WebdavSyncUpgradeStore
import app.shufang.reader.domain.model.AppUiIconStyle
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.domain.repository.BookRepository
import app.shufang.reader.domain.repository.FolderRepository
import app.shufang.reader.ui.navigation.MainNavGraph
import app.shufang.reader.ui.navigation.Screen
import app.shufang.reader.ui.home.BookImportPipeline
import app.shufang.reader.ui.home.findBookAtExternalLocation
import app.shufang.reader.ui.home.findMatchingAuthorizedBook
import app.shufang.reader.util.word.WordEpubCache
import app.shufang.reader.util.word.WordException
import app.shufang.reader.util.word.userMessage
import app.shufang.reader.tts.TtsController
import app.shufang.reader.tts.TtsPlaybackState
import app.shufang.reader.service.TtsMediaButtons
import app.shufang.reader.service.logMediaButtonDelivery
import app.shufang.reader.ui.splash.BRANDED_SPLASH_TRANSITION_MS
import app.shufang.reader.ui.splash.SplashScreen
import app.shufang.reader.ui.splash.awaitBrandedSplashExit
import app.shufang.reader.ui.splash.brandedSplashFrame
import app.shufang.reader.ui.components.AppUpdateDialog
import app.shufang.reader.ui.components.ExternalImportChoiceDialog
import app.shufang.reader.ui.components.ExternalImportFolder
import app.shufang.reader.ui.components.LiquidGlassDialogHost
import app.shufang.reader.ui.components.rememberLocalNetworkPermissionGate
import app.shufang.reader.ui.components.PolicyUpdateDialog
import app.shufang.reader.ui.components.WebdavSyncUpgradeDialog
import app.shufang.reader.ui.settings.DetailActivity
import app.shufang.reader.ui.settings.BundledPolicy
import app.shufang.reader.ui.welcome.WelcomeActivity
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.MotionPreference
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.util.FileUtils
import app.shufang.reader.util.AuthorizedFolderDocumentSnapshot
import app.shufang.reader.util.AuthorizedFolderSnapshotStore
import app.shufang.reader.util.AuthorizedStorageManager
import app.shufang.reader.util.BookFileAccess
import app.shufang.reader.util.LaunchThemeController
import app.shufang.reader.util.UpdateChecker
import app.shufang.reader.util.AppBrowser
import app.shufang.reader.shufang.feature.webbookmark.SharedIntentUrlReader
import app.shufang.reader.shufang.feature.webbookmark.WebBookmarkRepository
import app.shufang.reader.shufang.feature.webbookmark.WebBookmarkShareUiState
import app.shufang.reader.util.parser.BookParserFactory
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.roundToInt

/** 启动时更新检查的待处理结果（用于弹出 Dialog） */
private data class PendingPolicyUpdate(
    val hasTermsUpdate: Boolean,
    val termsVersion: Int,
    val hasPrivacyUpdate: Boolean,
    val privacyVersion: Int
)

/** 外部打开/分享导入支持的书籍扩展名。 */

private fun Intent?.extractImportUris(): List<Uri> {
    val importIntent = this ?: return emptyList()
    if (importIntent.action !in setOf(
            Intent.ACTION_VIEW,
            Intent.ACTION_SEND,
            Intent.ACTION_SEND_MULTIPLE
        )
    ) {
        return emptyList()
    }

    val uris = mutableListOf<Uri>()
    importIntent.data?.let(uris::add)
    when (importIntent.action) {
        Intent.ACTION_SEND -> {
            IntentCompat.getParcelableExtra(
                importIntent,
                Intent.EXTRA_STREAM,
                Uri::class.java
            )?.let(uris::add)
        }
        Intent.ACTION_SEND_MULTIPLE -> {
            IntentCompat.getParcelableArrayListExtra(
                importIntent,
                Intent.EXTRA_STREAM,
                Uri::class.java
            )?.let(uris::addAll)
        }
    }
    importIntent.clipData?.let { clipData ->
        repeat(clipData.itemCount) { index ->
            clipData.getItemAt(index).uri?.let(uris::add)
        }
    }
    return uris.distinctBy(Uri::toString)
}


private data class PendingAppUpdate(
    val appVersion: String,
    val latestVersionCode: Long,
    val title: String,
    val message: String,
    val changelog: String,
    val releaseUrl: String,
    val force: Boolean,
    val isBeta: Boolean = false
)

/** Build types driven by the macrobenchmark and Baseline Profile generator. */
internal val BENCHMARK_BUILD_TYPES = setOf("benchmark", "nonMinifiedRelease")

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_BOOK_ID = "open_book_id"
        const val EXTRA_RELOAD_READING_POSITION = "reload_reading_position"
        const val EXTRA_OPEN_DESTINATION = "open_destination"
        const val EXTRA_OPEN_FOLDER_ID = "open_folder_id"
        const val DESTINATION_BOOKSHELF = "bookshelf"
        const val DESTINATION_STATISTICS = "statistics"
        /** Opens the hidden library page; it shows its own passcode panel unless already unlocked. */
        const val DESTINATION_HIDDEN_LIBRARY = "hidden_library"
    }

    private var systemDarkMode by mutableStateOf(false)
    private var requestedOpenBookId by mutableStateOf<String?>(null)
    private var requestedReloadBookId by mutableStateOf<String?>(null)
    private var readingPositionReloadToken by mutableStateOf(0L)
    /** 外部文件打开已匹配到本地书籍时，绕过首页和书籍过渡页直达阅读器。 */
    private var requestedOpenBookDirect by mutableStateOf(false)
    private var requestedOpenBookshelf by mutableStateOf(false)
    private var requestedOpenStatistics by mutableStateOf(false)
    /** 跨 Activity 外链请求：由 AppBrowser 发出，MainNavGraph 弹出内置 MochiBrowserSheet 后清除。 */
    private var pendingBrowserUrl by mutableStateOf<String?>(null)
    private var requestedOpenFolderId by mutableStateOf<String?>(null)
    private var requestedOpenHiddenLibrary by mutableStateOf(false)
    private val authorizedStorageManager = AuthorizedStorageManager()

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(app.shufang.reader.util.LocaleHelper.applyLanguage(newBase))
    }

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    @Inject
    lateinit var bookRepository: BookRepository

    @Inject
    lateinit var folderRepository: FolderRepository

    @Inject
    lateinit var bookImportPipeline: BookImportPipeline

    @Inject
    lateinit var webBookmarkRepository: WebBookmarkRepository

    @Inject
    lateinit var ttsController: dagger.Lazy<TtsController>

    @Inject
    lateinit var authorizedFolderSnapshotStore: AuthorizedFolderSnapshotStore

    @Inject
    lateinit var localNetworkAccessManager: LocalNetworkAccessManager

    @Inject
    lateinit var webdavAutoSyncScheduler: WebdavAutoSyncScheduler

    /**
     * 当 ReaderScreen 处于前台时置为 true，
     * 确保 ActionMode 拦截只在阅读页生效，不影响其他页面。
     */
    var isInReaderScreen = false

    /** 当前阅读页可分别处理两个音量键；返回 false 时交给系统处理。 */
    var readerVolumeKeyHandler: ((KeyEvent) -> Boolean)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isVolumeKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if (isVolumeKey && readerVolumeKeyHandler?.invoke(event) == true) {
            return true
        }
        // 部分 ROM / 耳机把媒体按键投递给前台窗口而不是 MediaSession。
        // 听书进行中时在这里兜底处理；未听书时不拦截，仍交给系统的媒体按键路由。
        if (TtsMediaButtons.isSupportedKey(event.keyCode)) {
            val controller = ttsController.get()
            val result = TtsMediaButtons.handleEvent(controller, event)
            logMediaButtonDelivery("activity_window", event, result, controller)
            if (result.consumed && controller.playbackState.value != TtsPlaybackState.IDLE) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // Startup dialog pending states.
    /** Pending app update dialog; non-null means show it after startup. */
    private var pendingAppUpdate by mutableStateOf<PendingAppUpdate?>(null)

    /** Pending terms/privacy policy update dialog; non-null means show it after startup. */
    private var pendingPolicyUpdate by mutableStateOf<PendingPolicyUpdate?>(null)

    @Inject lateinit var webdavSyncUpgradeStore: WebdavSyncUpgradeStore
    private var pendingWebdavSyncUpgrade by mutableStateOf(false)

    /** Externally opened files waiting for a copy/move decision. */
    private var pendingExternalImportUris by mutableStateOf<List<Uri>>(emptyList())
    private var pendingExternalImportFolders by mutableStateOf<List<ExternalImportFolder>>(emptyList())
    private val externalImportMutex = Mutex()

    override fun onNewIntent(intent: Intent) {
        app.shufang.reader.widget.WidgetDiagnostics.openIntent(intent, "on_new_intent")
        super.onNewIntent(intent)
        StartupTrace.event("main_new_intent", StartupTrace.intentFields(intent))
        setIntent(intent)
        handleNavigationIntent(intent)
        handleImportIntent(intent)
        handleBrowserIntent(intent)
        handleWebBookmarkShareIntent(intent)
    }

    /** 内置浏览器外链路由：AppBrowser.open → ACTION_OPEN_IN_APP_BROWSER → MochiBrowserSheet。 */
    private fun handleBrowserIntent(intent: Intent?) {
        val url = AppBrowser.extractBrowserUrl(intent) ?: return
        pendingBrowserUrl = url
        intent?.removeExtra(AppBrowser.EXTRA_BROWSER_URL)
    }

    /** 系统分享纯文本链接（无文件 URI）→ 抓取 OG 卡片存入「收藏」Tab。 */
    private fun handleWebBookmarkShareIntent(intent: Intent?) {
        if (intent == null || intent.action != Intent.ACTION_SEND) return
        if (intent.extractImportUris().isNotEmpty()) return
        val url = SharedIntentUrlReader.extractSharedUrl(intent) ?: return
        // 消费分享文本，避免 Activity 重建时重复抓取。
        intent.removeExtra(Intent.EXTRA_TEXT)
        intent.clipData = null
        lifecycleScope.launch {
            when (val result = webBookmarkRepository.ingestUrl(url)) {
                is WebBookmarkShareUiState.Ready ->
                    Toast.makeText(
                        this@MainActivity,
                        "已收藏：${result.bookmark.title}",
                        Toast.LENGTH_SHORT
                    ).show()
                is WebBookmarkShareUiState.Failed ->
                    Toast.makeText(
                        this@MainActivity,
                        "收藏失败：${result.message}",
                        Toast.LENGTH_LONG
                    ).show()
                else -> Unit
            }
        }
    }

    private fun handleNavigationIntent(intent: Intent?) {
        app.shufang.reader.widget.WidgetDiagnostics.openIntent(intent, "navigation_requested")
        val requestedBookId = intent
            ?.getStringExtra(EXTRA_OPEN_BOOK_ID)
            ?.takeIf { it.isNotBlank() }
        requestedOpenBookId = requestedBookId
        if (requestedBookId != null && intent?.getBooleanExtra(EXTRA_RELOAD_READING_POSITION, false) == true) {
            requestedReloadBookId = requestedBookId
            readingPositionReloadToken++
        }
        requestedOpenBookDirect = false
        requestedOpenFolderId = intent
            ?.getStringExtra(EXTRA_OPEN_FOLDER_ID)
            ?.takeIf { it.isNotBlank() }
        requestedOpenBookshelf = requestedBookId == null &&
            (requestedOpenFolderId != null ||
                intent?.getStringExtra(EXTRA_OPEN_DESTINATION) == DESTINATION_BOOKSHELF)
        requestedOpenStatistics = requestedBookId == null && !requestedOpenBookshelf &&
            intent?.getStringExtra(EXTRA_OPEN_DESTINATION) == DESTINATION_STATISTICS
        requestedOpenHiddenLibrary = requestedBookId == null &&
            intent?.getStringExtra(EXTRA_OPEN_DESTINATION) == DESTINATION_HIDDEN_LIBRARY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        systemDarkMode = newConfig.isNightModeEnabled()
    }

    /** 处理“打开方式”或系统分享菜单传入的书籍文件。 */
    private fun handleImportIntent(intent: Intent?) {
        val uris = intent.extractImportUris()
        if (uris.isEmpty()) return
        lifecycleScope.launch {
            val directories = runCatching { dataStoreManager.authorizedBookDirectories.first() }
                .getOrDefault(emptyList())
            val folders = if (directories.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    val knownBooks = bookRepository.getAllBooks().first()
                    if (uris.any { uri -> needsExternalImportChoice(uri, knownBooks) }) {
                        resolveAuthorizedFolderChoices(directories)
                    } else {
                        emptyList()
                    }
                }
            } else {
                emptyList()
            }
            if (folders.isEmpty()) {
                runExternalImport(uris, ExternalImportMode.COPY_INTO_APP, targetTreeUri = null)
            } else {
                pendingExternalImportFolders = folders
                pendingExternalImportUris = uris
            }
        }
    }

    /** 需要用户决定保存位置：文件受支持，且书库里还没有它的记录。 */
    private fun needsExternalImportChoice(uri: Uri, knownBooks: List<Book>): Boolean {
        if (FileUtils.getBookImportName(this, uri) == null) return false
        return findDirectExternalBook(uri, authorizedStorageManager.documentKey(uri), knownBooks) == null
    }

    /** 授权文件夹的展示名，读取失败时退回树 URI 的最后一段路径。 */
    private fun resolveAuthorizedFolderChoices(directories: List<String>): List<ExternalImportFolder> =
        directories.map { value ->
            val name = runCatching {
                val treeUri = Uri.parse(value)
                authorizedStorageManager.queryDisplayName(
                    this,
                    authorizedStorageManager.treeRootUri(treeUri)
                )
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallbackAuthorizedFolderName(value)
            ExternalImportFolder(name = name, treeUri = value)
        }

    private fun fallbackAuthorizedFolderName(treeUri: String): String = runCatching {
        DocumentsContract.getTreeDocumentId(Uri.parse(treeUri))
            .substringAfter(':', missingDelimiterValue = "")
            .trim('/')
            .substringAfterLast('/')
            .ifBlank { treeUri }
    }.getOrDefault(treeUri)

    private fun runExternalImport(
        uris: List<Uri>,
        mode: ExternalImportMode,
        targetTreeUri: String?
    ) {
        if (uris.isEmpty()) return
        lifecycleScope.launch(Dispatchers.IO) {
            var imported = 0
            var opened = 0
            var failed = 0
            var wordFailure: String? = null
            externalImportMutex.withLock {
                uris.forEach { uri ->
                    runCatching { importBookFromUri(uri, mode, targetTreeUri) }
                        .onSuccess { outcome ->
                            when (outcome) {
                                ImportOutcome.IMPORTED -> imported++
                                ImportOutcome.OPENED -> opened++
                                ImportOutcome.UNSUPPORTED -> failed++
                            }
                        }
                        .onFailure { error ->
                            if (error is CancellationException) throw error
                            failed++
                            if (wordFailure == null) wordFailure = when (error) {
                                is WordImportFailed -> error.message
                                is WordException -> error.userMessage(this@MainActivity)
                                else -> null
                            }
                            Log.e("MainActivity", "Unable to import shared book: $uri", error)
                        }
                }
            }
            withContext(Dispatchers.Main) {
                val message = when {
                    failed > 0 -> getString(R.string.import_summary_with_failures, imported, failed)
                    imported == 0 && opened > 0 -> getString(R.string.import_already_opened, opened)
                    opened > 0 -> getString(R.string.import_summary_with_opened, imported, opened)
                    else -> getString(R.string.import_summary, imported)
                }
                val detail = wordFailure
                Toast.makeText(this@MainActivity, listOfNotNull(message, detail).joinToString("\n"),
                    if (detail == null) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
            }
        }
    }

    private enum class ImportOutcome { IMPORTED, OPENED, UNSUPPORTED }
    private class WordImportFailed(message: String) : java.io.IOException(message)

    /** 外部文件的保存方式：复制进应用目录，或移动进授权文件夹。 */
    private enum class ExternalImportMode { COPY_INTO_APP, MOVE_TO_AUTHORIZED }

    private fun findDirectExternalBook(uri: Uri, documentKey: String?, books: List<Book>): Book? =
        findAppManagedBook(uri, books) ?: findBookAtExternalLocation(uri, documentKey, books)

    /**
     * FileProvider URIs created by this app point at the same managed file stored in the book
     * record. Match that exact canonical path before falling back to a whole-file hash scan.
     */
    private fun findAppManagedBook(uri: Uri, books: List<Book>): Book? {
        if (!uri.scheme.equals("content", ignoreCase = true) ||
            uri.authority != "${BuildConfig.APPLICATION_ID}.fileprovider"
        ) {
            return null
        }
        val segments = uri.pathSegments
        if (segments.size < 2 || segments.first() != "books") return null

        val booksRoot = runCatching { FileUtils.getBooksDirectory(this).canonicalFile }.getOrNull()
            ?: return null
        val candidate = runCatching {
            segments.drop(1).fold(booksRoot) { parent, segment -> File(parent, segment) }.canonicalFile
        }.getOrNull() ?: return null
        if (!candidate.isFile || !candidate.path.startsWith(booksRoot.path + File.separator)) return null

        return books.firstOrNull { book ->
            if (book.isCloudOnly || book.filePath.isBlank() || BookFileAccess.isContentUri(book.filePath)) {
                false
            } else {
                runCatching { File(book.filePath).canonicalFile == candidate }.getOrDefault(false)
            }
        }
    }

    private suspend fun importBookFromUri(
        uri: Uri,
        mode: ExternalImportMode = ExternalImportMode.COPY_INTO_APP,
        targetTreeUri: String? = null
    ): ImportOutcome {
        val fileName = FileUtils.getBookImportName(this, uri) ?: return ImportOutcome.UNSUPPORTED
        val extension = FileUtils.getFileExtension(fileName)
        val directFormat = BookFormat.fromExtension(extension)?.takeIf { extension in BookFormat.importExtensions }
        val format = directFormat ?: if (app.shufang.reader.util.markdown.MarkdownZipPackage.isZipName(fileName)) {
            val inspection = withContext(Dispatchers.IO) {
                app.shufang.reader.util.markdown.MarkdownZipPackage.inspect(this@MainActivity, uri.toString())
            }
            if (inspection.isMarkdownZip && inspection.preferredEntry != null) BookFormat.MARKDOWN else null
        } else null
        if (format == null) return ImportOutcome.UNSUPPORTED

        val sourceKey = authorizedStorageManager.documentKey(uri)
        val sourceUri = uri.toString()
        val knownBooks = bookRepository.getAllBooks().first()
        val directExisting = findDirectExternalBook(uri, sourceKey, knownBooks)
        if (directExisting != null && (!format.isWord || !directExisting.isCloudOnly)) {
            return openExistingBook(directExisting.id)
        }

        if (format.isWord) {
            return if (mode == ExternalImportMode.COPY_INTO_APP) {
                externalWordOutcome(importExternalWord(uri, fileName, copy = true))
            } else {
                val treeUri = targetTreeUri?.let(Uri::parse) ?: return ImportOutcome.UNSUPPORTED
                importMovedWord(uri, fileName, treeUri)
            }
        }

        val sourceHash = runCatching { authorizedStorageManager.sha256(this, sourceUri) }.getOrNull()
        val existing = if (sourceHash != null) {
            findMatchingAuthorizedBook(
                documentKey = sourceKey,
                uri = sourceUri,
                sha256 = sourceHash,
                books = bookImportPipeline.repairMissingSourceHashes(this, knownBooks)
            )
        } else null
        if (existing != null) return openExistingBook(existing.id)

        return when (mode) {
            ExternalImportMode.COPY_INTO_APP -> importCopiedBook(
                uri = uri,
                fileName = fileName,
                format = format,
                sourceKey = sourceKey,
                sourceHash = sourceHash
            )
            ExternalImportMode.MOVE_TO_AUTHORIZED -> {
                val treeUri = targetTreeUri
                    ?.let { value -> runCatching { Uri.parse(value) }.getOrNull() }
                    ?: return ImportOutcome.UNSUPPORTED
                importMovedBook(
                    uri = uri,
                    fileName = fileName,
                    format = format,
                    treeUri = treeUri
                )
            }
        }
    }

    private suspend fun importExternalWord(
        uri: Uri,
        name: String,
        copy: Boolean,
        parent: Uri? = null
    ): BookImportPipeline.Outcome = bookImportPipeline.import(
        context = this,
        documents = listOf(BookImportPipeline.Document(
            uri = uri,
            name = name,
            sourceDirectoryDocumentUri = parent?.toString(),
            sourceLastModified = authorizedStorageManager.queryLastModified(this, uri)
        )),
        copyIntoApp = copy,
        targetFolderId = null,
        groupByAuthorizedSource = false,
        inheritHighlightSwitches = true
    ).outcomes.single()

    private suspend fun externalWordOutcome(outcome: BookImportPipeline.Outcome): ImportOutcome = when (outcome.status) {
        BookImportPipeline.Status.IMPORTED -> ImportOutcome.IMPORTED
        BookImportPipeline.Status.DUPLICATE -> openExistingBook(checkNotNull(outcome.bookId))
        BookImportPipeline.Status.UNSUPPORTED -> ImportOutcome.UNSUPPORTED
        BookImportPipeline.Status.FAILED -> throw WordImportFailed(outcome.failureMessage ?: getString(R.string.word_error_io))
    }

    private suspend fun openExistingBook(bookId: String): ImportOutcome = withContext(Dispatchers.Main) {
        requestedOpenBookId = bookId
        requestedOpenBookDirect = true
        ImportOutcome.OPENED
    }

    private suspend fun importMovedWord(uri: Uri, name: String, treeUri: Uri): ImportOutcome {
        val hash = runInterruptible { WordEpubCache.sourceHash(this, uri.toString()) }
        bookImportPipeline.findExisting(this, null, authorizedStorageManager.documentKey(uri), hash)
            ?.takeUnless { it.isCloudOnly }?.let { return openExistingBook(it.id) }
        val root = authorizedStorageManager.treeRootUri(treeUri)
        val move = authorizedStorageManager.copyThenDelete(this, uri.toString(), root, name, deleteSource = false)
        val destination = move.destinationUri
        var keepDestination = false
        try {
            if (move.sha256 != hash) throw WordImportFailed(getString(R.string.word_error_io))
            val outcome = importExternalWord(destination, name, copy = false, parent = root)
            if (outcome.status == BookImportPipeline.Status.IMPORTED) {
                keepDestination = true
                runCatching { DocumentsContract.deleteDocument(contentResolver, uri) }
                rememberAuthorizedCopy(treeUri, root, destination, name,
                    authorizedStorageManager.documentKey(destination), authorizedStorageManager.queryLastModified(this, destination))
            }
            return externalWordOutcome(outcome)
        } finally {
            if (!keepDestination) runCatching { DocumentsContract.deleteDocument(contentResolver, destination) }
        }
    }

    /** 复制到应用私有目录，沿用一直以来的外部打开导入行为。 */
    private suspend fun importCopiedBook(
        uri: Uri,
        fileName: String,
        format: BookFormat,
        sourceKey: String?,
        sourceHash: String?
    ): ImportOutcome {
        val bookId = FileUtils.generateBookId()
        if (format == BookFormat.MARKDOWN) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        val file = if (format == BookFormat.MARKDOWN) {
            app.shufang.reader.util.markdown.MarkdownSnapshotStore.create(this, bookId, uri.toString())
        } else FileUtils.copyFileToInternal(this, uri, fileName) ?: return ImportOutcome.UNSUPPORTED
        val coverPath = extractBookCover(file.absolutePath, format)
        // 导入时从文件解析真实标题和作者，而不是写死"未知作者"
        val (parsedTitle, parsedAuthor) = resolveBookMetadata(file.absolutePath, fileName, format)

        val book = Book(
            id = bookId,
            title = parsedTitle,
            author = parsedAuthor,
            filePath = file.absolutePath,
            coverPath = coverPath,
            format = format,
            lastReadTime = System.currentTimeMillis(),
            readingProgress = 0f,
            createdAt = System.currentTimeMillis(),
            sourceUri = uri.toString(),
            sourceDocumentKey = sourceKey,
             sourceSha256 = if (format == BookFormat.MARKDOWN) {
                 app.shufang.reader.util.markdown.MarkdownSnapshotStore.manifest(file)
                     ?.optString("sourceSha256")?.takeIf { it.isNotBlank() }
             } else sourceHash ?: runCatching {
                 authorizedStorageManager.sha256(this, file.absolutePath)
             }.getOrNull(),
             sourceDisplayName = fileName,
             sourceLastModified = authorizedStorageManager.queryLastModified(this, uri)
         )
        try {
            bookRepository.insertExternalBook(book)
        } catch (error: Throwable) {
            FileUtils.deleteAppManagedBookFile(this, file.absolutePath)
            FileUtils.deleteAppOwnedFile(this, coverPath)
            throw error
        }
        Log.d("MainActivity", "Imported book from intent: ${book.title}")
        return ImportOutcome.IMPORTED
    }

    /**
     * 把外部文件搬进授权文件夹：先复制并入库，再尽力删除原文件。
     * ACTION_VIEW 通常只授予读权限，删不掉时保留原文件，等价于复制。
     */
    private suspend fun importMovedBook(
        uri: Uri,
        fileName: String,
        format: BookFormat,
        treeUri: Uri
    ): ImportOutcome {
        val treeRootUri = authorizedStorageManager.treeRootUri(treeUri)
        val move = runCatching {
            authorizedStorageManager.copyThenDelete(
                context = this,
                sourceLocation = uri.toString(),
                targetParentUri = treeRootUri,
                fileName = fileName,
                deleteSource = false
            )
        }.getOrNull() ?: return ImportOutcome.UNSUPPORTED

        val location = move.destinationUri.toString()
        val bookId = FileUtils.generateBookId()
        val documentKey = authorizedStorageManager.documentKey(move.destinationUri)
        val lastModified = authorizedStorageManager.queryLastModified(this, move.destinationUri)
        var markdownSnapshot: File? = null
        var coverPath: String? = null
        val book = try {
            if (format == BookFormat.MARKDOWN) {
                markdownSnapshot = app.shufang.reader.util.markdown.MarkdownSnapshotStore
                    .create(this, bookId, location, treeRootUri.toString())
            }
            val readingLocation = markdownSnapshot?.absolutePath ?: location
            coverPath = extractBookCover(readingLocation, format)
            val (parsedTitle, parsedAuthor) = resolveBookMetadata(readingLocation, fileName, format)
            val now = System.currentTimeMillis()
            Book(
                id = bookId,
                title = parsedTitle,
                author = parsedAuthor,
                filePath = readingLocation,
                coverPath = coverPath,
                format = format,
                lastReadTime = now,
                readingProgress = 0f,
                createdAt = now,
                sourceUri = location,
                sourceDocumentKey = documentKey,
                sourceParentUri = treeRootUri.toString(),
                sourceSha256 = move.sha256,
                sourceDisplayName = fileName,
                sourceLastModified = lastModified
            ).also { bookRepository.insertExternalBook(it) }
        } catch (error: Throwable) {
            runCatching { DocumentsContract.deleteDocument(contentResolver, move.destinationUri) }
            markdownSnapshot?.let { FileUtils.deleteAppManagedBookFile(this, it.absolutePath) }
            FileUtils.deleteAppOwnedFile(this, coverPath)
            throw error
        }
        val sourceRemoved = runCatching {
            DocumentsContract.deleteDocument(contentResolver, uri)
        }.getOrDefault(false)
        if (!sourceRemoved) {
            Log.w("MainActivity", "Book copied into an authorized folder but the source stayed: $uri")
        }
        rememberAuthorizedCopy(treeUri, treeRootUri, move.destinationUri, fileName, documentKey, lastModified)
        Log.d("MainActivity", "Moved book from intent into authorized folder: ${book.title}")
        return ImportOutcome.IMPORTED
    }

    private suspend fun rememberAuthorizedCopy(
        treeUri: Uri, root: Uri, destination: Uri, fileName: String, documentKey: String?, lastModified: Long
    ) {
        val location = destination.toString()
        // 让“选择文件夹书籍”页面立刻能看到这本书，无需等待下次扫描。
        runCatching {
            authorizedFolderSnapshotStore.addDocument(
                treeUri = treeUri,
                document = AuthorizedFolderDocumentSnapshot(
                    documentUri = location,
                    documentKey = documentKey,
                    parentDocumentUri = root.toString(),
                    displayName = fileName,
                    relativeDirectory = null,
                    size = BookFileAccess.size(this, location),
                    lastModified = lastModified
                )
            )
        }
    }

    private fun extractBookCover(location: String, format: BookFormat): String? = runCatching {
        val parser = BookParserFactory.createParser(format, this)
        try {
            parser.extractCoverPath(location)
        } finally {
            runCatching { parser.close() }
        }
    }.getOrNull()

    private fun resolveBookMetadata(
        location: String,
        fileName: String,
        format: BookFormat
    ): Pair<String, String> {
        val fallback = fileName.substringBeforeLast('.') to getString(R.string.book_author_unknown)
        if (format == BookFormat.MARKDOWN) {
            val metadata = app.shufang.reader.util.markdown.MarkdownSnapshotStore.manifest(File(location))
            return (metadata?.optString("title")?.takeIf { it.isNotBlank() } ?: fallback.first) to
                (metadata?.optString("author")?.takeIf { it.isNotBlank() } ?: fallback.second)
        }
        if (!format.supportsEpubFeatures) return fallback
        return runCatching {
            val parser = BookParserFactory.createParser(format, this)
            try {
                val content = parser.parse(location)
                val title = content.title
                    .takeIf { it.isNotBlank() && it != fileName.substringBeforeLast('.') }
                    ?: fallback.first
                val unknownAuthor = getString(R.string.book_author_unknown)
                val author = content.author
                    .takeIf { it.isNotBlank() && it != unknownAuthor }
                    ?: unknownAuthor
                title to author
            } finally {
                runCatching { parser.close() }
            }
        }.getOrDefault(fallback)
    }


    /**
     * 不拦截 ActionMode：选区检测由 ReadView 的 SpanWatcher 处理，
     * 系统浮动工具栏通过 menu.clear() 清空菜单项（显示为空气泡）。
     * 不调用 mode.finish()，避免破坏选区手柄状态。
     */

    override fun onCreate(savedInstanceState: Bundle?) {
        app.shufang.reader.widget.WidgetDiagnostics.openIntent(intent, "on_create")
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val debugPreviewLanguage = intent.getBooleanExtra(
            WelcomeActivity.EXTRA_DEBUG_PREVIEW_LANGUAGE_SETUP,
            false
        )
        val debugPreviewPolicy = intent.getBooleanExtra(
            WelcomeActivity.EXTRA_DEBUG_PREVIEW_POLICY_DOCUMENT,
            false
        )
        val debugPreviewSupport = intent.getBooleanExtra(
            WelcomeActivity.EXTRA_DEBUG_PREVIEW_SUPPORT_WELCOME,
            false
        )
        if (BuildConfig.DEBUG && (debugPreviewLanguage || debugPreviewPolicy || debugPreviewSupport)) {
            startActivity(
                Intent(this, WelcomeActivity::class.java)
                    .putExtra(WelcomeActivity.EXTRA_DEBUG_PREVIEW_LANGUAGE_SETUP, debugPreviewLanguage)
                    .putExtra(WelcomeActivity.EXTRA_DEBUG_PREVIEW_POLICY_DOCUMENT, debugPreviewPolicy)
                    .putExtra(WelcomeActivity.EXTRA_DEBUG_PREVIEW_SUPPORT_WELCOME, debugPreviewSupport)
            )
            finish()
            return
        }

        // 一次性清理旧版预置的多语言使用教程样书（用户升级后书架不再残留旧品牌样书）。
        // 同时清理升级遗留的空 `lumi` 文件夹（忽略大小写，内部无任何书籍）。
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                bookRepository.getAllBooks().first()
                    .filter { it.id.startsWith("builtin-guide-") }
                    .forEach { book ->
                        bookRepository.deleteBook(book)
                        runCatching { File(book.filePath).delete() }
                        runCatching { book.coverPath?.let(::File)?.delete() }
                    }
                val folders = folderRepository.getAllFolders().first()
                val links = folderRepository.getAllBookFolderLinks().first()
                val linkedFolderIds = links.mapTo(HashSet()) { it.folderId }
                val childrenByParent = folders.groupBy { it.parentId }
                fun subtreeIds(rootId: String): List<String> {
                    val result = ArrayList<String>()
                    val queue = ArrayDeque<String>()
                    queue.add(rootId)
                    while (queue.isNotEmpty()) {
                        val current = queue.removeFirst()
                        result.add(current)
                        childrenByParent[current]?.forEach { child -> queue.add(child.id) }
                    }
                    return result
                }
                folders.filter { it.name.trim().equals("lumi", ignoreCase = true) }
                    .filter { folder -> subtreeIds(folder.id).none { it in linkedFolderIds } }
                    .forEach { folder -> folderRepository.deleteFolderTree(folder.id) }
            }.onFailure { error -> Log.w("MainActivity", "Failed to purge legacy bundled guides", error) }
        }

        systemDarkMode = resources.configuration.isNightModeEnabled()

        // 处理外部文件打开（冷启动）
        handleNavigationIntent(intent)
        handleImportIntent(intent)
        handleBrowserIntent(intent)
        handleWebBookmarkShareIntent(intent)

        // 启动时自动检查更新（静默执行，有变更时弹窗）
        performStartupUpdateCheck()

        val isExternalBookOpen = intent.extractImportUris().isNotEmpty()
        val homeViewModel by lazy {
            ViewModelProvider(this)[HomeViewModel::class.java].apply {
                if (!isExternalBookOpen && !requestedOpenHiddenLibrary && requestedOpenBookId == null) {
                    deferLibraryMaintenanceUntilFirstFrame()
                } else onStartupFrameDrawn()
            }
        }
        val directDestinationAtLaunch = requestedOpenBookId != null || requestedOpenHiddenLibrary
        val splashEnabledAtLaunch = if (isExternalBookOpen || directDestinationAtLaunch) {
            false
        } else if (intent.hasExtra(LaunchThemeController.EXTRA_SPLASH_ENABLED)) {
            intent.getBooleanExtra(LaunchThemeController.EXTRA_SPLASH_ENABLED, false)
        } else {
            LaunchThemeController.splashEnabledSnapshot(this)
        }
        if (BuildConfig.STARTUP_TRACE_ENABLED) StartupTrace.event("main_splash_decision", mapOf("enabled" to splashEnabledAtLaunch, "source" to if (isExternalBookOpen) "external_book" else if (intent.hasExtra(LaunchThemeController.EXTRA_SPLASH_ENABLED)) "intent" else "cache", "snapshot" to LaunchThemeController.splashEnabledSnapshot(this)))
        val launchTheme = LaunchThemeController.themeSnapshot(this)
        val startupNavigationAtLaunch: StartupNavigationSnapshot? = LaunchThemeController.startupNavigationSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val appUiIconStyle by dataStoreManager.appUiIconStyle.collectAsState(initial = AppUiIconStyle.DEFAULT.storedValue)
            // The mirrored value decides this launch; the Application collector refreshes
            // it from DataStore, so a stale mirror is corrected for the next launch.
            val startupNavigation by produceState(startupNavigationAtLaunch, dataStoreManager) {
                if (value == null) value = dataStoreManager.startupNavigationSnapshot.first()
            }
            val appAccentColor by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val globalFontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val liquidGlassTransparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val liquidGlassHdrHighlightEnabled by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val cardOutlinesEnabled by dataStoreManager.cardOutlinesEnabled.collectAsState(initial = launchTheme.cardOutlinesEnabled)
            val coverReadingProgressEnabled by dataStoreManager.coverReadingProgressEnabled.collectAsState(initial = false)
            val showReaderStatusBar by dataStoreManager.showReaderStatusBar.collectAsState(initial = false)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val entranceAnimationsEnabled by dataStoreManager.entranceAnimationsEnabled.collectAsState(initial = true)
            val motionPreferenceValue by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val motionPreference = MotionPreference.fromStoredValue(motionPreferenceValue)
            val startupMotion by rememberUpdatedState(motionPreference)
            val bookOpenTransition by dataStoreManager.bookOpenTransition.collectAsState(
                initial = app.shufang.reader.domain.model.BookOpenTransition.HERO.storedValue
            )
            val eInkModeEnabled by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val predictiveBackEnabled by dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled)
            val isDark = if (eInkModeEnabled) {
                false
            } else when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> systemDarkMode
            }
            val liquidGlassCapability = rememberLiquidGlassCapability(eInkModeEnabled, LocalView.current)
            val storedAppTheme = effectiveAppTheme(appTheme, liquidGlassCapability)
            // M2-A：旧四主题中的 lumi_chan / liquid_glass 统一归一为随身书房冷灰白扁平主题，
            // 仅保留 Material You 可选；彻底关闭页面级实时折射玻璃。
            val effectiveAppTheme = if (storedAppTheme == "material3") "material3" else "lumi"
            val isLiquidGlass = !eInkModeEnabled && effectiveAppTheme == "liquid_glass"
            val mainBackdrop = rememberLayerBackdrop()

            // 条款/政策更新弹窗状态
            var policyDialog by remember { mutableStateOf<PendingPolicyUpdate?>(null) }
            val preloadStartupTabs = splashEnabledAtLaunch && !launchTheme.eInkModeEnabled
            var splashPending by remember { mutableStateOf(preloadStartupTabs) }
            var mountStartupContent by remember { mutableStateOf(!preloadStartupTabs) }
            var splashTransitionRunning by remember { mutableStateOf(false) }
            var startupContentReady by remember { mutableStateOf(false) }
            val directDestination = requestedOpenBookId != null || requestedOpenHiddenLibrary
            val showSplash = splashPending && !eInkModeEnabled && !directDestination
            val splashProgress = remember { Animatable(0f) }
            val splashFrame by remember { derivedStateOf { brandedSplashFrame(splashProgress.value) } }

            if (BuildConfig.STARTUP_TRACE_ENABLED) {
                LaunchedEffect(showSplash, eInkModeEnabled) {
                    StartupTrace.event("splash_visibility_decision", mapOf("showSplash" to splashPending, "eInkMode" to eInkModeEnabled, "visible" to showSplash))
                }
                LaunchedEffect(startupNavigation, startupContentReady) {
                    StartupTrace.event("main_content_readiness", mapOf("startupScreen" to startupNavigation?.screen, "bookshelfLayoutReady" to (startupNavigation != null), "contentPlaced" to startupContentReady))
                }
            }
            LaunchedEffect(eInkModeEnabled, directDestination) {
                if (showSplash && !mountStartupContent) {
                    // Present the animated drawable before composing and laying out the tabs.
                    withFrameNanos { }
                    withFrameNanos { }
                }
                mountStartupContent = true
                if (showSplash) {
                    awaitBrandedSplashExit(snapshotFlow { startupContentReady })
                    // Allow the settled tab and its controls to render after the hidden
                    // tabs have stopped drawing and before the splash lets them show.
                    withFrameNanos { }
                    withFrameNanos { }
                    val motion = startupMotion
                    if (motion.motionEnabled) {
                        splashTransitionRunning = true
                        splashProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = (BRANDED_SPLASH_TRANSITION_MS * motion.visualDurationScale).roundToInt(),
                                easing = LinearEasing
                            )
                        )
                    }
                }
                splashPending = false
            }

            val startupInteractive = startupContentReady && !showSplash
            if (!isExternalBookOpen) {
                ReportDrawnWhen { startupInteractive }
                LaunchedEffect(startupInteractive) {
                    if (startupInteractive) {
                        withFrameNanos { }
                        withFrameNanos { }
                        homeViewModel.onStartupFrameDrawn()
                        if (!preloadStartupTabs) {
                            app.shufang.reader.util.performance.ReaderClassWarmup.prepare(classLoader)
                        }
                    }
                }
            }

            // 监听后台检查结果
            val pending = pendingPolicyUpdate
            if (pending != null && policyDialog == null) {
                policyDialog = pending
                pendingPolicyUpdate = null
            }

            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle.collectAsState(initial = launchTheme.menuAnimationStyle)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle
                .collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality
                .collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled
                .collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            // 主 Compose 根统一提供随身书房（Shufang）三态 Token：随暗色 / OLED 主题状态实时联动。
            val shufangMode = when {
                eInkModeEnabled -> ShufangThemeMode.MORNING_WHITE
                isDark -> ShufangThemeMode.OLED_BLACK
                else -> ShufangThemeMode.COOL_GRAY
            }
            ShufangTheme(mode = shufangMode) {
            EBookReaderTheme(
                themePageGroup = app.shufang.reader.ui.theme.AppPageGroup.GLOBAL,
                liquidGlassStyle = liquidGlassStyle,
                liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                reduceTransparencyEnabled = reduceTransparencyEnabled,
                menuAnimationStyle = app.shufang.reader.domain.model.MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                darkTheme = isDark,
                dynamicColor = effectiveAppTheme == "material3",
                appTheme = app.shufang.reader.ui.theme.normalizeShufangAppTheme(effectiveAppTheme),
                appUiIconStyle = AppUiIconStyle.fromStoredValue(appUiIconStyle),
                appAccentColor = appAccentColor,
                liquidGlassTransparency = liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = liquidGlassHdrHighlightEnabled && !eInkModeEnabled,
                cardOutlinesEnabled = cardOutlinesEnabled,
                coverReadingProgressEnabled = coverReadingProgressEnabled,
                eInkMode = eInkModeEnabled,
                appFontSize = appFontSize,
                globalFontMode = globalFontMode,
                motionPreference = motionPreference
            ) {
                val requestLocalNetworkPermission = rememberLocalNetworkPermissionGate(
                    accessManager = localNetworkAccessManager,
                    onPermissionGranted = webdavAutoSyncScheduler::onLocalNetworkPermissionGranted
                )
                LaunchedEffect(Unit) {
                    val config = dataStoreManager.webdavConfig.first()
                    pendingWebdavSyncUpgrade = webdavSyncUpgradeStore.shouldPrompt(config)
                    if (config.enabled && config.serverUrl.isNotBlank() && !pendingWebdavSyncUpgrade) {
                        requestLocalNetworkPermission(
                            config.serverUrl,
                            {},
                            {
                                Toast.makeText(
                                    this@MainActivity,
                                    R.string.webdav_error_local_network_permission,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        )
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    LiquidGlassDialogHost(
                        modifier = Modifier.fillMaxSize(),
                        backdrop = mainBackdrop.takeIf { isLiquidGlass }
                    ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val navController = rememberNavController()
                        val navCurrentEntry by navController.currentBackStackEntryAsState()
                        val navVisibleEntries by navController.visibleEntries.collectAsState()
                        // 阅读页（EPUB/TXT/PDF 共用 reader/{bookId} 路由）禁止弹出全局启动弹窗：
                        // 弹窗会切换主内容 layerBackdrop 导致阅读内容闪烁，退出阅读页后补显示。
                        val onReaderRoute = !app.shufang.reader.ui.navigation.navigationBackdropCaptureAllowed(
                            navCurrentEntry?.destination?.route,
                            navVisibleEntries.map { it.destination.route }
                        )
                        val canShowStartupDialog = !onReaderRoute && !showSplash
                        val globalGlassDialogVisible = canShowStartupDialog && (
                            pendingAppUpdate != null ||
                                policyDialog != null ||
                                pendingWebdavSyncUpgrade ||
                                // 外部导入询问弹窗也是玻璃容器，同样需要在它显示期间捕获主内容，
                                // 否则玻璃表面拿到的是一份没有内容的 backdrop，只剩半透明底色。
                                pendingExternalImportUris.isNotEmpty())
                        app.shufang.reader.ui.layout.AdaptiveWindowLayout(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (BuildConfig.BUILD_TYPE in BENCHMARK_BUILD_TYPES && startupInteractive) {
                                    Modifier.semantics { testTagsAsResourceId = true }.testTag("startup_content_interactive")
                                } else Modifier)
                                .then(app.shufang.reader.util.diagnostics.startupTraceModifier(
                                    if (startupNavigation != null) "main_content" else "main_loading"
                                ))
                                .then(
                                    if (isLiquidGlass && globalGlassDialogVisible) {
                                        Modifier.layerBackdrop(mainBackdrop)
                                    } else {
                                        Modifier
                                    }
                                )
                                .graphicsLayer {
                                    val frame = if (showSplash && splashTransitionRunning) splashFrame else null
                                    alpha = frame?.let { maxOf(it.contentAlpha, 0.001f) } ?: 1f
                                    scaleX = frame?.contentScale ?: 1f
                                    scaleY = scaleX
                                }
                        ) {
                            startupNavigation?.takeIf { mountStartupContent }?.let { navigation ->
                                val startupRoute = when (navigation.screen) {
                                    DataStoreManager.STARTUP_SCREEN_BOOKSHELF -> Screen.Bookshelf.route
                                    DataStoreManager.STARTUP_SCREEN_STATISTICS -> Screen.Statistics.route
                                    else -> Screen.Home.route
                                }
                                MainNavGraph(
                                    showReaderStatusBar = showReaderStatusBar,
                                    navController = navController,
                                    startDestination = startupRoute,
                                    initialBookshelfLayoutMode = navigation.bookshelfLayoutMode,
                                    precomposeInactiveTabs = preloadStartupTabs,
                                    prepareStartupTabs = showSplash,
                                    homeViewModel = homeViewModel,
                                    reduceTabSamplingInMotion = BuildConfig.DEBUG &&
                                        intent.getBooleanExtra("measure_tab_motion_sampling", false),
                                    onStartupContentDrawn = if (startupContentReady) null else {
                                        { startupContentReady = true }
                                    },
                                    entranceAnimationsEnabled = entranceAnimationsEnabled &&
                                        motionPreferenceValue != "reduced" &&
                                        !showSplash && !eInkModeEnabled,
                                    bookOpenUsesHeroTransition = bookOpenTransition ==
                                        app.shufang.reader.domain.model.BookOpenTransition.HERO.storedValue,
                                    predictiveBackEnabled = predictiveBackEnabled && !eInkModeEnabled,
                                    requestedOpenBookId = requestedOpenBookId,
                                    requestedReloadBookId = requestedReloadBookId,
                                    readingPositionReloadToken = readingPositionReloadToken,
                                    requestedOpenBookDirect = requestedOpenBookDirect,
                                    requestedOpenBookshelf = requestedOpenBookshelf,
                                    requestedOpenStatistics = requestedOpenStatistics,
                                    onOpenStatisticsRequestConsumed = { requestedOpenStatistics = false },
                                    requestedOpenFolderId = requestedOpenFolderId,
                                    requestedOpenHiddenLibrary = requestedOpenHiddenLibrary,
                                    onOpenHiddenLibraryRequestConsumed = { requestedOpenHiddenLibrary = false },
                                    onOpenBookRequestConsumed = {
                                        requestedOpenBookId = null
                                        requestedOpenBookDirect = false
                                    },
                                    onOpenBookshelfRequestConsumed = {
                                        requestedOpenBookshelf = false
                                        requestedOpenFolderId = null
                                    },
                                    requestedBrowserUrl = pendingBrowserUrl,
                                    onBrowserRequestConsumed = { pendingBrowserUrl = null }
                                )
                            }
                        }

                    // Startup dialog priority: app update > policy > sync upgrade.
                    // 阅读页不渲染启动弹窗，避免 layerBackdrop 切换导致内容闪烁。
                    val appUpdate = pendingAppUpdate
                    when {
                        canShowStartupDialog && appUpdate != null -> {
                            AppUpdateDialog(
                                appVersion = appUpdate.appVersion,
                                downloadUrl = appUpdate.releaseUrl,
                                updateTitle = appUpdate.title,
                                updateMessage = appUpdate.message,
                                changelog = appUpdate.changelog,
                                force = appUpdate.force,
                                isBeta = appUpdate.isBeta,
                                onDownloadStarted = {
                                    if (!appUpdate.force) pendingAppUpdate = null
                                },
                                onLater = {
                                    if (!appUpdate.force) pendingAppUpdate = null
                                },
                                onIgnoreVersion = if (appUpdate.force) null else {
                                    {
                                        lifecycleScope.launch {
                                            dataStoreManager.ignoreAppUpdate(appUpdate.latestVersionCode)
                                        }
                                        pendingAppUpdate = null
                                    }
                                }
                            )
                        }
                        canShowStartupDialog && policyDialog != null -> {
                            val update = policyDialog
                            if (update != null) {
                                PolicyUpdateDialog(
                                    hasTermsUpdate = update.hasTermsUpdate,
                                    termsVersion = update.termsVersion,
                                    hasPrivacyUpdate = update.hasPrivacyUpdate,
                                    privacyVersion = update.privacyVersion,
                                    onAccept = {
                                        lifecycleScope.launch {
                                            dataStoreManager.acceptPolicyVersions(
                                                terms = update.termsVersion.takeIf { update.hasTermsUpdate },
                                                privacy = update.privacyVersion.takeIf { update.hasPrivacyUpdate }
                                            )
                                            policyDialog = null
                                        }
                                    },
                                    onDecline = { finishAffinity() },
                                    onViewTerms = { BundledPolicy.TERMS.open(this@MainActivity, update.termsVersion) },
                                    onViewPrivacy = { BundledPolicy.PRIVACY.open(this@MainActivity, update.privacyVersion) }
                                )
                            }
                        }
                        canShowStartupDialog && pendingWebdavSyncUpgrade &&
                            pendingExternalImportUris.isEmpty() -> {
                            WebdavSyncUpgradeDialog(
                                onOpenSync = {
                                    lifecycleScope.launch { webdavSyncUpgradeStore.acknowledge() }
                                    pendingWebdavSyncUpgrade = false
                                    startActivity(DetailActivity.createIntent(this@MainActivity, "webdav"))
                                },
                                onDismiss = {
                                    lifecycleScope.launch { webdavSyncUpgradeStore.acknowledge() }
                                    pendingWebdavSyncUpgrade = false
                                }
                            )
                        }
                    }

                    // 外部打开书籍：授权过文件夹时先问用户复制进应用还是移动进授权夹。
                    if (pendingExternalImportUris.isNotEmpty()) {
                        ExternalImportChoiceDialog(
                            fileCount = pendingExternalImportUris.size,
                            folders = pendingExternalImportFolders,
                            onCopyIntoApp = {
                                val uris = pendingExternalImportUris
                                pendingExternalImportUris = emptyList()
                                pendingExternalImportFolders = emptyList()
                                runExternalImport(
                                    uris = uris,
                                    mode = ExternalImportMode.COPY_INTO_APP,
                                    targetTreeUri = null
                                )
                            },
                            onMoveToFolder = { folder ->
                                val uris = pendingExternalImportUris
                                pendingExternalImportUris = emptyList()
                                pendingExternalImportFolders = emptyList()
                                runExternalImport(
                                    uris = uris,
                                    mode = ExternalImportMode.MOVE_TO_AUTHORIZED,
                                    targetTreeUri = folder.treeUri
                                )
                            },
                            onDismiss = {
                                pendingExternalImportUris = emptyList()
                                pendingExternalImportFolders = emptyList()
                            }
                        )
                    }

                        if (showSplash) {
                            SplashScreen(
                                breathing = true,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) awaitPointerEvent().changes.forEach { it.consume() }
                                        }
                                    }
                                    .graphicsLayer {
                                        val frame = splashFrame
                                        alpha = frame.splashAlpha
                                        scaleX = frame.splashScale
                                        scaleY = frame.splashScale
                                    }
                            )
                        }
                    }
                    }
                }
            }
            }
        }
    }

    private fun Configuration.isNightModeEnabled(): Boolean {
        return (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    /** Load the remote configuration (update / policy versions). */
    private fun performStartupUpdateCheck() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val terms = BundledPolicy.TERMS.version
                val privacy = BundledPolicy.PRIVACY.version
                val needsTerms = dataStoreManager.acceptedTermsVersion.first() < terms
                val needsPrivacy = dataStoreManager.acceptedPrivacyVersion.first() < privacy
                if (needsTerms || needsPrivacy) {
                    withContext(Dispatchers.Main) {
                        pendingPolicyUpdate = PendingPolicyUpdate(needsTerms, terms, needsPrivacy, privacy)
                    }
                    dataStoreManager.hasAcceptedBundledPolicies.first { it }
                }
                val config = UpdateChecker.fetchUpdateConfig() ?: return@launch
                val packageInfo = try {
                    packageManager.getPackageInfo(packageName, 0)
                } catch (_: Exception) { null }
                val currentVersion = packageInfo?.versionName ?: "1.0"
                val currentVersionCode = packageInfo?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 0L

                val acceptedTerms = dataStoreManager.acceptedTermsVersion.first()
                val acceptedPrivacy = dataStoreManager.acceptedPrivacyVersion.first()
                val ignoredAppUpdateVersionCode = dataStoreManager.ignoredAppUpdateVersionCode.first()
                val updateChannel = dataStoreManager.appUpdateChannel.first()

                val result = UpdateChecker.evaluate(
                    config = config,
                    currentVersion = currentVersion,
                    currentVersionCode = currentVersionCode,
                    acceptedTerms = acceptedTerms,
                    acceptedPrivacy = acceptedPrivacy,
                    channel = updateChannel
                )

                val nextAppUpdate = result
                    .takeIf {
                        it.hasAppUpdate && !(
                                !it.isForceUpdate &&
                                        it.latestVersionCode > 0L &&
                                        it.latestVersionCode == ignoredAppUpdateVersionCode
                                )
                    }
                    ?.let {
                        PendingAppUpdate(
                            appVersion = it.appVersion,
                            latestVersionCode = it.latestVersionCode,
                            title = it.updateTitle,
                            message = it.updateMessage,
                            changelog = it.changelog,
                            releaseUrl = it.releaseUrl,
                            force = it.isForceUpdate,
                            isBeta = it.isBeta
                        )
                    }
                val nextPolicy = if (result.hasTermsUpdate || result.hasPrivacyUpdate) {
                    PendingPolicyUpdate(
                        hasTermsUpdate = result.hasTermsUpdate,
                        termsVersion = result.termsVersion,
                        hasPrivacyUpdate = result.hasPrivacyUpdate,
                        privacyVersion = result.privacyVersion
                    )
                } else {
                    null
                }

                withContext(Dispatchers.Main) {
                    pendingAppUpdate = nextAppUpdate
                    pendingPolicyUpdate = nextPolicy
                }
            } catch (_: Exception) {
                // Fail silently so startup is not blocked.
            }
        }
    }
}
