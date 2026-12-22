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
    "UnusedPrivateMember"
)

package app.shufang.reader.ui.reader

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.domain.model.CustomFontPreset
import app.shufang.reader.domain.model.HighlightRule
import app.shufang.reader.highlight.HighlightRuleMatcher
import app.shufang.reader.highlight.HighlightRuleScanState
import app.shufang.reader.ui.components.AppDropdownMenu
import app.shufang.reader.ui.components.AppDropdownMenuItem
import app.shufang.reader.ui.components.ConfigurableBottomSheetBackHandler
import app.shufang.reader.ui.components.PillSlider
import app.shufang.reader.ui.components.adaptiveSheetFrame
import app.shufang.reader.ui.components.animateBottomSheetIn
import app.shufang.reader.ui.components.animateBottomSheetOut
import app.shufang.reader.ui.components.horizontalBleed
import app.shufang.reader.ui.components.materialBottomSheetMotion
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.reader.engine.readerFileFont
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppType
import ui.feice.mochi.basic.MochiProgressBar
import app.shufang.reader.ui.theme.KaiTi
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.LocalUseMaterial3Theme
import app.shufang.reader.ui.theme.fangSongFamily
import app.shufang.reader.ui.theme.resolveAppFontFamily
import com.kyant.backdrop.Backdrop
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSwitch

private val HighlightRuleDanger: Color
    @Composable get() = if (LocalEInkMode.current) {
        Color.Black
    } else if (LocalUseMaterial3Theme.current) {
        androidx.compose.material3.MaterialTheme.colorScheme.error.copy(alpha = 0.84f)
    } else if (LocalIsDarkTheme.current) {
        Color(0xFFE07871)
    } else {
        Color(0xFFD45F58)
    }

@Composable
internal fun rememberHighlightRulesSheetState(): HighlightRulesSheetState {
    val listState = rememberLazyListState()
    return remember(listState) { HighlightRulesSheetState(listState) }
}

internal class HighlightRulesSheetState(val listState: LazyListState) {
    private data class PendingMove(
        val ruleId: String,
        val ruleIndex: Int,
        val listIndex: Int,
        val scrollOffset: Int
    )

    private var pendingMove: PendingMove? = null

    fun recordMove(ruleId: String, ruleIndex: Int) {
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == ruleId }
        pendingMove = item?.let { PendingMove(ruleId, ruleIndex, it.index, -it.offset) }
    }

    fun restoreMovedRulePosition(rules: List<HighlightRule>) {
        val move = pendingMove ?: return
        val newIndex = rules.indexOfFirst { it.id == move.ruleId }
        if (newIndex == move.ruleIndex) return
        pendingMove = null
        if (newIndex >= 0) {
            listState.requestScrollToItem(move.listIndex + newIndex - move.ruleIndex, move.scrollOffset)
        }
    }
}

/**
 * Highlight rules inside the reader rule sheet: pure-white list, left-indented 0.5dp hairlines,
 * 44dp circular row actions. The editor is presented by the sheet host in place of the sheet.
 */
@Composable
internal fun HighlightRulesPane(
    rules: List<HighlightRule>,
    materializeNotes: Boolean,
    scanState: HighlightRuleScanState,
    onMaterializeChange: (Boolean) -> Unit,
    onAddRule: () -> Unit,
    onEditRule: (HighlightRule) -> Unit,
    onDuplicateRule: (HighlightRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onRuleEnabledChange: (String, Boolean) -> Unit,
    onMoveRule: (String, Int) -> Unit,
    onCancelScan: () -> Unit,
    onRebuild: () -> Unit,
    modifier: Modifier = Modifier,
    state: HighlightRulesSheetState? = null
) {
    val sheetState = state ?: rememberHighlightRulesSheetState()
    var deleteRule by remember { mutableStateOf<HighlightRule?>(null) }

    SideEffect { sheetState.restoreMovedRulePosition(rules) }

    Column(modifier.fillMaxWidth()) {
        LazyColumn(
            state = sheetState.listState,
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
            contentPadding = PaddingValues(top = 4.dp),
            verticalArrangement = Arrangement.Top
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            stringResource(R.string.highlight_rules_note_switch),
                            color = AppColors.TextPrimary,
                            fontSize = AppType.Body,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stringResource(R.string.highlight_rules_note_switch_hint),
                            color = AppColors.TextSecondary,
                            fontSize = AppType.Caption
                        )
                    }
                    MochiSwitch(checked = materializeNotes, onCheckedChange = onMaterializeChange)
                }
                InsetHairline(startIndent = 0.dp)
            }

            item {
                HighlightScanStatus(
                    state = scanState,
                    materializeNotes = materializeNotes,
                    onCancel = onCancelScan,
                    onRebuild = onRebuild
                )
            }

            item {
                Text(
                    stringResource(R.string.highlight_rules_count, rules.size),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Footnote,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                )
            }

            if (rules.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.highlight_rules_empty),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Footnote,
                        textAlign = TextAlign.Center
                    )
                }
            }

            itemsIndexed(rules, key = { _, rule -> rule.id }) { index, rule ->
                HighlightRuleRow(
                    rule = rule,
                    canMoveUp = index > 0,
                    canMoveDown = index < rules.lastIndex,
                    onEnabledChange = { onRuleEnabledChange(rule.id, it) },
                    onEdit = { onEditRule(rule) },
                    onDuplicate = { onDuplicateRule(rule) },
                    onDelete = { deleteRule = rule },
                    onMoveUp = {
                        sheetState.recordMove(rule.id, index)
                        onMoveRule(rule.id, -1)
                    },
                    onMoveDown = {
                        sheetState.recordMove(rule.id, index)
                        onMoveRule(rule.id, 1)
                    }
                )
            }

            item {
                Text(
                    stringResource(R.string.highlight_rules_compat_notice),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Footnote,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        MochiButton(
            onClick = onAddRule,
            style = MochiButtonStyle.Filled,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 48.dp
        ) {
            Icon(AppIcons.Plus, null, Modifier.size(18.dp), tint = AppColors.OnAccent)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.highlight_rules_add), color = AppColors.OnAccent,
                fontSize = AppType.Body, fontWeight = FontWeight.SemiBold)
        }
    }

    deleteRule?.let { rule ->
        SheetAlertDialog(
            title = stringResource(R.string.highlight_rule_delete_title),
            message = stringResource(R.string.highlight_rule_delete_message, rule.name),
            confirmLabel = stringResource(R.string.delete),
            destructive = true,
            onConfirm = {
                onDeleteRule(rule.id)
                deleteRule = null
            },
            onDismiss = { deleteRule = null }
        )
    }
}

