@file:Suppress("FunctionNaming", "LongMethod")
package app.shufang.reader.shufang.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.shufang.design.ShufangTheme
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiSurface
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import java.util.Locale

// Modified by 随身书房 (2026-12-20): M1 主页三大核心卡片 —— 吸书封主色「继续阅读」主卡 / 半圆阅读目标仪表 / 「之前读过」小卡。
// 依据：UI_GUIDELINES §5.1、UI_DESIGN_SPEC §3.1 与定稿屏 01_主页_晨白.png。

private val HeroCardShape = MochiRoundedRectangle(26.dp)
private val GoalCardShape = MochiRoundedRectangle(26.dp)
private val RecentlyReadShape = MochiRoundedRectangle(20.dp)
private val ArrowShape = CircleShape

private val GaugeWidth = 196.dp
private val GaugeHeight = 100.dp
private val GaugeRadius = 82.dp
private val GaugeStroke = 6.dp
private val GaugeBaselineLift = 8.dp

/** 主页「继续阅读」主卡的自适应配色（暗色 / 亮色文字对比度均 ≥ 4.5:1）。 */
@Immutable
data class HeroCardColors(
    val container: Color,
    val content: Color,
    val contentMedium: Color,
    val contentSoft: Color,
    val progressTrack: Color,
    val progressFill: Color,
    val arrowFill: Color,
    val arrowStroke: Color,
)

/**
 * 将上游 `Palette` 吸出的书封主色夹到冷色域并适配文字对比度：
 * - 暖色 / 低饱和（米黄、陶土、豆绿等）一律回落到默认深靛 `#1B2638`，绝不把米黄带进主卡；
 * - 保留冷色（青蓝 → 蓝 → 靛 → 紫，色相 185°–320°），饱和度上限 0.55；
 * - 按相对亮度自动选浅色字或深色字，必要时微调明度直到 WCAG AA（≥ 4.5:1）。
 */
internal fun resolveHeroCardColors(raw: Color?): HeroCardColors {
    val base = clampToCoolPalette(raw) ?: ShufangUiTokens.HeroIndigo
    val hsl = rgbToHsl(base)
    val hue = hsl.h
    val sat = hsl.s.coerceAtMost(0.55f)
    var light = hsl.l.coerceIn(0.10f, 0.88f)
    var container = hslToColor(hue, sat, light)
    val lightText = Color.White
    val darkText = ShufangUiTokens.TextPrimaryInk
    val useLightText = contrastRatio(container, lightText) >= contrastRatio(container, darkText)
    if (useLightText) {
        while (contrastRatio(container, lightText) < 4.5f && light > 0.06f) {
            light = (light - 0.03f).coerceAtLeast(0.06f)
            container = hslToColor(hue, sat, light)
        }
    } else {
        while (contrastRatio(container, darkText) < 4.5f && light < 0.97f) {
            light = (light + 0.03f).coerceAtMost(0.97f)
            container = hslToColor(hue, sat, light)
        }
    }
    val content = if (useLightText) lightText else darkText
    return HeroCardColors(
        container = container,
        content = content,
        contentMedium = content.copy(alpha = 0.72f),
        contentSoft = content.copy(alpha = 0.58f),
        progressTrack = content.copy(alpha = 0.18f),
        progressFill = content.copy(alpha = 0.92f),
        arrowFill = content.copy(alpha = 0.14f),
        arrowStroke = content.copy(alpha = 0.20f)
    )
}

private fun clampToCoolPalette(raw: Color?): Color? {
    if (raw == null || raw == Color.Unspecified || raw.alpha < 0.5f) return null
    val hsl = rgbToHsl(raw)
    if (hsl.s < 0.12f) return null
    if (hsl.h < 185f || hsl.h > 320f) return null
    return raw
}

private data class Hsl(val h: Float, val s: Float, val l: Float)

private fun rgbToHsl(color: Color): Hsl {
    val r = color.red
    val g = color.green
    val b = color.blue
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val l = (maxC + minC) / 2f
    if (maxC == minC) return Hsl(0f, 0f, l)
    val d = maxC - minC
    val s = if (l > 0.5f) d / (2f - maxC - minC) else d / (maxC + minC)
    val h = when (maxC) {
        r -> ((g - b) / d + if (g < b) 6f else 0f)
        g -> ((b - r) / d + 2f)
        else -> ((r - g) / d + 4f)
    } * 60f
    return Hsl(h, s.coerceIn(0f, 1f), l)
}

private fun hslToColor(h: Float, s: Float, l: Float): Color {
    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val hp = ((h % 360f) + 360f) % 360f / 60f
    val x = c * (1f - kotlin.math.abs(hp % 2f - 1f))
    val (r1, g1, b1) = when {
        hp < 1f -> Triple(c, x, 0f)
        hp < 2f -> Triple(x, c, 0f)
        hp < 3f -> Triple(0f, c, x)
        hp < 4f -> Triple(0f, x, c)
        hp < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = l - c / 2f
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f
    )
}

private fun relativeLuminance(color: Color): Float {
    fun linear(v: Float): Float = if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * linear(color.red) + 0.7152f * linear(color.green) + 0.0722f * linear(color.blue)
}

