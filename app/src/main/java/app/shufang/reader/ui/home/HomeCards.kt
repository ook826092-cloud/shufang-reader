@file:Suppress("FunctionNaming", "MagicNumber", "LongMethod", "MaxLineLength")

package app.shufang.reader.ui.home

// Rewritten by 随身书房 (2026-12-21): M2.2 主页 Apple Books / iOS HIG 全量重塑 ——
// 纯白分组卡 + 0.5dp 细线（浅色 #E5E5EA / OLED #38383A），零脏阴影、零无意义描边；
// 复用 mochi-compose 的 MochiSurface / MochiProgressRing / MochiButton / MochiEmptyState。
// 原 shufang/ui/components/ShufangHomeCards.kt（吸色 Hero 卡 + 手绘半圆仪表 + 之前读过小卡）已删除。

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.request.ImageRequest
import coil3.request.crossfade
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.ui.CoverFallbackTone
import app.shufang.reader.shufang.ui.HardcoverBookCover
import app.shufang.reader.shufang.ui.ShufangUiTokens
import app.shufang.reader.ui.animation.bookCoverMemoryCacheKey
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiSurface
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import java.util.Calendar
import kotlin.math.roundToInt

/** 主页分组卡统一圆角（与统计 / 目标面板的 16dp 分组卡一致）。 */
private val HomeCardShape = MochiRoundedRectangle(16.dp)
private val HomePillShape = MochiCapsule
private val HomeRecentShape = MochiRoundedRectangle(8.dp)

/** iOS 分组卡细线：浅色 #E5E5EA、OLED #38383A。 */
private val HomeHairlineLight = Color(0xFFE5E5EA)
private val HomeHairlineDark = Color(0xFF38383A)

internal const val HOME_RECENT_BOOKS_LIMIT = 8
internal const val HOME_TOP_BAR_COLLAPSE_DP = 48f

/** 「最近读过」最多展示 8 本有阅读记录的书籍（按最近阅读倒序，由 ViewModel 排好）。 */
internal fun homeRecentBooks(recent: List<Book>): List<Book> =
    recent.asSequence().filter { it.lastReadTime > 0L }.take(HOME_RECENT_BOOKS_LIMIT).toList()

/** 今日阅读目标进度：未设目标时恒为 0，设了目标则夹到 0..1。 */
internal fun readingGoalProgress(todayReadingTime: Long, dailyGoal: Int): Float {
    if (dailyGoal <= 0) return 0f
    val goalMs = dailyGoal * 60_000f
    return (todayReadingTime / goalMs).coerceIn(0f, 1f)
}

/** 大标题滚出首屏后收起为紧凑顶栏。 */
internal fun shouldCollapseHomeTopBar(firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int, thresholdPx: Float): Boolean =
    thresholdPx > 0f && (firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > thresholdPx)

@Composable
private fun hairlineColor(): Color {
    val colors = ShufangTheme.colors
    return if (colors.isDark) HomeHairlineDark else HomeHairlineLight
}

@Composable
private fun rememberCoverModel(book: Book): Any? {
    val context = LocalContext.current
    return remember(book.id, book.coverPath) {
        book.coverPath?.let { coverPath ->
            ImageRequest.Builder(context)
                .data(coverPath)
                .memoryCacheKey(bookCoverMemoryCacheKey(book.id, coverPath))
                .crossfade(false)
                .build()
        }
    }
}

/**
 * 主页「继续阅读」主卡（Apple Books 首页在读大书封）：
 * 整张纯白分组卡就是唯一「继续阅读」热区 —— 1 击直接进书；书封 108×152 精装书皮，
 * 书名 / 作者 / 3dp 进度条 / 已读百分比 + 纯黑胶囊主行动（视觉引导，不嵌套第二热区）。
 */
@Composable
internal fun HomeContinueCard(
    book: Book,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val hairline = hairlineColor()
    val coverModel = rememberCoverModel(book)
    val progress = book.readingProgress.coerceIn(0f, 1f)
    val percent = (progress * 100f + 0.5f).toInt().coerceIn(0, 100)
    val continueLabel = stringResource(R.string.home_continue_reading)
    val progressLabel = stringResource(R.string.home_read_percent, percent)
    val accent = ShufangUiTokens.accentBlue(colors.isDark)

    MochiSurface(
        onClick = onClick,
        shape = HomeCardShape,
        color = colors.card,
        contentColor = colors.textPrimary,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.clearAndSetSemantics { }) {
                HardcoverBookCover(
                    title = book.title,
                    coverModel = coverModel,
                    modifier = Modifier.size(width = 108.dp, height = 152.dp),
                    fallbackTone = CoverFallbackTone.CoolWhite,
                    compactFallback = true,
                    contentDescription = null
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = textStyles.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (book.author.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = book.author,
                        style = textStyles.footnote,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(colors.separator, HomePillShape)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .background(accent, HomePillShape)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = progressLabel,
                    style = textStyles.footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .clip(HomePillShape)
                        .background(colors.pillButton)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = continueLabel,
                        style = textStyles.labelLarge,
                        color = colors.onPillButton,
                        maxLines = 1
                    )
                    Spacer(Modifier.width(2.dp))
                    ControlIcon(
                        imageVector = AppIcons.CaretRight,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = colors.onPillButton
                    )
                }
            }
        }
        Box(Modifier.matchParentSize().border(0.5.dp, hairline, HomeCardShape))
    }
}

/**
 * 「最近读过」书架条目：无卡片底板、只留书封 + 书名 + 进度/日期，水平划过，去过度卡片化。
 */
