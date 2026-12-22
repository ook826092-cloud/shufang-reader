@file:Suppress("MagicNumber", "LongParameterList")

package app.shufang.reader.ui.reader

// Created by 随身书房 (2026-12-22): M3 第三枪接线 —— 阅读器与 Page Flip 缩略图网格的小桥。
// 纯逻辑（可 JVM 单测）：分页定位串编解码、样式指纹输入、全局页码与总页数换算。

import android.graphics.Bitmap
import app.shufang.reader.shufang.feature.pageflip.PageFlipKey
import app.shufang.reader.shufang.feature.pageflip.PageFlipStyleSpec
import app.shufang.reader.shufang.feature.pageflip.ReleasablePageFlipThumbnailProvider
import app.shufang.reader.shufang.feature.pageflip.pageFlipStyleHash
import org.json.JSONObject

private const val INVALID_INDEX = -1

/** 从 Page Flip 条目的 locator 还原出的阅读器目标页。 */
internal data class ReaderPageFlipTarget(
    val chapterIndex: Int,
    val pageIndex: Int
)

/** Page Flip 条目定位串：记录章节索引与章内页序号（不依赖额外 CFI 解析）。 */
internal fun readerPageFlipLocator(chapterIndex: Int, pageIndex: Int): String =
    JSONObject().put("chapter", chapterIndex.coerceAtLeast(0)).put("page", pageIndex.coerceAtLeast(0)).toString()

internal fun readerPageFlipTarget(locator: String?): ReaderPageFlipTarget? {
    if (locator.isNullOrBlank()) return null
    return runCatching {
        val json = JSONObject(locator)
        val chapter = json.optInt("chapter", INVALID_INDEX)
        val page = json.optInt("page", INVALID_INDEX)
        if (chapter < 0 || page < 0) null else ReaderPageFlipTarget(chapter, page)
    }.getOrNull()
}

/** 排版样式指纹输入：字号 / 行距 / 字距 / 字体 / 主题 / 视口任一变化即换一套缩略图快照。 */
internal fun readerPageFlipSpec(
    fontSizeSp: Float,
    lineHeightMultiplier: Float,
    letterSpacingSp: Float,
    fontType: String,
    customFontPath: String?,
    themeKey: String,
    nightDisplay: Boolean,
    viewportWidthPx: Int,
    viewportHeightPx: Int
): PageFlipStyleSpec = PageFlipStyleSpec(
    fontSizeSp = fontSizeSp,
    lineHeightMultiplier = lineHeightMultiplier,
    letterSpacingSp = letterSpacingSp,
    fontFamilyKey = if (customFontPath.isNullOrBlank()) fontType else "$fontType:$customFontPath",
    themeKey = "$themeKey:${if (nightDisplay) "dark" else "light"}",
    viewportWidthPx = viewportWidthPx,
    viewportHeightPx = viewportHeightPx
)

internal fun readerPageFlipKey(bookId: String, spec: PageFlipStyleSpec): PageFlipKey =
    PageFlipKey(bookId, pageFlipStyleHash(spec))

/** 全书 0 起始页码；全书分页尚未全部确认时退回引擎自己的全局页码。 */
internal fun readerPageFlipIndex(
    pages: ReaderBookPages,
    chapterIndex: Int,
    pageIndex: Int,
    fallback: Int
): Int = pages.pageNumber(chapterIndex, pageIndex)?.minus(1) ?: fallback.coerceAtLeast(0)

internal fun readerPageFlipTotalPages(pages: ReaderBookPages): Int = pages.totalPages ?: 0

/** Wraps a frame already captured on the settle frame so Page Flip can encode it off the main thread. */
internal class PageFlipFixedThumbnailProvider(private val bitmap: Bitmap) : ReleasablePageFlipThumbnailProvider {
    private var consumed = false

    /** One-shot: the caller owns the bitmap until it is encoded and recycled. */
    override suspend fun capture(): Bitmap? {
        if (consumed) return null
        consumed = true
        return bitmap.takeUnless { it.isRecycled }
    }

    override fun release() {
        if (!consumed) consumed = true
        if (!bitmap.isRecycled) runCatching { bitmap.recycle() }
    }
}
