@file:Suppress("FunctionNaming", "MagicNumber", "LongMethod", "CyclomaticComplexMethod", "MaxLineLength", "UnusedParameter")

package app.shufang.reader.dictionary

import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.edition.EditionDictionaryImport
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButton
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButtonStyle
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixCard
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixDivider
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixSwitch
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixTheme
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.settings.DetailActivity
import app.shufang.reader.ui.settings.FeedbackActivity
import app.shufang.reader.ui.theme.*
import com.kyant.backdrop.Backdrop
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CancellationException
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiProgressBar

fun openDictionarySettings(context: Context) {
    context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "local_dictionaries"))
}
fun openDictionaryFeedback(context: Context) { context.startActivity(Intent(context, FeedbackActivity::class.java)) }

@Composable
fun DictionaryDisclaimerFooter(onSources: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.dictionary_disclaimer_short), fontSize = AppType.Caption, color = AppColors.TextSecondary)
        Text(stringResource(R.string.dictionary_sources),
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                .lumiRowClickable(onClick = onSources).padding(vertical = 8.dp),
            fontSize = AppType.Caption, color = AppColors.TextSecondary)
        Text(stringResource(R.string.dictionary_feedback),
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                .lumiRowClickable { openDictionaryFeedback(context) }.padding(vertical = 8.dp),
            fontSize = AppType.Caption, color = AppColors.TextSecondary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalDictionarySettings(viewModel: DictionaryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val error by viewModel.error.collectAsState()
    val context = LocalContext.current
    var confirm by remember { mutableStateOf<DictionaryCatalogItem?>(null) }
    var information by remember { mutableStateOf<DictionaryCatalogItem?>(null) }
    var remove by remember { mutableStateOf<DictionaryCatalogItem?>(null) }
    ShufangMiuixTheme {
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            DictionarySectionCard {
                Text(stringResource(R.string.dictionary_management_intro),
                    fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
                EditionDictionaryImport { importButton ->
                    DictionaryManagementActions(
                        refreshing = state.refreshing,
                        onTranslation = { app.shufang.reader.translation.openTranslationSettings(context) },
                        onRefresh = { viewModel.action { refreshCatalog() } },
                        importButton = importButton,
                        personalButton = { modifier -> PersonalDictionarySettings(viewModel, modifier) }
                    )
                }
                if (state.refreshing) {
                    MochiProgressBar(
                        Modifier.fillMaxWidth(),
                        color = AppColors.Accent,
                        trackColor = AppColors.BgGray,
                        height = 3.dp
                    )
                }
                (error ?: state.error)?.let { Text(it, color = AppColors.TextSecondary, fontSize = AppType.BodySmall) }
            }
            DictionarySectionCard {
                for ((index, item) in state.items.withIndex()) {
                    val d = item.descriptor
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(d.name, modifier = Modifier.weight(1f), fontSize = AppType.Section,
                                color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                            item.installed?.let { installed ->
                                ShufangMiuixSwitch(
                                    checked = installed.enabled,
                                    onCheckedChange = { enabled -> viewModel.action { setEnabled(d.id, enabled) } }
                                )
                            }
                        }
                        if (d.isImported) {
                            Text(stringResource(R.string.dictionary_imported_info, Formatter.formatFileSize(context, d.installedBytes)),
                                fontSize = AppType.Caption, color = AppColors.TextSecondary)
                        } else {
                            Text(d.description, fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
                            val sizes = if (d.available) {
                                "${Formatter.formatFileSize(context, d.sizeBytes)} / ${Formatter.formatFileSize(context, d.installedBytes)}"
                            } else {
                                stringResource(R.string.dictionary_not_published)
                            }
                            Text("${d.license} · ${d.version}\n${stringResource(R.string.dictionary_download_install_size)} $sizes",
                                fontSize = AppType.Caption, color = AppColors.TextSecondary)
                            item.installed?.let {
                                Text(stringResource(R.string.dictionary_installed_version, it.descriptor.version),
                                    fontSize = AppType.Caption, color = AppColors.TextSecondary)
                            }
                        }
                        item.download?.let { download ->
                            when (download.phase) {
                                DictionaryDownloadPhase.DOWNLOADING, DictionaryDownloadPhase.PAUSED -> {
                                    val progress = if (download.total > 0) {
                                        (download.bytes.toFloat() / download.total).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    MochiProgressBar(
                                        progress = progress,
                                        modifier = Modifier.fillMaxWidth(),
                                        color = AppColors.Accent,
                                        trackColor = AppColors.BgGray,
                                        height = 3.dp
                                    )
                                    Text(
                                        if (download.phase == DictionaryDownloadPhase.PAUSED) {
                                            stringResource(R.string.dictionary_download_paused)
                                        } else {
                                            Formatter.formatFileSize(context, download.bytes)
                                        },
                                        fontSize = AppType.Caption, color = AppColors.TextSecondary
                                    )
                                }
                                DictionaryDownloadPhase.INSTALLING -> {
                                    MochiProgressBar(
                                        Modifier.fillMaxWidth(),
                                        color = AppColors.Accent,
                                        trackColor = AppColors.BgGray,
                                        height = 3.dp
                                    )
                                    Text(stringResource(R.string.dictionary_installing), color = AppColors.TextSecondary)
                                }
                                DictionaryDownloadPhase.FAILED -> Text(download.error.orEmpty(),
                                    fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val task = item.download
                            val installedCount = state.items.count { it.installed != null }
                            if (task != null && task.phase != DictionaryDownloadPhase.FAILED) {
                                DictionaryTextAction(stringResource(R.string.cancel)) { viewModel.action { cancel(d.id) } }
                            } else if (task?.canRetry == true) {
                                DictionaryTextAction(stringResource(R.string.dictionary_retry)) { viewModel.action { retry(d.id) } }
                                DictionaryTextAction(stringResource(R.string.cancel)) { viewModel.action { cancel(d.id) } }
                            } else if (item.installed == null || item.hasUpdate) {
                                DictionaryTextAction(
                                    text = stringResource(
                                        if (item.installed == null) R.string.dictionary_download else R.string.dictionary_update
                                    ),
                                    enabled = d.available
                                ) { confirm = item }
                            }
                            DictionaryTextAction(stringResource(R.string.dictionary_sources)) { information = item }
                            if (item.installed != null) {
                                DictionaryTextAction(
                                    text = stringResource(R.string.dictionary_move_up),
                                    enabled = index > 0
                                ) { viewModel.action { move(d.id, -1) } }
                                DictionaryTextAction(
                                    text = stringResource(R.string.dictionary_move_down),
                                    enabled = index < installedCount - 1
                                ) { viewModel.action { move(d.id, 1) } }
                                DictionaryTextAction(
                                    text = stringResource(R.string.dictionary_delete),
                                    destructive = true
                                ) { remove = item }
                            }
                        }
                    }
                    if (index < state.items.lastIndex) ShufangMiuixDivider(startIndent = 0.dp)
                }
            }
            DictionarySectionCard {
                Text(stringResource(R.string.dictionary_disclaimer_title), fontSize = AppType.Section,
                    color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.dictionary_disclaimer_full), fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
                ShufangMiuixButton(
                    text = stringResource(R.string.dictionary_feedback),
                    onClick = { openDictionaryFeedback(context) },
                    modifier = Modifier.fillMaxWidth(),
                    style = ShufangMiuixButtonStyle.Secondary,
                    minHeight = 44.dp,
                    cornerRadius = AppRadius.md
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    confirm?.let { item ->
        val d = item.descriptor
        MochiDialog(
            visible = true,
            onDismissRequest = { confirm = null },
            title = stringResource(R.string.dictionary_disclaimer_title),
            actions = persistentListOf(
                MochiDialogAction(
                    label = stringResource(
                        if (item.installed == null) R.string.dictionary_confirm_download else R.string.dictionary_confirm_update
                    ),
                    role = MochiDialogActionRole.Primary,
                    onClick = {
                        confirm = null
                        viewModel.action { download(d, d.confirmationKey) }
                    }
                ),
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                    onClick = { confirm = null }
                )
            )
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${d.name}\n${d.source}\n${d.license} · ${d.version}\n${Formatter.formatFileSize(context, d.sizeBytes)}",
                    fontWeight = FontWeight.SemiBold, fontSize = AppType.BodySmall, color = AppColors.TextPrimary)
                Text(d.attribution, fontSize = AppType.Caption, color = AppColors.TextSecondary)
                Text(d.modifications, fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
                Text(stringResource(R.string.dictionary_disclaimer_full), fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
                Text(stringResource(R.string.dictionary_enable_after_download),
                    fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
            }
        }
    }
    information?.let { item ->
        DictionarySourceDialog(listOf(item.installed?.descriptor ?: item.descriptor), viewModel.repository) { information = null }
    }
    remove?.let { item ->
        MochiDialog(
            visible = true,
            onDismissRequest = { remove = null },
            title = stringResource(R.string.dictionary_delete),
            message = stringResource(R.string.dictionary_delete_message, item.descriptor.name),
            actions = persistentListOf(
                MochiDialogAction(
                    label = stringResource(R.string.dictionary_delete),
                    role = MochiDialogActionRole.Destructive,
                    onClick = {
                        remove = null
                        viewModel.action { delete(item.descriptor.id) }
                    }
                ),
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                    onClick = { remove = null }
                )
            )
        )
    }
}

@NonRestartableComposable
@Composable
private fun DictionaryTextAction(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    ShufangMiuixButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = if (destructive) ShufangMiuixButtonStyle.Destructive else ShufangMiuixButtonStyle.Text,
        minHeight = 44.dp,
        cornerRadius = AppRadius.sm
    )
}

@Composable
internal fun DictionaryManagementActions(
    refreshing: Boolean,
    onTranslation: () -> Unit,
    onRefresh: () -> Unit,
    importButton: (@Composable (Modifier) -> Unit)?,
    personalButton: @Composable (Modifier) -> Unit
) {
    val row = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
    val gap = Arrangement.spacedBy(AppSpace.sm)
    Column(verticalArrangement = gap) {
        Row(row, horizontalArrangement = gap) {
            val cell = Modifier.weight(1f).fillMaxHeight()
            DictionaryManagementButton(stringResource(R.string.translation_settings), onTranslation, cell)
            DictionaryManagementButton(stringResource(R.string.dictionary_refresh), onRefresh, cell, enabled = !refreshing)
        }
        Row(row, horizontalArrangement = gap) {
            val cell = Modifier.weight(1f).fillMaxHeight()
            importButton?.invoke(cell)
            personalButton(cell)
        }
    }
}

@Composable
internal fun DictionaryManagementButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean = true
) {
    ShufangMiuixButton(
        text = label,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = ShufangMiuixButtonStyle.Secondary,
        minHeight = 44.dp,
        cornerRadius = AppRadius.md
    )
}

@Composable
private fun DictionarySectionCard(content: @Composable ColumnScope.() -> Unit) {
    ShufangMiuixCard(modifier = Modifier.fillMaxWidth(), cornerRadius = AppRadius.md) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpace.md),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
@Suppress("UnusedParameter")
fun DictionarySourceDialog(descriptors: List<DictionaryDescriptor>, repository: DictionaryRepository,
    backdrop: Backdrop? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val repositoryState by repository.state.collectAsState()
    val available = repositoryState.items.map { it.descriptor }
    val listed = (if (descriptors.isEmpty()) available else descriptors).distinctBy { it.id }
    var licenses by remember(listed.map { it.id }) { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(listed.map { it.id }) {
        licenses = listed.associate { descriptor ->
            descriptor.id to try { repository.licenseText(descriptor.id) }
            catch (error: Exception) { if (error is CancellationException) throw error; "" }
        }
    }
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.dictionary_sources),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.close),
                role = MochiDialogActionRole.Cancel,
                onClick = onDismiss
            )
        )
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listed.forEach { d ->
                Text(d.name, fontSize = AppType.Section, color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                when {
                    d.isImported -> Text(stringResource(R.string.dictionary_imported_source, d.source),
                        fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
                    d.id != PERSONAL_DICTIONARY_ID -> {
                        Text("${d.source}\n${d.attribution}\n${d.license}\n${d.upstreamVersion}",
                            fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
                        Text(d.modifications, fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
                        Text(d.sourceUrl, color = AppColors.TextSecondary, fontSize = AppType.Caption,
                            modifier = Modifier.heightIn(min = 44.dp).lumiRowClickable {
                                app.shufang.reader.util.AppBrowser.open(context, d.sourceUrl)
                            })
                    }
                }
                licenses[d.id]?.takeIf { it.isNotBlank() }?.let {
                    Text(it, fontSize = AppType.Caption, color = AppColors.TextSecondary)
                }
                if (listed.size > 1) Box(Modifier.fillMaxWidth().height(0.5.dp).background(AppColors.Divider))
            }
            Text(stringResource(R.string.dictionary_disclaimer_full), fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
        }
    }
}
