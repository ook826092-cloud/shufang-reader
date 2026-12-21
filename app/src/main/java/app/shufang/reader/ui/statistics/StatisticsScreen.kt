package app.shufang.reader.ui.statistics

// Modified by 随身书房 (2026-12-21): M2-A 全量换血 —— 统计页改用冷灰白背景 + 纯白圆角卡片 +
// mochi-compose 原生图表（MochiBarChart / MochiLineChart / MochiSectorChart / MochiProgressRing），
// 全部喂入应用真实阅读数据与中文文案，不再使用手绘 Canvas 旧图表与 backdrop 玻璃。

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shufang.reader.R
import app.shufang.reader.edition.EditionReadingJournalCard
import app.shufang.reader.edition.EditionReadingReviewEntry
import app.shufang.reader.edition.EditionVocabularyStatisticsCard
import app.shufang.reader.edition.editionHasForeignLanguageMode
import app.shufang.reader.edition.editionHasReadingJournal
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.bookshelf.AnnotationFeedActivity
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.components.LocalMainNavigationInsets
import app.shufang.reader.ui.statistics.report.ReadingReportKind
import app.shufang.reader.ui.statistics.report.ReadingReportPeriod
import app.shufang.reader.ui.theme.LocalMotionEnabled
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.chart.MochiChartPoint
import ui.feice.mochi.theme.MochiTheme

internal fun StatisticsSelection.reportPeriod(today: LocalDate): ReadingReportPeriod = when (scope) {
    StatisticsScope.ALL -> ReadingReportPeriod(ReadingReportKind.MONTH, today.year, today.monthValue - 1)
    StatisticsScope.WEEK -> range(today).start.let { ReadingReportPeriod(ReadingReportKind.WEEK, it.year, it.monthValue - 1, it.dayOfMonth) }
    StatisticsScope.MONTH -> ReadingReportPeriod(ReadingReportKind.MONTH, year, month0)
    StatisticsScope.YEAR -> ReadingReportPeriod(ReadingReportKind.YEAR, year)
}

/** Subtitle under the period title: "Through Nov 4" while the period is still running. */
@Composable internal fun periodSubtitle(period: StatisticsPeriod, today: LocalDate): String? =
    if (today in period.start..period.endInclusive)
        stringResource(R.string.insights_through, shortDate(today, today)) else null

private val StatCardShape = RoundedCornerShape(20.dp)
private val AppleBlue = Color(0xFF007AFF)
private val IndigoAccent = Color(0xFF5856D6)

