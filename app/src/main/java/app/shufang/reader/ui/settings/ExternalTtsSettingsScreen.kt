@file:Suppress(
    "FunctionNaming",
    "TooManyFunctions",
    "LongMethod",
    "LongParameterList",
    "MagicNumber",
    "MaxLineLength",
    "CyclomaticComplexMethod",
    "SpreadOperator"
)

package app.shufang.reader.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButton
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButtonStyle
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixCard
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixDivider
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixTheme
import app.shufang.reader.tts.ExternalTtsConfig
import app.shufang.reader.tts.ExternalTtsProtocol
import app.shufang.reader.tts.ExternalTtsSettings
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.components.DisclosureChevron
import app.shufang.reader.ui.components.MochiMenuAnchorContent
import app.shufang.reader.ui.components.ProvideMochiMenuBackdrop
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiItemLayout
import ui.feice.mochi.basic.MochiOpenMode
import ui.feice.mochi.basic.MochiRadioButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.rememberMochiSheetState

private val OPENAI_VOICE_PRESETS = listOf(
    "alloy",
    "ash",
    "ballad",
    "coral",
    "echo",
    "fable",
    "nova",
    "onyx",
    "sage",
    "shimmer",
    "verse"
)

private val MIMO_VOICE_PRESETS = listOf(
    "mimo_default",
    "冰糖",
    "茉莉",
    "苏打",
    "白桦",
    "Mia",
    "Chloe",
    "Milo",
    "Dean"
)

private val ExternalTtsCardCorner = 16.dp

private data class ExternalTtsAction(
    val labelRes: Int,
    val icon: ImageVector,
    val destructive: Boolean,
    val onClick: () -> Unit
)

