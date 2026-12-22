@file:Suppress("FunctionNaming", "MagicNumber", "LongMethod", "CyclomaticComplexMethod", "MaxLineLength", "UnusedParameter")

package app.shufang.reader.dictionary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.data.local.entity.PersonalDictionaryEntryEntity
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButton
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButtonStyle
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixDivider
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixTheme
import app.shufang.reader.ui.components.AppBottomSheet
import app.shufang.reader.ui.components.appSheetMaxHeight
import app.shufang.reader.ui.components.appSheetPadding
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.icons.directionalIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiTextField

@Composable
internal fun PersonalDictionarySettings(viewModel: DictionaryViewModel, modifier: Modifier) {
    var show by rememberSaveable { mutableStateOf(false) }
    DictionaryManagementButton(stringResource(R.string.personal_dictionary_title), { show = true }, modifier)
    if (show) PersonalDictionaryManager(viewModel, onDismiss = { show = false })
}

@Composable
private fun PersonalDictionaryManager(viewModel: DictionaryViewModel, onDismiss: () -> Unit) {
    val entries by viewModel.personalEntries.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var search by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<PersonalDictionaryEntryEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<PersonalDictionaryEntryEntity?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var deleteFailed by remember { mutableStateOf(false) }

    AppBottomSheet(onDismissRequest = {
        if (editing != null) editing = null else onDismiss()
    }) {
        ShufangMiuixTheme {
            val entry = editing
            if (entry == null) {
                val rows = remember(entries, search) {
                    val key = normalizeDictionaryKey(search)
                    entries.filter { it.normalized.contains(key) }
                }
                Column(
                    Modifier.personalDictionarySheet().padding(appSheetPadding()),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
                ) {
                    MochiSheetHeader(
                        title = stringResource(R.string.personal_dictionary_title),
                        navigationIcon = {
                            MochiBarIconButton(onClick = onDismiss) {
                                ControlIcon(
                                    imageVector = AppIcons.X,
                                    contentDescription = stringResource(R.string.close),
                                    modifier = Modifier.size(18.dp),
                                    tint = AppColors.TextPrimary
                                )
                            }
                        }
                    )
                    MochiTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = stringResource(R.string.personal_dictionary_search),
                        singleLine = true
                    )
                    if (deleteFailed) {
                        Text(stringResource(R.string.personal_dictionary_delete_failed), color = AppColors.Destructive)
                    }
                    if (rows.isEmpty()) {
                        Text(
                            stringResource(
                                if (entries.isEmpty()) R.string.personal_dictionary_empty else R.string.personal_dictionary_no_match
                            ),
                            modifier = Modifier.padding(vertical = AppSpace.md),
                            color = AppColors.TextSecondary,
                            fontSize = AppType.BodySmall
                        )
                    } else {
                        LazyColumn(Modifier.weight(1f, fill = false)) {
                            items(rows, key = { it.normalized }) { row ->
                                PersonalDictionaryRow(row, onEdit = { editing = row }, onDelete = { pendingDelete = row })
                            }
                        }
                    }
                }
            } else {
                PersonalDictionaryEditorContent(
                    headword = entry.headword,
                    initialDefinition = entry.definition,
                    onDismiss = onDismiss,
                    onSave = viewModel::savePersonalEntry,
                    onBack = { editing = null },
                    onSaved = { editing = null }
                )
            }
        }
    }

    pendingDelete?.let { entry ->
        MochiDialog(
            visible = true,
            onDismissRequest = { if (!deleting) pendingDelete = null },
            title = stringResource(R.string.personal_dictionary_delete),
            message = stringResource(R.string.personal_dictionary_delete_message, entry.headword),
            actions = persistentListOf(
                MochiDialogAction(
                    label = stringResource(R.string.delete),
                    role = MochiDialogActionRole.Destructive,
                    enabled = !deleting,
                    onClick = {
                        deleting = true
                        deleteFailed = false
                        scope.launch {
                            try {
                                viewModel.deletePersonalEntry(entry.normalized)
                            } catch (error: CancellationException) {
                                throw error
                            } catch (_: Exception) {
                                deleteFailed = true
                            } finally {
                                deleting = false
                                pendingDelete = null
                            }
                        }
                    }
                ),
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                    enabled = !deleting,
                    onClick = { pendingDelete = null }
                )
            )
        )
    }
}

