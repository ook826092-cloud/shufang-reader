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

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.CollapsingPageScaffold
import app.shufang.reader.ui.components.LocalCollapsingPageBottomInset
import app.shufang.reader.ui.components.LocalCollapsingPageTopInset
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.settings.DetailActivity
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import kotlin.math.roundToInt
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListDivider
import ui.feice.mochi.shape.MochiRoundedRectangle

private val ArchivedPageMargin = 16.dp
private val ArchivedRowHorizontalPadding = 16.dp
private val ArchivedRowVerticalPadding = 12.dp
private val ArchivedCoverWidth = 44.dp
private val ArchivedCoverHeight = 60.dp
private val ArchivedRowGap = 12.dp
private val ArchivedRowDividerInset =
    ArchivedRowHorizontalPadding + ArchivedCoverWidth + ArchivedRowGap
private val ArchivedRowMinHeight = 84.dp
private val ArchivedCoverShape = MochiRoundedRectangle(6.dp)

internal fun openArchivedBooks(context: Context) {
    context.startActivity(DetailActivity.createIntent(context, "archived_books"))
}

@Composable
internal fun ArchivedBooksRoute(onBack: () -> Unit, viewModel: ArchivedBooksViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val resources = LocalResources.current
    LaunchedEffect(state.messageRes) {
        state.messageRes?.let { AppToastBus.show(resources.getString(it)); viewModel.clearMessage() }
    }
    ArchivedBooksContent(state, onBack, viewModel::restore, viewModel::reload)
}

/**
 * 已归档图书页：纯冷灰画布 + mochi-compose 分组白卡，0.5dp 左缩进细线由 MochiListCard 自动绘制。
 * 恢复按钮保持 44dp 热区与按压反馈。
 */
@Composable
internal fun ArchivedBooksContent(
    state: ArchivedBooksUiState,
    onBack: () -> Unit,
    onRestore: (String) -> Unit,
    onRetry: () -> Unit
) {
    val errorRes = state.errorRes
    CollapsingPageScaffold(
        title = stringResource(R.string.archived_books_title),
        onBack = onBack,
        drawContentBehindHeader = true
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = ArchivedPageMargin,
                end = ArchivedPageMargin,
                top = LocalCollapsingPageTopInset.current + 8.dp,
                bottom = LocalCollapsingPageBottomInset.current + 24.dp
            )
        ) {
            when {
                state.isLoading -> item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MochiActivityIndicator(size = 28.dp, color = AppColors.TextSecondary)
                    }
                }
                errorRes != null -> item(key = "error") {
                    val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
                    MochiListSection(
                        footer = stringResource(R.string.archive_summary),
                        colors = listColors
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .mochiListDivider(inset = ArchivedRowHorizontalPadding)
                                .padding(horizontal = ArchivedRowHorizontalPadding, vertical = 16.dp)
                        ) {
                            Text(
                                text = stringResource(errorRes),
                                color = AppColors.TextSecondary,
                                fontSize = AppType.BodySmall
                            )
                            if (errorRes == R.string.archive_load_failed) {
                                MochiButton(
                                    onClick = onRetry,
                                    style = MochiButtonStyle.Text,
                                    colors = MochiButtonDefaults.colors(MochiButtonStyle.Text).copy(
                                        content = AppColors.Accent,
                                        disabledContent = AppColors.TextSecondary
                                    ),
                                    modifier = Modifier.semantics(mergeDescendants = true) {},
                                    minHeight = 44.dp,
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.archive_retry),
                                        color = AppColors.Accent,
                                        fontSize = AppType.BodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
                state.books.isEmpty() -> item(key = "empty") {
                    MochiEmptyState(
                        title = stringResource(R.string.archive_empty),
                        message = stringResource(R.string.archive_summary),
                        icon = {
                            ControlIcon(
                                imageVector = AppIcons.Archive,
                                contentDescription = null,
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(40.dp)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ArchivedPageMargin, vertical = 24.dp)
                    )
                }
                else -> item(key = "books") {
                    val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
                    MochiListSection(
                        footer = stringResource(R.string.archive_summary),
                        colors = listColors
                    ) {
                        state.books.forEach { book ->
                            ArchivedBookRow(
                                book = book,
                                restoring = book.id in state.restoringIds,
                                onRestore = { onRestore(book.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivedBookRow(
    book: Book,
    restoring: Boolean,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = book.readingProgress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .mochiListDivider(inset = ArchivedRowDividerInset)
            .heightIn(min = ArchivedRowMinHeight)
            .padding(horizontal = ArchivedRowHorizontalPadding, vertical = ArchivedRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArchivedRowGap)
    ) {
        Box(
            modifier = Modifier
                .size(ArchivedCoverWidth, ArchivedCoverHeight)
                .clip(ArchivedCoverShape)
                .background(AppColors.BgGray),
            contentAlignment = Alignment.Center
        ) {
            if (book.coverPath != null) {
                AsyncImage(
                    model = book.coverPath,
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
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = AppColors.TextPrimary,
                fontSize = AppType.Body,
                fontWeight = FontWeight.Medium
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (book.author.isNotBlank()) {
                    Text(
                        text = book.author,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Footnote,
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
        MochiButton(
            onClick = onRestore,
            enabled = !restoring,
            style = MochiButtonStyle.Tonal,
            modifier = Modifier.semantics(mergeDescendants = true) {},
            minHeight = 44.dp,
            contentPadding = PaddingValues(horizontal = 14.dp)
        ) {
            Text(
                text = stringResource(if (restoring) R.string.archive_restoring else R.string.restore_book),
                color = if (restoring) AppColors.TextSecondary else AppColors.TextPrimary,
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}
