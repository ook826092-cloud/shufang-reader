@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "CyclomaticComplexMethod")

package app.shufang.reader.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.edition.editionSettingsSearchEntries
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.feature.toolbox.ToolboxLauncher
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixArrow
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixCard
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixDivider
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixSmallTitle
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixTheme
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.DisclosureChevron
import app.shufang.reader.ui.components.ShufangTextField
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppShapes
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import coil3.compose.AsyncImage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiAvatarButton

private val SettingsMiuixPageMargin = 16.dp
private val SettingsGlyphBadgeSize = 28.dp
private val SettingsGlyphBadgeRadius = 8.dp
private val SettingsBadgeGlyphSize = 16.dp
private val SettingsSectionTitleMargin = PaddingValues(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 8.dp)
private val SettingsRowDividerInset = 52.dp

/** 每行 28×28dp 连续圆角彩标取用的克制 Apple 系统色（浅色 / OLED 两档）。 */
private data class SettingsBadgeHue(val light: Color, val dark: Color)

@Composable
private fun SettingsBadgeHue.color(): Color = if (ShufangTheme.colors.isDark) dark else light

private object SettingsBadgeColors {
    val Blue = SettingsBadgeHue(Color(0xFF007AFF), Color(0xFF0A84FF))
    val Indigo = SettingsBadgeHue(Color(0xFF5856D6), Color(0xFF5E5CE6))
    val Purple = SettingsBadgeHue(Color(0xFFAF52DE), Color(0xFFBF5AF2))
    val Green = SettingsBadgeHue(Color(0xFF34C759), Color(0xFF30D158))
    val Orange = SettingsBadgeHue(Color(0xFFFF9500), Color(0xFFFF9F0A))
    val Gray = SettingsBadgeHue(Color(0xFF8E8E93), Color(0xFF98989F))
}

