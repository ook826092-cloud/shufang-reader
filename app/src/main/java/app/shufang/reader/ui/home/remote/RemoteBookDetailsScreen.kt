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

package app.shufang.reader.ui.home.remote

import app.shufang.reader.ui.components.LumiMorphText
import app.shufang.reader.ui.components.progressiveBlurEnabled
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalLiquidGlassCapability
import app.shufang.reader.ui.theme.LocalReduceTransparency

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.shufang.reader.ui.components.LocalCollapsingPageTopInset
import app.shufang.reader.ui.components.CollapsingPageScaffold

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.data.remote.RemoteBookFiles
import app.shufang.reader.data.remote.RemoteDownloadState
import app.shufang.reader.data.remote.RemoteFormat
import app.shufang.reader.data.remote.RemoteSourceType
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.util.FileUtils
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListDivider
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RemoteBookDetailsScreen(
    state: RemoteBookDetailsUiState,
    /** Liquid glass only: the scrolling content is captured so the destination sheet refracts it. */
    contentBackdrop: LayerBackdrop?,
    onBack: () -> Unit,
    onSelectFormat: (RemoteFormat) -> Unit,
    onReadMetadata: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpen: (String) -> Unit
) {
    val item = state.item ?: return
    val source = state.source
    val metadata = state.localMetadata
    val format = state.selectedFormat
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val formattedSize = state.sizeOf(format).takeIf { it > 0L }?.let {
        FileUtils.formatFileSize(it, decimalPlaces = 2, locale = locale)
    }
    val title = metadata?.title?.takeIf { item.fileName != null } ?: item.title
    val authors = item.authors.ifEmpty { metadata?.authors.orEmpty() }
    val summary = item.summary ?: metadata?.summary
    val cover = metadata?.coverPath ?: item.coverUrl ?: item.thumbnailUrl
    var summaryExpanded by rememberSaveable { mutableStateOf(false) }
    // The bottom blur samples the scrolling content only. In liquid glass the page capture is
    // shared with the destination sheet, so both read the same layer.
    val progressiveBlur = progressiveBlurEnabled(
        LocalLiquidGlassCapability.current.supported, LocalEInkMode.current, LocalReduceTransparency.current
    )
    val blurBackdrop = contentBackdrop ?: com.kyant.backdrop.backdrops.rememberLayerBackdrop()

    Box(modifier = Modifier.fillMaxSize()) {
        CollapsingPageScaffold(
            drawContentBehindHeader = true,
            title = stringResource(R.string.remote_book_details_title),
            onBack = onBack
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(if (contentBackdrop != null || progressiveBlur) Modifier.layerBackdrop(blurBackdrop) else Modifier)
                    .verticalScroll(rememberScrollState())
                    .padding(top = LocalCollapsingPageTopInset.current)
                    .padding(horizontal = AppSpace.lg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(AppSpace.md))
                RemoteBookCover(
                    model = cover,
                    extension = format?.extension,
                    title = title,
                    shape = AppRoundedCornerShape(AppRadius.lg),
                    placeholderFontSize = AppType.Section,
                    modifier = Modifier.width(150.dp).aspectRatio(0.70f)
                )
                Spacer(Modifier.height(AppSpace.md))
                Text(
                    text = title,
                    color = AppColors.TextPrimary,
                    fontSize = AppType.Section,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(AppSpace.xs))
                Text(
                    text = authors.joinToString(", ").ifBlank { stringResource(R.string.book_author_unknown) },
                    color = AppColors.TextSecondary,
                    fontSize = AppType.BodySmall,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val supported = item.supportedFormats
                if (supported.size > 1) {
                    Spacer(Modifier.height(AppSpace.md))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpace.sm, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
                    ) {
                        supported.forEach { option ->
                            FormatChip(
                                label = RemoteBookFiles.displayFormat(option.extension),
                                selected = option.url == format?.url,
                                onClick = { onSelectFormat(option) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(AppSpace.lg))
                val rows = buildList {
                    format?.let { add(stringResource(R.string.remote_book_format) to RemoteBookFiles.displayFormat(it.extension)) }
                    add(stringResource(R.string.remote_book_size) to (formattedSize ?: stringResource(R.string.book_download_size_unknown)))
                    (item.publisher ?: metadata?.publisher)?.let { add(stringResource(R.string.remote_book_publisher) to it) }
                    (item.language ?: metadata?.language)?.let { add(stringResource(R.string.remote_book_language) to it) }
                    (item.published ?: metadata?.published)?.let { add(stringResource(R.string.remote_book_published) to it.take(10)) }
                    item.categories.ifEmpty { metadata?.categories.orEmpty() }.takeIf { it.isNotEmpty() }?.let {
                        add(stringResource(R.string.remote_book_categories) to it.take(6).joinToString(" · "))
                    }
                    item.remotePath?.let { add(stringResource(R.string.remote_book_path) to it) }
                    item.lastModified.takeIf { it > 0L }?.let {
                        add(stringResource(R.string.remote_book_modified) to DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)))
                    }
                    source?.let { add(stringResource(R.string.remote_book_source) to it.name) }
                }
                InfoCard(rows)

                val unsupported = item.formats.filterNot { it.isSupported }.mapNotNull { it.label }.distinct()
                if (unsupported.isNotEmpty()) {
                    Spacer(Modifier.height(AppSpace.sm))
                    Text(
                        text = stringResource(R.string.remote_book_unsupported_formats, unsupported.joinToString(", ")),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Caption,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!summary.isNullOrBlank()) {
                    Spacer(Modifier.height(AppSpace.md))
                    SectionCard(title = stringResource(R.string.remote_book_summary)) {
                        Text(
                            text = summary,
                            color = AppColors.TextPrimary,
                            fontSize = AppType.BodySmall,
                            lineHeight = AppType.BodySmall * 1.55f,
                            maxLines = if (summaryExpanded) Int.MAX_VALUE else 6,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.lumiRowClickable { summaryExpanded = !summaryExpanded }
                        )
                    }
                } else if (source?.type == RemoteSourceType.WEBDAV &&
                    (format?.extension == "epub" || format?.extension == "cbz") && metadata == null
                ) {
                    Spacer(Modifier.height(AppSpace.md))
                    SectionCard(title = stringResource(R.string.remote_book_summary)) {
                        if (state.readingMetadata) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MochiActivityIndicator(size = 20.dp, color = AppColors.TextSecondary)
                                Spacer(Modifier.width(AppSpace.sm))
                                Text(stringResource(R.string.remote_book_reading_info), color = AppColors.TextSecondary, fontSize = AppType.Caption)
                            }
                        } else {
                            Text(
                                text = state.metadataError?.let { stringResource(it.messageRes()) }
                                    ?: stringResource(R.string.remote_book_read_info_hint),
                                color = AppColors.TextSecondary,
                                fontSize = AppType.Caption
                            )
                            Spacer(Modifier.height(AppSpace.sm))
                            RemoteHeaderPill(stringResource(R.string.remote_book_read_info), onReadMetadata)
                        }
                    }
                }
                Spacer(Modifier.height(RemoteBottomBarContentPadding + 48.dp))
            }
        }

        RemoteBottomBar(blurBackdrop = blurBackdrop) {
            DownloadBar(
                state = state,
                formattedSize = formattedSize,
                hasFormat = format != null,
                onDownload = onDownload,
                onCancel = onCancel,
                onRetry = onRetry,
                onOpen = onOpen
            )
        }
    }
}

