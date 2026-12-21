@file:Suppress("CyclomaticComplexMethod")

package app.shufang.reader.shufang.feature.diagnostics.perf

import app.shufang.reader.shufang.feature.diagnostics.DeviceInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter

/** 性能报告导出格式：JSON / TXT 纯文本摘要。 */
enum class PerfExportFormat(val extension: String, val mimeType: String, val displayName: String) {
    JSON("json", "application/json", "JSON"),
    TXT("txt", "text/plain", "TXT")
}

/** 导出报告元信息（默认且始终脱敏）。 */
data class PerfExportMeta(
    val format: PerfExportFormat,
    val exportedAt: Long,
    val appVersion: String,
    val deviceModel: String,
    val androidVersion: String,
    val recordCount: Int,
    val redacted: Boolean = true
)

/** 一次导出生成的报告文本 + 元信息。 */
data class PerfReport(
    val format: PerfExportFormat,
    val content: String,
    val meta: PerfExportMeta
)

/**
 * 六维性能报告导出器：把 [PerfMonitorSnapshot] 渲染为 JSON 或 TXT 中文摘要。
 * 所有文本字段在导出前再次经 [PerfRedactor] 清洗（纵深防御）；书名从不采集，
 * 开书记录只保留 16 位哈希。
 */
class PerfExporter(
    private val redactor: PerfRedactor = PerfRedactor(),
    private val deviceInfoProvider: () -> DeviceInfo = { DeviceInfo.fromAndroid() },
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val appVersion: String = "unknown"
) {

    fun generate(snapshot: PerfMonitorSnapshot, format: PerfExportFormat): PerfReport {
        val device = try {
            deviceInfoProvider()
        } catch (ignore: RuntimeException) {
            DeviceInfo()
        }
        val meta = PerfExportMeta(
            format = format,
            exportedAt = clock(),
            appVersion = appVersion.ifBlank { device.appVersion },
            deviceModel = device.deviceModel,
            androidVersion = device.androidVersion,
            recordCount = snapshot.totalBufferedRecords
        )
        val content = when (format) {
            PerfExportFormat.JSON -> renderPerfJson(snapshot, meta, redactor)
            PerfExportFormat.TXT -> renderPerfTxt(snapshot, meta, redactor)
        }
        return PerfReport(format = format, content = content, meta = meta)
    }

    /** 写入 UTF-8 文件（覆盖写，自动创建父目录与关闭流）。 */
    fun exportToFile(file: File, snapshot: PerfMonitorSnapshot, format: PerfExportFormat): File {
        val report = generate(snapshot, format)
        file.parentFile?.mkdirs()
        FileOutputStream(file, false).use { output ->
            OutputStreamWriter(output, Charsets.UTF_8).use { writer ->
                BufferedWriter(writer).use { buffered ->
                    buffered.write(report.content)
                    buffered.flush()
                }
            }
        }
        return file
    }
}

internal const val PERF_REPORT_SCHEMA: String = "shufang-perf-report/v1"
internal const val PERF_PRIVACY_NOTE: String =
    "仅本机生成；书名从不采集，书籍标识仅保存哈希，文本摘要已脱敏。"

internal fun renderPerfJson(
    snapshot: PerfMonitorSnapshot,
    meta: PerfExportMeta,
    redactor: PerfRedactor
): String {
    val root = JSONObject().apply {
        put("schema", PERF_REPORT_SCHEMA)
        put("format", "json")
        put("exportedAt", meta.exportedAt)
        put("exportedAtIso", PerfExportFormatting.formatIso(meta.exportedAt))
        put("meta", jsonMeta(snapshot, meta))
        put("summary", jsonSummary(snapshot, redactor))
        put("records", jsonRecords(snapshot, redactor))
    }
    return root.toString(2)
}

