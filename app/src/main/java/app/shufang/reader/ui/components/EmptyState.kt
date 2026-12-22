package app.shufang.reader.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.icons.ControlIcon
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.theme.MochiTheme

/**
 * Centered placeholder for an empty page or list, built on mochi-compose [MochiEmptyState]
 * (iOS 26 ContentUnavailableView with its own blur-fade entrance): optional glyph, optional
 * title (falls back to [message]), explanatory line and an optional accent action.
 */
@Composable
internal fun EmptyState(
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    title: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = ShufangTheme.colors
    val iconSlot: (@Composable () -> Unit)? = if (icon != null) {
        {
            ControlIcon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(44.dp),
                tint = colors.textSecondary
            )
        }
    } else {
        null
    }
    val actionSlot: (@Composable () -> Unit)? = if (actionLabel != null && onAction != null) {
        {
            MochiButton(
                onClick = onAction,
                style = MochiButtonStyle.Filled,
                minHeight = 44.dp
            ) {
                Text(
                    text = actionLabel,
                    color = MochiTheme.colorScheme.onPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    } else {
        null
    }
    MochiEmptyState(
        title = title ?: message,
        modifier = modifier,
        message = title?.let { message },
        icon = iconSlot,
        action = actionSlot
    )
}
