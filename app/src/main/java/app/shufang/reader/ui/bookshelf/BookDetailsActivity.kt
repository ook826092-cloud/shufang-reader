@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 书籍详情页：
// Apple Books 风格：纯白 16dp 分组卡 + 0.5dp 左缩进细线 + 底部纯白胶囊动作条 + 44dp 圆钮，
// 去掉 LiquidGlassSurface / LiquidGlassButton / LiquidGlassIconButton / 自绘大圆角卡片流。

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.ActivityDuration
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookDeleteMode
import app.shufang.reader.shufang.ui.HardcoverBookCover
import app.shufang.reader.ui.components.AppDialogAction
import app.shufang.reader.ui.components.AppDialogActionRole
import app.shufang.reader.ui.components.AppMochiToastHost
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.CloudAwareBookDeleteDialog
import app.shufang.reader.ui.components.ConfigurableActivityBack
import app.shufang.reader.ui.animation.finishWithPush
import app.shufang.reader.ui.home.HomeViewModel
import app.shufang.reader.ui.components.activityDurationText
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.MotionPreference
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.normalizeShufangAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import app.shufang.reader.util.FileUtils
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import androidx.lifecycle.viewModelScope
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiTextField
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class BookDetailsActivity : ComponentActivity() {
    companion object {
        const val EXTRA_BOOK_ID = "bookId"
        fun start(context: Context, bookId: String) =
            context.startActivity(Intent(context, BookDetailsActivity::class.java).putExtra(EXTRA_BOOK_ID, bookId))
    }

    @Inject lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(app.shufang.reader.util.LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val bookId = intent.getStringExtra(EXTRA_BOOK_ID).orEmpty()
        val launchTheme = app.shufang.reader.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val accent by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val font by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val transparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val hdr by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val eInk by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val predictiveBack by dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled)
            val isDark = if (eInk) false else when (darkMode) { "dark" -> true; "light" -> false; else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES }
            val capability = rememberLiquidGlassCapability(eInk, LocalView.current)
            val resolvedTheme = effectiveAppTheme(appTheme, capability)
            val motion by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle.collectAsState(initial = launchTheme.menuAnimationStyle)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle.collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality.collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled.collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            EBookReaderTheme(
                liquidGlassStyle = liquidGlassStyle,
                liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                reduceTransparencyEnabled = reduceTransparencyEnabled,
                menuAnimationStyle = app.shufang.reader.domain.model.MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                motionPreference = MotionPreference.fromStoredValue(motion),
                darkTheme = isDark,
                dynamicColor = resolvedTheme == "material3",
                appTheme = normalizeShufangAppTheme(appTheme),
                shufangBackgroundScene = app.shufang.reader.ui.theme.ShufangBackgroundScene.SECONDARY,
                themePageGroup = app.shufang.reader.ui.theme.AppPageGroup.LIBRARY,
                appAccentColor = accent,
                liquidGlassTransparency = transparency,
                liquidGlassHdrHighlightEnabled = hdr && !eInk,
                eInkMode = eInk,
                appFontSize = appFontSize,
                globalFontMode = font
            ) {
                AppMochiToastHost()
                ConfigurableActivityBack(predictiveBackEnabled = predictiveBack, onBack = { finishWithPush() })
                BookDetailsScreen(
                    bookId = bookId,
                    onBack = { finishWithPush() },
                    onOpenReader = { id ->
                        startActivity(Intent(this@BookDetailsActivity, app.shufang.reader.MainActivity::class.java).putExtra(app.shufang.reader.MainActivity.EXTRA_OPEN_BOOK_ID, id))
                        finish()
                    }
                )
            }
        }
    }
}

data class BookDetailsUiState(
    val book: Book? = null,
    val totalReadingTime: Long = 0L,
    val activeDays: Int = 0,
    val bookmarkCount: Int = 0,
    val noteCount: Int = 0,
    val isLoading: Boolean = true,
    val review: String = "",
    val reviewRating: Float = 0f,
    val activityDuration: ActivityDuration = ActivityDuration()
)

