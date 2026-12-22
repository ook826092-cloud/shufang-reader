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
package app.shufang.reader.ui.home.remote

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.shufang.reader.ui.components.CollapsingPageScaffold
import app.shufang.reader.ui.components.LocalCollapsingPageTopInset

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.data.remote.RemoteBookFiles
import app.shufang.reader.data.remote.RemoteBookItem
import app.shufang.reader.data.remote.RemoteDownloadState
import app.shufang.reader.data.remote.RemoteErrorKind
import app.shufang.reader.data.remote.RemoteFolder
import app.shufang.reader.ui.animation.AppEasing
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.components.LocalCollapsingPageBottomInset
import app.shufang.reader.ui.home.BookPickerHeader
import app.shufang.reader.ui.home.BookPickerSelectionBar
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.icons.directionalIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import com.kyant.backdrop.backdrops.LayerBackdrop
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.mochiListDivider
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import kotlin.math.roundToInt

private val RemoteRowHorizontalPadding = 16.dp
private val RemoteRowVerticalPadding = 10.dp
private val RemoteCoverWidth = 40.dp
private val RemoteCoverHeight = 56.dp
private val RemoteRowGap = 12.dp
private val RemoteRowDividerInset = RemoteRowHorizontalPadding + RemoteCoverWidth + RemoteRowGap
private val RemoteRowMinHeight = 76.dp
private val RemoteCoverShape = MochiRoundedRectangle(8.dp)

/**
 * Local and remote pickers share the search toolbar, status line and floating action layout.
 * Tap a book to select it; long press keeps its remote details and format choices available.
 */
