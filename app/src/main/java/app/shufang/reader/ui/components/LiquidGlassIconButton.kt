@file:Suppress("FunctionNaming", "MagicNumber", "MaxLineLength", "UnusedParameter")

package app.shufang.reader.ui.components

import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.icons.AppIcons

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppThemeControl
import app.shufang.reader.ui.theme.LocalAppTheme
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.themedControls
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton

@Composable
fun LiquidGlassIconButton(
    imageVector: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 20.dp,
    contentColor: Color = AppColors.TextPrimary,
    normalContainerColor: Color = Color.Transparent,
    liquidContainerColor: Color = AppColors.CardBg,
    liquidScrimColor: Color? = null,
    /** Retained for source compatibility; toolbar parents own the button's position. */
    settingsBackButton: Boolean = false,
    /** Disable the liquid-glass press stretch/highlight while keeping the click action. */
    pressFeedbackEnabled: Boolean = true,
    enabled: Boolean = true,
    forceFallback: Boolean = false
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !forceFallback
    val isDark = LocalIsDarkTheme.current
    val role = when (imageVector) {
        AppIcons.ArrowLeft, AppIcons.ArrowRight -> AppThemeControl.Back
        AppIcons.MagnifyingGlass -> AppThemeControl.Search
        AppIcons.Gear -> AppThemeControl.Settings
        AppIcons.Check, AppIcons.CheckFilled -> AppThemeControl.Save
        else -> AppThemeControl.RoundButton
    }
    val decoration = themedControls()?.controlDecoration(role, CircleShape)
    val ink = decoration?.ink?.takeOrElse { contentColor } ?: contentColor
    val artwork = (decoration?.surface ?: Modifier).then(
        if (decoration?.outline == true) Modifier.border(1.dp, AppColors.Divider, CircleShape) else Modifier
    )
    if (!isLiquidGlass) {
        // M2 清理尾巴：不再退回 Material 3 IconButton，统一用 mochi-compose MochiIconButton。
        val transparent = normalContainerColor == Color.Transparent
        val style = if (transparent) MochiButtonStyle.Text else MochiButtonStyle.Tonal
        val base = MochiButtonDefaults.colors(style)
        val colors = base.copy(
            container = if (transparent) Color.Transparent else normalContainerColor,
            content = ink,
            disabledContainer = if (transparent) Color.Transparent else normalContainerColor.copy(alpha = 0.38f),
            disabledContent = ink.copy(alpha = 0.38f)
        )
        MochiIconButton(
            onClick = onClick,
            modifier = modifier.semantics(mergeDescendants = true) {},
            enabled = enabled,
            style = style,
            colors = colors,
            size = size
        ) {
            Box(
                modifier = if (decoration == null) Modifier else Modifier.fillMaxSize().then(artwork),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(
                    imageVector = imageVector,
                    contentDescription = contentDescription,
                    tint = ink,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
        return
    }

    val resolvedScrim = liquidScrimColor?.let { color ->
        if (isDark) {
            lerp(color, Color.White, 0.14f).copy(
                alpha = (color.alpha * 0.84f).coerceIn(0.52f, 0.72f)
            )
        } else {
            color
        }
    }
    LiquidGlassSurface(
        controlEdge = decoration?.outline != false,
        shape = CircleShape,
        fallbackColor = liquidContainerColor,
        // Keep the sampled backdrop visible, but always place the button's own
        // surface color over it so icon buttons do not become raw background cut-outs.
        contentScrimColor = resolvedScrim ?: liquidContainerColor.copy(
            alpha = 0.24f
        ),
        interactive = pressFeedbackEnabled,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier.size(size),
        decorationModifier = Modifier
    ) {
        Box(
            modifier = if (decoration == null) Modifier else Modifier.size(size).then(artwork),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(imageVector, contentDescription,
                tint = if (!enabled && decoration != null) ink.copy(alpha = 0.38f) else ink,
                modifier = Modifier.size(iconSize))
        }
    }
}