@Composable
fun ExternalTtsSettingsDetail(
    viewModel: SettingsViewModel,
    onConfigure: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentSettings = uiState.externalTtsSettings
    val isEnabled = currentSettings.enabled
    val hasToken = uiState.externalTtsHasToken
    val actions = buildList {
        if (isEnabled && hasToken) {
            add(ExternalTtsAction(R.string.external_tts_test_connection, AppIcons.Pulse, false,
                viewModel::testExternalTtsConnection))
        }
        if (isEnabled) {
            add(ExternalTtsAction(R.string.external_tts_disable_only, AppIcons.CloudSlash, false) {
                viewModel.disableExternalTts(clearKey = false)
            })
            add(ExternalTtsAction(R.string.external_tts_disable_and_clear, AppIcons.Trash, true) {
                viewModel.disableExternalTts(clearKey = true)
            })
        } else if (hasToken) {
            add(ExternalTtsAction(R.string.external_tts_clear_key, AppIcons.Trash, true) {
                viewModel.clearExternalTtsToken()
            })
        }
    }

    ShufangMiuixTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsPageMargin, vertical = AppSpace.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpace.md)
        ) {
            ShufangMiuixCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = ExternalTtsCardCorner,
                insideMargin = PaddingValues(0.dp)
            ) {
                ExternalTtsStatusCard(settings = currentSettings, onConfigure = onConfigure)
            }

            if (!isEnabled) {
                ExternalTtsPrimaryButton(
                    label = stringResource(R.string.external_tts_configure),
                    onClick = onConfigure
                )
            }

            if (actions.isNotEmpty()) {
                ShufangMiuixCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = ExternalTtsCardCorner,
                    insideMargin = PaddingValues(0.dp)
                ) {
                    actions.forEachIndexed { index, action ->
                        if (index > 0) ShufangMiuixDivider()
                        ExternalTtsActionRow(action = action)
                    }
                }
            }

            ExternalTtsDisclosureCard()
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun ExternalTtsConfigurationDetail(
    viewModel: SettingsViewModel,
    onSaved: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    if (!uiState.externalTtsSettingsLoaded) return
    val currentSettings = uiState.externalTtsSettings
    val isEnabled = currentSettings.enabled
    val hasToken = uiState.externalTtsHasToken
    var draftProtocol by rememberSaveable { mutableStateOf(currentSettings.protocol) }
    var draftBaseUrl by rememberSaveable { mutableStateOf(currentSettings.baseUrl) }
    var draftModel by rememberSaveable { mutableStateOf(currentSettings.model) }
    var draftVoice by rememberSaveable { mutableStateOf(currentSettings.voice) }
    var draftStyle by rememberSaveable { mutableStateOf(currentSettings.styleInstructions) }
    var draftAllowHttp by rememberSaveable { mutableStateOf(currentSettings.allowHttp) }
    var draftIsDirty by rememberSaveable { mutableStateOf(false) }
    var token by rememberSaveable { mutableStateOf("") }
    var tokenError by rememberSaveable { mutableStateOf(false) }
    var baseUrlError by rememberSaveable { mutableStateOf(false) }
    var pendingRequest by remember { mutableStateOf<PendingExternalTtsAction?>(null) }
    var showHttpWarning by rememberSaveable { mutableStateOf(false) }
    val consentRequired = !isEnabled ||
        currentSettings.consentVersion < ExternalTtsConfig.CONSENT_VERSION
    val baseUrlRequired = stringResource(R.string.external_tts_base_url_required)
    val tokenRequired = stringResource(R.string.external_tts_token_required)
    val tokenStorageNotice = stringResource(R.string.external_tts_token_storage_notice)

    fun loadDraft(settings: ExternalTtsSettings) {
        draftProtocol = settings.protocol
        draftBaseUrl = settings.baseUrl
        draftModel = settings.model
        draftVoice = settings.voice
        draftStyle = settings.styleInstructions
        draftAllowHttp = settings.allowHttp
    }

    LaunchedEffect(currentSettings) {
        if (!draftIsDirty) loadDraft(currentSettings)
    }

    fun buildDraft(): ExternalTtsSettings = ExternalTtsSettings(
        enabled = isEnabled,
        protocol = draftProtocol,
        baseUrl = draftBaseUrl.trim(),
        model = draftModel.trim(),
        voice = draftVoice.trim(),
        styleInstructions = draftStyle.trim(),
        allowHttp = draftAllowHttp,
        consentVersion = currentSettings.consentVersion,
        consentAcceptedAt = currentSettings.consentAcceptedAt
    )

    fun applyDefaults() {
        val defaults = ExternalTtsConfig.defaults(draftProtocol)
        draftBaseUrl = defaults.baseUrl
        draftModel = defaults.model
        draftVoice = defaults.voice
        draftIsDirty = true
    }

    fun saveConfiguration() {
        viewModel.enableExternalTts(buildDraft(), token) {
            onSaved()
        }
    }

    fun requestEnable() {
        tokenError = false
        baseUrlError = false
        if (!hasToken && token.isBlank()) {
            tokenError = true
            if (draftBaseUrl.isBlank()) baseUrlError = true
            return
        }
        if (draftBaseUrl.isBlank()) {
            baseUrlError = true
            return
        }
        if (consentRequired) {
            pendingRequest = PendingExternalTtsAction.Enable
        } else {
            saveConfiguration()
        }
    }

    fun toggleAllowHttp() {
        if (!draftAllowHttp) {
            showHttpWarning = true
        } else {
            draftAllowHttp = false
            draftIsDirty = true
        }
    }

    ShufangMiuixTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsPageMargin, vertical = AppSpace.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpace.md)
        ) {
            ShufangMiuixCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = ExternalTtsCardCorner,
                insideMargin = PaddingValues(0.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp)) {
                    Text(
                        text = stringResource(R.string.external_tts_choose_protocol),
                        fontSize = AppType.Footnote,
                        color = AppColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    ExternalTtsProtocolCard(
                        title = stringResource(R.string.external_tts_protocol_openai),
                        description = stringResource(R.string.external_tts_protocol_openai_desc),
                        selected = draftProtocol == ExternalTtsProtocol.OPENAI_SPEECH,
                        onClick = {
                            if (draftProtocol != ExternalTtsProtocol.OPENAI_SPEECH) {
                                draftProtocol = ExternalTtsProtocol.OPENAI_SPEECH
                                applyDefaults()
                            }
                        }
                    )
                    ShufangMiuixDivider()
                    ExternalTtsProtocolCard(
                        title = stringResource(R.string.external_tts_protocol_mimo),
                        description = stringResource(R.string.external_tts_protocol_mimo_desc),
                        selected = draftProtocol == ExternalTtsProtocol.MIMO_CHAT,
                        onClick = {
                            if (draftProtocol != ExternalTtsProtocol.MIMO_CHAT) {
                                draftProtocol = ExternalTtsProtocol.MIMO_CHAT
                                applyDefaults()
                            }
                        }
                    )
                    Text(
                        text = stringResource(R.string.external_tts_more_services_planned),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        fontSize = AppType.Footnote,
                        color = AppColors.TextSecondary
                    )
                }
            }

            ShufangMiuixCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = ExternalTtsCardCorner,
                insideMargin = PaddingValues(16.dp)
            ) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ExternalTtsTextField(
                        label = stringResource(R.string.external_tts_base_url_label),
                        value = draftBaseUrl,
                        onValueChange = {
                            draftBaseUrl = it
                            draftIsDirty = true
                            baseUrlError = false
                        },
                        error = if (baseUrlError) baseUrlRequired else null
                    )
                    ExternalTtsTextField(
                        label = stringResource(R.string.external_tts_model_label),
                        value = draftModel,
                        onValueChange = {
                            draftModel = it
                            draftIsDirty = true
                        }
                    )
                    ExternalTtsVoiceSelection(
                        protocol = draftProtocol,
                        voice = draftVoice,
                        onVoiceChange = {
                            draftVoice = it
                            draftIsDirty = true
                        }
                    )
                    ExternalTtsTextField(
                        label = stringResource(R.string.external_tts_style_label),
                        value = draftStyle,
                        onValueChange = {
                            draftStyle = it
                            draftIsDirty = true
                        },
                        placeholder = stringResource(R.string.external_tts_style_placeholder),
                        supportingText = stringResource(R.string.external_tts_style_description)
                    )
                    ExternalTtsTextField(
                        label = stringResource(R.string.external_tts_token_label),
                        value = token,
                        onValueChange = {
                            token = it
                            tokenError = false
                        },
                        placeholder = if (hasToken) stringResource(R.string.external_tts_token_saved)
                            else stringResource(R.string.external_tts_token_placeholder),
                        supportingText = if (tokenError) null else tokenStorageNotice,
                        error = if (tokenError) tokenRequired else null,
                        secure = true,
                        clearButton = false
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                            .lumiRowClickable(role = Role.Checkbox, onClick = ::toggleAllowHttp)
                            .semantics { toggleableState = ToggleableState(draftAllowHttp) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlIcon(
                            imageVector = AppIcons.Warning,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = if (draftAllowHttp) AppColors.Destructive else AppColors.TextSecondary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.external_tts_allow_http),
                                fontSize = AppType.Body,
                                color = AppColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.external_tts_allow_http_desc),
                                fontSize = AppType.Footnote,
                                color = AppColors.TextSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        MochiCheckbox(checked = draftAllowHttp, onCheckedChange = null)
                    }
                }
            }

            ExternalTtsPrimaryButton(
                label = stringResource(
                    if (isEnabled) R.string.external_tts_save_configuration else R.string.external_tts_enable
                ),
                onClick = ::requestEnable
            )
            Spacer(Modifier.height(32.dp))
        }

        pendingRequest?.let { action ->
            when (action) {
                PendingExternalTtsAction.Enable -> ExternalTtsConsentSheet(
                    allowHttp = draftAllowHttp,
                    onDismiss = { pendingRequest = null },
                    onAccept = {
                        saveConfiguration()
                        pendingRequest = null
                    }
                )
            }
        }

        if (showHttpWarning) {
            ExternalTtsHttpWarningSheet(
                onDismiss = { showHttpWarning = false },
                onAccept = {
                    draftAllowHttp = true
                    draftIsDirty = true
                    showHttpWarning = false
                }
            )
        }
    }
}

