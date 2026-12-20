package com.huangder.lumibooks.shufang.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huangder.lumibooks.shufang.design.ShufangTheme
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.MochiGlassCapsule
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassStyle

// Modified by 随身书房 (2026-12-20): M1 阅读器防透字浮层（iOS 27.2 四角分工）+ OLED 缺口章节进度线 + Kelivo 风迷你浏览器底栏。
// 死线：覆盖在 WebView / 正文上的任何胶囊 / 圆钮都必须「纯色实底 + 92% 磨砂」双层叠加，绝不只依赖实时模糊或透明玻璃。

/**
 * 防透字浮层三态表面 Token：
 * - 浅色：[base] 纯白实底 + [tint] white 92%；
 * - OLED：[base] #1C1C1E 实底 + [tint] #1C1C1E 94%；
 * - 描边 0.5dp；轻环境影，禁止脏阴影。
 */
@Immutable
internal data class OverlaySurfaceColors(
    val isDark: Boolean,
    val base: Color,
    val tint: Color,
    val border: Color,
    val content: Color,
    val contentDisabled: Color,
    val shadow: Color,
    val accent: Color,
    val progressTrack: Color,
)

private val LightOverlaySurface = OverlaySurfaceColors(
    isDark = false,
    base = ShufangUiTokens.OverlayLightBase,
    tint = ShufangUiTokens.OverlayLightTint,
    border = ShufangUiTokens.HairlineSoftLight,
    content = ShufangUiTokens.TextPrimaryInk,
    contentDisabled = ShufangUiTokens.TextPrimaryInk.copy(alpha = 0.38f),
    shadow = Color.Black.copy(alpha = 0.18f),
    accent = ShufangUiTokens.AccentBlue,
    progressTrack = Color.Black.copy(alpha = 0.10f)
)

private val DarkOverlaySurface = OverlaySurfaceColors(
    isDark = true,
    base = ShufangUiTokens.OverlayDarkBase,
    tint = ShufangUiTokens.OverlayDarkTint,
    border = ShufangUiTokens.HairlineDark,
    content = ShufangUiTokens.TextOledBody,
    contentDisabled = ShufangUiTokens.TextOledBody.copy(alpha = 0.38f),
    shadow = Color.Black.copy(alpha = 0.34f),
    accent = ShufangUiTokens.AccentBlueDark,
    progressTrack = Color.White.copy(alpha = 0.16f)
)

internal fun overlaySurfaceColors(isDark: Boolean): OverlaySurfaceColors =
    if (isDark) DarkOverlaySurface else LightOverlaySurface

/**
 * 防透字表面：先铺不透明实底（[OverlaySurfaceColors.base]），再叠 [OverlaySurfaceColors.tint]，
 * 最后 0.5dp 描边并裁切内容。`solid = true` 时只保留实底（纯色样式）。
 * 阴影置前、裁切置后：描边不被裁掉、点击水波被裁进形状内。
 */
internal fun Modifier.shufangGlassSurface(
    shape: Shape,
    surface: OverlaySurfaceColors,
    solid: Boolean = false,
): Modifier {
    var chain = this
    if (!solid) {
        chain = chain.shadow(
            elevation = if (surface.isDark) 3.dp else 6.dp,
            shape = shape,
            clip = false,
            ambientColor = surface.shadow,
            spotColor = surface.shadow
        )
    }
    chain = chain.background(surface.base, shape)
    if (!solid) chain = chain.background(surface.tint, shape)
    return chain.border(0.5.dp, surface.border, shape).clip(shape)
}

/**
 * 阅读器四角浮层（iOS 27.2 极简分工，UI_GUIDELINES §5.2 / UI_DESIGN_SPEC §2.7 / §3.3）：
 * - 左上 `×`（退出阅读并回写进度）；
 * - 右上独立书签（收藏后实心强调蓝）；
 * - 左下「返回上一位置」胶囊（无可回位置置灰）；
 * - 右下 `…`（收拢目录 / 搜索 / Aa）；
 * - 底部中间仅一根 150×2dp 极细进度条；顶部居中可选的蓝色章节微字；
 * - 呼出 / 隐藏带 180ms fade + 0.96→1 轻微缩放。
 *
 * 调用方需将本组件叠放在正文（WebView / 文本流）之上的 `Box` 顶层并铺满全屏；
 * 本组件自行处理 safeDrawing 顶部 / 水平避让，不遮挡底部手势区域的 22dp 留白。
 */
