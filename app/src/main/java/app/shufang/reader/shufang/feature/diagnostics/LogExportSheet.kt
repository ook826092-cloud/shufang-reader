@file:Suppress("FunctionNaming")
package app.shufang.reader.shufang.feature.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole

/**
 * 导出卡片：默认开启「分享/导出时自动脱敏」；关闭后立即展示未脱敏警示，
 * 点击任一格式还会弹出二次确认，避免误分享原始敏感字段。
 */
@Composable
internal fun ExportCard(
    exportRedact: Boolean,
    onToggleExportRedact: (Boolean) -> Unit,
    onExportClick: (LogExportFormat) -> Unit,
    palette: LogCenterPalette
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(0.5.dp, palette.separator, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.ui_tail_log_export_title),
            color = palette.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = if (exportRedact) {
                stringResource(R.string.ui_tail_log_export_desc_redacted)
            } else {
                stringResource(R.string.ui_tail_log_export_desc_raw)
            },
            color = palette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.ui_tail_log_export_redact_title),
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (exportRedact) {
                        stringResource(R.string.ui_tail_log_export_redact_on_desc)
                    } else {
                        stringResource(R.string.ui_tail_log_export_redact_off_desc)
                    },
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            IosSwitch(
                checked = exportRedact,
                onCheckedChange = onToggleExportRedact,
                palette = palette
            )
        }
        if (!exportRedact) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.danger.copy(alpha = 0.08f))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.ui_tail_log_export_warning),
                    color = palette.danger,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (format in LogExportFormat.values()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgGray)
                        .clickable { onExportClick(format) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = format.displayName,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
internal fun ConfirmUnredactedExportDialog(
    visible: Boolean,
    format: LogExportFormat?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    palette: LogCenterPalette
) {
    // 关闭动画期间 format 会先变为 null，保留上一次的格式让退场文案不闪烁。
    var lastFormat by remember { mutableStateOf(format) }
    LaunchedEffect(format) { if (format != null) lastFormat = format }
    val shownFormat = format ?: lastFormat
    val message = if (shownFormat != null) {
        stringResource(R.string.ui_tail_log_export_unredacted_message, shownFormat.displayName)
    } else {
        null
    }
    MochiDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.ui_tail_log_export_unredacted_title),
        message = message,
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.cancel),
                role = MochiDialogActionRole.Cancel,
                onClick = onDismiss
            ),
            MochiDialogAction(
                label = stringResource(R.string.ui_tail_log_export_continue),
                role = MochiDialogActionRole.Destructive,
                onClick = onConfirm
            )
        ),
        colors = logCenterDialogColors(palette)
    )
}
