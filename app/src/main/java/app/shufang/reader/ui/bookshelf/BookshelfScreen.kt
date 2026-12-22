@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 真刀实枪的 Apple Books / iOS 26 书架：
// · 顶部大标题（系统无衬线、零负字距）+ 44dp 圆钮 + MochiSearchBar 触发器 + MochiSegmentedControl；
// · 唯一的无字大书封网格（默认 2 列 / 紧凑 3 列 / 编辑多选 / 拖拽草稿全部共用，零版式跳变）；
// · 列表模式：iOS 纯白分组卡 + 0.5dp 左缩进细线 + 68dp 紧凑行；
// · 彻底删除旧 BookGridItem / FolderGridItem / AnimatedBookGridItem / FolderListItem / AddBook 旧皮、
//   旧 LiquidGlass 菜单宿主与所有旧主题皮肤判断；保留全部 ViewModel / 回调契约。

package app.shufang.reader.ui.bookshelf

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed as lazyListItemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shufang.reader.R
import app.shufang.reader.data.sync.BookDownloadState
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookDeleteMode
import app.shufang.reader.domain.model.BookshelfLayout
import app.shufang.reader.domain.model.FolderMoveResult
import app.shufang.reader.domain.model.LibraryFolder
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownEditorLauncher
import app.shufang.reader.ui.animation.AppEasing
import app.shufang.reader.ui.animation.BookReaderTransitionPhase
import app.shufang.reader.ui.animation.LocalBookReaderAnchorScope
import app.shufang.reader.ui.animation.OverscrollBounce
import app.shufang.reader.ui.animation.QuantizedBlur
import app.shufang.reader.ui.animation.ShufangMotion
import app.shufang.reader.ui.animation.VisualMotion.spring
import app.shufang.reader.ui.animation.mainTabEntrance
import app.shufang.reader.ui.components.CloudAwareBookDeleteDialog
import app.shufang.reader.ui.components.ConfigurableBackHandler
import app.shufang.reader.ui.components.CoverAmbientGlow
import app.shufang.reader.ui.components.DeferredLoadingIndicator
import app.shufang.reader.ui.components.LazyGridReorderState
import app.shufang.reader.ui.components.LazyListReorderState
import app.shufang.reader.ui.components.LocalMainNavigationInsets
import app.shufang.reader.ui.components.MainTabHeader
import app.shufang.reader.ui.components.MainTabTitle
import app.shufang.reader.ui.components.MochiJoinedCapsuleItem
import app.shufang.reader.ui.components.MochiJoinedGlassCapsule
import app.shufang.reader.ui.components.rememberLazyGridReorderState
import app.shufang.reader.ui.components.rememberLazyListReorderState
import app.shufang.reader.ui.components.reorderableItemMotion
import app.shufang.reader.ui.home.HomeViewModel
import app.shufang.reader.ui.home.SortBy
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.layout.currentAdaptiveWindowInfo
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiTextField

