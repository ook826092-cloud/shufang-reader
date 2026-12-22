package app.shufang.reader.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.theme.AppColors

/**
 * Status-bar scrim for scrolling pages: opaque window colour at the top edge, held behind the
 * toolbar and fading to transparent at [height]. Shares the progressive scrim pipeline (e-ink /
 * reduced-transparency safe) instead of a bespoke colour gradient.
 */
@Suppress("FunctionNaming")
@Composable
fun StatusGradientOverlay(
    modifier: Modifier = Modifier,
    height: Dp = 96.dp
) {
    ProgressiveTopScrim(
        strength = 1f,
        modifier = modifier,
        bandHeight = height,
        tint = AppColors.WindowBg,
        solidFraction = 0.55f
    )
}
