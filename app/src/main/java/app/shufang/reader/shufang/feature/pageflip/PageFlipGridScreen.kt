@file:Suppress(
    "FunctionNaming",
    "MagicNumber",
    "LongMethod",
    "LongParameterList",
    "TooManyFunctions",
    "MaxLineLength",
    "NestedBlockDepth"
)

package app.shufang.reader.shufang.feature.pageflip

// Created by 随身书房 (2026-12-21): M3 第三枪 —— Apple Books 级「章节缩略图网格总览（Page Flip）」2 列微缩页面墙。
// 顶圆底方 mochi MochiSheet + 居中标题 + 44dp 圆钮关闭 + 冷灰 / OLED 画布 + #007AFF 1.5dp 当前页细框。

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.design.ShufangThemeColors
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.shape.MochiRoundedRectangle

private val PageFlipCardShape = MochiRoundedRectangle(10.dp)
private val PageFlipCellShape = MochiRoundedRectangle(14.dp)
private val PageFlipLineShape = MochiRoundedRectangle(2.dp)
private const val PAGE_CARD_ASPECT_RATIO = 0.72f
private val PageFlipGridHorizontalPadding = 16.dp

/**
 * Apple Books 级「页面总览 / Page Flip」：顶圆底方 [MochiSheet] + 2 列微缩页面墙。
 *
 * - 画布：冷灰 `#F2F2F7`（晨白 / 冷灰）/ OLED 纯黑 `#000000`；
 * - 当前页：Apple 蓝 `#007AFF`（暗色 `#0A84FF`）1.5dp 细框；
 * - 未访问页：纸张色骨架占位 + 「预览加载中」，禁用点击且不再冒充「跳到第 N 页」；
 * - 已定位页（含仅缩略图缺失的页）：回调 [onSelectPage] 跳页并关闭；0.97f spring 缩微按压反馈，无 Ripple、无脏阴影。
 */
