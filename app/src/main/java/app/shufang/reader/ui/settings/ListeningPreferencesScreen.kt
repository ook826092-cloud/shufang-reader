@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod", "UnusedImports")

package app.shufang.reader.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.shufang.reader.R
import app.shufang.reader.tts.TtsReaderResumeChoice
import app.shufang.reader.tts.TtsStartChoice

@Composable
fun ListeningPreferencesDetail(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    ListeningPreferencesContent(
        uiState = uiState,
        onStartChoice = viewModel::saveTtsStartChoice,
        onResumeChoice = viewModel::saveTtsReaderResumeChoice,
        onContinueOnExit = viewModel::saveTtsContinueOnReaderExit,
        modifier = modifier,
        onAllowConcurrentPlayback = viewModel::saveTtsAllowConcurrentPlayback
    )
}

@Composable
internal fun ListeningPreferencesContent(
    uiState: SettingsUiState,
    onStartChoice: (TtsStartChoice?) -> Unit,
    onResumeChoice: (TtsReaderResumeChoice?) -> Unit,
    onContinueOnExit: (Boolean?) -> Unit,
    modifier: Modifier = Modifier,
    onAllowConcurrentPlayback: (Boolean) -> Unit = {}
) {
    var showStartDialog by remember { mutableStateOf(false) }
    var showResumeDialog by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }

    val startOptions = listOf(
        SettingsChoiceOption("ask", stringResource(R.string.tts_start_ask_each_time)),
        SettingsChoiceOption("current", stringResource(R.string.tts_start_current_page)),
        SettingsChoiceOption("saved", stringResource(R.string.tts_start_saved_position))
    )
    val resumeOptions = listOf(
        SettingsChoiceOption("ask", stringResource(R.string.tts_listening_resume_show_prompt)),
        SettingsChoiceOption("keep", stringResource(R.string.tts_listening_resume_keep)),
        SettingsChoiceOption("jump", stringResource(R.string.tts_listening_resume_jump)),
        SettingsChoiceOption("furthest", stringResource(R.string.tts_listening_resume_furthest)),
        SettingsChoiceOption("last", stringResource(R.string.tts_listening_resume_last_used))
    )
    val exitOptions = listOf(
        SettingsChoiceOption("ask", stringResource(R.string.tts_start_ask_each_time)),
        SettingsChoiceOption("continue", stringResource(R.string.tts_exit_continue)),
        SettingsChoiceOption("stop", stringResource(R.string.tts_exit_stop))
    )
    val startKey = when (uiState.ttsStartChoice) {
        null -> "ask"
        TtsStartChoice.CURRENT_PAGE -> "current"
        TtsStartChoice.SAVED_POSITION -> "saved"
        else -> ""
    }
    val resumeKey = when (uiState.ttsReaderResumeChoice) {
        null -> "ask"
        TtsReaderResumeChoice.KEEP_READING -> "keep"
        TtsReaderResumeChoice.LISTENING_POSITION -> "jump"
        TtsReaderResumeChoice.FURTHEST_PROGRESS -> "furthest"
        TtsReaderResumeChoice.LAST_USED_POSITION -> "last"
        else -> ""
    }
    val exitKey = when (uiState.ttsContinueOnReaderExit) {
        null -> "ask"
        true -> "continue"
        false -> "stop"
    }

    Column(modifier.fillMaxWidth()) {
        SettingsSectionTitle(
            stringResource(R.string.settings_section_listening_behavior),
            "listening_behavior"
        )
        DetailCard {
            SettingsSwitchRow(
                label = stringResource(R.string.tts_allow_concurrent_playback),
                searchLabel = R.string.tts_allow_concurrent_playback,
                checked = uiState.ttsAllowConcurrentPlayback,
                onCheckedChange = onAllowConcurrentPlayback
            )
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.tts_start_setting),
                searchLabel = R.string.tts_start_setting,
                value = startOptions.first { it.key == startKey }.label
            ) { showStartDialog = true }
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.tts_listening_resume_setting),
                searchLabel = R.string.tts_listening_resume_setting,
                value = resumeOptions.first { it.key == resumeKey }.label
            ) { showResumeDialog = true }
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.tts_exit_setting),
                searchLabel = R.string.tts_exit_setting,
                value = exitOptions.first { it.key == exitKey }.label
            ) { showExitDialog = true }
        }
    }

    if (showStartDialog) {
        SettingsChoiceDialog(
            visible = true,
            title = stringResource(R.string.tts_start_setting),
            options = startOptions,
            selectedKey = startKey,
            onDismissRequest = { showStartDialog = false },
            onSelect = { option ->
                onStartChoice(
                    when (option.key) {
                        "current" -> TtsStartChoice.CURRENT_PAGE
                        "saved" -> TtsStartChoice.SAVED_POSITION
                        else -> null
                    }
                )
            }
        )
    }
    if (showResumeDialog) {
        SettingsChoiceDialog(
            visible = true,
            title = stringResource(R.string.tts_listening_resume_setting),
            options = resumeOptions,
            selectedKey = resumeKey,
            onDismissRequest = { showResumeDialog = false },
            onSelect = { option ->
                onResumeChoice(
                    when (option.key) {
                        "keep" -> TtsReaderResumeChoice.KEEP_READING
                        "jump" -> TtsReaderResumeChoice.LISTENING_POSITION
                        "furthest" -> TtsReaderResumeChoice.FURTHEST_PROGRESS
                        "last" -> TtsReaderResumeChoice.LAST_USED_POSITION
                        else -> null
                    }
                )
            }
        )
    }
    if (showExitDialog) {
        SettingsChoiceDialog(
            visible = true,
            title = stringResource(R.string.tts_exit_setting),
            options = exitOptions,
            selectedKey = exitKey,
            onDismissRequest = { showExitDialog = false },
            onSelect = { option ->
                onContinueOnExit(
                    when (option.key) {
                        "continue" -> true
                        "stop" -> false
                        else -> null
                    }
                )
            }
        )
    }
}
