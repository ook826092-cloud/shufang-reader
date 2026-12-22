@file:Suppress("FunctionNaming", "MagicNumber", "LongMethod", "LongParameterList", "MaxLineLength")

package app.shufang.reader.shufang.feature.timemachine

// Created by 随身书房 (2026-12-22): M3 #42 阅读位置撤回「时光机」—— 极简 iOS 26 / 27.2 风格胶囊入口。
// mochi-compose MochiButton 胶囊 + 44dp 热区 + 0.5dp 发丝线，无裸 M3 控件、无脏阴影、无 Ripple。

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.theme.AppType
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonColors
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.shape.MochiCapsule

private val TimeMachinePillMinHeight = 44.dp
private val TimeMachinePillCorner = 22.dp
private val TimeMachinePillHairline = 0.5.dp
private const val TIME_MACHINE_HAIRLINE_ALPHA = 0.14f

/**
 * 阅读器「时光机」胶囊：跳转后出现在底栏附近，一点回到刚才那一页，可连续多步回溯。
 *
 * - 有可撤回步数时显示 `↩ 返回上一处`；
 * - 刚撤回后显示 `↪ 前往下一处` 以便反悔；
 * - 两者皆无时不渲染。
 *
 * 颜色由调用方按当前阅读纸色 / 深浅主题计算后传入，保证与阅读器浮层同一套光学。
 */
@Composable
fun TimeMachineCapsule(
    undoDepth: Int,
    redoDepth: Int,
    containerColor: Color,
    contentColor: Color,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (undoDepth <= 0 && redoDepth <= 0) return
    val hairline = contentColor.copy(alpha = TIME_MACHINE_HAIRLINE_ALPHA)
    val colors = MochiButtonDefaults.colors(MochiButtonStyle.Tonal).let { base ->
        base.copy(
            container = containerColor,
            content = contentColor,
            disabledContainer = containerColor.copy(alpha = 0.5f),
            disabledContent = contentColor.copy(alpha = 0.4f)
        )
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (undoDepth > 0) {
            TimeMachinePill(
                label = stringResource(R.string.time_machine_return_previous),
                description = stringResource(R.string.time_machine_return_previous_description),
                container = colors,
                contentColor = contentColor,
                hairline = hairline,
                onClick = onUndo
            )
        }
        if (redoDepth > 0) {
            TimeMachinePill(
                label = stringResource(R.string.time_machine_go_forward),
                description = stringResource(R.string.time_machine_go_forward_description),
                container = colors,
                contentColor = contentColor,
                hairline = hairline,
                onClick = onRedo
            )
        }
    }
}

@Composable
private fun TimeMachinePill(
    label: String,
    description: String,
    container: MochiButtonColors,
    contentColor: Color,
    hairline: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    MochiButton(
        onClick = onClick,
        style = MochiButtonStyle.Tonal,
        colors = container,
        cornerRadius = TimeMachinePillCorner,
        minHeight = TimeMachinePillMinHeight,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        modifier = modifier
            .heightIn(min = TimeMachinePillMinHeight)
            .border(TimeMachinePillHairline, hairline, MochiCapsule)
            .semantics(mergeDescendants = true) { contentDescription = description }
    ) {
        Text(
            text = label,
            color = contentColor,
            fontSize = AppType.Footnote,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
