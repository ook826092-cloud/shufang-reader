@file:Suppress(
    "FunctionNaming",
    "TooManyFunctions",
    "LongMethod",
    "LongParameterList",
    "MagicNumber",
    "MaxLineLength",
    "UnusedParameter",
    "UnusedPrivateProperty",
    "UnusedPrivateMember",
    "SpreadOperator",
    "ComplexCondition",
    "CyclomaticComplexMethod"
)

package app.shufang.reader.ui.home

import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.CollapsingPageScaffold
import app.shufang.reader.ui.components.ConfigurableBackHandler
import app.shufang.reader.ui.components.DisclosureChevron
import app.shufang.reader.ui.components.LocalCollapsingPageBottomInset
import app.shufang.reader.ui.components.LocalCollapsingPageTopInset
import app.shufang.reader.ui.components.LocalPredictiveBackEnabled
import app.shufang.reader.ui.components.AppDropdownMenu
import app.shufang.reader.ui.components.AppDropdownMenuItem
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.ui.animation.AppEasing
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.util.FileUtils
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.mochiListDivider
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.shape.MochiRoundedRectangle

private val FolderBooksPageMargin = 16.dp
private val FolderBooksRowHorizontalPadding = 16.dp
private val FolderBooksRowVerticalPadding = 10.dp
private val FolderBooksCoverWidth = 40.dp
private val FolderBooksCoverHeight = 56.dp
private val FolderBooksRowGap = 12.dp
private val FolderBooksRowDividerInset =
    FolderBooksRowHorizontalPadding + FolderBooksCoverWidth + FolderBooksRowGap
private val FolderBooksListMinHeight = 76.dp
private val FolderBooksCoverShape = MochiRoundedRectangle(6.dp)

/**
 * State of the folder books page. Lives in the Activity so the system back gesture, the header
 * back button and the folder navigation all share one source of truth.
 */
