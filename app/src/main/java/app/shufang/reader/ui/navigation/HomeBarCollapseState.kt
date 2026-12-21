@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.shufang.reader.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Bottom room the main tab pages reserve for the listening capsule above the dock (56dp + 8dp gap). */
val HomeBarPlayerReserve: Dp = 64.dp

/**
 * Collapses the home bar while the user scrolls down a tab page and restores it on the way
 * back up, like the Apple Music tab bar with its now-playing accessory. Only vertical scrolling
 * counts; a short travel in one direction is required so small jitters do not toggle it.
 */
@Stable
class HomeBarCollapseState(private val thresholdPx: Float) {
    var collapsed by mutableStateOf(false)
        private set

    /** Collapsing only makes sense while there is a listening capsule to move inline. */
    var enabled: Boolean = false
        set(value) {
            field = value
            if (!value) expand()
        }

    private var travel = 0f

    /**
     * [consumedY] is the scroll a page actually performed (negative when its content moves up,
     * i.e. the user reads further down); [availableY] > 0 means a pull past the top edge.
     */
    @Suppress("ReturnCount")
    fun onVerticalScroll(consumedY: Float, availableY: Float) {
        if (!enabled) return
        if (availableY > 0f && consumedY >= 0f) {
            expand()
            return
        }
        if (consumedY == 0f) return
        // Restart the measurement whenever the direction flips.
        if (travel != 0f && (travel < 0f) != (consumedY < 0f)) travel = 0f
        travel += consumedY
        if (travel <= -thresholdPx) {
            collapsed = true
            travel = 0f
        } else if (travel >= thresholdPx) {
            collapsed = false
            travel = 0f
        }
    }

    fun expand() {
        collapsed = false
        travel = 0f
    }

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            onVerticalScroll(consumed.y, available.y)
            return Offset.Zero
        }
    }
}

@Composable
fun rememberHomeBarCollapseState(): HomeBarCollapseState {
    val thresholdPx = with(LocalDensity.current) { 24.dp.toPx() }
    return remember(thresholdPx) { HomeBarCollapseState(thresholdPx) }
}
