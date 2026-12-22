@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "CyclomaticComplexMethod")

package app.shufang.reader.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixArrow
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixCard
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixDivider
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixSmallTitle
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixTheme
import app.shufang.reader.ui.components.ConfigurableBackHandler
import app.shufang.reader.ui.icons.ControlIcon
import androidx.compose.foundation.clickable
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiSearchBar

private val SearchScreenMaxWidth = 680.dp
private val SearchBarHorizontalPadding = 16.dp
private val SearchBarVerticalPadding = 12.dp
private val SearchBarHeight = 44.dp
private val SearchResultsSpacing = 10.dp
private val SearchSectionTitleMargin = PaddingValues(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 4.dp)
private val SearchRowDividerInset = 44.dp

/**
 * 设置页搜索：搜索栏回到顶部（大标题下方，随页面滚动自然收走），
 * 招牌搜索胶囊使用 mochi-compose [MochiSearchBar]；点开后顶部搜索栏 + 结果列表整体避让键盘。
 */
@Composable
internal fun SettingsSearchLayout(
    entries: List<SettingsSearchEntry>,
    modifier: Modifier = Modifier,
    keyboardInsets: WindowInsets = WindowInsets.ime,
    content: @Composable (searchBar: @Composable () -> Unit) -> Unit
) {
    val context = LocalContext.current
    val history = remember(context) { SettingsSearchHistory(context) }
    val index = remember(context, entries) { entries.map { IndexedSetting(context, it) } }
    var recents by remember(history) { mutableStateOf(history.load()) }
    var opened by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var requestKeyboard by remember { mutableStateOf(false) }
    val overviewState = rememberSaveableStateHolder()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val imeBottom = keyboardInsets.getBottom(density)
    val hint = stringResource(R.string.settings_search_hint)
    val colors = ShufangTheme.colors

    fun hideKeyboard() {
        keyboard?.hide()
        focusManager.clearFocus()
    }

    fun closeSearch() {
        hideKeyboard()
        requestKeyboard = false
        opened = false
        query = ""
    }

    ConfigurableBackHandler(enabled = opened) {
        if (imeBottom > 0) hideKeyboard() else closeSearch()
    }

    LaunchedEffect(opened, requestKeyboard) {
        if (opened && requestKeyboard) {
            withFrameNanos { }
            focusManager.clearFocus(force = true)
            // MochiSearchBar 自带聚焦请求器；进入搜索态后第一个可聚焦节点就是它的输入框。
            focusManager.moveFocus(FocusDirection.Next)
            withFrameNanos { }
            keyboard?.show()
            requestKeyboard = false
        }
    }

    ShufangMiuixTheme {
        Box(modifier.fillMaxSize().background(colors.groupedBackground)) {
            if (!opened) {
                overviewState.SaveableStateProvider("settings-overview") {
                    content {
                        SettingsSearchLauncher(
                            hint = hint,
                            onClick = {
                                requestKeyboard = true
                                opened = true
                            }
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.groupedBackground)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                        )
                        .windowInsetsPadding(
                            keyboardInsets.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom)
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .widthIn(max = SearchScreenMaxWidth)
                            .fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = SearchBarHorizontalPadding,
                                    end = SearchBarHorizontalPadding,
                                    top = SearchBarVerticalPadding,
                                    bottom = SearchBarVerticalPadding
                                )
                                .testTag("settings-search-field")
                        ) {
                            MochiSearchBar(
                                query = query,
                                onQueryChange = {
                                    query = it
                                    scope.launch { listState.scrollToItem(0) }
                                },
                                placeholder = hint,
                                onSearch = { hideKeyboard() },
                                onCancel = { closeSearch() },
                                modifier = Modifier.fillMaxWidth(),
                                height = SearchBarHeight
                            )
                        }
                        SettingsSearchResults(
                            query = query,
                            index = index,
                            recentIds = recents,
                            listState = listState,
                            onOpen = { item ->
                                hideKeyboard()
                                item.entry.open { recents = history.record(item.id) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = SearchBarHorizontalPadding)
                        )
                    }
                }
            }
        }
    }
}

/** 只读搜索触发器：真正的 mochi-compose [MochiSearchBar] 外观 + 透明点击层。 */
@Composable
private fun SettingsSearchLauncher(
    hint: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(modifier = modifier.fillMaxWidth().testTag("settings-search-launcher")) {
        MochiSearchBar(
            query = "",
            onQueryChange = {},
            placeholder = hint,
            modifier = Modifier.fillMaxWidth(),
            height = SearchBarHeight
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = hint,
                    onClick = onClick
                )
                .semantics { contentDescription = hint }
        )
    }
}

@Composable
private fun SettingsSearchResults(
    query: String,
    index: List<IndexedSetting>,
    recentIds: List<String>,
    listState: LazyListState,
    onOpen: (IndexedSetting) -> Unit,
    modifier: Modifier = Modifier
) {
    val matches = remember(index, query) { findSettings(index, query) }
    val recent = remember(index, recentIds) {
        val byId = index.associateBy(IndexedSetting::id)
        recentIds.mapNotNull(byId::get)
    }
    val suggestions = remember(index, recent) {
        val recentIdsSet = recent.map { it.id }.toSet()
        suggestedSettings.mapNotNull { title ->
            index.firstOrNull { it.entry.title == title && it.id !in recentIdsSet }
        }
    }
    LazyColumn(
        modifier = modifier.testTag("settings-search-results"),
        state = listState,
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(SearchResultsSpacing)
    ) {
        if (query.isBlank()) {
            if (suggestions.isNotEmpty()) {
                item("suggestions-title") {
                    ShufangMiuixSmallTitle(
                        text = stringResource(R.string.settings_search_suggestions),
                        insideMargin = SearchSectionTitleMargin
                    )
                }
                item("suggestions") { SettingsSearchGroup(suggestions, onOpen) }
            }
            if (recent.isNotEmpty()) {
                item("recents-title") {
                    ShufangMiuixSmallTitle(
                        text = stringResource(R.string.settings_search_recents),
                        insideMargin = SearchSectionTitleMargin
                    )
                }
                item("recents") { SettingsSearchGroup(recent, onOpen) }
            }
        } else if (matches.isEmpty()) {
            item("no-results") {
                ShufangMiuixSmallTitle(
                    text = stringResource(R.string.search_no_results),
                    insideMargin = SearchSectionTitleMargin
                )
            }
        } else {
            item("matches") {
                SettingsSearchGroup(matches, onOpen)
            }
        }
    }
}

@Composable
private fun SettingsSearchGroup(settings: List<IndexedSetting>, onOpen: (IndexedSetting) -> Unit) {
    ShufangMiuixCard(modifier = Modifier.fillMaxWidth()) {
        settings.forEachIndexed { position, item ->
            if (position > 0) ShufangMiuixDivider(startIndent = SearchRowDividerInset)
            ShufangMiuixArrow(
                title = item.title,
                summary = item.path.takeIf { it.isNotEmpty() },
                showChevron = false,
                onClick = { onOpen(item) },
                startAction = {
                    ControlIcon(
                        imageVector = item.entry.icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = ShufangTheme.colors.textSecondary
                    )
                }
            )
        }
    }
}
