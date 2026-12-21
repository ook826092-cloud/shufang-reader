@file:Suppress(
    "FunctionNaming",
    "MagicNumber",
    "LongMethod",
    "LongParameterList",
    "TooManyFunctions",
    "MaxLineLength",
    "CyclomaticComplexMethod",
    "NestedBlockDepth"
)

package app.shufang.reader.shufang.feature.toolbox

// Created by 随身书房 (2026-12-21): M3 工具箱 —— Issue #41 一键复制 AI 上下文块（纯本地离线）。
// 纯白 / 冷灰 #F2F2F7 / OLED 纯黑 #000000 + 左缩进 0.5dp 细线 + 顶圆底方 MochiSheet，
// 零裸 M3、零脏阴影、≥44dp 热区、克制按压缩微；全部用户文案来自 strings.xml。

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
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
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.icons.directionalIcon
import app.shufang.reader.ui.theme.AppType
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.shape.MochiRoundedRectangle

private val ToolboxPageMargin = 16.dp
private val ToolboxCardRadius = 14.dp
private val ToolboxRowHorizontalPadding = 16.dp
private val ToolboxRowMinHeight = 52.dp
private val ToolboxHairlineWidth = 0.5.dp
private val ToolboxShape = MochiRoundedRectangle(ToolboxCardRadius)
private const val TOOLBOX_COPIED_RESET_MILLIS = 1800L
private const val TOOLBOX_PREVIEW_MAX_HEIGHT = 300

private data class ToolboxPickerOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val selected: Boolean
)

@Composable
internal fun ToolboxScreen(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ToolboxViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = ShufangTheme.colors
    val clipLabel = stringResource(R.string.toolbox_ctx_clip_label)
    var showBookPicker by rememberSaveable { mutableStateOf(false) }
    var showChapterPicker by rememberSaveable { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    BackHandler { onFinish() }

    LaunchedEffect(state.previewMarkdown) { copied = false }
    LaunchedEffect(copied) {
        if (copied) {
            delay(TOOLBOX_COPIED_RESET_MILLIS)
            copied = false
        }
    }

    val onCopy: () -> Unit = {
        val text = state.previewMarkdown
        if (text.isNotBlank()) {
            if (copyToClipboard(context, clipLabel, text)) {
                copied = true
                AppToastBus.show(resources.getString(R.string.toolbox_ctx_copied_toast))
            } else {
                AppToastBus.show(resources.getString(R.string.toolbox_ctx_copy_failed_toast))
            }
        }
    }

    val unknownAuthor = stringResource(R.string.toolbox_ctx_author_unknown)
    val untitledBook = stringResource(R.string.toolbox_ctx_untitled_book)
    val bookPickerOptions = state.books.map { option ->
        ToolboxPickerOption(
            id = option.book.id,
            title = option.book.title.trim().ifEmpty { untitledBook },
            subtitle = stringResource(
                R.string.toolbox_ctx_book_with_count,
                option.book.author.trim().ifEmpty { unknownAuthor },
                option.noteCount
            ),
            selected = option.book.id == state.selectedBookId
        )
    }
    val chapterPickerOptions = state.chapters.map { chapter ->
        ToolboxPickerOption(
            id = chapter.chapterIndex.toString(),
            title = chapter.title,
            subtitle = stringResource(R.string.toolbox_ctx_count_only, chapter.count),
            selected = chapter.chapterIndex == state.selectedChapterIndex
        )
    }

    Box(modifier = modifier.fillMaxSize().background(colors.groupedBackground)) {
        Column(Modifier.fillMaxSize()) {
            ToolboxTopBar(onBack = onFinish)
            when {
                state.isLoading -> ToolboxLoading(modifier = Modifier.weight(1f))
                !state.hasBooks -> ToolboxEmptyLibrary(modifier = Modifier.fillMaxWidth().weight(1f))
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(bottom = 20.dp)
                    ) {
                        item(key = "intro") { ToolboxIntro() }
                        item(key = "section-context") {
                            ToolboxSectionTitle(stringResource(R.string.toolbox_ai_context_section))
                        }
                        item(key = "context-card") {
                            ToolboxContextCard(
                                state = state,
                                onBookClick = { showBookPicker = true },
                                onScopeSelect = viewModel::selectScope,
                                onChapterClick = { showChapterPicker = true }
                            )
                        }
                        if (state.scope == AiContextScope.SELECTION && state.entries.isNotEmpty()) {
                            item(key = "section-entries") {
                                ToolboxSectionTitle(stringResource(R.string.toolbox_ctx_entries_title))
                            }
                            item(key = "entries-card") {
                                ToolboxEntriesCard(
                                    state = state,
                                    onToggle = viewModel::toggleNote,
                                    onSelectAll = viewModel::selectAllNotes,
                                    onClear = viewModel::clearNoteSelection
                                )
                            }
                        }
                        item(key = "section-preview") {
                            ToolboxSectionTitle(stringResource(R.string.toolbox_ctx_preview_title))
                        }
                        item(key = "preview-card") { ToolboxPreviewCard(state = state) }
                        item(key = "footer") { ToolboxFooter() }
                    }
                    ToolboxCopyBar(
                        copied = copied,
                        canCopy = state.canCopy,
                        onCopy = onCopy
                    )
                }
            }
        }

        if (showBookPicker) {
            ToolboxPickerSheet(
                title = stringResource(R.string.toolbox_ctx_book_picker_title),
                options = bookPickerOptions,
                emptyText = stringResource(R.string.toolbox_ctx_picker_empty),
                onSelect = { id ->
                    showBookPicker = false
                    viewModel.selectBook(id)
                },
                onDismiss = { showBookPicker = false }
            )
        }
        if (showChapterPicker) {
            ToolboxPickerSheet(
                title = stringResource(R.string.toolbox_ctx_chapter_picker_title),
                options = chapterPickerOptions,
                emptyText = stringResource(R.string.toolbox_ctx_picker_empty),
                onSelect = { id ->
                    showChapterPicker = false
                    id.toIntOrNull()?.let(viewModel::selectChapter)
                },
                onDismiss = { showChapterPicker = false }
            )
        }
    }
}

