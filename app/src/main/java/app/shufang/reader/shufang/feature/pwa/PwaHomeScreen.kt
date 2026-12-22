@file:Suppress(
    "MagicNumber", "FunctionNaming", "MaxLineLength", "LongMethod",
    "LongParameterList", "CyclomaticComplexMethod", "NestedBlockDepth"
)

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— 网页迷你应用 / Markdown 图文包管理页（iOS 26+ 极简白卡列表）。

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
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
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole

private enum class PwaDeleteKind { PWA, MD_PACK }

private data class PendingDelete(
    val kind: PwaDeleteKind,
    val id: String,
    val name: String
)

@Composable
internal fun PwaHomeScreen(
    pwaInstaller: PwaPackageInstaller,
    mdPackInstaller: MdPackInstaller,
    router: PackageImportRouter,
    onOpenPwa: (String) -> Unit,
    onOpenMdPack: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    startImportOnLaunch: Boolean = false
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val colors = ShufangTheme.colors
    var pwas by remember { mutableStateOf(persistentListOf<InstalledPwa>()) }
    var mdPacks by remember { mutableStateOf(persistentListOf<InstalledMdPack>()) }
    var loaded by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var importing by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }

    BackHandler { onBack() }

    LaunchedEffect(refreshKey) {
        val snapshot = withContext(Dispatchers.IO) {
            pwaInstaller.listInstalled() to mdPackInstaller.listInstalled()
        }
        pwas = snapshot.first.toPersistentList()
        mdPacks = snapshot.second.toPersistentList()
        loaded = true
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || importing) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { importPickedDocument(context, uri, router) }
            importing = false
            AppToastBus.show(pwaImportMessage(resources, result), long = result is PackageImportResult.Rejected)
            refreshKey++
        }
    }
    val startImport: () -> Unit = {
        if (!importing) {
            runCatching { picker.launch(arrayOf("*/*")) }
                .onFailure { AppToastBus.show(resources.getString(R.string.pwa_home_import_failed)) }
        }
    }
    LaunchedEffect(startImportOnLaunch) {
        if (startImportOnLaunch) startImport()
    }
    val confirmDelete: (PendingDelete) -> Unit = { target ->
        scope.launch {
            withContext(Dispatchers.IO) {
                if (target.kind == PwaDeleteKind.PWA) {
                    pwaInstaller.delete(target.id)
                } else {
                    mdPackInstaller.delete(target.id)
                }
            }
            pendingDelete = null
            AppToastBus.show(resources.getString(R.string.pwa_home_delete_done))
            refreshKey++
        }
    }

    Box(modifier = modifier.fillMaxSize().background(colors.groupedBackground)) {
        Column(Modifier.fillMaxSize()) {
            PwaTopBar(
                title = stringResource(R.string.pwa_home_title),
                onBack = onBack
            ) {
                PwaPillButton(
                    label = stringResource(R.string.pwa_home_import),
                    onClick = startImport,
                    enabled = !importing,
                    icon = AppIcons.Plus,
                    pressLabel = "pwaImport"
                )
            }
            when {
                !loaded -> PwaCenteredLoading(
                    label = stringResource(R.string.pwa_home_loading),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
                pwas.isEmpty() && mdPacks.isEmpty() -> PwaEmptyState(
                    onImport = startImport,
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    if (pwas.isNotEmpty()) {
                        item(key = "pwa-title") { PwaSectionTitle(stringResource(R.string.pwa_home_section_pwa)) }
                        item(key = "pwa-card") {
                            PwaCardList(
                                pwas = pwas,
                                onOpen = onOpenPwa,
                                onDelete = { pwa ->
                                    pendingDelete = PendingDelete(PwaDeleteKind.PWA, pwa.id, pwa.name)
                                }
                            )
                        }
                    }
                    if (mdPacks.isNotEmpty()) {
                        item(key = "mdpack-title") { PwaSectionTitle(stringResource(R.string.pwa_home_section_mdpack)) }
                        item(key = "mdpack-card") {
                            MdPackCardList(
                                packs = mdPacks,
                                onOpen = onOpenMdPack,
                                onDelete = { pack ->
                                    pendingDelete = PendingDelete(PwaDeleteKind.MD_PACK, pack.id, pack.name)
                                }
                            )
                        }
                    }
                    item(key = "bottom-space") { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
        if (importing) {
            PwaImportingOverlay(label = stringResource(R.string.pwa_home_importing))
        }
        pendingDelete?.let { target ->
            PwaDeleteDialog(
                target = target,
                onConfirm = { confirmDelete(target) },
                onDismiss = { pendingDelete = null }
            )
        }
    }
}

@Composable
private fun PwaCardList(
    pwas: ImmutableList<InstalledPwa>,
    onOpen: (String) -> Unit,
    onDelete: (InstalledPwa) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val meta = stringResource(R.string.pwa_home_meta_pwa)
    Column(modifier.fillMaxWidth().padding(horizontal = PwaPageMargin)) {
        Column(Modifier.fillMaxWidth().clip(PwaCardShape).background(colors.card)) {
            pwas.forEachIndexed { index, pwa ->
                if (index > 0) PwaHairline()
                PwaListRow(
                    title = pwa.name,
                    subtitle = meta,
                    icon = AppIcons.Globe,
                    onClick = { onOpen(pwa.id) },
                    onDelete = { onDelete(pwa) },
                    pressLabel = "pwaRow"
                )
            }
        }
    }
}

@Composable
private fun MdPackCardList(
    packs: ImmutableList<InstalledMdPack>,
    onOpen: (String) -> Unit,
    onDelete: (InstalledMdPack) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    Column(modifier.fillMaxWidth().padding(horizontal = PwaPageMargin)) {
        Column(Modifier.fillMaxWidth().clip(PwaCardShape).background(colors.card)) {
            packs.forEachIndexed { index, pack ->
                if (index > 0) PwaHairline()
                val meta = stringResource(R.string.pwa_home_meta_mdpack, pack.markdownFiles.size)
                PwaListRow(
                    title = pack.name,
                    subtitle = meta,
                    icon = AppIcons.FileText,
                    onClick = { onOpen(pack.id) },
                    onDelete = { onDelete(pack) },
                    pressLabel = "mdPackRow"
                )
            }
        }
    }
}

@Composable
private fun PwaListRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    pressLabel: String = "pwaRow"
) {
    val colors = ShufangTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val deleteLabel = stringResource(R.string.delete)
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .shelfPress(interactionSource = interactionSource, pressedScale = 0.98f, label = pressLabel)
                .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(PwaTileShape).background(colors.groupedBackground),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = colors.textPrimary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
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
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        PwaGhostIconButton(
            icon = AppIcons.Trash,
            contentDescription = deleteLabel,
            onClick = onDelete,
            modifier = Modifier.padding(end = 6.dp),
            pressLabel = "pwaDelete"
        )
    }
}

@Composable
private fun PwaEmptyState(onImport: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(72.dp).clip(PwaCardShape).background(colors.card),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(
                    imageVector = AppIcons.Globe,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = colors.textSecondary
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.pwa_home_empty_title),
                color = colors.textPrimary,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.pwa_home_empty_desc),
                color = colors.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            PwaPillButton(
                label = stringResource(R.string.pwa_home_empty_action),
                onClick = onImport,
                icon = AppIcons.Plus,
                pressLabel = "pwaEmptyImport"
            )
        }
    }
}

