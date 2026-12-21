@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.pageflip

// Created by 随身书房 (2026-12-21): M3 第三枪 —— 章节缩略图网格总览（Page Flip）数据模型与排版样式指纹。
// 纯 Kotlin / 零 Android 依赖，可直接在 JVM 单测中断言。

import java.security.MessageDigest

/**
 * 页面索引主键：同一本书在不同排版样式（字号 / 行距 / 字体 / 主题 / 视口）下互不串页。
 * `styleHash` 变化即视为一套全新快照，旧样式自动失效并在下次落盘时清理。
 */
data class PageFlipKey(
    val bookId: String,
    val styleHash: String
) {
    /** 索引文件名主干（磁盘安全：bookId / styleHash 均经 SHA-256 摘要）。 */
    val indexFileStem: String
        get() = "${bookToken(bookId)}_${styleToken(styleHash)}"
}

/**
 * 单页索引条目。
 *
 * @param pageIndex 0 起始的全局页序号
 * @param chapterTitle 所属章节标题（可为空）
 * @param locator EPUB CFI 或等价分页定位串（未记录的页为 null）
 * @param charOffset 页首字符偏移（TXT / Markdown / 重排 EPUB 兜底定位）
 * @param thumbnailPath 本地轻量 WebP 缩略图绝对路径（未生成时为 null）
 * @param updatedAt 最近一次写入的 epoch 毫秒
 */
data class PageFlipEntry(
    val pageIndex: Int,
    val chapterTitle: String,
    val locator: String?,
    val charOffset: Int,
    val thumbnailPath: String?,
    val updatedAt: Long
)

/** 某 `(bookId, styleHash)` 下的完整索引快照。 */
data class PageFlipSnapshot(
    val key: PageFlipKey,
    val entries: List<PageFlipEntry> = emptyList(),
    val totalPages: Int = 0,
    val updatedAt: Long = 0L
) {
    /** 已知页数（取总页数与已记录最大页序的较大值）。 */
    val pageCount: Int
        get() = maxOf(totalPages.coerceAtLeast(0), entries.maxOfOrNull { it.pageIndex + 1 } ?: 0)

    fun entry(pageIndex: Int): PageFlipEntry? = entries.firstOrNull { it.pageIndex == pageIndex }
}

/**
 * 翻页停稳后交给 [PageFlipSnapshotRecorder] 的单页轻量元数据（不含 Bitmap，不常驻页面快照）。
 */
data class PageFlipPage(
    val pageIndex: Int,
    val chapterTitle: String = "",
    val locator: String? = null,
    val charOffset: Int = 0,
    val totalPages: Int? = null
)

/** 排版样式指纹输入：任何一项变化都会让旧缩略图索引失效。 */
data class PageFlipStyleSpec(
    val fontSizeSp: Float,
    val lineHeightMultiplier: Float,
    val letterSpacingSp: Float = 0f,
    val fontFamilyKey: String = "default",
    val themeKey: String = "light",
    val viewportWidthPx: Int = 0,
    val viewportHeightPx: Int = 0,
    val layoutVersion: Int = PAGE_FLIP_LAYOUT_VERSION
)

const val PAGE_FLIP_LAYOUT_VERSION: Int = 1

/** 生成稳定的 16 位十六进制样式指纹（SHA-256 截断，跨进程 / 跨设备一致）。 */
fun pageFlipStyleHash(spec: PageFlipStyleSpec): String {
    val payload = buildString {
        append("pageflip-v").append(spec.layoutVersion)
        append("|fontSize=").append(spec.fontSizeSp)
        append("|lineHeight=").append(spec.lineHeightMultiplier)
        append("|letterSpacing=").append(spec.letterSpacingSp)
        append("|font=").append(spec.fontFamilyKey)
        append("|theme=").append(spec.themeKey)
        append("|viewport=").append(spec.viewportWidthPx).append('x').append(spec.viewportHeightPx)
    }
    return sha256Hex(payload).take(STYLE_HASH_LENGTH)
}

/** 快捷构造 `(bookId, styleHash)` 索引键。 */
fun pageFlipKey(bookId: String, spec: PageFlipStyleSpec): PageFlipKey =
    PageFlipKey(bookId, pageFlipStyleHash(spec))

private const val STYLE_HASH_LENGTH = 16
private const val BOOK_TOKEN_LENGTH = 20
private const val STYLE_TOKEN_LENGTH = 16
private val HEX_DIGITS = "0123456789abcdef".toCharArray()

internal fun bookToken(bookId: String): String = sha256Hex("book:$bookId").take(BOOK_TOKEN_LENGTH)

internal fun styleToken(styleHash: String): String = sha256Hex("style:$styleHash").take(STYLE_TOKEN_LENGTH)

internal fun sha256Hex(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    val out = StringBuilder(digest.size * 2)
    for (byte in digest) {
        val unsigned = byte.toInt() and 0xFF
        out.append(HEX_DIGITS[unsigned ushr 4])
        out.append(HEX_DIGITS[unsigned and 0x0F])
    }
    return out.toString()
}
