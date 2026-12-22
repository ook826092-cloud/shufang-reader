@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod")
package app.shufang.reader.shufang.feature.webbookmark

// Modified by 随身书房 (2026-12-21): M2 Apple HIG 换血 —— 收藏 Tab 对齐参考图 3：
// 统一 MainTabHeader 大标题 + 胶囊分段（全部/喜欢/最近）+ 淡灰搜索胶囊 + 2 列封面卡片墙 +
// 左下 favicon/来源 + 右下心形喜欢；全部文案走 strings.xml 八套语言。

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.feature.pwa.PwaLauncher
import app.shufang.reader.shufang.ui.LocalShufangBrowserState
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixBottomSheet
import app.shufang.reader.shufang.ui.rememberDockContentBottomPadding
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.components.MainTabGlassIconButton
import app.shufang.reader.ui.components.MainTabGlassSearchBar
import app.shufang.reader.ui.components.MainTabHeader
import app.shufang.reader.ui.components.MainTabTitle
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.util.AppBrowser
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiContextMenu
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

private val CardShape = MochiRoundedRectangle(16.dp)

@Composable
fun WebBookmarksScreen(
    modifier: Modifier = Modifier,
    reselectToken: Int = 0,
    viewModel: WebBookmarksViewModel = hiltViewModel()
) {
    val colors = ShufangTheme.colors
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val browser = LocalShufangBrowserState.current
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val addState by viewModel.addState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val clippingIds by viewModel.clippingIds.collectAsStateWithLifecycle()

    val toastState = rememberMochiToastState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(message) {
        val notice = message ?: return@LaunchedEffect
        val arg = notice.arg
        val text = if (arg != null) resources.getString(notice.resId, arg) else resources.getString(notice.resId)
        toastState.show(title = text, durationMillis = 2400)
        viewModel.consumeMessage()
    }

    var query by remember { mutableStateOf("") }
    var segment by remember { mutableStateOf(0) }
    var addSheetVisible by remember { mutableStateOf(false) }
    var linkInput by remember { mutableStateOf("") }
    val gridState = rememberLazyGridState()
    // 2026-12-23：重按底栏「网页」Tab 时顺滑回到顶部（对齐 HomeScreen 的 animateScrollToItem(0)）。
    LaunchedEffect(reselectToken) {
        if (reselectToken > 0) gridState.animateScrollToItem(0)
    }
    val openUrl: (String) -> Unit = { url ->
        if (browser != null) browser.open(url) else AppBrowser.open(context, url)
    }

    Box(modifier.fillMaxSize().background(colors.canvas)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            MainTabHeader(
                eyebrow = null,
                trailing = {
                    MainTabGlassIconButton(
                        icon = AppIcons.Plus,
                        contentDescription = stringResource(R.string.wb_add_link),
                        onClick = { addSheetVisible = true },
                        tint = colors.textPrimary
                    )
                }
            ) {
                MainTabTitle(stringResource(R.string.wb_title), color = colors.textPrimary)
            }
            SegmentedRow(segment = segment, onSelect = { segment = it })
            SearchSection(
                query = query,
                onQueryChange = { query = it },
                onIngest = { url -> viewModel.ingest(url) },
                onOpenUrl = openUrl,
                onClear = { query = "" }
            )
            AddStateCard(
                state = addState,
                onRetry = { url -> if (url != null) viewModel.ingest(url) },
                onDismiss = { viewModel.clearAddState() }
            )
            val visible = remember(bookmarks, favorites, segment) {
                when (segment) {
                    1 -> bookmarks.filter { it.id in favorites }
                    2 -> bookmarks.filter { it.lastOpenedAt != null }.sortedByDescending { it.lastOpenedAt }
                    else -> bookmarks
                }
            }
            if (visible.isEmpty()) {
                EmptyCard()
            } else {
                BookmarkGrid(
                    bookmarks = visible,
                    favorites = favorites,
                    clippingIds = clippingIds,
                    gridState = gridState,
                    onOpen = { bookmark ->
                        viewModel.markOpened(bookmark.id)
                        openUrl(bookmark.url)
                    },
                    onFavorite = viewModel::toggleFavorite,
                    onRefresh = viewModel::refresh,
                    onClip = viewModel::clip,
                    onCopyLink = { url ->
                        clipboard.setText(AnnotatedString(url))
                        scope.launch {
                            toastState.show(
                                title = resources.getString(R.string.web_bookmark_copy_link_success),
                                durationMillis = 2000
                            )
                        }
                    },
                    onDelete = viewModel::delete
                )
            }
        }
        AddLinkSheet(
            show = addSheetVisible,
            linkInput = linkInput,
            onLinkChange = { linkInput = it },
            onDismiss = {
                // 2026-12-23：取消 / 关闭 / 遮罩 / 返回时一并清空输入，下次打开不残留旧链接。
                addSheetVisible = false
                linkInput = ""
            },
            onConfirm = {
                val input = linkInput.trim()
                if (input.isNotEmpty()) {
                    addSheetVisible = false
                    linkInput = ""
                    viewModel.ingest(input)
                }
            },
            onImportPwa = {
                addSheetVisible = false
                linkInput = ""
                runCatching {
                    context.startActivity(PwaLauncher.importIntent(context))
                }.onFailure {
                    scope.launch {
                        toastState.show(
                            title = resources.getString(R.string.wb_import_pwa_failed),
                            durationMillis = 2400
                        )
                    }
                }
            },
            onManagePwa = {
                // 2026-12-23：找回失联的「网页应用（PWA / 图文包）管理页」入口（R6-P0）。
                // 之前全仓只调 importIntent（一进去就弹文件选择器），
                // 已安装的 PWA / 图文包没有固定入口可回。
                addSheetVisible = false
                linkInput = ""
                runCatching {
                    context.startActivity(PwaLauncher.homeIntent(context))
                }.onFailure {
                    scope.launch {
                        toastState.show(
                            title = resources.getString(R.string.wb_manage_pwa_failed),
                            durationMillis = 2400
                        )
                    }
                }
            }
        )
        MochiToastHost(state = toastState)
    }
}

