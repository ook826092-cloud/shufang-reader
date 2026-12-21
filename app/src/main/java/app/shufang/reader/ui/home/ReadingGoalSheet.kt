package app.shufang.reader.ui.home

// Modified by 随身书房 (2026-12-21): M2-A —— 阅读目标面板改用 mochi-compose MochiSheet +
// 冷灰白卡片 + MochiProgressRing + MochiChip，移除旧 LiquidGlass 壳与手绘动效。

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.domain.model.Book
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.theme.MochiTheme

private val GoalOptions = listOf(15, 30, 45, 60, 90, 120)
private val GoalCardShape = RoundedCornerShape(20.dp)

@Composable
fun ReadingGoalSheet(
    visible: Boolean,
    todayReadingTime: Long,
    dailyGoal: Int,
    currentBook: Book?,
    weeklyData: List<DailyReading> = emptyList(),
    streakDays: Int = 0,
    onDismiss: () -> Unit,
    onSaveGoal: (Int) -> Unit
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    var selectedGoal by remember(dailyGoal) { mutableIntStateOf(dailyGoal) }

    LaunchedEffect(visible) {
        if (visible) sheetState.show() else sheetState.hide()
    }

    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        color = colors.canvas
    ) {
        MochiSheetHeader(
            title = "阅读目标",
            navigationIcon = {
                MochiBarIconButton(onClick = onDismiss) {
                    ControlIcon(
                        imageVector = AppIcons.X,
                        contentDescription = "关闭",
                        modifier = Modifier.size(20.dp),
                        tint = colors.textPrimary
                    )
                }
            }
        )
        MochiSheetContent {
            val totalMinutes = (todayReadingTime / 60_000L).toInt().coerceAtLeast(0)
            val hasGoal = dailyGoal > 0
            val goalMs = dailyGoal * 60_000L
            val progress = if (hasGoal) (todayReadingTime.toFloat() / goalMs).coerceIn(0f, 1f) else 0f
            val remaining = if (hasGoal) ((goalMs - todayReadingTime) / 60_000L).coerceAtLeast(0L).toInt() else 0

            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(GoalCardShape)
                    .background(colors.card)
                    .border(0.5.dp, colors.separator, GoalCardShape)
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("今日已读", style = textStyles.footnote, color = colors.textSecondary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = formatGoalMinutes(totalMinutes),
                            style = textStyles.headlineLarge.copy(
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when {
                                !hasGoal -> "还没有设置每日目标"
                                remaining > 0 -> "距离目标还差 $remaining 分钟"
                                else -> "今天的阅读目标已达成"
                            },
                            style = textStyles.footnote,
                            color = colors.textSecondary
                        )
                    }
                    MochiProgressRing(
                        progress = progress,
                        size = 78.dp,
                        strokeWidth = 8.dp,
                        color = colors.pillButton,
                        content = {
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                style = textStyles.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                        }
                    )
                }
                if (streakDays > 0) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "已连续阅读 $streakDays 天",
                        style = textStyles.footnote,
                        color = colors.textSecondary
                    )
                }
                currentBook?.let { book ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "正在读《${book.title}》",
                        style = textStyles.footnote,
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
            }

            if (weeklyData.isNotEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(GoalCardShape)
                        .background(colors.card)
                        .border(0.5.dp, colors.separator, GoalCardShape)
                        .padding(18.dp)
                ) {
                    Text("本周打卡", style = textStyles.titleSmall, color = colors.textPrimary)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        weeklyData.forEach { data ->
                            val met = dailyGoal > 0 && data.duration >= goalMs
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(if (met) colors.pillButton else colors.groupedBackground),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = data.dayLabel,
                                        style = textStyles.footnote.copy(fontWeight = FontWeight.Medium),
                                        color = if (met) colors.onPillButton else colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(GoalCardShape)
                    .background(colors.card)
                    .border(0.5.dp, colors.separator, GoalCardShape)
                    .padding(18.dp)
            ) {
                Text("每日目标", style = textStyles.titleSmall, color = colors.textPrimary)
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GoalOptions.forEach { minutes ->
                        Box(Modifier.weight(1f)) {
                            MochiChip(
                                label = "$minutes",
                                selected = selectedGoal == minutes,
                                onClick = { selectedGoal = minutes },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "选择每日阅读时长（分钟）",
                    style = textStyles.footnote,
                    color = colors.textSecondary
                )
            }

            MochiButton(
                onClick = {
                    if (selectedGoal > 0) {
                        onSaveGoal(selectedGoal)
                        onDismiss()
                    }
                },
                enabled = selectedGoal > 0 && selectedGoal != dailyGoal,
                style = MochiButtonStyle.Filled,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 50.dp
            ) {
                Text(
                    text = if (selectedGoal == dailyGoal) "当前目标 ${dailyGoal} 分钟" else "保存为每日 ${selectedGoal} 分钟",
                    style = textStyles.labelLarge
                )
            }
        }
    }
}

private fun formatGoalMinutes(totalMinutes: Int): String {
    if (totalMinutes <= 0) return "0 分钟"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours} 小时 ${minutes} 分"
        hours > 0 -> "${hours} 小时"
        else -> "${minutes} 分钟"
    }
}
