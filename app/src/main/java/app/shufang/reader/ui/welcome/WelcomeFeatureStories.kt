package app.shufang.reader.ui.welcome

// Modified by 随身书房 (2026-12-21): 新手引导重做 —— 4 屏纯 Compose 矢量 + 微动效入门流程，
// 100% 纯代码零位图（旧 welcome_theme_*.webp 已删除），冷灰白 #F2F2F7 / OLED #000000 自适应。

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.design.ShufangThemeColors
import app.shufang.reader.ui.components.ConfigurableBackHandler
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.ui.theme.LocalMotionPreference
import app.shufang.reader.ui.theme.MotionPreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.theme.MochiTheme
import app.shufang.reader.ui.components.lumiRowClickable

private const val OnboardingPageCount = 4

private data class OnboardingPageCopy(
    val eyebrow: Int,
    val title: Int,
    val subtitle: Int
)

private fun onboardingPageCopy(page: Int): OnboardingPageCopy = when (page) {
    0 -> OnboardingPageCopy(
        R.string.welcome_onboarding_read_eyebrow,
        R.string.app_name,
        R.string.welcome_onboarding_read_subtitle
    )
    1 -> OnboardingPageCopy(
        R.string.welcome_onboarding_shelf_eyebrow,
        R.string.welcome_onboarding_shelf_title,
        R.string.welcome_onboarding_shelf_subtitle
    )
    2 -> OnboardingPageCopy(
        R.string.welcome_onboarding_docs_eyebrow,
        R.string.welcome_onboarding_docs_title,
        R.string.welcome_onboarding_docs_subtitle
    )
    else -> OnboardingPageCopy(
        R.string.welcome_onboarding_save_eyebrow,
        R.string.welcome_onboarding_save_title,
        R.string.welcome_onboarding_save_subtitle
    )
}

@Composable
private fun onboardingAccent(colors: ShufangThemeColors): Color =
    if (colors.isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)

/**
 * 全新安装的 4 屏新手引导：
 * 01 静阅 → 02 无字大书封 → 03 全能文档与 Markdown → 04 收藏与离线剪藏。
 * 所有插画均为纯 Compose 矢量与微动效，不引用任何位图；减弱动效时全部静态呈现。
 */
