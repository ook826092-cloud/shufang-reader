@file:Suppress("FunctionNaming", "MaxLineLength", "TooManyFunctions")
package app.shufang.reader.shufang.feature.diagnostics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.shape.MochiRoundedRectangle
import java.util.Locale

/** 分段切换：请求日志 / 应用报错。 */
@Composable
internal fun SegmentedTabs(
    selected: LogCenterTab,
    onSelect: (LogCenterTab) -> Unit,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    @Suppress("UNUSED_VARIABLE") val unusedPalette = palette
    val tabs = LogCenterTab.values()
    MochiSegmentedControl(
        selectedIndex = tabs.indexOf(selected).coerceAtLeast(0),
        onSelect = { index -> tabs.getOrNull(index)?.let(onSelect) },
        items = tabs.map { stringResource(it.labelRes) }.toImmutableList(),
        modifier = modifier.fillMaxWidth()
    )
}

/** 当前日志概览卡片。 */
@Composable
internal fun SummaryCard(
    stats: LogEngineStats,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(0.5.dp, palette.separator, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.bgGray),
            contentAlignment = Alignment.Center
        ) {
            DocumentIcon(tint = palette.textSecondary)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.log_summary_title),
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            val lastText = stats.lastEntryAt?.let { formatSummaryTime(it) } ?: stringResource(R.string.log_summary_no_records)
            Text(
                text = stringResource(R.string.log_summary_detail, formatByteSize(stats.totalBytes), stats.requestCount, stats.errorCount, lastText),
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (stats.segmentCount > 0) {
            Text(
                text = stringResource(R.string.log_summary_segments, stats.segmentCount),
                color = palette.textSecondary,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
internal fun DisabledBanner(
    palette: LogCenterPalette,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.bgGray)
            .clickable(onClick = onOpenSettings)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.ui_tail_log_disabled_banner),
            color = palette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.ui_tail_log_go_enable),
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

// ─── 请求日志列表 ───

/** M2：列表行之间的 0.5dp 左缩进细线（从文字列起，到右缘）。 */
@Composable
private fun RowHairline(palette: LogCenterPalette) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp)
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
    val listShape = MochiRoundedRectangle(16.dp)
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(listShape)
            .background(palette.card)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp)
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.methodBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = display.method.uppercase(Locale.ROOT).take(7),
                    color = palette.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.width(7.dp))
            Canvas(modifier = Modifier.size(8.dp)) {
                drawCircle(color = statusColor)
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = display.statusCode?.toString() ?: "ERR",
                color = statusColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${display.durationMs} ms",
                color = palette.textSecondary,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            val displayPath = if (display.path.isBlank() || display.path == "/") display.host else "${display.host}${display.path}"
            Text(
                text = displayPath,
                color = palette.textPrimary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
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
    val listShape = MochiRoundedRectangle(16.dp)
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(listShape)
            .background(palette.card)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp)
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
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(modifier = Modifier.size(8.dp)) {
                drawCircle(color = sourceColor)
            }
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(sourceColor.copy(alpha = 0.12f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = display.source.label,
                    color = sourceColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = display.tag,
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = formatErrorTime(display.timestamp),
                color = palette.textSecondary,
                fontSize = 11.sp
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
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
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(horizontal = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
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