@Composable
private fun HighlightScanStatus(
    state: HighlightRuleScanState,
    materializeNotes: Boolean,
    onCancel: () -> Unit,
    onRebuild: () -> Unit
) {
    var hasStatus = state != HighlightRuleScanState.Idle
    if (materializeNotes) hasStatus = true
    if (!hasStatus) return
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        when (state) {
            HighlightRuleScanState.Idle -> Unit
            is HighlightRuleScanState.Running -> {
                val progress = if (state.total > 0) state.current.toFloat() / state.total else 0f
                Text(
                    if (state.total > 0) stringResource(R.string.highlight_rules_scan_progress, state.current, state.total)
                    else stringResource(R.string.highlight_rules_scan_waiting),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Caption
                )
                Spacer(Modifier.height(6.dp))
                MochiProgressBar(
                    progress = progress.coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                    color = AppColors.Accent,
                    trackColor = AppColors.BgGray,
                    height = 3.dp
                )
                Spacer(Modifier.height(8.dp))
                MochiButton(
                    onClick = onCancel,
                    style = MochiButtonStyle.Tonal,
                    minHeight = 44.dp,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.highlight_rules_cancel_scan), fontSize = AppType.Footnote,
                        fontWeight = FontWeight.Medium, color = AppColors.TextPrimary)
                }
            }
            is HighlightRuleScanState.Succeeded -> Text(
                stringResource(R.string.highlight_rules_scan_complete, state.noteCount),
                color = AppColors.TextSecondary,
                fontSize = AppType.Caption
            )
            is HighlightRuleScanState.Failed -> Text(
                stringResource(R.string.highlight_rules_scan_failed, state.message),
                color = HighlightRuleDanger,
                fontSize = AppType.Caption
            )
            HighlightRuleScanState.Cancelled -> Text(
                stringResource(R.string.highlight_rules_scan_cancelled),
                color = AppColors.TextSecondary,
                fontSize = AppType.Caption
            )
        }
        if (materializeNotes) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.highlight_rules_rebuild), color = AppColors.TextPrimary,
                        fontSize = AppType.BodySmall)
                    Text(stringResource(R.string.highlight_rules_rebuild_hint), color = AppColors.TextSecondary,
                        fontSize = AppType.Caption)
                }
                Spacer(Modifier.width(10.dp))
                SheetCircleButton(
                    icon = AppIcons.ArrowsClockwise,
                    contentDescription = stringResource(R.string.highlight_rules_rebuild),
                    onClick = onRebuild
                )
            }
        }
    }
}

