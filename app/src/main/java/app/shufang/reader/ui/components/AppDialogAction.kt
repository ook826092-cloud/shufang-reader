@file:Suppress("FunctionNaming", "MagicNumber", "MaxLineLength", "UnusedParameter", "LongMethod")

package app.shufang.reader.ui.components

// Modified by 随身书房 (2026-12-21): M2 清理尾巴 —— 对话框动作按钮不再退回 Material 3 TextButton，
// 统一走 mochi-compose MochiButton（胶囊按钮、按压缩放、无 Ripple），保留原有自适应横排 / 竖排布局。

import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.theme.*
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle

enum class AppDialogActionRole { Primary, Secondary, Cancel, Destructive }

/** Explicit actions let the container measure labels before choosing a layout. */
data class AppDialogAction(
    val text: String,
    val onClick: () -> Unit,
    val role: AppDialogActionRole = AppDialogActionRole.Primary,
    val enabled: Boolean = true,
    val tintedColor: Color? = null,
    val contentColor: Color? = null
)

internal fun stackDialogActions(availableWidth: Float, labelWidths: List<Float>, gap: Float, padding: Float): Boolean =
    labelWidths.size > 2 || (labelWidths.size == 2 &&
        labelWidths.any { it + padding * 2 > (availableWidth - gap) / 2 })

internal fun orderedDialogActions(actions: List<AppDialogAction>, stacked: Boolean): List<AppDialogAction> =
    actions.sortedBy { action ->
        if (stacked) when (action.role) {
            AppDialogActionRole.Primary, AppDialogActionRole.Destructive -> 0
            AppDialogActionRole.Secondary -> 1
            AppDialogActionRole.Cancel -> 2
        } else if (action.role == AppDialogActionRole.Cancel) 0 else 1
    }

@Composable
internal fun AppDialogActionButton(action: AppDialogAction, modifier: Modifier = Modifier, glass: Boolean = true) {
    val tint = action.tintedColor ?: if (action.role == AppDialogActionRole.Primary) AppColors.Accent else null
    val ink = action.contentColor ?: when {
        tint != null -> AppColors.OnAccent
        action.role == AppDialogActionRole.Destructive -> AppColors.Destructive
        else -> AppColors.TextPrimary
    }
    val style = if (tint != null) MochiButtonStyle.Filled else if (glass) MochiButtonStyle.Tonal else MochiButtonStyle.Text
    val base = MochiButtonDefaults.colors(style)
    val colors = if (tint != null) {
        base.copy(
            container = tint,
            content = ink,
            disabledContainer = tint.copy(alpha = 0.38f),
            disabledContent = ink.copy(alpha = 0.5f)
        )
    } else {
        base.copy(
            content = ink,
            disabledContent = AppColors.TextSecondary
        )
    }
    MochiButton(
        onClick = action.onClick,
        enabled = action.enabled,
        style = style,
        colors = colors,
        modifier = modifier
            .heightIn(min = AppPresentation.ActionMinHeight)
            .semantics(mergeDescendants = true) {},
        minHeight = AppPresentation.ActionMinHeight,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            text = action.text,
            color = ink,
            fontSize = AppType.Body,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 2.dp)
        )
    }
}

@Composable
internal fun AppDialogActions(actions: List<AppDialogAction>) {
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.copy(fontSize = AppType.Body, fontWeight = FontWeight.SemiBold)
    val widths = actions.map { measurer.measure(it.text, style, softWrap = false).size.width.toFloat() }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = with(density) {
            stackDialogActions(maxWidth.toPx(), widths, AppPresentation.ActionGap.toPx(), 16.dp.toPx())
        }
        val ordered = orderedDialogActions(actions, stacked)
        if (stacked) {
            Column(Modifier.fillMaxWidth().testTag("dialog_actions_vertical"), verticalArrangement = Arrangement.spacedBy(AppPresentation.ActionGap)) {
                ordered.forEach { AppDialogActionButton(it, Modifier.fillMaxWidth()) }
            }
        } else {
            Row(Modifier.fillMaxWidth().testTag("dialog_actions_horizontal"), horizontalArrangement = Arrangement.spacedBy(AppPresentation.ActionGap)) {
                ordered.forEach { AppDialogActionButton(it, Modifier.weight(1f)) }
            }
        }
    }
}
