@file:Suppress(
    "FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber",
    "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember",
    "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod", "TopLevelPropertyNaming"
)

package app.shufang.reader.ui.reader

// Modified by 随身书房 (2026-12-21): M2.2 阅读器 HUD 全量重写 —— 阅读器主屏 / PDF·CBZ / 听书 / 读完页
// 共用的 Apple Books（iOS 27）极简浮层组件。
// 口径：92% / 94% 实底磨砂 + 0.5dp 发丝线 + 44dp 热区 + 0.97f spring 按压回弹，无 Ripple、无手搓阴影。

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.components.LocalLiquidGlassContrastEnabled
import app.shufang.reader.ui.components.LocalLiquidGlassControlEdgeEnabled
import app.shufang.reader.ui.components.LocalLiquidGlassControlEdgeForceCanvas
import app.shufang.reader.ui.components.ios26OpticalEdgeBrush
import app.shufang.reader.ui.components.ios26StaticGlassLayers
import app.shufang.reader.ui.components.liquidGlassContrastScrim
import app.shufang.reader.ui.components.liquidGlassControlEdge
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalLiquidGlassCapability
import app.shufang.reader.ui.theme.LocalMotionEnabled
import ui.feice.mochi.shape.MochiRoundedRectangle

/** 阅读器 HUD 的光学常量：44dp 圆钮、0.5dp 发丝线、92%/94% 实底。 */
internal object ReaderChromeTokens {
    val TouchTarget = 44.dp
    val PillHeight = 40.dp
    val ActionHeight = 44.dp
    val ToolbarHeight = 58.dp
    val SmallIcon = 16.dp
    val RegularIcon = 19.dp
    val ButtonIcon = 18.dp
    val LargeIcon = 22.dp
    val Hairline = 0.5.dp
    val Gap = 8.dp
    val SmallGap = 6.dp
    val TinyGap = 4.dp
    val CardCorner = 16.dp
    val ThumbCorner = 6.dp
    val CapsuleCorner = 22.dp
    val SheetCorner = 24.dp
    val TopScrimHeight = 104.dp
    val BottomScrimHeight = 224.dp
    val CheckSize = 22.dp
    val OutlineIndentBase = 12.dp
    val OutlineIndentStep = 16.dp
    const val PressedScale = 0.97f
    const val RowPressedScale = 0.985f
    const val PressDamping = 0.72f
    const val PressStiffness = 560f
    const val FillAlpha = 0.94f
    const val SoftFillAlpha = 0.92f
    const val SecondaryAlpha = 0.62f
    const val HairlineAlpha = 0.12f
    const val QuietAlpha = 0.35f
    const val TintAlpha = 0.14f
    const val ScrimTopAlpha = 0.94f
    const val ScrimMidAlpha = 0.72f
    const val SolidAlpha = 1f
}

/** 听书页与读完页的专属中性色（纯白 / 冷灰 / OLED 黑，拒绝米黄与脏渐变）。 */
internal object ReaderChromePalette {
    /** HUD 冷白 / OLED 深灰基底（防透字 94% / 92% 叠加后仍 ≥ 88%）。 */
    val LightGlassBase = Color(0xFFF8F9FB)
    val DarkGlassBase = Color(0xFF1C1C1E)
    val TtsLightBackground = Color(0xFFF2F3F5)
    val TtsDarkBackground = Color(0xFF0E0F12)
    val TtsLightForeground = Color(0xFF1C1C1E)
    val TtsDarkForeground = Color(0xFFF5F7FA)
    val TtsLightPlaceholder = Color(0xFFD9DCE1)
    val TtsDarkPlaceholder = Color(0xFF2A2B30)
    val TtsLightIcon = Color(0xFF44596F)
    val TtsDarkIcon = Color(0xFF44596F)
    val TtsDefaultGlow = Color(0xFF7196A9)
    val TtsLightTintTop = Color(0xB8E4E9EE)
    val TtsLightTintBottom = Color(0xD9F6F7F9)
    val TtsDarkTintTop = Color(0xB00B0C10)
    val TtsDarkTintBottom = Color(0xD016171B)
    val TtsLightPillFill = Color(0x14000000)
    val TtsDarkPillFill = Color(0x1FFFFFFF)
    val TtsLightPillPressed = Color(0x24000000)
    val TtsDarkPillPressed = Color(0x33FFFFFF)
    val TtsWhite = Color(0xFFFFFFFF)
}

