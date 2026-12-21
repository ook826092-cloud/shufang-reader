package app.shufang.reader.ui.reader

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.domain.model.ReaderImageAdjustments
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.components.LiquidGlassTextButton
import java.util.Locale

@Composable
internal fun ImageAdjustmentControls(
    settings: ReaderImageAdjustments,
    eInk: Boolean,
    onBrightness: (Float) -> Unit,
    onContrast: (Float) -> Unit,
    onSharpen: (Float) -> Unit,
    onReset: () -> Unit,
    additionalResetEnabled: Boolean = false,
    showSavedHint: Boolean = true
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (showSavedHint) {
            Text(stringResource(R.string.reader_image_adjustment_saved_hint), fontSize = AppType.Caption, color = AppColors.TextSecondary)
        }
        SettingSlider(stringResource(R.string.reader_image_brightness), settings.brightness, -1f..1f, 0.05f,
            { String.format(Locale.getDefault(), "%+.2f", it) }, onBrightness, onBrightness)
        SettingSlider(stringResource(R.string.reader_image_contrast), settings.contrast, 0.5f..2f, 0.05f,
            { String.format(Locale.getDefault(), "%.2fx", it) }, onContrast, onContrast)
        if (eInk) {
            Text(stringResource(R.string.reader_image_sharpen_eink), fontSize = AppType.Caption, color = AppColors.TextSecondary)
        } else {
            SettingSlider(stringResource(R.string.reader_image_sharpen), settings.sharpen, 0f..1f, 0.05f,
                { "${(it * 100).toInt()}%" }, onSharpen, onSharpen)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            LiquidGlassTextButton(
                text = stringResource(R.string.reader_image_adjustment_reset),
                onClick = onReset,
                enabled = !settings.isNeutral || additionalResetEnabled,
                modifier = Modifier.height(40.dp)
            )
        }
    }
}