@Composable
private fun PersonalDictionaryRow(entry: PersonalDictionaryEntryEntity, onEdit: () -> Unit, onDelete: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = AppSpace.sm),
            horizontalArrangement = Arrangement.spacedBy(AppSpace.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.xs)) {
                Text(entry.headword, color = AppColors.TextPrimary, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold)
                Text(entry.definition, color = AppColors.TextSecondary, fontSize = AppType.BodySmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            MochiBarIconButton(onClick = onEdit, contentKey = "personal-dictionary-edit") {
                ControlIcon(
                    imageVector = AppIcons.PencilSimple,
                    contentDescription = stringResource(R.string.personal_dictionary_edit),
                    modifier = Modifier.size(18.dp),
                    tint = AppColors.TextPrimary
                )
            }
            MochiBarIconButton(onClick = onDelete, contentKey = "personal-dictionary-delete") {
                ControlIcon(
                    imageVector = AppIcons.Trash,
                    contentDescription = stringResource(R.string.personal_dictionary_delete),
                    modifier = Modifier.size(18.dp),
                    tint = AppColors.Destructive
                )
            }
        }
        ShufangMiuixDivider(startIndent = 0.dp)
    }
}

@Composable
internal fun PersonalDictionaryEditor(
    headword: String,
    initialDefinition: String?,
    onDismiss: () -> Unit,
    onSave: suspend (String, String) -> Unit
) {
    AppBottomSheet(onDismissRequest = onDismiss) {
        ShufangMiuixTheme {
            PersonalDictionaryEditorContent(headword, initialDefinition, onDismiss, onSave)
        }
    }
}

@Composable
private fun PersonalDictionaryEditorContent(
    headword: String,
    initialDefinition: String?,
    onDismiss: () -> Unit,
    onSave: suspend (String, String) -> Unit,
    onBack: (() -> Unit)? = null,
    onSaved: () -> Unit = onDismiss
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var definition by rememberSaveable(headword) { mutableStateOf(initialDefinition.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    val trimmed = definition.trim()
    val tooLong = trimmed.length > PersonalDictionaryEntryEntity.MAX_DEFINITION_LENGTH

    Column(
        Modifier.personalDictionarySheet().verticalScroll(rememberScrollState()).padding(appSheetPadding()),
        verticalArrangement = Arrangement.spacedBy(AppSpace.md)
    ) {
        MochiSheetHeader(
            title = stringResource(if (initialDefinition == null) R.string.personal_dictionary_add else R.string.personal_dictionary_edit),
            navigationIcon = {
                MochiBarIconButton(onClick = onBack ?: onDismiss) {
                    ControlIcon(
                        imageVector = if (onBack != null) directionalIcon(AppIcons.ArrowLeft, AppIcons.ArrowRight) else AppIcons.X,
                        contentDescription = if (onBack != null) stringResource(R.string.back) else stringResource(R.string.close),
                        modifier = Modifier.size(18.dp),
                        tint = AppColors.TextPrimary
                    )
                }
            },
            actions = {
                if (onBack != null) {
                    MochiBarIconButton(onClick = onDismiss) {
                        ControlIcon(
                            imageVector = AppIcons.X,
                            contentDescription = stringResource(R.string.close),
                            modifier = Modifier.size(18.dp),
                            tint = AppColors.TextPrimary
                        )
                    }
                }
            }
        )
        Text(headword, color = AppColors.TextPrimary, fontSize = AppType.Section, fontWeight = FontWeight.SemiBold)
        MochiTextField(
            value = definition,
            onValueChange = { definition = it; saveFailed = false },
            modifier = Modifier.fillMaxWidth().testTag("personal-dictionary-definition"),
            placeholder = stringResource(R.string.personal_dictionary_definition),
            enabled = !saving,
            singleLine = false,
            maxLines = 6,
            error = if (tooLong) {
                stringResource(R.string.personal_dictionary_definition_length, PersonalDictionaryEntryEntity.MAX_DEFINITION_LENGTH)
            } else {
                null
            },
            clearButton = false
        )
        if (saveFailed) Text(stringResource(R.string.personal_dictionary_save_failed), color = AppColors.Destructive)
        ShufangMiuixButton(
            text = stringResource(R.string.save),
            onClick = {
                focus.clearFocus()
                saving = true
                saveFailed = false
                scope.launch {
                    try {
                        onSave(headword, trimmed)
                        onSaved()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        saveFailed = true
                    } finally {
                        saving = false
                    }
                }
            },
            modifier = Modifier.align(Alignment.End),
            enabled = !saving && !tooLong && trimmed.isNotBlank() && trimmed != initialDefinition,
            style = ShufangMiuixButtonStyle.Primary,
            minHeight = 44.dp,
            cornerRadius = 12.dp
        )
    }
}

// MochiSheet 已负责键盘让位（keyboardPadding），这里不能再叠 imePadding。
@Composable
private fun Modifier.personalDictionarySheet(): Modifier = widthIn(max = 480.dp)
    .fillMaxWidth().heightIn(max = appSheetMaxHeight())
