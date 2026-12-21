package app.shufang.reader.shufang.feature.webbookmark

// Modified by 随身书房 (2026-12-21): M2-A —— 一级 Tab「收藏」：OG 卡片墙 + 必应轻搜 + 一键剪藏。
// 视觉：冷灰白 #F2F2F7 画布 + #FFFFFF 卡片 + 系统无衬线大字标题 + mochi-compose 组件。

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.ui.LocalShufangBrowserState
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.util.AppBrowser
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiContextMenu
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.theme.MochiTheme

private val CardShape = RoundedCornerShape(20.dp)

@Composable
fun WebBookmarksScreen(
    modifier: Modifier = Modifier,
    viewModel: WebBookmarksViewModel = hiltViewModel()
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val context = LocalContext.current
    val browser = LocalShufangBrowserState.current
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val addState by viewModel.addState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val clippingIds by viewModel.clippingIds.collectAsStateWithLifecycle()

    val toastState = rememberMochiToastState()
    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        toastState.show(title = text, durationMillis = 2400)
        viewModel.consumeMessage()
    }

    var query by remember { mutableStateOf("") }
    var addSheetVisible by remember { mutableStateOf(false) }
    var linkInput by remember { mutableStateOf("") }
    val addSheetState = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Large))
    LaunchedEffect(addSheetVisible) {
        if (addSheetVisible) addSheetState.show() else addSheetState.hide()
    }

    val openUrl: (String) -> Unit = { url ->
        if (browser != null) browser.open(url) else AppBrowser.open(context, url)
    }

    Box(
        modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Column(
                    Modifier
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 18.dp, bottom = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "收藏",
                                style = textStyles.headlineLarge.copy(
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "网页收藏 · 必应轻搜 · 离线剪藏",
                                style = textStyles.footnote,
                                color = colors.textSecondary
                            )
                        }
                        MochiButton(
                            onClick = { addSheetVisible = true },
                            style = MochiButtonStyle.Tonal,
                            minHeight = 44.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            ControlIcon(
                                imageVector = AppIcons.Plus,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = colors.textPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("添加链接", style = textStyles.labelLarge, color = colors.textPrimary)
                        }
                    }
                }
            }

            item(key = "search") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MochiSearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = "粘贴链接收藏，或输入关键词搜必应",
                        onSearch = { raw ->
                            val input = raw.trim()
                            if (input.isEmpty()) return@MochiSearchBar
                            val url = SharedTextUrlExtractor.extractFirst(input)
                            if (url != null) {
                                viewModel.ingest(url)
                            } else {
                                BingSearchHelper.buildSearchUrl(input)?.let(openUrl)
                            }
                        }
                    )
                    val trimmed = query.trim()
                    if (trimmed.isNotEmpty()) {
                        val embeddedUrl = SharedTextUrlExtractor.extractFirst(trimmed)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CardShape)
                                .background(colors.card)
                        ) {
                            if (embeddedUrl != null) {
                                SearchActionRow(
                                    title = "抓取网页收藏",
                                    subtitle = embeddedUrl,
                                    icon = AppIcons.Link,
                                    onClick = {
                                        viewModel.ingest(embeddedUrl)
                                        query = ""
                                    }
                                )
                            }
                            val bingUrl = BingSearchHelper.buildSearchUrl(trimmed)
                            if (bingUrl != null) {
                                SearchActionRow(
                                    title = "在必应搜索「$trimmed」",
                                    subtitle = "使用内置浏览器打开 Bing",
                                    icon = AppIcons.MagnifyingGlass,
                                    onClick = { openUrl(bingUrl) }
                                )
                            }
                        }
                    }
                }
            }

            when (val state = addState) {
                is WebBookmarkShareUiState.Fetching -> item(key = "fetching") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CardShape)
                            .background(colors.card)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MochiActivityIndicator()
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("正在抓取网页卡片…", style = textStyles.titleSmall, color = colors.textPrimary)
                            Text(
                                state.domain.ifBlank { state.url },
                                style = textStyles.footnote,
                                color = colors.textSecondary,
                                maxLines = 1
                            )
                        }
                        MochiButton(
                            onClick = { viewModel.clearAddState() },
                            style = MochiButtonStyle.Text,
                            minHeight = 36.dp
                        ) {
                            Text("取消", style = textStyles.labelMedium, color = colors.textSecondary)
                        }
                    }
                }
                is WebBookmarkShareUiState.Failed -> item(key = "add_failed") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CardShape)
                            .background(colors.card)
                            .padding(16.dp)
                    ) {
                        Text("无法生成收藏卡片", style = textStyles.titleSmall, color = colors.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(state.message, style = textStyles.footnote, color = colors.textSecondary)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.url?.let { failedUrl ->
                                MochiButton(
                                    onClick = { viewModel.ingest(failedUrl) },
                                    style = MochiButtonStyle.Tonal,
                                    minHeight = 38.dp,
                                    contentPadding = PaddingValues(horizontal = 14.dp)
                                ) {
                                    Text("重试", style = textStyles.labelMedium, color = colors.textPrimary)
                                }
                            }
                            MochiButton(
                                onClick = { viewModel.clearAddState() },
                                style = MochiButtonStyle.Text,
                                minHeight = 38.dp
                            ) {
                                Text("关闭", style = textStyles.labelMedium, color = colors.textSecondary)
                            }
                        }
                    }
                }
                else -> Unit
            }

            if (bookmarks.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CardShape)
                            .background(colors.card)
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        MochiEmptyState(
                            title = "还没有网页收藏",
                            message = "点右上角「添加链接」粘贴网址，或在任意 App 里分享链接给随身书房。",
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
            } else {
                items(bookmarks, key = { it.id }) { bookmark ->
                    val isClipping = bookmark.id in clippingIds
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MochiContextMenu(
                            items = listOf(
                                MochiItem("重新抓取"),
                                MochiItem(if (isClipping) "正在剪藏…" else "存为离线文章"),
                                MochiItem("在默认浏览器中打开"),
                                MochiItem("删除", destructive = true)
                            ),
                            onItemClick = { index ->
                                when (index) {
                                    0 -> viewModel.refresh(bookmark.id)
                                    1 -> viewModel.clip(bookmark)
                                    2 -> AppBrowser.openExternally(context, bookmark.url)
                                    3 -> viewModel.delete(bookmark.id)
                                }
                            }
                        ) {
                            WebBookmarkCard(
                                bookmark = bookmark,
                                onClick = { model ->
                                    viewModel.markOpened(bookmark.id)
                                    openUrl(model.url)
                                }
                            )
                        }
                        if (!bookmark.fetchError.isNullOrBlank()) {
                            Text(
                                text = "上次刷新失败：${bookmark.fetchError}",
                                style = textStyles.footnote,
                                color = ShufangTheme.colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }

            item(key = "bottom_inset") {
                Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars).height(8.dp))
            }
        }

        if (addSheetVisible) {
            MochiSheet(
                state = addSheetState,
                onDismiss = { addSheetVisible = false }
            ) {
                MochiSheetHeader(
                    title = "添加网页收藏",
                    navigationIcon = {
                        MochiBarIconButton(onClick = { addSheetVisible = false }) {
                            ControlIcon(
                                imageVector = AppIcons.X,
                                contentDescription = "关闭",
                                modifier = Modifier.size(20.dp),
                                tint = colors.textPrimary
                            )
                        }
                    }
                )
                MochiSheetContent {
                    Text(
                        text = "粘贴一个网页链接，随身书房会抓取标题、摘要和封面，生成收藏卡片。",
                        style = textStyles.subhead,
                        color = colors.textSecondary
                    )
                    MochiTextField(
                        value = linkInput,
                        onValueChange = { linkInput = it },
                        placeholder = "https://example.com/article",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    MochiButton(
                        onClick = {
                            val input = linkInput.trim()
                            if (input.isNotEmpty()) {
                                addSheetVisible = false
                                linkInput = ""
                                viewModel.ingest(input)
                            }
                        },
                        enabled = linkInput.isNotBlank(),
                        style = MochiButtonStyle.Filled,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 48.dp
                    ) {
                        Text("抓取收藏卡片", style = textStyles.labelLarge)
                    }
                }
            }
        }

        MochiToastHost(state = toastState)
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
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = ShufangTheme.colorScheme.primary
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = textStyles.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = textStyles.footnote,
                color = colors.textSecondary,
                maxLines = 1
            )
        }
    }
}
