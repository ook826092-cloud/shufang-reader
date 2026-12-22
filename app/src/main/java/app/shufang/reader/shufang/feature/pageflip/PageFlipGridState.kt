@file:Suppress("MagicNumber", "MaxLineLength", "ReturnCount")

package app.shufang.reader.shufang.feature.pageflip

// Created by 随身书房 (2026-12-21): M3 第三枪 —— 2 列缩略图页面墙的纯逻辑（占位 / 排序 / 高亮 / 定位回调），可直接在 JVM 单测。

import java.io.File

/** Apple 蓝强调色（浅色 #007AFF / 深色 #0A84FF），当前页 1.5dp 细框使用。 */
const val PAGE_FLIP_ACCENT_LIGHT_ARGB: Long = 0xFF007AFF
const val PAGE_FLIP_ACCENT_DARK_ARGB: Long = 0xFF0A84FF

fun pageFlipAccentArgb(isDark: Boolean): Long =
    if (isDark) PAGE_FLIP_ACCENT_DARK_ARGB else PAGE_FLIP_ACCENT_LIGHT_ARGB

/** 页面墙单元格视图模型：已访问页带真实缩略图，未访问 / 缺图页走骨架占位。 */
data class PageFlipCell(
    val pageIndex: Int,
    val pageNumber: Int,
    val chapterTitle: String?,
    val thumbnailPath: String?,
    val isCurrent: Boolean,
    val isPlaceholder: Boolean,
    val entry: PageFlipEntry
) {
    /**
     * 只有已经记录过定位串（翻到过并落过索引）的页才能安全跳转；
     * 未访问骨架页 locator 为 null，点击不得关闭总览面板，也不得冒充「跳到第 N 页」。
     */
    val isNavigable: Boolean get() = !entry.locator.isNullOrBlank()
}

/** 磁盘上是否存在有效的非空缩略图文件（不显示破图）。 */
fun hasStoredThumbnail(entry: PageFlipEntry): Boolean {
    val path = entry.thumbnailPath?.takeIf { it.isNotBlank() } ?: return false
    val file = File(path)
    return file.isFile && file.length() > 0L
}

/**
 * 组装 2 列页面墙数据：
 * - 以 [totalPages] 与已记录最大页序的较大值为准，从第 0 页连续铺到末页；
 * - 同页多条记录保留 [PageFlipEntry.updatedAt] 最新的一条，结果按页码升序；
 * - 没有可用缩略图的页标记为 [PageFlipCell.isPlaceholder]（纸张色骨架占位，不显示破图）；
 * - [currentPageIndex] 命中的页标记 [PageFlipCell.isCurrent]（#007AFF 1.5dp 细框高亮）；
 * - 完全没有页记录且页数未知时返回空列表（空状态）。
 */
fun buildPageFlipCells(
    entries: List<PageFlipEntry>,
    totalPages: Int,
    currentPageIndex: Int,
    hasThumbnail: (PageFlipEntry) -> Boolean = ::hasStoredThumbnail
): List<PageFlipCell> {
    if (entries.isEmpty() && totalPages <= 0) return emptyList()
    val newestByPage = entries
        .filter { it.pageIndex >= 0 }
        .sortedBy { it.updatedAt }
        .associateBy { it.pageIndex }
    val highestRecordedPage = newestByPage.keys.maxOrNull()?.plus(1) ?: 0
    val pageCount = maxOf(totalPages.coerceAtLeast(0), highestRecordedPage)
    if (pageCount <= 0) return emptyList()
    val cells = ArrayList<PageFlipCell>(pageCount)
    for (index in 0 until pageCount) {
        val recorded = newestByPage[index]
        val entry = recorded ?: PageFlipEntry(
            pageIndex = index,
            chapterTitle = "",
            locator = null,
            charOffset = 0,
            thumbnailPath = null,
            updatedAt = 0L
        )
        val thumbnailPath = recorded?.let { item ->
            item.thumbnailPath?.takeIf { it.isNotBlank() && hasThumbnail(item) }
        }
        cells.add(
            PageFlipCell(
                pageIndex = index,
                pageNumber = index + 1,
                chapterTitle = recorded?.chapterTitle?.takeIf { it.isNotBlank() },
                thumbnailPath = thumbnailPath,
                isCurrent = index == currentPageIndex,
                isPlaceholder = thumbnailPath == null,
                entry = entry
            )
        )
    }
    return cells
}

/** 点击卡片：已定位页先回调跳页（定位回调），再请求关闭总览面板；未访问骨架页禁用点击（不回调、不关闭）。 */
class PageFlipGridPresenter(
    private val onSelectPage: (PageFlipEntry) -> Unit,
    private val onDismiss: () -> Unit
) {
    fun onCellClicked(cell: PageFlipCell) {
        if (!cell.isNavigable) return
        onSelectPage(cell.entry)
        onDismiss()
    }
}
