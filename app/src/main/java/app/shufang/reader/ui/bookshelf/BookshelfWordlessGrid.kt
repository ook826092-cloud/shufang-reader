@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 唯一的无字大书封网格实现。
// 默认 2 列、紧凑 3 列、编辑多选、拖拽草稿全部共用同一套 HardcoverBookCover 版式：
// 进出多选零版式跳变（同一 4dp 圆角 / 164:236 书封 / 26dp 进度行），编辑态只叠加左上勾选徽章。

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.request.crossfade
import androidx.compose.ui.zIndex
import app.shufang.reader.R
import app.shufang.reader.data.sync.BookDownloadState
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.LibraryFolder
import app.shufang.reader.shufang.ui.BookshelfCoverItem
import app.shufang.reader.shufang.ui.HardcoverBookCover
import app.shufang.reader.shufang.ui.ShufangCoverAspectRatio
import app.shufang.reader.shufang.ui.ShufangUiTokens
import app.shufang.reader.ui.animation.AppEasing
import app.shufang.reader.ui.animation.BookCoverTitleColor
import app.shufang.reader.ui.animation.BookCoverTitleStyle
import app.shufang.reader.ui.animation.bookCoverMemoryCacheKey
import app.shufang.reader.ui.animation.bookCoverTransitionAnchor
import app.shufang.reader.ui.animation.mainTabEntrance
import app.shufang.reader.ui.components.BookCoverStatusBadge
import app.shufang.reader.ui.components.LazyGridReorderState
import app.shufang.reader.ui.components.formatReadingProgressPercent
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import coil3.compose.AsyncImage
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiRoundedRectangle

/** 书封在网格里的统一圆角（与 HardcoverBookCover 的 4dp 保持一致）。 */
private val ShelfCoverCorner = MochiRoundedRectangle(4.dp)

/** 书封下进度行高度（无字模式下只放极小进度微字 + `…`）。 */
private val ShelfCoverFooterHeight = 26.dp

/** 文件夹分组行高：56dp 紧凑行。 */
private val ShelfFolderRowHeight = 56.dp

