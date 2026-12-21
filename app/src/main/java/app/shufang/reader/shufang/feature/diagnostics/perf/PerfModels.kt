@file:Suppress("LongParameterList", "MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.diagnostics.perf

import org.json.JSONObject

/** 启动类型：冷启动 / 温启动（进程保留但重建界面）/ 热启动（进程内返回前台）。 */
enum class StartupKind(val displayName: String) {
    COLD("冷启动"),
    WARM("温启动"),
    HOT("热启动")
}

/** 开书格式（不含书名等隐私字段）。 */
enum class BookFormat(val displayName: String) {
    EPUB("EPUB"),
    PDF("PDF"),
    TXT("TXT"),
    MARKDOWN("Markdown"),
    WEB_CLIP("网页剪藏"),
    MOBI("MOBI"),
    FB2("FB2"),
    CBZ("CBZ"),
    UNKNOWN("未知")
}

/** WebView 冷 / 热状态。 */
enum class WebViewState(val displayName: String) {
    NONE("无 WebView"),
    COLD("冷 WebView"),
    HOT("热 WebView")
}

/** 卡顿 / 慢操作类别。 */
enum class StallKind(val displayName: String) {
    SLOW_FRAME("慢帧"),
    MAIN_THREAD_BLOCK("主线程阻塞"),
    SLOW_IO("慢 I/O")
}

/** 慢 I/O 细分类型。 */
enum class SlowIoCategory(val displayName: String) {
    DISK("磁盘读取"),
    ROOM("Room 查询"),
    IMAGE_DECODE("大图解码"),
    FILE_WRITE("文件写入"),
    OTHER("其他")
}

/** 维一：启动耗时（TTID 首帧绘制 / TTFD 首屏可交互）。 */
data class StartupRecord(
    val timestamp: Long,
    val kind: StartupKind,
    val ttidMs: Long,
    val ttfdMs: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("ts", timestamp)
        put("kind", kind.name)
        put("ttidMs", ttidMs)
        put("ttfdMs", ttfdMs)
    }

    fun toJsonLine(): String = toJson().toString()
}

/** 维二：开书与解析耗时（冷 / 热 WebView，分段 ms；bookIdHash 为不可逆哈希，从不存书名）。 */
data class BookOpenRecord(
    val timestamp: Long,
    val format: BookFormat,
    val fileSizeBytes: Long,
    val wordCount: Long,
    val webViewState: WebViewState,
    val diskReadMs: Long,
    val parseMs: Long,
    val hydrateMs: Long,
    val firstVisibleMs: Long,
    val totalMs: Long,
    val bookIdHash: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("ts", timestamp)
        put("format", format.name)
        put("sizeBytes", fileSizeBytes)
        put("wordCount", wordCount)
        put("webView", webViewState.name)
        put("diskReadMs", diskReadMs)
        put("parseMs", parseMs)
        put("hydrateMs", hydrateMs)
        put("firstVisibleMs", firstVisibleMs)
        put("totalMs", totalMs)
        if (bookIdHash == null) put("bookIdHash", JSONObject.NULL) else put("bookIdHash", bookIdHash)
    }

    fun toJsonLine(): String = toJson().toString()
}

/** 维三：单帧样本（仅内存环形缓冲，低采样异步写盘不记录每一帧）。 */
data class FrameSample(
    val timestamp: Long,
    val durationMs: Double,
    val refreshHz: Float
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("ts", timestamp)
        put("ms", durationMs)
        put("hz", refreshHz.toDouble())
    }
}

/** 维三：渲染掉帧统计（P50 / P95 / P99、掉帧率、当前刷新率、连续掉帧峰值）。 */
data class FrameStats(
    val sampleCount: Int,
    val totalFrames: Long,
    val jankFrames: Long,
    val jankRatePercent: Double,
    val p50Ms: Double,
    val p95Ms: Double,
    val p99Ms: Double,
    val refreshHz: Float,
    val maxConsecutiveJank: Int
)

/** 维四：内存采样原始读数（Android 侧只负责采集，纯逻辑评估低水位）。 */
data class PerfMemoryReading(
    val javaHeapUsedBytes: Long,
    val javaHeapMaxBytes: Long,
    val nativeHeapUsedBytes: Long,
    val availableBytes: Long,
    val totalBytes: Long,
    val systemLowMemory: Boolean = false,
    val gcCount: Long = 0L,
    val gcTimeMs: Long = 0L
)

