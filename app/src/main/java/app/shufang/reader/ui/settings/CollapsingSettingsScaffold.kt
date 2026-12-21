@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.animation.pagePushToolbarItem
import app.shufang.reader.ui.components.CollapsingPageLargeTitle
import app.shufang.reader.ui.components.CollapsingPageSmallTitle
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.icons.directionalIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppSpace
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiIconButton

private val SettingsToolbarHeight = 56.dp

/**
 * Settings page frame: the content scrolls under a 56dp toolbar, the large title collapses as
 * it leaves the viewport, and the toolbar fades to the solid cool-gray canvas once collapsed.
 */
@Composable
internal fun CollapsingSettingsScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: (@Composable RowScope.() -> Unit)? = null,
    lazyListState: LazyListState? = null,
    lazyContent: (LazyListScope.() -> Unit)? = null,
    alignToolbarToContent: Boolean = false,
    showBackButton: Boolean = true,
    contentMaxWidth: Dp = 840.dp,
    searchBar: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    var largeTitleHeight by remember { mutableFloatStateOf(0f) }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val toolbarTotalHeight = statusBarTopPadding + SettingsToolbarHeight
    val toolbarBottomPx = with(LocalDensity.current) { toolbarTotalHeight.toPx() }
    val sectionNavigator = remember { SettingsSectionNavigator() }
    val targetSection = LocalSettingsTargetSection.current
    var targetConsumed by rememberSaveable(targetSection) { mutableStateOf(false) }
    LaunchedEffect(targetSection, sectionNavigator) {
        if (targetSection != null && !targetConsumed && lazyListState == null) {
            val offset = snapshotFlow { sectionNavigator.offsets[targetSection] }.filterNotNull().first()
            scrollState.scrollTo((offset - toolbarBottomPx.roundToInt()).coerceAtLeast(0))
            targetConsumed = true
        }
    }

    val collapseProgress = remember(scrollState, lazyListState, toolbarBottomPx) {
        derivedStateOf {
            val scrollOffset = lazyListState?.let {
                if (it.firstVisibleItemIndex == 0) it.firstVisibleItemScrollOffset.toFloat() else largeTitleHeight
            } ?: scrollState.value.toFloat()
            detailTitleCollapseFraction(
                titleTop = toolbarBottomPx - scrollOffset,
                titleHeight = largeTitleHeight,
                viewportTop = toolbarBottomPx
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.PageBg)
        ) {
            val contentModifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = contentMaxWidth)
                .fillMaxWidth()
                .fillMaxHeight()
                .imePadding()
            val heading: @Composable () -> Unit = {
                Spacer(Modifier.height(toolbarTotalHeight))
                CollapsingPageLargeTitle(
                    title = title,
                    progress = { collapseProgress.value },
                    modifier = Modifier
                        .padding(horizontal = SettingsPageMargin, vertical = AppSpace.sm)
                        .onSizeChanged { size -> largeTitleHeight = size.height.toFloat() }
                )
                val topSearchBar = searchBar
                if (topSearchBar != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = SettingsPageMargin, end = SettingsPageMargin, bottom = AppSpace.sm)
                    ) {
                        topSearchBar()
                    }
                }
            }
            if (lazyListState != null && lazyContent != null) {
                LazyColumn(modifier = contentModifier, state = lazyListState) {
                    item(key = "settings-heading", contentType = "heading") { Column { heading() } }
                    lazyContent()
                    item(key = "settings-footer", contentType = "footer") { Spacer(Modifier.height(120.dp)) }
                }
            } else {
                Column(contentModifier.verticalScroll(scrollState)) {
                    Column(Modifier.fillMaxWidth().onGloballyPositioned(sectionNavigator::updateContent)) {
                        heading()
                        CompositionLocalProvider(LocalSettingsSectionNavigator provides sectionNavigator) {
                            content()
                        }
                        Spacer(Modifier.height(120.dp))
                    }
                }
            }
        }

        // Foreground toolbar: always clear; once collapsed it paints the opaque canvas tint.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .then(if (alignToolbarToContent) Modifier.widthIn(max = contentMaxWidth) else Modifier)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = collapseProgress.value }
                    .background(AppColors.ChromeTint)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(SettingsToolbarHeight)
                    .testTag("settings-toolbar")
                    .padding(horizontal = if (alignToolbarToContent) SettingsPageMargin else 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBackButton) {
                    val backLabel = stringResource(R.string.back)
                    MochiIconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .pagePushToolbarItem()
                            .semantics { contentDescription = backLabel },
                        colors = MochiButtonDefaults.barColors(),
                        size = 48.dp
                    ) {
                        ControlIcon(
                            imageVector = directionalIcon(AppIcons.ArrowLeft, AppIcons.ArrowRight),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = AppColors.TextPrimary
                        )
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = AppSpace.sm),
                    contentAlignment = Alignment.Center
                ) {
                    CollapsingPageSmallTitle(title = title, progress = { collapseProgress.value })
                }
                if (actions != null) {
                    Row(
                        modifier = Modifier.pagePushToolbarItem(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpace.sm, Alignment.End),
                        content = actions
                    )
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }
        }
    }
}