@Composable
internal fun AuthorizedFolderBooksRoute(
    predictiveBackEnabled: Boolean,
    onExit: () -> Unit,
    onConfirmSelection: (Set<String>) -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val motionEnabled = LocalMotionEnabled.current
    val eInkMode = LocalEInkMode.current
    var requestedFolderKey by remember { mutableStateOf<String?>(null) }
    var selection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var folderNavigationForward by remember { mutableStateOf(true) }
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val files = uiState.authorizedFolderFiles
    val fileInputs = remember(files) { files.map { it.toFolderBooksFile() } }
    val filesByKey = remember(files) { files.associateBy { it.folderBooksKey() } }
    val tree = remember(fileInputs, uiState.authorizedFolderFolders) {
        buildAuthorizedFolderTree(fileInputs, uiState.authorizedFolderFolders)
    }
    val currentFolderKey = tree.resolve(requestedFolderKey)
    // The drawn level lags one animation behind the requested one, exactly like the bookshelf.
    var renderedFolderKey by remember { mutableStateOf(currentFolderKey) }
    var hasRenderedContent by remember { mutableStateOf(tree.items(renderedFolderKey).isNotEmpty()) }
    val folderTransitionAlpha = remember { Animatable(1f) }
    val folderTransitionOffset = remember { Animatable(0f) }

    LaunchedEffect(currentFolderKey, motionEnabled, eInkMode) {
        if (currentFolderKey == renderedFolderKey) return@LaunchedEffect
        if (eInkMode || !hasRenderedContent) {
            // The first real level (remembered content finishing its load) appears instantly.
            renderedFolderKey = currentFolderKey
            hasRenderedContent = true
            folderTransitionAlpha.snapTo(1f)
            folderTransitionOffset.snapTo(0f)
            return@LaunchedEffect
        }
        if (!motionEnabled) {
            folderTransitionOffset.snapTo(0f)
            folderTransitionAlpha.animateTo(0f, tween(70, easing = AppEasing.Standard))
            renderedFolderKey = currentFolderKey
            folderTransitionAlpha.snapTo(0f)
            folderTransitionAlpha.animateTo(1f, tween(90, easing = AppEasing.Standard))
            return@LaunchedEffect
        }
        val direction = if (folderNavigationForward) -1f else 1f
        coroutineScope {
            launch {
                folderTransitionAlpha.animateTo(0f, tween(160, easing = AppEasing.Accelerate))
            }
            launch {
                folderTransitionOffset.animateTo(
                    32f * direction,
                    tween(180, easing = AppEasing.Accelerate)
                )
            }
        }
        renderedFolderKey = currentFolderKey
        hasRenderedContent = true
        folderTransitionAlpha.snapTo(0f)
        folderTransitionOffset.snapTo(-32f * direction)
        coroutineScope {
            launch {
                folderTransitionAlpha.animateTo(1f, tween(220, easing = AppEasing.Decelerate))
            }
            launch {
                folderTransitionOffset.animateTo(0f, tween(240, easing = AppEasing.Smooth))
            }
        }
    }

    val levelTransitionModifier = Modifier.graphicsLayer {
        alpha = folderTransitionAlpha.value
        translationY = folderTransitionOffset.value.dp.toPx()
    }
    val items = tree.items(renderedFolderKey)
    val levelBooks = remember(items, filesByKey) {
        items.mapNotNull { item -> item.file?.let { file -> filesByKey[file.key] } }
    }
    val sortMode = uiState.folderBooksSortMode
    val sortAscending = uiState.folderBooksSortAscending
    val sortedItems = remember(items, sortMode, sortAscending) {
        sortFolderBooksItems(items, sortMode, sortAscending)
    }
    // A blank query keeps browsing the level; results only replace it once the user types.
    val showingSearchResults = searchActive && searchQuery.isNotBlank()
    val searchHits = remember(
        tree,
        renderedFolderKey,
        searchQuery,
        showingSearchResults,
        sortMode,
        sortAscending
    ) {
        if (!showingSearchResults) {
            emptyList()
        } else {
            sortFolderBooksSearchHits(
                tree.searchSubtree(renderedFolderKey, searchQuery),
                sortMode,
                sortAscending
            )
        }
    }
    val displayedItems = if (showingSearchResults) {
        searchHits.map { hit ->
            FolderBooksItem(key = hit.file.key, name = hit.file.name, file = hit.file)
        }
    } else {
        sortedItems
    }
    val displayedBooks = remember(displayedItems, filesByKey) {
        displayedItems.mapNotNull { item -> item.file?.let { file -> filesByKey[file.key] } }
    }
    val pathByKey = if (showingSearchResults) {
        searchHits
            .filter { it.relativePath.isNotEmpty() }
            .associate { it.file.key to it.relativePath.joinToString(" › ") }
    } else {
        emptyMap()
    }
    val breadcrumb = remember(tree, renderedFolderKey) { tree.breadcrumb(renderedFolderKey) }
    // A refresh can drop files that are still selected; only keep live selections.
    val availableUris = remember(files) { files.mapTo(mutableSetOf()) { it.uri.toString() } }
    val effectiveSelection = remember(selection, availableUris) { selection intersect availableUris }
    val importedUris = remember(files) {
        files.filter { it.isImported }.mapTo(mutableSetOf()) { it.uri.toString() }
    }
    val knownCovers = remember(files) {
        files.mapNotNull { file -> file.importedCoverPath?.let { file.uri.toString() to it } }.toMap()
    }
    val goUpOrExit = {
        val parent = tree.parentOf(currentFolderKey)
        if (parent == null) {
            onExit()
        } else {
            searchActive = false
            searchQuery = ""
            folderNavigationForward = false
            requestedFolderKey = parent
        }
    }
    val parentFolderKey = tree.parentOf(currentFolderKey)
    val closeSearch = {
        searchActive = false
        searchQuery = ""
    }
    val summaryText = when {
        showingSearchResults && searchHits.isEmpty() -> stringResource(R.string.search_no_results)
        showingSearchResults -> stringResource(R.string.folder_books_search_results, searchHits.size)
        else -> stringResource(
            R.string.folder_books_level_summary,
            items.count { it.isFolder },
            levelBooks.size
        )
    }

    LaunchedEffect(viewModel) { viewModel.startAuthorizedFolderSnapshot(context) }
    LaunchedEffect(uiState.authorizedFolderMessage) {
        val text = uiState.authorizedFolderMessage ?: return@LaunchedEffect
        AppToastBus.show(text)
        viewModel.clearAuthorizedFolderMessage()
    }
    // Nested levels consume back to go up one level; at the top the system handles it, so the
    // Activity still plays the OEM/predictive back animation.
    CompositionLocalProvider(LocalPredictiveBackEnabled provides predictiveBackEnabled) {
        ConfigurableBackHandler(enabled = searchActive || parentFolderKey != null) {
            if (searchActive) closeSearch() else goUpOrExit()
        }
    }

    AuthorizedFolderBooksScreen(
        items = displayedItems,
        breadcrumb = breadcrumb,
        levelBooks = displayedBooks,
        filesByKey = filesByKey,
        pathByKey = pathByKey,
        levelSummary = if (uiState.authorizedFolderScanning) {
            stringResource(R.string.import_scanning_directory)
        } else {
            summaryText
        },
        selection = effectiveSelection,
        importedUris = importedUris,
        coverPaths = knownCovers,
        isScanning = uiState.authorizedFolderScanning,
        emptyLabel = when {
            showingSearchResults -> stringResource(R.string.search_no_results)
            files.isEmpty() && uiState.authorizedFolderFolders.isEmpty() ->
                stringResource(R.string.import_folder_books_empty)
            else -> stringResource(R.string.folder_books_empty_folder)
        },
        isSearching = searchActive,
        showingSearchResults = showingSearchResults,
        searchQuery = searchQuery,
        layoutMode = uiState.folderBooksLayoutMode,
        sortMode = sortMode,
        sortAscending = sortAscending,
        onBack = { if (searchActive) closeSearch() else goUpOrExit() },
        onOpenFolder = { folder ->
            searchActive = false
            searchQuery = ""
            folderNavigationForward = true
            requestedFolderKey = folder.key
        },
        onToggleBook = { file -> selection = toggleSelection(selection, file.uri.toString()) },
        onSelectAll = { selection = toggleSelection(selection, displayedBooks) },
        onLayoutModeChange = viewModel::setFolderBooksLayoutMode,
        onSortModeChange = viewModel::setFolderBooksSortMode,
        onSortAscendingChange = viewModel::setFolderBooksSortAscending,
        onSearchOpen = { searchActive = true },
        onSearchQueryChange = { searchQuery = it },
        onSearchClose = closeSearch,
        onRefresh = {
            closeSearch()
            viewModel.refreshAuthorizedFolders(context)
        },
        modifier = levelTransitionModifier,
        onConfirm = { onConfirmSelection(effectiveSelection) }
    )
}