@Composable
private fun HighlightRuleRow(
    rule: HighlightRule,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val error = remember(rule) { HighlightRuleMatcher.validationError(rule) }
    Column(
        modifier = Modifier.fillMaxWidth().testTag("highlight-rule-${rule.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            rule.textColor?.let {
                Box(
                    Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color(it))
                        .border(0.5.dp, AppColors.Divider, CircleShape)
                )
                Spacer(Modifier.width(9.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    rule.name,
                    color = AppColors.TextPrimary,
                    fontSize = AppType.Body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    rule.pattern,
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Caption,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            MochiSwitch(
                checked = rule.enabled && error == null,
                onCheckedChange = onEnabledChange,
                enabled = error == null
            )
        }
        if (error != null) {
            Text(
                stringResource(R.string.highlight_rule_unsupported, error),
                color = HighlightRuleDanger,
                fontSize = AppType.Caption,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RuleIconButton(AppIcons.CaretUp, stringResource(R.string.move_up), canMoveUp, onMoveUp)
            RuleIconButton(AppIcons.CaretDown, stringResource(R.string.move_down), canMoveDown, onMoveDown)
            RuleIconButton(AppIcons.PencilSimple, stringResource(R.string.edit), true, onEdit)
            RuleIconButton(AppIcons.ArrowsLeftRight, stringResource(R.string.highlight_rule_duplicate), true, onDuplicate)
            RuleIconButton(AppIcons.Trash, stringResource(R.string.delete), true, onDelete, HighlightRuleDanger)
        }
        InsetHairline(startIndent = 0.dp)
    }
}

@Composable
private fun RuleIconButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tint: Color = AppColors.TextSecondary
) {
    SheetCircleButton(
        icon = icon,
        contentDescription = description,
        onClick = onClick,
        enabled = enabled,
        size = 44.dp,
        contentColor = tint,
        iconSize = 18.dp
    )
}

@Composable
internal fun HighlightRuleEditorSheet(
    rule: HighlightRule,
    forceFallback: Boolean = false,
    backdrop: Backdrop? = null,
    customFonts: List<CustomFontPreset> = emptyList(),
    onImportFont: (suspend (Uri, String) -> CustomFontPreset?)? = null,
    onDismiss: () -> Unit,
    onSave: (HighlightRule) -> Unit
) {
    var name by remember(rule.id) { mutableStateOf(rule.name) }
    var pattern by remember(rule.id) { mutableStateOf(rule.pattern) }
    var sample by remember(rule.id) { mutableStateOf(rule.sampleText) }
    var colorText by remember(rule.id) {
        mutableStateOf(rule.textColor?.let { String.format(Locale.ROOT, "#%08X", it) }.orEmpty())
    }
    var highlightColorText by remember(rule.id) {
        mutableStateOf(rule.highlightColor?.let { String.format(Locale.ROOT, "#%08X", it) }.orEmpty())
    }
    var underlineMode by remember(rule.id) {
        mutableStateOf(
            rule.underlineMode.takeIf {
                it == HighlightRule.UNDERLINE_NONE || it == HighlightRule.UNDERLINE_STRAIGHT ||
                    it == HighlightRule.UNDERLINE_DOUBLE || it == HighlightRule.UNDERLINE_WAVE ||
                    it == HighlightRule.UNDERLINE_DASHED
            } ?: HighlightRule.UNDERLINE_NONE
        )
    }
    var highlightMode by remember(rule.id) {
        mutableStateOf(
            rule.highlightMode.takeIf {
                it == HighlightRule.HIGHLIGHT_FILLED || it == HighlightRule.HIGHLIGHT_OUTLINE ||
                    it == HighlightRule.HIGHLIGHT_NONE
            } ?: HighlightRule.HIGHLIGHT_FILLED
        )
    }
    var bold by remember(rule.id) { mutableStateOf(rule.fontWeight >= 600) }
    var italic by remember(rule.id) { mutableStateOf(rule.isItalic) }
    var fontType by remember(rule.id) { mutableStateOf(rule.fontType) }
    var showCustomColorDialog by remember(rule.id) { mutableStateOf(false) }
    var showCustomHighlightColorDialog by remember(rule.id) { mutableStateOf(false) }
    val parsedColor = remember(colorText) { parseRuleColor(colorText) }
    val parsedHighlightColor = remember(highlightColorText) { parseRuleColor(highlightColorText) }
    val selectedHighlightColor = parsedHighlightColor ?: 0xFFFFEB3B.toInt()
    val colorInvalid = colorText.isNotBlank() && parsedColor == null
    val highlightColorInvalid = highlightColorText.isNotBlank() && parsedHighlightColor == null
    val draft = rule.copy(
        name = name.trim(),
        pattern = pattern,
        targetScope = HighlightRule.TARGET_BODY,
        textColor = parsedColor,
        highlightColor = parsedHighlightColor,
        underlineMode = underlineMode,
        highlightMode = highlightMode,
        fontWeight = if (bold) 700 else 400,
        isItalic = italic,
        fontType = fontType,
        sampleText = sample
    )
    val requiredError = name.isBlank() || pattern.isBlank()
    val regexError = if (pattern.isBlank()) null else HighlightRuleMatcher.validationError(draft)
    val canSave = !requiredError && !colorInvalid && !highlightColorInvalid && regexError == null
    val previewFontFamily = when {
        fontType.isBlank() || fontType == "system" -> null
        fontType == "serif" -> rememberReaderSerifFontFamily(draft.fontWeight)
        fontType == "sans_serif" -> FontFamily.SansSerif
        fontType == "monospace" -> FontFamily.Monospace
        fontType == "kaiti" -> KaiTi
        fontType == "fangsong" -> fangSongFamily()
        else -> customFonts.firstOrNull { it.fontTypeKey == fontType }
            ?.let { rememberRuleFontFamily(it.path, draft.fontWeight) }
    }
    val preview = remember(draft, sample, previewFontFamily) {
        previewText(draft.copy(enabled = true), sample, previewFontFamily)
    }
    val underlineLabels = listOf(
        stringResource(R.string.highlight_rule_underline_none),
        stringResource(R.string.highlight_rule_underline_straight),
        stringResource(R.string.highlight_rule_underline_double),
        stringResource(R.string.highlight_rule_underline_wave),
        stringResource(R.string.highlight_rule_underline_dashed)
    )
    val underlineValues = listOf(
        HighlightRule.UNDERLINE_NONE,
        HighlightRule.UNDERLINE_STRAIGHT,
        HighlightRule.UNDERLINE_DOUBLE,
        HighlightRule.UNDERLINE_WAVE,
        HighlightRule.UNDERLINE_DASHED
    )

    val sheetOffset = remember { Animatable(1f) }
    var isClosing by remember { mutableStateOf(false) }
    val predictiveBackProgress = ConfigurableBottomSheetBackHandler { isClosing = true }

    LaunchedEffect(Unit) {
        sheetOffset.snapTo(1f)
        if (forceFallback) sheetOffset.snapTo(0f) else sheetOffset.animateBottomSheetIn()
    }
    LaunchedEffect(isClosing) {
        if (isClosing) {
            if (forceFallback) sheetOffset.snapTo(1f) else sheetOffset.animateBottomSheetOut()
            onDismiss()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(AppColors.Scrim.copy(alpha = 0.18f * (1f - sheetOffset.value.coerceIn(0f, 1f))))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { isClosing = true }
        )
        Box(
            adaptiveSheetFrame(heightFraction = 0.90f)
                .materialBottomSheetMotion({ sheetOffset.value }, predictiveBackProgress)
                .clip(AppRoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(AppColors.CardBg)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
            ) {
                AppleSheetGrabber(Modifier.align(Alignment.CenterHorizontally))
                ReaderSheetHeader(
                    title = if (rule.name.isBlank()) stringResource(R.string.highlight_rule_new_title)
                    else stringResource(R.string.highlight_rule_edit_title),
                    onClose = { isClosing = true }
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        stringResource(R.string.highlight_rule_preview),
                        color = AppColors.TextPrimary,
                        fontSize = AppType.Footnote,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AppRoundedCornerShape(12.dp))
                            .background(AppColors.BgGray)
                    ) {
                        if (sample.isBlank()) {
                            Text(
                                stringResource(R.string.highlight_rule_preview_empty),
                                modifier = Modifier.padding(14.dp),
                                color = AppColors.TextSecondary,
                                fontSize = AppType.Body,
                                lineHeight = 25.sp
                            )
                        } else {
                            HighlightRulePreviewText(
                                text = preview,
                                matches = remember(draft, sample) {
                                    HighlightRuleMatcher.match(sample, 0, listOf(draft.copy(enabled = true)))
                                },
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RuleEditorTextField(
                        label = stringResource(R.string.highlight_rule_name),
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true
                    )
                    RuleEditorTextField(
                        label = stringResource(R.string.highlight_rule_pattern),
                        value = pattern,
                        onValueChange = { pattern = it },
                        minLines = 2,
                        maxLines = 5,
                        isError = regexError != null
                    )
                    if (requiredError || regexError != null) {
                        Text(
                            regexError ?: stringResource(R.string.highlight_rule_required),
                            color = HighlightRuleDanger,
                            fontSize = AppType.Caption
                        )
                    }
                    RuleEditorTextField(
                        label = stringResource(R.string.highlight_rule_sample),
                        value = sample,
                        onValueChange = { sample = it },
                        minLines = 2,
                        maxLines = 4
                    )
                    Text(
                        stringResource(R.string.highlight_rule_text_color),
                        fontSize = AppType.Footnote,
                        color = AppColors.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    val swatches = listOf(
                        0xFFE53935, 0xFF1976D2, 0xFF00897B, 0xFF7E57C2, 0xFFEF6C00, 0xFF202124
                    ).map { it.toInt() }
                    val customColorSelected = parsedColor != null && parsedColor !in swatches
                    Row(
                        modifier = Modifier
                            .horizontalBleed(20.dp)
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        swatches.forEach { intValue ->
                            HighlightRuleColorSwatch(
                                color = Color(intValue),
                                isSelected = parsedColor == intValue,
                                contentDescription = stringResource(R.string.highlight_rule_text_color),
                                onClick = { colorText = String.format(Locale.ROOT, "#%08X", intValue) }
                            )
                        }
                        HighlightRuleColorSwatch(
                            color = parsedColor?.takeIf { customColorSelected }?.let(::Color) ?: AppColors.BgGray,
                            isSelected = customColorSelected,
                            contentDescription = stringResource(R.string.highlight_rule_custom_color),
                            onClick = { showCustomColorDialog = true }
                        ) {
                            if (!customColorSelected) {
                                Icon(AppIcons.Plus, contentDescription = null, tint = AppColors.TextSecondary,
                                    modifier = Modifier.size(19.dp))
                            }
                        }
                        MochiButton(
                            onClick = { colorText = "" },
                            style = MochiButtonStyle.Text,
                            minHeight = 44.dp
                        ) {
                            Text(stringResource(R.string.highlight_rule_no_color), fontSize = AppType.Footnote,
                                color = AppColors.TextPrimary, maxLines = 1)
                        }
                    }
                    RuleEditorTextField(
                        label = stringResource(R.string.highlight_rule_text_color),
                        value = colorText,
                        onValueChange = { colorText = it },
                        placeholder = "#FF1976D2",
                        isError = colorInvalid,
                        singleLine = true
                    )
                    RuleFontSelector(
                        currentFontType = fontType,
                        customFonts = customFonts,
                        forceSolidMenu = forceFallback,
                        onFontChange = { fontType = it },
                        onImportFont = onImportFont
                    )
                    Text(
                        stringResource(R.string.highlight_rule_highlight_style),
                        fontSize = AppType.Footnote,
                        color = AppColors.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    val highlightLabels = listOf(
                        stringResource(R.string.highlight_rule_style_filled),
                        stringResource(R.string.highlight_rule_style_outline),
                        stringResource(R.string.highlight_rule_style_none)
                    )
                    val highlightModes = listOf(
                        HighlightRule.HIGHLIGHT_FILLED, HighlightRule.HIGHLIGHT_OUTLINE, HighlightRule.HIGHLIGHT_NONE
                    )
                    MochiSegmentedControl(
                        selectedIndex = highlightModes.indexOf(highlightMode).coerceAtLeast(0),
                        onSelect = { index -> highlightMode = highlightModes.getOrElse(index) { HighlightRule.HIGHLIGHT_FILLED } },
                        items = highlightLabels.toImmutableList(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    val highlightSwatches = listOf(
                        0xFFFFEB3B, 0xFFE53935, 0xFF1976D2, 0xFF00897B, 0xFF7E57C2, 0xFFEF6C00
                    ).map { it.toInt() }
                    val customHighlightColorSelected = parsedHighlightColor != null && parsedHighlightColor !in highlightSwatches
                    Row(
                        modifier = Modifier
                            .horizontalBleed(20.dp)
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        highlightSwatches.forEach { swatch ->
                            HighlightRuleColorSwatch(
                                color = Color(swatch),
                                isSelected = parsedHighlightColor == swatch,
                                contentDescription = stringResource(R.string.highlight_rule_mark_color),
                                onClick = { highlightColorText = String.format(Locale.ROOT, "#%08X", swatch) }
                            )
                        }
                        HighlightRuleColorSwatch(
                            color = if (customHighlightColorSelected) Color(selectedHighlightColor) else AppColors.BgGray,
                            isSelected = customHighlightColorSelected,
                            contentDescription = stringResource(R.string.highlight_rule_custom_color),
                            onClick = { showCustomHighlightColorDialog = true }
                        ) {
                            if (!customHighlightColorSelected) {
                                Icon(AppIcons.Plus, contentDescription = null, tint = AppColors.TextSecondary,
                                    modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                    RuleEditorTextField(
                        label = stringResource(R.string.highlight_rule_mark_color),
                        value = highlightColorText,
                        onValueChange = { highlightColorText = it },
                        placeholder = "#FFF2C94C",
                        isError = highlightColorInvalid,
                        singleLine = true
                    )
                    HighlightRuleMarkColorPreview(color = Color(selectedHighlightColor))
                    Text(
                        stringResource(R.string.highlight_rule_underline),
                        fontSize = AppType.Footnote,
                        color = AppColors.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    MochiSegmentedControl(
                        selectedIndex = underlineValues.indexOf(underlineMode).coerceAtLeast(0),
                        onSelect = { index -> underlineMode = underlineValues.getOrElse(index) { HighlightRule.UNDERLINE_NONE } },
                        items = underlineLabels.toImmutableList(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.highlight_rule_bold), fontSize = AppType.Footnote,
                                color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
                            MochiSwitch(checked = bold, onCheckedChange = { bold = it })
                        }
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.highlight_rule_italic), fontSize = AppType.Footnote,
                                color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
                            MochiSwitch(checked = italic, onCheckedChange = { italic = it })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SheetPillButton(
                            text = stringResource(R.string.cancel),
                            onClick = { isClosing = true },
                            modifier = Modifier.weight(1f),
                            filled = false
                        )
                        SheetPillButton(
                            text = stringResource(R.string.save),
                            onClick = {
                                onSave(draft)
                                isClosing = true
                            },
                            modifier = Modifier.weight(1f),
                            enabled = canSave,
                            filled = true
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    if (showCustomColorDialog) {
        HighlightRuleColorDialog(
            initialColor = parsedColor ?: 0xFF202124.toInt(),
            onApply = { value ->
                colorText = String.format(Locale.ROOT, "#%08X", value)
                showCustomColorDialog = false
            },
            onDismiss = { showCustomColorDialog = false }
        )
    }
    if (showCustomHighlightColorDialog) {
        HighlightRuleColorDialog(
            initialColor = selectedHighlightColor,
            onApply = { value ->
                highlightColorText = String.format(Locale.ROOT, "#%08X", value)
                showCustomHighlightColorDialog = false
            },
            onDismiss = { showCustomHighlightColorDialog = false }
        )
    }
}

@Composable
private fun RuleEditorTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
    isError: Boolean = false,
    placeholder: String? = null
) {
    val shape = AppRoundedCornerShape(12.dp)
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = AppType.Caption, color = AppColors.TextSecondary)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (singleLine) 48.dp else 64.dp)
                .clip(shape)
                .background(AppColors.BgGray)
                .then(if (isError) Modifier.border(0.5.dp, HighlightRuleDanger, shape) else Modifier)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (singleLine) Modifier.heightIn(min = 24.dp) else Modifier),
                singleLine = singleLine,
                minLines = minLines,
                maxLines = maxLines,
                textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = AppType.BodySmall, lineHeight = 20.sp),
                decorationBox = { innerTextField ->
                    if (value.isEmpty() && placeholder != null) {
                        Text(placeholder, color = AppColors.TextSecondary, fontSize = AppType.BodySmall, lineHeight = 20.sp)
                    }
                    innerTextField()
                }
            )
        }
    }
}

@Composable
private fun HighlightRuleColorSwatch(
    color: Color,
    isSelected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .pressClickable(onClickLabel = contentDescription, onClick = onClick)
            .semantics { this.contentDescription = contentDescription; selected = isSelected },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(if (isSelected) 40.dp else 36.dp)
                .clip(CircleShape)
                .background(color)
                .then(if (isSelected) Modifier.border(2.dp, AppColors.Accent, CircleShape) else Modifier)
                .border(0.5.dp, AppColors.Divider, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@Composable
private fun HighlightRuleColorDialog(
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
    val sliderColor = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation / 100f, lightness / 100f))
    var value by remember(initialColor) { mutableStateOf(String.format(Locale.ROOT, "#%08X", initialColor)) }
    val parsed = remember(value) { parseRuleColor(value) }
    val invalid = value.isNotBlank() && parsed == null

    SheetDialogCard(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.highlight_rule_custom_color),
            color = AppColors.TextPrimary,
            fontSize = AppType.Headline,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(56.dp)
                .clip(CircleShape)
                .background(Color(sliderColor))
                .border(0.5.dp, AppColors.Divider, CircleShape)
        )
        Spacer(Modifier.height(12.dp))
        HighlightRuleColorSlider(stringResource(R.string.background_hue), hue, 0f..360f) {
            hue = it
            value = String.format(Locale.ROOT, "#%08X",
                android.graphics.Color.HSVToColor(floatArrayOf(it, saturation / 100f, lightness / 100f)))
        }
        Spacer(Modifier.height(8.dp))
        HighlightRuleColorSlider(stringResource(R.string.background_saturation), saturation, 0f..100f) {
            saturation = it
            value = String.format(Locale.ROOT, "#%08X",
                android.graphics.Color.HSVToColor(floatArrayOf(hue, it / 100f, lightness / 100f)))
        }
        Spacer(Modifier.height(8.dp))
        HighlightRuleColorSlider(stringResource(R.string.background_lightness), lightness, 0f..100f) {
            lightness = it
            value = String.format(Locale.ROOT, "#%08X",
                android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation / 100f, it / 100f)))
        }
        Spacer(Modifier.height(10.dp))
        RuleEditorTextField(
            label = stringResource(R.string.highlight_rule_text_color),
            value = value,
            onValueChange = { candidate ->
                value = candidate
                parseRuleColor(candidate)?.let { color ->
                    FloatArray(3).also { hsv ->
                        android.graphics.Color.colorToHSV(color, hsv)
                        hue = hsv[0]
                        saturation = hsv[1] * 100f
                        lightness = hsv[2] * 100f
                    }
                }
            },
            singleLine = true,
            isError = invalid,
            placeholder = "#FF1976D2"
        )
        if (invalid) {
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.highlight_rule_custom_color_invalid), color = HighlightRuleDanger,
                fontSize = AppType.Caption)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MochiButton(
                onClick = onDismiss,
                style = MochiButtonStyle.Tonal,
                modifier = Modifier.weight(1f),
                minHeight = 46.dp
            ) {
                Text(stringResource(R.string.cancel), fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.Medium, color = AppColors.TextPrimary, maxLines = 1)
            }
            MochiButton(
                onClick = { parsed?.let(onApply) },
                enabled = parsed != null,
                style = MochiButtonStyle.Filled,
                modifier = Modifier.weight(1f),
                minHeight = 46.dp
            ) {
                Text(stringResource(R.string.save), fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.SemiBold, color = AppColors.OnAccent, maxLines = 1)
            }
        }
    }
}

private data class RuleFontOption(
    val key: String,
    val label: String,
    val family: FontFamily,
    val isImport: Boolean = false
)

@Composable
private fun RuleFontSelector(
    currentFontType: String,
    customFonts: List<CustomFontPreset>,
    forceSolidMenu: Boolean,
    onFontChange: (String) -> Unit,
    onImportFont: (suspend (Uri, String) -> CustomFontPreset?)?
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val displayName = withContext(Dispatchers.IO) { importedFontDisplayName(context, uri) }
            onImportFont?.invoke(uri, displayName)?.let { onFontChange(it.fontTypeKey) }
        }
    }
    val bodyLabel = stringResource(R.string.highlight_rule_font_body)
    val importLabel = stringResource(R.string.highlight_rule_font_import)
    val unavailableLabel = stringResource(R.string.highlight_rule_font_unavailable)
    val effectiveCurrentFontType = currentFontType.takeUnless { it == "system" }.orEmpty()
    val customOptions = customFonts.mapIndexed { index, preset ->
        RuleFontOption(
            key = preset.fontTypeKey,
            label = preset.displayName(resources.getString(R.string.custom_font_numbered_name, index + 1)),
            family = rememberRuleFontFamily(preset.path)
        )
    }
    val options = buildList {
        add(RuleFontOption("", bodyLabel, FontFamily.Default))
        addAll(customOptions)
        if (onImportFont != null) add(RuleFontOption("__import__", importLabel, FontFamily.Default, isImport = true))
    }
    val selected = options.firstOrNull { it.key == effectiveCurrentFontType }
        ?: RuleFontOption(effectiveCurrentFontType, unavailableLabel, FontFamily.Default)
    val selectOption: (RuleFontOption) -> Unit = { option ->
        if (option.isImport) {
            importLauncher.launch(arrayOf("font/ttf", "font/otf", "font/*", "application/octet-stream"))
        } else {
            onFontChange(option.key)
        }
    }

    Text(
        stringResource(R.string.highlight_rule_font),
        fontSize = AppType.Footnote,
        color = AppColors.TextSecondary,
        modifier = Modifier.padding(top = 4.dp)
    )
    AppDropdownMenu(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
        width = 220.dp,
        anchor = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(AppRoundedCornerShape(12.dp))
                    .background(AppColors.BgGray)
                    .pressClickable(onClickLabel = stringResource(R.string.highlight_rule_font)) { expanded = true }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    selected.label,
                    color = if (effectiveCurrentFontType.isBlank()) AppColors.TextSecondary else AppColors.TextPrimary,
                    fontFamily = selected.family,
                    fontSize = AppType.BodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 28.dp)
                )
                Icon(
                    imageVector = AppIcons.CaretDown,
                    contentDescription = null,
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.align(Alignment.CenterEnd).size(18.dp)
                )
            }
        }
    ) {
        options.forEach { option ->
            AppDropdownMenuItem(
                selected = option.key == effectiveCurrentFontType,
                text = {
                    Text(
                        option.label,
                        color = if (option.key == effectiveCurrentFontType) AppColors.Accent else AppColors.TextPrimary,
                        fontFamily = option.family,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                onClick = {
                    expanded = false
                    selectOption(option)
                }
            )
        }
    }
}

@Composable
private fun rememberRuleFontFamily(path: String, weight: Int = 400): FontFamily {
    val family by produceState<FontFamily>(FontFamily.Default, path, weight) {
        value = withContext(Dispatchers.IO) {
            readerFileFont(java.io.File(path)).resolve(weight)?.let { FontFamily(it.typeface) } ?: FontFamily.Default
        }
    }
    return family
}

private fun importedFontDisplayName(context: android.content.Context, uri: Uri): String {
    val queried = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()
    return (queried ?: uri.lastPathSegment ?: "custom-font")
        .substringAfterLast('/')
        .substringBeforeLast('.', missingDelimiterValue = "custom-font")
        .ifBlank { "custom-font" }
}

@Composable
private fun HighlightRuleColorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = AppType.Footnote, color = AppColors.TextSecondary)
        Spacer(Modifier.weight(1f))
        Text(value.toInt().toString(), fontSize = AppType.Caption, color = AppColors.TextSecondary)
    }
    PillSlider(
        value = value,
        onValueChange = onValueChange,
        valueRange = range,
        step = 1f,
        onDragValueChange = onValueChange
    )
}

