@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M3 第一枪 —— 元数据修复面板换装 MochiSheet：
// 顶圆底方 + 居中标题 + 44dp 圆钮关闭 + 纯白通底 0.5dp 左缩进细线 + MochiButton，
// 零 Material3 Checkbox / CircularProgressIndicator / ModalBottomSheet。

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.ui.home.BookMetadataRepairResult
import app.shufang.reader.ui.home.BookMetadataSuggestion
import app.shufang.reader.ui.home.HomeViewModel
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState

@Composable
internal fun BookMetadataRepairSheet(
    bookIds: Set<String>,
    viewModel: HomeViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var suggestions by remember(bookIds) { mutableStateOf<List<BookMetadataSuggestion>?>(null) }
    var checkedIds by remember(bookIds) { mutableStateOf(emptySet<String>()) }
    var previewFailed by remember(bookIds) { mutableStateOf(false) }
    var applying by remember(bookIds) { mutableStateOf(false) }
    var result by remember(bookIds) { mutableStateOf<BookMetadataRepairResult?>(null) }
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(sheetState) { sheetState.show() }
    LaunchedEffect(bookIds) {
        try {
            val preview = viewModel.previewBookMetadataRepairs(bookIds)
            checkedIds = preview.mapTo(mutableSetOf()) { it.book.id }
            suggestions = preview
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("BookMetadataRepair", "Unable to load preview", error)
            previewFailed = true
        }
    }

    val preview = suggestions
    val applied = result
    val canApply = applied == null && !preview.isNullOrEmpty() && !applying
    MochiSheet(
        state = sheetState,
        onDismiss = { if (!applying) onDismiss() },
        color = AppColors.CardBg,
        grabber = true
    ) {
        MochiSheetHeader(
            title = stringResource(R.string.book_metadata_repair_title),
            navigationIcon = {
                MochiBarIconButton(
                    onClick = { if (!applying) onDismiss() },
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    ControlIcon(
                        imageVector = AppIcons.X,
                        contentDescription = stringResource(R.string.close),
                        modifier = Modifier.size(18.dp),
                        tint = AppColors.TextPrimary
                    )
                }
            }
        )
        MochiSheetContent(modifier = Modifier.imePadding()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    applied != null -> {
                        MetadataRepairMessage(stringResource(R.string.book_metadata_repair_updated, applied.updated))
                        if (applied.skipped > 0) {
                            MetadataRepairMessage(stringResource(R.string.book_metadata_repair_changed, applied.skipped))
                        }
                        if (applied.failed > 0) {
                            MetadataRepairMessage(stringResource(R.string.book_metadata_repair_failed, applied.failed))
                        }
                    }
                    previewFailed -> MetadataRepairMessage(stringResource(R.string.book_metadata_repair_preview_error))
                    preview == null || applying -> Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MochiActivityIndicator()
                    }
                    preview.isEmpty() -> MetadataRepairMessage(stringResource(R.string.book_metadata_repair_empty))
                    else -> {
                        if (bookIds.size > preview.size) {
                            MetadataRepairMessage(
                                stringResource(R.string.book_metadata_repair_no_suggestion, bookIds.size - preview.size)
                            )
                        }
                        Column(Modifier.fillMaxWidth()) {
                            preview.forEachIndexed { index, suggestion ->
                                if (index > 0) ShelfHairline(startInset = 52.dp)
                                val id = suggestion.book.id
                                MetadataSuggestionRow(suggestion, checked = id in checkedIds) { checked ->
                                    checkedIds = if (checked) checkedIds + id else checkedIds - id
                                }
                            }
                        }
                    }
                }
                if (!applying) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MochiButton(
                            onClick = onDismiss,
                            style = MochiButtonStyle.Tonal,
                            modifier = Modifier.weight(1f),
                            minHeight = 50.dp
                        ) {
                            Text(
                                text = stringResource(
                                    if (applied != null || preview?.isEmpty() == true) R.string.done else R.string.cancel
                                ),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (canApply) {
                            MochiButton(
                                onClick = {
                                    applying = true
                                    val selected = preview.filter { it.book.id in checkedIds }
                                    scope.launch {
                                        try {
                                            result = viewModel.applyBookMetadataRepairs(selected)
                                        } finally {
                                            applying = false
                                        }
                                    }
                                },
                                enabled = checkedIds.isNotEmpty(),
                                style = MochiButtonStyle.Filled,
                                modifier = Modifier.weight(1f),
                                minHeight = 50.dp
                            ) {
                                Text(
                                    text = stringResource(R.string.book_metadata_repair_apply, checkedIds.size),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetadataSuggestionRow(
    suggestion: BookMetadataSuggestion,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onClick = { onCheckedChange(!checked) }
            )
            .shelfPress(interactionSource, pressedScale = 0.985f, label = "metadataSuggestionRow")
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (checked) AppColors.Accent else Color.Transparent, CircleShape)
                .border(1.5.dp, if (checked) AppColors.Accent else AppColors.TextSecondary.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                ControlIcon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = Color.White
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = suggestion.fileName,
                color = AppColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            if (suggestion.title != suggestion.book.title) {
                MetadataRepairMessage(
                    stringResource(
                        R.string.book_metadata_repair_field_change,
                        stringResource(R.string.book_title_label),
                        suggestion.book.title.ifBlank { "—" },
                        suggestion.title
                    )
                )
            }
            if (suggestion.author != suggestion.book.author) {
                MetadataRepairMessage(
                    stringResource(
                        R.string.book_metadata_repair_field_change,
                        stringResource(R.string.book_author_label),
                        suggestion.book.author.ifBlank { "—" },
                        suggestion.author
                    )
                )
            }
        }
    }
}

@Composable
private fun MetadataRepairMessage(text: String) {
    Text(text = text, color = AppColors.TextSecondary, fontSize = 14.sp, lineHeight = 19.sp)
}