@Composable
private fun ToolboxTopBar(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolboxRoundButton(
            icon = AppIcons.CaretLeft,
            contentDescription = stringResource(R.string.back),
            onClick = onBack
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.toolbox_title),
            color = colors.textPrimary,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ToolboxRoundButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(44.dp)
            .shelfPress(interactionSource = interactionSource, pressedScale = 0.97f, label = "toolboxRoundButton")
            .clip(CircleShape)
            .background(colors.card)
            .border(0.5.dp, colors.separator, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
            tint = colors.textPrimary
        )
    }
}

@Composable
private fun ToolboxLoading(modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MochiActivityIndicator(size = 26.dp, color = colors.textSecondary)
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.toolbox_ctx_loading),
                color = colors.textSecondary,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun ToolboxIntro(modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Text(
            text = stringResource(R.string.toolbox_ai_context_description),
            color = colors.textSecondary,
            fontSize = AppType.Footnote,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.toolbox_local_only_note),
            color = colors.textSecondary,
            fontSize = AppType.Footnote,
            lineHeight = 19.sp
        )
    }
}

@Composable
private fun ToolboxContextCard(
    state: ToolboxUiState,
    onBookClick: () -> Unit,
    onScopeSelect: (AiContextScope) -> Unit,
    onChapterClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ToolboxCard(modifier = modifier) {
        ToolboxRow(
            title = stringResource(R.string.toolbox_ctx_book_label),
            subtitle = state.selectedBookTitle,
            showChevron = true,
            onClick = onBookClick
        )
        ToolboxDivider()
        ToolboxRow(
            title = stringResource(R.string.toolbox_ctx_author_label),
            subtitle = state.selectedBookAuthor
        )
        ToolboxDivider()
        ToolboxScopeRow(
            scope = state.scope,
            enabled = state.entries.isNotEmpty(),
            onScopeSelect = onScopeSelect
        )
        if (state.scope == AiContextScope.CHAPTER) {
            ToolboxDivider()
            ToolboxRow(
                title = stringResource(R.string.toolbox_ctx_chapter_label),
                subtitle = state.selectedChapterTitle.ifEmpty {
                    stringResource(R.string.toolbox_ctx_chapter_empty)
                },
                showChevron = true,
                onClick = onChapterClick
            )
        }
    }
}

