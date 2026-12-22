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

package app.shufang.reader.ui.privacy

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.bookshelf.BookContextMenuOverlay
import app.shufang.reader.ui.bookshelf.BookDetailsActivity
import app.shufang.reader.ui.bookshelf.BookNotesActivity
import app.shufang.reader.ui.bookshelf.ContextMenuPhase
import app.shufang.reader.ui.bookshelf.CoverSearchActivity
import app.shufang.reader.ui.bookshelf.CustomCoverSourceSheet
import app.shufang.reader.ui.bookshelf.rememberBookContextMenuState
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.components.CloudAwareBookDeleteDialog
import app.shufang.reader.ui.components.CollapsingPageScaffold
import app.shufang.reader.ui.components.ConfigurableBackHandler
import app.shufang.reader.ui.components.LocalCollapsingPageBottomInset
import app.shufang.reader.ui.components.LocalCollapsingPageTopInset
import app.shufang.reader.ui.home.HomeViewModel
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.ui.theme.LocalReduceTransparency
import coil3.compose.AsyncImage
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListDivider
import ui.feice.mochi.shape.MochiRoundedRectangle
import kotlin.math.roundToInt

private val HiddenLibraryPageMargin = 16.dp
private val HiddenLibraryRowHorizontalPadding = 16.dp
private val HiddenLibraryRowVerticalPadding = 12.dp
private val HiddenLibraryCoverWidth = 44.dp
private val HiddenLibraryCoverHeight = 60.dp
private val HiddenLibraryRowGap = 12.dp
private val HiddenLibraryRowDividerInset =
    HiddenLibraryRowHorizontalPadding + HiddenLibraryCoverWidth + HiddenLibraryRowGap
private val HiddenLibraryRowMinHeight = 84.dp
private val HiddenLibraryCoverShape = MochiRoundedRectangle(6.dp)

/**
 * Hidden books in a single grouped white card on the cool-gray canvas:
 * 顶部统一 mochi-compose 玻璃返回圆钮 +「编辑/完成」玻璃胶囊；长按打开 Apple Books 风格菜单，
 * 编辑态用圆形勾选圈批量「取消隐藏 / 删除」。弹窗统一 MochiDialog / MochiSheet。
 */
