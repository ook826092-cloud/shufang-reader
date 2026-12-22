@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.ui.reader

// Created by 随身书房 (2026-12-22): M3 #42 阅读器与时光机核心之间的小桥（位置换算 + 比例兜底）。
// 纯 JVM 可测：不依赖 Compose / Android View。

import app.shufang.reader.shufang.feature.timemachine.ReadingPosition
import org.json.JSONObject

/** 把阅读器现有的位置快照转换成时光机的格式无关位置。 */
internal fun ReaderLinkLocation.toReadingPosition(): ReadingPosition = ReadingPosition(
    chapterIndex = chapterIndex.coerceAtLeast(0),
    pageIndex = pageIndex.coerceAtLeast(0),
    characterOffset = characterOffset?.takeIf { it >= 0 },
    chapterFraction = chapterFraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f),
    locatorJson = locatorJson?.takeIf { it.isNotBlank() }
)

/**
 * 从位置快照推导 Markdown 引擎的全局滚动比例（0..1）。
 * 优先章内进度，其次定位串里的 progression，最后按字符偏移 / 全文长度折算。
 */
internal fun readingPositionRatio(position: ReadingPosition, textLength: Int): Float {
    val fraction = position.chapterFraction?.takeIf { it.isFinite() }
    val locator = position.locatorJson?.let { runCatching { JSONObject(it) }.getOrNull() }
    val progression = locator?.optDouble("progression", Double.NaN)?.takeIf { it.isFinite() }
    val locatorOffset = locator?.takeIf { it.has("textPosition") }
        ?.optInt("textPosition", -1)?.takeIf { it >= 0 }
    val offset = position.characterOffset?.takeIf { it >= 0 } ?: locatorOffset
    return when {
        fraction != null -> fraction.coerceIn(0f, 1f)
        progression != null -> progression.toFloat().coerceIn(0f, 1f)
        offset != null && textLength > 0 -> (offset.toFloat() / textLength.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }
}