@HiltViewModel
class BookDetailsViewModel @Inject constructor(
    private val bookRepository: app.shufang.reader.domain.repository.BookRepository,
    private val readingRepository: app.shufang.reader.domain.repository.ReadingRepository,
    private val dataStoreManager: DataStoreManager
) : androidx.lifecycle.ViewModel() {
    private val _uiState = kotlinx.coroutines.flow.MutableStateFlow(BookDetailsUiState())
    val uiState = _uiState.asStateFlow()
    fun load(bookId: String) {
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                kotlinx.coroutines.flow.combine(
                    bookRepository.getAllBooks(),
                    readingRepository.getActivityDurationByBookId(bookId),
                    readingRepository.getActiveDaysByBookId(bookId),
                    readingRepository.getBookmarksByBookId(bookId),
                    readingRepository.getNotesByBookId(bookId)
                ) { books, duration, days, bookmarks, notes ->
                    BookDetailsUiState(
                        books.firstOrNull { it.id == bookId }, duration.totalDuration, days,
                        bookmarks.size, notes.count { !it.isInkStroke }, false, activityDuration = duration
                    )
                },
                dataStoreManager.bookReview(bookId),
                dataStoreManager.bookReviewRating(bookId)
            ) { state, review, rating -> state.copy(review = review, reviewRating = rating) }
                .collect { _uiState.value = it }
        }
    }
}