@Composable
fun HiddenLibraryScreen(
    onBack: () -> Unit,
    onOpenBook: (Book, Rect?) -> Unit,
    viewModel: HomeViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val books = uiState.hiddenBooks
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val contextMenuState = rememberBookContextMenuState()
    var isEditing by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    /** Books playing the shrink-and-fade before they leave this page. */
    var leavingIds by remember { mutableStateOf(emptySet<String>()) }
    var pendingDelete by remember { mutableStateOf(emptyList<Book>()) }
    var editingBook by remember { mutableStateOf<Book?>(null) }
    var coverSourceBook by remember { mutableStateOf<Book?>(null) }
    var coverTargetBook by remember { mutableStateOf<Book?>(null) }

    LaunchedEffect(books) {
        val ids = books.mapTo(HashSet()) { it.id }
        selectedIds = selectedIds.intersect(ids)
        if (books.isEmpty()) isEditing = false
    }
    ConfigurableBackHandler(enabled = isEditing) {
        isEditing = false
        selectedIds = emptySet()
    }

    fun leave(ids: Set<String>, commit: suspend () -> Unit) {
        if (ids.isEmpty()) return
        leavingIds = leavingIds + ids
        scope.launch {
            delay(350)
            if (contextMenuState.phase != ContextMenuPhase.Idle) {
                snapshotFlow { contextMenuState.phase }.first { it == ContextMenuPhase.Idle }
            }
            commit()
            leavingIds = leavingIds - ids
            selectedIds = selectedIds - ids
        }
    }
    fun unhide(ids: Set<String>) = leave(ids) {
        val done = kotlinx.coroutines.CompletableDeferred<Unit>()
        viewModel.setBooksHidden(ids, hidden = false) { done.complete(Unit) }
        done.await()
    }
    fun delete(targets: List<Book>, mode: app.shufang.reader.domain.model.BookDeleteMode) =
        leave(targets.mapTo(HashSet()) { it.id }) {
            // deleteBooks raises the in-progress flag synchronously (Main.immediate) and clears
            // it once files and rows are gone; waiting keeps the covers from flashing back.
            viewModel.deleteBooks(targets, mode)
            viewModel.uiState.first { !it.isBookDeleteInProgress }
        }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val book = coverTargetBook
        coverTargetBook = null
        if (uri != null && book != null) viewModel.updateCustomCover(book, uri)
    }
    val openNotes: (Book) -> Unit = { book ->
        context.startActivity(Intent(context, BookNotesActivity::class.java).putExtra(BookNotesActivity.EXTRA_BOOK_ID, book.id))
    }

    val blurAllowed = !LocalEInkMode.current && !LocalReduceTransparency.current
    val selectedCount = selectedIds.size
    val allSelected = books.isNotEmpty() && books.all { it.id in selectedIds }
    val editLabel = stringResource(if (isEditing) R.string.done else R.string.edit)

    Box(modifier.fillMaxSize().background(AppColors.PageBg)) {
        CollapsingPageScaffold(
            drawContentBehindHeader = true,
            bottomBarOverlay = true,
            title = stringResource(R.string.hidden_library_title),
            onBack = {
                if (isEditing) {
                    isEditing = false
                    selectedIds = emptySet()
                } else onBack()
            },
            actions = {
                if (books.isNotEmpty()) {
                    MochiBarButton(
                        text = editLabel,
                        onClick = {
                            isEditing = !isEditing
                            if (!isEditing) selectedIds = emptySet()
                        },
                        modifier = Modifier.semantics(mergeDescendants = true) {}
                    )
                }
            },
            bottomBar = if (isEditing) {
                {
                    HiddenLibraryActionBar(
                        selectedCount = selectedCount,
                        onUnhide = { unhide(selectedIds) },
                        onDelete = { pendingDelete = books.filter { it.id in selectedIds } }
                    )
                }
            } else {
                null
            }
        ) {
            // 长按菜单弹出时，底层内容随之压暗柔化（与书架同一层行为）。
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val radius = 20f * contextMenuState.scrimAlpha.value
                        renderEffect = if (blurAllowed && radius > 0.01f) {
                            android.graphics.RenderEffect.createBlurEffect(
                                radius,
                                radius,
                                android.graphics.Shader.TileMode.CLAMP
                            ).asComposeRenderEffect()
                        } else null
                    }
                    .background(AppColors.PageBg)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = HiddenLibraryPageMargin,
                        end = HiddenLibraryPageMargin,
                        top = LocalCollapsingPageTopInset.current + 8.dp,
                        bottom = LocalCollapsingPageBottomInset.current + 24.dp
                    )
                ) {
                    if (books.isNotEmpty()) {
                        item(key = "hidden-summary") {
                            HiddenLibrarySummaryRow(
                                bookCount = books.size,
                                isEditing = isEditing,
                                selectedCount = selectedCount,
                                allSelected = allSelected,
                                onSelectAll = {
                                    selectedIds = if (allSelected) emptySet()
                                    else books.mapTo(LinkedHashSet()) { it.id }
                                }
                            )
                        }
                    }
                    when {
                        uiState.isLoading && books.isEmpty() -> item(key = "loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 56.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                MochiActivityIndicator(size = 28.dp, color = AppColors.TextSecondary)
                            }
                        }
                        books.isEmpty() -> item(key = "empty") {
                            HiddenLibraryEmptyState(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = HiddenLibraryPageMargin, vertical = 24.dp)
                            )
                        }
                        else -> item(key = "hidden-books") {
                            val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
                            MochiListSection(colors = listColors) {
                                books.forEach { book ->
                                    HiddenLibraryBookRow(
                                        book = book,
                                        isEditing = isEditing,
                                        selected = book.id in selectedIds,
                                        leaving = book.id in leavingIds,
                                        onClick = {
                                            if (isEditing) {
                                                selectedIds = if (book.id in selectedIds) selectedIds - book.id
                                                else selectedIds + book.id
                                            } else {
                                                onOpenBook(book, null)
                                            }
                                        },
                                        onLongPress = { bounds ->
                                            if (!isEditing) {
                                                contextMenuState.onLongPressConfirmed(
                                                    book = book,
                                                    bounds = bounds,
                                                    onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        BookContextMenuOverlay(
            state = contextMenuState,
            onDelete = { pendingDelete = listOf(it) },
            onCustomCover = { coverSourceBook = it },
            onRemoveCustomCover = viewModel::removeCustomCover,
            onBookmarksNotes = openNotes,
            onEditInfo = { editingBook = it },
            onBookDetails = { BookDetailsActivity.start(context, it.id) },
            onToggleReadStatus = { viewModel.updateBook(it.toggleReadStatus()) },
            onToggleHidden = { unhide(setOf(it.id)) },
            hiddenLibrary = true
        )
        coverSourceBook?.let { book ->
            CustomCoverSourceSheet(
                book = book,
                onDismiss = { coverSourceBook = null },
                onPickImage = {
                    coverSourceBook = null
                    coverTargetBook = book
                    runCatching { coverPicker.launch("image/*") }.onFailure { coverTargetBook = null }
                },
                onWebSearch = {
                    coverSourceBook = null
                    runCatching { CoverSearchActivity.start(context, book.id, book.title) }
                }
            )
        }
        editingBook?.let { book ->
            HiddenLibraryEditBookDialog(
                book = book,
                onDismiss = { editingBook = null },
                onSave = { title, author ->
                    viewModel.updateBook(book.copy(title = title, author = author))
                    editingBook = null
                }
            )
        }
        if (pendingDelete.isNotEmpty()) {
            val targets = pendingDelete
            CloudAwareBookDeleteDialog(
                bookCount = targets.size,
                hasRemoteBooks = targets.any { it.remoteFileName != null },
                hasLocalCopies = targets.any { !it.isCloudOnly },
                onDismiss = { pendingDelete = emptyList() },
                onDelete = { mode ->
                    pendingDelete = emptyList()
                    // Removing only the cloud copy keeps the books here, so nothing fades out.
                    if (mode == app.shufang.reader.domain.model.BookDeleteMode.CLOUD_ONLY) {
                        viewModel.deleteBooks(targets, mode)
                    } else delete(targets, mode)
                }
            )
        }
    }
}

@Composable
private fun HiddenLibrarySummaryRow(
    bookCount: Int,
    isEditing: Boolean,
    selectedCount: Int,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(start = HiddenLibraryRowHorizontalPadding, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (isEditing) {
                stringResource(R.string.selected_books_count_compact, selectedCount)
            } else {
                pluralStringResource(R.plurals.hidden_library_book_count, bookCount, bookCount)
            },
            color = AppColors.TextSecondary,
            fontSize = AppType.Footnote,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (isEditing) {
            val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
            MochiButton(
                onClick = onSelectAll,
                style = MochiButtonStyle.Tonal,
                colors = tonal.copy(
                    container = AppColors.CardBg,
                    content = AppColors.TextPrimary,
                    disabledContainer = AppColors.CardBg,
                    disabledContent = AppColors.TextSecondary
                ),
                cornerRadius = 14.dp,
                modifier = Modifier.semantics(mergeDescendants = true) {},
                minHeight = 44.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) {
                Text(
                    text = stringResource(if (allSelected) R.string.selection_deselect_all else R.string.select_all),
                    color = AppColors.TextPrimary,
                    fontSize = AppType.Footnote,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun HiddenLibraryEmptyState(modifier: Modifier = Modifier) {
    MochiEmptyState(
        title = stringResource(R.string.hidden_library_empty_title),
        message = stringResource(R.string.hidden_library_empty_body),
        icon = {
            ControlIcon(
                imageVector = AppIcons.Lock,
                contentDescription = null,
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(36.dp)
            )
        },
        modifier = modifier
    )
}

@Composable
private fun HiddenLibraryBookRow(
    book: Book,
    isEditing: Boolean,
    selected: Boolean,
    leaving: Boolean,
    onClick: () -> Unit,
    onLongPress: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val coverBounds = remember { arrayOf(Rect.Zero) }
    val motion = LocalMotionEnabled.current && !LocalEInkMode.current
    val leaveAlpha by animateFloatAsState(
        targetValue = if (leaving) 0f else 1f,
        animationSpec = if (motion) tween(220) else snap(),
        label = "hiddenBookLeaveAlpha"
    )
    val leaveScale by animateFloatAsState(
        targetValue = if (leaving) 0.96f else 1f,
        animationSpec = if (motion) tween(220) else snap(),
        label = "hiddenBookLeaveScale"
    )
    val progress = book.readingProgress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val coverPath = book.coverPath?.takeIf { it.isNotBlank() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = leaveAlpha
                scaleX = leaveScale
                scaleY = leaveScale
            }
            .background(if (isEditing && selected) AppColors.Accent.copy(alpha = 0.07f) else Color.Transparent)
            .mochiListDivider(inset = HiddenLibraryRowDividerInset)
            .heightIn(min = HiddenLibraryRowMinHeight)
            .shelfPress(interaction, enabled = !leaving, pressedScale = 0.985f, label = "hiddenLibraryBookRow")
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = !leaving,
                role = Role.Button,
                onClick = onClick,
                onLongClick = { onLongPress(coverBounds[0]) }
            )
            .padding(horizontal = HiddenLibraryRowHorizontalPadding, vertical = HiddenLibraryRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HiddenLibraryRowGap)
    ) {
        Box(
            modifier = Modifier
                .size(HiddenLibraryCoverWidth, HiddenLibraryCoverHeight)
                .onGloballyPositioned { coverBounds[0] = it.boundsInRoot() }
                .clip(HiddenLibraryCoverShape)
                .background(AppColors.BgGray),
            contentAlignment = Alignment.Center
        ) {
            if (coverPath != null) {
                AsyncImage(
                    model = coverPath,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                ControlIcon(
                    imageVector = AppIcons.BookOpen,
                    contentDescription = null,
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = book.title,
                color = AppColors.TextPrimary,
                fontSize = AppType.Body,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (book.author.isNotBlank()) {
                    Text(
                        text = book.author,
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Footnote,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Text(
                    text = "${(progress * 100).roundToInt()}%",
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Footnote,
                    maxLines = 1
                )
            }
        }
        AnimatedVisibility(
            visible = isEditing,
            enter = fadeIn() + expandHorizontally(),
            exit = fadeOut() + shrinkHorizontally()
        ) {
            MochiCheckbox(checked = selected, onCheckedChange = null)
        }
    }
}

@Composable
private fun HiddenLibraryActionBar(
    selectedCount: Int,
    onUnhide: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val enabled = selectedCount > 0
    val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
    val filled = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = HiddenLibraryPageMargin, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MochiButton(
            onClick = onUnhide,
            enabled = enabled,
            style = MochiButtonStyle.Tonal,
            colors = tonal.copy(
                container = AppColors.CardBg,
                content = AppColors.TextPrimary,
                disabledContainer = AppColors.CardBg,
                disabledContent = AppColors.TextSecondary
            ),
            cornerRadius = 16.dp,
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {},
            minHeight = 52.dp,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
        ) {
            Text(
                text = stringResource(R.string.hidden_library_unhide),
                color = if (enabled) AppColors.TextPrimary else AppColors.TextSecondary,
                fontSize = AppType.Subhead,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        MochiButton(
            onClick = onDelete,
            enabled = enabled,
            style = MochiButtonStyle.Filled,
            colors = filled.copy(
                container = AppColors.Destructive,
                content = Color.White,
                disabledContainer = AppColors.CardBg,
                disabledContent = AppColors.TextSecondary
            ),
            cornerRadius = 16.dp,
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {},
            minHeight = 52.dp,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
        ) {
            Text(
                text = stringResource(R.string.delete),
                color = if (enabled) Color.White else AppColors.TextSecondary,
                fontSize = AppType.Subhead,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HiddenLibraryEditBookDialog(
    book: Book,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var title by remember(book.id) { mutableStateOf(book.title) }
    var author by remember(book.id) { mutableStateOf(book.author) }
    val trimmedTitle = title.trim()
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
                enabled = trimmedTitle.isNotEmpty(),
                onClick = { onSave(trimmedTitle, author.trim()) }
            )
        ),
        modifier = modifier
    ) {
        Text(
            text = stringResource(R.string.book_title_label),
            color = AppColors.TextSecondary,
            fontSize = AppType.Caption,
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
            fontSize = AppType.Caption,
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
