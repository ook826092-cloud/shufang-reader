@file:Suppress("FunctionNaming", "MagicNumber", "TooManyFunctions", "LongMethod")

package app.shufang.reader.shufang.feature.diagnostics.perf

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.shufang.reader.R
import app.shufang.reader.shufang.feature.diagnostics.LogCenterPalette
import app.shufang.reader.shufang.feature.diagnostics.rememberLogCenterPalette
import app.shufang.reader.ui.components.AppToastBus
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.shape.MochiRoundedRectangle
import java.io.File

/**
 * 「六维性能监测」设置区段（嵌入日志中心设置的 MochiSheet）：
 * `MochiSwitch` 总开关 + 六维当前快照行 + 导出 JSON / TXT / 清空按钮。
 * 0.5dp 左缩进细线、44dp 热区、零脏阴影、零裸 M3。
 */
@Composable
internal fun PerfMonitorSettingsSection(
    state: PerfUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onExport: (PerfExportFormat) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    palette: LogCenterPalette = rememberLogCenterPalette()
) {
    val snapshot = state.snapshot
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.perf_monitor_section_title),
            color = palette.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 4.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MochiRoundedRectangle(16.dp))
                .background(palette.card)
        ) {
            PerfMasterRow(state = state, onToggleEnabled = onToggleEnabled, palette = palette)
            if (snapshot.enabled && !snapshot.gateOpen) {
                PerfHairline(palette)
                PerfPausedBadge(palette)
            }
            PerfHairline(palette)
            PerfMetricRow(
                title = stringResource(R.string.perf_monitor_dim_startup),
                value = startupValue(snapshot),
                palette = palette
            )
            PerfHairline(palette)
            PerfMetricRow(
                title = stringResource(R.string.perf_monitor_dim_book_open),
                value = bookOpenValue(snapshot),
                palette = palette
            )
            PerfHairline(palette)
            PerfMetricRow(
                title = stringResource(R.string.perf_monitor_dim_frames),
                value = framesValue(snapshot),
                palette = palette
            )
            PerfHairline(palette)
            val memory = snapshot.latestMemory
            PerfMetricRow(
                title = stringResource(R.string.perf_monitor_dim_memory),
                value = memoryValue(snapshot),
                palette = palette,
                badge = if (memory?.lowMemory == true) {
                    stringResource(R.string.perf_monitor_memory_low_watermark)
                } else {
                    null
                }
            )
            PerfHairline(palette)
            PerfMetricRow(
                title = stringResource(R.string.perf_monitor_dim_stalls),
                value = stallsValue(snapshot),
                palette = palette
            )
            PerfHairline(palette)
            PerfMetricRow(
                title = stringResource(R.string.perf_monitor_dim_network),
                value = networkValue(snapshot),
                palette = palette
            )
            PerfHairline(palette)
            PerfActionRow(state = state, onExport = onExport, onClear = onClear, palette = palette)
        }
        PerfNoticeLine(state = state, palette = palette)
    }
}

@Composable
private fun PerfMasterRow(
    state: PerfUiState,
    onToggleEnabled: (Boolean) -> Unit,
    palette: LogCenterPalette
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.perf_monitor_master_title),
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = stringResource(R.string.perf_monitor_master_desc),
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        MochiSwitch(
            checked = state.snapshot.enabled,
            onCheckedChange = onToggleEnabled
        )
    }
}