@Composable
fun BookDetailsScreen(
    bookId: String,
    onBack: () -> Unit,
    onOpenReader: (String) -> Unit,
    detailsViewModel: BookDetailsViewModel = hiltViewModel(),
    homeViewModel: HomeViewModel = hiltViewModel()
) {
    val details by detailsViewModel.uiState.collectAsState()
    val library by homeViewModel.uiState.collectAsState()
    var editing by remember { mutableStateOf(false) }
    var tagsOpen by remember { mutableStateOf(false) }
    var moveOpen by remember { mutableStateOf(false) }
    var coverOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    val blockedUploads by homeViewModel.blockedUploadIds.collectAsState()
    LaunchedEffect(bookId, details.book?.remoteFileName) { homeViewModel.loadCloudCopyState() }
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    LaunchedEffect(bookId) { detailsViewModel.load(bookId) }
    val book = details.book ?: return
    val currentFolderId = library.bookFolderLinks.firstOrNull { it.bookId == book.id }?.folderId
    val folderName = currentFolderId?.let { id -> folderPath(library.folders, id).joinToString(" / ") { it.name } }
        ?: stringResource(R.string.library_root)
    val tags = library.bookTagLinks.filter { it.bookId == book.id }
        .mapNotNull { link -> library.tags.firstOrNull { it.id == link.tagId } }
    var coverTarget by remember { mutableStateOf<Book?>(null) }
    var pendingCrossStorageMove by remember { mutableStateOf<PendingCrossStorageBookMove?>(null) }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        coverTarget?.let { target -> if (uri != null) homeViewModel.updateCustomCover(target, uri) }
        coverTarget = null
    }
    LaunchedEffect(library.folderMessage) {
        val message = library.folderMessage ?: return@LaunchedEffect
        AppToastBus.show(message, long = true)
        homeViewModel.clearFolderMessage()
    }

    fun completeBookMove(request: PendingCrossStorageBookMove, allowCrossStorageMove: Boolean) {
        homeViewModel.moveBooksToFolder(
            bookIds = request.bookIds,
            targetFolderId = request.targetFolderId,
            allowCrossStorageMove = allowCrossStorageMove
        ) { success ->
            if (success) {
                moveOpen = false
                AppToastBus.show(
                    resources.getString(R.string.folder_move_success, request.bookIds.size, request.targetName)
                )
            }
        }
    }

    fun requestBookMove(targetFolderId: String?) {
        val targetName = targetFolderId
            ?.let { id -> library.folders.firstOrNull { it.id == id }?.name }
            ?: resources.getString(R.string.library_root)
        val request = PendingCrossStorageBookMove(setOf(book.id), targetFolderId, false, targetName)
        if (homeViewModel.requiresCrossStorageMoveConfirmation(setOf(book.id), targetFolderId)) {
            pendingCrossStorageMove = request
        } else {
            completeBookMove(request, allowCrossStorageMove = false)
        }
    }

    Box(Modifier.fillMaxSize().background(AppColors.PageBg)) {
        Column(Modifier.fillMaxSize()) {
            ShelfPageHeader(title = stringResource(R.string.book_details), onBack = onBack)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        BookHero(book, folderName, onCover = { coverOpen = true })
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MetricGrid(
                                book, details.totalReadingTime, details.activeDays,
                                details.bookmarkCount, details.noteCount
                            )
                            Text(
                                text = stringResource(
                                    R.string.activity_duration_breakdown,
                                    activityDurationText(details.activityDuration.readingDuration),
                                    activityDurationText(details.activityDuration.listeningDuration)
                                ),
                                fontSize = 12.sp,
                                color = AppColors.TextSecondary,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    item {
                        ReviewEntryCard(details.review, details.reviewRating) {
                            BookReviewActivity.start(context, book.id, book.title, book.author, book.coverPath)
                        }
                    }
                    item { app.shufang.reader.ui.statistics.BookReadingArchive(book.id) }
                    if (app.shufang.reader.edition.editionHasReadingJournal) {
                        item { app.shufang.reader.edition.EditionBookJournalEntry(book.id) }
                    }
                    if (app.shufang.reader.edition.editionHasForeignLanguageMode) {
                        item { app.shufang.reader.edition.EditionBookVocabularyEntry(book.id) }
                    }
                    item {
                        InfoCard(
                            book = book,
                            folder = folderName,
                            tags = tags.joinToString { it.name },
                            onEdit = { editing = true },
                            onTags = { tagsOpen = true },
                            onMove = { moveOpen = true },
                            cloudRemoved = book.id in blockedUploads,
                            onReupload = { homeViewModel.reuploadBook(book) }
                        )
                    }
                }
            }
        }
        FloatingDetailTag(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
            onDelete = { if (!library.isBookDeleteInProgress) deleteOpen = true },
            onEdit = { editing = true },
            onMove = { moveOpen = true },
            onNotes = {
                context.startActivity(
                    Intent(context, BookNotesActivity::class.java).putExtra(BookNotesActivity.EXTRA_BOOK_ID, book.id)
                )
            },
            onRead = { onOpenReader(book.id) }
        )
    }

    if (editing) EditBookDialog(book, homeViewModel) { editing = false }
    if (tagsOpen) BookTagBottomSheet(
        library.tags,
        library.bookTagLinks.filter { it.bookId == book.id }.map { it.tagId }.toSet(),
        { tagsOpen = false },
        { tag, checked -> homeViewModel.setBookTag(book.id, tag.id, checked) },
        { name, parent -> homeViewModel.createAndAssignTag(book.id, name, parent) },
        { tag, children -> homeViewModel.deleteTag(tag.id, children) },
        bookId = book.id
    )
    if (moveOpen) FolderMoveSheet(
        library.folders, 1, currentFolderId, { moveOpen = false },
        { name, parent -> homeViewModel.createFolder(name, parent) }
    ) { target -> requestBookMove(target) }
    pendingCrossStorageMove?.let { request ->
        MochiDialog(
            visible = true,
            onDismissRequest = { pendingCrossStorageMove = null },
            title = stringResource(R.string.folder_cross_storage_confirmation_title),
            actions = persistentListOf(
                MochiDialogAction(
                    label = stringResource(R.string.confirm),
                    role = MochiDialogActionRole.Primary,
                    onClick = {
                        pendingCrossStorageMove = null
                        completeBookMove(request, allowCrossStorageMove = true)
                    }
                ),
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                    onClick = { pendingCrossStorageMove = null }
                )
            )
        ) {
            Text(
                text = stringResource(R.string.folder_cross_storage_confirmation_message),
                color = AppColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        }
    }
    if (coverOpen) CustomCoverSourceSheet(
        book,
        { coverOpen = false },
        { coverOpen = false; coverTarget = book; coverPicker.launch("image/*") },
        { coverOpen = false; CoverSearchActivity.start(context, book.id, book.title) }
    )
    if (deleteOpen) CloudAwareBookDeleteDialog(
        bookCount = 1,
        hasRemoteBooks = book.remoteFileName != null,
        hasLocalCopies = !book.isCloudOnly,
        onDismiss = { deleteOpen = false },
        onDelete = { mode: BookDeleteMode ->
            deleteOpen = false
            homeViewModel.deleteBook(book, mode) { removed, message ->
                if (message != null) {
                    AppToastBus.show(message, long = true)
                    homeViewModel.clearError()
                }
                if (removed) onBack()
            }
        }
    )
}

