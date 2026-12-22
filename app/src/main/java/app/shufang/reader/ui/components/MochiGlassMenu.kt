@file:Suppress("MaxLineLength", "MagicNumber", "LongMethod", "CyclomaticComplexMethod", "FunctionNaming", "MatchingDeclarationName")

package app.shufang.reader.ui.components

// 随身书房 2026-12-22：全 App 弹出菜单统一升级为 mochi-compose 液态玻璃菜单。
// 面板由官方 MochiPopoverBox（GlassRole.Menu 厚实玻璃采样 + 边缘高光 + 柔影 + 弹簧开合）绘制，
// 内部保持 iOS UIMenu 质感：44dp 紧凑行高、分组小标题、0.5dp 缩进细线、图标、对勾、危险色、可滚动上限。

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiPopoverBox
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

/** 菜单项模型（供全部 mochi 液态玻璃弹出菜单共用）。 */
@Immutable
internal data class MochiGlassMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val selected: Boolean = false,
    val destructive: Boolean = false,
    val dividerBefore: Boolean = false,
    val groupTitle: String? = null,
    val subtitle: String? = null,
    val enabled: Boolean = true,
    val trailingChevron: Boolean = false,
    val submenu: List<MochiGlassMenuItem>? = null,
    val onClick: () -> Unit = {}
)

private val MenuRowShape = MochiRoundedRectangle(14.dp)
private val MenuRowMinHeight = 44.dp
private val MenuPanelPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)

/**
 * iOS 26/27 风格的 mochi-compose 液态玻璃弹出菜单。
 *
 * 面板就是官方 [MochiPopoverBox]：Thick 液态玻璃实时采样 + 边缘高光 + 柔影 + 弹簧开合，
 * 自动避让屏幕边缘并支持点外面 / 返回键关闭。[anchor] 为触发控件本体，放在调用方布局流里。
 */
@Composable
internal fun MochiGlassPopupMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<MochiGlassMenuItem>,
    modifier: Modifier = Modifier,
    width: Dp = 244.dp,
    maxHeight: Dp = 480.dp,
    align: MochiAlign = MochiAlign.End,
    anchorCornerRadius: Dp = 22.dp,
    anchor: @Composable () -> Unit
) {
    // 二级折叠：点开带 submenu 的行时在同一玻璃面板内下钻，关闭后自动回到顶层。
    var openSubmenuIndex by remember(expanded) { mutableStateOf<Int?>(null) }
    ProvideMochiMenuBackdrop(expanded) {
        MochiPopoverBox(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            popover = {
                val openItem = openSubmenuIndex?.let { items.getOrNull(it) }
                val submenu = openItem?.submenu
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxHeight)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (openItem != null && submenu != null) {
                        MochiGlassMenuRow(
                            item = MochiGlassMenuItem(
                                label = openItem.label,
                                icon = AppIcons.CaretLeft
                            ),
                            onClick = { openSubmenuIndex = null }
                        )
                        MochiMenuHairline()
                        submenu.forEach { sub ->
                            MochiGlassMenuRow(item = sub, onClick = {
                                onExpandedChange(false)
                                sub.onClick()
                            })
                        }
                    } else {
                        items.forEachIndexed { index, item ->
                            if (item.groupTitle != null) {
                                if (index > 0) MochiMenuHairline()
                                Text(
                                    text = item.groupTitle,
                                    color = AppColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
                                )
                            } else if (item.dividerBefore && index > 0) {
                                MochiMenuHairline()
                            }
                            MochiGlassMenuRow(item = item, onClick = {
                                if (item.submenu != null) {
                                    openSubmenuIndex = index
                                } else {
                                    onExpandedChange(false)
                                    item.onClick()
                                }
                            })
                        }
                    }
                }
            },
            modifier = modifier,
            width = width,
            align = align,
            anchorCornerRadius = anchorCornerRadius,
            contentPadding = MenuPanelPadding,
            // 锚点画在页面录制层内，必须屏蔽页面背景源，防止玻璃锚点自采样形成 RenderNode 环；
            // 菜单浮层面板在兄弟 OverlayHost 中，仍用外层 ProvideMochiMenuBackdrop 提供的页面源真折射。
            anchor = { MochiMenuAnchorContent { anchor() } }
        )
    }
}

/** 0.5dp 左缩进细线（玻璃菜单内保持清晰可见的次级分隔）。 */
@Composable
private fun MochiMenuHairline() {
    val dark = MochiTheme.colorScheme.isDark
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp)
            .height(0.5.dp)
            .background(AppColors.TextPrimary.copy(alpha = if (dark) 0.16f else 0.1f))
    )
}

/** 单行 / 双行菜单项：44dp 紧凑行高 + 圆角按压高光 + 图标 / 标题 / 副标题 / 对勾 / 危险色。 */
@Composable
internal fun MochiGlassMenuRow(
    item: MochiGlassMenuItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val dark = MochiTheme.colorScheme.isDark
    val highlight by animateColorAsState(
        targetValue = if (pressed && item.enabled) {
            AppColors.TextPrimary.copy(alpha = if (dark) 0.14f else 0.08f)
        } else {
            Color.Transparent
        },
        label = "mochiGlassMenuRowHighlight"
    )
    val foreground = when {
        !item.enabled -> AppColors.TextSecondary.copy(alpha = 0.5f)
        item.destructive -> AppColors.Destructive
        else -> AppColors.TextPrimary
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MenuRowMinHeight)
            .clip(MenuRowShape)
            .background(highlight, MenuRowShape)
            .clickable(
                enabled = item.enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (item.icon != null) {
            ControlIcon(
                imageVector = item.icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (item.destructive) AppColors.Destructive else foreground
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = item.label,
                color = foreground,
                fontSize = 15.sp,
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
                imageVector = AppIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = AppColors.Accent
            )
        }
        if (item.trailingChevron || item.submenu != null) {
            Spacer(Modifier.width(6.dp))
            ControlIcon(
                imageVector = AppIcons.CaretRight,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = AppColors.TextSecondary
            )
        }
    }
}
