package app.shufang.reader.shufang.feature.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R

/** 展开的请求详情（脱敏视图或原文视图由调用方准备好的 [entry] 决定）。 */
@Composable
internal fun RequestDetailContent(
    entry: RequestLogEntry,
    showRaw: Boolean,
    palette: LogCenterPalette
) {
    // 原文视图不再铺橙色药丸：开关与说明已 100% 收进右上角「日志设置」，详情只安静展示内容。
    @Suppress("UNUSED_VARIABLE") val rawView = showRaw
    ThinDivider(palette)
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
    @Suppress("UNUSED_VARIABLE") val rawView = showRaw
    ThinDivider(palette)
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
