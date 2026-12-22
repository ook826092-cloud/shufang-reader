package app.shufang.reader.shufang.feature.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val EXIT_COLLECTOR_LOG_TAG: String = "ShufangExitReason"

/**
 * 系统历史退出记录（从 [ApplicationExitInfo] 提取的纯数据模型，不依赖 Android Framework，
 * 便于纯 JVM 单测覆盖过滤规则、时间戳去重与中文描述映射）。
 */
data class HistoricalExitRecord(
    val timestamp: Long,
    val reason: Int,
    val description: String? = null,
    val processName: String? = null,
    val status: Int = 0
)

/**
 * Native 闪退 / ANR / 被系统回收等进程级退出不会走 Kotlin 的 `UncaughtExceptionHandler`，
 * 因此在 LogCenter 里表现为「0 条报错」。本收集器在冷启动后台读取
 * [ActivityManager.getHistoricalProcessExitReasons]（API 30+；本仓库 minSdk 34 始终可用，无需版本判断），
 * 把上次消费时间戳之后的异常退出原因连同前 8 KB 系统 trace 写入 LogCenter。
 *
 * - 只收集异常退出原因，忽略用户主动结束 / 应用更新 / 权限变更等正常退出；
 * - 以 `last_exit_timestamp` 去重，同一 timestamp 只记录一次；
 * - 日志总开关关闭时直接返回（不读 trace、不写 prefs，维持「关闭时零磁盘写入」）；
 * - 全程在 Dispatchers.IO 执行，任何异常都被吞掉并写 logcat，不影响启动。
 */
object HistoricalExitReasonCollector {

    const val TAG: String = "SystemExit"
    const val PREFS_NAME: String = "shufang_exit_reason_collector"
    const val KEY_LAST_EXIT_TIMESTAMP: String = "last_exit_timestamp"
    const val MAX_TRACE_BYTES: Int = 8 * 1024
    const val MAX_EXIT_RECORDS: Int = 10

    // 镜像 android.app.ApplicationExitInfo.REASON_* 常量，让纯过滤/映射逻辑不依赖 Framework 桩。
    const val REASON_UNKNOWN: Int = 0
    const val REASON_EXIT_SELF: Int = 1
    const val REASON_SIGNALED: Int = 2
    const val REASON_LOW_MEMORY: Int = 3
    const val REASON_CRASH: Int = 4
    const val REASON_CRASH_NATIVE: Int = 5
    const val REASON_ANR: Int = 6
    const val REASON_INITIALIZATION_FAILURE: Int = 7
    const val REASON_PERMISSION_CHANGE: Int = 8
    const val REASON_EXCESSIVE_RESOURCE_USAGE: Int = 9
    const val REASON_USER_REQUESTED: Int = 10
    const val REASON_USER_STOPPED: Int = 11
    const val REASON_DEPENDENCY_DIED: Int = 12
    const val REASON_OTHER: Int = 13
    const val REASON_FREEZER: Int = 14
    const val REASON_PACKAGE_STATE_CHANGE: Int = 15
    const val REASON_PACKAGE_UPDATED: Int = 16

    /** 应写入 LogCenter 的异常退出原因；其余（用户主动结束 / 更新 / 权限变更等）一律忽略。 */
    private val ABNORMAL_REASONS: Set<Int> = setOf(
        REASON_UNKNOWN,
        REASON_EXIT_SELF,
        REASON_SIGNALED,
        REASON_LOW_MEMORY,
        REASON_CRASH,
        REASON_CRASH_NATIVE,
        REASON_ANR,
        REASON_INITIALIZATION_FAILURE,
        REASON_EXCESSIVE_RESOURCE_USAGE,
        REASON_DEPENDENCY_DIED,
        REASON_OTHER,
        REASON_FREEZER
    )

    private val REASON_DESCRIPTIONS: Map<Int, String> = mapOf(
        REASON_UNKNOWN to "未知原因",
        REASON_EXIT_SELF to "应用主动退出",
        REASON_SIGNALED to "被系统信号终止",
        REASON_LOW_MEMORY to "内存不足被系统回收",
        REASON_CRASH to "Java 未捕获异常崩溃",
        REASON_CRASH_NATIVE to "Native 原生崩溃",
        REASON_ANR to "应用无响应（ANR）",
        REASON_INITIALIZATION_FAILURE to "应用初始化失败",
        REASON_PERMISSION_CHANGE to "权限变更导致进程终止",
        REASON_EXCESSIVE_RESOURCE_USAGE to "资源占用过高被系统终止",
        REASON_USER_REQUESTED to "用户主动结束进程",
        REASON_USER_STOPPED to "用户强行停止应用",
        REASON_DEPENDENCY_DIED to "依赖的进程终止",
        REASON_OTHER to "其他原因",
        REASON_FREEZER to "被系统冻结终止",
        REASON_PACKAGE_STATE_CHANGE to "应用包状态变更",
        REASON_PACKAGE_UPDATED to "应用更新导致进程终止"
    )