@Composable
private fun ExternalTtsTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = label,
    supportingText: String? = null,
    error: String? = null,
    secure: Boolean = false,
    clearButton: Boolean = true
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = label, fontSize = AppType.Footnote, color = AppColors.TextSecondary)
        MochiTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = placeholder,
            singleLine = true,
            secure = secure,
            error = error,
            supportingText = supportingText,
            clearButton = clearButton
        )
    }
}

@Composable
private fun ExternalTtsVoiceSelection(
    protocol: ExternalTtsProtocol,
    voice: String,
    onVoiceChange: (String) -> Unit
) {
    val presetVoices = when (protocol) {
        ExternalTtsProtocol.OPENAI_SPEECH -> OPENAI_VOICE_PRESETS
        ExternalTtsProtocol.MIMO_CHAT -> MIMO_VOICE_PRESETS
    }
    val isCustomVoice = voice !in presetVoices
    val customVoiceVisibility = remember { MutableTransitionState(isCustomVoice) }
    LaunchedEffect(isCustomVoice) {
        customVoiceVisibility.targetState = isCustomVoice
    }
    val voiceLabel = stringResource(R.string.external_tts_voice_label)
    val customVoiceLabel = stringResource(R.string.external_tts_voice_custom)
    var menuExpanded by remember { mutableStateOf(false) }
    val items = remember(presetVoices, customVoiceLabel) {
        persistentListOf(
            *presetVoices.map { MochiItem(label = it) }.toTypedArray(),
            MochiItem(label = customVoiceLabel)
        )
    }
    val selectedIndex = if (isCustomVoice) presetVoices.size else presetVoices.indexOf(voice)
    val dropdownColors = MochiDropdownDefaults.dropdownColors(
        buttonColor = Color.Transparent,
        buttonContentColor = AppColors.TextPrimary,
        panelContentColor = AppColors.TextPrimary,
        destructiveColor = AppColors.Destructive
    )
    val behavior = remember {
        MochiDropdownDefaults.behavior(
            openMode = MochiOpenMode.Detach,
            itemLayout = MochiItemLayout.Ios,
            align = MochiAlign.End,
            dismissDelayMillis = 0L
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        ProvideMochiMenuBackdrop(menuExpanded) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = voiceLabel, fontSize = AppType.Body, color = AppColors.TextPrimary)
                Spacer(Modifier.weight(1f))
                MochiDropdown(
                    expanded = menuExpanded,
                    onExpandedChange = { menuExpanded = it },
                    items = items,
                    onItemClick = { index ->
                        if (index == presetVoices.size) {
                            if (!isCustomVoice) onVoiceChange("")
                        } else {
                            onVoiceChange(presetVoices[index])
                        }
                        menuExpanded = false
                    },
                    modifier = Modifier.heightIn(min = 44.dp),
                    selectedIndex = selectedIndex,
                    colors = dropdownColors,
                    behavior = behavior,
                    menuWidth = 220.dp,
                    buttonPadding = PaddingValues(horizontal = 8.dp),
                    buttonMinHeight = 44.dp,
                    buttonCornerRadius = 10.dp
                ) {
                    MochiMenuAnchorContent {
                        Text(
                            text = voice.ifBlank { customVoiceLabel },
                            fontSize = AppType.Subhead,
                            color = AppColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(4.dp))
                        ControlIcon(
                            imageVector = AppIcons.CaretDown,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = AppColors.TextSecondary.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visibleState = customVoiceVisibility,
            enter = expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = tween(260)
            ) + slideInVertically(animationSpec = tween(260)) { it / 3 } +
                fadeIn(animationSpec = tween(180)),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = tween(180)
            ) + slideOutVertically(animationSpec = tween(180)) { it / 4 } +
                fadeOut(animationSpec = tween(130)),
            modifier = Modifier.fillMaxWidth()
        ) {
            MochiTextField(
                value = voice,
                onValueChange = onVoiceChange,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                placeholder = stringResource(R.string.external_tts_voice_custom_label),
                singleLine = true
            )
        }
    }
}