/**
 * File-manager style page for the books remembered inside the authorized folders. One level is
 * shown at a time: folders open into the next level, books are picked into the import selection.
 * 纯冷灰画布 + mochi-compose 分组白卡与 0.5dp 左缩进细线；列表 / 2 列 / 3 列三种布局共用同一套选择语义。
 */
@Composable
internal fun AuthorizedFolderBooksScreen(
    items: List<FolderBooksItem>,
    breadcrumb: List<FolderBooksNode>,
    levelBooks: List<AuthorizedFolderFile>,
    filesByKey: Map<String, AuthorizedFolderFile>,
    pathByKey: Map<String, String>,
    levelSummary: String,
    selection: Set<String>,
    importedUris: Set<String>,
    coverPaths: Map<String, String?>,
    isScanning: Boolean,
    emptyLabel: String,
    isSearching: Boolean,
    showingSearchResults: Boolean,
    searchQuery: String,
    layoutMode: Int,
    sortMode: FolderBooksSortMode,
    sortAscending: Boolean,
    onBack: () -> Unit,
    onOpenFolder: (FolderBooksNode) -> Unit,
    onToggleBook: (AuthorizedFolderFile) -> Unit,
    onSelectAll: () -> Unit,
    onLayoutModeChange: (Int) -> Unit,
    onSortModeChange: (FolderBooksSortMode) -> Unit,
    onSortAscendingChange: (Boolean) -> Unit,
    onSearchOpen: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchClose: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onConfirm: () -> Unit
) {
    val motionEnabled = LocalMotionEnabled.current
    val normalizedLayoutMode = layoutMode.coerceIn(1, 3)

    Box(modifier = Modifier.fillMaxSize()) {
        CollapsingPageScaffold(
            drawContentBehindHeader = true,
            bottomBarOverlay = true,
            bottomBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = FolderBooksPageMargin, vertical = 12.dp)
                ) {
                    BookPickerSelectionBar(
                        confirmText = if (selection.isEmpty()) stringResource(R.string.import_confirm)
                            else stringResource(R.string.folder_import_count, selection.size),
                        confirmEnabled = selection.isNotEmpty(),
                        selectAllEnabled = levelBooks.isNotEmpty(),
                        onConfirm = onConfirm,
                        onSelectAll = onSelectAll
                    )
                }
            },
            title = breadcrumb.lastOrNull()?.name ?: stringResource(R.string.import_select_folder_books),
            state = androidx.compose.runtime.key(breadcrumb.lastOrNull()?.key ?: "root") { app.shufang.reader.ui.components.rememberCollapsingPageState() },
            onBack = if (isSearching) onSearchClose else onBack,
            pinnedContent = {
                FolderBooksHeader(
                    path = breadcrumb.takeIf { it.size > 1 }
                        ?.joinToString(" › ") { it.name }
                        .orEmpty(),
                    levelSummary = levelSummary,
                    isScanning = isScanning,
                    isSearching = isSearching,
                    searchQuery = searchQuery,
                    layoutMode = normalizedLayoutMode,
                    sortMode = sortMode,
                    sortAscending = sortAscending,
                    onRefresh = onRefresh,
                    onSearchOpen = onSearchOpen,
                    onSearchQueryChange = onSearchQueryChange,
                    onSearchClose = onSearchClose,
                    onSortModeChange = onSortModeChange,
                    onSortAscendingChange = onSortAscendingChange,
                    onLayoutModeChange = { onLayoutModeChange(normalizedLayoutMode % 3 + 1) }
                )
            }
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(modifier)
            ) {
                // Directory levels swap instantly; only the list/grid switch is animated so rows
                // never re-enter and appear to twitch when the page opens.
                AnimatedContent(
                    targetState = normalizedLayoutMode to showingSearchResults,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (!motionEnabled) {
                            fadeIn(tween(100)) togetherWith fadeOut(tween(100))
                        } else {
                            val enter = fadeIn(tween(200, delayMillis = 60)) +
                                scaleIn(
                                    initialScale = 0.94f,
                                    animationSpec = tween(240, delayMillis = 60)
                                )
                            val exit = fadeOut(tween(140)) +
                                scaleOut(targetScale = 0.92f, animationSpec = tween(180))
                            enter togetherWith exit
                        }
                    },
                    label = "folderBooksLayout"
                ) { (layoutModeForLevel, _) ->
                    FolderBooksLevel(
                        items = items,
                        filesByKey = filesByKey,
                        pathByKey = pathByKey,
                        isScanning = isScanning,
                        emptyLabel = emptyLabel,
                        layoutMode = layoutModeForLevel,
                        selectedUris = selection,
                        importedUris = importedUris,
                        coverPaths = coverPaths,
                        onOpenFolder = onOpenFolder,
                        onToggleBook = onToggleBook,
                        topPadding = LocalCollapsingPageTopInset.current
                    )
                }
            }
        }
    }
}

