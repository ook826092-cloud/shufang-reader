@file:Suppress("FunctionNaming")
package app.shufang.reader.ui.components

// Modified by 随身书房 (2026-12-21): M2 Apple HIG 换血 —— 底栏 Sheet 全部改走 mochi-compose MochiSheet
// （顶圆底方分档抽屉、grabber、跟手拖动、弹簧吸附、预见式返回），不再退回 Material 3 ModalBottomSheet。

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.rememberMochiSheetState

/**
 * The app's standard bottom sheet, now presented by mochi-compose [MochiSheet].
 * Callers keep their in-sheet header/content layout; the sheet itself supplies the
 * top-rounded/bottom-square surface, grabber, spring detents and predictive back.
 */
@Composable
internal fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit
) {
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(sheetState) { sheetState.show() }
    MochiSheet(
        state = sheetState,
        onDismiss = onDismissRequest,
        color = AppColors.CardBg,
        grabber = true
    ) {
        content()
    }
}

/** iOS-style grabber retained for callers that draw their own sheet chrome. */
@Composable
internal fun AppSheetGrabber(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(top = 8.dp, bottom = 4.dp)
            .size(width = 36.dp, height = 5.dp)
            .background(AppColors.TextSecondary.copy(alpha = 0.3f), AppRoundedCornerShape(2.5.dp))
    )
}

/**
 * Standard sheet geometry: height capped to 80% of the real screen (never past the window on
 * short or split screens), with top/bottom gaps that clear the navigation bar even when a dialog
 * window reports no insets. Sheet content should use these instead of fixed heights/paddings.
 */
@Composable
internal fun appSheetMaxHeight(): Dp =
    (LocalConfiguration.current.screenHeightDp * .8f).dp

@Composable
internal fun appSheetPadding(horizontal: Dp = AppSpace.lg): PaddingValues {
    val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return PaddingValues(
        start = horizontal,
        end = horizontal,
        top = AppSpace.md + 4.dp,
        bottom = maxOf(navigation, AppSpace.md) + AppSpace.lg
    )
}