@Composable
internal fun StatisticsScreen(
    onMessage: (String) -> Unit = {},
    viewModel: StatisticsViewModel = hiltViewModel(),
    onStartupContentDrawn: (() -> Unit)? = null,
    readingReviewEntry: @Composable (ReadingReportPeriod, Boolean) -> Unit = { period, compact ->
        EditionReadingReviewEntry(period, compact)
    },
    readingJournalCard: (@Composable () -> Unit)? =
        if (editionHasReadingJournal) {{ EditionReadingJournalCard() }} else null,
    vocabularyCard: (@Composable () -> Unit)? =
        if (editionHasForeignLanguageMode) {{ EditionVocabularyStatisticsCard() }} else null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navigation = LocalMainNavigationInsets.current
    var selectedDay by remember { mutableStateOf<LocalDate?>(null) }
    LaunchedEffect(state.error) { state.error?.let(onMessage) }
    val today = LocalDate.now()
    // Keep the previous figures on screen while a new period loads instead of flashing a spinner.
    val lastLoaded = remember { arrayOfNulls<StatisticsUiState>(1) }
    if (state.insights != null) lastLoaded[0] = state
    val shown = if (state.insights != null) state else lastLoaded[0].takeIf { state.error == null }
    val data = shown?.insights
    val charts = shown?.charts
    val stale by animateFloatAsState(if (shown != null && shown !== state) .55f else 1f,
        label = "statisticsStale")
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val listState = rememberLazyListState()
    val reportStartupDraw = if (onStartupContentDrawn != null &&
        ((data != null && charts != null) || state.error != null)
    ) {
        Modifier.drawWithContent {
            drawContent()
            onStartupContentDrawn()
        }
    } else Modifier

    Box(
        reportStartupDraw
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        LazyColumn(
            modifier = Modifier
                .padding(start = navigation.start)
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            state = listState,
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                bottom = (if (navigation.bottomBar) 140.dp else 64.dp) + navigation.bottomAccessory
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item("header") {
                Row(
                    Modifier
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 18.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.stats_title),
                            style = textStyles.headlineLarge.copy(
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = insightsDate(today, "MMMMdEEEE"),
                            style = textStyles.footnote,
                            color = colors.textSecondary
                        )
                    }
                    readingReviewEntry(state.selection.reportPeriod(today), true)
                }
            }

            item("tabs") {
                MochiSegmentedControl(
                    selectedIndex = state.selection.scope.ordinal.coerceIn(0, 3),
                    onSelect = { index -> viewModel.selectScope(StatisticsScope.values()[index]) },
                    items = persistentListOf(
                        stringResource(R.string.insights_all),
                        stringResource(R.string.tab_week),
                        stringResource(R.string.tab_month),
                        stringResource(R.string.tab_year)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (state.selection.scope != StatisticsScope.ALL) item("period") {
                val range = state.selection.range(today)
                val previousLabel = stringResource(R.string.insights_previous_period)
                val nextLabel = "下一周期"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MochiIconButton(
                        onClick = { viewModel.shift(-1) },
                        style = MochiButtonStyle.Tonal,
                        size = 38.dp,
                        modifier = Modifier.semantics { contentDescription = previousLabel }
                    ) {
                        ControlIcon(
                            imageVector = AppIcons.CaretLeft,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                            tint = colors.textPrimary
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = periodLabel(range),
                            style = textStyles.titleMedium,
                            color = colors.textPrimary
                        )
                        periodSubtitle(range, today)?.let { subtitle ->
                            Text(
                                text = subtitle,
                                style = textStyles.footnote,
                                color = colors.textSecondary
                            )
                        }
                    }
                    MochiIconButton(
                        onClick = { viewModel.shift(1) },
                        enabled = state.selection.shift(1, today) != state.selection,
                        style = MochiButtonStyle.Tonal,
                        size = 38.dp,
                        modifier = Modifier.semantics { contentDescription = nextLabel }
                    ) {
                        ControlIcon(
                            imageVector = AppIcons.CaretRight,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                            tint = colors.textPrimary
                        )
                    }
                }
            }

            if (shown == null || data == null || charts == null) {
                item("placeholder") {
                    if (state.error == null) {
                        Text(
                            text = "正在整理阅读记录…",
                            style = textStyles.subhead,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(vertical = 48.dp)
                        )
                    } else {
                        StatCard {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = stringResource(R.string.insights_load_failed),
                                    style = textStyles.titleSmall,
                                    color = colors.textPrimary
                                )
                                Spacer(Modifier.height(12.dp))
                                MochiButton(
                                    onClick = { viewModel.selectScope(state.selection.scope) },
                                    style = MochiButtonStyle.Tonal,
                                    minHeight = 40.dp
                                ) {
                                    Text("重试", style = textStyles.labelLarge, color = colors.textPrimary)
                                }
                            }
                        }
                    }
                }
            } else {
                val scope = shown.selection.scope
                val dim = Modifier.graphicsLayer { alpha = stale }
                val totalMs = data.activity.totalDuration
                val goalProgress = if (data.goalMinutes > 0 && data.elapsedDays > 0) {
                    (data.goalDays.toFloat() / data.elapsedDays.toFloat()).coerceIn(0f, 1f)
                } else 0f

                item("summary") {
                    StatCard(dim) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("阅读总览", style = textStyles.titleSmall, color = colors.textSecondary)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = formatReadingDuration(totalMs),
                                    style = textStyles.headlineLarge.copy(
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "日均 ${formatReadingDuration(data.dailyAverage)} · 阅读 ${data.readingDays} 天 · 连续 ${data.currentStreak} 天",
                                    style = textStyles.footnote,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            MochiProgressRing(
                                progress = goalProgress,
                                size = 78.dp,
                                strokeWidth = 8.dp,
                                color = AppleBlue,
                                content = {
                                    Text(
                                        text = if (data.goalMinutes > 0) "${(goalProgress * 100).roundToInt()}%" else "—",
                                        style = textStyles.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary
                                    )
                                }
                            )
                        }
                        if (data.goalMinutes > 0) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "每日目标 ${data.goalMinutes} 分钟 · 达标 ${data.goalDays}/${data.elapsedDays} 天",
                                style = textStyles.footnote,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                item("chart") {
                    val bars = charts.bars
                    val points = remember(bars.days, bars.values, scope) {
                        persistentListOf(
                            *bars.days.indices.map { index ->
                                val day = bars.days[index]
                                val value = (bars.values.getOrElse(index) { 0L } / 60_000f)
                                val label = when (scope) {
                                    StatisticsScope.WEEK -> weekdayLabel(day)
                                    StatisticsScope.YEAR -> "${day.monthValue}月"
                                    StatisticsScope.MONTH -> "${day.dayOfMonth}日"
                                    StatisticsScope.ALL -> shortDate(day, bars.today)
                                }
                                MochiChartPoint(label = label, value = value)
                            }.toTypedArray()
                        )
                    }
                    val title = when (scope) {
                        StatisticsScope.YEAR -> "每月阅读时长（分钟）"
                        StatisticsScope.WEEK -> "最近一周阅读时长（分钟）"
                        StatisticsScope.MONTH -> "每日阅读时长（分钟）"
                        StatisticsScope.ALL -> "最近 30 天阅读时长（分钟）"
                    }
                    StatCard(dim) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(title, style = textStyles.titleSmall, color = colors.textPrimary, modifier = Modifier.weight(1f))
                            Text(
                                "峰值 ${formatReadingDuration(bars.maximum)}",
                                style = textStyles.footnote,
                                color = colors.textSecondary
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        val valueFormatter: (Float) -> String = { value -> "${value.roundToInt()} 分钟" }
                        val onSelect: (Int?) -> Unit = { index ->
                            if (index != null) selectedDay = bars.days.getOrNull(index)
                        }
                        if (scope == StatisticsScope.MONTH || scope == StatisticsScope.ALL) {
                            ui.feice.mochi.chart.MochiLineChart(
                                points = points,
                                modifier = Modifier.fillMaxWidth().height(200.dp),
                                color = AppleBlue,
                                smooth = true,
                                showArea = true,
                                includeZero = true,
                                valueFormatter = valueFormatter,
                                onSelectionChange = onSelect
                            )
                        } else {
                            ui.feice.mochi.chart.MochiBarChart(
                                points = points,
                                modifier = Modifier.fillMaxWidth().height(200.dp),
                                color = AppleBlue,
                                valueFormatter = valueFormatter,
                                onSelectionChange = onSelect
                            )
                        }
                    }
                }

                item("composition") {
                    val readingMs = data.activity.readingDuration
                    val listeningMs = data.activity.listeningDuration
                    StatCard(dim) {
                        Text("阅读与听书构成", style = textStyles.titleSmall, color = colors.textPrimary)
                        Spacer(Modifier.height(12.dp))
                        if (readingMs + listeningMs <= 0L) {
                            Text(
                                "这个周期还没有阅读或听书记录。",
                                style = textStyles.subhead,
                                color = colors.textSecondary
                            )
                        } else {
                            val points = remember(readingMs, listeningMs) {
                                persistentListOf(
                                    MochiChartPoint("阅读", readingMs / 60_000f, AppleBlue),
                                    MochiChartPoint("听书", listeningMs / 60_000f, IndigoAccent)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ui.feice.mochi.chart.MochiSectorChart(
                                    points = points,
                                    modifier = Modifier.size(168.dp),
                                    innerRadiusRatio = 0.68f,
                                    valueFormatter = { value -> "${value.roundToInt()} 分钟" },
                                    centerContent = {
                                        Text(
                                            text = formatReadingDuration(readingMs + listeningMs),
                                            style = textStyles.footnote.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                )
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CompositionLegend(AppleBlue, "阅读", formatReadingDuration(readingMs))
                                    CompositionLegend(IndigoAccent, "听书", formatReadingDuration(listeningMs))
                                    if (data.dailyAverage > 0) {
                                        Text(
                                            "日均 ${formatReadingDuration(data.dailyAverage)}",
                                            style = textStyles.footnote,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item("metrics") {
                    Column(dim, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MetricTile("${data.readingDays} 天", "阅读天数", AppIcons.BooksPair.regular, Modifier.weight(1f))
                            MetricTile(formatReadingDuration(data.dailyAverage), "日均阅读", AppIcons.ChartBar, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MetricTile(
                                formatReadingDuration(data.bestDay?.value?.totalDuration ?: 0L),
                                "最佳单日",
                                AppIcons.ChartBar,
                                Modifier.weight(1f)
                            )
                            MetricTile("${data.longestStreak} 天", "最长连续", AppIcons.ChartBar, Modifier.weight(1f))
                        }
                    }
                }

                if (readingJournalCard != null || vocabularyCard != null) item("statistics-shortcuts") {
                    StatisticsShortcutCards(readingJournalCard, vocabularyCard)
                }

                item("books") {
                    val topBooks = remember(data.books) {
                        data.books.sortedByDescending { it.activity.totalDuration }.take(5)
                    }
                    if (topBooks.isNotEmpty()) StatCard(dim) {
                        Text("阅读最多的书", style = textStyles.titleSmall, color = colors.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        topBooks.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = textStyles.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (index == 0) AppleBlue else colors.textSecondary,
                                    modifier = Modifier.width(24.dp)
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = item.book.title,
                                        style = textStyles.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.book.author,
                                        style = textStyles.footnote,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = formatReadingDuration(item.activity.totalDuration),
                                    style = textStyles.footnote,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }

                item("annotations") {
                    val annotations = data.annotations
                    StatCard(dim) {
                        Text("批注与书签", style = textStyles.titleSmall, color = colors.textPrimary)
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            AnnotationCount("高亮", annotations.highlights)
                            AnnotationCount("下划线", annotations.underlines)
                            AnnotationCount("笔记", annotations.notes)
                            AnnotationCount("书签", annotations.bookmarks)
                        }
                        if (annotations.topTags.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "常用标签：" + annotations.topTags.joinToString(" · ") { "${it.first} ×${it.second}" },
                                style = textStyles.footnote,
                                color = colors.textSecondary
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        MochiButton(
                            onClick = { AnnotationFeedActivity.start(context) },
                            style = MochiButtonStyle.Tonal,
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 42.dp
                        ) {
                            Text("查看全部批注", style = textStyles.labelLarge, color = colors.textPrimary)
                        }
                    }
                }
            }

            item("bottom_spacing") {
                Spacer(Modifier.navigationBarsPadding().height(8.dp))
            }
        }

        selectedDay?.let { ReadingDaySheet(it, onDismiss = { selectedDay = null }) }
    }
}

@Composable
private fun StatCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = ShufangTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(StatCardShape)
            .background(colors.card)
            .border(0.5.dp, colors.separator, StatCardShape)
            .padding(18.dp),
        content = content
    )
}

@Composable
private fun CompositionLegend(color: Color, label: String, value: String) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, style = textStyles.footnote, color = colors.textSecondary)
            Text(
                value,
                style = textStyles.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
        }
    }
}

@Composable
private fun MetricTile(value: String, label: String, icon: ImageVector, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    Column(
        modifier = modifier
            .clip(StatCardShape)
            .background(colors.card)
            .border(0.5.dp, colors.separator, StatCardShape)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ControlIcon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = AppleBlue)
            Spacer(Modifier.width(6.dp))
            Text(label, style = textStyles.footnote, color = colors.textSecondary)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = textStyles.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AnnotationCount(label: String, count: Int) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = textStyles.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary
        )
        Text(label, style = textStyles.footnote, color = colors.textSecondary)
    }
}

private fun formatReadingDuration(durationMs: Long): String {
    val totalMinutes = (durationMs / 60_000L).coerceAtLeast(0L)
    if (totalMinutes == 0L) return if (durationMs > 0L) "不足 1 分钟" else "0 分钟"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours} 小时 ${minutes} 分"
        hours > 0 -> "${hours} 小时"
        else -> "${minutes} 分钟"
    }
}

private fun weekdayLabel(day: LocalDate): String = when (day.dayOfWeek.value) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    else -> "周日"
}

