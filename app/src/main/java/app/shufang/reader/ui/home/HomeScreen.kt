@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@file:Suppress("FunctionNaming", "CyclomaticComplexMethod", "LongMethod", "MagicNumber", "MaxLineLength")

package app.shufang.reader.ui.home

// Rewritten by 随身书房 (2026-12-21): M2.2 主页 Apple Books / iOS HIG 全量重塑 ——
// 冷灰白画布 + 纯白分组卡 + 0.5dp 细线；大标题滚动收起为紧凑顶栏；
// 在读大书封「继续阅读」1 击进书、最近读过水平书架、阅读目标环（设目标独立入口）。
// 删除旧吸色 Hero 卡、手绘半圆仪表与 backdrop 卡片壳，文案全部走 8 语 strings。

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.ui.rememberDockContentBottomPadding
import app.shufang.reader.ui.animation.OverscrollBounce
import app.shufang.reader.ui.animation.OverscrollBounceState
import app.shufang.reader.ui.animation.mainTabEntrance
import app.shufang.reader.ui.animation.pagePushToolbarItem
import app.shufang.reader.ui.components.CoverAmbientGlow
import app.shufang.reader.ui.components.MainTabHeader
import app.shufang.reader.ui.components.MainTabTitle
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.statistics.insightsDate
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.theme.MochiTheme
import java.io.File
import java.time.LocalDate

private val HomePageMargin = 24.dp
private val HomeSectionGap = 28.dp
private val HomeBlockGap = 12.dp
private val HomeHairlineLight = androidx.compose.ui.graphics.Color(0xFFE5E5EA)
private val HomeHairlineDark = androidx.compose.ui.graphics.Color(0xFF38383A)
private const val HOME_SCREEN_TAG = "home_screen"
private const val HOME_COMPACT_TOP_BAR_TAG = "home_compact_top_bar"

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
    val useWideLayout = app.shufang.reader.ui.layout.currentAdaptiveWindowInfo().isMediumWidthOrLarger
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
    val recentBooks = remember(readingOverview.recent) { homeRecentBooks(readingOverview.recent) }
    // 主页顶部极淡氛围光晕：优先取「继续阅读」当前书封，其次取最近读过第一本带封面的书。
    val homeGlowCoverPath = lastReadBook?.coverPath?.takeIf { it.isNotBlank() }
        ?: recentBooks.firstOrNull { !it.coverPath.isNullOrBlank() }?.coverPath
    val toReadCount = readingOverview.toReadCount
    val openToRead = app.shufang.reader.edition.rememberToReadHomeAction()
    val avatarClick: () -> Unit = {
        context.startActivity(
            android.content.Intent(context, app.shufang.reader.ui.settings.SettingsActivity::class.java)
        )
    }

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

    // 大标题滚出首屏后收起为紧凑顶栏（状态仅在布尔翻转时触发重组）。
    val collapseThresholdPx = with(LocalDensity.current) { HOME_TOP_BAR_COLLAPSE_DP.dp.toPx() }
    val topBarCollapsed by remember(listState, collapseThresholdPx) {
        derivedStateOf {
            shouldCollapseHomeTopBar(
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                thresholdPx = collapseThresholdPx
            )
        }
    }

    val today = remember { LocalDate.now() }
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
        // iOS 27：封面吸色极淡氛围光晕（8%~14% 透明度 → 纯白 / 纯黑），铺在顶栏与「继续阅读」卡背后。
        CoverAmbientGlow(
            coverPath = homeGlowCoverPath,
            modifier = Modifier.align(Alignment.TopCenter)
        )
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
                            onAvatarClick = avatarClick
                        )
                    }
                    Spacer(Modifier.height(HomePageMargin))
                }

                if (uiState.books.isEmpty()) {
                    item(key = "empty_library") {
                        Box(contentInsets.then(Modifier.padding(horizontal = HomePageMargin)).mainTabEntrance()) {
                            HomeEmptyLibraryCard(onImportClick = onImportClick)
                        }
                        Spacer(Modifier.height(HomeSectionGap))
                    }
                }

                if (lastReadBook != null) {
                    item(key = "continue_reading") {
                        Box(contentInsets.then(Modifier.padding(horizontal = HomePageMargin)).mainTabEntrance()) {
                            HomeContinueCard(
                                book = lastReadBook,
                                onClick = { onNavigateToReader(lastReadBook, null) }
                            )
                        }
                        Spacer(Modifier.height(HomeSectionGap))
                    }
                }

                if (recentBooks.isNotEmpty()) {
                    item(key = "recently_read") {
                        Column(Modifier.mainTabEntrance()) {
                            HomeSectionTitle(
                                text = stringResource(R.string.section_recently_read),
                                modifier = contentInsets.then(Modifier.padding(horizontal = HomePageMargin))
                            )
                            Spacer(Modifier.height(HomeBlockGap))
                            RecentBooksRow(
                                itemWidth = 92.dp,
                                contentPadding = PaddingValues(horizontal = centeredMargin + HomePageMargin)
                            ) {
                                items(recentBooks, key = { it.id }) { book ->
                                    HomeRecentBookItem(
                                        book = book,
                                        subtitle = recentBookSubtitle(book, context),
                                        onClick = { onNavigateToReader(book, null) }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(HomeSectionGap))
                    }
                }

                item(key = "reading_goal") {
                    Column(contentInsets.then(Modifier.padding(horizontal = HomePageMargin)).mainTabEntrance()) {
                        HomeSectionTitle(text = stringResource(R.string.title_reading_goal))
                        Spacer(Modifier.height(HomeBlockGap))
                        HomeReadingGoalCard(
                            todayReadingTime = uiState.todayReadingTime,
                            dailyGoal = uiState.dailyGoal,
                            streakDays = uiState.streakDays,
                            weeklyData = uiState.weeklyData,
                            onSetGoal = { setShowGoalSheet(true) },
                            onOpenStatistics = onNavigateToStatistics
                        )
                    }
                    Spacer(Modifier.height(HomeSectionGap))
                }

                item(key = "bottom_spacing") {
                    Spacer(Modifier.height(bottomContentPadding))
                }
            }
        } // OverscrollBounce 结束

        // 滚动后收起的紧凑顶栏：画布实底 + 底部 0.5dp 细线，盖住从下方滚过的内容。
        AnimatedVisibility(
            visible = topBarCollapsed,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140))
        ) {
            HomeCompactTopBar(
                title = stringResource(R.string.home_page),
                avatarUri = uiState.avatarUri,
                toReadCount = toReadCount,
                onToReadClick = openToRead,
                onAvatarClick = avatarClick,
                centeredMargin = centeredMargin
            )
        }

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
    MainTabHeader(
        eyebrow = eyebrow,
        horizontalPadding = HomePageMargin,
        trailing = {
            HomeHeaderActions(
                avatarUri = avatarUri,
                toReadCount = toReadCount,
                onToReadClick = onToReadClick,
                onAvatarClick = onAvatarClick
            )
        }
    ) {
        MainTabTitle(stringResource(R.string.home_page), color = colors.textPrimary)
    }
}