@Composable
internal fun HomeRecentBookItem(
    book: Book,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val coverModel = rememberCoverModel(book)
    Column(
        modifier = modifier
            .width(92.dp)
            .clip(HomeRecentShape)
            .lumiRowClickable(onClick = onClick)
            .padding(bottom = 4.dp)
    ) {
        Box(Modifier.clearAndSetSemantics { }) {
            HardcoverBookCover(
                title = book.title,
                coverModel = coverModel,
                modifier = Modifier.size(width = 92.dp, height = 130.dp),
                fallbackTone = CoverFallbackTone.CoolWhite,
                compactFallback = true,
                contentDescription = null
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = book.title,
            style = textStyles.titleSmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = textStyles.footnote,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 阅读目标分组卡：今日分钟 / 目标 + MochiProgressRing 环 + 本周打卡点（只读，无假按钮语义）
 * + 清晰独立的「设置每日阅读目标」「统计」入口。
 * 不再承载「继续阅读」按钮 —— 继续阅读只由上方在读主卡 1 击进书，设目标单独入口。
 */
@Composable
internal fun HomeReadingGoalCard(
    todayReadingTime: Long,
    dailyGoal: Int,
    streakDays: Int,
    weeklyData: List<DailyReading>,
    onSetGoal: () -> Unit,
    onOpenStatistics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val hairline = hairlineColor()
    val todayMinutes = (todayReadingTime / 60_000L).toInt().coerceAtLeast(0)
    val hasGoal = dailyGoal > 0
    val progress = readingGoalProgress(todayReadingTime, dailyGoal)
    val percent = (progress * 100f).roundToInt()
    val accent = ShufangUiTokens.accentBlue(colors.isDark)
    val caption = if (hasGoal) {
        stringResource(R.string.home_goal_caption, todayMinutes, dailyGoal)
    } else {
        stringResource(R.string.home_goal_caption_no_goal, todayMinutes)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(HomeCardShape)
            .background(colors.card)
            .border(0.5.dp, hairline, HomeCardShape)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = caption,
                    style = textStyles.bodyMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (streakDays > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.home_streak_days, streakDays),
                        style = textStyles.footnote,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            MochiProgressRing(
                progress = if (hasGoal) progress else 0f,
                size = 72.dp,
                strokeWidth = 7.dp,
                color = accent,
                trackColor = hairline,
                content = {
                    Text(
                        text = if (hasGoal) "$percent%" else "—",
                        style = textStyles.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                }
            )
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(hairline))
        if (weeklyData.isNotEmpty()) {
            WeeklyCheckInRow(
                weeklyData = weeklyData,
                dailyGoal = dailyGoal,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp)
            )
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(hairline))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MochiButton(
                onClick = onSetGoal,
                style = MochiButtonStyle.Tonal,
                minHeight = 44.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stringResource(R.string.set_daily_goal),
                    style = textStyles.labelLarge,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            MochiButton(
                onClick = onOpenStatistics,
                style = MochiButtonStyle.Tonal,
                minHeight = 44.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) {
                Text(
                    text = stringResource(R.string.statistics_title),
                    style = textStyles.labelLarge,
                    color = colors.textPrimary,
                    maxLines = 1
                )
                Spacer(Modifier.width(2.dp))
                ControlIcon(
                    imageVector = AppIcons.CaretRight,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = colors.textPrimary
                )
            }
        }
    }
}

/**
 * 本周打卡（只读）：达标＝纯黑圆点 + 反白字；今天未达标＝蓝色 1.5dp 圆环；其余＝浅灰底次文字。
 * 纯展示节点，不再挂可点击按钮语义。
 */
@Composable
private fun WeeklyCheckInRow(
    weeklyData: List<DailyReading>,
    dailyGoal: Int,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val todayIndex = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1 // 0=周日
    val hasGoal = dailyGoal > 0
    val goalMs = dailyGoal * 60_000L
    val accent = ShufangUiTokens.accentBlue(colors.isDark)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        weeklyData.forEachIndexed { index, data ->
            val isToday = index == todayIndex
            val goalMet = if (hasGoal) data.duration >= goalMs else data.duration > 0L
            val shape = CircleShape
            val chipModifier = when {
                goalMet -> Modifier.clip(shape).background(colors.pillButton)
                isToday && hasGoal -> Modifier.clip(shape).background(colors.groupedBackground)
                    .border(1.5.dp, accent, shape)
                else -> Modifier.clip(shape).background(colors.groupedBackground)
            }
            Box(
                modifier = Modifier.size(34.dp).then(chipModifier),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = data.dayLabel,
                    style = textStyles.labelMedium.copy(
                        fontWeight = if (goalMet || isToday) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = when {
                        goalMet -> colors.onPillButton
                        isToday -> colors.textPrimary
                        else -> colors.textSecondary
                    },
                    maxLines = 1
                )
            }
        }
    }
}

/** 空书库：一张纯白分组卡承载 MochiEmptyState + 主按钮「导入」。 */
@Composable
internal fun HomeEmptyLibraryCard(
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val hairline = hairlineColor()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(HomeCardShape)
            .background(colors.card)
            .border(0.5.dp, hairline, HomeCardShape)
    ) {
        MochiEmptyState(
            title = stringResource(R.string.home_empty_library),
            message = stringResource(R.string.home_manage_hint),
            icon = {
                ControlIcon(
                    imageVector = AppIcons.Book,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = colors.textSecondary
                )
            },
            action = {
                MochiButton(
                    onClick = onImportClick,
                    style = MochiButtonStyle.Filled,
                    minHeight = 44.dp,
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = stringResource(R.string.import_books),
                        style = textStyles.labelLarge,
                        color = colors.onPillButton,
                        maxLines = 1
                    )
                }
            }
        )
    }
}
