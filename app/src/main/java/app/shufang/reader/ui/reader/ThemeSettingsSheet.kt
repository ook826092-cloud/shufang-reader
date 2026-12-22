@file:Suppress(
    "FunctionNaming",
    "MagicNumber",
    "LongMethod",
    "CyclomaticComplexMethod",
    "TooManyFunctions",
    "UnusedParameter",
    "LongParameterList",
    "ReturnCount",
    "NestedBlockDepth",
    "ComplexCondition",
    "UnusedPrivateMember",
    "ComposeParameterOrder"
)

package app.shufang.reader.ui.reader

import android.annotation.SuppressLint
import android.net.Uri
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.ColorUtils
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.CustomFontPreset
import app.shufang.reader.domain.model.ReaderBackgroundPreset
import app.shufang.reader.domain.model.ReaderBackgroundType
import app.shufang.reader.domain.model.ReaderCornerContent
import app.shufang.reader.domain.model.ReaderCornerMargins
import app.shufang.reader.domain.model.ReaderImageAdjustments
import app.shufang.reader.domain.model.ReaderLayoutTarget
import app.shufang.reader.domain.model.ReaderPageCorner
import app.shufang.reader.domain.model.ReaderPunctuationWidth
import app.shufang.reader.domain.model.ReaderTextAlignment
import app.shufang.reader.domain.model.ReaderThemeSettings
import app.shufang.reader.domain.model.ReaderThemeSuite
import app.shufang.reader.domain.model.ReaderThemeSuites
import app.shufang.reader.domain.model.ReaderVolumeKeyAction
import app.shufang.reader.domain.model.ReaderWritingMode
import app.shufang.reader.domain.model.normalizeReaderThemeSuiteName
import app.shufang.reader.domain.model.readerThemeSuiteNameCodePointCount
import app.shufang.reader.domain.model.resolveImageSource
import app.shufang.reader.ui.components.AppDropdownMenu
import app.shufang.reader.ui.components.AppDropdownMenuItem
import app.shufang.reader.ui.components.ConfigurableBottomSheetBackHandler
import app.shufang.reader.ui.components.LocalReaderStatusBarVisible
import app.shufang.reader.ui.components.LumiMorphText
import app.shufang.reader.ui.components.PillSlider
import app.shufang.reader.ui.components.adaptiveSheetFrame
import app.shufang.reader.ui.components.animateBottomSheetIn
import app.shufang.reader.ui.components.animateBottomSheetOut
import app.shufang.reader.ui.components.horizontalBleed
import app.shufang.reader.ui.components.materialBottomSheetMotion
import app.shufang.reader.ui.components.snapSliderValue
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.reader.engine.readerVariableWeightRange
import app.shufang.reader.ui.reader.engine.resolveReaderTypeface
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.KaiTi
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.ui.theme.fangSongFamily
import app.shufang.reader.ui.theme.resolveAppFontFamily
import app.shufang.reader.util.epub.EpubRenderMode
import app.shufang.reader.util.readerLetterSpacingEm
import coil3.compose.AsyncImage
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.rememberMochiSheetState

private val AccentColor: Color @Composable get() = AppColors.Accent
private val LightTextSecondary: Color @Composable get() = AppColors.TextSecondary
private val LightBgGray: Color @Composable get() = AppColors.BgGray
private val LightCardBg: Color @Composable get() = AppColors.CardBg
private val LightDivider: Color @Composable get() = AppColors.Divider

// Reader paper colour seeds used by the theme-suite preview cards.
private val ReaderDayBg = Color(0xFFFFFFFF)
private val ReaderNightBg = Color(0xFF1C1C1E)

private const val LIGHT_GRAY_BACKGROUND_ARGB = 0xFFF2F2F7.toInt()
private const val OLED_BACKGROUND_ARGB = 0xFF000000.toInt()

// ---------------------------------------------------------------------------------------------
// Dialogs
// ---------------------------------------------------------------------------------------------

