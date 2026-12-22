@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "NestedBlockDepth")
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.shufang.feature.diagnostics.perf.PerfMonitorController
import app.shufang.reader.shufang.feature.diagnostics.perf.PerfMonitorSettingsSection
import app.shufang.reader.shufang.feature.diagnostics.perf.sharePerfReportFile
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButton
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButtonStyle
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixCard
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixDialog
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixDivider
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixDropdown
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixSwitchRow
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixTheme
import kotlinx.coroutines.delay

private const val PERF_REFRESH_INTERVAL_MS = 1500L
private val SettingsCardCornerRadius = 16.dp
private val SettingsCardSpacing = 14.dp

/**
 * 顶圆底方 MochiSheet：「日志设置」。
 * 内部基础件（白卡 / 开关行 / 下拉行 / 危险按钮 / 清空确认框）已迁到 MIUI X 兜底底座，
 * 由 [ShufangMiuixTheme] 统一注入纯白 / 冷灰 / OLED 纯黑与 Apple 蓝强调色。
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
    onCleanupExpiredDaily: () -> Unit,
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
    ShufangMiuixTheme {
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
                    verticalArrangement = Arrangement.spacedBy(SettingsCardSpacing)
                ) {
                    ShufangMiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = SettingsCardCornerRadius
                    ) {
                        MiuixSettingToggleRow(
                            title = stringResource(R.string.log_settings_master_title),
                            description = stringResource(R.string.log_settings_master_desc),
                            checked = settings.policy.enabled,
                            onCheckedChange = onToggleEnabled
                        )
                        ShufangMiuixDivider()
                        MiuixSettingToggleRow(
                            title = stringResource(R.string.log_settings_omit_title),
                            description = stringResource(R.string.log_settings_omit_desc),
                            checked = settings.omitLargePayloads,
                            onCheckedChange = onToggleOmitLargePayloads
                        )
                        ShufangMiuixDivider()
                        MiuixSettingDropdownRow(
                            title = stringResource(R.string.log_settings_retention_title),
                            description = stringResource(R.string.log_settings_retention_desc),
                            options = listOf<Pair<Int?, String>>(null to stringResource(R.string.log_forever)) +
                                LogRetentionPolicy.RETENTION_DAY_OPTIONS.map {
                                    it to stringResource(R.string.log_days_value, it)
                                },
                            selected = settings.policy.retentionDays,
                            onSelect = onRetentionDaysChange
                        )
                        ShufangMiuixDivider()
                        MiuixSettingDropdownRow(
                            title = stringResource(R.string.log_settings_size_title),
                            description = stringResource(R.string.log_settings_size_desc),
                            options = listOf<Pair<Int?, String>>(null to stringResource(R.string.log_no_limit)) +
                                LogRetentionPolicy.SIZE_MB_OPTIONS.map { it to "$it MB" },
                            selected = settings.policy.maxSizeMb,
                            onSelect = onMaxSizeMbChange
                        )
                    }
                    ShufangMiuixButton(
                        text = stringResource(R.string.log_daily_cleanup_action),
                        onClick = onCleanupExpiredDaily,
                        modifier = Modifier.fillMaxWidth(),
                        style = ShufangMiuixButtonStyle.Secondary,
                        minHeight = 44.dp,
                        cornerRadius = 12.dp
                    )
                    // 敏感原文展示开关与全部说明 100% 收进设置 Sheet，主页面不再铺大块开关 / 橙色药丸。
                    ShufangMiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = SettingsCardCornerRadius
                    ) {
                        MiuixSettingToggleRow(
                            title = stringResource(R.string.ui_tail_log_raw_toggle_title),
                            description = if (showSensitiveRaw) {
                                stringResource(R.string.ui_tail_log_raw_on_desc)
                            } else {
                                stringResource(R.string.ui_tail_log_raw_off_desc)
                            },
                            checked = showSensitiveRaw,
                            onCheckedChange = onToggleShowSensitiveRaw
                        )
                        if (showSensitiveRaw) {
                            ShufangMiuixDivider()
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
                    ShufangMiuixButton(
                        text = stringResource(R.string.log_clear_all),
                        onClick = onRequestClear,
                        modifier = Modifier.fillMaxWidth(),
                        style = ShufangMiuixButtonStyle.Destructive,
                        minHeight = 46.dp,
                        cornerRadius = 12.dp
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
private fun MiuixSettingToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    ShufangMiuixSwitchRow(
        checked = checked,
        onCheckedChange = onCheckedChange,
        title = title,
        modifier = modifier.fillMaxWidth(),
        summary = description
    )
}

@Composable
private fun MiuixSettingDropdownRow(
    title: String,
    description: String,
    options: List<Pair<Int?, String>>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    ShufangMiuixDropdown(
        title = title,
        items = options.map { it.second },
        selectedIndex = selectedIndex,
        onSelectedIndexChange = { index -> onSelect(options.getOrNull(index)?.first) },
        modifier = modifier.fillMaxWidth(),
        summary = description
    )
}

@Composable
internal fun ConfirmClearDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    ShufangMiuixTheme {
        ShufangMiuixDialog(
            show = true,
            onDismissRequest = onDismiss,
            title = stringResource(R.string.log_clear_title),
            summary = stringResource(R.string.log_clear_message),
            modifier = modifier
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ShufangMiuixButton(
                    text = stringResource(R.string.cancel),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    style = ShufangMiuixButtonStyle.Secondary,
                    minHeight = 44.dp,
                    cornerRadius = 12.dp
                )
                ShufangMiuixButton(
                    text = stringResource(R.string.log_clear_confirm),
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    style = ShufangMiuixButtonStyle.Destructive,
                    minHeight = 44.dp,
                    cornerRadius = 12.dp
                )
            }
        }
    }
}