@Composable
internal fun RemoteBrowserScreen(
    levels: List<RemoteLevel>,
    searchAvailable: Boolean,
    searchQuery: String?,
    selection: Set<String>,
    importedKeys: Set<String>,
    downloadStates: Map<String, RemoteDownloadState>,
    layoutMode: Int,
    sortMode: RemoteSortMode,
    sortAscending: Boolean,
    navigatedForward: Boolean,
    contentBackdrop: LayerBackdrop?,
    onBack: () -> Unit,
    onSearchOpen: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onSearchClose: () -> Unit,
    onRefresh: () -> Unit,
    onOpenFolder: (RemoteFolder) -> Unit,
    onOpenBook: (RemoteBookItem) -> Unit,
    onToggleBook: (RemoteBookItem) -> Unit,
    onSelectAll: (List<RemoteBookItem>) -> Unit,
    onSortModeChange: (RemoteSortMode) -> Unit,
    onSortAscendingChange: (Boolean) -> Unit,
    onLayoutModeChange: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onDownloadSelected: () -> Unit
) {
    val motionEnabled = LocalMotionEnabled.current
    val eInkMode = LocalEInkMode.current
    val currentLevel = levels.lastOrNull() ?: return

    // The drawn level lags one animation behind the requested one, exactly like the folder books page.
    var renderedLevel by remember { mutableStateOf(currentLevel) }
    val alpha = remember { Animatable(1f) }
    val offset = remember { Animatable(0f) }
    LaunchedEffect(currentLevel.url, levels.size) {
        if (currentLevel.url == renderedLevel.url) return@LaunchedEffect
        if (eInkMode) {
            renderedLevel = currentLevel
            alpha.snapTo(1f)
            offset.snapTo(0f)
            return@LaunchedEffect
        }
        if (!motionEnabled) {
            offset.snapTo(0f)
            alpha.animateTo(0f, tween(70, easing = AppEasing.Standard))
            renderedLevel = currentLevel
            alpha.animateTo(1f, tween(90, easing = AppEasing.Standard))
            return@LaunchedEffect
        }
        val direction = if (navigatedForward) -1f else 1f
        coroutineScope {
            launch { alpha.animateTo(0f, tween(160, easing = AppEasing.Accelerate)) }
            launch { offset.animateTo(32f * direction, tween(180, easing = AppEasing.Accelerate)) }
        }
        renderedLevel = currentLevel
        alpha.snapTo(0f)
        offset.snapTo(-32f * direction)
        coroutineScope {
            launch { alpha.animateTo(1f, tween(220, easing = AppEasing.Decelerate)) }
            launch { offset.animateTo(0f, tween(240, easing = AppEasing.Smooth)) }
        }
    }
    // Same URL, new data (load finished, next page appended): show it immediately.
    val level = if (renderedLevel.url == currentLevel.url) currentLevel else renderedLevel
    val page = level.page
    // Libraries without a server search endpoint still support filtering the loaded level.
    val localQuery = if (searchAvailable) "" else searchQuery.orEmpty().trim()
    val books = remember(page?.books, sortMode, sortAscending, localQuery) {
        sortRemoteBooks(page?.books.orEmpty().filter { book ->
            localQuery.isBlank() || book.title.contains(localQuery, ignoreCase = true) ||
                book.authors.any { it.contains(localQuery, ignoreCase = true) }
        }, sortMode, sortAscending)
    }
    val folders = page?.folders.orEmpty().filter {
        localQuery.isBlank() || it.title.contains(localQuery, ignoreCase = true)
    }
    val breadcrumb = levels.takeIf { it.size > 1 }?.joinToString(" › ") { it.title }.orEmpty()
    val summary = when {
        page == null && level.loading -> stringResource(R.string.remote_library_loading)
        page == null -> ""
        else -> stringResource(R.string.folder_books_level_summary, folders.size, books.size)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CollapsingPageScaffold(
            drawContentBehindHeader = true,
            bottomBarOverlay = true,
            bottomBar = {
                Box(
                    Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                        .padding(horizontal = AppSpace.md, vertical = AppSpace.md)
                ) {
                    BookPickerSelectionBar(
                        confirmText = stringResource(R.string.remote_library_download_selected, selection.size),
                        confirmEnabled = selection.isNotEmpty(),
                        selectAllEnabled = books.any { it.preferredFormat != null },
                        onSelectAll = { onSelectAll(books.filter { it.preferredFormat != null }) },
                        onConfirm = onDownloadSelected
                    )
                }
            },
            title = level.title,
            state = androidx.compose.runtime.key(level.url) { app.shufang.reader.ui.components.rememberCollapsingPageState() },
            onBack = if (searchQuery != null) onSearchClose else onBack,
            pinnedContent = {
                RemoteBrowserHeader(
                    path = breadcrumb,
                    summary = summary,
                    searchAvailable = searchAvailable,
                    searchQuery = searchQuery,
                    loading = level.loading,
                    layoutMode = layoutMode,
                    sortMode = sortMode,
                    sortAscending = sortAscending,
                    onSearchOpen = onSearchOpen,
                    onSearchQueryChange = onSearchQueryChange,
                    onSearchSubmit = onSearchSubmit,
                    onSearchClose = onSearchClose,
                    onRefresh = onRefresh,
                    onSortModeChange = onSortModeChange,
                    onSortAscendingChange = onSortAscendingChange,
                    onLayoutModeChange = onLayoutModeChange
                )
            }
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .graphicsLayer {
                        this.alpha = alpha.value
                        translationY = offset.value.dp.toPx()
                    }
            ) {
                when {
                    page == null && level.loading -> Box(Modifier.fillMaxSize().padding(top = LocalCollapsingPageTopInset.current), contentAlignment = Alignment.Center) {
                        MochiActivityIndicator(size = 32.dp, color = AppColors.TextSecondary)
                    }
                    page == null -> RemoteEmptyState(
                        message = stringResource((level.error ?: RemoteErrorKind.UNKNOWN).messageRes()),
                        actionLabel = stringResource(R.string.retry),
                        onAction = onRetry,
                        modifier = Modifier.padding(horizontal = AppSpace.lg).padding(top = LocalCollapsingPageTopInset.current)
                    )
                    folders.isEmpty() && books.isEmpty() && page.nextUrl == null -> RemoteEmptyState(
                        message = stringResource(
                            if (localQuery.isNotBlank() || level.url.startsWith("search:")) R.string.search_no_results else R.string.remote_library_empty_folder
                        ),
                        modifier = Modifier.padding(top = LocalCollapsingPageTopInset.current)
                    )
                    else -> AnimatedContent(
                        targetState = layoutMode,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            if (!motionEnabled || eInkMode) {
                                fadeIn(tween(100)) togetherWith fadeOut(tween(100))
                            } else {
                                (fadeIn(tween(200, delayMillis = 60)) +
                                    scaleIn(initialScale = 0.94f, animationSpec = tween(240, delayMillis = 60))) togetherWith
                                    (fadeOut(tween(140)) + scaleOut(targetScale = 0.92f, animationSpec = tween(180)))
                            }
                        },
                        label = "remoteLayout"
                    ) { mode ->
                        RemoteLevelContent(
                            topPadding = LocalCollapsingPageTopInset.current,
                            folders = folders,
                            books = books,
                            layoutMode = mode,
                            hasMore = page.nextUrl != null,
                            loadingMore = level.loadingMore,
                            selection = selection,
                            importedKeys = importedKeys,
                            downloadStates = downloadStates,
                            onOpenFolder = onOpenFolder,
                            onOpenBook = onOpenBook,
                            onToggleBook = onToggleBook,
                            onLoadMore = onLoadMore
                        )
                    }
                }
            }
        }

    }
}

