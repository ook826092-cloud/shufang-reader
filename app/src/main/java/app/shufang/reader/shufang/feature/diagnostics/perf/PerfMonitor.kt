@file:Suppress("LongParameterList", "MagicNumber", "TooManyFunctions", "ReturnCount")

package app.shufang.reader.shufang.feature.diagnostics.perf

import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/** 性能监测配置：环形缓冲容量、慢操作阈值（ms）与低内存水位（字节）。 */
data class PerfConfig(
    val maxStartups: Int = DEFAULT_MAX_STARTUPS,
    val maxBookOpens: Int = DEFAULT_MAX_BOOK_OPENS,
    val maxFrameSamples: Int = DEFAULT_MAX_FRAME_SAMPLES,
    val maxMemories: Int = DEFAULT_MAX_MEMORIES,
    val maxStalls: Int = DEFAULT_MAX_STALLS,
    val maxNetwork: Int = DEFAULT_MAX_NETWORK,
    val maxThermal: Int = DEFAULT_MAX_THERMAL,
    val slowFrameThresholdMs: Long = DEFAULT_SLOW_FRAME_THRESHOLD_MS,
    val mainThreadBlockThresholdMs: Long = DEFAULT_MAIN_THREAD_BLOCK_THRESHOLD_MS,
    val slowIoThresholdMs: Long = DEFAULT_SLOW_IO_THRESHOLD_MS,
    val lowMemoryWatermarkBytes: Long = PerfStatistics.DEFAULT_LOW_MEMORY_WATERMARK_BYTES
) {
    companion object {
        const val DEFAULT_MAX_STARTUPS: Int = 16
        const val DEFAULT_MAX_BOOK_OPENS: Int = 64
        const val DEFAULT_MAX_FRAME_SAMPLES: Int = 1200
        const val DEFAULT_MAX_MEMORIES: Int = 120
        const val DEFAULT_MAX_STALLS: Int = 128
        const val DEFAULT_MAX_NETWORK: Int = 128
        const val DEFAULT_MAX_THERMAL: Int = 64
        const val DEFAULT_SLOW_FRAME_THRESHOLD_MS: Long = 100L
        const val DEFAULT_MAIN_THREAD_BLOCK_THRESHOLD_MS: Long = 100L
        const val DEFAULT_SLOW_IO_THRESHOLD_MS: Long = 50L
    }
}

/** 六大维度当前快照（不可变，供 UI 与导出使用）。 */
data class PerfMonitorSnapshot(
    val enabled: Boolean,
    val recording: Boolean,
    val gateOpen: Boolean,
    val timestamp: Long,
    val startups: List<StartupRecord>,
    val bookOpens: List<BookOpenRecord>,
    val frameSamples: List<FrameSample>,
    val memories: List<MemorySnapshot>,
    val stalls: List<StallRecord>,
    val network: List<NetworkTimingRecord>,
    val thermal: List<ThermalRecord>,
    val frameStats: FrameStats,
    val slowFrameCount: Long,
    val mainThreadBlockCount: Long,
    val slowIoCount: Long
) {
    val latestStartup: StartupRecord? get() = startups.lastOrNull()
    val latestBookOpen: BookOpenRecord? get() = bookOpens.lastOrNull()
    val latestMemory: MemorySnapshot? get() = memories.lastOrNull()
    val latestStall: StallRecord? get() = stalls.lastOrNull()
    val latestNetwork: NetworkTimingRecord? get() = network.lastOrNull()
    val latestThermal: ThermalRecord? get() = thermal.lastOrNull()

    val totalBufferedRecords: Int
        get() = startups.size + bookOpens.size + frameSamples.size + memories.size +
            stalls.size + network.size + thermal.size
}

/**
 * 六维全景真机性能监测核心（100% 纯 Kotlin，可纯 JVM 单测）。
 *
 * - 总开关默认 `false`：所有 record 入口第一行判断 [isRecording]，关闭时直接返回 false，
 *   不分配记录、不写文件、不触碰缓冲；[externalGate] 可接日志中心总开关（关闭时同样零记录）。
 * - 开启后全部先写入有界环形缓冲（防 OOM），并以低采样异步 NDJSON 落盘（[PerfAsyncWriter]）。
 * - 所有文本字段入库前均经 [PerfRedactor] 脱敏；开书记录从不保存书名，只保存不可逆哈希。
 */