@Composable
internal fun StatisticsShortcutCards(
    journal: (@Composable () -> Unit)?,
    vocabulary: (@Composable () -> Unit)?
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.widthIn(max = 432.dp).fillMaxWidth()) {
            val gap = 12.dp
            val minimumHeight = (maxWidth - gap) / 2 * 0.94f
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                val cards = listOfNotNull(journal, vocabulary)
                cards.forEach { card ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = minimumHeight),
                        propagateMinConstraints = true
                    ) { card() }
                }
                // A lone card keeps its half-width square instead of stretching into a banner.
                if (cards.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun StatisticsShortcutCard(
    title: String,
    icon: ImageVector,
    tint: Color,
    detail: String? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val iconTint = tint
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && LocalMotionEnabled.current) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
        label = "shortcutCardPress"
    )
    val colors = ShufangTheme.colors
    Column(
        Modifier.fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(StatCardShape)
            .background(colors.card)
            .border(0.5.dp, colors.separator, StatCardShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick
            )
            .padding(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(icon, null, Modifier.size(22.dp), tint = iconTint)
            }
            Spacer(Modifier.weight(1f))
            ControlIcon(AppIcons.CaretRight, null, Modifier.size(16.dp), tint = colors.textSecondary.copy(alpha = 0.55f))
        }
        // Title and detail sit at the bottom of the square, whatever its height.
        Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
        Text(
            title,
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (detail != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                detail,
                color = colors.textSecondary,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
