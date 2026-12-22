@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M3 第一枪 —— Apple Books 级精装书籍详情页全量重做。
// 顶部冷灰精装大封面舞台 + 居中书名作者出版社/格式徽章 + 1 击直达主操作条（继续阅读 / 红心 / 分享 / 元数据修复）
// + 阅读进度环与字数/章节/时长/文件信息纯白分组细线列表 + 简介折叠 + 书评/阅读档案/信息/底部动作组。
// 大标题随滚动折叠为顶栏小书名；全程 Mochi 控件、零裸 M3、零脏阴影、8 语对称。

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookDeleteMode
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.shufang.ui.HardcoverBookCover
import app.shufang.reader.ui.bookshare.BookShareActivity
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.CloudAwareBookDeleteDialog
import app.shufang.reader.ui.components.CoverAmbientGlow
import app.shufang.reader.ui.components.activityDurationText
import app.shufang.reader.ui.components.formatReadingProgressPercent
import app.shufang.reader.ui.home.HomeViewModel
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.util.FileUtils
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiTextField

@SuppressLint("ComposeViewModelForwarding")
@Composable
fun BookDetailsScreen(
    bookId: String,
    onBack: () -> Unit,
    onOpenReader: (String) -> Unit,
    modifier: Modifier = Modifier,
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
    var repairOpen by remember { mutableStateOf(false) }
    val blockedUploads by homeViewModel.blockedUploadIds.collectAsState()
    LaunchedEffect(bookId) { detailsViewModel.load(bookId) }
    LaunchedEffect(bookId, details.book?.remoteFileName) { homeViewModel.loadCloudCopyState() }
    val context = LocalContext.current
    val resources = LocalResources.current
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

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val collapseThresholdPx = remember(density) { with(density) { 320.dp.roundToPx() } }
    val collapsed by remember(collapseThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > collapseThresholdPx
        }
    }

    Box(modifier.fillMaxSize().background(AppColors.PageBg)) {
        // iOS 27：书籍详情页顶部封面吸色极淡氛围光晕（从精装书封主色渐变至纯白 / 纯黑）。
        CoverAmbientGlow(
            coverPath = book.coverPath,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 52.dp)
                ) {
                    CoverStage(
                        book = book,
                        publisher = details.stats?.publisher,
                        onCover = { coverOpen = true }
                    )
                }
            }
            item(key = "actions") {
                DetailActionRow(
                    book = book,
                    onRead = { onOpenReader(book.id) },
                    onToggleFavorite = { homeViewModel.updateBook(book.copy(isFavorite = !book.isFavorite)) },
                    onShare = { BookShareActivity.start(context, book.id) },
                    onRepair = { repairOpen = true }
                )
            }
            item(key = "summary") {
                ReadingSummaryCard(
                    book = book,
                    details = details,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            val description = details.stats?.description
            if (!description.isNullOrBlank()) {
                item(key = "description") {
                    DescriptionCard(
                        text = description,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
            item(key = "review") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    ReviewEntryCard(details.review, details.reviewRating) {
                        BookReviewActivity.start(context, book.id, book.title, book.author, book.coverPath)
                    }
                }
            }
            item(key = "archive") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    app.shufang.reader.ui.statistics.BookReadingArchive(book.id)
                }
            }
            if (app.shufang.reader.edition.editionHasReadingJournal) {
                item(key = "journal") {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        app.shufang.reader.edition.EditionBookJournalEntry(book.id)
                    }
                }
            }
            if (app.shufang.reader.edition.editionHasForeignLanguageMode) {
                item(key = "vocabulary") {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        app.shufang.reader.edition.EditionBookVocabularyEntry(book.id)
                    }
                }
            }
            item(key = "info") {
                DetailsInfoCard(
                    book = book,
                    folder = folderName,
                    tags = tags.joinToString { it.name },
                    publisher = details.stats?.publisher,
                    cloudRemoved = book.id in blockedUploads,
                    onEdit = { editing = true },
                    onTags = { tagsOpen = true },
                    onMove = { moveOpen = true },
                    onReupload = { homeViewModel.reuploadBook(book) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            item(key = "bottom_actions") {
                DetailBottomActionsCard(
                    onEditMetadata = { repairOpen = true },
                    onExportNotes = {
                        context.startActivity(
                            Intent(context, BookNotesActivity::class.java)
                                .putExtra(BookNotesActivity.EXTRA_BOOK_ID, book.id)
                        )
                    },
                    onDelete = { if (!library.isBookDeleteInProgress) deleteOpen = true },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
        DetailTopBar(
            title = book.title,
            collapsed = collapsed,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (editing) EditBookDialog(
        book = book,
        onSave = { newTitle, newAuthor -> homeViewModel.updateBook(book.copy(title = newTitle, author = newAuthor)) },
        onDismiss = { editing = false }
    )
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
    if (repairOpen) BookMetadataRepairSheet(
        bookIds = setOf(book.id),
        viewModel = homeViewModel,
        onDismiss = { repairOpen = false }
    )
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
private fun DetailTopBar(
    title: String,
    collapsed: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barColor by animateColorAsState(
        targetValue = if (collapsed) AppColors.CardBg.copy(alpha = 0.94f) else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "detailTopBarColor"
    )
    Column(modifier.fillMaxWidth().background(barColor).statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShelfCircleButton(
                icon = AppIcons.CaretLeft,
                contentDescription = stringResource(R.string.back),
                onClick = onBack
            )
            Box(
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(visible = collapsed, enter = fadeIn(), exit = fadeOut()) {
                    Text(
                        text = title,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.size(44.dp))
        }
        if (collapsed) {
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(AppColors.Divider))
        }
    }
}

@Composable
private fun CoverStage(
    book: Book,
    publisher: String?,
    onCover: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(width = 156.dp, height = 228.dp)
                .shelfPress(interaction, pressedScale = 0.97f, label = "detailCoverPress")
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onCover
                )
        ) {
            HardcoverBookCover(
                title = book.title,
                coverModel = book.coverPath,
                author = book.author,
                contentDescription = stringResource(R.string.cover_content_description, book.title),
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = book.title,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            color = AppColors.TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 28.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = book.author.ifBlank { stringResource(R.string.book_detail_unknown) },
            fontSize = 16.sp,
            lineHeight = 21.sp,
            color = AppColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 28.dp)
        )
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            if (!publisher.isNullOrBlank()) {
                Text(
                    text = publisher,
                    fontSize = 13.sp,
                    color = AppColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            FormatBadge(displayBookFormat(book.format))
        }
    }
}

@Composable
private fun FormatBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(AppColors.Accent.copy(alpha = 0.12f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = AppColors.Accent,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.3.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun DetailActionRow(
    book: Book,
    onRead: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onRepair: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MochiButton(
            onClick = onRead,
            style = MochiButtonStyle.Filled,
            modifier = Modifier.weight(1f),
            minHeight = 50.dp,
            contentPadding = PaddingValues(horizontal = 14.dp)
        ) {
            ControlIcon(
                imageVector = AppIcons.BookOpen,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = AppColors.OnAccent
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(
                    if (book.readingProgress > 0f || book.lastReadTime > 0L) {
                        R.string.book_detail_continue_reading
                    } else {
                        R.string.book_detail_start_reading
                    }
                ),
                color = AppColors.OnAccent,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        ShelfCircleButton(
            icon = AppIcons.Heart.resolve(book.isFavorite),
            contentDescription = stringResource(
                if (book.isFavorite) R.string.remove_favorite_short else R.string.favorite
            ),
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggleFavorite()
            },
            size = 44.dp,
            iconSize = 19.dp,
            container = AppColors.CardBg,
            tint = if (book.isFavorite) AppColors.Destructive else AppColors.TextPrimary
        )
        ShelfCircleButton(
            icon = AppIcons.ShareNetwork,
            contentDescription = stringResource(R.string.book_detail_share),
            onClick = onShare,
            size = 44.dp,
            iconSize = 19.dp,
            container = AppColors.CardBg
        )
        ShelfCircleButton(
            icon = AppIcons.ArrowsClockwise,
            contentDescription = stringResource(R.string.book_metadata_repair_action),
            onClick = onRepair,
            size = 44.dp,
            iconSize = 19.dp,
            container = AppColors.CardBg
        )
    }
}

@Composable
private fun ReadingSummaryCard(
    book: Book,
    details: BookDetailsUiState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val locale = LocalResources.current.configuration.locales[0]
    val progress = book.readingProgress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val stats = details.stats
    val remainingText = remainingReadingText(book.isReadingFinished, progress, stats)
    val raster = book.format.isRasterPageFormat
    val chaptersLabel = stringResource(if (raster) R.string.book_detail_pages else R.string.book_detail_chapters)
    val chapterCount = stats?.chapterCount?.takeIf { it > 0 }
    val chaptersValue = when {
        chapterCount != null && raster -> pluralStringResource(R.plurals.book_detail_pages_value, chapterCount, chapterCount)
        chapterCount != null -> pluralStringResource(R.plurals.book_detail_chapters_value, chapterCount, chapterCount)
        else -> "—"
    }
    val wordCountValue = stats?.wordCount?.takeIf { it > 0 }?.let { count ->
        val formatted = stringResource(R.string.book_detail_words_value, formatWordCount(count, locale))
        if (stats.approximateWords) stringResource(R.string.book_detail_approx_prefix, formatted) else formatted
    } ?: "—"
    val fileSizeText = remember(book.filePath, book.remoteFileSize, locale) { fileSize(context, book, locale) }
    val importedText = remember(book.createdAt) { dateText(book.createdAt) }
    val readingDuration = details.activityDuration.readingDuration
    val listeningDuration = details.activityDuration.listeningDuration

    ShelfGroupCard(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MochiProgressRing(
                progress = progress,
                size = 72.dp,
                strokeWidth = 7.dp,
                color = AppColors.Accent,
                content = {
                    Text(
                        text = formatReadingProgressPercent(progress),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.TextPrimary,
                        maxLines = 1
                    )
                }
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(
                        if (book.isReadingFinished) R.string.book_detail_reading_progress
                        else R.string.book_detail_remaining_reading
                    ),
                    fontSize = 13.sp,
                    color = AppColors.TextSecondary
                )
                Text(
                    text = when {
                        book.isReadingFinished -> stringResource(R.string.book_detail_finished)
                        remainingText != null -> remainingText
                        else -> formatReadingProgressPercent(progress)
                    },
                    fontSize = 19.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subline = when {
                    details.statsLoading -> stringResource(R.string.book_detail_stats_loading)
                    chapterCount != null -> chaptersValue
                    else -> ""
                }
                if (subline.isNotEmpty()) {
                    Text(
                        text = subline,
                        fontSize = 13.sp,
                        color = AppColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        GroupedInfoRow(
            label = stringResource(R.string.book_detail_total_words),
            value = wordCountValue
        )
        GroupedInfoRow(
            label = stringResource(R.string.book_detail_remaining_reading),
            value = if (book.isReadingFinished) stringResource(R.string.book_detail_finished) else remainingText ?: "—"
        )
        GroupedInfoRow(
            label = stringResource(R.string.book_detail_cumulative_reading),
            value = activityDurationText(readingDuration)
        )
        if (listeningDuration > 0L) {
            GroupedInfoRow(
                label = stringResource(R.string.book_detail_listening_time),
                value = activityDurationText(listeningDuration)
            )
        }
        GroupedInfoRow(label = chaptersLabel, value = chaptersValue)
        GroupedInfoRow(label = stringResource(R.string.book_detail_file_size), value = fileSizeText)
        GroupedInfoRow(label = stringResource(R.string.book_detail_format), value = displayBookFormat(book.format))
        GroupedInfoRow(label = stringResource(R.string.book_detail_imported), value = importedText)
        GroupedInfoRow(label = stringResource(R.string.book_detail_active_days), value = details.activeDays.toString())
        GroupedInfoRow(label = stringResource(R.string.book_detail_notes), value = details.noteCount.toString())
        GroupedInfoRow(
            label = stringResource(R.string.book_detail_bookmarks),
            value = details.bookmarkCount.toString(),
            showDivider = false
        )
    }
}

@Composable
private fun remainingReadingText(finished: Boolean, progress: Float, stats: BookDetailsStats?): String? {
    val wordCount = stats?.wordCount?.takeIf { it > 0 }
    return when {
        finished -> stringResource(R.string.book_detail_finished)
        wordCount == null -> null
        else -> {
            val minutes = estimateRemainingReadingMinutes(wordCount, progress)
            if (minutes <= 0) {
                stringResource(R.string.book_detail_duration_less_minute)
            } else {
                val hours = minutes / 60
                val remainder = minutes % 60
                val duration = when {
                    hours > 0 && remainder > 0 -> stringResource(R.string.book_detail_duration_hours_minutes, hours, remainder)
                    hours > 0 -> stringResource(R.string.book_detail_duration_hours, hours)
                    else -> stringResource(R.string.book_detail_duration_minutes, minutes)
                }
                stringResource(R.string.book_detail_approx_prefix, duration)
            }
        }
    }
}

@Composable
private fun DescriptionCard(text: String, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable(text) { mutableStateOf(false) }
    var overflowing by remember(text) { mutableStateOf(false) }
    ShelfGroupCard(modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.book_detail_description),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (overflowing || expanded) {
                    ShelfTextButton(
                        text = stringResource(
                            if (expanded) R.string.book_detail_show_less else R.string.book_detail_show_more
                        ),
                        onClick = { expanded = !expanded },
                        fontSize = 14
                    )
                }
            }
            Text(
                text = text,
                modifier = Modifier.fillMaxWidth(),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = AppColors.TextPrimary,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded && it.hasVisualOverflow) overflowing = true }
            )
        }
    }
}

@Composable
private fun DetailsInfoCard(
    book: Book,
    folder: String,
    tags: String,
    publisher: String?,
    cloudRemoved: Boolean,
    onEdit: () -> Unit,
    onTags: () -> Unit,
    onMove: () -> Unit,
    onReupload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val wordShareVisible = book.format.isWord && !book.isCloudOnly && !book.isMissing && book.filePath.isNotBlank()
    val storageValue = when {
        book.isCloudOnly -> stringResource(R.string.book_detail_cloud_only)
        book.remoteFileName != null -> stringResource(R.string.book_detail_synced)
        cloudRemoved -> stringResource(R.string.book_detail_cloud_removed)
        else -> stringResource(R.string.book_detail_local)
    }
    ShelfGroupCard(modifier) {
        GroupedInfoRow(
            label = stringResource(R.string.book_detail_file_name),
            value = remember(book.filePath, book.remoteFileName, book.sourceDisplayName) { fileName(context, book) }
        )
        GroupedInfoRow(stringResource(R.string.book_title_label), book.title, clickable = true, onClick = onEdit)
        GroupedInfoRow(
            label = stringResource(R.string.book_author_label),
            value = book.author.ifBlank { stringResource(R.string.book_detail_unknown) },
            clickable = true,
            onClick = onEdit
        )
        GroupedInfoRow(
            label = stringResource(R.string.book_detail_publisher),
            value = publisher?.takeIf { it.isNotBlank() } ?: "—"
        )
        GroupedInfoRow(stringResource(R.string.book_detail_folder), folder, clickable = true, onClick = onMove)
        GroupedInfoRow(
            label = stringResource(R.string.add_tag),
            value = tags.ifBlank { stringResource(R.string.book_detail_none) },
            clickable = true,
            onClick = onTags
        )
        GroupedInfoRow(
            label = stringResource(R.string.book_detail_storage),
            value = storageValue,
            valueColor = if (cloudRemoved && !book.isCloudOnly && book.remoteFileName == null) AppColors.Destructive else AppColors.TextSecondary,
            clickable = cloudRemoved && !book.isCloudOnly && book.remoteFileName == null,
            onClick = onReupload
        )
        GroupedInfoRow(
            label = stringResource(R.string.book_detail_last_read),
            value = dateText(book.lastReadTime)
        )
        LocationDetailRow(book.filePath, showDivider = wordShareVisible)
        if (wordShareVisible) {
            GroupedInfoRow(
                label = stringResource(R.string.word_share_original),
                value = displayBookFormat(book.format),
                clickable = true,
                showDivider = false,
                onClick = { shareWordOriginal(context, book) }
            )
        }
    }
}

@Composable
private fun DetailBottomActionsCard(
    onEditMetadata: () -> Unit,
    onExportNotes: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    ShelfGroupCard(modifier) {
        GroupedActionRow(
            icon = AppIcons.PencilSimple,
            label = stringResource(R.string.book_detail_edit_metadata),
            onClick = onEditMetadata
        )
        GroupedActionRow(
            icon = AppIcons.Bookmark.regular,
            label = stringResource(R.string.book_detail_export_notes),
            onClick = onExportNotes
        )
        GroupedActionRow(
            icon = AppIcons.Trash,
            label = stringResource(R.string.delete),
            destructive = true,
            showDivider = false,
            onClick = onDelete
        )
    }
}

@Composable
private fun GroupedActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    destructive: Boolean = false,
    showDivider: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val tint = if (destructive) AppColors.Destructive else AppColors.TextPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .shelfPress(interactionSource, pressedScale = 0.985f, label = "detailActionRow")
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .detailHairline(showDivider),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = tint
        )
        Text(
            text = label,
            color = tint,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GroupedInfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    clickable: Boolean = false,
    valueColor: Color = AppColors.TextSecondary,
    showDivider: Boolean = true,
    onClick: () -> Unit = {}
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = TextStyle(fontSize = 15.sp)
    val valueStyle = TextStyle(fontSize = 14.sp)
    val interactionSource = remember { MutableInteractionSource() }
    BoxWithConstraints(
        modifier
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
            .detailHairline(showDivider)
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
                Text(text = value, style = valueStyle, color = valueColor, modifier = Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = label, style = labelStyle, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(gap))
                Text(text = value, style = valueStyle, color = valueColor, maxLines = 1)
            }
        }
    }
}

@Composable
private fun LocationDetailRow(filePath: String, showDivider: Boolean) {
    val location = readableBookLocation(
        filePath = filePath,
        internalStorageLabel = stringResource(R.string.book_detail_internal_storage),
        unknownLabel = stringResource(R.string.book_detail_unknown)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .detailHairline(showDivider)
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
private fun Modifier.detailHairline(show: Boolean = true): Modifier {
    if (!show) return this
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

@Composable
private fun EditBookDialog(book: Book, onSave: (title: String, author: String) -> Unit, onDismiss: () -> Unit) {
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
                    onSave(title.trim(), author.trim())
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

@Composable
internal fun ReviewEntryCard(review: String, rating: Float, onEdit: () -> Unit) {
    val shape = ShelfCardShape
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
            .padding(start = 13.dp),
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = AppColors.TextPrimary,
        maxLines = if (expanded) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis
    )
}

internal fun shouldStackDetailRow(
    labelWidthPx: Float,
    valueWidthPx: Float,
    availableWidthPx: Float,
    gapWidthPx: Float
): Boolean = labelWidthPx + valueWidthPx + gapWidthPx > availableWidthPx

private fun shareWordOriginal(context: Context, book: Book) {
    val location = book.filePath
    val mime = if (book.format == BookFormat.DOCX) BookFormat.DOCX_MIME else BookFormat.DOC_MIME
    runCatching {
        val uri = if (app.shufang.reader.util.BookFileAccess.isContentUri(location)) location.toUri()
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

private fun fileSize(context: Context, book: Book, locale: Locale): String {
    val sizeBytes = when {
        book.remoteFileSize > 0 -> book.remoteFileSize
        book.filePath.startsWith("content://") -> queryOpenable(context, book.filePath, OpenableColumns.SIZE)?.toLongOrNull()
        else -> runCatching { File(book.filePath).length() }.getOrNull()?.takeIf { it > 0 }
    }
    return sizeBytes?.let { FileUtils.formatFileSize(it, decimalPlaces = 2, locale = locale) } ?: "?"
}

private fun fileName(context: Context, book: Book): String {
    val raw = book.remoteFileName?.takeIf { book.isCloudOnly }
        ?: book.sourceDisplayName?.takeIf { it.isNotBlank() }
        ?: if (!book.filePath.startsWith("content://")) {
            File(book.filePath).name.ifBlank { book.title }
        } else {
            queryOpenable(context, book.filePath, OpenableColumns.DISPLAY_NAME)
                ?.takeIf { it.isNotBlank() }
                ?: book.title.ifBlank { "book" }
        }
    return cleanDisplayName(raw)
}

private fun cleanDisplayName(value: String): String {
    val decoded = runCatching { Uri.decode(value) }.getOrDefault(value)
    return decoded.substringAfterLast('/').substringAfterLast('\\').ifBlank { value }
}

private fun queryOpenable(context: Context, uriString: String, column: String): String? = runCatching {
    context.contentResolver.query(uriString.toUri(), arrayOf(column), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
    }
}.getOrNull()

private fun dateText(timestamp: Long): String =
    if (timestamp <= 0) "-" else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))

@SuppressLint("SdCardPath")
private fun readableBookLocation(filePath: String, internalStorageLabel: String, unknownLabel: String): String {
    val decodedPath = Uri.decode(filePath).replace('\\', '/')
    val documentId = decodedPath
        .takeIf { it.startsWith("content://com.android.externalstorage.documents/") }
        ?.substringAfter("/document/", missingDelimiterValue = "")
    val normalizedPath = decodedPath.removePrefix("file://")
    val storageRoot = listOf("/storage/emulated/0", "/mnt/sdcard", "/sdcard")
        .firstOrNull { normalizedPath == it || normalizedPath.startsWith("$it/") }
    return when {
        filePath.isBlank() -> unknownLabel
        documentId != null && documentId.startsWith("primary:") ->
            "$internalStorageLabel/${documentId.substringAfter(':').trimStart('/')}"
        storageRoot != null -> internalStorageLabel + normalizedPath.removePrefix(storageRoot)
        else -> normalizedPath
    }
}
