@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

import ui.feice.mochi.shape.MochiRoundedRectangle
// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 文件夹长按菜单：浮起封面 + 纯白 16dp 卡片。

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.LibraryFolder
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape

private sealed interface FolderContextAction {
    data object Delete : FolderContextAction
    data object SetCover : FolderContextAction
    data object RemoveCover : FolderContextAction
    data object Move : FolderContextAction
}

private val FolderPanelShape = MochiRoundedRectangle(16.dp)

@Composable
internal fun FolderContextMenuOverlay(
    state: FolderContextMenuState,
    bookCount: Int,
    previewBooks: List<Book?> = List(4) { null },
    onRename: (LibraryFolder) -> Unit,
    onDelete: (LibraryFolder) -> Unit,
    onSetCover: (LibraryFolder) -> Unit,
    onRemoveCover: (LibraryFolder) -> Unit,
    onMove: (LibraryFolder) -> Unit
) {
    if (state.phase == ContextMenuPhase.Idle) return
    val folder = state.selectedFolder ?: return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(3f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { state.dismiss() }
                )
        )
        HighlightedFolderCover(
            folder = folder,
            coverBounds = state.coverBounds,
            coverScale = state.coverScale.value,
            previewBooks = previewBooks
        )
        if (state.menuAlpha.value > 0.01f || state.actionsAlpha.value > 0.01f) {
            FolderContextMenuLayout(
                folder = folder,
                bookCount = bookCount,
                menuAlpha = state.menuAlpha.value,
                actionsAlpha = state.actionsAlpha.value,
                coverBounds = state.coverBounds,
                onRename = {
                    state.dismiss()
                    onRename(folder)
                },
                onAction = { action ->
                    state.dismiss()
                    when (action) {
                        FolderContextAction.Delete -> onDelete(folder)
                        FolderContextAction.SetCover -> onSetCover(folder)
                        FolderContextAction.RemoveCover -> onRemoveCover(folder)
                        FolderContextAction.Move -> onMove(folder)
                    }
                }
            )
        }
    }
}