private fun jsonMeta(snapshot: PerfMonitorSnapshot, meta: PerfExportMeta): JSONObject = JSONObject().apply {
    put("appVersion", meta.appVersion)
    put("deviceModel", meta.deviceModel)
    put("androidVersion", meta.androidVersion)
    put("enabled", snapshot.enabled)
    put("recording", snapshot.recording)
    put("gateOpen", snapshot.gateOpen)
    put("redacted", true)
    put("recordCount", meta.recordCount)
    put("privacy", JSONObject().apply {
        put("bookTitlesCollected", false)
        put("bookIdsHashed", true)
        put("textRedacted", true)
        put("note", PERF_PRIVACY_NOTE)
    })
}

private fun jsonSummary(snapshot: PerfMonitorSnapshot, redactor: PerfRedactor): JSONObject = JSONObject().apply {
    put("startup", JSONObject().apply {
        put("count", snapshot.startups.size)
        put("latest", snapshot.latestStartup?.let { startupJson(it) } ?: JSONObject.NULL)
    })
    put("bookOpen", JSONObject().apply {
        put("count", snapshot.bookOpens.size)
        put("latest", snapshot.latestBookOpen?.let { bookOpenJson(it, redactor) } ?: JSONObject.NULL)
    })
    put("frames", frameStatsJson(snapshot.frameStats))
    put("memory", JSONObject().apply {
        put("count", snapshot.memories.size)
        put("latest", snapshot.latestMemory?.let { memoryJson(it) } ?: JSONObject.NULL)
    })
    put("stalls", JSONObject().apply {
        put("slowFrameCount", snapshot.slowFrameCount)
        put("mainThreadBlockCount", snapshot.mainThreadBlockCount)
        put("slowIoCount", snapshot.slowIoCount)
        put("latest", snapshot.latestStall?.let { stallJson(it, redactor) } ?: JSONObject.NULL)
    })
    put("network", JSONObject().apply {
        put("count", snapshot.network.size)
        put("latest", snapshot.latestNetwork?.let { networkJson(it, redactor) } ?: JSONObject.NULL)
    })
    put("thermal", JSONObject().apply {
        put("count", snapshot.thermal.size)
        put("latest", snapshot.latestThermal?.let { thermalJson(it) } ?: JSONObject.NULL)
    })
}

private fun jsonRecords(snapshot: PerfMonitorSnapshot, redactor: PerfRedactor): JSONObject = JSONObject().apply {
    put("startups", JSONArray().apply { snapshot.startups.forEach { put(startupJson(it)) } })
    put("bookOpens", JSONArray().apply { snapshot.bookOpens.forEach { put(bookOpenJson(it, redactor)) } })
    put("frameSamples", JSONArray().apply { snapshot.frameSamples.forEach { put(frameSampleJson(it)) } })
    put("memories", JSONArray().apply { snapshot.memories.forEach { put(memoryJson(it)) } })
    put("stalls", JSONArray().apply { snapshot.stalls.forEach { put(stallJson(it, redactor)) } })
    put("network", JSONArray().apply { snapshot.network.forEach { put(networkJson(it, redactor)) } })
    put("thermal", JSONArray().apply { snapshot.thermal.forEach { put(thermalJson(it)) } })
}

private fun startupJson(record: StartupRecord): JSONObject = JSONObject().apply {
    put("ts", record.timestamp)
    put("time", PerfExportFormatting.formatLocalTime(record.timestamp))
    put("kind", record.kind.name)
    put("ttidMs", record.ttidMs)
    put("ttfdMs", record.ttfdMs)
}

private fun bookOpenJson(record: BookOpenRecord, redactor: PerfRedactor): JSONObject = JSONObject().apply {
    put("ts", record.timestamp)
    put("time", PerfExportFormatting.formatLocalTime(record.timestamp))
    put("format", record.format.name)
    put("sizeBytes", record.fileSizeBytes)
    put("wordCount", record.wordCount)
    put("webView", record.webViewState.name)
    put("diskReadMs", record.diskReadMs)
    put("parseMs", record.parseMs)
    put("hydrateMs", record.hydrateMs)
    put("firstVisibleMs", record.firstVisibleMs)
    put("totalMs", record.totalMs)
    val hash = record.bookIdHash?.takeIf { it.isNotBlank() }?.let { redactor.ensureBookIdHash(it) }
    if (hash == null) put("bookIdHash", JSONObject.NULL) else put("bookIdHash", hash)
    put("bookTitle", JSONObject.NULL)
}