@Composable
internal fun FolderBooksHeader(
    path: String,
    levelSummary: String,
    isScanning: Boolean,
    isSearching: Boolean,
    searchQuery: String,
    layoutMode: Int,
    sortMode: FolderBooksSortMode,
    sortAscending: Boolean,
    onRefresh: () -> Unit,
    onSearchOpen: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchClose: () -> Unit,
    onSortModeChange: (FolderBooksSortMode) -> Unit,
    onSortAscendingChange: (Boolean) -> Unit,
    onLayoutModeChange: () -> Unit
) {
    BookPickerHeader(
        path = path,
        levelSummary = levelSummary,
        isScanning = isScanning,
        isSearching = isSearching,
        searchQuery = searchQuery,
        layoutMode = layoutMode,
        onRefresh = onRefresh,
        onSearchOpen = onSearchOpen,
        onSearchQueryChange = onSearchQueryChange,
        onLayoutModeChange = onLayoutModeChange,
        sortControl = {
            FolderBooksSortButton(sortMode, sortAscending, onSortModeChange, onSortAscendingChange)
        }
    )
}

@Composable
private fun FolderBooksSortButton(
    sortMode: FolderBooksSortMode,
    sortAscending: Boolean,
    onSortModeChange: (FolderBooksSortMode) -> Unit,
    onSortAscendingChange: (Boolean) -> Unit
) {
    var sortExpanded by remember { mutableStateOf(false) }
    val isDefaultSort = sortMode == FolderBooksSortMode.NAME && sortAscending
    val ascendingLabel = stringResource(R.string.folder_books_sort_ascending)
    val descendingLabel = stringResource(R.string.folder_books_sort_descending)

    AppDropdownMenu(
        expanded = sortExpanded,
        onExpandedChange = { sortExpanded = it },
        width = 208.dp,
        anchor = {
            MochiBarIconButton(
                onClick = { sortExpanded = !sortExpanded },
                modifier = Modifier.semantics(mergeDescendants = true) {}
            ) {
                ControlIcon(
                    imageVector = AppIcons.SortAscending,
                    contentDescription = stringResource(R.string.import_sort),
                    modifier = Modifier.size(20.dp),
                    tint = if (isDefaultSort) AppColors.TextPrimary else AppColors.Accent
                )
            }
        }
    ) {
        FolderBooksSortMode.entries.forEach { mode ->
            FolderBooksSortMenuItem(
                label = sortModeLabel(mode),
                selected = mode == sortMode,
                onClick = {
                    sortExpanded = false
                    onSortModeChange(mode)
                }
            )
        }
        FolderBooksSortMenuItem(
            label = ascendingLabel,
            selected = sortAscending,
            onClick = {
                sortExpanded = false
                onSortAscendingChange(true)
            }
        )
        FolderBooksSortMenuItem(
            label = descendingLabel,
            selected = !sortAscending,
            onClick = {
                sortExpanded = false
                onSortAscendingChange(false)
            }
        )
    }
}