@Composable
private fun HighlightedFolderCover(
    folder: LibraryFolder,
    coverBounds: androidx.compose.ui.geometry.Rect,
    coverScale: Float,
    previewBooks: List<Book?>
) {
    val density = LocalDensity.current
    val coverLeft = with(density) { coverBounds.left.toDp() }
    val coverTop = with(density) { coverBounds.top.toDp() }
    val coverWidth = with(density) { coverBounds.width.toDp() }
    val coverHeight = with(density) { coverBounds.height.toDp() }
    Box(
        modifier = Modifier
            .offset(x = coverLeft, y = coverTop)
            .size(width = coverWidth, height = coverHeight)
            .graphicsLayer {
                scaleX = coverScale
                scaleY = coverScale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f)
            }
            .clip(AppRoundedCornerShape(4.dp))
            .border(0.5.dp, AppColors.Divider, AppRoundedCornerShape(4.dp))
    ) {
        FolderCover(
            folder = folder,
            previewBooks = previewBooks,
            cornerRadius = 4.dp,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun FolderContextMenuLayout(
    folder: LibraryFolder,
    bookCount: Int,
    menuAlpha: Float,
    actionsAlpha: Float,
    coverBounds: androidx.compose.ui.geometry.Rect,
    onRename: () -> Unit,
    onAction: (FolderContextAction) -> Unit
) {
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val screenHeight = configuration.screenHeightDp.dp
    val coverLeft = with(density) { coverBounds.left.toDp() }
    val coverTop = with(density) { coverBounds.top.toDp() }
    val coverBottom = with(density) { coverBounds.bottom.toDp() }
    val coverWidth = with(density) { coverBounds.width.toDp() }
    val margin = 8.dp
    val regularWidth = 190.dp
    val regularGap = 12.dp
    val availableLeft = coverLeft - margin
    val availableRight = screenWidth - coverLeft - coverWidth - margin
    val canFitLeft = availableLeft >= regularWidth + regularGap
    val canFitRight = availableRight >= regularWidth + regularGap
    val compact = !canFitLeft && !canFitRight
    val panelWidth = if (compact) 148.dp else regularWidth
    val gap = if (compact) 6.dp else regularGap
    val placeRight = when {
        canFitRight -> true
        canFitLeft -> false
        else -> availableRight >= availableLeft
    }
    val desiredX = if (placeRight) coverLeft + coverWidth + gap else coverLeft - panelWidth - gap
    val maxX = (screenWidth - panelWidth - margin).coerceAtLeast(margin)
    val panelX = desiredX.coerceIn(margin, maxX)
    val estimatedHeight = if (folder.coverPath == null) 310.dp else 356.dp
    val bottomMargin = 48.dp
    val topMargin = with(density) { WindowInsets.statusBars.getTop(this).toDp() } + 14.dp
    val maxY = (screenHeight - estimatedHeight - bottomMargin).coerceAtLeast(topMargin)
    val desiredY = if (coverTop + estimatedHeight > screenHeight - bottomMargin) {
        coverBottom - estimatedHeight
    } else {
        coverTop
    }

    Column(
        modifier = Modifier
            .offset(x = panelX, y = desiredY.coerceIn(topMargin, maxY))
            .width(panelWidth),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FolderInfoPanel(
            folder = folder,
            bookCount = bookCount,
            alpha = menuAlpha,
            compact = compact,
            onRename = onRename
        )
        FolderActionsPanel(
            folder = folder,
            alpha = actionsAlpha,
            compact = compact,
            onAction = onAction
        )
    }
}

@Composable
private fun FolderInfoPanel(
    folder: LibraryFolder,
    bookCount: Int,
    alpha: Float,
    compact: Boolean,
    onRename: () -> Unit
) {
    val progress = alpha.coerceIn(-0.08f, 1.08f)
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = progress.coerceIn(0f, 1f)
                val scale = 0.86f + 0.14f * progress
                scaleX = scale
                scaleY = scale
            }
            .clip(FolderPanelShape)
            .background(AppColors.CardBg, FolderPanelShape)
            .padding(if (compact) 12.dp else 16.dp)
    ) {
        Text(
            text = folder.name,
            color = AppColors.TextPrimary,
            fontSize = 17.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.bookshelf_category_book_count, bookCount),
            color = AppColors.TextSecondary,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(12.dp))
        ShelfHairline(startInset = 0.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onRename
                )
                .shelfPress(interactionSource, pressedScale = 0.97f, label = "folderContextRename")
                .padding(top = 4.dp)
        ) {
            ControlIcon(AppIcons.PencilSimple, contentDescription = null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.rename_folder),
                color = AppColors.Accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun FolderActionsPanel(
    folder: LibraryFolder,
    alpha: Float,
    compact: Boolean,
    onAction: (FolderContextAction) -> Unit
) {
    val progress = alpha.coerceIn(-0.08f, 1.08f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = progress.coerceIn(0f, 1f)
                val scale = 0.86f + 0.14f * progress
                scaleX = scale
                scaleY = scale
            }
            .clip(FolderPanelShape)
            .background(AppColors.CardBg, FolderPanelShape)
            .padding(vertical = 4.dp)
    ) {
        FolderContextActionItem(
            label = stringResource(R.string.delete_folder),
            icon = AppIcons.Trash,
            compact = compact,
            destructive = true,
            onClick = { onAction(FolderContextAction.Delete) }
        )
        ShelfHairline(startInset = if (compact) 36.dp else 42.dp)
        FolderContextActionItem(
            label = stringResource(
                if (folder.coverPath == null) R.string.set_folder_cover else R.string.change_folder_cover
            ),
            icon = AppIcons.Image,
            compact = compact,
            onClick = { onAction(FolderContextAction.SetCover) }
        )
        if (folder.coverPath != null) {
            ShelfHairline(startInset = if (compact) 36.dp else 42.dp)
            FolderContextActionItem(
                label = stringResource(R.string.remove_folder_cover),
                icon = AppIcons.ImageBroken,
                compact = compact,
                onClick = { onAction(FolderContextAction.RemoveCover) }
            )
        }
        ShelfHairline(startInset = if (compact) 36.dp else 42.dp)
        FolderContextActionItem(
            label = stringResource(R.string.move_folder),
            icon = AppIcons.FolderSimple,
            compact = compact,
            onClick = { onAction(FolderContextAction.Move) }
        )
    }
}

@Composable
private fun FolderContextActionItem(
    label: String,
    icon: ImageVector,
    compact: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .shelfPress(interactionSource, pressedScale = 0.98f, label = "folderContextAction")
            .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = 9.dp)
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            tint = if (destructive) AppColors.Destructive else AppColors.TextPrimary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(if (compact) 8.dp else 12.dp))
        Text(
            text = label,
            color = if (destructive) AppColors.Destructive else AppColors.TextPrimary,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
