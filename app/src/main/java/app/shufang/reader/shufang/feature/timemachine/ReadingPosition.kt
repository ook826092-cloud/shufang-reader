@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.timemachine

// Created by 随身书房 (2026-12-22): M3 #42 阅读位置撤回「时光机」—— 纯 Kotlin 核心位置模型与近邻判定。
// 不依赖 Android / Compose，方便 JVM 单测。

import kotlin.math.abs

/**
 * 格式无关的阅读位置快照。
 *
 * - [chapterIndex]：章节索引（PDF / CBZ 场景下即页索引）；
 * - [pageIndex]：章内页序（分页排版用）；
 * - [characterOffset]：章内字符偏移（EPUB / TXT / Markdown 的正文锚点）；
 * - [chapterFraction]：章内进度 0..1（连续滚动与进度条拖拽用）；
 * - [locatorJson]：阅读器引擎自己生成的定位串（EPUB / Markdown 还原用）。
 */
data class ReadingPosition(
    val chapterIndex: Int,
    val pageIndex: Int = 0,
    val characterOffset: Int? = null,
    val chapterFraction: Float? = null,
    val locatorJson: String? = null
)

/**
 * 「相邻极近位置」判定：避免一次细碎的翻页 / 同页重跳污染撤回历史。
 *
 * 判定优先级：
 * 1. 章节不同 → 一定不是同一处；
 * 2. 双方都有章内进度 → 比较进度差；
 * 3. 双方都有字符偏移 → 比较字符偏移差；
 * 4. 否则比较页序差（默认相差 1 页以内视为同一处，普通翻页不记入历史）。
 */
data class PositionProximity(
    val pageTolerance: Int = DEFAULT_PAGE_TOLERANCE,
    val characterTolerance: Int = DEFAULT_CHARACTER_TOLERANCE,
    val chapterFractionTolerance: Float = DEFAULT_CHAPTER_FRACTION_TOLERANCE
) {
    @Suppress("ComplexCondition")
    fun isNear(a: ReadingPosition, b: ReadingPosition): Boolean {
        val aFraction = a.chapterFraction
        val bFraction = b.chapterFraction
        val aChar = a.characterOffset
        val bChar = b.characterOffset
        return when {
            a.chapterIndex != b.chapterIndex -> false
            aFraction != null && bFraction != null && aFraction.isFinite() && bFraction.isFinite() ->
                abs(aFraction - bFraction) <= chapterFractionTolerance
            aChar != null && bChar != null -> abs(aChar - bChar) <= characterTolerance
            else -> abs(a.pageIndex - b.pageIndex) <= pageTolerance
        }
    }

    companion object {
        const val DEFAULT_PAGE_TOLERANCE = 1
        const val DEFAULT_CHARACTER_TOLERANCE = 64
        const val DEFAULT_CHAPTER_FRACTION_TOLERANCE = 0.01f
    }
}
