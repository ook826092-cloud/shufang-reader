@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod", "UnusedImports")

package app.shufang.reader.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.shufang.reader.BuildConfig
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.AppFontSize
import app.shufang.reader.domain.model.CatalogProgressScope
import app.shufang.reader.domain.model.CustomFontPreset
import app.shufang.reader.domain.model.DEFAULT_APP_ACCENT_HEX
import app.shufang.reader.domain.model.HighlightPalette
import app.shufang.reader.domain.model.LongPressSelectionRange
import app.shufang.reader.domain.model.appAccentHex
import app.shufang.reader.domain.model.normalizeAppAccentHex
import app.shufang.reader.domain.model.parseAppAccentArgb
import app.shufang.reader.shufang.feature.encryptedbackup.EncryptedBackupCreateDialog
import app.shufang.reader.shufang.feature.encryptedbackup.EncryptedBackupException
import app.shufang.reader.shufang.feature.encryptedbackup.EncryptedBackupRestoreDialog
import app.shufang.reader.tts.ExternalTtsConfig
import app.shufang.reader.tts.FloatingSubtitleSettings
import app.shufang.reader.tts.FloatingSubtitleStyle
import app.shufang.reader.tts.TtsProviderSelection
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.EmptyState
import app.shufang.reader.ui.components.LiquidGlassDialogHost
import app.shufang.reader.ui.components.LiquidGlassMenuHost
import app.shufang.reader.ui.components.OverlayPermissionDialog
import app.shufang.reader.ui.components.PillSlider
import app.shufang.reader.ui.components.PolicyUpdateDialog
import app.shufang.reader.ui.components.ShufangLoading
import app.shufang.reader.ui.components.ShufangReveal
import app.shufang.reader.ui.components.ShufangTextField
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.GlobalFontMode
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixArrow
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixTheme
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import androidx.compose.ui.text.TextStyle
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import ui.feice.mochi.anim.MochiMotionTokens
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.chart.MochiChartPoint
import ui.feice.mochi.chart.MochiSectorChart

// ─── 详情页通用框架 ──────────────────────────────────────────

/**
 * Returns how much of the large title has moved above the scroll viewport.
 * A value of 0 means the title is fully in view; 1 means it has left the viewport.
 */
internal fun detailTitleCollapseFraction(
    titleTop: Float,
    titleHeight: Float,
    viewportTop: Float
): Float {
    if (!titleTop.isFinite() || !titleHeight.isFinite() || !viewportTop.isFinite() || titleHeight <= 0f) {
        return 0f
    }
    return ((viewportTop - titleTop) / titleHeight).coerceIn(0f, 1f)
}

@Composable
fun DetailPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    targetSection: String? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    overlay: (@Composable () -> Unit)? = null,
    lazyState: androidx.compose.foundation.lazy.LazyListState? = null,
    lazyBody: (androidx.compose.foundation.lazy.LazyListScope.() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    LiquidGlassMenuHost(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.PageBg)
    ) {
        LiquidGlassDialogHost(
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalSettingsTargetSection provides targetSection) {
                    CollapsingSettingsScaffold(
                        title = title,
                        onBack = onBack,
                        actions = actions,
                        lazyListState = lazyState,
                        lazyContent = lazyBody,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        content()
                    }
                }
                if (overlay != null) overlay()
            }
        }
    }
}

// ─── 阅读设置 ────────────────────────────────────────────────

@Composable
fun ReadingSettingsDetail(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    val catalogProgressScope by viewModel.catalogProgressScope.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.refreshInstalledTtsEngines() }
    val selectionRanges = listOf(
        LongPressSelectionRange.PARAGRAPH to stringResource(R.string.selection_range_paragraph),
        LongPressSelectionRange.LINE to stringResource(R.string.selection_range_line),
        LongPressSelectionRange.SENTENCE to stringResource(R.string.selection_range_sentence),
        LongPressSelectionRange.CHARACTER to stringResource(R.string.selection_range_character),
        LongPressSelectionRange.WORD to stringResource(R.string.selection_range_word)
    )
    val readerThemeOptions = if (uiState.eInkModeEnabled) {
        listOf("day" to stringResource(R.string.theme_day))
    } else {
        listOf(
            "day" to stringResource(R.string.theme_day),
            "night" to stringResource(R.string.theme_night),
            "sepia" to stringResource(R.string.theme_sepia),
            "green" to stringResource(R.string.theme_green)
        )
    }
    val aiConfigured = uiState.externalTtsSettings.enabled &&
        uiState.externalTtsHasToken &&
        uiState.externalTtsSettings.hasRequiredFields &&
        uiState.externalTtsSettings.consentVersion >= ExternalTtsConfig.CONSENT_VERSION
    val selectedEngineLabel = when (val selection = uiState.ttsProviderSelection) {
        TtsProviderSelection.SystemDefault -> stringResource(R.string.tts_engine_system_default)
        TtsProviderSelection.AiModel -> stringResource(R.string.tts_engine_ai_model)
        is TtsProviderSelection.AndroidEngine -> uiState.installedTtsEngines
            .firstOrNull { it.packageName == selection.packageName }
            ?.label
            ?: stringResource(R.string.tts_engine_unavailable)
    }
    val foliateFallbackBundled = remember(context) {
        runCatching { context.assets.open("foliate_fallback/index.html").close() }.isSuccess
    }
    val selectedEngineKey = when (val selection = uiState.ttsProviderSelection) {
        TtsProviderSelection.SystemDefault -> "system"
        TtsProviderSelection.AiModel -> "ai"
        is TtsProviderSelection.AndroidEngine -> "pkg:${selection.packageName}"
    }
    val engineOptions = buildList {
        add(
            SettingsChoiceOption(
                key = "ai",
                label = stringResource(R.string.tts_engine_ai_model),
                subtitle = if (aiConfigured) null else stringResource(R.string.tts_engine_ai_not_configured)
            )
        )
        add(SettingsChoiceOption(key = "system", label = stringResource(R.string.tts_engine_system_default)))
        val selectedPackage = (uiState.ttsProviderSelection as? TtsProviderSelection.AndroidEngine)?.packageName
        if (selectedPackage != null && uiState.installedTtsEngines.none { it.packageName == selectedPackage }) {
            add(
                SettingsChoiceOption(
                    key = "pkg:$selectedPackage",
                    label = stringResource(R.string.tts_engine_unavailable),
                    subtitle = selectedPackage
                )
            )
        }
        uiState.installedTtsEngines.forEach { engine ->
            add(
                SettingsChoiceOption(
                    key = "pkg:${engine.packageName}",
                    label = engine.label,
                    subtitle = engine.packageName
                )
            )
        }
    }
    var showEngineDialog by remember { mutableStateOf(false) }

    Column(modifier.fillMaxWidth()) {
        SettingsSectionTitle(stringResource(R.string.settings_section_reader_layout), "reading_layout")
        DetailCard {
            DropdownSettingRow(
                label = stringResource(R.string.default_reader_layout),
                searchLabel = R.string.default_reader_layout,
                options = listOf(
                    "reader_layout" to stringResource(R.string.reader_layout_editor_reader),
                    "book_layout" to stringResource(R.string.reader_layout_editor_book)
                ),
                selected = uiState.defaultRenderMode.storageValue,
                onSelect = { value ->
                    app.shufang.reader.util.epub.EpubRenderMode.fromStorage(value)
                        ?.let(viewModel::saveDefaultRenderMode)
                }
            )
            SettingsDivider()
            DropdownSettingRow(
                label = stringResource(R.string.label_reader_theme),
                searchLabel = R.string.label_reader_theme,
                options = readerThemeOptions,
                selected = if (uiState.eInkModeEnabled) "day" else uiState.readerTheme,
                onSelect = viewModel::saveReaderTheme
            )
            SettingsDivider()
            SettingsSwitchRow(
                label = stringResource(R.string.label_two_page_spread),
                searchLabel = R.string.label_two_page_spread,
                checked = uiState.twoPageSpreadEnabled,
                onCheckedChange = viewModel::saveTwoPageSpreadEnabled
            )
            SettingsDivider()
            SettingsSwitchRow(
                label = stringResource(R.string.apply_to_body_only),
                searchLabel = R.string.apply_to_body_only,
                checked = uiState.applyToBodyOnly,
                onCheckedChange = viewModel::saveApplyToBodyOnly
            )
            SettingsDivider()
            DropdownSettingRow(
                label = stringResource(R.string.reader_catalog_progress_scope),
                searchLabel = R.string.reader_catalog_progress_scope,
                options = listOf(
                    CatalogProgressScope.CHAPTER.storageKey to stringResource(R.string.reader_catalog_progress_chapter),
                    CatalogProgressScope.BOOK.storageKey to stringResource(R.string.reader_catalog_progress_book)
                ),
                selected = catalogProgressScope.storageKey,
                onSelect = { viewModel.saveCatalogProgressScope(CatalogProgressScope.fromKey(it)) }
            )
        }

        Spacer(Modifier.height(AppSpace.sm))
        DetailCard {
            SettingsNavigationRow(
                label = stringResource(R.string.reader_theme_suite_settings_title)
            ) {
                context.startActivity(
                    Intent(context, ReaderSettingsPreviewActivity::class.java)
                        .putExtra(ReaderSettingsPreviewActivity.EXTRA_MODE, ReaderSettingsPreviewActivity.MODE_THEMES)
                )
            }
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.reader_page_animation_settings_title)
            ) {
                context.startActivity(
                    Intent(context, ReaderSettingsPreviewActivity::class.java)
                        .putExtra(ReaderSettingsPreviewActivity.EXTRA_MODE, ReaderSettingsPreviewActivity.MODE_ANIMATIONS)
                )
            }
            if (app.shufang.reader.ui.reader.ReaderCustomization.enabled) {
                SettingsDivider()
                SettingsNavigationRow(
                    label = stringResource(R.string.reader_customization_title),
                    supportingText = stringResource(R.string.reader_customization_summary)
                ) {
                    context.startActivity(app.shufang.reader.ui.reader.ReaderCustomization.intent(context))
                }
            }
        }

        SettingsSectionTitle(stringResource(R.string.settings_section_reader_selection), "reading_selection")
        DetailCard {
            DropdownSettingRow(
                label = stringResource(R.string.default_selection_range),
                searchLabel = R.string.default_selection_range,
                options = selectionRanges.map { (range, label) -> range.storageKey to label },
                selected = uiState.longPressSelectionRange.storageKey,
                onSelect = { viewModel.saveLongPressSelectionRange(LongPressSelectionRange.fromKey(it)) }
            )
            SettingsDivider(inset = SettingsDividerInset.Glyph)
            SettingsNavigationRow(
                label = stringResource(R.string.selection_menu_settings),
                icon = AppIcons.List
            ) {
                context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "selection_menu"))
            }
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.highlight_color_palette)
            ) {
                context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "highlight_color"))
            }
        }

        SettingsSectionTitle(stringResource(R.string.settings_section_listening), "reading_listening")
        DetailCard {
            SettingsNavigationRow(
                label = stringResource(R.string.tts_engine_selection),
                searchLabel = R.string.tts_engine_selection,
                value = selectedEngineLabel
            ) { showEngineDialog = true }
            SettingsDivider()
            SettingsSwitchRow(
                label = stringResource(R.string.tts_allow_concurrent_playback),
                checked = uiState.ttsAllowConcurrentPlayback,
                onCheckedChange = viewModel::saveTtsAllowConcurrentPlayback
            )
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.title_floating_subtitle_settings)
            ) {
                context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "floating_subtitle"))
            }
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.settings_listening_preferences)
            ) {
                context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "listening_preferences"))
            }
        }

        SettingsSectionTitle(stringResource(R.string.rules_section), "reading_toc")
        DetailCard {
            SettingsNavigationRow(
                label = stringResource(R.string.rules_replacement),
                badge = { app.shufang.reader.ui.FeatureMark("cleanup") }
            ) {
                context.startActivity(RuleManagement.intent(context, RuleManagement.REPLACEMENT))
            }
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.rules_toc),
                badge = { app.shufang.reader.ui.FeatureMark("toc") }
            ) {
                context.startActivity(RuleManagement.intent(context, RuleManagement.TOC))
            }
            SettingsDivider()
            SettingsNavigationRow(label = stringResource(R.string.rules_highlight)) {
                context.startActivity(RuleManagement.intent(context, RuleManagement.HIGHLIGHT))
            }
        }

        // Issue #50：阅读内核实验室入口。如实展示 foliate-js 备用核的打包/接线状态，
        // 未内置资源包时禁用开关，绝不做一个点了完全没反应的假开关。
        SettingsSectionTitle(stringResource(R.string.settings_section_reader_lab), "reading_lab")
        DetailCard {
            SettingsSwitchRow(
                label = stringResource(R.string.reader_engine_foliate_title),
                checked = false,
                onCheckedChange = null,
                supportingText = stringResource(
                    if (foliateFallbackBundled) {
                        R.string.reader_engine_foliate_not_wired
                    } else {
                        R.string.reader_engine_foliate_unavailable
                    }
                ),
                searchLabel = R.string.reader_engine_foliate_title,
                enabled = false
            )
        }

        MovedSettingsLink(
            modifier = Modifier.padding(vertical = AppSpace.lg),
            text = stringResource(R.string.settings_find_listening_preferences),
            category = "listening_preferences"
        )
    }

    if (showEngineDialog) {
        SettingsChoiceDialog(
            visible = true,
            title = stringResource(R.string.tts_engine_select_dialog_title),
            options = engineOptions,
            selectedKey = selectedEngineKey,
            onDismissRequest = { showEngineDialog = false },
            onSelect = { option ->
                when {
                    option.key == "ai" -> {
                        if (aiConfigured) {
                            viewModel.saveTtsProviderSelection(TtsProviderSelection.AiModel)
                        } else {
                            context.startActivity(
                                Intent(context, DetailActivity::class.java)
                                    .putExtra("category", "external_tts_config")
                            )
                        }
                    }
                    option.key == "system" -> viewModel.saveTtsProviderSelection(TtsProviderSelection.SystemDefault)
                    option.key.startsWith("pkg:") -> {
                        val pkg = option.key.removePrefix("pkg:")
                        if (uiState.installedTtsEngines.any { it.packageName == pkg }) {
                            viewModel.saveTtsProviderSelection(TtsProviderSelection.AndroidEngine(pkg))
                        }
                    }
                }
            }
        )
    }
}