@Composable
private fun FolderBooksSortMenuItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    AppDropdownMenuItem(
        selected = selected,
        text = {
            Text(
                text = label,
                color = if (selected) AppColors.Accent else AppColors.TextPrimary,
                fontSize = AppType.BodySmall
            )
        },
        onClick = onClick
    )
}

@ReadOnlyComposable
@Composable
private fun sortModeLabel(mode: FolderBooksSortMode): String = stringResource(
    when (mode) {
        FolderBooksSortMode.NAME -> R.string.folder_books_sort_name
        FolderBooksSortMode.SIZE -> R.string.folder_books_sort_size
        FolderBooksSortMode.TIME -> R.string.folder_books_sort_time
        FolderBooksSortMode.FORMAT -> R.string.folder_books_sort_format
    }
)

@Composable
private fun FolderBooksLevel(
    items: List<FolderBooksItem>,
    filesByKey: Map<String, AuthorizedFolderFile>,
    pathByKey: Map<String, String>,
    isScanning: Boolean,
    emptyLabel: String,
    layoutMode: Int,
    selectedUris: Set<String>,
    importedUris: Set<String>,
    coverPaths: Map<String, String?>,
    onOpenFolder: (FolderBooksNode) -> Unit,
    onToggleBook: (AuthorizedFolderFile) -> Unit,
    topPadding: Dp = 0.dp
) {
    val contentPadding = PaddingValues(
        start = FolderBooksPageMargin,
        end = FolderBooksPageMargin,
        top = topPadding + 8.dp,
        bottom = LocalCollapsingPageBottomInset.current + 24.dp
    )
    when {
        items.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = topPadding)) {
            FolderBooksEmptyState(isScanning = isScanning, emptyText = emptyLabel)
        }
        layoutMode == 1 -> {
            val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding
            ) {
                mochiListSection(key = "folder-books-level", colors = listColors) {
                    rows(items, key = { it.key }) { item ->
                        val folder = item.folder
                        val file = item.file?.let { input -> filesByKey[input.key] }
                        if (item.isFolder && folder != null) {
                            FolderBooksFolderRow(folder = folder, onClick = onOpenFolder)
                        } else if (file != null) {
                            FolderBooksBookRow(
                                file = file,
                                isSelected = file.uri.toString() in selectedUris,
                                isImported = file.uri.toString() in importedUris,
                                coverPath = coverPaths[file.uri.toString()],
                                relativePath = pathByKey[file.uri.toString()].orEmpty(),
                                onClick = { onToggleBook(file) }
                            )
                        }
                    }
                }
            }
        }
        else -> LazyVerticalGrid(
            columns = GridCells.Fixed(layoutMode),
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(items, key = { it.key }) { item ->
                val folder = item.folder
                val file = item.file?.let { input -> filesByKey[input.key] }
                if (item.isFolder && folder != null) {
                    FolderBooksFolderTile(
                        folder = folder,
                        compact = layoutMode == 3,
                        onClick = onOpenFolder
                    )
                } else if (file != null) {
                    FolderBooksBookTile(
                        file = file,
                        isSelected = file.uri.toString() in selectedUris,
                        isImported = file.uri.toString() in importedUris,
                        coverPath = coverPaths[file.uri.toString()],
                        relativePath = pathByKey[file.uri.toString()].orEmpty(),
                        compact = layoutMode == 3,
                        onClick = { onToggleBook(file) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderBooksEmptyState(
    isScanning: Boolean,
    emptyText: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (isScanning) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MochiActivityIndicator(size = 32.dp, color = AppColors.TextSecondary)
                Text(
                    text = emptyText,
                    color = AppColors.TextSecondary,
                    fontSize = AppType.BodySmall,
                    textAlign = TextAlign.Center,
                    maxLines = 3
                )
            }
        } else {
            MochiEmptyState(
                title = emptyText,
                icon = {
                    ControlIcon(
                        imageVector = AppIcons.FolderOpen,
                        contentDescription = null,
                        tint = AppColors.TextSecondary,
                        modifier = Modifier.size(40.dp)
                    )
                }
            )
        }
    }
}

@Composable
private fun FolderBooksFolderRow(
    folder: FolderBooksNode,
    onClick: (FolderBooksNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .mochiListDivider(inset = FolderBooksRowDividerInset)
            .heightIn(min = FolderBooksListMinHeight)
            .shelfPress(interaction, pressedScale = 0.985f, label = "folderBooksFolderRow")
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = { onClick(folder) }
            )
            .padding(horizontal = FolderBooksRowHorizontalPadding, vertical = FolderBooksRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FolderBooksRowGap)
    ) {
        FolderThumb(modifier = Modifier.width(FolderBooksCoverWidth).height(FolderBooksCoverHeight))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = folder.name,
                color = AppColors.TextPrimary,
                fontSize = AppType.Body,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.folder_books_folder_count, folder.bookCount),
                color = AppColors.TextSecondary,
                fontSize = AppType.Footnote,
                maxLines = 1
            )
        }
        DisclosureChevron()
    }
}

