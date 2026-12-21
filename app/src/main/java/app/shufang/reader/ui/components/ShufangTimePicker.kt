@file:Suppress(
    "FunctionNaming",
    "MagicNumber",
    "MaxLineLength",
    "UnusedParameter",
    "UnusedPrivateMember"
)

package app.shufang.reader.ui.components

// Modified by 随身书房 (2026-12-21): M2 清理尾巴 —— 淘汰 Material 3 TextButton 与自绘时钟滚筒，
// 改走 mochi-compose MochiSheet + MochiSheetHeader 44dp 胶囊按钮 + MochiTimePicker（iOS 26 滚筒）。

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.picker.MochiTime
import ui.feice.mochi.picker.MochiTimePicker

internal fun wheelTime(hour: Int, minute: Int, pm: Boolean, fullDay: Boolean): Int =
    (if (fullDay) hour % 24 else hour % 12 + if (pm) 12 else 0) * 60 + minute % 60

@Composable
internal fun ShufangTimePicker(
    title: String,
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val context = LocalContext.current
    val fullDay = remember(context) { DateFormat.is24HourFormat(context) }
    val normalizedInitial = Math.floorMod(initialMinutes, 24 * 60)
    var selected by remember(initialMinutes) {
        mutableStateOf(
            MochiTime(
                hour = normalizedInitial / 60,
                minute = normalizedInitial % 60
            )
        )
    }
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(sheetState) { sheetState.show() }

    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        color = AppColors.CardBg,
        grabber = true
    ) {
        MochiSheetHeader(
            title = title,
            navigationIcon = {
                MochiBarButton(
                    text = stringResource(R.string.cancel),
                    onClick = onDismiss,
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                )
            },
            actions = {
                MochiBarButton(
                    text = stringResource(R.string.confirm),
                    onClick = { onConfirm(wheelTime(selected.hour, selected.minute, false, true)) },
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                )
            }
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MochiTimePicker(
                time = selected,
                onTimeChange = { selected = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                is24Hour = fullDay
            )
            Text(
                text = stringResource(R.string.scheduled_backup_hint),
                color = AppColors.TextSecondary,
                fontSize = AppType.Caption,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp)
            )
        }
    }
}
