@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— iOS 纯白通底分组列表行。
// 64–72dp 紧凑行、0.5dp 左缩进细线（#E5E5EA）、44dp 动作圆钮，删除 20dp 圆角 / 112dp 卡片流 / 1dp 描边。

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.request.crossfade
import app.shufang.reader.R
import app.shufang.reader.data.sync.BookDownloadState
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.LibraryFolder
import app.shufang.reader.shufang.ui.HardcoverBookCover
import app.shufang.reader.shufang.ui.ShufangCoverAspectRatio
import app.shufang.reader.ui.animation.AppEasing
import app.shufang.reader.ui.animation.VisualMotion.spring
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.animation.bookCoverMemoryCacheKey
import app.shufang.reader.ui.animation.bookCoverTransitionAnchor
import app.shufang.reader.ui.animation.mainTabEntrance
import app.shufang.reader.ui.components.formatReadingProgressPercent
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.util.FileUtils
import ui.feice.mochi.shape.MochiRoundedRectangle

/** 列表缩略书封宽度：高度按 164:236 推导约 60dp。 */
private val ShelfListThumbWidth = 42.dp

/** 列表行文字列起点：14dp 行边距 + 42dp 书封 + 12dp 间隔 = 68dp。 */
internal val ShelfListTextInset = 68.dp

/** 文件夹列表行文字列起点：14dp + 42dp 缩略封面 + 12dp 间隔。 */
private val ShelfFolderListTextInset = 68.dp

/** 列表首尾圆角：让连续行看起来是一张纯白分组卡。 */
@Composable
internal fun shelfListRowShape(isFirst: Boolean, isLast: Boolean): Shape = AppRoundedCornerShape(
    topStart = if (isFirst) 16.dp else 0.dp,
    topEnd = if (isFirst) 16.dp else 0.dp,
    bottomEnd = if (isLast) 16.dp else 0.dp,
    bottomStart = if (isLast) 16.dp else 0.dp
)

