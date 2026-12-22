@file:Suppress("FunctionNaming")

package app.shufang.reader.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.*

/**
 * One header geometry for every main tab (Home, Library, Statistics), so their large titles sit
 * at exactly the same height: status bar + 12dp, a fixed-height eyebrow slot (Health-style date
 * or summary line, may be empty), then the title row. Title top lands at status bar + 32dp at the
 * default font scale, matching the former Home header.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun MainTabHeader(
    eyebrow: String?,
    modifier: Modifier = Modifier,
    includeStatusBar: Boolean = true,
    horizontalPadding: androidx.compose.ui.unit.Dp = AppSpace.lg,
    trailing: @Composable RowScope.() -> Unit = {},
    title: @Composable RowScope.() -> Unit
) {
    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    // Full line box of the Footnote style (ascent + descent), so descenders are never clipped.
    val eyebrowHeight = with(LocalDensity.current) { AppType.Footnote.toDp() } * 1.55f
    Column(modifier.fillMaxWidth().padding(horizontal = horizontalPadding)) {
        Spacer(Modifier.height((if (includeStatusBar) statusTop else 0.dp) + 12.dp))
        Box(Modifier.fillMaxWidth().height(eyebrowHeight), Alignment.CenterStart) {
            if (!eyebrow.isNullOrBlank()) Text(eyebrow, color = AppColors.TextSecondary, fontSize = AppType.Footnote,
                fontWeight = FontWeight.SemiBold, letterSpacing = .02.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.wrapContentHeight(Alignment.CenterVertically, unbounded = true))
        }
        Spacer(Modifier.height((20.dp - eyebrowHeight).coerceAtLeast(0.dp)))
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = title)
            trailing()
        }
    }
}

/** The large title text shared by all main tabs. */
@Composable
internal fun MainTabTitle(text: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = AppColors.TextPrimary) {
    val expressive = LocalUseMaterial3Theme.current
    Text(
        text = text,
        modifier = modifier,
        fontSize = if (expressive) AppType.Huge else AppType.Display,
        fontWeight = if (expressive) FontWeight.ExtraBold else FontWeight.Bold,
        // M2-A：主标题统一系统无衬线，不再用楷体。
        fontFamily = SansSerif,
        // 中文大标题不做负字距挤压（Apple HIG：CJK 字距归零）。
        letterSpacing = 0.sp,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * 主 Tab 顶栏统一的 44dp 通透冷灰浅玻璃圆钮（与书架 #108 同款管线）：[LiquidGlassSurface]
 * 冷灰半透明底 + 顶部高光渐变 + 0.5dp 光学棱边，替代 mochi 玻璃在无页面背景源时回落的死灰实底。
 * 只读 kyant backdrop，不触碰 MochiMenuAnchorContent 无环守卫。
 */
@Composable
internal fun MainTabGlassButtonSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    LiquidGlassSurface(
        shape = CircleShape,
        fallbackColor = ios26ChromeGlassBase(),
        contentScrimColor = ios26ChromeGlassHighlight(),
        forceGlass = true,
        controlEdge = true,
        enabled = enabled,
        onClick = onClick,
        pressFeedbackEnabled = true,
        modifier = modifier.size(44.dp),
        contentAlignment = contentAlignment,
        content = content
    )
}

/** 主 Tab 顶栏 44dp 玻璃图标圆钮：见 [MainTabGlassButtonSurface]。 */
@Composable
internal fun MainTabGlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = AppColors.TextPrimary,
    iconSize: Dp = 20.dp
) {
    MainTabGlassButtonSurface(onClick = onClick, modifier = modifier, enabled = enabled) {
        ControlIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = if (enabled) tint else tint.copy(alpha = 0.35f)
        )
    }
}

/**
 * 主 Tab 顶栏通透冷灰浅玻璃搜索栏：与书架搜索胶囊同款冷灰半透明底 + 顶部高光 + 0.5dp 棱边，
 * 内部 BasicTextField 负责真实输入、搜索键与一键清除。
 */
@Composable
internal fun MainTabGlassSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (String) -> Unit = {}
) {
    val requester = remember { FocusRequester() }
    val currentQuery by rememberUpdatedState(query)
    val currentOnSearch by rememberUpdatedState(onSearch)
    LiquidGlassSurface(
        shape = CircleShape,
        fallbackColor = ios26ChromeGlassBase(),
        contentScrimColor = ios26ChromeGlassHighlight(),
        forceGlass = true,
        controlEdge = true,
        modifier = modifier.fillMaxWidth().height(44.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlIcon(
                imageVector = AppIcons.MagnifyingGlass,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = AppColors.TextSecondary
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .pointerInput(Unit) { detectTapGestures { requester.requestFocus() } },
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Body,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = AppType.Body),
                    cursorBrush = SolidColor(AppColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { currentOnSearch(currentQuery) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(requester)
                )
            }
            if (query.isNotEmpty()) {
                MainTabGlassSearchClearButton(onClick = { onQueryChange("") })
            }
        }
    }
}

@Composable
private fun MainTabGlassSearchClearButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val clearLabel = stringResource(R.string.clear)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = clearLabel },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = AppIcons.X,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = AppColors.TextSecondary
        )
    }
}
