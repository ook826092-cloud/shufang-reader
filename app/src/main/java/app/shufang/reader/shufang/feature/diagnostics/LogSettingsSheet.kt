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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 顶圆底方 MochiSheet：「日志设置」。
 * 包含总开关、省略大载荷、自动删除、大小上限、导出报告（含脱敏开关）与清空入口。
 */
@Composable
internal fun MochiLogSettingsSheet(
    settings: LogCenterSettings,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleOmitLargePayloads: (Boolean) -> Unit,
    onToggleExportRedact: (Boolean) -> Unit,
    onRetentionDaysChange: (Int?) -> Unit,
    onMaxSizeMbChange: (Int?) -> Unit,
    onExportClick: (LogExportFormat) -> Unit,
    onRequestClear: () -> Unit,
    palette: LogCenterPalette
) {
    BackHandler(onBack = onDismiss)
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
                text = "日志设置",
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingToggleCard(
                    title = "日志总开关",
                    description = "打开后才开始记录请求与应用报错。关闭时零磁盘写入、极低开销。",
                    checked = settings.policy.enabled,
                    onCheckedChange = onToggleEnabled,
                    palette = palette
                )
                SettingToggleCard(
                    title = "省略大载荷",
                    description = "把内联的 base64 图片和文件、超大二进制或长文本替换成占位符，日志更小、查看器更快。",
                    checked = settings.omitLargePayloads,
                    onCheckedChange = onToggleOmitLargePayloads,
                    palette = palette
                )
                SettingChoiceCard(
                    title = "自动删除",
                    description = "删除超过指定天数的日志。选「永久」则不按时间删除。",
                    currentLabel = settings.policy.retentionDays?.let { "$it 天" } ?: "永久",
                    options = listOf<Pair<Int?, String>>(null to "永久") +
                        LogRetentionPolicy.RETENTION_DAY_OPTIONS.map { it to "$it 天" },
                    selected = settings.policy.retentionDays,
                    onSelect = onRetentionDaysChange,
                    palette = palette
                )
                SettingChoiceCard(
                    title = "日志大小上限",
                    description = "超出后按最旧条目或分片 FIFO 删除。与「自动删除」任一先到即触发。",
                    currentLabel = settings.policy.maxSizeMb?.let { "$it MB" } ?: "无上限",
                    options = listOf<Pair<Int?, String>>(null to "无上限") +
                        LogRetentionPolicy.SIZE_MB_OPTIONS.map { it to "$it MB" },
                    selected = settings.policy.maxSizeMb,
                    onSelect = onMaxSizeMbChange,
                    palette = palette
                )
                ExportCard(
                    exportRedact = settings.exportRedact,
                    onToggleExportRedact = onToggleExportRedact,
                    onExportClick = onExportClick,
                    palette = palette
                )
                ClearAllButton(onClick = onRequestClear, palette = palette)
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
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
                text = "清空全部日志？",
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "网络请求日志与应用报错日志都会被删除，此操作不可恢复。",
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
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgGray)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "取消",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.danger)
                        .clickable(onClick = onConfirm),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "清空",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
