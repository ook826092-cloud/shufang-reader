@file:Suppress(
    "FunctionNaming",
    "MagicNumber",
    "LongMethod",
    "LongParameterList",
    "TooManyFunctions",
    "MaxLineLength",
    "UnusedParameter"
)

package app.shufang.reader.ui.toread

// Created by 随身书房 (2026-12-22): M3 接线 —— 极简纯冷白 / 纯黑「待读清单」页。
// 纯冷灰画布 + 0.5dp 左缩进细线 + 44dp 热区 + 0.97f 克制按压；零卡片、零脏阴影、零裸 M3 控件。
// 点书 1 击进阅读；行尾「移出待读」复用已落库的 wantToReadAt，图标与空态清晰克制。

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.ui.bookshelf.ShelfHairline
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.CollapsingPageScaffold
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import coil3.compose.AsyncImage
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.shape.MochiRoundedRectangle

private val ToReadHorizontalPadding = 20.dp
private val ToReadCoverWidth = 44.dp
private val ToReadCoverHeight = 60.dp
private val ToReadCoverGap = 14.dp
private val ToReadCoverShape = MochiRoundedRectangle(4.dp)
private val ToReadRowMinHeight = 84.dp
private val ToReadHairlineInset = ToReadHorizontalPadding + ToReadCoverWidth + ToReadCoverGap

@Composable
internal fun ToReadScreen(
    onBack: () -> Unit,
    onOpenBook: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ToReadViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val resources = LocalResources.current
    LaunchedEffect(state.messageRes) {
        state.messageRes?.let { messageRes ->
            AppToastBus.show(resources.getString(messageRes))
            viewModel.clearMessage()
        }
    }
    ToReadContent(
        state = state,
        onBack = onBack,
        onOpenBook = onOpenBook,
        onRemove = viewModel::remove,
        modifier = modifier
    )
}

@Composable
internal fun ToReadContent(
    state: ToReadUiState,
    onBack: () -> Unit,
    onOpenBook: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    CollapsingPageScaffold(
        title = stringResource(R.string.section_to_read),
        onBack = onBack,
        modifier = modifier
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
        ) {
            if (state.isLoading) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MochiActivityIndicator(size = 28.dp, color = AppColors.Accent)
                    }
                }
            } else if (state.books.isEmpty()) {
                item(key = "empty") {
                    ToReadEmptyState()
                }
            } else {
                items(state.books, key = { book -> book.id }) { book ->
                    ToReadBookRow(
                        book = book,
                        removing = book.id in state.removingIds,
                        onOpen = { onOpenBook(book.id) },
                        onRemove = { onRemove(book.id) }
                    )
                    ShelfHairline(startInset = ToReadHairlineInset, color = AppColors.Divider)
                }
            }
        }
    }
}

@Composable
private fun ToReadBookRow(
    book: Book,
    removing: Boolean,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val openLabel = stringResource(R.string.to_read_open_book)
    val coverPath = book.coverPath?.takeIf { it.isNotBlank() }
    val author = book.author.trim()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ToReadRowMinHeight)
            .shelfPress(interactionSource, pressedScale = 0.985f, label = "toReadBookRow")
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = openLabel,
                onClick = onOpen
            )
            .padding(horizontal = ToReadHorizontalPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ToReadCoverGap)
    ) {
        Box(
            modifier = Modifier
                .size(width = ToReadCoverWidth, height = ToReadCoverHeight)
                .clip(ToReadCoverShape)
                .background(AppColors.BgGray),
            contentAlignment = Alignment.Center
        ) {
            if (coverPath != null) {
                AsyncImage(
                    model = coverPath,
                    contentDescription = stringResource(R.string.cover_content_description, book.title),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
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
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = book.title,
                color = AppColors.TextPrimary,
                fontSize = AppType.Body,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (author.isNotEmpty()) {
                Text(
                    text = author,
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Footnote,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        MochiButton(
            onClick = onRemove,
            enabled = !removing,
            style = MochiButtonStyle.Tonal,
            modifier = Modifier.semantics(mergeDescendants = true) {},
            minHeight = 44.dp,
            contentPadding = PaddingValues(horizontal = 12.dp)
        ) {
            Text(
                text = stringResource(
                    if (removing) R.string.to_read_removing else R.string.book_remove_want_to_read
                ),
                color = AppColors.TextPrimary,
                fontSize = AppType.Footnote
            )
        }
    }
}

@Composable
private fun ToReadEmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ControlIcon(
            imageVector = AppIcons.ListBullets,
            contentDescription = null,
            tint = AppColors.TextSecondary,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = stringResource(R.string.to_read_empty_title),
            color = AppColors.TextPrimary,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.to_read_empty_hint),
            color = AppColors.TextSecondary,
            fontSize = AppType.BodySmall,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )
    }
}