/**
 * 列表模式下的文件夹行：68dp 紧凑行 + 42×60 缩略封面 + 标题 / 计数 + 细 chevron。
 * 长按展开底部 44dp 动作圆钮条，与书籍行共用同一套分组白卡。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfFolderListRow(
    folder: LibraryFolder,
    bookCount: Int,
    finishedBookCount: Int,
    previewBooks: List<Book?>,
    enabled: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onSetCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onMove: () -> Unit,
    isFirst: Boolean = true,
    isLast: Boolean = true
) {
    val eInk = LocalEInkMode.current
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val shape = shelfListRowShape(isFirst, isLast)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardBg, shape)
            .alpha(if (enabled) 1f else 0.55f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ShelfListRowMinHeight)
                .combinedClickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.bookshelf_open_folder, folder.name),
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                )
                .shelfPress(interactionSource, enabled = enabled, pressedScale = 0.985f, label = "shelfFolderRowPress")
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(ShelfListThumbWidth)
                    .aspectRatio(ShufangCoverAspectRatio)
                    .clip(AppRoundedCornerShape(4.dp))
                    .background(AppColors.BgGray, AppRoundedCornerShape(4.dp))
                    .border(0.5.dp, AppColors.Divider, AppRoundedCornerShape(4.dp))
            ) {
                FolderCover(
                    folder = folder,
                    cornerRadius = 4.dp,
                    previewBooks = previewBooks,
                    modifier = Modifier.fillMaxWidth().aspectRatio(ShufangCoverAspectRatio)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = folder.name,
                        color = AppColors.TextPrimary,
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (folder.storageDocumentUri != null) {
                        Spacer(Modifier.width(5.dp))
                        ControlIcon(
                            imageVector = AppIcons.Link,
                            contentDescription = stringResource(R.string.folder_storage_linked),
                            modifier = Modifier.size(14.dp),
                            tint = if (folder.storageMissing) AppColors.Destructive else AppColors.TextSecondary
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.bookshelf_book_counts_summary, bookCount, finishedBookCount),
                    color = AppColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            ControlIcon(
                imageVector = AppIcons.CaretRight,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = AppColors.TextSecondary.copy(alpha = 0.7f)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = if (eInk) EnterTransition.None else expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 300f),
                clip = false
            ) + fadeIn(tween(130)),
            exit = if (eInk) ExitTransition.None else shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = tween(180),
                clip = false
            ) + fadeOut(tween(120))
        ) {
            Column(Modifier.fillMaxWidth().background(AppColors.BgGray.copy(alpha = 0.55f))) {
                ShelfHairline(startInset = 0.dp)
                FolderListActionRow(
                    folder = folder,
                    visible = expanded,
                    onRename = onRename,
                    onDelete = onDelete,
                    onSetCover = onSetCover,
                    onRemoveCover = onRemoveCover,
                    onMove = onMove
                )
            }
        }
        if (!isLast) {
            ShelfHairline(startInset = ShelfFolderListTextInset)
        }
    }
}

/**
 * 列表 / 搜索结果共用的书籍紧凑行：68dp 行高、42×60 精装缩略封面、书名 / 作者 /
 * 细进度条 + 进度微字；多选态右侧出现同一颗 Apple 蓝勾选圆点（零版式跳变）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfBookListRow(
    book: Book,
    isEditing: Boolean,
    selected: Boolean,
    isDeleting: Boolean,
    isExpanded: Boolean,
    isSynced: Boolean,
    downloadState: BookDownloadState?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tagNames: List<String> = emptyList(),
    onExpandedChange: () -> Unit = {},
    onSelectionToggle: () -> Unit = {},
    dragCallbacks: BookDragCallbacks? = null,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    actions: ShelfRowActions = ShelfRowActions()
) {
    val context = LocalContext.current
    val eInk = LocalEInkMode.current || !LocalMotionEnabled.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val dragEnabled = dragCallbacks != null && !isEditing
    val shape = shelfListRowShape(isFirst, isLast)
    val pressFlag = interactionSource.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        targetValue = if (pressFlag.value && !isEditing) AppColors.BgGray.copy(alpha = 0.55f) else Color.Transparent,
        label = "shelfBookRowBg"
    )
    val scale by animateFloatAsState(
        targetValue = if (isDeleting) 0.96f else 1f,
        animationSpec = if (eInk) snap() else tween(180),
        label = "shelfBookRowScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isDeleting) 0f else 1f,
        animationSpec = if (eInk) snap() else tween(260),
        label = "shelfBookRowAlpha"
    )
    val coverModel = remember(book.id, book.coverPath) {
        book.coverPath?.let { path ->
            coil3.request.ImageRequest.Builder(context)
                .data(path)
                .memoryCacheKey(bookCoverMemoryCacheKey(book.id, path))
                .crossfade(false)
                .build()
        }
    }
    val progress = book.readingProgress.coerceIn(0f, 1f)
    val downloading = downloadState as? BookDownloadState.Downloading

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardBg, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ShelfListRowMinHeight)
                .then(
                    if (dragEnabled && dragCallbacks != null) {
                        Modifier
                            .longPressDragOrMenu(enabled = true, key = book.id, callbacks = dragCallbacks)
                            .longPressMenuSemantics(enabled = true, onMenu = onExpandedChange)
                    } else Modifier
                )
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.dock_open_book, book.title),
                    onClick = if (isEditing) onSelectionToggle else onClick,
                    onLongClick = if (isEditing) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSelectionToggle()
                        }
                    } else if (dragEnabled) null else {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onExpandedChange()
                        }
                    }
                )
                .background(rowBg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(ShelfListThumbWidth)
                    .bookCoverTransitionAnchor(
                        bookId = book.id,
                        cornerRadiusDp = 4f,
                        titleStyle = app.shufang.reader.ui.animation.BookCoverTitleStyle(
                            fontSizeSp = 9f,
                            maxLines = 2,
                            paddingDp = 4f,
                            color = app.shufang.reader.ui.animation.BookCoverTitleColor.Secondary,
                            useKaiTi = false,
                            textAlignCenter = true,
                            takeCharacters = 5
                        )
                    )
            ) {
                HardcoverBookCover(
                    title = book.title,
                    coverModel = coverModel,
                    author = book.author,
                    compactFallback = true,
                    contentDescription = stringResource(R.string.shelf_cover_description, book.title),
                    modifier = Modifier.fillMaxWidth().aspectRatio(ShufangCoverAspectRatio)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = book.title,
                        color = AppColors.TextPrimary,
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (book.isFavorite) {
                        Spacer(Modifier.width(5.dp))
                        ControlIcon(
                            imageVector = AppIcons.Heart.filled,
                            contentDescription = stringResource(R.string.favorite),
                            modifier = Modifier.size(13.dp),
                            tint = AppColors.Accent
                        )
                    }
                    if (book.isPinned) {
                        Spacer(Modifier.width(5.dp))
                        ControlIcon(
                            imageVector = AppIcons.PushPin,
                            contentDescription = stringResource(R.string.book_pin),
                            modifier = Modifier.size(12.dp),
                            tint = AppColors.TextSecondary
                        )
                    }
                    if (isSynced || book.isCloudOnly) {
                        Spacer(Modifier.width(5.dp))
                        ControlIcon(
                            imageVector = AppIcons.Cloud,
                            contentDescription = stringResource(R.string.category_webdav),
                            modifier = Modifier.size(13.dp),
                            tint = AppColors.TextSecondary
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = book.author,
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (tagNames.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tagNames.take(2).joinToString(" · "),
                            color = AppColors.TextSecondary.copy(alpha = 0.8f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (downloading != null) {
                        ShelfProgressTrack(fraction = downloading.progress.coerceIn(0f, 1f))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                R.string.book_download_progress,
                                (downloading.progress * 100f).toInt().coerceIn(0, 100)
                            ),
                            color = AppColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    } else if (book.isCloudOnly) {
                        Text(
                            text = stringResource(R.string.book_detail_cloud_only),
                            color = AppColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    } else if (book.isReadingFinished || progress > 0f) {
                        ShelfProgressTrack(fraction = if (book.isReadingFinished) 1f else progress)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (book.isReadingFinished) {
                                stringResource(R.string.book_read_finished)
                            } else {
                                formatReadingProgressPercent(progress)
                            },
                            color = AppColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.shelf_unread),
                            color = AppColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    if (book.isMissing) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.book_file_unavailable),
                            color = AppColors.Destructive,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }
            }
            if (isEditing) {
                Spacer(Modifier.width(10.dp))
                ShelfSelectionBadge(
                    selected = selected,
                    contentDescription = stringResource(
                        if (selected) R.string.shelf_selected_book else R.string.shelf_select_book,
                        book.title
                    )
                )
            }
        }
        AnimatedVisibility(
            visible = isExpanded && !isEditing,
            enter = if (eInk) EnterTransition.None else expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 300f),
                clip = false
            ) + fadeIn(tween(130)),
            exit = if (eInk) ExitTransition.None else shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = tween(180),
                clip = false
            ) + fadeOut(tween(120))
        ) {
            Column(Modifier.fillMaxWidth().background(AppColors.BgGray.copy(alpha = 0.55f))) {
                ShelfHairline(startInset = 0.dp)
                SearchResultActionRow(
                    book = book,
                    visible = isExpanded,
                    onBookDetails = actions.onBookDetails ?: { onExpandedChange() },
                    onMoveToFolder = actions.onMoveToFolder ?: { onExpandedChange() },
                    onEditInfo = actions.onEditInfo ?: { onExpandedChange() },
                    onDelete = actions.onDelete ?: { onExpandedChange() },
                    onFavorite = actions.onFavorite ?: {},
                    onCustomCover = actions.onCustomCover ?: { onExpandedChange() },
                    onRemoveCustomCover = actions.onRemoveCustomCover ?: { onExpandedChange() },
                    onTags = actions.onTags ?: { onExpandedChange() },
                    onBookmarksNotes = actions.onBookmarksNotes ?: { onExpandedChange() },
                    onExportBook = actions.onExportBook,
                    onToggleReadStatus = actions.onToggleReadStatus ?: {},
                    onToggleHidden = actions.onToggleHidden,
                    onArchive = actions.onArchive
                )
            }
        }
        if (!isLast) {
            ShelfHairline(startInset = ShelfListTextInset)
        }
    }
}

/**
 * 列表行 / 搜索行底部动作回调集合（避免给行组件塞 15 个可选 lambda）。
 * 由调用方按需填充；未提供的动作不显示。
 */
