@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.components.ConfigurableBackHandler
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalMotionEnabled
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.MochiMotionTokens

private val SearchPillHeight = 52.dp
private val SearchPillMargin = AppSpace.sm
private val SearchWidth = 680.dp
private val SearchPillShape: androidx.compose.ui.graphics.Shape
    @Composable get() = AppRoundedCornerShape(26.dp)

@Composable
internal fun SettingsSearchLayout(
    entries: List<SettingsSearchEntry>,
    modifier: Modifier = Modifier,
    keyboardInsets: WindowInsets = WindowInsets.ime,
    overview: @Composable () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val history = remember(context) { SettingsSearchHistory(context) }
    val index = remember(context, configuration, entries) { entries.map { IndexedSetting(context, it) } }
    var recents by remember(history) { mutableStateOf(history.load()) }
    var opened by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var requestKeyboard by remember { mutableStateOf(false) }
    val transition = remember { Animatable(if (opened) 1f else 0f) }
    val overviewState = rememberSaveableStateHolder()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val animate = LocalMotionEnabled.current
    val imeBottom = keyboardInsets.getBottom(LocalDensity.current)
    val bottomInsets = keyboardInsets.only(WindowInsetsSides.Bottom)

    fun hideKeyboard() {
        keyboard?.hide()
        focusManager.clearFocus()
    }

    fun closeSearch() {
        hideKeyboard()
        requestKeyboard = false
        opened = false
    }

    ConfigurableBackHandler(enabled = opened) {
        if (imeBottom > 0) hideKeyboard() else closeSearch()
    }
    LaunchedEffect(opened, animate) {
        val target = if (opened) 1f else 0f
        if (animate) {
            transition.animateTo(target, MochiMotionTokens.Page)
        } else {
            transition.snapTo(target)
        }
        if (!opened) {
            query = ""
            listState.scrollToItem(0)
        }
    }
    LaunchedEffect(opened, requestKeyboard) {
        if (opened && requestKeyboard) {
            focusRequester.requestFocus()
            withFrameNanos { }
            keyboard?.show()
            requestKeyboard = false
        }
    }

    Box(modifier.fillMaxSize().background(AppColors.WindowBg)) {
        val showSearch = opened || transition.isRunning || transition.value > 0f
        val insetDock = Modifier.navigationBarsPadding().windowInsetsPadding(bottomInsets)
        // 给底部悬浮搜索胶囊预留独立高度：列表滚动视口在胶囊上方截止，
        // 卡片绝不从胶囊下面穿过（修复真机「搜索设置」叠压 OPDS 卡片下沿）。
        val bottomDockSpace = SearchPillHeight + SearchPillMargin + AppSpace.sm

        if (!opened || transition.value < 1f) {
            overviewState.SaveableStateProvider("settings-overview") {
                Box(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                        .padding(bottom = bottomDockSpace)
                        .then(if (opened) Modifier.semantics { hideFromAccessibility() } else Modifier)
                        .graphicsLayer { alpha = 1f - transition.value }
                ) {
                    overview()
                }
            }
        }

        if (showSearch) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = transition.value }
                    .background(AppColors.PageBg)
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                    .then(insetDock)
                    .padding(top = AppSpace.lg, bottom = SearchPillHeight + SearchPillMargin + AppSpace.sm)
            ) {
                SettingsSearchResults(
                    query = query,
                    index = index,
                    recentIds = recents,
                    listState = listState,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .widthIn(max = SearchWidth)
                        .fillMaxWidth(),
                    onOpen = { item ->
                        hideKeyboard()
                        item.entry.open { recents = history.record(item.id) }
                    }
                )
            }
        }

        SettingsSearchPill(
            expanded = opened,
            query = query,
            focusRequester = focusRequester,
            onQueryChange = {
                query = it
                scope.launch { listState.scrollToItem(0) }
            },
            onSearch = { hideKeyboard() },
            onDismiss = { closeSearch() },
            onOpen = {
                requestKeyboard = true
                opened = true
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .then(insetDock)
                .padding(start = SettingsPageMargin, end = SettingsPageMargin, bottom = SearchPillMargin)
                .widthIn(max = SearchWidth)
                .fillMaxWidth()
        )
    }
}

