package app.shufang.reader.ui.components

// Modified by 随身书房 (2026-12-21): M2 Apple HIG 换血 —— 去掉 Material 3 DropdownMenu 的灰底圆角大弹窗，
// 改为 iOS 风格的纯白浮层菜单：14dp 连续圆角、0.5dp 细线、无阴影、胶囊行高，锚点下方右对齐弹出。

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppType

private val DropdownMenuCorner = 14.dp

private class IosMenuPositionProvider(
    private val offset: IntOffset,
    private val layoutDirection: LayoutDirection
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: androidx.compose.ui.unit.IntRect,
        windowSize: androidx.compose.ui.unit.IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: androidx.compose.ui.unit.IntSize
    ): IntOffset {
        val endAlignedX = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.right - popupContentSize.width
        } else {
            anchorBounds.left
        }
        val x = (endAlignedX + offset.x)
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val below = anchorBounds.bottom + offset.y
        val y = if (below + popupContentSize.height <= windowSize.height || below <= anchorBounds.top) {
            below
        } else {
            (anchorBounds.top - popupContentSize.height - offset.y).coerceAtLeast(0)
        }
        return IntOffset(x, y)
    }
}

/**
 * iOS-style pull-down menu used by legacy slot-based call sites.
 * The container is a white continuous-rounded card with a hairline; no Material tonal shadow.
 */
@Composable
internal fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit
) {
    if (!expanded) return
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val pxOffset = with(density) { IntOffset(offset.x.roundToPx(), offset.y.roundToPx()) }
    val baseTextStyle = LocalTextStyle.current
    val shape = AppRoundedCornerShape(DropdownMenuCorner)
    Popup(
        popupPositionProvider = IosMenuPositionProvider(pxOffset, layoutDirection),
        onDismissRequest = onDismissRequest,
        properties = properties
    ) {
        CompositionLocalProvider(
            LocalContentColor provides AppColors.TextPrimary,
            LocalTextStyle provides baseTextStyle.copy(fontSize = AppType.Body, color = AppColors.TextPrimary)
        ) {
            Column(
                modifier = modifier
                    .widthIn(min = 168.dp, max = 288.dp)
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
                    .clip(shape)
                    .background(AppColors.CardBg, shape)
                    .border(0.5.dp, AppColors.Divider, shape)
                    .padding(vertical = 6.dp),
                content = content
            )
        }
    }
}