internal data class ShelfRowActions(
    val onBookDetails: (() -> Unit)? = null,
    val onMoveToFolder: (() -> Unit)? = null,
    val onEditInfo: (() -> Unit)? = null,
    val onDelete: (() -> Unit)? = null,
    val onFavorite: (() -> Unit)? = null,
    val onCustomCover: (() -> Unit)? = null,
    val onRemoveCustomCover: (() -> Unit)? = null,
    val onTags: (() -> Unit)? = null,
    val onBookmarksNotes: (() -> Unit)? = null,
    val onExportBook: (() -> Unit)? = null,
    val onToggleReadStatus: (() -> Unit)? = null,
    val onToggleHidden: (() -> Unit)? = null,
    val onArchive: (() -> Unit)? = null
)

@Composable
internal fun RowScope.ShelfProgressTrack(fraction: Float) {
    Box(
        modifier = Modifier
            .weight(1f)
            .height(2.5.dp)
            .clip(CircleShape)
            .background(AppColors.Divider)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(AppColors.Accent)
        )
    }
}

/** 44dp 圆形动作按钮：冷灰底、无边框、无阴影；按下 0.97f 弹簧微缩。 */
@Composable
internal fun ShelfActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = AppColors.TextPrimary,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(ShelfMinTouchTarget)
            .shelfPress(interactionSource, enabled = enabled, label = "shelfActionButton")
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(AppColors.BgGray, CircleShape)
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
    }
}

