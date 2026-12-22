@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 本书笔记 / 划线 / 书签页：
// 纯白分组卡 + 0.5dp 左缩进细线（#E5E5EA）、MochiSegmentedControl、44dp 圆钮，去掉 LiquidGlass 壳与 1dp 描边。

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.domain.model.Bookmark
import app.shufang.reader.domain.model.Note
import app.shufang.reader.ui.animation.VisualMotion.spring
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.components.AnnotationListFilters
import app.shufang.reader.ui.components.AnnotationTagChips
import app.shufang.reader.ui.components.AnnotationTagSheet
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.AppMochiToastHost
import app.shufang.reader.ui.components.SwipeRevealItem
import app.shufang.reader.ui.excerpt.ExcerptLauncher
import app.shufang.reader.ui.excerpt.ExcerptRequest
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.reader.InsetHairline
import app.shufang.reader.ui.reader.NoteInputSheet
import app.shufang.reader.ui.reader.resolveReaderHighlightColor
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.LocalMotionEnabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiSegmentedControl
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.collections.immutable.persistentListOf

@Composable
fun BookNotesScreen(
    onNavigateBack: () -> Unit,
    initialTab: Int = BookNotesActivity.TAB_HIGHLIGHTS,
    targetNoteId: Long? = null,
    viewModel: BookNotesViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val resources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val excerptDark = app.shufang.reader.ui.theme.LocalIsDarkTheme.current
    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var savingFile by remember { mutableStateOf(false) }
    var savedFile by remember { mutableStateOf(false) }
    LaunchedEffect(savedFile) {
        if (savedFile) {
            kotlinx.coroutines.delay(1500)
            savedFile = false
        }
    }
    var pendingExportText by remember { mutableStateOf<String?>(null) }
    var editingBookmarkRemark by remember { mutableStateOf<Bookmark?>(null) }
    var bookmarkRemarkText by remember { mutableStateOf("") }
    var bookmarkRemarkTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var editingNoteTags by remember { mutableStateOf<Note?>(null) }
    var editingBookmarkTags by remember { mutableStateOf<Bookmark?>(null) }
    var selectedTag by rememberSaveable { mutableStateOf<String?>(null) }
    app.shufang.reader.ui.components.ReconcileAnnotationTagDraft(listOfNotNull(selectedTag)) {
        selectedTag = it.firstOrNull()
    }
    var selectedColor by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedLine by rememberSaveable { mutableStateOf<Int?>(null) }
    val renameTag: (String, String) -> Unit = { old, new ->
        if (selectedTag == old) selectedTag = new.trim()
        viewModel.renameTag(old, new)
    }
    val deleteTag: (String) -> Unit = { tag ->
        if (selectedTag == tag) selectedTag = null
        viewModel.deleteTag(tag)
    }
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val exportText = pendingExportText
        pendingExportText = null
        if (uri != null && exportText != null) {
            savingFile = true
            savedFile = false
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: throw IOException("Unable to open export destination")
                        output.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(exportText) }
                    }
                }
                savingFile = false
                savedFile = result.isSuccess
                AppToastBus.show(
                    resources.getString(
                        if (result.isSuccess) R.string.export_bookmarks_success else R.string.export_bookmarks_failed
                    )
                )
            }
        }
    }
    val shareNote: (Note) -> Unit = { note ->
        uiState.book?.let { book ->
            scope.launch {
                runCatching {
                    ExcerptLauncher.open(
                        context,
                        viewModel.excerptTheme(
                            ExcerptRequest.fromNote(
                                book, note,
                                resources.getString(R.string.chapter_number, note.chapterIndex + 1)
                            ),
                            excerptDark
                        )
                    )
                }.onFailure { AppToastBus.show(resources.getString(R.string.excerpt_failed)) }
            }
        }
    }
    val shareBookmark: (Bookmark) -> Unit = { bookmark ->
        uiState.book?.let { book ->
            scope.launch {
                runCatching {
                    ExcerptLauncher.open(
                        context,
                        viewModel.excerptTheme(
                            ExcerptRequest.fromBookmark(
                                book, bookmark,
                                resources.getString(R.string.chapter_number, bookmark.chapterIndex + 1)
                            ),
                            excerptDark
                        )
                    )
                }.onFailure { AppToastBus.show(resources.getString(R.string.excerpt_failed)) }
            }
        }
    }
    val tabs = listOf(
        stringResource(R.string.tab_highlights),
        stringResource(R.string.tab_underline),
        stringResource(R.string.tab_notes),
        stringResource(R.string.tab_bookmarks)
    )
    val filter = ReadingMarkFilter(selectedTag, selectedColor, selectedLine)
    val availableTags = remember(uiState.notes, uiState.bookmarks) {
        (uiState.notes.flatMap { it.tags } + uiState.bookmarks.flatMap { it.tags }).distinct().sorted()
    }
    val filterColors = if (selectedTab < 2) {
        uiState.notes.filter { !it.isNoteEntry && (selectedTab == 1) == (it.type == "underline") }.map { it.color }.distinct()
    } else emptyList()

    Box(Modifier.fillMaxSize().background(AppColors.PageBg)) {
        Column(Modifier.fillMaxSize()) {
            ShelfPageHeader(
                title = stringResource(R.string.notes_title),
                onBack = onNavigateBack,
                actions = {
                    app.shufang.reader.edition.EditionTagManagementButton(
                        app.shufang.reader.domain.model.TagTypes.ANNOTATION,
                        toolbar = true
                    )
                }
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                MochiSegmentedControl(
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it; selectedColor = null; selectedLine = null },
                    items = persistentListOf(*tabs.toTypedArray()),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                AnnotationListFilters(
                    tags = availableTags,
                    selectedTag = selectedTag,
                    onTagSelected = { selectedTag = it },
                    colors = filterColors,
                    selectedColor = selectedColor,
                    onColorSelected = { selectedColor = it },
                    selectedLine = selectedLine,
                    onLineSelected = { selectedLine = it },
                    showLines = selectedTab == 1,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
            }
            val tabMotion = LocalMotionEnabled.current
            androidx.compose.animation.Crossfade(
                targetState = selectedTab,
                animationSpec = if (tabMotion) tween(180) else snap(),
                label = "notesTab"
            ) { tab ->
                val topPadding = 6.dp
                when (tab) {
                    0 -> NoteList(
                        notes = uiState.highlights.filter(filter::matches),
                        targetNoteId = targetNoteId,
                        onTargetShown = {},
                        onShare = shareNote,
                        onEditTags = { editingNoteTags = it },
                        onDelete = { viewModel.deleteNote(it) },
                        topPadding = topPadding
                    )
                    1 -> NoteList(
                        notes = uiState.underlines.filter(filter::matches),
                        targetNoteId = targetNoteId,
                        onTargetShown = {},
                        onShare = shareNote,
                        onEditTags = { editingNoteTags = it },
                        onDelete = { viewModel.deleteNote(it) },
                        topPadding = topPadding
                    )
                    2 -> NoteList(
                        notes = uiState.noteItems.filter(filter::matches),
                        targetNoteId = targetNoteId,
                        onTargetShown = {},
                        onShare = shareNote,
                        onEditTags = { editingNoteTags = it },
                        onDelete = { viewModel.deleteNote(it) },
                        topPadding = topPadding
                    )
                    else -> BookmarkList(
                        bookmarks = uiState.bookmarks.filter(filter::matches),
                        onShare = shareBookmark,
                        onEditRemark = { bookmark ->
                            editingBookmarkRemark = bookmark
                            bookmarkRemarkText = bookmark.remark
                            bookmarkRemarkTags = bookmark.tags
                        },
                        onEditTags = { editingBookmarkTags = it },
                        onDelete = { viewModel.deleteBookmark(it) },
                        topPadding = topPadding
                    )
                }
            }
        }

        val exportEnabled = uiState.book?.isHidden == false &&
            app.shufang.reader.edition.canOpenBookNotesExport(uiState.bookmarks.isNotEmpty() || uiState.notes.isNotEmpty())
        val exportClick = app.shufang.reader.edition.rememberBookNotesExportAction(
            book = uiState.book,
            notes = uiState.notes,
            bookmarks = uiState.bookmarks,
            onExportTxt = {
                viewModel.prepareExport { result ->
                    result.onSuccess { document ->
                        pendingExportText = document.text
                        runCatching { createDocumentLauncher.launch(document.fileName) }
                            .onFailure {
                                pendingExportText = null
                                AppToastBus.show(resources.getString(R.string.export_bookmarks_failed))
                            }
                    }.onFailure {
                        AppToastBus.show(resources.getString(R.string.export_bookmarks_failed))
                    }
                }
            }
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 16.dp)
        ) {
            val exporting = uiState.isExporting || savingFile
            MochiBarIconButton(
                onClick = exportClick,
                enabled = exportEnabled && !exporting,
                modifier = Modifier.size(56.dp).semantics(mergeDescendants = true) {},
                colors = MochiButtonDefaults.barColors().copy(
                    container = AppColors.Accent,
                    content = Color.White,
                    disabledContainer = AppColors.BgGray,
                    disabledContent = AppColors.TextSecondary
                )
            ) {
                ControlIcon(
                    imageVector = if (savedFile) AppIcons.Check else AppIcons.DownloadSimple,
                    contentDescription = stringResource(R.string.export_bookmarks),
                    modifier = Modifier.size(23.dp),
                    tint = if (exportEnabled && !exporting) Color.White else AppColors.TextSecondary
                )
            }
            if (exporting) {
                MochiActivityIndicator(Modifier.align(Alignment.Center))
            }
        }

        NoteInputSheet(
            visible = editingBookmarkRemark != null,
            glassBackdrop = null,
            initialText = bookmarkRemarkText,
            onTextChange = { bookmarkRemarkText = it },
            tags = bookmarkRemarkTags,
            availableTags = uiState.availableTags,
            onTagsChange = { bookmarkRemarkTags = it },
            onCreateTag = viewModel::createTag,
            onConfirm = {
                editingBookmarkRemark?.let {
                    viewModel.updateBookmarkRemarkAndTags(it, bookmarkRemarkText, bookmarkRemarkTags)
                }
            },
            onDismiss = { editingBookmarkRemark = null; bookmarkRemarkText = "" },
            title = stringResource(R.string.bookmark_remark_title),
            placeholder = stringResource(R.string.bookmark_remark_placeholder),
            footer = stringResource(R.string.bookmark_remark_setting_hint)
        )
        editingNoteTags?.let { note ->
            AnnotationTagSheet(
                backdrop = null,
                selected = uiState.notes.firstOrNull { it.id == note.id }?.tags ?: note.tags,
                available = uiState.availableTags,
                onSave = { viewModel.updateNoteTags(note, it) },
                onCreate = viewModel::createTag,
                onDismiss = { editingNoteTags = null },
                onRename = renameTag,
                onDelete = deleteTag
            )
        }
        editingBookmarkTags?.let { bookmark ->
            AnnotationTagSheet(
                backdrop = null,
                selected = uiState.bookmarks.firstOrNull { it.id == bookmark.id }?.tags ?: bookmark.tags,
                available = uiState.availableTags,
                onSave = { viewModel.updateBookmarkTags(bookmark, it) },
                onCreate = viewModel::createTag,
                onDismiss = { editingBookmarkTags = null },
                onRename = renameTag,
                onDelete = deleteTag
            )
        }
        AppMochiToastHost()
    }
}