@Composable
private fun ExternalTtsStatusCard(
    settings: ExternalTtsSettings,
    onConfigure: () -> Unit
) {
    val serviceName = when (settings.protocol) {
        ExternalTtsProtocol.OPENAI_SPEECH -> stringResource(R.string.external_tts_protocol_openai)
        ExternalTtsProtocol.MIMO_CHAT -> stringResource(R.string.external_tts_protocol_mimo)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .lumiRowClickable(role = Role.Button, onClick = onConfigure)
            .heightIn(min = 60.dp)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    if (settings.enabled) AppColors.Accent.copy(alpha = 0.12f) else AppColors.BgGray,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(
                imageVector = if (settings.enabled) AppIcons.CheckCircle else AppIcons.CloudSlash,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = if (settings.enabled) AppColors.Accent else AppColors.TextSecondary
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.external_tts_service_status),
                fontSize = AppType.Footnote,
                color = AppColors.TextSecondary
            )
            Text(
                text = serviceName,
                fontSize = AppType.Body,
                color = AppColors.TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            if (!settings.enabled) {
                Text(
                    text = stringResource(R.string.external_tts_not_configured),
                    fontSize = AppType.Footnote,
                    color = AppColors.TextSecondary
                )
            }
        }
        DisclosureChevron()
    }
}

