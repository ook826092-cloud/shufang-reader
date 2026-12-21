package app.shufang.reader.ui.home

import androidx.compose.foundation.border
import app.shufang.reader.ui.theme.usesFlatLumiChrome
import app.shufang.reader.ui.theme.LocalUseMaterial3Theme
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.animation.cardPressEffect
import app.shufang.reader.ui.components.shufangCardSurface
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppFeaturedCard
import app.shufang.reader.ui.theme.themedControls
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.cardOutline
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.LocalLiquidGlassCapability
import app.shufang.reader.ui.theme.LocalReduceTransparency
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur

/** Blur only the page behind a default cover; the cover, labels and controls stay sharp. */
@Composable
internal fun ContinueReadingCardFrame(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    frostedBackdrop: Backdrop? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val expressive = LocalUseMaterial3Theme.current
    val flat = usesFlatLumiChrome()
    val scheme = MaterialTheme.colorScheme
    val customization = themedControls()
    val corner = customization?.featuredCardCorner(AppFeaturedCard.ContinueReading)
    val shape = if (corner != null) AppRoundedCornerShape(corner)
        else if (expressive) MaterialTheme.shapes.extraLarge else AppRoundedCornerShape(AppRadius.lg)
    val edge = customization?.featuredCardEdge(AppFeaturedCard.ContinueReading, shape)
    val useFrostedSurface = !expressive && !flat && frostedBackdrop != null && LocalLiquidGlassCapability.current.supported &&
        !LocalEInkMode.current && !LocalReduceTransparency.current
    val dark = LocalIsDarkTheme.current
    val tint = if (dark) Color(0xFF181A20).copy(alpha = 0.32f)
        else Color.White.copy(alpha = 0.22f)
    val surface = when {
        expressive -> Modifier.background(scheme.primaryContainer)
        flat -> Modifier.background(lerp(AppColors.CardBg, AppColors.Accent, 0.07f))
        useFrostedSurface -> Modifier.drawBackdrop(
            backdrop = requireNotNull(frostedBackdrop),
            shape = { shape },
            effects = { blur(20.dp.toPx()) },
            highlight = null,
            onDrawSurface = { drawRect(tint) }
        ).border(0.5.dp, (if (dark) Color.Black else Color.White).copy(alpha = 0.70f), shape)
        else -> Modifier.shufangCardSurface(shape = shape, showOutline = false, featured = AppFeaturedCard.ContinueReading)
    }
    Box(
        modifier.fillMaxWidth()
            // Transform the surface and its mask together with the cover. Scaling only the
            // content exposes the unscaled white card underneath along all four edges.
            .cardPressEffect()
            .then(if (flat || expressive) Modifier else Modifier.shadow(12.dp, shape,
                ambientColor = AppColors.CardShadow, spotColor = AppColors.CardShadow))
            .then(edge ?: Modifier.cardOutline(shape, includeLiquidGlass = true))
            .clip(shape)
            .then(surface)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick),
        content = content
    )
}
