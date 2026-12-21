@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod", "UnusedImports")

package app.shufang.reader.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.translation.TranslationAuth
import app.shufang.reader.translation.TranslationConfiguration
import app.shufang.reader.translation.TranslationModelCatalog
import app.shufang.reader.translation.TranslationProvider
import app.shufang.reader.translation.TranslationSettings
import app.shufang.reader.translation.TranslationSettingsAction
import app.shufang.reader.translation.TranslationSettingsViewModel
import app.shufang.reader.translation.messageResource
import app.shufang.reader.ui.components.LocalLiquidGlassMenuHost
import app.shufang.reader.ui.components.liquidGlassMenuAnchor
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiSwitch

@Composable
fun TranslationSettingsDetail(
    modifier: Modifier = Modifier,
    viewModel: TranslationSettingsViewModel = hiltViewModel()
) {
    val configuration by viewModel.configuration.collectAsState()
    val action by viewModel.action.collectAsState()
    val models by viewModel.models.collectAsState()
    Box(modifier.fillMaxWidth()) {
        val config = configuration
        if (config == null) {
            MochiActivityIndicator(modifier = Modifier.fillMaxWidth().padding(AppSpace.lg))
        } else {
            TranslationSettingsContent(
                config,
                action,
                viewModel::save,
                viewModel::test,
                viewModel::edited,
                models,
                viewModel::fetchModels,
                viewModel::connectionEdited
            )
        }
    }
}

@Composable
internal fun TranslationSettingsContent(
    config: TranslationConfiguration,
    action: TranslationSettingsAction,
    onSave: (TranslationSettings, String) -> Unit,
    onTest: (TranslationSettings, String) -> Unit,
    onEdited: () -> Unit,
    models: TranslationModelCatalog = TranslationModelCatalog.Idle,
    onFetchModels: (TranslationSettings, String) -> Unit = { _, _ -> },
    onConnectionEdited: () -> Unit = onEdited
) {
    var draftJson by rememberSaveable { mutableStateOf(config.settings.copy(enabled = config.enabled).toJson()) }
    val draft = TranslationSettings.fromJson(draftJson)
    // Never put the API key into saved instance state or a composable's saveable state.
    var token by remember { mutableStateOf("") }
    val languages = listOf("简体中文", "繁體中文", "English", "日本語", "한국어")
    var customLanguage by rememberSaveable { mutableStateOf(draft.targetLanguage !in languages) }
    fun update(value: TranslationSettings) {
        val connectionChanged = value.credentialScope != draft.credentialScope ||
            value.allowHttp != draft.allowHttp ||
            value.provider != draft.provider
        draftJson = value.toJson()
        if (connectionChanged) onConnectionEdited() else onEdited()
    }
    LaunchedEffect(action.saved) { if (action.saved) token = "" }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AppSpace.sm, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            stringResource(R.string.translation_description),
            color = AppColors.TextSecondary,
            fontSize = AppType.Footnote,
            modifier = Modifier.padding(horizontal = SettingsPageMargin + SettingsRowHorizontalPadding)
        )
        DetailCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(SettingsRowHorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TranslationChoice(
                    stringResource(R.string.translation_provider),
                    when (draft.provider) {
                        TranslationProvider.MIMO -> "MiMo"
                        TranslationProvider.DEEPSEEK -> "DeepSeek"
                        TranslationProvider.OPENAI -> "OpenAI"
                        TranslationProvider.CUSTOM -> stringResource(R.string.translation_custom)
                    },
                    listOf("MiMo", "DeepSeek", "OpenAI", stringResource(R.string.translation_custom)),
                    !action.busy
                ) { index ->
                    val provider = TranslationProvider.entries[index]
                    if (provider != draft.provider) {
                        token = ""
                        update(
                            draft.copy(
                                provider = provider,
                                baseUrl = provider.baseUrl,
                                auth = provider.auth,
                                model = ""
                            )
                        )
                    }
                }
                TranslationInput(
                    "Base URL",
                    draft.baseUrl,
                    { update(draft.copy(baseUrl = it)) },
                    enabled = !action.busy,
                    keyboardType = KeyboardType.Uri,
                    hint = stringResource(R.string.translation_url_hint),
                    tag = "translation-base-url"
                )
                if (draft.provider == TranslationProvider.CUSTOM) {
                    TranslationChoice(
                        stringResource(R.string.translation_auth),
                        if (draft.auth == TranslationAuth.BEARER) "Bearer" else "api-key",
                        listOf("Bearer", "api-key"),
                        !action.busy
                    ) { update(draft.copy(auth = TranslationAuth.entries[it])) }
                }
                TranslationInput(
                    "API Key",
                    token,
                    { token = it; onConnectionEdited() },
                    enabled = !action.busy,
                    keyboardType = KeyboardType.Password,
                    secret = true,
                    tag = "translation-api-key",
                    hint = stringResource(
                        if (config.hasToken && config.settings.credentialScope == draft.credentialScope) {
                            R.string.translation_key_saved
                        } else {
                            R.string.translation_key_hint
                        }
                    )
                )
                TranslationModelInput(
                    draft.model,
                    { update(draft.copy(model = it)) },
                    !action.busy,
                    models,
                    onFetch = { onFetchModels(draft, token) }
                )
                TranslationToggle(
                    stringResource(R.string.translation_allow_http),
                    draft.allowHttp,
                    !action.busy
                ) {
                    update(draft.copy(allowHttp = it))
                }
            }
        }
        val custom = stringResource(R.string.translation_custom)
        DetailCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(SettingsRowHorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TranslationChoice(
                    stringResource(R.string.translation_language),
                    if (customLanguage) custom else draft.targetLanguage,
                    languages + custom,
                    !action.busy
                ) { index ->
                    val useCustom = index == languages.size
                    if (!useCustom || !customLanguage) {
                        update(draft.copy(targetLanguage = if (useCustom) "" else languages[index]))
                    }
                    customLanguage = useCustom
                }
                if (customLanguage) {
                    TranslationInput(
                        stringResource(R.string.translation_language),
                        draft.targetLanguage,
                        { update(draft.copy(targetLanguage = it)) },
                        enabled = !action.busy,
                        tag = "translation-custom-language",
                        keyboardType = KeyboardType.Text
                    )
                }
                Text(
                    stringResource(R.string.translation_consent),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Footnote
                )
                TranslationToggle(
                    stringResource(R.string.translation_enable),
                    draft.enabled,
                    !action.busy
                ) {
                    update(draft.copy(enabled = it))
                }
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = SettingsPageMargin),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MochiButton(
                    onClick = { onSave(draft, token) },
                    modifier = Modifier.weight(1f),
                    enabled = !action.busy,
                    style = MochiButtonStyle.Filled,
                    minHeight = 48.dp
                ) {
                    Text(
                        stringResource(R.string.translation_save),
                        fontSize = AppType.Headline,
                        fontWeight = FontWeight.Medium
                    )
                }
                MochiButton(
                    onClick = { onTest(draft, token) },
                    modifier = Modifier.weight(1f),
                    enabled = !action.busy,
                    style = MochiButtonStyle.Tonal,
                    minHeight = 48.dp
                ) {
                    Text(
                        stringResource(R.string.translation_test),
                        fontSize = AppType.Headline,
                        fontWeight = FontWeight.Medium,
                        color = AppColors.TextPrimary
                    )
                }
            }
            if (action.busy) {
                MochiActivityIndicator(modifier = Modifier.size(20.dp))
            }
            if (action.saved) {
                Text(stringResource(R.string.translation_saved), color = AppColors.TextSecondary)
            }
            action.error?.let { Text(stringResource(it.messageResource()), color = AppColors.TextSecondary) }
            action.testTranslation?.let { Text(it, color = AppColors.TextPrimary, fontSize = AppType.Body) }
        }
    }
}

