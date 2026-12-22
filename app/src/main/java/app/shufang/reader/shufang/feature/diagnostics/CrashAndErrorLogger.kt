package app.shufang.reader.shufang.feature.diagnostics

import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.CoroutineContext

private const val TAG = "ShufangLog"

private fun JSONObject.optStringOrNull(name: String): String? =
    if (!has(name) || isNull(name)) null else optString(name).takeIf { it.isNotEmpty() }

/** 报错来源。 */
enum class ErrorSource(val label: String) {
    UNCAUGHT("未捕获崩溃"),
    COROUTINE("协程异常"),
    BUSINESS("业务报错")
}

/** 最近操作面包屑。[rawAction] 仅在内存环形缓冲中保留原始动作供本地原文视图使用，不写入默认字段。 */
data class Breadcrumb(
    val timestamp: Long,
    val action: String,
    val rawAction: String? = null
)

/** 设备与版本信息；测试可注入，避免依赖真实 Android 环境。 */
data class DeviceInfo(
    val appVersion: String = "unknown",
    val deviceModel: String = "unknown",
    val androidVersion: String = "unknown"
) {
    companion object {
        fun fromAndroid(appVersion: String = "unknown"): DeviceInfo = DeviceInfo(
            appVersion = appVersion.ifBlank { "unknown" },
            deviceModel = safeBuildModel(),
            androidVersion = safeAndroidVersion()
        )

        private fun safeBuildModel(): String = try {
            Build.MODEL?.takeIf { it.isNotBlank() } ?: "unknown"
        } catch (e: Throwable) {
            // 纯 JVM 单测（无 android.os.Build 实现）下兜底，不影响真实设备。
            "unknown"
        }

        private fun safeAndroidVersion(): String = try {
            "Android ${Build.VERSION.RELEASE ?: "?"} (API ${Build.VERSION.SDK_INT})"
        } catch (e: Throwable) {
            // 同上：非 Android 运行环境兜底。
            "unknown"
        }
    }
}

/**
 * 仅保存在应用私有沙盒中的报错原始敏感字段，供本地「显示敏感原文（仅本地）」与
 * 用户主动关闭「分享/导出时自动脱敏」时使用。仅在日志总开关打开时采集。
 */
data class ErrorLogRaw(
    val tag: String? = null,
    val message: String? = null,
    val stackTrace: String? = null,
    val breadcrumbs: List<Breadcrumb>? = null,
    val extra: Map<String, String> = emptyMap()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        if (tag != null) put("tag", tag)
        if (message != null) put("message", message)
        if (stackTrace != null) put("stackTrace", stackTrace)
        if (breadcrumbs != null) {
            val array = JSONArray()
            for (crumb in breadcrumbs) {
                array.put(JSONObject().apply {
                    put("ts", crumb.timestamp)
                    put("action", crumb.action)
                })
            }
            put("breadcrumbs", array)
        }
        if (extra.isNotEmpty()) put("extra", JSONObject(extra))
    }

    companion object {
        fun fromJson(json: JSONObject?): ErrorLogRaw? {
            if (json == null) return null
            val crumbs = json.optJSONArray("breadcrumbs")?.let { array ->
                val list = ArrayList<Breadcrumb>()
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    list.add(Breadcrumb(item.optLong("ts"), item.optString("action")))
                }
                list
            }
            val extra = LinkedHashMap<String, String>()
            val extraObject = json.optJSONObject("extra")
            if (extraObject != null) {
                val keys = extraObject.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    extra[key] = extraObject.optString(key)
                }
            }
            return ErrorLogRaw(
                tag = json.optStringOrNull("tag"),
                message = json.optStringOrNull("message"),
                stackTrace = json.optStringOrNull("stackTrace"),
                breadcrumbs = crumbs,
                extra = extra
            )
        }
    }
}

/**
 * 一条 APP 业务逻辑层报错日志（对外展示与默认导出的字段均已脱敏；原始值仅在私有 `raw` 中）。
 * 首字段 `ts` 供 [LogRetentionEngine] 做时间清理；堆栈完整保留。
 */
