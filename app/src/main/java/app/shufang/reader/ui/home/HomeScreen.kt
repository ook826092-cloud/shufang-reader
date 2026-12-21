@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@file:Suppress("FunctionNaming", "CyclomaticComplexMethod", "LongMethod", "MagicNumber", "MaxLineLength")

package app.shufang.reader.ui.home

import app.shufang.reader.ui.animation.pagePushToolbarItem
import app.shufang.reader.ui.icons.ControlIcon
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.draw.drawWithContent

import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import app.shufang.reader.ui.icons.AppIcons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import app.shufang.reader.ui.components.lumiRowClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import app.shufang.reader.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import app.shufang.reader.domain.model.Book
import app.shufang.reader.ui.animation.OverscrollBounce
import app.shufang.reader.ui.animation.OverscrollBounceState
import app.shufang.reader.ui.theme.AppColors
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.SansSerif
import app.shufang.reader.ui.animation.mainTabEntrance
import app.shufang.reader.ui.animation.bookCoverMemoryCacheKey
import app.shufang.reader.ui.layout.currentAdaptiveWindowInfo
import app.shufang.reader.ui.components.MainTabHeader
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.ui.ShufangUiTokens
import app.shufang.reader.shufang.ui.rememberDockContentBottomPadding
import ui.feice.mochi.theme.MochiTheme
import app.shufang.reader.ui.components.MainTabTitle
import app.shufang.reader.ui.components.rememberCoverColors
import app.shufang.reader.ui.statistics.insightsDate
import app.shufang.reader.shufang.ui.ContinueReadingHeroCard
import app.shufang.reader.shufang.ui.RecentlyReadCompactCard
import app.shufang.reader.shufang.ui.ReadingGoalGaugeCard

