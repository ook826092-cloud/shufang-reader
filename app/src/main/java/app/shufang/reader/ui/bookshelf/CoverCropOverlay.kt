@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 3:4 封面裁剪覆盖层：
// 纯几何 Canvas 实现（无任何 LiquidGlass / 阴影 / 1dp 描边依赖）：圆角遮罩镂空 + 细白边 + 三分网格 + 四角圆点手柄。

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.ui.theme.toAppPath
import kotlin.math.abs
import kotlin.math.max

/**
 * 封面裁剪覆盖层：在浏览器内容区域上方显示固定比例（默认 3:4）的可拖动裁剪框。
 * 框可整体拖动，四角手柄拖拽等比缩放；框外半透明遮罩（圆角镂空），框内三分网格。
 * 框状态由父级持有（容器坐标 px），本组件只负责展示与手势。
 */
@Composable
fun CoverCropOverlay(
    visible: Boolean,
    frame: Rect?,
    containerSize: Size,
    onFrameChange: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    aspectRatio: Float = 0.75f,
    decorationsHidden: Boolean = false
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val motionEnabled = LocalMotionEnabled.current

    val minFrameWidth = with(density) { 96.dp.toPx() }
    val cornerTouchRadius = with(density) { 26.dp.toPx() }
    val borderStroke = with(density) { 2.5f.dp.toPx() }
    val gridStroke = with(density) { 0.75f.dp.toPx() }
    val frameShape = AppRoundedCornerShape(16.dp)
    var dragMode by remember { mutableStateOf<Int?>(null) }

    val latestFrame by rememberUpdatedState(frame)
    val latestOnFrameChange by rememberUpdatedState(onFrameChange)

    val appearScale by animateFloatAsState(
        targetValue = if (visible) 1f else 1.14f,
        animationSpec = if (motionEnabled) {
            androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
        } else {
            tween(0)
        },
        label = "coverCropAppearScale"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
        modifier = modifier
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val currentFrame = frame ?: return@graphicsLayer
                    scaleX = appearScale
                    scaleY = appearScale
                    transformOrigin = TransformOrigin(
                        pivotFractionX = if (containerSize.width > 0f) currentFrame.center.x / containerSize.width else 0.5f,
                        pivotFractionY = if (containerSize.height > 0f) currentFrame.center.y / containerSize.height else 0.5f
                    )
                }
                .pointerInput(containerSize, aspectRatio) {
                    detectDragGestures(
                        onDragStart = { position ->
                            val currentFrame = latestFrame ?: return@detectDragGestures
                            val mode = hitTestDragMode(position, currentFrame, cornerTouchRadius)
                            dragMode = mode
                            if (mode != null && mode != DRAG_WHOLE_FRAME) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDrag = { change, _ ->
                            val mode = dragMode ?: return@detectDragGestures
                            val currentFrame = latestFrame ?: return@detectDragGestures
                            val delta = change.position - change.previousPosition
                            val next = if (mode == DRAG_WHOLE_FRAME) {
                                currentFrame.movedInside(delta, containerSize)
                            } else {
                                scaleFrameFromOppositeCorner(
                                    anchorCorner = (mode + 2) % 4,
                                    pointer = change.position,
                                    frame = currentFrame,
                                    aspectRatio = aspectRatio,
                                    minWidth = minFrameWidth,
                                    bounds = containerSize
                                )
                            }
                            latestOnFrameChange(next)
                            change.consume()
                        },
                        onDragEnd = { dragMode = null },
                        onDragCancel = { dragMode = null }
                    )
                }
        ) {
            val currentFrame = frame ?: return@Canvas
            if (decorationsHidden) return@Canvas

            // 遮罩镂空：外矩形减去圆角框
            val outer = Path().apply { addRect(Rect(0f, 0f, size.width, size.height)) }
            val hole = frameShape.createOutline(currentFrame.size, layoutDirection, this).toAppPath()
                .apply { translate(currentFrame.topLeft) }
            val scrim = Path.combine(PathOperation.Difference, outer, hole)
            drawPath(scrim, color = Color.Black.copy(alpha = 0.46f))

            // 细白边框
            drawPath(hole, color = Color.White.copy(alpha = 0.95f), style = Stroke(width = borderStroke))

            // 三分网格
            val gridColor = Color.White.copy(alpha = 0.38f)
            for (step in 1..2) {
                val fraction = step / 3f
                val x = currentFrame.left + currentFrame.width * fraction
                drawLine(
                    color = gridColor,
                    start = Offset(x, currentFrame.top),
                    end = Offset(x, currentFrame.bottom),
                    strokeWidth = gridStroke
                )
                val y = currentFrame.top + currentFrame.height * fraction
                drawLine(
                    color = gridColor,
                    start = Offset(currentFrame.left, y),
                    end = Offset(currentFrame.right, y),
                    strokeWidth = gridStroke
                )
            }

            // 四角圆点手柄
            val dotRadius = with(density) { 6.dp.toPx() }
            frameCorners(currentFrame).forEach { corner ->
                drawCircle(Color.Black.copy(alpha = 0.22f), radius = dotRadius + borderStroke, center = corner)
                drawCircle(Color.White, radius = dotRadius, center = corner)
            }
        }
    }
}

