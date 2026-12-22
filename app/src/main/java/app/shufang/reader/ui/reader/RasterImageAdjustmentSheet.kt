package app.shufang.reader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.domain.model.ReaderImageAdjustments
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixBottomSheet
import app.shufang.reader.ui.components.*
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import androidx.compose.ui.graphics.Color
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle

@Composable
internal fun RasterImageAdjustmentSheet(
    settings: ReaderImageAdjustments, eInk: Boolean,
    cropMode: Int, manualCrop: RasterManualCrop, pageWidth: Int?,
    onCropModeChange: (Int) -> Unit, onManualCropChange: (RasterManualCrop) -> Unit,
    onManualCropPreview: (RasterManualCrop) -> Unit,
    onBrightness: (Float) -> Unit, onContrast: (Float) -> Unit, onSharpen: (Float) -> Unit,
    onShowReaderStatusBarChange: (Boolean) -> Unit,
    onReset: () -> Unit, onDismiss: () -> Unit
) {
    // 紧凑自适应高度半弹层（miuix OverlayBottomSheet）：内容多高就占多高，自带跟手拖动/返回/点遮罩关闭。
    var sheetShown by remember { mutableStateOf(true) }
    ShufangMiuixBottomSheet(
        show = sheetShown,
        onDismissRequest = { sheetShown = false },
        onDismissFinished = onDismiss,
        title = stringResource(R.string.reader_image_adjustment),
        endAction = {
            MochiButton(
                onClick = { sheetShown = false },
                style = MochiButtonStyle.Text,
                minHeight = 44.dp
            ) {
                Text(
                    stringResource(R.string.confirm),
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.Accent
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            ReaderStatusBarToggle(onShowReaderStatusBarChange)
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.reader_raster_horizontal_crop), fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            Spacer(Modifier.height(10.dp))
            val modes = listOf(R.string.reader_crop_off, R.string.reader_crop_auto, R.string.reader_crop_manual)
            LiquidGlassSegmentedControl(
                itemCount = 3, selectedIndex = cropMode, onSelected = onCropModeChange,
                modifier = Modifier.fillMaxWidth()
            ) { index, selected ->
                Text(stringResource(modes[index]), fontSize = AppType.Footnote,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary)
            }
            if (cropMode == 2) {
                Spacer(Modifier.height(12.dp))
                val sliderMax = ((pageWidth ?: 1000) * 0.45f).toInt().coerceAtLeast(1)
                val sliderActive = if (eInk) Color.Black else AppColors.ControlActive
                val sliderInactive = if (eInk) Color(0xFFE0E0E0) else AppColors.BgGray
                SettingSlider(
                    label = stringResource(R.string.reader_crop_left_px),
                    value = manualCrop.leftPx.coerceIn(0, sliderMax).toFloat(),
                    range = 0f..sliderMax.toFloat(),
                    step = 1f,
                    format = { "${it.toInt()} px" },
                    onChange = { value -> onManualCropChange(manualCrop.copy(leftPx = value.toInt())) },
                    onPreview = { value -> onManualCropPreview(manualCrop.copy(leftPx = value.toInt())) },
                    sliderActiveColor = sliderActive,
                    sliderInactiveColor = sliderInactive,
                    forceNonGlass = eInk
                )
                Spacer(Modifier.height(10.dp))
                SettingSlider(
                    label = stringResource(R.string.reader_crop_right_px),
                    value = manualCrop.rightPx.coerceIn(0, sliderMax).toFloat(),
                    range = 0f..sliderMax.toFloat(),
                    step = 1f,
                    format = { "${it.toInt()} px" },
                    onChange = { value -> onManualCropChange(manualCrop.copy(rightPx = value.toInt())) },
                    onPreview = { value -> onManualCropPreview(manualCrop.copy(rightPx = value.toInt())) },
                    sliderActiveColor = sliderActive,
                    sliderInactiveColor = sliderInactive,
                    forceNonGlass = eInk
                )
            }
            Spacer(Modifier.height(16.dp))
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.reader_image_adjustment_hint),
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.reader_image_adjustment_saved_hint),
                fontSize = AppType.Caption,
                color = AppColors.TextSecondary
            )
            Spacer(Modifier.height(16.dp))
            ImageAdjustmentControls(settings, eInk, onBrightness, onContrast, onSharpen, onReset,
                additionalResetEnabled = cropMode != 0 || manualCrop != RasterManualCrop(), showSavedHint = false)
        }
    }
}