@Composable
fun HomeScreen(
    onNavigateToReader: (book: Book, sourceBounds: Rect?) -> Unit,
    onNavigateToStatistics: () -> Unit,
    onNavigateToBookshelf: () -> Unit,
    onImportClick: () -> Unit,
    showReadingGoalSheet: Boolean = false,
    onReadingGoalSheetVisibleChange: (Boolean) -> Unit = {},
    renderReadingGoalSheet: Boolean = true,
    viewModel: HomeViewModel = hiltViewModel(),
    listState: LazyListState = rememberLazyListState(),
    reselectToken: Int = 0,
    onStartupContentDrawn: (() -> Unit)? = null
) {
    LaunchedEffect(reselectToken) {
        if (reselectToken > 0) listState.animateScrollToItem(0)
    }
    val screenState by viewModel.homeScreenState.collectAsStateWithLifecycle()
    val (uiState, readingOverview) = screenState
    val colors = ShufangTheme.colors
    val useWideLayout = currentAdaptiveWindowInfo().isMediumWidthOrLarger
    val statusBarTopPadding = WindowInsets.statusBarsIgnoringVisibility
        .asPaddingValues()
        .calculateTopPadding()
    val bottomContentPadding = rememberDockContentBottomPadding()
    val context = LocalContext.current
    // 版本启动提示（官方版：试用结束时弹出一次；OSS 为空实现）
    app.shufang.reader.edition.EditionLaunchNotice()
    var localShowGoalSheet by remember { mutableStateOf(false) }
    val showGoalSheet = if (renderReadingGoalSheet) localShowGoalSheet else showReadingGoalSheet
    val setShowGoalSheet: (Boolean) -> Unit = { visible ->
        if (renderReadingGoalSheet) {
            localShowGoalSheet = visible
        } else {
            onReadingGoalSheetVisibleChange(visible)
        }
    }
    val lastReadBook = readingOverview.lastRead
    // The most recent book already headlines the Continue-reading card; don't repeat it here.
    val recentBooks = readingOverview.recent
    val recentCompactBooks = remember(recentBooks) {
        recentBooks.filter { it.lastReadTime > 0L }.take(2)
    }
    val toReadCount = readingOverview.toReadCount
    val heroPaletteColor = rememberCoverColors(lastReadBook?.coverPath).firstOrNull()
    val openToRead = app.shufang.reader.edition.rememberToReadHomeAction()

    // 顶部下拉「松手继续阅读」：只读取下拉位移，判定与回弹都由 OverscrollBounce 维持原样。
    val bounceState = remember { OverscrollBounceState() }
    val pullToResumeThresholdPx = with(LocalDensity.current) {
        PULL_TO_RESUME_THRESHOLD_DP.dp.toPx()
    }
    val latestNavigateToReader = rememberUpdatedState(onNavigateToReader)
    val latestLastReadBook = rememberUpdatedState(lastReadBook)
    val onTopPullRelease: (Float) -> Unit = { releasedOffsetPx ->
        if (shouldOpenRecentBookOnRelease(releasedOffsetPx, pullToResumeThresholdPx)) {
            latestLastReadBook.value?.let { book ->
                latestNavigateToReader.value(book, null)
            }
        }
    }

    val today = remember { java.time.LocalDate.now() }
    val reportStartupDraw = if (onStartupContentDrawn != null && !uiState.isLoading) {
        Modifier.drawWithContent {
            drawContent()
            onStartupContentDrawn()
        }
    } else Modifier
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(reportStartupDraw)
            .semantics { testTagsAsResourceId = true }
            .testTag(HOME_SCREEN_TAG)
    ) {
        Box(Modifier.matchParentSize().background(colors.canvas))
        // Inset individual cards, not the scrolling viewport: the book row must reach under
        // the floating dock all the way to the window edge while keeping its initial alignment.
        val availableWidth = maxWidth
        val contentWidth = if (useWideLayout) minOf(availableWidth, 840.dp) else availableWidth
        val centeredMargin = (availableWidth - contentWidth) / 2
        val contentInsets = Modifier.padding(horizontal = centeredMargin)
        OverscrollBounce(
            modifier = Modifier.fillMaxSize(),
            state = bounceState,
            onTopPullRelease = onTopPullRelease
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                state = listState
            ) {
                item(key = "header") {
                    Box(contentInsets.mainTabEntrance()) {
                        HomeHeader(
                            eyebrow = insightsDate(today, "MMMMdEEEE"),
                            avatarUri = uiState.avatarUri,
                            toReadCount = toReadCount,
                            onToReadClick = openToRead,
                            onAvatarClick = {
                                context.startActivity(
                                    android.content.Intent(context, app.shufang.reader.ui.settings.SettingsActivity::class.java)
                                )
                            }
                        )
                    }
                    Spacer(Modifier.height(AppSpace.lg + AppSpace.sm))
                }

                if (uiState.books.isEmpty()) {
                    item(key = "empty_library") {
                        Box(contentInsets.mainTabEntrance()) {
                            ImportHint(onImportClick = onImportClick)
                        }
                        Spacer(Modifier.height(AppSpace.lg))
                    }
                }

                if (lastReadBook != null) {
                    item(key = "continue_reading") {
                        Box(contentInsets.mainTabEntrance()) {
                            val heroCoverModel = remember(lastReadBook.id, lastReadBook.coverPath) {
                                lastReadBook.coverPath?.let { coverPath ->
                                    ImageRequest.Builder(context)
                                        .data(coverPath)
                                        .memoryCacheKey(bookCoverMemoryCacheKey(lastReadBook.id, coverPath))
                                        .crossfade(false)
                                        .build()
                                }
                            }
                            ContinueReadingHeroCard(
                                title = lastReadBook.title,
                                chapterTitle = stringResource(R.string.home_read_percent, (lastReadBook.readingProgress * 100).toInt().coerceIn(0, 100)),
                                progress = lastReadBook.readingProgress,
                                coverModel = heroCoverModel,
                                paletteColor = heroPaletteColor,
                                onClick = { onNavigateToReader(lastReadBook, null) },
                                modifier = Modifier.padding(horizontal = AppSpace.lg)
                            )
                        }
                        Spacer(Modifier.height(AppSpace.lg))
                    }
                }

                if (recentCompactBooks.isNotEmpty()) {
                    item(key = "recently_read") {
                        Column(Modifier.mainTabEntrance()) {
                            Box(contentInsets) {
                                SectionHeader(stringResource(R.string.section_recently_read))
                            }
                            Spacer(Modifier.height(AppSpace.md))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpace.lg),
                                horizontalArrangement = Arrangement.spacedBy(AppSpace.md)
                            ) {
                                recentCompactBooks.forEach { book ->
                                    val recentCoverModel = remember(book.id, book.coverPath) {
                                        book.coverPath?.let { coverPath ->
                                            ImageRequest.Builder(context)
                                                .data(coverPath)
                                                .memoryCacheKey(bookCoverMemoryCacheKey(book.id, coverPath))
                                                .crossfade(false)
                                                .build()
                                        }
                                    }
                                    RecentlyReadCompactCard(
                                        title = book.title,
                                        subtitle = recentBookSubtitle(book, context),
                                        coverModel = recentCoverModel,
                                        onClick = { onNavigateToReader(book, null) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(AppSpace.lg))
                    }
                }

                item(key = "reading_goal") {
                    HomeReadingGoalSection(
                        todayReadingTime = uiState.todayReadingTime,
                        dailyGoal = uiState.dailyGoal,
                        streakDays = uiState.streakDays,
                        weeklyData = uiState.weeklyData,
                        onContinueReading = {
                            val book = lastReadBook
                            if (book != null) onNavigateToReader(book, null) else setShowGoalSheet(true)
                        },
                        onSetGoal = { setShowGoalSheet(true) },
                        onNavigateToStatistics = onNavigateToStatistics,
                        modifier = contentInsets.mainTabEntrance()
                    )
                    Spacer(Modifier.height(AppSpace.lg))
                }

                item(key = "bottom_spacing") {
                    Spacer(Modifier.height(bottomContentPadding))
                }
            }
        } // OverscrollBounce 结束

        // 提示绘制在滚动内容之上；无书时整个手势都不可用。
        if (lastReadBook != null) {
            HomePullToResumeHint(
                bounceState = bounceState,
                statusBarTopPadding = statusBarTopPadding
            )
        }

        if (renderReadingGoalSheet) {
            ReadingGoalSheet(
                visible = showGoalSheet,
                todayReadingTime = uiState.todayReadingTime,
                dailyGoal = uiState.dailyGoal,
                currentBook = lastReadBook,
                weeklyData = uiState.weeklyData,
                streakDays = uiState.streakDays,
                onDismiss = { setShowGoalSheet(false) },
                onSaveGoal = { minutes -> viewModel.saveDailyGoal(minutes) }
            )
        }

    } // 外层 Box 结束
}