/**
 * 92% / 94% 实底磨砂：以当前阅读纸色推导纯白或深灰，并把旧玻璃 scrim 的色调减半带入，
 * 让浮层与正文同属一种光；墨水屏或强制实底时直接回到不透明卡片色。
 */
@Composable
internal fun readerChromeFill(
    paper: Color,
    scrim: Color = Color.Transparent,
    forceSolid: Boolean = false,
    soft: Boolean = false
): Color {
    if (LocalEInkMode.current || forceSolid) return AppColors.CardBg
    val dark = paper.luminance() < 0.4f
    val base = if (dark) ReaderChromePalette.DarkGlassBase else ReaderChromePalette.LightGlassBase
    val veil = scrim.copy(alpha = scrim.alpha * 0.5f)
    val tinted = if (scrim.alpha > 0f) veil.compositeOver(base) else base
    return tinted.copy(alpha = if (soft) ReaderChromeTokens.SoftFillAlpha else ReaderChromeTokens.FillAlpha)
}

/** 与 [readerChromeFill] 成对的文字 / 图标墨色。 */
@Composable
internal fun readerChromeContent(paper: Color, forceSolid: Boolean = false): Color {
    if (LocalEInkMode.current || forceSolid) return AppColors.TextPrimary
    return if (paper.luminance() < 0.4f) Color.White else Color(0xFF1C1C1E)
}

/**
 * R6（2026-12-23）阅读器 HUD 光学表面，与确认框共用同一套「无 backdrop 静态冷白 / 深色玻璃」语言：
 * - [readerChromeFill] 已给 94% / 92% 防透字实底，顶部冷白液面高光只会抬高不透明度；
 * - 顶部高光 → 透明 → 底部极淡冷灰压边，形成细腻层次，零暖黄、零投影；
 * - 0.5dp 光学棱边（[liquidGlassControlEdge]）替代生硬单线描边；光学能力不可用时退回渐变描边；
 * - 高对比模式叠加中性遮罩；墨水屏 / 强制实底（不透明容器）退回平实底 + 0.5dp 发丝线。
 * 只读绘制，不捕获、不提供任何 backdrop，不触碰 MochiMenuAnchorContent 无环守卫。
 */
@Composable
internal fun Modifier.readerChromeSurface(
    shape: Shape,
    container: Color,
    hairlineColor: Color? = null
): Modifier {
    val isDark = container.luminance() < 0.4f
    val edgeFallback = hairlineColor ?: (if (isDark) Color.White else Color.Black)
        .copy(alpha = ReaderChromeTokens.HairlineAlpha)
    val translucent = container.alpha < 0.99f
    if (!translucent) {
        return this
            .background(container, shape)
            .border(ReaderChromeTokens.Hairline, edgeFallback, shape)
    }
    val sheen = Color.White.copy(alpha = if (isDark) 0.08f else 0.26f)
    val shade = if (isDark) Color.Black.copy(alpha = 0.10f) else Color(0xFF9BA0A8).copy(alpha = 0.06f)
    val contrast = liquidGlassContrastScrim(LocalLiquidGlassContrastEnabled.current, container)
    val layered = this.ios26StaticGlassLayers(shape, container, sheen, shade, contrast)
    val opticalEdge = LocalLiquidGlassControlEdgeEnabled.current && LocalLiquidGlassCapability.current.supported
    return layered.then(
        if (opticalEdge) {
            Modifier.liquidGlassControlEdge(shape, container, isDark, LocalLiquidGlassControlEdgeForceCanvas.current)
        } else {
            Modifier.border(ReaderChromeTokens.Hairline, ios26OpticalEdgeBrush(isDark), shape)
        }
    )
}

/** 克制的按压缩放：0.97f、可中断 spring、无 Ripple。 */
@Composable
internal fun Modifier.readerPress(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = ReaderChromeTokens.PressedScale,
    label: String = "readerPress"
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = LocalMotionEnabled.current
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) pressedScale else 1f,
        animationSpec = if (motion) {
            spring(dampingRatio = ReaderChromeTokens.PressDamping, stiffness = ReaderChromeTokens.PressStiffness)
        } else {
            snap()
        },
        label = label
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 44dp 光学磨砂圆钮：94% 实底 + 0.5dp 发丝线 + 0.97f 按压回弹，无 Ripple。
 * [active] 时使用强调色着色底与墨色；[onLongClick] 提供轻触觉反馈。
 */