@Composable
private fun ExternalTtsActionRow(
    action: ExternalTtsAction,
    modifier: Modifier = Modifier
) {
    val tint = if (action.destructive) AppColors.Destructive else AppColors.Accent
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .lumiRowClickable(role = Role.Button, onClick = action.onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlIcon(action.icon, null, Modifier.size(20.dp), tint)
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(action.labelRes),
            fontSize = AppType.Body,
            color = if (action.destructive) AppColors.Destructive else AppColors.TextPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExternalTtsProtocolCard(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.selected = selected }
            .lumiRowClickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = AppType.Body, color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(description, fontSize = AppType.Footnote, color = AppColors.TextSecondary)
        }
        Spacer(Modifier.width(12.dp))
        MochiRadioButton(selected = selected, onClick = null)
    }
}

@Composable
private fun ExternalTtsDisclosureCard() {
    ShufangMiuixCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = ExternalTtsCardCorner,
        insideMargin = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ControlIcon(AppIcons.ShieldCheck, null, Modifier.size(18.dp), AppColors.TextSecondary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.external_tts_third_party_title),
                    fontSize = AppType.BodySmall,
                    color = AppColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = stringResource(R.string.external_tts_third_party_notice),
                fontSize = AppType.Footnote,
                color = AppColors.TextSecondary
            )
        }
    }
}

@Composable
private fun ExternalTtsPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    ShufangMiuixButton(
        text = label,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        style = ShufangMiuixButtonStyle.Primary,
        minHeight = 50.dp,
        cornerRadius = 14.dp
    )
}

@Composable
private fun ExternalTtsCancelButton(onDismiss: () -> Unit) {
    ShufangMiuixButton(
        text = stringResource(R.string.cancel),
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth(),
        style = ShufangMiuixButtonStyle.Secondary,
        minHeight = 50.dp,
        cornerRadius = 14.dp
    )
}