@Composable
private fun SegmentedRow(segment: Int, onSelect: (Int) -> Unit) {
    MochiSegmentedControl(
        selectedIndex = segment,
        onSelect = onSelect,
        items = persistentListOf(
            stringResource(R.string.wb_segment_all),
            stringResource(R.string.wb_segment_favorite),
            stringResource(R.string.wb_segment_recent)
        ),
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp).fillMaxWidth()
    )
}

@Composable
private fun SearchSection(
    query: String,
    onQueryChange: (String) -> Unit,
    onIngest: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onClear: () -> Unit
) {
    val colors = ShufangTheme.colors
    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 6.dp)) {
        MainTabGlassSearchBar(
            query = query,
            onQueryChange = onQueryChange,
            placeholder = stringResource(R.string.wb_search_placeholder),
            onSearch = { raw ->
                val input = raw.trim()
                if (input.isEmpty()) return@MainTabGlassSearchBar
                val url = SharedTextUrlExtractor.extractFirst(input)
                if (url != null) onIngest(url) else BingSearchHelper.buildSearchUrl(input)?.let(onOpenUrl)
            }
        )
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@Column
        val embeddedUrl = SharedTextUrlExtractor.extractFirst(trimmed)
        val bingUrl = BingSearchHelper.buildSearchUrl(trimmed)
        Column(
            Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .clip(CardShape)
                .background(colors.card)
        ) {
            embeddedUrl?.let { url ->
                SearchActionRow(
                    title = stringResource(R.string.wb_fetch_bookmark),
                    subtitle = url,
                    icon = AppIcons.Link,
                    onClick = { onIngest(url); onClear() }
                )
            }
            if (embeddedUrl != null && bingUrl != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 46.dp)
                        .height(0.5.dp)
                        .background(colors.separator)
                )
            }
            bingUrl?.let { url ->
                SearchActionRow(
                    title = stringResource(R.string.wb_search_bing, trimmed),
                    subtitle = stringResource(R.string.wb_open_builtin_browser),
                    icon = AppIcons.MagnifyingGlass,
                    onClick = { onOpenUrl(url) }
                )
            }
        }
    }
}