// ─── Header ──────────────────────────────────────────────────────

@Composable
private fun HomeHeader(
    eyebrow: String?,
    avatarUri: String? = null,
    toReadCount: Int = 0,
    /** Null in editions without a to-read page; the button is then left out. */
    onToReadClick: (() -> Unit)? = null,
    onAvatarClick: () -> Unit = {}
) {
    val colors = ShufangTheme.colors
    MainTabHeader(eyebrow = eyebrow, title = { MainTabTitle(stringResource(R.string.home_page)) }, trailing = {
        if (onToReadClick != null) {
            Box(Modifier.pagePushToolbarItem()) {
                app.shufang.reader.ui.components.ShufangCircleIconButton(
                    imageVector = AppIcons.ListBullets,
                    contentDescription = stringResource(R.string.section_to_read),
                    onClick = onToReadClick,
                    size = 44.dp
                )
                if (toReadCount > 0) {
                    Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp)
                            .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                            .clip(CircleShape).background(colors.pillButton).padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (toReadCount > 99) "99+" else toReadCount.toString(),
                            color = colors.onPillButton, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
        }
        // 头像（点击进入设置页）：白底细线圆钮，无玻璃折射。
        Box(
            modifier = Modifier
                .pagePushToolbarItem()
                .size(44.dp)
                .clip(CircleShape)
                .background(colors.card)
                .border(0.5.dp, colors.separator, CircleShape)
                .lumiRowClickable(onClick = onAvatarClick),
            contentAlignment = Alignment.Center
        ) {
            if (avatarUri != null) {
                AsyncImage(
                    model = java.io.File(avatarUri),
                    contentDescription = stringResource(R.string.avatar),
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                ControlIcon(
                    imageVector = AppIcons.UserCircle,
                    contentDescription = stringResource(R.string.settings),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    })
}

// ─── 阅读目标 ──────────────────────────────────────────────────

@Composable
private fun HomeReadingGoalSection(
    todayReadingTime: Long,
    dailyGoal: Int,
    streakDays: Int,
    weeklyData: List<DailyReading>,
    onContinueReading: () -> Unit,
    onSetGoal: () -> Unit,
    onNavigateToStatistics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpace.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.title_reading_goal),
                style = textStyles.titleLarge,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (streakDays > 0) {
                Text(
                    text = stringResource(R.string.home_streak_days, streakDays),
                    style = textStyles.footnote,
                    color = colors.textSecondary
                )
            }
        }
        Spacer(Modifier.height(AppSpace.sm))
        ReadingGoalGaugeCard(
            todayMinutes = (todayReadingTime / 60_000L).toInt().coerceAtLeast(0),
            goalMinutes = dailyGoal,
            elapsedSeconds = (todayReadingTime / 1_000L).toInt().coerceAtLeast(0),
            onContinueReading = onContinueReading,
            modifier = Modifier.padding(horizontal = AppSpace.lg)
        )
        Spacer(Modifier.height(AppSpace.md))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpace.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MochiButton(
                onClick = onSetGoal,
                style = MochiButtonStyle.Text,
                minHeight = 44.dp
            ) {
                Text(
                    text = stringResource(R.string.set_daily_goal),
                    style = textStyles.labelLarge,
                    color = ShufangUiTokens.AccentBlue
                )
            }
            Spacer(Modifier.weight(1f))
            MochiButton(
                onClick = onNavigateToStatistics,
                style = MochiButtonStyle.Text,
                minHeight = 44.dp
            ) {
                Text(
                    text = stringResource(R.string.statistics_title),
                    style = textStyles.labelLarge,
                    color = ShufangUiTokens.AccentBlue
                )
                ControlIcon(
                    imageVector = AppIcons.CaretRight,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = ShufangUiTokens.AccentBlue
                )
            }
        }
        Spacer(Modifier.height(AppSpace.sm))
        WeeklyCheckIn(
            weeklyData = weeklyData,
            dailyGoal = dailyGoal,
            modifier = Modifier.padding(horizontal = AppSpace.lg)
        )
    }
}

// ─── 空书库 ────────────────────────────────────────────────────

@Composable
private fun ImportHint(onImportClick: () -> Unit) {
    val shape = AppRoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpace.lg)
            .clip(shape)
            .background(AppColors.CardBg)
            .border(0.5.dp, AppColors.Divider, shape)
            .padding(horizontal = AppSpace.lg, vertical = AppSpace.xl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(AppColors.Accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                AppIcons.Book,
                contentDescription = null,
                tint = AppColors.Accent,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.height(AppSpace.md))
        Text(
            text = stringResource(R.string.home_manage_hint),
            fontSize = AppType.BodySmall,
            color = AppColors.TextSecondary,
            fontFamily = SansSerif,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(AppSpace.md))
        // M2 UI 尾巴：空态导入按钮统一走 mochi-compose MochiButton（黑色胶囊 + 按压反馈）。
        MochiButton(
            onClick = onImportClick,
            style = MochiButtonStyle.Filled,
            minHeight = 44.dp,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 22.dp)
        ) {
            Text(
                text = stringResource(R.string.import_books),
                fontSize = AppType.Body,
                fontWeight = FontWeight.SemiBold,
                color = ShufangTheme.colors.onPillButton
            )
        }
    }
}