@Composable
fun ReaderFourCornerOverlay(
    progress: Float,
    isBookmarked: Boolean,
    canReturnToPrevious: Boolean,
    onClose: () -> Unit,
    onToggleBookmark: () -> Unit,
    onReturnToPrevious: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    chapterLabel: String? = null,
    visible: Boolean = true,
    isDark: Boolean = ShufangTheme.colors.isDark,
) {
    val surface = overlaySurfaceColors(isDark)
    val clampedProgress = progress.coerceIn(0f, 1f)

    AnimatedVisibility(
        visible = visible,
        modifier = modifier.fillMaxSize(),
        enter = fadeIn(animationSpec = tween(180)) + scaleIn(initialScale = 0.96f, animationSpec = tween(180)),
        exit = fadeOut(animationSpec = tween(140)) + scaleOut(targetScale = 0.96f, animationSpec = tween(140))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = 18.dp)
        ) {
            // 顶行：左上 × / 顶部居中章节 / 右上书签
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = 7.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(44.dp)) {
                    OverlayIconButton(
                        iconName = "x",
                        contentDescription = "关闭阅读器",
                        onClick = onClose,
                        surface = surface,
                        iconSize = 20.dp,
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                    if (!chapterLabel.isNullOrBlank()) {
                        Text(
                            text = chapterLabel,
                            style = remember(surface.accent) {
                                TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.8.sp,
                                    color = surface.accent
                                )
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 56.dp)
                        )
                    }
                    OverlayIconButton(
                        iconName = "bookmark",
                        contentDescription = if (isBookmarked) "移除书签" else "添加书签",
                        onClick = onToggleBookmark,
                        surface = surface,
                        iconSize = 20.dp,
                        iconTint = if (isBookmarked) surface.accent else surface.content,
                        iconStyle = if (isBookmarked) MochiIconStyle.Filled else MochiIconStyle.Outline,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
            }

            // 底行：左下「返回上一位置」胶囊 / 右下 … / 48dp 间距 / 150×2dp 进度条 / 底部 22dp
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(44.dp)) {
                    ReturnToPreviousCapsule(
                        enabled = canReturnToPrevious,
                        onClick = onReturnToPrevious,
                        surface = surface,
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                    OverlayIconButton(
                        iconName = "ellipsis",
                        contentDescription = "更多阅读选项",
                        onClick = onMore,
                        surface = surface,
                        iconSize = 20.dp,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
                Spacer(Modifier.height(48.dp))
                Box(
                    modifier = Modifier
                        .width(150.dp)
                        .height(2.dp)
                        .background(surface.progressTrack, MochiCapsule)
                ) {
                    if (clampedProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(clampedProgress)
                                .height(2.dp)
                                .background(surface.content, MochiCapsule)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayIconButton(
    iconName: String,
    contentDescription: String,
    onClick: () -> Unit,
    surface: OverlaySurfaceColors,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    iconTint: Color = surface.content,
    iconStyle: MochiIconStyle = MochiIconStyle.Outline,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .shufangGlassSurface(MochiCapsule, surface)
            .clickable(
                onClickLabel = contentDescription,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        MochiLucideIcon(
            name = iconName,
            style = iconStyle,
            size = iconSize,
            tint = iconTint
        )
    }
}

@Composable
private fun ReturnToPreviousCapsule(
    enabled: Boolean,
    onClick: () -> Unit,
    surface: OverlaySurfaceColors,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (enabled) surface.content else surface.contentDisabled
    val labelStyle = remember(contentColor) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.1.sp,
            color = contentColor
        )
    }
    Box(
        modifier = modifier
            .height(44.dp)
            .shufangGlassSurface(MochiCapsule, surface)
            .clickable(
                enabled = enabled,
                onClickLabel = "返回上一位置",
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = "返回上一位置" }
            .padding(start = 11.dp, end = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MochiLucideIcon(
                name = "chevron-left",
                size = 18.dp,
                tint = contentColor
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "返回上一位置",
                style = labelStyle,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * OLED 底部多段缺口章节进度线（UI_DESIGN_SPEC §3.4 / 定稿屏 04）：
 * - 4 段（或任意段数）等宽，段间距 4dp，2dp 细线；
 * - 轨道 `#FFF 16%`，当前段按页内进度填充 `#E5E5EA 38%`，已过段填满；
 * - 组件整体高 24dp（线居中，上下各留 11dp 触控带），可传入 [onSegmentClick] 点击快跳。
 */
@Composable
fun OledSegmentedChapterProgress(
    segmentCount: Int,
    currentSegment: Int,
    segmentProgress: Float,
    modifier: Modifier = Modifier,
    onSegmentClick: ((Int) -> Unit)? = null,
) {
    val count = segmentCount.coerceAtLeast(1)
    val clampedCurrent = currentSegment.coerceIn(0, count - 1)
    val clampedProgress = segmentProgress.coerceIn(0f, 1f)
    val trackColor = Color.White.copy(alpha = 0.16f)
    val fillColor = ShufangUiTokens.TextOledBody.copy(alpha = 0.38f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (index in 0 until count) {
            val fraction = when {
                index < clampedCurrent -> 1f
                index == clampedCurrent -> clampedProgress
                else -> 0f
            }
            val segmentDescription = "第 ${index + 1} 段，共 $count 段"
            val clickModifier = if (onSegmentClick != null) {
                Modifier.clickable(
                    onClickLabel = "跳转到第 ${index + 1} 段",
                    role = Role.Button,
                    onClick = { onSegmentClick(index) }
                )
            } else {
                Modifier
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(clickModifier)
                    .semantics { contentDescription = segmentDescription },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(trackColor, MochiCapsule)
                ) {
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(2.dp)
                                .background(fillColor, MochiCapsule)
                        )
                    }
                }
            }
        }
    }
}

/** 迷你浏览器底栏表面样式（UI_GUIDELINES §5.2）：默认 [FROSTED] 防透字。 */
enum class BrowserSurfaceStyle {
    /** 液态玻璃：传入 [MochiBackdrop] 时走 mochi-compose 官方玻璃；无背景源时退回防透字实底。 */
    LIQUID_GLASS,

    /** 磨砂（默认）：纯色实底 + 92% / 94% 高可读磨砂，彻底防透字。 */
    FROSTED,

    /** 纯色：不透明表面，无投影。 */
    SOLID
}

/**
 * Kelivo 风迷你浏览器底部三件套（UI_GUIDELINES §5.2）：
 * 左正圆 `‹` + 中间胶囊「搜索或输入网址 · ↻」+ 右正圆 `…`。
 * 表面样式三选一：[BrowserSurfaceStyle.LIQUID_GLASS] / [BrowserSurfaceStyle.FROSTED]（默认）/ [BrowserSurfaceStyle.SOLID]。
 */
@Composable
fun MiniBrowserBottomBar(
    onBack: () -> Unit,
    onAddressClick: () -> Unit,
    onReload: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
    addressText: String? = null,
    placeholder: String = "搜索或输入网址",
    surfaceStyle: BrowserSurfaceStyle = BrowserSurfaceStyle.FROSTED,
    canGoBack: Boolean = true,
    backdrop: MochiBackdrop? = null,
    isDark: Boolean = ShufangTheme.colors.isDark,
) {
    val surface = overlaySurfaceColors(isDark)
    val addressStyle = remember(surface.content) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.1.sp,
            color = surface.content
        )
    }
    val placeholderStyle = remember(surface.content) {
        addressStyle.copy(color = surface.content.copy(alpha = 0.55f))
    }
    val showAddress = !addressText.isNullOrBlank()
    val addressLabel = if (showAddress) addressText.orEmpty() else placeholder

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 左：正圆 ‹
        BrowserSurface(
            style = surfaceStyle,
            surface = surface,
            backdrop = backdrop,
            modifier = Modifier.size(44.dp)
        ) {
            val backTint = if (canGoBack) surface.content else surface.contentDisabled
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        enabled = canGoBack,
                        onClickLabel = "后退",
                        role = Role.Button,
                        onClick = onBack
                    )
                    .semantics { contentDescription = "后退" },
                contentAlignment = Alignment.Center
            ) {
                MochiLucideIcon(
                    name = "chevron-left",
                    size = 22.dp,
                    tint = backTint
                )
            }
        }

        // 中：胶囊「搜索或输入网址 · ↻」
        BrowserSurface(
            style = surfaceStyle,
            surface = surface,
            backdrop = backdrop,
            modifier = Modifier
                .weight(1f)
                .height(44.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            onClickLabel = "搜索或输入网址",
                            role = Role.Button,
                            onClick = onAddressClick
                        )
                        .semantics { contentDescription = addressLabel },
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = addressLabel,
                        style = if (showAddress) addressStyle else placeholderStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "·",
                    style = placeholderStyle,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 3.dp)
                )
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable(
                            onClickLabel = "刷新",
                            role = Role.Button,
                            onClick = onReload
                        )
                        .semantics { contentDescription = "刷新" },
                    contentAlignment = Alignment.Center
                ) {
                    MochiLucideIcon(
                        name = "rotate-cw",
                        size = 16.dp,
                        tint = surface.content
                    )
                }
            }
        }

        // 右：正圆 …
        BrowserSurface(
            style = surfaceStyle,
            surface = surface,
            backdrop = backdrop,
            modifier = Modifier.size(44.dp)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        onClickLabel = "更多浏览器选项",
                        role = Role.Button,
                        onClick = onMenuClick
                    )
                    .semantics { contentDescription = "更多浏览器选项" },
                contentAlignment = Alignment.Center
            ) {
                MochiLucideIcon(
                    name = "ellipsis",
                    size = 20.dp,
                    tint = surface.content
                )
            }
        }
    }
}

@Composable
private fun BrowserSurface(
    style: BrowserSurfaceStyle,
    surface: OverlaySurfaceColors,
    backdrop: MochiBackdrop?,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    if (style == BrowserSurfaceStyle.LIQUID_GLASS && backdrop != null) {
        val glass = remember { MochiGlass(style = MochiGlassStyle.Regular) }
        MochiGlassCapsule(
            backdrop = backdrop,
            modifier = modifier,
            material = glass,
            contentAlignment = contentAlignment,
            content = content
        )
    } else {
        Box(
            modifier = modifier.shufangGlassSurface(
                shape = MochiCapsule,
                surface = surface,
                solid = style == BrowserSurfaceStyle.SOLID
            ),
            contentAlignment = contentAlignment,
            content = content
        )
    }
}