@Composable
fun BookshelfScreen(
    initialLayoutMode: Int? = null,
    onNavigateToReader: (book: Book, sourceBounds: Rect?) -> Unit,
    onAddBook: (folderId: String?) -> Unit,
    requestedFolderId: String? = null,
    onRequestedFolderConsumed: () -> Unit = {},
    onMessage: (String) -> Unit = {},
    onRefreshAuthorizedDirectories: () -> Unit = {},
    onOverlayProgressChange: (Float) -> Unit = {},
    onSearchActiveChange: (Boolean) -> Unit = {},
    onContextMenuVisibleChange: (Boolean) -> Unit = {},
    onFolderOpenChange: (Boolean) -> Unit = {},
    onCurrentFolderChange: (String?) -> Unit = {},
    onHeaderBottomChange: (Float) -> Unit = {},
    onOpenHiddenLibrary: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
    onStartupContentDrawn: (() -> Unit)? = null,
    /** Dock 搜索提交时自增，用于从主页直接呼出书架搜索并带入关键词。 */
    searchRequestToken: Long = 0L,
    requestedSearchQuery: String? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val effectiveLayoutMode = BookshelfLayout.conventional(
        if (uiState.bookshelfLayoutModeLoaded) {
            uiState.bookshelfLayoutMode
        } else {
            initialLayoutMode ?: uiState.bookshelfLayoutMode
        }
    )
    val savedSelection = if (uiState.bookshelfLocationLoaded && uiState.bookshelfLayoutModeLoaded &&
        uiState.foldersLoaded && uiState.tagsLoaded
    ) remember(
        uiState.bookshelfLastFilter, uiState.bookshelfLastFolderId, uiState.bookshelfLayoutMode,
        uiState.folders, uiState.tags
    ) { uiState.savedBookshelfSelection() } else null
    var selectedFilter by rememberSaveable(stateSaver = BookshelfFilterSaver) {
        mutableStateOf(savedSelection?.filter ?: BookshelfFilter.All)
    }
    val changeLayout: (Int) -> Unit = { mode -> viewModel.setBookshelfLayoutMode(mode) }
    var currentFolderId by rememberSaveable {
        mutableStateOf(
            requestedFolderId?.takeIf { id -> uiState.folders.any { it.id == id } }
                ?: savedSelection?.folderId.takeIf { requestedFolderId == null }
        )
    }
    var renderedFolderId by rememberSaveable { mutableStateOf(currentFolderId) }
    var folderNavigationForward by remember { mutableStateOf(true) }
    var bookshelfLocationRestored by remember { mutableStateOf(false) }
    LaunchedEffect(savedSelection, requestedFolderId) {
        val saved = savedSelection ?: return@LaunchedEffect
        if (bookshelfLocationRestored) return@LaunchedEffect
        if (selectedFilter == BookshelfFilter.All) {
            selectedFilter = saved.filter
        }
        if (currentFolderId == null) {
            currentFolderId = requestedFolderId?.takeIf { id -> uiState.folders.any { it.id == id } }
                ?: saved.folderId.takeIf { requestedFolderId == null }
            renderedFolderId = currentFolderId
        }
        bookshelfLocationRestored = true
    }
    LaunchedEffect(selectedFilter, bookshelfLocationRestored) {
        if (bookshelfLocationRestored) viewModel.saveBookshelfFilter(selectedFilter.encode())
    }
    LaunchedEffect(currentFolderId, bookshelfLocationRestored) {
        if (bookshelfLocationRestored) viewModel.saveBookshelfFolder(currentFolderId)
    }
    LaunchedEffect(currentFolderId, requestedFolderId) {
        onFolderOpenChange(currentFolderId != null || requestedFolderId != null)
        onCurrentFolderChange(requestedFolderId ?: currentFolderId)
    }
    val folderTransitionAlpha = remember { Animatable(1f) }
    val folderTransitionOffset = remember { Animatable(0f) }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val contextMenuState = rememberBookContextMenuState()
    val folderContextMenuState = rememberFolderContextMenuState()
    val eInkMode = LocalEInkMode.current
    val navigationInsets = LocalMainNavigationInsets.current
    val collectionBottomPadding = when {
        !navigationInsets.bottomBar ->
            WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding() + 24.dp
        else -> 26.dp
    } + navigationInsets.bottomAccessory
    val density = LocalDensity.current
    var isEditing by remember { mutableStateOf(false) }
    var categoriesPanelExpanded by remember { mutableStateOf(false) }
    var selectedBookIds by remember { mutableStateOf(emptySet<String>()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var deletingBookIds by remember { mutableStateOf(emptySet<String>()) }
    var booksPendingDeletion by remember { mutableStateOf(emptyList<Book>()) }
    var pendingDeleteMode by remember { mutableStateOf(BookDeleteMode.LOCAL_ONLY) }
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var expandedSearchBookId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(searchRequestToken) {
        if (searchRequestToken > 0L) {
            isEditing = false
            selectedBookIds = emptySet()
            expandedSearchBookId = null
            searchQuery = requestedSearchQuery.orEmpty()
            isSearchActive = true
        }
    }
    var expandedListBookId by remember { mutableStateOf<String?>(null) }
    var expandedListFolderId by remember { mutableStateOf<String?>(null) }
    var searchLauncherBounds by remember { mutableStateOf(Rect.Zero) }
    var showBatchTagSheet by remember { mutableStateOf(false) }
    var showSyncStatusSheet by remember { mutableStateOf(false) }
    val webdavSyncStatus by viewModel.webdavSyncStatus.collectAsStateWithLifecycle()
    val dismissedSyncFailureAt by viewModel.dismissedSyncFailureAt.collectAsStateWithLifecycle()
    var metadataRepairBookIds by remember { mutableStateOf<Set<String>?>(null) }
    var showBatchMoveSheet by remember { mutableStateOf(false) }
    var moveTargetBook by remember { mutableStateOf<Book?>(null) }
    var pendingCrossStorageMove by remember { mutableStateOf<PendingCrossStorageBookMove?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var deleteFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var relocateFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var folderCoverTarget by remember { mutableStateOf<LibraryFolder?>(null) }
    val hiddenPullState = app.shufang.reader.ui.privacy.rememberHiddenLibraryPullState()
    val shelfBounceState = remember { app.shufang.reader.ui.animation.OverscrollBounceState() }
    val gateMotion = app.shufang.reader.ui.privacy.rememberGateMotionState()
    var gateVisible by remember { mutableStateOf(false) }
    var gateAnchor by remember { mutableStateOf<Offset?>(null) }
    var booksAwaitingPasscode by remember { mutableStateOf(emptySet<String>()) }
    var hidingBookIds by remember { mutableStateOf(emptySet<String>()) }
    val hideScope = rememberCoroutineScope()
    val lockViewModel: app.shufang.reader.ui.privacy.HiddenLibraryLockViewModel = hiltViewModel()
    val startHide: (Set<String>) -> Unit = { ids ->
        hidingBookIds = hidingBookIds + ids
        hideScope.launch {
            kotlinx.coroutines.delay(350)
            if (contextMenuState.selectedBook?.id in ids && contextMenuState.phase != ContextMenuPhase.Idle) {
                snapshotFlow { contextMenuState.phase }.first { it == ContextMenuPhase.Idle }
            }
            viewModel.setBooksHidden(ids, hidden = true) {
                hidingBookIds = hidingBookIds - ids
                selectedBookIds = selectedBookIds - ids
                if (selectedBookIds.isEmpty()) isEditing = false
            }
        }
    }
    val requestHideBooks: (Set<String>) -> Unit = { ids ->
        if (ids.isNotEmpty()) {
            if (lockViewModel.lockState.value.hasPasscode) {
                startHide(ids)
            } else {
                booksAwaitingPasscode = ids
                gateAnchor = null
                gateVisible = true
            }
        }
    }
    val motionEnabled = LocalMotionEnabled.current
    var showEditDialog by remember { mutableStateOf(false) }
    var editingBook by remember { mutableStateOf<Book?>(null) }
    var coverTargetBook by remember { mutableStateOf<Book?>(null) }
    var coverSourceBook by remember { mutableStateOf<Book?>(null) }
    var pendingContextMenuAction by remember { mutableStateOf<PendingBookMenuAction?>(null) }
    var pendingFolderMenuAction by remember { mutableStateOf<PendingFolderMenuAction?>(null) }
    val exportBooks = rememberBookExportAction()
    val exportSelectedBooks = { exportBooks(uiState.books.filter { it.id in selectedBookIds }) }
    var tagTargetBook by remember { mutableStateOf<Book?>(null) }
    var showTagSheet by remember { mutableStateOf(false) }
    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val book = coverTargetBook
        coverTargetBook = null
        if (uri != null && book != null) {
            viewModel.updateCustomCover(book, uri)
        }
    }
    val folderCoverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val folder = folderCoverTarget
        folderCoverTarget = null
        if (uri != null && folder != null) {
            viewModel.updateFolderCover(folder, uri)
        }
    }
    val launchCoverPicker: (Book) -> Unit = { book ->
        coverTargetBook = book
        runCatching { coverPickerLauncher.launch("image/*") }
            .onFailure { error ->
                coverTargetBook = null
                onMessage(error.message ?: "Unable to open the image picker")
            }
    }
    val launchFolderCoverPicker: (LibraryFolder) -> Unit = { folder ->
        folderCoverTarget = folder
        runCatching { folderCoverPickerLauncher.launch("image/*") }
            .onFailure { error ->
                folderCoverTarget = null
                onMessage(error.message ?: "Unable to open the image picker")
            }
    }
    val openBookNotes: (Book) -> Unit = { book ->
        runCatching {
            val intent = android.content.Intent(context, BookNotesActivity::class.java)
                .putExtra("bookId", book.id)
            context.startActivity(intent)
        }.onFailure { error ->
            onMessage(error.message ?: "Unable to open bookmarks and notes")
        }
    }

    LaunchedEffect(pendingContextMenuAction) {
        val pendingAction = pendingContextMenuAction ?: return@LaunchedEffect
        if (contextMenuState.phase != ContextMenuPhase.Idle) {
            snapshotFlow { contextMenuState.phase }.first { it == ContextMenuPhase.Idle }
        }
        val currentBook = uiState.books.firstOrNull { it.id == pendingAction.book.id }
        if (currentBook != null) {
            when (pendingAction.type) {
                PendingBookMenuActionType.Favorite ->
                    viewModel.updateBook(currentBook.copy(isFavorite = !currentBook.isFavorite))
                PendingBookMenuActionType.Pin ->
                    viewModel.updateBook(currentBook.copy(isPinned = !currentBook.isPinned))
                PendingBookMenuActionType.CustomCover -> coverSourceBook = currentBook
                PendingBookMenuActionType.RemoveCustomCover -> viewModel.removeCustomCover(currentBook)
                PendingBookMenuActionType.BookmarksNotes -> openBookNotes(currentBook)
                PendingBookMenuActionType.Export -> exportBooks(listOf(currentBook))
                PendingBookMenuActionType.Tags -> {
                    tagTargetBook = currentBook
                    showTagSheet = true
                }
                PendingBookMenuActionType.EditInfo -> {
                    editingBook = currentBook
                    showEditDialog = true
                }
                PendingBookMenuActionType.BookDetails -> BookDetailsActivity.start(context, currentBook.id)
                PendingBookMenuActionType.ToggleReadStatus ->
                    viewModel.updateBook(currentBook.toggleReadStatus())
                PendingBookMenuActionType.MoveToFolder -> moveTargetBook = currentBook
                PendingBookMenuActionType.Hide -> requestHideBooks(setOf(currentBook.id))
                PendingBookMenuActionType.Archive -> viewModel.archiveBook(currentBook.id)
                PendingBookMenuActionType.WantToRead -> viewModel.toggleWantToRead(currentBook)
            }
        }
        pendingContextMenuAction = null
    }

    LaunchedEffect(pendingFolderMenuAction) {
        val pendingAction = pendingFolderMenuAction ?: return@LaunchedEffect
        if (folderContextMenuState.phase != ContextMenuPhase.Idle) {
            snapshotFlow { folderContextMenuState.phase }.first { it == ContextMenuPhase.Idle }
        }
        val currentFolder = uiState.folders.firstOrNull { it.id == pendingAction.folder.id }
        if (currentFolder != null) {
            when (pendingAction.type) {
                PendingFolderMenuActionType.Rename -> renameFolder = currentFolder
                PendingFolderMenuActionType.SetCover -> launchFolderCoverPicker(currentFolder)
                PendingFolderMenuActionType.RemoveCover -> viewModel.removeFolderCover(currentFolder)
                PendingFolderMenuActionType.Move -> relocateFolder = currentFolder
                PendingFolderMenuActionType.Delete -> deleteFolder = currentFolder
            }
        }
        pendingFolderMenuAction = null
    }

    val preparedListing by viewModel.preparedBookshelf.collectAsStateWithLifecycle()
    val emptyListing = remember { BookshelfListing() }
    val visibleListing = preparedListing?.takeIf {
        it.hiddenBooks == uiState.hiddenBooks && it.selection.folderId == renderedFolderId &&
            (bookshelfLocationRestored || it.selection == BookshelfSelection(renderedFolderId, selectedFilter))
    }
    val listing = visibleListing?.listing ?: emptyListing
    val listingReady = visibleListing?.selection == BookshelfSelection(renderedFolderId, selectedFilter)
    LaunchedEffect(currentFolderId, motionEnabled, eInkMode) {
        if (currentFolderId == renderedFolderId) return@LaunchedEffect
        if (eInkMode) {
            renderedFolderId = currentFolderId
            folderTransitionAlpha.snapTo(1f)
            folderTransitionOffset.snapTo(0f)
            return@LaunchedEffect
        }
        if (!motionEnabled) {
            folderTransitionOffset.snapTo(0f)
            folderTransitionAlpha.animateTo(0f, tween(70, easing = AppEasing.Standard))
            renderedFolderId = currentFolderId
            snapshotFlow { preparedListing?.selection == BookshelfSelection(renderedFolderId, selectedFilter) }.first { it }
            folderTransitionAlpha.snapTo(0f)
            folderTransitionAlpha.animateTo(1f, tween(90, easing = AppEasing.Standard))
            return@LaunchedEffect
        }
        val direction = if (folderNavigationForward) -1f else 1f
        coroutineScope {
            launch { folderTransitionAlpha.animateTo(0f, tween(160, easing = AppEasing.Accelerate)) }
            launch { folderTransitionOffset.animateTo(32f * direction, tween(180, easing = AppEasing.Accelerate)) }
        }
        renderedFolderId = currentFolderId
        snapshotFlow { preparedListing?.selection == BookshelfSelection(renderedFolderId, selectedFilter) }.first { it }
        folderTransitionAlpha.snapTo(0f)
        folderTransitionOffset.snapTo(-32f * direction)
        coroutineScope {
            launch { folderTransitionAlpha.animateTo(1f, tween(220, easing = AppEasing.Decelerate)) }
            launch { folderTransitionOffset.animateTo(0f, tween(240, easing = AppEasing.Smooth)) }
        }
    }

    val filteredBooks = listing.books
    // 书架顶部极淡氛围光晕的取色来源：当前书架里最近读过（或第一本）带封面的书。
    val shelfGlowCoverPath = remember(filteredBooks) {
        val withCover = filteredBooks.filter { !it.coverPath.isNullOrBlank() }
        (withCover.maxByOrNull { it.lastReadTime } ?: withCover.firstOrNull())?.coverPath
    }
    val visibleFolders = listing.folders
    val currentPath = listing.path
    val allFolderCounts = listing.totalFolderCounts
    val displayedFolderCounts = listing.folderCounts
    val displayedFolderFinishedCounts = listing.finishedFolderCounts
    val finishedBookCount = listing.finishedBookCount
    val folderPreviewBooks = listing.folderPreviews
    val tagIdsByBook = listing.tagIdsByBook
    val tagNamesByBook = listing.tagNamesByBook
    val openFolder: (LibraryFolder) -> Unit = { folder ->
        isEditing = false
        selectedBookIds = emptySet()
        expandedListBookId = null
        expandedListFolderId = null
        folderNavigationForward = true
        currentFolderId = folder.id
    }
    val navigateToFolder: (String?) -> Unit = { folderId ->
        isEditing = false
        selectedBookIds = emptySet()
        expandedListBookId = null
        expandedListFolderId = null
        folderNavigationForward = folderPath(uiState.folders, folderId).size >
            folderPath(uiState.folders, currentFolderId).size
        currentFolderId = folderId
    }
    ConfigurableBackHandler(enabled = currentFolderId != null || isEditing) {
        if (isEditing) {
            isEditing = false
            selectedBookIds = emptySet()
        } else {
            val parentId = folderPath(uiState.folders, currentFolderId).lastOrNull()?.parentId
            folderNavigationForward = false
            currentFolderId = parentId
        }
    }
    LaunchedEffect(effectiveLayoutMode, selectedFilter) {
        expandedListBookId = null
        expandedListFolderId = null
        if (contextMenuState.phase != ContextMenuPhase.Idle) contextMenuState.dismiss()
        if (folderContextMenuState.phase != ContextMenuPhase.Idle) folderContextMenuState.dismiss()
    }

    val toggleBookSelection: (Book) -> Unit = { book ->
        selectedBookIds = if (book.id in selectedBookIds) {
            selectedBookIds - book.id
        } else {
            selectedBookIds + book.id
        }
    }
    val toggleSelectAll: () -> Unit = {
        selectedBookIds = if (filteredBooks.all { it.id in selectedBookIds }) {
            emptySet()
        } else {
            filteredBooks.mapTo(linkedSetOf()) { it.id }
        }
    }
    val editBookFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        editingBook = book
        showEditDialog = true
    }
    val openDetailsFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        BookDetailsActivity.start(context, book.id)
    }
    val moveBookFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        moveTargetBook = book
    }
    val deleteBookFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        booksPendingDeletion = listOf(book)
        showBatchDeleteConfirm = true
    }
    val chooseCoverFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        coverSourceBook = book
    }
    val removeCoverFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        viewModel.removeCustomCover(book)
    }
    val editTagsFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        tagTargetBook = book
        showTagSheet = true
    }
    val openNotesFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        openBookNotes(book)
    }
    val exportBookFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        exportBooks(listOf(book))
    }
    val renameFolderFromList: (LibraryFolder) -> Unit = { folder ->
        expandedListFolderId = null
        renameFolder = folder
    }
    val deleteFolderFromList: (LibraryFolder) -> Unit = { folder ->
        expandedListFolderId = null
        deleteFolder = folder
    }
    val setFolderCoverFromList: (LibraryFolder) -> Unit = { folder ->
        expandedListFolderId = null
        launchFolderCoverPicker(folder)
    }
    val removeFolderCoverFromList: (LibraryFolder) -> Unit = { folder ->
        expandedListFolderId = null
        viewModel.removeFolderCover(folder)
    }
    val moveFolderFromList: (LibraryFolder) -> Unit = { folder ->
        expandedListFolderId = null
        relocateFolder = folder
    }

    fun completeBookMove(request: PendingCrossStorageBookMove, allowCrossStorageMove: Boolean) {
        viewModel.moveBooksToFolder(
            bookIds = request.bookIds,
            targetFolderId = request.targetFolderId,
            allowCrossStorageMove = allowCrossStorageMove
        ) { success ->
            if (!success) return@moveBooksToFolder
            if (request.isBatch) {
                showBatchMoveSheet = false
                selectedBookIds = emptySet()
                isEditing = false
            } else {
                moveTargetBook = null
            }
            onMessage(context.getString(R.string.folder_move_success, request.bookIds.size, request.targetName))
        }
    }

    fun requestBookMove(bookIds: Set<String>, targetFolderId: String?, isBatch: Boolean) {
        val targetName = targetFolderId
            ?.let { id -> uiState.folders.firstOrNull { it.id == id }?.name }
            ?: context.getString(R.string.library_root)
        val request = PendingCrossStorageBookMove(bookIds, targetFolderId, isBatch, targetName)
        if (viewModel.requiresCrossStorageMoveConfirmation(bookIds, targetFolderId)) {
            pendingCrossStorageMove = request
        } else {
            completeBookMove(request, allowCrossStorageMove = false)
        }
    }

    val searchBlurProgress by animateFloatAsState(
        targetValue = if (isSearchActive && !eInkMode) 1f else 0f,
        animationSpec = if (eInkMode) snap() else tween(if (isSearchActive) 210 else 230),
        label = "bookshelfSearchBlur"
    )
    val overlayProgress: () -> Float = {
        if (eInkMode) 0f else maxOf(
            contextMenuState.scrimAlpha.value,
            folderContextMenuState.scrimAlpha.value,
            searchBlurProgress,
            gateMotion.presence
        )
    }
    val reduceTransparency = app.shufang.reader.ui.theme.LocalReduceTransparency.current
    val contentBlurRadius: () -> Float = {
        if (eInkMode) {
            0f
        } else {
            maxOf(
                if (reduceTransparency) 0f else 20f * contextMenuState.scrimAlpha.value,
                if (reduceTransparency) 0f else 20f * folderContextMenuState.scrimAlpha.value,
                with(density) { 34.dp.toPx() } * searchBlurProgress,
                if (reduceTransparency) 0f else with(density) { 28.dp.toPx() } * gateMotion.presence
            )
        }
    }
    val contentBlur = remember { QuantizedBlur() }
    val headerBlur = remember { QuantizedBlur() }
    val latestOverlayProgress = rememberUpdatedState(overlayProgress)
    val latestOverlayProgressChange = rememberUpdatedState(onOverlayProgressChange)
    LaunchedEffect(Unit) {
        snapshotFlow { latestOverlayProgress.value() }
            .collect { latestOverlayProgressChange.value(it) }
    }
    val hiddenPullEnabled = !isEditing && !isSearchActive && !gateVisible &&
        contextMenuState.phase == ContextMenuPhase.Idle &&
        folderContextMenuState.phase == ContextMenuPhase.Idle
    val onShelfPullRelease: (Float) -> Unit = { offset ->
        if (hiddenPullEnabled && hiddenPullState.release(offset)) {
            gateAnchor = hiddenPullState.anchorAt(offset)
            booksAwaitingPasscode = emptySet()
            gateVisible = true
        }
    }
    val contextMenuVisible =
        contextMenuState.phase != ContextMenuPhase.Idle ||
            folderContextMenuState.phase != ContextMenuPhase.Idle
    SideEffect {
        onSearchActiveChange(isSearchActive && !eInkMode)
        onContextMenuVisibleChange(contextMenuVisible)
    }
    DisposableEffect(Unit) {
        onDispose {
            onOverlayProgressChange(0f)
            onSearchActiveChange(false)
            onContextMenuVisibleChange(false)
        }
    }

    val filterTabs = buildList {
        add(BookshelfFilterTab(BookshelfFilter.All, stringResource(R.string.filter_all)))
        add(BookshelfFilterTab(BookshelfFilter.Favorites, stringResource(R.string.filter_favorites)))
        add(BookshelfFilterTab(BookshelfFilter.EpubMobi, stringResource(R.string.shelf_segment_epub)))
        add(BookshelfFilterTab(BookshelfFilter.Pdf, stringResource(R.string.format_pdf)))
        add(BookshelfFilterTab(BookshelfFilter.Txt, stringResource(R.string.format_txt)))
        add(BookshelfFilterTab(BookshelfFilter.Markdown, stringResource(R.string.format_markdown)))
        add(BookshelfFilterTab(BookshelfFilter.Comic, stringResource(R.string.format_cbz)))
        uiState.tags.forEach { tag ->
            add(BookshelfFilterTab(BookshelfFilter.Tag(tag.id), tag.name))
        }
    }
    LaunchedEffect(uiState.tags, uiState.tagsLoaded) {
        if (!uiState.tagsLoaded) return@LaunchedEffect
        val activeTagFilter = selectedFilter as? BookshelfFilter.Tag
        if (activeTagFilter != null && uiState.tags.none { it.id == activeTagFilter.tagId }) {
            selectedFilter = BookshelfFilter.All
        }
    }
    LaunchedEffect(uiState.folderMessage) {
        uiState.folderMessage?.let { message ->
            onMessage(message)
            viewModel.clearFolderMessage()
        }
    }
    LaunchedEffect(requestedFolderId, uiState.foldersLoaded, uiState.folders) {
        val requested = requestedFolderId ?: return@LaunchedEffect
        if (!uiState.foldersLoaded) return@LaunchedEffect
        if (uiState.folders.any { it.id == requested }) {
            folderNavigationForward = true
            currentFolderId = requested
        }
        onRequestedFolderConsumed()
    }
    LaunchedEffect(uiState.folders, uiState.foldersLoaded, currentFolderId) {
        if (!uiState.foldersLoaded) return@LaunchedEffect
        if (currentFolderId != null && uiState.folders.none { it.id == currentFolderId }) {
            folderNavigationForward = false
            currentFolderId = null
        }
        if (expandedListFolderId != null && uiState.folders.none { it.id == expandedListFolderId }) {
            expandedListFolderId = null
        }
    }
    LaunchedEffect(uiState.books) {
        if (selectedBookIds.isNotEmpty()) {
            selectedBookIds = uiState.books.asSequence().map { it.id }
                .filter { it in selectedBookIds }.toSet()
        }
        expandedSearchBookId?.let { id ->
            if (uiState.books.none { it.id == id }) expandedSearchBookId = null
        }
        expandedListBookId?.let { id ->
            if (uiState.books.none { it.id == id }) expandedListBookId = null
        }
    }
    LaunchedEffect(deletingBookIds) {
        if (deletingBookIds.isNotEmpty()) {
            kotlinx.coroutines.delay(350)
            val deletesContextMenuTarget = contextMenuState.selectedBook?.id in deletingBookIds
            if (deletesContextMenuTarget && contextMenuState.phase != ContextMenuPhase.Idle) {
                snapshotFlow { contextMenuState.phase }.first { it == ContextMenuPhase.Idle }
            }
            viewModel.deleteBooks(booksPendingDeletion, pendingDeleteMode)
            deletingBookIds = emptySet()
            booksPendingDeletion = emptyList()
            pendingDeleteMode = BookDeleteMode.LOCAL_ONLY
            selectedBookIds = emptySet()
            isEditing = false
        }
    }
    LaunchedEffect(isSearchActive) {
        if (!isSearchActive) {
            kotlinx.coroutines.delay(540)
            if (!isSearchActive) searchQuery = ""
        }
    }

    val pageBackground = Modifier.background(AppColors.PageBg)
    val reportStartupDraw = if (onStartupContentDrawn != null && !uiState.isLoading &&
        (uiState.error != null || (bookshelfLocationRestored && listingReady && uiState.foldersLoaded))
    ) {
        Modifier.drawWithContent {
            drawContent()
            onStartupContentDrawn()
        }
    } else Modifier

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(pageBackground)
            .then(reportStartupDraw)
            .semantics { testTagsAsResourceId = true }
            .testTag(BOOKSHELF_SCREEN_TAG)
    ) {
        // ── 内容层（仅长按菜单 / 搜索 / 隐私门打开时高斯模糊） ──
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { renderEffect = contentBlur.at(contentBlurRadius()) }
                .then(pageBackground)
        ) {
            CoverAmbientGlow(
                coverPath = shelfGlowCoverPath,
                modifier = Modifier.align(Alignment.TopCenter)
            )
            OverscrollBounce(
                modifier = Modifier.fillMaxSize(),
                state = shelfBounceState,
                captureVerticalDrag = false,
                translateContent = true,
                onTopPullRelease = onShelfPullRelease,
                onTopPullDrag = { offset, delta -> hiddenPullState.onDrag(offset, delta) }
            ) {
                Column(
                    modifier = Modifier
                        .padding(start = navigationInsets.start)
                        .fillMaxSize()
                        .align(Alignment.TopCenter)
                ) {
                    Box(
                        Modifier
                            .graphicsLayer { renderEffect = headerBlur.at(contentBlurRadius() * 0.5f) }
                            .onGloballyPositioned { coordinates ->
                                if (coordinates.isAttached) onHeaderBottomChange(coordinates.boundsInRoot().bottom)
                            }
                    ) {
                        BookshelfHeader(
                            folderPath = currentPath,
                            libraryBookCount = uiState.books.size,
                            libraryFinishedBookCount = finishedBookCount,
                            isEditing = isEditing,
                            selectedCount = selectedBookIds.size,
                            allSelected = isEditing && filteredBooks.isNotEmpty() &&
                                filteredBooks.all { it.id in selectedBookIds },
                            selectedFilter = selectedFilter,
                            filterTabs = filterTabs,
                            layoutMode = effectiveLayoutMode,
                            sortBy = uiState.sortBy,
                            isWebdavSyncing = uiState.isWebdavSyncing,
                            onNavigateToFolder = navigateToFolder,
                            onFilterSelected = { selectedFilter = it },
                            onEditToggle = {
                                isEditing = !isEditing
                                expandedListBookId = null
                                expandedListFolderId = null
                                if (!isEditing) selectedBookIds = emptySet()
                            },
                            onDeleteSelected = {
                                booksPendingDeletion = uiState.books.filter { it.id in selectedBookIds }
                                showBatchDeleteConfirm = true
                            },
                            onTagSelected = { showBatchTagSheet = true },
                            onHideSelected = { requestHideBooks(selectedBookIds) },
                            onMoveSelected = { showBatchMoveSheet = true },
                            onRepairMetadata = { metadataRepairBookIds = selectedBookIds.toSet() },
                            onExportSelected = exportSelectedBooks,
                            onSelectAll = toggleSelectAll,
                            onCreateFolder = { showCreateFolderDialog = true },
                            onBrowseFilters = { categoriesPanelExpanded = true },
                            onSearchClick = {
                                isEditing = false
                                selectedBookIds = emptySet()
                                expandedSearchBookId = null
                                isSearchActive = true
                            },
                            onSearchBoundsChanged = { searchLauncherBounds = it },
                            onSyncClick = { viewModel.syncWebdavNow() },
                            onSyncStatusClick = { showSyncStatusSheet = true },
                            onRefreshClick = onRefreshAuthorizedDirectories,
                            onLayoutModeChange = changeLayout,
                            onSortByChange = viewModel::setSortBy,
                            onAddBook = if (isEditing) null else {
                                { onAddBook(renderedFolderId) }
                            },
                            syncBanner = {
                                WebdavSyncBanner(
                                    status = webdavSyncStatus,
                                    dismissedFailureAt = dismissedSyncFailureAt,
                                    onDismissFailure = viewModel::dismissSyncFailure,
                                    onOpenStatus = { showSyncStatusSheet = true }
                                )
                            }
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        BookshelfCollection(
                            layoutMode = effectiveLayoutMode,
                            books = filteredBooks,
                            folders = visibleFolders,
                            folderBookCounts = displayedFolderCounts,
                            folderFinishedBookCounts = displayedFolderFinishedCounts,
                            folderPreviewBooks = folderPreviewBooks,
                            tagNamesByBook = tagNamesByBook,
                            isLoading = uiState.isLoading || visibleListing == null,
                            deletingBookIds = deletingBookIds + hidingBookIds,
                            isEditing = isEditing,
                            selectedBookIds = selectedBookIds,
                            contextMenuState = contextMenuState,
                            folderContextMenuState = folderContextMenuState,
                            syncedBookIds = uiState.syncedBookIds,
                            downloadStates = uiState.downloadStates,
                            expandedListBookId = expandedListBookId,
                            expandedListFolderId = expandedListFolderId,
                            topPadding = 2.dp,
                            bottomPadding = collectionBottomPadding,
                            onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                            onSelectionToggle = toggleBookSelection,
                            onExpandedBookChange = {
                                expandedListFolderId = null
                                expandedListBookId = it
                            },
                            onExpandedFolderChange = {
                                expandedListBookId = null
                                expandedListFolderId = it
                            },
                            onBookClick = { book, bounds -> onNavigateToReader(book, bounds) },
                            onReorder = if (isSearchActive) null else viewModel::reorderBooks,
                            onFolderClick = openFolder,
                            onFolderRename = renameFolderFromList,
                            onFolderDelete = deleteFolderFromList,
                            onFolderSetCover = setFolderCoverFromList,
                            onFolderRemoveCover = removeFolderCoverFromList,
                            onFolderMove = moveFolderFromList,
                            onAddBook = { onAddBook(renderedFolderId) },
                            onEditInfo = editBookFromList,
                            onBookDetails = openDetailsFromList,
                            onMoveToFolder = moveBookFromList,
                            onDelete = deleteBookFromList,
                            onFavorite = { book -> viewModel.updateBook(book.copy(isFavorite = !book.isFavorite)) },
                            onCustomCover = chooseCoverFromList,
                            onRemoveCustomCover = removeCoverFromList,
                            onTags = editTagsFromList,
                            onBookmarksNotes = openNotesFromList,
                            onExportBook = exportBookFromList,
                            onToggleHidden = { book -> requestHideBooks(setOf(book.id)) },
                            onArchive = { book -> viewModel.archiveBook(book.id) },
                            onToggleReadStatus = { book -> viewModel.updateBook(book.toggleReadStatus()) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    alpha = folderTransitionAlpha.value
                                    translationY = folderTransitionOffset.value.dp.toPx()
                                }
                        )
                    }
                }
            }
            val statusBarTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
            app.shufang.reader.ui.privacy.HiddenLibraryPullIndicator(
                bounceState = shelfBounceState,
                pullState = hiddenPullState,
                enabled = hiddenPullEnabled,
                gapTop = 0.dp,
                restingGap = 0.dp,
                minCenter = statusBarTop + 22.dp,
                modifier = Modifier.align(Alignment.TopCenter).padding(start = navigationInsets.start).zIndex(1f)
            )
        }

        if (visibleListing == null && uiState.error == null) {
            DeferredLoadingIndicator(Modifier.align(Alignment.Center))
        }

        BookshelfSearchOverlay(
            visible = isSearchActive,
            query = searchQuery,
            books = uiState.books,
            tagNamesByBook = tagNamesByBook,
            expandedBookId = expandedSearchBookId,
            deletingBookIds = deletingBookIds,
            syncedBookIds = uiState.syncedBookIds,
            downloadStates = uiState.downloadStates,
            onQueryChange = { searchQuery = it },
            onDismiss = {
                isSearchActive = false
                expandedSearchBookId = null
            },
            onExpandedBookChange = { expandedSearchBookId = it },
            onBookClick = { book -> onNavigateToReader(book, null) },
            onEditInfo = { book ->
                expandedSearchBookId = null
                editingBook = book
                showEditDialog = true
            },
            onBookDetails = { book ->
                expandedSearchBookId = null
                BookDetailsActivity.start(context, book.id)
            },
            onMoveToFolder = { book ->
                expandedSearchBookId = null
                moveTargetBook = book
            },
            onDelete = { book ->
                expandedSearchBookId = null
                booksPendingDeletion = listOf(book)
                showBatchDeleteConfirm = true
            },
            onFavorite = { book -> viewModel.updateBook(book.copy(isFavorite = !book.isFavorite)) },
            onCustomCover = { book ->
                expandedSearchBookId = null
                coverSourceBook = book
            },
            onRemoveCustomCover = { book ->
                expandedSearchBookId = null
                viewModel.removeCustomCover(book)
            },
            onTags = { book ->
                expandedSearchBookId = null
                tagTargetBook = book
                showTagSheet = true
            },
            onBookmarksNotes = { book ->
                expandedSearchBookId = null
                openBookNotes(book)
            },
            onExportBook = { book ->
                expandedSearchBookId = null
                exportBooks(listOf(book))
            },
            onToggleReadStatus = { book ->
                expandedSearchBookId = null
                viewModel.updateBook(book.toggleReadStatus())
            },
            onArchive = { book ->
                expandedSearchBookId = null
                viewModel.archiveBook(book.id)
            },
            launcherBounds = searchLauncherBounds,
            modifier = Modifier.zIndex(2.6f)
        )

        if (categoriesPanelExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(2.8f)
                    .background(AppColors.PageBg)
            ) {
                BookshelfCategoriesMenuContent(
                    viewModel = viewModel,
                    onDismiss = { categoriesPanelExpanded = false },
                    onTargetSelected = { target ->
                        categoriesPanelExpanded = false
                        context.startActivity(BookshelfCategoryBooksActivity.createIntent(context, target))
                    },
                    onFolderSelected = { folder ->
                        categoriesPanelExpanded = false
                        openFolder(folder)
                    }
                )
            }
        }

        BookContextMenuOverlay(
            state = contextMenuState,
            onDelete = { book ->
                booksPendingDeletion = listOf(book)
                showBatchDeleteConfirm = true
            },
            onFavorite = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Favorite, book) },
            onPin = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Pin, book) },
            onCustomCover = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.CustomCover, book) },
            onRemoveCustomCover = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.RemoveCustomCover, book) },
            onBookmarksNotes = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.BookmarksNotes, book) },
            onExportBook = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Export, book) },
            onTags = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Tags, book) },
            onEditInfo = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.EditInfo, book) },
            onBookDetails = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.BookDetails, book) },
            onToggleReadStatus = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.ToggleReadStatus, book) },
            onMoveToFolder = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.MoveToFolder, book) },
            onArchive = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Archive, book) },
            onToggleWantToRead = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.WantToRead, book) },
            onToggleHidden = { book -> pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Hide, book) }
        )

        FolderContextMenuOverlay(
            state = folderContextMenuState,
            bookCount = folderContextMenuState.selectedFolder?.let { displayedFolderCounts[it.id] } ?: 0,
            previewBooks = folderContextMenuState.selectedFolder?.let { folderPreviewBooks[it.id] }.orEmpty(),
            onRename = { folder -> pendingFolderMenuAction = PendingFolderMenuAction(PendingFolderMenuActionType.Rename, folder) },
            onDelete = { folder -> pendingFolderMenuAction = PendingFolderMenuAction(PendingFolderMenuActionType.Delete, folder) },
            onSetCover = { folder -> pendingFolderMenuAction = PendingFolderMenuAction(PendingFolderMenuActionType.SetCover, folder) },
            onRemoveCover = { folder -> pendingFolderMenuAction = PendingFolderMenuAction(PendingFolderMenuActionType.RemoveCover, folder) },
            onMove = { folder -> pendingFolderMenuAction = PendingFolderMenuAction(PendingFolderMenuActionType.Move, folder) }
        )

        coverSourceBook?.let { sourceBook ->
            CustomCoverSourceSheet(
                book = sourceBook,
                onDismiss = { coverSourceBook = null },
                onPickImage = {
                    coverSourceBook = null
                    launchCoverPicker(sourceBook)
                },
                onWebSearch = {
                    coverSourceBook = null
                    runCatching { CoverSearchActivity.start(context, sourceBook.id, sourceBook.title) }
                        .onFailure { error -> onMessage(error.message ?: "Unable to open cover search") }
                }
            )
        }

        editingBook?.takeIf { showEditDialog }?.let { currentEditingBook ->
            EditBookInfoDialog(
                book = currentEditingBook,
                onDismiss = {
                    showEditDialog = false
                    editingBook = null
                },
                onConfirm = { title, author ->
                    viewModel.updateBook(currentEditingBook.copy(title = title, author = author))
                    showEditDialog = false
                    editingBook = null
                }
            )
        }

        tagTargetBook?.takeIf { showTagSheet }?.let { targetBook ->
            BookTagBottomSheet(
                tags = uiState.tags,
                bookId = targetBook.id,
                selectedTagIds = tagIdsByBook[targetBook.id].orEmpty(),
                onDismiss = {
                    showTagSheet = false
                    tagTargetBook = null
                },
                onTagCheckedChange = { tag, isChecked ->
                    viewModel.setBookTag(targetBook.id, tag.id, isChecked)
                },
                onCreateTag = { name, parentId -> viewModel.createAndAssignTag(targetBook.id, name, parentId) },
                onDeleteTag = { tag, deleteChildren -> viewModel.deleteTag(tag.id, deleteChildren) }
            )
        }

        metadataRepairBookIds?.let { bookIds ->
            BookMetadataRepairSheet(bookIds, viewModel, onDismiss = { metadataRepairBookIds = null })
        }

        if (showSyncStatusSheet) {
            WebdavSyncStatusSheet(
                viewModel = viewModel,
                onDismiss = { showSyncStatusSheet = false },
                onOpenLogs = {
                    context.startActivity(
                        app.shufang.reader.ui.settings.DetailActivity.createIntent(
                            context,
                            app.shufang.reader.ui.settings.WEBDAV_LOGS_CATEGORY
                        )
                    )
                },
                onOpenSettings = {
                    showSyncStatusSheet = false
                    context.startActivity(
                        app.shufang.reader.ui.settings.DetailActivity.createIntent(context, "webdav")
                    )
                }
            )
        }

        if (showBatchTagSheet) {
            BatchBookTagSheet(
                tags = uiState.tags,
                bookIds = selectedBookIds,
                selectedBookCount = selectedBookIds.size,
                onDismiss = { showBatchTagSheet = false },
                onCreateTag = { name -> viewModel.createAndAssignTagToBooks(selectedBookIds, name) },
                onApply = { tagIds ->
                    tagIds.forEach { tagId -> viewModel.addTagToBooks(selectedBookIds, tagId) }
                    showBatchTagSheet = false
                }
            )
        }

        if (showBatchMoveSheet) {
            FolderMoveSheet(
                folders = uiState.folders,
                selectedBookCount = selectedBookIds.size,
                sourceFolderId = renderedFolderId,
                onDismiss = { showBatchMoveSheet = false },
                onCreateFolder = { name, parentId -> viewModel.createFolder(name, parentId) },
                onMove = { targetFolderId -> requestBookMove(selectedBookIds, targetFolderId, isBatch = true) }
            )
        }

        moveTargetBook?.let { targetBook ->
            val sourceFolderId = uiState.bookFolderLinks
                .firstOrNull { it.bookId == targetBook.id }
                ?.folderId
            FolderMoveSheet(
                folders = uiState.folders,
                selectedBookCount = 1,
                sourceFolderId = sourceFolderId,
                onDismiss = { moveTargetBook = null },
                onCreateFolder = { name, parentId -> viewModel.createFolder(name, parentId) },
                onMove = { targetFolderId -> requestBookMove(setOf(targetBook.id), targetFolderId, isBatch = false) }
            )
        }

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

        if (showCreateFolderDialog) {
            FolderNameDialog(
                title = stringResource(R.string.new_category_folder),
                onDismiss = { showCreateFolderDialog = false },
                onConfirm = { name ->
                    viewModel.createFolder(name, renderedFolderId) { created ->
                        if (created != null) showCreateFolderDialog = false
                    }
                },
                storageChoices = buildList {
                    add(context.getString(R.string.folder_storage_virtual) to "")
                    uiState.authorizedBookDirectories.forEach { uri ->
                        add(
                            context.getString(R.string.folder_storage_authorized, uri.substringAfterLast('/')) to uri
                        )
                    }
                },
                onConfirmWithStorage = { name, storageUri ->
                    viewModel.createFolder(name, renderedFolderId, storageUri) { created ->
                        if (created != null) showCreateFolderDialog = false
                    }
                }
            )
        }

        renameFolder?.let { folder ->
            FolderNameDialog(
                title = stringResource(R.string.rename_folder),
                initialName = folder.name,
                onDismiss = { renameFolder = null },
                onConfirm = { name ->
                    viewModel.renameFolder(folder.id, name) { renamed ->
                        if (renamed) renameFolder = null
                    }
                }
            )
        }

        relocateFolder?.let { folder ->
            FolderRelocationSheet(
                folders = uiState.folders,
                sourceFolder = folder,
                onDismiss = { relocateFolder = null },
                onCreateFolder = { name, parentId -> viewModel.createFolder(name, parentId) },
                onMove = { targetParentId ->
                    viewModel.moveFolder(folder.id, targetParentId) { result ->
                        if (result == FolderMoveResult.Success) relocateFolder = null
                    }
                }
            )
        }

        deleteFolder?.let { folder ->
            val count = allFolderCounts[folder.id] ?: 0
            MochiDialog(
                visible = true,
                onDismissRequest = { deleteFolder = null },
                title = stringResource(R.string.delete_folder_title, folder.name),
                actions = persistentListOf(
                    MochiDialogAction(
                        label = stringResource(R.string.delete),
                        role = MochiDialogActionRole.Destructive,
                        onClick = {
                            viewModel.deleteFolder(folder.id)
                            deleteFolder = null
                        }
                    ),
                    MochiDialogAction(
                        label = stringResource(R.string.cancel),
                        role = MochiDialogActionRole.Cancel,
                        onClick = { deleteFolder = null }
                    )
                )
            ) {
                Text(
                    text = stringResource(R.string.delete_folder_confirm, count),
                    color = AppColors.TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        }

        if (showBatchDeleteConfirm) {
            val targets = booksPendingDeletion.ifEmpty { uiState.books.filter { it.id in selectedBookIds } }
            CloudAwareBookDeleteDialog(
                bookCount = targets.size,
                hasRemoteBooks = targets.any { it.remoteFileName != null },
                hasLocalCopies = targets.any { !it.isCloudOnly },
                onDismiss = {
                    showBatchDeleteConfirm = false
                    booksPendingDeletion = emptyList()
                },
                onDelete = { mode ->
                    if (mode == BookDeleteMode.CLOUD_ONLY) {
                        viewModel.deleteBooks(targets, mode)
                        booksPendingDeletion = emptyList()
                        selectedBookIds = emptySet()
                        isEditing = false
                    } else {
                        pendingDeleteMode = mode
                        booksPendingDeletion = targets
                        deletingBookIds = targets.mapTo(mutableSetOf()) { it.id }
                    }
                    showBatchDeleteConfirm = false
                }
            )
        }

        app.shufang.reader.ui.privacy.HiddenLibraryGate(
            visible = gateVisible,
            purpose = app.shufang.reader.ui.privacy.PasscodeGatePurpose.Unlock,
            forHide = booksAwaitingPasscode.isNotEmpty(),
            anchorInRoot = gateAnchor,
            motionState = gateMotion,
            onUnlocked = {
                gateVisible = false
                val pending = booksAwaitingPasscode
                booksAwaitingPasscode = emptySet()
                if (pending.isNotEmpty()) {
                    startHide(pending)
                } else {
                    lockViewModel.unlockSession()
                    onOpenHiddenLibrary()
                }
            },
            onDismiss = {
                gateVisible = false
                booksAwaitingPasscode = emptySet()
            },
            viewModel = lockViewModel,
            modifier = Modifier.zIndex(4f)
        )
    }
}

