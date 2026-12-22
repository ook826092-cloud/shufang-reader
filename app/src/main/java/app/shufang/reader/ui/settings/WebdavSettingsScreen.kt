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

package app.shufang.reader.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.domain.model.WebdavConfig
import app.shufang.reader.domain.model.WebdavSyncContent
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.components.LumiMorphText
import app.shufang.reader.ui.components.RequestLocalNetworkPermission
import app.shufang.reader.ui.components.ShufangReveal
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListDivider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ─── Status page ────────────────────────────────────────────────────

@Composable
fun WebdavSettingsDetail(
    viewModel: SettingsViewModel,
    requestLocalNetworkPermission: RequestLocalNetworkPermission,
    onOpenLogs: () -> Unit = {},
    onConfigure: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val config = uiState.webdavConfig
    val isEnabled = config.enabled
    val hasToken = uiState.webdavHasToken
    val lastSyncText = if (config.lastSyncTime > 0) {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        stringResource(R.string.webdav_last_sync_time, fmt.format(Date(config.lastSyncTime)))
    } else {
        stringResource(R.string.webdav_not_configured)
    }
    val listColors = MochiListDefaults.colors(divider = AppColors.Divider)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpace.page, vertical = AppSpace.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpace.md)
    ) {
        WebdavStatusCard(
            isEnabled = isEnabled,
            lastSyncText = lastSyncText,
            isSyncing = uiState.isWebdavSyncing
        )

        if (!isEnabled) {
            WebdavPrimaryButton(
                label = stringResource(R.string.webdav_configure),
                onClick = onConfigure
            )
        }

        ShufangReveal(isEnabled && hasToken) {
            MochiListSection(colors = listColors) {
                WebdavSyncModeSelector(
                    selectedMode = config.syncMode,
                    onModeChange = { viewModel.saveWebdavSyncMode(it) }
                )
                WebdavSyncContentHeader()
                WebdavSyncContentRow(
                    title = stringResource(R.string.webdav_sync_content_books),
                    description = stringResource(R.string.webdav_sync_content_books_description),
                    checked = config.syncBookFiles,
                    onCheckedChange = { viewModel.setWebdavSyncContent(WebdavSyncContent.BOOK_FILES, it) }
                )
                WebdavSyncContentRow(
                    title = stringResource(R.string.webdav_sync_content_profile_settings),
                    description = stringResource(R.string.webdav_sync_content_profile_settings_description),
                    checked = config.syncProfileAndSettings,
                    onCheckedChange = { viewModel.setWebdavSyncContent(WebdavSyncContent.PROFILE_AND_SETTINGS, it) }
                )
                WebdavSyncContentRow(
                    title = stringResource(R.string.webdav_sync_content_library),
                    description = stringResource(R.string.webdav_sync_content_library_description),
                    checked = config.syncLibraryOrganization,
                    onCheckedChange = { viewModel.setWebdavSyncContent(WebdavSyncContent.LIBRARY_ORGANIZATION, it) }
                )
                WebdavSyncContentRow(
                    title = stringResource(R.string.webdav_sync_content_reading_data),
                    description = stringResource(R.string.webdav_sync_content_reading_data_description),
                    checked = config.syncReadingData,
                    onCheckedChange = { viewModel.setWebdavSyncContent(WebdavSyncContent.READING_DATA, it) }
                )
                if (config.syncReadingData) {
                    WebdavSyncContentRow(
                        title = stringResource(R.string.webdav_progress_only_title),
                        description = stringResource(R.string.webdav_progress_only_description),
                        checked = config.syncReadingProgressOnly,
                        onCheckedChange = { viewModel.setWebdavSyncContent(WebdavSyncContent.READING_PROGRESS_ONLY, it) }
                    )
                }
            }
        }

        ShufangReveal(isEnabled) {
            MochiListSection(colors = listColors) {
                if (hasToken) {
                    WebdavSecondaryButton(
                        label = stringResource(
                            if (uiState.webdavTesting) R.string.webdav_test_running
                            else R.string.webdav_test_connection
                        ),
                        icon = AppIcons.Pulse,
                        enabled = !uiState.webdavTesting,
                        onClick = {
                            requestLocalNetworkPermission(
                                config.serverUrl,
                                viewModel::testWebdavConnection,
                                viewModel::showWebdavTestLocalNetworkPermissionRequired
                            )
                        }
                    )
                    if (uiState.webdavTestResult.isNotBlank()) {
                        Text(
                            text = uiState.webdavTestResult,
                            fontSize = AppType.Caption,
                            color = if (uiState.webdavTestSucceeded) AppColors.TextSecondary
                            else AppColors.Destructive,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    WebdavSecondaryButton(
                        label = stringResource(R.string.webdav_sync_now),
                        icon = AppIcons.ArrowsClockwise,
                        onClick = {
                            if (!uiState.isWebdavSyncing) {
                                requestLocalNetworkPermission(
                                    config.serverUrl,
                                    viewModel::syncWebdavNow,
                                    viewModel::showWebdavSyncLocalNetworkPermissionRequired
                                )
                            }
                        }
                    )
                    if (uiState.webdavSyncResult.isNotBlank()) {
                        Text(
                            text = uiState.webdavSyncResult,
                            fontSize = AppType.Caption,
                            color = if (uiState.webdavSyncSucceeded) AppColors.TextSecondary else AppColors.Destructive,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                WebdavSecondaryButton(
                    label = stringResource(R.string.webdav_status_view_logs),
                    icon = AppIcons.FileText,
                    onClick = onOpenLogs
                )
                WebdavSecondaryButton(
                    label = stringResource(R.string.webdav_disable),
                    icon = AppIcons.CloudSlash,
                    onClick = { viewModel.disableWebdav(clearKey = false) }
                )
                WebdavSecondaryButton(
                    label = stringResource(R.string.webdav_clear_config),
                    icon = AppIcons.Trash,
                    destructive = true,
                    onClick = { viewModel.clearWebdavConfig() }
                )
            }
        }

        WebdavDisclosureCard()
        Spacer(Modifier.height(32.dp))
    }
}

// ─── Configuration page ─────────────────────────────────────────────

@Composable
fun WebdavConfigurationDetail(
    viewModel: SettingsViewModel,
    requestLocalNetworkPermission: RequestLocalNetworkPermission,
    onSaved: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentConfig = uiState.webdavConfig
    val hasToken = uiState.webdavHasToken

    var draftServerUrl by rememberSaveable { mutableStateOf(currentConfig.serverUrl) }
    var draftUsername by rememberSaveable { mutableStateOf(currentConfig.username) }
    var draftSyncPath by rememberSaveable { mutableStateOf(currentConfig.syncPath) }
    var password by rememberSaveable { mutableStateOf("") }
    var serverUrlError by rememberSaveable { mutableStateOf(false) }
    var usernameError by rememberSaveable { mutableStateOf(false) }

    fun saveConfiguration() {
        val config = WebdavConfig(
            enabled = true,
            serverUrl = draftServerUrl.trim(),
            username = draftUsername.trim(),
            syncPath = draftSyncPath.trim().ifEmpty { WebdavConfig.DEFAULT_SYNC_PATH },
            lastSyncTime = currentConfig.lastSyncTime,
            syncMode = currentConfig.syncMode,
            syncBookFiles = currentConfig.syncBookFiles,
            syncProfileAndSettings = currentConfig.syncProfileAndSettings,
            syncLibraryOrganization = currentConfig.syncLibraryOrganization,
            syncReadingData = currentConfig.syncReadingData,
            syncReadingProgressOnly = currentConfig.syncReadingProgressOnly
        )
        viewModel.enableWebdav(config, password)
        onSaved()
    }

    fun validateAndSave() {
        serverUrlError = false
        usernameError = false
        var valid = true

        if (draftServerUrl.isBlank()) {
            serverUrlError = true
            valid = false
        }
        if (draftUsername.isBlank()) {
            usernameError = true
            valid = false
        }
        if (!valid) return

        requestLocalNetworkPermission(
            draftServerUrl,
            { saveConfiguration() },
            viewModel::showWebdavLocalNetworkPermissionRequired
        )
    }

    val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpace.page, vertical = AppSpace.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpace.md)
    ) {
        MochiListSection(colors = listColors) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                WebdavFormField(
                    label = stringResource(R.string.webdav_server_url_label),
                    value = draftServerUrl,
                    onValueChange = { draftServerUrl = it; serverUrlError = false },
                    placeholder = stringResource(R.string.webdav_server_url_hint),
                    supportingText = stringResource(R.string.webdav_server_url_help),
                    isError = serverUrlError,
                    errorText = stringResource(R.string.webdav_required_fields),
                    keyboardType = KeyboardType.Uri,
                    modifier = Modifier.settingsSearchAnchor(R.string.webdav_server_url_label).fillMaxWidth()
                )
                WebdavFormField(
                    label = stringResource(R.string.webdav_username_label),
                    value = draftUsername,
                    onValueChange = { draftUsername = it; usernameError = false },
                    isError = usernameError,
                    errorText = stringResource(R.string.webdav_required_fields),
                    modifier = Modifier.settingsSearchAnchor(R.string.webdav_username_label).fillMaxWidth()
                )
                WebdavFormField(
                    label = stringResource(R.string.webdav_password_label),
                    value = password,
                    onValueChange = { password = it },
                    placeholder = stringResource(R.string.webdav_password_hint),
                    supportingText = if (hasToken) stringResource(R.string.webdav_token_saved) else null,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    secure = true,
                    modifier = Modifier.settingsSearchAnchor(R.string.webdav_password_label).fillMaxWidth()
                )
                WebdavFormField(
                    label = stringResource(R.string.webdav_sync_path_hint),
                    value = draftSyncPath,
                    onValueChange = { draftSyncPath = it },
                    modifier = Modifier.settingsSearchAnchor(R.string.webdav_sync_path_hint).fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.webdav_token_storage_notice),
                    fontSize = AppType.Caption,
                    color = AppColors.TextSecondary
                )
            }
        }

        Spacer(Modifier.height(AppSpace.sm))

        WebdavPrimaryButton(
            label = stringResource(R.string.webdav_enable),
            onClick = ::validateAndSave
        )
    }
}