// ─── 悬浮窗字幕 ──────────────────────────────────────────────

@Composable
fun FloatingSubtitleSettingsDetail(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    val settings = uiState.floatingSubtitleSettings
    val currentSettings by rememberUpdatedState(settings)
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val windowWidthPx = LocalWindowInfo.current.containerSize.width
    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var showPermissionDialog by rememberSaveable { mutableStateOf(!Settings.canDrawOverlays(context)) }
    var showColorDialog by rememberSaveable { mutableStateOf(false) }
    var showHighlightColorDialog by rememberSaveable { mutableStateOf(false) }
    var valueEditor by remember { mutableStateOf<FloatingSubtitleValueEditor?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPermission = Settings.canDrawOverlays(context)
        viewModel.refreshFloatingSubtitlePermission()
        viewModel.setFloatingSubtitlePreviewActive(hasOverlayPermission)
    }

    fun openOverlayPermissionSettings() {
        showPermissionDialog = false
        permissionLauncher.launch(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    hasOverlayPermission = Settings.canDrawOverlays(context)
                    viewModel.refreshFloatingSubtitlePermission()
                    viewModel.setFloatingSubtitlePreviewActive(hasOverlayPermission)
                    if (hasOverlayPermission) viewModel.previewFloatingSubtitleSettings(currentSettings)
                }
                Lifecycle.Event.ON_PAUSE -> viewModel.setFloatingSubtitlePreviewActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.setFloatingSubtitlePreviewActive(hasOverlayPermission)
            if (hasOverlayPermission) viewModel.previewFloatingSubtitleSettings(currentSettings)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setFloatingSubtitlePreviewActive(false)
        }
    }

    LaunchedEffect(settings, hasOverlayPermission) {
        if (hasOverlayPermission) viewModel.previewFloatingSubtitleSettings(settings)
    }

    val lyricsStyle = settings.style == FloatingSubtitleStyle.LYRICS
    val xPercent = settings.xFraction * 100f
    val yPercent = settings.yFraction * 100f
    val opacityPercent = settings.backgroundOpacity * 100f
    val screenWidthDp = with(density) { windowWidthPx.toDp().value }
    val maxWidthDp = minOf(
        FloatingSubtitleSettings.MAX_WIDTH_DP,
        (screenWidthDp - 16f).coerceAtLeast(FloatingSubtitleSettings.MIN_WIDTH_DP)
    )
    val visibleWidthDp = settings.widthDp.coerceIn(FloatingSubtitleSettings.MIN_WIDTH_DP, maxWidthDp)

    val positionSliders = listOf(
        SubtitleSliderSpec(
            FloatingSubtitleValueField.X_POSITION,
            stringResource(R.string.floating_subtitle_x_position),
            R.string.floating_subtitle_x_position,
            xPercent,
            0f..100f,
            stringResource(R.string.floating_subtitle_percent_value, xPercent.roundToInt()),
            1f,
            "%"
        ) { settings.copy(xFraction = it / 100f) },
        SubtitleSliderSpec(
            FloatingSubtitleValueField.Y_POSITION,
            stringResource(R.string.floating_subtitle_y_position),
            R.string.floating_subtitle_y_position,
            yPercent,
            0f..100f,
            stringResource(R.string.floating_subtitle_percent_value, yPercent.roundToInt()),
            1f,
            "%"
        ) { settings.copy(yFraction = it / 100f) }
    )
    val backgroundSliders = listOf(
        SubtitleSliderSpec(
            FloatingSubtitleValueField.BACKGROUND_OPACITY,
            stringResource(R.string.floating_subtitle_background_opacity),
            R.string.floating_subtitle_background_opacity,
            opacityPercent,
            0f..100f,
            stringResource(R.string.floating_subtitle_percent_value, opacityPercent.roundToInt()),
            1f,
            "%"
        ) { settings.copy(backgroundOpacity = it / 100f) },
        SubtitleSliderSpec(
            FloatingSubtitleValueField.CORNER_RADIUS,
            stringResource(R.string.floating_subtitle_corner_radius),
            R.string.floating_subtitle_corner_radius,
            settings.cornerRadiusDp,
            FloatingSubtitleSettings.MIN_CORNER_RADIUS_DP..FloatingSubtitleSettings.MAX_CORNER_RADIUS_DP,
            stringResource(R.string.floating_subtitle_dp_value, settings.cornerRadiusDp.roundToInt()),
            1f,
            "dp"
        ) { settings.copy(cornerRadiusDp = it) }
    )
    val widthSlider = SubtitleSliderSpec(
        FloatingSubtitleValueField.WIDTH,
        stringResource(R.string.floating_subtitle_width),
        R.string.floating_subtitle_width,
        visibleWidthDp,
        FloatingSubtitleSettings.MIN_WIDTH_DP..maxWidthDp,
        stringResource(R.string.floating_subtitle_dp_value, visibleWidthDp.roundToInt()),
        4f,
        "dp"
    ) { settings.copy(widthDp = it) }
    val heightSlider = SubtitleSliderSpec(
        FloatingSubtitleValueField.HEIGHT,
        stringResource(R.string.floating_subtitle_height),
        R.string.floating_subtitle_height,
        settings.heightDp,
        FloatingSubtitleSettings.MIN_HEIGHT_DP..FloatingSubtitleSettings.MAX_HEIGHT_DP,
        stringResource(R.string.floating_subtitle_dp_value, settings.heightDp.roundToInt()),
        2f,
        "dp"
    ) { settings.copy(heightDp = it) }

    Column(modifier.fillMaxWidth()) {
        DetailCard {
            SettingsSwitchRow(
                label = stringResource(R.string.floating_subtitle_enabled),
                searchLabel = R.string.floating_subtitle_enabled,
                supportingText = stringResource(R.string.floating_subtitle_enabled_desc),
                checked = settings.enabled,
                onCheckedChange = { enabled ->
                    viewModel.saveFloatingSubtitleSettings(settings.copy(enabled = enabled))
                    if (enabled && !hasOverlayPermission) showPermissionDialog = true
                }
            )
            ShufangReveal(!hasOverlayPermission) {
                SettingsDivider(inset = SettingsDividerInset.Glyph)
                SettingsRow(
                    title = stringResource(R.string.floating_subtitle_permission_missing),
                    subtitle = stringResource(R.string.floating_subtitle_permission_missing_desc),
                    icon = AppIcons.Info,
                    showChevron = true,
                    onClick = { openOverlayPermissionSettings() }
                )
            }
            SettingsDivider()
            SettingsSwitchRow(
                label = stringResource(R.string.floating_subtitle_locked),
                searchLabel = R.string.floating_subtitle_locked,
                supportingText = stringResource(R.string.floating_subtitle_locked_desc),
                checked = settings.locked,
                onCheckedChange = { viewModel.saveFloatingSubtitleSettings(settings.copy(locked = it)) }
            )
        }

        SettingsSectionTitle(stringResource(R.string.floating_subtitle_style_section), "floating_style")
        DetailCard {
            SettingsSwitchRow(
                label = stringResource(R.string.floating_subtitle_lyrics_style),
                searchLabel = R.string.floating_subtitle_lyrics_style,
                supportingText = stringResource(R.string.floating_subtitle_lyrics_style_desc),
                checked = lyricsStyle,
                onCheckedChange = { enabled ->
                    viewModel.saveFloatingSubtitleSettings(
                        settings.copy(style = if (enabled) FloatingSubtitleStyle.LYRICS else FloatingSubtitleStyle.BAR)
                    )
                }
            )
            ShufangReveal(lyricsStyle) {
                SettingsDivider()
                SettingsSwitchRow(
                    label = stringResource(R.string.floating_subtitle_show_next_line),
                    checked = settings.showNextLine,
                    onCheckedChange = { viewModel.saveFloatingSubtitleSettings(settings.copy(showNextLine = it)) }
                )
                SettingsDivider()
                SettingsRow(
                    title = stringResource(R.string.floating_subtitle_highlight_color),
                    showChevron = true,
                    onClick = { showHighlightColorDialog = true }
                ) {
                    ColorSwatch(settings.highlightColorHex)
                }
            }
            SettingsDivider()
            SettingsSliderItem(
                label = stringResource(R.string.floating_subtitle_font_size),
                searchLabel = R.string.floating_subtitle_font_size,
                value = settings.fontSizeSp,
                range = FloatingSubtitleSettings.MIN_FONT_SIZE_SP..FloatingSubtitleSettings.MAX_FONT_SIZE_SP,
                valueText = stringResource(R.string.floating_subtitle_sp_value, settings.fontSizeSp.roundToInt()),
                step = 1f,
                onValueClick = {
                    valueEditor = FloatingSubtitleValueEditor(
                        field = FloatingSubtitleValueField.FONT_SIZE,
                        title = resources.getString(R.string.floating_subtitle_font_size),
                        value = settings.fontSizeSp,
                        range = FloatingSubtitleSettings.MIN_FONT_SIZE_SP..FloatingSubtitleSettings.MAX_FONT_SIZE_SP,
                        unit = "sp"
                    )
                },
                onDragChange = { viewModel.previewFloatingSubtitleSettings(settings.copy(fontSizeSp = it)) },
                onChange = { viewModel.saveFloatingSubtitleSettings(settings.copy(fontSizeSp = it)) }
            )
        }

        SettingsSectionTitle(stringResource(R.string.floating_subtitle_position_section), "floating_position")
        DetailCard {
            positionSliders.forEachIndexed { index, spec ->
                if (index > 0) SettingsDivider()
                SubtitleSliderItem(
                    spec = spec,
                    onPreview = { viewModel.previewFloatingSubtitleSettings(it) },
                    onSave = { viewModel.saveFloatingSubtitleSettings(it) },
                    onEdit = { valueEditor = it }
                )
            }
        }

        SettingsSectionTitle(stringResource(R.string.floating_subtitle_background_section), "floating_background")
        DetailCard {
            SettingsRow(
                title = stringResource(R.string.floating_subtitle_background_color),
                showChevron = true,
                onClick = { showColorDialog = true }
            ) {
                ColorSwatch(settings.backgroundColorHex)
            }
            backgroundSliders.forEach { spec ->
                SettingsDivider()
                SubtitleSliderItem(
                    spec = spec,
                    onPreview = { viewModel.previewFloatingSubtitleSettings(it) },
                    onSave = { viewModel.saveFloatingSubtitleSettings(it) },
                    onEdit = { valueEditor = it }
                )
            }
        }

        SettingsSectionTitle(stringResource(R.string.floating_subtitle_size_section), "floating_size")
        DetailCard {
            SubtitleSliderItem(
                spec = widthSlider,
                onPreview = { viewModel.previewFloatingSubtitleSettings(it) },
                onSave = { viewModel.saveFloatingSubtitleSettings(it) },
                onEdit = { valueEditor = it }
            )
            ShufangReveal(!lyricsStyle) {
                SettingsDivider()
                SubtitleSliderItem(
                    spec = heightSlider,
                    onPreview = { viewModel.previewFloatingSubtitleSettings(it) },
                    onSave = { viewModel.saveFloatingSubtitleSettings(it) },
                    onEdit = { valueEditor = it }
                )
            }
        }
    }

    if (showColorDialog) {
        ThemeColorDialog(
            initialColorHex = settings.backgroundColorHex,
            dialogTitle = stringResource(R.string.floating_subtitle_background_color),
            resetText = stringResource(R.string.floating_subtitle_color_reset),
            resetColorHex = FloatingSubtitleSettings.DEFAULT_BACKGROUND_COLOR,
            onDismiss = { showColorDialog = false },
            onConfirm = {
                showColorDialog = false
                viewModel.saveFloatingSubtitleSettings(settings.copy(backgroundColorHex = it))
            }
        )
    }
    if (showHighlightColorDialog) {
        ThemeColorDialog(
            initialColorHex = settings.highlightColorHex,
            dialogTitle = stringResource(R.string.floating_subtitle_highlight_color),
            resetText = stringResource(R.string.floating_subtitle_color_reset),
            resetColorHex = FloatingSubtitleSettings.DEFAULT_HIGHLIGHT_COLOR,
            onDismiss = { showHighlightColorDialog = false },
            onConfirm = {
                showHighlightColorDialog = false
                viewModel.saveFloatingSubtitleSettings(settings.copy(highlightColorHex = it))
            }
        )
    }
    if (showPermissionDialog) {
        OverlayPermissionDialog(
            onGoSettings = { openOverlayPermissionSettings() },
            onDismiss = { showPermissionDialog = false }
        )
    }
    valueEditor?.let { editor ->
        FloatingSubtitleValueInputDialog(
            editor = editor,
            onDismiss = { valueEditor = null },
            onConfirm = { input ->
                val value = input.roundToInt().toFloat()
                val updated = when (editor.field) {
                    FloatingSubtitleValueField.X_POSITION -> settings.copy(xFraction = value / 100f)
                    FloatingSubtitleValueField.Y_POSITION -> settings.copy(yFraction = value / 100f)
                    FloatingSubtitleValueField.BACKGROUND_OPACITY -> settings.copy(backgroundOpacity = value / 100f)
                    FloatingSubtitleValueField.CORNER_RADIUS -> settings.copy(cornerRadiusDp = value)
                    FloatingSubtitleValueField.WIDTH -> settings.copy(widthDp = value)
                    FloatingSubtitleValueField.HEIGHT -> settings.copy(heightDp = value)
                    FloatingSubtitleValueField.FONT_SIZE -> settings.copy(fontSizeSp = value)
                }
                viewModel.saveFloatingSubtitleSettings(updated)
                valueEditor = null
            }
        )
    }
}