@Composable
private fun PwaCenteredLoading(label: String, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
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
private fun PwaImportingOverlay(label: String, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Box(
        modifier = modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0x66000000)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.clip(PwaCardShape).background(colors.card).padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MochiActivityIndicator(size = 24.dp, color = colors.textSecondary)
            Spacer(Modifier.height(10.dp))
            Text(
                text = label,
                color = colors.textPrimary,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                letterSpacing = 0.sp
            )
        }
    }
}

@Composable
private fun PwaDeleteDialog(
    target: PendingDelete,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.pwa_home_delete_title, target.name),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.cancel),
                role = MochiDialogActionRole.Cancel,
                onClick = onDismiss
            ),
            MochiDialogAction(
                label = stringResource(R.string.delete),
                role = MochiDialogActionRole.Destructive,
                onClick = onConfirm
            )
        ),
        modifier = modifier
    ) {
        Text(
            text = stringResource(R.string.pwa_home_delete_message),
            color = colors.textSecondary,
            fontSize = 15.sp,
            lineHeight = 21.sp
        )
    }
}

private fun pwaImportMessage(resources: Resources, result: PackageImportResult): String = when (result) {
    is PackageImportResult.PwaInstalled -> resources.getString(R.string.pwa_home_imported_pwa, result.pwa.name)
    is PackageImportResult.MarkdownPackInstalled ->
        resources.getString(R.string.pwa_home_imported_mdpack, result.pack.name)
    is PackageImportResult.Rejected -> when (result.error) {
        PwaInstallError.UNSAFE_ENTRY -> resources.getString(R.string.pwa_home_import_unsafe)
        PwaInstallError.TOO_LARGE, PwaInstallError.TOO_MANY_FILES ->
            resources.getString(R.string.pwa_home_import_too_large)
        PwaInstallError.NO_ENTRY_PAGE -> resources.getString(R.string.pwa_home_import_no_entry)
        PwaInstallError.UNSUPPORTED_FILE -> resources.getString(R.string.pwa_home_import_unsupported)
        PwaInstallError.NO_RECOGNIZED_CONTENT -> resources.getString(R.string.pwa_home_import_empty)
        else -> resources.getString(R.string.pwa_home_import_failed)
    }
}
