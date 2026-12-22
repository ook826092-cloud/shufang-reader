@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 全书批注流：
// 纯白分组卡、MochiSegmentedControl、44dp 圆钮、AppMochiToastHost，去掉 LiquidGlass 外壳。

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.Bookmark
import app.shufang.reader.domain.model.Note
import app.shufang.reader.ui.animation.ShufangMotion
import app.shufang.reader.ui.components.AnnotationListFilters
import app.shufang.reader.ui.components.AnnotationTagSheet
import app.shufang.reader.ui.components.AppMochiToastHost
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.ConfigurableBackHandler
import app.shufang.reader.ui.excerpt.ExcerptLauncher
import app.shufang.reader.ui.excerpt.ExcerptRequest
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.reader.NoteInputSheet
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarIconButton
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun AnnotationFeedScreen(
    onNavigateBack: () -> Unit,
    viewModel: AnnotationFeedViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val displayEnvironment = rememberAnnotationFeedDisplayEnvironment()
    LaunchedEffect(displayEnvironment) { viewModel.setDisplayEnvironment(displayEnvironment) }
    app.shufang.reader.ui.components.ReconcileAnnotationTagDraft(listOfNotNull(uiState.selectedTag)) {
        viewModel.setTag(it.firstOrNull())
    }
    val resources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val excerptDark = app.shufang.reader.ui.theme.LocalIsDarkTheme.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchText by rememberSaveable { mutableStateOf("") }
    var editingNoteTags by remember { mutableStateOf<Note?>(null) }
    var editingBookmarkTags by remember { mutableStateOf<Bookmark?>(null) }
    var editingBookmarkRemark by remember { mutableStateOf<Bookmark?>(null) }
    var bookmarkRemarkText by remember { mutableStateOf("") }
    var bookmarkRemarkTags by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(Unit) { if (searchOpen) viewModel.setSearchText(searchText) }
    val openSearch: () -> Unit = {
        searchText = ""
        searchOpen = true
    }
    val closeSearch: () -> Unit = {
        focusManager.clearFocus()
        searchOpen = false
        viewModel.setSearchText("")
    }
    ConfigurableBackHandler(enabled = searchOpen) { closeSearch() }

    val shareEntry: (AnnotationFeedEntry) -> Unit = { entry ->
        scope.launch {
            runCatching {
                val request = when (entry) {
                    is AnnotationFeedEntry.NoteEntry -> ExcerptRequest.fromNote(
                        entry.book, entry.note,
                        resources.getString(R.string.chapter_number, entry.note.chapterIndex + 1)
                    )
                    is AnnotationFeedEntry.BookmarkEntry -> ExcerptRequest.fromBookmark(
                        entry.book, entry.bookmark,
                        resources.getString(R.string.chapter_number, entry.bookmark.chapterIndex + 1)
                    )
                }
                ExcerptLauncher.open(
                    context,
                    viewModel.excerptTheme(entry.book.id, request, excerptDark)
                )
            }.onFailure { AppToastBus.show(resources.getString(R.string.excerpt_failed)) }
        }
    }
    val tabs = listOf(
        stringResource(R.string.annotation_feed_tab_all),
        stringResource(R.string.tab_highlights),
        stringResource(R.string.tab_underline),
        stringResource(R.string.tab_notes),
        stringResource(R.string.tab_bookmarks)
    )

    Box(Modifier.fillMaxSize().background(AppColors.PageBg)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            ShelfPageHeader(
                title = stringResource(R.string.annotation_feed_title),
                onBack = onNavigateBack,
                actions = {
                    MochiBarIconButton(
                        onClick = { if (searchOpen) closeSearch() else openSearch() },
                        modifier = Modifier.size(44.dp).semantics(mergeDescendants = true) {}
                    ) {
                        ControlIcon(
                            AppIcons.MagnifyingGlass,
                            stringResource(R.string.search),
                            modifier = Modifier.size(19.dp),
                            tint = AppColors.TextPrimary
                        )
                    }
                    app.shufang.reader.edition.EditionAnnotationFeedExportButton(
                        entries = uiState.entries,
                        enabled = !uiState.isLoading && uiState.entries.isNotEmpty()
                    )
                    app.shufang.reader.edition.EditionTagManagementButton(
                        app.shufang.reader.domain.model.TagTypes.ANNOTATION,
                        toolbar = true
                    )
                }
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                AnnotationFeedSearchField(
                    open = searchOpen,
                    text = searchText,
                    onTextChange = { searchText = it; viewModel.setSearchText(it) },
                    onClose = closeSearch,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                )
                MochiSegmentedTabBar(
                    selectedTab = uiState.type.ordinal,
                    tabs = tabs,
                    onTabSelected = { viewModel.setType(AnnotationFeedType.entries[it]) }
                )
                Spacer(Modifier.height(8.dp))
                AnnotationListFilters(
                    tags = uiState.tags,
                    selectedTag = uiState.selectedTag,
                    onTagSelected = viewModel::setTag,
                    colors = uiState.colors,
                    selectedColor = uiState.selectedColor,
                    onColorSelected = viewModel::setColor,
                    selectedLine = uiState.selectedLine,
                    onLineSelected = viewModel::setLine,
                    showLines = uiState.type == AnnotationFeedType.UNDERLINES,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
            }
            AnnotationFeedList(
                uiState = uiState,
                listState = listState,
                modifier = Modifier.fillMaxSize(),
                onShare = shareEntry,
                onEditNoteTags = { editingNoteTags = it },
                onEditBookmarkTags = { editingBookmarkTags = it },
                onEditBookmarkRemark = { bookmark ->
                    editingBookmarkRemark = bookmark
                    bookmarkRemarkText = bookmark.remark
                    bookmarkRemarkTags = bookmark.tags
                },
                onDeleteNote = viewModel::deleteNote,
                onDeleteBookmark = viewModel::deleteBookmark,
                onToggleRuleHighlights = { viewModel.setIncludeRuleHighlights(!uiState.includeRuleHighlights) }
            )
        }
        NoteInputSheet(
            visible = editingBookmarkRemark != null,
            glassBackdrop = null,
            initialText = bookmarkRemarkText,
            onTextChange = { bookmarkRemarkText = it },
            tags = bookmarkRemarkTags,
            availableTags = uiState.availableTags,
            onTagsChange = { bookmarkRemarkTags = it },
            onCreateTag = viewModel::createTag,
            onConfirm = {
                editingBookmarkRemark?.let {
                    viewModel.updateBookmarkRemarkAndTags(it, bookmarkRemarkText, bookmarkRemarkTags)
                }
            },
            onDismiss = { editingBookmarkRemark = null; bookmarkRemarkText = "" },
            title = stringResource(R.string.bookmark_remark_title),
            placeholder = stringResource(R.string.bookmark_remark_placeholder),
            footer = stringResource(R.string.bookmark_remark_setting_hint)
        )
        editingNoteTags?.let { note ->
            AnnotationTagSheet(
                backdrop = null,
                selected = note.tags,
                available = uiState.availableTags,
                onSave = { viewModel.updateNoteTags(note, it) },
                onCreate = viewModel::createTag,
                onDismiss = { editingNoteTags = null },
                onRename = viewModel::renameTag,
                onDelete = viewModel::deleteTag
            )
        }
        editingBookmarkTags?.let { bookmark ->
            AnnotationTagSheet(
                backdrop = null,
                selected = bookmark.tags,
                available = uiState.availableTags,
                onSave = { viewModel.updateBookmarkTags(bookmark, it) },
                onCreate = viewModel::createTag,
                onDismiss = { editingBookmarkTags = null },
                onRename = viewModel::renameTag,
                onDelete = viewModel::deleteTag
            )
        }
        AppMochiToastHost()
    }
}