@NonRestartableComposable
@Composable
private fun SubtitleSliderItem(
    spec: SubtitleSliderSpec,
    onPreview: (FloatingSubtitleSettings) -> Unit,
    onSave: (FloatingSubtitleSettings) -> Unit,
    onEdit: (FloatingSubtitleValueEditor) -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsSliderItem(
        label = spec.label,
        value = spec.value,
        range = spec.range,
        valueText = spec.valueText,
        onChange = { onSave(spec.apply(it)) },
        modifier = modifier,
        step = spec.step,
        searchLabel = spec.searchRes,
        onValueClick = {
            onEdit(
                FloatingSubtitleValueEditor(
                    field = spec.field,
                    title = spec.label,
                    value = spec.value,
                    range = spec.range,
                    unit = spec.unit
                )
            )
        },
        onDragChange = { onPreview(spec.apply(it)) }
    )
}

private data class SubtitleSliderSpec(
    val field: FloatingSubtitleValueField,
    val label: String,
    val searchRes: Int,
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val valueText: String,
    val step: Float,
    val unit: String,
    val apply: (Float) -> FloatingSubtitleSettings
)

private enum class FloatingSubtitleValueField {
    X_POSITION,
    Y_POSITION,
    BACKGROUND_OPACITY,
    CORNER_RADIUS,
    WIDTH,
    HEIGHT,
    FONT_SIZE
}

private data class FloatingSubtitleValueEditor(
    val field: FloatingSubtitleValueField,
    val title: String,
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val unit: String
)

@Composable
private fun FloatingSubtitleValueInputDialog(
    editor: FloatingSubtitleValueEditor,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val initialValue = remember(editor) {
        if (editor.value == editor.value.roundToInt().toFloat()) editor.value.roundToInt().toString()
        else editor.value.toString()
    }
    var input by remember(editor) { mutableStateOf(initialValue) }
    val parsed = input.toFloatOrNull()?.takeIf { it.isFinite() && it in editor.range }
    SettingsAlertDialog(
        visible = true,
        title = editor.title,
        onDismissRequest = onDismiss,
        confirmLabel = stringResource(R.string.confirm),
        confirmEnabled = parsed != null,
        onConfirm = { parsed?.let(onConfirm) },
        modifier = modifier,
        dismissLabel = stringResource(R.string.cancel)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "${editor.range.start.roundToInt()} - ${editor.range.endInclusive.roundToInt()} ${editor.unit}",
                fontSize = AppType.Footnote,
                color = AppColors.TextSecondary
            )
            ShufangTextField(
                value = input,
                onValueChange = { candidate ->
                    if (candidate.count { it == '.' } <= 1 && candidate.all { it.isDigit() || it == '.' }) {
                        input = candidate
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = input.isNotEmpty() && parsed == null,
                suffix = { Text(editor.unit) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                )
            )
        }
    }
}