private fun previewText(
    rule: HighlightRule,
    sample: String,
    fontFamily: FontFamily? = null
): AnnotatedString {
    if (sample.isEmpty()) return AnnotatedString("")
    val builder = AnnotatedString.Builder(sample)
    HighlightRuleMatcher.match(sample, 0, listOf(rule)).forEach { match ->
        builder.addStyle(
            SpanStyle(
                color = match.style.textColor?.let(::Color) ?: Color.Unspecified,
                fontWeight = if (match.style.fontWeight >= 600) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (match.style.italic) FontStyle.Italic else FontStyle.Normal,
                fontFamily = fontFamily,
                textDecoration = if (match.style.underlineMode == HighlightRule.UNDERLINE_NONE) TextDecoration.None
                else TextDecoration.Underline
            ),
            match.start,
            match.end
        )
    }
    return builder.toAnnotatedString()
}

@Composable
private fun HighlightRulePreviewText(
    text: AnnotatedString,
    matches: List<app.shufang.reader.domain.model.RuleMatch>,
    modifier: Modifier = Modifier
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val padding = with(density) { 2.dp.toPx() }
    val radius = with(density) { 3.dp.toPx() }
    val strokeWidth = with(density) { 1.5.dp.toPx() }
    Text(
        text = text,
        modifier = modifier.drawBehind {
            val textLayout = layout ?: return@drawBehind
            matches.forEach { match ->
                if (match.style.highlightMode == HighlightRule.HIGHLIGHT_NONE) return@forEach
                val color = match.style.highlightColor?.let(::Color) ?: Color(0xFFFFEB3B)
                val firstLine = textLayout.getLineForOffset(match.start)
                val lastLine = textLayout.getLineForOffset((match.end - 1).coerceAtLeast(match.start))
                for (line in firstLine..lastLine) {
                    val from = maxOf(match.start, textLayout.getLineStart(line))
                    val to = minOf(match.end, textLayout.getLineEnd(line))
                    if (from >= to) continue
                    var left = Float.POSITIVE_INFINITY
                    var top = Float.POSITIVE_INFINITY
                    var right = Float.NEGATIVE_INFINITY
                    var bottom = Float.NEGATIVE_INFINITY
                    for (index in from until to) {
                        val bounds = textLayout.getBoundingBox(index)
                        left = minOf(left, bounds.left)
                        top = minOf(top, bounds.top)
                        right = maxOf(right, bounds.right)
                        bottom = maxOf(bottom, bounds.bottom)
                    }
                    if (right <= left || bottom <= top) continue
                    drawRoundRect(
                        color = if (match.style.highlightMode == HighlightRule.HIGHLIGHT_FILLED)
                            color.copy(alpha = 0.28f) else color,
                        topLeft = Offset(left - padding, top - padding),
                        size = Size(right - left + padding * 2, bottom - top + padding * 2),
                        cornerRadius = CornerRadius(radius),
                        style = if (match.style.highlightMode == HighlightRule.HIGHLIGHT_OUTLINE) Stroke(strokeWidth) else Fill
                    )
                }
            }
        },
        color = AppColors.TextPrimary,
        fontSize = AppType.Body,
        lineHeight = 25.sp,
        onTextLayout = { layout = it }
    )
}

