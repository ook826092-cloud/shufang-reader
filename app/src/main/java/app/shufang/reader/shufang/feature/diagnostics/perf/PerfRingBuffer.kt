package app.shufang.reader.shufang.feature.diagnostics.perf

/**
 * 线程安全的有界环形缓冲：容量满时淘汰最旧条目，防 OOM。
 * 所有方法轻量、无锁外分配；总开关关闭时调用方不会写入。
 */
class PerfRingBuffer<T>(val capacity: Int) {

    init {
        require(capacity > 0) { "capacity must be positive" }
    }

    private val lock = Any()
    private val items = ArrayDeque<T>()
    private var totalAddedCount: Long = 0L
    private var evictedCount: Long = 0L

    /** 写入一条；超出容量时挤掉最旧一条。 */
    fun add(item: T) {
        synchronized(lock) {
            if (items.size >= capacity) {
                items.removeFirst()
                evictedCount += 1
            }
            items.addLast(item)
            totalAddedCount += 1
        }
    }

    /** 返回从旧到新的快照副本。 */
    fun snapshot(): List<T> = synchronized(lock) { items.toList() }

    fun size(): Int = synchronized(lock) { items.size }

    fun isEmpty(): Boolean = synchronized(lock) { items.isEmpty() }

    /** 历史累计写入条数（含已被淘汰的）。 */
    fun totalAdded(): Long = synchronized(lock) { totalAddedCount }

    /** 历史累计被淘汰条数。 */
    fun evicted(): Long = synchronized(lock) { evictedCount }

    /** 清空条目，保留容量与历史统计清零。 */
    fun clear() {
        synchronized(lock) {
            items.clear()
        }
    }

    /** 完全重置（清空条目与累计计数）。 */
    fun reset() {
        synchronized(lock) {
            items.clear()
            totalAddedCount = 0L
            evictedCount = 0L
        }
    }
}
