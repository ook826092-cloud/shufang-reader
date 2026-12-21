@file:Suppress("FunctionNaming", "LongMethod")
package app.shufang.reader.shufang.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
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
import app.shufang.reader.shufang.design.ShufangPalette
import app.shufang.reader.ui.animation.shufangPressable
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.components.LocalMainNavigationInsets
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiTabBar
import ui.feice.mochi.basic.MochiTabBarBehavior
import ui.feice.mochi.basic.MochiTabBarColors
import ui.feice.mochi.basic.MochiTabBarDefaults
import ui.feice.mochi.basic.MochiTabBarScrollBehavior
import ui.feice.mochi.basic.MochiTabBarSearch
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.basic.rememberMochiTabBarScrollBehavior
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.LocalContentColor
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiTheme

// Modified by 随身书房 (2026-12-20): M1 底部悬浮导航 Dock —— 直接封装 mochi-compose:0.6.6 官方 MochiTabBar。
// 默认即官方「搜索布局」（左胶囊 主页/书架/收藏 + 右独立放大镜正圆钮），并预留 TTS / 继续阅读「附件条」插槽与 collapsed 收起态。
// 不会手搓标签栏 / 融球拖尾 / 搜索展开 / 附件条：几何、弹簧、触觉、无障碍全部由 mochi-compose 官方实现提供。

/** 一级页面的四个主标签（顺序即 MochiTabBar 的 selectedIndex），名称走资源以随语言切换。 */
enum class ShufangDockTab(@androidx.annotation.StringRes val labelRes: Int, internal val lucideIcon: String) {
    HOME(app.shufang.reader.R.string.dock_tab_home, "house"),
    BOOKSHELF(app.shufang.reader.R.string.dock_tab_bookshelf, "library"),
    FAVORITES(app.shufang.reader.R.string.dock_tab_favorites, "bookmark"),
    STATISTICS(app.shufang.reader.R.string.dock_tab_statistics, "chart-column")
}

/** Dock 默认几何：对照 UI_DESIGN_SPEC §1.4 / §2.2（58dp 高、4 Tab 每项 68dp、全胶囊）。 */
object ShufangDockDefaults {
    val Height = 58.dp
    val ItemWidth = 68.dp
    /** 悬浮 Dock 距窗口底边的最小留白（系统导航栏安全区由 MochiTabBar 内部再叠加）。 */
    val BottomMargin = 10.dp

    fun behavior(): MochiTabBarBehavior = MochiTabBarDefaults.behavior(
        height = Height,
        itemWidth = ItemWidth,
        gel = 0.6f,
        fuseRadius = 18.dp,
        pressScale = 1.10f,
        showLabels = true,
        selectedLabelOnly = false
    )

    /**
     * 随身书房专属 Dock 配色：不走 mochi 默认的 secondaryContainer（会带出主题种子绿），
     * 浅色玻璃胶囊上是一枚清晰可见的柔和冷灰高亮胶囊（`#E5E5EA`）+ 深黑选中图标/文字；
     * OLED / 深色为 `#1C1C1E` 玻璃 + `#3A3A3C` 高亮胶囊。
     */
    @Composable
    fun colors(): MochiTabBarColors {
        val colors = ShufangTheme.colors
        return remember(colors) {
            MochiTabBarColors(
                container = colors.card,
                indicator = if (colors.isDark) ShufangPalette.DarkContainerHighest else Color(0xFFD1D1D6),
                selectedContent = colors.textPrimary,
                content = ShufangUiTokens.TextSecondary,
                shadow = if (colors.isDark) Color.Black.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.12f),
                badge = ShufangUiTokens.Status5xxRed,
                onBadge = ShufangPalette.MorningWhite
            )
        }
    }
}

/**
 * 主 Tab 页面内容的底部留白：Dock 高度 + 底部外边距 + 系统导航栏安全区 + 呼吸间距
 * + 听书附件预留。页面列表铺满整屏、从悬浮 Dock 下自然滚过，末尾内容停在 Dock 上方。
 */
