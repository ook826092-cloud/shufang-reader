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

package app.shufang.reader.ui.home.remote

import app.shufang.reader.ui.components.AppToastBus

import app.shufang.reader.ui.components.CollapsingPageScaffold
import app.shufang.reader.ui.components.LocalCollapsingPageTopInset

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.data.remote.RemoteErrorKind
import app.shufang.reader.data.remote.RemoteSource
import app.shufang.reader.data.remote.RemoteSourceType
import app.shufang.reader.ui.components.AppBottomSheet
import app.shufang.reader.ui.components.DisclosureChevron
import app.shufang.reader.ui.components.RequestLocalNetworkPermission
import app.shufang.reader.ui.components.SwipeRevealItem
import app.shufang.reader.ui.components.progressiveBlurEnabled
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalLiquidGlassCapability
import app.shufang.reader.ui.theme.LocalReduceTransparency
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListDivider
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows

private val RemoteSourceRowDividerInset = 52.dp

@Composable
internal fun RemoteSourceListScreen(
    type: RemoteSourceType,
    sources: List<RemoteSource>,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (RemoteSource) -> Unit,
    onEdit: (RemoteSource) -> Unit,
    onDelete: (RemoteSource) -> Unit,
    onFeedback: () -> Unit
) {
    var pendingDelete by remember { mutableStateOf<RemoteSource?>(null) }
    Box(modifier = Modifier.fillMaxSize()) {
        CollapsingPageScaffold(
            drawContentBehindHeader = true,
            title = stringResource(if (type == RemoteSourceType.WEBDAV) R.string.remote_library_webdav_title else R.string.remote_library_opds_title),
            onBack = onBack
        ) {
            val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = AppSpace.md,
                    end = AppSpace.md,
                    top = LocalCollapsingPageTopInset.current + AppSpace.sm,
                    bottom = 128.dp
                )
            ) {
                if (sources.isEmpty()) {
                    item(key = "empty") { RemoteSourcesEmptyCard(type = type) }
                } else {
                    mochiListSection(key = "sources", colors = listColors) {
                        rows(sources, key = { it.id }) { source ->
                            RemoteSourceRow(
                                source = source,
                                onOpen = { onOpen(source) },
                                onEdit = { onEdit(source) },
                                onDelete = { pendingDelete = source }
                            )
                        }
                    }
                }
                if (type == RemoteSourceType.OPDS) {
                    item(key = "feedback_hint") {
                        Text(
                            text = stringResource(R.string.remote_library_feedback_hint),
                            color = AppColors.TextSecondary,
                            fontSize = AppType.Caption,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(top = AppSpace.md).padding(horizontal = AppSpace.xs)
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = AppSpace.md, bottom = AppSpace.sm),
            horizontalArrangement = Arrangement.spacedBy(AppSpace.sm),
            verticalAlignment = Alignment.Top
        ) {
            val filledColors = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
            if (type == RemoteSourceType.OPDS) {
                Column(
                    modifier = Modifier.widthIn(max = 180.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    MochiButton(
                        onClick = onFeedback,
                        style = MochiButtonStyle.Filled,
                        colors = filledColors.copy(
                            container = AppColors.Accent,
                            content = AppColors.OnAccent,
                            disabledContainer = AppColors.BgGray,
                            disabledContent = AppColors.TextSecondary
                        ),
                        modifier = Modifier.fillMaxWidth().height(56.dp).semantics(mergeDescendants = true) {},
                        minHeight = 56.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        ControlIcon(AppIcons.Bug, contentDescription = null, tint = AppColors.OnAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(AppSpace.xs))
                        Text(
                            text = stringResource(R.string.remote_library_feedback),
                            color = AppColors.OnAccent,
                            fontSize = AppType.BodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            MochiIconButton(
                onClick = onAdd,
                modifier = Modifier.semantics(mergeDescendants = true) {},
                style = MochiButtonStyle.Filled,
                colors = filledColors.copy(
                    container = AppColors.Accent,
                    content = AppColors.OnAccent,
                    disabledContainer = AppColors.BgGray,
                    disabledContent = AppColors.TextSecondary
                ),
                size = 56.dp
            ) {
                ControlIcon(
                    imageVector = AppIcons.Plus,
                    contentDescription = stringResource(R.string.remote_library_add),
                    tint = AppColors.OnAccent,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
    pendingDelete?.let { source ->
        MochiDialog(
            visible = true,
            onDismissRequest = { pendingDelete = null },
            title = stringResource(R.string.remote_library_delete),
            message = stringResource(R.string.remote_library_delete_confirm, source.name),
            actions = persistentListOf(
                MochiDialogAction(
                    label = stringResource(R.string.delete),
                    role = MochiDialogActionRole.Destructive,
                    onClick = {
                        pendingDelete = null
                        onDelete(source)
                    }
                ),
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                    onClick = { pendingDelete = null }
                )
            )
        )
    }
}

@Composable
private fun RemoteSourceRow(
    source: RemoteSource,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    SwipeRevealItem(
        onEdit = onEdit,
        onDelete = onDelete,
        onClick = onOpen,
        modifier = Modifier.mochiListDivider(inset = RemoteSourceRowDividerInset)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(start = AppSpace.md, top = 10.dp, bottom = 10.dp, end = AppSpace.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlIcon(
                imageVector = if (source.type == RemoteSourceType.WEBDAV) AppIcons.Cloud else AppIcons.Globe,
                contentDescription = null,
                tint = AppColors.Accent,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = source.name,
                    color = AppColors.TextPrimary,
                    fontSize = AppType.Body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = source.url,
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Footnote,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DisclosureChevron()
        }
    }
}

/** First-run placeholder: what this page is for, so an empty list never looks broken. */
@Composable
private fun RemoteSourcesEmptyCard(type: RemoteSourceType) {
    MochiEmptyState(
        title = stringResource(R.string.remote_library_empty),
        message = stringResource(
            if (type == RemoteSourceType.WEBDAV) R.string.remote_library_empty_detail_webdav
            else R.string.remote_library_empty_detail_opds
        ),
        icon = {
            ControlIcon(
                imageVector = if (type == RemoteSourceType.WEBDAV) AppIcons.Cloud else AppIcons.Globe,
                contentDescription = null,
                tint = AppColors.Accent,
                modifier = Modifier.size(32.dp)
            )
        },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun RemoteEmptyState(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val action: (@Composable () -> Unit)? = if (actionLabel != null && onAction != null) {
        {
            val filled = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
            MochiButton(
                onClick = onAction,
                style = MochiButtonStyle.Filled,
                colors = filled.copy(
                    container = AppColors.Accent,
                    content = AppColors.OnAccent,
                    disabledContainer = AppColors.BgGray,
                    disabledContent = AppColors.TextSecondary
                ),
                minHeight = 44.dp,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = AppColors.OnAccent,
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    } else null
    MochiEmptyState(
        title = message,
        modifier = modifier.fillMaxWidth(),
        action = action
    )
}

/**
 * Add / edit a source. The connection is tested before saving so a broken address never lands
 * in the list. Fields use the mochi-compose iOS text field, grouped in one white card.
 */
@Composable
internal fun RemoteSourceFormScreen(
    type: RemoteSourceType,
    existing: RemoteSource?,
    hasSavedPassword: Boolean,
    requestLocalNetworkPermission: RequestLocalNetworkPermission,
    loadSyncAccount: suspend () -> Triple<String, String, String?>?,
    onTestAndSave: suspend (name: String, url: String, username: String, password: String) -> RemoteErrorKind?,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val resources = androidx.compose.ui.platform.LocalResources.current
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var url by rememberSaveable { mutableStateOf(existing?.url.orEmpty()) }
    var username by rememberSaveable { mutableStateOf(existing?.username.orEmpty()) }
    var password by rememberSaveable { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var showLegalNotice by rememberSaveable { mutableStateOf(false) }
    var confirmationSeconds by rememberSaveable { mutableStateOf(5) }
    var error by remember { mutableStateOf<RemoteErrorKind?>(null) }
    var urlError by remember { mutableStateOf(false) }
    val isHttp = url.trim().startsWith("http://", ignoreCase = true)

    LaunchedEffect(showLegalNotice) {
        if (showLegalNotice) {
            confirmationSeconds = 5
            while (confirmationSeconds > 0) {
                delay(1_000)
                confirmationSeconds -= 1
            }
        }
    }

    fun submit() {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", true) && !trimmed.startsWith("https://", true)) {
            urlError = true
            return
        }
        showLegalNotice = true
    }

    fun confirmLegalNotice() {
        if (confirmationSeconds > 0 || testing) return
        val trimmed = url.trim()
        showLegalNotice = false
        error = null
        requestLocalNetworkPermission(
            trimmed,
            {
                testing = true
                scope.launch {
                    val result = onTestAndSave(name, trimmed, username, password)
                    testing = false
                    if (result == null) {
                        onSaved()
                    } else if (result == RemoteErrorKind.REPORTED_BLOCKED) {
                        AppToastBus.show(resources.getString(R.string.remote_error_reported_blocked), long = true)
                    } else {
                        error = result
                    }
                }
            },
            { error = RemoteErrorKind.LOCAL_NETWORK_PERMISSION }
        )
    }

    val progressiveBlur = progressiveBlurEnabled(
        LocalLiquidGlassCapability.current.supported, LocalEInkMode.current, LocalReduceTransparency.current
    )
    val blurBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
    val urlPlaceholder = stringResource(
        if (type == RemoteSourceType.WEBDAV) R.string.remote_library_url_hint_webdav else R.string.remote_library_url_hint_opds
    )
    Box(modifier = Modifier.fillMaxSize().imePadding()) {
        CollapsingPageScaffold(
            drawContentBehindHeader = true,
            title = stringResource(if (existing == null) R.string.remote_library_add else R.string.remote_library_edit),
            onBack = onBack,
            pinnedContent = {
                Text(stringResource(if (type == RemoteSourceType.WEBDAV) R.string.import_webdav else R.string.import_opds),
                    color = AppColors.TextSecondary, fontSize = AppType.Caption,
                    modifier = Modifier.padding(horizontal = AppSpace.lg, vertical = AppSpace.xs))
            }
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(if (progressiveBlur) Modifier.layerBackdrop(blurBackdrop) else Modifier)
                    .verticalScroll(rememberScrollState())
                    .padding(top = LocalCollapsingPageTopInset.current)
                    .padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpace.md)
            ) {
                val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
                MochiListSection(colors = listColors) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(AppSpace.md),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (type == RemoteSourceType.WEBDAV && existing == null) {
                            val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
                            MochiButton(
                                onClick = {
                                    scope.launch {
                                        loadSyncAccount()?.let { (syncUrl, syncUser, syncPassword) ->
                                            url = syncUrl
                                            username = syncUser
                                            if (syncPassword != null) password = syncPassword
                                            urlError = false
                                        }
                                    }
                                },
                                style = MochiButtonStyle.Tonal,
                                colors = tonal.copy(
                                    container = AppColors.BgGray,
                                    content = AppColors.TextPrimary,
                                    disabledContainer = AppColors.BgGray,
                                    disabledContent = AppColors.TextSecondary
                                ),
                                cornerRadius = 14.dp,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {},
                                minHeight = 48.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                            ) {
                                ControlIcon(AppIcons.Cloud, contentDescription = null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(AppSpace.sm))
                                Text(
                                    text = stringResource(R.string.remote_library_use_sync_account),
                                    color = AppColors.TextPrimary,
                                    fontSize = AppType.BodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        RemoteTextField(
                            label = stringResource(R.string.remote_library_name_label),
                            value = name,
                            onValueChange = { name = it },
                            placeholder = stringResource(R.string.remote_library_name_hint)
                        )
                        RemoteTextField(
                            label = stringResource(R.string.remote_library_url_label),
                            value = url,
                            onValueChange = { url = it; urlError = false },
                            placeholder = urlPlaceholder,
                            isError = urlError,
                            supportingText = if (urlError) stringResource(R.string.remote_error_invalid_url) else null,
                            keyboardType = KeyboardType.Uri
                        )
                        RemoteTextField(
                            label = stringResource(R.string.remote_library_username_label),
                            value = username,
                            onValueChange = { username = it },
                            keyboardType = KeyboardType.Email
                        )
                        RemoteTextField(
                            label = stringResource(R.string.remote_library_password_label),
                            value = password,
                            onValueChange = { password = it },
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                            onImeAction = ::submit,
                            supportingText = if (hasSavedPassword && password.isEmpty()) {
                                stringResource(R.string.remote_library_password_saved)
                            } else null,
                            secure = true
                        )
                        if (isHttp && (password.isNotEmpty() || hasSavedPassword)) {
                            RemoteInlineNotice(stringResource(R.string.remote_library_http_warning))
                        }
                    }
                }
                error?.let { kind -> RemoteInlineNotice(stringResource(kind.messageRes()), isError = true) }
                Text(
                    text = stringResource(R.string.remote_library_legal_notice),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Caption,
                    modifier = Modifier.padding(horizontal = AppSpace.xs)
                )
                Spacer(Modifier.height(RemoteBottomBarContentPadding))
            }
        }
        RemoteBottomBar(blurBackdrop = blurBackdrop) {
            RemotePrimaryButton(
                text = stringResource(if (testing) R.string.remote_library_testing else R.string.remote_library_test_and_save),
                enabled = !testing && url.isNotBlank(),
                floating = true,
                onClick = ::submit,
                leading = if (testing) {
                    {
                        MochiActivityIndicator(size = 20.dp, color = AppColors.TextSecondary)
                    }
                } else null
            )
        }
    }
    if (showLegalNotice) RemoteLibraryLegalSheet(
        confirmationSeconds = confirmationSeconds,
        enabled = confirmationSeconds == 0 && !testing,
        onDismiss = { showLegalNotice = false },
        onConfirm = ::confirmLegalNotice
    )
}

@Composable
private fun RemoteLibraryLegalSheet(
    confirmationSeconds: Int,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 24.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(AppSpace.md)
        ) {
            Text(
                text = stringResource(R.string.remote_library_legal_title),
                color = AppColors.TextPrimary,
                fontSize = AppType.Section,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.remote_library_legal_message),
                color = AppColors.TextSecondary,
                fontSize = AppType.BodySmall
            )
            val filled = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
            val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
            MochiButton(
                onClick = onConfirm,
                enabled = enabled,
                style = MochiButtonStyle.Filled,
                colors = filled.copy(
                    container = AppColors.Accent,
                    content = Color.White,
                    disabledContainer = AppColors.BgGray,
                    disabledContent = AppColors.TextSecondary
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).semantics(mergeDescendants = true) {},
                minHeight = 50.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) {
                Text(
                    text = if (confirmationSeconds > 0) {
                        stringResource(R.string.remote_library_legal_confirm_wait, confirmationSeconds)
                    } else {
                        stringResource(R.string.remote_library_legal_confirm)
                    },
                    color = if (enabled) Color.White else AppColors.TextSecondary,
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            MochiButton(
                onClick = onDismiss,
                style = MochiButtonStyle.Tonal,
                colors = tonal.copy(
                    container = AppColors.BgGray,
                    content = AppColors.TextPrimary,
                    disabledContainer = AppColors.BgGray,
                    disabledContent = AppColors.TextSecondary
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).semantics(mergeDescendants = true) {},
                minHeight = 50.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) {
                Text(
                    text = stringResource(R.string.cancel),
                    color = AppColors.TextPrimary,
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun RemoteInlineNotice(text: String, isError: Boolean = false) {
    val shape = AppRoundedCornerShape(AppRadius.sm)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                (if (isError) AppColors.Destructive else AppColors.Accent).copy(alpha = 0.10f),
                shape
            )
            .padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlIcon(
            imageVector = if (isError) AppIcons.Warning else AppIcons.Info,
            contentDescription = null,
            tint = if (isError) AppColors.Destructive else AppColors.Accent,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(AppSpace.sm))
        Text(text = text, color = AppColors.TextPrimary, fontSize = AppType.Caption)
    }
}