private const val DRAG_WHOLE_FRAME = -1

/** 0=左上 1=右上 2=右下 3=左下；-1=整体拖动；null=未命中 */
private fun hitTestDragMode(position: Offset, frame: Rect, touchRadius: Float): Int? {
    frameCorners(frame).forEachIndexed { index, corner ->
        if (abs(position.x - corner.x) <= touchRadius && abs(position.y - corner.y) <= touchRadius) {
            return index
        }
    }
    return if (frame.contains(position)) DRAG_WHOLE_FRAME else null
}

private fun frameCorners(frame: Rect): List<Offset> = listOf(
    Offset(frame.left, frame.top),
    Offset(frame.right, frame.top),
    Offset(frame.right, frame.bottom),
    Offset(frame.left, frame.bottom)
)

private fun Rect.movedInside(delta: Offset, bounds: Size): Rect {
    val maxLeft = (bounds.width - width).coerceAtLeast(0f)
    val maxTop = (bounds.height - height).coerceAtLeast(0f)
    val newLeft = (left + delta.x).coerceIn(0f, maxLeft)
    val newTop = (top + delta.y).coerceIn(0f, maxTop)
    return Rect(newLeft, newTop, newLeft + width, newTop + height)
}

private fun Rect.fittedInside(bounds: Size): Rect {
    val fittedWidth = width.coerceAtMost(bounds.width)
    val fittedHeight = height.coerceAtMost(bounds.height)
    val newLeft = left.coerceIn(0f, (bounds.width - fittedWidth).coerceAtLeast(0f))
    val newTop = top.coerceIn(0f, (bounds.height - fittedHeight).coerceAtLeast(0f))
    return Rect(newLeft, newTop, newLeft + fittedWidth, newTop + fittedHeight)
}

/** 以对角为锚点等比缩放（保持 aspectRatio = 宽/高） */
private fun scaleFrameFromOppositeCorner(
    anchorCorner: Int,
    pointer: Offset,
    frame: Rect,
    aspectRatio: Float,
    minWidth: Float,
    bounds: Size
): Rect {
    val anchor = when (anchorCorner) {
        0 -> Offset(frame.left, frame.top)
        1 -> Offset(frame.right, frame.top)
        2 -> Offset(frame.right, frame.bottom)
        else -> Offset(frame.left, frame.bottom)
    }
    val towardRight = pointer.x >= anchor.x
    val towardBottom = pointer.y >= anchor.y
    var width = max(abs(pointer.x - anchor.x), abs(pointer.y - anchor.y) * aspectRatio)
    width = width.coerceIn(minWidth, bounds.width)
    width = width.coerceAtMost(bounds.height * aspectRatio)
    val height = width / aspectRatio
    val left = if (towardRight) anchor.x else anchor.x - width
    val top = if (towardBottom) anchor.y else anchor.y - height
    return Rect(left, top, left + width, top + height).fittedInside(bounds)
}
