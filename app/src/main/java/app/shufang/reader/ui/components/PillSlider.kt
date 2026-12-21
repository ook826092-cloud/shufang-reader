package app.shufang.reader.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.theme.AppColors
import kotlin.math.roundToInt

/**
 * M2 滑块语义封装（原手搓玻璃 PillSlider 已退役）。
 *
 * 视觉与手势由 mochi-compose [ui.feice.mochi.basic.MochiSlider] 承担，本文件只负责：
 * 1. 拖动中只回调 [onDragValueChange] 预览，松手 / 取消 / 语义 SetProgress 才回调 [onValueChange]
 *    提交一次；
 * 2. 按 [step] 吸附并保留四位小数，避免浮点噪声；
 * 3. 多滑块共存时用 [onDragStateChange] 做手势归属，未拿到归属的拖动直接忽略；
 * 4. 保留旧调用方的 source-compatible 参数（trackHeight / activeColor / inactiveColor /
 *    opaqueLiquidThumb / forceNonGlass / adaptiveWidthDuringDrag），它们不再影响 MochiSlider
 *    的原生外观与动效。
 *
 * 单测（PillSliderTest）另覆盖下方四个纯函数式工具，用于验证旧的吸附、RTL 映射与居中算式。
 */
private class PillSliderDragState {
    var gestureChecked = false
    var gestureAccepted = true
    var hasPending = false
    var pending = 0f
}

@Suppress("UnusedParameter", "FunctionNaming")
@Composable
fun PillSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    step: Float = 0.1f,
    /** 兼容旧调用方保留；MochiSlider 使用自身轨道高度。 */
    trackHeight: Dp = 28.dp,
    /** 兼容旧调用方保留；MochiSlider 使用 MochiTheme 主题色。 */
    activeColor: Color = AppColors.ControlActive,
    /** 兼容旧调用方保留；MochiSlider 使用 MochiTheme 主题色。 */
    inactiveColor: Color = AppColors.BgGray,
    /** 兼容旧调用方保留；已无手绘玻璃拇指。 */
    opaqueLiquidThumb: Boolean = false,
    /** 兼容旧调用方保留；MochiSlider 在阅读浮层中同样是实底。 */
    forceNonGlass: Boolean = false,
    onDragValueChange: ((Float) -> Unit)? = null,
    onInteractionChange: ((Boolean) -> Unit)? = null,
    /** 兼容旧调用方保留；MochiSlider 拖动手势不改变轨道宽度。 */
    adaptiveWidthDuringDrag: Boolean = false,
    // Return false on drag start when another control owns the gesture.
    onDragStateChange: ((Boolean) -> Boolean)? = null,
    enabled: Boolean = true
) {
    val drag = remember { PillSliderDragState() }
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
    ui.feice.mochi.basic.MochiSlider(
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

internal fun snapSliderValue(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float
): Float {
    if (step <= 0f) return value.coerceIn(range)
    val snapped = range.start + ((value - range.start) / step).roundToInt() * step
    return ((snapped * 10_000f).roundToInt() / 10_000f).coerceIn(range)
}

internal fun sliderValueFromFraction(
    fraction: Float,
    range: ClosedFloatingPointRange<Float>,
    isLtr: Boolean
): Float {
    val directedFraction = if (isLtr) fraction else 1f - fraction
    return range.start + directedFraction.coerceIn(0f, 1f) * (range.endInclusive - range.start)
}

internal fun sliderFraction(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    isLtr: Boolean
): Float {
    val length = range.endInclusive - range.start
    val fraction = if (length == 0f) 0f else ((value - range.start) / length).coerceIn(0f, 1f)
    return if (isLtr) fraction else 1f - fraction
}

internal fun sliderThumbOffsetPx(fraction: Float, trackWidthPx: Float, thumbWidthPx: Float): Float {
    val minimum = -thumbWidthPx / 4f
    val maximum = trackWidthPx - thumbWidthPx * 3f / 4f
    return (trackWidthPx * fraction - thumbWidthPx / 2f).coerceIn(minimum, maximum)
}

private fun Float.coerceIn(range: ClosedFloatingPointRange<Float>): Float =
    coerceIn(range.start, range.endInclusive)