/** 统一的 Apple 风格次级页顶栏：状态栏 + 44dp 圆返回钮 + 标题 + 右侧动作。 */
@Composable
internal fun ShelfPageHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector = AppIcons.CaretLeft,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(AppColors.PageBg)
            .statusBarsPadding()
            .padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MochiBarIconButton(
            onClick = onBack,
            modifier = Modifier.size(44.dp).semantics(mergeDescendants = true) {}
        ) {
            ControlIcon(
                imageVector = leadingIcon,
                contentDescription = stringResource(if (leadingIcon == AppIcons.X) R.string.close else R.string.back),
                modifier = Modifier.size(20.dp),
                tint = AppColors.TextPrimary
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            color = AppColors.TextPrimary,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
internal fun SegmentedTabBar(
    selectedTab: Int,
    tabs: List<String>,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: androidx.compose.ui.graphics.BlurEffect? = null,
    labelFontSize: androidx.compose.ui.unit.TextUnit = 14.sp
) {
    MochiSegmentedControl(
        selectedIndex = selectedTab,
        onSelect = onTabSelected,
        items = persistentListOf(*tabs.toTypedArray()),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun NoteList(
    notes: List<Note>,
    targetNoteId: Long?,
    onTargetShown: () -> Unit,
    onShare: (Note) -> Unit,
    onEditTags: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    topPadding: Dp
) {
    if (notes.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(top = topPadding + 48.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Text(
                text = stringResource(R.string.no_content),
                color = AppColors.TextSecondary,
                fontSize = 15.sp
            )
        }
        return
    }
    val listState = rememberLazyListState()
    var targetHandled by rememberSaveable(targetNoteId) { mutableStateOf(false) }
    LaunchedEffect(notes, targetNoteId, targetHandled) {
        if (!targetHandled && targetNoteId != null) {
            val targetIndex = notes.indexOfFirst { it.id == targetNoteId }
            if (targetIndex >= 0) {
                listState.scrollToItem(targetIndex)
                if (targetIndex > 0) onTargetShown()
                targetHandled = true
            }
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topPadding, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        itemsIndexed(notes, key = { _, note -> note.id }) { index, note ->
            Box(Modifier.animateItem()) {
                HighlightNoteItem(
                    note = note,
                    onShare = { onShare(note) },
                    onEditTags = { onEditTags(note) },
                    onDelete = { onDelete(note) },
                    isFirst = index == 0,
                    isLast = index == notes.lastIndex
                )
            }
        }
    }
}

@Composable
private fun BookmarkList(
    bookmarks: List<Bookmark>,
    onShare: (Bookmark) -> Unit,
    onEditRemark: (Bookmark) -> Unit,
    onEditTags: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
    topPadding: Dp
) {
    if (bookmarks.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(top = topPadding + 48.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Text(
                text = stringResource(R.string.no_bookmarks),
                color = AppColors.TextSecondary,
                fontSize = 15.sp
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topPadding, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        itemsIndexed(bookmarks, key = { _, bookmark -> bookmark.id }) { index, bookmark ->
            Box(Modifier.animateItem()) {
                BookmarkItem(
                    bookmark = bookmark,
                    onShare = { onShare(bookmark) },
                    onEditTags = { onEditTags(bookmark) },
                    onEditRemark = { onEditRemark(bookmark) },
                    onDelete = { onDelete(bookmark) },
                    isFirst = index == 0,
                    isLast = index == bookmarks.lastIndex
                )
            }
        }
    }
}

@Composable
internal fun HighlightNoteItem(
    note: Note,
    onShare: () -> Unit,
    onEditTags: () -> Unit,
    onDelete: () -> Unit,
    header: (@Composable () -> Unit)? = null,
    dateText: String = formatDate(note.createdAt),
    expandable: Boolean = false,
    cornerRadius: Dp = 16.dp,
    isFirst: Boolean = true,
    isLast: Boolean = true
) {
    val shape = shelfListRowShape(isFirst, isLast)
    var expanded by rememberSaveable(note.id) { mutableStateOf(false) }
    var truncated by remember(note.id) { mutableStateOf(false) }
    val motionEnabled = LocalMotionEnabled.current
    SwipeRevealItem(
        onShare = onShare,
        onEditTags = onEditTags,
        onDelete = onDelete,
        onClick = if (expandable && (truncated || expanded)) ({ expanded = !expanded }) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (expandable && motionEnabled) {
                        Modifier.animateContentSize(
                            animationSpec = spring(stiffness = 400f, visibilityThreshold = IntSize(1, 1))
                        )
                    } else Modifier
                )
                .clip(shape)
                .background(AppColors.CardBg, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            header?.let {
                it()
                Spacer(Modifier.height(8.dp))
            }
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(20.dp)
                        .clip(AppRoundedCornerShape(1.5.dp))
                        .background(parseColor(note.color))
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (expanded) note.selectedText else note.selectedText.replace('\n', ' '),
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    color = AppColors.TextPrimary,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (expandable && !expanded && it.hasVisualOverflow) truncated = true },
                    modifier = Modifier.weight(1f)
                )
            }
            if (note.isStale) {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.markdown_original_changed), fontSize = 12.sp, color = AppColors.Accent)
            }
            app.shufang.reader.ui.reader.NotePhotoStrip(note.photos)
            if (note.note.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = note.note,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = AppColors.TextSecondary,
                    maxLines = if (expanded) Int.MAX_VALUE else 5,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (expandable && !expanded && it.hasVisualOverflow) truncated = true }
                )
            }
            AnnotationTagChips(note.tags, modifier = Modifier.padding(top = 6.dp), bleedStart = 14.dp)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.chapter_number, note.chapterIndex + 1),
                    fontSize = 12.sp,
                    color = AppColors.TextSecondary
                )
                Text(text = dateText, fontSize = 12.sp, color = AppColors.TextSecondary)
            }
            if (!isLast) {
                Spacer(Modifier.height(10.dp))
                InsetHairline(startIndent = 0.dp)
            }
        }
    }
}