@Composable
private fun BookHero(book: Book, folder: String, onCover: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(104.dp, 148.dp)
                .shelfPress(interactionSource, pressedScale = 0.97f, label = "detailCoverPress")
                .clip(AppRoundedCornerShape(4.dp))
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onCover
                )
        ) {
            HardcoverBookCover(
                title = book.title,
                coverModel = book.coverPath,
                author = book.author,
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = book.title,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.sp,
                color = AppColors.TextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${book.format.name} · ${book.author}",
                fontSize = 15.sp,
                color = AppColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = folder,
                fontSize = 13.sp,
                color = AppColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val progress = book.readingProgress.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(AppColors.Divider, CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(AppColors.Accent, CircleShape)
                )
            }
            Text(
                text = app.shufang.reader.ui.components.formatReadingProgressPercent(progress),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = AppColors.Accent
            )
        }
    }
}

@Composable
private fun MetricGrid(book: Book, duration: Long, days: Int, bookmarks: Int, notes: Int) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val metrics = listOf(
        stringResource(R.string.book_detail_progress) to AnnotatedString("${(book.readingProgress * 100).toInt()}%"),
        stringResource(R.string.book_detail_reading_time) to compactReadingDuration(duration, AppColors.TextSecondary),
        stringResource(R.string.book_detail_notes) to AnnotatedString(notes.toString()),
        stringResource(R.string.book_detail_bookmarks) to AnnotatedString(bookmarks.toString()),
        stringResource(R.string.book_detail_active_days) to AnnotatedString(days.toString()),
        stringResource(R.string.book_detail_file_size) to AnnotatedString(
            remember(book.filePath, book.remoteFileSize, locale) { fileSize(context, book, locale) }
        )
    )
    ShelfGroupCard {
        metrics.chunked(3).forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) ShelfHairline(startInset = 0.dp)
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (label, value) ->
                    Column(
                        modifier = Modifier.weight(1f).padding(vertical = 14.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = value,
                            fontSize = 20.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.TextPrimary,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            color = AppColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(
    book: Book, folder: String, tags: String, onEdit: () -> Unit, onTags: () -> Unit, onMove: () -> Unit,
    cloudRemoved: Boolean, onReupload: () -> Unit
) {
    val context = LocalContext.current
    ShelfGroupCard {
        DetailRow(
            stringResource(R.string.book_detail_file_name),
            remember(book.filePath, book.remoteFileName, book.sourceDisplayName) { fileName(context, book) },
            false
        )
        DetailRow(stringResource(R.string.book_title_label), book.title, true, onEdit)
        DetailRow(stringResource(R.string.book_author_label), book.author, true, onEdit)
        DetailRow(stringResource(R.string.book_detail_format), book.format.name, false)
        DetailRow(stringResource(R.string.book_detail_folder), folder, true, onMove)
        DetailRow(stringResource(R.string.add_tag), tags.ifBlank { stringResource(R.string.book_detail_none) }, true, onTags)
        DetailRow(
            stringResource(R.string.book_detail_storage),
            when {
                book.isCloudOnly -> stringResource(R.string.book_detail_cloud_only)
                book.remoteFileName != null -> stringResource(R.string.book_detail_synced)
                cloudRemoved -> stringResource(R.string.book_detail_cloud_removed)
                else -> stringResource(R.string.book_detail_local)
            },
            cloudRemoved && !book.isCloudOnly && book.remoteFileName == null,
            onReupload
        )
        DetailRow(stringResource(R.string.book_detail_imported), dateText(book.createdAt), false)
        DetailRow(stringResource(R.string.book_detail_last_read), dateText(book.lastReadTime), false)
        LocationDetailRow(book.filePath)
        if (book.format.isWord && !book.isCloudOnly && !book.isMissing && book.filePath.isNotBlank()) {
            DetailRow(stringResource(R.string.word_share_original), book.format.name, true) {
                shareWordOriginal(context, book)
            }
        }
    }
}

private fun shareWordOriginal(context: Context, book: Book) {
    val location = book.filePath
    val mime = if (book.format == app.shufang.reader.domain.model.BookFormat.DOCX) {
        app.shufang.reader.domain.model.BookFormat.DOCX_MIME
    } else app.shufang.reader.domain.model.BookFormat.DOC_MIME
    runCatching {
        val uri = if (app.shufang.reader.util.BookFileAccess.isContentUri(location)) Uri.parse(location)
        else FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(location))
        val share = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, book.sourceDisplayName ?: book.title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(share, context.getString(R.string.word_share_original)))
    }.onFailure {
        AppToastBus.show(context.getString(R.string.word_error_io))
    }
}

