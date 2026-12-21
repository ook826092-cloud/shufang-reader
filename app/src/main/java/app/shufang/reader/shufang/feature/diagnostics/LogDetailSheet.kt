package app.shufang.reader.shufang.feature.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R

/**
 * 本地详情「显示敏感原文（仅本地）」开关与克制的原文提示标签。
 * 开关只影响本页展示；读取的是保存在应用私有沙盒中的 `raw` 字段。
 */
@Composable
internal fun SensitiveRawToggleCard(
    showRaw: Boolean,
    onToggle: (Boolean) -> Unit,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SettingToggleCard(
            title = stringResource(R.string.ui_tail_log_raw_toggle_title),
            description = if (showRaw) {
                stringResource(R.string.ui_tail_log_raw_on_desc)
            } else {
                stringResource(R.string.ui_tail_log_raw_off_desc)
            },
            checked = showRaw,
            onCheckedChange = onToggle,
            palette = palette
        )
        if (showRaw) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RawViewBadge(palette)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.ui_tail_log_raw_footnote),
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
internal fun RawViewBadge(palette: LogCenterPalette) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(palette.warning.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = stringResource(R.string.ui_tail_log_raw_badge),
            color = palette.warning,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** 展开的请求详情（脱敏视图或原文视图由调用方准备好的 [entry] 决定）。 */
@Composable
internal fun RequestDetailContent(
    entry: RequestLogEntry,
    showRaw: Boolean,
    palette: LogCenterPalette
) {
    ThinDivider(palette)
    if (showRaw) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RawViewBadge(palette)
        }
    }
    DetailLabel(stringResource(R.string.ui_tail_log_url), palette)
    SelectableValue(entry.url, palette)
    if (!entry.protocol.isNullOrBlank() || entry.responseBytes != null) {
        val protocolLabel = stringResource(R.string.ui_tail_log_protocol)
        val responseLabel = stringResource(R.string.ui_tail_log_response_size)
        val metaLine = buildString {
            entry.protocol?.let { append(protocolLabel).append(" ").append(it) }
            entry.responseBytes?.let {
                if (isNotEmpty()) append(" · ")
                append(responseLabel).append(" ").append(formatByteSize(it))
            }
        }
        if (metaLine.isNotEmpty()) {
            DetailLabel(stringResource(R.string.ui_tail_log_connection), palette)
            SelectableValue(metaLine, palette)
        }
    }
    if (entry.error != null) {
        DetailLabel(stringResource(R.string.ui_tail_log_error), palette)
        SelectableValue(entry.error, palette, colorOverride = palette.danger)
    }
    if (entry.requestHeaders.isNotEmpty()) {
        DetailLabel(stringResource(R.string.ui_tail_log_request_headers), palette)
        HeaderLines(entry.requestHeaders, palette)
    }
    if (entry.responseHeaders.isNotEmpty()) {
        DetailLabel(stringResource(R.string.ui_tail_log_response_headers), palette)
        HeaderLines(entry.responseHeaders, palette)
    }
    if (!entry.responseBodySummary.isNullOrEmpty()) {
        DetailLabel(stringResource(R.string.ui_tail_log_response_summary), palette)
        CodeBlock(entry.responseBodySummary, palette)
    }
}

/** 展开的报错详情（脱敏视图或原文视图由调用方准备好的 [entry] 决定）。 */
@Composable
internal fun ErrorDetailContent(
    entry: ErrorLogEntry,
    showRaw: Boolean,
    palette: LogCenterPalette
) {
    ThinDivider(palette)
    if (showRaw) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RawViewBadge(palette)
        }
    }
    val threadLabel = stringResource(R.string.ui_tail_log_thread)
    val infoLine = buildString {
        entry.exceptionType?.let { append(it) }
        if (isNotEmpty()) append(" · ")
        append(threadLabel).append(" ").append(entry.threadName)
    }
    DetailLabel(stringResource(R.string.ui_tail_log_exception), palette)
    SelectableValue(infoLine, palette)
    DetailLabel(stringResource(R.string.ui_tail_log_environment), palette)
    SelectableValue(
        "App ${entry.appVersion} · ${entry.deviceModel} · ${entry.androidVersion}",
        palette
    )
    if (entry.breadcrumbs.isNotEmpty()) {
        DetailLabel(stringResource(R.string.ui_tail_log_breadcrumbs_title, entry.breadcrumbs.size), palette)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(palette.codeBg)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (crumb in entry.breadcrumbs) {
                Text(
                    text = "${formatTimeOnly(crumb.timestamp)}  ${crumb.action}",
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
    if (entry.extra.isNotEmpty()) {
        DetailLabel(stringResource(R.string.ui_tail_log_extra_fields), palette)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for ((key, value) in entry.extra) {
                SelectableValue("$key: $value", palette)
            }
        }
    }
    if (entry.stackTrace.isNotBlank()) {
        DetailLabel(stringResource(R.string.ui_tail_log_stack_trace), palette)
        CodeBlock(entry.stackTrace, palette)
    }
}

@Composable
internal fun HeaderLines(headers: Map<String, String>, palette: LogCenterPalette) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.codeBg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        for ((name, value) in headers) {
            Text(
                text = "$name: $value",
                color = palette.textSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