@Composable
private fun AddStateCard(
    state: WebBookmarkShareUiState,
    onRetry: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    when (state) {
        is WebBookmarkShareUiState.Fetching -> Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .fillMaxWidth()
                .clip(CardShape)
                .background(colors.card)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MochiActivityIndicator()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.wb_fetching), style = textStyles.titleSmall, color = colors.textPrimary)
                Text(state.domain.ifBlank { state.url }, style = textStyles.footnote, color = colors.textSecondary, maxLines = 1)
            }
            MochiButton(onClick = onDismiss, style = MochiButtonStyle.Text, minHeight = 44.dp) {
                Text(stringResource(R.string.cancel), style = textStyles.labelMedium, color = colors.textSecondary)
            }
        }
        is WebBookmarkShareUiState.Failed -> Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .fillMaxWidth()
                .clip(CardShape)
                .background(colors.card)
                .padding(16.dp)
        ) {
            Text(stringResource(R.string.wb_fetch_failed), style = textStyles.titleSmall, color = colors.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text(state.message, style = textStyles.footnote, color = colors.textSecondary)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.url?.let { failedUrl ->
                    MochiButton(
                        onClick = { onRetry(failedUrl) },
                        style = MochiButtonStyle.Tonal,
                        minHeight = 44.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) { Text(stringResource(R.string.retry), style = textStyles.labelMedium, color = colors.textPrimary) }
                }
                MochiButton(onClick = onDismiss, style = MochiButtonStyle.Text, minHeight = 44.dp) {
                    Text(stringResource(R.string.close), style = textStyles.labelMedium, color = colors.textSecondary)
                }
            }
        }
        else -> Unit
    }
}

@Composable
private fun EmptyCard() {
    val colors = ShufangTheme.colors
    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .fillMaxWidth()
            .clip(CardShape)
            .background(colors.card)
            .padding(vertical = 36.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MochiEmptyState(
            title = stringResource(R.string.wb_empty_title),
            message = stringResource(R.string.wb_empty_message),
            icon = {
                ControlIcon(
                    imageVector = AppIcons.Bookmark.regular,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = colors.textSecondary
                )
            }
        )
    }
}