@Composable
private fun ToolboxScopeRow(
    scope: AiContextScope,
    enabled: Boolean,
    onScopeSelect: (AiContextScope) -> Unit,
    modifier: Modifier = Modifier
) {
    val behavior = remember { MochiSegmentedDefaults.behavior(height = 44.dp) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ToolboxRowHorizontalPadding, vertical = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.toolbox_ctx_scope_label),
            fontSize = AppType.Headline,
            color = ShufangTheme.colors.textPrimary
        )
        Spacer(Modifier.height(10.dp))
        MochiSegmentedControl(
            selectedIndex = scope.ordinal,
            onSelect = { index ->
                onScopeSelect(AiContextScope.entries.getOrElse(index) { AiContextScope.BOOK })
            },
            items = persistentListOf(
                stringResource(R.string.toolbox_ctx_scope_book),
                stringResource(R.string.toolbox_ctx_scope_chapter),
                stringResource(R.string.toolbox_ctx_scope_selection)
            ),
            enabled = enabled,
            behavior = behavior,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ToolboxEntriesCard(
    state: ToolboxUiState,
    onToggle: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    ToolboxCard(modifier = modifier) {
        ToolboxSelectionToolbar(
            selectedCount = state.selectedNoteIds.size,
            totalCount = state.entries.size,
            onSelectAll = onSelectAll,
            onClear = onClear
        )
        state.entries.forEach { item ->
            ToolboxDivider()
            ToolboxSelectableNoteRow(
                item = item,
                checked = item.note.id in state.selectedNoteIds,
                onToggle = { onToggle(item.note.id) }
            )
        }
    }
}

@Composable
private fun ToolboxSelectionToolbar(
    selectedCount: Int,
    totalCount: Int,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canSelectAll = selectedCount < totalCount
    val canClear = selectedCount > 0
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = ToolboxRowHorizontalPadding, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.toolbox_ctx_selection_count, selectedCount, totalCount),
            fontSize = AppType.Footnote,
            color = ShufangTheme.colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        MochiButton(
            onClick = onSelectAll,
            enabled = canSelectAll,
            style = MochiButtonStyle.Text,
            minHeight = 44.dp,
            contentPadding = PaddingValues(horizontal = 10.dp)
        ) {
            Text(
                text = stringResource(R.string.toolbox_ctx_select_all),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (canSelectAll) ShufangTheme.colors.textPrimary else ShufangTheme.colors.textSecondary
            )
        }
        MochiButton(
            onClick = onClear,
            enabled = canClear,
            style = MochiButtonStyle.Text,
            minHeight = 44.dp,
            contentPadding = PaddingValues(horizontal = 10.dp)
        ) {
            Text(
                text = stringResource(R.string.toolbox_ctx_clear_selection),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (canClear) ShufangTheme.colors.textPrimary else ShufangTheme.colors.textSecondary
            )
        }
    }
}