@Composable
private fun ExternalTtsConsentSheet(
    allowHttp: Boolean,
    onDismiss: () -> Unit,
    onAccept: () -> Unit
) {
    var remainingSeconds by remember { mutableIntStateOf(CONSENT_COUNTDOWN_SECONDS) }
    var confirmed by rememberSaveable { mutableStateOf(false) }
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(Unit) { sheetState.show() }
    LaunchedEffect(Unit) {
        while (remainingSeconds > 0) {
            delay(1_000)
            remainingSeconds--
        }
    }

    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        color = ShufangTheme.colors.canvas
    ) {
        MochiSheetHeader(
            title = stringResource(R.string.external_tts_consent_title),
            navigationIcon = {
                MochiBarIconButton(onClick = { sheetState.hide() }) {
                    ControlIcon(AppIcons.X, stringResource(R.string.close), Modifier.size(20.dp), AppColors.TextPrimary)
                }
            }
        )
        MochiSheetContent {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = stringResource(R.string.external_tts_consent_subtitle),
                    fontSize = AppType.BodySmall,
                    color = AppColors.TextSecondary
                )
                ShufangMiuixCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = ExternalTtsCardCorner,
                    insideMargin = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExternalTtsRiskItem(stringResource(R.string.external_tts_risk_send))
                        ExternalTtsRiskItem(stringResource(R.string.external_tts_risk_key))
                        ExternalTtsRiskItem(stringResource(R.string.external_tts_risk_third_party))
                        ExternalTtsRiskItem(stringResource(R.string.external_tts_risk_costs))
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ControlIcon(AppIcons.Shield, null, Modifier.size(18.dp), AppColors.TextSecondary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.external_tts_key_local),
                                fontSize = AppType.Footnote,
                                color = AppColors.TextPrimary
                            )
                        }
                    }
                }
                if (allowHttp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AppRoundedCornerShape(ExternalTtsCardCorner))
                            .background(AppColors.Destructive.copy(alpha = 0.10f))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ControlIcon(AppIcons.Warning, null, Modifier.size(18.dp), AppColors.Destructive)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.external_tts_http_warning_title),
                                fontSize = AppType.BodySmall,
                                color = AppColors.Destructive,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = stringResource(R.string.external_tts_http_warning_desc),
                            fontSize = AppType.Footnote,
                            color = AppColors.TextPrimary
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .lumiRowClickable(role = Role.Checkbox) { confirmed = !confirmed }
                        .semantics { toggleableState = ToggleableState(confirmed) }
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MochiCheckbox(checked = confirmed, onCheckedChange = null)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.external_tts_consent_checkbox),
                        fontSize = AppType.BodySmall,
                        color = AppColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                ExternalTtsPrimaryButton(
                    label = if (remainingSeconds > 0) {
                        stringResource(R.string.external_tts_consent_countdown, remainingSeconds)
                    } else {
                        stringResource(R.string.external_tts_consent_accept)
                    },
                    onClick = onAccept,
                    enabled = remainingSeconds == 0 && confirmed
                )
                ExternalTtsCancelButton(onDismiss = onDismiss)
            }
        }
    }
}

@Composable
private fun ExternalTtsHttpWarningSheet(
    onDismiss: () -> Unit,
    onAccept: () -> Unit
) {
    var confirmed by rememberSaveable { mutableStateOf(false) }
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(Unit) { sheetState.show() }

    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        color = ShufangTheme.colors.canvas
    ) {
        MochiSheetHeader(
            title = stringResource(R.string.external_tts_http_warning_title),
            navigationIcon = {
                MochiBarIconButton(onClick = { sheetState.hide() }) {
                    ControlIcon(AppIcons.X, stringResource(R.string.close), Modifier.size(20.dp), AppColors.TextPrimary)
                }
            }
        )
        MochiSheetContent {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = stringResource(R.string.external_tts_http_warning_desc),
                    fontSize = AppType.BodySmall,
                    color = AppColors.TextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .lumiRowClickable(role = Role.Checkbox) { confirmed = !confirmed }
                        .semantics { toggleableState = ToggleableState(confirmed) }
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MochiCheckbox(checked = confirmed, onCheckedChange = null)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.external_tts_http_confirm),
                        fontSize = AppType.BodySmall,
                        color = AppColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                ExternalTtsPrimaryButton(
                    label = stringResource(R.string.external_tts_http_enable),
                    onClick = onAccept,
                    enabled = confirmed
                )
                ExternalTtsCancelButton(onDismiss = onDismiss)
            }
        }
    }
}

@Composable
private fun ExternalTtsRiskItem(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(5.dp)
                .background(AppColors.Accent, CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = AppType.BodySmall, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
    }
}

private enum class PendingExternalTtsAction { Enable }

private const val CONSENT_COUNTDOWN_SECONDS = 30