@Composable
private fun HomeCompactTopBar(
    title: String,
    avatarUri: String?,
    toReadCount: Int,
    onToReadClick: (() -> Unit)?,
    onAvatarClick: () -> Unit,
    centeredMargin: androidx.compose.ui.unit.Dp
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val hairline = if (colors.isDark) HomeHairlineDark else HomeHairlineLight
    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .testTag(HOME_COMPACT_TOP_BAR_TAG)
    ) {
        Spacer(Modifier.height(statusTop))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = centeredMargin + HomePageMargin)
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = textStyles.navTitle,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            HomeHeaderActions(
                avatarUri = avatarUri,
                toReadCount = toReadCount,
                onToReadClick = onToReadClick,
                onAvatarClick = onAvatarClick
            )
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(hairline))
    }
}

/** 顶栏右侧 44dp 圆钮：在读清单（带数量角标）+ 头像（进设置）。 */
@Composable
private fun HomeHeaderActions(
    avatarUri: String?,
    toReadCount: Int,
    onToReadClick: (() -> Unit)?,
    onAvatarClick: () -> Unit
) {
    val colors = ShufangTheme.colors
    val toReadLabel = stringResource(R.string.section_to_read)
    val settingsLabel = stringResource(R.string.settings)
    if (onToReadClick != null) {
        Box(Modifier.pagePushToolbarItem()) {
            MochiIconButton(
                onClick = onToReadClick,
                style = MochiButtonStyle.Tonal,
                size = 44.dp,
                modifier = Modifier.semantics { contentDescription = toReadLabel }
            ) {
                ControlIcon(
                    imageVector = AppIcons.ListBullets,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (toReadCount > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 3.dp, y = (-3).dp)
                        .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                        .clip(CircleShape)
                        .background(colors.pillButton)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (toReadCount > 99) "99+" else toReadCount.toString(),
                        color = colors.onPillButton,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))
    }
    MochiIconButton(
        onClick = onAvatarClick,
        style = MochiButtonStyle.Tonal,
        size = 44.dp,
        modifier = Modifier.pagePushToolbarItem().semantics { contentDescription = settingsLabel }
    ) {
        if (avatarUri != null) {
            AsyncImage(
                model = File(avatarUri),
                contentDescription = null,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            ControlIcon(
                imageVector = AppIcons.UserCircle,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

// ─── 区块标题 ──────────────────────────────────────────────────

@Composable
private fun HomeSectionTitle(text: String, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Text(
        text = text,
        style = MochiTheme.textStyles.titleLarge,
        color = colors.textPrimary,
        modifier = modifier
    )
}

// ─── 最近读过副标题 ────────────────────────────────────────────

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