@Composable
private fun ColorSwatch(hex: String, modifier: Modifier = Modifier) {
    val shape = AppRoundedCornerShape(6.dp)
    Box(
        modifier
            .size(28.dp)
            .clip(shape)
            .background(Color(parseAppAccentArgb(hex)))
            .border(0.5.dp, AppColors.Divider, shape)
    )
}

// ─── 显示与外观 ──────────────────────────────────────────────

@Composable
fun DisplayDetail(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val resources = LocalResources.current
    var showAccentColorDialog by rememberSaveable { mutableStateOf(false) }
    var pendingFontDelete by remember { mutableStateOf<CustomFontPreset?>(null) }
    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importGlobalFont(uri)
    }
    val appThemeOptions = listOf(
        "lumi" to stringResource(R.string.ui_tail_theme_shufang_cool_white),
        "material3" to "Material You"
    )
    val customFontOptions = uiState.customFonts.mapIndexed { index, preset ->
        preset.fontTypeKey to preset.displayName(
            resources.getString(R.string.custom_font_numbered_name, index + 1)
        )
    }
    val globalFontOptions = listOf(
        "default" to stringResource(R.string.global_font_default),
        "system" to stringResource(R.string.global_font_system)
    ) + customFontOptions
    val darkModeOptions = if (uiState.eInkModeEnabled) {
        listOf("light" to stringResource(R.string.dark_mode_light))
    } else {
        listOf(
            "system" to stringResource(R.string.dark_mode_system),
            "light" to stringResource(R.string.dark_mode_light),
            "dark" to stringResource(R.string.dark_mode_dark)
        )
    }
    val startupScreenOptions = listOf(
        DataStoreManager.STARTUP_SCREEN_HOME to stringResource(R.string.startup_screen_home),
        DataStoreManager.STARTUP_SCREEN_BOOKSHELF to stringResource(R.string.startup_screen_bookshelf),
        DataStoreManager.STARTUP_SCREEN_STATISTICS to stringResource(R.string.startup_screen_statistics)
    )

    Column(modifier.fillMaxWidth()) {
        SettingsSectionTitle(stringResource(R.string.settings_section_app_appearance), "display_appearance")
        DetailCard {
            AppThemeSegmentedRow(
                label = stringResource(R.string.label_app_theme),
                options = appThemeOptions,
                selected = if (uiState.appTheme == "material3") "material3" else "lumi",
                onSelect = viewModel::saveAppTheme
            )
            if (uiState.appTheme != "material3" && !uiState.eInkModeEnabled) {
                SettingsDivider()
                ThemeColorSettingRow(colorHex = uiState.appAccentColor, onClick = { showAccentColorDialog = true })
            }
            SettingsDivider()
            DropdownSettingRow(
                label = stringResource(R.string.label_dark_mode),
                searchLabel = R.string.label_dark_mode,
                options = darkModeOptions,
                selected = if (uiState.eInkModeEnabled) "light" else uiState.darkMode,
                onSelect = viewModel::saveDarkMode
            )
            app.shufang.reader.edition.EditionCustomThemeEntry()
        }

        SettingsSectionTitle(stringResource(R.string.settings_section_app_fonts), "display_fonts")
        DetailCard {
            DropdownSettingRow(
                label = stringResource(R.string.label_global_font),
                searchLabel = R.string.label_global_font,
                options = globalFontOptions,
                selected = GlobalFontMode.normalize(uiState.globalFontMode),
                onSelect = viewModel::saveGlobalFontMode
            )
            SettingsDivider()
            // miuix 组件子树：只包本地字体导入与已导入列表，把全局三态色板桥接给 ShufangMiuixArrow。
            ShufangMiuixTheme {
                ShufangMiuixArrow(
                    title = stringResource(R.string.minimal_font_import_title),
                    summary = stringResource(R.string.minimal_font_import_summary),
                    modifier = Modifier.settingsSearchAnchor(R.string.minimal_font_import_title),
                    onClick = { fontPickerLauncher.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream")) }
                )
                uiState.customFonts.forEachIndexed { index, preset ->
                    SettingsDivider()
                    ShufangMiuixArrow(
                        title = preset.displayName(
                            resources.getString(R.string.custom_font_numbered_name, index + 1)
                        ),
                        summary = stringResource(R.string.minimal_font_custom_summary),
                        showChevron = false,
                        endContent = {
                            MochiButton(
                                onClick = { pendingFontDelete = preset },
                                style = MochiButtonStyle.Text,
                                minHeight = 44.dp
                            ) {
                                Text(
                                    text = stringResource(R.string.delete),
                                    fontSize = AppType.Subhead,
                                    color = AppColors.Destructive,
                                    maxLines = 1
                                )
                            }
                        }
                    )
                }
            }
            SettingsDivider()
            DropdownSettingRow(
                label = stringResource(R.string.label_app_font_size),
                searchLabel = R.string.label_app_font_size,
                options = listOf(
                    AppFontSize.EXTRA_SMALL.storedValue to stringResource(R.string.app_font_size_extra_small),
                    AppFontSize.SMALL.storedValue to stringResource(R.string.app_font_size_small),
                    AppFontSize.STANDARD.storedValue to stringResource(R.string.app_font_size_standard),
                    AppFontSize.MEDIUM.storedValue to stringResource(R.string.app_font_size_medium),
                    AppFontSize.LARGE.storedValue to stringResource(R.string.app_font_size_large),
                    AppFontSize.EXTRA_LARGE.storedValue to stringResource(R.string.app_font_size_extra_large)
                ),
                selected = uiState.appFontSize.storedValue,
                onSelect = viewModel::saveAppFontSize
            )
            Text(
                stringResource(R.string.app_font_size_hint),
                fontSize = AppType.Footnote,
                color = AppColors.TextSecondary,
                modifier = Modifier.padding(
                    start = SettingsRowHorizontalPadding,
                    end = SettingsRowHorizontalPadding,
                    bottom = 14.dp
                )
            )
        }

        SettingsSectionTitle(stringResource(R.string.settings_section_startup_bookshelf), "display_startup")
        DetailCard {
            DropdownSettingRow(
                label = stringResource(R.string.label_startup_screen),
                searchLabel = R.string.label_startup_screen,
                options = startupScreenOptions,
                selected = DataStoreManager.normalizeStartupScreen(uiState.startupScreen),
                onSelect = viewModel::saveStartupScreen
            )
            SettingsDivider()
            SettingsSwitchRow(
                label = stringResource(R.string.cover_reading_progress_enabled),
                searchLabel = R.string.cover_reading_progress_enabled,
                checked = uiState.coverReadingProgressEnabled,
                onCheckedChange = viewModel::saveCoverReadingProgressEnabled
            )
            SettingsDivider()
            SettingsSwitchRow(
                label = stringResource(R.string.label_splash_screen),
                searchLabel = R.string.label_splash_screen,
                checked = uiState.splashEnabled,
                onCheckedChange = viewModel::saveSplashEnabled
            )
        }

        SettingsSectionTitle(stringResource(R.string.settings_section_display_adaptation), "display_adaptation")
        DetailCard {
            SettingsSwitchRow(
                label = stringResource(R.string.label_e_ink_mode),
                searchLabel = R.string.label_e_ink_mode,
                supportingText = stringResource(R.string.e_ink_mode_description),
                checked = uiState.eInkModeEnabled,
                onCheckedChange = viewModel::saveEInkModeEnabled
            )
        }

        SettingsSectionTitle(stringResource(R.string.settings_section_more_visual), "display_visual")
        DetailCard {
            SettingsNavigationRow(
                label = stringResource(R.string.settings_visual_motion),
                supportingText = listOf(
                    stringResource(
                        when {
                            uiState.eInkModeEnabled || uiState.motionPreference == "reduced" ->
                                R.string.motion_preference_reduced
                            uiState.motionPreference == "fast" -> R.string.motion_preference_fast
                            else -> R.string.motion_preference_standard
                        }
                    ),
                    stringResource(
                        when (uiState.menuAnimationStyle) {
                            "normal" -> R.string.menu_animation_style_normal
                            else -> R.string.menu_animation_style_liquid
                        }
                    )
                ).joinToString("\n")
            ) {
                context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "visual_motion"))
            }
        }

        Spacer(Modifier.height(AppSpace.lg))
        Column(
            modifier = Modifier.padding(bottom = AppSpace.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpace.md)
        ) {
            MovedSettingsLink(
                text = stringResource(R.string.settings_find_reader_layout),
                category = "reading",
                targetSection = "reading_layout"
            )
            MovedSettingsLink(
                text = stringResource(R.string.settings_find_visual_motion),
                category = "visual_motion",
                targetSection = "visual_accessibility"
            )
        }
    }

    if (showAccentColorDialog) {
        ThemeColorDialog(
            initialColorHex = uiState.appAccentColor,
            onDismiss = { showAccentColorDialog = false },
            onConfirm = { color ->
                viewModel.saveAppAccentColor(color)
                showAccentColorDialog = false
            }
        )
    }

    pendingFontDelete?.let { preset ->
        val index = uiState.customFonts.indexOfFirst { it.id == preset.id }
        val fontName = preset.displayName(
            resources.getString(R.string.custom_font_numbered_name, index.coerceAtLeast(0) + 1)
        )
        SettingsAlertDialog(
            visible = true,
            title = stringResource(R.string.minimal_font_delete_title),
            message = stringResource(R.string.minimal_font_delete_message, fontName),
            confirmLabel = stringResource(R.string.delete),
            confirmRole = MochiDialogActionRole.Destructive,
            dismissLabel = stringResource(R.string.cancel),
            onConfirm = {
                viewModel.deleteGlobalFont(preset.id)
                pendingFontDelete = null
            },
            onDismissRequest = { pendingFontDelete = null }
        )
    }
}

