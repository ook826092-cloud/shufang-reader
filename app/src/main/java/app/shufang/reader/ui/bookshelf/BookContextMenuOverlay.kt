@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

import ui.feice.mochi.shape.MochiRoundedRectangle
// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— Apple Books 长按菜单：
// 浮起书封 + 两张纯白 16dp 卡片（信息面板 / 动作面板），零液态玻璃、零阴影、零楷体、零负字距。

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownEditEntry
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownEditEntryPolicy
import app.shufang.reader.shufang.ui.HardcoverBookCover
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.ConfigurableBackHandler
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 上下文菜单操作类型（保留给键盘 / 辅助功能路径使用）。 */
sealed class ContextMenuAction {
    data object BookDetails : ContextMenuAction()
    data object ToggleReadStatus : ContextMenuAction()
    data object MoveToFolder : ContextMenuAction()
    data object Delete : ContextMenuAction()
    data object Favorite : ContextMenuAction()
    data object Pin : ContextMenuAction()
    data object CustomCover : ContextMenuAction()
    data object RemoveCustomCover : ContextMenuAction()
    data object BookmarksNotes : ContextMenuAction()
    data object ExportBook : ContextMenuAction()
    data object Tags : ContextMenuAction()
    data object EditInfo : ContextMenuAction()
    data object ToggleHidden : ContextMenuAction()
    data object Archive : ContextMenuAction()
    data object ToggleWantToRead : ContextMenuAction()
    data object EditMarkdown : ContextMenuAction()
}

private val ContextMenuPanelShape = MochiRoundedRectangle(16.dp)
private val ContextMenuListMaxHeight = 360.dp

@Composable
fun BookContextMenuOverlay(
    state: BookContextMenuState,
    onDelete: (Book) -> Unit = {},
    onFavorite: (Book) -> Unit = {},
    onPin: (Book) -> Unit = {},
    onCustomCover: (Book) -> Unit = {},
    onRemoveCustomCover: (Book) -> Unit = {},
    onBookmarksNotes: (Book) -> Unit = {},
    onExportBook: ((Book) -> Unit)? = null,
    onTags: (Book) -> Unit = {},
    onEditInfo: (Book) -> Unit = {},
    onBookDetails: (Book) -> Unit = {},
    onToggleReadStatus: (Book) -> Unit = {},
    onMoveToFolder: (Book) -> Unit = {},
    /** Shows「隐藏」, or「取消隐藏」in the hidden library; null leaves the item out. */
    onToggleHidden: ((Book) -> Unit)? = null,
    onArchive: ((Book) -> Unit)? = null,
    /** Adds to or removes from the to-read list; null leaves the item out. */
    onToggleWantToRead: ((Book) -> Unit)? = null,
    /** The hidden library drops shelf-organising actions (favourite, pin, tags, folders). */
    hiddenLibrary: Boolean = false
) {
    if (state.phase == ContextMenuPhase.Idle) return
    val book = state.selectedBook ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val markdownOpenFailedMessage = stringResource(R.string.md_editor_open_failed)
    fun openMarkdownEditor(target: Book) {
        scope.launch {
            val plan = withContext(Dispatchers.IO) {
                MarkdownEditEntry.buildPlan(context, target.title, target.sourceUri, target.filePath)
            }
            val intent = plan.intent
            if (intent != null) {
                context.startActivity(intent)
            } else {
                AppToastBus.show(markdownOpenFailedMessage)
            }
        }
    }
    ConfigurableBackHandler(enabled = state.phase != ContextMenuPhase.Pressing) {
        state.dismiss()
    }
    val coverBounds = state.coverBounds
    val coverScale = state.coverScale.value
    val menuAlpha = state.menuAlpha.value
    val actionsAlpha = state.actionsAlpha.value
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(3f)
    ) {
        // 点击遮罩关闭。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { state.dismiss() }
                )
        )
        HighlightedCover(book = book, coverBounds = coverBounds, coverScale = coverScale)
        if (menuAlpha > 0.01f || actionsAlpha > 0.01f) {
            ContextMenuLayout(
                book = book,
                menuAlpha = menuAlpha,
                actionsAlpha = actionsAlpha,
                coverBounds = coverBounds,
                hiddenLibrary = hiddenLibrary,
                canToggleHidden = onToggleHidden != null,
                canArchive = onArchive != null && !hiddenLibrary,
                canToggleWantToRead = onToggleWantToRead != null && !hiddenLibrary,
                canExport = onExportBook != null,
                canEditMarkdown = MarkdownEditEntryPolicy.canEdit(book.format.name, book.isCloudOnly),
                onEditInfo = {
                    state.dismiss()
                    onEditInfo(book)
                },
                onAction = { action ->
                    state.dismiss()
                    when (action) {
                        is ContextMenuAction.BookDetails -> onBookDetails(book)
                        is ContextMenuAction.ToggleReadStatus -> onToggleReadStatus(book)
                        is ContextMenuAction.MoveToFolder -> onMoveToFolder(book)
                        is ContextMenuAction.Delete -> onDelete(book)
                        is ContextMenuAction.Favorite -> onFavorite(book)
                        is ContextMenuAction.Pin -> onPin(book)
                        is ContextMenuAction.CustomCover -> onCustomCover(book)
                        is ContextMenuAction.RemoveCustomCover -> onRemoveCustomCover(book)
                        is ContextMenuAction.BookmarksNotes -> onBookmarksNotes(book)
                        is ContextMenuAction.ExportBook -> onExportBook?.invoke(book)
                        is ContextMenuAction.Tags -> onTags(book)
                        is ContextMenuAction.EditInfo -> onEditInfo(book)
                        is ContextMenuAction.ToggleHidden -> onToggleHidden?.invoke(book)
                        is ContextMenuAction.Archive -> onArchive?.invoke(book)
                        is ContextMenuAction.ToggleWantToRead -> onToggleWantToRead?.invoke(book)
                        is ContextMenuAction.EditMarkdown -> openMarkdownEditor(book)
                    }
                }
            )
        }
    }
}