/** 维四：一次内存与 GC 快照。 */
data class MemorySnapshot(
    val timestamp: Long,
    val javaHeapUsedBytes: Long,
    val javaHeapMaxBytes: Long,
    val nativeHeapUsedBytes: Long,
    val availableBytes: Long,
    val totalBytes: Long,
    val lowMemory: Boolean,
    val gcCount: Long,
    val gcTimeMs: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("ts", timestamp)
        put("javaUsedBytes", javaHeapUsedBytes)
        put("javaMaxBytes", javaHeapMaxBytes)
        put("nativeUsedBytes", nativeHeapUsedBytes)
        put("availableBytes", availableBytes)
        put("totalBytes", totalBytes)
        put("lowMemory", lowMemory)
        put("gcCount", gcCount)
        put("gcTimeMs", gcTimeMs)
    }

    fun toJsonLine(): String = toJson().toString()
}

/** 维五：主线程阻塞 / 慢帧 / 慢 I/O 记录（operation 与 summary 入库前已脱敏）。 */
data class StallRecord(
    val timestamp: Long,
    val kind: StallKind,
    val category: SlowIoCategory?,
    val operation: String,
    val durationMs: Long,
    val thresholdMs: Long,
    val summary: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("ts", timestamp)
        put("kind", kind.name)
        if (category == null) put("category", JSONObject.NULL) else put("category", category.name)
        put("operation", operation)
        put("durationMs", durationMs)
        put("thresholdMs", thresholdMs)
        put("summary", summary)
    }

    fun toJsonLine(): String = toJson().toString()
}

/** 维六：网络分层耗时（DNS / TCP 连接 / TLS / 发送 / 首包 / 传输 / 总耗时）。 */
data class NetworkTimingRecord(
    val timestamp: Long,
    val method: String,
    val host: String,
    val path: String,
    val protocolName: String? = null,
    val statusCode: Int? = null,
    val failed: Boolean = false,
    val errorSummary: String? = null,
    val dnsMs: Long? = null,
    val connectMs: Long? = null,
    val tlsMs: Long? = null,
    val sendMs: Long? = null,
    val ttfbMs: Long? = null,
    val transferMs: Long? = null,
    val totalMs: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("ts", timestamp)
        put("method", method)
        put("host", host)
        put("path", path)
        if (protocolName == null) put("protocol", JSONObject.NULL) else put("protocol", protocolName)
        if (statusCode == null) put("status", JSONObject.NULL) else put("status", statusCode)
        put("failed", failed)
        if (errorSummary == null) put("error", JSONObject.NULL) else put("error", errorSummary)
        putOptional("dnsMs", dnsMs)
        putOptional("connectMs", connectMs)
        putOptional("tlsMs", tlsMs)
        putOptional("sendMs", sendMs)
        putOptional("ttfbMs", ttfbMs)
        putOptional("transferMs", transferMs)
        put("totalMs", totalMs)
    }

    private fun JSONObject.putOptional(key: String, value: Long?) {
        if (value == null) put(key, JSONObject.NULL) else put(key, value)
    }

    fun toJsonLine(): String = toJson().toString()
}

/** 维六：Android 14+ 发热降频状态快照。 */
data class ThermalRecord(
    val timestamp: Long,
    val status: Int,
    val throttling: Boolean
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("ts", timestamp)
        put("status", status)
        put("label", ThermalStatuses.label(status))
        put("throttling", throttling)
    }

    fun toJsonLine(): String = toJson().toString()
}

/** 发热状态映射（与 PowerManager.THERMAL_STATUS_* 常量数值一致）。 */
object ThermalStatuses {
    const val STATUS_NONE: Int = 0
    const val STATUS_LIGHT: Int = 1
    const val STATUS_MODERATE: Int = 2
    const val STATUS_SEVERE: Int = 3
    const val STATUS_CRITICAL: Int = 4
    const val STATUS_EMERGENCY: Int = 5
    const val STATUS_SHUTDOWN: Int = 6

    fun clamp(status: Int): Int = status.coerceIn(STATUS_NONE, STATUS_SHUTDOWN)

    fun isThrottling(status: Int): Boolean = clamp(status) >= STATUS_MODERATE

    fun label(status: Int): String = when (clamp(status)) {
        STATUS_NONE -> "正常"
        STATUS_LIGHT -> "轻微发热"
        STATUS_MODERATE -> "中度降频"
        STATUS_SEVERE -> "严重降频"
        STATUS_CRITICAL -> "临界"
        STATUS_EMERGENCY -> "紧急"
        else -> "关机"
    }
}