@Composable
private fun ThemeColorSettingRow(
    colorHex: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val normalized = normalizeAppAccentHex(colorHex)
    SettingsRow(
        title = stringResource(R.string.label_app_accent_color),
        modifier = modifier.settingsSearchAnchor(R.string.label_app_accent_color),
        showChevron = true,
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(parseAppAccentArgb(normalized)))
                    .border(0.5.dp, AppColors.Divider, CircleShape)
            )
            Spacer(Modifier.width(AppSpace.sm))
            Text(normalized, fontSize = AppType.Subhead, color = AppColors.TextSecondary)
        }
    }
}

@Composable
private fun AppThemeSegmentedRow(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    Column(
        modifier = modifier
            .settingsSearchAnchor(R.string.label_app_theme)
            .fillMaxWidth()
            .padding(horizontal = SettingsRowHorizontalPadding, vertical = 14.dp)
    ) {
        Text(label, fontSize = AppType.Headline, color = AppColors.TextPrimary)
        Spacer(Modifier.height(10.dp))
        MochiSegmentedControl(
            selectedIndex = selectedIndex,
            onSelect = { index -> options.getOrNull(index)?.let { onSelect(it.first) } },
            items = persistentListOf(*options.map { it.second }.toTypedArray()),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun ThemeColorDialog(
    initialColorHex: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    modifier: Modifier = Modifier,
    dialogTitle: String? = null,
    confirmText: String? = null,
    resetText: String? = null,
    resetColorHex: String = DEFAULT_APP_ACCENT_HEX
) {
    val initialArgb = remember(initialColorHex) { parseAppAccentArgb(initialColorHex) }
    val initialHsv = remember(initialArgb) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialArgb, it) }
    }
    var hue by remember(initialArgb) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialArgb) { mutableFloatStateOf(initialHsv[1] * 100f) }
    var brightness by remember(initialArgb) { mutableFloatStateOf(initialHsv[2] * 100f) }
    var hexInput by remember(initialArgb) { mutableStateOf(appAccentHex(initialArgb)) }
    val isHexValid = hexInput.trim().matches(Regex("^#?[0-9A-Fa-f]{6}$"))
    val previewArgb = android.graphics.Color.HSVToColor(
        floatArrayOf(hue, saturation / 100f, brightness / 100f)
    )

    fun updateHexFromSliders() {
        hexInput = appAccentHex(
            android.graphics.Color.HSVToColor(
                floatArrayOf(hue, saturation / 100f, brightness / 100f)
            )
        )
    }

    fun updateFromArgb(argb: Int) {
        val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(argb, it) }
        hue = hsv[0]
        saturation = hsv[1] * 100f
        brightness = hsv[2] * 100f
        hexInput = appAccentHex(argb)
    }

    val dialogTitleText = dialogTitle ?: stringResource(R.string.app_accent_color_dialog_title)
    val actions = persistentListOf(
        MochiDialogAction(
            label = stringResource(R.string.cancel),
            role = MochiDialogActionRole.Cancel,
            onClick = {}
        ),
        MochiDialogAction(
            label = confirmText ?: stringResource(R.string.confirm),
            role = MochiDialogActionRole.Primary,
            enabled = isHexValid,
            onClick = { onConfirm(normalizeAppAccentHex(hexInput)) }
        )
    )
    val hueColors = remember {
        listOf(0f, 60f, 120f, 180f, 240f, 300f, 360f).map { h ->
            Color(android.graphics.Color.HSVToColor(floatArrayOf(h, 1f, 1f)))
        }
    }
    val saturationBrush = Brush.horizontalGradient(
        listOf(
            Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0f, brightness / 100f))),
            Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, brightness / 100f)))
        )
    )
    val brightnessBrush = Brush.horizontalGradient(
        listOf(
            Color.Black,
            Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation / 100f, 1f)))
        )
    )
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = "",
        actions = actions,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = dialogTitleText,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color(previewArgb))
                    .border(0.5.dp, AppColors.Divider, CircleShape)
            )
            ThemeColorSlider(
                label = stringResource(R.string.background_hue),
                value = hue,
                range = 0f..360f,
                trackBrush = Brush.horizontalGradient(hueColors),
                onValueChange = {
                    hue = it
                    updateHexFromSliders()
                }
            )
            ThemeColorSlider(
                label = stringResource(R.string.background_saturation),
                value = saturation,
                range = 0f..100f,
                trackBrush = saturationBrush,
                onValueChange = {
                    saturation = it
                    updateHexFromSliders()
                }
            )
            ThemeColorSlider(
                label = stringResource(R.string.background_lightness),
                value = brightness,
                range = 0f..100f,
                trackBrush = brightnessBrush,
                onValueChange = {
                    brightness = it
                    updateHexFromSliders()
                }
            )
            ShufangTextField(
                value = hexInput,
                onValueChange = { value ->
                    hexInput = value.take(7)
                    if (value.trim().matches(Regex("^#?[0-9A-Fa-f]{6}$"))) {
                        val normalized = normalizeAppAccentHex(value)
                        val hsv = FloatArray(3).also {
                            android.graphics.Color.colorToHSV(parseAppAccentArgb(normalized), it)
                        }
                        hue = hsv[0]
                        saturation = hsv[1] * 100f
                        brightness = hsv[2] * 100f
                    }
                },
                label = { Text(stringResource(R.string.app_accent_color_hex)) },
                supportingText = if (hexInput.isNotBlank() && !isHexValid) {
                    { Text(stringResource(R.string.app_accent_color_invalid)) }
                } else {
                    null
                },
                isError = hexInput.isNotBlank() && !isHexValid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth()
            )
            MochiButton(
                onClick = { updateFromArgb(parseAppAccentArgb(resetColorHex)) },
                modifier = Modifier.fillMaxWidth(),
                style = MochiButtonStyle.Tonal,
                minHeight = 44.dp
            ) {
                Text(
                    text = resetText ?: stringResource(R.string.app_accent_color_reset),
                    fontSize = AppType.Subhead,
                    color = AppColors.TextPrimary
                )
            }
        }
    }
}

@Composable
private fun ThemeColorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    trackBrush: Brush,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val span = (range.endInclusive - range.start).takeIf { it > 0f && it.isFinite() } ?: 1f
    val fraction = ((value - range.start) / span).coerceIn(0f, 1f)
    val thumbSize = 22.dp
    val density = LocalDensity.current
    val thumbPx = with(density) { thumbSize.toPx() }
    var widthPx by remember { mutableIntStateOf(0) }
    val update: (Float) -> Unit = { x ->
        val usable = (widthPx - thumbPx).coerceAtLeast(1f)
        val nextFraction = ((x - thumbPx / 2f) / usable).coerceIn(0f, 1f)
        onValueChange((range.start + nextFraction * span).let { snapped ->
            kotlin.math.round(snapped).toFloat().coerceIn(range.start, range.endInclusive)
        })
    }
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                fontSize = AppType.Subhead,
                color = AppColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Text("${value.toInt()}", fontSize = AppType.Footnote, color = AppColors.TextSecondary)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .onSizeChanged { widthPx = it.width }
                .pointerInput(range, widthPx) {
                    detectTapGestures(onPress = { offset -> update(offset.x) })
                }
                .pointerInput(range, widthPx) {
                    detectDragGestures { change, _ ->
                        update(change.position.x)
                        change.consume()
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = thumbSize / 2)
                    .height(4.dp)
                    .clip(MochiRoundedRectangle(2.dp))
                    .background(trackBrush)
            )
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = ((widthPx - thumbPx) * fraction).roundToInt().coerceAtLeast(0),
                            y = 0
                        )
                    }
                    .size(thumbSize)
                    .background(Color.White, CircleShape)
                    .border(0.5.dp, Color.Black.copy(alpha = 0.10f), CircleShape)
            )
        }
    }
}

// ─── 阅读目标 ────────────────────────────────────────────────

@Composable
fun ReadingGoalDetail(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    Column(modifier.fillMaxWidth()) {
        DetailCard {
            SettingsSliderItem(
                label = stringResource(R.string.label_daily_goal),
                value = uiState.dailyGoal.toFloat(),
                range = 10f..120f,
                valueText = stringResource(R.string.goal_minutes, uiState.dailyGoal),
                onChange = { viewModel.saveDailyGoal(it.toInt()) },
                steps = 21
            )
        }
    }
}

// ─── 存储管理 ────────────────────────────────────────────────

private val EInkSegmentGrays = listOf(
    Color(0xFF1A1A1A),
    Color(0xFF444444),
    Color(0xFF666666),
    Color(0xFF888888),
    Color(0xFFABABAB),
    Color(0xFFC8C8C8),
    Color(0xFFDDDDDD)
)

private val FormatColors = mapOf(
    "EPUB" to Color(0xFF4CAF50),
    "PDF" to Color(0xFF007AFF),
    "CBZ" to Color(0xFF34C759),
    "TXT" to Color(0xFF9B9B9B)
)

