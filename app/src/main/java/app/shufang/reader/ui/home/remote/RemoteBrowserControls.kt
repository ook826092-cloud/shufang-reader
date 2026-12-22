package app.shufang.reader.ui.home.remote

import app.shufang.reader.ui.icons.ControlIcon

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.components.LiquidGlassButton
import app.shufang.reader.ui.components.LiquidGlassIconButton
import app.shufang.reader.ui.components.LiquidGlassSurface
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.components.AppDropdownMenu
import app.shufang.reader.ui.components.AppDropdownMenuItem

/** DEFAULT keeps the catalog's own order, which OPDS servers often curate (newest, popular). */
enum class RemoteSortMode { DEFAULT, NAME, SIZE, TIME, FORMAT }

@Composable
private fun sortLabel(mode: RemoteSortMode): String = stringResource(
    when (mode) {
        RemoteSortMode.DEFAULT -> R.string.import_sort_default
        RemoteSortMode.NAME -> R.string.folder_books_sort_name
        RemoteSortMode.SIZE -> R.string.folder_books_sort_size
        RemoteSortMode.TIME -> R.string.folder_books_sort_time
        RemoteSortMode.FORMAT -> R.string.folder_books_sort_format
    }
)

/** Sort menu with the same glass menu / dropdown fallback as the folder books page. */
@Composable
internal fun RemoteSortButton(
    mode: RemoteSortMode,
    ascending: Boolean,
    onModeChange: (RemoteSortMode) -> Unit,
    onAscendingChange: (Boolean) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val labels = RemoteSortMode.entries.associateWith { sortLabel(it) }
    val ascendingLabel = stringResource(R.string.folder_books_sort_ascending)
    val descendingLabel = stringResource(R.string.folder_books_sort_descending)
    val directional = mode != RemoteSortMode.DEFAULT
    val options: List<Triple<String, Boolean, () -> Unit>> = RemoteSortMode.entries.map { option ->
        Triple(labels.getValue(option), option == mode) { onModeChange(option) }
    } + if (directional) {
        listOf(
            Triple(ascendingLabel, ascending) { onAscendingChange(true) },
            Triple(descendingLabel, !ascending) { onAscendingChange(false) }
        )
    } else {
        emptyList()
    }

    AppDropdownMenu(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        width = 208.dp,
        anchor = {
            LiquidGlassIconButton(
                imageVector = AppIcons.SortAscending,
                contentDescription = stringResource(R.string.import_sort),
                onClick = { expanded = !expanded },
                size = 44.dp,
                iconSize = 20.dp,
                contentColor = if (mode == RemoteSortMode.DEFAULT) AppColors.TextPrimary else AppColors.Accent,
                normalContainerColor = AppColors.BgGray,
                liquidContainerColor = AppColors.CardBg,
                liquidScrimColor = AppColors.CardBg.copy(alpha = 0.58f),
                modifier = Modifier
            )
        }
    ) {
        options.forEach { (label, selected, action) ->
            AppDropdownMenuItem(
                selected = selected,
                text = {
                    Text(label, color = if (selected) AppColors.Accent else AppColors.TextPrimary, fontSize = AppType.BodySmall)
                },
                onClick = {
                    expanded = false
                    action()
                }
            )
        }
    }
}

internal fun sortRemoteBooks(
    books: List<app.shufang.reader.data.remote.RemoteBookItem>,
    mode: RemoteSortMode,
    ascending: Boolean
): List<app.shufang.reader.data.remote.RemoteBookItem> {
    if (mode == RemoteSortMode.DEFAULT) return books
    val comparator: Comparator<app.shufang.reader.data.remote.RemoteBookItem> = when (mode) {
        RemoteSortMode.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        RemoteSortMode.SIZE -> compareBy { it.preferredFormat?.sizeBytes ?: 0L }
        RemoteSortMode.TIME -> compareBy<app.shufang.reader.data.remote.RemoteBookItem> { it.lastModified }
            .thenBy { it.published.orEmpty() }
        RemoteSortMode.FORMAT -> compareBy { it.preferredFormat?.extension.orEmpty() }
        RemoteSortMode.DEFAULT -> error("unreachable")
    }
    val sorted = books.sortedWith(comparator.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    return if (ascending) sorted else sorted.reversed()
}