@Composable
private fun MochiSegmentedTabBar(
    selectedTab: Int,
    tabs: List<String>,
    onTabSelected: (Int) -> Unit
) {
    ui.feice.mochi.basic.MochiSegmentedControl(
        selectedIndex = selectedTab.coerceIn(0, tabs.lastIndex),
        onSelect = onTabSelected,
        items = persistentListOf(*tabs.toTypedArray()),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun AnnotationFeedList(
    uiState: AnnotationFeedUiState,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    onShare: (AnnotationFeedEntry) -> Unit,
    onEditNoteTags: (Note) -> Unit,
    onEditBookmarkTags: (Bookmark) -> Unit,
    onEditBookmarkRemark: (Bookmark) -> Unit,
    onDeleteNote: (Note) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onToggleRuleHighlights: () -> Unit
) {
    val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp
    val contentPadding = remember(bottomPadding) {
        PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding)
    }
    if (uiState.isLoading) {
        var showSkeleton by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(250); showSkeleton = true }
        if (showSkeleton) {
            LazyColumn(state = listState, modifier = modifier, contentPadding = contentPadding) {
                item(key = "loading", contentType = "loading") {
                    app.shufang.reader.ui.components.ShufangListSkeleton(rows = 5, rowHeight = 92.dp)
                }
            }
        }
        return
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (uiState.ruleHighlightCount > 0) {
            item(key = "rule_toggle", contentType = "rule-toggle") {
                RuleHighlightToggle(
                    count = uiState.ruleHighlightCount,
                    shown = uiState.includeRuleHighlights,
                    onToggle = onToggleRuleHighlights
                )
            }
        }
        if (uiState.entries.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                app.shufang.reader.ui.components.EmptyState(
                    message = stringResource(R.string.no_content),
                    icon = AppIcons.PencilSimple,
                    modifier = Modifier.fillMaxWidth().padding(top = 72.dp)
                )
            }
        }
        items(uiState.rows, key = { it.key }, contentType = { it.contentType }) { row ->
            when (row) {
                is AnnotationFeedRow.Day -> Box(Modifier.animateItem()) { DayHeader(row.label) }
                is AnnotationFeedRow.Entry -> {
                    val entry = row.entry
                    Box(Modifier.animateItem()) {
                        when (entry) {
                            is AnnotationFeedEntry.NoteEntry -> HighlightNoteItem(
                                note = entry.note,
                                onShare = { onShare(entry) },
                                onEditTags = { onEditNoteTags(entry.note) },
                                onDelete = { onDeleteNote(entry.note) },
                                header = { FeedBookHeader(entry.book) },
                                dateText = row.timeText,
                                expandable = true
                            )
                            is AnnotationFeedEntry.BookmarkEntry -> BookmarkItem(
                                bookmark = entry.bookmark,
                                onShare = { onShare(entry) },
                                onEditRemark = { onEditBookmarkRemark(entry.bookmark) },
                                onEditTags = { onEditBookmarkTags(entry.bookmark) },
                                onDelete = { onDeleteBookmark(entry.bookmark) },
                                header = { FeedBookHeader(entry.book) },
                                dateText = row.timeText
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 搜索栏展开 / 收起：保持节点在收起动画期间占位（与旧行为一致的逐帧展开），e-ink 立即切换。
 */
@Composable
internal fun AnnotationFeedSearchField(
    open: Boolean,
    text: String,
    onTextChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motionEnabled = LocalMotionEnabled.current
    val eInk = LocalEInkMode.current
    AnimatedVisibility(
        visible = open,
        modifier = Modifier.fillMaxWidth(),
        enter = when {
            eInk -> EnterTransition.None
            motionEnabled -> expandVertically(
                animationSpec = androidx.compose.animation.core.tween(ShufangMotion.MenuEnterMillis),
                expandFrom = Alignment.Top
            ) + fadeIn(androidx.compose.animation.core.tween(ShufangMotion.MenuEnterMillis))
            else -> fadeIn(androidx.compose.animation.core.tween(100))
        },
        exit = when {
            eInk -> ExitTransition.None
            motionEnabled -> shrinkVertically(
                animationSpec = androidx.compose.animation.core.tween(ShufangMotion.MenuExitMillis),
                shrinkTowards = Alignment.Top
            ) + fadeOut(androidx.compose.animation.core.tween(ShufangMotion.MenuExitMillis))
            else -> fadeOut(androidx.compose.animation.core.tween(100))
        }
    ) {
        Box(modifier.then(if (open) Modifier else Modifier.clearAndSetSemantics {})) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SearchButtonSize)
                    .clip(CircleShape)
                    .background(AppColors.BgGray, CircleShape),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    AnnotationSearchInput(text = text, onTextChange = onTextChange, enabled = open)
                }
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(SearchButtonSize)
                        .clip(CircleShape)
                        .combinedClickable(
                            enabled = open,
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClose
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    ControlIcon(
                        AppIcons.X,
                        stringResource(R.string.close),
                        tint = AppColors.TextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DayHeader(label: String) {
    Text(
        text = label,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = AppColors.TextSecondary,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
    )
}

@Composable
private fun rememberAnnotationFeedDisplayEnvironment(): AnnotationFeedDisplayEnvironment {
    val context = LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val locale = LocalConfiguration.current.locales[0]
    val todayLabel = stringResource(R.string.annotation_feed_today)
    val yesterdayLabel = stringResource(R.string.annotation_feed_yesterday)
    var revision by remember { mutableIntStateOf(0) }

    DisposableEffect(context, lifecycle) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
                revision++
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_TIME_CHANGED)
            addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
            addAction(android.content.Intent.ACTION_DATE_CHANGED)
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val lifecycleObserver = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) revision++
        }
        lifecycle.addObserver(lifecycleObserver)
        val timeFormatObserver = object : android.database.ContentObserver(
            android.os.Handler(android.os.Looper.getMainLooper())
        ) {
            override fun onChange(selfChange: Boolean) { revision++ }
        }
        context.contentResolver.registerContentObserver(
            android.provider.Settings.System.getUriFor(android.provider.Settings.System.TIME_12_24),
            false,
            timeFormatObserver
        )
        onDispose {
            context.unregisterReceiver(receiver)
            lifecycle.removeObserver(lifecycleObserver)
            context.contentResolver.unregisterContentObserver(timeFormatObserver)
        }
    }

    return remember(locale, todayLabel, yesterdayLabel, revision) {
        val zone = ZoneId.systemDefault()
        val timePattern =
            (android.text.format.DateFormat.getTimeFormat(context) as? SimpleDateFormat)?.toPattern()
                ?: if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        AnnotationFeedDisplayEnvironment(
            locale = locale,
            zone = zone,
            today = LocalDate.now(zone),
            timePattern = timePattern,
            dayPattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMMdEEE"),
            otherYearPattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "yMMMMdEEE"),
            todayLabel = todayLabel,
            yesterdayLabel = yesterdayLabel
        )
    }
}

@Composable
private fun FeedBookHeader(book: Book) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = book.coverPath,
            contentDescription = null,
            modifier = Modifier
                .size(18.dp, 24.dp)
                .clip(AppRoundedCornerShape(2.dp))
                .background(AppColors.BgGray, AppRoundedCornerShape(2.dp)),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.width(8.dp))
        val secondary = AppColors.TextSecondary
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(book.title) }
                if (book.author.isNotBlank()) withStyle(SpanStyle(color = secondary)) { append(" · ${book.author}") }
            },
            fontSize = 12.sp,
            color = AppColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun RuleHighlightToggle(count: Int, shown: Boolean, onToggle: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = AppRoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(AppColors.CardBg, shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onToggle
            )
            .shelfPress(interactionSource, pressedScale = 0.985f, label = "ruleHighlightToggle")
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(
                if (shown) R.string.annotation_feed_rule_shown else R.string.annotation_feed_rule_hidden,
                count
            ),
            fontSize = 13.sp,
            color = AppColors.TextSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(if (shown) R.string.annotation_feed_rule_hide else R.string.annotation_feed_rule_show),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.Accent
        )
    }
}

@Composable
private fun AnnotationSearchInput(text: String, onTextChange: (String) -> Unit, enabled: Boolean) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(enabled) { if (enabled) runCatching { focusRequester.requestFocus() } }
    BasicTextField(
        value = text,
        onValueChange = onTextChange,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .padding(start = 14.dp),
        singleLine = true,
        textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 16.sp),
        cursorBrush = SolidColor(AppColors.Accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        decorationBox = { innerTextField ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) {
                    Text(
                        text = stringResource(R.string.annotation_feed_search_hint),
                        color = AppColors.TextSecondary,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                innerTextField()
            }
        }
    )
}

private val SearchButtonSize = 44.dp