@Composable
fun rememberDockContentBottomPadding(extra: Dp = 12.dp): Dp {
    val navigationInsets = LocalMainNavigationInsets.current
    val systemBottom = WindowInsets.navigationBarsIgnoringVisibility
        .asPaddingValues()
        .calculateBottomPadding()
    return ShufangDockDefaults.Height + ShufangDockDefaults.BottomMargin +
        systemBottom + extra + navigationInsets.bottomAccessory
}

@Composable
private fun dockTabItem(tab: ShufangDockTab): MochiTabItem = MochiTabItem(
    label = androidx.compose.ui.res.stringResource(tab.labelRes),
    icon = { tint ->
        MochiLucideIcon(
            name = tab.lucideIcon,
            size = 20.dp,
            tint = tint
        )
    }
)

/**
 * 随身书房底部悬浮 Dock（UI_GUIDELINES §5.1）：
 * - 官方 [MochiTabBar] 原生封装，默认 **「搜索布局」**：左侧玻璃/纯色胶囊（主页 / 书架 / 收藏）+
 *   右侧独立放大镜正圆钮（点开后标签栏收成小圆、圆钮展开成搜索框，融球颈由官方实现）；
 * - [accessory] 预留官方「附件条」插槽（参数 `inline = true` 表示收起后的紧凑单行形态），可直接放 [ShufangDockAccessory]；
 * - [collapsed] 非空时作为受控收起态（`true` 收起为左圆图标 + 右迷你胶囊 / 搜索钮，`false` 展开）；
 *   也可传入 [scrollBehavior] 并由页面把它挂到滚动容器上，滚动自动收起 / 展开；
 * - 触控目标、按住左右滑切换、选中果冻药丸、无障碍语义全部由 mochi-compose 处理。
 *
 * 布局建议：`Box(Modifier.fillMaxSize()) { 内容; ShufangBottomDock(..., modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp)) }`。
 */
@Composable
fun ShufangBottomDock(
    selected: ShufangDockTab,
    onSelect: (ShufangDockTab) -> Unit,
    modifier: Modifier = Modifier,
    /** 胶囊里的主标签顺序；默认四个主 Tab（主页 / 书架 / 收藏 / 统计）。 */
    tabs: List<ShufangDockTab> = listOf(
        ShufangDockTab.HOME, ShufangDockTab.BOOKSHELF, ShufangDockTab.FAVORITES, ShufangDockTab.STATISTICS
    ),
    searchActive: Boolean = false,
    searchQuery: String = "",
    onSearchActiveChange: (Boolean) -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onSearchSubmit: (String) -> Unit = {},
    searchPlaceholder: String = androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.dock_search_placeholder),
    /** 再点一次当前标签（iOS 惯例：回到顶部）。 */
    onReselect: ((ShufangDockTab) -> Unit)? = null,
    accessory: (@Composable (inline: Boolean) -> Unit)? = null,
    collapsed: Boolean? = null,
    scrollBehavior: MochiTabBarScrollBehavior? = null,
    colors: MochiTabBarColors = ShufangDockDefaults.colors(),
    behavior: MochiTabBarBehavior = ShufangDockDefaults.behavior(),
    material: MochiGlass? = MochiTheme.materials.bar,
    backdrop: MochiBackdrop? = LocalMochiBackdrop.current,
) {
    val items = tabs.map { dockTabItem(it) }.toImmutableList()
    val rememberedScrollBehavior = rememberMochiTabBarScrollBehavior()
    val effectiveScrollBehavior = scrollBehavior ?: rememberedScrollBehavior

    LaunchedEffect(collapsed, effectiveScrollBehavior) {
        when (collapsed) {
            true -> effectiveScrollBehavior.collapse()
            false -> effectiveScrollBehavior.expand()
            null -> Unit
        }
    }

    val search = MochiTabBarSearch(
        active = searchActive,
        onActiveChange = onSearchActiveChange,
        query = searchQuery,
        onQueryChange = onSearchQueryChange,
        placeholder = searchPlaceholder,
        onSearch = onSearchSubmit
    )

    // 关键：edge-to-edge 下系统不再替我们 resize 窗口。MochiTabBar 用自身 windowInsetsPadding
    // 处理底部安全区，这里把「导航栏 / 软键盘」取较大值统一交给它，键盘弹起时整个悬浮 Dock
    // （含展开的搜索框）稳稳贴在键盘正上方，且不会重复叠加导航栏高度。
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val navigationBottom = WindowInsets.navigationBarsIgnoringVisibility.getBottom(density)
    val dockWindowInsets = remember(imeBottom, navigationBottom) {
        WindowInsets(bottom = maxOf(imeBottom, navigationBottom))
    }

    val selectedIndex = tabs.indexOf(selected).coerceAtLeast(0)
    MochiTabBar(
        selectedIndex = selectedIndex,
        onSelect = { index ->
            tabs.getOrNull(index)?.let(onSelect)
        },
        onReselect = onReselect?.let { callback ->
            { index -> tabs.getOrNull(index)?.let(callback) }
        },
        items = items,
        modifier = modifier,
        scrollBehavior = effectiveScrollBehavior,
        colors = colors,
        behavior = behavior,
        windowInsets = dockWindowInsets,
        search = search,
        accessory = accessory,
        material = material,
        backdrop = backdrop
    )
}