@Composable
private fun ToolboxSelectableNoteRow(
    item: ToolboxNoteItem,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val excerpt = item.note.selectedText.trim().replace(Regex("\\s+"), " ").ifEmpty {
        stringResource(R.string.toolbox_ctx_empty_excerpt)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .lumiRowClickable(role = Role.Checkbox, onClick = onToggle)
            .padding(horizontal = ToolboxRowHorizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = excerpt,
                fontSize = AppType.Subhead,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = item.kindLabel,
                    fontSize = AppType.Footnote,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary,
                    maxLines = 1
                )
                Text(
                    text = item.chapterTitle,
                    fontSize = AppType.Footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        MochiCheckbox(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ToolboxPreviewCard(state: ToolboxUiState, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    val emptyMessage = when {
        state.entries.isEmpty() -> stringResource(R.string.toolbox_ctx_preview_empty_book)
        state.scope == AiContextScope.CHAPTER && state.copyCount == 0 ->
            stringResource(R.string.toolbox_ctx_preview_empty_chapter)
        state.scope == AiContextScope.SELECTION && state.copyCount == 0 ->
            stringResource(R.string.toolbox_ctx_preview_empty_selection)
        else -> stringResource(R.string.toolbox_ctx_preview_empty_book)
    }
    ToolboxCard(modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(ToolboxRowHorizontalPadding)) {
            if (state.canCopy) {
                Text(
                    text = stringResource(
                        R.string.toolbox_ctx_preview_meta,
                        state.copyCount,
                        state.previewMarkdown.length
                    ),
                    fontSize = AppType.Footnote,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = TOOLBOX_PREVIEW_MAX_HEIGHT.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    SelectionContainer {
                        Text(
                            text = state.previewMarkdown,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = colors.textPrimary
                        )
                    }
                }
            } else {
                Text(
                    text = emptyMessage,
                    fontSize = AppType.Footnote,
                    lineHeight = 19.sp,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun ToolboxFooter(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.toolbox_ctx_footer),
        color = ShufangTheme.colors.textSecondary,
        fontSize = AppType.Footnote,
        lineHeight = 18.sp,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    )
}

@Composable
private fun ToolboxEmptyLibrary(modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Column(
        modifier = modifier.padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 88.dp, height = 116.dp)
                .clip(ToolboxShape)
                .background(colors.card)
                .border(ToolboxHairlineWidth, colors.separator, ToolboxShape),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(
                imageVector = AppIcons.BookOpen,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
                tint = colors.textSecondary
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.toolbox_ctx_book_empty_title),
            color = colors.textPrimary,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.toolbox_ctx_book_empty_hint),
            color = colors.textSecondary,
            fontSize = AppType.Footnote,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ToolboxCopyBar(
    copied: Boolean,
    canCopy: Boolean,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val filledColors = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
    val contentColor = if (canCopy) filledColors.content else filledColors.disabledContent
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.groupedBackground)
            .navigationBarsPadding()
            .padding(horizontal = ToolboxPageMargin, vertical = 10.dp)
    ) {
        MochiButton(
            onClick = onCopy,
            enabled = canCopy,
            style = MochiButtonStyle.Filled,
            colors = filledColors,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            minHeight = 50.dp
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                ControlIcon(
                    imageVector = if (copied) AppIcons.Check else AppIcons.FileText,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = contentColor
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (copied) R.string.toolbox_ctx_copied else R.string.toolbox_ctx_copy
                    ),
                    color = contentColor,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ToolboxPickerSheet(
    title: String,
    options: List<ToolboxPickerOption>,
    emptyText: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(sheetState) { sheetState.show() }
    MochiSheet(
        state = sheetState,
        modifier = modifier,
        onDismiss = onDismiss,
        color = colors.groupedBackground,
        grabber = true
    ) {
        MochiSheetHeader(
            title = title,
            navigationIcon = {
                MochiBarIconButton(
                    onClick = onDismiss,
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    ControlIcon(
                        imageVector = AppIcons.X,
                        contentDescription = stringResource(R.string.close),
                        modifier = Modifier.size(18.dp),
                        tint = colors.textPrimary
                    )
                }
            }
        )
        if (options.isEmpty()) {
            Text(
                text = emptyText,
                color = colors.textSecondary,
                fontSize = 14.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp)
            )
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = ToolboxPageMargin)
                    .padding(top = 8.dp, bottom = 24.dp)
            ) {
                ToolboxCard(horizontalPadding = 0.dp) {
                    options.forEachIndexed { index, option ->
                        if (index > 0) ToolboxDivider()
                        ToolboxPickerRow(
                            option = option,
                            onClick = {
                                sheetState.hide()
                                onSelect(option.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolboxPickerRow(
    option: ToolboxPickerOption,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .lumiRowClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = ToolboxRowHorizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = option.title,
                fontSize = AppType.Body,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (option.subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = option.subtitle,
                    fontSize = AppType.Footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (option.selected) {
            Spacer(Modifier.width(8.dp))
            ControlIcon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.textPrimary
            )
        }
    }
}

@Composable
private fun ToolboxCard(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = ToolboxPageMargin,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = ShufangTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .clip(ToolboxShape)
            .background(colors.card, ToolboxShape),
        content = content
    )
}

@Composable
private fun ToolboxSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.padding(
            start = ToolboxPageMargin + ToolboxRowHorizontalPadding,
            end = ToolboxPageMargin + ToolboxRowHorizontalPadding,
            top = 16.dp,
            bottom = 8.dp
        ),
        fontSize = AppType.Footnote,
        fontWeight = FontWeight.Medium,
        color = ShufangTheme.colors.textSecondary
    )
}

@Composable
private fun ToolboxDivider(modifier: Modifier = Modifier, startInset: Dp = ToolboxRowHorizontalPadding) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startInset)
            .height(ToolboxHairlineWidth)
            .background(ShufangTheme.colors.separator)
    )
}

@Composable
private fun ToolboxRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val colors = ShufangTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ToolboxRowMinHeight)
            .then(
                if (onClick != null) {
                    Modifier.lumiRowClickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = ToolboxRowHorizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = AppType.Headline,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = AppType.Footnote,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (showChevron) {
            Spacer(Modifier.width(4.dp))
            ControlIcon(
                imageVector = directionalIcon(AppIcons.CaretRight, AppIcons.CaretLeft),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.textSecondary
            )
        }
    }
}

private fun copyToClipboard(context: Context, clipLabel: String, text: String): Boolean {
    return runCatching {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (manager == null) {
            false
        } else {
            manager.setPrimaryClip(ClipData.newPlainText(clipLabel, text))
            true
        }
    }.getOrDefault(false)
}