@Composable
internal fun WelcomeFeatureStoriesPage(
    onContinue: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val motionEnabled = LocalMotionEnabled.current && LocalMotionPreference.current != MotionPreference.REDUCED
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { OnboardingPageCount })
    val scope = rememberCoroutineScope()
    val currentPage = pagerState.currentPage

    ConfigurableBackHandler(enabled = currentPage > 0) {
        scope.launch {
            val target = (pagerState.currentPage - 1).coerceAtLeast(0)
            if (motionEnabled) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target)
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(colors.canvas)
            .testTag("welcome-feature-stories")
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(start = 26.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(onboardingAccent(colors))
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(50))
                        .lumiRowClickable(onClick = onSkip)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("welcome-onboarding-skip"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.welcome_onboarding_skip),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                pageSpacing = 0.dp,
                beyondViewportPageCount = 0
            ) { page ->
                val offset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                    .coerceIn(-1.2f, 1.2f)
                val absOffset = kotlin.math.abs(offset).coerceIn(0f, 1f)
                OnboardingPagerPage(
                    page = page,
                    colors = colors,
                    motionEnabled = motionEnabled,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (motionEnabled) {
                                alpha = 1f - absOffset * 0.4f
                                val scale = 1f - absOffset * 0.04f
                                scaleX = scale
                                scaleY = scale
                                translationX = offset * 22.dp.toPx()
                            }
                        }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 28.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.height(28.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(OnboardingPageCount) { index ->
                        val selected = index == currentPage
                        val dotWidth by animateDpAsState(
                            targetValue = if (selected) 22.dp else 6.dp,
                            animationSpec = if (motionEnabled) {
                                spring(dampingRatio = 0.78f, stiffness = 520f)
                            } else {
                                tween(0)
                            },
                            label = "onboardingDotWidth$index"
                        )
                        Box(
                            modifier = Modifier
                                .size(width = dotWidth, height = 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) onboardingAccent(colors)
                                    else colors.textSecondary.copy(alpha = 0.28f)
                                )
                                .clickable(enabled = !selected) {
                                    scope.launch {
                                        if (motionEnabled) pagerState.animateScrollToPage(index)
                                        else pagerState.scrollToPage(index)
                                    }
                                }
                                .testTag("welcome-onboarding-dot-$index")
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                val isLast = currentPage == OnboardingPageCount - 1
                MochiButton(
                    onClick = {
                        if (isLast) {
                            onContinue()
                        } else {
                            scope.launch {
                                val target = (pagerState.currentPage + 1).coerceAtMost(OnboardingPageCount - 1)
                                if (motionEnabled) pagerState.animateScrollToPage(target)
                                else pagerState.scrollToPage(target)
                            }
                        }
                    },
                    style = MochiButtonStyle.Filled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .testTag("welcome-story-next").semantics(mergeDescendants = true) {},
                    minHeight = 52.dp
                ) {
                    Text(
                        text = stringResource(
                            if (isLast) R.string.welcome_onboarding_start
                            else R.string.welcome_onboarding_continue
                        ),
                        color = colors.onPillButton,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingPagerPage(
    page: Int,
    colors: ShufangThemeColors,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val textStyles = MochiTheme.textStyles
    val entrance = remember(page) { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(page) {
        if (motionEnabled && entrance.value < 1f) {
            entrance.animateTo(1f, animationSpec = spring(dampingRatio = 0.82f, stiffness = 170f))
        }
    }
    val copy = onboardingPageCopy(page)
    val accent = onboardingAccent(colors)

    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            val scale = minOf(
                maxWidth.value / 260f,
                maxHeight.value / 236f
            ).coerceIn(0.58f, 1.06f)
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
                contentAlignment = Alignment.Center
            ) {
                when (page) {
                    0 -> ReadIllustration(colors, accent, motionEnabled, entrance.value)
                    1 -> ShelfIllustration(colors, accent, motionEnabled, entrance.value)
                    2 -> DocsIllustration(colors, accent, motionEnabled, entrance.value)
                    else -> SaveIllustration(colors, accent, motionEnabled, entrance.value)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .graphicsLayer {
                    if (motionEnabled) {
                        alpha = entrance.value
                        translationY = (1f - entrance.value) * 14.dp.toPx()
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(copy.eyebrow),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
                color = accent,
                maxLines = 1
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(copy.title),
                style = textStyles.headlineLarge.copy(
                    fontSize = if (page == 0) 32.sp else 26.sp,
                    lineHeight = if (page == 0) 38.sp else 32.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(copy.subtitle),
                style = textStyles.subhead,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 22.sp
            )
        }
        Spacer(Modifier.height(18.dp))
    }
}

// ─── 01 · 静阅 ──────────────────────────────────────────────

@Composable
private fun ReadIllustration(
    colors: ShufangThemeColors,
    accent: Color,
    motionEnabled: Boolean,
    progress: Float
) {
    val infinite = rememberInfiniteTransition(label = "readBreath")
    val breath = if (motionEnabled) {
        val value by infinite.animateFloat(
            initialValue = 0.68f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "readBreathValue"
        )
        value
    } else {
        0.86f
    }
    val enter by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 190f),
        label = "readEnter"
    )
    val indigoTop = Color(0xFF26387F)
    val indigoBottom = Color(0xFF0C143A)

    Box(
        modifier = Modifier
            .size(260.dp, 236.dp)
            .graphicsLayer {
                if (motionEnabled) {
                    alpha = enter
                    val s = 0.92f + 0.08f * enter
                    scaleX = s
                    scaleY = s
                    translationY = (1f - enter) * 16.dp.toPx()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cardW = 196.dp.toPx()
            val cardH = 190.dp.toPx()
            val left = (size.width - cardW) / 2f
            val top = (size.height - cardH) / 2f

            // 页光轻微呼吸
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF7AA2FF).copy(alpha = 0.36f * breath),
                        Color.Transparent
                    ),
                    center = Offset(size.width / 2f, size.height * 0.5f),
                    radius = cardW * (0.82f + 0.16f * breath)
                ),
                radius = cardW * (0.82f + 0.16f * breath),
                center = Offset(size.width / 2f, size.height * 0.5f)
            )

            // 深靛光学磨砂卡片
            val corner = CornerRadius(46.dp.toPx(), 46.dp.toPx())
            drawRoundRect(
                brush = Brush.linearGradient(
                    listOf(indigoTop, indigoBottom),
                    start = Offset(left, top),
                    end = Offset(left + cardW, top + cardH)
                ),
                topLeft = Offset(left, top),
                size = Size(cardW, cardH),
                cornerRadius = corner
            )
            drawRoundRect(
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.03f),
                        Color.Transparent
                    ),
                    start = Offset(left, top),
                    end = Offset(left + cardW * 0.92f, top + cardH * 0.82f)
                ),
                topLeft = Offset(left, top),
                size = Size(cardW, cardH),
                cornerRadius = corner
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.24f),
                topLeft = Offset(left, top),
                size = Size(cardW, cardH),
                cornerRadius = corner,
                style = Stroke(width = 0.75.dp.toPx())
            )

            // 摊开的书页
            val bookW = 136.dp.toPx()
            val bookH = 88.dp.toPx()
            val bx = (size.width - bookW) / 2f
            val by = size.height * 0.5f - bookH * 0.46f
            val midX = size.width / 2f
            val pageColor = Color.White.copy(alpha = 0.95f)
            val leftPath = Path().apply {
                moveTo(midX, by + 10.dp.toPx())
                quadraticTo(midX - bookW * 0.22f, by - 2.dp.toPx(), bx, by + 6.dp.toPx())
                lineTo(bx, by + bookH)
                quadraticTo(midX - bookW * 0.24f, by + bookH - 8.dp.toPx(), midX, by + bookH - 2.dp.toPx())
                close()
            }
            val rightPath = Path().apply {
                moveTo(midX, by + 10.dp.toPx())
                quadraticTo(midX + bookW * 0.22f, by - 2.dp.toPx(), bx + bookW, by + 6.dp.toPx())
                lineTo(bx + bookW, by + bookH)
                quadraticTo(midX + bookW * 0.24f, by + bookH - 8.dp.toPx(), midX, by + bookH - 2.dp.toPx())
                close()
            }
            drawPath(leftPath, pageColor)
            drawPath(rightPath, pageColor)
            drawLine(
                color = Color(0xFFD6E0FF),
                start = Offset(midX, by + 11.dp.toPx()),
                end = Offset(midX, by + bookH - 3.dp.toPx()),
                strokeWidth = 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
            val lineBase = Color(0xFF1B2A6B).copy(alpha = 0.30f)
            repeat(4) { line ->
                val y = by + 25.dp.toPx() + line * 12.dp.toPx()
                val lineAlpha = lineBase.copy(alpha = lineBase.alpha * (0.55f + 0.45f * enter))
                drawLine(lineAlpha, Offset(midX - 52.dp.toPx(), y), Offset(midX - 14.dp.toPx(), y), 3.dp.toPx(), StrokeCap.Round)
                drawLine(lineAlpha, Offset(midX + 14.dp.toPx(), y), Offset(midX + 52.dp.toPx(), y), 3.dp.toPx(), StrokeCap.Round)
            }
            // 页心高光
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.34f * breath * enter), Color.Transparent),
                    center = Offset(midX, by + bookH * 0.36f),
                    radius = 48.dp.toPx()
                ),
                radius = 48.dp.toPx(),
                center = Offset(midX, by + bookH * 0.36f)
            )
            // 顶部小光点
            drawCircle(
                color = accent.copy(alpha = 0.55f + 0.3f * breath),
                radius = 2.4.dp.toPx(),
                center = Offset(left + cardW - 30.dp.toPx(), top + 28.dp.toPx())
            )
        }
    }
}

