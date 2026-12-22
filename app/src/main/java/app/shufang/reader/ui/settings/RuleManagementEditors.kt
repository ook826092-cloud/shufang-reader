@file:Suppress("FunctionNaming", "MagicNumber")

package app.shufang.reader.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.replacement.ReplacementError
import app.shufang.reader.replacement.ReplacementProgram
import app.shufang.reader.replacement.ReplacementRule
import app.shufang.reader.ui.components.ShufangTextField
import app.shufang.reader.ui.reader.ReplacementRuleFields
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.util.parser.TxtTocDialect
import app.shufang.reader.util.parser.TxtTocRule
import app.shufang.reader.util.parser.TxtTocRuleCompiler
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole

@Composable
internal fun ReplacementRuleManagementEditor(
    rule: ReplacementRule,
    onSave: suspend (ReplacementRule) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(rule) { mutableStateOf(rule) }
    val error = remember(draft) { ReplacementProgram.validate(draft) }
    RuleManagementEditorDialog(
        canSave = error == null,
        onSave = { onSave(draft) },
        onDismiss = onDismiss
    ) { saving ->
        Text(stringResource(R.string.replacement_shared_edit_hint), color = AppColors.TextSecondary)
        ReplacementRuleFields(draft, error, enabled = !saving, onChange = { draft = it })
        if (error == ReplacementError.EMPTY_FIND) {
            Text(stringResource(R.string.replacement_find_required), color = AppColors.Destructive)
        }
    }
}

@Composable
internal fun TxtTocRuleManagementEditor(
    rule: TxtTocRule,
    onSave: suspend (TxtTocRule) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(rule) { mutableStateOf(rule) }
    val normalized = draft.copy(name = draft.name.trim())
    val requiredFieldsPresent = normalized.name.isNotBlank() && normalized.chapterRegex.isNotBlank()
    val invalid = remember(normalized, requiredFieldsPresent) {
        requiredFieldsPresent && TxtTocRuleCompiler.compile(normalized).isFailure
    }
    RuleManagementEditorDialog(
        canSave = requiredFieldsPresent && !invalid,
        onSave = { onSave(normalized) },
        onDismiss = onDismiss
    ) { saving ->
        TxtTocEditorField(R.string.txt_toc_rule_name, draft.name, !saving) { draft = draft.copy(name = it) }
        TxtTocEditorField(R.string.txt_toc_rule_chapter_regex, draft.chapterRegex, !saving, code = true) {
            draft = draft.copy(chapterRegex = it)
        }
        if (rule.dialect == TxtTocDialect.SHUFANG) {
            TxtTocEditorField(R.string.txt_toc_rule_volume_regex, draft.volumeRegex.orEmpty(), !saving, code = true) {
                draft = draft.copy(volumeRegex = it.takeIf(String::isNotBlank))
            }
            TxtTocEditorField(R.string.txt_toc_rule_chapter_template, draft.chapterTitleTemplate.orEmpty(), !saving, code = true) {
                draft = draft.copy(chapterTitleTemplate = it.ifEmpty { null })
            }
            TxtTocEditorField(R.string.txt_toc_rule_volume_template, draft.volumeTitleTemplate.orEmpty(), !saving, code = true) {
                draft = draft.copy(volumeTitleTemplate = it.ifEmpty { null })
            }
        }
        TxtTocEditorField(R.string.highlight_rule_sample, draft.example, !saving, multiline = true) {
            draft = draft.copy(example = it)
        }
        if (invalid) Text(stringResource(R.string.txt_toc_rule_invalid), color = AppColors.Destructive)
    }
}

@Composable
private fun TxtTocEditorField(
    label: Int,
    value: String,
    enabled: Boolean,
    code: Boolean = false,
    multiline: Boolean = code,
    onChange: (String) -> Unit
) {
    ShufangTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        textStyle = if (code) TextStyle(fontSize = AppType.BodySmall, fontFamily = FontFamily.Monospace) else null,
        keyboardOptions = if (code) KeyboardOptions(
            autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None
        ) else KeyboardOptions.Default,
        singleLine = !multiline,
        maxLines = if (multiline) 4 else 1,
        enabled = enabled
    )
}

@Composable
private fun RuleManagementEditorDialog(
    canSave: Boolean,
    onSave: suspend () -> Unit,
    onDismiss: () -> Unit,
    fields: @Composable (saving: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    MochiDialog(
        visible = true,
        onDismissRequest = { if (!saving) onDismiss() },
        title = stringResource(R.string.edit),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.cancel),
                role = MochiDialogActionRole.Cancel,
                enabled = !saving,
                onClick = onDismiss
            ),
            MochiDialogAction(
                label = stringResource(R.string.save),
                role = MochiDialogActionRole.Primary,
                enabled = canSave && !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        if (saveRuleChange(context, onSave)) onDismiss()
                        saving = false
                    }
                }
            )
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            fields(saving)
        }
    }
}
