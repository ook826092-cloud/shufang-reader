@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 全屏搜索与列表结果彻底拍平：
// iOS 纯白分组卡 + 0.5dp 左缩进细线 + 68dp 紧凑行，删掉 20dp 圆角 / 112dp 卡片流 / 1dp 描边 / 液态玻璃壳。

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.data.sync.BookDownloadState
import app.shufang.reader.domain.model.Book
import app.shufang.reader.ui.components.LiquidGlassSurface
import app.shufang.reader.ui.components.ios26ChromeGlassBase
import app.shufang.reader.ui.components.ios26ChromeGlassHighlight
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.ui.animation.VisualMotion.spring

/**
 * 书架第二行的只读搜索触发器：通透浅玻璃胶囊（[LiquidGlassSurface] 半透明白 + 顶部高光 +
 * 0.5dp 光学棱边）。mochi 的 MochiSearchBar 玻璃在没有页面背景源时会回落成死灰实底，
 * 这里改用 app 统一 iOS 26 玻璃管线（只读 kyant backdrop，与 mochi LocalMochiBackdrop 无关）；
 * 点一下直接进入全屏搜索（不在原位弹键盘）。
 */
@Composable
internal fun BookshelfSearchLauncher(
    onClick: () -> Unit,
    onBoundsChanged: (Rect) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val searchLabel = stringResource(R.string.library_search_placeholder)
    LiquidGlassSurface(
        shape = CircleShape,
        fallbackColor = ios26ChromeGlassBase(),
        contentScrimColor = ios26ChromeGlassHighlight(),
        forceGlass = true,
        controlEdge = true,
        onClick = onClick,
        pressFeedbackEnabled = true,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
            .semantics { contentDescription = searchLabel },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlIcon(
                imageVector = AppIcons.MagnifyingGlass,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = AppColors.TextSecondary
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = searchLabel,
                color = AppColors.TextSecondary,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun BookshelfSearchOverlay(
    visible: Boolean,
    query: String,
    books: List<Book>,
    tagNamesByBook: Map<String, List<String>>,
    expandedBookId: String?,
    deletingBookIds: Set<String>,
    syncedBookIds: Set<String>,
    downloadStates: Map<String, BookDownloadState>,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onExpandedBookChange: (String?) -> Unit,
    onBookClick: (Book) -> Unit,
    onEditInfo: (Book) -> Unit,
    onBookDetails: (Book) -> Unit,
    onMoveToFolder: (Book) -> Unit,
    onDelete: (Book) -> Unit,
    onFavorite: (Book) -> Unit,
    onCustomCover: (Book) -> Unit,
    onRemoveCustomCover: (Book) -> Unit,
    onTags: (Book) -> Unit,
    onBookmarksNotes: (Book) -> Unit,
    onExportBook: (Book) -> Unit,
    onToggleReadStatus: (Book) -> Unit,
    launcherBounds: Rect,
    onArchive: ((Book) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val eInkMode = LocalEInkMode.current
    val reduceMotion = eInkMode || !LocalMotionEnabled.current
    val isKeyboardVisible = WindowInsets.ime.getBottom(density) > 0
    val backgroundInteraction = remember { MutableInteractionSource() }
    val results = remember(books, query, tagNamesByBook) {
        filterBookshelfSearchResults(books, query, tagNamesByBook)
    }
    val context = LocalContext.current
    val bingUrl = remember(query) {
        app.shufang.reader.shufang.feature.webbookmark.BingSearchHelper.buildSearchUrl(query.trim())
    }

    BackHandler(enabled = visible) {
        keyboardController?.hide()
        onDismiss()
    }
    LaunchedEffect(visible, reduceMotion) {
        if (visible) {
            if (!reduceMotion) kotlinx.coroutines.delay(90)
            runCatching { focusRequester.requestFocus() }
        } else {
            keyboardController?.hide()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) EnterTransition.None else fadeIn(
            androidx.compose.animation.core.tween(160)
        ) + slideInVertically(
            animationSpec = androidx.compose.animation.core.tween(220),
            initialOffsetY = { -it / 8 }
        ),
        exit = if (reduceMotion) ExitTransition.None else fadeOut(
            androidx.compose.animation.core.tween(120)
        ) + slideOutVertically(
            animationSpec = androidx.compose.animation.core.tween(160),
            targetOffsetY = { -it / 12 }
        ),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.PageBg)
                .clickable(
                    indication = null,
                    interactionSource = backgroundInteraction
                ) {
                    if (isKeyboardVisible) keyboardController?.hide() else onDismiss()
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShelfCircleButton(
                        icon = AppIcons.CaretLeft,
                        contentDescription = stringResource(R.string.back),
                        onClick = onDismiss
                    )
                    Spacer(Modifier.width(8.dp))
                    ActiveShelfSearchField(
                        query = query,
                        onQueryChange = {
                            onQueryChange(it)
                            onExpandedBookChange(null)
                        },
                        focusRequester = focusRequester,
                        onSearch = { keyboardController?.hide() },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (query.isNotBlank()) {
                    val resultLabel = stringResource(R.string.library_search_results)
                    Text(
                        text = resultLabel,
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp,
                        modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 8.dp)
                    )
                    if (results.isEmpty() && bingUrl == null) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.search_no_results),
                                color = AppColors.TextSecondary,
                                fontSize = 15.sp
                            )
                        }
                    } else {
                        val listState = rememberLazyListState()
                        val hasBing = bingUrl != null && query.isNotBlank()
                        val total = results.size + (if (hasBing) 1 else 0)
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 128.dp)
                        ) {
                            if (hasBing) {
                                item(key = "shelf_bing_search") {
                                    BingSearchRow(
                                        query = query.trim(),
                                        onClick = {
                                            keyboardController?.hide()
                                            bingUrl?.let { url ->
                                                app.shufang.reader.util.AppBrowser.open(context, url)
                                            }
                                        },
                                        isFirst = true,
                                        isLast = total == 1
                                    )
                                    if (results.isNotEmpty()) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .background(AppColors.CardBg)
                                        ) {
                                            ShelfHairline(startInset = 68.dp)
                                        }
                                    }
                                }
                            }
                            itemsIndexed(results, key = { _, book -> book.id }) { index, book ->
                                val isFirst = index == 0 && !hasBing
                                val isLast = index == results.lastIndex && (if (hasBing) true else true)
                                ShelfBookListRow(
                                    book = book,
                                    isEditing = false,
                                    selected = false,
                                    isDeleting = book.id in deletingBookIds,
                                    isExpanded = expandedBookId == book.id,
                                    isSynced = book.id in syncedBookIds,
                                    downloadState = downloadStates[book.id],
                                    tagNames = tagNamesByBook[book.id].orEmpty(),
                                    onExpandedChange = {
                                        onExpandedBookChange(if (expandedBookId == book.id) null else book.id)
                                    },
                                    onClick = { onBookClick(book) },
                                    isFirst = isFirst,
                                    isLast = isLast,
                                    actions = ShelfRowActions(
                                        onBookDetails = { onExpandedBookChange(null); onBookDetails(book) },
                                        onMoveToFolder = { onExpandedBookChange(null); onMoveToFolder(book) },
                                        onEditInfo = { onExpandedBookChange(null); onEditInfo(book) },
                                        onDelete = { onExpandedBookChange(null); onDelete(book) },
                                        onFavorite = { onFavorite(book) },
                                        onCustomCover = { onExpandedBookChange(null); onCustomCover(book) },
                                        onRemoveCustomCover = { onExpandedBookChange(null); onRemoveCustomCover(book) },
                                        onTags = { onExpandedBookChange(null); onTags(book) },
                                        onBookmarksNotes = { onExpandedBookChange(null); onBookmarksNotes(book) },
                                        onExportBook = { onExpandedBookChange(null); onExportBook(book) },
                                        onToggleReadStatus = { onExpandedBookChange(null); onToggleReadStatus(book) },
                                        onArchive = onArchive?.let { archive -> { onExpandedBookChange(null); archive(book) } }
                                    )
                                )
                                if (isLast) {
                                    Spacer(Modifier.height(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 白色分组卡里的「在必应搜索…」首行。 */
@Composable
private fun BingSearchRow(
    query: String,
    onClick: () -> Unit,
    isFirst: Boolean,
    isLast: Boolean
) {
    val shape = AppRoundedCornerShape(
        topStart = if (isFirst) 16.dp else 0.dp,
        topEnd = if (isFirst) 16.dp else 0.dp,
        bottomStart = if (isLast) 16.dp else 0.dp,
        bottomEnd = if (isLast) 16.dp else 0.dp
    )
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(68.dp)
            .clip(shape)
            .background(AppColors.CardBg, shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(AppColors.Accent.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(
                imageVector = AppIcons.MagnifyingGlass,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = AppColors.Accent
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.shelf_search_bing, query),
                color = AppColors.TextPrimary,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.shelf_search_bing_hint),
                color = AppColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
        ControlIcon(
            imageVector = AppIcons.CaretRight,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = AppColors.TextSecondary.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun ActiveShelfSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = CircleShape
    val animateClear = LocalMotionEnabled.current && !LocalEInkMode.current
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(AppColors.CardBg, shape)
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlIcon(
            imageVector = AppIcons.MagnifyingGlass,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = AppColors.TextSecondary
        )
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
            singleLine = true,
            textStyle = TextStyle(
                color = AppColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.sp
            ),
            cursorBrush = SolidColor(AppColors.Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.library_search_placeholder),
                            color = AppColors.TextSecondary,
                            fontSize = 17.sp,
                            maxLines = 1
                        )
                    }
                    innerTextField()
                }
            }
        )
        val clearDescription = stringResource(R.string.import_search_clear)
        AnimatedVisibility(
            visible = query.isNotEmpty(),
            enter = if (animateClear) fadeIn(androidx.compose.animation.core.tween(100)) +
                scaleIn(spring(dampingRatio = 0.78f, stiffness = 620f)) else EnterTransition.None,
            exit = if (animateClear) fadeOut(androidx.compose.animation.core.tween(90)) +
                scaleOut(androidx.compose.animation.core.tween(100)) else ExitTransition.None
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = { onQueryChange("") }
                    )
                    .semantics { contentDescription = clearDescription },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(AppColors.TextSecondary.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    ControlIcon(
                        imageVector = AppIcons.X,
                        contentDescription = null,
                        modifier = Modifier.size(11.dp),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

/** 供列表模式与搜索共用：按书名 / 作者 / 标签过滤（不区分大小写）。 */
internal fun filterBookshelfSearchResults(
    books: List<Book>,
    query: String,
    tagNamesByBook: Map<String, List<String>>
): List<Book> {
    val normalizedQuery = query.trim()
    if (normalizedQuery.isEmpty()) return emptyList()
    return books.filter { book ->
        book.title.contains(normalizedQuery, ignoreCase = true) ||
            book.author.contains(normalizedQuery, ignoreCase = true) ||
            tagNamesByBook[book.id].orEmpty().any {
                it.contains(normalizedQuery, ignoreCase = true)
            }
    }
}

/**
 * 兼容旧调用方的搜索结果行（Robolectric 测试与隐藏书库仍会引用）：
 * 以纯白分组卡承载 [ShelfBookListRow]，展开时显示可横向滚动的文字动作条。
 */
@Composable
@Suppress("UnusedParameter")
internal fun BookshelfSearchResultItem(
    book: Book,
    tags: List<String>,
    expanded: Boolean,
    isDeleting: Boolean,
    onExpandedChange: () -> Unit,
    onClick: () -> Unit,
    onEditInfo: () -> Unit,
    onDelete: () -> Unit,
    onFavorite: () -> Unit,
    onCustomCover: () -> Unit,
    onRemoveCustomCover: () -> Unit,
    onTags: () -> Unit,
    onBookmarksNotes: () -> Unit,
    modifier: Modifier = Modifier,
    onArchive: (() -> Unit)? = null
) {
    val shape = AppRoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardBg, shape)
    ) {
        ShelfBookListRow(
            book = book,
            isEditing = false,
            selected = false,
            isDeleting = isDeleting,
            isExpanded = false,
            isSynced = false,
            downloadState = null,
            tagNames = tags,
            onExpandedChange = onExpandedChange,
            onClick = onClick,
            onSelectionToggle = {},
            isFirst = true,
            isLast = !expanded,
            actions = ShelfRowActions(
                onEditInfo = onEditInfo,
                onDelete = onDelete,
                onFavorite = onFavorite,
                onCustomCover = onCustomCover,
                onRemoveCustomCover = onRemoveCustomCover,
                onTags = onTags,
                onBookmarksNotes = onBookmarksNotes,
                onArchive = null,
                onToggleReadStatus = null,
                onBookDetails = null,
                onMoveToFolder = null,
                onExportBook = null,
                onToggleHidden = null
            )
        )
        if (expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onArchive != null && !book.isHidden) {
                    val interaction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .background(AppColors.BgGray, CircleShape)
                            .combinedClickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = onArchive
                            )
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ControlIcon(
                            imageVector = AppIcons.Archive,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = AppColors.TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.archive_book),
                            color = AppColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