@Composable
private fun FolderBooksBookRow(
    file: AuthorizedFolderFile,
    isSelected: Boolean,
    isImported: Boolean,
    coverPath: String?,
    relativePath: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (isSelected) AppColors.Accent.copy(alpha = 0.07f) else Color.Transparent)
            .mochiListDivider(inset = FolderBooksRowDividerInset)
            .heightIn(min = FolderBooksListMinHeight)
            .shelfPress(interaction, pressedScale = 0.985f, label = "folderBooksBookRow")
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = FolderBooksRowHorizontalPadding, vertical = FolderBooksRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FolderBooksRowGap)
    ) {
        ImportBookCoverArt(
            book = file.toSelectedImportBook(),
            shape = FolderBooksCoverShape,
            placeholderFontSize = AppType.Caption,
            coverPathOverride = coverPath,
            modifier = Modifier
                .width(FolderBooksCoverWidth)
                .height(FolderBooksCoverHeight)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = file.name.substringBeforeLast('.', missingDelimiterValue = file.name),
                color = AppColors.TextPrimary,
                fontSize = AppType.Body,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = file.bookMeta(),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Footnote,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isImported) {
                    Spacer(Modifier.width(6.dp))
                    ImportedBadge()
                }
            }
            if (relativePath.isNotBlank()) {
                Text(
                    text = relativePath,
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        MochiCheckbox(checked = isSelected, onCheckedChange = null)
    }
}