@Composable
private fun TranslationToggle(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            label,
            Modifier.weight(1f),
            color = AppColors.TextPrimary,
            fontSize = AppType.Headline
        )
        MochiSwitch(
            checked = checked,
            onCheckedChange = { if (enabled) onChange(it) },
            enabled = enabled
        )
    }
}

@Composable
private fun TranslationChoice(
    label: String,
    value: String,
    choices: List<String>,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    val host = LocalLiquidGlassMenuHost.current
    val sourceId = remember { Any() }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val width = with(LocalDensity.current) { bounds.width.toDp() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val shape = AppRoundedCornerShape(12.dp)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, color = AppColors.TextSecondary, fontSize = AppType.Footnote)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .liquidGlassMenuAnchor(sourceId, cornerRadius = 12.dp)
                .clip(shape)
                .background(AppColors.BgGray, shape)
                .onGloballyPositioned { bounds = it.boundsInRoot() }
                .clickable(
                    enabled = enabled && host != null,
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    keyboard?.hide()
                    focus.clearFocus()
                    host?.toggle(
                        app.shufang.reader.ui.components.LiquidGlassMenuSpec(
                            anchorBounds = bounds,
                            width = width,
                            sourceId = sourceId,
                            anchorCornerRadius = 12.dp,
                            items = choices.mapIndexed { index, choice ->
                                app.shufang.reader.ui.components.LiquidGlassMenuItem(
                                    label = choice,
                                    selected = choice == value,
                                    onClick = { onSelect(index) }
                                )
                            }
                        )
                    )
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                value,
                Modifier.weight(1f),
                color = AppColors.TextPrimary,
                fontSize = AppType.Headline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            ControlIcon(AppIcons.CaretDown, null, Modifier.size(18.dp), tint = AppColors.TextSecondary)
        }
    }
}

