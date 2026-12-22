@file:Suppress("TooManyFunctions")
package app.shufang.reader.shufang.feature.diagnostics

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** 双日志通道：网络请求日志 / 应用业务报错日志。 */
enum class LogChannel(val dirName: String, val displayName: String) {
    REQUEST("requests", "网络请求"),
    ERROR("errors", "应用报错")
}

/** 引擎当前快照，供 UI 顶部「当前日志」卡片使用。 */
data class LogEngineStats(
    val totalBytes: Long = 0L,
    val requestCount: Int = 0,
    val errorCount: Int = 0,
    val segmentCount: Int = 0,
    val lastEntryAt: Long? = null
)

/**
 * 双日志持久化与保留引擎（纯 Kotlin，线程安全）。
 *
 * 存储结构：
 * ```
 * <rootDir>/requests/00000001.ndjson   // 每行一条 JSON，首字段 "ts": <epochMs>
 * <rootDir>/errors/00000001.ndjson
 * ```
 * 每个分片默认不超过 [segmentMaxBytes]（256 KB），顺序追加；分片内条目按时间先后 FIFO。
 *
 * 关键保证：
 * - 总开关关闭时 `append()` 在拿到锁之前就返回 false，**不建目录、不写文件**。
 * - 开启且未设置天数/大小上限时永久保留。
 * - 仅设置天数：按时间戳删除 `ts < now - days` 的旧条目（跨分片分界时只裁剪旧行）。
 * - 仅设置大小：从全局最旧分片/条目开始 FIFO 删除，直到总量不超过上限。
 * - 两项同时设置：每次写入/改策略后同时检查两条规则（OR 触发，先到先删）。
 * - 所有文件流均用 `use {}` 关闭；原子重写走同目录临时文件 + `Files.move`。
 * - I/O 失败不会向业务抛异常，而是写入 [lastError] 供诊断界面/单测断言。
 */