@Composable
private fun ThemeSettingsConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    // 统一走 mochi-compose 招牌对话框（SheetAlertDialog → MochiDialog）。
    SheetAlertDialog(
        title = title,
        message = message,
        confirmLabel = confirmLabel,
        destructive = destructive,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@Composable
private fun SliderValueInputDialog(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    format: (Float) -> String,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val initialText = remember(value) {
        if (value == value.toLong().toFloat()) value.toLong().toString() else value.toString()
    }
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(initialText, selection = TextRange(0, initialText.length)))
    }
    val parsedFloat = textFieldValue.text.toFloatOrNull()
    val isValid = parsedFloat != null && parsedFloat >= range.start && parsedFloat <= range.endInclusive
    val confirm = {
        val v = textFieldValue.text.toFloatOrNull()?.coerceIn(range.start, range.endInclusive)
        if (v != null) {
            onConfirm(v)
            onDismiss()
        }
    }
    val cancelLabel = stringResource(R.string.cancel)
    val confirmLabel = stringResource(R.string.confirm)
    val actions = persistentListOf(
        MochiDialogAction(label = cancelLabel, role = MochiDialogActionRole.Cancel, onClick = onDismiss),
        MochiDialogAction(label = confirmLabel, role = MochiDialogActionRole.Primary, enabled = isValid, onClick = { confirm() })
    )
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = label,
        message = "${format(range.start)} ~ ${format(range.endInclusive)}",
        actions = actions
    ) {
        LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
        val borderColor = if (textFieldValue.text.isNotEmpty() && !isValid) AppColors.Destructive else LightDivider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(AppRoundedCornerShape(14.dp))
                .background(LightBgGray)
                .border(0.5.dp, borderColor, AppRoundedCornerShape(14.dp))
                .padding(vertical = 12.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicTextField(
                value = textFieldValue,
                onValueChange = { textFieldValue = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (range.start < 0f) KeyboardType.Text else KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
                textStyle = TextStyle(
                    fontSize = AppType.Title,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isValid || textFieldValue.text.isEmpty()) AppColors.TextPrimary else AppColors.Destructive,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (textFieldValue.text.isEmpty()) {
                            Text(
                                format(value),
                                fontSize = AppType.Title,
                                fontWeight = FontWeight.SemiBold,
                                color = LightTextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        inner()
                    }
                }
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Aa panel
// ---------------------------------------------------------------------------------------------

/**
 * 阅读外观（Aa）面板（Apple Books / 点墨级界面设置）：紧凑圆润顶栏 + 四格分段胶囊（文字 / 排版 /
 * 配色 / 翻页）+ 干净分组白卡 + 细轨圆球滑块 + 0.5dp 左缩进细线。
 * 文字页：字号 / 正文字重 / 亮度 / 遮罩滑块与 A−/A+ 步进、字体网格；排版页：版式、行距与四向页边距、
 * 排版方向与简繁转换；配色页：冷白/浅灰/OLED 纯黑背景圆卡、显示模式、主题套装与主题包；翻页页：
 * 翻页效果、辅助阅读与高级设置入口。外壳为顶圆底方冷灰白面板 + grabber + 弹簧动效。
 */
@Composable
fun ThemeSettingsSheet(
    visible: Boolean,
    requestClose: Boolean = false,
    currentFontSize: Float,
    currentFontType: String = "system",
    currentCustomFontPath: String? = null,
    currentBodyFontWeight: Float = 400f,
    onBodyFontWeightChange: (Float) -> Unit = {},
    onBodyFontWeightPreview: (Float) -> Unit = {},
    onFontTypeChange: (String) -> Unit = {},
    onImportFont: (Uri, String) -> Unit = { _, _ -> },
    onDeleteCustomFont: (String) -> Unit = {},
    currentLineHeight: Float = 1.5f,
    onLineHeightChange: (Float) -> Unit = {},
    onLineHeightPreview: (Float) -> Unit = onLineHeightChange,
    currentMarginLeft: Float = 38f,
    currentMarginRight: Float = 38f,
    currentMarginTop: Float = 64f,
    currentMarginBottom: Float = 64f,
    onMarginLeftChange: (Float) -> Unit = {},
    onMarginRightChange: (Float) -> Unit = {},
    onMarginTopChange: (Float) -> Unit = {},
    onMarginBottomChange: (Float) -> Unit = {},
    currentTheme: String,
    currentBackgroundSelection: String = currentTheme,
    customBackgrounds: List<ReaderBackgroundPreset> = emptyList(),
    readerThemeSuites: List<ReaderThemeSuite> = ReaderThemeSuites.defaults(),
    activeReaderThemeSuiteId: String = ReaderThemeSuites.DAY_ID,
    isAppDark: Boolean = LocalIsDarkTheme.current,
    readerThemeSuiteBookScoped: Boolean = false,
    readerButtonContrastEnabled: Boolean = false,
    customFonts: List<CustomFontPreset> = emptyList(),
    fontDownloadKey: String? = null,
    fontDownloadFailed: Boolean = false,
    currentPreserveEpubBackground: Boolean = true,
    currentBrightness: Float = -1f,
    currentDarkMaskOpacity: Float = 0f,
    currentOptimizeLayout: Boolean = true,
    currentUseEpubCss: Boolean = false,
    supportsBookLayout: Boolean = false,
    currentRenderMode: EpubRenderMode = EpubRenderMode.READER_LAYOUT,
    currentWritingMode: ReaderWritingMode = ReaderWritingMode.HORIZONTAL,
    supportsWritingMode: Boolean = true,
    currentChineseMode: String = "original",
    currentPageTransition: String = "slide",
    supportsChineseConversion: Boolean = true,
    supportsPageTransitions: Boolean = true,
    currentDisplayMode: String = "auto",
    editingDark: Boolean = isAppDark,
    eInkModeEnabled: Boolean = false,
    lineGuideAvailable: Boolean = false,
    currentLineGuideEnabled: Boolean = false,
    autoReadingAvailable: Boolean = false,
    autoReadingActive: Boolean = false,
    bionicReadingAvailable: Boolean = false,
    currentBionicReadingEnabled: Boolean = false,
    replacementRulesAvailable: Boolean = false,
    onLineGuideToggle: () -> Unit = {},
    onAutoReadingToggle: () -> Unit = {},
    onBionicReadingEnabledChange: (Boolean) -> Unit = {},
    onOpenReplacementRules: () -> Unit = {},
    onFontSizeChange: (Float) -> Unit,
    onFontSizePreview: (Float) -> Unit = {},
    onLayoutPreviewActiveChange: (Boolean) -> Unit = {},
    onThemeChange: (String) -> Unit,
    onModeThemeChange: (Boolean, String) -> Unit = { _, value -> onThemeChange(value) },
    onModeChange: (Boolean) -> Unit = {},
    onExportThemeBundle: (String) -> Unit = {},
    onImportThemeBundle: () -> Unit = {},
    onBackgroundSelect: (String) -> Unit = onThemeChange,
    onAddBackgroundColor: (Int, String) -> Unit = { _, _ -> },
    onAddBackgroundImage: (Uri, String) -> Unit = { _, _ -> },
    onDeleteBackground: (String) -> Unit = {},
    onThemeSuiteSelect: (String) -> Unit = {},
    onThemeSuiteCreate: (String) -> Unit = {},
    onThemeSuiteDelete: (String) -> Unit = {},
    onThemeSuitesReorder: (List<String>) -> Unit = {},
    onThemeSuiteBookScopedChange: (Boolean) -> Unit = {},
    onReaderButtonContrastChange: (Boolean) -> Unit = {},
    onPreserveEpubBackgroundChange: (Boolean) -> Unit = {},
    onBrightnessChange: (Float) -> Unit = {},
    onDarkMaskOpacityChange: (Float) -> Unit = {},
    onDarkMaskOpacityPreview: (Float) -> Unit = {},
    onOptimizeLayoutChange: (Boolean) -> Unit = {},
    onUseEpubCssChange: (Boolean) -> Unit = {},
    onRenderModeChange: (EpubRenderMode) -> Unit = {},
    onWritingModeChange: (ReaderWritingMode) -> Unit = {},
    onChineseModeChange: (String) -> Unit = {},
    onPageTransitionChange: (String) -> Unit = {},
    onDisplayModeChange: (String) -> Unit = {},
    onOpenAdvanced: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return

    val fontContext = LocalContext.current
    val variableWeightRange by produceState<ClosedFloatingPointRange<Float>?>(
        null, currentFontType, currentCustomFontPath
    ) {
        value = null
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            readerVariableWeightRange(fontContext, currentFontType, currentCustomFontPath)
        }
    }

    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Medium),
        initial = MochiSheetDetent.Medium
    )
    LaunchedEffect(sheetState) { sheetState.show() }
    LaunchedEffect(requestClose) { if (requestClose) sheetState.hide() }

    var showExportConfirm by remember { mutableStateOf(false) }
    var activeSlider by remember { mutableStateOf<String?>(null) }
    var showFontSizeDialog by remember { mutableStateOf(false) }
    var showBodyFontWeightDialog by remember { mutableStateOf(false) }
    val suiteSelectorLayout = if (supportsBookLayout && currentRenderMode == EpubRenderMode.BOOK_LAYOUT) {
        ReaderLayoutTarget.BOOK_LAYOUT
    } else {
        ReaderLayoutTarget.READER_LAYOUT
    }
    val typographyDragActive = activeSlider == "font-size" || activeSlider == "font-weight"
    SideEffect { onLayoutPreviewActiveChange(typographyDragActive) }
    DisposableEffect(Unit) { onDispose { onLayoutPreviewActiveChange(false) } }

    val brightnessPercent = if (currentBrightness < 0f) 80f else currentBrightness * 100f

    val supportedWeightRange = variableWeightRange?.let {
        it.start.coerceAtLeast(100f)..it.endInclusive.coerceAtMost(900f)
    }?.takeIf { it.start < it.endInclusive }
    val weightRange = supportedWeightRange ?: (100f..900f)
    val weightStep = 0.1f
    var previewWeight by remember(currentFontType, currentCustomFontPath, currentBodyFontWeight) {
        mutableFloatStateOf(currentBodyFontWeight)
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val aaTabs = persistentListOf(
        stringResource(R.string.reader_settings_tab_text),
        stringResource(R.string.reader_aa_tab_layout),
        stringResource(R.string.reader_aa_tab_color),
        stringResource(R.string.reader_aa_tab_turn)
    )
    val sheetBackground = if (LocalEInkMode.current) AppColors.BgGray else AppColors.WindowBg

    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        color = sheetBackground,
        grabber = true
    ) {
        MochiSheetHeader(
            title = stringResource(R.string.theme_settings_title),
            actions = {
                MochiBarIconButton(onClick = { sheetState.hide() }, modifier = Modifier.size(44.dp)) {
                    ControlIcon(
                        imageVector = AppIcons.X,
                        contentDescription = stringResource(R.string.close),
                        modifier = Modifier.size(18.dp),
                        tint = AppColors.TextPrimary
                    )
                }
            }
        )
        MochiSegmentedControl(
            selectedIndex = selectedTab.coerceIn(0, aaTabs.lastIndex),
            onSelect = { index -> selectedTab = index },
            items = aaTabs,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp)
                .testTag("reader-aa-tabs")
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            key(selectedTab) {
                val scrollState = rememberScrollState()
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(bottom = 28.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            Spacer(Modifier.height(6.dp))
                            AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                Spacer(Modifier.height(6.dp))
                                ReaderExpandingSliderRow(
                                    activeSide = when (activeSlider) {
                                        "font-size" -> 0
                                        "font-weight" -> 1
                                        else -> null
                                    },
                                    animate = !eInkModeEnabled,
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    first = { compressed ->
                                        Row(
                                            Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                stringResource(R.string.label_font_size),
                                                Modifier.weight(1f),
                                                fontSize = AppType.Footnote,
                                                color = LightTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!compressed) {
                                                Box(
                                                    modifier = Modifier
                                                        .heightIn(min = 44.dp)
                                                        .widthIn(min = 44.dp)
                                                        .pressClickable { showFontSizeDialog = true },
                                                    contentAlignment = Alignment.CenterEnd
                                                ) {
                                                    LumiMorphText(
                                                        String.format(Locale.getDefault(), "%.1f sp", currentFontSize),
                                                        fontSize = AppType.Footnote,
                                                        color = LightTextSecondary,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        AaPanelSlider(
                                            value = currentFontSize,
                                            onValueChange = { onFontSizeChange((it * 10f).roundToInt() / 10f) },
                                            valueRange = suiteSelectorLayout.fontSizeRange,
                                            step = 0.1f,
                                            modifier = Modifier.fillMaxWidth().testTag("reader-font-size-slider"),
                                            enabled = activeSlider == null || activeSlider == "font-size",
                                            onDragValueChange = { value ->
                                                onFontSizePreview((value * 10f).roundToInt() / 10f)
                                            },
                                            onDragStateChange = { dragging ->
                                                if (dragging) {
                                                    if (activeSlider == null) {
                                                        activeSlider = "font-size"
                                                        true
                                                    } else {
                                                        false
                                                    }
                                                } else {
                                                    if (activeSlider == "font-size") activeSlider = null
                                                    true
                                                }
                                            }
                                        )
                                    },
                                    second = { compressed ->
                                        Row(
                                            Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                stringResource(R.string.body_font_weight),
                                                Modifier.weight(1f),
                                                fontSize = AppType.Footnote,
                                                color = LightTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!compressed) {
                                                Box(
                                                    modifier = Modifier
                                                        .heightIn(min = 44.dp)
                                                        .widthIn(min = 44.dp)
                                                        .pressClickable { showBodyFontWeightDialog = true }
                                                        .testTag("reader-body-font-weight-value"),
                                                    contentAlignment = Alignment.CenterEnd
                                                ) {
                                                    LumiMorphText(
                                                        String.format(
                                                            Locale.getDefault(),
                                                            "%.1f",
                                                            previewWeight.coerceIn(weightRange)
                                                        ),
                                                        fontSize = AppType.Footnote,
                                                        color = LightTextSecondary,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        AaPanelSlider(
                                            value = currentBodyFontWeight.coerceIn(weightRange),
                                            onValueChange = {
                                                previewWeight = (it * 10f).roundToInt() / 10f
                                                onBodyFontWeightChange(previewWeight)
                                            },
                                            valueRange = weightRange,
                                            step = weightStep,
                                            modifier = Modifier.fillMaxWidth().testTag("reader-font-weight-slider"),
                                            enabled = activeSlider == null || activeSlider == "font-weight",
                                            onDragValueChange = {
                                                previewWeight = snapSliderValue(it, weightRange, weightStep)
                                                onBodyFontWeightPreview(previewWeight)
                                            },
                                            onDragStateChange = { dragging ->
                                                if (dragging) {
                                                    if (activeSlider == null) {
                                                        activeSlider = "font-weight"
                                                        true
                                                    } else {
                                                        false
                                                    }
                                                } else {
                                                    if (activeSlider == "font-weight") activeSlider = null
                                                    true
                                                }
                                            }
                                        )
                                    }
                                )
                                Spacer(Modifier.height(8.dp))
                                InsetHairline(startIndent = 14.dp)
                                Spacer(Modifier.height(8.dp))
                                val decreaseLabel = stringResource(R.string.reader_font_size_decrease)
                                val increaseLabel = stringResource(R.string.reader_font_size_increase)
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AaStepButton(
                                        label = "A−",
                                        contentDescription = decreaseLabel,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            val next = (((currentFontSize - 1f) * 10f).roundToInt() / 10f)
                                                .coerceIn(suiteSelectorLayout.fontSizeRange)
                                            onFontSizeChange(next)
                                        }
                                    )
                                    AaStepButton(
                                        label = "A+",
                                        contentDescription = increaseLabel,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            val next = (((currentFontSize + 1f) * 10f).roundToInt() / 10f)
                                                .coerceIn(suiteSelectorLayout.fontSizeRange)
                                            onFontSizeChange(next)
                                        }
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                            Spacer(Modifier.height(12.dp))
                            AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                Spacer(Modifier.height(6.dp))
                                ReaderExpandingSliderRow(
                                    activeSide = when (activeSlider) {
                                        "brightness" -> 0
                                        "mask" -> 1
                                        else -> null
                                    },
                                    animate = !eInkModeEnabled,
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    first = { compressed ->
                                        Row(
                                            Modifier.fillMaxWidth().heightIn(min = 24.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                stringResource(R.string.brightness),
                                                Modifier.weight(1f),
                                                fontSize = AppType.Footnote,
                                                color = LightTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!compressed) LumiMorphText(
                                                if (currentBrightness < 0f) stringResource(R.string.brightness_auto)
                                                else "${(currentBrightness * 100).toInt()}%",
                                                fontSize = AppType.Footnote,
                                                color = LightTextSecondary,
                                                maxLines = 1
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            AaPanelSlider(
                                                value = brightnessPercent,
                                                onValueChange = { pct -> onBrightnessChange(pct / 100f) },
                                                valueRange = 0f..100f,
                                                step = 1f,
                                                modifier = Modifier.weight(1f).testTag("reader-brightness-slider"),
                                                enabled = activeSlider == null || activeSlider == "brightness",
                                                onDragValueChange = { onBrightnessChange(it / 100f) },
                                                onDragStateChange = { dragging ->
                                                    if (dragging) {
                                                        if (activeSlider == null) {
                                                            activeSlider = "brightness"
                                                            true
                                                        } else {
                                                            false
                                                        }
                                                    } else {
                                                        if (activeSlider == "brightness") activeSlider = null
                                                        true
                                                    }
                                                }
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            val isAutoBrightness = currentBrightness < 0f
                                            val autoBrightnessDescription = stringResource(R.string.brightness_auto)
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .semantics { contentDescription = autoBrightnessDescription }
                                                    .pressClickable {
                                                        onBrightnessChange(
                                                            if (isAutoBrightness) brightnessPercent / 100f else -1f
                                                        )
                                                    }
                                                    .testTag("reader-brightness-auto-toggle"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .then(
                                                            if (isAutoBrightness) {
                                                                Modifier.background(AppColors.Accent)
                                                            } else {
                                                                Modifier.border(
                                                                    1.5.dp,
                                                                    AppColors.TextPrimary,
                                                                    CircleShape
                                                                )
                                                            }
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        "A",
                                                        color = if (isAutoBrightness) {
                                                            AppColors.OnAccent
                                                        } else {
                                                            AppColors.TextPrimary
                                                        },
                                                        fontSize = AppType.Footnote,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    second = { compressed ->
                                        Row(
                                            Modifier.fillMaxWidth().heightIn(min = 24.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                stringResource(R.string.reader_dark_mask),
                                                Modifier.weight(1f),
                                                fontSize = AppType.Footnote,
                                                color = LightTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!compressed) LumiMorphText(
                                                "${(currentDarkMaskOpacity * 100f).roundToInt()}%",
                                                fontSize = AppType.Footnote,
                                                color = LightTextSecondary,
                                                maxLines = 1
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        AaPanelSlider(
                                            value = (currentDarkMaskOpacity * 100f).coerceIn(0f, 80f),
                                            onValueChange = { onDarkMaskOpacityChange(it / 100f) },
                                            valueRange = 0f..80f,
                                            step = 1f,
                                            modifier = Modifier.fillMaxWidth().testTag("reader-mask-slider"),
                                            enabled = activeSlider == null || activeSlider == "mask",
                                            onDragValueChange = { onDarkMaskOpacityPreview(it / 100f) },
                                            onDragStateChange = { dragging ->
                                                if (dragging) {
                                                    if (activeSlider == null) {
                                                        activeSlider = "mask"
                                                        true
                                                    } else {
                                                        false
                                                    }
                                                } else {
                                                    if (activeSlider == "mask") activeSlider = null
                                                    true
                                                }
                                            }
                                        )
                                    }
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            Spacer(Modifier.height(2.dp))
                            SectionLabel(stringResource(R.string.font_label))
                            AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    FontSelector(
                                        currentFont = currentFontType,
                                        customFontPath = currentCustomFontPath,
                                        customFonts = customFonts,
                                        onFontChange = onFontTypeChange,
                                        onImportFont = onImportFont,
                                        onDeleteCustomFont = onDeleteCustomFont,
                                        usePublisherFontLabel = supportsBookLayout &&
                                            currentRenderMode == EpubRenderMode.BOOK_LAYOUT,
                                        downloadingKey = fontDownloadKey,
                                        fontDownloadFailed = fontDownloadFailed
                                    )
                                }
                            }
                        }
                        1 -> {
                            Spacer(Modifier.height(6.dp))
                            if (supportsBookLayout) {
                                SectionLabel(stringResource(R.string.reader_aa_section_layout))
                                AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                        MochiSegmentedControl(
                                            selectedIndex = if (currentRenderMode == EpubRenderMode.READER_LAYOUT) 1 else 0,
                                            onSelect = { index ->
                                                onRenderModeChange(
                                                    if (index == 0) {
                                                        EpubRenderMode.BOOK_LAYOUT
                                                    } else {
                                                        EpubRenderMode.READER_LAYOUT
                                                    }
                                                )
                                            },
                                            items = persistentListOf(
                                                stringResource(R.string.epub_book_layout),
                                                stringResource(R.string.epub_reader_layout)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = stringResource(
                                                if (currentRenderMode == EpubRenderMode.BOOK_LAYOUT) {
                                                    R.string.epub_book_layout_hint
                                                } else {
                                                    R.string.epub_reader_layout_hint
                                                }
                                            ),
                                            fontSize = AppType.Caption,
                                            color = LightTextSecondary
                                        )
                                    }
                                }
                            }
                            SectionLabel(stringResource(R.string.reader_aa_section_spacing))
                            AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                                    SettingSlider(
                                        label = stringResource(R.string.label_line_height),
                                        value = currentLineHeight.coerceIn(ReaderThemeSettings.LINE_HEIGHT_RANGE),
                                        range = ReaderThemeSettings.LINE_HEIGHT_RANGE,
                                        step = 0.1f,
                                        format = { String.format(Locale.getDefault(), "%.1fx", it) },
                                        onChange = onLineHeightChange,
                                        onPreview = onLineHeightPreview
                                    )
                                    InsetHairline(startIndent = 0.dp)
                                    SettingSlider(
                                        label = stringResource(R.string.label_margin_top),
                                        value = currentMarginTop.coerceIn(ReaderThemeSettings.VERTICAL_MARGIN_RANGE),
                                        range = ReaderThemeSettings.VERTICAL_MARGIN_RANGE,
                                        step = 2f,
                                        format = { "${it.toInt()} dp" },
                                        onChange = onMarginTopChange
                                    )
                                    InsetHairline(startIndent = 0.dp)
                                    SettingSlider(
                                        label = stringResource(R.string.label_margin_bottom),
                                        value = currentMarginBottom.coerceIn(ReaderThemeSettings.VERTICAL_MARGIN_RANGE),
                                        range = ReaderThemeSettings.VERTICAL_MARGIN_RANGE,
                                        step = 2f,
                                        format = { "${it.toInt()} dp" },
                                        onChange = onMarginBottomChange
                                    )
                                    InsetHairline(startIndent = 0.dp)
                                    SettingSlider(
                                        label = stringResource(R.string.label_margin_left),
                                        value = currentMarginLeft.coerceIn(ReaderThemeSettings.HORIZONTAL_MARGIN_RANGE),
                                        range = ReaderThemeSettings.HORIZONTAL_MARGIN_RANGE,
                                        step = 2f,
                                        format = { "${it.toInt()} dp" },
                                        onChange = onMarginLeftChange
                                    )
                                    InsetHairline(startIndent = 0.dp)
                                    SettingSlider(
                                        label = stringResource(R.string.label_margin_right),
                                        value = currentMarginRight.coerceIn(ReaderThemeSettings.HORIZONTAL_MARGIN_RANGE),
                                        range = ReaderThemeSettings.HORIZONTAL_MARGIN_RANGE,
                                        step = 2f,
                                        format = { "${it.toInt()} dp" },
                                        onChange = onMarginRightChange
                                    )
                                }
                            }
                            if (supportsWritingMode || supportsChineseConversion) {
                                SectionLabel(stringResource(R.string.reader_aa_section_writing))
                                AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                        if (supportsWritingMode) {
                                            Text(
                                                stringResource(R.string.reader_writing_mode),
                                                fontSize = AppType.Footnote,
                                                color = LightTextSecondary
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            MochiSegmentedControl(
                                                selectedIndex = if (
                                                    currentWritingMode == ReaderWritingMode.VERTICAL_RL
                                                ) {
                                                    1
                                                } else {
                                                    0
                                                },
                                                onSelect = { index ->
                                                    onWritingModeChange(
                                                        if (index == 0) {
                                                            ReaderWritingMode.HORIZONTAL
                                                        } else {
                                                            ReaderWritingMode.VERTICAL_RL
                                                        }
                                                    )
                                                },
                                                items = persistentListOf(
                                                    stringResource(R.string.reader_writing_horizontal),
                                                    stringResource(R.string.reader_writing_vertical)
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        if (supportsWritingMode && supportsChineseConversion) {
                                            Spacer(Modifier.height(12.dp))
                                            InsetHairline(startIndent = 0.dp)
                                            Spacer(Modifier.height(12.dp))
                                        }
                                        if (supportsChineseConversion) {
                                            Text(
                                                stringResource(R.string.chinese_convert_label),
                                                fontSize = AppType.Footnote,
                                                color = LightTextSecondary
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            val chineseModes = listOf("original", "simplified", "traditional")
                                            MochiSegmentedControl(
                                                selectedIndex = chineseModes.indexOf(currentChineseMode)
                                                    .coerceAtLeast(0),
                                                onSelect = { index ->
                                                    onChineseModeChange(chineseModes.getOrElse(index) { "original" })
                                                },
                                                items = persistentListOf(
                                                    stringResource(R.string.chinese_original),
                                                    stringResource(R.string.chinese_simplified),
                                                    stringResource(R.string.chinese_traditional)
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                            if (!supportsBookLayout) {
                                Spacer(Modifier.height(12.dp))
                                AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                    AaSwitchRow(
                                        title = stringResource(R.string.optimize_layout),
                                        subtitle = stringResource(R.string.optimize_layout_hint),
                                        checked = currentOptimizeLayout,
                                        onCheckedChange = onOptimizeLayoutChange
                                    )
                                }
                            }
                        }
                        2 -> {
                            Spacer(Modifier.height(6.dp))
                            SectionLabel(stringResource(R.string.reader_bg_section_title))
                            AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                val grayLabel = stringResource(R.string.reader_bg_light_gray)
                                val oledLabel = stringResource(R.string.reader_bg_oled_black)
                                val grayPreset = customBackgrounds.firstOrNull {
                                    it.type == ReaderBackgroundType.COLOR &&
                                        it.value.equals("#FFF2F2F7", ignoreCase = true)
                                }
                                val oledPreset = customBackgrounds.firstOrNull {
                                    it.type == ReaderBackgroundType.COLOR &&
                                        it.value.equals("#FF000000", ignoreCase = true)
                                }
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BackgroundCircleCard(
                                        label = stringResource(R.string.reader_bg_cool_white),
                                        swatch = Color(0xFFFBFBFC),
                                        isSelected = currentBackgroundSelection == ReaderThemeSuites.DAY_ID,
                                        onClick = { onBackgroundSelect(ReaderThemeSuites.DAY_ID) }
                                    )
                                    BackgroundCircleCard(
                                        label = grayLabel,
                                        swatch = Color(LIGHT_GRAY_BACKGROUND_ARGB),
                                        isSelected = grayPreset != null &&
                                            currentBackgroundSelection == grayPreset.selectionKey,
                                        onClick = {
                                            if (grayPreset != null) onBackgroundSelect(grayPreset.selectionKey)
                                            else onAddBackgroundColor(LIGHT_GRAY_BACKGROUND_ARGB, grayLabel)
                                        }
                                    )
                                    BackgroundCircleCard(
                                        label = oledLabel,
                                        swatch = Color(OLED_BACKGROUND_ARGB),
                                        isSelected = oledPreset != null &&
                                            currentBackgroundSelection == oledPreset.selectionKey,
                                        onClick = {
                                            if (oledPreset != null) onBackgroundSelect(oledPreset.selectionKey)
                                            else onAddBackgroundColor(OLED_BACKGROUND_ARGB, oledLabel)
                                        }
                                    )
                                }
                            }
                            if (!eInkModeEnabled) {
                                SectionLabel(stringResource(R.string.reader_aa_section_display))
                                AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                    val displayModes = listOf("day", "night", "auto")
                                    MochiSegmentedControl(
                                        selectedIndex = displayModes.indexOf(currentDisplayMode).coerceAtLeast(2),
                                        onSelect = { index ->
                                            onDisplayModeChange(displayModes.getOrElse(index) { "auto" })
                                        },
                                        items = persistentListOf(
                                            stringResource(R.string.display_mode_day_short),
                                            stringResource(R.string.display_mode_night_short),
                                            stringResource(R.string.display_mode_auto_short)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp)
                                    )
                                }
                            }
                            SectionLabel(stringResource(R.string.reader_theme_suites))
                            ThemeSuiteSection(
                                suites = readerThemeSuites.filter {
                                    ReaderThemeSuites.supportsLayout(it, suiteSelectorLayout)
                                },
                                activeSuiteId = activeReaderThemeSuiteId,
                                customBackgrounds = customBackgrounds,
                                customFonts = customFonts,
                                layout = suiteSelectorLayout,
                                editingDark = editingDark,
                                eInkModeEnabled = eInkModeEnabled,
                                bookScoped = readerThemeSuiteBookScoped,
                                buttonContrastEnabled = readerButtonContrastEnabled,
                                onSelect = onThemeSuiteSelect,
                                onCreate = onThemeSuiteCreate,
                                onDelete = onThemeSuiteDelete,
                                onBookScopedChange = onThemeSuiteBookScopedChange,
                                onButtonContrastChange = onReaderButtonContrastChange
                            )
                            Spacer(Modifier.height(12.dp))
                            AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MochiButton(
                                        onClick = onImportThemeBundle,
                                        style = MochiButtonStyle.Tonal,
                                        minHeight = 44.dp,
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        ControlIcon(
                                            AppIcons.UploadSimple,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = AppColors.TextPrimary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            stringResource(R.string.theme_bundle_import),
                                            fontSize = AppType.Footnote,
                                            color = AppColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    MochiButton(
                                        onClick = { showExportConfirm = true },
                                        style = MochiButtonStyle.Tonal,
                                        minHeight = 44.dp,
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        ControlIcon(
                                            AppIcons.DownloadSimple,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = AppColors.TextPrimary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            stringResource(R.string.theme_bundle_export),
                                            fontSize = AppType.Footnote,
                                            color = AppColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                            Spacer(Modifier.height(6.dp))
                            if (supportsPageTransitions) {
                                SectionLabel(stringResource(R.string.reader_aa_section_page_turn))
                                AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                    val transitions: List<Pair<String, String>> = when {
                                        eInkModeEnabled -> listOf(
                                            "none" to stringResource(R.string.transition_none),
                                            "fade" to stringResource(R.string.page_animation_fade_short),
                                            "wave" to stringResource(R.string.page_animation_wave_short)
                                        )
                                        currentWritingMode == ReaderWritingMode.VERTICAL_RL -> listOf(
                                            "none" to stringResource(R.string.transition_none),
                                            "slide" to stringResource(R.string.page_animation_slide_short),
                                            "fade" to stringResource(R.string.page_animation_fade_short),
                                            "curl" to stringResource(R.string.page_animation_curl_short),
                                            "wave" to stringResource(R.string.page_animation_wave_short)
                                        )
                                        else -> listOf(
                                            "none" to stringResource(R.string.transition_none),
                                            "slide" to stringResource(R.string.page_animation_slide_short),
                                            "continuous" to stringResource(R.string.page_turn_continuous_short),
                                            "scroll" to stringResource(R.string.page_animation_scroll_short),
                                            "fade" to stringResource(R.string.page_animation_fade_short),
                                            "curl" to stringResource(R.string.page_animation_curl_short),
                                            "wave" to stringResource(R.string.page_animation_wave_short)
                                        )
                                    }
                                    MochiSegmentedControl(
                                        selectedIndex = transitions.indexOfFirst { it.first == currentPageTransition }
                                            .coerceAtLeast(0),
                                        onSelect = { index ->
                                            onPageTransitionChange(
                                                transitions.getOrElse(index) { "none" to "" }.first
                                            )
                                        },
                                        items = transitions.map { it.second }.toImmutableList(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp)
                                    )
                                }
                            }
                            if (lineGuideAvailable || autoReadingAvailable || bionicReadingAvailable ||
                                replacementRulesAvailable
                            ) {
                                SectionLabel(stringResource(R.string.reader_auxiliary_reading))
                                AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                    Column(Modifier.padding(vertical = 4.dp)) {
                                        val moreAfterLineGuide = autoReadingAvailable || bionicReadingAvailable ||
                                            replacementRulesAvailable
                                        val moreAfterAuto = bionicReadingAvailable || replacementRulesAvailable
                                        if (lineGuideAvailable) {
                                            AuxiliaryReadingToggleRow(
                                                title = stringResource(R.string.line_guide),
                                                checked = currentLineGuideEnabled,
                                                onToggle = onLineGuideToggle
                                            )
                                            if (moreAfterLineGuide) InsetHairline(startIndent = 14.dp)
                                        }
                                        if (autoReadingAvailable) {
                                            AuxiliaryReadingToggleRow(
                                                title = stringResource(R.string.auto_reading),
                                                checked = autoReadingActive,
                                                onToggle = onAutoReadingToggle
                                            )
                                            if (moreAfterAuto) InsetHairline(startIndent = 14.dp)
                                        }
                                        if (bionicReadingAvailable) {
                                            AuxiliaryReadingToggleRow(
                                                title = stringResource(R.string.bionic_reading),
                                                checked = currentBionicReadingEnabled,
                                                onToggle = { onBionicReadingEnabledChange(!currentBionicReadingEnabled) }
                                            )
                                            if (replacementRulesAvailable) InsetHairline(startIndent = 14.dp)
                                        }
                                        if (replacementRulesAvailable) {
                                            SheetActionRow(
                                                title = stringResource(R.string.replacement_title),
                                                modifier = Modifier.padding(horizontal = 14.dp),
                                                onClick = onOpenReplacementRules,
                                                trailing = {
                                                    ControlIcon(
                                                        AppIcons.CaretRight,
                                                        contentDescription = null,
                                                        tint = LightTextSecondary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
                                SheetActionRow(
                                    title = stringResource(R.string.advanced_settings),
                                    subtitle = stringResource(R.string.reader_advanced_typesetting_hint),
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    onClick = { if (!requestClose) onOpenAdvanced() },
                                    trailing = {
                                        ControlIcon(
                                            AppIcons.CaretRight,
                                            contentDescription = null,
                                            tint = LightTextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFontSizeDialog) {
        SliderValueInputDialog(
            label = stringResource(R.string.label_font_size),
            value = currentFontSize,
            range = suiteSelectorLayout.fontSizeRange,
            step = 0.1f,
            format = { String.format(Locale.getDefault(), "%.1f sp", it) },
            onConfirm = { onFontSizeChange((it * 10f).roundToInt() / 10f) },
            onDismiss = { showFontSizeDialog = false }
        )
    }
    if (showBodyFontWeightDialog) {
        SliderValueInputDialog(
            label = stringResource(R.string.body_font_weight),
            value = previewWeight.coerceIn(weightRange),
            range = weightRange,
            step = weightStep,
            format = { String.format(Locale.getDefault(), "%.1f", it) },
            onConfirm = { value ->
                previewWeight = snapSliderValue(value, weightRange, weightStep)
                onBodyFontWeightChange(previewWeight)
            },
            onDismiss = { showBodyFontWeightDialog = false }
        )
    }
    if (showExportConfirm) {
        val suite = readerThemeSuites.firstOrNull { it.id == activeReaderThemeSuiteId }
        val suiteName = suite?.customName ?: when (suite?.id) {
            ReaderThemeSuites.PUBLISHER_ID -> stringResource(R.string.reader_theme_publisher)
            ReaderThemeSuites.NIGHT_ID -> stringResource(R.string.theme_suite_night_name)
            ReaderThemeSuites.SEPIA_ID -> stringResource(R.string.theme_suite_sepia_name)
            ReaderThemeSuites.GREEN_ID -> stringResource(R.string.theme_suite_green_name)
            else -> stringResource(R.string.theme_suite_day_name)
        }
        ThemeSettingsConfirmDialog(
            title = stringResource(R.string.theme_bundle_export_confirm_title),
            message = stringResource(R.string.theme_bundle_export_confirm_message, suiteName),
            confirmLabel = stringResource(R.string.theme_bundle_export),
            onConfirm = {
                showExportConfirm = false
                suite?.let { onExportThemeBundle(it.id) }
            },
            onDismiss = { showExportConfirm = false }
        )
    }
}

@Composable
private fun AaGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(AppRoundedCornerShape(16.dp))
            .background(AppColors.CardBg),
        content = content
    )
}

@Composable
private fun AaStepButton(
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(AppRoundedCornerShape(12.dp))
            .background(AppColors.BgGray)
            .semantics { this.contentDescription = contentDescription }
            .pressClickable(onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = AppType.Subhead,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.TextPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun AaSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, fontSize = AppType.Subhead, color = AppColors.TextPrimary)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(text = subtitle, fontSize = AppType.Caption, color = LightTextSecondary)
            }
        }
        Spacer(Modifier.width(10.dp))
        MochiSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private class AaSliderDragState {
    var gestureChecked = false
    var gestureAccepted = true
    var hasPending = false
    var pending = 0f
}

/**
 * Aa 面板专用的细轨圆球滑块封装：交互语义与 [PillSlider] 完全一致（拖动预览 / 松手提交一次 /
 * 多滑块手势归属），视觉由 [ThinTrackBallSlider] 绘制 4dp 细轨 + 22dp 白色圆球拇指。
 */
@Composable
private fun AaPanelSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    step: Float = 0.1f,
    onDragValueChange: ((Float) -> Unit)? = null,
    onInteractionChange: ((Boolean) -> Unit)? = null,
    onDragStateChange: ((Boolean) -> Boolean)? = null,
    activeTrackColor: Color? = null,
    inactiveTrackColor: Color? = null,
    enabled: Boolean = true
) {
    val drag = remember { AaSliderDragState() }
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f && it.isFinite() }
    val steps = if (step > 0f && span != null) {
        (((span / step).roundToInt()) - 1).coerceAtLeast(0)
    } else {
        0
    }
    fun normalize(raw: Float): Float {
        if (step <= 0f || span == null) return raw.coerceIn(valueRange.start, valueRange.endInclusive)
        val snapped = valueRange.start + ((raw - valueRange.start) / step).roundToInt() * step
        return (snapped * 10_000f).roundToInt() / 10_000f
    }
    ThinTrackBallSlider(
        value = value,
        onValueChange = { raw ->
            if (!drag.gestureChecked) {
                drag.gestureChecked = true
                drag.gestureAccepted = onDragStateChange?.invoke(true) ?: true
            }
            if (drag.gestureAccepted) {
                val next = normalize(raw)
                drag.pending = next
                drag.hasPending = true
                if (onDragValueChange != null) {
                    onDragValueChange(next)
                    onInteractionChange?.invoke(true)
                } else {
                    onValueChange(next)
                    drag.hasPending = false
                }
            }
        },
        modifier = modifier,
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        activeTrackColor = activeTrackColor,
        inactiveTrackColor = inactiveTrackColor,
        onValueChangeFinished = {
            val accepted = drag.gestureAccepted
            drag.gestureChecked = false
            drag.gestureAccepted = true
            if (accepted) {
                onInteractionChange?.invoke(false)
                if (drag.hasPending) {
                    drag.hasPending = false
                    onValueChange(drag.pending)
                }
            }
            onDragStateChange?.invoke(false)
        }
    )
}

@Composable
private fun ThinTrackBallSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activeTrackColor: Color? = null,
    inactiveTrackColor: Color? = null,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val zeroSpan = valueRange.start.isNaN() || valueRange.endInclusive.isNaN() ||
        valueRange.endInclusive <= valueRange.start
    val safeStart = if (valueRange.start.isNaN()) 0f else valueRange.start
    val safeRange = if (zeroSpan) safeStart..safeStart else valueRange
    val span = if (zeroSpan) 1f else valueRange.endInclusive - valueRange.start
    val cleanValue = when {
        zeroSpan -> safeStart
        value.isNaN() -> safeStart
        else -> value.coerceIn(valueRange.start, valueRange.endInclusive)
    }
    val rawFraction = if (zeroSpan) 0f else (cleanValue - valueRange.start) / span
    val fraction = if (rawFraction.isNaN()) 0f else rawFraction.coerceIn(0f, 1f)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val thumbPx = with(density) { 22.dp.toPx() }
    val scope = rememberCoroutineScope()
    val pressScale = remember { Animatable(1f) }
    val currentFraction by rememberUpdatedState(fraction)
    val currentZeroSpan by rememberUpdatedState(zeroSpan)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val range by rememberUpdatedState(valueRange)
    val currentSteps by rememberUpdatedState(steps)
    val isEInk = LocalEInkMode.current
    val resolvedActiveTrack = activeTrackColor ?: if (isEInk) AppColors.TextPrimary else AppColors.Accent
    val resolvedInactiveTrack = inactiveTrackColor ?: AppColors.Divider
    val thumbFill = Color.White
    val thumbStroke = AppColors.Divider
    val thumbShadow = Color.Black.copy(alpha = 0.10f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(cleanValue, safeRange, steps.coerceAtLeast(0))
                if (!enabled || zeroSpan) {
                    disabled()
                } else {
                    setProgress { v ->
                        val r = range
                        val length = r.endInclusive - r.start
                        if (!v.isFinite() || !length.isFinite() || length <= 0f) return@setProgress false
                        val requested = v.coerceIn(r.start, r.endInclusive)
                        val next = if (currentSteps <= 0) {
                            requested
                        } else {
                            val k = currentSteps + 1
                            val snapped = (requested - r.start) / length * k
                            r.start + snapped.roundToInt().coerceIn(0, k) / k.toFloat() * length
                        }.coerceIn(r.start, r.endInclusive)
                        if (cleanValue == next) return@setProgress false
                        currentOnChange(next)
                        currentOnFinished?.invoke()
                        true
                    }
                }
            }
            .pointerInput(enabled, rtl, thumbPx) {
                if (!enabled) return@pointerInput
                val dirSign = if (rtl) -1f else 1f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    scope.launch { pressScale.animateTo(1.10f, spring(dampingRatio = 0.7f, stiffness = 900f)) }
                    val travel = (size.width - thumbPx).coerceAtLeast(1f)
                    var raw = currentFraction
                    var startedDrag = false
                    try {
                        val dragChange = awaitTouchSlopOrCancellation(down.id) { change, over ->
                            if (abs(over.x) >= abs(over.y)) {
                                change.consume()
                                raw += over.x * dirSign / travel
                            }
                        }
                        if (dragChange != null) {
                            startedDrag = true
                            fun apply(newRaw: Float) {
                                raw = newRaw
                                val clamped = raw.coerceIn(0f, 1f)
                                if (currentZeroSpan) return
                                val curRange = range
                                val n = currentSteps
                                val f = if (n > 0) {
                                    val k = n + 1
                                    (clamped * k).roundToInt().coerceIn(0, k) / k.toFloat()
                                } else {
                                    clamped
                                }
                                currentOnChange(curRange.start + f * (curRange.endInclusive - curRange.start))
                            }
                            apply(raw)
                            drag(dragChange.id) { c ->
                                apply(raw + (c.position.x - c.previousPosition.x) * dirSign / travel)
                                c.consume()
                            }
                        }
                    } finally {
                        if (startedDrag) currentOnFinished?.invoke()
                        scope.launch { pressScale.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 800f)) }
                    }
                }
            }
            .drawBehind {
                val alpha = if (enabled) 1f else 0.35f
                val cy = size.height / 2f
                val isRtl = layoutDirection == LayoutDirection.Rtl
                val baseRadius = thumbPx / 2f
                val thumbRadius = baseRadius * pressScale.value
                val trackH = 4.dp.toPx()
                val left = baseRadius
                val right = size.width - baseRadius
                val tx = if (isRtl) right - (right - left) * fraction else left + (right - left) * fraction
                val trackStart = Offset(trackH / 2f, cy)
                val trackEnd = Offset(size.width - trackH / 2f, cy)
                drawLine(
                    color = resolvedInactiveTrack.copy(alpha = alpha),
                    start = trackStart,
                    end = trackEnd,
                    strokeWidth = trackH,
                    cap = StrokeCap.Round
                )
                if (tx > trackH) {
                    drawLine(
                        color = resolvedActiveTrack.copy(alpha = alpha),
                        start = trackStart,
                        end = Offset(tx.coerceAtMost(size.width - trackH / 2f), cy),
                        strokeWidth = trackH,
                        cap = StrokeCap.Round
                    )
                }
                drawCircle(
                    color = thumbShadow.copy(alpha = thumbShadow.alpha * alpha),
                    radius = thumbRadius + 1.dp.toPx(),
                    center = Offset(tx, cy + 1.dp.toPx())
                )
                drawCircle(color = thumbFill.copy(alpha = alpha), radius = thumbRadius, center = Offset(tx, cy))
                drawCircle(
                    color = thumbStroke.copy(alpha = alpha),
                    radius = thumbRadius,
                    center = Offset(tx, cy),
                    style = Stroke(width = 0.5.dp.toPx())
                )
            }
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = AppType.Footnote,
        fontWeight = FontWeight.Medium,
        color = LightTextSecondary,
        modifier = Modifier.padding(start = 30.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
    )
}

@Composable
private fun AuxiliaryReadingToggleRow(
    title: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = AppType.Subhead,
            color = AppColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
        MochiSwitch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun BackgroundCircleCard(
    label: String,
    swatch: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(min = 64.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .pressClickable(onClickLabel = label, onClick = onClick)
                .semantics { selected = isSelected },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(if (isSelected) 52.dp else 44.dp)
                    .clip(CircleShape)
                    .then(if (isSelected) Modifier.border(2.dp, AccentColor, CircleShape) else Modifier)
                    .padding(if (isSelected) 4.dp else 0.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(0.5.dp, LightDivider, CircleShape)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            fontSize = AppType.Caption2,
            color = if (isSelected) AppColors.TextPrimary else LightTextSecondary,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Compact theme suite strip (inside 更多排版)
// ---------------------------------------------------------------------------------------------

@Composable
private fun ThemeSuiteSection(
    suites: List<ReaderThemeSuite>,
    activeSuiteId: String,
    customBackgrounds: List<ReaderBackgroundPreset>,
    customFonts: List<CustomFontPreset>,
    layout: ReaderLayoutTarget,
    editingDark: Boolean,
    eInkModeEnabled: Boolean,
    bookScoped: Boolean,
    buttonContrastEnabled: Boolean,
    onSelect: (String) -> Unit,
    onCreate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onBookScopedChange: (Boolean) -> Unit,
    onButtonContrastChange: (Boolean) -> Unit
) {
    var showNameDialog by remember { mutableStateOf(false) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    var armedId by remember { mutableStateOf<String?>(null) }
    val dayName = stringResource(R.string.theme_day)
    val nightName = stringResource(R.string.theme_night)
    val sepiaName = stringResource(R.string.theme_sepia)
    val greenName = stringResource(R.string.theme_green)
    val publisherName = stringResource(R.string.reader_theme_publisher)
    fun displayName(suite: ReaderThemeSuite): String = when (suite.id) {
        ReaderThemeSuites.DAY_ID -> dayName
        ReaderThemeSuites.NIGHT_ID -> nightName
        ReaderThemeSuites.SEPIA_ID -> sepiaName
        ReaderThemeSuites.GREEN_ID -> greenName
        ReaderThemeSuites.PUBLISHER_ID -> publisherName
        else -> suite.customName.orEmpty()
    }
    val usedNames = buildSet {
        add(dayName.lowercase()); add(nightName.lowercase()); add(sepiaName.lowercase()); add(greenName.lowercase())
        suites.mapNotNullTo(this) { it.customName?.trim()?.lowercase() }
    }

    if (eInkModeEnabled) {
        Text(
            stringResource(R.string.e_ink_reader_fixed_theme_hint),
            fontSize = AppType.Caption,
            color = LightTextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    } else {
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(suites, key = ReaderThemeSuite::id) { suite ->
                val isSelected = activeSuiteId == suite.id
                val isArmed = armedId == suite.id
                ThemeSuiteCard(
                    suite = suite,
                    displayName = displayName(suite),
                    isSelected = isSelected,
                    isArmed = isArmed,
                    customBackgrounds = customBackgrounds,
                    customFonts = customFonts,
                    layout = layout,
                    editingDark = editingDark,
                    onClick = {
                        if (isArmed) {
                            armedId = null
                        } else {
                            armedId = null
                            onSelect(suite.id)
                        }
                    },
                    onLongPress = { if (!suite.isBuiltIn) armedId = suite.id },
                    onDeleteClick = { pendingDeleteId = suite.id }
                )
            }
            item(key = "add-theme-suite") {
                AddThemeSuiteCard(onClick = {
                    armedId = null
                    showNameDialog = true
                })
            }
        }
        Spacer(Modifier.height(10.dp))
        AaGroupCard(Modifier.padding(horizontal = 16.dp)) {
            AaSwitchRow(
                title = stringResource(R.string.reader_theme_suite_apply_to_book),
                checked = bookScoped,
                onCheckedChange = onBookScopedChange
            )
            InsetHairline(startIndent = 14.dp)
            AaSwitchRow(
                title = stringResource(R.string.reader_increase_button_contrast),
                checked = buttonContrastEnabled,
                onCheckedChange = onButtonContrastChange
            )
        }
    }

    if (showNameDialog) {
        NewThemeSuiteDialog(
            usedNames = usedNames,
            onConfirm = {
                onCreate(it)
                showNameDialog = false
            },
            onDismiss = { showNameDialog = false }
        )
    }
    pendingDeleteId?.let { suiteId ->
        val suiteName = suites.firstOrNull { it.id == suiteId }?.customName.orEmpty()
        ThemeSettingsConfirmDialog(
            title = stringResource(R.string.delete_theme_suite_title),
            message = stringResource(R.string.delete_theme_suite_message, suiteName),
            confirmLabel = stringResource(R.string.delete),
            destructive = true,
            onConfirm = {
                onDelete(suiteId)
                armedId = null
                pendingDeleteId = null
            },
            onDismiss = { pendingDeleteId = null }
        )
    }
}

@Composable
private fun ThemeSuiteCard(
    suite: ReaderThemeSuite,
    displayName: String,
    isSelected: Boolean,
    isArmed: Boolean,
    customBackgrounds: List<ReaderBackgroundPreset>,
    customFonts: List<CustomFontPreset>,
    layout: ReaderLayoutTarget,
    editingDark: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val shape = AppRoundedCornerShape(14.dp)
    val settings = suite.settingsFor(layout, editingDark)
    val backgroundPreset = customBackgrounds.firstOrNull { it.selectionKey == settings.backgroundSelection }
    val baseBackgroundPreset = customBackgrounds.firstOrNull {
        it.selectionKey == settings.backgroundColorSelection && it.type == ReaderBackgroundType.COLOR
    }
    val fallbackBackground = suiteBackgroundColor(settings, backgroundPreset, baseBackgroundPreset, editingDark)
    val textColor = suiteTextColor(settings, backgroundPreset, fallbackBackground, editingDark)
    val fontFamily = rememberSuiteFontFamily(settings, customFonts)
    val backgroundImageSource = backgroundPreset?.resolveImageSource(settings.backgroundImageBlurDp)
    val latestClick by rememberUpdatedState(onClick)
    val latestLongPress by rememberUpdatedState(onLongPress)

    Column(
        modifier = Modifier.width(92.dp).semantics { selected = isSelected },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(width = 92.dp, height = 112.dp)
                .clip(shape)
                .background(fallbackBackground)
                .border(
                    if (isSelected) 1.5.dp else 0.5.dp,
                    if (isSelected) AccentColor else LightDivider,
                    shape
                )
                .then(Modifier.pointerInput(suite.id, isArmed) {
                    detectTapGestures(
                        onTap = { latestClick() },
                        onLongPress = { latestLongPress() }
                    )
                }),
        ) {
            if (backgroundPreset?.type == ReaderBackgroundType.IMAGE) {
                AsyncImage(
                    model = backgroundImageSource?.path?.let(::File),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            Column(Modifier.fillMaxSize().padding(horizontal = 11.dp, vertical = 10.dp)) {
                Text("Aa", color = textColor, fontFamily = fontFamily,
                    fontSize = AppType.Body, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.theme_suite_preview_text),
                    color = textColor,
                    fontFamily = fontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.weight(1f))
                Text(
                    displayName,
                    color = textColor,
                    fontFamily = fontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isArmed) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
                Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                    SheetCircleButton(
                        icon = AppIcons.Trash,
                        contentDescription = stringResource(R.string.delete_theme_suite),
                        onClick = onDeleteClick,
                        size = 44.dp,
                        containerColor = Color.Black.copy(alpha = 0.66f),
                        contentColor = Color.White
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            displayName,
            fontSize = AppType.Caption2,
            color = if (isSelected) AppColors.TextPrimary else LightTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AddThemeSuiteCard(onClick: () -> Unit) {
    val shape = AppRoundedCornerShape(14.dp)
    Column(
        modifier = Modifier.width(92.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(width = 92.dp, height = 112.dp)
                .clip(shape)
                .background(LightBgGray)
                .pressClickable(onClickLabel = stringResource(R.string.add_theme_suite), onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(
                AppIcons.Plus,
                contentDescription = stringResource(R.string.add_theme_suite),
                tint = LightTextSecondary,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.background_add), fontSize = AppType.Caption2, color = LightTextSecondary, maxLines = 1)
    }
}

@Composable
private fun ThemeSettingsNewSuiteNameDialogContent(
    usedNames: Set<String>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    NewThemeSuiteDialog(usedNames, onConfirm, onDismiss)
}

@Composable
private fun NewThemeSuiteDialog(
    usedNames: Set<String>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    var name by remember { mutableStateOf("") }
    val normalized = normalizeReaderThemeSuiteName(name)
    val count = readerThemeSuiteNameCodePointCount(normalized)
    val error = when {
        normalized.isEmpty() -> R.string.theme_suite_name_required
        count > 20 -> R.string.theme_suite_name_too_long
        normalized.lowercase() in usedNames -> R.string.theme_suite_name_duplicate
        else -> null
    }
    val confirm = { if (error == null) onConfirm(normalized) }
    val dialogTitle = stringResource(R.string.new_theme_suite_title)
    val actions = persistentListOf(
        MochiDialogAction(
            label = stringResource(R.string.cancel),
            role = MochiDialogActionRole.Cancel,
            onClick = onDismiss
        ),
        MochiDialogAction(
            label = stringResource(R.string.confirm),
            role = MochiDialogActionRole.Primary,
            enabled = error == null,
            onClick = { confirm() }
        )
    )

    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = dialogTitle,
        actions = actions
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(AppRoundedCornerShape(14.dp))
                .background(LightBgGray)
                .border(
                    0.5.dp,
                    if (name.isNotEmpty() && error != null) AppColors.Destructive else LightDivider,
                    AppRoundedCornerShape(14.dp)
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                singleLine = true,
                textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = AppType.Body),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
                decorationBox = { inner ->
                    if (name.isEmpty()) {
                        Text(stringResource(R.string.theme_suite_name_hint), color = LightTextSecondary,
                            fontSize = AppType.Body)
                    }
                    inner()
                }
            )
        }
        if (name.isNotEmpty() && error != null) {
            Spacer(Modifier.height(6.dp))
            Text(stringResource(error), color = AppColors.Destructive, fontSize = AppType.Caption)
        }
    }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

@Composable
private fun rememberSuiteFontFamily(settings: ReaderThemeSettings, customFonts: List<CustomFontPreset>): FontFamily {
    val fontType = settings.fontType
    val customPath = customFonts.firstOrNull { fontType == "custom:${it.id}" }?.path
    val fangSongFamilyValue = fangSongFamily()
    val serifFamily = rememberReaderSerifFontFamily(settings.bodyFontWeight)
    val customFamily = rememberCustomReaderFontFamily(fontType, customPath, settings.bodyFontWeight)
    return remember(fontType, customFamily, fangSongFamilyValue, serifFamily) {
        when {
            fontType == "serif" -> serifFamily
            fontType == "fangsong" -> fangSongFamilyValue
            fontType == "kaiti" -> KaiTi
            customPath != null -> customFamily
            else -> FontFamily.Default
        }
    }
}

@Composable
private fun rememberCustomReaderFontFamily(fontType: String, path: String?, weight: Float = 400f): FontFamily {
    val context = LocalContext.current
    val family by produceState<FontFamily>(FontFamily.Default, context, fontType, path, weight) {
        value = if (fontType.startsWith("custom") && path != null) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                FontFamily(resolveReaderTypeface(context, fontType, path, weight).typeface)
            }
        } else FontFamily.Default
    }
    return family
}

private fun suiteBackgroundColor(
    settings: ReaderThemeSettings,
    preset: ReaderBackgroundPreset?,
    basePreset: ReaderBackgroundPreset?,
    dark: Boolean
): Color = when {
    preset?.type == ReaderBackgroundType.COLOR -> runCatching {
        android.graphics.Color.parseColor(preset.value).let { Color(if (dark) darkenReaderSolidColor(it) else it) }
    }.getOrDefault(ReaderDayBg)
    preset?.type == ReaderBackgroundType.IMAGE && basePreset != null -> runCatching {
        Color(android.graphics.Color.parseColor(basePreset.value))
    }.getOrDefault(ReaderDayBg)
    else -> Color(readerPresetBackgroundColor(settings.backgroundColorSelection, dark && preset == null))
}

private fun suiteTextColor(
    settings: ReaderThemeSettings,
    preset: ReaderBackgroundPreset?,
    backgroundColor: Color,
    dark: Boolean
): Color {
    settings.textColor?.let { return Color(it) }
    if (preset != null) {
        val themeColor = if (dark && preset.type == ReaderBackgroundType.COLOR) {
            backgroundColor.toArgb()
        } else {
            preset.dominantColor ?: backgroundColor.toArgb()
        }
        return if (ColorUtils.calculateLuminance(themeColor) < 0.42) Color(0xFFE8E8EA) else Color(0xFF333333)
    }
    return Color(readerPresetTextColor(settings.backgroundSelection, dark))
}

// ---------------------------------------------------------------------------------------------
// Advanced settings sheet (line spacing / margins / fonts / reading controls)
// ---------------------------------------------------------------------------------------------

@SuppressLint("ComposeParameterOrder")
@Composable
fun AdvancedSettingsSheet(
    visible: Boolean,
    requestClose: Boolean = false,
    previewText: String,
    previewImage: android.graphics.drawable.Drawable? = null,
    currentLineHeight: Float,
    currentLetterSpacing: Float,
    currentTextAlignment: ReaderTextAlignment = ReaderTextAlignment.NATURAL,
    currentFontType: String,
    customFontPath: String? = null,
    customFonts: List<CustomFontPreset> = emptyList(),
    currentBackgroundSelection: String,
    customBackgrounds: List<ReaderBackgroundPreset>,
    currentPreserveEpubBackground: Boolean = true,
    showPreserveEpubBackground: Boolean = false,
    currentPageImageCrop: Boolean = false,
    showPageImageCrop: Boolean = false,
    publisherSuiteActive: Boolean = false,
    currentMarginLeft: Float,
    currentMarginRight: Float,
    currentMarginTop: Float,
    currentMarginBottom: Float,
    currentCornerMargins: ReaderCornerMargins = ReaderCornerMargins(),
    currentBgColor: Color,
    currentBackgroundImagePath: String?,
    currentTextColor: Color,
    currentTextColorOverride: Int?,
    currentFontSizeSp: Float,
    preservePublisherLayout: Boolean = false,
    editingDark: Boolean = false,
    currentWritingMode: ReaderWritingMode = ReaderWritingMode.HORIZONTAL,
    eInkModeEnabled: Boolean = false,
    fontDownloadKey: String? = null,
    fontDownloadFailed: Boolean = false,
    onLineHeightChange: (Float) -> Unit,
    onLineHeightPreview: (Float) -> Unit = onLineHeightChange,
    onLetterSpacingChange: (Float) -> Unit,
    onLetterSpacingPreview: (Float) -> Unit = onLetterSpacingChange,
    onTextAlignmentChange: (ReaderTextAlignment) -> Unit = {},
    onFontTypeChange: (String) -> Unit,
    onImportFont: (android.net.Uri, String) -> Unit = { _, _ -> },
    onDeleteCustomFont: (String) -> Unit = {},
    onBackgroundSelect: (String) -> Unit,
    onAddBackgroundColor: (Int, String) -> Unit,
    onAddBackgroundImage: (Uri, String) -> Unit,
    onDeleteBackground: (String) -> Unit,
    onThemeEditModeChange: (Boolean) -> Unit = {},
    onPreserveEpubBackgroundChange: (Boolean) -> Unit = {},
    onPageImageCropChange: (Boolean) -> Unit = {},
    imageAdjustmentsEnabled: Boolean = false,
    currentImageBrightness: Float = 0f,
    currentImageContrast: Float = 1f,
    currentImageSharpen: Float = 0f,
    onImageBrightnessChange: (Float) -> Unit = {},
    onImageContrastChange: (Float) -> Unit = {},
    onImageSharpenChange: (Float) -> Unit = {},
    onMarginLeftChange: (Float) -> Unit,
    onMarginRightChange: (Float) -> Unit,
    onMarginTopChange: (Float) -> Unit,
    onMarginBottomChange: (Float) -> Unit,
    onMarginLeftPreview: (Float) -> Unit = onMarginLeftChange,
    onMarginRightPreview: (Float) -> Unit = onMarginRightChange,
    onMarginTopPreview: (Float) -> Unit = onMarginTopChange,
    onMarginBottomPreview: (Float) -> Unit = onMarginBottomChange,
    onCornerMarginsChange: (ReaderCornerMargins) -> Unit = {},
    onCornerMarginsPreview: (ReaderCornerMargins) -> Unit = onCornerMarginsChange,
    currentParagraphSpacing: Float = 0f,
    currentFirstLineIndent: Float = 0f,
    onParagraphSpacingChange: (Float) -> Unit = {},
    onParagraphSpacingPreview: (Float) -> Unit = onParagraphSpacingChange,
    onFirstLineIndentChange: (Float) -> Unit = {},
    onFirstLineIndentPreview: (Float) -> Unit = onFirstLineIndentChange,
    readerTopLeftContent: ReaderCornerContent,
    readerTopRightContent: ReaderCornerContent,
    readerBottomLeftContent: ReaderCornerContent,
    readerBottomRightContent: ReaderCornerContent,
    volumeKeyUpAction: ReaderVolumeKeyAction = ReaderVolumeKeyAction.SYSTEM_VOLUME,
    volumeKeyDownAction: ReaderVolumeKeyAction = ReaderVolumeKeyAction.SYSTEM_VOLUME,
    bookmarkRemarkPromptEnabled: Boolean = true,
    bionicReadingEnabled: Boolean = false,
    punctuationWidth: ReaderPunctuationWidth = ReaderPunctuationWidth.DEFAULT,
    onPunctuationWidthChange: (ReaderPunctuationWidth) -> Unit = {},
    onShowReaderStatusBarChange: (Boolean) -> Unit = {},
    foreignLanguageModeEnabled: Boolean? = null,
    pageBottomAligned: Boolean = false,
    comicModeEnabled: Boolean = false,
    screenSleepTimeoutSeconds: Int = DataStoreManager.DEFAULT_SCREEN_SLEEP_TIMEOUT_SECONDS,
    onReaderCornerContentChange: (ReaderPageCorner, ReaderCornerContent) -> Unit,
    onVolumeKeyActionsChange: (ReaderVolumeKeyAction, ReaderVolumeKeyAction) -> Unit = { _, _ -> },
    onBookmarkRemarkPromptEnabledChange: (Boolean) -> Unit = {},
    onBionicReadingEnabledChange: (Boolean) -> Unit = {},
    onForeignLanguageModeChange: (Boolean) -> Unit = {},
    onPageBottomAlignedChange: (Boolean) -> Unit = {},
    onComicModeChange: (Boolean) -> Unit = {},
    onScreenSleepTimeoutChange: (Int) -> Unit = {},
    onTextColorChange: (Int?) -> Unit,
    onResetSettings: () -> Unit,
    onLayoutPreviewActiveChange: (Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    if (!visible) return

    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(sheetState) { sheetState.show() }
    LaunchedEffect(requestClose) { if (requestClose) sheetState.hide() }
    val settingsPages = remember(eInkModeEnabled, imageAdjustmentsEnabled) {
        advancedSettingsPages(eInkModeEnabled, imageAdjustmentsEnabled)
    }
    var pageIndex by rememberSaveable { mutableIntStateOf(0) }
    val safePageIndex = pageIndex.coerceIn(0, settingsPages.lastIndex.coerceAtLeast(0))
    var marginPreview by remember { mutableStateOf<ReaderSliderPreview?>(null) }
    SideEffect { onLayoutPreviewActiveChange(marginPreview != null) }
    DisposableEffect(Unit) { onDispose { onLayoutPreviewActiveChange(false) } }
    val expandedGroups = remember { mutableStateMapOf<String, Boolean>() }
    fun isGroupExpanded(key: String, defaultExpanded: Boolean = false): Boolean =
        expandedGroups[key] ?: defaultExpanded

    val previewCustomPath = customFonts.firstOrNull { it.fontTypeKey == currentFontType }?.path ?: customFontPath
    val resolvedPreviewText = previewText.ifBlank { stringResource(R.string.preview_text) }
    val previewParagraphs = remember(resolvedPreviewText) { buildPreviewParagraphs(resolvedPreviewText) }
    val previewLeftPadding = currentMarginLeft.coerceIn(ReaderThemeSettings.HORIZONTAL_MARGIN_RANGE).dp
    val previewRightPadding = currentMarginRight.coerceIn(ReaderThemeSettings.HORIZONTAL_MARGIN_RANGE).dp
    val screenHeight = LocalConfiguration.current.screenHeightDp.toFloat()
    val previewHeight = (screenHeight * 0.28f).coerceIn(120f, 240f).dp
    val previewMarginScale = (previewHeight.value - 62f) / (screenHeight - 62f).coerceAtLeast(1f)
    val previewTopPadding = (currentMarginTop.coerceIn(ReaderThemeSettings.VERTICAL_MARGIN_RANGE) * previewMarginScale).dp
    val previewBottomPadding = (currentMarginBottom.coerceIn(ReaderThemeSettings.VERTICAL_MARGIN_RANGE) * previewMarginScale).dp
    val previewParagraphSpacing = currentParagraphSpacing.coerceIn(0f, 30f)
    val previewContext = LocalContext.current
    val previewTypeface by produceState(
        android.graphics.Typeface.DEFAULT, previewContext, currentFontType, previewCustomPath
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            resolveReaderTypeface(previewContext, currentFontType, previewCustomPath, 400).typeface
        }
    }

    val marginPreviewActive = marginPreview != null
    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        color = if (marginPreviewActive) Color.Transparent else LightCardBg,
        grabber = false
    ) {
        var contentOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { contentOrigin = it.positionInRoot() }
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (marginPreviewActive) 0f else 1f }
                    .navigationBarsPadding()
            ) {
                // Preview area: background reaches the top edge; close/confirm float above it.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewHeight)
                        .background(currentBgColor)
                ) {
                    currentBackgroundImagePath?.let { path ->
                        AsyncImage(
                            model = File(path),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    if (currentWritingMode.isVertical && !preservePublisherLayout) {
                        VerticalAdvancedPreview(
                            text = previewParagraphs.joinToString("\n"),
                            fontSizeSp = currentFontSizeSp,
                            textColor = currentTextColor,
                            typeface = previewTypeface,
                            lineHeight = currentLineHeight,
                            letterSpacingDp = currentLetterSpacing,
                            paragraphSpacingDp = currentParagraphSpacing,
                            firstLineIndentCharacters = currentFirstLineIndent,
                            marginLeft = previewLeftPadding,
                            marginTop = 62.dp + previewTopPadding,
                            marginRight = previewRightPadding,
                            marginBottom = previewBottomPadding,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 62.dp)
                                .padding(
                                    start = previewLeftPadding,
                                    top = previewTopPadding,
                                    end = previewRightPadding,
                                    bottom = previewBottomPadding
                                ),
                            verticalArrangement = Arrangement.spacedBy(previewParagraphSpacing.coerceIn(0f, 30f).dp)
                        ) {
                            previewParagraphs.forEach { paragraph ->
                                val density = LocalDensity.current
                                val sizePx = with(density) { currentFontSizeSp.sp.toPx() }
                                val trackingPx = with(density) { currentLetterSpacing.dp.toPx() }
                                val preview = remember(paragraph, sizePx, currentFirstLineIndent, currentTextAlignment, punctuationWidth) {
                                    val formatted = app.shufang.reader.ui.reader.engine.ReaderParagraphFormatter.applyFirstLineIndent(
                                        paragraph, currentFirstLineIndent, sizePx, 0f, false
                                    )
                                    val aligned = applyReaderTextAlignment(formatted, currentTextAlignment)
                                    val styled = prepareReaderEnglishHyphenation(aligned)
                                    if (punctuationWidth == ReaderPunctuationWidth.FULL || usesReaderEnglishHyphenation(styled)) styled
                                    else app.shufang.reader.ui.reader.engine.applyReaderPunctuationCompression(styled)
                                }
                                AndroidView(
                                    factory = { app.shufang.reader.ui.reader.engine.RoundedHighlightTextView(it) },
                                    modifier = Modifier.fillMaxWidth(),
                                    update = { view ->
                                        view.includeFontPadding = false
                                        view.typeface = previewTypeface
                                        view.setTextColor(currentTextColor.toArgb())
                                        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sizePx)
                                        view.setLineSpacing(0f, currentLineHeight)
                                        view.letterSpacing = readerLetterSpacingEm(trackingPx, sizePx)
                                        view.breakStrategy = currentTextAlignment.readerBreakStrategyForText(preview)
                                        view.hyphenationFrequency = readerHyphenationFrequency(preview)
                                        view.readerJustificationMode = currentTextAlignment.readerJustificationForText(preview)
                                        view.setText(preview, android.widget.TextView.BufferType.SPANNABLE)
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SheetCircleButton(
                            icon = AppIcons.X,
                            contentDescription = stringResource(R.string.close),
                            onClick = { sheetState.hide() },
                            containerColor = LightBgGray.copy(alpha = 0.92f)
                        )
                        Spacer(Modifier.weight(1f))
                        SheetCircleButton(
                            icon = AppIcons.Check,
                            contentDescription = stringResource(R.string.confirm),
                            onClick = { sheetState.hide() },
                            containerColor = AppColors.Accent,
                            contentColor = AppColors.OnAccent
                        )
                    }
                }

                Text(
                    text = stringResource(
                        if (preservePublisherLayout) R.string.reader_layout_editing_book
                        else R.string.reader_layout_editing_reader
                    ),
                    fontSize = AppType.Caption,
                    color = LightTextSecondary,
                    modifier = Modifier.padding(start = 24.dp, top = 12.dp, end = 24.dp, bottom = 6.dp)
                )

                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 24.dp, end = 24.dp, bottom = AdvanceTabContentPadding)
                    ) {
                        when (settingsPages[safePageIndex]) {
                            AdvancedSettingsPage.APPEARANCE -> AppearancePage(
                                eInkModeEnabled = eInkModeEnabled,
                                editingDark = editingDark,
                                onThemeEditModeChange = onThemeEditModeChange,
                                publisherSuiteActive = publisherSuiteActive,
                                currentBackgroundSelection = currentBackgroundSelection,
                                customBackgrounds = customBackgrounds,
                                onBackgroundSelect = onBackgroundSelect,
                                onAddBackgroundColor = onAddBackgroundColor,
                                onAddBackgroundImage = onAddBackgroundImage,
                                onDeleteBackground = onDeleteBackground,
                                showPreserveEpubBackground = showPreserveEpubBackground,
                                currentPreserveEpubBackground = currentPreserveEpubBackground,
                                onPreserveEpubBackgroundChange = onPreserveEpubBackgroundChange,
                                preservePublisherLayout = preservePublisherLayout,
                                showPageImageCrop = showPageImageCrop,
                                currentPageImageCrop = currentPageImageCrop,
                                onPageImageCropChange = onPageImageCropChange,
                                currentTextColorOverride = currentTextColorOverride,
                                currentTextColor = currentTextColor,
                                onTextColorChange = onTextColorChange,
                                imageAdjustmentsEnabled = imageAdjustmentsEnabled,
                                previewImage = previewImage,
                                currentImageBrightness = currentImageBrightness,
                                currentImageContrast = currentImageContrast,
                                currentImageSharpen = currentImageSharpen,
                                onImageBrightnessChange = onImageBrightnessChange,
                                onImageContrastChange = onImageContrastChange,
                                onImageSharpenChange = onImageSharpenChange,
                                comicModeEnabled = comicModeEnabled,
                                onComicModeChange = onComicModeChange,
                                isGroupExpanded = { key, def -> isGroupExpanded(key, def) },
                                onToggleGroup = { key -> expandedGroups[key] = !isGroupExpanded(key) }
                            )
                            AdvancedSettingsPage.TEXT -> TextSettingsPage(
                                currentFontType = currentFontType,
                                customFontPath = customFontPath,
                                customFonts = customFonts,
                                onFontTypeChange = onFontTypeChange,
                                onImportFont = onImportFont,
                                onDeleteCustomFont = onDeleteCustomFont,
                                preservePublisherLayout = preservePublisherLayout,
                                fontDownloadKey = fontDownloadKey,
                                fontDownloadFailed = fontDownloadFailed,
                                currentTextAlignment = currentTextAlignment,
                                onTextAlignmentChange = onTextAlignmentChange,
                                eInkModeEnabled = eInkModeEnabled,
                                punctuationWidth = punctuationWidth,
                                onPunctuationWidthChange = onPunctuationWidthChange,
                                bionicReadingEnabled = bionicReadingEnabled,
                                onBionicReadingEnabledChange = onBionicReadingEnabledChange,
                                foreignLanguageModeEnabled = foreignLanguageModeEnabled,
                                onForeignLanguageModeChange = onForeignLanguageModeChange,
                                currentLineHeight = currentLineHeight,
                                onLineHeightChange = onLineHeightChange,
                                onLineHeightPreview = onLineHeightPreview,
                                currentLetterSpacing = currentLetterSpacing,
                                onLetterSpacingChange = onLetterSpacingChange,
                                onLetterSpacingPreview = onLetterSpacingPreview,
                                currentParagraphSpacing = currentParagraphSpacing,
                                onParagraphSpacingChange = onParagraphSpacingChange,
                                onParagraphSpacingPreview = onParagraphSpacingPreview,
                                currentFirstLineIndent = currentFirstLineIndent,
                                onFirstLineIndentChange = onFirstLineIndentChange,
                                onFirstLineIndentPreview = onFirstLineIndentPreview,
                                marginPreview = marginPreview,
                                onMarginPreviewChange = { marginPreview = it }
                            )
                            AdvancedSettingsPage.PAGE -> PageSettingsPage(
                                eInkModeEnabled = eInkModeEnabled,
                                onShowReaderStatusBarChange = onShowReaderStatusBarChange,
                                currentMarginLeft = currentMarginLeft,
                                currentMarginRight = currentMarginRight,
                                currentMarginTop = currentMarginTop,
                                currentMarginBottom = currentMarginBottom,
                                currentCornerMargins = currentCornerMargins,
                                onMarginLeftChange = onMarginLeftChange,
                                onMarginRightChange = onMarginRightChange,
                                onMarginTopChange = onMarginTopChange,
                                onMarginBottomChange = onMarginBottomChange,
                                onMarginLeftPreview = onMarginLeftPreview,
                                onMarginRightPreview = onMarginRightPreview,
                                onMarginTopPreview = onMarginTopPreview,
                                onMarginBottomPreview = onMarginBottomPreview,
                                onCornerMarginsChange = onCornerMarginsChange,
                                onCornerMarginsPreview = onCornerMarginsPreview,
                                pageBottomAligned = pageBottomAligned,
                                onPageBottomAlignedChange = onPageBottomAlignedChange,
                                marginPreview = marginPreview,
                                onMarginPreviewChange = { marginPreview = it },
                                readerTopLeftContent = readerTopLeftContent,
                                readerTopRightContent = readerTopRightContent,
                                readerBottomLeftContent = readerBottomLeftContent,
                                readerBottomRightContent = readerBottomRightContent,
                                onReaderCornerContentChange = onReaderCornerContentChange
                            )
                            AdvancedSettingsPage.CONTROLS -> ControlsSettingsPage(
                                screenSleepTimeoutSeconds = screenSleepTimeoutSeconds,
                                onScreenSleepTimeoutChange = onScreenSleepTimeoutChange,
                                volumeKeyUpAction = volumeKeyUpAction,
                                volumeKeyDownAction = volumeKeyDownAction,
                                onVolumeKeyActionsChange = onVolumeKeyActionsChange,
                                bookmarkRemarkPromptEnabled = bookmarkRemarkPromptEnabled,
                                onBookmarkRemarkPromptEnabledChange = onBookmarkRemarkPromptEnabledChange,
                                onResetSettings = onResetSettings
                            )
                        }
                    }
                }

                MochiSegmentedControl(
                    selectedIndex = safePageIndex,
                    onSelect = { index -> pageIndex = index },
                    items = settingsPages.map { stringResource(it.labelRes) }.toImmutableList(),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .testTag("reader-advanced-settings-tabs")
                )
            }
            // 拖拽中的滑块在浮层上层复用细轨圆球滑块绘制悬浮轨道；此时面板内容淡出以露出背后预览。
            marginPreview?.let { preview ->
                val density = LocalDensity.current
                AaPanelSlider(
                    value = preview.value,
                    onValueChange = {},
                    valueRange = preview.range,
                    step = preview.step,
                    modifier = Modifier
                        .width(with(density) { preview.bounds.width.toDp() })
                        .offset {
                            androidx.compose.ui.unit.IntOffset(
                                (preview.bounds.left - contentOrigin.x).toInt(),
                                (preview.bounds.top - contentOrigin.y).toInt()
                            )
                        }
                )
            }
        }
    }
}

@Composable
private fun AppearancePage(
    eInkModeEnabled: Boolean,
    editingDark: Boolean,
    onThemeEditModeChange: (Boolean) -> Unit,
    publisherSuiteActive: Boolean,
    currentBackgroundSelection: String,
    customBackgrounds: List<ReaderBackgroundPreset>,
    onBackgroundSelect: (String) -> Unit,
    onAddBackgroundColor: (Int, String) -> Unit,
    onAddBackgroundImage: (Uri, String) -> Unit,
    onDeleteBackground: (String) -> Unit,
    showPreserveEpubBackground: Boolean,
    currentPreserveEpubBackground: Boolean,
    onPreserveEpubBackgroundChange: (Boolean) -> Unit,
    preservePublisherLayout: Boolean,
    showPageImageCrop: Boolean,
    currentPageImageCrop: Boolean,
    onPageImageCropChange: (Boolean) -> Unit,
    currentTextColorOverride: Int?,
    currentTextColor: Color,
    onTextColorChange: (Int?) -> Unit,
    imageAdjustmentsEnabled: Boolean,
    previewImage: android.graphics.drawable.Drawable?,
    currentImageBrightness: Float,
    currentImageContrast: Float,
    currentImageSharpen: Float,
    onImageBrightnessChange: (Float) -> Unit,
    onImageContrastChange: (Float) -> Unit,
    onImageSharpenChange: (Float) -> Unit,
    comicModeEnabled: Boolean,
    onComicModeChange: (Boolean) -> Unit,
    isGroupExpanded: (String, Boolean) -> Boolean,
    onToggleGroup: (String) -> Unit
) {
    if (!eInkModeEnabled) {
        AdvancedSettingsSection(
            title = stringResource(R.string.reader_settings_appearance),
            summary = stringResource(R.string.reader_settings_appearance_summary)
        ) {
            ReaderSettingsSegmentedTag(
                labels = listOf(
                    stringResource(R.string.reader_theme_mode_light),
                    stringResource(R.string.reader_theme_mode_dark)
                ),
                selectedIndex = if (editingDark) 1 else 0,
                onSelect = { onThemeEditModeChange(it == 1) }
            )
            Spacer(Modifier.height(16.dp))
            if (publisherSuiteActive) {
                Text(stringResource(R.string.reader_theme_publisher_locked_background),
                    fontSize = AppType.Footnote, color = LightTextSecondary)
            } else {
                Text(stringResource(R.string.reading_background), fontSize = AppType.Footnote, color = LightTextSecondary)
                Spacer(Modifier.height(10.dp))
                ReaderBackgroundSelector(
                    currentSelection = currentBackgroundSelection,
                    customBackgrounds = customBackgrounds,
                    editingDark = editingDark,
                    onSelect = onBackgroundSelect,
                    onAddColor = onAddBackgroundColor,
                    onAddImage = onAddBackgroundImage,
                    onDelete = onDeleteBackground,
                    horizontalPadding = 0.dp,
                    edgeBleed = 0.dp
                )
            }
            if (showPreserveEpubBackground && !publisherSuiteActive) {
                Spacer(Modifier.height(12.dp))
                InsetHairline(startIndent = 0.dp)
                AdvancedToggleRow(
                    title = stringResource(R.string.preserve_epub_background),
                    hint = stringResource(
                        if (preservePublisherLayout) R.string.preserve_epub_background_hint
                        else R.string.reader_preserve_epub_background_hint
                    ),
                    checked = currentPreserveEpubBackground,
                    onCheckedChange = onPreserveEpubBackgroundChange
                )
            }
            if (showPageImageCrop) {
                Spacer(Modifier.height(12.dp))
                InsetHairline(startIndent = 0.dp)
                AdvancedToggleRow(
                    title = stringResource(R.string.reader_image_page_crop),
                    hint = stringResource(R.string.reader_image_page_crop_hint),
                    checked = currentPageImageCrop,
                    onCheckedChange = onPageImageCropChange
                )
            }
            if (!publisherSuiteActive) {
                Spacer(Modifier.height(16.dp))
                TextColorSetting(
                    currentOverride = currentTextColorOverride,
                    effectiveTextColor = currentTextColor,
                    onColorChange = onTextColorChange,
                    edgeBleed = 0.dp
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        InsetHairline(startIndent = 0.dp)
    }
    if (!eInkModeEnabled || imageAdjustmentsEnabled) {
        Spacer(Modifier.height(12.dp))
        if (imageAdjustmentsEnabled) {
            val expanded = isGroupExpanded("image_adjustments", false)
            Text(stringResource(R.string.reader_settings_page_image), fontSize = AppType.Subhead,
                fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(stringResource(R.string.reader_settings_page_image_summary), fontSize = AppType.Caption,
                color = LightTextSecondary)
            Spacer(Modifier.height(12.dp))
            SheetActionRow(
                title = stringResource(R.string.reader_image_adjustment),
                subtitle = stringResource(R.string.reader_image_adjustment_hint),
                onClick = { onToggleGroup("image_adjustments") },
                trailing = {
                    ControlIcon(
                        if (expanded) AppIcons.CaretUp else AppIcons.CaretDown,
                        contentDescription = null,
                        tint = LightTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
            AnimatedVisibility(
                visible = expanded,
                enter = if (eInkModeEnabled) EnterTransition.None else expandVertically(tween(220)) + fadeIn(tween(160)),
                exit = if (eInkModeEnabled) ExitTransition.None else shrinkVertically(tween(180)) + fadeOut(tween(100))
            ) {
                val adjustments = ReaderImageAdjustments(currentImageBrightness, currentImageContrast, currentImageSharpen)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    if (previewImage != null) {
                        val imageScope = rememberCoroutineScope()
                        val image = remember(previewImage) { AdjustedReaderDrawable(previewImage) }
                        AndroidView(
                            factory = { context -> ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
                            update = { view ->
                                if (view.drawable !== image) view.setImageDrawable(image)
                                image.update(adjustments.forDisplay(eInkModeEnabled), imageScope) { view.invalidate() }
                            },
                            modifier = Modifier.fillMaxWidth().height(120.dp).testTag("reader-image-adjustment-preview")
                        )
                    }
                    ImageAdjustmentControls(
                        settings = adjustments,
                        eInk = eInkModeEnabled,
                        onBrightness = onImageBrightnessChange,
                        onContrast = onImageContrastChange,
                        onSharpen = onImageSharpenChange,
                        onReset = {
                            onImageBrightnessChange(0f)
                            onImageContrastChange(1f)
                            onImageSharpenChange(0f)
                        }
                    )
                }
            }
            InsetHairline(startIndent = 0.dp)
        }
        AdvancedToggleRow(
            title = stringResource(R.string.comic_mode),
            hint = stringResource(R.string.comic_mode_hint),
            checked = comicModeEnabled,
            onCheckedChange = onComicModeChange
        )
    }
}

@Composable
private fun TextSettingsPage(
    currentFontType: String,
    customFontPath: String?,
    customFonts: List<CustomFontPreset>,
    onFontTypeChange: (String) -> Unit,
    onImportFont: (Uri, String) -> Unit,
    onDeleteCustomFont: (String) -> Unit,
    preservePublisherLayout: Boolean,
    fontDownloadKey: String?,
    fontDownloadFailed: Boolean,
    currentTextAlignment: ReaderTextAlignment,
    onTextAlignmentChange: (ReaderTextAlignment) -> Unit,
    eInkModeEnabled: Boolean,
    punctuationWidth: ReaderPunctuationWidth,
    onPunctuationWidthChange: (ReaderPunctuationWidth) -> Unit,
    bionicReadingEnabled: Boolean,
    onBionicReadingEnabledChange: (Boolean) -> Unit,
    foreignLanguageModeEnabled: Boolean?,
    onForeignLanguageModeChange: (Boolean) -> Unit,
    currentLineHeight: Float,
    onLineHeightChange: (Float) -> Unit,
    onLineHeightPreview: (Float) -> Unit,
    currentLetterSpacing: Float,
    onLetterSpacingChange: (Float) -> Unit,
    onLetterSpacingPreview: (Float) -> Unit,
    currentParagraphSpacing: Float,
    onParagraphSpacingChange: (Float) -> Unit,
    onParagraphSpacingPreview: (Float) -> Unit,
    currentFirstLineIndent: Float,
    onFirstLineIndentChange: (Float) -> Unit,
    onFirstLineIndentPreview: (Float) -> Unit,
    marginPreview: ReaderSliderPreview?,
    onMarginPreviewChange: (ReaderSliderPreview?) -> Unit
) {
    AdvancedSettingsSection(
        title = stringResource(R.string.reader_settings_font),
        summary = stringResource(R.string.reader_settings_font_summary)
    ) {
        Text(stringResource(R.string.font_label), fontSize = AppType.Footnote, color = LightTextSecondary)
        Spacer(Modifier.height(10.dp))
        FontSelector(
            currentFont = currentFontType,
            customFontPath = customFontPath,
            customFonts = customFonts,
            onFontChange = onFontTypeChange,
            onImportFont = onImportFont,
            onDeleteCustomFont = onDeleteCustomFont,
            usePublisherFontLabel = preservePublisherLayout,
            downloadingKey = fontDownloadKey,
            fontDownloadFailed = fontDownloadFailed
        )
    }
    Spacer(Modifier.height(8.dp))
    InsetHairline(startIndent = 0.dp)
    Spacer(Modifier.height(12.dp))
    AdvancedSettingsSection(
        title = stringResource(R.string.reader_settings_text_layout),
        summary = stringResource(R.string.reader_settings_text_layout_summary)
    ) {
        TextAlignmentSetting(
            selected = currentTextAlignment,
            forceSolidMenu = eInkModeEnabled,
            onSelected = onTextAlignmentChange
        )
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.reader_punctuation_width), fontSize = AppType.Footnote, color = AppColors.TextPrimary)
        Spacer(Modifier.height(8.dp))
        val options = ReaderPunctuationWidth.entries
        MochiSegmentedControl(
            selectedIndex = punctuationWidth.ordinal.coerceIn(0, options.lastIndex),
            onSelect = { onPunctuationWidthChange(options[it]) },
            items = options.map { option ->
                stringResource(
                    when (option) {
                        ReaderPunctuationWidth.DEFAULT -> R.string.reader_punctuation_default
                        ReaderPunctuationWidth.HALF -> R.string.reader_punctuation_half
                        ReaderPunctuationWidth.FULL -> R.string.reader_punctuation_full
                    }
                )
            }.toImmutableList(),
            modifier = Modifier.fillMaxWidth()
        )
        if (!eInkModeEnabled) {
            Spacer(Modifier.height(12.dp))
            AdvancedToggleRow(
                title = stringResource(R.string.bionic_reading),
                hint = stringResource(R.string.bionic_reading_hint),
                checked = bionicReadingEnabled,
                onCheckedChange = onBionicReadingEnabledChange
            )
        }
        if (foreignLanguageModeEnabled != null) {
            Spacer(Modifier.height(12.dp))
            AdvancedToggleRow(
                title = stringResource(R.string.foreign_mode_title),
                hint = stringResource(R.string.foreign_mode_summary),
                checked = foreignLanguageModeEnabled,
                onCheckedChange = onForeignLanguageModeChange
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    InsetHairline(startIndent = 0.dp)
    Spacer(Modifier.height(12.dp))
    AdvancedSettingsSection(
        title = stringResource(R.string.reader_settings_text_spacing),
        summary = stringResource(R.string.reader_settings_text_spacing_summary)
    ) {
        PreviewableSettingSlider(
            key = "line-height", label = stringResource(R.string.label_line_height),
            value = currentLineHeight, range = ReaderThemeSettings.LINE_HEIGHT_RANGE, step = 0.1f,
            format = { String.format(Locale.getDefault(), "%.1fx", it) }, onChange = onLineHeightChange,
            onPreview = onLineHeightPreview, activePreview = marginPreview,
            onActivePreviewChange = onMarginPreviewChange
        )
        Spacer(Modifier.height(12.dp))
        PreviewableSettingSlider(
            key = "letter-spacing", label = stringResource(R.string.label_letter_spacing),
            value = currentLetterSpacing, range = ReaderThemeSettings.LETTER_SPACING_RANGE, step = 0.5f,
            format = { String.format(Locale.getDefault(), "%.1f sp", it) }, onChange = onLetterSpacingChange,
            onPreview = onLetterSpacingPreview, activePreview = marginPreview,
            onActivePreviewChange = onMarginPreviewChange
        )
        Spacer(Modifier.height(12.dp))
        PreviewableSettingSlider(
            key = "paragraph-spacing",
            label = stringResource(R.string.label_paragraph_spacing),
            value = currentParagraphSpacing,
            range = 0f..30f,
            step = 0.5f,
            format = { if (it % 1f == 0f) "${it.toInt()} dp" else String.format(Locale.getDefault(), "%.1f dp", it) },
            onChange = onParagraphSpacingChange,
            onPreview = onParagraphSpacingPreview,
            activePreview = marginPreview,
            onActivePreviewChange = onMarginPreviewChange
        )
        Spacer(Modifier.height(12.dp))
        val characterUnit = stringResource(R.string.reader_unit_character)
        PreviewableSettingSlider(
            key = "first-line-indent",
            label = stringResource(R.string.label_first_line_indent),
            value = currentFirstLineIndent,
            range = 0f..4f,
            step = 0.5f,
            format = { "$it $characterUnit" },
            onChange = onFirstLineIndentChange,
            onPreview = onFirstLineIndentPreview,
            activePreview = marginPreview,
            onActivePreviewChange = onMarginPreviewChange
        )
    }
}

@Composable
private fun PageSettingsPage(
    eInkModeEnabled: Boolean,
    onShowReaderStatusBarChange: (Boolean) -> Unit,
    currentMarginLeft: Float,
    currentMarginRight: Float,
    currentMarginTop: Float,
    currentMarginBottom: Float,
    currentCornerMargins: ReaderCornerMargins,
    onMarginLeftChange: (Float) -> Unit,
    onMarginRightChange: (Float) -> Unit,
    onMarginTopChange: (Float) -> Unit,
    onMarginBottomChange: (Float) -> Unit,
    onMarginLeftPreview: (Float) -> Unit,
    onMarginRightPreview: (Float) -> Unit,
    onMarginTopPreview: (Float) -> Unit,
    onMarginBottomPreview: (Float) -> Unit,
    onCornerMarginsChange: (ReaderCornerMargins) -> Unit,
    onCornerMarginsPreview: (ReaderCornerMargins) -> Unit,
    pageBottomAligned: Boolean,
    onPageBottomAlignedChange: (Boolean) -> Unit,
    marginPreview: ReaderSliderPreview?,
    onMarginPreviewChange: (ReaderSliderPreview?) -> Unit,
    readerTopLeftContent: ReaderCornerContent,
    readerTopRightContent: ReaderCornerContent,
    readerBottomLeftContent: ReaderCornerContent,
    readerBottomRightContent: ReaderCornerContent,
    onReaderCornerContentChange: (ReaderPageCorner, ReaderCornerContent) -> Unit
) {
    AdvancedSettingsSection(
        title = stringResource(R.string.reader_settings_page_layout),
        summary = stringResource(R.string.reader_settings_page_layout_summary)
    ) {
        ReaderStatusBarToggle(onShowReaderStatusBarChange)
        Spacer(Modifier.height(12.dp))
        var marginTarget by rememberSaveable { mutableStateOf(ReaderMarginTarget.BODY) }
        ReaderMarginTargetTag(
            selected = marginTarget,
            onSelect = { marginTarget = it },
            animate = !eInkModeEnabled
        )
        Spacer(Modifier.height(12.dp))
        if (marginTarget == ReaderMarginTarget.BODY) {
            MarginSettingSlider(
                control = ReaderMarginControl.BODY_TOP,
                label = stringResource(R.string.label_margin_top),
                value = currentMarginTop, range = ReaderThemeSettings.VERTICAL_MARGIN_RANGE, step = 2f,
                format = { "${it.toInt()} dp" },
                onChange = onMarginTopChange, onPreview = onMarginTopPreview,
                activePreview = marginPreview, onActivePreviewChange = onMarginPreviewChange
            )
            Spacer(Modifier.height(12.dp))
            MarginSettingSlider(
                control = ReaderMarginControl.BODY_BOTTOM,
                label = stringResource(R.string.label_margin_bottom),
                value = currentMarginBottom, range = ReaderThemeSettings.VERTICAL_MARGIN_RANGE, step = 2f,
                format = { "${it.toInt()} dp" },
                onChange = onMarginBottomChange, onPreview = onMarginBottomPreview,
                activePreview = marginPreview, onActivePreviewChange = onMarginPreviewChange
            )
            Spacer(Modifier.height(12.dp))
            MarginSettingSlider(
                control = ReaderMarginControl.BODY_LEFT,
                label = stringResource(R.string.label_margin_left),
                value = currentMarginLeft, range = ReaderThemeSettings.HORIZONTAL_MARGIN_RANGE, step = 2f,
                format = { "${it.toInt()} dp" },
                onChange = onMarginLeftChange, onPreview = onMarginLeftPreview,
                activePreview = marginPreview, onActivePreviewChange = onMarginPreviewChange
            )
            Spacer(Modifier.height(12.dp))
            MarginSettingSlider(
                control = ReaderMarginControl.BODY_RIGHT,
                label = stringResource(R.string.label_margin_right),
                value = currentMarginRight, range = ReaderThemeSettings.HORIZONTAL_MARGIN_RANGE, step = 2f,
                format = { "${it.toInt()} dp" },
                onChange = onMarginRightChange, onPreview = onMarginRightPreview,
                activePreview = marginPreview, onActivePreviewChange = onMarginPreviewChange
            )
            Spacer(Modifier.height(12.dp))
            AdvancedToggleRow(
                title = stringResource(R.string.reader_page_bottom_aligned),
                hint = stringResource(R.string.reader_page_bottom_aligned_hint),
                checked = pageBottomAligned,
                onCheckedChange = onPageBottomAlignedChange
            )
        } else {
            val cornerMarginRange = ReaderCornerMargins.VERTICAL_RANGE
            val cornerHorizontalRange = ReaderCornerMargins.HORIZONTAL_RANGE
            MarginSettingSlider(
                control = ReaderMarginControl.CORNER_TOP,
                label = stringResource(R.string.label_margin_top),
                value = currentCornerMargins.resolvedTopDp(), range = cornerMarginRange, step = 2f,
                format = { "${it.toInt()} dp" },
                onChange = { value -> onCornerMarginsChange(currentCornerMargins.copy(topDp = value)) },
                onPreview = { value -> onCornerMarginsPreview(currentCornerMargins.copy(topDp = value)) },
                activePreview = marginPreview, onActivePreviewChange = onMarginPreviewChange
            )
            Spacer(Modifier.height(12.dp))
            MarginSettingSlider(
                control = ReaderMarginControl.CORNER_BOTTOM,
                label = stringResource(R.string.label_margin_bottom),
                value = currentCornerMargins.resolvedBottomDp(), range = cornerMarginRange, step = 2f,
                format = { "${it.toInt()} dp" },
                onChange = { value -> onCornerMarginsChange(currentCornerMargins.copy(bottomDp = value)) },
                onPreview = { value -> onCornerMarginsPreview(currentCornerMargins.copy(bottomDp = value)) },
                activePreview = marginPreview, onActivePreviewChange = onMarginPreviewChange
            )
            Spacer(Modifier.height(12.dp))
            MarginSettingSlider(
                control = ReaderMarginControl.CORNER_LEFT,
                label = stringResource(R.string.label_margin_left),
                value = currentCornerMargins.resolvedLeftDp(currentMarginLeft), range = cornerHorizontalRange, step = 2f,
                format = { "${it.toInt()} dp" },
                onChange = { value -> onCornerMarginsChange(currentCornerMargins.copy(leftDp = value)) },
                onPreview = { value -> onCornerMarginsPreview(currentCornerMargins.copy(leftDp = value)) },
                activePreview = marginPreview, onActivePreviewChange = onMarginPreviewChange
            )
            Spacer(Modifier.height(12.dp))
            MarginSettingSlider(
                control = ReaderMarginControl.CORNER_RIGHT,
                label = stringResource(R.string.label_margin_right),
                value = currentCornerMargins.resolvedRightDp(currentMarginRight), range = cornerHorizontalRange, step = 2f,
                format = { "${it.toInt()} dp" },
                onChange = { value -> onCornerMarginsChange(currentCornerMargins.copy(rightDp = value)) },
                onPreview = { value -> onCornerMarginsPreview(currentCornerMargins.copy(rightDp = value)) },
                activePreview = marginPreview, onActivePreviewChange = onMarginPreviewChange
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    InsetHairline(startIndent = 0.dp)
    Spacer(Modifier.height(12.dp))
    ReaderCornerLayoutSettings(
        topLeft = readerTopLeftContent,
        topRight = readerTopRightContent,
        bottomLeft = readerBottomLeftContent,
        bottomRight = readerBottomRightContent,
        forceSolidMenus = eInkModeEnabled,
        onContentChange = onReaderCornerContentChange
    )
}

@Composable
private fun ControlsSettingsPage(
    screenSleepTimeoutSeconds: Int,
    onScreenSleepTimeoutChange: (Int) -> Unit,
    volumeKeyUpAction: ReaderVolumeKeyAction,
    volumeKeyDownAction: ReaderVolumeKeyAction,
    onVolumeKeyActionsChange: (ReaderVolumeKeyAction, ReaderVolumeKeyAction) -> Unit,
    bookmarkRemarkPromptEnabled: Boolean,
    onBookmarkRemarkPromptEnabledChange: (Boolean) -> Unit,
    onResetSettings: () -> Unit
) {
    AdvancedSettingsSection(
        title = stringResource(R.string.reader_settings_reader_controls),
        summary = stringResource(R.string.reader_settings_reader_controls_summary)
    ) {
        if (ReaderCustomization.enabled) {
            ReaderTapZoneCustomizationEntry()
            Spacer(Modifier.height(12.dp))
            InsetHairline(startIndent = 0.dp)
        }
        ScreenSleepTimeoutSetting(
            selectedSeconds = screenSleepTimeoutSeconds,
            forceSolidMenu = false,
            onSelected = onScreenSleepTimeoutChange
        )
        Spacer(Modifier.height(12.dp))
        InsetHairline(startIndent = 0.dp)
        Spacer(Modifier.height(12.dp))
        VolumeKeyActionsSetting(
            upAction = volumeKeyUpAction,
            downAction = volumeKeyDownAction,
            forceSolidMenu = false,
            onSelected = onVolumeKeyActionsChange
        )
        Spacer(Modifier.height(12.dp))
        InsetHairline(startIndent = 0.dp)
        Spacer(Modifier.height(12.dp))
        AdvancedToggleRow(
            title = stringResource(R.string.bookmark_remark_prompt_setting),
            hint = stringResource(R.string.bookmark_remark_prompt_setting_hint),
            checked = bookmarkRemarkPromptEnabled,
            onCheckedChange = onBookmarkRemarkPromptEnabledChange
        )
    }
    Spacer(Modifier.height(16.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(AppRoundedCornerShape(24.dp))
            .background(LightBgGray)
            .pressClickable { onResetSettings() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.reset_reader_settings),
            color = AccentColor,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold
        )
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun AdvancedSettingsSection(
    title: String,
    summary: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Text(title, fontSize = AppType.Subhead, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
        Spacer(Modifier.height(2.dp))
        Text(summary, fontSize = AppType.Caption, color = LightTextSecondary,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(14.dp))
        content()
    }
}

/**
 * 阅读设置面板的分区表面：纯白通底、无圆角卡片、无假玻璃。
 * 保留签名以兼容 PanelControls 等旧调用方。
 */
@Composable
internal fun Modifier.readerPanelSectionSurface(eInkModeEnabled: Boolean): Modifier =
    this.background(AppColors.CardBg)

internal enum class AdvancedSettingsPage(val labelRes: Int) {
    APPEARANCE(R.string.reader_settings_tab_appearance),
    TEXT(R.string.reader_settings_tab_text),
    PAGE(R.string.reader_settings_tab_page),
    CONTROLS(R.string.reader_settings_tab_controls)
}

internal fun advancedSettingsPages(
    eInkModeEnabled: Boolean,
    imageAdjustmentsEnabled: Boolean
): List<AdvancedSettingsPage> = AdvancedSettingsPage.entries.filter {
    it != AdvancedSettingsPage.APPEARANCE || !eInkModeEnabled || imageAdjustmentsEnabled
}

private val AdvanceTabContentPadding = 24.dp

@Composable
private fun MarginSettingSlider(
    control: ReaderMarginControl,
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    format: (Float) -> String,
    onChange: (Float) -> Unit,
    onPreview: (Float) -> Unit,
    activePreview: ReaderSliderPreview?,
    onActivePreviewChange: (ReaderSliderPreview?) -> Unit
) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    SettingSlider(
        label = label,
        value = value,
        range = range,
        step = step,
        format = format,
        onChange = { changed ->
            onActivePreviewChange(activePreview?.takeIf { it.key == control.name }?.copy(value = changed))
            onChange(changed)
        },
        onPreview = { changed ->
            val preview = activePreview?.takeIf { it.key == control.name }?.copy(value = changed)
                ?: bounds?.let { ReaderSliderPreview(control.name, it, changed, range, step) }
            onActivePreviewChange(preview)
            onPreview(changed)
        },
        sliderModifier = Modifier.onGloballyPositioned { bounds = it.boundsInRoot() },
        onInteractionChange = { active -> if (!active) onActivePreviewChange(null) }
    )
}

@Composable
private fun PreviewableSettingSlider(
    key: String,
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    format: (Float) -> String,
    onChange: (Float) -> Unit,
    onPreview: (Float) -> Unit,
    activePreview: ReaderSliderPreview?,
    onActivePreviewChange: (ReaderSliderPreview?) -> Unit
) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    SettingSlider(
        label = label,
        value = value,
        range = range,
        step = step,
        format = format,
        onChange = onChange,
        onPreview = { changed ->
            val preview = activePreview?.takeIf { it.key == key }?.copy(value = changed)
                ?: bounds?.let { ReaderSliderPreview(key, it, changed, range, step) }
            onActivePreviewChange(preview)
            onPreview(changed)
        },
        sliderModifier = Modifier.onGloballyPositioned { bounds = it.boundsInRoot() },
        onInteractionChange = { active -> if (!active) onActivePreviewChange(null) }
    )
}

// ---------------------------------------------------------------------------------------------
// Shared setting controls
// ---------------------------------------------------------------------------------------------

@Composable
private fun ImageAdjustmentEntry(enabled: Boolean, onClick: () -> Unit) {
    SheetActionRow(
        title = stringResource(R.string.reader_image_adjustment),
        subtitle = stringResource(
            if (enabled) R.string.reader_image_adjustment_hint else R.string.reader_image_adjustment_unavailable
        ),
        enabled = enabled,
        onClick = onClick,
        trailing = {
            ControlIcon(AppIcons.CaretRight, contentDescription = null, tint = LightTextSecondary,
                modifier = Modifier.size(18.dp))
        }
    )
}

@Composable
internal fun ReaderStatusBarToggle(onCheckedChange: (Boolean) -> Unit) {
    AdvancedToggleRow(
        title = stringResource(R.string.reader_show_status_bar),
        hint = stringResource(R.string.reader_show_status_bar_hint),
        checked = LocalReaderStatusBarVisible.current,
        onCheckedChange = onCheckedChange
    )
}

@Composable
private fun AdvancedToggleRow(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = AppType.BodySmall, color = AppColors.TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(hint, fontSize = AppType.Caption, color = LightTextSecondary)
        }
        Spacer(Modifier.width(10.dp))
        MochiSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Inline popup selector used by every advanced row (44dp hit target, pure white menu). */
@Composable
private fun SettingOptionRow(
    label: String,
    selectedLabel: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    forceSolidMenu: Boolean = false,
    leadingTitle: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingTitle) {
            Text(label, fontSize = AppType.Footnote, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
        }
        AppDropdownMenu(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            width = 220.dp,
            anchor = {
                Box(
                    modifier = Modifier
                        .width(158.dp)
                        .heightIn(min = 44.dp)
                        .clip(AppRoundedCornerShape(14.dp))
                        .background(LightBgGray)
                        .pressClickable(onClickLabel = label) { expanded = true }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = selectedLabel,
                        fontSize = AppType.Footnote,
                        color = AppColors.TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(end = 16.dp)
                    )
                    ControlIcon(
                        imageVector = AppIcons.CaretDown,
                        contentDescription = null,
                        tint = LightTextSecondary,
                        modifier = Modifier.align(Alignment.CenterEnd).size(16.dp)
                    )
                }
            }
        ) {
            options.forEach { (key, optionLabel) ->
                AppDropdownMenuItem(
                    selected = key == selectedKey,
                    text = {
                        Text(
                            text = optionLabel,
                            fontSize = AppType.Footnote,
                            color = if (key == selectedKey) AccentColor else AppColors.TextPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(key)
                    }
                )
            }
        }
    }
}

@Composable
private fun ReaderCornerLayoutSettings(
    topLeft: ReaderCornerContent,
    topRight: ReaderCornerContent,
    bottomLeft: ReaderCornerContent,
    bottomRight: ReaderCornerContent,
    forceSolidMenus: Boolean,
    onContentChange: (ReaderPageCorner, ReaderCornerContent) -> Unit
) {
    Text(stringResource(R.string.reader_page_layout), fontSize = AppType.Subhead,
        fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
    Spacer(Modifier.height(2.dp))
    Text(stringResource(R.string.reader_page_layout_hint), fontSize = AppType.Caption, color = LightTextSecondary)
    Spacer(Modifier.height(8.dp))
    ReaderCornerSelectionRow(
        label = stringResource(R.string.reader_corner_top_left),
        selected = topLeft,
        forceSolidMenu = forceSolidMenus,
        onSelected = { onContentChange(ReaderPageCorner.TOP_LEFT, it) }
    )
    ReaderCornerSelectionRow(
        label = stringResource(R.string.reader_corner_top_right),
        selected = topRight,
        forceSolidMenu = forceSolidMenus,
        onSelected = { onContentChange(ReaderPageCorner.TOP_RIGHT, it) }
    )
    ReaderCornerSelectionRow(
        label = stringResource(R.string.reader_corner_bottom_left),
        selected = bottomLeft,
        forceSolidMenu = forceSolidMenus,
        onSelected = { onContentChange(ReaderPageCorner.BOTTOM_LEFT, it) }
    )
    ReaderCornerSelectionRow(
        label = stringResource(R.string.reader_corner_bottom_right),
        selected = bottomRight,
        forceSolidMenu = forceSolidMenus,
        onSelected = { onContentChange(ReaderPageCorner.BOTTOM_RIGHT, it) }
    )
}

@Composable
private fun ReaderCornerSelectionRow(
    label: String,
    selected: ReaderCornerContent,
    forceSolidMenu: Boolean,
    onSelected: (ReaderCornerContent) -> Unit
) {
    SettingOptionRow(
        label = label,
        selectedLabel = readerCornerContentLabel(selected),
        options = ReaderCornerContent.entries.map { it.name to readerCornerContentLabel(it) },
        selectedKey = selected.name,
        onSelect = { key -> ReaderCornerContent.entries.firstOrNull { it.name == key }?.let(onSelected) },
        forceSolidMenu = forceSolidMenu
    )
}

@Composable
private fun TextAlignmentSetting(
    selected: ReaderTextAlignment,
    forceSolidMenu: Boolean,
    onSelected: (ReaderTextAlignment) -> Unit
) {
    SettingOptionRow(
        label = stringResource(R.string.label_text_alignment),
        selectedLabel = readerTextAlignmentLabel(selected),
        options = ReaderTextAlignment.entries.map { it.name to readerTextAlignmentLabel(it) },
        selectedKey = selected.name,
        onSelect = { key -> ReaderTextAlignment.entries.firstOrNull { it.name == key }?.let(onSelected) },
        forceSolidMenu = forceSolidMenu
    )
}

@Composable
private fun ReaderTapZoneCustomizationEntry() {
    val context = LocalContext.current
    SheetActionRow(
        title = stringResource(R.string.reader_custom_taps_title),
        subtitle = stringResource(R.string.reader_custom_taps_hint),
        onClick = {
            context.startActivity(ReaderCustomization.intent(context, category = ReaderCustomization.CATEGORY_TAPS))
        },
        trailing = {
            ControlIcon(AppIcons.CaretRight, contentDescription = null, tint = LightTextSecondary,
                modifier = Modifier.size(18.dp))
        }
    )
}

@Composable
private fun VolumeKeyActionsSetting(
    upAction: ReaderVolumeKeyAction,
    downAction: ReaderVolumeKeyAction,
    forceSolidMenu: Boolean,
    onSelected: (ReaderVolumeKeyAction, ReaderVolumeKeyAction) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        SettingOptionRow(
            label = stringResource(R.string.volume_key_up),
            selectedLabel = readerVolumeKeyActionLabel(upAction),
            options = ReaderVolumeKeyAction.entries.map { it.name to readerVolumeKeyActionLabel(it) },
            selectedKey = upAction.name,
            onSelect = { key -> ReaderVolumeKeyAction.entries.firstOrNull { it.name == key }?.let { onSelected(it, downAction) } },
            forceSolidMenu = forceSolidMenu
        )
        Spacer(Modifier.height(8.dp))
        SettingOptionRow(
            label = stringResource(R.string.volume_key_down),
            selectedLabel = readerVolumeKeyActionLabel(downAction),
            options = ReaderVolumeKeyAction.entries.map { it.name to readerVolumeKeyActionLabel(it) },
            selectedKey = downAction.name,
            onSelect = { key -> ReaderVolumeKeyAction.entries.firstOrNull { it.name == key }?.let { onSelected(upAction, it) } },
            forceSolidMenu = forceSolidMenu
        )
    }
}

@Composable
private fun readerVolumeKeyActionLabel(action: ReaderVolumeKeyAction): String = stringResource(
    when (action) {
        ReaderVolumeKeyAction.SYSTEM_VOLUME -> R.string.volume_action_system
        ReaderVolumeKeyAction.PREVIOUS_PAGE -> R.string.volume_action_previous_page
        ReaderVolumeKeyAction.NEXT_PAGE -> R.string.volume_action_next_page
        ReaderVolumeKeyAction.BRIGHTNESS_DOWN -> R.string.volume_action_brightness_down
        ReaderVolumeKeyAction.BRIGHTNESS_UP -> R.string.volume_action_brightness_up
        ReaderVolumeKeyAction.FONT_SIZE_DOWN -> R.string.volume_action_font_size_down
        ReaderVolumeKeyAction.FONT_SIZE_UP -> R.string.volume_action_font_size_up
        ReaderVolumeKeyAction.TOGGLE_BOOKMARK -> R.string.volume_action_toggle_bookmark
        ReaderVolumeKeyAction.TOGGLE_TTS_SESSION -> R.string.volume_action_toggle_tts_session
        ReaderVolumeKeyAction.TOGGLE_TTS_PLAY_PAUSE -> R.string.volume_action_toggle_tts_play_pause
    }
)

@Composable
private fun ScreenSleepTimeoutSetting(
    selectedSeconds: Int,
    forceSolidMenu: Boolean,
    onSelected: (Int) -> Unit
) {
    val options = DataStoreManager.SCREEN_SLEEP_TIMEOUT_SECONDS_OPTIONS
    Column(Modifier.fillMaxWidth()) {
        SettingOptionRow(
            label = stringResource(R.string.screen_sleep_timeout),
            selectedLabel = screenSleepTimeoutLabel(selectedSeconds),
            options = options.map { it.toString() to screenSleepTimeoutLabel(it) },
            selectedKey = selectedSeconds.toString(),
            onSelect = { key -> key.toIntOrNull()?.let(onSelected) },
            forceSolidMenu = forceSolidMenu
        )
        Text(
            stringResource(R.string.screen_sleep_timeout_hint),
            fontSize = AppType.Caption2,
            color = LightTextSecondary,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun screenSleepTimeoutLabel(seconds: Int): String = when {
    seconds == DataStoreManager.SCREEN_SLEEP_TIMEOUT_FOLLOW_SYSTEM ->
        stringResource(R.string.screen_sleep_timeout_follow_system)
    seconds < 60 -> stringResource(R.string.time_seconds, seconds)
    else -> stringResource(R.string.time_minutes, seconds / 60)
}

@Composable
private fun readerTextAlignmentLabel(alignment: ReaderTextAlignment): String = stringResource(
    when (alignment) {
        ReaderTextAlignment.NATURAL -> R.string.text_alignment_natural
        ReaderTextAlignment.LEFT -> R.string.text_alignment_left
        ReaderTextAlignment.CENTER -> R.string.text_alignment_center
        ReaderTextAlignment.RIGHT -> R.string.text_alignment_right
        ReaderTextAlignment.JUSTIFY -> R.string.text_alignment_justify
    }
)

@Composable
private fun readerCornerContentLabel(content: ReaderCornerContent): String = stringResource(
    when (content) {
        ReaderCornerContent.NONE -> R.string.reader_corner_content_none
        ReaderCornerContent.CHAPTER_INFO -> R.string.reader_corner_content_chapter
        ReaderCornerContent.BOOK_PROGRESS -> R.string.reader_corner_content_book_progress
        ReaderCornerContent.CHAPTER_PROGRESS -> R.string.reader_corner_content_chapter_progress
        ReaderCornerContent.PAGE_NUMBER -> R.string.reader_corner_content_page_number
        ReaderCornerContent.GLOBAL_PAGE_NUMBER -> R.string.reader_corner_content_global_page_number
        ReaderCornerContent.BATTERY -> R.string.reader_corner_content_battery
        ReaderCornerContent.TIME -> R.string.reader_corner_content_time
        ReaderCornerContent.TIME_BATTERY -> R.string.reader_corner_content_time_battery
        ReaderCornerContent.PAGE_NUMBER_BOOK_PROGRESS -> R.string.reader_corner_content_page_number_book_progress
        ReaderCornerContent.GLOBAL_PAGE_NUMBER_BOOK_PROGRESS -> R.string.reader_corner_content_global_page_number_book_progress
        ReaderCornerContent.CHAPTER_INFO_PAGE_NUMBER -> R.string.reader_corner_content_chapter_page_number
        ReaderCornerContent.CHAPTER_INFO_BOOK_PROGRESS -> R.string.reader_corner_content_chapter_book_progress
    }
)

private fun buildPreviewParagraphs(text: String): List<String> {
    val lines = text.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
    if (lines.size >= 2) return lines.take(3)
    val compact = lines.firstOrNull().orEmpty()
    if (compact.isBlank()) return listOf(text)
    val chunkSize = (compact.length / 3).coerceIn(24, 48)
    return compact.chunked(chunkSize).take(3)
}

@Composable
private fun VerticalAdvancedPreview(
    text: String,
    fontSizeSp: Float,
    textColor: Color,
    typeface: android.graphics.Typeface,
    lineHeight: Float,
    letterSpacingDp: Float,
    paragraphSpacingDp: Float,
    firstLineIndentCharacters: Float,
    marginLeft: Dp,
    marginTop: Dp,
    marginRight: Dp,
    marginBottom: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val previewView = remember(context) {
        app.shufang.reader.ui.reader.engine.PageContentView(context).apply {
            setReaderBackground(android.graphics.Color.TRANSPARENT, null)
        }
    }
    var previewSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }

    val fontSizePx = fontSizeSp * density.density
    val letterSpacingPx = with(density) { letterSpacingDp.dp.toPx() }
    val paragraphSpacingPx = with(density) { paragraphSpacingDp.dp.toPx() }
    val marginLeftPx = with(density) { marginLeft.toPx() }
    val marginTopPx = with(density) { marginTop.toPx() }
    val marginRightPx = with(density) { marginRight.toPx() }
    val marginBottomPx = with(density) { marginBottom.toPx() }
    val lineSpacingExtraPx = with(density) { 2.5.dp.toPx() }
    val textColorArgb = textColor.toArgb()

    LaunchedEffect(
        previewView, previewSize, text, fontSizePx, textColorArgb, typeface, lineHeight,
        letterSpacingPx, paragraphSpacingPx, firstLineIndentCharacters, marginLeftPx,
        marginTopPx, marginRightPx, marginBottomPx
    ) {
        if (previewSize.width <= 0 || previewSize.height <= 0) return@LaunchedEffect
        val formatted = app.shufang.reader.ui.reader.engine.ReaderParagraphFormatter.applyFirstLineIndent(
            text = text,
            indentCharacters = firstLineIndentCharacters,
            textSizePx = fontSizePx,
            paragraphSpacingPx = paragraphSpacingPx,
            skipFirstNonEmptyParagraph = false
        )
        val contentWidth = (previewSize.width - marginLeftPx - marginRightPx).toInt().coerceAtLeast(1)
        val contentHeight = (previewSize.height - marginTopPx - marginBottomPx).toInt().coerceAtLeast(1)
        val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = fontSizePx
            color = textColorArgb
            this.typeface = typeface
            this.density = density.density
            isSubpixelText = true
        }
        val page = app.shufang.reader.ui.reader.engine.VerticalTextLayouter.layout(
            text = formatted,
            paint = paint,
            width = contentWidth,
            height = contentHeight,
            lineSpacingExtra = lineSpacingExtraPx,
            lineSpacingMultiplier = lineHeight,
            letterSpacing = letterSpacingPx
        ).firstOrNull()
        previewView.configure(
            fontSizePx = fontSizePx,
            textColor = textColorArgb,
            lineHeightMult = lineHeight,
            lineSpacingExtraPx = lineSpacingExtraPx,
            letterSpacingPx = letterSpacingPx,
            typeface = typeface,
            marginLeftPx = marginLeftPx,
            marginTopPx = marginTopPx,
            marginRightPx = marginRightPx,
            marginBottomPx = marginBottomPx,
            writingMode = ReaderWritingMode.VERTICAL_RL
        )
        if (page == null) {
            previewView.setPageContent("", 0, 0)
        } else {
            previewView.setPageContent(
                fullText = formatted,
                startChar = page.startOffset,
                endChar = page.endOffset,
                verticalGeometry = page.geometry
            )
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier.onSizeChanged { previewSize = it })
}

// ---------------------------------------------------------------------------------------------
// Background selector (advanced appearance page)
// ---------------------------------------------------------------------------------------------

@Composable
private fun ReaderBackgroundSelector(
    currentSelection: String,
    customBackgrounds: List<ReaderBackgroundPreset>,
    editingDark: Boolean,
    onSelect: (String) -> Unit,
    onAddColor: (Int, String) -> Unit,
    onAddImage: (Uri, String) -> Unit,
    onDelete: (String) -> Unit,
    horizontalPadding: Dp = 24.dp,
    edgeBleed: Dp = 0.dp
) {
    var showCustomizer by remember { mutableStateOf(false) }
    var pendingImageName by remember { mutableStateOf("") }
    var deleteArmedId by remember { mutableStateOf<String?>(null) }
    val fallbackBackgroundGray = LightBgGray
    val photoPicker = rememberLauncherForActivityResult(contract = ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAddImage(uri, pendingImageName)
        pendingImageName = ""
    }
    LaunchedEffect(currentSelection, customBackgrounds) {
        val armedId = deleteArmedId
        if (armedId != null && (currentSelection != "custom:$armedId" || customBackgrounds.none { it.id == armedId })) {
            deleteArmedId = null
        }
    }

    Row(
        modifier = Modifier
            .horizontalBleed(edgeBleed)
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = horizontalPadding + edgeBleed),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        readerPresetBackgroundSelections.forEach { selection ->
            BackgroundPresetItem(
                label = stringResource(
                    when (selection) {
                        "night" -> R.string.theme_night
                        "sepia" -> R.string.theme_sepia
                        "green" -> R.string.theme_green
                        else -> R.string.theme_day
                    }
                ),
                isSelected = currentSelection == selection,
                onClick = { deleteArmedId = null; onSelect(selection) }
            ) {
                Box(Modifier.fillMaxSize().background(Color(readerPresetBackgroundColor(selection, editingDark))))
            }
        }
        customBackgrounds.forEachIndexed { index, preset ->
            val isSelected = currentSelection == preset.selectionKey
            val isDeleteArmed = deleteArmedId == preset.id
            BackgroundPresetItem(
                label = preset.displayName(stringResource(R.string.custom_background_numbered_name, index + 1)),
                isSelected = isSelected,
                onClick = {
                    if (isDeleteArmed) {
                        onDelete(preset.id)
                        deleteArmedId = null
                    } else {
                        deleteArmedId = null
                        onSelect(preset.selectionKey)
                    }
                },
                onLongPress = { if (isSelected) deleteArmedId = preset.id }
            ) {
                when (preset.type) {
                    ReaderBackgroundType.COLOR -> {
                        val color = remember(preset.value, editingDark) {
                            runCatching {
                                android.graphics.Color.parseColor(preset.value).let {
                                    Color(if (editingDark) darkenReaderSolidColor(it) else it)
                                }
                            }.getOrDefault(fallbackBackgroundGray)
                        }
                        Box(Modifier.fillMaxSize().background(color))
                    }
                    ReaderBackgroundType.IMAGE -> {
                        AsyncImage(
                            model = File(preset.value),
                            contentDescription = stringResource(R.string.background_custom),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
                if (isDeleteArmed) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)),
                        contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Trash, contentDescription = stringResource(R.string.delete_custom_background),
                            tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
        BackgroundPresetItem(
            label = stringResource(R.string.background_add),
            isSelected = false,
            onClick = { deleteArmedId = null; showCustomizer = true }
        ) {
            Box(Modifier.fillMaxSize().background(LightBgGray), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Plus, contentDescription = stringResource(R.string.background_add),
                    tint = LightTextSecondary, modifier = Modifier.size(24.dp))
            }
        }
    }

    if (showCustomizer) {
        CustomBackgroundDialog(
            onAddColor = onAddColor,
            onPickPhoto = {
                pendingImageName = it
                showCustomizer = false
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onDismiss = { showCustomizer = false }
        )
    }
}

@Composable
private fun BackgroundPresetItem(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    Column(Modifier.width(58.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .then(if (isSelected) Modifier.border(2.dp, AccentColor, CircleShape) else Modifier)
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .border(0.5.dp, LightDivider, CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { latestOnClick() },
                            onLongPress = { latestOnLongPress?.invoke() }
                        )
                    }
            ) {
                content()
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            fontSize = AppType.Caption2,
            color = if (isSelected) AppColors.TextPrimary else LightTextSecondary,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CustomBackgroundDialog(
    onAddColor: (Int, String) -> Unit,
    onPickPhoto: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var hue by remember { mutableFloatStateOf(35f) }
    var saturation by remember { mutableFloatStateOf(12f) }
    var lightness by remember { mutableFloatStateOf(96f) }
    val previewColorInt = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation / 100f, lightness / 100f))
    var name by remember { mutableStateOf("") }
    val addColorLabel = stringResource(R.string.background_add_color)
    val actions = persistentListOf(
        MochiDialogAction(
            label = stringResource(R.string.cancel),
            role = MochiDialogActionRole.Cancel,
            onClick = onDismiss
        ),
        MochiDialogAction(
            label = addColorLabel,
            role = MochiDialogActionRole.Primary,
            onClick = { onAddColor(previewColorInt, name) }
        )
    )

    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.custom_background_title),
        actions = actions
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(52.dp)
                .clip(CircleShape)
                .background(Color(previewColorInt))
                .border(0.5.dp, LightDivider, CircleShape)
        )
        Spacer(Modifier.height(12.dp))
        BackgroundColorSlider(stringResource(R.string.background_hue), hue, 0f..360f) { hue = it }
        Spacer(Modifier.height(8.dp))
        BackgroundColorSlider(stringResource(R.string.background_saturation), saturation, 0f..100f) { saturation = it }
        Spacer(Modifier.height(8.dp))
        BackgroundColorSlider(stringResource(R.string.background_lightness), lightness, 5f..100f) { lightness = it }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(AppRoundedCornerShape(12.dp))
                .background(LightBgGray)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = AppType.BodySmall),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    if (name.isEmpty()) {
                        Text(stringResource(R.string.background_name_hint), color = LightTextSecondary,
                            fontSize = AppType.BodySmall)
                    }
                    inner()
                }
            )
        }
        Spacer(Modifier.height(6.dp))
        MochiButton(
            onClick = { onPickPhoto(name) },
            style = MochiButtonStyle.Tonal,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 44.dp,
            contentPadding = PaddingValues(horizontal = 10.dp)
        ) {
            Text(stringResource(R.string.background_choose_photo), fontSize = AppType.BodySmall,
                fontWeight = FontWeight.Medium, color = AppColors.TextPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun BackgroundColorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = AppType.Footnote, color = LightTextSecondary)
            Spacer(Modifier.weight(1f))
            LumiMorphText(value.toInt().toString(), fontSize = AppType.Caption, color = LightTextSecondary)
        }
        Spacer(Modifier.height(3.dp))
        PillSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            step = 1f,
            onDragValueChange = onValueChange
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Segmented tags + margins enums
// ---------------------------------------------------------------------------------------------

private enum class ReaderMarginTarget { BODY, CORNER }

private enum class ReaderMarginControl {
    BODY_TOP, BODY_BOTTOM, BODY_LEFT, BODY_RIGHT,
    CORNER_TOP, CORNER_BOTTOM, CORNER_LEFT, CORNER_RIGHT
}

private data class ReaderSliderPreview(
    val key: String,
    val bounds: Rect,
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val step: Float
)

@Composable
private fun ReaderMarginTargetTag(
    selected: ReaderMarginTarget,
    onSelect: (ReaderMarginTarget) -> Unit,
    animate: Boolean = true
) {
    val options = listOf(
        ReaderMarginTarget.BODY to stringResource(R.string.label_margin_target_body),
        ReaderMarginTarget.CORNER to stringResource(R.string.label_margin_target_corner)
    )
    ReaderSettingsSegmentedTag(
        labels = options.map { it.second },
        selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0),
        onSelect = { onSelect(options[it].first) },
        animate = animate,
        modifier = Modifier.widthIn(max = 260.dp)
    )
}

/** Shared segmented tag used for reading target, theme mode and advanced-tab pager. */
@Composable
fun ReaderSettingsSegmentedTag(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    large: Boolean = false
) {
    if (labels.isEmpty()) return
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val labelFontSize = if (large) AppType.Subhead else AppType.Footnote
    val segmentHeight = if (large) 38.dp else 36.dp
    val segmentPadding = if (large) 22.dp else 16.dp
    val trackShape = if (large) CircleShape else AppRoundedCornerShape(14.dp)
    val segmentShape = if (large) CircleShape else AppRoundedCornerShape(11.dp)
    val labelStyle = TextStyle(fontSize = labelFontSize, fontWeight = FontWeight.Medium)
    val segmentWidths = labels.map { label ->
        with(density) {
            textMeasurer.measure(text = label, style = labelStyle, maxLines = 1)
                .size.width.toDp()
        } + segmentPadding * 2
    }
    val safeSelectedIndex = selectedIndex.coerceIn(0, labels.lastIndex)
    val selectedSegmentColor = if (LocalIsDarkTheme.current && !LocalEInkMode.current) {
        Color(0xFF1C1C1E)
    } else {
        LightCardBg
    }
    val indicatorTargetOffset = segmentWidths.take(safeSelectedIndex).fold(0.dp) { sum, width -> sum + width }
    val indicatorSpec = if (animate) {
        spring<Dp>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    } else {
        tween<Dp>(0)
    }
    val indicatorOffset by animateDpAsState(
        targetValue = indicatorTargetOffset,
        animationSpec = indicatorSpec,
        label = "marginTargetIndicatorOffset"
    )
    val indicatorWidth by animateDpAsState(
        targetValue = segmentWidths[safeSelectedIndex],
        animationSpec = indicatorSpec,
        label = "marginTargetIndicatorWidth"
    )
    Box(
        modifier = modifier
            .clip(trackShape)
            .background(LightBgGray)
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(indicatorWidth)
                .height(segmentHeight)
                .clip(segmentShape)
                .background(selectedSegmentColor)
        )
        Row {
            labels.forEachIndexed { index, label ->
                val isSelected = index == safeSelectedIndex
                Box(
                    modifier = Modifier
                        .width(segmentWidths[index])
                        .height(segmentHeight)
                        .clip(segmentShape)
                        .pressClickable(onClickLabel = label) { onSelect(index) }
                        .semantics { selected = isSelected },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = labelFontSize,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) AppColors.TextPrimary else LightTextSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Text colour setting
// ---------------------------------------------------------------------------------------------

@Composable
internal fun TextColorSetting(
    currentOverride: Int?,
    effectiveTextColor: Color,
    onColorChange: (Int?) -> Unit,
    edgeBleed: Dp = 0.dp
) {
    val presetColors = remember {
        listOf(0xFF202124.toInt(), 0xFF55565A.toInt(), 0xFF4A3728.toInt(), 0xFFF4F4F5.toInt())
    }
    var showCustomColorDialog by remember { mutableStateOf(false) }
    val isCustomColor = currentOverride != null && currentOverride !in presetColors

    Column(Modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.label_text_color), fontSize = AppType.BodySmall, color = AppColors.TextPrimary)
        Spacer(Modifier.weight(1f))
        Text(
            text = if (currentOverride == null) stringResource(R.string.text_color_auto)
            else String.format("#%06X", 0xFFFFFF and currentOverride),
            fontSize = AppType.Footnote,
            color = LightTextSecondary
        )
    }
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.horizontalBleed(edgeBleed).fillMaxWidth()
            .horizontalScroll(rememberScrollState()).padding(horizontal = edgeBleed),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextColorSwatch(
            color = Color.White,
            isSelected = currentOverride == null,
            contentDescription = stringResource(R.string.text_color_auto),
            onClick = { onColorChange(null) }
        ) {
            Text("A", color = Color.Black, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold)
        }
        presetColors.forEach { color ->
            TextColorSwatch(
                color = Color(color),
                isSelected = currentOverride == color,
                contentDescription = stringResource(R.string.label_text_color),
                onClick = { onColorChange(color) }
            )
        }
        TextColorSwatch(
            color = currentOverride?.takeIf { isCustomColor }?.let(::Color) ?: LightBgGray,
            isSelected = isCustomColor,
            contentDescription = stringResource(R.string.text_color_custom),
            onClick = { showCustomColorDialog = true }
        ) {
            if (!isCustomColor) {
                ControlIcon(imageVector = AppIcons.Plus, contentDescription = null,
                    tint = LightTextSecondary, modifier = Modifier.size(19.dp))
            }
        }
    }

    if (showCustomColorDialog) {
        TextColorDialog(
            initialColor = currentOverride ?: effectiveTextColor.toArgb(),
            onApply = {
                onColorChange(it)
                showCustomColorDialog = false
            },
            onDismiss = { showCustomColorDialog = false }
        )
    }
    }
}

@Composable
internal fun TextColorSwatch(
    color: Color,
    isSelected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .then(if (isSelected) Modifier.border(2.dp, AccentColor, CircleShape) else Modifier)
            .padding(4.dp)
            .clip(CircleShape)
            .background(color)
            .border(0.5.dp, LightDivider, CircleShape)
            .semantics {
                this.contentDescription = contentDescription
                selected = isSelected
            }
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun TextColorDialog(
    initialColor: Int,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val initialHsv = remember(initialColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialColor, it) }
    }
    var hue by remember(initialColor) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialColor) { mutableFloatStateOf(initialHsv[1] * 100f) }
    var lightness by remember(initialColor) { mutableFloatStateOf(initialHsv[2] * 100f) }
    val previewColor = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation / 100f, lightness / 100f))
    val previewLabelColor = if (ColorUtils.calculateLuminance(previewColor) < 0.45) Color.White else Color.Black
    val actions = persistentListOf(
        MochiDialogAction(
            label = stringResource(R.string.cancel),
            role = MochiDialogActionRole.Cancel,
            onClick = onDismiss
        ),
        MochiDialogAction(
            label = stringResource(R.string.apply_text_color),
            role = MochiDialogActionRole.Primary,
            onClick = { onApply(previewColor) }
        )
    )

    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.text_color_custom),
        actions = actions
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 4.dp)
                .size(56.dp)
                .clip(CircleShape)
                .background(Color(previewColor))
                .border(0.5.dp, LightDivider, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("Aa", color = previewLabelColor, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        BackgroundColorSlider(stringResource(R.string.background_hue), hue, 0f..360f) { hue = it }
        Spacer(Modifier.height(8.dp))
        BackgroundColorSlider(stringResource(R.string.background_saturation), saturation, 0f..100f) { saturation = it }
        Spacer(Modifier.height(8.dp))
        BackgroundColorSlider(stringResource(R.string.background_lightness), lightness, 5f..100f) { lightness = it }
    }
}

// ---------------------------------------------------------------------------------------------
// Sliders
// ---------------------------------------------------------------------------------------------

@Composable
internal fun SettingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    format: (Float) -> String,
    onChange: (Float) -> Unit,
    onPreview: ((Float) -> Unit)? = null,
    sliderActiveColor: Color = AppColors.ControlActive,
    sliderInactiveColor: Color = AppColors.BgGray,
    forceNonGlass: Boolean = false,
    sliderModifier: Modifier = Modifier,
    onInteractionChange: ((Boolean) -> Unit)? = null
) {
    var sliderValue by remember(value) { mutableFloatStateOf(value) }
    var showInputDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = AppType.BodySmall, color = AppColors.TextPrimary)
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .widthIn(min = 44.dp)
                .pressClickable { showInputDialog = true },
            contentAlignment = Alignment.CenterEnd
        ) {
            LumiMorphText(
                text = format(sliderValue),
                fontSize = AppType.BodySmall,
                color = AppColors.TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
    AaPanelSlider(
        value = sliderValue,
        onValueChange = { sliderValue = it; onChange(it) },
        valueRange = range,
        step = step,
        onDragValueChange = { sliderValue = it; onPreview?.invoke(it) },
        onInteractionChange = onInteractionChange,
        activeTrackColor = sliderActiveColor,
        inactiveTrackColor = sliderInactiveColor,
        modifier = sliderModifier
    )

    if (showInputDialog) {
        SliderValueInputDialog(
            label = label,
            value = sliderValue,
            range = range,
            step = step,
            format = format,
            onConfirm = { newVal ->
                sliderValue = newVal
                onChange(newVal)
            },
            onDismiss = { showInputDialog = false }
        )
    }
    }
}

// ---------------------------------------------------------------------------------------------
// Font selector
// ---------------------------------------------------------------------------------------------

private sealed interface FontSelectorItem {
    data class Fixed(val key: String, val staticLabel: String, val family: FontFamily) : FontSelectorItem
    data class Custom(val preset: CustomFontPreset, val index: Int) : FontSelectorItem
    data object AddButton : FontSelectorItem
}

@Composable
private fun FontSelector(
    currentFont: String,
    onFontChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    customFontPath: String? = null,
    customFonts: List<CustomFontPreset> = emptyList(),
    onImportFont: (Uri, String) -> Unit = { _, _ -> },
    onDeleteCustomFont: (String) -> Unit = {},
    usePublisherFontLabel: Boolean = false,
    downloadingKey: String? = null,
    fontDownloadFailed: Boolean = false
) {
    val context = LocalContext.current
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingImportName by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            pendingImportName = app.shufang.reader.util.CustomFontImporter.displayNameFromUri(context, uri)
        }
    }
    var deleteArmedId by remember { mutableStateOf<String?>(null) }

    val sysLabel = stringResource(if (usePublisherFontLabel) R.string.font_publisher else R.string.font_system)
    val serifLabel = stringResource(R.string.font_serif)
    val fangLabel = stringResource(R.string.font_fangsong)
    val kaiLabel = stringResource(R.string.font_kaiti)
    val addLabel = stringResource(R.string.font_import)
    val downloadingLabel = stringResource(R.string.font_downloading)
    val failedLabel = stringResource(R.string.font_download_failed)
    val fangSongFamilyValue = fangSongFamily()
    val serifFamily = rememberReaderSerifFontFamily()

    val items = buildList {
        add(FontSelectorItem.Fixed("system", sysLabel, FontFamily.Default))
        add(FontSelectorItem.Fixed("serif", serifLabel, serifFamily))
        add(FontSelectorItem.Fixed("fangsong", fangLabel, fangSongFamilyValue))
        add(FontSelectorItem.Fixed("kaiti", kaiLabel, KaiTi))
        customFonts.forEachIndexed { i, p -> add(FontSelectorItem.Custom(p, i)) }
        add(FontSelectorItem.AddButton)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(4).forEach { rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { item ->
                    when (item) {
                        is FontSelectorItem.Fixed -> {
                            val isFangSong = item.key == "fangsong"
                            val label = when {
                                isFangSong && downloadingKey == "fangsong" -> downloadingLabel
                                isFangSong && fontDownloadFailed -> failedLabel
                                else -> item.staticLabel
                            }
                            FontButton(
                                label = label,
                                isSelected = currentFont == item.key,
                                onClick = { onFontChange(item.key) },
                                fontFamily = item.family,
                                enabled = !(isFangSong && downloadingKey == "fangsong"),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        is FontSelectorItem.Custom -> {
                            val preset = item.preset
                            val fontFamily = rememberCustomReaderFontFamily(preset.fontTypeKey, preset.path)
                            val isSelected = currentFont == preset.fontTypeKey
                            val isDeleteArmed = deleteArmedId == preset.id
                            val latestDeleteArmed by rememberUpdatedState(isDeleteArmed)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .clip(AppRoundedCornerShape(14.dp))
                                    .background(
                                        if (isSelected) AccentColor.copy(alpha = 0.12f) else LightBgGray
                                    )
                                    .pointerInput(preset.id, isDeleteArmed) {
                                        detectTapGestures(
                                            onTap = {
                                                if (latestDeleteArmed) {
                                                    onDeleteCustomFont(preset.id)
                                                    deleteArmedId = null
                                                } else {
                                                    deleteArmedId = null
                                                    onFontChange(preset.fontTypeKey)
                                                }
                                            },
                                            onLongPress = { deleteArmedId = preset.id }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                val label = preset.displayName(stringResource(R.string.custom_font_numbered_name, item.index + 1))
                                Text(
                                    label,
                                    fontSize = if (label.codePointCount(0, label.length) > 4) 12.sp else 13.sp,
                                    fontFamily = fontFamily,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isSelected) AccentColor else AppColors.TextPrimary
                                )
                                if (isDeleteArmed) {
                                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.48f)),
                                        contentAlignment = Alignment.Center) {
                                        Icon(AppIcons.Trash, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                        FontSelectorItem.AddButton -> Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .clip(AppRoundedCornerShape(14.dp))
                                .background(LightBgGray)
                                .pressClickable(onClickLabel = addLabel) {
                                    deleteArmedId = null
                                    launcher.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream"))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(AppIcons.Plus, addLabel, tint = LightTextSecondary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }

    pendingImportUri?.let { uri ->
        FontImportNameDialog(
            initialName = pendingImportName,
            onConfirm = { name ->
                onImportFont(uri, name)
                pendingImportUri = null
            },
            onDismiss = { pendingImportUri = null }
        )
    }
}

@Composable
private fun FontImportNameDialog(
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    var name by remember(initialName) { mutableStateOf(initialName) }
    val normalized = name.trim()
    val count = normalized.codePointCount(0, normalized.length)
    val confirm = {
        if (normalized.isNotEmpty()) {
            val end = normalized.offsetByCodePoints(0, count.coerceAtMost(12))
            onConfirm(normalized.substring(0, end))
        }
    }
    val actions = persistentListOf(
        MochiDialogAction(
            label = stringResource(R.string.cancel),
            role = MochiDialogActionRole.Cancel,
            onClick = onDismiss
        ),
        MochiDialogAction(
            label = stringResource(R.string.confirm),
            role = MochiDialogActionRole.Primary,
            enabled = normalized.isNotEmpty(),
            onClick = { confirm() }
        )
    )
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.font_import_name_title),
        message = stringResource(R.string.font_import_name_count, count.coerceAtMost(12)),
        actions = actions
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(AppRoundedCornerShape(14.dp))
                .background(LightBgGray)
                .border(0.5.dp, LightDivider, AppRoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = name,
                onValueChange = { value ->
                    val trimmed = value.trimStart()
                    val end = trimmed.offsetByCodePoints(0, trimmed.codePointCount(0, trimmed.length).coerceAtMost(12))
                    name = trimmed.substring(0, end)
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                singleLine = true,
                textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = AppType.Body),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
                decorationBox = { inner ->
                    if (name.isEmpty()) {
                        Text(stringResource(R.string.font_import_name_hint), color = LightTextSecondary,
                            fontSize = AppType.Body)
                    }
                    inner()
                }
            )
        }
    }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

@Composable
internal fun FontButton(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    fontFamily: FontFamily = FontFamily.Default,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(AppRoundedCornerShape(14.dp))
            .background(if (isSelected) AccentColor.copy(alpha = 0.12f) else LightBgGray)
            .pressClickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontSize = AppType.BodySmall,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            fontFamily = fontFamily,
            color = if (isSelected) AccentColor else AppColors.TextPrimary
        )
    }
}
