@file:Suppress("FunctionNaming", "MagicNumber", "MaxLineLength")

package app.shufang.reader.ui.components

import app.shufang.reader.ui.icons.ControlIcon

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import app.shufang.reader.ui.animation.VisualMotion.spring
import app.shufang.reader.R
import app.shufang.reader.domain.model.HighlightRule
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.reader.resolveReaderHighlightColor
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle

/** The caller supplies a page-sized LiquidGlassMenuHost so menus can escape the filter row. */
@Composable
internal fun AnnotationListFilters(
    tags: List<String>, selectedTag: String?, onTagSelected: (String?) -> Unit,
    colors: List<String>, selectedColor: String?, onColorSelected: (String?) -> Unit,
    selectedLine: Int?, onLineSelected: (Int?) -> Unit, showLines: Boolean,
    modifier: Modifier = Modifier
) {
    // 筛选胶囊视觉仍是 32dp；minimumInteractiveComponentSize 把每枚的排版热区撑到 48dp，
    // 原本的上下 6dp 行距由热区本身吸收，整条筛选栏保持紧凑。
    Row(modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        AnnotationFilterMenu(
            modifier = Modifier.weight(1f),
            label = when (selectedTag) {
                null -> stringResource(R.string.annotation_tag_all)
                "" -> stringResource(R.string.annotation_tag_none)
                else -> selectedTag
            }, selected = selectedTag,
            choices = listOf(null to stringResource(R.string.annotation_tag_all), "" to stringResource(R.string.annotation_tag_none)) + tags.map { it to it },
            onSelect = onTagSelected
        )
        if (colors.isNotEmpty()) AnnotationFilterMenu(
            modifier = Modifier.weight(1f),
            label = stringResource(R.string.annotation_tag_color), selected = selectedColor,
            choices = listOf(null to stringResource(R.string.annotation_tag_all_colors)) + colors.mapIndexed { i, color -> color to stringResource(R.string.annotation_tag_color_number, i + 1) },
            onSelect = onColorSelected,
            colorFor = { value -> value?.let { runCatching { Color(android.graphics.Color.parseColor(resolveReaderHighlightColor(it))) }.getOrNull() } }
        )
        if (showLines) {
            val lines = listOf(
                HighlightRule.UNDERLINE_STRAIGHT to stringResource(R.string.highlight_rule_underline_straight),
                HighlightRule.UNDERLINE_DOUBLE to stringResource(R.string.highlight_rule_underline_double),
                HighlightRule.UNDERLINE_WAVE to stringResource(R.string.highlight_rule_underline_wave),
                HighlightRule.UNDERLINE_DASHED to stringResource(R.string.highlight_rule_underline_dashed)
            )
            AnnotationFilterMenu(
                modifier = Modifier.weight(1f),
                label = lines.firstOrNull { it.first == selectedLine }?.second ?: stringResource(R.string.annotation_tag_line),
                selected = selectedLine,
                choices = listOf(null to stringResource(R.string.annotation_tag_all_lines)) + lines,
                onSelect = onLineSelected
            )
        }
    }
}

@Composable
private fun <T> AnnotationFilterMenu(
    label: String, selected: T?, choices: List<Pair<T?, String>>, onSelect: (T?) -> Unit,
    colorFor: ((T?) -> Color?)? = null,
    modifier: Modifier = Modifier
) {
    val host = LocalLiquidGlassMenuHost.current
    val sourceId = remember { Any() }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var pendingSelection by remember { mutableStateOf<(() -> Unit)?>(null) }
    // The menu owns a frozen image of the trigger during its return animation.
    // Keep that trigger's label/swatch unchanged until the handoff is complete;
    // otherwise the old image gets scaled into the new size, then jumps back.
    LaunchedEffect(pendingSelection, host?.displayedMenu) {
        if (host?.displayedMenu == null) {
            pendingSelection?.invoke()
            pendingSelection = null
        }
    }
    val selectValue: (T?) -> Unit = { value -> pendingSelection = { onSelect(value) } }
    val selectedColor = colorFor?.invoke(selected)
    val textColor = AppColors.TextPrimary
    val accent = AppColors.Accent
    val menuWidth = annotationMenuWidth(choices.map { it.second },
        extraWidth = if (colorFor == null) 60.dp else 82.dp,
        fontSize = if (colorFor == null) 13.sp else AppType.BodySmall)
    val spec = LiquidGlassMenuSpec(
        anchorBounds = bounds, width = menuWidth, sourceId = sourceId, alignEnd = false,
        keepTriggerInteractive = false,
        items = choices.map { (value, text) -> LiquidGlassMenuItem(text, selected = value == selected) { selectValue(value) } },
        content = if (colorFor == null) null else { enabled, select ->
            Column {
                choices.forEach { (value, text) ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .semantics { this.selected = value == selected }
                        .clickable(enabled = enabled) { select { selectValue(value) } }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(16.dp)) {
                            if (value == selected) Icon(AppIcons.Check, null, tint = accent, modifier = Modifier.fillMaxSize())
                        }
                        colorFor(value)?.let { Box(Modifier.size(18.dp).clip(CircleShape).background(it)) }
                        Text(text, color = textColor, fontSize = AppType.BodySmall, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    )
    val filled = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
    val textColors = MochiButtonDefaults.colors(MochiButtonStyle.Text)
    MochiButton(
        onClick = { host?.toggle(spec) },
        // 最小交互尺寸包在锚点之外：排版热区 48dp，锚点与胶囊视觉仍是 32dp，菜单弹出位置不变。
        modifier = modifier.minimumInteractiveComponentSize().liquidGlassMenuAnchor(sourceId)
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .animateContentSize(animationSpec = spring(stiffness = 400f, visibilityThreshold = IntSize(1, 1)))
            .semantics(mergeDescendants = true) {},
        style = if (selected != null) MochiButtonStyle.Filled else MochiButtonStyle.Text,
        colors = if (selected != null) {
            filled.copy(
                container = AppColors.Accent,
                content = AppColors.OnAccent,
                disabledContainer = AppColors.Accent.copy(alpha = 0.38f),
                disabledContent = AppColors.TextSecondary
            )
        } else {
            textColors.copy(
                content = AppColors.TextPrimary,
                disabledContent = AppColors.TextSecondary
            )
        },
        cornerRadius = 16.dp,
        minHeight = 32.dp,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
    ) {
        if (colorFor != null) {
            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                selectedColor?.let { Box(Modifier.size(12.dp).clip(CircleShape).background(it)) }
            }
        }
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontSize = AppType.Footnote, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(4.dp))
        ControlIcon(AppIcons.CaretDown, null, modifier = Modifier.size(12.dp))
    }
}

/** Measure translated labels at the current font scale, including icon/check gutters. */
@Composable
internal fun annotationMenuWidth(labels: List<String>, extraWidth: Dp, fontSize: TextUnit = 13.sp): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val available = (LocalConfiguration.current.screenWidthDp.dp - 32.dp).coerceAtLeast(80.dp)
    // Large catalogs use the capped width. Measuring every label here also runs while
    // the menu is closed, and used to block opening the notes page itself.
    if (labels.size > 24) return 320.dp.coerceAtMost(available)
    val textWidth = remember(labels, fontSize, density, measurer) {
        labels.maxOfOrNull {
            measurer.measure(it, style = TextStyle(fontSize = fontSize), maxLines = 1, softWrap = false).size.width
        } ?: 0
    }
    return (with(density) { textWidth.toDp() } + extraWidth)
        .coerceIn(96.dp.coerceAtMost(available), 320.dp.coerceAtMost(available))
}