private fun contrastRatio(a: Color, b: Color): Float {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    val lighter = max(la, lb)
    val darker = min(la, lb)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * 主页「继续阅读」横向主卡（UI_DESIGN_SPEC §3.1）：
 * 吸书封主色（暗色 / 亮色自适应文字对比度）+ 78×112 精装书封 + 章节 + 2dp 细进度条 + 34dp 圆形箭头。
 */
@Composable
fun ContinueReadingHeroCard(
    title: String,
    chapterTitle: String,
    progress: Float,
    coverModel: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    paletteColor: Color? = null,
    remainingMinutes: Int? = null,
    coverCropAnchor: Alignment = Alignment.Center,
) {
    val hero = remember(paletteColor) { resolveHeroCardColors(paletteColor) }
    val clampedProgress = progress.coerceIn(0f, 1f)
    val percent = (clampedProgress * 100f).roundToInt()
    val base = androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.home_read_percent, percent)
    val remaining = remainingMinutes?.takeIf { it > 0 }?.let { minutes ->
        if (minutes >= 60) {
            val hours = ((minutes + 30) / 60).coerceAtLeast(1)
            androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.home_read_time_left_hours, hours)
        } else {
            androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.home_read_time_left_minutes, minutes)
        }
    }
    val caption = if (remaining != null) "$base · $remaining" else base
    val continueLabel = androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.home_continue_reading)
    val titleStyle = remember(hero.content) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 23.sp,
            lineHeight = 27.6.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp,
            color = hero.content
        )
    }
    val kickerStyle = remember(hero.contentSoft) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
            color = hero.contentSoft
        )
    }
    val chapterStyle = remember(hero.contentMedium) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.1.sp,
            color = hero.contentMedium
        )
    }
    val captionStyle = remember(hero.contentSoft) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.1.sp,
            color = hero.contentSoft
        )
    }

    MochiSurface(
        onClick = onClick,
        shape = HeroCardShape,
        color = hero.container,
        contentColor = hero.content,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 182.dp)
            .semantics { contentDescription = "$continueLabel《$title》，$chapterTitle" }
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HardcoverBookCover(
                title = title,
                coverModel = coverModel,
                modifier = Modifier.size(width = 78.dp, height = 112.dp),
                cropAnchor = coverCropAnchor,
                fallbackTone = CoverFallbackTone.CoolWhite,
                compactFallback = true,
                contentDescription = null
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = continueLabel,
                    style = kickerStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = title,
                    style = titleStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = chapterTitle,
                    style = chapterStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(hero.progressTrack, MochiCapsule)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(clampedProgress)
                            .height(2.dp)
                            .background(hero.progressFill, MochiCapsule)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = caption,
                    style = captionStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 42.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp)
                .size(34.dp)
                .background(hero.arrowFill, ArrowShape)
                .border(0.5.dp, hero.arrowStroke, ArrowShape),
            contentAlignment = Alignment.Center
        ) {
            MochiLucideIcon(
                name = "chevron-right",
                size = 18.dp,
                tint = hero.content
            )
        }
    }
}

/**
 * 阅读目标卡 + 半圆弧进度仪表 + 大字号计时 + 全宽纯黑胶囊「继续阅读」（UI_DESIGN_SPEC §3.1）：
 * 卡底 `#FAFAFC`（OLED 走主题卡片表面）、0.5dp 描边、26dp G2 连续圆角；
 * 仪表半径 82dp、轨道 6dp、刻度点 1.4dp、起点蓝点 r=3.4dp，进度 > 0 时沿半圆弧填充。
 */
@Composable
fun ReadingGoalGaugeCard(
    todayMinutes: Int,
    goalMinutes: Int,
    elapsedSeconds: Int,
    onContinueReading: () -> Unit,
    modifier: Modifier = Modifier,
    buttonLabel: String = androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.home_continue_reading),
) {
    val themeColors = ShufangTheme.colors
    val isDark = themeColors.isDark
    val cardColor = if (isDark) themeColors.card else ShufangUiTokens.GoalCardLight
    val borderColor = if (isDark) ShufangUiTokens.HairlineSoftDark else ShufangUiTokens.HairlineSoftLight
    val captionColor = if (isDark) ShufangUiTokens.TextSecondary else ShufangUiTokens.TextSecondary
    val progress = if (goalMinutes > 0) {
        (todayMinutes.toFloat() / goalMinutes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val timerText = remember(elapsedSeconds) { formatElapsedTimer(elapsedSeconds) }
    val caption = if (goalMinutes > 0) {
        androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.home_goal_caption, todayMinutes.coerceAtLeast(0), goalMinutes)
    } else {
        androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.home_goal_caption_no_goal, todayMinutes.coerceAtLeast(0))
    }
    val captionStyle = remember(captionColor) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.1.sp,
            color = captionColor
        )
    }
    val buttonColors = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
    val buttonStyle = remember(buttonColors.content) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
            color = buttonColors.content
        )
    }
    val buttonBehavior = remember { MochiButtonDefaults.behavior(pressScale = 1.02f, maxGrow = 2.dp) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(cardColor, GoalCardShape)
            .border(0.5.dp, borderColor, GoalCardShape)
            .padding(start = 18.dp, end = 18.dp, top = 17.dp, bottom = 19.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ReadingGoalGauge(
            progress = progress,
            isDark = isDark,
            timerText = timerText
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = caption,
            style = captionStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(46.dp))
        MochiButton(
            onClick = onContinueReading,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            style = MochiButtonStyle.Filled,
            colors = buttonColors,
            cornerRadius = null,
            contentPadding = PaddingValues(horizontal = 20.dp),
            minHeight = 52.dp,
            behavior = buttonBehavior
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = buttonLabel,
                    style = buttonStyle,
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center)
                )
                MochiLucideIcon(
                    name = "chevron-right",
                    size = 18.dp,
                    tint = buttonColors.content.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }
    }
}