// ─── 02 · 无字大书封 ────────────────────────────────────────

@Composable
private fun ShelfIllustration(
    colors: ShufangThemeColors,
    accent: Color,
    motionEnabled: Boolean,
    progress: Float
) {
    val backIn = remember { Animatable(if (motionEnabled) 0f else 1f) }
    val frontIn = remember { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(progress) {
        if (motionEnabled && progress > 0.02f) {
            backIn.animateTo(1f, animationSpec = spring(dampingRatio = 0.76f, stiffness = 260f))
            delay(90)
            frontIn.animateTo(1f, animationSpec = spring(dampingRatio = 0.74f, stiffness = 240f))
        }
    }

    Box(modifier = Modifier.size(260.dp, 236.dp), contentAlignment = Alignment.Center) {
        // 双层贴地影
        Canvas(Modifier.fillMaxSize()) {
            val centerX = size.width / 2f
            val groundY = size.height * 0.77f
            drawOval(
                color = Color.Black.copy(alpha = if (colors.isDark) 0.42f else 0.06f),
                topLeft = Offset(centerX - 122.dp.toPx(), groundY - 6.dp.toPx()),
                size = Size(244.dp.toPx(), 26.dp.toPx())
            )
            drawOval(
                color = Color.Black.copy(alpha = if (colors.isDark) 0.55f else 0.13f),
                topLeft = Offset(centerX - 88.dp.toPx(), groundY + 2.dp.toPx()),
                size = Size(176.dp.toPx(), 9.dp.toPx())
            )
        }

        // 后一本：深靛书封
        BookCoverMock(
            modifier = Modifier
                .offset(x = (-34).dp, y = (-4).dp)
                .graphicsLayer {
                    rotationZ = -8f + (1f - backIn.value) * 5f
                    alpha = backIn.value
                    translationY = (1f - backIn.value) * 34.dp.toPx()
                },
            topColor = Color(0xFF2C3F86),
            bottomColor = Color(0xFF0D163D),
            ink = Color.White,
            decoration = "arc"
        )

        // 前一本：冷白书封 + 蓝色书脊
        BookCoverMock(
            modifier = Modifier
                .offset(x = 34.dp, y = 16.dp)
                .graphicsLayer {
                    rotationZ = 6f - (1f - frontIn.value) * 4f
                    alpha = frontIn.value
                    translationY = (1f - frontIn.value) * 40.dp.toPx()
                },
            topColor = Color(0xFFF8FAFF),
            bottomColor = Color(0xFFE9EEF9),
            ink = Color(0xFF18224A),
            decoration = "bands"
        )

        // 无字模式：只剩极小进度 + 省略号
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(0.84f)
                .graphicsLayer {
                    alpha = frontIn.value
                    translationY = (1f - frontIn.value) * 10.dp.toPx()
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "3%",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary,
                letterSpacing = 0.1.sp
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "···",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun BookCoverMock(
    modifier: Modifier,
    topColor: Color,
    bottomColor: Color,
    ink: Color,
    decoration: String
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .size(width = 112.dp, height = 162.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(topColor, bottomColor)))
            .border(0.5.dp, ink.copy(alpha = 0.14f), shape)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // 左缘书脊折痕 + 微高光
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.22f),
                        Color.Black.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    startX = 0f,
                    endX = 11.dp.toPx()
                ),
                topLeft = Offset.Zero,
                size = Size(11.dp.toPx(), h)
            )
            drawLine(
                color = Color.White.copy(alpha = 0.20f),
                start = Offset(7.dp.toPx(), 0f),
                end = Offset(7.dp.toPx(), h),
                strokeWidth = 1.dp.toPx()
            )
            // 微纸感
            repeat(7) { i ->
                val y = h * (i + 1) / 8f
                drawLine(
                    color = ink.copy(alpha = 0.025f),
                    start = Offset(0f, y),
                    end = Offset(w, y - 10.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx()
                )
            }
            if (decoration == "arc") {
                drawCircle(
                    color = Color(0xFF7AA2FF).copy(alpha = 0.75f),
                    radius = 22.dp.toPx(),
                    center = Offset(w * 0.58f, h * 0.36f),
                    style = Stroke(width = 2.4.dp.toPx())
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = 4.dp.toPx(),
                    center = Offset(w * 0.58f, h * 0.36f)
                )
                drawLine(Color.White.copy(alpha = 0.55f), Offset(w * 0.22f, h * 0.64f), Offset(w * 0.78f, h * 0.64f), 3.dp.toPx(), StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.30f), Offset(w * 0.22f, h * 0.72f), Offset(w * 0.62f, h * 0.72f), 3.dp.toPx(), StrokeCap.Round)
            } else {
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(Color(0xFF007AFF), Color(0xFF5856D6))),
                    topLeft = Offset(w * 0.20f, h * 0.18f),
                    size = Size(w * 0.60f, 30.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                drawLine(ink.copy(alpha = 0.72f), Offset(w * 0.22f, h * 0.58f), Offset(w * 0.78f, h * 0.58f), 4.dp.toPx(), StrokeCap.Round)
                drawLine(ink.copy(alpha = 0.34f), Offset(w * 0.22f, h * 0.66f), Offset(w * 0.66f, h * 0.66f), 3.dp.toPx(), StrokeCap.Round)
                drawLine(ink.copy(alpha = 0.20f), Offset(w * 0.22f, h * 0.73f), Offset(w * 0.54f, h * 0.73f), 3.dp.toPx(), StrokeCap.Round)
            }
            drawCircle(
                color = Color(if (ink == Color.White) 0x337AA2FF else 0x22007AFF),
                radius = 10.dp.toPx(),
                center = Offset(w * 0.78f, h * 0.84f)
            )
        }
    }
}