private val TabularFigures = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun StorageDetail(viewModel: SettingsViewModel, onOpenBooks: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    val info = uiState.storageInfo
    var showClearDialog by remember { mutableStateOf(false) }
    var showClearExternalTtsCacheDialog by remember { mutableStateOf(false) }

    val categoryLabels = listOf(
        stringResource(R.string.storage_app),
        stringResource(R.string.storage_cache),
        stringResource(R.string.storage_tts_short),
        stringResource(R.string.storage_books),
        stringResource(R.string.storage_covers),
        stringResource(R.string.dictionary_title),
        stringResource(R.string.storage_other)
    )
    val categoryBytes = listOf(
        info.appSizeBytes,
        info.cacheSizeBytes,
        info.externalTtsCacheSizeBytes,
        info.booksSizeBytes,
        info.coversSizeBytes,
        info.dictionarySizeBytes,
        info.otherSizeBytes
    )
    val displayColors = if (LocalEInkMode.current) {
        EInkSegmentGrays
    } else {
        listOf(
            AppColors.Accent,
            Color(0xFF8A909E),
            Color(0xFF3B91E8),
            Color(0xFF31C58B),
            Color(0xFF32ADE6),
            Color(0xFF9B76C8),
            Color(0xFF5FB8C6)
        )
    }

    Column(modifier.fillMaxWidth()) {
        StorageOverview(
            calculating = info.isCalculating,
            categoryLabels = categoryLabels,
            categoryBytes = categoryBytes,
            colors = displayColors,
            formatFileSize = viewModel::formatFileSize,
            onOpenBooks = onOpenBooks
        )

        SettingsSectionTitle(stringResource(R.string.storage_group_cleanup), "storage_cleanup")
        DetailCard {
            SettingsActionRow(
                label = stringResource(
                    R.string.storage_cleanup_amount,
                    viewModel.formatFileSize(info.cacheSizeBytes)
                ),
                searchLabel = R.string.clear_cache,
                onClick = viewModel::clearCache
            )
            SettingsDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsRowHorizontalPadding, vertical = 12.dp)
            ) {
                Text(
                    stringResource(R.string.external_tts_audio_cache),
                    fontSize = AppType.Headline,
                    color = AppColors.TextPrimary
                )
                Text(
                    stringResource(
                        R.string.external_tts_cache_usage,
                        viewModel.formatFileSize(info.externalTtsCacheSizeBytes)
                    ),
                    fontSize = AppType.Footnote,
                    color = AppColors.TextSecondary,
                    style = TabularFigures
                )
                Spacer(Modifier.height(AppSpace.sm))
                MochiProgressBar(
                    progress = (
                        info.externalTtsCacheSizeBytes / (info.externalTtsCacheLimitMb * 1024f * 1024f)
                    ).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                    color = AppColors.Accent
                )
            }
            SettingsDivider()
            SettingsSliderItem(
                label = stringResource(R.string.external_tts_cache_limit),
                searchLabel = R.string.external_tts_cache_limit,
                value = info.externalTtsCacheLimitMb.toFloat(),
                range = ExternalTtsConfig.MIN_AUDIO_CACHE_LIMIT_MB.toFloat()..ExternalTtsConfig.MAX_AUDIO_CACHE_LIMIT_MB.toFloat(),
                valueText = stringResource(R.string.external_tts_cache_limit_value, info.externalTtsCacheLimitMb),
                step = 32f,
                onChange = { viewModel.saveExternalTtsCacheLimitMb(it.toInt()) }
            )
            Text(
                stringResource(R.string.external_tts_cache_limit_desc),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = SettingsRowHorizontalPadding, end = SettingsRowHorizontalPadding, bottom = 14.dp),
                fontSize = AppType.Footnote,
                color = AppColors.TextSecondary
            )
            SettingsDivider(inset = SettingsDividerInset.Glyph)
            SettingsActionRow(
                icon = AppIcons.Trash,
                label = stringResource(R.string.clear_external_tts_cache),
                searchLabel = R.string.clear_external_tts_cache,
                destructive = true,
                onClick = { showClearExternalTtsCacheDialog = true }
            )
        }

        SettingsSectionTitle(stringResource(R.string.clear_all_data), "storage_clear_all")
        DetailCard {
            SettingsActionRow(
                icon = AppIcons.TrashSimple,
                label = stringResource(R.string.clear_all_data),
                searchLabel = R.string.clear_all_data,
                destructive = true,
                onClick = { showClearDialog = true }
            )
        }
        Spacer(Modifier.height(AppSpace.lg))
    }

    if (showClearExternalTtsCacheDialog) {
        SettingsAlertDialog(
            visible = true,
            title = stringResource(R.string.clear_external_tts_cache),
            message = stringResource(R.string.clear_external_tts_cache_confirm),
            onDismissRequest = { showClearExternalTtsCacheDialog = false },
            confirmLabel = stringResource(R.string.clear),
            confirmRole = ui.feice.mochi.basic.MochiDialogActionRole.Destructive,
            onConfirm = {
                viewModel.clearExternalTtsAudioCache()
                showClearExternalTtsCacheDialog = false
            },
            dismissLabel = stringResource(R.string.cancel)
        )
    }
    if (showClearDialog) {
        SettingsAlertDialog(
            visible = true,
            title = stringResource(R.string.clear_all_data),
            message = stringResource(R.string.clear_all_confirm),
            onDismissRequest = { showClearDialog = false },
            confirmLabel = stringResource(R.string.clear),
            confirmRole = ui.feice.mochi.basic.MochiDialogActionRole.Destructive,
            onConfirm = {
                viewModel.clearAllData()
                showClearDialog = false
            },
            dismissLabel = stringResource(R.string.cancel)
        )
    }
}

@Composable
fun StorageBooksDetail(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    val info = uiState.storageInfo
    Column(modifier.fillMaxWidth()) {
        when {
            info.isCalculating && info.bookDetails.isEmpty() -> {
                ShufangLoading(caption = stringResource(R.string.calculating))
            }
            info.bookDetails.isEmpty() -> {
                EmptyState(
                    message = stringResource(R.string.storage_books_empty),
                    icon = AppIcons.Books,
                    modifier = Modifier.fillMaxWidth().padding(vertical = AppSpace.xl)
                )
            }
            else -> {
                Text(
                    text = stringResource(
                        R.string.storage_books_total_summary,
                        info.bookDetails.size,
                        viewModel.formatFileSize(info.booksSizeBytes)
                    ),
                    modifier = Modifier.padding(
                        start = SettingsPageMargin + SettingsRowHorizontalPadding,
                        end = SettingsPageMargin + SettingsRowHorizontalPadding,
                        top = AppSpace.sm,
                        bottom = 10.dp
                    ),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Footnote,
                    style = TabularFigures
                )
                DetailCard {
                    info.bookDetails.forEachIndexed { index, item ->
                        if (index > 0) SettingsDivider()
                        StorageBookRow(
                            title = item.title,
                            format = item.format,
                            size = viewModel.formatFileSize(item.sizeBytes)
                        )
                    }
                }
                Spacer(Modifier.height(AppSpace.lg))
            }
        }
    }
}

@Composable
private fun StorageBookRow(
    title: String,
    format: String,
    size: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = SettingsRowHorizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = AppType.Headline,
                color = AppColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val formatColor = FormatColors[format] ?: AppColors.TextSecondary
            Text(
                text = format,
                fontSize = AppType.Caption,
                fontWeight = FontWeight.SemiBold,
                color = formatColor
            )
        }
        Spacer(Modifier.width(AppSpace.md))
        Text(
            text = size,
            fontSize = AppType.Footnote,
            color = AppColors.TextSecondary,
            maxLines = 1,
            style = TabularFigures
        )
    }
}

private fun storageLerp(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction.coerceIn(0f, 1f)

/** Kept for the storage visualization unit tests; no longer drives the sector chart. */
internal fun storageLayerVisibleHeight(
    targetHeight: Float,
    seedHeight: Float,
    settleProgress: Float,
    fillProgress: Float
): Float {
    if (targetHeight <= 0f) return 0f
    val initialHeight = seedHeight.coerceIn(0f, targetHeight)
    return storageLerp(initialHeight, targetHeight, fillProgress) * settleProgress.coerceIn(0f, 1f)
}

@Composable
private fun StorageOverview(
    calculating: Boolean,
    categoryLabels: List<String>,
    categoryBytes: List<Long>,
    colors: List<Color>,
    formatFileSize: (Long) -> String,
    onOpenBooks: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motionEnabled = LocalMotionEnabled.current
    var selectedIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val animatedBytes = categoryBytes.mapIndexed { index, bytes ->
        animateFloatAsState(
            targetValue = if (calculating) 0f else bytes.toFloat(),
            animationSpec = if (motionEnabled) MochiMotionTokens.Page else snap(),
            label = "storageBytes$index"
        ).value
    }
    val visibleBytes = animatedBytes.map { bytes -> bytes.coerceAtLeast(0f).roundToLong() }
    val visibleTotal = visibleBytes.sum()
    val chartPoints = persistentListOf(*categoryLabels.indices.map { index ->
        MochiChartPoint(
            label = categoryLabels[index],
            value = visibleBytes.getOrElse(index) { 0L }.toFloat(),
            color = colors.getOrElse(index) { Color.Gray }
        )
    }.toTypedArray())

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AppSpace.sm, bottom = AppSpace.xs)
    ) {
        Text(
            text = if (calculating) {
                stringResource(R.string.calculating)
            } else {
                stringResource(R.string.storage_total_footprint, formatFileSize(visibleTotal))
            },
            modifier = Modifier.padding(
                start = SettingsPageMargin + SettingsRowHorizontalPadding,
                end = SettingsPageMargin + SettingsRowHorizontalPadding,
                bottom = 10.dp
            ),
            fontSize = AppType.Footnote,
            color = AppColors.TextSecondary,
            style = TabularFigures
        )
        DetailCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsRowHorizontalPadding, vertical = AppSpace.md),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(modifier = Modifier.size(208.dp), contentAlignment = Alignment.Center) {
                    MochiSectorChart(
                        points = chartPoints,
                        modifier = Modifier.fillMaxSize(),
                        innerRadiusRatio = 0.70f,
                        valueFormatter = { value -> formatFileSize(value.toLong()) },
                        onSelectionChange = { selectedIndex = it },
                        centerContent = { selected ->
                            val centerBytes = selected?.let { visibleBytes.getOrNull(it) } ?: visibleTotal
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = formatFileSize(centerBytes),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AppColors.TextPrimary,
                                    maxLines = 1
                                )
                                val centerLabel = selected?.let { categoryLabels.getOrNull(it) }
                                if (centerLabel != null) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = centerLabel,
                                        fontSize = AppType.Caption,
                                        color = AppColors.TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    )
                }
                Spacer(Modifier.height(AppSpace.sm))
                categoryLabels.indices.forEach { index ->
                    StorageCategoryRow(
                        color = colors.getOrElse(index) { Color.Gray },
                        label = categoryLabels[index],
                        size = formatFileSize(visibleBytes.getOrElse(index) { 0L }),
                        showProgress = calculating,
                        dimmed = selectedIndex != null && selectedIndex != index,
                        highlighted = selectedIndex == index,
                        onClick = if (index == 3) onOpenBooks else null
                    )
                }
            }
        }
    }
}

private val StorageCategoryRowHeight = 52.dp

