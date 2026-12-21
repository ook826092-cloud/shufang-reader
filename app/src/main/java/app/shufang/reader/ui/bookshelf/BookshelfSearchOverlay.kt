package app.shufang.reader.ui.bookshelf

import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.usesFlatLumiChrome
import app.shufang.reader.ui.theme.LocalUseMaterial3Theme
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.MaterialTheme
import app.shufang.reader.ui.icons.AppIcons

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import app.shufang.reader.ui.animation.VisualMotion.spring
import androidx.compose.animation.core.snap
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.animation.VisualMotion.delayMillis
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.data.sync.BookDownloadState
import app.shufang.reader.ui.components.BookCoverStatusBadge
import app.shufang.reader.ui.components.BookProgressStatus
import app.shufang.reader.ui.components.formatReadingProgressPercent
import app.shufang.reader.domain.model.LibraryFolder
import app.shufang.reader.ui.components.horizontalBleed
import app.shufang.reader.ui.components.LiquidGlassSurface
import app.shufang.reader.ui.animation.HorizontalOverscrollBounce
import app.shufang.reader.ui.animation.BookCoverTitleColor
import app.shufang.reader.ui.animation.BookCoverTitleStyle
import app.shufang.reader.ui.animation.bookCoverMemoryCacheKey
import app.shufang.reader.ui.animation.bookCoverTransitionAnchor
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.KaiTi
import app.shufang.reader.ui.theme.LocalAppTheme
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.resolveAppFontFamily
import app.shufang.reader.util.FileUtils
import kotlinx.coroutines.delay

