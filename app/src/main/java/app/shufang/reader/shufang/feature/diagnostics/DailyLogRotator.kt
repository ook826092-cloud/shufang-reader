@file:Suppress("ReturnCount")
package app.shufang.reader.shufang.feature.diagnostics

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** 一个按天轮转的日志文件（同一天超出单文件上限时会分片为 part2、part3……）。 */
data class DailyLogFile(
    val file: File,
    val date: LocalDate,
    val part: Int,
    val sizeBytes: Long
) {
    val name: String get() = file.name
}

/**
 * 按本地日期轮转的 `.txt` 日志归档器（纯 Kotlin，可直接 JVM 单测）。
 *
 * - 文件名：`shufang-YYYY-MM-DD.txt`；单文件超过 [maxFileBytes] 后自动分片为
 *   `shufang-YYYY-MM-DD.part2.txt`、`part3`……，单日最多保留 [maxShardsPerDay] 个分片，
 *   超出时删除当日最旧分片以保护存储空间；
 * - 超过 [retentionDays] 个自然日（默认 7 天：今天 + 往前 6 天）的旧文件自动清理；
 * - 每行先压成单行，再经 [LogRedactor.sanitizeForDisk] 严格脱敏并限制最大长度，
 *   确保密码 / Token / WebDAV 凭据 / URL query 密钥 / JWT / 裸密钥 / 邮箱 / IP 不落盘；
 * - 线程安全；目录按需创建，空行或未写入时不触碰磁盘。
 */
