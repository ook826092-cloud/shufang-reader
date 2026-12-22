@file:Suppress("MaxLineLength", "MagicNumber", "LongMethod", "FunctionNaming")

package app.shufang.reader.ui.components

// Modified by 随身书房 (2026-12-22): 全 App 下拉菜单换成 mochi-compose 液态玻璃 MochiPopoverBox
// （Thick 液态玻璃实时采样 + 边缘高光 + 柔影 + 弹簧开合），行由 iOS UIMenu 风格的 AppDropdownMenuItem 渲染：
// 44dp 紧凑行高、圆角按压高光、图标 / 对勾 / 危险色 / 禁用态，告别纯白平板与 Material DropdownMenuItem。

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiPopoverBox
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

private val AppMenuRowCorner = 12.dp
private val AppMenuRowMinHeight = 44.dp
private val AppMenuPanelPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)

/**
 * iOS 26/27 风格的液态玻璃下拉菜单：官方 [MochiPopoverBox] 玻璃面板 + 可滚动内容。
 * [anchor] 为触发控件本体（放在调用方布局流里），面板右对齐触发器并自动避让屏幕边缘。
 */
@Composable
internal fun AppDropdownMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    anchor: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 220.dp,
    maxHeight: Dp = 380.dp,
    anchorCornerRadius: Dp = 18.dp,
    contentPadding: PaddingValues = AppMenuPanelPadding,
    content: @Composable ColumnScope.() -> Unit
) {
    ProvideMochiMenuBackdrop(expanded) {
        MochiPopoverBox(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            popover = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxHeight)
                        .verticalScroll(rememberScrollState())
                ) {
                    content()
                }
            },
            modifier = modifier,
            width = width,
            align = MochiAlign.End,
            anchorCornerRadius = anchorCornerRadius,
            contentPadding = contentPadding,
            // 锚点在页面录制层内：强制 LocalMochiBackdrop = null（见 MochiMenuBackdrop.kt 无环证明）。
            anchor = { MochiMenuAnchorContent { anchor() } }
        )
    }
}

/** iOS UIMenu 风格菜单行（替代 Material 3 DropdownMenuItem）。 */
@Composable
internal fun AppDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
    destructive: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val dark = MochiTheme.colorScheme.isDark
    val highlight by animateColorAsState(
        targetValue = if (pressed && enabled) {
            AppColors.TextPrimary.copy(alpha = if (dark) 0.14f else 0.08f)
        } else {
            Color.Transparent
        },
        label = "appDropdownMenuItemBg"
    )
    val contentColor = when {
        !enabled -> AppColors.TextSecondary.copy(alpha = 0.5f)
        destructive -> AppColors.Destructive
        else -> AppColors.TextPrimary
    }
    val shape = remember { MochiRoundedRectangle(AppMenuRowCorner) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppMenuRowMinHeight)
            .clip(shape)
            .background(highlight, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides contentColor) { leadingIcon() }
            Spacer(Modifier.width(10.dp))
        }
        Box(Modifier.weight(1f)) {
            CompositionLocalProvider(
                LocalContentColor provides contentColor,
                LocalTextStyle provides LocalTextStyle.current.copy(color = contentColor)
            ) {
                text()
            }
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            ControlIcon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = AppColors.Accent
            )
        }
        if (trailingIcon != null) {
            Spacer(Modifier.width(6.dp))
            CompositionLocalProvider(LocalContentColor provides contentColor) { trailingIcon() }
        }
    }
}