@Composable
private fun HighlightRuleMarkColorPreview(color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.highlight_rule_mark_color_preview),
            color = AppColors.TextSecondary,
            fontSize = AppType.Caption
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(AppRoundedCornerShape(8.dp))
                .drawBehind {
                    val cell = 8.dp.toPx()
                    val light = Color(0xFFF5F5F5)
                    val dark = Color(0xFFDADADA)
                    var y = 0f
                    var row = 0
                    while (y < size.height) {
                        var x = 0f
                        var column = 0
                        while (x < size.width) {
                            drawRect(color = if ((row + column) % 2 == 0) light else dark,
                                topLeft = Offset(x, y), size = Size(cell, cell))
                            x += cell
                            column++
                        }
                        y += cell
                        row++
                    }
                    drawRoundRect(
                        color = color.copy(alpha = 0.34f),
                        topLeft = Offset(10.dp.toPx(), 6.dp.toPx()),
                        size = Size(size.width - 20.dp.toPx(), size.height - 12.dp.toPx()),
                        cornerRadius = CornerRadius(6.dp.toPx())
                    )
                    drawLine(
                        color = color,
                        start = Offset(18.dp.toPx(), size.height - 10.dp.toPx()),
                        end = Offset(size.width - 18.dp.toPx(), size.height - 10.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }
                .border(0.5.dp, AppColors.Divider, AppRoundedCornerShape(8.dp))
        )
    }
}

private fun parseRuleColor(value: String): Int? {
    if (value.isBlank()) return null
    return runCatching { android.graphics.Color.parseColor(value.trim()) }.getOrNull()
}