/**
 * Settings home：MIUI X 兜底白卡 + 紧凑单行设置项（miuix 0.9.4），
 * 顶部返回圆钮与搜索栏使用 mochi-compose 招牌件；纯冷灰 / OLED 纯黑背景 + 左缩进细线。
 */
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

    ShufangMiuixTheme {
        AdaptiveSettingsOverview(
            onBack = onNavigateBack,
            modifier = modifier,
            searchEntries = searchEntries,
            overview = {
                Spacer(Modifier.height(AppSpace.md))
                ShufangMiuixCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsMiuixPageMargin)
                ) {
                    ProfileRow(
                        uiState = uiState,
                        onSelectAvatar = selectAvatar,
                        onEditNickname = {
                            nicknameDraft = uiState.nickname
                            showNicknameDialog = true
                        }
                    )
                }
                app.shufang.reader.edition.EditionMembershipEntry()
                SettingsHomeSectionTitle(R.string.settings_home_section_tools)
                ShufangMiuixCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsMiuixPageMargin)
                ) {
                    SettingsLinkRow(
                        icon = AppIcons.FolderOpen,
                        label = stringResource(R.string.authorized_folders_title),
                        badge = SettingsBadgeColors.Blue
                    ) {
                        context.startActivity(Intent(context, AuthorizedFoldersActivity::class.java))
                    }
                    ShufangMiuixDivider(startIndent = SettingsRowDividerInset)
                    SettingsLinkRow(
                        icon = AppIcons.FileText,
                        label = stringResource(R.string.toolbox_entry_title),
                        badge = SettingsBadgeColors.Indigo
                    ) {
                        context.startActivity(ToolboxLauncher.createIntent(context))
                    }
                }
            },
            preferences = {
                app.shufang.reader.edition.EditionTagManagementSettingsEntry()
                SettingsHomeSectionTitle(R.string.settings_home_section_reading)
                ShufangMiuixCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsMiuixPageMargin)
                ) {
                    SettingsLinkRow(
                        icon = AppIcons.BookOpen,
                        label = stringResource(R.string.title_reading_settings),
                        badge = SettingsBadgeColors.Orange,
                        showRuleBadge = true
                    ) { openCategory("reading") }
                    ShufangMiuixDivider(startIndent = SettingsRowDividerInset)
                    SettingsLinkRow(
                        icon = AppIcons.Sun,
                        label = stringResource(R.string.category_display),
                        badge = SettingsBadgeColors.Blue
                    ) { openCategory("display") }
                }
                SettingsHomeSectionTitle(R.string.settings_home_section_data)
                ShufangMiuixCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsMiuixPageMargin)
                ) {
                    SettingsLinkRow(
                        icon = AppIcons.Shield,
                        label = stringResource(R.string.category_privacy),
                        badge = SettingsBadgeColors.Indigo
                    ) { openCategory("privacy") }
                    ShufangMiuixDivider(startIndent = SettingsRowDividerInset)
                    SettingsLinkRow(
                        icon = AppIcons.Archive,
                        label = stringResource(R.string.category_storage),
                        badge = SettingsBadgeColors.Green
                    ) { openCategory("storage") }
                    ShufangMiuixDivider(startIndent = SettingsRowDividerInset)
                    SettingsLinkRow(
                        icon = AppIcons.ArrowCounterClockwise,
                        label = stringResource(R.string.category_backup),
                        badge = SettingsBadgeColors.Purple
                    ) { openCategory("backup") }
                }
                SettingsHomeSectionTitle(R.string.settings_home_section_services)
                ShufangMiuixCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsMiuixPageMargin)
                ) {
                    SettingsLinkRow(
                        icon = AppIcons.Lightning,
                        label = stringResource(R.string.category_third_party_services),
                        badge = SettingsBadgeColors.Purple
                    ) { openCategory("third_party_services") }
                    ShufangMiuixDivider(startIndent = SettingsRowDividerInset)
                    SettingsLinkRow(
                        icon = AppIcons.Globe,
                        label = stringResource(R.string.remote_library_opds_title),
                        badge = SettingsBadgeColors.Blue
                    ) {
                        context.startActivity(
                            app.shufang.reader.ui.home.remote.RemoteLibraryActivity.createIntent(
                                context, app.shufang.reader.data.remote.RemoteSourceType.OPDS, null
                            )
                        )
                    }
                    ShufangMiuixDivider(startIndent = SettingsRowDividerInset)
                    SettingsLinkRow(
                        icon = AppIcons.Cloud,
                        label = stringResource(R.string.remote_library_webdav_title),
                        badge = SettingsBadgeColors.Indigo
                    ) {
                        context.startActivity(
                            app.shufang.reader.ui.home.remote.RemoteLibraryActivity.createIntent(
                                context, app.shufang.reader.data.remote.RemoteSourceType.WEBDAV, null
                            )
                        )
                    }
                }
                SettingsHomeSectionTitle(R.string.settings_home_section_about)
                ShufangMiuixCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsMiuixPageMargin)
                ) {
                    SettingsLinkRow(
                        icon = AppIcons.Pulse,
                        label = stringResource(R.string.log_center_title),
                        badge = SettingsBadgeColors.Gray
                    ) {
                        context.startActivity(Intent(context, LogCenterActivity::class.java))
                    }
                    ShufangMiuixDivider(startIndent = SettingsRowDividerInset)
                    SettingsLinkRow(
                        icon = AppIcons.Info,
                        label = stringResource(R.string.category_about),
                        badge = SettingsBadgeColors.Gray
                    ) { openCategory("about") }
                    ShufangMiuixDivider(startIndent = SettingsRowDividerInset)
                    SettingsLinkRow(
                        icon = AppIcons.Heart.regular,
                        label = stringResource(R.string.category_sponsor),
                        badge = SettingsBadgeColors.Gray
                    ) {
                        context.startActivity(Intent(context, SponsorActivity::class.java))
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
}

@Composable
private fun SettingsHomeSectionTitle(@StringRes title: Int) {
    ShufangMiuixSmallTitle(
        text = stringResource(title),
        insideMargin = SettingsSectionTitleMargin
    )
}

/** 原生 iOS 设置页圆角彩标：28×28dp 连续圆角 + 克制 Apple 系统色 + 白色细线矢量图标。 */
@Composable
private fun SettingsGlyphBadge(icon: ImageVector, badge: SettingsBadgeHue) {
    val shape = AppShapes.rounded(SettingsGlyphBadgeRadius, continuous = true)
    Box(
        modifier = Modifier
            .size(SettingsGlyphBadgeSize)
            .clip(shape)
            .background(badge.color(), shape),
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(SettingsBadgeGlyphSize),
            tint = Color.White
        )
    }
}

@Composable
private fun ProfileRow(
    uiState: SettingsUiState,
    onSelectAvatar: () -> Boolean,
    onEditNickname: () -> Unit
) {
    val colors = ShufangTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MochiAvatarButton(
            onClick = { onSelectAvatar() },
            size = 56.dp
        ) {
            val avatarUri = uiState.avatarUri
            if (avatarUri != null) {
                AsyncImage(
                    model = File(avatarUri),
                    contentDescription = stringResource(R.string.avatar),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                ControlIcon(
                    imageVector = AppIcons.UserCircle,
                    contentDescription = stringResource(R.string.default_avatar),
                    modifier = Modifier.size(30.dp),
                    tint = colors.textSecondary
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
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.tap_to_change_nickname),
                fontSize = AppType.Footnote,
                color = colors.textSecondary
            )
        }
        DisclosureChevron()
    }
}

