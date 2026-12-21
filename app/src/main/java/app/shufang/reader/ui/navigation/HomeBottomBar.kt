@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.shufang.reader.ui.navigation

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import app.shufang.reader.ui.components.TabMenuMotion
import app.shufang.reader.ui.components.TabMenuState
import app.shufang.reader.ui.components.smoothstep
import app.shufang.reader.ui.components.tabMenuPanelHeight
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.shufang.reader.ui.components.FloatingImportButton
import app.shufang.reader.ui.components.FloatingImportButtonSize
import app.shufang.reader.ui.components.FloatingTabBar
import app.shufang.reader.ui.components.LiquidGlassMenuItem
import app.shufang.reader.ui.components.currentFloatingBarMaterial
import app.shufang.reader.ui.components.floatingTabBarHeight
import app.shufang.reader.ui.components.floatingTabBarImportReserve
import app.shufang.reader.ui.components.floatingTabBarStartPadding
import app.shufang.reader.ui.listening.ListeningMiniPlayer
import app.shufang.reader.ui.listening.ListeningMiniPlayerHeight
import app.shufang.reader.ui.listening.ListeningMiniPlayerUiState
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import com.kyant.backdrop.Backdrop
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt

/** Gap between the listening capsule and the tab row when the bar is expanded. */
val HomeBarPlayerGap: Dp = 8.dp
/** Bottom room the main tab pages reserve for the listening capsule above the tabs. */
val HomeBarPlayerReserve: Dp = ListeningMiniPlayerHeight + HomeBarPlayerGap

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