    private val EXIT_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
            .withZone(ZoneId.systemDefault())

    private val ioScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 启动时在 IO 线程轻调一次：不阻塞主线程，异常只写 logcat。 */
    fun collectAsync(context: Context, logCenter: LogCenterController) {
        val appContext = context.applicationContext ?: context
        ioScope.launch {
            try {
                collectBlocking(appContext, logCenter)
            } catch (ignored: Throwable) {
                Log.w(EXIT_COLLECTOR_LOG_TAG, "collect historical exit reasons failed", ignored)
            }
        }
    }

    /** 是否属于应写入日志的异常退出原因。 */
    fun isAbnormalExitReason(reason: Int): Boolean = reason in ABNORMAL_REASONS

    /** 异常退出原因的简体中文描述。 */
    fun describeReason(reason: Int): String =
        REASON_DESCRIPTIONS[reason] ?: "未知原因（$reason）"

    /**
     * 过滤并去重：只保留晚于 [lastConsumedTimestamp] 的异常退出记录，同一 timestamp 只保留一条，
     * 结果按时间升序（旧 → 新）。
     */
    fun selectPending(
        records: List<HistoricalExitRecord>,
        lastConsumedTimestamp: Long
    ): List<HistoricalExitRecord> = records.asSequence()
        .filter { it.timestamp > lastConsumedTimestamp }
        .filter { isAbnormalExitReason(it.reason) }
        .distinctBy { it.timestamp }
        .sortedBy { it.timestamp }
        .toList()

    /** 计算下次启动应持久化的 `last_exit_timestamp`（单调不回退）。 */
    fun nextLastConsumedTimestamp(previousTimestamp: Long, records: List<HistoricalExitRecord>): Long =
        maxOf(previousTimestamp, records.maxOfOrNull { it.timestamp } ?: previousTimestamp)

    /**
     * 安全读取 trace 流的前 [maxBytes] 字节并按 UTF-8 解码；读取/关闭异常全部吞掉，
     * 无论成功与否都会关闭流。
     */
    fun readTracePrefix(stream: InputStream, maxBytes: Int = MAX_TRACE_BYTES): String {
        val buffer = ByteArray(maxBytes.coerceAtLeast(0))
        var total = 0
        try {
            while (total < buffer.size) {
                val read = stream.read(buffer, total, buffer.size - total)
                if (read <= 0) break
                total += read
            }
        } catch (ignored: Exception) {
            // 读取中断时保留已经拿到的前缀。
        } finally {
            try {
                stream.close()
            } catch (ignored: Exception) {
                // 关闭失败不影响已读前缀。
            }
        }
        return String(buffer, 0, total, StandardCharsets.UTF_8)
    }

    internal fun buildExitMessage(record: HistoricalExitRecord, trace: String?): String {
        val time = EXIT_TIME_FORMATTER.format(Instant.ofEpochMilli(record.timestamp))
        return buildString {
            append("系统记录的异常退出：")
            append(describeReason(record.reason))
            append("（reason=").append(record.reason).append("）")
            record.processName?.takeIf { it.isNotBlank() }?.let { append(" · 进程 ").append(it) }
            if (record.status != 0) append(" · 状态 ").append(record.status)
            append(" · 时间 ").append(time)
            if (!trace.isNullOrBlank()) append(" · trace ").append(trace.length).append(" 字符")
            record.description?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
        }
    }

    internal fun buildExitExtra(record: HistoricalExitRecord): Map<String, String> {
        val extra = LinkedHashMap<String, String>()
        extra["exitReason"] = describeReason(record.reason)
        extra["exitReasonCode"] = record.reason.toString()
        extra["exitTimestamp"] = record.timestamp.toString()
        if (record.status != 0) extra["exitStatus"] = record.status.toString()
        record.processName?.takeIf { it.isNotBlank() }?.let { extra["exitProcess"] = it }
        record.description?.takeIf { it.isNotBlank() }?.let { extra["exitDescription"] = it }
        return extra
    }
}

private fun collectBlocking(context: Context, logCenter: LogCenterController) {
    if (!logCenter.engine.policy.enabled) return
    val activityManager = context.getSystemService(ActivityManager::class.java)
    val exitInfos = activityManager?.let { readExitInfos(it, context.packageName) }.orEmpty()
    if (exitInfos.isNotEmpty()) {
        consumeExitInfos(context, logCenter, exitInfos)
    }
}