@Composable
private fun FolderBooksFolderTile(
    folder: FolderBooksNode,
    compact: Boolean,
    onClick: (FolderBooksNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shelfPress(interaction, pressedScale = 0.97f, label = "folderBooksFolderTile")
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = { onClick(folder) }
            )
            .padding(2.dp)
    ) {
        FolderThumb(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f),
            iconSize = if (compact) 28.dp else 32.dp,
            containerColor = AppColors.CardBg
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = folder.name,
            color = AppColors.TextPrimary,
            fontSize = if (compact) AppType.Caption else AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(R.string.folder_books_folder_count, folder.bookCount),
            color = AppColors.TextSecondary,
            fontSize = AppType.Caption,
            maxLines = 1
        )
    }
}

@Composable
private fun FolderBooksBookTile(
    file: AuthorizedFolderFile,
    isSelected: Boolean,
    isImported: Boolean,
    coverPath: String?,
    relativePath: String,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shelfPress(interaction, pressedScale = 0.97f, label = "folderBooksBookTile")
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
        ) {
            ImportBookCoverArt(
                book = file.toSelectedImportBook(),
                shape = MochiRoundedRectangle(8.dp),
                placeholderFontSize = if (compact) AppType.Caption else AppType.BodySmall,
                coverPathOverride = coverPath,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(AppColors.CardBg.copy(alpha = 0.92f))
                    .padding(2.dp)
            ) {
                MochiCheckbox(checked = isSelected, onCheckedChange = null)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = file.name.substringBeforeLast('.', missingDelimiterValue = file.name),
            color = AppColors.TextPrimary,
            fontSize = if (compact) AppType.Caption else AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = file.extensionLabel(),
                color = AppColors.TextSecondary,
                fontSize = AppType.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isImported) {
                Spacer(Modifier.width(6.dp))
                ImportedBadge()
            }
        }
        if (relativePath.isNotBlank()) {
            Text(
                text = relativePath,
                color = AppColors.TextSecondary,
                fontSize = AppType.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FolderThumb(
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    containerColor: Color = AppColors.BgGray
) {
    Box(
        modifier = modifier
            .clip(FolderBooksCoverShape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = AppIcons.Folder,
            contentDescription = null,
            tint = AppColors.Accent,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun ImportedBadge() {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(AppColors.Accent.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    ) {
        Text(
            text = stringResource(R.string.import_folder_books_imported),
            color = AppColors.Accent,
            fontSize = AppType.Caption,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

private fun toggleSelection(selection: Set<String>, uri: String): Set<String> =
    if (uri in selection) selection - uri else selection + uri

private fun toggleSelection(
    selection: Set<String>,
    books: List<AuthorizedFolderFile>
): Set<String> {
    val uris = books.mapTo(linkedSetOf()) { it.uri.toString() }
    if (uris.isEmpty()) return selection
    return if (selection.containsAll(uris)) selection - uris else selection + uris
}

private fun AuthorizedFolderFile.folderBooksKey(): String = "file:$uri"

private fun AuthorizedFolderFile.toFolderBooksFile() = FolderBooksFile(
    key = folderBooksKey(),
    name = name,
    treeUri = treeUri,
    folderName = folderName,
    relativeDirectory = relativeDirectory,
    size = size,
    lastModified = lastModified
)

private fun AuthorizedFolderFile.extensionLabel(): String =
    name.substringAfterLast('.', missingDelimiterValue = "").uppercase()

private fun AuthorizedFolderFile.bookMeta(): String {
    val extension = extensionLabel()
    val size = FileUtils.formatFileSize(size).takeIf { size > 0L }
    return listOfNotNull(extension.takeIf { it.isNotBlank() }, size).joinToString(" · ")
}

internal fun AuthorizedFolderFile.toSelectedImportBook() = SelectedImportBook(
    uri = uri,
    name = name,
    sourceDirectoryUri = treeUri,
    sourceDirectoryName = folderName,
    sourceRelativeDirectory = relativeDirectory,
    sourceDirectoryDocumentUri = parentDocumentUri,
    sourceDocumentKey = documentKey,
    sourceLastModified = lastModified,
    sourceSize = size,
    sourceDirectoryBindings = bindings
)