@Composable
private fun SettingsSearchPill(
    expanded: Boolean,
    query: String,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hint = stringResource(R.string.settings_search_hint)
    Box(
        modifier = modifier
            .clip(SearchPillShape)
            .background(AppColors.CardBg)
            .border(0.5.dp, AppColors.Divider, SearchPillShape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(SearchPillHeight)
                .then(
                    if (expanded) {
                        Modifier.testTag("settings-search-field")
                    } else {
                        Modifier
                            .testTag("settings-search-launcher")
                            .lumiRowClickable(role = Role.Button, onClick = onOpen)
                    }
                )
                .padding(start = AppSpace.md, end = if (expanded) AppSpace.xs else AppSpace.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlIcon(
                AppIcons.MagnifyingGlass,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = AppColors.TextSecondary
            )
            Spacer(Modifier.width(AppSpace.sm))
            if (expanded) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .semantics { contentDescription = hint }
                        .testTag("settings-search-input"),
                    singleLine = true,
                    textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = AppType.Body),
                    cursorBrush = SolidColor(AppColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    decorationBox = { field ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) SearchHintText(hint)
                            field()
                        }
                    }
                )
                val actionLabel = stringResource(if (query.isEmpty()) R.string.close else R.string.clear)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .lumiRowClickable(onClick = if (query.isEmpty()) onDismiss else ({ onQueryChange("") })),
                    contentAlignment = Alignment.Center
                ) {
                    ControlIcon(
                        AppIcons.X,
                        contentDescription = actionLabel,
                        modifier = Modifier.size(20.dp),
                        tint = AppColors.TextSecondary
                    )
                }
            } else {
                SearchHintText(hint)
            }
        }
    }
}

@Composable
private fun SearchHintText(hint: String) {
    Text(
        hint,
        color = AppColors.TextSecondary,
        fontSize = AppType.Body,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun SearchSectionTitle(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = SettingsPageMargin + SettingsRowHorizontalPadding,
                end = SettingsPageMargin + SettingsRowHorizontalPadding,
                top = AppSpace.sm,
                bottom = AppSpace.xs
            ),
        fontSize = AppType.Footnote,
        fontWeight = FontWeight.Medium,
        color = AppColors.TextSecondary
    )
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
        contentPadding = PaddingValues(bottom = AppSpace.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpace.xs)
    ) {
        if (query.isBlank()) {
            if (suggestions.isNotEmpty()) {
                item("suggestions-title") { SearchSectionTitle(stringResource(R.string.settings_search_suggestions)) }
                item("suggestions") { SettingsSearchGroup(suggestions, onOpen) }
            }
            if (recent.isNotEmpty()) {
                item("recents-title") { SearchSectionTitle(stringResource(R.string.settings_search_recents)) }
                item("recents") { SettingsSearchGroup(recent, onOpen) }
            }
        } else if (matches.isEmpty()) {
            item("no-results") { SearchSectionTitle(stringResource(R.string.search_no_results)) }
        } else {
            item("matches") {
                SettingsSearchGroup(matches, onOpen)
            }
        }
    }
}

@Composable
private fun SettingsSearchGroup(settings: List<IndexedSetting>, onOpen: (IndexedSetting) -> Unit) {
    DetailCard {
        settings.forEachIndexed { position, item ->
            if (position > 0) SettingsDivider(inset = SettingsDividerInset.Tile)
            SettingsRow(
                title = item.title,
                subtitle = item.path.takeIf { it.isNotEmpty() },
                icon = item.entry.icon,
                iconTileColor = item.entry.color,
                showChevron = false,
                onClick = { onOpen(item) }
            )
        }
    }
}
