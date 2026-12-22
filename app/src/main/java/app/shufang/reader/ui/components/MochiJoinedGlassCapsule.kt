@file:Suppress("FunctionNaming", "MagicNumber", "MaxLineLength", "MatchingDeclarationName", "LongMethod")

package app.shufang.reader.ui.components

// Modified by 随身书房 (2026-12-22): iOS 27 视觉精雕 —— 全 App 通用「联体液态玻璃胶囊」。
// 采用 mochi-compose 官方 MochiBarGroup + MochiBarGroupItem（iOS 26 顶栏按钮共用一个胶囊：
// 44dp 热区、按压弹簧形变 + 按压高光），在相邻按钮之间补一条极淡 0.5dp 竖向分割细线。
// 绝不向胶囊提供 mochi 背景源，避免重蹈 LocalMochiBackdrop 自引用录制闪退（e5ef717）。

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.theme.MochiTheme

/** 联体胶囊中的单个按钮项（图标 + 无障碍描述 + 点击回调）。 */
@Immutable
internal data class MochiJoinedCapsuleItem(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val tint: Color = Color.Unspecified,
    val contentKey: Any? = null
)

private val JoinedCapsuleDividerHeight = 18.dp
private val JoinedCapsuleDividerWidth = 0.5.dp

/**
 * 联体液态玻璃胶囊：把右上角多个散落圆钮无缝合并成一颗冰雕质感的圆角胶囊。
 *
 * 底座直接使用 mochi-compose 官方 [MochiBarGroup] + [MochiBarGroupItem]：
 * 每一项 44dp 热区，整颗胶囊按压时带弹簧缩微与柔光；相邻两项之间以极淡 0.5dp 竖向细线分隔。
 * 不读取也不提供 mochi 背景源（保持与独立 [ui.feice.mochi.basic.MochiBarIconButton] 一致的实底玻璃质感）。
 *
 * @param items 从左到右排列的按钮项（至少 2 项才能体现联体效果；0 项时不发射任何节点）
 * @param modifier 胶囊整体修饰符
 * @param iconSize 图标尺寸（默认 20dp，与顶栏圆钮一致）
 * @param useLiquidGlass 为 true 时改用 app 统一 iOS 26 玻璃管线（[LiquidGlassSurface] 半透明白 +
 *   顶部高光 + 0.5dp 光学棱边）；它只读 kyant backdrop，不读 mochi LocalMochiBackdrop，
 *   因此不会破坏 MochiMenuAnchorContent 的无环守卫。默认 false 保持既有 [MochiBarGroup] 行为。
 */
@Composable
internal fun MochiJoinedGlassCapsule(
    items: List<MochiJoinedCapsuleItem>,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    useLiquidGlass: Boolean = false
) {
    if (items.isEmpty()) return
    val dark = MochiTheme.colorScheme.isDark
    val dividerColor = AppColors.TextPrimary.copy(alpha = if (dark) 0.16f else 0.10f)
    if (useLiquidGlass) {
        LiquidGlassSurface(
            shape = CircleShape,
            fallbackColor = ios26GlassBase(),
            contentScrimColor = ios26GlassHighlight(),
            forceGlass = true,
            controlEdge = true,
            modifier = modifier,
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                items.forEachIndexed { index, item ->
                    if (index > 0) {
                        Box(
                            Modifier
                                .width(JoinedCapsuleDividerWidth)
                                .height(JoinedCapsuleDividerHeight)
                                .background(dividerColor)
                        )
                    }
                    val interaction = remember(item.contentKey) { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .shelfPress(
                                interaction,
                                enabled = item.enabled,
                                pressedScale = 0.97f,
                                label = "joinedGlassCapsuleItem"
                            )
                            .clip(CircleShape)
                            .combinedClickable(
                                enabled = item.enabled,
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Button,
                                onClick = item.onClick
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        ControlIcon(
                            imageVector = item.icon,
                            contentDescription = item.contentDescription,
                            modifier = Modifier.size(iconSize),
                            tint = if (item.tint == Color.Unspecified) AppColors.TextPrimary else item.tint
                        )
                    }
                }
            }
        }
        return
    }
    MochiBarGroup(modifier = modifier) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                Box(
                    Modifier
                        .width(JoinedCapsuleDividerWidth)
                        .height(JoinedCapsuleDividerHeight)
                        .background(dividerColor)
                )
            }
            MochiBarGroupItem(
                onClick = item.onClick,
                enabled = item.enabled,
                contentKey = item.contentKey
            ) {
                ControlIcon(
                    imageVector = item.icon,
                    contentDescription = item.contentDescription,
                    modifier = Modifier.size(iconSize),
                    tint = if (item.tint == Color.Unspecified) AppColors.TextPrimary else item.tint
                )
            }
        }
    }
}