/** 书籍列表 / 搜索行的可横向滚动动作条（44dp 圆钮，节距 8dp）。 */
@Composable
internal fun SearchResultActionRow(
    book: Book,
    visible: Boolean,
    onBookDetails: () -> Unit,
    onMoveToFolder: () -> Unit,
    onEditInfo: () -> Unit,
    onDelete: () -> Unit,
    onFavorite: () -> Unit,
    onCustomCover: () -> Unit,
    onRemoveCustomCover: () -> Unit,
    onTags: () -> Unit,
    onBookmarksNotes: () -> Unit,
    onExportBook: (() -> Unit)?,
    onToggleReadStatus: () -> Unit,
    onToggleHidden: (() -> Unit)? = null,
    onArchive: (() -> Unit)? = null
) {
    val hasCustomCover = FileUtils.isCustomCover(book.coverPath)
    val organise = !book.isHidden
    val favouriteTint = if (book.isFavorite) AppColors.Accent else AppColors.TextPrimary
    if (!visible) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShelfActionButton(AppIcons.Info, stringResource(R.string.book_details), onBookDetails)
        ShelfActionButton(AppIcons.PencilSimple, stringResource(R.string.edit_book_info), onEditInfo)
        ShelfActionButton(AppIcons.Trash, stringResource(R.string.delete), onDelete, tint = AppColors.Destructive)
        if (organise) {
            ShelfActionButton(
                icon = AppIcons.Heart.resolve(book.isFavorite),
                contentDescription = stringResource(R.string.favorite),
                onClick = onFavorite,
                tint = favouriteTint
            )
        }
        ShelfActionButton(AppIcons.Image, stringResource(R.string.custom_cover), onCustomCover)
        if (hasCustomCover) {
            ShelfActionButton(
                icon = AppIcons.ArrowCounterClockwise,
                contentDescription = stringResource(R.string.remove_custom_cover),
                onClick = onRemoveCustomCover
            )
        }
        if (organise) {
            ShelfActionButton(AppIcons.Tag, stringResource(R.string.add_tag), onTags)
        }
        ShelfActionButton(AppIcons.Bookmark.regular, stringResource(R.string.bookmarks_notes), onBookmarksNotes)
        if (onExportBook != null) {
            ShelfActionButton(AppIcons.DownloadSimple, stringResource(R.string.book_export_action), onExportBook)
        }
        ShelfActionButton(
            icon = AppIcons.BookOpen,
            contentDescription = stringResource(
                if (book.isReadingFinished) R.string.book_unmark_read else R.string.book_mark_read
            ),
            onClick = onToggleReadStatus
        )
        if (organise) {
            ShelfActionButton(AppIcons.FolderSimple, stringResource(R.string.move_to_folder), onMoveToFolder)
        }
        if (onArchive != null && !book.isHidden) {
            ShelfActionButton(AppIcons.Archive, stringResource(R.string.archive_book), onArchive)
        }
        if (onToggleHidden != null) {
            ShelfActionButton(
                icon = if (book.isHidden) AppIcons.Eye else AppIcons.EyeSlash,
                contentDescription = stringResource(
                    if (book.isHidden) R.string.hidden_library_unhide else R.string.hidden_library_hide
                ),
                onClick = onToggleHidden
            )
        }
    }
}

/** 文件夹列表行展开后的动作条（重命名 / 删除 / 封面 / 移动）。 */
@Composable
internal fun FolderListActionRow(
    folder: LibraryFolder,
    visible: Boolean,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onSetCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onMove: () -> Unit
) {
    if (!visible) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShelfActionButton(AppIcons.PencilSimple, stringResource(R.string.rename_folder), onRename)
        ShelfActionButton(AppIcons.Trash, stringResource(R.string.delete_folder), onDelete, tint = AppColors.Destructive)
        ShelfActionButton(
            icon = AppIcons.Image,
            contentDescription = stringResource(
                if (folder.coverPath == null) R.string.set_folder_cover else R.string.change_folder_cover
            ),
            onClick = onSetCover
        )
        if (folder.coverPath != null) {
            ShelfActionButton(
                icon = AppIcons.ImageBroken,
                contentDescription = stringResource(R.string.remove_folder_cover),
                onClick = onRemoveCover
            )
        }
        ShelfActionButton(AppIcons.FolderSimple, stringResource(R.string.move_folder), onMove)
    }
}