/** 文件夹行文字列起点：16dp 页边距 + 22dp 图标 + 14dp 间隔。 */
private val ShelfFolderTextInset = 52.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookshelfWordlessGrid(
    books: List<Book>,
    folders: List<LibraryFolder>,
    folderBookCounts: Map<String, Int>,
    folderFinishedBookCounts: Map<String, Int>,
    folderPreviewBooks: Map<String, List<Book?>>,
    tagNamesByBook: Map<String, List<String>>,
    columns: Int,
    adaptiveColumns: Boolean,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
    isEditing: Boolean,
    selectedBookIds: Set<String>,
    deletingBookIds: Set<String>,
    syncedBookIds: Set<String>,
    downloadStates: Map<String, BookDownloadState>,
    liftedBookId: String?,
    menuHeldBookId: String?,
    reorderMotion: Boolean,
    transitionInProgress: Boolean,
    showAddBook: Boolean,
    isLoading: Boolean,
    allowReorder: Boolean,
    gridReorder: LazyGridReorderState<Book>,
    onHaptic: () -> Unit,
    onSelectionToggle: (Book) -> Unit,
    onBookClick: (Book, Rect) -> Unit,
    onBookLongPressMenu: (Book, Rect) -> Unit,
    onBookMoreClick: (Book, Rect) -> Unit,
    onFolderClick: (LibraryFolder) -> Unit,
    onFolderLongPressMenu: (LibraryFolder, Rect) -> Unit,
    onAddBook: () -> Unit,
    onLift: (Book) -> Unit,
    onDragStart: (Book) -> Boolean,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onMenuOpened: (Book, Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val eInk = LocalEInkMode.current
    val compact = columns >= 3
    val gridSpacing = if (compact) 12.dp else 20.dp
    LazyVerticalGrid(
        state = gridState,
        columns = if (adaptiveColumns) GridCells.Adaptive(132.dp) else GridCells.Fixed(columns),
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(gridSpacing),
        verticalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 18.dp)
    ) {
        if (folders.isNotEmpty()) {
            item(
                key = "shelf-folder-group-$columns",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "shelf_folder_group"
            ) {
                Box(Modifier.mainTabEntrance()) {
                    BookshelfFolderGroupCard(
                        folders = folders,
                        folderBookCounts = folderBookCounts,
                        folderFinishedBookCounts = folderFinishedBookCounts,
                        onFolderClick = onFolderClick,
                        onFolderLongPressMenu = onFolderLongPressMenu
                    )
                }
            }
        }
        val gridBooks = gridReorder.draftOrder ?: books
        itemsIndexed(
            items = gridBooks,
            key = { _, book -> "grid_${columns}_${book.id}" },
            contentType = { _, _ -> "shelf_book_cover" }
        ) { _, book ->
            val gridMenuHeld = menuHeldBookId == book.id
            val gridLifted = liftedBookId == book.id || gridMenuHeld || gridReorder.draggedItem == book
            val gridHolding = liftedBookId == book.id && gridReorder.draggedItem != book
            val gridFloating = gridReorder.isFloating(book)
            val liftScaleTarget = when {
                !reorderMotion -> 1f
                gridMenuHeld -> 1f
                gridHolding -> HOLD_GROW_GRID_SCALE
                gridReorder.draggedItem == book -> if (compact) 1.08f else 1.06f
                else -> 1f
            }
            val gridLiftScale by animateFloatAsState(
                targetValue = liftScaleTarget,
                animationSpec = if (gridMenuHeld) {
                    snap()
                } else if (gridHolding) {
                    androidx.compose.animation.core.tween(
                        HOLD_TO_MENU_MILLIS.toInt(),
                        easing = androidx.compose.animation.core.LinearEasing
                    )
                } else {
                    spring(dampingRatio = 0.7f, stiffness = 500f)
                },
                label = "shelfGridLift"
            )
            val dragEnabled = allowReorder && !isEditing && !transitionInProgress
            Box(
                Modifier
                    .then(
                        if (reorderMotion && gridReorder.draftOrder != null && !gridFloating) {
                            Modifier.animateItem(
                                fadeInSpec = null,
                                fadeOutSpec = null,
                                placementSpec = androidx.compose.animation.core.tween(
                                    app.shufang.reader.ui.animation.ShufangMotion.MenuEnterMillis,
                                    easing = AppEasing.Smooth
                                )
                            )
                        } else Modifier
                    )
                    .zIndex(if (gridFloating) 1f else 0f)
                    .graphicsLayer {
                        val offset = gridReorder.translationOf(book)
                        translationX = offset.x
                        translationY = offset.y
                        scaleX = gridLiftScale
                        scaleY = gridLiftScale
                    }
            ) {
                Box(Modifier.mainTabEntrance()) {
                    val cellBounds = remember { arrayOfNulls<Rect>(1) }
                    WordlessBookGridCell(
                        book = book,
                        tagNames = tagNamesByBook[book.id].orEmpty(),
                        isEditing = isEditing,
                        selected = book.id in selectedBookIds,
                        isDeleting = book.id in deletingBookIds,
                        isSynced = book.id in syncedBookIds,
                        downloadState = downloadStates[book.id],
                        lifted = gridLifted,
                        dragEnabled = dragEnabled,
                        dragged = gridReorder.draggedItem == book,
                        onHaptic = onHaptic,
                        onSelectionToggle = { onSelectionToggle(book) },
                        onClick = { bounds -> onBookClick(book, bounds) },
                        onLongPressMenu = { bounds -> onBookLongPressMenu(book, bounds) },
                        onMoreClick = { bounds -> onBookMoreClick(book, bounds) },
                        onBoundsChanged = { rect -> cellBounds[0] = rect },
                        dragCallbacks = if (dragEnabled) {
                            BookDragCallbacks(
                                onLift = { onLift(book) },
                                onDragStart = { onDragStart(book) },
                                onDrag = onDrag,
                                onDragEnd = onDragEnd,
                                onDragCancel = onDragCancel,
                                onMenu = { onMenuOpened(book, cellBounds[0] ?: Rect.Zero) }
                            )
                        } else null
                    )
                }
            }
        }
        if (showAddBook && !isLoading && !isEditing) {
            item(key = "add_book_grid_$columns", contentType = "shelf_add_book") {
                Box(Modifier.mainTabEntrance()) {
                    AddBookGridCell(onClick = onAddBook)
                }
            }
        }
    }
}

@Composable
private fun BookshelfFolderGroupCard(
    folders: List<LibraryFolder>,
    folderBookCounts: Map<String, Int>,
    folderFinishedBookCounts: Map<String, Int>,
    onFolderClick: (LibraryFolder) -> Unit,
    onFolderLongPressMenu: (LibraryFolder, Rect) -> Unit
) {
    ShelfGroupCard {
        folders.forEachIndexed { index, folder ->
            if (index > 0) {
                ShelfHairline(startInset = ShelfFolderTextInset)
            }
            BookshelfFolderGroupRow(
                folder = folder,
                bookCount = folderBookCounts[folder.id] ?: 0,
                finishedBookCount = folderFinishedBookCounts[folder.id] ?: 0,
                onClick = { onFolderClick(folder) },
                onLongClick = { bounds -> onFolderLongPressMenu(folder, bounds) }
            )
        }
    }
}

