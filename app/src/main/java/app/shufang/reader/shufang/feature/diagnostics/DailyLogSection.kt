@file:Suppress("FunctionNaming", "MaxLineLength", "MagicNumber", "NestedBlockDepth")
package app.shufang.reader.shufang.feature.diagnostics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.ui.components.lumiRowClickable
import ui.feice.mochi.shape.MochiRoundedRectangle

/**
 * 「按天日志」分段：列出 `shufang-YYYY-MM-DD.txt`（含超限分片）并按文件名点开预览。
 * 预览内容由 [LogCenterController.loadDailyTail] 通过 [ReverseTailLogReader] 从文件尾部倒序流式读取，
 * 只加载最近 N 行（最新在前），不把整个大文件塞进内存。
 */
@Composable
internal fun DailyLogList(
    files: List<DailyLogFile>,
    expandedFile: String?,
    previewFile: String?,
    previewLines: List<String>,
    previewLoading: Boolean,
    onFileClick: (String) -> Unit,
    palette: LogCenterPalette,
    modifier: Modifier = Modifier
) {
    if (files.isEmpty()) {
        EmptyState(
            title = stringResource(R.string.log_daily_empty_title),
            subtitle = stringResource(R.string.log_daily_empty_hint),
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
            items = files.asReversed(),
            key = { index, item -> "daily-${item.name}-$index" }
        ) { index, item ->
            if (index > 0) DailyHairline(palette)
            val isExpanded = expandedFile == item.name
            val isPreviewForThis = previewFile == item.name
            DailyLogRow(
                item = item,
                expanded = isExpanded,
                loading = isExpanded && isPreviewForThis && previewLoading,
                lines = if (isExpanded && isPreviewForThis) previewLines else emptyList(),
                onClick = { onFileClick(item.name) },
                palette = palette
            )
        }
    }
}

@Composable
private fun DailyHairline(palette: LogCenterPalette) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.5.dp)
            .background(palette.separator)
    )
}

@Composable
private fun DailyLogRow(
    item: DailyLogFile,
    expanded: Boolean,
    loading: Boolean,
    lines: List<String>,
    onClick: () -> Unit,
    palette: LogCenterPalette
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lumiRowClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.name,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatByteSize(item.sizeBytes),
                color = palette.textSecondary,
                fontSize = 11.sp
            )
        }
        if (item.part > 1) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(R.string.log_daily_part_label, item.part),
                color = palette.textSecondary,
                fontSize = 12.sp
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                when {
                    loading -> Text(
                        text = stringResource(R.string.log_daily_loading),
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                    lines.isEmpty() -> Text(
                        text = stringResource(R.string.log_daily_preview_empty),
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                    else -> DailyTailPreview(lines = lines, palette = palette)
                }
            }
        }
    }
}

@Composable
private fun DailyTailPreview(lines: List<String>, palette: LogCenterPalette) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.log_daily_tail_caption, lines.size),
            color = palette.textSecondary,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(5.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MochiRoundedRectangle(8.dp))
                .background(palette.codeBg)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (line in lines) {
                Text(
                    text = line,
                    color = palette.textPrimary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