@Composable
private fun DownloadBar(
    state: RemoteBookDetailsUiState,
    formattedSize: String?,
    hasFormat: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpen: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
    ) {
        val download = state.downloadState
        when {
            download is RemoteDownloadState.Queued || download is RemoteDownloadState.Downloading -> {
                val progress = (download as? RemoteDownloadState.Downloading)?.progress
                LumiMorphText(
                    text = remoteDownloadLabel(download).orEmpty(),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Caption
                )
                if (progress != null) {
                    MochiProgressBar(
                        progress = progress,
                        modifier = Modifier.fillMaxWidth(),
                        color = AppColors.Accent,
                        trackColor = AppColors.BgGray,
                        height = 3.dp
                    )
                } else {
                    MochiActivityIndicator(size = 20.dp, color = AppColors.TextSecondary)
                }
                RemoteSecondaryButton(stringResource(R.string.remote_book_cancel_download), onCancel)
            }
            download is RemoteDownloadState.Importing -> RemotePrimaryButton(
                text = stringResource(R.string.remote_library_importing),
                enabled = false,
                floating = false,
                onClick = {},
                leading = {
                    MochiActivityIndicator(size = 20.dp, color = AppColors.TextSecondary)
                }
            )
            download is RemoteDownloadState.Failed -> {
                RemoteInlineNotice(download.detail ?: stringResource(download.kind.messageRes()), isError = true)
                RemotePrimaryButton(stringResource(R.string.retry), enabled = true, floating = false, onClick = onRetry)
            }
            state.importedBookId != null -> {
                if (download is RemoteDownloadState.Completed) {
                    Text(
                        text = stringResource(
                            if (download.alreadyInLibrary) R.string.remote_book_already_in_library else R.string.remote_book_imported
                        ),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Caption,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
                RemotePrimaryButton(
                    text = stringResource(R.string.remote_book_open),
                    enabled = true,
                    floating = false,
                    onClick = { onOpen(state.importedBookId) },
                    leading = if (download is RemoteDownloadState.Completed) {
                        { app.shufang.reader.ui.components.SuccessTick(AppColors.OnAccent) }
                    } else null
                )
            }
            !hasFormat -> RemotePrimaryButton(
                text = stringResource(R.string.remote_book_no_downloadable_format),
                enabled = false,
                floating = false,
                onClick = {}
            )
            else -> RemotePrimaryButton(
                text = formattedSize?.let { stringResource(R.string.remote_book_download_with_size, it) }
                    ?: stringResource(R.string.remote_book_download),
                enabled = true,
                floating = false,
                onClick = onDownload
            )
        }
    }
}

@Composable
private fun InfoCard(rows: List<Pair<String, String>>) {
    val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
    MochiListSection(colors = listColors) {
        rows.forEach { (label, value) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .mochiListDivider(inset = 16.dp)
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = AppColors.TextSecondary, fontSize = AppType.Footnote, modifier = Modifier.width(88.dp))
                Spacer(Modifier.width(AppSpace.sm))
                Text(
                    text = value,
                    color = AppColors.TextPrimary,
                    fontSize = AppType.Footnote,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
    MochiListSection(header = title, colors = listColors) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun FormatChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = AppRoundedCornerShape(AppRadius.full)
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            // Plain fill: shufangCardSurface swaps colour for the scene glass, which would hide the selection.
            .background(if (selected) AppColors.Accent else AppColors.BgGray, shape)
            .border(BorderStroke(0.5.dp, if (selected) AppColors.Accent else AppColors.Divider), shape)
            .lumiRowClickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) AppColors.OnAccent else AppColors.TextPrimary,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun RemoteSecondaryButton(text: String, onClick: () -> Unit) {
    val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
    MochiButton(
        onClick = onClick,
        style = MochiButtonStyle.Tonal,
        colors = tonal.copy(
            container = AppColors.BgGray,
            content = AppColors.TextPrimary,
            disabledContainer = AppColors.BgGray,
            disabledContent = AppColors.TextSecondary
        ),
        cornerRadius = AppRadius.lg,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics(mergeDescendants = true) {},
        minHeight = 52.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
    ) {
        Text(text, color = AppColors.TextPrimary, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold)
    }
}