@Composable
private fun BookshelfFolderGroupRow(
    folder: LibraryFolder,
    bookCount: Int,
    finishedBookCount: Int,
    onClick: () -> Unit,
    onLongClick: (Rect) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val bounds = remember { arrayOfNulls<Rect>(1) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ShelfFolderRowHeight)
            .onGloballyPositioned { coordinates -> bounds[0] = coordinates.boundsInRoot() }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = stringResource(R.string.bookshelf_open_folder, folder.name),
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick(bounds[0] ?: Rect.Zero)
                }
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MochiLucideIcon(name = "folder", size = 22.dp, tint = ShufangUiTokens.AccentBlue)
        Spacer(Modifier.width(14.dp))
        Text(
            text = folder.name,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Normal,
                color = AppColors.TextPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (folder.storageDocumentUri != null) {
            Spacer(Modifier.width(6.dp))
            ControlIcon(
                imageVector = AppIcons.Link,
                contentDescription = stringResource(R.string.folder_storage_linked),
                modifier = Modifier.size(14.dp),
                tint = if (folder.storageMissing) AppColors.Destructive else AppColors.TextSecondary
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.bookshelf_folder_count, bookCount),
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = AppColors.TextSecondary
            ),
            maxLines = 1
        )
        Spacer(Modifier.width(4.dp))
        ControlIcon(
            imageVector = AppIcons.CaretRight,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = AppColors.TextSecondary.copy(alpha = 0.72f)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WordlessBookGridCell(
    book: Book,
    tagNames: List<String>,
    isEditing: Boolean,
    selected: Boolean,
    isDeleting: Boolean,
    isSynced: Boolean,
    downloadState: BookDownloadState?,
    lifted: Boolean,
    dragEnabled: Boolean,
    dragged: Boolean,
    onHaptic: () -> Unit,
    onSelectionToggle: () -> Unit,
    onClick: (Rect) -> Unit,
    onLongPressMenu: (Rect) -> Unit,
    onMoreClick: (Rect) -> Unit,
    dragCallbacks: BookDragCallbacks?,
    onBoundsChanged: (Rect) -> Unit = {}
) {
    val context = LocalContext.current
    val eInk = LocalEInkMode.current
    val motion = LocalMotionEnabled.current && !eInk
    val bounds = remember { arrayOfNulls<Rect>(1) }
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val deleteScale by animateFloatAsState(
        targetValue = if (isDeleting) 0.84f else 1f,
        animationSpec = if (isDeleting) tween(280, easing = AppEasing.Accelerate) else spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "shelfDeleteScale"
    )
    val deleteAlpha by animateFloatAsState(
        targetValue = if (isDeleting) 0f else 1f,
        animationSpec = tween(280, easing = AppEasing.Accelerate),
        label = "shelfDeleteAlpha"
    )
    val coverModel = remember(book.id, book.coverPath) {
        book.coverPath?.let { coverPath ->
            coil3.request.ImageRequest.Builder(context)
                .data(coverPath)
                .memoryCacheKey(bookCoverMemoryCacheKey(book.id, coverPath))
                .crossfade(false)
                .build()
        }
    }
    val coverDescription = stringResource(R.string.shelf_cover_description, book.title)
    val moreDescription = stringResource(R.string.shelf_book_more_actions, book.title)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = deleteScale
                scaleY = deleteScale
                alpha = deleteAlpha
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ShufangCoverAspectRatio)
                .onGloballyPositioned { coordinates ->
                    val rect = coordinates.boundsInRoot()
                    bounds[0] = rect
                    onBoundsChanged(rect)
                }
                .bookCoverTransitionAnchor(
                    bookId = book.id,
                    cornerRadiusDp = 4f,
                    titleStyle = BookCoverTitleStyle(
                        fontSizeSp = 14f,
                        maxLines = 2,
                        paddingDp = 8f,
                        color = BookCoverTitleColor.Secondary,
                        useKaiTi = false,
                        textAlignCenter = true,
                        takeCharacters = 8
                    )
                )
                .then(
                    if (dragEnabled && dragCallbacks != null) {
                        Modifier
                            .longPressDragOrMenu(enabled = true, key = book.id, callbacks = dragCallbacks)
                            .longPressMenuSemantics(enabled = true, onMenu = { onLongPressMenu(bounds[0] ?: Rect.Zero) })
                    } else Modifier
                )
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.dock_open_book, book.title),
                    onClick = {
                        if (isEditing) onSelectionToggle()
                        else onClick(bounds[0] ?: Rect.Zero)
                    },
                    onLongClick = if (isEditing || dragEnabled) null else {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressMenu(bounds[0] ?: Rect.Zero)
                        }
                    }
                )
                .shelfPress(interactionSource, enabled = !lifted && !dragged, label = "shelfCoverPress")
                .clip(ShelfCoverCorner)
                .semantics { contentDescription = coverDescription }
        ) {
            HardcoverBookCover(
                title = book.title,
                coverModel = coverModel,
                author = book.author,
                compactFallback = true,
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
            if (isEditing) {
                ShelfSelectionBadge(
                    selected = selected,
                    contentDescription = stringResource(
                        if (selected) R.string.shelf_selected_book else R.string.shelf_select_book,
                        book.title
                    ),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
            } else {
                BookCoverStatusBadge(book = book, compact = true)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(ShelfCoverFooterHeight)
                .padding(start = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = shelfProgressLabel(book.readingProgress, book.isReadingFinished, downloadState),
                style = remember {
                    TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp
                    )
                },
                color = ShufangUiTokens.TextSecondary,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            if (book.isMissing) {
                ControlIcon(
                    imageVector = AppIcons.Warning,
                    contentDescription = stringResource(R.string.book_file_unavailable),
                    modifier = Modifier.size(13.dp),
                    tint = AppColors.Destructive
                )
                Spacer(Modifier.width(4.dp))
            } else if (isSynced || book.isCloudOnly) {
                ControlIcon(
                    imageVector = AppIcons.Cloud,
                    contentDescription = stringResource(R.string.category_webdav),
                    modifier = Modifier.size(13.dp),
                    tint = ShufangUiTokens.TextSecondary
                )
                Spacer(Modifier.width(4.dp))
            }
            if (!isEditing) {
                val moreInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .requiredSize(44.dp)
                        .shelfPress(moreInteraction, label = "wordlessGridMore")
                        .clip(CircleShape)
                        .combinedClickable(
                            interactionSource = moreInteraction,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = moreDescription,
                            onClick = { onMoreClick(bounds[0] ?: Rect.Zero) }
                        )
                        .semantics { contentDescription = moreDescription },
                    contentAlignment = Alignment.Center
                ) {
                    MochiLucideIcon(
                        name = "ellipsis",
                        size = 18.dp,
                        tint = ShufangUiTokens.TextSecondary
                    )
                }
            } else {
                Spacer(Modifier.width(44.dp))
            }
        }
    }
}

