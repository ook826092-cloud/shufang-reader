@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 文件夹新建 / 重命名 / 移动 / 重定位 / 动作面板
// 全部改用 mochi-compose MochiSheet / MochiDialog（顶圆底方、grabber、弹簧吸附），不再使用 ModalBottomSheet / LiquidGlass 旧壳。
// 列表统一 iOS 纯白分组卡 + 0.5dp 左缩进细线 + 44dp 热区。
// Modified by 随身书房 (2026-12-22): 批 6 弹层精雕 —— Sheet 走冷灰 / OLED 黑分组底 + 16dp 连续圆角白卡
// （含文件夹目的地列表与存储选择行）+ 0.5dp 细线；手绘单选圈换 MochiRadioButton；面包屑补齐 44dp 热区与按压反馈。

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.domain.model.LibraryFolder
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.util.AuthorizedStorageManager
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiRadioButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.rememberMochiSheetState

/**
 * 统一的书架底部 Sheet：直接使用 mochi-compose 的 [MochiSheet]（顶圆底方、grabber、弹簧吸附、预测性返回）。
 */
@Composable
internal fun BookshelfMochiSheet(
    onDismiss: () -> Unit,
    title: String,
    subtitle: String? = null,
    detents: List<MochiSheetDetent> = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
    initial: MochiSheetDetent = detents.first(),
    content: @Composable () -> Unit
) {
    val sheetState = rememberMochiSheetState(detents = detents, initial = initial)
    LaunchedEffect(sheetState) { sheetState.show() }
    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        // 冷灰 / OLED 黑分组底：让 16dp 纯白分组卡有层次（浅色 #F2F2F7、暗色 #000000）。
        color = AppColors.WindowBg,
        grabber = true
    ) {
        MochiSheetHeader(
            title = title,
            navigationIcon = {
                // 走 Sheet 自身收起动画，动画结束由 MochiSheet 回调 onDismiss。
                MochiBarIconButton(
                    onClick = { sheetState.hide() },
                    modifier = Modifier.size(44.dp).semantics(mergeDescendants = true) {}
                ) {
                    ControlIcon(
                        imageVector = AppIcons.X,
                        contentDescription = stringResource(R.string.close),
                        modifier = Modifier.size(20.dp),
                        tint = AppColors.TextPrimary
                    )
                }
            }
        )
        // MochiSheet 已按键盘高度收窄正文并滚动避让，不能再叠 imePadding。
        MochiSheetContent {
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = AppColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }
            content()
        }
    }
}