// ─── 03 · 全能文档与 Markdown ──────────────────────────────

@Composable
private fun DocsIllustration(
    colors: ShufangThemeColors,
    accent: Color,
    motionEnabled: Boolean,
    progress: Float
) {
    var step by remember { mutableIntStateOf(if (motionEnabled) 0 else 6) }
    LaunchedEffect(progress) {
        if (motionEnabled && progress > 0.02f && step == 0) {
            delay(80); step = 1
            delay(130); step = 2
            delay(130); step = 3
            delay(130); step = 4
            delay(130); step = 5
            delay(130); step = 6
        }
    }
    val cardShape = RoundedCornerShape(18.dp)
    val calloutColors = listOf(
        Color(0xFF007AFF),
        Color(0xFF5856D6),
        Color(0xFF32ADE6),
        Color(0xFF34C759),
        Color(0xFFFF9500)
    )

    Box(
        modifier = Modifier
            .size(260.dp, 236.dp)
            .graphicsLayer {
                if (motionEnabled) {
                    val s = 0.94f + 0.06f * progress
                    scaleX = s
                    scaleY = s
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(204.dp)
                .height(220.dp)
                .clip(cardShape)
                .background(colors.card)
                .border(0.5.dp, colors.separator, cardShape)
                .padding(horizontal = 14.dp, vertical = 13.dp)
        ) {
            // 文档标题行
            Row(
                modifier = Modifier.graphicsLayer { alpha = if (step >= 1) 1f else 0f },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent)
                )
                Spacer(Modifier.width(7.dp))
                Box(
                    Modifier
                        .width(74.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(colors.textPrimary.copy(alpha = 0.72f))
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "MD",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textSecondary
                )
            }
            Spacer(Modifier.height(9.dp))

            // 公式卡（KaTeX）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (motionEnabled) {
                            alpha = if (step >= 2) 1f else 0f
                            translationY = if (step >= 2) 0f else 8.dp.toPx()
                        }
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.10f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "∫ e⁻ˣ² dx = √π / 2",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    color = if (colors.isDark) Color(0xFF9CC0FF) else Color(0xFF0B3E9C),
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "KaTeX",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            Spacer(Modifier.height(8.dp))

            // 高亮条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (motionEnabled) {
                            alpha = if (step >= 3) 1f else 0f
                            translationY = if (step >= 3) 0f else 8.dp.toPx()
                        }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .width(60.dp)
                        .height(7.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(colors.textSecondary.copy(alpha = 0.24f))
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .width(62.dp)
                        .height(11.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFFFD60A).copy(alpha = if (colors.isDark) 0.34f else 0.55f))
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .width(34.dp)
                        .height(7.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(colors.textSecondary.copy(alpha = 0.24f))
                )
            }
            Spacer(Modifier.height(9.dp))

            // 五色 Callout 色条
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (motionEnabled) alpha = if (step >= 4) 1f else 0f
                    },
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                calloutColors.forEachIndexed { index, barColor ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .height(8.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(barColor)
                        )
                        Spacer(Modifier.width(7.dp))
                        Box(
                            Modifier
                                .width((64 + (index % 3) * 22).dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colors.textSecondary.copy(alpha = 0.22f))
                        )
                    }
                }
            }
            Spacer(Modifier.height(9.dp))

            // 简化流程图节点
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (motionEnabled) {
                            alpha = if (step >= 5) 1f else 0f
                            translationY = if (step >= 5) 0f else 6.dp.toPx()
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                listOf("PDF", "FB2", "MD").forEachIndexed { index, node ->
                    if (index > 0) {
                        Box(
                            Modifier
                                .width(14.dp)
                                .height(1.dp)
                                .background(colors.textSecondary.copy(alpha = 0.4f))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (index == 2) accent.copy(alpha = 0.14f) else colors.groupedBackground)
                            .border(
                                0.5.dp,
                                if (index == 2) accent.copy(alpha = 0.5f) else colors.separator,
                                CircleShape
                            )
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = node,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (index == 2) accent else colors.textSecondary
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "EPUB · PDF · FB2 · Markdown",
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = if (step >= 6) 1f else 0f },
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ─── 04 · 收藏与离线剪藏 ────────────────────────────────────

@Composable
private fun SaveIllustration(
    colors: ShufangThemeColors,
    accent: Color,
    motionEnabled: Boolean,
    progress: Float
) {
    var clipped by remember { mutableStateOf(!motionEnabled) }
    LaunchedEffect(motionEnabled) {
        if (motionEnabled) {
            while (true) {
                delay(520)
                clipped = true
                delay(2100)
                clipped = false
                delay(420)
            }
        }
    }
    val pillScale by animateFloatAsState(
        targetValue = if (clipped) 0.95f else 1f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.62f, stiffness = 460f) else tween(0),
        label = "clipButtonScale"
    )

    Box(
        modifier = Modifier
            .size(260.dp, 236.dp)
            .graphicsLayer {
                if (motionEnabled) {
                    val s = 0.94f + 0.06f * progress
                    scaleX = s
                    scaleY = s
                    alpha = progress.coerceIn(0f, 1f)
                }
            }
    ) {
        // 悬浮胶囊栏（内置浏览器 MochiBrowserSheet 缩影）
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .width(226.dp)
                .height(38.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .border(0.5.dp, colors.separator, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("‹", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .border(0.5.dp, colors.separator, CircleShape)
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(Modifier.size(12.dp)) {
                    val stroke = 1.4.dp.toPx()
                    drawCircle(accent, radius = size.minDimension * 0.34f, center = Offset(size.width * 0.42f, size.height * 0.42f), style = Stroke(stroke))
                    drawLine(accent, Offset(size.width * 0.66f, size.height * 0.66f), Offset(size.width * 0.92f, size.height * 0.92f), stroke, StrokeCap.Round)
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.welcome_onboarding_url_hint),
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text("↻", fontSize = 11.sp, color = colors.textSecondary)
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .border(0.5.dp, colors.separator, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("···", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            }
        }

        // OG 收藏卡片
        val ogShape = RoundedCornerShape(18.dp)
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 20.dp)
                .width(206.dp)
                .clip(ogShape)
                .background(colors.card)
                .border(0.5.dp, colors.separator, ogShape)
        ) {
            // OG 封面抽象带
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF1E4FD8), Color(0xFF0E1B4D))
                        )
                    )
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.16f),
                        radius = 34.dp.toPx(),
                        center = Offset(size.width * 0.78f, size.height * 0.3f)
                    )
                    drawCircle(
                        color = Color(0xFF7AA2FF).copy(alpha = 0.7f),
                        radius = 14.dp.toPx(),
                        center = Offset(size.width * 0.78f, size.height * 0.3f),
                        style = Stroke(2.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.86f),
                        topLeft = Offset(16.dp.toPx(), 18.dp.toPx()),
                        size = Size(74.dp.toPx(), 7.dp.toPx()),
                        cornerRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.36f),
                        topLeft = Offset(16.dp.toPx(), 31.dp.toPx()),
                        size = Size(52.dp.toPx(), 5.dp.toPx()),
                        cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                    )
                }
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✦", fontSize = 11.sp, color = accent)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "example.com",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.welcome_onboarding_save_sample_title),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = pillScale
                                scaleY = pillScale
                            }
                            .clip(CircleShape)
                            .background(accent)
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (clipped) R.string.welcome_onboarding_clipped
                                else R.string.welcome_onboarding_clip_action
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (clipped) {
                        Text(
                            text = "✓",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF34C759)
                        )
                    }
                }
            }
        }
    }
}
