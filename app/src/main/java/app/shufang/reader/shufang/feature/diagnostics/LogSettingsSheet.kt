@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod")
package app.shufang.reader.shufang.feature.diagnostics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.shufang.reader.R
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.shufang.feature.diagnostics.perf.PerfMonitorController
import app.shufang.reader.shufang.feature.diagnostics.perf.PerfMonitorSettingsSection
import app.shufang.reader.shufang.feature.diagnostics.perf.sharePerfReportFile
import kotlinx.coroutines.delay
import ui.feice.mochi.shape.MochiRoundedRectangle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val PERF_REFRESH_INTERVAL_MS = 1500L

/**
 * 顶圆底方 MochiSheet：「日志设置」。
 * 包含总开关、省略大载荷、自动删除、大小上限、导出报告（含脱敏开关）与清空入口。
 */
@Composable
internal fun MochiLogSettingsSheet(
    settings: LogCenterSettings,
    showSensitiveRaw: Boolean,
    onToggleShowSensitiveRaw: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleOmitLargePayloads: (Boolean) -> Unit,
    onToggleExportRedact: (Boolean) -> Unit,
    onRetentionDaysChange: (Int?) -> Unit,
    onMaxSizeMbChange: (Int?) -> Unit,
    onExportClick: (LogExportFormat) -> Unit,
    onRequestClear: () -> Unit,
    palette: LogCenterPalette,
    perfController: PerfMonitorController? = null
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.9f).dp
    val sheetShape = RoundedCornerShape(
        topStart = 26.dp,
        topEnd = 26.dp,
        bottomStart = 0.dp,
        bottomEnd = 0.dp
    )
    Box(modifier = Modifier.fillMaxSize()) {
        // 遮罩：点击空白处关闭
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .clip(sheetShape)
                .background(palette.sheetBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .navigationBarsPadding()
        ) {
            // 居中抓手
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 5.dp)
                        .background(palette.textSecondary.copy(alpha = 0.3f), RoundedCornerShape(2.5.dp))
                )
            }
            Text(
                text = stringResource(R.string.log_settings_title),
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(MochiRoundedRectangle(16.dp))
                        .background(palette.card)
                ) {
                    SettingToggleCard(
                        title = stringResource(R.string.log_settings_master_title),
                        description = stringResource(R.string.log_settings_master_desc),
                        checked = settings.policy.enabled,
                        onCheckedChange = onToggleEnabled,
                        palette = palette
                    )
                    SheetHairline(palette)
                    SettingToggleCard(
                        title = stringResource(R.string.log_settings_omit_title),
                        description = stringResource(R.string.log_settings_omit_desc),
                        checked = settings.omitLargePayloads,
                        onCheckedChange = onToggleOmitLargePayloads,
                        palette = palette
                    )
                    SheetHairline(palette)
                    SettingChoiceCard(
                        title = stringResource(R.string.log_settings_retention_title),
                        description = stringResource(R.string.log_settings_retention_desc),
                        currentLabel = settings.policy.retentionDays?.let { stringResource(R.string.log_days_value, it) }
                            ?: stringResource(R.string.log_forever),
                        options = listOf<Pair<Int?, String>>(null to stringResource(R.string.log_forever)) +
                            LogRetentionPolicy.RETENTION_DAY_OPTIONS.map { it to stringResource(R.string.log_days_value, it) },
                        selected = settings.policy.retentionDays,
                        onSelect = onRetentionDaysChange,
                        palette = palette
                    )
                    SheetHairline(palette)
                    SettingChoiceCard(
                        title = stringResource(R.string.log_settings_size_title),
                        description = stringResource(R.string.log_settings_size_desc),
                        currentLabel = settings.policy.maxSizeMb?.let { "$it MB" } ?: stringResource(R.string.log_no_limit),
                        options = listOf<Pair<Int?, String>>(null to stringResource(R.string.log_no_limit)) +
                            LogRetentionPolicy.SIZE_MB_OPTIONS.map { it to "$it MB" },
                        selected = settings.policy.maxSizeMb,
                        onSelect = onMaxSizeMbChange,
                        palette = palette
                    )
                }
                // 敏感原文展示开关与全部说明 100% 收进设置 Sheet，主页面不再铺大块开关 / 橙色药丸。
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(MochiRoundedRectangle(16.dp))
                        .background(palette.card)
                ) {
                    SettingToggleCard(
                        title = stringResource(R.string.ui_tail_log_raw_toggle_title),
                        description = if (showSensitiveRaw) {
                            stringResource(R.string.ui_tail_log_raw_on_desc)
                        } else {
                            stringResource(R.string.ui_tail_log_raw_off_desc)
                        },
                        checked = showSensitiveRaw,
                        onCheckedChange = onToggleShowSensitiveRaw,
                        palette = palette
                    )
                    if (showSensitiveRaw) {
                        SheetHairline(palette)
                        Text(
                            text = stringResource(R.string.ui_tail_log_raw_footnote),
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
                ExportCard(
                    exportRedact = settings.exportRedact,
                    onToggleExportRedact = onToggleExportRedact,
                    onExportClick = onExportClick,
                    palette = palette
                )
                if (perfController != null) {
                    val perfState = perfController.state
                    LaunchedEffect(perfController) {
                        perfController.refresh()
                        while (true) {
                            delay(PERF_REFRESH_INTERVAL_MS)
                            perfController.refresh()
                        }
                    }
                    PerfMonitorSettingsSection(
                        state = perfState,
                        onToggleEnabled = perfController::setEnabled,
                        onExport = { format ->
                            perfController.exportAsync(format) { file ->
                                if (file != null) sharePerfReportFile(context, file, format)
                            }
                        },
                        onClear = perfController::clearAll,
                        palette = palette
                    )
                }
                ClearAllButton(onClick = onRequestClear, palette = palette)
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun SheetHairline(palette: LogCenterPalette) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.5.dp)
            .background(palette.separator)
    )
}

@Composable
internal fun ConfirmClearDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(palette.card)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.log_clear_title),
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.log_clear_message),
                color = palette.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgGray)
                        .lumiRowClickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.danger)
                        .lumiRowClickable(onClick = onConfirm),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.log_clear_confirm),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