// ─── 顶部栏（Apple HIG 大标题 + MochiSearchBar + MochiSegmentedControl） ───

@Composable
private fun BookshelfHeader(
    folderPath: List<LibraryFolder>,
    libraryBookCount: Int,
    libraryFinishedBookCount: Int,
    isEditing: Boolean,
    selectedCount: Int,
    allSelected: Boolean,
    selectedFilter: BookshelfFilter,
    filterTabs: List<BookshelfFilterTab>,
    layoutMode: Int,
    sortBy: SortBy,
    isWebdavSyncing: Boolean,
    onNavigateToFolder: (String?) -> Unit,
    onFilterSelected: (BookshelfFilter) -> Unit,
    onEditToggle: () -> Unit,
    onDeleteSelected: () -> Unit,
    onTagSelected: () -> Unit,
    onHideSelected: () -> Unit,
    onMoveSelected: () -> Unit,
    onRepairMetadata: () -> Unit,
    onExportSelected: () -> Unit,
    onSelectAll: () -> Unit,
    onCreateFolder: () -> Unit,
    onBrowseFilters: () -> Unit,
    onSearchClick: () -> Unit,
    onSearchBoundsChanged: (Rect) -> Unit,
    onSyncClick: () -> Unit,
    onSyncStatusClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onLayoutModeChange: (Int) -> Unit,
    onSortByChange: (SortBy) -> Unit,
    onAddBook: (() -> Unit)?,
    syncBanner: @Composable () -> Unit
) {
    var moreOpen by remember { mutableStateOf(false) }
    var editMoreOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val sortLastReadLabel = stringResource(R.string.bookshelf_sort_last_read)
    val sortDateAddedLabel = stringResource(R.string.bookshelf_sort_date_added)
    val sortTitleLabel = stringResource(R.string.bookshelf_sort_title)
    val sortAuthorLabel = stringResource(R.string.bookshelf_sort_author)
    val sortCustomLabel = stringResource(R.string.bookshelf_sort_custom)
    val layoutGroupLabel = stringResource(R.string.bookshelf_layout)
    val sortGroupLabel = stringResource(R.string.bookshelf_sort_group)
    val viewSortGroupLabel = stringResource(R.string.bookshelf_menu_group_view_sort)
    val manageGroupLabel = stringResource(R.string.bookshelf_menu_group_manage)
    val moreGroupLabel = stringResource(R.string.bookshelf_menu_group_more)
    val currentSortLabel = when (sortBy) {
        SortBy.LAST_READ -> sortLastReadLabel
        SortBy.DATE_ADDED -> sortDateAddedLabel
        SortBy.TITLE -> sortTitleLabel
        SortBy.AUTHOR -> sortAuthorLabel
        SortBy.CUSTOM -> sortCustomLabel
    }
    val standardGridLabel = stringResource(R.string.bookshelf_standard_grid)
    val compactGridLabel = stringResource(R.string.bookshelf_compact_grid)
    val listLayoutLabel = stringResource(R.string.bookshelf_list_layout)
    val currentLayoutLabel = when (layoutMode) {
        BookshelfLayout.CompactGrid -> compactGridLabel
        BookshelfLayout.List -> listLayoutLabel
        else -> standardGridLabel
    }
    val sortMenuItems = listOf(
        ShelfMenuItem(sortLastReadLabel, selected = sortBy == SortBy.LAST_READ, onSelect = { onSortByChange(SortBy.LAST_READ) }),
        ShelfMenuItem(sortDateAddedLabel, selected = sortBy == SortBy.DATE_ADDED, onSelect = { onSortByChange(SortBy.DATE_ADDED) }),
        ShelfMenuItem(sortTitleLabel, selected = sortBy == SortBy.TITLE, onSelect = { onSortByChange(SortBy.TITLE) }),
        ShelfMenuItem(sortAuthorLabel, selected = sortBy == SortBy.AUTHOR, onSelect = { onSortByChange(SortBy.AUTHOR) }),
        ShelfMenuItem(sortCustomLabel, selected = sortBy == SortBy.CUSTOM, onSelect = { onSortByChange(SortBy.CUSTOM) })
    )
    val layoutMenuItems = listOf(
        ShelfMenuItem(standardGridLabel, AppIcons.SquaresFour, selected = layoutMode == BookshelfLayout.Grid, onSelect = { onLayoutModeChange(BookshelfLayout.Grid) }),
        ShelfMenuItem(compactGridLabel, AppIcons.SquaresFour, selected = layoutMode == BookshelfLayout.CompactGrid, onSelect = { onLayoutModeChange(BookshelfLayout.CompactGrid) }),
        ShelfMenuItem(listLayoutLabel, AppIcons.List, selected = layoutMode == BookshelfLayout.List, onSelect = { onLayoutModeChange(BookshelfLayout.List) })
    )
    // Apple HIG 菜单分组：视图与排序（二级折叠）/ 书架管理 / 更多，全部既有功能零丢失。
    val moreItems = buildList {
        add(
            ShelfMenuItem(
                label = sortGroupLabel,
                icon = AppIcons.SortAscending,
                subtitle = currentSortLabel,
                sectionTitle = viewSortGroupLabel,
                subItems = sortMenuItems
            )
        )
        add(
            ShelfMenuItem(
                label = layoutGroupLabel,
                icon = AppIcons.SquaresFour,
                subtitle = currentLayoutLabel,
                subItems = layoutMenuItems
            )
        )
        add(
            ShelfMenuItem(
                label = stringResource(R.string.bookshelf_categories_title),
                icon = AppIcons.ListBullets,
                sectionTitle = manageGroupLabel,
                onSelect = onBrowseFilters
            )
        )
        if (onAddBook != null) {
            add(ShelfMenuItem(stringResource(R.string.bookshelf_import_book), AppIcons.Plus, onSelect = onAddBook))
        }
        add(ShelfMenuItem(stringResource(R.string.new_category_folder), AppIcons.FolderPlus, onSelect = onCreateFolder))
        add(ShelfMenuItem(stringResource(R.string.refresh_authorized_folders), AppIcons.ArrowClockwise, onSelect = onRefreshClick))
        add(ShelfMenuItem(stringResource(R.string.bookshelf_batch_select), AppIcons.Check, onSelect = onEditToggle))
        add(
            ShelfMenuItem(
                label = stringResource(if (isWebdavSyncing) R.string.webdav_syncing else R.string.webdav_sync_now),
                icon = AppIcons.ArrowsClockwise,
                sectionTitle = moreGroupLabel,
                enabled = !isWebdavSyncing,
                onSelect = { if (!isWebdavSyncing) onSyncClick() }
            )
        )
        add(ShelfMenuItem(stringResource(R.string.webdav_sync_status_menu), AppIcons.Cloud, onSelect = onSyncStatusClick))
    }
    val editMoreItems = buildList {
        add(ShelfMenuItem(stringResource(R.string.move_to_folder), AppIcons.FolderSimple, onSelect = onMoveSelected))
        add(ShelfMenuItem(stringResource(R.string.book_metadata_repair_action), AppIcons.TextT, onSelect = onRepairMetadata))
        add(ShelfMenuItem(stringResource(R.string.book_export_action), AppIcons.DownloadSimple, onSelect = onExportSelected))
    }

    Column(Modifier.fillMaxWidth()) {
        // M2.3：书架头统一走 MainTabHeader —— 与主页 / 统计同一 24dp 页边、同一标题基线、零负字距。
        // 头部底色让位给外层画布 + 封面氛围光晕（不再自铺不透明 PageBg，否则会盖住顶部色雾）。
        MainTabHeader(
            eyebrow = if (folderPath.isEmpty()) {
                stringResource(R.string.bookshelf_library_summary, libraryBookCount, libraryFinishedBookCount)
            } else null,
            horizontalPadding = 24.dp,
            trailing = {
                if (onAddBook != null && !isEditing) {
                    ShelfGlassIconButton(
                        icon = AppIcons.Plus,
                        contentDescription = stringResource(R.string.import_book),
                        onClick = onAddBook
                    )
                    Spacer(Modifier.width(8.dp))
                }
                if (isEditing) {
                    ShelfTextButton(
                        text = stringResource(R.string.done),
                        onClick = onEditToggle,
                        color = AppColors.Accent
                    )
                } else {
                    // iOS 27 联体液态玻璃胶囊：把原先散开的 ✏️ / … 两颗圆钮合并为一颗冰雕胶囊，
                    // 独立的 `+` 圆钮保持主操作焦点（与参考图的「圆钮 + 联体胶囊」布局一致）。
                    val noteDescription = stringResource(R.string.bookshelf_new_markdown_note)
                    val moreDescription = stringResource(R.string.more_options)
                    ShelfPopupMenu(
                        expanded = moreOpen,
                        onDismiss = { moreOpen = false },
                        items = moreItems,
                        width = 244.dp
                    ) {
                        MochiJoinedGlassCapsule(
                            items = listOf(
                                MochiJoinedCapsuleItem(
                                    icon = AppIcons.PencilSimple,
                                    contentDescription = noteDescription,
                                    contentKey = "shelf_new_markdown_note",
                                    onClick = {
                                        context.startActivity(MarkdownEditorLauncher.newDocumentIntent(context))
                                    }
                                ),
                                MochiJoinedCapsuleItem(
                                    icon = AppIcons.DotsThreeVertical,
                                    contentDescription = moreDescription,
                                    contentKey = "shelf_more",
                                    onClick = { moreOpen = !moreOpen }
                                )
                            )
                        )
                    }
                }
            }
        ) {
            BookshelfTitleRow(
                path = folderPath,
                onNavigateToFolder = onNavigateToFolder,
                modifier = Modifier.weight(1f)
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(4.dp))
            if (isEditing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShelfGlassIconButton(
                        icon = AppIcons.Trash,
                        contentDescription = stringResource(R.string.delete),
                        onClick = onDeleteSelected,
                        enabled = selectedCount > 0,
                        tint = AppColors.Destructive
                    )
                    ShelfGlassIconButton(
                        icon = AppIcons.Tag,
                        contentDescription = stringResource(R.string.tag_sheet_title),
                        onClick = onTagSelected,
                        enabled = selectedCount > 0
                    )
                    ShelfGlassIconButton(
                        icon = AppIcons.EyeSlash,
                        contentDescription = stringResource(R.string.hidden_library_hide),
                        onClick = onHideSelected,
                        enabled = selectedCount > 0
                    )
                    ShelfPopupMenu(
                        expanded = editMoreOpen,
                        onDismiss = { editMoreOpen = false },
                        items = editMoreItems,
                        width = 224.dp
                    ) {
                        ShelfGlassIconButton(
                            icon = AppIcons.DotsThreeVertical,
                            contentDescription = stringResource(R.string.more_options),
                            onClick = { editMoreOpen = !editMoreOpen },
                            enabled = selectedCount > 0
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    ShelfTextButton(
                        text = stringResource(if (allSelected) R.string.selection_deselect_all else R.string.select_all),
                        onClick = onSelectAll,
                        color = AppColors.Accent
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.selected_books_count_compact, selectedCount),
                    color = AppColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            } else {
                BookshelfSearchLauncher(
                    onClick = onSearchClick,
                    onBoundsChanged = onSearchBoundsChanged,
                    modifier = Modifier.fillMaxWidth()
                )
                val primary = remember { listOf(BookshelfFilter.All, BookshelfFilter.Favorites, BookshelfFilter.EpubMobi, BookshelfFilter.Pdf) }
                val extra = selectedFilter.takeUnless { filter -> primary.any { it == filter } }
                val segmentFilters = if (extra != null) primary + extra else primary
                val segmentLabels = persistentListOf(
                    *segmentFilters.map { filter ->
                        filterTabs.firstOrNull { it.filter == filter }?.label
                            ?: stringResource(R.string.filter_all)
                    }.toTypedArray()
                )
                val selectedIndex = segmentFilters.indexOf(selectedFilter).coerceAtLeast(0)
                Spacer(Modifier.height(8.dp))
                MochiSegmentedControl(
                    selectedIndex = selectedIndex,
                    onSelect = { index -> segmentFilters.getOrNull(index)?.let(onFilterSelected) },
                    items = segmentLabels,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(4.dp))
            syncBanner()
        }
    }
}

/** 书架顶栏 44dp 玻璃圆钮：统一走 mochi-compose [MochiBarIconButton]，与其它 Tab 顶栏质感一致。 */
@Composable
private fun ShelfGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = AppColors.TextPrimary
) {
    MochiBarIconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        ControlIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp),
            tint = if (enabled) tint else tint.copy(alpha = 0.35f)
        )
    }
}