@Composable
private fun RemoteLevelContent(
    topPadding: androidx.compose.ui.unit.Dp = 0.dp,
    folders: List<RemoteFolder>,
    books: List<RemoteBookItem>,
    layoutMode: Int,
    hasMore: Boolean,
    loadingMore: Boolean,
    selection: Set<String>,
    importedKeys: Set<String>,
    downloadStates: Map<String, RemoteDownloadState>,
    onOpenFolder: (RemoteFolder) -> Unit,
    onOpenBook: (RemoteBookItem) -> Unit,
    onToggleBook: (RemoteBookItem) -> Unit,
    onLoadMore: () -> Unit
) {
    val padding = PaddingValues(
        start = AppSpace.md,
        end = AppSpace.md,
        top = topPadding + AppSpace.sm,
        bottom = LocalCollapsingPageBottomInset.current + AppSpace.lg
    )
    val bookClick: (RemoteBookItem) -> Unit = {
        if (it.preferredFormat != null) onToggleBook(it) else onOpenBook(it)
    }
    if (layoutMode == 1) {
        val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding
        ) {
            mochiListSection(key = "remote-level", colors = listColors) {
                rows(folders, key = { "folder:${it.url}" }) { folder ->
                    RemoteFolderRow(folder = folder, enabled = true, onClick = { onOpenFolder(folder) })
                }
                rows(books, key = { "book:${it.key}" }) { book ->
                    RemoteBookRow(
                        book = book,
                        selected = book.key in selection,
                        imported = book.key in importedKeys,
                        downloadState = downloadStates[book.documentKey],
                        onClick = { bookClick(book) },
                        onLongClick = { onOpenBook(book) }
                    )
                }
            }
            if (hasMore) item(key = "more") { LoadMoreFooter(loadingMore, onLoadMore) }
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(layoutMode),
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(folders, key = { "folder:${it.url}" }) { folder ->
            RemoteFolderTile(folder = folder, compact = layoutMode == 3, enabled = true, onClick = { onOpenFolder(folder) })
        }
        items(books, key = { "book:${it.key}" }) { book ->
            RemoteBookTile(
                book = book,
                compact = layoutMode == 3,
                selected = book.key in selection,
                imported = book.key in importedKeys,
                downloadState = downloadStates[book.documentKey],
                onClick = { bookClick(book) },
                onLongClick = { onOpenBook(book) }
            )
        }
        if (hasMore) {
            item(key = "more", span = { GridItemSpan(maxLineSpan) }) { LoadMoreFooter(loadingMore, onLoadMore) }
        }
    }
}

