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

// Modified by 随身书房 (2026-12-21): M2 清理尾巴 —— ImportBooksSheet 全量换装 mochi-compose：
// 淘汰 Material 3 ModalBottomSheet / M3 DropdownMenu，统一 MochiSheet + 居中标题 + 44dp 圆钮 +
// 纯白通底 0.5dp 缩进细线；保留 0.97f spring 按压缩微、无 Ripple、44dp 热区、纯简中字符串。
// Modified by 随身书房 (2026-12-22): 批 6 精雕 —— 清掉手搓 26dp 液态玻璃框，对齐 Apple Books iOS 26/27.2：
// 导入入口 / 选择导入位置 / 选书确认三个 Sheet 走冷灰 / OLED 黑分组底 + 16dp 连续圆角白卡 +
// 0.5dp 左缩进细线（ShelfGroupCard / ShelfHairline）；保留 PR #108 的「选择文件（书籍 / MD ZIP）」入口
// 与 PR #110 的 sheetState.hide() 关闭动画。

import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.bookshelf.ShelfCircleButton
import app.shufang.reader.ui.bookshelf.ShelfGroupCard
import app.shufang.reader.ui.bookshelf.ShelfHairline
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.components.AppDropdownMenu
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.util.parser.BookParserFactory
import coil3.compose.AsyncImage
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.shape.MochiContinuity
import ui.feice.mochi.shape.MochiRoundedRectangle

/** A file waiting for confirmation in the multi-book import flow. */
data class SelectedImportBook(
    val uri: Uri,
    val name: String,
    val sourceDirectoryUri: String? = null,
    val sourceDirectoryName: String? = null,
    val sourceRelativeDirectory: String? = null,
    val sourceDirectoryDocumentUri: String? = null,
    val sourceDocumentKey: String? = null,
    val sourceLastModified: Long = 0L,
    val sourceSize: Long = 0L,
    val sourceDirectoryBindings: List<app.shufang.reader.domain.repository.FolderRepository.StorageBinding> = emptyList()
) {
    val lastModified: Long get() = sourceLastModified
    val documentKey: String? get() = sourceDocumentKey
    val physicalParentUri: String? get() = sourceDirectoryDocumentUri
}

private val ImportSheetHorizontalPadding = 20.dp
private val ImportActionIconSize = 20.dp
private val ImportActionRowMinHeight = 56.dp
private val ImportActionTextInset = ImportSheetHorizontalPadding + ImportActionIconSize + 16.dp
private val ImportCoverShape = RoundedCornerShape(4.dp)
private val ImportListCardShape: Shape = MochiRoundedRectangle(16.dp)
private val ImportListCardTopShape: Shape = ContinuousRoundedRectangle(16.dp, 16.dp, 0.dp, 0.dp, MochiContinuity)
private val ImportListCardBottomShape: Shape = ContinuousRoundedRectangle(0.dp, 0.dp, 16.dp, 16.dp, MochiContinuity)