@Composable
private fun BookshelfTitleRow(
    path: List<LibraryFolder>,
    onNavigateToFolder: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(path, scrollState.maxValue) {
        scrollState.scrollTo(scrollState.maxValue)
    }
    Row(
        modifier = modifier.horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (path.isEmpty()) {
            MainTabTitle(stringResource(R.string.bookshelf_title))
        } else {
            val rootInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .shelfPress(rootInteraction, label = "bookshelfBreadcrumb")
                    .clip(AppRoundedCornerShape(8.dp))
                    .combinedClickable(
                        interactionSource = rootInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = { onNavigateToFolder(null) }
                    )
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = stringResource(R.string.bookshelf_title),
                    color = AppColors.Accent,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.sp,
                    maxLines = 1
                )
            }
            path.forEachIndexed { index, folder ->
                ControlIcon(
                    imageVector = AppIcons.CaretRight,
                    contentDescription = null,
                    tint = AppColors.TextSecondary.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 4.dp).size(14.dp)
                )
                val last = index == path.lastIndex
                val folderInteraction = remember(folder.id) { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .then(if (last) Modifier else Modifier.shelfPress(folderInteraction, label = "bookshelfBreadcrumb"))
                        .clip(AppRoundedCornerShape(8.dp))
                        .combinedClickable(
                            enabled = !last,
                            interactionSource = folderInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = { onNavigateToFolder(folder.id) }
                        )
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = folder.name,
                        color = if (last) AppColors.TextPrimary else AppColors.Accent,
                        fontSize = if (last) 26.sp else 20.sp,
                        lineHeight = if (last) 31.sp else 24.sp,
                        fontWeight = if (last) FontWeight.Bold else FontWeight.SemiBold,
                        letterSpacing = 0.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun EditBookInfoDialog(
    book: Book,
    onDismiss: () -> Unit,
    onConfirm: (title: String, author: String) -> Unit
) {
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
                onClick = { onConfirm(title.trim(), author.trim()) }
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

// ─── 书架集合（列表 / 无字网格 / 紧凑 3 列，全部共用同一套 Apple 组件） ───

@Composable
internal fun BookshelfCollection(
    layoutMode: Int,
    books: List<Book>,
    tagNamesByBook: Map<String, List<String>>,
    isLoading: Boolean,
    deletingBookIds: Set<String>,
    isEditing: Boolean,
    selectedBookIds: Set<String>,
    contextMenuState: BookContextMenuState,
    folderContextMenuState: FolderContextMenuState = rememberFolderContextMenuState(),
    syncedBookIds: Set<String>,
    downloadStates: Map<String, BookDownloadState> = emptyMap(),
    expandedListBookId: String?,
    expandedListFolderId: String? = null,
    topPadding: Dp,
    bottomPadding: Dp,
    onHaptic: () -> Unit,
    onSelectionToggle: (Book) -> Unit,
    onExpandedBookChange: (String?) -> Unit,
    onExpandedFolderChange: (String?) -> Unit = {},
    onBookClick: (Book, Rect?) -> Unit,
    onAddBook: () -> Unit,
    onEditInfo: (Book) -> Unit,
    onBookDetails: (Book) -> Unit = {},
    onMoveToFolder: (Book) -> Unit = {},
    onDelete: (Book) -> Unit,
    onFavorite: (Book) -> Unit,
    onCustomCover: (Book) -> Unit,
    onRemoveCustomCover: (Book) -> Unit,
    onTags: (Book) -> Unit,
    onBookmarksNotes: (Book) -> Unit,
    onExportBook: ((Book) -> Unit)? = null,
    folders: List<LibraryFolder> = emptyList(),
    folderBookCounts: Map<String, Int> = emptyMap(),
    folderFinishedBookCounts: Map<String, Int> = emptyMap(),
    folderPreviewBooks: Map<String, List<Book?>> = emptyMap(),
    onFolderClick: (LibraryFolder) -> Unit = {},
    onFolderRename: (LibraryFolder) -> Unit = {},
    onFolderDelete: (LibraryFolder) -> Unit = {},
    onFolderSetCover: (LibraryFolder) -> Unit = {},
    onFolderRemoveCover: (LibraryFolder) -> Unit = {},
    onFolderMove: (LibraryFolder) -> Unit = {},
    showAddBook: Boolean = true,
    /** Hide on the shelf, unhide in the hidden library; null leaves the action out. */
    onToggleHidden: ((Book) -> Unit)? = null,
    onArchive: ((Book) -> Unit)? = null,
    onToggleReadStatus: (Book) -> Unit = {},
    onReorder: ((List<String>) -> Unit)? = null,
    overlayTopPadding: (() -> Dp)? = null,
    modifier: Modifier = Modifier
) {
    val targetMode = BookshelfLayout.normalize(layoutMode)
    val useWideLayout = currentAdaptiveWindowInfo().usesWideLayout
    var renderedMode by remember { mutableStateOf(targetMode) }
    var transitionInProgress by remember { mutableStateOf(false) }
    val transitionAlpha = remember { Animatable(1f) }
    val transitionScale = remember { Animatable(1f) }
    val horizontalPadding = if (renderedMode == BookshelfLayout.List) 16.dp else 20.dp
    val collectionPadding = remember(horizontalPadding, topPadding, bottomPadding) {
        PaddingValues(start = horizontalPadding, top = topPadding, end = horizontalPadding, bottom = bottomPadding)
    }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val reorderMotion = LocalMotionEnabled.current && !LocalEInkMode.current
    val listReorder = rememberLazyListReorderState<Book>(listState, listReorderKey)
    val gridColumns = if (renderedMode == BookshelfLayout.CompactGrid) 3 else 2
    val gridReorder = rememberLazyGridReorderState<Book>(gridState, { book -> "grid_${gridColumns}_${book.id}" })
    var liftedBookId by remember { mutableStateOf<String?>(null) }
    var menuHeldBookId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(contextMenuState.phase) {
        if (contextMenuState.phase == ContextMenuPhase.Idle) menuHeldBookId = null
    }
    val currentBooks by rememberUpdatedState(books)
    val currentOnReorder by rememberUpdatedState(onReorder)
    val anchorScope = LocalBookReaderAnchorScope.current
    val closingBookId = anchorScope?.transitionState?.let { transition ->
        transition.activeBookId?.takeIf { transition.phase == BookReaderTransitionPhase.Closing }
    }
    LaunchedEffect(closingBookId, books, folders, renderedMode, isLoading) {
        val bookId = closingBookId ?: return@LaunchedEffect
        val index = books.indexOfFirst { it.id == bookId }
        if (index < 0) return@LaunchedEffect
        val listItemIndex = folders.size + index
        val gridItemIndex = (if (folders.isEmpty()) 0 else 1) + index
        runCatching {
            if (renderedMode == BookshelfLayout.List) {
                if (listState.layoutInfo.visibleItemsInfo.none { it.key == "list_$bookId" }) {
                    listState.scrollToItem(listItemIndex)
                }
            } else {
                if (gridState.layoutInfo.visibleItemsInfo.none { it.key == "grid_${gridColumns}_$bookId" }) {
                    gridState.scrollToItem(gridItemIndex)
                }
            }
        }
    }

    LaunchedEffect(targetMode) {
        if (targetMode != renderedMode) {
            transitionInProgress = true
            try {
                androidx.compose.runtime.withFrameNanos { }
                coroutineScope {
                    launch { transitionAlpha.animateTo(0f, tween(140, easing = AppEasing.Standard)) }
                    launch { transitionScale.animateTo(0.94f, tween(150, easing = AppEasing.Standard)) }
                }
                renderedMode = targetMode
                transitionAlpha.snapTo(0f)
                transitionScale.snapTo(0.94f)
                androidx.compose.runtime.withFrameNanos { }
                coroutineScope {
                    launch { transitionAlpha.animateTo(1f, tween(190, easing = AppEasing.Decelerate)) }
                    launch { transitionScale.animateTo(1f, tween(210, easing = AppEasing.Decelerate)) }
                }
            } finally {
                transitionAlpha.snapTo(1f)
                transitionScale.snapTo(1f)
                transitionInProgress = false
            }
        }
    }

    val transitionModifier = if (transitionInProgress) {
        modifier.graphicsLayer {
            alpha = transitionAlpha.value
            scaleX = transitionScale.value
            scaleY = transitionScale.value
        }
    } else modifier

    Box(modifier = transitionModifier) {
        if (renderedMode == BookshelfLayout.List) {
            val listBooks = listReorder.draftOrder?.let { draft -> mergeDraftGroup(books, draft) } ?: books
            val hasAddRow = showAddBook && !isLoading && !isEditing
            val folderCount = folders.size
            val totalRows = folderCount + listBooks.size + if (hasAddRow) 1 else 0
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = collectionPadding,
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                folders.forEachIndexed { index, folder ->
                    item(key = "folder_list_${folder.id}", contentType = "folder_list") {
                        Box(Modifier.mainTabEntrance()) {
                            ShelfFolderListRow(
                                folder = folder,
                                bookCount = folderBookCounts[folder.id] ?: 0,
                                finishedBookCount = folderFinishedBookCounts[folder.id] ?: 0,
                                previewBooks = folderPreviewBooks[folder.id].orEmpty(),
                                enabled = !isEditing,
                                expanded = !isEditing && expandedListFolderId == folder.id,
                                onClick = { onFolderClick(folder) },
                                onLongClick = {
                                    onHaptic()
                                    onExpandedFolderChange(if (expandedListFolderId == folder.id) null else folder.id)
                                },
                                onRename = { onFolderRename(folder) },
                                onDelete = { onFolderDelete(folder) },
                                onSetCover = { onFolderSetCover(folder) },
                                onRemoveCover = { onFolderRemoveCover(folder) },
                                onMove = { onFolderMove(folder) },
                                isFirst = index == 0,
                                isLast = index == totalRows - 1
                            )
                        }
                    }
                }
                lazyListItemsIndexed(
                    items = listBooks,
                    key = { _, book -> "list_${book.id}" },
                    contentType = { _, _ -> "book_list" }
                ) { index, book ->
                    val listDrag = if (onReorder != null && !isEditing && !transitionInProgress) {
                        BookDragCallbacks(
                            onLift = {
                                onHaptic()
                                liftedBookId = book.id
                            },
                            onDragStart = {
                                val all = currentBooks
                                val group = pinnedGroupRange(all, all.indexOf(book)) { it.isPinned }
                                if (group.isEmpty()) {
                                    false
                                } else {
                                    onExpandedBookChange(null)
                                    listReorder.start(book, all.slice(group))
                                }
                            },
                            onDrag = { delta -> listReorder.dragBy(delta.y) },
                            onDragEnd = {
                                liftedBookId = null
                                val draft = listReorder.finish(animateDrop = reorderMotion)
                                commitBookOrder(currentBooks, draft, currentOnReorder)
                            },
                            onDragCancel = {
                                liftedBookId = null
                                listReorder.cancel()
                            },
                            onMenu = {
                                liftedBookId = null
                                onHaptic()
                                onExpandedBookChange(if (expandedListBookId == book.id) null else book.id)
                            }
                        )
                    } else null
                    val listHolding = liftedBookId == book.id && listReorder.draggedItem != book
                    val listLiftScale by animateFloatAsState(
                        targetValue = when {
                            !reorderMotion -> 1f
                            listHolding -> HOLD_GROW_LIST_SCALE
                            listReorder.draggedItem == book -> 1.02f
                            else -> 1f
                        },
                        animationSpec = if (listHolding) {
                            tween(HOLD_TO_MENU_MILLIS.toInt(), easing = LinearEasing)
                        } else {
                            spring(dampingRatio = 0.7f, stiffness = 500f)
                        },
                        label = "listLift"
                    )
                    val rowIndex = folderCount + index
                    val actions = ShelfRowActions(
                        onBookDetails = { onBookDetails(book) },
                        onMoveToFolder = { onMoveToFolder(book) },
                        onEditInfo = { onEditInfo(book) },
                        onDelete = { onDelete(book) },
                        onFavorite = { onFavorite(book) },
                        onCustomCover = { onCustomCover(book) },
                        onRemoveCustomCover = { onRemoveCustomCover(book) },
                        onTags = { onTags(book) },
                        onBookmarksNotes = { onBookmarksNotes(book) },
                        onExportBook = onExportBook?.let { export -> { export(book) } },
                        onToggleReadStatus = { onToggleReadStatus(book) },
                        onToggleHidden = onToggleHidden?.let { toggle -> { toggle(book) } },
                        onArchive = onArchive?.let { archive -> { archive(book) } }
                    )
                    Box(
                        Modifier
                            .then(
                                reorderableItemMotion(
                                    book, listReorder,
                                    motionEnabled = reorderMotion && listReorder.draftOrder != null
                                )
                            )
                            .graphicsLayer {
                                scaleX = listLiftScale
                                scaleY = listLiftScale
                            }
                            .mainTabEntrance()
                    ) {
                        ShelfBookListRow(
                            book = book,
                            isEditing = isEditing,
                            selected = book.id in selectedBookIds,
                            isDeleting = book.id in deletingBookIds,
                            isExpanded = !isEditing && expandedListBookId == book.id,
                            isSynced = book.id in syncedBookIds,
                            downloadState = downloadStates[book.id],
                            tagNames = tagNamesByBook[book.id].orEmpty(),
                            onExpandedChange = {
                                onExpandedBookChange(if (expandedListBookId == book.id) null else book.id)
                            },
                            onClick = { onBookClick(book, null) },
                            onSelectionToggle = { onSelectionToggle(book) },
                            dragCallbacks = listDrag,
                            isFirst = rowIndex == 0,
                            isLast = rowIndex == totalRows - 1,
                            actions = actions
                        )
                    }
                }
                if (hasAddRow) {
                    item(key = "add_book_list", contentType = "add_book_list") {
                        Box(Modifier.mainTabEntrance()) {
                            ShelfAddBookListRow(
                                isFirst = folderCount == 0 && listBooks.isEmpty(),
                                isLast = true,
                                onClick = onAddBook
                            )
                        }
                    }
                }
            }
        } else {
            // 默认 2 列无字大书封 + 紧凑 3 列 + 编辑多选 + 拖拽草稿：全部走同一个 BookshelfWordlessGrid。
            BookshelfWordlessGrid(
                books = books,
                folders = folders,
                folderBookCounts = folderBookCounts,
                folderFinishedBookCounts = folderFinishedBookCounts,
                folderPreviewBooks = folderPreviewBooks,
                tagNamesByBook = tagNamesByBook,
                columns = gridColumns,
                adaptiveColumns = useWideLayout && renderedMode >= BookshelfLayout.Grid,
                gridState = gridState,
                contentPadding = collectionPadding,
                isEditing = isEditing,
                selectedBookIds = selectedBookIds,
                deletingBookIds = deletingBookIds,
                syncedBookIds = syncedBookIds,
                downloadStates = downloadStates,
                liftedBookId = liftedBookId,
                menuHeldBookId = menuHeldBookId,
                reorderMotion = reorderMotion,
                transitionInProgress = transitionInProgress,
                showAddBook = showAddBook,
                isLoading = isLoading,
                allowReorder = onReorder != null,
                gridReorder = gridReorder,
                onHaptic = onHaptic,
                onSelectionToggle = onSelectionToggle,
                onBookClick = { book, bounds -> onBookClick(book, bounds) },
                onBookLongPressMenu = { book, bounds -> contextMenuState.onLongPressConfirmed(book = book, bounds = bounds, onHaptic = onHaptic) },
                onBookMoreClick = { book, bounds -> contextMenuState.onLongPressConfirmed(book = book, bounds = bounds, onHaptic = onHaptic) },
                onFolderClick = onFolderClick,
                onFolderLongPressMenu = { folder, bounds -> folderContextMenuState.onLongPressConfirmed(folder = folder, bounds = bounds, onHaptic = onHaptic) },
                onAddBook = onAddBook,
                onLift = { book ->
                    onHaptic()
                    liftedBookId = book.id
                },
                onDragStart = { book ->
                    val all = currentBooks
                    val group = pinnedGroupRange(all, all.indexOf(book)) { it.isPinned }
                    !group.isEmpty() && gridReorder.start(book, all, group)
                },
                onDrag = { delta -> gridReorder.dragBy(delta) },
                onDragEnd = {
                    liftedBookId = null
                    val draft = gridReorder.finish(animateDrop = reorderMotion)
                    commitBookOrder(currentBooks, draft, currentOnReorder)
                },
                onDragCancel = {
                    liftedBookId = null
                    gridReorder.cancel()
                },
                onMenuOpened = { book, bounds ->
                    menuHeldBookId = book.id
                    liftedBookId = null
                    contextMenuState.onLongPressConfirmed(book = book, bounds = bounds, onHaptic = onHaptic)
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun ShelfAddBookListRow(
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit
) {
    val shape = shelfListRowShape(isFirst, isLast)
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardBg, shape)
    ) {
        if (!isFirst) ShelfHairline(startInset = 0.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ShelfListRowMinHeight)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .shelfPress(interactionSource, pressedScale = 0.985f, label = "shelfAddBookRow")
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(AppColors.Accent.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(
                    imageVector = AppIcons.Plus,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = AppColors.Accent
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.import_book),
                color = AppColors.Accent,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }
        if (!isLast) ShelfHairline(startInset = ShelfListTextInset)
    }
}

// ─── 菜单 / 选择状态模型 ───

private enum class PendingBookMenuActionType {
    Favorite, Pin, CustomCover, RemoveCustomCover, BookmarksNotes, Export, Tags,
    EditInfo, BookDetails, ToggleReadStatus, MoveToFolder, Hide, Archive, WantToRead
}

private data class PendingBookMenuAction(
    val type: PendingBookMenuActionType,
    val book: Book
)

internal data class PendingCrossStorageBookMove(
    val bookIds: Set<String>,
    val targetFolderId: String?,
    val isBatch: Boolean,
    val targetName: String
)

private enum class PendingFolderMenuActionType {
    Rename, SetCover, RemoveCover, Move, Delete
}

private data class PendingFolderMenuAction(
    val type: PendingFolderMenuActionType,
    val folder: LibraryFolder
)

internal sealed interface BookshelfFilter {
    data object All : BookshelfFilter
    data object EpubMobi : BookshelfFilter
    data object Pdf : BookshelfFilter
    data object Markdown : BookshelfFilter
    data object Txt : BookshelfFilter
    data object Comic : BookshelfFilter
    data object Favorites : BookshelfFilter
    data class Tag(val tagId: String) : BookshelfFilter

    fun encode(): String = when (this) {
        All -> "all"
        EpubMobi -> "epub_mobi"
        Pdf -> "pdf"
        Markdown -> "markdown"
        Txt -> "txt"
        Comic -> "comic"
        Favorites -> "favorites"
        is Tag -> TAG_PREFIX + tagId
    }

    companion object {
        private const val TAG_PREFIX = "tag:"

        fun decode(value: String?): BookshelfFilter = when {
            value == null -> All
            value.startsWith(TAG_PREFIX) ->
                value.removePrefix(TAG_PREFIX).takeIf { it.isNotEmpty() }?.let(::Tag) ?: All
            else -> when (value) {
                "epub_mobi" -> EpubMobi
                "pdf" -> Pdf
                "markdown" -> Markdown
                "txt" -> Txt
                "comic" -> Comic
                "favorites" -> Favorites
                else -> All
            }
        }
    }
}

private val BookshelfFilterSaver = androidx.compose.runtime.saveable.Saver<BookshelfFilter, String>(
    save = { it.encode() },
    restore = { BookshelfFilter.decode(it) }
)

private data class BookshelfFilterTab(
    val filter: BookshelfFilter,
    val label: String
)

private val listReorderKey: (Book) -> String = { "list_${it.id}" }

/** Sizes a still long press grows a book to before its menu opens. */
internal const val HOLD_GROW_GRID_SCALE = 1.12f
private const val HOLD_GROW_LIST_SCALE = 1.04f

/** Outward speed (scale per second) a held cover carries into its menu: the overshoot. */
internal const val HOLD_POP_VELOCITY = 0.6f

/** [books] with the dragged group replaced by its draft order (the other group stays put). */
private fun mergeDraftGroup(books: List<Book>, draft: List<Book>): List<Book> {
    if (draft.isEmpty()) return books
    val ids = draft.mapTo(HashSet()) { it.id }
    val first = books.indexOfFirst { it.id in ids }
    if (first < 0) return books
    val rest = books.filterNot { it.id in ids }
    return rest.take(first) + draft + rest.drop(first)
}

/** Hands a finished drag to [onReorder] when it changed the order of [books]. */
private fun commitBookOrder(
    books: List<Book>,
    draft: List<Book>?,
    onReorder: ((List<String>) -> Unit)?
) {
    if (draft == null || onReorder == null) return
    val order = mergeDraftGroup(books, draft).map { it.id }
    if (order != books.map { it.id }) onReorder(order)
}

private const val BOOKSHELF_SCREEN_TAG = "bookshelf_screen"
