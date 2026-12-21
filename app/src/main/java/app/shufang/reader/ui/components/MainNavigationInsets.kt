package app.shufang.reader.ui.components

import android.annotation.SuppressLint
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Where the main tab pages must leave room for navigation chrome. The bottom dock keeps the
 * pages' own bottom spacing and may reserve extra bottom room for the listening accessory.
 */
data class MainNavigationInsets(
    val start: Dp = 0.dp,
    val bottomBar: Boolean = true,
    /** Extra bottom room for the listening mini player while it is shown above the tabs. */
    val bottomAccessory: Dp = 0.dp
)

@SuppressLint("ComposeCompositionLocalUsage")
val LocalMainNavigationInsets = staticCompositionLocalOf { MainNavigationInsets() }