@Composable
internal fun ReaderChromeCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    container: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    accent: Color = AppColors.Accent,
    size: Dp = ReaderChromeTokens.TouchTarget,
    iconSize: Dp = ReaderChromeTokens.RegularIcon,
    hairlineColor: Color? = null,
    onLongClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val tint = if (active) accent else contentColor
    val fill = if (active) accent.copy(alpha = ReaderChromeTokens.TintAlpha).compositeOver(container) else container
    val edge = hairlineColor ?: if (active) accent.copy(alpha = 0.42f) else contentColor.copy(alpha = ReaderChromeTokens.HairlineAlpha)
    Box(
        modifier = modifier
            .size(size)
            .readerPress(interactionSource, enabled = enabled, label = "readerChromeCircleButton")
            .graphicsLayer { alpha = if (enabled) 1f else ReaderChromeTokens.QuietAlpha }
            .clip(CircleShape)
            .readerChromeSurface(CircleShape, fill, edge)
            .then(
                if (enabled) {
                    Modifier.combinedClickable(
                        enabled = true,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                        onLongClick = onLongClick?.let { callback ->
                            {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                callback()
                            }
                        }
                    )
                } else Modifier
            )
            .semantics {
                this.contentDescription = contentDescription
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(icon, contentDescription = null, modifier = Modifier.size(iconSize), tint = tint)
    }
}

/**
 * 通用胶囊 / 圆角浮层底板：94% 实底 + 0.5dp 发丝线 + 可选点击与 0.97f 按压反馈。
 */
@Composable
internal fun ReaderChromeCapsule(
    container: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hairlineColor: Color? = null,
    shape: Shape = CircleShape,
    onClick: (() -> Unit)? = null,
    contentDescription: String? = null,
    role: Role = Role.Button,
    contentAlignment: Alignment = Alignment.CenterStart,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val edge = hairlineColor ?: contentColor.copy(alpha = ReaderChromeTokens.HairlineAlpha)
    Box(
        modifier = modifier
            .readerPress(interactionSource, enabled = enabled && onClick != null, label = "readerChromeCapsule")
            .graphicsLayer { alpha = if (enabled) 1f else ReaderChromeTokens.QuietAlpha }
            .clip(shape)
            .readerChromeSurface(shape, container, edge)
            .then(
                if (onClick != null && enabled) {
                    Modifier.clickable(
                        enabled = true,
                        interactionSource = interactionSource,
                        indication = null,
                        role = role,
                        onClick = onClick
                    )
                } else Modifier
            )
            .then(
                if (contentDescription != null) {
                    Modifier.semantics {
                        this.contentDescription = contentDescription
                        if (!enabled) disabled()
                    }
                } else Modifier
            ),
        contentAlignment = contentAlignment,
        content = content
    )
}

/** 居中标题胶囊：40dp 高、94% 实底、0.5dp 发丝线，单行省略。 */
@Composable
internal fun ReaderChromeTitlePill(
    title: String,
    container: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 248.dp
) {
    ReaderChromeCapsule(
        modifier = modifier.widthIn(max = maxWidth).height(ReaderChromeTokens.PillHeight),
        container = container,
        contentColor = contentColor,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = contentColor,
            fontSize = AppType.Subhead,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

/** 0.5dp 发丝线。 */
@Composable
internal fun ReaderChromeHairline(
    color: Color,
    modifier: Modifier = Modifier,
    startInset: Dp = 0.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startInset)
            .height(ReaderChromeTokens.Hairline)
            .background(color)
    )
}