class PerfMonitor(
    val config: PerfConfig = PerfConfig(),
    private val settingsStore: PerfSettingsStore? = null,
    val redactor: PerfRedactor = PerfRedactor(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val externalGate: () -> Boolean = { true },
    private val asyncWriter: PerfAsyncWriter? = null,
    initialSettings: PerfMonitorSettings? = null
) {

    @Volatile
    private var settings: PerfMonitorSettings = initialSettings ?: settingsStore?.load() ?: PerfMonitorSettings()

    private val startups = PerfRingBuffer<StartupRecord>(config.maxStartups)
    private val bookOpens = PerfRingBuffer<BookOpenRecord>(config.maxBookOpens)
    private val frameSamples = PerfRingBuffer<FrameSample>(config.maxFrameSamples)
    private val memories = PerfRingBuffer<MemorySnapshot>(config.maxMemories)
    private val stalls = PerfRingBuffer<StallRecord>(config.maxStalls)
    private val networkRecords = PerfRingBuffer<NetworkTimingRecord>(config.maxNetwork)
    private val thermalRecords = PerfRingBuffer<ThermalRecord>(config.maxThermal)

    private val frameLock = Any()
    private var totalFrames = 0L
    private var jankFrames = 0L
    private var consecutiveJank = 0
    private var maxConsecutiveJank = 0
    private var currentRefreshHz = PerfStatistics.DEFAULT_REFRESH_HZ

    private val slowFrameCount = AtomicLong(0L)
    private val mainThreadBlockCount = AtomicLong(0L)
    private val slowIoCount = AtomicLong(0L)

    val isEnabled: Boolean get() = settings.enabled
    val isRecording: Boolean get() = settings.enabled && externalGate()

    /** 总开关：持久化并在关闭后立即停止所有记录。 */
    fun setEnabled(enabled: Boolean) {
        if (settings.enabled == enabled) return
        settings = settings.copy(enabled = enabled)
        settingsStore?.save(settings)
    }

    fun currentTimeMillis(): Long = clock()

    fun hashBookId(rawBookId: String): String = redactor.hashBookId(rawBookId)

    // ─── 维一：启动耗时 ───

    fun recordStartup(kind: StartupKind, ttidMs: Long, ttfdMs: Long): Boolean {
        if (!isRecording) return false
        return recordStartupInternal(StartupRecord(clock(), kind, ttidMs.coerceAtLeast(0L), ttfdMs.coerceAtLeast(0L)))
    }

    fun recordStartup(record: StartupRecord): Boolean {
        if (!isRecording) return false
        return recordStartupInternal(
            record.copy(ttidMs = record.ttidMs.coerceAtLeast(0L), ttfdMs = record.ttfdMs.coerceAtLeast(0L))
        )
    }

    private fun recordStartupInternal(record: StartupRecord): Boolean {
        startups.add(record)
        submitAsync(record.toJsonLine())
        return true
    }

    // ─── 维二：开书与解析耗时 ───

    fun recordBookOpen(record: BookOpenRecord): Boolean {
        if (!isRecording) return false
        val sanitized = record.copy(
            fileSizeBytes = record.fileSizeBytes.coerceAtLeast(0L),
            wordCount = record.wordCount.coerceAtLeast(0L),
            diskReadMs = record.diskReadMs.coerceAtLeast(0L),
            parseMs = record.parseMs.coerceAtLeast(0L),
            hydrateMs = record.hydrateMs.coerceAtLeast(0L),
            firstVisibleMs = record.firstVisibleMs.coerceAtLeast(0L),
            totalMs = record.totalMs.coerceAtLeast(0L),
            bookIdHash = sanitizeBookIdHash(record.bookIdHash)
        )
        bookOpens.add(sanitized)
        submitAsync(sanitized.toJsonLine())
        return true
    }

    /** 仅当原始标识不是 16 位十六进制哈希时才重新哈希，防止调用方误传书名。 */
    private fun sanitizeBookIdHash(value: String?): String? {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return redactor.ensureBookIdHash(trimmed)
    }

    // ─── 维三：渲染掉帧 ───

    /**
     * 记录一帧耗时（ms）。[refreshHz] 传 0 或非法值时沿用上次刷新率（默认 60 Hz）。
     * 超过单帧预算计为掉帧帧；超过慢帧阈值（默认 100 ms）同时写入慢帧摘要。
     */
    fun recordFrame(durationMs: Double, refreshHz: Float = 0f): Boolean {
        if (!isRecording) return false
        if (!durationMs.isFinite() || durationMs <= 0.0) return false
        val hz = if (refreshHz.isFinite() && refreshHz > 1f) refreshHz else currentRefreshHz
        val jank = PerfStatistics.isJankFrame(durationMs, hz)
        val slow = durationMs > config.slowFrameThresholdMs
        val now = clock()
        synchronized(frameLock) {
            currentRefreshHz = PerfStatistics.normalizeRefreshHz(hz)
            totalFrames += 1L
            if (jank) {
                jankFrames += 1L
                consecutiveJank += 1
                if (consecutiveJank > maxConsecutiveJank) maxConsecutiveJank = consecutiveJank
            } else {
                consecutiveJank = 0
            }
            frameSamples.add(FrameSample(now, durationMs, currentRefreshHz))
        }
        if (slow) {
            slowFrameCount.incrementAndGet()
            appendStall(
                StallRecord(
                    timestamp = now,
                    kind = StallKind.SLOW_FRAME,
                    category = null,
                    operation = SLOW_FRAME_OPERATION,
                    durationMs = durationMs.toLong(),
                    thresholdMs = config.slowFrameThresholdMs,
                    summary = ""
                )
            )
        }
        return true
    }

    // ─── 维四：内存与 GC ───

    fun recordMemory(reading: PerfMemoryReading): Boolean {
        if (!isRecording) return false
        val low = PerfStatistics.isLowMemoryWatermark(
            availableBytes = reading.availableBytes,
            systemLowMemory = reading.systemLowMemory,
            watermarkBytes = config.lowMemoryWatermarkBytes
        )
        val snapshot = MemorySnapshot(
            timestamp = clock(),
            javaHeapUsedBytes = reading.javaHeapUsedBytes.coerceAtLeast(0L),
            javaHeapMaxBytes = reading.javaHeapMaxBytes.coerceAtLeast(0L),
            nativeHeapUsedBytes = reading.nativeHeapUsedBytes.coerceAtLeast(0L),
            availableBytes = reading.availableBytes.coerceAtLeast(0L),
            totalBytes = reading.totalBytes.coerceAtLeast(0L),
            lowMemory = low,
            gcCount = reading.gcCount.coerceAtLeast(0L),
            gcTimeMs = reading.gcTimeMs.coerceAtLeast(0L)
        )
        memories.add(snapshot)
        submitAsync(snapshot.toJsonLine())
        return true
    }

    // ─── 维五：主线程卡顿与慢 I/O ───

    /**
     * 记录卡顿 / 慢操作：未超过对应阈值返回 false（不写入）。
     * operation 与 summary 入库前脱敏。
     */
    fun recordStall(
        kind: StallKind,
        operation: String,
        durationMs: Long,
        summary: String = "",
        category: SlowIoCategory? = null
    ): Boolean {
        if (!isRecording) return false
        val threshold = thresholdFor(kind)
        if (durationMs <= threshold) return false
        val sanitizedOperation = redactor.sanitizeText(operation, PerfRedactor.OPERATION_LIMIT)
        val sanitizedSummary = redactor.sanitizeText(summary, PerfRedactor.DEFAULT_TEXT_LIMIT)
        val record = StallRecord(
            timestamp = clock(),
            kind = kind,
            category = if (kind == StallKind.SLOW_IO) category else null,
            operation = sanitizedOperation,
            durationMs = durationMs,
            thresholdMs = threshold,
            summary = sanitizedSummary
        )
        countStall(kind)
        appendStall(record)
        return true
    }

    fun recordMainThreadBlock(durationMs: Long, stackSummary: String): Boolean =
        recordStall(StallKind.MAIN_THREAD_BLOCK, MAIN_THREAD_OPERATION, durationMs, stackSummary)

    fun recordSlowIo(
        category: SlowIoCategory,
        operation: String,
        durationMs: Long,
        summary: String = ""
    ): Boolean = recordStall(StallKind.SLOW_IO, operation, durationMs, summary, category)

    fun summarizeStack(frames: Array<StackTraceElement>): String = redactor.formatStackSummary(frames)

    private fun appendStall(record: StallRecord) {
        stalls.add(record)
        submitAsync(record.toJsonLine())
    }

    private fun countStall(kind: StallKind) {
        when (kind) {
            StallKind.SLOW_FRAME -> slowFrameCount.incrementAndGet()
            StallKind.MAIN_THREAD_BLOCK -> mainThreadBlockCount.incrementAndGet()
            StallKind.SLOW_IO -> slowIoCount.incrementAndGet()
        }
    }

    private fun thresholdFor(kind: StallKind): Long = when (kind) {
        StallKind.SLOW_FRAME -> config.slowFrameThresholdMs
        StallKind.MAIN_THREAD_BLOCK -> config.mainThreadBlockThresholdMs
        StallKind.SLOW_IO -> config.slowIoThresholdMs
    }

    // ─── 维六：网络与发热降频 ───

    fun recordNetwork(record: NetworkTimingRecord): Boolean {
        if (!isRecording) return false
        val sanitized = record.copy(
            method = record.method.uppercase(Locale.ROOT).take(PerfRedactor.METHOD_LIMIT),
            host = redactor.sanitizeHost(record.host),
            path = redactor.sanitizeText(record.path, PerfRedactor.PATH_LIMIT),
            protocolName = record.protocolName?.let { redactor.sanitizeText(it, PerfRedactor.PROTOCOL_LIMIT) },
            errorSummary = record.errorSummary?.let { redactor.sanitizeText(it, PerfRedactor.DEFAULT_TEXT_LIMIT) },
            dnsMs = record.dnsMs?.coerceAtLeast(0L),
            connectMs = record.connectMs?.coerceAtLeast(0L),
            tlsMs = record.tlsMs?.coerceAtLeast(0L),
            sendMs = record.sendMs?.coerceAtLeast(0L),
            ttfbMs = record.ttfbMs?.coerceAtLeast(0L),
            transferMs = record.transferMs?.coerceAtLeast(0L),
            totalMs = record.totalMs.coerceAtLeast(0L)
        )
        networkRecords.add(sanitized)
        submitAsync(sanitized.toJsonLine())
        return true
    }

    fun recordThermal(status: Int): Boolean {
        if (!isRecording) return false
        val clamped = ThermalStatuses.clamp(status)
        val record = ThermalRecord(clock(), clamped, ThermalStatuses.isThrottling(clamped))
        thermalRecords.add(record)
        submitAsync(record.toJsonLine())
        return true
    }

    // ─── 快照 / 清空 / 释放 ───

    /** 读取当前快照（不产生磁盘写入）。 */
    fun snapshot(): PerfMonitorSnapshot {
        val samples: List<FrameSample>
        val total: Long
        val jank: Long
        val longest: Int
        val hz: Float
        synchronized(frameLock) {
            samples = frameSamples.snapshot()
            total = totalFrames
            jank = jankFrames
            longest = maxConsecutiveJank
            hz = currentRefreshHz
        }
        val stats = PerfStatistics.computeFrameStats(samples, total, jank, longest, hz)
        return PerfMonitorSnapshot(
            enabled = settings.enabled,
            recording = isRecording,
            gateOpen = externalGate(),
            timestamp = clock(),
            startups = startups.snapshot(),
            bookOpens = bookOpens.snapshot(),
            frameSamples = samples,
            memories = memories.snapshot(),
            stalls = stalls.snapshot(),
            network = networkRecords.snapshot(),
            thermal = thermalRecords.snapshot(),
            frameStats = stats,
            slowFrameCount = slowFrameCount.get(),
            mainThreadBlockCount = mainThreadBlockCount.get(),
            slowIoCount = slowIoCount.get()
        )
    }

    /** 清空全部缓冲、计数与会话落盘文件（用户显式操作）。 */
    fun clear() {
        synchronized(frameLock) {
            frameSamples.reset()
            totalFrames = 0L
            jankFrames = 0L
            consecutiveJank = 0
            maxConsecutiveJank = 0
        }
        startups.reset()
        bookOpens.reset()
        memories.reset()
        stalls.reset()
        networkRecords.reset()
        thermalRecords.reset()
        slowFrameCount.set(0L)
        mainThreadBlockCount.set(0L)
        slowIoCount.set(0L)
        asyncWriter?.clear()
    }

    fun close() {
        asyncWriter?.close()
    }

    private fun submitAsync(jsonLine: String) {
        asyncWriter?.submit(jsonLine)
    }

    companion object {
        private const val SLOW_FRAME_OPERATION = "frame"
        private const val MAIN_THREAD_OPERATION = "main_thread"
    }
}
