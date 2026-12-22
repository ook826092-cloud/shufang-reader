@file:Suppress(
    "MagicNumber", "FunctionNaming", "MaxLineLength", "LongMethod",
    "LongParameterList", "CyclomaticComplexMethod", "NestedBlockDepth"
)

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— Markdown 图文包目录页 + 离线阅览页。

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.reader.MarkdownEngineController
import app.shufang.reader.ui.reader.MarkdownEngineReader
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiActivityIndicator

@Composable
internal fun MdPackScreen(
    pack: InstalledMdPack?,
    onOpenDocument: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val missingLabel = stringResource(R.string.pwa_home_missing)
    BackHandler { onBack() }
    Box(modifier = modifier.fillMaxSize().background(colors.groupedBackground)) {
        Column(Modifier.fillMaxSize()) {
            PwaTopBar(
                title = pack?.name ?: stringResource(R.string.pwa_home_mdpack_title),
                onBack = onBack
            )
            if (pack == null) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = missingLabel,
                        color = colors.textSecondary,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item(key = "files-title") { PwaSectionTitle(stringResource(R.string.pwa_home_mdpack_files)) }
                    item(key = "files-card") {
                        MdPackFileCard(entries = pack.markdownFiles, onOpen = onOpenDocument)
                    }
                    item(key = "bottom-space") { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }
}

@Composable
private fun MdPackFileCard(
    entries: ImmutableList<MdPackEntry>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    Column(modifier.fillMaxWidth().padding(horizontal = PwaPageMargin)) {
        Column(Modifier.fillMaxWidth().clip(PwaCardShape).background(colors.card)) {
            entries.forEachIndexed { index, entry ->
                if (index > 0) PwaHairline()
                MdPackFileRow(entry = entry, onOpen = { onOpen(entry.relativePath) })
            }
        }
    }
}

@Composable
private fun MdPackFileRow(
    entry: MdPackEntry,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .shelfPress(interactionSource = interactionSource, pressedScale = 0.98f, label = "mdPackFileRow")
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(PwaTileShape).background(colors.groupedBackground),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(
                imageVector = AppIcons.FileText,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colors.textPrimary
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.title,
                color = colors.textPrimary,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = entry.relativePath,
                color = colors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        ControlIcon(
            imageVector = AppIcons.CaretRight,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = colors.textSecondary
        )
    }
}

@Composable
internal fun MdPackViewerScreen(
    packId: String,
    mdPath: String,
    title: String,
    installer: MdPackInstaller,
    isDark: Boolean,
    onEdit: () -> Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val linkBlocked = stringResource(R.string.mdpack_viewer_link_blocked)
    val editorFailed = stringResource(R.string.mdpack_viewer_editor_failed)
    val loadingLabel = stringResource(R.string.mdpack_viewer_loading)
    val failedLabel = stringResource(R.string.mdpack_viewer_failed)
    val retryLabel = stringResource(R.string.pwa_container_error_retry)
    var preview by remember(packId, mdPath) { mutableStateOf<MdPackPreview?>(null) }
    var failed by remember(packId, mdPath) { mutableStateOf(false) }
    var retryKey by remember(packId, mdPath) { mutableIntStateOf(0) }
    val controller = remember(packId, mdPath) { MarkdownEngineController() }
    val paper = if (isDark) Color.Black else Color.White

    BackHandler { onBack() }

    LaunchedEffect(packId, mdPath, retryKey) {
        preview = null
        failed = false
        val result = withContext(Dispatchers.IO) {
            runCatching { installer.preparePreview(packId, mdPath) }.getOrNull()
        }
        if (result == null) failed = true else preview = result
    }

    Box(modifier = modifier.fillMaxSize().background(paper)) {
        Column(Modifier.fillMaxSize()) {
            PwaTopBar(title = title, onBack = onBack) {
                PwaPillButton(
                    label = stringResource(R.string.mdpack_viewer_edit),
                    onClick = { if (!onEdit()) AppToastBus.show(editorFailed) },
                    icon = AppIcons.PencilSimple,
                    pressLabel = "mdPackEdit"
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val current = preview
                when {
                    failed -> MdPackViewerMessage(
                        text = failedLabel,
                        retryLabel = retryLabel,
                        onRetry = { retryKey++ },
                        modifier = Modifier.fillMaxSize()
                    )
                    current == null -> MdPackViewerLoading(label = loadingLabel, modifier = Modifier.fillMaxSize())
                    else -> MarkdownEngineReader(
                        bookId = "mdpack-$packId",
                        documentPath = current.documentFile.absolutePath,
                        contentRevision = current.documentFile.lastModified(),
                        controller = controller,
                        dark = isDark,
                        fontSize = 18f,
                        lineHeight = 1.7f,
                        marginX = 20f,
                        firstLineIndent = 0f,
                        initialRestoreRatio = null,
                        externalImages = false,
                        onExternalImagesEnabled = {},
                        onRelocate = { _, _, _ -> },
                        onExternalLink = { AppToastBus.show(linkBlocked) },
                        onReady = {},
                        onError = { failed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun MdPackViewerLoading(label: String, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MochiActivityIndicator(size = 26.dp, color = colors.textSecondary)
            Spacer(Modifier.height(10.dp))
            Text(
                text = label,
                color = colors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.sp
            )
        }
    }
}

@Composable
private fun MdPackViewerMessage(
    text: String,
    retryLabel: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = text,
                color = colors.textPrimary,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            PwaPillButton(
                label = retryLabel,
                onClick = onRetry,
                icon = AppIcons.ArrowClockwise,
                pressLabel = "mdPackRetry"
            )
        }
    }
}