@Composable
private fun PerfPausedBadge(palette: LogCenterPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(MochiRoundedRectangle(8.dp))
                .background(palette.warning.copy(alpha = 0.16f))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = stringResource(R.string.perf_monitor_gate_paused),
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun PerfMetricRow(
    title: String,
    value: String,
    palette: LogCenterPalette,
    badge: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            if (badge != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(MochiRoundedRectangle(6.dp))
                        .background(palette.warning.copy(alpha = 0.16f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badge,
                        color = palette.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            color = palette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun PerfHairline(palette: LogCenterPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.5.dp)
            .background(palette.separator)
    )
}

@Composable
private fun PerfActionRow(
    state: PerfUiState,
    onExport: (PerfExportFormat) -> Unit,
    onClear: () -> Unit,
    palette: LogCenterPalette
) {
    val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal).copy(
        container = palette.bgGray,
        content = palette.textPrimary,
        disabledContainer = palette.bgGray,
        disabledContent = palette.textSecondary
    )
    val plain = MochiButtonDefaults.colors(MochiButtonStyle.Text).copy(
        content = palette.textPrimary,
        disabledContent = palette.textSecondary
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PerfActionButton(
            label = stringResource(R.string.perf_monitor_export_json),
            enabled = !state.isExporting,
            colors = tonal,
            onClick = { onExport(PerfExportFormat.JSON) },
            modifier = Modifier.weight(1f)
        )
        PerfActionButton(
            label = stringResource(R.string.perf_monitor_export_txt),
            enabled = !state.isExporting,
            colors = plain,
            onClick = { onExport(PerfExportFormat.TXT) },
            modifier = Modifier.weight(1f)
        )
        PerfActionButton(
            label = stringResource(R.string.perf_monitor_clear),
            enabled = !state.isExporting,
            colors = plain,
            onClick = onClear,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PerfActionButton(
    label: String,
    enabled: Boolean,
    colors: ui.feice.mochi.basic.MochiButtonColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    MochiButton(
        onClick = onClick,
        enabled = enabled,
        style = MochiButtonStyle.Tonal,
        colors = colors,
        modifier = modifier.heightIn(min = 44.dp),
        minHeight = 44.dp,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (enabled) colors.content else colors.disabledContent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun PerfNoticeLine(state: PerfUiState, palette: LogCenterPalette) {
    val notice = state.notice ?: return
    val text = when (notice) {
        PerfNotice.EXPORTED_JSON -> stringResource(R.string.perf_monitor_notice_exported_json)
        PerfNotice.EXPORTED_TXT -> stringResource(R.string.perf_monitor_notice_exported_txt)
        PerfNotice.EXPORT_FAILED -> stringResource(R.string.perf_monitor_notice_export_failed)
        PerfNotice.CLEARED -> stringResource(R.string.perf_monitor_notice_cleared)
    }
    Text(
        text = text,
        color = palette.textSecondary,
        fontSize = 12.sp,
        modifier = Modifier.padding(start = 4.dp)
    )
}

@Composable
private fun startupValue(snapshot: PerfMonitorSnapshot): String {
    val latest = snapshot.latestStartup ?: return stringResource(R.string.perf_monitor_empty)
    return stringResource(
        R.string.perf_monitor_startup_value,
        startupKindLabel(latest.kind),
        latest.ttidMs,
        latest.ttfdMs
    )
}

@Composable
private fun bookOpenValue(snapshot: PerfMonitorSnapshot): String {
    val latest = snapshot.latestBookOpen ?: return stringResource(R.string.perf_monitor_empty)
    return stringResource(
        R.string.perf_monitor_book_open_value,
        bookFormatLabel(latest.format),
        webViewStateLabel(latest.webViewState),
        latest.totalMs,
        latest.parseMs
    )
}

@Composable
private fun framesValue(snapshot: PerfMonitorSnapshot): String {
    val stats = snapshot.frameStats
    if (stats.sampleCount == 0) return stringResource(R.string.perf_monitor_empty_frames)
    return stringResource(
        R.string.perf_monitor_frames_value,
        PerfExportFormatting.formatOneDecimal(stats.p50Ms),
        PerfExportFormatting.formatOneDecimal(stats.p95Ms),
        PerfExportFormatting.formatOneDecimal(stats.p99Ms),
        PerfExportFormatting.formatTwoDecimals(stats.jankRatePercent),
        PerfExportFormatting.formatRefreshHz(stats.refreshHz)
    )
}

@Composable
private fun memoryValue(snapshot: PerfMonitorSnapshot): String {
    val latest = snapshot.latestMemory ?: return stringResource(R.string.perf_monitor_empty)
    return stringResource(
        R.string.perf_monitor_memory_value,
        PerfExportFormatting.formatBytes(latest.javaHeapUsedBytes),
        PerfExportFormatting.formatBytes(latest.javaHeapMaxBytes),
        PerfExportFormatting.formatBytes(latest.nativeHeapUsedBytes),
        PerfExportFormatting.formatBytes(latest.availableBytes)
    )
}

@Composable
private fun stallsValue(snapshot: PerfMonitorSnapshot): String {
    val counts = stringResource(
        R.string.perf_monitor_stalls_value,
        snapshot.mainThreadBlockCount,
        snapshot.slowIoCount,
        snapshot.slowFrameCount
    )
    val latest = snapshot.latestStall ?: return counts
    return counts + "\n" + stringResource(
        R.string.perf_monitor_stalls_latest,
        stallKindLabel(latest.kind),
        latest.durationMs
    )
}

@Composable
private fun networkValue(snapshot: PerfMonitorSnapshot): String {
    val ttfbSamples = snapshot.network.mapNotNull { it.ttfbMs }
    val ttfbText = if (ttfbSamples.isEmpty()) {
        stringResource(R.string.perf_monitor_network_no_ttfb)
    } else {
        val average = ttfbSamples.sum() / ttfbSamples.size
        stringResource(R.string.perf_monitor_network_ttfb_avg, average)
    }
    val thermalText = snapshot.latestThermal?.let { thermalLabel(it.status) }
        ?: stringResource(R.string.perf_monitor_thermal_none)
    return stringResource(R.string.perf_monitor_network_value, snapshot.network.size, ttfbText, thermalText)
}

@Composable
private fun startupKindLabel(kind: StartupKind): String = stringResource(
    when (kind) {
        StartupKind.COLD -> R.string.perf_monitor_startup_kind_cold
        StartupKind.WARM -> R.string.perf_monitor_startup_kind_warm
        StartupKind.HOT -> R.string.perf_monitor_startup_kind_hot
    }
)

@Composable
private fun webViewStateLabel(state: WebViewState): String = stringResource(
    when (state) {
        WebViewState.NONE -> R.string.perf_monitor_book_open_webview_none
        WebViewState.COLD -> R.string.perf_monitor_book_open_webview_cold
        WebViewState.HOT -> R.string.perf_monitor_book_open_webview_hot
    }
)

@Composable
private fun bookFormatLabel(format: BookFormat): String = stringResource(
    when (format) {
        BookFormat.EPUB -> R.string.perf_monitor_format_epub
        BookFormat.PDF -> R.string.perf_monitor_format_pdf
        BookFormat.TXT -> R.string.perf_monitor_format_txt
        BookFormat.MARKDOWN -> R.string.perf_monitor_format_markdown
        BookFormat.WEB_CLIP -> R.string.perf_monitor_format_web_clip
        BookFormat.MOBI -> R.string.perf_monitor_format_mobi
        BookFormat.FB2 -> R.string.perf_monitor_format_fb2
        BookFormat.CBZ -> R.string.perf_monitor_format_cbz
        BookFormat.UNKNOWN -> R.string.perf_monitor_format_unknown
    }
)

@Composable
private fun stallKindLabel(kind: StallKind): String = stringResource(
    when (kind) {
        StallKind.SLOW_FRAME -> R.string.perf_monitor_stall_kind_slow_frame
        StallKind.MAIN_THREAD_BLOCK -> R.string.perf_monitor_stall_kind_main_thread_block
        StallKind.SLOW_IO -> R.string.perf_monitor_stall_kind_slow_io
    }
)

@Composable
private fun thermalLabel(status: Int): String = stringResource(
    when (ThermalStatuses.clamp(status)) {
        ThermalStatuses.STATUS_NONE -> R.string.perf_monitor_thermal_none
        ThermalStatuses.STATUS_LIGHT -> R.string.perf_monitor_thermal_light
        ThermalStatuses.STATUS_MODERATE -> R.string.perf_monitor_thermal_moderate
        ThermalStatuses.STATUS_SEVERE -> R.string.perf_monitor_thermal_severe
        ThermalStatuses.STATUS_CRITICAL -> R.string.perf_monitor_thermal_critical
        ThermalStatuses.STATUS_EMERGENCY -> R.string.perf_monitor_thermal_emergency
        else -> R.string.perf_monitor_thermal_shutdown
    }
)

/** 分享导出的性能报告（FileProvider + 系统分享面板；文案全部走字符串资源）。 */
internal fun sharePerfReportFile(context: Context, file: File, format: PerfExportFormat) {
    val appContext = context.applicationContext
    try {
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
        val subject = appContext.getString(R.string.perf_monitor_share_subject, format.displayName)
        val chooser = appContext.getString(R.string.perf_monitor_share_chooser, format.displayName)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(appContext.contentResolver, "shufang-perf", uri)
        }
        context.startActivity(Intent.createChooser(sendIntent, chooser))
    } catch (e: IllegalArgumentException) {
        AppToastBus.show(
            appContext.getString(R.string.log_share_failed, e.message ?: "FileProvider"),
            long = true
        )
    } catch (ignore: ActivityNotFoundException) {
        AppToastBus.show(appContext.getString(R.string.log_share_no_app))
    }
}

