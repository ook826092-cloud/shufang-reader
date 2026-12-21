package app.shufang.reader.shufang.feature.diagnostics.perf

/**
 * 开书与解析分段打点器（供阅读器 / 解析器在关键节点调用）。
 *
 * 用法示例：
 * ```
 * val trace = PerfBookOpenTrace.start(monitor, BookFormat.EPUB, size, words, WebViewState.COLD, bookId)
 *     ?: return
 * // 读完磁盘 → trace.markDiskReadDone()
 * // 解析完成 → trace.markParseDone()
 * // 水合完成 → trace.markHydrateDone()
 * // 首屏可见 → trace.markFirstVisibleDone(); trace.finish()
 * ```
 * 总开关关闭时 [start] 直接返回 null，调用方 `?.` 即可做到零开销。
 */
class PerfBookOpenTrace private constructor(
    private val monitor: PerfMonitor,
    private val format: BookFormat,
    private var fileSizeBytes: Long,
    private var wordCount: Long,
    private var webViewState: WebViewState,
    private val bookIdHash: String?,
    private val nanoClock: () -> Long
) {
    private val startNanos: Long = nanoClock()
    private var lastMarkNanos: Long = startNanos
    private var diskReadMs: Long = 0L
    private var parseMs: Long = 0L
    private var hydrateMs: Long = 0L
    private var firstVisibleMs: Long = 0L

    fun markDiskReadDone(): PerfBookOpenTrace {
        diskReadMs = elapsedSinceLastMark()
        return this
    }

    fun markParseDone(): PerfBookOpenTrace {
        parseMs = elapsedSinceLastMark()
        return this
    }

    fun markHydrateDone(): PerfBookOpenTrace {
        hydrateMs = elapsedSinceLastMark()
        return this
    }

    fun markFirstVisibleDone(): PerfBookOpenTrace {
        firstVisibleMs = elapsedSinceLastMark()
        return this
    }

    fun updateFileSizeBytes(fileSizeBytes: Long): PerfBookOpenTrace {
        this.fileSizeBytes = fileSizeBytes.coerceAtLeast(0L)
        return this
    }

    fun updateWordCount(wordCount: Long): PerfBookOpenTrace {
        this.wordCount = wordCount.coerceAtLeast(0L)
        return this
    }

    fun updateWebViewState(webViewState: WebViewState): PerfBookOpenTrace {
        this.webViewState = webViewState
        return this
    }

    /** 结束打点并写入监测器；[measuredTotalMs] 不为空时以其为准（不小于各阶段耗时之和）。 */
    fun finish(measuredTotalMs: Long? = null): Boolean {
        val elapsedTotal = (nanoClock() - startNanos).coerceAtLeast(0L) / NANOS_PER_MILLI
        val stageSum = diskReadMs + parseMs + hydrateMs + firstVisibleMs
        val total = maxOf(measuredTotalMs ?: elapsedTotal, stageSum)
        val record = BookOpenRecord(
            timestamp = monitor.currentTimeMillis(),
            format = format,
            fileSizeBytes = fileSizeBytes,
            wordCount = wordCount,
            webViewState = webViewState,
            diskReadMs = diskReadMs,
            parseMs = parseMs,
            hydrateMs = hydrateMs,
            firstVisibleMs = firstVisibleMs,
            totalMs = total,
            bookIdHash = bookIdHash
        )
        return monitor.recordBookOpen(record)
    }

    private fun elapsedSinceLastMark(): Long {
        val now = nanoClock()
        val delta = (now - lastMarkNanos).coerceAtLeast(0L) / NANOS_PER_MILLI
        lastMarkNanos = now
        return delta
    }

    companion object {
        private const val NANOS_PER_MILLI: Long = 1_000_000L

        fun start(
            monitor: PerfMonitor,
            format: BookFormat,
            fileSizeBytes: Long = 0L,
            wordCount: Long = 0L,
            webViewState: WebViewState = WebViewState.NONE,
            bookId: String? = null,
            nanoClock: () -> Long = { System.nanoTime() }
        ): PerfBookOpenTrace? {
            if (!monitor.isRecording) return null
            val hash = bookId?.takeIf { it.isNotBlank() }?.let { monitor.hashBookId(it) }
            return PerfBookOpenTrace(
                monitor = monitor,
                format = format,
                fileSizeBytes = fileSizeBytes.coerceAtLeast(0L),
                wordCount = wordCount.coerceAtLeast(0L),
                webViewState = webViewState,
                bookIdHash = hash,
                nanoClock = nanoClock
            )
        }
    }
}