@Composable
private fun TranslationInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    keyboardType: KeyboardType = KeyboardType.Ascii,
    secret: Boolean = false
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, color = AppColors.TextSecondary, fontSize = AppType.Footnote)
        TranslationEditableField(
            label,
            value,
            onValueChange,
            enabled,
            tag,
            Modifier.fillMaxWidth(),
            keyboardType,
            secret
        )
        hint?.let { Text(it, color = AppColors.TextSecondary, fontSize = AppType.Caption) }
    }
}

@Composable
private fun TranslationEditableField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Ascii,
    secret: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = AppRoundedCornerShape(12.dp)
    BasicTextField(
        value,
        onValueChange,
        enabled = enabled,
        singleLine = true,
        modifier = modifier
            .testTag(tag)
            .semantics { contentDescription = label }
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(AppColors.BgGray, shape)
            .border(0.5.dp, if (focused) AppColors.Accent else Color.Transparent, shape),
        textStyle = LocalTextStyle.current.copy(color = AppColors.TextPrimary, fontSize = AppType.Body),
        cursorBrush = SolidColor(AppColors.Accent),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrectEnabled = false),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        decorationBox = { innerTextField ->
            Row(
                Modifier
                    .heightIn(min = 50.dp)
                    .padding(horizontal = 14.dp)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f).heightIn(min = 24.dp), contentAlignment = Alignment.CenterStart) {
                    innerTextField()
                }
            }
        }
    )
}

@Composable
private fun TranslationModelInput(
    value: String,
    onChange: (String) -> Unit,
    enabled: Boolean,
    catalog: TranslationModelCatalog,
    onFetch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val host = LocalLiquidGlassMenuHost.current
    val sourceId = remember { Any() }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val width = with(LocalDensity.current) { bounds.width.toDp() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val modelNames = (catalog as? TranslationModelCatalog.Ready)?.models.orEmpty()
    val label = stringResource(R.string.translation_model)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, color = AppColors.TextSecondary, fontSize = AppType.Footnote)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TranslationEditableField(
                label,
                value,
                onChange,
                enabled,
                "translation-model",
                Modifier
                    .weight(1f)
                    .liquidGlassMenuAnchor(sourceId, cornerRadius = 12.dp)
                    .onGloballyPositioned { bounds = it.boundsInRoot() }
            )
            if (modelNames.isNotEmpty()) {
                MochiIconButton(
                    onClick = {
                        keyboard?.hide()
                        focus.clearFocus()
                        host?.toggle(
                            app.shufang.reader.ui.components.LiquidGlassMenuSpec(
                                anchorBounds = bounds,
                                width = width,
                                sourceId = sourceId,
                                anchorCornerRadius = 12.dp,
                                items = modelNames.map { name ->
                                    app.shufang.reader.ui.components.LiquidGlassMenuItem(
                                        name,
                                        selected = name == value,
                                        onClick = { onChange(name) }
                                    )
                                }
                            )
                        )
                    },
                    modifier = Modifier.size(40.dp),
                    enabled = enabled && host != null,
                    style = MochiButtonStyle.Tonal,
                    size = 40.dp
                ) {
                    ControlIcon(
                        AppIcons.CaretDown,
                        contentDescription = stringResource(R.string.translation_choose_model),
                        modifier = Modifier.size(18.dp),
                        tint = AppColors.TextSecondary
                    )
                }
            }
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (catalog == TranslationModelCatalog.Loading) {
                    val loading = stringResource(R.string.translation_fetching_models)
                    MochiActivityIndicator(
                        modifier = Modifier
                            .size(20.dp)
                            .semantics { contentDescription = loading }
                    )
                } else {
                    MochiIconButton(
                        onClick = onFetch,
                        enabled = enabled,
                        style = MochiButtonStyle.Tonal,
                        size = 48.dp
                    ) {
                        ControlIcon(
                            AppIcons.DownloadSimple,
                            contentDescription = stringResource(R.string.translation_fetch_models),
                            modifier = Modifier.size(20.dp),
                            tint = AppColors.TextPrimary
                        )
                    }
                }
            }
        }
        if (catalog is TranslationModelCatalog.Failure) {
            Text(stringResource(catalog.error.messageResource()), color = AppColors.TextSecondary, fontSize = AppType.Caption)
            Text(stringResource(R.string.translation_models_manual), color = AppColors.TextSecondary, fontSize = AppType.Caption)
        }
    }
}