@Composable
internal fun ReviewEntryCard(review: String, rating: Float, onEdit: () -> Unit) {
    val shape = AppRoundedCornerShape(16.dp)
    val (actionColor, _) = reviewActionColors()
    val hasReview = review.isNotBlank() || rating > 0f
    val fullText = remember(review) { review.trim() }
    val preview = remember(review) { reviewPreviewText(review) }
    var expanded by rememberSaveable(review) { mutableStateOf(false) }
    var truncated by remember(review) { mutableStateOf(false) }
    val canExpand = truncated || expanded || preview != fullText
    val onCardClick: (() -> Unit)? = when {
        preview.isEmpty() -> onEdit
        canExpand -> ({ expanded = !expanded })
        else -> null
    }
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardBg, shape)
            .then(
                if (onCardClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onCardClick
                    )
                } else Modifier
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.book_review),
                modifier = Modifier.weight(1f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary
            )
            ReviewEditButton(hasReview, actionColor, onEdit)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            repeat(5) { index ->
                ReviewStar((rating - index).coerceIn(0f, 1f), reviewStarEmptyColor, reviewStarFillColor, Modifier.size(18.dp))
                if (index < 4) Spacer(Modifier.width(2.dp))
            }
            if (hasReview) {
                Spacer(Modifier.width(8.dp))
                val label = reviewRatingLabel(rating)
                val primary = AppColors.TextPrimary
                val secondary = AppColors.TextSecondary
                val unrated = stringResource(R.string.book_review_unrated)
                Text(
                    text = buildAnnotatedString {
                        if (label == null) {
                            withStyle(SpanStyle(color = secondary)) { append(unrated) }
                        } else {
                            withStyle(SpanStyle(color = primary, fontWeight = FontWeight.SemiBold)) {
                                append(formatReviewScore(rating))
                            }
                            withStyle(SpanStyle(color = secondary)) { append(" · $label") }
                        }
                    },
                    fontSize = 14.sp
                )
            }
        }
        if (preview.isNotEmpty()) {
            ReviewExcerpt(if (expanded) fullText else preview, expanded, actionColor) { truncated = true }
        } else {
            Text(
                text = stringResource(if (hasReview) R.string.book_review_hint else R.string.book_review_subtitle),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = AppColors.TextSecondary
            )
        }
    }
}

