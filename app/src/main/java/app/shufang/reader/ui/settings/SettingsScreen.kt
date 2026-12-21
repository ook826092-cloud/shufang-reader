@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.edition.editionSettingsSearchEntries
import app.shufang.reader.shufang.feature.toolbox.ToolboxLauncher
import app.shufang.reader.ui.animation.shufangPressable
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.DisclosureChevron
import app.shufang.reader.ui.components.ShufangTextField
import app.shufang.reader.ui.components.SettingsTileColors
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import coil3.compose.AsyncImage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings home: cool-gray canvas, pure-white grouped cards, 0.5dp text-aligned hairlines. */
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var showNicknameDialog by remember { mutableStateOf(false) }
    var nicknameDraft by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let { selectedUri ->
            scope.launch {
                val avatarPath = withContext(Dispatchers.IO) {
                    runCatching {
                        val avatarDir = File(context.filesDir, "avatars").apply { mkdirs() }
                        val avatarFile = File(avatarDir, "avatar.jpg")
                        val temporaryFile = File(avatarDir, "avatar.jpg.tmp")
                        try {
                            val input = context.contentResolver.openInputStream(selectedUri)
                                ?: error("Unable to open selected image")
                            input.use { source ->
                                temporaryFile.outputStream().use { output -> source.copyTo(output) }
                            }
                            if (!temporaryFile.exists() || temporaryFile.length() <= 0L) {
                                error("Selected image is empty")
                            }
                            if (avatarFile.exists() && !avatarFile.delete()) {
                                error("Unable to replace avatar")
                            }
                            if (!temporaryFile.renameTo(avatarFile)) {
                                temporaryFile.copyTo(avatarFile, overwrite = true)
                                temporaryFile.delete()
                            }
                            avatarFile.absolutePath
                        } catch (error: Throwable) {
                            temporaryFile.delete()
                            throw error
                        }
                    }.getOrNull()
                }
                if (avatarPath != null) {
                    viewModel.saveAvatar(avatarPath)
                } else {
                    AppToastBus.show(resources.getString(R.string.epub_image_save_failed))
                }
            }
        }
    }

    val selectAvatar: () -> Boolean = remember(photoPicker, context) {
        {
            runCatching {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }.onFailure {
                AppToastBus.show(resources.getString(R.string.epub_image_load_failed))
            }.isSuccess
        }
    }
    val editionEntries = editionSettingsSearchEntries()
    val showAccentColor = uiState.appTheme != "material3" && !uiState.eInkModeEnabled
    val showWebdavSync = uiState.webdavConfig.enabled && uiState.webdavHasToken
    val searchEntries = remember(context, showAccentColor, showWebdavSync, selectAvatar, editionEntries) {
        settingsSearchCatalog(
            context = context,
            showAccentColor = showAccentColor,
            showGlassControls = false,
            showGlassHdr = false,
            showWebdavSyncControls = showWebdavSync,
            onEditNickname = { showNicknameDialog = true },
            onSelectAvatar = selectAvatar
        ) + editionEntries
    }

    fun openCategory(category: String) {
        context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", category))
    }

    AdaptiveSettingsOverview(
        onBack = onNavigateBack,
        modifier = modifier,
        searchEntries = searchEntries,
        overview = {
            Spacer(Modifier.height(AppSpace.sm))
            ProfileCard(
                uiState = uiState,
                onSelectAvatar = selectAvatar,
                onEditNickname = {
                    nicknameDraft = uiState.nickname
                    showNicknameDialog = true
                }
            )
            app.shufang.reader.edition.EditionMembershipEntry()
            DetailCard(modifier = Modifier.padding(top = AppSpace.lg)) {
                CategoryItem(
                    icon = AppIcons.Tile.Folders,
                    label = stringResource(R.string.authorized_folders_title),
                    tileColor = SettingsTileColors.Blue
                ) {
                    context.startActivity(Intent(context, AuthorizedFoldersActivity::class.java))
                }
                SettingsDivider(inset = SettingsDividerInset.Tile)
                CategoryItem(
                    icon = AppIcons.FileText,
                    label = stringResource(R.string.toolbox_entry_title),
                    supportingText = stringResource(R.string.toolbox_entry_summary),
                    tileColor = SettingsTileColors.Indigo
                ) {
                    context.startActivity(ToolboxLauncher.createIntent(context))
                }
            }
            Spacer(Modifier.height(AppSpace.lg))
        },
        preferences = {
            app.shufang.reader.edition.EditionTagManagementSettingsEntry()
            DetailCard {
                CategoryItem(
                    icon = AppIcons.Tile.Reading,
                    label = stringResource(R.string.title_reading_settings),
                    showRuleBadge = true,
                    tileColor = SettingsTileColors.Orange
                ) { openCategory("reading") }
                SettingsDivider(inset = SettingsDividerInset.Tile)
                CategoryItem(
                    icon = AppIcons.Tile.Display,
                    label = stringResource(R.string.category_display),
                    tileColor = SettingsTileColors.Blue
                ) { openCategory("display") }
                SettingsDivider(inset = SettingsDividerInset.Tile)
                CategoryItem(
                    icon = AppIcons.Tile.Privacy,
                    label = stringResource(R.string.category_privacy),
                    tileColor = SettingsTileColors.Indigo
                ) { openCategory("privacy") }
                SettingsDivider(inset = SettingsDividerInset.Tile)
                CategoryItem(
                    icon = AppIcons.Tile.Storage,
                    label = stringResource(R.string.category_storage),
                    tileColor = SettingsTileColors.Green
                ) { openCategory("storage") }
                SettingsDivider(inset = SettingsDividerInset.Tile)
                CategoryItem(
                    icon = AppIcons.Tile.Backup,
                    label = stringResource(R.string.category_backup),
                    tileColor = SettingsTileColors.Teal
                ) { openCategory("backup") }
            }
            Spacer(Modifier.height(AppSpace.lg))
            DetailCard {
                CategoryItem(
                    icon = AppIcons.Tile.Services,
                    label = stringResource(R.string.category_third_party_services),
                    tileColor = SettingsTileColors.Cyan
                ) { openCategory("third_party_services") }
                SettingsDivider(inset = SettingsDividerInset.Tile)
                CategoryItem(
                    icon = AppIcons.Globe,
                    label = stringResource(R.string.remote_library_opds_title),
                    supportingText = stringResource(R.string.remote_library_settings_opds_summary),
                    tileColor = SettingsTileColors.Cyan
                ) {
                    context.startActivity(
                        app.shufang.reader.ui.home.remote.RemoteLibraryActivity.createIntent(
                            context, app.shufang.reader.data.remote.RemoteSourceType.OPDS, null
                        )
                    )
                }
                SettingsDivider(inset = SettingsDividerInset.Tile)
                CategoryItem(
                    icon = AppIcons.Cloud,
                    label = stringResource(R.string.remote_library_webdav_title),
                    supportingText = stringResource(R.string.remote_library_settings_webdav_summary),
                    tileColor = SettingsTileColors.Cyan
                ) {
                    context.startActivity(
                        app.shufang.reader.ui.home.remote.RemoteLibraryActivity.createIntent(
                            context, app.shufang.reader.data.remote.RemoteSourceType.WEBDAV, null
                        )
                    )
                }
            }
            Spacer(Modifier.height(AppSpace.lg))
            DetailCard {
                CategoryItem(
                    icon = AppIcons.Pulse,
                    label = stringResource(R.string.log_center_title),
                    supportingText = stringResource(R.string.log_center_entry_desc),
                    tileColor = SettingsTileColors.Gray
                ) {
                    context.startActivity(Intent(context, LogCenterActivity::class.java))
                }
                SettingsDivider(inset = SettingsDividerInset.Tile)
                CategoryItem(
                    icon = AppIcons.Tile.About,
                    label = stringResource(R.string.category_about),
                    tileColor = SettingsTileColors.Gray
                ) { openCategory("about") }
                SettingsDivider(inset = SettingsDividerInset.Tile)
                CategoryItem(
                    icon = AppIcons.Tile.Sponsor,
                    label = stringResource(R.string.category_sponsor),
                    tileColor = SettingsTileColors.Gray
                ) {
                    context.startActivity(Intent(context, SponsorActivity::class.java))
                }
                SettingsDivider(inset = SettingsDividerInset.Tile)
                CategoryItem(
                    icon = AppIcons.Tile.Feedback,
                    label = stringResource(R.string.category_feedback),
                    tileColor = SettingsTileColors.Gray
                ) {
                    context.startActivity(Intent(context, FeedbackActivity::class.java))
                }
            }
            Spacer(Modifier.height(AppSpace.lg))
        }
    )

    if (showNicknameDialog) {
        SettingsAlertDialog(
            visible = true,
            title = stringResource(R.string.edit_nickname),
            onDismissRequest = { showNicknameDialog = false },
            confirmLabel = stringResource(R.string.confirm),
            confirmEnabled = nicknameDraft.isNotBlank(),
            onConfirm = {
                viewModel.saveNickname(nicknameDraft)
                showNicknameDialog = false
            },
            dismissLabel = stringResource(R.string.cancel)
        ) {
            ShufangTextField(
                value = nicknameDraft,
                onValueChange = { nicknameDraft = it },
                label = { Text(stringResource(R.string.nickname_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ProfileCard(
    uiState: SettingsUiState,
    onSelectAvatar: () -> Boolean,
    onEditNickname: () -> Unit
) {
    DetailCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .padding(horizontal = SettingsRowHorizontalPadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val avatarInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .shufangPressable(avatarInteraction, pressedScale = 0.94f)
                    .clip(CircleShape)
                    .background(AppColors.BgGray)
                    .border(0.5.dp, AppColors.Divider, CircleShape)
                    .clickable(
                        interactionSource = avatarInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = { onSelectAvatar() }
                    ),
                contentAlignment = Alignment.Center
            ) {
                val avatarUri = uiState.avatarUri
                if (avatarUri != null) {
                    AsyncImage(
                        model = File(avatarUri),
                        contentDescription = stringResource(R.string.avatar),
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        AppIcons.UserCircle,
                        stringResource(R.string.default_avatar),
                        tint = AppColors.TextSecondary,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(AppRoundedCornerShape(10.dp))
                    .lumiRowClickable(onClick = onEditNickname)
                    .padding(vertical = 8.dp)
            ) {
                Text(
                    text = uiState.nickname,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.tap_to_change_nickname),
                    fontSize = AppType.Footnote,
                    color = AppColors.TextSecondary
                )
            }
            DisclosureChevron()
        }
    }
}

@Composable
fun ThirdPartyServicesDetail(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    Column(modifier.fillMaxWidth()) {
        SettingsSectionTitle(stringResource(R.string.settings_section_services_reading), "services_reading")
        DetailCard {
            CategoryItem(
                label = stringResource(R.string.dictionary_title),
                supportingText = stringResource(R.string.dictionary_management_intro)
            ) {
                app.shufang.reader.dictionary.openDictionarySettings(context)
            }
            SettingsDivider()
            CategoryItem(
                label = stringResource(R.string.translation_title),
                supportingText = stringResource(R.string.translation_description)
            ) {
                app.shufang.reader.translation.openTranslationSettings(context)
            }
        }

        SettingsSectionTitle(stringResource(R.string.settings_section_services_listening), "services_listening")
        DetailCard {
            CategoryItem(
                label = stringResource(R.string.category_external_tts),
                supportingText = when {
                    uiState.externalTtsSettings.enabled &&
                        uiState.ttsProviderSelection == app.shufang.reader.tts.TtsProviderSelection.AiModel ->
                        stringResource(R.string.external_tts_selected_status)
                    uiState.externalTtsSettings.enabled ->
                        stringResource(R.string.external_tts_configured_status)
                    else -> stringResource(R.string.external_tts_not_configured)
                }
            ) {
                context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "external_tts"))
            }
        }

        SettingsSectionTitle(stringResource(R.string.settings_section_services_sync), "services_sync")
        DetailCard {
            CategoryItem(
                label = stringResource(R.string.category_webdav),
                supportingText = when {
                    uiState.webdavConfig.enabled -> stringResource(R.string.webdav_enabled_status)
                    else -> stringResource(R.string.webdav_not_configured)
                }
            ) {
                context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "webdav"))
            }
            SettingsDivider(inset = SettingsDividerInset.Tile)
            CategoryItem(
                icon = AppIcons.Globe,
                label = stringResource(R.string.remote_library_opds_title),
                supportingText = stringResource(R.string.remote_library_settings_opds_summary),
                tileColor = SettingsTileColors.Cyan
            ) {
                context.startActivity(
                    app.shufang.reader.ui.home.remote.RemoteLibraryActivity.createIntent(
                        context, app.shufang.reader.data.remote.RemoteSourceType.OPDS, null
                    )
                )
            }
            SettingsDivider(inset = SettingsDividerInset.Tile)
            CategoryItem(
                icon = AppIcons.Cloud,
                label = stringResource(R.string.remote_library_webdav_title),
                supportingText = stringResource(R.string.remote_library_settings_webdav_summary),
                tileColor = SettingsTileColors.Cyan
            ) {
                context.startActivity(
                    app.shufang.reader.ui.home.remote.RemoteLibraryActivity.createIntent(
                        context, app.shufang.reader.data.remote.RemoteSourceType.WEBDAV, null
                    )
                )
            }
        }
        Spacer(Modifier.height(AppSpace.lg))
    }
}

/** One settings row: colored icon tile (or plain glyph), title, optional subtitle, value and chevron. */
@NonRestartableComposable
@Composable
internal fun CategoryItem(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    supportingText: String? = null,
    tileColor: Color? = null,
    value: String? = null,
    showRuleBadge: Boolean = false,
    onClick: () -> Unit
) {
    val badge: (@Composable () -> Unit)? = if (showRuleBadge) {
        {
            val model = app.shufang.reader.ui.discovery()
            if (model.unread("cleanup") || model.unread("toc")) {
                app.shufang.reader.ui.FeatureMark("", dot = true)
            }
        }
    } else {
        null
    }
    SettingsRow(
        title = label,
        modifier = modifier,
        subtitle = supportingText,
        icon = icon,
        iconTileColor = if (icon != null) tileColor else null,
        value = value,
        showChevron = true,
        badge = badge,
        onClick = onClick
    )
}
