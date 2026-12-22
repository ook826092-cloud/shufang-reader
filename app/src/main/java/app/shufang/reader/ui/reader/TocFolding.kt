package app.shufang.reader.ui.reader

import app.shufang.reader.util.parser.TocEntry

internal data class TocVisibleEntry(
    val sourceIndex: Int,
    val entry: TocEntry
)

internal data class TocViewportItem(
    val index: Int,
    val offset: Int,
    val size: Int
)

internal fun isTocItemVisible(
    itemIndex: Int,
    viewportStartOffset: Int,
    viewportEndOffset: Int,
    visibleItems: List<TocViewportItem>
): Boolean {
    if (itemIndex < 0) return false
    val item = visibleItems.firstOrNull { it.index == itemIndex } ?: return false
    return item.offset < viewportEndOffset && item.offset + item.size > viewportStartOffset
}

internal fun collapsedTocAncestors(
    sourceIndex: Int,
    foldGroups: Map<Int, Int>,
    collapsedGroups: Set<Int>
): Set<Int> = collapsedGroups.filterTo(mutableSetOf()) { groupIndex ->
    sourceIndex > groupIndex && sourceIndex < (foldGroups[groupIndex] ?: groupIndex + 1)
}

/**
 * Returns foldable entry indexes and the exclusive end of each entry's descendants.
 *
 * Folding is based only on the hierarchy level. This keeps the behavior consistent for
 * arbitrary parent titles instead of depending on a title keyword such as "volume".
 */
internal fun findTocFoldGroups(entries: List<TocEntry>): Map<Int, Int> = buildMap {
    entries.forEachIndexed { index, entry ->
        var endExclusive = index + 1
        while (endExclusive < entries.size) {
            val candidate = entries[endExclusive]
            if (candidate.level <= entry.level) break
            endExclusive++
        }

        if (endExclusive > index + 1) put(index, endExclusive)
    }
}

internal fun visibleTocEntries(
    entries: List<TocEntry>,
    foldGroups: Map<Int, Int>,
    collapsedGroups: Set<Int>
): List<TocVisibleEntry> = buildList {
    var hiddenUntil = 0
    entries.forEachIndexed { index, entry ->
        if (index < hiddenUntil) return@forEachIndexed

        add(TocVisibleEntry(index, entry))
        if (index in collapsedGroups) {
            hiddenUntil = maxOf(hiddenUntil, foldGroups[index] ?: index + 1)
        }
    }
}

/**
 * 倒序展示目录时保持「父项 + 子项」层级块内部顺序不变，只反转同级块的先后。
 * 平级目录（所有条目同级）即整表倒序，带卷的目录则整卷倒序。
 */
internal fun reverseTocBlocks(entries: List<TocVisibleEntry>): List<TocVisibleEntry> {
    if (entries.size <= 1) return entries
    val blocks = mutableListOf<MutableList<TocVisibleEntry>>()
    var blockRootLevel = Int.MIN_VALUE
    entries.forEach { item ->
        val level = item.entry.level.coerceAtLeast(1)
        if (blocks.isEmpty() || level <= blockRootLevel) {
            blocks += mutableListOf(item)
            blockRootLevel = level
        } else {
            blocks.last().add(item)
        }
    }
    return blocks.asReversed().flatten()
}

/**
 * 目录抽屉的展示序列：搜索时跨折叠层级匹配全部条目，否则使用可见折叠结果；
 * 两种模式均可按 [descending] 倒序展示。
 */
internal fun tocDisplayEntries(
    entries: List<TocEntry>,
    visibleEntries: List<TocVisibleEntry>,
    query: String,
    descending: Boolean
): List<TocVisibleEntry> {
    val trimmed = query.trim()
    val base = if (trimmed.isEmpty()) {
        visibleEntries
    } else {
        entries.mapIndexedNotNull { index, entry ->
            if (entry.title.contains(trimmed, ignoreCase = true)) TocVisibleEntry(index, entry) else null
        }
    }
    return if (descending) reverseTocBlocks(base) else base
}

internal fun currentTocVisibleIndex(
    entries: List<TocEntry>,
    visibleEntries: List<TocVisibleEntry>,
    foldGroups: Map<Int, Int>,
    collapsedGroups: Set<Int>,
    currentChapter: Int,
    currentAnchor: String? = null
): Int {
    val sourceIndex = if (currentAnchor != null) entries.indexOfFirst {
        it.chapterIndex == currentChapter && it.anchor == currentAnchor
    } else entries.indexOfFirst { it.chapterIndex == currentChapter }
    if (sourceIndex < 0) return -1

    val directIndex = visibleEntries.indexOfFirst { it.sourceIndex == sourceIndex }
    if (directIndex >= 0) return directIndex

    return visibleEntries.indexOfLast { visible ->
        visible.sourceIndex in collapsedGroups &&
            sourceIndex > visible.sourceIndex &&
            sourceIndex < (foldGroups[visible.sourceIndex] ?: visible.sourceIndex + 1)
    }
}