@Composable
internal fun FolderNameDialog(
    title: String,
    initialName: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    storageChoices: List<Pair<String, String?>> = emptyList(),
    onConfirmWithStorage: ((String, String?) -> Unit)? = null
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var selectedStorage by remember(storageChoices) { mutableStateOf(storageChoices.firstOrNull()?.second) }
    val context = LocalContext.current
    val resolvedStorageChoices by produceState(
        initialValue = storageChoices,
        key1 = storageChoices,
        key2 = context
    ) {
        val manager = AuthorizedStorageManager()
        value = withContext(Dispatchers.IO) {
            storageChoices.map { (label, uri) ->
                if (uri.isNullOrBlank()) {
                    label to uri
                } else {
                    val displayName = runCatching {
                        manager.queryDisplayName(context, manager.treeRootUri(android.net.Uri.parse(uri)))
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                    val fallbackName = uri.substringAfterLast('/').let(android.net.Uri::decode)
                        .substringAfterLast(':')
                        .ifBlank { uri }
                    context.getString(R.string.folder_storage_authorized, displayName ?: fallbackName) to uri
                }
            }
        }
    }
    val trimmedName = name.trim()
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = title,
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.cancel),
                role = MochiDialogActionRole.Cancel,
                onClick = onDismiss
            ),
            MochiDialogAction(
                label = stringResource(R.string.confirm),
                role = MochiDialogActionRole.Primary,
                enabled = trimmedName.isNotEmpty(),
                onClick = {
                    if (onConfirmWithStorage != null) {
                        onConfirmWithStorage(trimmedName, selectedStorage)
                    } else {
                        onConfirm(trimmedName)
                    }
                }
            )
        )
    ) {
        MochiTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = stringResource(R.string.folder_name_hint),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (storageChoices.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.folder_storage_section_title),
                color = AppColors.TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            ShelfGroupCard {
                resolvedStorageChoices.forEachIndexed { index, (label, uri) ->
                    if (index > 0) ShelfHairline(startInset = 52.dp)
                    StorageChoiceRow(
                        label = label,
                        description = stringResource(
                            if (uri.isNullOrBlank()) {
                                R.string.folder_storage_virtual_description
                            } else {
                                R.string.folder_storage_authorized_description
                            }
                        ),
                        selected = selectedStorage == uri,
                        onClick = { selectedStorage = uri }
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageChoiceRow(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .shelfPress(interactionSource, pressedScale = 0.985f, label = "storageChoiceRow")
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MochiRadioButton(
            selected = selected,
            onClick = null,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                color = AppColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = description,
                color = AppColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun FolderActionsSheet(
    folder: LibraryFolder,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onSetCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    BookshelfMochiSheet(
        onDismiss = onDismiss,
        title = folder.name,
        subtitle = stringResource(R.string.bookshelf_custom_categories)
    ) {
        ShelfGroupCard {
            FolderActionRow(
                icon = AppIcons.PencilSimple,
                title = stringResource(R.string.rename_folder),
                onClick = onRename
            )
            ShelfHairline(startInset = 50.dp)
            FolderActionRow(
                icon = AppIcons.Image,
                title = stringResource(
                    if (folder.coverPath == null) R.string.set_folder_cover else R.string.change_folder_cover
                ),
                onClick = onSetCover
            )
            if (folder.coverPath != null) {
                ShelfHairline(startInset = 50.dp)
                FolderActionRow(
                    icon = AppIcons.ImageBroken,
                    title = stringResource(R.string.remove_folder_cover),
                    onClick = onRemoveCover
                )
            }
            ShelfHairline(startInset = 50.dp)
            FolderActionRow(
                icon = AppIcons.FolderSimple,
                title = stringResource(R.string.move_folder),
                onClick = onMove
            )
            ShelfHairline(startInset = 50.dp)
            FolderActionRow(
                icon = AppIcons.Trash,
                title = stringResource(R.string.delete_folder),
                tint = AppColors.Destructive,
                onClick = onDelete
            )
        }
    }
}

@Composable
private fun FolderActionRow(
    icon: ImageVector,
    title: String,
    tint: Color = AppColors.Accent,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .shelfPress(interactionSource, pressedScale = 0.985f, label = "folderActionRow")
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlIcon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = tint)
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            color = if (tint == AppColors.Destructive) tint else AppColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal
        )
    }
}

@Composable
internal fun FolderMoveSheet(
    folders: List<LibraryFolder>,
    selectedBookCount: Int,
    sourceFolderId: String?,
    onDismiss: () -> Unit,
    onCreateFolder: (String, String?) -> Unit,
    onMove: (String?) -> Unit
) {
    var browseFolderId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    val currentChildren = remember(folders, browseFolderId) {
        directChildFolders(folders, browseFolderId)
    }
    val currentPath = remember(folders, browseFolderId) { folderPath(folders, browseFolderId) }

    BookshelfMochiSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.move_books),
        subtitle = stringResource(R.string.selected_books_count, selectedBookCount),
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    ) {
        FolderBreadcrumb(
            path = currentPath,
            onRootClick = { browseFolderId = null },
            onFolderClick = { browseFolderId = it.id }
        )
        ShelfGroupCard {
            FolderActionRow(
                icon = AppIcons.FolderPlus,
                title = stringResource(R.string.new_category_folder),
                tint = AppColors.Accent,
                onClick = { showCreateDialog = true }
            )
        }
        FolderDestinationList(
            folders = currentChildren,
            emptyText = stringResource(R.string.no_subfolders),
            onFolderClick = { browseFolderId = it.id }
        )
        MochiButton(
            onClick = { onMove(browseFolderId) },
            enabled = browseFolderId != sourceFolderId,
            style = MochiButtonStyle.Filled,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 52.dp
        ) {
            Text(
                text = if (browseFolderId == null) {
                    stringResource(R.string.move_to_library_root)
                } else {
                    stringResource(R.string.move_to_here)
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (showCreateDialog) {
        FolderNameDialog(
            title = stringResource(R.string.new_category_folder),
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreateFolder(name, browseFolderId)
                showCreateDialog = false
            }
        )
    }
}

@Composable
internal fun FolderRelocationSheet(
    folders: List<LibraryFolder>,
    sourceFolder: LibraryFolder,
    onDismiss: () -> Unit,
    onCreateFolder: (String, String?) -> Unit,
    onMove: (String?) -> Unit
) {
    val hiddenFolderIds = remember(folders, sourceFolder.id) {
        descendantFolderIds(folders, sourceFolder.id)
    }
    val availableFolders = remember(folders, hiddenFolderIds) {
        folders.filterNot { it.id in hiddenFolderIds }
    }
    var browseFolderId by remember(sourceFolder.id) {
        mutableStateOf(sourceFolder.parentId?.takeIf { parent -> availableFolders.any { it.id == parent } })
    }
    var showCreateDialog by remember { mutableStateOf(false) }
    val currentChildren = remember(availableFolders, browseFolderId) {
        directChildFolders(availableFolders, browseFolderId)
    }
    val currentPath = remember(availableFolders, browseFolderId) {
        folderPath(availableFolders, browseFolderId)
    }

    BookshelfMochiSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.move_folder),
        subtitle = sourceFolder.name,
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    ) {
        FolderBreadcrumb(
            path = currentPath,
            onRootClick = { browseFolderId = null },
            onFolderClick = { browseFolderId = it.id }
        )
        ShelfGroupCard {
            FolderActionRow(
                icon = AppIcons.FolderPlus,
                title = stringResource(R.string.new_category_folder),
                tint = AppColors.Accent,
                onClick = { showCreateDialog = true }
            )
        }
        FolderDestinationList(
            folders = currentChildren,
            emptyText = stringResource(R.string.no_subfolders),
            onFolderClick = { browseFolderId = it.id }
        )
        MochiButton(
            onClick = { onMove(browseFolderId) },
            enabled = browseFolderId != sourceFolder.parentId,
            style = MochiButtonStyle.Filled,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 52.dp
        ) {
            Text(
                text = if (browseFolderId == null) {
                    stringResource(R.string.move_to_library_root)
                } else {
                    stringResource(R.string.move_to_here)
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (showCreateDialog) {
        FolderNameDialog(
            title = stringResource(R.string.new_category_folder),
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreateFolder(name, browseFolderId)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun FolderDestinationList(
    folders: List<LibraryFolder>,
    emptyText: String,
    onFolderClick: (LibraryFolder) -> Unit
) {
    if (folders.isEmpty()) {
        ShelfGroupCard {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(text = emptyText, color = AppColors.TextSecondary, fontSize = 15.sp)
            }
        }
    } else {
        // 整组行共用一张 16dp 连续圆角白卡（父级统一 clip），行间 0.5dp 左缩进细线。
        ShelfGroupCard {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
                contentPadding = PaddingValues(vertical = 0.dp)
            ) {
                itemsIndexed(folders, key = { _, folder -> folder.id }) { index, folder ->
                    FolderDestinationRow(
                        folder = folder,
                        showDivider = index < folders.lastIndex,
                        onClick = { onFolderClick(folder) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun FolderBreadcrumb(
    path: List<LibraryFolder>,
    onRootClick: () -> Unit,
    onFolderClick: (LibraryFolder) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val rootInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(AppRoundedCornerShape(8.dp))
                .shelfPress(rootInteraction, enabled = true, label = "folderBreadcrumb")
                .clickable(
                    interactionSource = rootInteraction,
                    indication = null,
                    onClick = onRootClick
                )
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = stringResource(R.string.bookshelf_title),
                color = AppColors.Accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        path.forEachIndexed { index, folder ->
            ControlIcon(
                imageVector = AppIcons.CaretRight,
                contentDescription = null,
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            val isCurrent = index == path.lastIndex
            val interaction = remember(folder.id) { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .then(if (isCurrent) Modifier.weight(1f, fill = false) else Modifier)
                    .heightIn(min = 44.dp)
                    .clip(AppRoundedCornerShape(8.dp))
                    .shelfPress(interaction, enabled = !isCurrent, label = "folderBreadcrumb")
                    .clickable(
                        enabled = !isCurrent,
                        interactionSource = interaction,
                        indication = null
                    ) { onFolderClick(folder) }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = folder.name,
                    color = if (isCurrent) AppColors.TextPrimary else AppColors.Accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (folder.storageDocumentUri != null) {
                    ControlIcon(
                        imageVector = AppIcons.Link,
                        contentDescription = stringResource(R.string.folder_storage_linked),
                        modifier = Modifier.padding(start = 3.dp).size(14.dp),
                        tint = if (folder.storageMissing) AppColors.Destructive else AppColors.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderDestinationRow(
    folder: LibraryFolder,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
                .shelfPress(interactionSource, pressedScale = 0.985f, label = "folderDestinationRow")
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlIcon(AppIcons.Folder, contentDescription = null, modifier = Modifier.size(20.dp), tint = AppColors.Accent)
            Spacer(Modifier.width(12.dp))
            Text(
                text = folder.name,
                color = AppColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (folder.storageDocumentUri != null) {
                ControlIcon(
                    imageVector = AppIcons.Link,
                    contentDescription = stringResource(R.string.folder_storage_linked),
                    modifier = Modifier.padding(start = 4.dp).size(15.dp),
                    tint = if (folder.storageMissing) AppColors.Destructive else AppColors.TextSecondary
                )
            }
            if (folder.storageMissing) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.folder_storage_missing),
                    color = AppColors.Destructive,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(6.dp))
            ControlIcon(
                imageVector = AppIcons.CaretRight,
                contentDescription = null,
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
        if (showDivider) {
            ShelfHairline(startInset = 48.dp)
        }
    }
}