/** Appears at the end of a paged catalog; composing it is what requests the next page. */
@Composable
private fun LoadMoreFooter(loadingMore: Boolean, onLoadMore: () -> Unit) {
    LaunchedEffect(Unit) { onLoadMore() }
    Box(Modifier.fillMaxWidth().padding(AppSpace.md), contentAlignment = Alignment.Center) {
        if (loadingMore) {
            MochiActivityIndicator(size = 24.dp, color = AppColors.TextSecondary)
        } else {
            RemoteHeaderPill(stringResource(R.string.remote_library_load_more), onLoadMore)
        }
    }
}

@Composable
private fun RemoteFolderThumb(
    folder: RemoteFolder,
    modifier: Modifier = Modifier,
    iconSize: androidx.compose.ui.unit.Dp = 24.dp
) {
    if (folder.coverUrl != null) {
        RemoteBookCover(
            model = folder.coverUrl,
            extension = null,
            title = folder.title,
            shape = RemoteCoverShape,
            placeholderFontSize = AppType.Caption,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.clip(RemoteCoverShape).background(AppColors.BgGray),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(AppIcons.Folder, contentDescription = null, tint = AppColors.Accent, modifier = Modifier.size(iconSize))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemoteFolderRow(folder: RemoteFolder, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .mochiListDivider(inset = RemoteRowDividerInset)
            .heightIn(min = RemoteRowMinHeight)
            .shelfPress(interaction, enabled = enabled, pressedScale = 0.985f, label = "remoteFolderRow")
            .combinedClickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = RemoteRowHorizontalPadding, vertical = RemoteRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RemoteFolderThumb(folder, modifier = Modifier.width(RemoteCoverWidth).height(RemoteCoverHeight))
        Spacer(Modifier.width(RemoteRowGap))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = folder.title,
                color = if (enabled) AppColors.TextPrimary else AppColors.TextSecondary,
                fontSize = AppType.Body,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            folder.subtitle?.let {
                Text(it, color = AppColors.TextSecondary, fontSize = AppType.Footnote, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(RemoteRowGap))
        ControlIcon(
            imageVector = directionalIcon(AppIcons.CaretRight, AppIcons.CaretLeft),
            contentDescription = null,
            tint = AppColors.TextSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemoteFolderTile(folder: RemoteFolder, compact: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shelfPress(interaction, enabled = enabled, pressedScale = 0.97f, label = "remoteFolderTile")
            .combinedClickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(2.dp)
    ) {
        RemoteFolderThumb(
            folder = folder,
            modifier = Modifier.fillMaxWidth().aspectRatio(0.72f),
            iconSize = if (compact) 28.dp else 32.dp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = folder.title,
            color = if (enabled) AppColors.TextPrimary else AppColors.TextSecondary,
            fontSize = if (compact) AppType.Caption else AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun RemoteBookItem.metaLine(sizeLabel: String?): String = listOfNotNull(
    authorLabel.takeIf(String::isNotBlank),
    RemoteBookFiles.displayFormat(preferredFormat?.extension).takeIf(String::isNotBlank),
    sizeLabel
).joinToString(" · ")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemoteBookRow(
    book: RemoteBookItem,
    selected: Boolean,
    imported: Boolean,
    downloadState: RemoteDownloadState?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val format = book.preferredFormat
    val meta = book.metaLine(formatRemoteSize(format?.sizeBytes ?: 0L))
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (selected) AppColors.Accent.copy(alpha = 0.07f) else Color.Transparent)
            .mochiListDivider(inset = RemoteRowDividerInset)
            .heightIn(min = RemoteRowMinHeight)
            .shelfPress(interaction, pressedScale = 0.985f, label = "remoteBookRow")
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
                role = if (format != null) Role.Checkbox else Role.Button
            )
            .semantics { if (format != null) this.selected = selected }
            .padding(horizontal = RemoteRowHorizontalPadding, vertical = RemoteRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RemoteBookCover(
            model = book.thumbnailUrl ?: book.coverUrl,
            extension = format?.extension,
            title = book.title,
            shape = RemoteCoverShape,
            placeholderFontSize = AppType.Caption,
            modifier = Modifier.width(RemoteCoverWidth).height(RemoteCoverHeight)
        )
        Spacer(Modifier.width(RemoteRowGap))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = book.title,
                color = AppColors.TextPrimary,
                fontSize = AppType.Body,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Footnote,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                if (imported || downloadState is RemoteDownloadState.Completed) {
                    Spacer(Modifier.width(6.dp))
                    RemoteImportedBadge()
                }
            }
            RemoteDownloadProgress(downloadState)
        }
        if (format != null) {
            Spacer(Modifier.width(RemoteRowGap))
            MochiCheckbox(checked = selected, onCheckedChange = null)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemoteBookTile(
    book: RemoteBookItem,
    compact: Boolean,
    selected: Boolean,
    imported: Boolean,
    downloadState: RemoteDownloadState?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val format = book.preferredFormat
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shelfPress(interaction, pressedScale = 0.97f, label = "remoteBookTile")
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
                role = if (format != null) Role.Checkbox else Role.Button
            )
            .semantics { if (format != null) this.selected = selected }
            .padding(2.dp)
    ) {
        Box {
            RemoteBookCover(
                model = book.thumbnailUrl ?: book.coverUrl,
                extension = format?.extension,
                title = book.title,
                shape = RemoteCoverShape,
                placeholderFontSize = if (compact) AppType.Caption else AppType.BodySmall,
                modifier = Modifier.fillMaxWidth().aspectRatio(0.72f)
            )
            if (format != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(AppColors.CardBg.copy(alpha = 0.92f))
                        .padding(2.dp)
                ) {
                    MochiCheckbox(checked = selected, onCheckedChange = null)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = book.title,
            color = AppColors.TextPrimary,
            fontSize = if (compact) AppType.Caption else AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = RemoteBookFiles.displayFormat(format?.extension),
                color = AppColors.TextSecondary,
                fontSize = AppType.Footnote,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (imported || downloadState is RemoteDownloadState.Completed) {
                Spacer(Modifier.width(6.dp))
                RemoteImportedBadge()
            }
        }
        RemoteDownloadProgress(downloadState)
    }
}

@Composable
private fun RemoteDownloadProgress(state: RemoteDownloadState?) {
    val label = remoteDownloadLabel(state) ?: return
    Text(label, color = AppColors.Accent, fontSize = AppType.Caption, maxLines = 1)
    if (state is RemoteDownloadState.Downloading) {
        Spacer(Modifier.height(AppSpace.xs))
        RemoteLinearProgress(
            progress = state.progress?.coerceIn(0f, 1f),
            color = AppColors.Accent,
            trackColor = AppColors.BgGray,
            modifier = Modifier.fillMaxWidth().height(3.dp)
        )
    }
}

/**
 * 纯 Compose 胶囊下载进度条（替代裸 M3 LinearProgressIndicator）：
 * 3dp 圆角轨道 + Apple 蓝填充；进度未知时走克制的不定速扫光。
 */
private const val REMOTE_PROGRESS_SWEEP_MS = 1_150
private const val REMOTE_PROGRESS_BAR_FRACTION = 0.32f

@Composable
private fun RemoteLinearProgress(
    progress: Float?,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "remoteDownloadProgress")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(REMOTE_PROGRESS_SWEEP_MS, easing = LinearEasing)
        ),
        label = "remoteDownloadSweep"
    )
    val semantics = if (progress != null) {
        Modifier.progressSemantics(progress)
    } else {
        Modifier.progressSemantics()
    }
    BoxWithConstraints(
        modifier = modifier
            .then(semantics)
            .clip(MochiCapsule)
            .background(trackColor)
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        if (progress != null) {
            if (progress > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(MochiCapsule)
                        .background(color)
                )
            }
        } else {
            val barWidthPx = widthPx * REMOTE_PROGRESS_BAR_FRACTION
            val leftPx = (widthPx + barWidthPx) * sweep - barWidthPx
            Box(
                Modifier
                    .offset { IntOffset(leftPx.roundToInt(), 0) }
                    .fillMaxWidth(REMOTE_PROGRESS_BAR_FRACTION)
                    .fillMaxHeight()
                    .clip(MochiCapsule)
                    .background(color)
            )
        }
    }
}

@Composable
private fun RemoteImportedBadge() {
    Box(
        modifier = Modifier
            .clip(AppRoundedCornerShape(AppRadius.full))
            .background(AppColors.Accent.copy(alpha = 0.14f))
            .padding(horizontal = 5.dp, vertical = 1.dp)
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

@Composable
private fun RemoteSelectionIndicator(isSelected: Boolean) {
    MochiCheckbox(checked = isSelected, onCheckedChange = null)
}

@Composable
internal fun RemoteHeaderPill(text: String, onClick: () -> Unit) {
    val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
    MochiButton(
        onClick = onClick,
        style = MochiButtonStyle.Tonal,
        colors = tonal.copy(
            container = AppColors.BgGray,
            content = AppColors.TextPrimary,
            disabledContainer = AppColors.BgGray,
            disabledContent = AppColors.TextSecondary
        ),
        modifier = Modifier.heightIn(min = 44.dp).semantics(mergeDescendants = true) {},
        minHeight = 44.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
    ) {
        Text(
            text = text,
            color = AppColors.TextPrimary,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Full-width primary action; matches the import sheet's confirm button in every theme. */
@Composable
internal fun RemotePrimaryButton(
    text: String,
    enabled: Boolean,
    floating: Boolean,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null
) {
    val filled = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
    MochiButton(
        onClick = onClick,
        enabled = enabled,
        style = MochiButtonStyle.Filled,
        colors = filled.copy(
            container = AppColors.Accent,
            content = AppColors.OnAccent,
            disabledContainer = AppColors.BgGray,
            disabledContent = AppColors.TextSecondary
        ),
        cornerRadius = AppRadius.lg,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .semantics(mergeDescendants = true) {},
        minHeight = 58.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
    ) {
        leading?.let {
            it()
            Spacer(Modifier.width(AppSpace.sm))
        }
        app.shufang.reader.ui.components.LumiMorphText(
            text = text,
            color = if (enabled) AppColors.OnAccent else AppColors.TextSecondary,
            fontSize = AppType.Body,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun RemoteBrowserHeader(
    path: String,
    summary: String,
    searchAvailable: Boolean,
    searchQuery: String?,
    loading: Boolean,
    layoutMode: Int,
    sortMode: RemoteSortMode,
    sortAscending: Boolean,
    onSearchOpen: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onSearchClose: () -> Unit,
    onRefresh: () -> Unit,
    onSortModeChange: (RemoteSortMode) -> Unit,
    onSortAscendingChange: (Boolean) -> Unit,
    onLayoutModeChange: () -> Unit
) {
    BookPickerHeader(
        path = path,
        levelSummary = summary,
        isScanning = loading,
        isSearching = searchQuery != null,
        searchQuery = searchQuery.orEmpty(),
        layoutMode = layoutMode,
        onRefresh = onRefresh,
        onSearchOpen = onSearchOpen,
        onSearchQueryChange = onSearchQueryChange,
        onLayoutModeChange = onLayoutModeChange,
        sortControl = {
            RemoteSortButton(sortMode, sortAscending, onSortModeChange, onSortAscendingChange)
        },
        searchPlaceholder = stringResource(
            if (searchAvailable) R.string.remote_library_search_placeholder else R.string.import_search_placeholder
        ),
        searchTag = "remote-search-pill",
        onSearchSubmit = onSearchSubmit
    )
}