// ─── Shared components ──────────────────────────────────────────────

@Composable
private fun WebdavFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    errorText: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    secure: Boolean = false
) {
    val focusManager = LocalFocusManager.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            color = AppColors.TextSecondary,
            fontSize = AppType.Footnote,
            fontWeight = FontWeight.Medium
        )
        MochiTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = placeholder.orEmpty(),
            singleLine = true,
            secure = secure,
            error = if (isError) errorText else null,
            supportingText = if (isError) null else supportingText,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction,
                autoCorrectEnabled = false
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                onDone = { focusManager.clearFocus() }
            )
        )
    }
}

@Composable
private fun WebdavStatusCard(
    isEnabled: Boolean,
    lastSyncText: String,
    isSyncing: Boolean
) {
    val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
    val tone = if (isEnabled) AppColors.Accent else AppColors.TextSecondary
    MochiListSection(colors = listColors) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlIcon(
                imageVector = if (isEnabled) AppIcons.CheckCircle else AppIcons.CloudSlash,
                contentDescription = null,
                tint = tone,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.webdav_status_card_title),
                    fontSize = AppType.Body,
                    fontWeight = FontWeight.Medium,
                    color = AppColors.TextPrimary
                )
                LumiMorphText(
                    text = if (isSyncing) stringResource(R.string.webdav_syncing)
                    else if (isEnabled) stringResource(R.string.webdav_enabled_status)
                    else stringResource(R.string.webdav_not_configured),
                    fontSize = AppType.Footnote,
                    color = AppColors.TextSecondary
                )
                LumiMorphText(
                    text = lastSyncText,
                    fontSize = AppType.Caption,
                    color = AppColors.TextSecondary
                )
            }
            if (isSyncing) {
                MochiActivityIndicator(size = 18.dp, color = AppColors.Accent)
            }
        }
    }
}