@Composable
fun ImportDestinationSheet(
    primaryLabel: String,
    primaryDetail: String? = null,
    onPrimary: () -> Unit,
    onRoot: () -> Unit,
    onDismiss: () -> Unit
) {
    ImportSheetFrame(
        title = stringResource(R.string.import_destination_title),
        onDismiss = onDismiss,
        backgroundColor = AppColors.WindowBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            ShelfGroupCard {
                ImportDestinationRow(
                    icon = AppIcons.CheckCircle,
                    title = primaryLabel,
                    detail = primaryDetail,
                    primary = true,
                    onClick = onPrimary
                )
                ShelfHairline(startInset = ImportActionTextInset)
                ImportDestinationRow(
                    icon = AppIcons.FolderOpen,
                    title = stringResource(R.string.import_to_root),
                    detail = null,
                    primary = false,
                    onClick = onRoot
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ImportDestinationRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String?,
    primary: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ImportActionRowMinHeight)
            .shelfPress(interaction, pressedScale = 0.97f, label = "importDestinationRow")
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = ImportSheetHorizontalPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            tint = if (primary) AppColors.Accent else AppColors.TextSecondary,
            modifier = Modifier.size(ImportActionIconSize)
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = AppColors.TextPrimary,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            detail?.let {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = it,
                    color = AppColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ImportBooksActionSheet(
    isPreparing: Boolean,
    authorizedDirectoryUris: List<String>,
    onDismiss: () -> Unit,
    onSelectFiles: () -> Unit,
    onAuthorizeDirectory: () -> Unit,
    onOpenFolderBooks: () -> Unit,
    onImportWebdav: () -> Unit,
    onImportOpds: () -> Unit,
    onCreateMarkdown: () -> Unit,
    onOpenMarkdown: () -> Unit,
    modifier: Modifier = Modifier
) {
    ImportSheetFrame(
        title = stringResource(R.string.import_books),
        onDismiss = onDismiss,
        modifier = modifier,
        backgroundColor = AppColors.WindowBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            // 不再堆顶部 1/2/3 说明小作文：直接以 Apple Books 16dp 连续圆角分组白卡呈现入口，
            // Markdown 新建 / 打开排在第一组最醒目的位置。
            ImportBooksEntryPolicy.sections.forEachIndexed { sectionIndex, section ->
                if (sectionIndex > 0) Spacer(Modifier.height(18.dp))
                section.headerRes?.let { headerRes ->
                    Text(
                        text = stringResource(headerRes),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Footnote,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)
                    )
                }
                ShelfGroupCard {
                    Column(Modifier.fillMaxWidth()) {
                        section.entries.forEachIndexed { entryIndex, entry ->
                            if (entryIndex > 0) {
                                ShelfHairline(startInset = ImportActionTextInset)
                            }
                            ImportActionRow(
                                icon = importEntryIcon(entry.id),
                                title = stringResource(entry.labelRes),
                                enabled = !isPreparing,
                                prominent = entry.id == ImportSheetEntryId.MARKDOWN_NEW,
                                onClick = {
                                    when (entry.id) {
                                        ImportSheetEntryId.SELECT_FILES -> onSelectFiles()
                                        ImportSheetEntryId.AUTHORIZE_DIRECTORY -> onAuthorizeDirectory()
                                        ImportSheetEntryId.FOLDER_BOOKS -> onOpenFolderBooks()
                                        ImportSheetEntryId.WEBDAV -> onImportWebdav()
                                        ImportSheetEntryId.OPDS -> onImportOpds()
                                        ImportSheetEntryId.MARKDOWN_NEW -> onCreateMarkdown()
                                        ImportSheetEntryId.MARKDOWN_OPEN -> onOpenMarkdown()
                                    }
                                }
                            )
                        }
                    }
                }
            }
            if (isPreparing) {
                Spacer(Modifier.height(18.dp))
                ShelfGroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = ImportActionRowMinHeight)
                            .padding(horizontal = ImportSheetHorizontalPadding),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MochiActivityIndicator(size = 20.dp, color = AppColors.Accent)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.import_scanning_directory),
                            color = AppColors.TextSecondary,
                            fontSize = AppType.Footnote
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            val internalStorageLabel = stringResource(R.string.book_detail_internal_storage)
            val listSeparator = stringResource(R.string.list_separator)
            val authorizedDirectoryLabel = remember(authorizedDirectoryUris, internalStorageLabel, listSeparator) {
                authorizedDirectoryUris
                    .map { formatAuthorizedDirectory(it, internalStorageLabel) }
                    .distinct()
                    .joinToString(separator = listSeparator)
            }
            Text(
                text = if (authorizedDirectoryLabel.isBlank()) {
                    stringResource(R.string.import_authorized_directories_none)
                } else {
                    stringResource(R.string.import_authorized_directories_current, authorizedDirectoryLabel)
                },
                color = AppColors.TextSecondary,
                fontSize = AppType.Caption2,
                lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Compact sheet in the import sheet's container, so follow-up choices match every theme. */
@Composable
fun ImportDestinationContainer(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    ImportSheetFrame(title = null, onDismiss = onDismiss) {
        content()
    }
}

@Composable
fun ImportBooksConfirmationSheet(
    selectedBooks: List<SelectedImportBook>,
    selectedBookUris: Set<String>,
    layoutMode: Int,
    onLayoutModeChange: (Int) -> Unit,
    onBookSelectionToggle: (SelectedImportBook) -> Unit,
    onSelectAll: () -> Unit,
    onDismiss: () -> Unit,
    onConfirmImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedBooks.isEmpty()) return
    val normalizedLayoutMode = layoutMode.coerceIn(1, 3)
    ImportSheetFrame(
        title = stringResource(R.string.import_selected_count, selectedBookUris.size),
        onDismiss = onDismiss,
        modifier = modifier,
        backgroundColor = AppColors.WindowBg,
        headerActions = {
            ImportLayoutSwitchButton(
                layoutMode = normalizedLayoutMode,
                onLayoutModeChange = onLayoutModeChange
            )
            MochiBarIconButton(
                onClick = onSelectAll,
                modifier = Modifier.semantics(mergeDescendants = true) {}
            ) {
                ControlIcon(
                    imageVector = AppIcons.CheckFilled,
                    contentDescription = stringResource(R.string.import_select_all),
                    modifier = Modifier.size(18.dp),
                    tint = AppColors.TextPrimary
                )
            }
        }
    ) {
        SelectedBooksStage(
            selectedBooks = selectedBooks,
            selectedBookUris = selectedBookUris,
            layoutMode = normalizedLayoutMode,
            onLayoutModeChange = onLayoutModeChange,
            onBookSelectionToggle = onBookSelectionToggle,
            onConfirmImport = onConfirmImport
        )
    }
}

@Composable
private fun ImportSheetFrame(
    title: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = AppColors.CardBg,
    headerActions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(sheetState) { sheetState.show() }
    val actionsContent: (@Composable () -> Unit)? = if (headerActions == null) {
        null
    } else {
        {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                headerActions?.invoke(this)
            }
        }
    }
    MochiSheet(
        state = sheetState,
        modifier = modifier,
        onDismiss = onDismiss,
        color = backgroundColor,
        grabber = true
    ) {
        if (title != null) {
            MochiSheetHeader(
                title = title,
                navigationIcon = {
                    // 走 Sheet 自身收起动画，动画结束由 MochiSheet 回调 onDismiss。
                    MochiBarIconButton(
                        onClick = { sheetState.hide() },
                        modifier = Modifier.semantics(mergeDescendants = true) {}
                    ) {
                        ControlIcon(
                            imageVector = AppIcons.X,
                            contentDescription = stringResource(R.string.close),
                            modifier = Modifier.size(20.dp),
                            tint = AppColors.TextPrimary
                        )
                    }
                },
                actions = actionsContent
            )
        }
        content(this)
    }
}

private fun importEntryIcon(id: ImportSheetEntryId): androidx.compose.ui.graphics.vector.ImageVector =
    when (id) {
        ImportSheetEntryId.SELECT_FILES -> AppIcons.BookOpen
        ImportSheetEntryId.AUTHORIZE_DIRECTORY -> AppIcons.FolderPlus
        ImportSheetEntryId.FOLDER_BOOKS -> AppIcons.FolderOpen
        ImportSheetEntryId.WEBDAV -> AppIcons.Cloud
        ImportSheetEntryId.OPDS -> AppIcons.Link
        ImportSheetEntryId.MARKDOWN_NEW -> AppIcons.FileText
        ImportSheetEntryId.MARKDOWN_OPEN -> AppIcons.PencilSimple
    }

@Composable
private fun ImportActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
    prominent: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ImportActionRowMinHeight)
            .shelfPress(interaction, enabled = enabled, pressedScale = 0.97f, label = "importActionRow")
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = ImportSheetHorizontalPadding, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (prominent) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(MochiRoundedRectangle(11.dp))
                    .background(if (enabled) AppColors.Accent else AppColors.TextSecondary.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AppColors.OnAccent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
        } else {
            ControlIcon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) AppColors.Accent else AppColors.TextSecondary.copy(alpha = 0.5f),
                modifier = Modifier.size(ImportActionIconSize)
            )
            Spacer(Modifier.width(16.dp))
        }
        Text(
            text = title,
            color = if (enabled) AppColors.TextPrimary else AppColors.TextSecondary,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = if (prominent) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (enabled) {
            ControlIcon(
                imageVector = AppIcons.CaretRight,
                contentDescription = null,
                tint = if (prominent) AppColors.Accent else AppColors.TextSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

private fun formatAuthorizedDirectory(uriString: String, internalStorageLabel: String): String {
    return runCatching {
        val treeId = DocumentsContract.getTreeDocumentId(Uri.parse(uriString))
        val volume = treeId.substringBefore(':', missingDelimiterValue = "")
        val relativePath = treeId.substringAfter(':', missingDelimiterValue = treeId)
            .trim('/')
        when {
            volume.equals("primary", ignoreCase = true) && relativePath.isNotBlank() ->
                "$internalStorageLabel/$relativePath"
            volume.isNotBlank() && relativePath.isNotBlank() -> "$volume/$relativePath"
            relativePath.isNotBlank() -> relativePath
            else -> treeId
        }
    }.getOrElse { uriString }
}

@Composable
private fun ColumnScope.SelectedBooksStage(
    selectedBooks: List<SelectedImportBook>,
    selectedBookUris: Set<String>,
    layoutMode: Int,
    onLayoutModeChange: (Int) -> Unit,
    onBookSelectionToggle: (SelectedImportBook) -> Unit,
    onConfirmImport: () -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortBy by rememberSaveable { mutableStateOf(ImportBookSort.DEFAULT) }

    val visibleBooks = remember(selectedBooks, searchQuery, sortBy) {
        val sorted = when (sortBy) {
            ImportBookSort.DEFAULT -> selectedBooks
            ImportBookSort.NAME -> selectedBooks.sortedBy { it.name.lowercase() }
            ImportBookSort.FORMAT -> selectedBooks.sortedBy {
                it.name.substringAfterLast('.', missingDelimiterValue = "").lowercase()
            }
            ImportBookSort.TIME -> selectedBooks.sortedWith(
                compareByDescending<SelectedImportBook> { it.sourceLastModified > 0L }
                    .thenByDescending { it.sourceLastModified }
                    .thenBy { it.name.lowercase() }
            )
        }
        val query = searchQuery.trim()
        if (query.isEmpty()) sorted
        else sorted.filter { it.name.contains(query, ignoreCase = true) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ImportSearchField(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        ImportSortButton(
            sortBy = sortBy,
            onSortChange = { sortBy = it }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
    ) {
        AnimatedContent(
            targetState = layoutMode,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val enter = fadeIn(tween(200, delayMillis = 60)) +
                    scaleIn(
                        initialScale = 0.94f,
                        animationSpec = tween(240, delayMillis = 60)
                    )
                val exit = fadeOut(tween(140)) +
                    scaleOut(
                        targetScale = 0.92f,
                        animationSpec = tween(180)
                    )
                enter togetherWith exit
            },
            label = "importLayoutModeTransition"
        ) { mode ->
            when (mode) {
                1 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp)
                ) {
                    itemsIndexed(visibleBooks, key = { _, book -> book.uri.toString() }) { index, book ->
                        val cardShape: Shape = when {
                            visibleBooks.size == 1 -> ImportListCardShape
                            index == 0 -> ImportListCardTopShape
                            index == visibleBooks.lastIndex -> ImportListCardBottomShape
                            else -> RectangleShape
                        }
                        SelectedBookListRow(
                            book = book,
                            isSelected = book.uri.toString() in selectedBookUris,
                            showDivider = index < visibleBooks.lastIndex,
                            cardShape = cardShape,
                            onSelectionToggle = { onBookSelectionToggle(book) }
                        )
                    }
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(mode),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (mode == 3) 12.dp else 16.dp),
                    verticalArrangement = Arrangement.spacedBy(if (mode == 3) 16.dp else 20.dp)
                ) {
                    items(visibleBooks, key = { it.uri.toString() }) { book ->
                        SelectedBookPreview(
                            book = book,
                            isSelected = book.uri.toString() in selectedBookUris,
                            compact = mode == 3,
                            onSelectionToggle = { onBookSelectionToggle(book) }
                        )
                    }
                }
            }
        }

        if (visibleBooks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 56.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.search_no_results),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.BodySmall
                )
            }
        }
    }

    // MochiSheet 已按 keyboardPadding 逐帧让出键盘高度，底部确认条不能再叠 imePadding。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)
    ) {
        MochiButton(
            onClick = onConfirmImport,
            enabled = selectedBookUris.isNotEmpty(),
            style = MochiButtonStyle.Filled,
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
            minHeight = 50.dp,
            contentPadding = PaddingValues(horizontal = 20.dp)
        ) {
            Text(
                text = stringResource(R.string.import_confirm),
                color = if (selectedBookUris.isNotEmpty()) ShufangTheme.colors.onPillButton else AppColors.TextSecondary,
                fontSize = AppType.Subhead,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SelectedBookPreview(
    book: SelectedImportBook,
    isSelected: Boolean,
    compact: Boolean = false,
    onSelectionToggle: () -> Unit
) {
    val extension = book.name.substringAfterLast('.', missingDelimiterValue = "").uppercase()
    val displayTitle = book.name.substringBeforeLast('.', missingDelimiterValue = book.name)
    val interaction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shelfPress(interaction, pressedScale = 0.97f, label = "importBookGridPress")
            .toggleable(
                value = isSelected,
                interactionSource = interaction,
                indication = null,
                role = Role.Checkbox,
                onValueChange = { onSelectionToggle() }
            )
            .semantics(mergeDescendants = true) {}
            .padding(2.dp)
    ) {
        Box {
            ImportBookCoverArt(
                book = book,
                shape = ImportCoverShape,
                placeholderFontSize = if (compact) 12.sp else 15.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
            )
            if (isSelected) {
                Box(
                    Modifier
                        .matchParentSize()
                        .border(2.dp, AppColors.Accent, ImportCoverShape)
                )
            }
            SelectionBadge(
                isSelected = isSelected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            )
        }
        Spacer(Modifier.height(if (compact) 6.dp else 8.dp))
        Text(
            text = displayTitle,
            color = AppColors.TextPrimary,
            fontSize = if (compact) 13.sp else 15.sp,
            lineHeight = if (compact) 17.sp else 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = extension.ifEmpty { stringResource(R.string.import_supported_formats) },
            color = AppColors.TextSecondary,
            fontSize = if (compact) 10.sp else 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SelectionBadge(isSelected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (isSelected) AppColors.Accent else AppColors.CardBg.copy(alpha = 0.92f))
            .then(
                if (isSelected) Modifier
                else Modifier.border(0.5.dp, AppColors.Divider, CircleShape)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            ControlIcon(
                imageVector = AppIcons.CheckFilled,
                contentDescription = null,
                tint = AppColors.OnAccent,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

private enum class ImportBookSort {
    DEFAULT,
    NAME,
    FORMAT,
    TIME
}

@Composable
private fun ImportLayoutSwitchButton(
    layoutMode: Int,
    onLayoutModeChange: (Int) -> Unit
) {
    val layoutModeDescription = stringResource(R.string.import_layout_mode)
    MochiBarIconButton(
        onClick = { onLayoutModeChange(layoutMode % 3 + 1) },
        modifier = Modifier.semantics(mergeDescendants = true) {}
    ) {
        ControlIcon(
            imageVector = if (layoutMode == 1) AppIcons.List else AppIcons.SquaresFour,
            contentDescription = layoutModeDescription,
            modifier = Modifier.size(20.dp),
            tint = AppColors.TextPrimary
        )
    }
}

@Composable
private fun ImportSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val clearInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(AppColors.CardBg, CircleShape),
        contentAlignment = Alignment.CenterStart
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 0.dp),
            singleLine = true,
            textStyle = TextStyle(
                color = AppColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal
            ),
            cursorBrush = SolidColor(AppColors.Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ControlIcon(
                        imageVector = AppIcons.MagnifyingGlass,
                        contentDescription = null,
                        tint = AppColors.TextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.import_search_placeholder),
                                color = AppColors.TextSecondary,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .shelfPress(clearInteraction, pressedScale = 0.97f, label = "importSearchClear")
                                .clickable(
                                    interactionSource = clearInteraction,
                                    indication = null,
                                    role = Role.Button
                                ) { onQueryChange("") }
                                .semantics(mergeDescendants = true) {},
                            contentAlignment = Alignment.Center
                        ) {
                            ControlIcon(
                                imageVector = AppIcons.X,
                                contentDescription = stringResource(R.string.import_search_clear),
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else {
                        Spacer(Modifier.width(12.dp))
                    }
                }
            }
        )
    }
}

@Composable
private fun ImportSortButton(
    sortBy: ImportBookSort,
    onSortChange: (ImportBookSort) -> Unit
) {
    var sortExpanded by remember { mutableStateOf(false) }
    val defaultLabel = stringResource(R.string.import_sort_default)
    val nameLabel = stringResource(R.string.import_sort_name)
    val formatLabel = stringResource(R.string.import_sort_format)
    val timeLabel = stringResource(R.string.import_sort_time)
    fun labelOf(option: ImportBookSort): String = when (option) {
        ImportBookSort.DEFAULT -> defaultLabel
        ImportBookSort.NAME -> nameLabel
        ImportBookSort.FORMAT -> formatLabel
        ImportBookSort.TIME -> timeLabel
    }

    AppDropdownMenu(
        expanded = sortExpanded,
        onExpandedChange = { sortExpanded = it },
        width = 200.dp,
        anchor = {
            ShelfCircleButton(
                icon = AppIcons.SortAscending,
                contentDescription = stringResource(R.string.import_sort),
                onClick = { sortExpanded = !sortExpanded },
                size = 44.dp,
                iconSize = 19.dp,
                container = AppColors.CardBg,
                tint = AppColors.TextPrimary,
                bordered = true
            )
        }
    ) {
        ImportBookSort.entries.forEach { option ->
            ImportSortOptionRow(
                label = labelOf(option),
                selected = option == sortBy,
                onClick = {
                    sortExpanded = false
                    onSortChange(option)
                }
            )
        }
    }
}

@Composable
private fun ImportSortOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .shelfPress(interaction, pressedScale = 0.97f, label = "importSortOption")
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (selected) AppColors.Accent else AppColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            ControlIcon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = AppColors.Accent,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SelectedBookListRow(
    book: SelectedImportBook,
    isSelected: Boolean,
    showDivider: Boolean,
    cardShape: Shape,
    onSelectionToggle: () -> Unit
) {
    val extension = book.name.substringAfterLast('.', missingDelimiterValue = "").uppercase()
    val displayTitle = book.name.substringBeforeLast('.', missingDelimiterValue = book.name)
    val interaction = remember { MutableInteractionSource() }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(AppColors.CardBg, cardShape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .shelfPress(interaction, pressedScale = 0.97f, label = "importBookListRowPress")
                .toggleable(
                    value = isSelected,
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Checkbox,
                    onValueChange = { onSelectionToggle() }
                )
                .semantics(mergeDescendants = true) {}
                .padding(horizontal = ImportSheetHorizontalPadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ImportBookCoverArt(
                book = book,
                shape = ImportCoverShape,
                placeholderFontSize = 11.sp,
                modifier = Modifier
                    .width(42.dp)
                    .height(60.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayTitle,
                    color = AppColors.TextPrimary,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = extension.ifEmpty { stringResource(R.string.import_supported_formats) },
                    color = AppColors.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            SelectionBadge(isSelected = isSelected)
        }
        if (showDivider) {
            ShelfHairline(startInset = ImportSheetHorizontalPadding + 42.dp + 12.dp)
        }
    }
}

@Composable
internal fun ImportBookCoverArt(
    book: SelectedImportBook,
    shape: Shape,
    placeholderFontSize: TextUnit,
    modifier: Modifier = Modifier,
    coverPathOverride: String? = null
) {
    val context = LocalContext.current
    val extension = book.name.substringAfterLast('.', missingDelimiterValue = "").uppercase()
    val displayTitle = book.name.substringBeforeLast('.', missingDelimiterValue = book.name)
    val coverPath by produceState<String?>(
        initialValue = coverPathOverride,
        key1 = book.uri,
        key2 = extension,
        key3 = coverPathOverride
    ) {
        if (coverPathOverride != null) {
            value = coverPathOverride
            return@produceState
        }
        val format = runCatching { BookFormat.valueOf(extension) }.getOrNull()
        if (format?.supportsEpubFeatures == true || format == BookFormat.PDF ||
            format == BookFormat.CBZ
        ) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val parser = BookParserFactory.createParser(format, context)
                    try {
                        parser.extractCoverPath(book.uri.toString())
                    } finally {
                        runCatching { parser.close() }
                    }
                }.getOrNull()
            }
        }
    }
    val coverBrush = when (extension) {
        "EPUB" -> Brush.linearGradient(listOf(Color(0xFF9BB7D4), Color(0xFF657D9A)))
        "PDF" -> Brush.linearGradient(listOf(Color(0xFFDFA19C), Color(0xFFB95E5B)))
        "MOBI", "AZW", "AZW3" -> Brush.linearGradient(listOf(Color(0xFFA8C3A0), Color(0xFF5F8A5C)))
        "CBZ" -> Brush.linearGradient(listOf(Color(0xFFE0B87C), Color(0xFFB07A3C)))
        else -> Brush.linearGradient(listOf(Color(0xFFB8B0D6), Color(0xFF8179A8)))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(coverBrush, shape),
        contentAlignment = Alignment.Center
    ) {
        if (coverPath != null) {
            AsyncImage(
                model = coverPath,
                contentDescription = displayTitle,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                text = extension.ifEmpty { "BOOK" },
                color = Color.White.copy(alpha = 0.88f),
                fontSize = placeholderFontSize,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