@Composable
private fun StorageCategoryRow(
    color: Color,
    label: String,
    size: String,
    showProgress: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    highlighted: Boolean = false
) {
    val rowModifier = modifier
        .fillMaxWidth()
        .height(StorageCategoryRowHeight)
        .then(if (onClick != null) Modifier.lumiRowClickable(onClick = onClick) else Modifier)
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(if (highlighted) 10.dp else 9.dp)
                .clip(CircleShape)
                .background(if (dimmed) color.copy(alpha = 0.4f) else color)
        )
        Spacer(Modifier.width(AppSpace.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = AppType.Footnote,
                color = if (highlighted) AppColors.TextPrimary else AppColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = size,
                fontSize = AppType.Subhead,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary,
                maxLines = 1,
                style = TabularFigures
            )
        }
        when {
            showProgress -> MochiActivityIndicator(
                modifier = Modifier.size(17.dp),
                color = AppColors.TextSecondary.copy(alpha = 0.45f)
            )
            onClick != null -> Icon(
                AppIcons.CaretRight,
                contentDescription = null,
                tint = AppColors.TextSecondary.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Action row kept for instrumented compatibility: press feedback, no ripple, no chevron. */
@NonRestartableComposable
@Composable
internal fun StorageActionRow(
    icon: ImageVector?,
    label: String,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    searchLabel: Int? = null,
    onClick: () -> Unit
) {
    SettingsActionRow(
        label = label,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        destructive = destructive,
        searchLabel = searchLabel
    )
}

// ─── 备份与恢复 ──────────────────────────────────────────────

@Composable
fun BackupRestoreDetail(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val genericErrorText = stringResource(R.string.error)
    val backupPickerFailureText = stringResource(R.string.backup_failed, genericErrorText)
    val restorePickerFailureText = stringResource(R.string.restore_failed, genericErrorText)
    var showRestoreConfirmation by rememberSaveable { mutableStateOf(false) }
    // 加密备份的密码只放在弹层内 remember 状态里，不进 rememberSaveable、不落盘。
    var encryptedBackupUri by remember { mutableStateOf<Uri?>(null) }
    var encryptedRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var encryptedRestoreError by remember { mutableStateOf(false) }
    var encryptedRestoreInFlight by remember { mutableStateOf(false) }
    val restoreWrongPasswordText = stringResource(R.string.encrypted_backup_wrong_password)

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                runCatching { viewModel.backup(it) }
            }
        }
    }

    val encryptedBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        uri?.let { encryptedBackupUri = it }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { picked ->
            scope.launch {
                runCatching { viewModel.restore(picked) }
                    .onFailure { error ->
                        if (error is EncryptedBackupException.PasswordRequired) {
                            encryptedRestoreError = false
                            encryptedRestoreUri = picked
                        }
                    }
            }
        }
    }

    Column(modifier.fillMaxWidth()) {
        DetailCard {
            SettingsRow(
                title = stringResource(R.string.backup_data_action),
                modifier = Modifier.settingsSearchAnchor(R.string.backup_data_action),
                icon = AppIcons.UploadSimple,
                showChevron = false,
                onClick = {
                    val timestamp = java.text.SimpleDateFormat(
                        "yyyyMMdd_HHmmss",
                        java.util.Locale.getDefault()
                    ).format(java.util.Date())
                    runCatching {
                        backupLauncher.launch("shufang_backup_$timestamp.zip")
                    }.onFailure {
                        AppToastBus.show(backupPickerFailureText, long = true)
                    }
                }
            )
            SettingsDivider(inset = SettingsDividerInset.Glyph)
            SettingsRow(
                title = stringResource(R.string.encrypted_backup_action),
                subtitle = stringResource(R.string.encrypted_backup_action_summary),
                icon = AppIcons.Lock,
                showChevron = false,
                enabled = !uiState.isProcessing,
                onClick = {
                    val timestamp = java.text.SimpleDateFormat(
                        "yyyyMMdd_HHmmss",
                        java.util.Locale.getDefault()
                    ).format(java.util.Date())
                    runCatching {
                        encryptedBackupLauncher.launch("shufang_backup_encrypted_$timestamp.zip")
                    }.onFailure {
                        AppToastBus.show(backupPickerFailureText, long = true)
                    }
                }
            )
            SettingsDivider(inset = SettingsDividerInset.Glyph)
            SettingsRow(
                title = stringResource(R.string.restore_data_action),
                modifier = Modifier.settingsSearchAnchor(R.string.restore_data_action),
                icon = AppIcons.DownloadSimple,
                showChevron = false,
                onClick = { showRestoreConfirmation = true }
            )
            ShufangReveal(uiState.backupStatus.isNotEmpty()) {
                SettingsDivider(inset = SettingsDividerInset.Glyph)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsRowHorizontalPadding, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uiState.isProcessing) {
                        MochiActivityIndicator(modifier = Modifier.size(18.dp), color = AppColors.Accent)
                        Spacer(Modifier.width(AppSpace.md))
                    }
                    Text(
                        text = uiState.backupStatus,
                        fontSize = AppType.Footnote,
                        color = if (uiState.backupFailed) AppColors.Destructive else AppColors.TextSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(AppSpace.md))
        ScheduledBackupSettings(viewModel.backupSchedule)
        Spacer(Modifier.height(AppSpace.md))

        DetailCard {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsRowHorizontalPadding, vertical = 14.dp)
            ) {
                Text(
                    text = stringResource(R.string.backup_contents_title),
                    fontSize = AppType.Subhead,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary
                )
                Spacer(Modifier.height(AppSpace.xs))
                listOf(
                    R.string.backup_content_profile_settings,
                    R.string.backup_content_library,
                    R.string.backup_content_reading,
                    R.string.backup_content_resources,
                    R.string.backup_content_books
                ).forEach { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 3.dp)
                    ) {
                        Box(
                            Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(AppColors.Accent)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(item),
                            fontSize = AppType.Footnote,
                            color = AppColors.TextSecondary
                        )
                    }
                }
                Spacer(Modifier.height(AppSpace.sm))
                Text(
                    text = stringResource(R.string.backup_advice),
                    fontSize = AppType.Footnote,
                    color = AppColors.Accent,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(Modifier.height(AppSpace.lg))
        SettingsSearchHint(
            linkText = stringResource(R.string.backup_webdav_link),
            modifier = Modifier.padding(bottom = AppSpace.lg)
        ) {
            context.startActivity(DetailActivity.createIntent(context, "webdav"))
        }
    }

    if (showRestoreConfirmation) {
        SettingsAlertDialog(
            visible = true,
            title = stringResource(R.string.restore_replace_title),
            message = stringResource(R.string.restore_replace_message),
            onDismissRequest = { showRestoreConfirmation = false },
            confirmLabel = stringResource(R.string.restore_confirm_action),
            confirmRole = ui.feice.mochi.basic.MochiDialogActionRole.Destructive,
            onConfirm = {
                showRestoreConfirmation = false
                runCatching {
                    restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                }.onFailure {
                    AppToastBus.show(restorePickerFailureText, long = true)
                }
            },
            dismissLabel = stringResource(R.string.cancel)
        )
    }

    EncryptedBackupCreateDialog(
        visible = encryptedBackupUri != null,
        onDismissRequest = { encryptedBackupUri = null },
        onConfirm = { password ->
            val targetUri = encryptedBackupUri
            encryptedBackupUri = null
            if (targetUri == null) {
                password.fill('\u0000')
            } else {
                scope.launch {
                    try {
                        runCatching { viewModel.backupEncrypted(targetUri, password) }
                    } finally {
                        password.fill('\u0000')
                    }
                }
            }
        }
    )

    EncryptedBackupRestoreDialog(
        visible = encryptedRestoreUri != null,
        busy = encryptedRestoreInFlight || uiState.isProcessing,
        errorText = if (encryptedRestoreError) restoreWrongPasswordText else null,
        onPasswordEdited = { if (encryptedRestoreError) encryptedRestoreError = false },
        onDismissRequest = {
            if (!encryptedRestoreInFlight && !uiState.isProcessing) {
                encryptedRestoreUri = null
                encryptedRestoreError = false
            }
        },
        onConfirm = { password ->
            val sourceUri = encryptedRestoreUri
            if (sourceUri == null) {
                password.fill('\u0000')
            } else {
                encryptedRestoreError = false
                encryptedRestoreInFlight = true
                scope.launch {
                    try {
                        runCatching { viewModel.restore(sourceUri, password) }
                            .onSuccess {
                                encryptedRestoreUri = null
                                encryptedRestoreError = false
                            }
                            .onFailure { error ->
                                val wrongPassword = error is EncryptedBackupException.WrongPassword
                                encryptedRestoreError = wrongPassword
                                if (!wrongPassword) encryptedRestoreUri = null
                            }
                    } finally {
                        password.fill('\u0000')
                        encryptedRestoreInFlight = false
                    }
                }
            }
        }
    )
}

// ─── 关于应用 ────────────────────────────────────────────────

@Composable
fun AboutDetail(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val uiState by viewModel.uiState.collectAsState()
    val update = uiState.updateCheck

    fun openDoc(title: String, file: String) {
        context.startActivity(
            Intent(context, WebViewActivity::class.java)
                .putExtra("title", title)
                .putExtra("file", file)
        )
    }

    fun openUrl(url: String) {
        app.shufang.reader.util.AppBrowser.open(context, url)
    }

    if (update.showPolicyUpdateDialog) {
        PolicyUpdateDialog(
            hasTermsUpdate = update.hasTermsUpdate,
            termsVersion = update.termsVersion,
            hasPrivacyUpdate = update.hasPrivacyUpdate,
            privacyVersion = update.privacyVersion,
            onAccept = {
                if (update.hasTermsUpdate) viewModel.acceptTermsUpdate(update.termsVersion)
                if (update.hasPrivacyUpdate) viewModel.acceptPrivacyUpdate(update.privacyVersion)
            },
            onDecline = {
                (context as? android.app.Activity)?.finishAffinity()
            },
            onViewTerms = { BundledPolicy.TERMS.open(context, update.termsVersion) },
            onViewPrivacy = { BundledPolicy.PRIVACY.open(context, update.privacyVersion) }
        )
    }

    Column(modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AppSpace.sm, bottom = AppSpace.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.mipmap.ic_launcher),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .size(88.dp)
                    .clip(AppRoundedCornerShape(22.dp))
            )
            Spacer(Modifier.height(AppSpace.md))
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                fontSize = AppType.Footnote,
                color = AppColors.TextSecondary
            )
        }

        DetailCard {
            SettingsNavigationRow(
                label = stringResource(R.string.github_repository),
                supportingText = "github.com/ook826092-cloud/shufang-reader",
                onClick = { openUrl("https://github.com/ook826092-cloud/shufang-reader") }
            )
            SettingsDivider()
            SettingsNavigationRow(label = stringResource(R.string.title_changelog)) {
                context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "changelog"))
            }
            SettingsDivider()
            SettingsNavigationRow(label = stringResource(R.string.log_center_title)) {
                context.startActivity(Intent(context, LogCenterActivity::class.java))
            }
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.open_source_licenses),
                supportingText = stringResource(R.string.about_license_attribution),
                searchLabel = R.string.open_source_licenses
            ) {
                context.startActivity(DetailActivity.createIntent(context, "licenses"))
            }
        }

        Spacer(Modifier.height(AppSpace.lg))

        DetailCard {
            SettingsNavigationRow(
                label = stringResource(R.string.privacy_policy),
                searchLabel = R.string.privacy_policy,
                onClick = { openDoc(resources.getString(R.string.privacy_policy), "privacy.html") }
            )
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.terms_of_service),
                searchLabel = R.string.terms_of_service,
                onClick = { openDoc(resources.getString(R.string.terms_of_service), "terms.html") }
            )
        }
        Spacer(Modifier.height(AppSpace.lg))
    }
}

