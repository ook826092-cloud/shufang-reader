@file:Suppress("FunctionNaming", "MagicNumber", "MaxLineLength", "UnusedParameter")

package app.shufang.reader.ui.privacy

import app.shufang.reader.ui.components.AppToastBus

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.ui.components.CollapsingPageScaffold
import app.shufang.reader.ui.components.GroupedCard
import app.shufang.reader.ui.settings.DetailActivity
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppType
import kotlin.math.roundToInt
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle

internal fun openArchivedBooks(context: Context) {
    context.startActivity(DetailActivity.createIntent(context, "archived_books"))
}

@Composable
internal fun ArchivedBooksRoute(onBack: () -> Unit, viewModel: ArchivedBooksViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current; val resources = androidx.compose.ui.platform.LocalResources.current
    LaunchedEffect(state.messageRes) {
        state.messageRes?.let { AppToastBus.show(resources.getString(it)); viewModel.clearMessage() }
    }
    ArchivedBooksContent(state, onBack, viewModel::restore, viewModel::reload)
}

@Composable
internal fun ArchivedBooksContent(
    state: ArchivedBooksUiState,
    onBack: () -> Unit,
    onRestore: (String) -> Unit,
    onRetry: () -> Unit
) {
    CollapsingPageScaffold(title = stringResource(R.string.archived_books_title), onBack = onBack) {
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(stringResource(R.string.archive_summary), Modifier.padding(horizontal = 28.dp),
                    color = AppColors.TextSecondary, fontSize = AppType.BodySmall)
            }
            if (state.isLoading) item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    MochiActivityIndicator(size = 28.dp, color = AppColors.Accent)
                }
            }
            state.errorRes?.let { error -> item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
                    Text(stringResource(error), color = AppColors.Destructive)
                    if (error == R.string.archive_load_failed) {
                        MochiButton(
                            onClick = onRetry,
                            style = MochiButtonStyle.Text,
                            colors = MochiButtonDefaults.colors(MochiButtonStyle.Text).copy(content = AppColors.Accent),
                            modifier = Modifier.semantics(mergeDescendants = true) {},
                            minHeight = 44.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.archive_retry),
                                color = AppColors.Accent,
                                fontSize = AppType.BodySmall
                            )
                        }
                    }
                }
            } }
            if (!state.isLoading && state.books.isEmpty() && state.errorRes == null) item {
                Text(stringResource(R.string.archive_empty), Modifier.fillMaxWidth().padding(28.dp),
                    color = AppColors.TextSecondary, fontSize = AppType.Body)
            }
            items(state.books, key = { it.id }) { book ->
                ArchivedBookRow(book, book.id in state.restoringIds) { onRestore(book.id) }
            }
        }
    }
}

@Composable
private fun ArchivedBookRow(book: Book, restoring: Boolean, onRestore: () -> Unit) {
    GroupedCard {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp, 66.dp).clip(AppRoundedCornerShape(6.dp)).background(AppColors.PageBg)) {
                AsyncImage(model = book.coverPath, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(book.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = AppColors.TextPrimary, fontSize = AppType.Body)
                Text(book.author, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = AppColors.TextSecondary, fontSize = AppType.Caption)
                val progress = book.readingProgress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                Text("${(progress * 100).roundToInt()}%", color = AppColors.TextSecondary, fontSize = AppType.Caption)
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
                    fontSize = AppType.BodySmall
                )
            }
        }
    }
}