data class ErrorLogEntry(
    val id: String,
    val timestamp: Long,
    val source: ErrorSource,
    val tag: String,
    val message: String,
    val exceptionType: String?,
    val threadName: String,
    val stackTrace: String,
    val appVersion: String,
    val deviceModel: String,
    val androidVersion: String,
    val breadcrumbs: List<Breadcrumb> = emptyList(),
    val extra: Map<String, String> = emptyMap(),
    /** 私有原始字段（仅本地沙盒保存）；旧日志或没有敏感差异时为 null。 */
    val raw: ErrorLogRaw? = null
) {
    /** 展示/导出原文时合并 raw 字段；没有 raw 时回退到已存（脱敏）字段。 */
    fun withRawView(): ErrorLogEntry {
        val r = raw ?: return this
        return copy(
            tag = r.tag ?: tag,
            message = r.message ?: message,
            stackTrace = r.stackTrace ?: stackTrace,
            breadcrumbs = r.breadcrumbs ?: breadcrumbs,
            extra = r.extra.ifEmpty { extra }
        )
    }
    fun toJson(): JSONObject = JSONObject().apply {
        put("ts", timestamp)
        put("id", id)
        put("source", source.name)
        put("tag", tag)
        put("message", message)
        if (exceptionType == null) put("exceptionType", JSONObject.NULL) else put("exceptionType", exceptionType)
        put("thread", threadName)
        put("stackTrace", stackTrace)
        put("appVersion", appVersion)
        put("deviceModel", deviceModel)
        put("androidVersion", androidVersion)
        val crumbs = JSONArray()
        for (crumb in breadcrumbs) {
            crumbs.put(JSONObject().apply {
                put("ts", crumb.timestamp)
                put("action", crumb.action)
            })
        }
        put("breadcrumbs", crumbs)
        put("extra", JSONObject(extra))
        if (raw != null) put("raw", raw.toJson())
    }

    fun toJsonLine(): String = toJson().toString()

    companion object {
        fun fromJson(json: JSONObject): ErrorLogEntry {
            val sourceName = json.optString("source", ErrorSource.BUSINESS.name)
            val source = ErrorSource.values().firstOrNull { it.name == sourceName } ?: ErrorSource.BUSINESS
            val crumbs = ArrayList<Breadcrumb>()
            val array = json.optJSONArray("breadcrumbs")
            if (array != null) {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    crumbs.add(Breadcrumb(item.optLong("ts"), item.optString("action")))
                }
            }
            val extra = LinkedHashMap<String, String>()
            val extraObject = json.optJSONObject("extra")
            if (extraObject != null) {
                val keys = extraObject.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    extra[key] = extraObject.optString(key)
                }
            }
            return ErrorLogEntry(
                id = json.optString("id"),
                timestamp = json.optLong("ts"),
                source = source,
                tag = json.optString("tag"),
                message = json.optString("message"),
                exceptionType = if (json.isNull("exceptionType")) null else json.optString("exceptionType"),
                threadName = json.optString("thread"),
                stackTrace = json.optString("stackTrace"),
                appVersion = json.optString("appVersion"),
                deviceModel = json.optString("deviceModel"),
                androidVersion = json.optString("androidVersion"),
                breadcrumbs = crumbs,
                extra = extra,
                raw = if (json.has("raw") && !json.isNull("raw")) ErrorLogRaw.fromJson(json.optJSONObject("raw")) else null
            )
        }

        fun fromJsonLine(line: String): ErrorLogEntry? = try {
            fromJson(JSONObject(line))
        } catch (e: JSONException) {
            null
        }
    }
}

/** 最近操作面包屑环形缓冲（线程安全）。 */
class BreadcrumbRingBuffer(val capacity: Int = DEFAULT_CAPACITY) {
    companion object {
        const val DEFAULT_CAPACITY: Int = 64
    }

    init {
        require(capacity > 0) { "capacity must be > 0" }
    }

    private val lock = Any()
    private val items = ArrayDeque<Breadcrumb>()

    fun record(timestamp: Long, action: String, rawAction: String? = null) {
        synchronized(lock) {
            while (items.size >= capacity) {
                items.removeFirst()
            }
            items.addLast(Breadcrumb(timestamp, action, rawAction))
        }
    }

    fun snapshot(): List<Breadcrumb> = synchronized(lock) { items.toList() }

    fun clear() {
        synchronized(lock) { items.clear() }
    }

    val size: Int
        get() = synchronized(lock) { items.size }
}

