@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 全自研 Apple Books / iOS 26 风格组件。
// 纯白通底、0.5dp 左缩进细线、44dp 热区、0.97f 按压弹簧回弹（无 Ripple）、零脏阴影。

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.LocalMotionEnabled
import ui.feice.mochi.shape.MochiRoundedRectangle

/** Apple Books 分组卡圆角：连续 16dp，无描边无阴影。 */
internal val ShelfCardShape = MochiRoundedRectangle(16.dp)

/** 书架列表 / 搜索结果的紧凑行高（64–72dp 区间）。 */
internal val ShelfListRowMinHeight = 68.dp

/** 所有按钮的最小触控热区。 */
internal val ShelfMinTouchTarget = 44.dp

internal val ShelfHairlineThickness = 0.5.dp

/**
 * 克制的按压缩放：0.97f、可中断 spring、无 Ripple。
 * 与 `combinedClickable(indication = null, interactionSource = ...)` 共用同一个 interactionSource。
 */
@Composable
internal fun Modifier.shelfPress(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    label: String = "shelfPress"
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = LocalMotionEnabled.current
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) pressedScale else 1f,
        animationSpec = if (motion) spring(dampingRatio = 0.72f, stiffness = 560f) else snap(),
        label = label
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** 0.5dp 极细横线；[startInset] 是文字列起点缩进。 */
@Composable
internal fun ShelfHairline(
    modifier: Modifier = Modifier,
    startInset: Dp = 16.dp,
    color: Color = AppColors.Divider
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = startInset)
            .height(ShelfHairlineThickness)
            .background(color)
    )
}

/** 44dp 圆形图标按钮：白底 + 0.5dp 细线 + 0.97f 弹簧按压反馈，无 Ripple。 */
@Composable
internal fun ShelfCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = ShelfMinTouchTarget,
    iconSize: Dp = 19.dp,
    container: Color = AppColors.CardBg,
    tint: Color = AppColors.TextPrimary,
    bordered: Boolean = true,
    onLongClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val alpha = if (enabled) 1f else 0.35f
    Box(
        modifier = modifier
            .size(size)
            .shelfPress(interactionSource, enabled = enabled, label = "shelfCircleButton")
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .background(container, CircleShape)
            .then(
                if (bordered) Modifier.border(0.5.dp, AppColors.Divider, CircleShape) else Modifier
            )
            .combinedClickable(
                enabled = enabled,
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
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(icon, contentDescription = null, modifier = Modifier.size(iconSize), tint = tint)
    }
}

/** 无底色、无边框的 44dp 工具栏图标按钮（双色文字按钮）。 */
@Composable
internal fun ShelfTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = AppColors.Accent,
    fontSize: Int = 16
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = ShelfMinTouchTarget)
            .shelfPress(interactionSource, enabled = enabled, label = "shelfTextButton")
            .clip(MochiRoundedRectangle(10.dp))
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = color.copy(alpha = if (enabled) 1f else 0.35f),
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 纯白通底分组卡：连续 16dp 圆角、零阴影、零描边。 */
@Composable
internal fun ShelfGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(ShelfCardShape)
            .background(AppColors.CardBg, ShelfCardShape),
        content = content
    )
}

/** 顶部圆角的主按钮（Mochi 胶囊样式之外的自研 Apple 实底胶囊）。 */
@Composable
internal fun ShelfPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val background = if (filled) AppColors.Accent else AppColors.BgGray
    val foreground = if (filled) Color.White else AppColors.TextPrimary
    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .shelfPress(interactionSource, enabled = enabled, label = "shelfPillButton")
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clip(CircleShape)
            .background(background, CircleShape)
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = foreground,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 一行菜单项的数据模型。 */
internal data class ShelfMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val selected: Boolean = false,
    val destructive: Boolean = false,
    val dividerBefore: Boolean = false,
    val sectionTitle: String? = null,
    val subtitle: String? = null,
    val enabled: Boolean = true,
    val onSelect: () -> Unit
)

/**
 * iOS 弹出菜单：纯白 16dp 圆角 + 0.5dp 左缩进细线 + 44dp 行高。
 * 直接挂在触发器所在 Box 内，与触发器右缘对齐。
 */
@Composable
internal fun ShelfPopupMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: List<ShelfMenuItem>,
    modifier: Modifier = Modifier,
    width: Dp = 232.dp
) {
    if (!expanded) return
    val offsetY = with(androidx.compose.ui.platform.LocalDensity.current) { 52.dp.roundToPx() }
    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, offsetY),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Column(
            modifier = modifier
                .width(width)
                .heightIn(max = 480.dp)
                .clip(MochiRoundedRectangle(16.dp))
                .background(AppColors.CardBg)
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(vertical = 4.dp)
        ) {
            items.forEachIndexed { index, item ->
                if (item.sectionTitle != null) {
                    if (index > 0) ShelfHairline(startInset = 16.dp)
                    Text(
                        text = item.sectionTitle,
                        color = AppColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp)
                    )
                } else if (item.dividerBefore && index > 0) {
                    ShelfHairline(startInset = 16.dp)
                }
                ShelfMenuItemRow(item = item, onClick = {
                    onDismiss()
                    item.onSelect()
                })
            }
        }
    }
}

@Composable
private fun ShelfMenuItemRow(item: ShelfMenuItem, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = if (pressed) AppColors.BgGray else Color.Transparent,
        label = "shelfMenuItemBg"
    )
    val foreground = when {
        !item.enabled -> AppColors.TextSecondary.copy(alpha = 0.45f)
        item.destructive -> AppColors.Destructive
        else -> AppColors.TextPrimary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ShelfMinTouchTarget)
            .background(bg)
            .combinedClickable(
                enabled = item.enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (item.icon != null) {
            ControlIcon(
                imageVector = item.icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (item.destructive) AppColors.Destructive else AppColors.TextPrimary
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = item.label,
                color = foreground,
                fontSize = 16.sp,
                fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.subtitle.isNullOrBlank()) {
                Text(
                    text = item.subtitle,
                    color = AppColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (item.selected) {
            Spacer(Modifier.width(8.dp))
            ControlIcon(
                imageVector = app.shufang.reader.ui.icons.AppIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = AppColors.Accent
            )
        }
    }
}

/** 居中分隔用的垂直泡点（空状态等极简场景）。 */
@Composable
internal fun ShelfSpacer(modifier: Modifier = Modifier, height: Dp = 12.dp) {
    Spacer(modifier.height(height))
}

/** 自研 Apple 风格分段胶囊（用于筛选，避免引入 M3 旧控件）。 */
@Composable
internal fun ShelfSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = CircleShape
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(shape)
            .background(AppColors.BgGray, shape)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val interactionSource = remember(label) { MutableInteractionSource() }
            val bg by animateColorAsState(
                targetValue = if (selected) AppColors.CardBg else Color.Transparent,
                label = "shelfSegmentBg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(shape)
                    .background(bg, shape)
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(index) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