@Composable
private fun HighlightedCover(
    book: Book,
    coverBounds: Rect,
    coverScale: Float
) {
    val density = LocalDensity.current
    val coverLeftDp = with(density) { coverBounds.left.toDp() }
    val coverTopDp = with(density) { coverBounds.top.toDp() }
    val coverWidthDp = with(density) { coverBounds.width.toDp() }
    val coverHeightDp = with(density) { coverBounds.height.toDp() }
    Box(
        modifier = Modifier
            .offset(x = coverLeftDp, y = coverTopDp)
            .size(width = coverWidthDp, height = coverHeightDp)
            .graphicsLayer {
                scaleX = coverScale
                scaleY = coverScale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f)
            }
            .clip(AppRoundedCornerShape(4.dp))
            .border(0.5.dp, AppColors.Divider, AppRoundedCornerShape(4.dp))
    ) {
        HardcoverBookCover(
            title = book.title,
            coverModel = book.coverPath,
            author = book.author,
            contentDescription = null,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun ContextMenuLayout(
    book: Book,
    menuAlpha: Float,
    actionsAlpha: Float,
    coverBounds: Rect,
    onAction: (ContextMenuAction) -> Unit,
    hiddenLibrary: Boolean,
    canToggleHidden: Boolean,
    canArchive: Boolean,
    canToggleWantToRead: Boolean,
    canExport: Boolean,
    canEditMarkdown: Boolean,
    onEditInfo: () -> Unit
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenWidthDp = maxWidth
        val screenHeightDp = maxHeight
        val coverLeftDp = with(density) { coverBounds.left.toDp() }
        val coverTopDp = with(density) { coverBounds.top.toDp() }
        val coverBottomDp = with(density) { coverBounds.bottom.toDp() }
        val coverWidthDp = with(density) { coverBounds.width.toDp() }
        val horizontalMargin = 12.dp
        val regularPanelWidth = minOf(190.dp, (screenWidthDp - horizontalMargin * 2).coerceAtLeast(140.dp))
        val regularPanelGap = 12.dp
        val availableLeft = coverLeftDp - horizontalMargin
        val availableRight = screenWidthDp - (coverLeftDp + coverWidthDp) - horizontalMargin
        val canFitRegularLeft = availableLeft >= regularPanelWidth + regularPanelGap
        val canFitRegularRight = availableRight >= regularPanelWidth + regularPanelGap
        val compactMiddle = !canFitRegularLeft && !canFitRegularRight
        val panelWidth = if (compactMiddle) minOf(160.dp, regularPanelWidth) else regularPanelWidth
        val horizontalPanelGap = if (compactMiddle) 8.dp else regularPanelGap
        val placePanelOnRight = when {
            canFitRegularRight -> true
            canFitRegularLeft -> false
            else -> availableRight >= availableLeft
        }
        val desiredPanelX = if (placePanelOnRight) {
            coverLeftDp + coverWidthDp + horizontalPanelGap
        } else {
            coverLeftDp - panelWidth - horizontalPanelGap
        }
        val maxPanelX = (screenWidthDp - panelWidth - horizontalMargin).coerceAtLeast(horizontalMargin)
        val panelX = desiredPanelX.coerceIn(horizontalMargin, maxPanelX)
        val estimatedMenuHeight = 500.dp
        val bottomMargin = 24.dp
        val topMargin = with(density) { WindowInsets.statusBars.getTop(this).toDp() } + 8.dp
        val maxMenuHeight = (screenHeightDp - topMargin - bottomMargin).coerceAtLeast(180.dp)
        val maxPanelY = (screenHeightDp - minOf(estimatedMenuHeight, maxMenuHeight) - bottomMargin)
            .coerceAtLeast(topMargin)
        val desiredPanelY = if (coverTopDp + estimatedMenuHeight > screenHeightDp - bottomMargin) {
            coverBottomDp - estimatedMenuHeight
        } else {
            coverTopDp
        }
        val panelY = desiredPanelY.coerceIn(topMargin, maxPanelY)

        Column(
            modifier = Modifier
                .offset(x = panelX, y = panelY)
                .width(panelWidth)
                .heightIn(max = maxMenuHeight)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BookInfoPanel(
                book = book,
                alpha = menuAlpha,
                compact = compactMiddle,
                onEditInfo = onEditInfo,
                modifier = Modifier.fillMaxWidth()
            )
            MenuActionsPanel(
                modifier = Modifier.fillMaxWidth(),
                actionsAlpha = actionsAlpha,
                compact = compactMiddle,
                isFavorite = book.isFavorite,
                isPinned = book.isPinned,
                hasCustomCover = app.shufang.reader.util.FileUtils.isCustomCover(book.coverPath),
                isReadingFinished = book.isReadingFinished,
                hiddenLibrary = hiddenLibrary,
                canToggleHidden = canToggleHidden,
                canArchive = canArchive,
                canToggleWantToRead = canToggleWantToRead,
                canExport = canExport,
                canEditMarkdown = canEditMarkdown,
                isWantToRead = book.isWantToRead,
                onAction = onAction
            )
        }
    }
}

@Composable
private fun BookInfoPanel(
    book: Book,
    alpha: Float = 1f,
    compact: Boolean = false,
    onEditInfo: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val progress = alpha.coerceIn(-0.08f, 1.08f)
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .graphicsLayer {
                this.alpha = progress.coerceIn(0f, 1f)
                val scale = 0.86f + 0.14f * progress
                scaleX = scale
                scaleY = scale
            }
            .clip(ContextMenuPanelShape)
            .background(AppColors.CardBg, ContextMenuPanelShape)
            .padding(if (compact) 12.dp else 16.dp)
    ) {
        Text(
            text = book.title,
            fontSize = 17.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.TextPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = book.author,
            fontSize = 13.sp,
            color = AppColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(12.dp))
        ShelfHairline(startInset = 0.dp, color = AppColors.Divider)
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onEditInfo
                )
                .shelfPress(interactionSource, pressedScale = 0.97f, label = "contextEditInfo")
                .padding(vertical = 4.dp)
        ) {
            ControlIcon(
                imageVector = AppIcons.PencilSimple,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = AppColors.Accent
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.edit_book_info),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = AppColors.Accent
            )
        }
    }
}