/** 带图标与文案的胶囊按钮（底栏动作、漫画方向开关等）；宽度不足时自动改为上下堆叠。 */
@Composable
internal fun ReaderChromeActionCapsule(
    icon: ImageVector,
    label: String,
    container: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    accent: Color = AppColors.Accent,
    minHeight: Dp = ReaderChromeTokens.ActionHeight,
    stacked: Boolean = false,
    hairlineColor: Color? = null,
    fontSize: TextUnit = AppType.Footnote
) {
    val interactionSource = remember { MutableInteractionSource() }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val labelWidth = with(density) {
        measurer.measure(
            text = label,
            style = LocalTextStyle.current.copy(fontSize = fontSize),
            softWrap = false,
            maxLines = 1
        ).size.width.toDp()
    }
    val tint = if (active) accent else contentColor
    val fill = if (active) accent.copy(alpha = ReaderChromeTokens.TintAlpha).compositeOver(container) else container
    val edge = hairlineColor ?: if (active) accent.copy(alpha = 0.42f) else contentColor.copy(alpha = ReaderChromeTokens.HairlineAlpha)
    Box(
        modifier = modifier
            .heightIn(min = minHeight)
            .readerPress(interactionSource, enabled = enabled, label = "readerChromeActionCapsule")
            .graphicsLayer { alpha = if (enabled) 1f else ReaderChromeTokens.QuietAlpha }
            .clip(CircleShape)
            .readerChromeSurface(CircleShape, fill, edge)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        enabled = true,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else Modifier
            )
            .semantics { if (!enabled) disabled() },
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            val useStack = stacked || labelWidth + 24.dp > maxWidth
            if (useStack) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ControlIcon(icon, contentDescription = null, modifier = Modifier.size(ReaderChromeTokens.ButtonIcon), tint = tint)
                    Text(
                        text = label,
                        color = tint,
                        fontSize = fontSize,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    ControlIcon(icon, contentDescription = null, modifier = Modifier.size(ReaderChromeTokens.ButtonIcon), tint = tint)
                    Spacer(Modifier.width(ReaderChromeTokens.SmallGap))
                    Text(
                        text = label,
                        color = tint,
                        fontSize = fontSize,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** 底部工具条里的单个图标 + 小字动作（PDF 批注 / 书签 / 笔记 / 调节 / 转文字）。 */
@Composable
internal fun ReaderChromeToolItem(
    icon: ImageVector,
    label: String,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    accent: Color = AppColors.Accent
) {
    val interactionSource = remember { MutableInteractionSource() }
    val tint = if (active) accent else contentColor
    Column(
        modifier = modifier
            .heightIn(min = ReaderChromeTokens.TouchTarget)
            .readerPress(interactionSource, enabled = enabled, label = "readerChromeToolItem")
            .graphicsLayer { alpha = if (enabled) 1f else ReaderChromeTokens.QuietAlpha }
            .clip(MochiRoundedRectangle(ReaderChromeTokens.CardCorner))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = label }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
    ) {
        ControlIcon(icon, contentDescription = null, modifier = Modifier.size(ReaderChromeTokens.RegularIcon), tint = tint)
        Text(
            text = label,
            color = tint,
            fontSize = AppType.Caption2,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 44dp 热区的纯文字按钮（错误页 / 读完页导航），无底色、无 Ripple。 */
@Composable
internal fun ReaderChromeTextButton(
    text: String,
    onClick: () -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = AppType.Body,
    fontWeight: FontWeight = FontWeight.Medium,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = ReaderChromeTokens.TouchTarget)
            .readerPress(interactionSource, enabled = enabled, label = "readerChromeTextButton")
            .graphicsLayer { alpha = if (enabled) 1f else ReaderChromeTokens.QuietAlpha }
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = color, fontSize = fontSize, fontWeight = fontWeight, maxLines = 1)
    }
}

/** 极简复选圆点（首次打开提示等），视觉 22dp、热区交给外层 44dp 行。 */
@Composable
internal fun ReaderChromeCheckDot(
    checked: Boolean,
    contentColor: Color,
    modifier: Modifier = Modifier,
    accent: Color = AppColors.Accent
) {
    Box(
        modifier = modifier
            .size(ReaderChromeTokens.CheckSize)
            .clip(CircleShape)
            .background(if (checked) accent else Color.Transparent, CircleShape)
            .border(
                ReaderChromeTokens.Hairline,
                if (checked) accent else contentColor.copy(alpha = 0.32f),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            ControlIcon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = Color.White
            )
        }
    }
}


/** 底部阅读辅助实底（94% 纸色，来自主题，无渐变底色）。 */
@Composable
internal fun ReaderChromeBottomScrim(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(ReaderChromeTokens.BottomScrimHeight)
            .background(color.copy(alpha = ReaderChromeTokens.FillAlpha))
    )
}

/** 细线进度环（PDF 转电子书进度等），带中心内容槽。 */
@Composable
internal fun ReaderChromeProgressRing(
    progress: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 4.dp,
    content: @Composable () -> Unit = {}
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (progress > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}
