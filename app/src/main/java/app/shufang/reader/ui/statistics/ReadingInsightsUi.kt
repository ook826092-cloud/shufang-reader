package app.shufang.reader.ui.statistics

import app.shufang.reader.ui.components.LumiMorphText
import app.shufang.reader.ui.icons.ControlIcon

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import app.shufang.reader.R
import app.shufang.reader.domain.model.*
import app.shufang.reader.domain.repository.*
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButton
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButtonStyle
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixCard
import app.shufang.reader.ui.bookshelf.BookDetailsActivity
import app.shufang.reader.ui.bookshare.BookShareActivity
import app.shufang.reader.ui.components.*
import app.shufang.reader.ui.animation.VisualMotion
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.animation.shufangPressable
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixBottomSheet
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.theme.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiEmptyState
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor

// ---------------------------------------------------------------------------------------------
// Cards and labels
// ---------------------------------------------------------------------------------------------

/** Content card (Content surface role — never refracts the captured scroll layer it lives in). */
@Composable internal fun InsightsCard(
    title: String?,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    tint: Color = AppColors.Accent,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxWidth().insightsCardSurface().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (title != null) InsightsCardHeader(title, icon, tint, action)
        content()
    }
}

@Composable internal fun InsightLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, color = AppColors.TextSecondary, fontSize = AppType.Caption, modifier = modifier)
}

internal fun periodLabel(period: StatisticsPeriod): String {
    val today = LocalDate.now()
    return if (period.start.year == period.endInclusive.year && period.start.dayOfYear == 1 && period.endInclusive.dayOfYear >= 365)
        period.start.year.toString()
    else if (period.start.dayOfMonth == 1 && period.endInclusive == YearMonth.from(period.start).atEndOfMonth())
        insightsDate(period.start, "yMMMM")
    else if (period.start == period.endInclusive) shortDate(period.start, today)
    else {
        val sameYear = period.start.year == period.endInclusive.year && period.start.year == today.year
        if (sameYear) shortDate(period.start, today) + " – " + shortDate(period.endInclusive, today)
        else insightsDate(period.start, "yMMMd") + " – " + insightsDate(period.endInclusive, "yMMMd")
    }
}

@Composable internal fun PeriodNavigation(label: String, canNext: Boolean, previous: () -> Unit, next: () -> Unit,
    subtitle: String? = null, glass: Boolean = true) {
    InsightsPeriodHeader(label, subtitle, canPrevious = true, canNext = canNext,
        previousDescription = stringResource(R.string.insights_previous_period),
        nextDescription = stringResource(R.string.insights_next_period),
        previous = previous, next = next, glass = glass)
}

// ---------------------------------------------------------------------------------------------
// Hero, metrics and summaries
// ---------------------------------------------------------------------------------------------