/**
 * 业务逻辑层报错日志器：
 * - 全局 `Thread.UncaughtExceptionHandler` 链式安装：先同步记录完整崩溃信息，再转发原 handler，**不吞崩溃**；
 * - 协程 `CoroutineExceptionHandler` 工厂 [coroutineExceptionHandler]；
 * - 业务主动上报 API [recordError]；
 * - 线程安全的面包屑环形缓冲 [recordBreadcrumb]（总开关关闭时不记录，零开销）。
 *
 * 总开关（`engine.policy.enabled`）关闭时所有记录入口立即返回，不采集设备信息、不写磁盘。
 */
class CrashAndErrorLogger(
    private val engine: LogRetentionEngine,
    private val redactor: LogRedactor = LogRedactor(),
    private val deviceInfoProvider: () -> DeviceInfo = { DeviceInfo.fromAndroid() },
    private val clock: () -> Long = { System.currentTimeMillis() },
    val breadcrumbs: BreadcrumbRingBuffer = BreadcrumbRingBuffer()
) {
    companion object {
        private val sequence = AtomicLong(0L)
    }

    private val installLock = Any()
    private var installedHandler: ChainedUncaughtExceptionHandler? = null

    /**
     * 安装全局未捕获异常处理器并返回它（幂等）。
     * 记录后会调用安装前保存的原 handler；若原 handler 为空则把堆栈输出到 stderr。
     */
    fun install(): Thread.UncaughtExceptionHandler {
        synchronized(installLock) {
            val current = Thread.getDefaultUncaughtExceptionHandler()
            val existing = installedHandler
            if (existing != null && current === existing) return existing
            val handler = ChainedUncaughtExceptionHandler(previous = current)
            installedHandler = handler
            Thread.setDefaultUncaughtExceptionHandler(handler)
            return handler
        }
    }

    /** 卸载本库安装的处理器，恢复安装前的原 handler（便于测试/热重启）。 */
    fun uninstall() {
        synchronized(installLock) {
            val handler = installedHandler ?: return
            if (Thread.getDefaultUncaughtExceptionHandler() === handler) {
                Thread.setDefaultUncaughtExceptionHandler(handler.previous)
            }
            installedHandler = null
        }
    }

    /** 记录一条最近操作面包屑（总开关关闭时直接跳过）。 */
    fun recordBreadcrumb(action: String) {
        if (!engine.policy.enabled) return
        val rawAction = action.replace('\n', ' ').replace('\r', ' ').trim()
        if (rawAction.isEmpty()) return
        val cleaned = redactor.sanitizeText(rawAction, 160).trim()
        if (cleaned.isEmpty()) return
        breadcrumbs.record(clock(), cleaned, rawAction)
    }

    /**
     * 业务逻辑层主动上报报错（总开关开启时写入）。
     *
     * @param stackTrace 无 [Throwable] 时的原始文本堆栈（如系统历史退出 trace）；
     *   传入后优先使用它作为堆栈内容
     * @return 成功写入的条目；关闭或写入失败返回 null
     */
    fun recordError(
        tag: String,
        message: String,
        throwable: Throwable? = null,
        source: ErrorSource = ErrorSource.BUSINESS,
        extra: Map<String, String> = emptyMap(),
        stackTrace: String? = null
    ): ErrorLogEntry? = recordInternal(
        source = source,
        tag = tag,
        message = message,
        throwable = throwable,
        threadName = Thread.currentThread().name,
        extra = extra,
        stackTrace = stackTrace
    )

    /** 记录未捕获崩溃（由 [ChainedUncaughtExceptionHandler] 同步调用）。 */
    fun recordUncaught(thread: Thread, throwable: Throwable): ErrorLogEntry? = recordInternal(
        source = ErrorSource.UNCAUGHT,
        tag = "uncaught",
        message = throwable.message ?: throwable.javaClass.name,
        throwable = throwable,
        threadName = thread.name,
        extra = emptyMap()
    )

    /** 协程异常处理器工厂：安装到 CoroutineScope 后，协程顶层异常会落入应用报错日志。 */
    fun coroutineExceptionHandler(tag: String = "coroutine"): CoroutineExceptionHandler =
        CoroutineExceptionHandler { context: CoroutineContext, throwable: Throwable ->
            try {
                recordError(
                    tag = tag,
                    message = throwable.message ?: throwable.javaClass.name,
                    throwable = throwable,
                    source = ErrorSource.COROUTINE,
                    extra = mapOf("coroutineContext" to context.toString())
                )
            } catch (loggingError: Throwable) {
                // 记录器自身异常绝不能反向击穿协程调度器；输出到 stderr 留痕，不静默吞掉。
                Log.w(TAG, "coroutine error recording failed", loggingError)
            }
        }

    /** 清空面包屑缓冲。 */
    fun clearBreadcrumbs() = breadcrumbs.clear()

    private fun recordInternal(
        source: ErrorSource,
        tag: String,
        message: String,
        throwable: Throwable?,
        threadName: String,
        extra: Map<String, String>,
        stackTrace: String? = null
    ): ErrorLogEntry? {
        if (!engine.policy.enabled) return null
        val timestamp = clock()
        val device = try {
            deviceInfoProvider()
        } catch (e: Throwable) {
            Log.w(TAG, "device info provider failed", e)
            DeviceInfo()
        }
        val rawTag = tag.ifBlank { "app" }
        val sanitizedTag = redactor.sanitizeText(rawTag, 64)
        val rawMessage = message.ifBlank { throwable?.message.orEmpty() }.replace('\n', ' ')
        val sanitizedMessage = redactor.sanitizeText(rawMessage, 1024)
        val fullStack = stackTrace ?: throwable?.let(::formatStackTrace).orEmpty()
        val sanitizedStack = redactor.sanitizeStackTrace(fullStack)
        val sanitizedThread = redactor.sanitizeText(threadName.ifBlank { "unknown" }, 128)
        val rawBreadcrumbs = breadcrumbs.snapshot()
        val storedBreadcrumbs = rawBreadcrumbs.map { Breadcrumb(it.timestamp, it.action) }
        val rawExtra = extra
        val sanitizedExtra = rawExtra.mapValues { (_, value) -> redactor.sanitizeText(value, 256) }
        val rawViewBreadcrumbs = rawBreadcrumbs.map { Breadcrumb(it.timestamp, it.rawAction ?: it.action) }
        val rawFields = ErrorLogRaw(
            tag = rawTag.takeIf { it != sanitizedTag },
            message = rawMessage.takeIf { it != sanitizedMessage },
            stackTrace = fullStack.takeIf { it != sanitizedStack },
            breadcrumbs = rawViewBreadcrumbs.takeIf { it != storedBreadcrumbs },
            extra = rawExtra.takeIf { it != sanitizedExtra }.orEmpty()
        ).takeIf {
            it.tag != null || it.message != null || it.stackTrace != null ||
                it.breadcrumbs != null || it.extra.isNotEmpty()
        }
        val entry = ErrorLogEntry(
            id = nextId(timestamp),
            timestamp = timestamp,
            source = source,
            tag = sanitizedTag,
            message = sanitizedMessage,
            exceptionType = throwable?.javaClass?.name,
            threadName = sanitizedThread,
            stackTrace = sanitizedStack,
            appVersion = device.appVersion,
            deviceModel = device.deviceModel,
            androidVersion = device.androidVersion,
            breadcrumbs = storedBreadcrumbs,
            extra = sanitizedExtra,
            raw = rawFields
        )
        val appended = try {
            engine.append(LogChannel.ERROR, timestamp, entry.toJsonLine())
        } catch (e: RuntimeException) {
            // 记录器自身失败不得影响业务线程/崩溃链；输出 stderr 留痕。
            Log.w(TAG, "append error log failed", e)
            false
        }
        return if (appended) entry else null
    }

    private fun formatStackTrace(error: Throwable): String {
        return error.stackTraceToString()
    }

    private fun nextId(timestamp: Long): String =
        "${timestamp.toString(36)}-${sequence.incrementAndGet().toString(36)}-${Thread.currentThread().id.toString(36)}"

    /**
     * 链式未捕获异常处理器：先同步落盘记录（不抛异常），再**无条件转发**给原处理器。
     * 原处理器为空时把崩溃堆栈打到 stderr，保持「不吞崩溃」语义。
     */
    inner class ChainedUncaughtExceptionHandler(
        internal val previous: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            try {
                recordUncaught(thread, throwable)
            } catch (loggingError: Throwable) {
                Log.w(TAG, "uncaught crash recording failed", loggingError)
            } finally {
                if (previous != null) {
                    previous.uncaughtException(thread, throwable)
                } else {
                    Log.e(TAG, "Uncaught exception in thread ${thread.name}", throwable)
                }
            }
        }
    }
}

