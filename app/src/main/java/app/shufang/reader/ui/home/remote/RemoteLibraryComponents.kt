@file:Suppress("FunctionNaming", "MagicNumber", "MaxLineLength", "UnusedParameter")

package app.shufang.reader.ui.home.remote

import app.shufang.reader.ui.icons.ControlIcon

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.imageLoader
import app.shufang.reader.R
import app.shufang.reader.data.remote.RemoteBookFiles
import app.shufang.reader.data.remote.RemoteDownloadState
import app.shufang.reader.data.remote.RemoteErrorKind
import app.shufang.reader.ui.home.ImportDestinationContainer
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle

/** Authenticated cover loader for the library being browsed; null falls back to Coil's default. */
val LocalRemoteImageLoader = androidx.compose.runtime.staticCompositionLocalOf<coil3.ImageLoader?> { null }

@StringRes
fun RemoteErrorKind.messageRes(): Int = when (this) {
    RemoteErrorKind.AUTH -> R.string.remote_error_auth
    RemoteErrorKind.FORBIDDEN -> R.string.remote_error_forbidden
    RemoteErrorKind.NOT_FOUND -> R.string.remote_error_not_found
    RemoteErrorKind.SERVER -> R.string.remote_error_server
    RemoteErrorKind.NETWORK -> R.string.remote_error_network
    RemoteErrorKind.TIMEOUT -> R.string.remote_error_timeout
    RemoteErrorKind.TLS -> R.string.remote_error_tls
    RemoteErrorKind.INVALID_URL -> R.string.remote_error_invalid_url
    RemoteErrorKind.NOT_A_CATALOG -> R.string.remote_error_not_catalog
    RemoteErrorKind.OPDS2_UNSUPPORTED -> R.string.remote_error_opds2
    RemoteErrorKind.TOO_LARGE -> R.string.remote_error_too_large
    RemoteErrorKind.NO_SPACE -> R.string.remote_error_no_space
    RemoteErrorKind.LOCAL_NETWORK_PERMISSION -> R.string.remote_error_local_network
    RemoteErrorKind.UNSUPPORTED_FORMAT -> R.string.remote_error_unsupported_format
    RemoteErrorKind.INVALID_FILE -> R.string.remote_error_invalid_file
    RemoteErrorKind.DESTINATION_UNAVAILABLE -> R.string.remote_error_destination
    RemoteErrorKind.REPORTED_BLOCKED -> R.string.remote_error_reported_blocked
    RemoteErrorKind.UNKNOWN -> R.string.remote_error_unknown
}

@Composable
fun formatRemoteSize(bytes: Long): String? {
    if (bytes <= 0L) return null
    return Formatter.formatShortFileSize(LocalContext.current, bytes)
}

/** Short status text for a book row; null when the book is idle. */
@Composable
fun remoteDownloadLabel(state: RemoteDownloadState?): String? = when (state) {
    null, is RemoteDownloadState.Completed -> null
    RemoteDownloadState.Queued -> stringResource(R.string.remote_library_queued)
    RemoteDownloadState.Importing -> stringResource(R.string.remote_library_importing)
    is RemoteDownloadState.Failed -> stringResource(R.string.remote_library_failed)
    is RemoteDownloadState.Downloading -> state.progress?.let {
        stringResource(R.string.remote_library_downloading, (it * 100).toInt())
    } ?: stringResource(R.string.remote_library_downloading_indeterminate)
}

/**
 * Remote cover with the same format-tinted placeholder as the import confirmation grid, so a
 * missing or slow cover never leaves an empty hole.
 */
@Composable
fun RemoteBookCover(
    model: Any?,
    extension: String?,
    title: String,
    shape: Shape,
    placeholderFontSize: TextUnit,
    modifier: Modifier = Modifier
) {
    val fallbackColor = when (extension?.lowercase()) {
        "epub" -> Color(0xFF7E9BB8)
        "pdf" -> Color(0xFFC46F6B)
        "mobi", "azw", "azw3" -> Color(0xFF7FA07A)
        "cbz" -> Color(0xFFC99858)
        else -> Color(0xFF9189BC)
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(fallbackColor),
        contentAlignment = Alignment.Center
    ) {
        val placeholder: @Composable () -> Unit = {
            Text(
                text = RemoteBookFiles.displayFormat(extension).ifEmpty { "BOOK" },
                color = Color.White.copy(alpha = 0.88f),
                fontSize = placeholderFontSize,
                fontWeight = FontWeight.Bold
            )
        }
        if (model == null) {
            placeholder()
        } else {
            val imageLoader = LocalRemoteImageLoader.current
            SubcomposeAsyncImage(
                model = model,
                imageLoader = imageLoader ?: LocalContext.current.imageLoader,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { placeholder() } },
                error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { placeholder() } }
            )
        }
    }
}

data class DestinationChoice(
    val title: String,
    val detail: String,
    val icon: ImageVector,
    val primary: Boolean,
    val onClick: () -> Unit
)

/** "Where to download to" — the import sheet's container, so it matches every theme. */
@Composable
fun RemoteDestinationSheet(
    bookCount: Int,
    choices: List<DestinationChoice>,
    onDismiss: () -> Unit
) {
    ImportDestinationContainer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpace.lg, vertical = AppSpace.lg)
        ) {
            Text(
                text = stringResource(R.string.remote_destination_title),
                color = AppColors.TextPrimary,
                fontSize = AppType.Section,
                fontWeight = FontWeight.Bold
            )
            if (bookCount > 1) {
                Spacer(Modifier.size(AppSpace.xs))
                Text(
                    text = stringResource(R.string.remote_destination_count, bookCount),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Caption
                )
            }
            Spacer(Modifier.size(AppSpace.md))
            Column(verticalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
                choices.forEach { choice -> DestinationButton(choice) }
            }
        }
    }
}

@Composable
private fun DestinationButton(choice: DestinationChoice) {
    val contentColor = if (choice.primary) AppColors.OnAccent else AppColors.TextPrimary
    val style = if (choice.primary) MochiButtonStyle.Filled else MochiButtonStyle.Tonal
    val base = MochiButtonDefaults.colors(style)
    MochiButton(
        onClick = choice.onClick,
        style = style,
        colors = if (choice.primary) {
            base.copy(
                container = AppColors.Accent,
                content = AppColors.OnAccent,
                disabledContainer = AppColors.BgGray,
                disabledContent = AppColors.TextSecondary
            )
        } else {
            base.copy(
                container = AppColors.BgGray,
                content = AppColors.TextPrimary,
                disabledContainer = AppColors.BgGray,
                disabledContent = AppColors.TextSecondary
            )
        },
        cornerRadius = AppRadius.lg,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .semantics(mergeDescendants = true) {},
        minHeight = 64.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpace.xs, vertical = AppSpace.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlIcon(
                imageVector = choice.icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(AppSpace.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = choice.title,
                    color = contentColor,
                    fontSize = AppType.Body,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = choice.detail,
                    color = if (choice.primary) AppColors.OnAccent.copy(alpha = 0.78f) else AppColors.TextSecondary,
                    fontSize = AppType.Caption,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