/** Cover with soft depth; a missing cover becomes a tinted typographic placeholder. */
@Composable internal fun InsightsBookCover(book: Book, modifier: Modifier = Modifier) {
    val shape = AppRoundedCornerShape(6.dp)
    val eInk = LocalEInkMode.current
    val palette = listOf(InsightsHue.Blue, InsightsHue.Indigo, InsightsHue.Teal, InsightsHue.Orange, InsightsHue.Pink, InsightsHue.Green)
    val base = hue(palette[abs(book.title.hashCode() % palette.size)])
    Box(modifier.clip(shape)
        .then(if (eInk) Modifier.border(1.dp, Color.Black, shape) else Modifier)
        .background(if (eInk) Color.White else AppColors.BgGray), Alignment.Center) {
        if (book.coverPath.isNullOrBlank()) {
            // 无封面占位：纯色主题色底（遵守 mochi 规范，不用渐变填充）。
            Box(Modifier.fillMaxSize().background(if (eInk) Color.White else base.copy(alpha = .85f)), Alignment.Center) {
                Text(book.title, modifier = Modifier.padding(5.dp), color = if (eInk) Color.Black else Color.White,
                    fontSize = AppType.Caption2, fontWeight = FontWeight.SemiBold, fontFamily = resolveAppFontFamily(KaiTi),
                    maxLines = 4, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        } else AsyncImage(book.coverPath, book.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

// ---------------------------------------------------------------------------------------------
// Charts
// ---------------------------------------------------------------------------------------------

/**
 * Month calendar of circular day cells (intensity = time), or a year heatmap. With [annotations]
 * (single-book archive) each cell lists read/listen minutes and new marks instead.
 */
@Composable internal fun ActivityCalendar(period: StatisticsPeriod, daily: Map<LocalDate, ActivityDuration>,
    annotations: Map<LocalDate, Int>? = null, firstDayOfWeek: java.time.DayOfWeek = java.time.DayOfWeek.SUNDAY,
    onDay: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val data = remember(period, daily, today, firstDayOfWeek) {
        prepareActivityCalendar(period, daily, today, firstDayOfWeek)
    }
    ActivityCalendar(data, daily, annotations, firstDayOfWeek, onDay)
}

@Composable internal fun ActivityCalendar(
    data: ActivityCalendarData,
    daily: Map<LocalDate, ActivityDuration>,
    annotations: Map<LocalDate, Int>? = null,
    firstDayOfWeek: java.time.DayOfWeek = java.time.DayOfWeek.SUNDAY,
    onDay: (LocalDate) -> Unit
) {
    val (_, weeks, maximum, today) = data
    // Progress is read only inside layer lambdas.
    val grow = rememberPlayOnce(data.period, 900)
    val accent = insightsAccent()
    if (weeks.size > 10) {
        YearHeatmap(data, daily, grow, onDay)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (day in 0..6) {
                Text(firstDayOfWeek.plus(day.toLong()).getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    color = AppColors.TextSecondary, modifier = Modifier.weight(1f), fontSize = AppType.Caption2,
                    textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
            }
        }
        weeks.forEachIndexed { row, week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (week + List(7 - week.size) { null }).forEachIndexed { column, day ->
                    val activity = daily[day] ?: ActivityDuration()
                    val level = activity.totalDuration.toFloat() / maximum
                    val interaction = remember { MutableInteractionSource() }
                    val clickable = day != null && day <= today
                    val cellModifier = Modifier.weight(1f)
                        .graphicsLayer {
                            val wave = ((grow.value * 1.6f) - (row + column) * .06f).coerceIn(0f, 1f)
                            alpha = wave; val s = .7f + .3f * wave; scaleX = s; scaleY = s
                        }
                        .then(if (clickable) Modifier.semantics { contentDescription = day.toString() }
                            .shufangPressable(interaction, pressedScale = .9f).clickable(interaction, indication = null) { onDay(day!!) } else Modifier)
                    if (annotations == null) MonthDayCell(day, activity.totalDuration > 0, level, day == today, accent, cellModifier)
                    else ArchiveDayCell(day, activity, annotations[day] ?: 0, day == today, level, accent, cellModifier)
                }
            }
        }
        InsightLabel(stringResource(if (annotations == null) R.string.insights_tap_hint else R.string.insights_calendar_hint))
    }
}

@Composable private fun MonthDayCell(day: LocalDate?, active: Boolean, level: Float, isToday: Boolean, accent: Color, modifier: Modifier) {
    val eInk = LocalEInkMode.current
    Box(modifier.aspectRatio(1f).padding(2.dp), Alignment.Center) {
        if (day == null) return@Box
        val strong = active && (eInk || level > .5f)
        Box(Modifier.fillMaxSize().clip(CircleShape)
            .then(if (active) Modifier.background(if (eInk) Color.Black.copy(alpha = .25f + .75f * level) else accent.copy(alpha = .2f + .8f * level)) else Modifier)
            .then(if (isToday) Modifier.border(1.5.dp, if (eInk) Color.Black else accent, CircleShape) else Modifier), Alignment.Center) {
            Text(day.dayOfMonth.toString(), fontSize = AppType.Footnote,
                fontWeight = if (isToday || active) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    strong -> Color.White
                    day > LocalDate.now() -> AppColors.TextSecondary.copy(alpha = .45f)
                    active -> AppColors.TextPrimary
                    else -> AppColors.TextSecondary
                })
        }
    }
}

@Composable private fun ArchiveDayCell(day: LocalDate?, activity: ActivityDuration, marks: Int, isToday: Boolean, level: Float,
    accent: Color, modifier: Modifier) {
    val shape = AppRoundedCornerShape(10.dp)
    // Every cell gets the height of the fullest cell (date + read/listen/marks lines) so the
    // grid stays even regardless of which values a day has.
    val cellHeight = with(LocalDensity.current) { AppType.Footnote.toDp() * 1.45f + AppType.Caption2.toDp() * 1.45f * 3 } + 10.dp
    Column(modifier.height(cellHeight).clip(shape)
        .background(if (day != null && activity.totalDuration > 0) accent.copy(alpha = .1f + .22f * level) else AppColors.BgGray.copy(alpha = if (day == null) 0f else 1f))
        .then(if (isToday) Modifier.border(1.5.dp, accent, shape) else Modifier)
        .padding(vertical = 4.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)) {
        if (day == null) return@Column
        Text(day.dayOfMonth.toString(), color = AppColors.TextPrimary, fontSize = AppType.Footnote, fontWeight = FontWeight.SemiBold)
        if (day <= LocalDate.now() && (activity.totalDuration > 0 || marks > 0)) {
            if (activity.readingDuration > 0) Text(stringResource(R.string.insights_read_minutes, activity.readingDuration / 60_000), color = accent,
                fontSize = AppType.Caption2, maxLines = 1)
            if (activity.listeningDuration > 0) Text(stringResource(R.string.insights_listen_minutes, activity.listeningDuration / 60_000),
                color = listenColor(), fontSize = AppType.Caption2, maxLines = 1)
            if (marks > 0) Text(stringResource(R.string.insights_day_marks, marks), color = AppColors.TextSecondary, fontSize = AppType.Caption2, maxLines = 1)
        }
    }
}

@Composable private fun YearHeatmap(data: ActivityCalendarData, daily: Map<LocalDate, ActivityDuration>,
    grow: State<Float>, onDay: (LocalDate) -> Unit) {
    val (period, weeks, maximum, today, todayWeek) = data
    val scroll = androidx.compose.runtime.key(period) { rememberLazyListState(todayWeek) }
    val accent = insightsAccent()
    val empty = AppColors.BgGray
    val levels = remember { listOf(0f, .3f, .52f, .76f, 1f) }
    val dayShape = AppRoundedCornerShape(3.5.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(state = scroll, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            itemsIndexed(weeks, key = { index, _ -> index }) { index, week ->
                Column(Modifier.graphicsLayer { alpha = ((grow.value * 1.5f) - index / weeks.size.toFloat() * .5f).coerceIn(0f, 1f) },
                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val monthStart = week.firstOrNull { it?.dayOfMonth == 1 }
                    Box(Modifier.width(14.dp).height(16.dp)) {
                        if (monthStart != null) Text(insightsDate(monthStart, "LLL"), color = AppColors.TextSecondary, fontSize = AppType.Caption2,
                            maxLines = 1, softWrap = false, modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true))
                    }
                    week.forEach { day ->
                        val duration = daily[day]?.totalDuration ?: 0L
                        val level = if (duration <= 0) 0 else (1 + (duration * 4 / (maximum + 1)).toInt()).coerceAtMost(4)
                        val color = if (level == 0) empty else accent.copy(alpha = levels[level])
                        Box(Modifier.size(14.dp).clip(dayShape).background(color)
                            .then(if (day == today) Modifier.border(1.dp, AppColors.TextPrimary.copy(alpha = .6f), dayShape) else Modifier)
                            .then(if (day != null && day <= today) Modifier.semantics { contentDescription = day.toString() }.clickable { onDay(day) } else Modifier))
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            InsightLabel(stringResource(R.string.insights_tap_hint), Modifier.weight(1f))
            levels.forEach { alpha ->
                Box(Modifier.size(10.dp).clip(AppRoundedCornerShape(2.5.dp)).background(if (alpha == 0f) empty else accent.copy(alpha = alpha)))
            }
        }
    }
}

@Composable
internal fun ActivityBars(
    days: List<LocalDate>,
    daily: Map<LocalDate, ActivityDuration>,
    monthly: Boolean = false,
    chartHeight: Dp = 128.dp,
    onDay: ((LocalDate) -> Unit)? = null
) {
    val today = LocalDate.now()
    val data = remember(days, daily, today) { prepareActivityBars(days, daily, today) }
    ActivityBars(data, monthly, chartHeight, onDay)
}

/**
 * Capsule bar chart that fits the card width: bars spring up in a left-to-right wave, a dashed
 * line marks the daily average, today is highlighted and each bar opens that day's details.
 */
@Composable internal fun ActivityBars(data: ActivityBarData, monthly: Boolean = false,
    chartHeight: Dp = 128.dp, onDay: ((LocalDate) -> Unit)? = null) {
    val (days, values, peak, average, today) = data
    if (days.isEmpty()) return
    val axis = remember(peak) { activityAxis(peak) }
    val maximum = axis.maximumMillis
    val motion = insightsMotion()
    val grow = rememberPlayOnce("bars-${days.first()}-${days.size}", 1000)
    val accent = insightsAccent()
    val brush = barBrush(accent)
    val divider = AppColors.Divider
    val averageColor = AppColors.TextSecondary.copy(alpha = .7f)
    val averageFraction = animateFloatAsState((average.toFloat() / maximum).coerceIn(0f, 1f),
        if (motion) VisualMotion.spring(dampingRatio = .85f, stiffness = 200f) else snap(), label = "barsAverage")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Box(Modifier.height(chartHeight).padding(end = 6.dp)) {
                val hours = axis.stepMinutes % 60L == 0L
                for (i in 0..axis.intervals) {
                    val value = i * axis.stepMinutes / (if (hours) 60 else 1)
                    Text(
                        if (i == axis.intervals) stringResource(
                            if (hours) R.string.time_hours else R.string.time_minutes, value
                        ) else value.toString(),
                        modifier = Modifier.align(Alignment.CenterEnd)
                            .offset(y = chartHeight * (.5f - i.toFloat() / axis.intervals)),
                        color = AppColors.TextSecondary.copy(alpha = .72f),
                        fontSize = AppType.Caption2, maxLines = 1, softWrap = false
                    )
                }
            }
            BoxWithConstraints(Modifier.weight(1f)) {
                var inspection by remember(days) { mutableIntStateOf(-1) }
                val plotWidth = maxWidth
                val step = plotWidth / days.size
                val barWidth = (step * if (days.size <= 12) .5f else .62f).coerceIn(3.dp, 24.dp)
                Column {
                    Box(Modifier.fillMaxWidth().height(chartHeight).pointerInput(days, today) {
                        fun inspect(x: Float) {
                            val slot = (x / size.width.coerceAtLeast(1) * days.size).toInt().coerceIn(days.indices)
                            inspection = if (days[slot] <= today) slot else -1
                        }
                        detectDragGesturesAfterLongPress(
                            onDragStart = { inspect(it.x) },
                            onDragCancel = { inspection = -1 },
                            onDragEnd = { inspection = -1 }
                        ) { change, _ -> change.consume(); inspect(change.position.x) }
                    }) {
                        Canvas(Modifier.matchParentSize()) {
                            drawLine(divider, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                            for (i in 1..axis.intervals) {
                                val y = size.height * (1f - i.toFloat() / axis.intervals)
                                drawLine(averageColor.copy(alpha = .14f), Offset(0f, y), Offset(size.width, y), .5.dp.toPx())
                            }
                            if (average > 0) {
                                val y = size.height * (1f - averageFraction.value * grow.value)
                                drawLine(averageColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
                            }
                        }
                        Row(Modifier.fillMaxSize()) {
                            days.forEachIndexed { index, day ->
                                val target = values[index].toFloat() / maximum
                                val fraction = animateFloatAsState(target,
                                    if (motion) VisualMotion.spring(dampingRatio = .78f, stiffness = 260f) else snap(), label = "bar")
                                val lag = .45f * index / days.size
                                val future = day > today
                                val interaction = remember { MutableInteractionSource() }
                                Box(Modifier.weight(1f).fillMaxHeight()
                                    .semantics { contentDescription = day.toString() }
                                    .then(if (onDay != null && !future) Modifier.clickable(interaction, indication = null) { onDay(day) } else Modifier),
                                    Alignment.BottomCenter) {
                                    if (values[index] > 0) {
                                        val highlighted = day == today || monthly && YearMonth.from(day) == YearMonth.from(today)
                                        val barFill = if (highlighted) remember(accent) {
                                            Brush.verticalGradient(listOf(accent, accent))
                                        } else brush
                                        Canvas(Modifier.width(barWidth).fillMaxHeight()
                                            .graphicsLayer {
                                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f)
                                                scaleY = if (motion) InsightsOvershoot.transform(((grow.value - lag) / (1f - .45f)).coerceIn(0f, 1f)) else 1f
                                            }
                                            .shufangPressable(interaction, pressedScale = .92f)) {
                                            // Changing the period updates only the painted height.
                                            val height = (size.height * fraction.value.coerceIn(.015f, 1f)).roundToInt().toFloat()
                                            inset(top = size.height - height, left = 0f, right = 0f, bottom = 0f) {
                                                drawRoundRect(barFill, cornerRadius = CornerRadius(minOf(size.width, size.height) / 2f),
                                                    alpha = if (day == today) 1f else .92f)
                                            }
                                        }
                                    } else Box(Modifier.padding(bottom = 1.dp).size(minOf(barWidth, 5.dp)).clip(CircleShape)
                                        .background(if (future) divider.copy(alpha = .5f) else divider))
                                }
                            }
                        }
                        if (inspection in days.indices) {
                            val width = minOf(126.dp, plotWidth)
                            val left by animateDpAsState(
                                (step * (inspection + .5f) - width / 2).coerceIn(0.dp, plotWidth - width),
                                if (motion) VisualMotion.spring(.96f, 950f) else snap(), label = "barHint")
                            val date = insightsDate(days[inspection], if (monthly) "LLL" else "MM/dd")
                            LumiMorphText(date + " · " + insightsDuration(values[inspection]),
                                Modifier.offset(x = left).width(width).background(AppColors.CardBg, CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                fontSize = AppType.Caption2, color = AppColors.TextPrimary)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth()) {
                        days.forEachIndexed { index, day ->
                            val show = days.size <= 12 || (days.size - 1 - index) % 7 == 0
                            val current = if (monthly) YearMonth.from(day) == YearMonth.from(today) else day == today
                            Box(Modifier.weight(1f), Alignment.Center) {
                                if (show) Text(
                                    when {
                                        monthly -> insightsDate(day, "LLL")
                                        days.size <= 7 -> day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                                        else -> day.dayOfMonth.toString()
                                    }, color = if (current) accent else AppColors.TextSecondary, fontSize = AppType.Caption2,
                                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false,
                                    modifier = Modifier.wrapContentWidth(unbounded = true))
                            }
                        }
                    }
                }
            }
        }
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (average > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(14.dp, 2.dp)) {
                    drawLine(averageColor, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))
                }
                Spacer(Modifier.width(6.dp))
                InsightLabel(stringResource(R.string.insights_daily_average) + " " + insightsDuration(average))
            }
            if (onDay != null && !monthly) InsightLabel(stringResource(R.string.insights_tap_hint))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Day details
// ---------------------------------------------------------------------------------------------

internal data class DayBook(val book: Book, val activity: ActivityDuration, val annotations: AnnotationPeriodSummary)
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class ReadingDayViewModel @Inject constructor(private val repository: ReadingRepository, private val books: BookRepository) : ViewModel() {
    private val query = MutableStateFlow<Pair<LocalDate, String?>?>(null)
    val entries: StateFlow<List<DayBook>?> = query.filterNotNull().flatMapLatest { (date, bookId) ->
        val zone = ZoneId.systemDefault()
        val period = StatisticsPeriod(date, date)
        val source: Flow<List<DayBook>> = if (bookId != null) {
            combine(repository.getBookDailyActivity(bookId), books.getAllBooks(),
                repository.getNotesByBookId(bookId), repository.getBookmarksByBookId(bookId)) { days, library, notes, bookmarks ->
                val context = currentCoroutineContext()
                context.ensureActive()
                val book = library.firstOrNull { it.id == bookId }
                val day = days.firstOrNull { readingLocalDate(it.date) == date }
                val dayNotes = notes.filterIndexed { index, note ->
                    if (index % 128 == 0) context.ensureActive()
                    java.time.Instant.ofEpochMilli(note.createdAt).atZone(zone).toLocalDate() == date
                }
                val dayBookmarks = bookmarks.filterIndexed { index, mark ->
                    if (index % 128 == 0) context.ensureActive()
                    java.time.Instant.ofEpochMilli(mark.createdAt).atZone(zone).toLocalDate() == date
                }
                context.ensureActive()
                if (book == null || (day == null && dayNotes.isEmpty() && dayBookmarks.isEmpty())) {
                    emptyList()
                } else {
                    listOf(
                        DayBook(
                            book,
                            ActivityDuration(day?.readingDuration ?: 0, day?.listeningDuration ?: 0),
                            summarizeAnnotations(dayNotes, dayBookmarks)
                        )
                    )
                }
            }
        } else {
            combine(
                repository.getRecordsByDate(date.readingDate()),
                books.getAllBooks(),
                repository.observeTextNotesCreatedBetween(period.startMillis(zone), period.endMillis(zone)),
                repository.observeBookmarksCreatedBetween(period.startMillis(zone), period.endMillis(zone))
            ) { records, library, notes, bookmarks ->
                val context = currentCoroutineContext()
                context.ensureActive()
                val totals = records.groupBy { it.bookId }
                val notesByBook = notes.groupBy { it.bookId }
                val bookmarksByBook = bookmarks.groupBy { it.bookId }
                val result = library.mapIndexedNotNull { index, book ->
                    if (index % 128 == 0) context.ensureActive()
                    if (book.isHidden || (bookId != null && book.id != bookId)) return@mapIndexedNotNull null
                    val bookRecords = totals[book.id].orEmpty()
                    val bookNotes = notesByBook[book.id].orEmpty()
                    val bookBookmarks = bookmarksByBook[book.id].orEmpty()
                    if (bookRecords.isEmpty() && bookNotes.isEmpty() && bookBookmarks.isEmpty()) return@mapIndexedNotNull null
                    DayBook(book, ActivityDuration(bookRecords.sumOf { it.duration }, bookRecords.sumOf { it.listeningDuration }),
                        summarizeAnnotations(bookNotes, bookBookmarks))
                }
                context.ensureActive()
                result
                    .sortedByDescending { it.activity.totalDuration }
            }
        }
        // 首次真实发射前先发 null（加载态），不再用空列表冒充「这一天没有阅读记录」。
        flow<List<DayBook>?> {
            emit(null)
            emitAll(source)
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun load(date: LocalDate, bookId: String?) { query.value = date to bookId }
}

/** Compact grouped sheet for one day's reading details (miuix OverlayBottomSheet + 16dp white cards). */
@Composable internal fun ReadingDaySheet(date: LocalDate, bookId: String? = null,
    model: ReadingDayViewModel = hiltViewModel(key = "reading-day-${bookId.orEmpty()}"), onDismiss: () -> Unit) {
    LaunchedEffect(date, bookId) { model.load(date, bookId) }
    val entries by model.entries.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // 收起时先播完半弹层退场动画，再由 onDismissFinished 通知外层卸载。
    var sheetShown by remember { mutableStateOf(true) }
    // 紧凑自适应高度半弹层（miuix OverlayBottomSheet）：内容多高就占多高，最高到状态栏下沿；
    // 空日期只显示紧凑空态，绝不再用整屏 Large Sheet 撑出一整屏大白板。
    ShufangMiuixBottomSheet(
        show = sheetShown,
        onDismissRequest = { sheetShown = false },
        onDismissFinished = onDismiss,
        title = dayTitle(date),
        backgroundColor = ShufangTheme.colors.groupedBackground,
        startAction = {
            // 走 Sheet 自己的收起动画，动画结束后由 onDismissFinished 卸载。
            MochiBarIconButton(onClick = { sheetShown = false }) {
                ControlIcon(AppIcons.X, stringResource(R.string.close), Modifier.size(20.dp), AppColors.TextPrimary)
            }
        }
    ) {
        ProvideInsightsMotion {
            val dayEntries = entries
            if (dayEntries == null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    MochiActivityIndicator(size = 24.dp, color = AppColors.TextSecondary)
                }
            } else if (dayEntries.isEmpty()) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
                    MochiEmptyState(
                        title = stringResource(R.string.insights_day_empty_title),
                        message = stringResource(R.string.insights_day_empty_message),
                        icon = {
                            ControlIcon(AppIcons.BookOpen, null, Modifier.size(40.dp), AppColors.TextSecondary)
                        }
                    )
                }
            } else {
                val reading = dayEntries.sumOf { it.activity.readingDuration }
                val listening = dayEntries.sumOf { it.activity.listeningDuration }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        InsightLabel(stringResource(R.string.statistics_reading_time))
                        LumiMorphText(styledFigure(insightsDuration(reading + listening), 34.sp, 16.sp), maxLines = 1)
                        Text(
                            stringResource(R.string.activity_duration_breakdown, insightsDuration(reading), insightsDuration(listening)),
                            color = AppColors.TextSecondary,
                            fontSize = AppType.Footnote
                        )
                    }
                    dayEntries.forEachIndexed { index, entry ->
                        key(entry.book.id) {
                            InsightsAppear(index) {
                                ReadingDayEntryCard(
                                    entry = entry,
                                    onOpenDetails = { BookDetailsActivity.start(context, entry.book.id) },
                                    onCheckIn = { BookShareActivity.start(context, entry.book.id, date) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun ReadingDayEntryCard(entry: DayBook, onOpenDetails: () -> Unit, onCheckIn: () -> Unit) {
    ShufangMiuixCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(14.dp)
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InsightsBookCover(entry.book, Modifier.size(44.dp, 64.dp))
                Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(entry.book.title, color = AppColors.TextPrimary, fontSize = AppType.Subhead, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.activity_duration_breakdown,
                        insightsDuration(entry.activity.readingDuration), insightsDuration(entry.activity.listeningDuration)),
                        color = AppColors.TextSecondary, fontSize = AppType.Caption)
                    val marks = entry.annotations.let { it.highlights + it.underlines + it.notes + it.bookmarks }
                    if (marks > 0) InsightsPill(stringResource(R.string.insights_marks_count, marks), InsightsHue.Yellow, icon = AppIcons.PencilSimple)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReadingDayActionButton(
                    label = stringResource(R.string.book_details),
                    icon = AppIcons.BookOpen,
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenDetails
                )
                ReadingDayActionButton(
                    label = stringResource(R.string.insights_check_in),
                    icon = AppIcons.CheckCircle,
                    primary = true,
                    enabled = entry.activity.totalDuration > 0,
                    modifier = Modifier.weight(1f),
                    onClick = onCheckIn
                )
            }
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun ReadingDayActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    ShufangMiuixButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = if (primary) ShufangMiuixButtonStyle.Primary else ShufangMiuixButtonStyle.Secondary,
        minHeight = 44.dp,
        cornerRadius = 12.dp
    ) {
        val tint = MiuixContentColor.current
        ControlIcon(icon, null, Modifier.size(16.dp), tint)
        Spacer(Modifier.width(6.dp))
        Text(label, color = tint, fontSize = AppType.Footnote, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