@Composable
private fun WebdavPrimaryButton(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val filled = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
    MochiButton(
        onClick = onClick,
        enabled = enabled,
        style = MochiButtonStyle.Filled,
        colors = filled.copy(
            container = AppColors.Accent,
            content = AppColors.OnAccent,
            disabledContainer = AppColors.BgGray,
            disabledContent = AppColors.TextSecondary
        ),
        cornerRadius = 14.dp,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).semantics(mergeDescendants = true) {},
        minHeight = 50.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
    ) {
        Text(
            text = label,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) AppColors.OnAccent else AppColors.TextSecondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WebdavSecondaryButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val contentColor = when {
        destructive -> AppColors.Destructive
        enabled -> AppColors.TextPrimary
        else -> AppColors.TextSecondary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .mochiListDivider(inset = 16.dp)
            .heightIn(min = 52.dp)
            .shelfPress(interaction, enabled = enabled, pressedScale = 0.985f, label = "webdavActionRow")
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            tint = if (destructive) AppColors.Destructive else AppColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            fontSize = AppType.Body,
            color = contentColor
        )
    }
}

@Composable
private fun WebdavDisclosureCard() {
    val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
    MochiListSection(colors = listColors) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ControlIcon(
                    imageVector = AppIcons.ArrowsClockwise,
                    contentDescription = null,
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.size(AppSpace.sm))
                Text(
                    text = stringResource(R.string.webdav_third_party_title),
                    fontSize = AppType.BodySmall,
                    color = AppColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = stringResource(R.string.webdav_third_party_notice),
                fontSize = AppType.Footnote,
                color = AppColors.TextSecondary
            )
        }
    }
}