/**
 * 「附件条」现成内容（TTS 听书 / 继续阅读迷你条），直接传给 [ShufangBottomDock] 的 `accessory`：
 * ```kotlin
 * accessory = { inline -> ShufangDockAccessory(title = book.title, subtitle = chapter, isPlaying = tts.playing,
 *     onClick = openReader, onPlayToggle = toggleTts, inline = inline) }
 * ```
 * 外观底板（胶囊 / 玻璃 / 融球连接小圆）由官方 MochiTabBar 的附件条槽位绘制，本组件只负责内容与交互，
 * 因此展开（两行）与收起（紧凑单行）两种形态共用一套结构。
 */
@Composable
fun ShufangDockAccessory(
    title: String,
    onClick: () -> Unit,
    onPlayToggle: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isPlaying: Boolean = false,
    inline: Boolean = false,
    leadingIconName: String = "book-open",
) {
    val content = LocalContentColor.current
    val titleStyle = remember(content) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 13.5.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.sp,
            color = content
        )
    }
    val subtitleStyle = remember(content) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.05.sp,
            // 玻璃附件条上保持 ≥4.5:1 可读性，不再用 60% 低对比小字。
            color = content.copy(alpha = 0.80f)
        )
    }
    val playLabel = if (isPlaying) {
        androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.dock_pause_playback)
    } else {
        androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.dock_resume_playback)
    }
    val openLabel = androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.dock_open_book, title)

    val rowInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxSize()
            .shufangPressable(rowInteraction)
            .clickable(
                interactionSource = rowInteraction,
                indication = null,
                onClickLabel = openLabel,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = openLabel }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MochiLucideIcon(
            name = leadingIconName,
            size = 18.dp,
            tint = content
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = titleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!inline && !subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = subtitleStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(44.dp)
                .shufangPressable(playInteraction)
                .clip(MochiCapsule)
                .clickable(
                    interactionSource = playInteraction,
                    indication = null,
                    onClickLabel = playLabel,
                    role = Role.Button,
                    onClick = onPlayToggle
                )
                .semantics { contentDescription = playLabel },
            contentAlignment = Alignment.Center
        ) {
            MochiLucideIcon(
                name = if (isPlaying) "pause" else "play",
                size = 16.dp,
                tint = content
            )
        }
    }
}
