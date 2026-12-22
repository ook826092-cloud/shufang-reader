@file:Suppress("FunctionNaming", "MagicNumber", "MaxLineLength")

package app.shufang.reader.ui.components

import app.shufang.reader.ui.icons.ControlIcon

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton

/**
 * Wrapping labels remain visible on narrow cards and at large font scales.
 *
 * [bleedStart]/[bleedEnd] are the paddings between the chips and the clipping card/sheet edge;
 * the horizontally scrolling variant extends through them (see [horizontalBleed]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnotationTagChips(
    tags: List<String>,
    onEdit: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    bleedStart: Dp = 0.dp,
    bleedEnd: Dp = bleedStart
) {
    if (tags.isEmpty() && onEdit == null) return
    // A single heavily tagged note must not compose an unbounded FlowRow inside
    // the notes LazyColumn. All labels remain reachable by horizontal scrolling.
    if (tags.size > 6) {
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // The trailing edit button keeps its place, so only bleed the end without it.
            val end = if (onEdit != null) 0.dp else bleedEnd
            LazyRow(Modifier.horizontalBleed(bleedStart, end).weight(1f),
                contentPadding = PaddingValues(start = bleedStart, end = end),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(tags, contentType = { "annotation-tag" }) { tag -> AnnotationTagChip(tag, onEdit) }
            }
            if (onEdit != null) AnnotationTagEditButton(tags.isEmpty(), onEdit)
        }
        return
    }
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (onEdit != null && app.shufang.reader.ui.theme.LocalMotionEnabled.current) {
            val visible = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf<String>().apply { addAll(tags) } }
            androidx.compose.runtime.LaunchedEffect(tags.toList()) {
                val old = visible.toList()
                visible.addAll(tags.filterNot { it in old })
                kotlinx.coroutines.delay(app.shufang.reader.ui.animation.VisualMotion.delayMillis(220L))
                visible.clear()
                visible.addAll(tags)
            }
            visible.forEach { tag ->
                androidx.compose.runtime.key(tag) {
                    val state = androidx.compose.runtime.remember {
                        androidx.compose.animation.core.MutableTransitionState(false)
                    }
                    state.targetState = tag in tags
                    androidx.compose.animation.AnimatedVisibility(visibleState = state,
                        enter = androidx.compose.animation.expandHorizontally(app.shufang.reader.ui.animation.VisualMotion.tween(170)) +
                            androidx.compose.animation.scaleIn(app.shufang.reader.ui.animation.VisualMotion.spring(.76f, 550f), initialScale = .84f),
                        exit = androidx.compose.animation.shrinkHorizontally(app.shufang.reader.ui.animation.VisualMotion.tween(155)) +
                            androidx.compose.animation.fadeOut(app.shufang.reader.ui.animation.VisualMotion.tween(125))) {
                        AnnotationTagChip(tag, onEdit)
                    }
                }
            }
        } else tags.forEach { tag -> AnnotationTagChip(tag, onEdit) }
        if (onEdit != null) AnnotationTagEditButton(tags.isEmpty(), onEdit)
    }
}

@Composable
private fun AnnotationTagChip(tag: String, onEdit: (() -> Unit)?) {
    val shape = AppRoundedCornerShape(12.dp)
    Row(
        Modifier.widthIn(max = 280.dp)
            .then(if (onEdit != null) Modifier.heightIn(min = 44.dp) else Modifier)
            .clip(shape)
            .then(if (onEdit != null) Modifier.clickable(onClick = onEdit) else Modifier)
            .background(AppColors.Accent.copy(alpha = 0.08f), shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        ControlIcon(AppIcons.Tag, null, tint = AppColors.Accent, modifier = Modifier.size(13.dp))
        Text(tag, color = AppColors.TextPrimary, fontSize = AppType.Caption,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AnnotationTagEditButton(empty: Boolean, onEdit: () -> Unit) {
    val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
    MochiIconButton(
        onClick = onEdit,
        modifier = Modifier.semantics(mergeDescendants = true) {},
        style = MochiButtonStyle.Tonal,
        colors = tonal.copy(
            container = AppColors.BgGray,
            content = AppColors.TextSecondary,
            disabledContainer = AppColors.BgGray,
            disabledContent = AppColors.TextSecondary
        ),
        size = 44.dp
    ) {
        ControlIcon(
            imageVector = if (empty) AppIcons.Tag else AppIcons.PencilSimple,
            contentDescription = stringResource(if (empty) R.string.annotation_tag_add else R.string.annotation_tags),
            modifier = Modifier.size(17.dp),
            tint = AppColors.TextSecondary
        )
    }
}