class LogRetentionEngine(
    private val rootDir: File,
    initialPolicy: LogRetentionPolicy = LogRetentionPolicy.DEFAULT,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val segmentMaxBytes: Long = DEFAULT_SEGMENT_MAX_BYTES,
    private val lineTimestampParser: (String) -> Long? = ::extractTimestampFromJsonLine,
    dailyRotator: DailyLogRotator? = null
) {
    companion object {
        const val DEFAULT_SEGMENT_MAX_BYTES: Long = 256L * 1024L
        const val SEGMENT_SUFFIX: String = ".ndjson"
        const val DAILY_DIR_NAME: String = "daily"
        private const val TS_PATTERN = "\"ts\"\\s*:\\s*(\\d{1,16})"
        private val TS_REGEX = Regex(TS_PATTERN)

        /** 从 NDJSON 行中提取首字段 `"ts": 毫秒时间戳`。 */
        fun extractTimestampFromJsonLine(line: String): Long? =
            TS_REGEX.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    private data class SegmentMeta(
        val file: File,
        val channel: LogChannel,
        val seq: Long,
        var sizeBytes: Long,
        var lineCount: Int,
        var minTs: Long,
        var maxTs: Long
    )

    private val dailyArchive: DailyLogRotator = dailyRotator ?: DailyLogRotator(
        rootDir = File(rootDir, DAILY_DIR_NAME),
        initialRetentionDays = initialPolicy.normalized().retentionDays
            ?: DailyLogRotator.DEFAULT_RETENTION_DAYS,
        clock = clock
    )
    private val lock = Any()
    private val segments = ArrayList<SegmentMeta>()
    private val nextSeq = HashMap<LogChannel, Long>()
    private var loaded = false

    @Volatile
    private var currentPolicy: LogRetentionPolicy = initialPolicy.normalized()

    /** 保留策略（可在任意线程读取；关闭时为默认策略）。 */
    val policy: LogRetentionPolicy
        get() = currentPolicy

    /** 最近一次被捕获并由引擎记录下来的 I/O 错误（不抛出、不静默）。 */
    @Volatile
    var lastError: String? = null
        private set

    /**
     * 更新保留策略。开启或收紧规则时立即清理已有日志；关闭时只改标记、不写磁盘。
     */
    fun updatePolicy(policy: LogRetentionPolicy) {
        val normalized = policy.normalized()
        synchronized(lock) {
            currentPolicy = normalized
            dailyArchive.updateRetentionDays(
                normalized.retentionDays ?: DailyLogRotator.DEFAULT_RETENTION_DAYS
            )
            if (!normalized.enabled) return
            try {
                ensureLoadedLocked()
                enforcePolicyLocked(clock())
                dailyArchive.cleanupExpired()
            } catch (e: IOException) {
                lastError = "updatePolicy failed: ${e.javaClass.simpleName}: ${e.message}"
            }
        }
    }

    /**
     * 追加一条日志。总开关关闭时零磁盘写入（直接返回 false）。
     *
     * @param channel 通道（请求 / 报错）
     * @param timestamp 条目时间（epoch ms，同时用于按时间清理）
     * @param jsonLine 单行 JSON 载荷（首字段须为 `"ts":timestamp`）
     * @return 是否成功写入
     */
    fun append(channel: LogChannel, timestamp: Long, jsonLine: String): Boolean {
        // 无锁快速路径：总开关关闭时零磁盘写入、极低开销。
        if (!currentPolicy.enabled) return false
        val normalizedLine = jsonLine.replace('\n', ' ').replace('\r', ' ').trim()
        if (normalizedLine.isEmpty()) return false

        synchronized(lock) {
            if (!currentPolicy.enabled) return false
            return try {
                ensureLoadedLocked()
                val payload = (normalizedLine + "\n").toByteArray(Charsets.UTF_8)
                val meta = activeSegmentLocked(channel, payload.size.toLong())
                FileOutputStream(meta.file, true).use { output ->
                    output.write(payload)
                }
                meta.sizeBytes += payload.size
                if (meta.lineCount == 0) {
                    meta.minTs = timestamp
                    meta.maxTs = timestamp
                } else {
                    meta.minTs = minOf(meta.minTs, timestamp)
                    meta.maxTs = maxOf(meta.maxTs, timestamp)
                }
                meta.lineCount += 1
                enforcePolicyLocked(clock())
                dailyArchive.append(DailyLogSummarizer.summarize(channel, timestamp, normalizedLine), timestamp)
                true
            } catch (e: IOException) {
                lastError = "append failed: ${e.javaClass.simpleName}: ${e.message}"
                false
            } catch (e: SecurityException) {
                lastError = "append failed: ${e.javaClass.simpleName}: ${e.message}"
                false
            }
        }
    }

    /**
     * 读取某通道的日志行（最旧 → 最新）。最多返回最新的 [limit] 条。
     */
    fun readAll(channel: LogChannel, limit: Int = Int.MAX_VALUE): List<String> {
        if (limit <= 0) return emptyList()
        synchronized(lock) {
            try {
                ensureLoadedLocked()
            } catch (e: IOException) {
                lastError = "read failed: ${e.javaClass.simpleName}: ${e.message}"
                return emptyList()
            }
            val channelSegments = segments.filter { it.channel == channel }.sortedBy { it.seq }
            val newestFirst = ArrayList<String>()
            for (meta in channelSegments.asReversed()) {
                if (newestFirst.size >= limit) break
                val remaining = limit - newestFirst.size
                val tail = try {
                    ReverseTailLogReader.readLastLines(meta.file, remaining)
                } catch (e: IOException) {
                    lastError = "read segment failed: ${e.javaClass.simpleName}: ${e.message}"
                    emptyList()
                } catch (e: SecurityException) {
                    lastError = "read segment failed: ${e.javaClass.simpleName}: ${e.message}"
                    emptyList()
                }
                newestFirst.addAll(tail)
            }
            newestFirst.reverse()
            return newestFirst
        }
    }

    /** 当前统计快照（关闭状态下只读已有文件，不产生写入）。 */
    fun stats(): LogEngineStats {
        synchronized(lock) {
            try {
                ensureLoadedLocked()
            } catch (e: IOException) {
                lastError = "stats failed: ${e.javaClass.simpleName}: ${e.message}"
                return LogEngineStats()
            }
            var requestCount = 0
            var errorCount = 0
            var totalBytes = 0L
            var lastAt: Long? = null
            for (meta in segments) {
                totalBytes += meta.sizeBytes
                if (meta.channel == LogChannel.REQUEST) requestCount += meta.lineCount else errorCount += meta.lineCount
                if (meta.lineCount > 0) {
                    lastAt = if (lastAt == null) meta.maxTs else maxOf(lastAt, meta.maxTs)
                }
            }
            return LogEngineStats(
                totalBytes = totalBytes,
                requestCount = requestCount,
                errorCount = errorCount,
                segmentCount = segments.size,
                lastEntryAt = lastAt
            )
        }
    }

    /** 当前日志总占用字节数。 */
    fun totalBytes(): Long = synchronized(lock) {
        try {
            ensureLoadedLocked()
        } catch (e: IOException) {
            lastError = "totalBytes failed: ${e.javaClass.simpleName}: ${e.message}"
            return 0L
        }
        segments.sumOf { it.sizeBytes }
    }

    /** 列出按天 `.txt` 归档文件（按日期、分片号升序）。 */
    fun dailyFiles(): List<DailyLogFile> = dailyArchive.listDailyFiles()

    /** 读取按天归档文件尾部最近 [maxLines] 行（最新在前，倒序流式读取）。 */
    fun readDailyTail(fileName: String, maxLines: Int): List<String> =
        dailyArchive.readTail(fileName, maxLines)

    /** 清理超过保留天数的按天归档文件，返回删除数量。 */
    fun cleanupExpiredDailyLogs(): Int = dailyArchive.cleanupExpired()

    /** 清空全部日志（两类通道 + 按天 `.txt` 归档）。用户显式操作，关闭开关时也允许执行。 */
    fun clearAll() = synchronized(lock) {
        for (channel in LogChannel.values()) {
            deleteFilesInChannelDirLocked(channel)
        }
        dailyArchive.clearAll()
        segments.clear()
        nextSeq.clear()
        loaded = true
    }

    /** 只清空某一通道。 */
    fun clearChannel(channel: LogChannel) = synchronized(lock) {
        deleteFilesInChannelDirLocked(channel)
        segments.removeAll { it.channel == channel }
        nextSeq[channel] = 1L
        loaded = true
    }

    // ─── 内部实现（全部在 lock 内调用） ───

    private fun deleteFilesInChannelDirLocked(channel: LogChannel) {
        val dir = File(rootDir, channel.dirName)
        val files = dir.listFiles() ?: return
        for (file in files) {
            if (!file.isFile) continue
            if (!file.delete() && file.exists()) {
                lastError = "clear failed: ${file.name}"
            }
        }
    }

    private fun channelDir(channel: LogChannel): File = File(rootDir, channel.dirName)

    private fun ensureLoadedLocked() {
        if (loaded) return
        segments.clear()
        nextSeq.clear()
        for (channel in LogChannel.values()) {
            nextSeq[channel] = 1L
            val dir = channelDir(channel)
            val files = dir.listFiles { file -> file.isFile && file.name.endsWith(SEGMENT_SUFFIX) } ?: continue
            for (file in files.sortedBy { it.name }) {
                val seq = parseSeq(file.name) ?: continue
                val currentNext = nextSeq[channel] ?: 1L
                if (seq >= currentNext) nextSeq[channel] = seq + 1L
                val meta = scanSegment(file, channel, seq) ?: continue
                segments.add(meta)
            }
        }
        loaded = true
    }

    private fun parseSeq(name: String): Long? =
        name.removeSuffix(SEGMENT_SUFFIX).toLongOrNull()

    private fun scanSegment(file: File, channel: LogChannel, seq: Long): SegmentMeta? {
        return try {
            var count = 0
            var minTs = Long.MAX_VALUE
            var maxTs = Long.MIN_VALUE
            var sawTimestamp = false
            file.useLines { lines ->
                for (line in lines) {
                    if (line.isBlank()) continue
                    count += 1
                    val ts = lineTimestampParser(line)
                    if (ts != null) {
                        sawTimestamp = true
                        minTs = minOf(minTs, ts)
                        maxTs = maxOf(maxTs, ts)
                    }
                }
            }
            if (!sawTimestamp) {
                val fallback = file.lastModified()
                minTs = fallback
                maxTs = fallback
            }
            SegmentMeta(
                file = file,
                channel = channel,
                seq = seq,
                sizeBytes = file.length(),
                lineCount = count,
                minTs = minTs,
                maxTs = maxTs
            )
        } catch (e: IOException) {
            lastError = "scan segment failed: ${e.javaClass.simpleName}: ${e.message}"
            null
        }
    }

    private fun activeSegmentLocked(channel: LogChannel, incomingBytes: Long): SegmentMeta {
        var latest: SegmentMeta? = null
        for (meta in segments) {
            if (meta.channel != channel) continue
            if (latest == null || meta.seq > latest.seq) latest = meta
        }
        if (latest != null && latest.file.exists() &&
            (latest.sizeBytes == 0L || latest.sizeBytes + incomingBytes <= segmentMaxBytes)
        ) {
            return latest
        }
        val seq = nextSeq[channel] ?: 1L
        nextSeq[channel] = seq + 1L
        val dir = channelDir(channel)
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("cannot create directory ${dir.absolutePath}")
        }
        val file = File(dir, seq.toString().padStart(8, '0') + SEGMENT_SUFFIX)
        if (!file.exists() && !file.createNewFile()) {
            // 某些文件系统上 createNewFile 可能竞争失败；只要文件存在即可继续追加。
            if (!file.exists()) throw IOException("cannot create segment ${file.absolutePath}")
        }
        val now = clock()
        val meta = SegmentMeta(
            file = file,
            channel = channel,
            seq = seq,
            sizeBytes = 0L,
            lineCount = 0,
            minTs = now,
            maxTs = now
        )
        segments.add(meta)
        return meta
    }

    private fun enforcePolicyLocked(now: Long) {
        val active = currentPolicy
        if (!active.enabled) return
        purgeByTimeLocked(active, now)
        purgeBySizeLocked(active)
    }

    private fun purgeByTimeLocked(active: LogRetentionPolicy, now: Long) {
        val retention = active.retentionMillis ?: return
        val cutoff = now - retention
        val snapshot = segments.sortedBy { it.maxTs }
        for (meta in snapshot) {
            if (!meta.file.exists()) {
                segments.remove(meta)
                continue
            }
            if (meta.lineCount == 0) {
                deleteSegmentLocked(meta)
                continue
            }
            if (meta.maxTs < cutoff) {
                deleteSegmentLocked(meta)
                continue
            }
            if (meta.minTs >= cutoff) continue
            // 时间分界落在该分片中间：只保留 >= cutoff 的行。
            try {
                val kept = readSegmentLines(meta.file).filter { line ->
                    val ts = lineTimestampParser(line) ?: meta.maxTs
                    ts >= cutoff
                }
                if (kept.isEmpty()) {
                    deleteSegmentLocked(meta)
                } else {
                    rewriteSegmentLocked(meta, kept)
                }
            } catch (e: IOException) {
                lastError = "time purge failed: ${e.javaClass.simpleName}: ${e.message}"
            }
        }
    }

    private fun purgeBySizeLocked(active: LogRetentionPolicy) {
        val maxBytes = active.maxSizeBytes ?: return
        var total = segments.sumOf { it.sizeBytes }
        var guard = segments.size * 4 + 8
        while (total > maxBytes && guard-- > 0) {
            val oldest = segments.minWithOrNull(
                compareBy<SegmentMeta> { it.maxTs }.thenBy { it.seq }
            ) ?: break
            val excess = total - maxBytes
            if (!oldest.file.exists()) {
                total -= oldest.sizeBytes
                segments.remove(oldest)
                continue
            }
            if (oldest.sizeBytes <= excess) {
                total -= oldest.sizeBytes
                deleteSegmentLocked(oldest)
                continue
            }
            // 最旧分片比超出量还大：从最旧行开始逐条剔除，直到满足上限。
            try {
                val lines = readSegmentLines(oldest.file)
                if (lines.isEmpty()) {
                    total -= oldest.sizeBytes
                    deleteSegmentLocked(oldest)
                    continue
                }
                var dropBytes = 0L
                var dropCount = 0
                while (dropCount < lines.size && dropBytes < excess) {
                    dropBytes += lines[dropCount].toByteArray(Charsets.UTF_8).size + 1
                    dropCount += 1
                }
                if (dropCount >= lines.size) {
                    total -= oldest.sizeBytes
                    deleteSegmentLocked(oldest)
                    continue
                }
                val before = oldest.sizeBytes
                rewriteSegmentLocked(oldest, lines.subList(dropCount, lines.size))
                total -= (before - oldest.sizeBytes)
            } catch (e: IOException) {
                lastError = "size purge failed: ${e.javaClass.simpleName}: ${e.message}"
                break
            }
        }
    }

    private fun readSegmentLines(file: File): List<String> {
        val lines = ArrayList<String>()
        file.useLines { sequence ->
            for (line in sequence) {
                if (line.isNotEmpty()) lines.add(line)
            }
        }
        return lines
    }

    private fun rewriteSegmentLocked(meta: SegmentMeta, keptLines: List<String>) {
        val parent = meta.file.parentFile ?: throw IOException("segment has no parent directory")
        val temp = File(parent, meta.file.name + ".tmp")
        try {
            var bytes = 0L
            var minTs = Long.MAX_VALUE
            var maxTs = Long.MIN_VALUE
            var sawTimestamp = false
            FileOutputStream(temp, false).use { output ->
                for (line in keptLines) {
                    val encoded = line.toByteArray(Charsets.UTF_8)
                    output.write(encoded)
                    output.write('\n'.code)
                    bytes += encoded.size + 1
                    val ts = lineTimestampParser(line)
                    if (ts != null) {
                        sawTimestamp = true
                        minTs = minOf(minTs, ts)
                        maxTs = maxOf(maxTs, ts)
                    }
                }
                output.flush()
            }
            try {
                Files.move(
                    temp.toPath(),
                    meta.file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (e: IOException) {
                throw IOException("atomic replace failed for ${meta.file.name}: ${e.message}", e)
            }
            if (!sawTimestamp) {
                minTs = meta.minTs
                maxTs = meta.maxTs
            }
            meta.sizeBytes = bytes
            meta.lineCount = keptLines.size
            meta.minTs = minTs
            meta.maxTs = maxTs
        } finally {
            if (temp.exists() && !temp.delete()) {
                lastError = "temp segment cleanup failed: ${temp.name}"
            }
        }
    }

    private fun deleteSegmentLocked(meta: SegmentMeta) {
        if (meta.file.exists() && !meta.file.delete()) {
            lastError = "delete failed: ${meta.file.name}"
        }
        segments.remove(meta)
    }
}