@Composable
private fun BookmarkGrid(
    bookmarks: List<WebBookmarkEntity>,
    favorites: Set<Long>,
    clippingIds: Set<Long>,
    gridState: LazyGridState,
    onOpen: (WebBookmarkEntity) -> Unit,
    onFavorite: (Long) -> Unit,
    onRefresh: (Long) -> Unit,
    onClip: (WebBookmarkEntity) -> Unit,
    onCopyLink: (String) -> Unit,
    onDelete: (Long) -> Unit
) {
    val context = LocalContext.current
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val bottomContentPadding = rememberDockContentBottomPadding()
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 2.dp, bottom = bottomContentPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(bookmarks, key = { it.id }) { bookmark ->
            val isClipping = bookmark.id in clippingIds
            Column {
                MochiContextMenu(
                    items = listOf(
                        MochiItem(stringResource(R.string.wb_menu_refresh)),
                        MochiItem(if (isClipping) stringResource(R.string.wb_menu_clipping) else stringResource(R.string.wb_menu_clip)),
                        MochiItem(stringResource(R.string.web_bookmark_copy_link)),
                        MochiItem(stringResource(R.string.wb_menu_open_browser)),
                        MochiItem(stringResource(R.string.delete), destructive = true)
                    ),
                    onItemClick = { index ->
                        when (index) {
                            0 -> onRefresh(bookmark.id)
                            1 -> onClip(bookmark)
                            2 -> onCopyLink(bookmark.url)
                            3 -> AppBrowser.openExternally(context, bookmark.url)
                            4 -> onDelete(bookmark.id)
                        }
                    }
                ) {
                    WebBookmarkCard(
                        bookmark = bookmark,
                        favorite = bookmark.id in favorites,
                        onFavoriteToggle = { onFavorite(bookmark.id) },
                        onClick = onOpen
                    )
                }
                if (!bookmark.fetchError.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.wb_refresh_failed, bookmark.fetchError),
                        style = textStyles.footnote,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddLinkSheet(
    show: Boolean,
    linkInput: String,
    onLinkChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onImportPwa: () -> Unit,
    onManagePwa: () -> Unit
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    // 本地影子开关：关闭时先播收起动画，动画结束（onDismissFinished）再通知外层卸载，避免瞬间闪没。
    var sheetShown by remember { mutableStateOf(true) }
    var linkFormVisible by remember { mutableStateOf(true) }
    LaunchedEffect(show) {
        if (show) {
            sheetShown = true
            linkFormVisible = true
        }
    }
    // 紧凑自适应高度半弹层（miuix OverlayBottomSheet）：内容多高就占多高，弹键盘时整张卡片随 imePadding
    // 抬到键盘上方；不再用整屏 Large MochiSheet 叠第二层 imePadding（会把正文视口压成 0 高变纯白空白）。
    ShufangMiuixBottomSheet(
        show = show && sheetShown,
        onDismissRequest = { sheetShown = false },
        onDismissFinished = onDismiss,
        title = stringResource(R.string.wb_add_sheet_title),
        startAction = {
            // 走本地影子开关先播收起动画，动画结束（onDismissFinished → onDismiss）再清空输入并卸载。
            MochiBarIconButton(onClick = { sheetShown = false }) {
                ControlIcon(AppIcons.X, stringResource(R.string.close), Modifier.size(20.dp), colors.textPrimary)
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 干净分组白卡：添加网页链接 / 导入网页应用（PWA / HTML）并排，0.5dp 细线分隔。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CardShape)
                    .background(colors.card)
            ) {
                WebAddEntryRow(
                    icon = AppIcons.Link,
                    title = stringResource(R.string.wb_add_link_entry),
                    subtitle = stringResource(R.string.wb_add_link_entry_subtitle),
                    onClick = { linkFormVisible = !linkFormVisible }
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 64.dp)
                        .height(0.5.dp)
                        .background(colors.separator)
                )
                WebAddEntryRow(
                    icon = AppIcons.Globe,
                    title = stringResource(R.string.wb_add_pwa_entry),
                    subtitle = stringResource(R.string.wb_add_pwa_entry_subtitle),
                    onClick = {
                        sheetShown = false
                        onImportPwa()
                    }
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 64.dp)
                        .height(0.5.dp)
                        .background(colors.separator)
                )
                WebAddEntryRow(
                    icon = AppIcons.SquaresFour,
                    title = stringResource(R.string.wb_manage_pwa_entry),
                    subtitle = stringResource(R.string.wb_manage_pwa_entry_subtitle),
                    onClick = {
                        sheetShown = false
                        onManagePwa()
                    }
                )
            }
            if (linkFormVisible) {
                Text(
                    text = stringResource(R.string.wb_add_sheet_message),
                    style = textStyles.subhead,
                    color = colors.textSecondary
                )
                MochiTextField(
                    value = linkInput,
                    onValueChange = onLinkChange,
                    placeholder = "https://example.com/article",
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (linkInput.isNotBlank()) onConfirm() }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                MochiButton(
                    onClick = onConfirm,
                    enabled = linkInput.isNotBlank(),
                    style = MochiButtonStyle.Filled,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 50.dp
                ) {
                    Text(stringResource(R.string.wb_add_sheet_confirm), style = textStyles.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun WebAddEntryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .shelfPress(interaction, pressedScale = 0.97f, label = "webAddEntryRow")
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(MochiRoundedRectangle(11.dp))
                .background(colors.groupedBackground),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(19.dp),
                tint = ShufangTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = textStyles.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = textStyles.footnote,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        ControlIcon(
            imageVector = AppIcons.CaretRight,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = colors.textSecondary
        )
    }
}

@Composable
private fun SearchActionRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .lumiRowClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlIcon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = ShufangTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = textStyles.bodyMedium.copy(fontWeight = FontWeight.Medium), color = colors.textPrimary, maxLines = 1)
            Text(subtitle, style = textStyles.footnote, color = colors.textSecondary, maxLines = 1)
        }
    }
}
