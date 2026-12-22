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
import app.shufang.reader.ui.components.*
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import androidx.compose.ui.graphics.Color
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState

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
    // mochi-compose 首选：MochiSheet(Large) 统一面板外壳，自带抓手/遮罩/拖动/返回与键盘避让。
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(sheetState) { sheetState.show() }
    val closeSheet = { sheetState.hide() }
    val modeLabels = listOf(
        stringResource(R.string.reader_crop_off),
        stringResource(R.string.reader_crop_auto),
        stringResource(R.string.reader_crop_manual)
    ).toImmutableList()

    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        color = AppColors.CardBg,
        grabber = true
    ) {
        MochiSheetHeader(
            title = stringResource(R.string.reader_image_adjustment),
            navigationIcon = {
                MochiBarIconButton(onClick = closeSheet) {
                    ControlIcon(
                        imageVector = AppIcons.X,
                        contentDescription = stringResource(R.string.close),
                        modifier = Modifier.size(18.dp),
                        tint = AppColors.TextPrimary
                    )
                }
            },
            actions = {
                MochiButton(
                    onClick = closeSheet,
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
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            ReaderStatusBarToggle(onShowReaderStatusBarChange)
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.reader_raster_horizontal_crop), fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            Spacer(Modifier.height(10.dp))
            MochiSegmentedControl(
                selectedIndex = cropMode.coerceIn(0, modeLabels.lastIndex),
                onSelect = onCropModeChange,
                items = modeLabels,
                modifier = Modifier.fillMaxWidth()
            )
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