/** 左上勾选徽章：22dp 圆，选中的 Apple 蓝实心 + 白勾；未选中为 2dp 白环。 */
@Composable
internal fun ShelfSelectionBadge(
    selected: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) AppColors.Accent else Color.Black.copy(alpha = 0.18f)
    val border = if (selected) AppColors.Accent else Color.White
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(bg, CircleShape)
            .border(1.5.dp, border, CircleShape)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            ControlIcon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = Color.White
            )
        }
    }
}

@Composable
private fun AddBookGridCell(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val coverShape = AppRoundedCornerShape(4.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .shelfPress(interactionSource, label = "shelfAddBook")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ShufangCoverAspectRatio)
                .clip(coverShape)
                .background(AppColors.CardBg, coverShape)
                .border(0.5.dp, AppColors.Divider, coverShape),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(
                imageVector = AppIcons.Plus,
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = AppColors.Accent
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(ShelfCoverFooterHeight)
                .padding(start = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.import_book_label),
                style = remember {
                    TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                color = AppColors.TextSecondary,
                maxLines = 1
            )
        }
    }
}

/** 进度微字：`未读` / `3%` / `已读完`，下载中显示百分比。 */
@Composable
internal fun shelfProgressLabel(
    progress: Float,
    isFinished: Boolean,
    downloadState: BookDownloadState? = null
): String {
    val downloading = downloadState as? BookDownloadState.Downloading
    if (downloading != null) {
        val pct = (downloading.progress * 100f).toInt().coerceIn(0, 100)
        return stringResource(R.string.book_download_progress, pct)
    }
    return when {
        isFinished -> stringResource(R.string.book_read_finished)
        progress <= 0f -> stringResource(R.string.shelf_unread)
        else -> formatReadingProgressPercent(progress)
    }
}