private fun readExitInfos(activityManager: ActivityManager, packageName: String): List<ApplicationExitInfo> = try {
    activityManager.getHistoricalProcessExitReasons(packageName, 0, HistoricalExitReasonCollector.MAX_EXIT_RECORDS)
} catch (e: SecurityException) {
    Log.w(EXIT_COLLECTOR_LOG_TAG, "getHistoricalProcessExitReasons denied", e)
    emptyList()
} catch (e: RuntimeException) {
    Log.w(EXIT_COLLECTOR_LOG_TAG, "getHistoricalProcessExitReasons failed", e)
    emptyList()
}

private fun consumeExitInfos(
    context: Context,
    logCenter: LogCenterController,
    exitInfos: List<ApplicationExitInfo>
) {
    val descriptors = exitInfos.mapNotNull(::toHistoricalRecord)
    val prefs = context.getSharedPreferences(
        HistoricalExitReasonCollector.PREFS_NAME,
        Context.MODE_PRIVATE
    )
    val lastConsumed = prefs.getLong(HistoricalExitReasonCollector.KEY_LAST_EXIT_TIMESTAMP, 0L)
    val pending = HistoricalExitReasonCollector.selectPending(descriptors, lastConsumed)
    if (pending.isEmpty()) {
        persistTimestamp(
            prefs,
            HistoricalExitReasonCollector.nextLastConsumedTimestamp(lastConsumed, descriptors)
        )
        return
    }
    val infoByTimestamp = indexByTimestamp(exitInfos)
    var committed = lastConsumed
    var allRecorded = true
    for (record in pending) {
        val trace = infoByTimestamp[record.timestamp]?.let(::readTraceSafely)
        val entry = logCenter.errorLogger.recordError(
            tag = HistoricalExitReasonCollector.TAG,
            message = HistoricalExitReasonCollector.buildExitMessage(record, trace),
            stackTrace = trace,
            extra = HistoricalExitReasonCollector.buildExitExtra(record)
        )
        if (entry == null) {
            allRecorded = false
            break
        }
        committed = maxOf(committed, record.timestamp)
    }
    val persisted = if (allRecorded) {
        HistoricalExitReasonCollector.nextLastConsumedTimestamp(lastConsumed, descriptors)
    } else {
        committed
    }
    persistTimestamp(prefs, persisted)
}

private fun indexByTimestamp(exitInfos: List<ApplicationExitInfo>): Map<Long, ApplicationExitInfo> {
    val map = HashMap<Long, ApplicationExitInfo>(exitInfos.size)
    for (info in exitInfos) {
        val timestamp = readTimestampOrNull(info) ?: continue
        if (!map.containsKey(timestamp)) map[timestamp] = info
    }
    return map
}

private fun readTimestampOrNull(info: ApplicationExitInfo): Long? = try {
    info.timestamp
} catch (e: RuntimeException) {
    Log.w(EXIT_COLLECTOR_LOG_TAG, "read exit info timestamp failed", e)
    null
}

private fun toHistoricalRecord(info: ApplicationExitInfo): HistoricalExitRecord? = try {
    HistoricalExitRecord(
        timestamp = info.timestamp,
        reason = info.reason,
        description = info.description,
        processName = info.processName,
        status = info.status
    )
} catch (e: RuntimeException) {
    Log.w(EXIT_COLLECTOR_LOG_TAG, "read exit info metadata failed", e)
    null
}

private fun readTraceSafely(info: ApplicationExitInfo): String? = try {
    val stream = info.traceInputStream
    if (stream == null) {
        null
    } else {
        HistoricalExitReasonCollector.readTracePrefix(stream, HistoricalExitReasonCollector.MAX_TRACE_BYTES)
            .ifBlank { null }
    }
} catch (e: IOException) {
    Log.w(EXIT_COLLECTOR_LOG_TAG, "open exit trace failed", e)
    null
} catch (e: RuntimeException) {
    Log.w(EXIT_COLLECTOR_LOG_TAG, "open exit trace failed", e)
    null
}

private fun persistTimestamp(prefs: SharedPreferences, timestamp: Long) {
    if (timestamp <= prefs.getLong(HistoricalExitReasonCollector.KEY_LAST_EXIT_TIMESTAMP, 0L)) return
    try {
        prefs.edit { putLong(HistoricalExitReasonCollector.KEY_LAST_EXIT_TIMESTAMP, timestamp) }
    } catch (e: RuntimeException) {
        Log.w(EXIT_COLLECTOR_LOG_TAG, "persist exit timestamp failed", e)
    }
}
