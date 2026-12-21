@file:Suppress("FunctionNaming", "MagicNumber", "MaxLineLength", "UnusedParameter", "CyclomaticComplexMethod")

package app.shufang.reader.ui.components

// Modified by 随身书房 (2026-12-21): M2 清理尾巴 —— 非玻璃分支淘汰 Material 3 TextButton，
// 统一走 mochi-compose MochiButton（按压回弹、无 Ripple），按原 shape 映射胶囊或圆角。

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CornerBasedShape
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalAppTheme
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle

@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = AppRoundedCornerShape(50),
    tintedColor: Color? = null,
    /** Retained for source compatibility; transparent buttons use their glass rim for depth. */
    prominentShadow: Boolean = false,
    contentColor: Color = if (tintedColor != null) AppColors.OnAccent else AppColors.TextPrimary,
    /** Optional decoration for controls that share a local surface treatment. */
    decorationModifier: Modifier? = null,
    /** Smaller visual capsule for dense filter rows; other buttons keep their default size. */
    compact: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val density = LocalDensity.current
    val textHeight = with(density) { AppType.BodySmall.toDp() }
    val minHeight = maxOf(if (compact) 32.dp else 44.dp, textHeight * 1.5f + if (compact) 8.dp else 12.dp)
    val minWidth = if (compact) 0.dp else maxOf(72.dp, textHeight * 2f + 24.dp)
    val horizontalPadding = if (compact) 10.dp else 12.dp
    val verticalPadding = if (compact) 4.dp else 6.dp

    if (!isLiquidGlass) {
        val style = if (tintedColor != null) MochiButtonStyle.Filled else MochiButtonStyle.Text
        val base = MochiButtonDefaults.colors(style)
        val colors = if (tintedColor != null) {
            base.copy(
                container = tintedColor,
                content = contentColor,
                disabledContainer = tintedColor.copy(alpha = 0.38f),
                disabledContent = AppColors.TextSecondary
            )
        } else {
            base.copy(
                content = contentColor,
                disabledContent = AppColors.TextSecondary
            )
        }
        val cornerPx = (shape as? CornerBasedShape)?.topStart?.toPx(Size.Zero, density) ?: 0f
        val radiusDp = with(density) { cornerPx.toDp() }
        val cornerRadius = radiusDp.takeIf { it > 0.dp && it < 24.dp }
        MochiButton(
            onClick = onClick,
            enabled = enabled,
            style = style,
            colors = colors,
            cornerRadius = cornerRadius,
            modifier = modifier
                .heightIn(min = minHeight)
                .widthIn(min = minWidth)
                .semantics(mergeDescendants = true) {},
            minHeight = minHeight,
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = verticalPadding),
            content = content
        )
        return
    }

    LiquidGlassSurface(
        controlEdge = true,
        shape = shape,
        fallbackColor = tintedColor ?: AppColors.CardBg,
        contentScrimColor = if (tintedColor == null) {
            AppColors.CardBg.copy(alpha = 0.24f)
        } else {
            Color.Transparent
        },
        tintColor = tintedColor,
        enabled = enabled,
        onClick = onClick,
        decorationModifier = decorationModifier ?: Modifier,
        modifier = modifier
            .heightIn(min = minHeight)
            .widthIn(min = minWidth)
            .alpha(if (enabled) 1f else 0.48f)
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(
                modifier = Modifier
                    .heightIn(min = minHeight)
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

@Composable
fun LiquidGlassTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tintedColor: Color? = null,
    prominentShadow: Boolean = false,
    contentColor: Color = if (tintedColor != null) AppColors.OnAccent else AppColors.TextPrimary
) {
    LiquidGlassButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        tintedColor = tintedColor,
        prominentShadow = prominentShadow,
        contentColor = contentColor
    ) {
        LumiMorphText(
            text = text,
            color = contentColor,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