// ─── 继续阅读卡片 ──────────────────────────────────────────────

// ─── 区块标题 ──────────────────────────────────────────────────

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MochiTheme.textStyles.titleLarge,
        color = ShufangTheme.colors.textPrimary,
        modifier = Modifier.padding(horizontal = AppSpace.lg)
    )
}

// ─── 阅读目标卡片 ──────────────────────────────────────────────

// ─── 半圆弧进度条 ──────────────────────────────────────────────

// ─── 星期打卡 ──────────────────────────────────────────────────

@Composable
private fun WeeklyCheckIn(weeklyData: List<DailyReading> = emptyList(), dailyGoal: Int = 30, modifier: Modifier = Modifier) {
    // weeklyData 是固定日历周 [日, 一, 二, 三, 四, 五, 六]
    val todayIndex = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1  // 0=周日
    val hasGoal = dailyGoal > 0
    val goalMs = dailyGoal * 60 * 1000L
    val colors = ShufangTheme.colors
    // M2 UI 尾巴：打卡圆点改用 mochi-compose MochiButton（Filled 达标/今天，Tonal 未达标），
    // 去掉上游手绘 Canvas 空心圆；每个圆点带完整按钮语义，TalkBack 可读。
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        weeklyData.forEachIndexed { index, data ->
            val isPast = index < todayIndex
            val isToday = index == todayIndex
            val goalMet = if (hasGoal) data.duration >= goalMs else data.duration > 0L
            val active = goalMet || (hasGoal && isToday)

            MochiButton(
                onClick = {},
                style = if (active) MochiButtonStyle.Filled else MochiButtonStyle.Tonal,
                cornerRadius = 17.dp,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                minHeight = 34.dp,
                modifier = Modifier.size(34.dp)
            ) {
                Text(
                    text = data.dayLabel,
                    fontSize = AppType.Caption2,
                    color = if (active) colors.onPillButton else colors.textSecondary,
                    fontWeight = if (active || (isPast && goalMet)) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

// ─── 最近读过的图书 ────────────────────────────────────────────

private const val HOME_SCREEN_TAG = "home_screen"

private fun recentBookSubtitle(book: Book, context: android.content.Context): String {
    val status = if (book.isReadingFinished) {
        context.getString(R.string.home_finished)
    } else {
        context.getString(R.string.home_read_percent, (book.readingProgress.coerceIn(0f, 1f) * 100f + 0.5f).toInt())
    }
    val pattern = context.getString(R.string.home_date_pattern)
    val date = java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault())
        .format(java.util.Date(book.lastReadTime))
    return "$status · $date"
}