private fun frameSampleJson(sample: FrameSample): JSONObject = JSONObject().apply {
    put("ts", sample.timestamp)
    put("ms", sample.durationMs)
    put("hz", sample.refreshHz.toDouble())
}

private fun frameStatsJson(stats: FrameStats): JSONObject = JSONObject().apply {
    put("sampleCount", stats.sampleCount)
    put("totalFrames", stats.totalFrames)
    put("jankFrames", stats.jankFrames)
    put("jankRatePercent", stats.jankRatePercent)
    put("p50Ms", stats.p50Ms)
    put("p95Ms", stats.p95Ms)
    put("p99Ms", stats.p99Ms)
    put("refreshHz", stats.refreshHz.toDouble())
    put("maxConsecutiveJank", stats.maxConsecutiveJank)
}

private fun memoryJson(record: MemorySnapshot): JSONObject = JSONObject().apply {
    put("ts", record.timestamp)
    put("time", PerfExportFormatting.formatLocalTime(record.timestamp))
    put("javaUsedBytes", record.javaHeapUsedBytes)
    put("javaMaxBytes", record.javaHeapMaxBytes)
    put("nativeUsedBytes", record.nativeHeapUsedBytes)
    put("availableBytes", record.availableBytes)
    put("totalBytes", record.totalBytes)
    put("lowMemory", record.lowMemory)
    put("gcCount", record.gcCount)
    put("gcTimeMs", record.gcTimeMs)
}

private fun stallJson(record: StallRecord, redactor: PerfRedactor): JSONObject = JSONObject().apply {
    put("ts", record.timestamp)
    put("time", PerfExportFormatting.formatLocalTime(record.timestamp))
    put("kind", record.kind.name)
    if (record.category == null) put("category", JSONObject.NULL) else put("category", record.category.name)
    put("operation", redactor.sanitizeText(record.operation, PerfRedactor.OPERATION_LIMIT))
    put("durationMs", record.durationMs)
    put("thresholdMs", record.thresholdMs)
    put("summary", redactor.sanitizeText(record.summary, PerfRedactor.DEFAULT_TEXT_LIMIT))
}

private fun networkJson(record: NetworkTimingRecord, redactor: PerfRedactor): JSONObject = JSONObject().apply {
    put("ts", record.timestamp)
    put("time", PerfExportFormatting.formatLocalTime(record.timestamp))
    put("method", redactor.sanitizeText(record.method, PerfRedactor.METHOD_LIMIT))
    put("host", redactor.sanitizeHost(record.host))
    put("path", redactor.sanitizeText(record.path, PerfRedactor.PATH_LIMIT))
    if (record.protocolName == null) {
        put("protocol", JSONObject.NULL)
    } else {
        put("protocol", redactor.sanitizeText(record.protocolName, PerfRedactor.PROTOCOL_LIMIT))
    }
    if (record.statusCode == null) put("status", JSONObject.NULL) else put("status", record.statusCode)
    put("failed", record.failed)
    val sanitizedError = record.errorSummary?.let { redactor.sanitizeText(it, PerfRedactor.DEFAULT_TEXT_LIMIT) }
    put("error", sanitizedError ?: JSONObject.NULL)
    putNullableLong("dnsMs", record.dnsMs)
    putNullableLong("connectMs", record.connectMs)
    putNullableLong("tlsMs", record.tlsMs)
    putNullableLong("sendMs", record.sendMs)
    putNullableLong("ttfbMs", record.ttfbMs)
    putNullableLong("transferMs", record.transferMs)
    put("totalMs", record.totalMs)
}

private fun JSONObject.putNullableLong(key: String, value: Long?) {
    if (value == null) put(key, JSONObject.NULL) else put(key, value)
}

private fun thermalJson(record: ThermalRecord): JSONObject = JSONObject().apply {
    put("ts", record.timestamp)
    put("time", PerfExportFormatting.formatLocalTime(record.timestamp))
    put("status", record.status)
    put("label", ThermalStatuses.label(record.status))
    put("throttling", record.throttling)
}