private data class ContextMenuEntry(
    val label: String,
    val icon: ImageVector,
    val action: ContextMenuAction,
    val destructive: Boolean = false
)

@Composable
private fun MenuActionsPanel(
    actionsAlpha: Float,
    canExport: Boolean,
    onAction: (ContextMenuAction) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    isFavorite: Boolean = false,
    isPinned: Boolean = false,
    hasCustomCover: Boolean = false,
    isReadingFinished: Boolean = false,
    hiddenLibrary: Boolean = false,
    canToggleHidden: Boolean = false,
    canArchive: Boolean = false,
    canToggleWantToRead: Boolean = false,
    canEditMarkdown: Boolean = false,
    isWantToRead: Boolean = false
) {
    val progress = actionsAlpha.coerceIn(-0.08f, 1.08f)
    val favoriteIcon = AppIcons.Heart.resolve(isFavorite)
    val favoriteLabel = if (isFavorite) stringResource(R.string.remove_favorite_short) else stringResource(R.string.favorite)
    val pinLabel = if (isPinned) stringResource(R.string.book_unpin) else stringResource(R.string.book_pin)
    val readStatusLabel = if (isReadingFinished) stringResource(R.string.book_unmark_read) else stringResource(R.string.book_mark_read)
    val menuItems = buildList {
        add(ContextMenuEntry(stringResource(R.string.book_details), AppIcons.Info, ContextMenuAction.BookDetails))
        if (canEditMarkdown) {
            add(ContextMenuEntry(stringResource(R.string.md_editor_entry_edit), AppIcons.PencilSimple, ContextMenuAction.EditMarkdown))
        }
        add(ContextMenuEntry(readStatusLabel, AppIcons.BookOpen, ContextMenuAction.ToggleReadStatus))
        if (canToggleWantToRead) {
            add(
                ContextMenuEntry(
                    if (isWantToRead) stringResource(R.string.book_remove_want_to_read) else stringResource(R.string.book_want_to_read),
                    AppIcons.Timer,
                    ContextMenuAction.ToggleWantToRead
                )
            )
        }
        if (!hiddenLibrary) {
            add(ContextMenuEntry(favoriteLabel, favoriteIcon, ContextMenuAction.Favorite))
            add(ContextMenuEntry(pinLabel, AppIcons.PushPin, ContextMenuAction.Pin))
            add(ContextMenuEntry(stringResource(R.string.add_tag), AppIcons.Tag, ContextMenuAction.Tags))
            add(ContextMenuEntry(stringResource(R.string.move_to_folder), AppIcons.FolderSimple, ContextMenuAction.MoveToFolder))
        }
        add(ContextMenuEntry(stringResource(R.string.bookmarks_notes), AppIcons.Bookmark.regular, ContextMenuAction.BookmarksNotes))
        if (canExport) {
            add(ContextMenuEntry(stringResource(R.string.book_export_action), AppIcons.DownloadSimple, ContextMenuAction.ExportBook))
        }
        add(ContextMenuEntry(stringResource(R.string.custom_cover), AppIcons.Image, ContextMenuAction.CustomCover))
        if (hasCustomCover) {
            add(ContextMenuEntry(stringResource(R.string.remove_custom_cover), AppIcons.ArrowCounterClockwise, ContextMenuAction.RemoveCustomCover))
        }
        if (canToggleHidden) {
            add(
                ContextMenuEntry(
                    if (hiddenLibrary) stringResource(R.string.hidden_library_unhide) else stringResource(R.string.hidden_library_hide),
                    if (hiddenLibrary) AppIcons.Eye else AppIcons.EyeSlash,
                    ContextMenuAction.ToggleHidden
                )
            )
        }
        if (canArchive) {
            add(ContextMenuEntry(stringResource(R.string.archive_book), AppIcons.Archive, ContextMenuAction.Archive))
        }
        add(ContextMenuEntry(stringResource(R.string.delete), AppIcons.Trash, ContextMenuAction.Delete, destructive = true))
    }
    val listPadding = if (compact) 6.dp else 8.dp
    Column(
        modifier = modifier
            .graphicsLayer {
                this.alpha = progress.coerceIn(0f, 1f)
                val scale = 0.86f + 0.14f * progress
                scaleX = scale
                scaleY = scale
            }
            .clip(ContextMenuPanelShape)
            .background(AppColors.CardBg, ContextMenuPanelShape)
    ) {
        val density = LocalDensity.current
        var rowHeightPx by remember { mutableIntStateOf(0) }
        val rowWithGap = with(density) { (rowHeightPx + with(density) { 2.dp.toPx() }).toDp() }
        val fullHeight = rowWithGap * menuItems.size + listPadding * 2
        val maxListHeight = if (rowHeightPx > 0) minOf(fullHeight, ContextMenuListMaxHeight) else ContextMenuListMaxHeight
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp, max = maxListHeight),
            contentPadding = PaddingValues(vertical = listPadding),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            itemsIndexed(menuItems, key = { _, item -> item.label }) { index, item ->
                if (index > 0) {
                    ShelfHairline(startInset = if (compact) 36.dp else 42.dp)
                }
                ContextMenuActionRow(
                    item = item,
                    compact = compact,
                    modifier = if (index == 0) Modifier.onSizeChanged { rowHeightPx = it.height } else Modifier,
                    onClick = { onAction(item.action) }
                )
            }
        }
    }
}

@Composable
private fun ContextMenuActionRow(
    item: ContextMenuEntry,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .shelfPress(interactionSource, pressedScale = 0.98f, label = "contextMenuAction")
            .padding(
                horizontal = if (compact) 10.dp else 14.dp,
                vertical = 9.dp
            )
    ) {
        ControlIcon(
            imageVector = item.icon,
            contentDescription = null,
            tint = if (item.destructive) AppColors.Destructive else AppColors.TextPrimary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(if (compact) 8.dp else 12.dp))
        Text(
            text = item.label,
            fontSize = 15.sp,
            color = if (item.destructive) AppColors.Destructive else AppColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