@Composable
private fun ReadingGoalGauge(
    progress: Float,
    isDark: Boolean,
    timerText: String,
    modifier: Modifier = Modifier,
) {
    val trackColor = if (isDark) ShufangUiTokens.GaugeTrackDark else ShufangUiTokens.GaugeTrackLight
    val tickColor = if (isDark) ShufangUiTokens.GaugeTickDark else ShufangUiTokens.GaugeTickLight
    val accent = ShufangUiTokens.accentBlue(isDark)
    val timerColor = ShufangTheme.colors.textPrimary
    val timerStyle = remember(timerColor) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 44.sp,
            lineHeight = 44.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-1.6).sp,
            fontFeatureSettings = "tnum",
            color = timerColor
        )
    }
    val clamped = progress.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .width(GaugeWidth)
            .height(GaugeHeight),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = GaugeStroke.toPx()
            val edgeMargin = strokePx / 2f + 1.dp.toPx()
            val radius = min(
                GaugeRadius.toPx(),
                min(size.width / 2f - edgeMargin, size.height - GaugeBaselineLift.toPx() - edgeMargin)
            ).coerceAtLeast(1f)
            val centerX = size.width / 2f
            val centerY = size.height - GaugeBaselineLift.toPx()
            val topLeft = Offset(centerX - radius, centerY - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // 内圈刻度点（屏幕 01：沿弧内缘均匀分布的极小灰点）
            val tickRadius = (radius - 9.dp.toPx()).coerceAtLeast(1f)
            val tickDotRadius = 1.1.dp.toPx()
            val tickCount = 29
            for (index in 0 until tickCount) {
                val angleDeg = 186f + (168f * index) / (tickCount - 1)
                val angleRad = Math.toRadians(angleDeg.toDouble())
                val x = centerX + (tickRadius * cos(angleRad)).toFloat()
                val y = centerY + (tickRadius * sin(angleRad)).toFloat()
                drawCircle(color = tickColor, radius = tickDotRadius, center = Offset(x, y))
            }

            if (clamped > 0f) {
                drawArc(
                    color = accent,
                    startAngle = 180f,
                    sweepAngle = 180f * clamped,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
            // 起点蓝点（进度为 0 时仅保留它）
            drawCircle(
                color = accent,
                radius = 3.4.dp.toPx(),
                center = Offset(centerX - radius, centerY)
            )
        }
        Text(
            text = timerText,
            style = timerStyle,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(bottom = 6.dp)
        )
    }
}

/** 计时展示：`0:00` / `59:59` / `1:02:03`（超过 1 小时带小时位）。 */
internal fun formatElapsedTimer(elapsedSeconds: Int): String {
    val total = elapsedSeconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

/**
 * 「之前读过」纯白 20dp 圆角小卡（UI_DESIGN_SPEC §3.1）：
 * 40×56 精装书封 + 书名 15sp SemiBold + 次行（如「已读完 · 12月18日」）11.5sp 次文字；
 * 无脏影，仅 0.5dp 细描边 + 纯白与底色色差区分。
 */
@Composable
fun RecentlyReadCompactCard(
    title: String,
    subtitle: String,
    coverModel: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val themeColors = ShufangTheme.colors
    val isDark = themeColors.isDark
    val borderColor = if (isDark) ShufangUiTokens.HairlineSoftDark else ShufangUiTokens.HairlineSoftLight
    val titleColor = themeColors.textPrimary
    val subtitleColor = ShufangUiTokens.TextSecondary
    val titleStyle = remember(titleColor) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.15).sp,
            color = titleColor
        )
    }
    val subtitleStyle = remember(subtitleColor) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.05.sp,
            color = subtitleColor
        )
    }

    MochiSurface(
        onClick = onClick,
        shape = RecentlyReadShape,
        color = themeColors.card,
        contentColor = titleColor,
        modifier = modifier
            .heightIn(min = 80.dp)
            .semantics { contentDescription = "$title · $subtitle" }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HardcoverBookCover(
                title = title,
                coverModel = coverModel,
                modifier = Modifier.size(width = 40.dp, height = 56.dp),
                fallbackTone = CoverFallbackTone.CoolWhite,
                compactFallback = true,
                contentDescription = null
            )
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = titleStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = subtitleStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(0.5.dp, borderColor, RecentlyReadShape)
        )
    }
}
