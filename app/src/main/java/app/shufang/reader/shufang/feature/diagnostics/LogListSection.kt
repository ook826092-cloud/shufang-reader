@file:Suppress("FunctionNaming", "MaxLineLength", "TooManyFunctions")
package app.shufang.reader.shufang.feature.diagnostics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.ui.components.lumiRowClickable
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiSegmentedColors
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import java.util.Locale

/** 紧凑 iOS 分段切换：请求日志 / 应用报错（34dp 高度，选中纯白轻浮起）。 */
@Composable
internal fun SegmentedTabs(
    selected: LogCenterTab,
    onSelect: (LogCenterTab) -> Unit,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    val tabs = LogCenterTab.values()
    MochiSegmentedControl(
        selectedIndex = tabs.indexOf(selected).coerceAtLeast(0),
        onSelect = { index -> tabs.getOrNull(index)?.let(onSelect) },
        items = tabs.map { stringResource(it.labelRes) }.toImmutableList(),
        modifier = modifier.fillMaxWidth(),
        colors = MochiSegmentedColors(
            track = palette.segmentTrack,
            thumb = palette.segmentThumb,
            selectedContent = palette.textPrimary,
            content = palette.textSecondary,
            shadow = Color.Black.copy(alpha = 0.07f)
        ),
        behavior = MochiSegmentedDefaults.behavior(
            height = 34.dp,
            segmentPadding = 2.dp,
            gel = 0.35f,
            trail = 0f,
            pressScale = 0.98f
        )
    )
}

/**
 * 顶部状态与摘要合一卡片（iOS 18 分组卡）：
 * 第一行「当前日志 / 0 B · 请求 0 · 报错 0」；第二行「日志记录已关闭」+ 右侧 Apple 蓝「开启 ›」，
 * 0.5dp 左缩进细线分隔。整行可点直达日志设置。
 */
@Composable
internal fun LogStatusCard(
    stats: LogEngineStats,
    enabled: Boolean,
    onOpenSettings: () -> Unit,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MochiRoundedRectangle(16.dp))
            .background(palette.card)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 12.dp)
        ) {
            Text(
                text = stringResource(R.string.log_summary_title),
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(
                    R.string.log_summary_compact,
                    formatByteSize(stats.totalBytes),
                    stats.requestCount,
                    stats.errorCount
                ),
                color = palette.textSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp)
                .height(0.5.dp)
                .background(palette.separator)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .lumiRowClickable(onClick = onOpenSettings)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(
                    if (enabled) R.string.log_status_enabled else R.string.log_empty_disabled
                ),
                color = if (enabled) palette.textPrimary else palette.textSecondary,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(
                    if (enabled) R.string.log_status_settings else R.string.ui_tail_log_go_enable
                ),
                color = palette.redirect,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.width(3.dp))
            ChevronRightIcon(tint = palette.redirect)
        }
    }
}

// ─── 请求日志列表 ───

/** 0.5dp 左缩进细线（与行内文字起点对齐）。 */
@Composable
private fun RowHairline(palette: LogCenterPalette) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.5.dp)
            .background(palette.separator)
    )
}

@Composable
internal fun RequestLogList(
    requests: List<RequestLogEntry>,
    enabled: Boolean,
    expandedId: String?,
    onToggleExpand: (String) -> Unit,
    showRaw: Boolean,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    if (requests.isEmpty()) {
        EmptyState(
            title = stringResource(if (enabled) R.string.log_empty_requests else R.string.log_empty_disabled),
            subtitle = stringResource(if (enabled) R.string.log_empty_requests_hint else R.string.log_empty_disabled_hint),
            palette = palette,
            modifier = modifier
        )
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth().background(palette.card),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
    ) {
        itemsIndexed(
            items = requests,
            key = { index, item -> "req-${item.id}-${item.timestamp}-$index" }
        ) { index, entry ->
            val key = entry.id.ifEmpty { "req-${entry.timestamp}" }
            if (index > 0) RowHairline(palette)
            RequestLogRow(
                entry = entry,
                expanded = expandedId == key,
                onClick = { onToggleExpand(key) },
                showRaw = showRaw,
                palette = palette
            )
        }
    }
}

@Composable
private fun RequestLogRow(
    entry: RequestLogEntry,
    expanded: Boolean,
    onClick: () -> Unit,
    showRaw: Boolean,
    palette: LogCenterPalette
) {
    val display = if (showRaw) entry.withRawView() else entry
    val statusColor = statusColor(display.statusCode, palette)
    val displayPath = if (display.path.isBlank() || display.path == "/") {
        display.host
    } else {
        "${display.host}${display.path}"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lumiRowClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(modifier = Modifier.size(8.dp)) {
                drawCircle(color = statusColor)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = displayPath,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = display.method.uppercase(Locale.ROOT).take(7),
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = display.statusCode?.toString() ?: "ERR",
                color = statusColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${display.durationMs} ms",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = formatTimeOnly(display.timestamp),
                color = palette.textSecondary,
                fontSize = 11.sp
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                RequestDetailContent(entry = display, showRaw = showRaw, palette = palette)
            }
        }
    }
}

// ─── 应用报错列表 ───

@Composable
internal fun ErrorLogList(
    errors: List<ErrorLogEntry>,
    enabled: Boolean,
    expandedId: String?,
    onToggleExpand: (String) -> Unit,
    showRaw: Boolean,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    if (errors.isEmpty()) {
        EmptyState(
            title = stringResource(if (enabled) R.string.log_empty_errors else R.string.log_empty_disabled),
            subtitle = stringResource(if (enabled) R.string.log_empty_errors_hint else R.string.log_empty_disabled_hint),
            palette = palette,
            modifier = modifier
        )
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth().background(palette.card),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
    ) {
        itemsIndexed(
            items = errors,
            key = { index, item -> "err-${item.id}-${item.timestamp}-$index" }
        ) { index, entry ->
            val key = entry.id.ifEmpty { "err-${entry.timestamp}" }
            if (index > 0) RowHairline(palette)
            ErrorLogRow(
                entry = entry,
                expanded = expandedId == key,
                onClick = { onToggleExpand(key) },
                showRaw = showRaw,
                palette = palette
            )
        }
    }
}

@Composable
private fun ErrorLogRow(
    entry: ErrorLogEntry,
    expanded: Boolean,
    onClick: () -> Unit,
    showRaw: Boolean,
    palette: LogCenterPalette
) {
    val display = if (showRaw) entry.withRawView() else entry
    val unknownErrorLabel = stringResource(R.string.ui_tail_log_unknown_error)
    val sourceColor = when (display.source) {
        ErrorSource.UNCAUGHT -> palette.danger
        ErrorSource.COROUTINE -> palette.warning
        ErrorSource.BUSINESS -> palette.redirect
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lumiRowClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(modifier = Modifier.size(8.dp)) {
                drawCircle(color = sourceColor)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = display.tag,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatErrorTime(display.timestamp),
                color = palette.textSecondary,
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = display.source.label,
                color = sourceColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = display.message.ifBlank { display.exceptionType ?: unknownErrorLabel },
            color = palette.textSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis
        )
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                ErrorDetailContent(entry = display, showRaw = showRaw, palette = palette)
            }
        }
    }
}

@Composable
internal fun EmptyState(
    title: String,
    subtitle: String,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.padding(start = 40.dp, end = 40.dp, top = 88.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(MochiCapsule)
                    .background(palette.card),
                contentAlignment = Alignment.Center
            ) {
                DocumentIcon(tint = palette.textSecondary, iconSize = 24.dp)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