@Composable
internal fun BookmarkItem(
    bookmark: Bookmark,
    onShare: () -> Unit,
    onEditRemark: () -> Unit,
    onEditTags: () -> Unit,
    onDelete: () -> Unit,
    header: (@Composable () -> Unit)? = null,
    dateText: String = formatDate(bookmark.createdAt),
    cornerRadius: Dp = 16.dp,
    isFirst: Boolean = true,
    isLast: Boolean = true
) {
    val shape = shelfListRowShape(isFirst, isLast)
    SwipeRevealItem(
        onShare = onShare,
        onEdit = onEditRemark,
        onEditTags = onEditTags,
        onDelete = onDelete
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(AppColors.CardBg, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            header?.let {
                it()
                Spacer(Modifier.height(8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ControlIcon(
                    imageVector = AppIcons.Bookmark.regular,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = AppColors.Accent
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = (if (bookmark.isStale) stringResource(R.string.markdown_original_changed) + " · " else "") +
                            bookmark.title.ifBlank { stringResource(R.string.chapter_number, bookmark.chapterIndex + 1) },
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(text = dateText, fontSize = 12.sp, color = AppColors.TextSecondary)
                    if (bookmark.remark.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = bookmark.remark,
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            color = AppColors.TextSecondary
                        )
                    }
                    AnnotationTagChips(bookmark.tags, modifier = Modifier.padding(top = 6.dp), bleedEnd = 14.dp)
                }
            }
            if (!isLast) {
                Spacer(Modifier.height(10.dp))
                InsetHairline(startIndent = 0.dp)
            }
        }
    }
}

private fun parseColor(hex: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(resolveReaderHighlightColor(hex)))
    } catch (_: Exception) {
        Color(0xFF007AFF)
    }
}

private fun formatDate(timestamp: Long): String {
    val sdf = SimpleDateFormat("MM/dd", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
