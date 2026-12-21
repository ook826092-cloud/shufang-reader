@file:Suppress("MagicNumber", "ReturnCount")

package app.shufang.reader.shufang.feature.pageflip

// Created by 随身书房 (2026-12-21): M3 第三枪 —— 线程安全的按权重 LRU 缓存（索引快照 / 解码位图共用）。

/**
 * 极简线程安全 LRU 缓存：访问顺序由 [LinkedHashMap]（accessOrder = true）维护，
 * 超出 [maxWeight] 时按权重淘汰最久未使用的条目。
 * 单条权重大于 [maxWeight] 时直接拒收，避免刚放入就把整池清空。
 */
class PageFlipLruCache<K : Any, V : Any>(
    private val maxWeight: Long,
    private val sizeOf: (K, V) -> Long = { _, _ -> 1L }
) {
    init {
        require(maxWeight > 0L) { "maxWeight must be positive" }
    }

    private val map = object : LinkedHashMap<K, V>(16, 0.75f, true) {}

    private var currentWeight = 0L

    val weight: Long
        @Synchronized get() = currentWeight

    val size: Int
        @Synchronized get() = map.size

    @Synchronized
    fun get(key: K): V? = map[key]

    @Synchronized
    fun put(key: K, value: V): V? {
        val newWeight = sizeOf(key, value).coerceAtLeast(0L)
        if (newWeight > maxWeight) return null
        val previous = map.remove(key)
        if (previous != null) currentWeight -= sizeOf(key, previous).coerceAtLeast(0L)
        map[key] = value
        currentWeight += newWeight
        evictOverflowLocked()
        return previous
    }

    @Synchronized
    fun remove(key: K): V? {
        val removed = map.remove(key) ?: return null
        currentWeight -= sizeOf(key, removed).coerceAtLeast(0L)
        return removed
    }

    @Synchronized
    fun clear() {
        map.clear()
        currentWeight = 0L
    }

    @Synchronized
    fun keysSnapshot(): List<K> = map.keys.toList()

    private fun evictOverflowLocked() {
        while (currentWeight > maxWeight && map.isNotEmpty()) {
            val eldestKey = map.keys.iterator().next()
            val eldestValue = map.remove(eldestKey) ?: break
            currentWeight -= sizeOf(eldestKey, eldestValue).coerceAtLeast(0L)
        }
    }
}