// ─── 更新日志 ────────────────────────────────────────────────

data class ChangelogEntry(val version: String, val items: List<String>)

@Composable
fun ChangelogDetail(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val entries = remember {
        try {
            val text = context.assets.open("changelog.md").bufferedReader().use { it.readText() }
            parseChangelog(text)
        } catch (_: Exception) {
            emptyList()
        }
    }

    if (entries.isEmpty()) {
        EmptyState(
            stringResource(R.string.no_content),
            modifier.fillMaxWidth().padding(vertical = 64.dp),
            icon = AppIcons.FileText
        )
        return
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppSpace.sm)
    ) {
        entries.forEachIndexed { index, entry ->
            val isLatest = index == 0
            DetailCard(modifier = Modifier.padding(bottom = 12.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = SettingsRowHorizontalPadding, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            entry.version,
                            fontSize = AppType.Headline,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.TextPrimary
                        )
                        if (isLatest) {
                            Spacer(Modifier.width(AppSpace.sm))
                            Box(
                                Modifier
                                    .clip(AppRoundedCornerShape(6.dp))
                                    .background(AppColors.Accent)
                                    .padding(horizontal = AppSpace.sm, vertical = 2.dp)
                            ) {
                                Text(
                                    stringResource(R.string.latest_label),
                                    fontSize = AppType.Caption,
                                    color = AppColors.OnAccent
                                )
                            }
                        }
                    }
                    if (entry.items.isNotEmpty()) {
                        Spacer(Modifier.height(AppSpace.sm))
                        entry.items.forEach { item ->
                            Text(
                                text = item,
                                fontSize = AppType.Footnote,
                                color = AppColors.TextSecondary,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─── 高亮颜色色卡管理 ─────────────────────────────────────────

private val defaultHighlightColors = listOf(
    "#D6C58D", "#CFA09A", "#A7B59D", "#9DAFC1", "#B2A198", "#AFB0AC"
)

@Composable
fun HighlightColorDetail(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    val palettes = remember { mutableStateListOf<HighlightPalette>() }
    LaunchedEffect(uiState.customHighlightPalettes) {
        if (palettes.toList() != uiState.customHighlightPalettes) {
            palettes.clear()
            palettes.addAll(uiState.customHighlightPalettes)
        }
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var paletteName by remember { mutableStateOf("") }
    var colorTarget by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    fun savePalettes() = viewModel.saveCustomHighlightPalettes(palettes.toList())

    fun updateSlot(paletteIndex: Int, slotIndex: Int, hex: String) {
        val palette = palettes.getOrNull(paletteIndex) ?: return
        val updated = palette.normalizedColors.toMutableList().apply { this[slotIndex] = hex }
        palettes[paletteIndex] = palette.copy(colors = updated)
        savePalettes()
    }

    fun deletePalette(index: Int) {
        val removed = palettes.removeAt(index)
        if (uiState.activeHighlightPaletteId == removed.id) viewModel.saveActiveHighlightPalette(null)
        savePalettes()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppSpace.sm)
    ) {
        DetailCard {
            Text(
                stringResource(R.string.highlight_color_palette_tip),
                fontSize = AppType.Footnote,
                color = AppColors.TextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsRowHorizontalPadding, vertical = 12.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        DetailCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsRowHorizontalPadding, vertical = 14.dp)
            ) {
                Text(
                    stringResource(R.string.highlight_all_palettes),
                    fontSize = AppType.Section,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary
                )
                Spacer(Modifier.height(AppSpace.sm))
                HighlightPaletteRow(
                    palette = HighlightPalette(
                        id = "default",
                        name = stringResource(R.string.highlight_default_palette),
                        colors = defaultHighlightColors
                    ),
                    selected = uiState.activeHighlightPaletteId == null,
                    isDefault = true,
                    onSelect = { viewModel.saveActiveHighlightPalette(null) },
                    onSlotClick = {}
                )
                palettes.forEachIndexed { index, palette ->
                    SettingsDivider(inset = 0.dp)
                    HighlightPaletteRow(
                        palette = palette,
                        selected = uiState.activeHighlightPaletteId == palette.id,
                        isDefault = false,
                        onSelect = { viewModel.saveActiveHighlightPalette(palette.id) },
                        onSlotClick = { slot -> colorTarget = index to slot },
                        onDelete = { deletePalette(index) }
                    )
                }
                Spacer(Modifier.height(AppSpace.md))
                MochiButton(
                    onClick = {
                        paletteName = ""
                        showCreateDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    style = MochiButtonStyle.Tonal,
                    minHeight = 48.dp
                ) {
                    Text(
                        text = stringResource(R.string.highlight_create_palette),
                        color = AppColors.Accent,
                        fontSize = AppType.Headline,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(AppSpace.lg))
    }

    if (showCreateDialog) {
        SettingsAlertDialog(
            visible = true,
            title = stringResource(R.string.highlight_create_palette),
            onDismissRequest = { showCreateDialog = false },
            confirmLabel = stringResource(R.string.confirm),
            confirmEnabled = paletteName.isNotBlank(),
            onConfirm = {
                val name = paletteName.trim()
                if (name.isNotBlank()) {
                    val palette = HighlightPalette(name = name)
                    palettes.add(palette)
                    savePalettes()
                    viewModel.saveActiveHighlightPalette(palette.id)
                }
                showCreateDialog = false
            },
            dismissLabel = stringResource(R.string.cancel)
        ) {
            ShufangTextField(
                value = paletteName,
                onValueChange = { paletteName = it },
                label = { Text(stringResource(R.string.highlight_palette_name)) },
                placeholder = { Text(stringResource(R.string.highlight_palette_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    colorTarget?.let { (paletteIndex, slotIndex) ->
        ThemeColorDialog(
            initialColorHex = palettes.getOrNull(paletteIndex)?.normalizedColors?.getOrNull(slotIndex)
                ?: defaultHighlightColors[slotIndex],
            dialogTitle = stringResource(R.string.highlight_palette_set_color),
            resetText = stringResource(R.string.highlight_reset_default),
            resetColorHex = defaultHighlightColors[slotIndex],
            onDismiss = { colorTarget = null },
            onConfirm = { hex ->
                updateSlot(paletteIndex, slotIndex, hex)
                colorTarget = null
            }
        )
    }
}

@Composable
private fun HighlightPaletteRow(
    palette: HighlightPalette,
    selected: Boolean,
    isDefault: Boolean,
    onSelect: () -> Unit,
    onSlotClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onDelete: () -> Unit = {}
) {
    val safeColors = palette.normalizedColors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(AppRoundedCornerShape(10.dp))
            .lumiRowClickable(onClick = onSelect)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                safeColors.forEachIndexed { index, hex ->
                    HighlightPaletteSlot(
                        hex = hex,
                        enabled = !isDefault,
                        onClick = { onSlotClick(index) }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = palette.name,
                fontSize = AppType.Footnote,
                color = AppColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Spacer(Modifier.width(6.dp))
            Icon(
                AppIcons.Check,
                contentDescription = null,
                tint = AppColors.Accent,
                modifier = Modifier.size(18.dp)
            )
        }
        if (!isDefault) {
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .lumiRowClickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(
                    AppIcons.TrashSimple,
                    contentDescription = stringResource(R.string.highlight_palette_delete),
                    modifier = Modifier.size(18.dp),
                    tint = AppColors.Destructive
                )
            }
        }
    }
}

@Composable
private fun HighlightPaletteSlot(
    hex: String?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = hex?.let {
        runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
    }
    val shape = CircleShape
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(shape)
            .then(
                if (enabled) {
                    Modifier.lumiRowClickable(onClick = onClick)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(shape)
                .then(
                    if (color != null) {
                        Modifier
                            .background(color)
                            .border(0.5.dp, AppColors.Divider, shape)
                    } else {
                        Modifier.border(1.5.dp, AppColors.TextSecondary.copy(alpha = 0.42f), shape)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (color == null) {
                ControlIcon(
                    AppIcons.Plus,
                    contentDescription = stringResource(R.string.highlight_palette_set_color),
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

private fun parseChangelog(text: String): List<ChangelogEntry> {
    val result = mutableListOf<ChangelogEntry>()
    var currentVersion: String? = null
    val currentItems = mutableListOf<String>()
    for (line in text.lines()) {
        when {
            line.startsWith("## ") -> {
                if (currentVersion != null) {
                    result.add(ChangelogEntry(currentVersion, currentItems.toList()))
                    currentItems.clear()
                }
                currentVersion = line.removePrefix("##").trim()
            }
            line.startsWith("· ") -> currentItems.add(line.removePrefix("· ").trim())
            line.startsWith("### ") -> Unit
            line.isNotBlank() && currentVersion != null && line.trim() !in currentItems ->
                currentItems.add(line.trim())
        }
    }
    if (currentVersion != null) {
        result.add(ChangelogEntry(currentVersion, currentItems.toList()))
    }
    return result
}