@Composable
internal fun BookshelfSearchLauncher(
    onClick: () -> Unit,
    onBoundsChanged: (Rect) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val expressive = LocalUseMaterial3Theme.current
    val flat = usesFlatLumiChrome()
    val scheme = MaterialTheme.colorScheme
    val shape = if (expressive) MaterialTheme.shapes.large else CircleShape
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    LiquidGlassSurface(
        controlEdge = true,
        shape = shape,
        fallbackColor = when {
            expressive -> scheme.surfaceContainerHigh
            flat -> lerp(AppColors.CardBg, AppColors.Accent, 0.05f)
            else -> AppColors.CardBg
        },
        contentScrimColor = AppColors.CardBg.copy(alpha = 0.72f),
        onClick = onClick.takeIf { isLiquidGlass },
        interactive = isLiquidGlass,
        effectPadding = 1.dp,
        decorationModifier = Modifier,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
            .then(
                if (isLiquidGlass) {
                    Modifier
                } else {
                    Modifier.clickable(onClick = onClick)
                }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.library_search_placeholder),
                color = if (expressive) scheme.onSurfaceVariant else AppColors.TextSecondary,
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            ControlIcon(
                imageVector = AppIcons.MagnifyingGlass,
                contentDescription = stringResource(R.string.search),
                tint = if (expressive) scheme.primary else AppColors.TextPrimary,
                modifier = Modifier.size(24.dp)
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
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !eInkMode
    val reduceMotion = eInkMode || !app.shufang.reader.ui.theme.LocalMotionEnabled.current
    val positionDampingRatio = if (isLiquidGlass) 0.68f else 0.82f
    val isKeyboardVisible = WindowInsets.ime.getBottom(density) > 0
    val backgroundInteraction = remember { MutableInteractionSource() }
    val results = remember(books, query, tagNamesByBook) {
        filterBookshelfSearchResults(books, query, tagNamesByBook)
    }
    var activeFieldCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val activeFieldBounds = activeFieldCoordinates
        ?.takeIf { it.isAttached }
        ?.boundsInRoot()
        ?: Rect.Zero
    val hasReturnTarget = launcherBounds != Rect.Zero && activeFieldBounds != Rect.Zero
    val morph = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(visible, reduceMotion) {
        val target = if (visible) 1f else 0f
        if (reduceMotion) morph.snapTo(target)
        else morph.animateTo(target, spring(dampingRatio = positionDampingRatio.coerceAtLeast(.78f), stiffness = 260f))
    }
    val fieldWidthPx = if (hasReturnTarget) {
        androidx.compose.ui.util.lerp(launcherBounds.width, activeFieldBounds.width, morph.value.coerceIn(0f, 1.05f))
    } else null
    val returnOffsetX = if (hasReturnTarget) (launcherBounds.left - activeFieldBounds.left) * (1f - morph.value) else 0f
    val returnOffsetY = if (hasReturnTarget) (launcherBounds.top - activeFieldBounds.top) * (1f - morph.value) else 0f
    val activeFieldHeight = androidx.compose.ui.unit.lerp(48.dp, 62.dp, morph.value.coerceIn(0f, 1f))
    val resultContentAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(if (visible) 160 else 110),
        label = "bookshelfSearchResultExit"
    )

    BackHandler(enabled = visible) {
        keyboardController?.hide()
        onDismiss()
    }
    LaunchedEffect(visible, reduceMotion) {
        if (visible) {
            if (!reduceMotion) delay(delayMillis(140L))
            focusRequester.requestFocus()
        } else {
            keyboardController?.hide()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) {
            EnterTransition.None
        } else {
            // The field itself morphs out of the launcher; the page only fades in around it.
            fadeIn(tween(150))
        },
        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(durationMillis = 70, delayMillis = 245)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    indication = null,
                    interactionSource = backgroundInteraction
                ) {
                    if (isKeyboardVisible) {
                        keyboardController?.hide()
                    } else {
                        onDismiss()
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                ActiveBookshelfSearchField(
                    query = query,
                    onQueryChange = {
                        onQueryChange(it)
                        onExpandedBookChange(null)
                    },
                    focusRequester = focusRequester,
                    onSearch = { keyboardController?.hide() },
                    height = activeFieldHeight,
                    widthPx = fieldWidthPx,
                    translationX = returnOffsetX,
                    translationY = returnOffsetY,
                    onPositioned = { activeFieldCoordinates = it },
                    modifier = Modifier.padding(
                        start = AppSpace.lg,
                        top = 18.dp,
                        end = AppSpace.lg
                    )
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer { alpha = resultContentAlpha }
                ) {
                if (query.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.library_search_results),
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp,
                        modifier = Modifier.padding(
                            start = 18.dp,
                            top = 24.dp,
                            bottom = 10.dp
                        )
                    )

                    // 必应轻搜：搜索圆钮提交后的首行，一击在 MochiBrowserSheet 中搜网页。
                    val searchContext = androidx.compose.ui.platform.LocalContext.current
                    val bingUrl = remember(query) {
                        app.shufang.reader.shufang.feature.webbookmark.BingSearchHelper.buildSearchUrl(query)
                    }
                    if (bingUrl != null) {
                        val bingShape = AppRoundedCornerShape(14.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .padding(bottom = 12.dp)
                                .clip(bingShape)
                                .background(AppColors.CardBg)
                                .border(0.5.dp, AppColors.Divider, bingShape)
                                .clickable {
                                    app.shufang.reader.util.AppBrowser.open(searchContext, bingUrl)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(AppColors.Accent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                ControlIcon(
                                    imageVector = AppIcons.MagnifyingGlass,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = AppColors.Accent
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "在必应搜索「${query.trim()}」",
                                color = AppColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (results.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.search_no_results),
                                color = AppColors.TextSecondary,
                                fontSize = AppType.Body
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 14.dp,
                                end = 14.dp,
                                bottom = 128.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(results, key = { it.id }) { book ->
                                BookshelfSearchResultItem(
                                    book = book,
                                    tagNames = tagNamesByBook[book.id].orEmpty(),
                                    expanded = expandedBookId == book.id,
                                    isDeleting = book.id in deletingBookIds,
                                    isSynced = book.id in syncedBookIds,
                                    downloadState = downloadStates[book.id],
                                    onExpandedChange = {
                                        onExpandedBookChange(if (expandedBookId == book.id) null else book.id)
                                    },
                                    onClick = { onBookClick(book) },
                                    onArchive = onArchive?.let { archive -> { archive(book) } },
                                    onEditInfo = { onEditInfo(book) },
                                    onBookDetails = { onBookDetails(book) },
                                    onMoveToFolder = { onMoveToFolder(book) },
                                    onDelete = { onDelete(book) },
                                    onFavorite = { onFavorite(book) },
                                    onCustomCover = { onCustomCover(book) },
                                    onRemoveCustomCover = { onRemoveCustomCover(book) },
                                    onTags = { onTags(book) },
                                    onBookmarksNotes = { onBookmarksNotes(book) },
                                    onExportBook = { onExportBook(book) },
                                    onToggleReadStatus = { onToggleReadStatus(book) }
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun ActiveBookshelfSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onSearch: () -> Unit,
    height: androidx.compose.ui.unit.Dp,
    widthPx: Float?,
    translationX: Float,
    translationY: Float,
    onPositioned: (LayoutCoordinates) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = CircleShape
    val density = LocalDensity.current
    // The slot keeps the resting (full) geometry for measurement; the field inside it takes the
    // morphing width, so the field shrinks to the launcher's real width instead of overlapping
    // the filter capsule beside it.
    Box(modifier.fillMaxWidth().height(62.dp).onGloballyPositioned(onPositioned)) {
    LiquidGlassSurface(
        controlEdge = true,
        shape = shape,
        fallbackColor = AppColors.CardBg,
        contentScrimColor = AppColors.CardBg.copy(alpha = 0.78f),
        effectPadding = 1.dp,
        decorationModifier = Modifier,
        modifier = Modifier
            .then(if (widthPx != null) Modifier.width(with(density) { widthPx.toDp() }) else Modifier.fillMaxWidth())
            .height(height)
            .graphicsLayer {
                this.translationX = translationX
                this.translationY = translationY
            },
        contentAlignment = Alignment.CenterStart
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .padding(horizontal = 20.dp),
            singleLine = true,
            textStyle = TextStyle(
                color = AppColors.TextPrimary,
                fontSize = AppType.Body,
                fontWeight = FontWeight.Medium
            ),
            cursorBrush = SolidColor(AppColors.Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.library_search_placeholder),
                                color = AppColors.TextSecondary,
                                fontSize = AppType.Body,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        innerTextField()
                    }
                    val animateClear = app.shufang.reader.ui.theme.LocalMotionEnabled.current
                    AnimatedVisibility(query.isNotEmpty(),
                        enter = if (animateClear) fadeIn(tween(100)) + scaleIn(spring(.78f, 620f)) else EnterTransition.None,
                        exit = if (animateClear) fadeOut(tween(90)) + scaleOut(tween(100)) else ExitTransition.None) {
                        ControlIcon(AppIcons.X, stringResource(R.string.import_search_clear),
                            tint = AppColors.TextSecondary, modifier = Modifier.size(40.dp)
                                .clip(CircleShape).clickable { onQueryChange("") }.padding(10.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    ControlIcon(
                        imageVector = AppIcons.MagnifyingGlass,
                        contentDescription = stringResource(R.string.search),
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(27.dp)
                    )
                }
            }
        )
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookshelfSearchResultItem(
    book: Book,
    tagNames: List<String>,
    expanded: Boolean,
    isDeleting: Boolean,
    isSynced: Boolean = false,
    downloadState: BookDownloadState? = null,
    onExpandedChange: () -> Unit,
    onClick: () -> Unit,
    onEditInfo: () -> Unit,
    onBookDetails: () -> Unit = {},
    onMoveToFolder: () -> Unit = {},
    onDelete: () -> Unit,
    onFavorite: () -> Unit,
    onCustomCover: () -> Unit,
    onRemoveCustomCover: () -> Unit,
    onTags: () -> Unit,
    onBookmarksNotes: () -> Unit,
    onExportBook: (() -> Unit)? = null,
    onToggleReadStatus: () -> Unit = {},
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onSelectionToggle: () -> Unit = {},
    coverModifier: Modifier = Modifier,
    selectionScaleEnabled: Boolean = true,
    onToggleHidden: (() -> Unit)? = null,
    onArchive: (() -> Unit)? = null,
    /** Long press then drag reorders; long press then release opens the actions instead. */
    dragCallbacks: BookDragCallbacks? = null
) {
    val haptic = LocalHapticFeedback.current
    val dragEnabled = dragCallbacks != null && !selectionMode
    val eInkMode = LocalEInkMode.current || !app.shufang.reader.ui.theme.LocalMotionEnabled.current
    val scale by animateFloatAsState(
        targetValue = when {
            isDeleting -> 0.92f
            selectionMode && selectionScaleEnabled -> 0.955f
            else -> 1f
        },
        animationSpec = if (eInkMode) snap() else tween(180),
        label = "searchResultInteractionScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isDeleting) 0f else 1f,
        animationSpec = if (eInkMode) snap() else tween(280),
        label = "searchResultDeleteAlpha"
    )

    val interactionAnimationModifier = if (isDeleting || selectionMode) {
        Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        }
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(interactionAnimationModifier)
    ) {
        BookshelfSearchResultCard(
            book = book,
            coverModifier = coverModifier,
            tagNames = tagNames,
            selected = selected,
            isSynced = isSynced,
            downloadState = downloadState,
            modifier = Modifier
                .then(
                    if (dragEnabled && dragCallbacks != null) {
                        Modifier
                            .longPressDragOrMenu(enabled = true, key = book.id, callbacks = dragCallbacks)
                            .longPressMenuSemantics(enabled = true, onMenu = onExpandedChange)
                    } else Modifier
                )
                .combinedClickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = if (selectionMode) onSelectionToggle else onClick,
                    onLongClick = if (dragEnabled) null else {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (selectionMode) onSelectionToggle() else onExpandedChange()
                        }
                    }
                )
        )

        AnimatedVisibility(
            visible = expanded,
            enter = if (eInkMode) {
                EnterTransition.None
            } else {
                expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 300f),
                    clip = false
                ) + fadeIn(tween(130))
            },
            exit = if (eInkMode) {
                ExitTransition.None
            } else {
                shrinkVertically(
                    shrinkTowards = Alignment.Top,
                    animationSpec = tween(190),
                    clip = false
                ) + fadeOut(tween(140))
            }
        ) {
            Column {
                Spacer(Modifier.height(10.dp))
                SearchResultActionRow(
                    book = book,
                    visible = expanded,
                    onBookDetails = onBookDetails,
                    onMoveToFolder = onMoveToFolder,
                    onEditInfo = onEditInfo,
                    onDelete = onDelete,
                    onFavorite = onFavorite,
                    onCustomCover = onCustomCover,
                    onRemoveCustomCover = onRemoveCustomCover,
                    onTags = onTags,
                    onBookmarksNotes = onBookmarksNotes,
                    onExportBook = onExportBook,
                    onToggleReadStatus = onToggleReadStatus,
                    onToggleHidden = onToggleHidden,
                    onArchive = onArchive
                )
            }
        }
    }
}

@Composable
private fun BookshelfSearchResultCard(
    book: Book,
    tagNames: List<String>,
    selected: Boolean = false,
    isSynced: Boolean = false,
    downloadState: BookDownloadState? = null,
    modifier: Modifier = Modifier,
    coverModifier: Modifier = Modifier
) {
    // Modified by 随身书房 (2026-12-21): M2 UI 小尾巴 —— 冷白圆角卡片 + 0.5dp 细线 + Apple 呼吸感列表行，
    // 去除旧液态玻璃壳与脏阴影；同一行同时服务搜索结果与书架列表布局。
    val context = LocalContext.current
    val shape = AppRoundedCornerShape(20.dp)
    val coverShape = AppRoundedCornerShape(6.dp)
    val progress = book.readingProgress.coerceIn(0f, 1f)
    val downloading = downloadState as? BookDownloadState.Downloading

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 112.dp)
            .clip(shape)
            .background(AppColors.CardBg)
            .border(
                width = if (selected) 2.dp else 0.5.dp,
                color = if (selected) AppColors.Accent else AppColors.Divider,
                shape = shape
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .height(94.dp)
                    .then(coverModifier)
                    .bookCoverTransitionAnchor(
                        bookId = book.id,
                        cornerRadiusDp = 6f,
                        titleStyle = BookCoverTitleStyle(
                            fontSizeSp = AppType.Caption.value,
                            maxLines = 2,
                            paddingDp = 6f,
                            color = BookCoverTitleColor.Secondary,
                            useKaiTi = false,
                            textAlignCenter = true,
                            takeCharacters = 6
                        )
                    )
                    .clip(coverShape)
                    .background(AppColors.BgGray)
                    .border(0.5.dp, AppColors.Divider, coverShape),
                contentAlignment = Alignment.Center
            ) {
                if (book.coverPath != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(book.coverPath)
                            .memoryCacheKey(bookCoverMemoryCacheKey(book.id, book.coverPath))
                            .build(),
                        contentDescription = book.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(
                        text = book.title.take(6),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Caption,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(6.dp)
                    )
                }

                BookCoverStatusBadge(book = book, compact = true)
            }

            Spacer(Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = book.title,
                    color = AppColors.TextPrimary,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = book.author,
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Footnote,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isSynced) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = AppIcons.CloudFilled,
                            contentDescription = stringResource(R.string.category_webdav),
                            tint = AppColors.TextSecondary.copy(alpha = 0.75f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                when {
                    downloading != null -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ThinProgressTrack(fraction = downloading.progress.coerceIn(0f, 1f))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${(downloading.progress * 100f).toInt().coerceIn(0, 100)}%",
                                color = AppColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                    book.isCloudOnly -> {
                        Text(
                            text = stringResource(R.string.book_detail_cloud_only),
                            color = AppColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    book.isReadingFinished || progress > 0f -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ThinProgressTrack(if (book.isReadingFinished) 1f else progress)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (book.isReadingFinished) {
                                    stringResource(R.string.book_read_finished)
                                } else {
                                    formatReadingProgressPercent(progress)
                                },
                                color = AppColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (book.isFavorite || tagNames.isNotEmpty()) {
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier.widthIn(min = 30.dp, max = 78.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (book.isFavorite) {
                        Icon(
                            imageVector = AppIcons.Heart.filled,
                            contentDescription = stringResource(R.string.favorite),
                            tint = AppColors.Accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    tagNames.take(2).forEachIndexed { index, tagName ->
                        if (book.isFavorite || index > 0) Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(AppRoundedCornerShape(6.dp))
                                .background(AppColors.Accent.copy(alpha = 0.10f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = tagName,
                                color = AppColors.Accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.ThinProgressTrack(fraction: Float) {
    Box(
        modifier = Modifier
            .weight(1f)
            .height(3.dp)
            .clip(CircleShape)
            .background(AppColors.Divider)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(AppColors.Accent)
        )
    }
}

@Composable
private fun SearchResultActionRow(
    book: Book,
    visible: Boolean,
    onBookDetails: () -> Unit,
    onMoveToFolder: () -> Unit,
    onEditInfo: () -> Unit,
    onDelete: () -> Unit,
    onFavorite: () -> Unit,
    onCustomCover: () -> Unit,
    onRemoveCustomCover: () -> Unit,
    onTags: () -> Unit,
    onBookmarksNotes: () -> Unit,
    onExportBook: (() -> Unit)?,
    onToggleReadStatus: () -> Unit,
    onToggleHidden: (() -> Unit)? = null,
    onArchive: (() -> Unit)? = null
) {
    val hasCustomCover = FileUtils.isCustomCover(book.coverPath)
    // Hidden books leave favourites, tags and folders alone until they return to the shelf.
    val organise = !book.isHidden
    val favoritePink = if (LocalIsDarkTheme.current) Color(0xFF0A84FF) else Color(0xFF007AFF)
    val gap = 4.dp
    // List items sit inside the shelf's 14.dp list padding; let the actions scroll to the screen edge.
    HorizontalOverscrollBounce(modifier = Modifier.horizontalBleed(14.dp).fillMaxWidth()) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SearchActionButton(
            icon = AppIcons.Info,
            contentDescription = stringResource(R.string.book_details),
            visible = visible,
            animationIndex = 0,
            onClick = onBookDetails
        )
        SearchActionButton(
            icon = AppIcons.PencilSimple,
            contentDescription = stringResource(R.string.edit_book_info),
            visible = visible,
            animationIndex = 1,
            onClick = onEditInfo
        )
        SearchActionButton(
            icon = AppIcons.Trash,
            contentDescription = stringResource(R.string.delete),
            visible = visible,
            animationIndex = 2,
            onClick = onDelete
        )
        if (organise) {
            SearchActionButton(
                icon = AppIcons.Heart.resolve(book.isFavorite),
                contentDescription = stringResource(R.string.favorite),
                tintedColor = if (book.isFavorite) favoritePink else Color.Black,
                contentColor = Color.White,
                visible = visible,
                animationIndex = 3,
                onClick = onFavorite
            )
        }

        if (hasCustomCover) {
            SearchActionButton(
                icon = AppIcons.Image,
                contentDescription = stringResource(R.string.custom_cover),
                label = stringResource(R.string.custom_cover),
                width = 78.dp,
                visible = visible,
                animationIndex = 4,
                onClick = onCustomCover
            )
            SearchActionButton(
                icon = AppIcons.ArrowCounterClockwise,
                contentDescription = stringResource(R.string.remove_custom_cover),
                label = stringResource(R.string.remove_custom_cover),
                width = 110.dp,
                visible = visible,
                animationIndex = 5,
                onClick = onRemoveCustomCover
            )
        } else {
            SearchActionButton(
                icon = AppIcons.Image,
                contentDescription = stringResource(R.string.custom_cover),
                label = stringResource(R.string.custom_cover),
                width = 192.dp,
                visible = visible,
                animationIndex = 4,
                onClick = onCustomCover
            )
        }

        if (organise) {
            SearchActionButton(
                icon = AppIcons.Tag,
                contentDescription = stringResource(R.string.add_tag),
                visible = visible,
                animationIndex = if (hasCustomCover) 6 else 5,
                onClick = onTags
            )
        }
        SearchActionButton(
            icon = AppIcons.Bookmark.regular,
            contentDescription = stringResource(R.string.bookmarks_notes),
            visible = visible,
            animationIndex = if (hasCustomCover) 7 else 6,
            onClick = onBookmarksNotes
        )
        if (onExportBook != null) {
            val exportLabel = stringResource(R.string.book_export_action)
            SearchActionButton(
                icon = AppIcons.DownloadSimple,
                contentDescription = exportLabel,
                label = exportLabel,
                width = 132.dp,
                visible = visible,
                animationIndex = if (hasCustomCover) 8 else 7,
                onClick = onExportBook
            )
        }
        SearchActionButton(
            icon = AppIcons.BookOpen,
            contentDescription = stringResource(if (book.isReadingFinished) R.string.book_unmark_read else R.string.book_mark_read),
            label = stringResource(if (book.isReadingFinished) R.string.book_unmark_read else R.string.book_mark_read),
            width = 124.dp,
            visible = visible,
            animationIndex = if (hasCustomCover) 8 else 7,
            onClick = onToggleReadStatus
        )
        if (organise) {
            SearchActionButton(
                icon = AppIcons.FolderSimple,
                contentDescription = stringResource(R.string.move_to_folder),
                label = stringResource(R.string.move_to_folder),
                width = 104.dp,
                visible = visible,
                animationIndex = if (hasCustomCover) 8 else 7,
                onClick = onMoveToFolder
            )
        }
        if (onArchive != null && !book.isHidden) {
            val archiveLabel = stringResource(R.string.archive_book)
            SearchActionButton(icon = AppIcons.Archive, contentDescription = archiveLabel,
                label = archiveLabel, width = 100.dp, visible = visible,
                animationIndex = if (hasCustomCover) 9 else 8, onClick = onArchive)
        }
        if (onToggleHidden != null) {
            val hideLabel = stringResource(if (book.isHidden) R.string.hidden_library_unhide else R.string.hidden_library_hide)
            SearchActionButton(
                icon = if (book.isHidden) AppIcons.Eye else AppIcons.EyeSlash,
                contentDescription = hideLabel,
                label = hideLabel,
                width = 116.dp,
                visible = visible,
                animationIndex = if (hasCustomCover) 9 else 8,
                onClick = onToggleHidden
            )
        }
    }
    }
}

@Composable
internal fun FolderListActionRow(
    folder: LibraryFolder,
    visible: Boolean,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onSetCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onMove: () -> Unit
) {
    HorizontalOverscrollBounce(modifier = Modifier.horizontalBleed(14.dp).fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchActionButton(
                icon = AppIcons.PencilSimple,
                contentDescription = stringResource(R.string.rename_folder),
                visible = visible,
                animationIndex = 0,
                onClick = onRename
            )
            SearchActionButton(
                icon = AppIcons.Trash,
                contentDescription = stringResource(R.string.delete_folder),
                visible = visible,
                animationIndex = 1,
                onClick = onDelete
            )
            SearchActionButton(
                icon = AppIcons.Image,
                contentDescription = stringResource(
                    if (folder.coverPath == null) R.string.set_folder_cover else R.string.change_folder_cover
                ),
                label = stringResource(
                    if (folder.coverPath == null) R.string.set_folder_cover else R.string.change_folder_cover
                ),
                width = 118.dp,
                visible = visible,
                animationIndex = 2,
                onClick = onSetCover
            )
            if (folder.coverPath != null) {
                SearchActionButton(
                    icon = AppIcons.ImageBroken,
                    contentDescription = stringResource(R.string.remove_folder_cover),
                    label = stringResource(R.string.remove_folder_cover),
                    width = 118.dp,
                    visible = visible,
                    animationIndex = 3,
                    onClick = onRemoveCover
                )
            }
            SearchActionButton(
                icon = AppIcons.FolderSimple,
                contentDescription = stringResource(R.string.move_folder),
                label = stringResource(R.string.move_folder),
                width = 92.dp,
                visible = visible,
                animationIndex = if (folder.coverPath == null) 3 else 4,
                onClick = onMove
            )
        }
    }
}

@Composable
internal fun SearchActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    label: String? = null,
    width: androidx.compose.ui.unit.Dp = 36.dp,
    tintedColor: Color? = null,
    contentColor: Color = AppColors.TextPrimary,
    visible: Boolean,
    animationIndex: Int
) {
    val eInkMode = LocalEInkMode.current
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !eInkMode
    val isDark = LocalIsDarkTheme.current
    val shape = if (label == null) CircleShape else AppRoundedCornerShape(50)
    val effectiveTintedColor = tintedColor?.let { if (eInkMode) Color.Black else it }
    val effectiveContentColor = if (eInkMode && tintedColor != null) Color.White else contentColor
    val fallback = effectiveTintedColor ?: AppColors.CardBg
    val scrim = effectiveTintedColor?.copy(alpha = if (eInkMode) 1f else 0.85f)
        ?: AppColors.CardBg.copy(alpha = if (isDark) 0.80f else 0.72f)
    val pulse = remember { androidx.compose.animation.core.Animatable(1f) }
    var previousIcon by remember { mutableStateOf(icon) }
    val allowMotion = app.shufang.reader.ui.theme.LocalMotionEnabled.current
    LaunchedEffect(icon, allowMotion) {
        val changed = previousIcon != icon
        previousIcon = icon
        if (changed && allowMotion) {
            pulse.snapTo(.78f)
            pulse.animateTo(1f, spring(.46f, 540f))
        } else pulse.snapTo(1f)
    }
    val visibilityState = remember { MutableTransitionState(false) }
    LaunchedEffect(visible) {
        visibilityState.targetState = visible
    }
    AnimatedVisibility(
        visibleState = visibilityState,
        enter = if (eInkMode || !allowMotion) {
            EnterTransition.None
        } else {
            fadeIn(
                animationSpec = tween(
                    durationMillis = 150,
                    delayMillis = animationIndex * 28
                )
            ) + scaleIn(
                initialScale = 0.58f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 320f)
            ) + slideInVertically(
                initialOffsetY = { it / 2 },
                animationSpec = spring(dampingRatio = 0.66f, stiffness = 300f)
            )
        },
        exit = if (eInkMode || !allowMotion) {
            ExitTransition.None
        } else {
            fadeOut(tween(105)) + scaleOut(
                targetScale = 0.78f,
                animationSpec = tween(140)
            ) + slideOutVertically(
                targetOffsetY = { it / 4 },
                animationSpec = tween(140)
            )
        }
    ) {
    LiquidGlassSurface(
        controlEdge = true,
        shape = shape,
        fallbackColor = fallback,
        contentScrimColor = scrim,
        onClick = onClick.takeIf { isLiquidGlass },
        interactive = isLiquidGlass,
        effectPadding = 1.dp,
        decorationModifier = Modifier,
        modifier = Modifier
            .width(width)
            .height(36.dp)
            .then(
                if (isLiquidGlass) {
                    Modifier
                } else {
                    Modifier.clickable(onClick = onClick)
                }
            )
    ) {
        if (label == null) {
            ControlIcon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = effectiveContentColor,
                modifier = Modifier.size(16.dp).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }
            )
        } else {
            Row(
                modifier = Modifier.padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                ControlIcon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = effectiveContentColor,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(3.dp))
                app.shufang.reader.ui.components.LumiMorphText(
                    text = label,
                    color = effectiveContentColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
    }
}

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