@Composable
fun ThirdPartyServicesDetail(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    ShufangMiuixTheme {
        Column(modifier.fillMaxWidth()) {
            ShufangMiuixSmallTitle(
                text = stringResource(R.string.settings_section_services_reading),
                insideMargin = SettingsSectionTitleMargin
            )
            ShufangMiuixCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsMiuixPageMargin)
            ) {
                SettingsLinkRow(
                    icon = AppIcons.Book,
                    label = stringResource(R.string.dictionary_title),
                    badge = SettingsBadgeColors.Blue
                ) {
                    app.shufang.reader.dictionary.openDictionarySettings(context)
                }
                ShufangMiuixDivider(startIndent = SettingsRowDividerInset)
                SettingsLinkRow(
                    icon = AppIcons.Translate,
                    label = stringResource(R.string.translation_title),
                    badge = SettingsBadgeColors.Purple
                ) {
                    app.shufang.reader.translation.openTranslationSettings(context)
                }
            }

            ShufangMiuixSmallTitle(
                text = stringResource(R.string.settings_section_services_listening),
                insideMargin = SettingsSectionTitleMargin
            )
            ShufangMiuixCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsMiuixPageMargin)
            ) {
                SettingsLinkRow(
                    icon = AppIcons.SpeakerHigh,
                    label = stringResource(R.string.category_external_tts),
                    badge = SettingsBadgeColors.Orange,
                    summary = when {
                        uiState.externalTtsSettings.enabled &&
                            uiState.ttsProviderSelection == app.shufang.reader.tts.TtsProviderSelection.AiModel ->
                            stringResource(R.string.external_tts_selected_status)
                        uiState.externalTtsSettings.enabled ->
                            stringResource(R.string.external_tts_configured_status)
                        else -> stringResource(R.string.external_tts_not_configured)
                    }
                ) {
                    context.startActivity(
                        Intent(context, DetailActivity::class.java).putExtra("category", "external_tts")
                    )
                }
            }

            ShufangMiuixSmallTitle(
                text = stringResource(R.string.settings_section_services_sync),
                insideMargin = SettingsSectionTitleMargin
            )
            ShufangMiuixCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsMiuixPageMargin)
            ) {
                SettingsLinkRow(
                    icon = AppIcons.ArrowsClockwise,
                    label = stringResource(R.string.category_webdav),
                    badge = SettingsBadgeColors.Indigo,
                    summary = when {
                        uiState.webdavConfig.enabled -> stringResource(R.string.webdav_enabled_status)
                        else -> stringResource(R.string.webdav_not_configured)
                    }
                ) {
                    context.startActivity(
                        Intent(context, DetailActivity::class.java).putExtra("category", "webdav")
                    )
                }
                ShufangMiuixDivider(startIndent = SettingsRowDividerInset)
                SettingsLinkRow(
                    icon = AppIcons.Globe,
                    label = stringResource(R.string.remote_library_opds_title),
                    badge = SettingsBadgeColors.Blue
                ) {
                    context.startActivity(
                        app.shufang.reader.ui.home.remote.RemoteLibraryActivity.createIntent(
                            context, app.shufang.reader.data.remote.RemoteSourceType.OPDS, null
                        )
                    )
                }
                ShufangMiuixDivider(startIndent = SettingsRowDividerInset)
                SettingsLinkRow(
                    icon = AppIcons.Cloud,
                    label = stringResource(R.string.remote_library_webdav_title),
                    badge = SettingsBadgeColors.Indigo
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
}

@Composable
private fun SettingsLinkRow(
    icon: ImageVector,
    label: String,
    badge: SettingsBadgeHue,
    modifier: Modifier = Modifier,
    summary: String? = null,
    showRuleBadge: Boolean = false,
    onClick: () -> Unit
) {
    val endBadge: @Composable () -> Unit = if (showRuleBadge) {
        {
            val model = app.shufang.reader.ui.discovery()
            if (model.unread("cleanup") || model.unread("toc")) {
                app.shufang.reader.ui.FeatureMark("", dot = true)
            }
        }
    } else {
        {}
    }
    ShufangMiuixArrow(
        title = label,
        modifier = modifier,
        summary = summary,
        onClick = onClick,
        startAction = { SettingsGlyphBadge(icon = icon, badge = badge) },
        endContent = { endBadge() }
    )
}
