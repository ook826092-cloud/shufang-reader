@file:Suppress("FunctionNaming")
package app.shufang.reader.ui.home

// Modified by 随身书房 (2026-12-21): M2-A —— 阅读目标面板改用 mochi-compose MochiSheet +
// 冷灰白卡片 + MochiProgressRing + MochiChip，移除旧 LiquidGlass 壳与手绘动效；
// 2026-12-22 批 5：白卡统一走 ShufangMiuixCard（16dp 连续圆角分组卡，零描边零阴影），
// 全部文案走纯简体中文字符串资源。

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixCard
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixTheme
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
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
private const val GOAL_GRID_COLUMNS = 3
private val GoalCardCorner = 16.dp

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
    val resources = LocalResources.current
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    var selectedGoal by remember(dailyGoal) { mutableIntStateOf(dailyGoal) }

    LaunchedEffect(visible) {
        if (visible) sheetState.show() else sheetState.hide()
    }

    ShufangMiuixTheme {
        MochiSheet(
            state = sheetState,
            onDismiss = onDismiss,
            color = colors.canvas
        ) {
        MochiSheetHeader(
            title = stringResource(R.string.title_reading_goal),
            navigationIcon = {
                // 走 Sheet 自身收起动画，动画结束由 MochiSheet 回调 onDismiss。
                MochiBarIconButton(onClick = { sheetState.hide() }) {
                    ControlIcon(
                        imageVector = AppIcons.X,
                        contentDescription = stringResource(R.string.close),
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
            val remaining = if (hasGoal) {
                ((goalMs - todayReadingTime) / 60_000L).coerceAtLeast(0L).toInt()
            } else {
                0
            }

            ReadingGoalCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.goal_sheet_today_read),
                            style = textStyles.footnote,
                            color = colors.textSecondary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = formatGoalDuration(totalMinutes, resources),
                            style = textStyles.headlineLarge.copy(
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when {
                                !hasGoal -> stringResource(R.string.goal_sheet_no_goal)
                                remaining > 0 -> resources.getString(R.string.goal_sheet_remaining, remaining)
                                else -> stringResource(R.string.goal_sheet_reached)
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
                        text = resources.getString(R.string.goal_sheet_streak, streakDays),
                        style = textStyles.footnote,
                        color = colors.textSecondary
                    )
                }
                currentBook?.let { book ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = resources.getString(R.string.goal_sheet_current_book, book.title),
                        style = textStyles.footnote,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (weeklyData.isNotEmpty()) {
                ReadingGoalCard {
                    Text(
                        text = stringResource(R.string.goal_sheet_weekly_checkin),
                        style = textStyles.titleSmall,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        weeklyData.forEach { data ->
                            val met = dailyGoal > 0 && data.duration >= goalMs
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

            ReadingGoalCard {
                Text(
                    text = stringResource(R.string.label_daily_goal),
                    style = textStyles.titleSmall,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(12.dp))
                // 2026-12-23：6 个预设时长改 3×2 网格，每格约 92dp 宽（旧版六格等分一行每格仅 ~42dp，
                // MochiChip 内边距 14dp×2 + 「120」三位数字必被截断）；两行等宽排布肉眼清爽且热区充足。
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoalOptions.chunked(GOAL_GRID_COLUMNS).forEach { rowOptions ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowOptions.forEach { minutes ->
                                Box(Modifier.weight(1f)) {
                                    MochiChip(
                                        label = minutes.toString(),
                                        selected = selectedGoal == minutes,
                                        onClick = { selectedGoal = minutes },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.goal_sheet_pick_hint),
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
                    text = if (selectedGoal == dailyGoal) {
                        resources.getString(R.string.goal_sheet_current, dailyGoal)
                    } else {
                        resources.getString(R.string.goal_sheet_save, selectedGoal)
                    },
                    style = textStyles.labelLarge
                )
            }
        }
    }
    }
}

@Composable
private fun ReadingGoalCard(content: @Composable ColumnScope.() -> Unit) {
    ShufangMiuixCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = GoalCardCorner,
        insideMargin = PaddingValues(18.dp),
        content = content
    )
}

private fun formatGoalDuration(totalMinutes: Int, resources: android.content.res.Resources): String {
    if (totalMinutes <= 0) return resources.getString(R.string.time_minutes, 0)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> resources.getString(R.string.goal_sheet_duration_hm, hours, minutes)
        hours > 0 -> resources.getString(R.string.goal_sheet_duration_h, hours)
        else -> resources.getString(R.string.goal_sheet_duration_m, minutes)
    }
}