@Composable
fun PageFlipGridScreen(
    entries: List<PageFlipEntry>,
    currentPageIndex: Int,
    onSelectPage: (PageFlipEntry) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    totalPages: Int = 0,
    hasThumbnail: (PageFlipEntry) -> Boolean = ::hasStoredThumbnail
) {
    val colors = ShufangTheme.colors
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(sheetState) { sheetState.show() }
    val cells = remember(entries, totalPages, currentPageIndex, hasThumbnail) {
        buildPageFlipCells(entries, totalPages, currentPageIndex, hasThumbnail)
    }
    val presenter = remember(onSelectPage, onDismiss) {
        PageFlipGridPresenter(onSelectPage, onDismiss)
    }
    MochiSheet(
        state = sheetState,
        modifier = modifier,
        onDismiss = onDismiss,
        color = colors.groupedBackground,
        grabber = true
    ) {
        MochiSheetHeader(
            title = stringResource(R.string.page_flip_title),
            navigationIcon = {
                MochiBarIconButton(
                    onClick = onDismiss,
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    ControlIcon(
                        imageVector = AppIcons.X,
                        contentDescription = stringResource(R.string.page_flip_close),
                        modifier = Modifier.size(18.dp),
                        tint = colors.textPrimary
                    )
                }
            }
        )
        if (cells.isEmpty()) {
            PageFlipEmptyState(modifier = Modifier.weight(1f).fillMaxWidth())
        } else {
            PageFlipCellGrid(
                cells = cells,
                onCellClick = presenter::onCellClicked,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PageFlipCellGrid(
    cells: List<PageFlipCell>,
    onCellClick: (PageFlipCell) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentCellIndex = remember(cells) { cells.indexOfFirst { it.isCurrent }.coerceAtLeast(0) }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = (currentCellIndex - 2).coerceAtLeast(0)
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        modifier = modifier.navigationBarsPadding(),
        contentPadding = PaddingValues(
            start = PageFlipGridHorizontalPadding,
            end = PageFlipGridHorizontalPadding,
            top = 8.dp,
            bottom = 24.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        items(cells, key = { cell -> cell.pageIndex }) { cell ->
            PageFlipPageCard(
                cell = cell,
                onClick = { onCellClick(cell) }
            )
        }
    }
}

@Composable
private fun PageFlipPageCard(
    cell: PageFlipCell,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val accent = Color(pageFlipAccentArgb(colors.isDark))
    val interactionSource = remember { MutableInteractionSource() }
    val thumbnail = rememberThumbnailBitmap(cell.thumbnailPath)
    val chapterLabel = cell.chapterTitle?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.page_flip_untitled_chapter)
    val cardDescription = when {
        !cell.isNavigable -> stringResource(R.string.page_flip_preview_loading_description, cell.pageNumber)
        cell.isCurrent -> stringResource(R.string.page_flip_current_card_description, cell.pageNumber)
        else -> stringResource(R.string.page_flip_card_description, cell.pageNumber)
    }
    val cardModifier = if (cell.isNavigable) {
        modifier
            .shelfPress(interactionSource = interactionSource, pressedScale = 0.97f, label = "pageFlipCard")
            .clip(PageFlipCellShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = cardDescription,
                onClick = onClick
            )
            .semantics { contentDescription = cardDescription }
            .padding(bottom = 2.dp)
    } else {
        modifier
            .clip(PageFlipCellShape)
            .semantics { contentDescription = cardDescription }
            .padding(bottom = 2.dp)
    }
    Column(
        modifier = cardModifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(PAGE_CARD_ASPECT_RATIO)
                .clip(PageFlipCardShape)
                .background(colors.card)
                .border(
                    width = if (cell.isCurrent) 1.5.dp else 0.5.dp,
                    color = if (cell.isCurrent) accent else colors.separator,
                    shape = PageFlipCardShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                PageFlipSkeletonPlaceholder(cell = cell, colors = colors, modifier = Modifier.fillMaxSize())
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = chapterLabel,
                color = if (cell.isCurrent) colors.textPrimary else colors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = if (cell.isCurrent) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.page_flip_page_number, cell.pageNumber),
                color = if (cell.isCurrent) accent else colors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = if (cell.isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PageFlipSkeletonPlaceholder(
    cell: PageFlipCell,
    colors: ShufangThemeColors,
    modifier: Modifier = Modifier
) {
    val lineColor = colors.textSecondary.copy(alpha = 0.13f)
    val chapterLabel = cell.chapterTitle?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.page_flip_untitled_chapter)
    val lineFractions = remember { listOf(0.94f, 0.88f, 0.92f, 0.72f, 0.86f, 0.8f, 0.46f) }
    Column(
        modifier = modifier.padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = chapterLabel,
            color = colors.textSecondary,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        for (fraction in lineFractions) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .clip(PageFlipLineShape)
                    .background(lineColor)
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = if (cell.isNavigable) {
                stringResource(R.string.page_flip_page_number, cell.pageNumber)
            } else {
                stringResource(R.string.page_flip_preview_loading)
            },
            color = colors.textSecondary,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.align(Alignment.End)
        )
    }
}

@Composable
private fun PageFlipEmptyState(modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Column(
        modifier = modifier.navigationBarsPadding().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 88.dp, height = 116.dp)
                .clip(PageFlipCardShape)
                .background(colors.card)
                .border(0.5.dp, colors.separator, PageFlipCardShape),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(
                imageVector = AppIcons.BookOpen,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
                tint = colors.textSecondary.copy(alpha = 0.45f)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.page_flip_empty_title),
            color = colors.textPrimary,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.page_flip_empty_hint),
            color = colors.textSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun rememberThumbnailBitmap(path: String?): ImageBitmap? {
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        if (path.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        val cached = PageFlipBitmapMemoryCache.get(path)
        if (cached != null) {
            bitmap = cached.asImageBitmap()
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        }
        if (decoded != null) {
            PageFlipBitmapMemoryCache.put(path, decoded)
            bitmap = decoded.asImageBitmap()
        } else {
            bitmap = null
        }
    }
    return bitmap
}

/** 解码后的缩略图内存 LRU（上限 12 MB），滚动回看时避免反复解码。 */
private object PageFlipBitmapMemoryCache {
    private const val MAX_MEMORY_BYTES: Long = 12L * 1024L * 1024L
    private val cache = PageFlipLruCache<String, Bitmap>(MAX_MEMORY_BYTES) { _, bitmap ->
        bitmap.allocationByteCount.toLong()
    }

    fun get(path: String): Bitmap? = cache.get(path)

    fun put(path: String, bitmap: Bitmap) {
        cache.put(path, bitmap)
    }
}