class DailyLogRotator(
    private val rootDir: File,
    initialRetentionDays: Int = DEFAULT_RETENTION_DAYS,
    val maxFileBytes: Long = DEFAULT_MAX_FILE_BYTES,
    val maxShardsPerDay: Int = DEFAULT_MAX_SHARDS_PER_DAY,
    private val prefix: String = DEFAULT_PREFIX,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val redactor: LogRedactor = LogRedactor(),
    private val maxLineChars: Int = DEFAULT_MAX_LINE_CHARS
) {
    init {
        require(initialRetentionDays >= 1) { "retentionDays must be >= 1" }
        require(maxFileBytes > 0L) { "maxFileBytes must be > 0" }
        require(maxShardsPerDay >= 1) { "maxShardsPerDay must be >= 1" }
        require(maxLineChars >= 1) { "maxLineChars must be >= 1" }
    }

    private val lock = Any()
    private val fileNameRegex = Regex(
        "^${Regex.escape(prefix)}-(\\d{4}-\\d{2}-\\d{2})(?:\\.part(\\d+))?\\.txt$"
    )

    @Volatile
    var retentionDays: Int = initialRetentionDays
        private set

    /** 最近一次 I/O / 安全异常信息（不抛出）。 */
    @Volatile
    var lastError: String? = null
        private set

    private var lastCleanupDate: LocalDate? = null
    private var activeDate: LocalDate? = null
    private var activeFile: File? = null
    private var activePart: Int = 0
    private var activeSize: Long = 0L

    /** 按日期与分片号生成文件名（part <= 1 使用基础文件名）。 */
    fun fileNameFor(date: LocalDate, part: Int = 1): String =
        if (part <= 1) "$prefix-$date.txt" else "$prefix-$date.part$part.txt"

    /**
     * 追加一行到 [timestamp] 所在本地日期的 `.txt` 日志。
     * @return 是否成功写入；空行、早于保留窗口的历史日期或 I/O 失败返回 false。
     */
    fun append(line: String, timestamp: Long = clock()): Boolean {
        val sanitized = sanitizeLine(line)
        if (sanitized.isEmpty()) return false
        val payload = (sanitized + "\n").toByteArray(Charsets.UTF_8)
        synchronized(lock) {
            return try {
                val today = localDate(clock())
                val date = localDate(timestamp)
                if (lastCleanupDate != today) {
                    cleanupExpiredLocked(today)
                    lastCleanupDate = today
                }
                if (date.isBefore(cutoffDate(today))) return false
                prepareActiveLocked(date)
                if (activeSize > 0L && activeSize + payload.size > maxFileBytes) {
                    rotateLocked(date)
                }
                val target = activeFile ?: return false
                ensureRootDir()
                FileOutputStream(target, true).use { output -> output.write(payload) }
                activeSize += payload.size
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

    /** 列出全部按天文件，按日期升序、分片号升序。 */
    fun listDailyFiles(): List<DailyLogFile> = synchronized(lock) { listDailyFilesLocked() }

    /** 清理早于保留窗口的旧日志文件，返回删除数量。 */
    fun cleanupExpired(today: LocalDate = localDate(clock())): Int = synchronized(lock) {
        val removed = cleanupExpiredLocked(today)
        lastCleanupDate = today
        removed
    }

    /** 更新保留天数（仅内存生效，下次清理或写入时执行删除）。 */
    fun updateRetentionDays(days: Int) {
        if (days < 1) return
        synchronized(lock) { retentionDays = days }
    }

    /** 清空全部按天日志文件。 */
    fun clearAll() = synchronized(lock) {
        for (item in listDailyFilesLocked()) {
            if (!item.file.delete() && item.file.exists()) {
                lastError = "clear failed: ${item.file.name}"
            }
        }
        activeDate = null
        activeFile = null
        activePart = 0
        activeSize = 0L
        lastCleanupDate = null
    }

    /** 全部按天日志文件占用字节数。 */
    fun totalBytes(): Long = synchronized(lock) { listDailyFilesLocked().sumOf { it.sizeBytes } }

    /** 读取指定按天文件的最近 [maxLines] 行（最新在前，尾部倒序流式读取）。 */
    fun readTail(fileName: String, maxLines: Int): List<String> {
        val target = listDailyFiles().firstOrNull { it.name == fileName } ?: return emptyList()
        return ReverseTailLogReader.readLastLines(target.file, maxLines)
    }

    // ─── 内部实现（全部在 lock 内调用） ───

    private fun sanitizeLine(line: String): String {
        val singleLine = line.replace('\n', ' ').replace('\r', ' ').trim()
        if (singleLine.isEmpty()) return ""
        return redactor.sanitizeForDisk(singleLine, maxLineChars).trim()
    }

    private fun localDate(epochMs: Long): LocalDate =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()

    private fun cutoffDate(today: LocalDate): LocalDate =
        today.minusDays((retentionDays - 1).toLong())

    private fun ensureRootDir() {
        if (!rootDir.isDirectory && !rootDir.mkdirs() && !rootDir.isDirectory) {
            throw IOException("cannot create directory ${rootDir.absolutePath}")
        }
    }

    private fun prepareActiveLocked(date: LocalDate) {
        val cached = activeFile
        if (activeDate == date && cached != null && cached.exists()) return
        val latest = filesForDateLocked(date).maxByOrNull { it.part }
        if (latest != null) {
            activeDate = date
            activeFile = latest.file
            activePart = latest.part
            activeSize = latest.sizeBytes
        } else {
            activeDate = date
            activePart = 1
            activeFile = File(rootDir, fileNameFor(date, 1))
            activeSize = 0L
        }
    }

    private fun rotateLocked(date: LocalDate) {
        val existing = filesForDateLocked(date)
        val nextPart = (existing.maxOfOrNull { it.part } ?: activePart) + 1
        if (existing.size >= maxShardsPerDay) {
            val oldest = existing.minByOrNull { it.part }
            if (oldest != null && !oldest.file.delete() && oldest.file.exists()) {
                lastError = "delete shard failed: ${oldest.file.name}"
            }
        }
        activeDate = date
        activePart = nextPart
        activeFile = File(rootDir, fileNameFor(date, nextPart))
        activeSize = 0L
    }

    private fun cleanupExpiredLocked(today: LocalDate): Int {
        val cutoff = cutoffDate(today)
        var removed = 0
        for (item in listDailyFilesLocked()) {
            if (!item.date.isBefore(cutoff)) continue
            if (item.file.delete()) {
                removed += 1
            } else if (item.file.exists()) {
                lastError = "cleanup failed: ${item.file.name}"
            }
        }
        if (activeFile?.exists() == false) {
            activeDate = null
            activeFile = null
            activePart = 0
            activeSize = 0L
        }
        return removed
    }

    private fun filesForDateLocked(date: LocalDate): List<DailyLogFile> =
        listDailyFilesLocked().filter { it.date == date }

    private fun listDailyFilesLocked(): List<DailyLogFile> {
        val files = rootDir.listFiles() ?: return emptyList()
        val result = ArrayList<DailyLogFile>()
        for (file in files) {
            if (file.isFile) parseDailyLogFile(file)?.let { result.add(it) }
        }
        result.sortWith(compareBy<DailyLogFile> { it.date }.thenBy { it.part })
        return result
    }

    private fun parseDailyLogFile(file: File): DailyLogFile? {
        val match = fileNameRegex.matchEntire(file.name) ?: return null
        val date = try {
            LocalDate.parse(match.groupValues[1])
        } catch (e: DateTimeParseException) {
            lastError = "skip invalid daily file: ${file.name} (${e.message})"
            return null
        }
        val part = match.groupValues[2].toIntOrNull() ?: 1
        if (part < 1) return null
        return DailyLogFile(file, date, part, file.length())
    }

    companion object {
        const val DEFAULT_RETENTION_DAYS: Int = 7
        const val DEFAULT_MAX_FILE_BYTES: Long = 5L * 1024L * 1024L
        const val DEFAULT_MAX_SHARDS_PER_DAY: Int = 4
        const val DEFAULT_MAX_LINE_CHARS: Int = 2048
        const val DEFAULT_PREFIX: String = "shufang"
    }
}
