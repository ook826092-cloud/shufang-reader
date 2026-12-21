@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@file:Suppress("FunctionNaming", "CyclomaticComplexMethod", "LongMethod", "MagicNumber", "MaxLineLength")

package app.shufang.reader.ui.home

import app.shufang.reader.ui.animation.pagePushToolbarItem
import app.shufang.reader.ui.theme.usesFlatLumiChrome
import app.shufang.reader.ui.icons.ControlIcon
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.draw.drawWithContent

import app.shufang.reader.ui.theme.LocalReduceTransparency
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import app.shufang.reader.ui.components.shufangCardSurface
import app.shufang.reader.ui.components.liquidGlassMenuAnchor
import app.shufang.reader.ui.icons.AppIcons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import app.shufang.reader.ui.components.lumiRowClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.components.LiquidGlassAlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import app.shufang.reader.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.transformations
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookDeleteMode
import app.shufang.reader.data.sync.BookDownloadState
import app.shufang.reader.ui.animation.OverscrollBounce
import app.shufang.reader.ui.animation.OverscrollBounceState
import app.shufang.reader.ui.animation.cardPressEffect
import app.shufang.reader.ui.components.LocalMainNavigationInsets
import app.shufang.reader.ui.components.BookCoverStatusBadge
import app.shufang.reader.ui.components.BookProgressStatus
import app.shufang.reader.ui.components.CloudAwareBookDeleteDialog
import app.shufang.reader.ui.components.LiquidGlassMenuItem
import app.shufang.reader.ui.components.LiquidGlassMenuSpec
import app.shufang.reader.ui.components.LocalLiquidGlassMenuHost
import app.shufang.reader.ui.components.LiquidGlassIconButton
import app.shufang.reader.ui.components.LiquidGlassSurface
import app.shufang.reader.ui.components.LocalLiquidGlassBackdrop
import app.shufang.reader.ui.theme.AppColors
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import app.shufang.reader.ui.theme.AppFeaturedCard
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.cardOutline
import app.shufang.reader.ui.theme.LocalAppTheme
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.LocalUseMaterial3Theme
import app.shufang.reader.ui.theme.SansSerif
import app.shufang.reader.ui.animation.mainTabEntrance
import app.shufang.reader.ui.animation.BookCoverTitleColor
import app.shufang.reader.ui.animation.BookCoverTitleStyle
import app.shufang.reader.ui.animation.bookCoverMemoryCacheKey
import app.shufang.reader.ui.animation.bookCoverTransitionAnchor
import app.shufang.reader.ui.layout.currentAdaptiveWindowInfo
import app.shufang.reader.util.TimeUtils
import app.shufang.reader.util.ReaderBackgroundBlurTransformation
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import app.shufang.reader.ui.components.AppDropdownMenu
import app.shufang.reader.ui.navigation.LocalMainTabBackground
import app.shufang.reader.ui.components.MainTabHeader
import app.shufang.reader.ui.components.MainTabTitle
import app.shufang.reader.ui.components.rememberCoverColors
import app.shufang.reader.ui.statistics.insightsCardSurface
import app.shufang.reader.ui.statistics.insightsDate
import app.shufang.reader.ui.statistics.insightsDuration
import app.shufang.reader.ui.statistics.insightsMotion
import app.shufang.reader.ui.statistics.styledFigure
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
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    val tabBackdrop = LocalMainTabBackground.current?.backdrop
    val avatarBackdrop = tabBackdrop ?: rememberLayerBackdrop()
    val isMaterial3 = LocalUseMaterial3Theme.current
    val useWideLayout = currentAdaptiveWindowInfo().isMediumWidthOrLarger
    val navigationInsets = LocalMainNavigationInsets.current
    val statusBarTopPadding = WindowInsets.statusBarsIgnoringVisibility
        .asPaddingValues()
        .calculateTopPadding()
    val bottomContentPadding = when {
        // The side rail frees the bottom edge; only the system bar remains.
        !navigationInsets.bottomBar ->
            WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding() + AppSpace.lg
        // Every theme shares the floating tab capsule, so the bottom room no longer depends on it.
        else ->
            WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding() + 96.dp
    } + navigationInsets.bottomAccessory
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
    val useDefaultCoverGlass = lastReadBook != null && lastReadBook.coverPath == null &&
        app.shufang.reader.ui.theme.LocalLiquidGlassCapability.current.supported &&
        !LocalEInkMode.current && !LocalReduceTransparency.current
    val cardBackdrop = app.shufang.reader.ui.theme.LocalShufangBackgroundBackdrop.current
        ?: app.shufang.reader.ui.theme.LocalProgressiveBlurBackgroundBackdrop.current
        ?: avatarBackdrop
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
        if (tabBackdrop == null) {
            // Sample a sibling background to keep the avatar out of its own capture.
            Box(Modifier.matchParentSize()
                .then(if (isLiquidGlass || useDefaultCoverGlass) Modifier.layerBackdrop(avatarBackdrop) else Modifier)
                .background(AppColors.PageBg)) {
            }
        }
        // Inset individual cards, not the scrolling viewport: the book row must reach under
        // the floating rail all the way to the window edge while keeping its initial alignment.
        val availableWidth = (maxWidth - navigationInsets.start).coerceAtLeast(0.dp)
        val contentWidth = if (useWideLayout) minOf(availableWidth, 840.dp) else availableWidth
        val centeredMargin = (availableWidth - contentWidth) / 2
        val contentStart = navigationInsets.start + centeredMargin
        val contentEnd = centeredMargin
        val contentInsets = Modifier.padding(start = contentStart, end = contentEnd)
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
                            avatarBackdrop = avatarBackdrop,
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
                    Column(contentInsets.mainTabEntrance()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpace.lg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.title_reading_goal),
                                fontSize = AppType.Section,
                                fontWeight = FontWeight.Bold,
                                fontFamily = SansSerif,
                                color = AppColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (uiState.streakDays > 0) {
                                Text(
                                    text = stringResource(R.string.home_streak_days, uiState.streakDays),
                                    fontSize = AppType.Caption,
                                    color = AppColors.TextSecondary
                                )
                            }
                        }
                        Spacer(Modifier.height(AppSpace.sm))
                        ReadingGoalGaugeCard(
                            todayMinutes = (uiState.todayReadingTime / 60_000L).toInt().coerceAtLeast(0),
                            goalMinutes = uiState.dailyGoal,
                            elapsedSeconds = (uiState.todayReadingTime / 1_000L).toInt().coerceAtLeast(0),
                            onContinueReading = {
                                val book = lastReadBook
                                if (book != null) onNavigateToReader(book, null) else setShowGoalSheet(true)
                            },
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
                                onClick = { setShowGoalSheet(true) },
                                style = MochiButtonStyle.Text,
                                minHeight = 44.dp
                            ) {
                                Text(
                                    text = stringResource(R.string.set_daily_goal),
                                    fontSize = AppType.Footnote,
                                    color = AppColors.Accent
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
                                    fontSize = AppType.Footnote,
                                    color = AppColors.Accent
                                )
                                ControlIcon(
                                    imageVector = AppIcons.CaretRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = AppColors.Accent
                                )
                            }
                        }
                        Spacer(Modifier.height(AppSpace.sm))
                        WeeklyCheckIn(
                            weeklyData = uiState.weeklyData,
                            dailyGoal = uiState.dailyGoal,
                            modifier = Modifier.padding(horizontal = AppSpace.lg)
                        )
                    }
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
    avatarBackdrop: Backdrop,
    avatarUri: String? = null,
    toReadCount: Int = 0,
    /** Null in editions without a to-read page; the button is then left out. */
    onToReadClick: (() -> Unit)? = null,
    onAvatarClick: () -> Unit = {}
) {
    MainTabHeader(eyebrow = eyebrow, title = { MainTabTitle(stringResource(R.string.home_page)) }, trailing = {
        if (onToReadClick != null) {
            Box(Modifier.pagePushToolbarItem()) {
                app.shufang.reader.ui.components.ShufangCircleIconButton(
                    imageVector = AppIcons.ListBullets,
                    contentDescription = stringResource(R.string.section_to_read),
                    onClick = onToReadClick,
                    size = 40.dp
                )
                if (toReadCount > 0) {
                    Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp)
                            .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                            .clip(CircleShape).background(AppColors.Accent).padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (toReadCount > 99) "99+" else toReadCount.toString(),
                            color = AppColors.OnAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1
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
                .size(40.dp)
                .clip(CircleShape)
                .background(AppColors.CardBg)
                .border(0.5.dp, AppColors.Divider, CircleShape)
                .lumiRowClickable(onClick = onAvatarClick),
            contentAlignment = Alignment.Center
        ) {
            if (avatarUri != null) {
                AsyncImage(
                    model = java.io.File(avatarUri),
                    contentDescription = stringResource(R.string.avatar),
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                ControlIcon(
                    imageVector = AppIcons.UserCircle,
                    contentDescription = stringResource(R.string.settings),
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    })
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
            .clickable(onClick = onImportClick)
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
        Box(
            modifier = Modifier
                .clip(AppRoundedCornerShape(AppRadius.capsule))
                .background(AppColors.Accent)
                .padding(horizontal = 22.dp, vertical = 10.dp)
        ) {
            Text(
                text = stringResource(R.string.import_books),
                fontSize = AppType.Body,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
        }
    }
}

// ─── 继续阅读卡片 ──────────────────────────────────────────────

// ─── 区块标题 ──────────────────────────────────────────────────

@Composable
private fun SectionHeader(title: String) {
    val expressive = LocalUseMaterial3Theme.current
    Text(
        text = title,
        fontSize = AppType.Section,
        fontWeight = FontWeight.Bold,
        fontFamily = if (expressive) SansSerif else FontFamily.SansSerif,
        color = AppColors.TextPrimary,
        modifier = Modifier.padding(horizontal = AppSpace.lg)
    )
}

// ─── 阅读目标卡片 ──────────────────────────────────────────────

// ─── 半圆弧进度条 ──────────────────────────────────────────────

// ─── 星期打卡 ──────────────────────────────────────────────────

@Composable
private fun WeeklyCheckIn(weeklyData: List<DailyReading> = emptyList(), dailyGoal: Int = 30, modifier: Modifier = Modifier) {
    // weeklyData 是固定日历周 [日, 一, 二, 三, 四, 五, 六]
    // todayIndex 基于今天是星期几
    val todayIndex = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1  // 0=周日
    val hasGoal = dailyGoal > 0
    val goalMs = dailyGoal * 60 * 1000L
    val accentColor = AppColors.Accent

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        weeklyData.forEachIndexed { index, data ->
            val isPast = index < todayIndex
            val isToday = index == todayIndex
            val isFuture = index > todayIndex
            val goalMet = if (hasGoal) data.duration >= goalMs else data.duration > 0L

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPast || isToday) {
                        if (goalMet || (hasGoal && isToday)) {
                            // 达标或今天：实心圆
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (isToday) accentColor else accentColor.copy(alpha = 0.8f))
                            )
                        } else {
                            // 未达标：空心圆
                            Canvas(modifier = Modifier.size(30.dp)) {
                                val stroke = 1.5.dp.toPx()
                                val r = (size.minDimension - stroke) / 2
                                drawCircle(
                                    color = accentColor.copy(alpha = 0.4f),
                                    radius = r,
                                    style = Stroke(width = stroke)
                                )
                            }
                        }
                    }
                    Text(
                        text = data.dayLabel,
                        fontSize = AppType.Caption2,
                        color = when {
                            isToday -> Color.White
                            goalMet && (isPast || !hasGoal) -> Color.White
                            isPast -> AppColors.TextSecondary
                            else -> AppColors.TextSecondary
                        },
                        fontWeight = if ((goalMet && (isPast || !hasGoal)) || (hasGoal && isToday)) FontWeight.Bold else FontWeight.Normal
                    )
                }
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