// ─── Sync mode / content selectors ──────────────────────────────────

@Composable
private fun WebdavSyncModeSelector(
    selectedMode: String,
    onModeChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .settingsSearchAnchor(R.string.webdav_sync_mode_label)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.webdav_sync_mode_label),
            fontSize = AppType.Footnote,
            color = AppColors.TextSecondary
        )
        Spacer(Modifier.height(AppSpace.sm))
        val modes = listOf("auto", "manual")
        MochiSegmentedControl(
            selectedIndex = modes.indexOf(selectedMode).coerceAtLeast(0),
            onSelect = { onModeChange(modes[it]) },
            items = persistentListOf(
                stringResource(R.string.webdav_sync_mode_auto),
                stringResource(R.string.webdav_sync_mode_manual)
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun WebdavSyncContentHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .mochiListDivider(inset = 16.dp)
            .settingsSearchAnchor(R.string.webdav_sync_content_title)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
    ) {
        Text(
            text = stringResource(R.string.webdav_sync_content_title),
            fontSize = AppType.Footnote,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.TextSecondary
        )
        Text(
            text = stringResource(R.string.webdav_sync_content_description),
            fontSize = AppType.Caption,
            color = AppColors.TextSecondary,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun WebdavSyncContentRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .mochiListDivider(inset = 16.dp)
            .heightIn(min = 56.dp)
            .shelfPress(interaction, pressedScale = 0.985f, label = "webdavSyncContentRow")
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                role = Role.Checkbox,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = AppType.Body,
                color = AppColors.TextPrimary
            )
            Text(
                text = description,
                fontSize = AppType.Footnote,
                color = AppColors.TextSecondary
            )
        }
        Spacer(Modifier.width(12.dp))
        MochiCheckbox(checked = checked, onCheckedChange = null)
    }
}