@Composable
private fun ReviewEditButton(hasReview: Boolean, actionColor: Color, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val container = if (hasReview) actionColor.copy(alpha = 0.12f) else actionColor
    val content = if (hasReview) actionColor else Color.White
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .shelfPress(interactionSource, pressedScale = 0.96f, label = "reviewEditButton")
            .clip(CircleShape)
            .background(container, CircleShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        ControlIcon(AppIcons.PencilSimple, contentDescription = null, modifier = Modifier.size(14.dp), tint = content)
        Text(
            text = stringResource(if (hasReview) R.string.book_review_edit else R.string.book_review_write),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ReviewExcerpt(text: String, expanded: Boolean, accent: Color, onTruncated: () -> Unit) {
    val barColor = accent.copy(alpha = 0.6f)
    Text(
        text = text,
        onTextLayout = { if (!expanded && it.hasVisualOverflow) onTruncated() },
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val barWidth = 3.dp.toPx()
                val centerX = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) {
                    size.width - barWidth / 2f
                } else {
                    barWidth / 2f
                }
                drawLine(
                    color = barColor,
                    start = androidx.compose.ui.geometry.Offset(centerX, 0f),
                    end = androidx.compose.ui.geometry.Offset(centerX, size.height),
                    strokeWidth = barWidth,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
            .padding(start = 3.dp + 10.dp),
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = AppColors.TextPrimary,
        maxLines = if (expanded) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun LocationDetailRow(filePath: String) {
    val location = readableBookLocation(
        filePath = filePath,
        internalStorageLabel = stringResource(R.string.book_detail_internal_storage),
        unknownLabel = stringResource(R.string.book_detail_unknown)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .detailHairline()
    ) {
        Text(
            text = stringResource(R.string.book_detail_location),
            fontSize = 15.sp,
            color = AppColors.TextPrimary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = location,
            modifier = Modifier.fillMaxWidth(),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = AppColors.TextSecondary
        )
    }
}

@Composable
internal fun DetailRow(label: String, value: String, clickable: Boolean, onClick: () -> Unit = {}) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = TextStyle(fontSize = 15.sp)
    val valueStyle = TextStyle(fontSize = 14.sp)
    val interactionSource = remember { MutableInteractionSource() }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .then(
                if (clickable) {
                    Modifier
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick
                        )
                        .shelfPress(interactionSource, pressedScale = 0.985f, label = "detailRowPress")
                } else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .detailHairline()
    ) {
        val gap = 16.dp
        val availableWidthPx = with(density) { maxWidth.toPx() }
        val labelWidthPx = remember(label, labelStyle) {
            textMeasurer.measure(label, style = labelStyle, maxLines = 1).size.width.toFloat()
        }
        val valueWidthPx = remember(value, valueStyle) {
            textMeasurer.measure(value, style = valueStyle, maxLines = 1).size.width.toFloat()
        }
        val stack = shouldStackDetailRow(
            labelWidthPx = labelWidthPx,
            valueWidthPx = valueWidthPx,
            availableWidthPx = availableWidthPx,
            gapWidthPx = with(density) { gap.toPx() }
        )
        if (stack) {
            Column(Modifier.fillMaxWidth()) {
                Text(text = label, style = labelStyle, color = AppColors.TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = value,
                    style = valueStyle,
                    color = AppColors.TextSecondary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = label, style = labelStyle, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(gap))
                Text(
                    text = value,
                    style = valueStyle,
                    color = AppColors.TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun Modifier.detailHairline(): Modifier {
    val dividerColor = AppColors.Divider
    return this.drawBehind {
        val stroke = 0.5.dp.toPx()
        drawLine(
            color = dividerColor,
            start = androidx.compose.ui.geometry.Offset(0f, size.height - stroke / 2f),
            end = androidx.compose.ui.geometry.Offset(size.width, size.height - stroke / 2f),
            strokeWidth = stroke
        )
    }
}

internal fun shouldStackDetailRow(
    labelWidthPx: Float,
    valueWidthPx: Float,
    availableWidthPx: Float,
    gapWidthPx: Float
): Boolean = labelWidthPx + valueWidthPx + gapWidthPx > availableWidthPx

@Composable
private fun FloatingDetailTag(
    modifier: Modifier,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onMove: () -> Unit,
    onNotes: () -> Unit,
    onRead: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(AppColors.CardBg, CircleShape)
            .border(0.5.dp, AppColors.Divider, CircleShape)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShelfCircleButton(
            icon = AppIcons.Trash,
            contentDescription = stringResource(R.string.delete),
            onClick = onDelete,
            container = AppColors.BgGray,
            bordered = false,
            tint = AppColors.Destructive,
            size = 44.dp,
            iconSize = 19.dp
        )
        ShelfCircleButton(
            icon = AppIcons.PencilSimple,
            contentDescription = stringResource(R.string.book_detail_edit),
            onClick = onEdit,
            container = AppColors.BgGray,
            bordered = false,
            size = 44.dp,
            iconSize = 19.dp
        )
        ShelfCircleButton(
            icon = AppIcons.FolderSimple,
            contentDescription = stringResource(R.string.move_to_folder),
            onClick = onMove,
            container = AppColors.BgGray,
            bordered = false,
            size = 44.dp,
            iconSize = 19.dp
        )
        ShelfCircleButton(
            icon = AppIcons.Bookmark.regular,
            contentDescription = stringResource(R.string.bookmarks_notes),
            onClick = onNotes,
            container = AppColors.BgGray,
            bordered = false,
            size = 44.dp,
            iconSize = 19.dp
        )
        ReadPillButton(onClick = onRead)
    }
}

@Composable
private fun ReadPillButton(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .height(44.dp)
            .shelfPress(interactionSource, pressedScale = 0.97f, label = "readPillButton")
            .clip(CircleShape)
            .background(AppColors.Accent, CircleShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ControlIcon(
            imageVector = AppIcons.BookOpen,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = stringResource(R.string.book_detail_read),
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun EditBookDialog(book: Book, viewModel: HomeViewModel, onDismiss: () -> Unit) {
    var title by remember(book.id) { mutableStateOf(book.title) }
    var author by remember(book.id) { mutableStateOf(book.author) }
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.edit_book_info),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.cancel),
                role = MochiDialogActionRole.Cancel,
                onClick = onDismiss
            ),
            MochiDialogAction(
                label = stringResource(R.string.confirm),
                role = MochiDialogActionRole.Primary,
                enabled = title.trim().isNotEmpty(),
                onClick = {
                    viewModel.updateBook(book.copy(title = title.trim(), author = author.trim()))
                    onDismiss()
                }
            )
        )
    ) {
        Text(
            text = stringResource(R.string.book_title_label),
            color = AppColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        MochiTextField(
            value = title,
            onValueChange = { title = it },
            placeholder = stringResource(R.string.book_title_original_hint),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.book_author_label),
            color = AppColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        MochiTextField(
            value = author,
            onValueChange = { author = it },
            placeholder = stringResource(R.string.book_author_original_hint),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun fileSize(context: Context, book: Book, locale: Locale): String {
    val sizeBytes = when {
        book.remoteFileSize > 0 -> book.remoteFileSize
        book.filePath.startsWith("content://") -> queryOpenable(context, book.filePath, OpenableColumns.SIZE)?.toLongOrNull()
        else -> runCatching { File(book.filePath).length() }.getOrNull()?.takeIf { it > 0 }
    }
    return sizeBytes?.let { FileUtils.formatFileSize(it, decimalPlaces = 2, locale = locale) } ?: "?"
}

private fun fileName(context: Context, book: Book): String {
    book.remoteFileName?.takeIf { book.isCloudOnly }?.let { return cleanDisplayName(it) }
    book.sourceDisplayName
        ?.takeIf { it.isNotBlank() }
        ?.let { return cleanDisplayName(it) }
    if (!book.filePath.startsWith("content://")) {
        return File(book.filePath).name.ifBlank { book.title }
    }
    queryOpenable(context, book.filePath, OpenableColumns.DISPLAY_NAME)
        ?.takeIf { it.isNotBlank() }
        ?.let { return cleanDisplayName(it) }
    return book.title.ifBlank { "book" }
}

private fun cleanDisplayName(value: String): String {
    val decoded = runCatching { Uri.decode(value) }.getOrDefault(value)
    return decoded.substringAfterLast('/').substringAfterLast('\\').ifBlank { value }
}

private fun queryOpenable(context: Context, uriString: String, column: String): String? = runCatching {
    context.contentResolver.query(Uri.parse(uriString), arrayOf(column), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
    }
}.getOrNull()

private fun dateText(timestamp: Long): String =
    if (timestamp <= 0) "-" else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))

private fun readableBookLocation(filePath: String, internalStorageLabel: String, unknownLabel: String): String {
    if (filePath.isBlank()) return unknownLabel
    val decodedPath = Uri.decode(filePath).replace('\\', '/')
    if (decodedPath.startsWith("content://com.android.externalstorage.documents/")) {
        val documentId = decodedPath.substringAfter("/document/", missingDelimiterValue = "")
        if (documentId.startsWith("primary:")) {
            return "$internalStorageLabel/${documentId.substringAfter(':').trimStart('/')}"
        }
    }
    val normalizedPath = decodedPath.removePrefix("file://")
    val storageRoot = listOf("/storage/emulated/0", "/mnt/sdcard", "/sdcard")
        .firstOrNull { normalizedPath == it || normalizedPath.startsWith("$it/") }
    return if (storageRoot != null) {
        internalStorageLabel + normalizedPath.removePrefix(storageRoot)
    } else {
        normalizedPath
    }
}

internal fun compactReadingDuration(durationMillis: Long, unitColor: Color): AnnotatedString {
    val totalMinutes = java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(durationMillis)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    val values = when {
        hours > 0 -> listOf(hours to "H", minutes to "M")
        minutes > 0 -> listOf(minutes to "M")
        else -> listOf(java.util.concurrent.TimeUnit.MILLISECONDS.toSeconds(durationMillis) to "S")
    }
    return buildAnnotatedString {
        values.forEachIndexed { index, (value, unit) ->
            if (index > 0) append(' ')
            append(value.toString())
            withStyle(SpanStyle(fontSize = 10.sp, color = unitColor, fontWeight = FontWeight.Medium)) {
                append(unit)
            }
        }
    }
}
