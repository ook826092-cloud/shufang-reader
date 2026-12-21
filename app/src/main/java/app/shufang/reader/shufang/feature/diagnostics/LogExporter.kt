package app.shufang.reader.shufang.feature.diagnostics

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** 导出格式：JSON / TXT / Markdown。 */
enum class LogExportFormat(val extension: String, val mimeType: String, val displayName: String) {
    JSON("json", "application/json", "JSON"),
    TXT("txt", "text/plain", "TXT"),
    MARKDOWN("md", "text/markdown", "Markdown")
}

/** 导出范围。 */
enum class LogExportScope {
    ALL,
    REQUESTS,
    ERRORS
}

/** 导出报告的结构化元信息。 */
data class LogExportMeta(
    val exportedAt: Long,
    val appVersion: String,
    val deviceModel: String,
    val androidVersion: String,
    val policy: LogRetentionPolicy,
    val requestCount: Int,
    val errorCount: Int,
    val skippedCorruptLines: Int,
    /** 是否已脱敏；`false` 表示用户主动关闭了「分享/导出时自动脱敏」。 */
    val redacted: Boolean = true
)

/** 一次导出生成的报告文本 + 元信息。 */
data class LogReport(
    val format: LogExportFormat,
    val content: String,
    val meta: LogExportMeta
)

/**
 * 日志导出器：把两类日志渲染为 JSON / TXT / Markdown 报告。
 *
 * 所有字段在导出前都会再次交给 [LogRedactor] 清洗（纵深防御：即使存储的旧条目来自旧版本，
 * 导出时也不会漏出 Authorization / Cookie / query token / 报错文本里的凭据）。
 * JSON 报告包含结构化 meta（App 版本、设备、Android 版本、导出时间、保留策略、条数）。
 */
class LogExporter(
    private val engine: LogRetentionEngine,
    private val redactor: LogRedactor = LogRedactor(),
    private val deviceInfoProvider: () -> DeviceInfo = { DeviceInfo.fromAndroid() },
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val appVersion: String = "unknown"
) {

    /**
     * 生成报告文本。
     *
     * @param limitPerChannel 每个通道最多导出最新多少条；默认全量
     * @param redact 默认 `true`（分享/导出时自动脱敏）；用户主动关闭时传 `false`，合并私有 `raw` 字段导出原文
     */
    fun generate(
        format: LogExportFormat,
        scope: LogExportScope = LogExportScope.ALL,
        limitPerChannel: Int = Int.MAX_VALUE,
        redact: Boolean = true
    ): LogReport {
        val builder = StringBuilder()
        val meta = render(format, scope, limitPerChannel, redact, builder)
        return LogReport(format = format, content = builder.toString(), meta = meta)
    }

    /** 生成并写入文件（UTF-8，流式写入，自动关闭流）。 */
    fun exportToFile(
        file: File,
        format: LogExportFormat,
        scope: LogExportScope = LogExportScope.ALL,
        limitPerChannel: Int = Int.MAX_VALUE,
        redact: Boolean = true
    ): File {
        file.parentFile?.mkdirs()
        FileOutputStream(file, false).use { output ->
            OutputStreamWriter(output, Charsets.UTF_8).use { writer ->
                BufferedWriter(writer).use { buffered ->
                    render(format, scope, limitPerChannel, redact, buffered)
                    buffered.flush()
                }
            }
        }
        return file
    }

    private fun render(
        format: LogExportFormat,
        scope: LogExportScope,
        limitPerChannel: Int,
        redact: Boolean,
        out: Appendable
    ): LogExportMeta {
        var skipped = 0
        val activeRedactor = if (redact) redactor else LogRedactor(redact = false)
        val requests = ArrayList<RequestLogEntry>()
        if (scope != LogExportScope.ERRORS) {
            for (line in engine.readAll(LogChannel.REQUEST, limitPerChannel)) {
                val parsed = RequestLogEntry.fromJsonLine(line)
                if (parsed == null) {
                    skipped += 1
                } else {
                    requests.add(activeRedactor.redactRequestEntry(parsed))
                }
            }
        }
        val errors = ArrayList<ErrorLogEntry>()
        if (scope != LogExportScope.REQUESTS) {
            for (line in engine.readAll(LogChannel.ERROR, limitPerChannel)) {
                val parsed = ErrorLogEntry.fromJsonLine(line)
                if (parsed == null) {
                    skipped += 1
                } else {
                    errors.add(activeRedactor.redactErrorEntry(parsed))
                }
            }
        }
        val device = try {
            deviceInfoProvider()
        } catch (e: Throwable) {
            Log.w("ShufangLog", "exporter device info failed", e)
            DeviceInfo()
        }
        val exportedAt = clock()
        val meta = LogExportMeta(
            exportedAt = exportedAt,
            appVersion = appVersion.ifBlank { device.appVersion },
            deviceModel = device.deviceModel,
            androidVersion = device.androidVersion,
            policy = engine.policy,
            requestCount = requests.size,
            errorCount = errors.size,
            skippedCorruptLines = skipped,
            redacted = redact
        )
        when (format) {
            LogExportFormat.JSON -> out.append(renderJson(requests, errors, meta, activeRedactor))
            LogExportFormat.TXT -> renderTxt(requests, errors, meta, activeRedactor, out)
            LogExportFormat.MARKDOWN -> renderMarkdown(requests, errors, meta, activeRedactor, out)
        }
        return meta
    }

    // ─── JSON ───

    private fun renderJson(
        requests: List<RequestLogEntry>,
        errors: List<ErrorLogEntry>,
        meta: LogExportMeta,
        redactor: LogRedactor
    ): String {
        val root = JSONObject().apply {
            put("schema", "shufang-log-report/v1")
            put("format", "json")
            if (!meta.redacted) {
                put("notice", "未脱敏警示：本报告包含原始敏感字段（Authorization/Cookie/token/邮箱/IP 等），仅限本地排查，请勿公开分享。")
            }
            put("exportedAt", meta.exportedAt)
            put("exportedAtIso", formatIso(meta.exportedAt))
            put("meta", JSONObject().apply {
                put("appVersion", meta.appVersion)
                put("deviceModel", meta.deviceModel)
                put("androidVersion", meta.androidVersion)
                put("requestLogCount", meta.requestCount)
                put("errorLogCount", meta.errorCount)
                put("skippedCorruptLines", meta.skippedCorruptLines)
                put("redacted", meta.redacted)
            })
            put("retention", JSONObject().apply {
                put("enabled", meta.policy.enabled)
                if (meta.policy.retentionDays == null) put("retentionDays", JSONObject.NULL) else put("retentionDays", meta.policy.retentionDays)
                if (meta.policy.maxSizeMb == null) put("maxSizeMb", JSONObject.NULL) else put("maxSizeMb", meta.policy.maxSizeMb)
            })
            val requestArray = JSONArray()
            for (entry in requests) {
                requestArray.put(JSONObject().apply {
                    put("id", entry.id)
                    put("timestamp", entry.timestamp)
                    put("time", formatLocal(entry.timestamp))
                    put("method", entry.method)
                    put("url", redactor.sanitizeUrl(entry.url))
                    put("host", entry.host)
                    put("path", entry.path)
                    if (entry.statusCode == null) put("status", JSONObject.NULL) else put("status", entry.statusCode)
                    put("durationMs", entry.durationMs)
                    if (entry.protocol == null) put("protocol", JSONObject.NULL) else put("protocol", entry.protocol)
                    put("requestHeaders", JSONObject(redactor.redactHeaders(entry.requestHeaders)))
                    put("responseHeaders", JSONObject(redactor.redactHeaders(entry.responseHeaders)))
                    if (entry.requestBodySummary == null) put("requestBodySummary", JSONObject.NULL) else put("requestBodySummary", redactor.sanitizeBody(entry.requestBodySummary))
                    if (entry.responseBodySummary == null) put("responseBodySummary", JSONObject.NULL) else put("responseBodySummary", redactor.sanitizeBody(entry.responseBodySummary))
                    if (entry.responseBytes == null) put("responseBytes", JSONObject.NULL) else put("responseBytes", entry.responseBytes)
                    if (entry.error == null) put("error", JSONObject.NULL) else put("error", redactor.sanitizeText(entry.error, 512))
                })
            }
            put("requestLogs", requestArray)
            val errorArray = JSONArray()
            for (entry in errors) {
                errorArray.put(JSONObject().apply {
                    put("id", entry.id)
                    put("timestamp", entry.timestamp)
                    put("time", formatLocal(entry.timestamp))
                    put("source", entry.source.name)
                    put("tag", entry.tag)
                    put("message", redactor.sanitizeText(entry.message, 1024))
                    if (entry.exceptionType == null) put("exceptionType", JSONObject.NULL) else put("exceptionType", entry.exceptionType)
                    put("thread", entry.threadName)
                    put("stackTrace", redactor.sanitizeStackTrace(entry.stackTrace))
                    put("appVersion", entry.appVersion)
                    put("deviceModel", entry.deviceModel)
                    put("androidVersion", entry.androidVersion)
                    val crumbs = JSONArray()
                    for (crumb in entry.breadcrumbs) {
                        crumbs.put(JSONObject().apply {
                            put("timestamp", crumb.timestamp)
                            put("time", formatLocal(crumb.timestamp))
                            put("action", redactor.sanitizeText(crumb.action, 160))
                        })
                    }
                    put("breadcrumbs", crumbs)
                    put("extra", JSONObject(entry.extra.mapValues { (_, value) -> redactor.sanitizeText(value, 256) }))
                })
            }
            put("errorLogs", errorArray)
        }
        return root.toString(2)
    }

    // ─── TXT ───

    private fun renderTxt(
        requests: List<RequestLogEntry>,
        errors: List<ErrorLogEntry>,
        meta: LogExportMeta,
        redactor: LogRedactor,
        out: Appendable
    ) {
        out.append("随身书房 · 日志报告（TXT）\n")
        out.append("生成时间: ").append(formatLocal(meta.exportedAt)).append(" (").append(formatIso(meta.exportedAt)).append(")\n")
        out.append("App 版本: ").append(meta.appVersion).append("\n")
        out.append("设备: ").append(meta.deviceModel).append("\n")
        out.append("系统: ").append(meta.androidVersion).append("\n")
        out.append("日志总开关: ").append(if (meta.policy.enabled) "开启" else "关闭").append("\n")
        out.append("自动删除: ").append(describeRetention(meta.policy)).append("\n")
        out.append("大小上限: ").append(describeSize(meta.policy)).append("\n")
        out.append("网络请求日志: ").append(meta.requestCount.toString()).append(" 条\n")
        out.append("应用报错日志: ").append(meta.errorCount.toString()).append(" 条\n")
        if (meta.skippedCorruptLines > 0) {
            out.append("跳过损坏行: ").append(meta.skippedCorruptLines.toString()).append("\n")
        }
        if (meta.redacted) {
            out.append("说明: URL query token、Authorization/Cookie/X-API-Key 等敏感头与报错文本均已脱敏。\n")
        } else {
            out.append("警示: 本报告未脱敏，包含原始敏感字段（Authorization/Cookie/token/邮箱/IP 等），仅限本地排查，勿公开分享。\n")
        }
        out.append('\n')

        out.append("==================== 网络请求日志（").append(meta.requestCount.toString()).append(" 条） ====================\n")
        if (requests.isEmpty()) {
            out.append("（无记录）\n")
        }
        requests.forEachIndexed { index, entry ->
            out.append('\n')
            out.append("[").append((index + 1).toString()).append("] ")
                .append(formatLocal(entry.timestamp)).append("  ")
                .append(entry.method).append(" ")
                .append(entry.statusCode?.toString() ?: "ERR").append("  ")
                .append(entry.durationMs.toString()).append("ms  ")
                .append(redactor.sanitizeUrl(entry.url)).append("\n")
            val statusLine = if (entry.statusCode != null) {
                "${entry.statusCode} (${entry.statusFamily.name})"
            } else {
                "网络异常"
            }
            out.append("    状态: ").append(statusLine).append("\n")
            if (!entry.protocol.isNullOrBlank()) out.append("    协议: ").append(entry.protocol).append("\n")
            if (entry.responseBytes != null) {
                out.append("    响应大小: ").append(LargePayloadOmitter.formatBytes(entry.responseBytes)).append("\n")
            }
            if (entry.error != null) {
                out.append("    错误: ").append(redactor.sanitizeText(entry.error, 512)).append("\n")
            }
            appendHeaderBlockTxt(out, "请求头", entry.requestHeaders, redactor)
            appendHeaderBlockTxt(out, "响应头", entry.responseHeaders, redactor)
            if (entry.requestBodySummary != null) {
                appendIndentedBlockTxt(out, "请求体摘要", redactor.sanitizeBody(entry.requestBodySummary))
            }
            if (entry.responseBodySummary != null) {
                appendIndentedBlockTxt(out, "响应体摘要", redactor.sanitizeBody(entry.responseBodySummary))
            }
        }

        out.append('\n')
        out.append("==================== 应用报错日志（").append(meta.errorCount.toString()).append(" 条） ====================\n")
        if (errors.isEmpty()) {
            out.append("（无记录）\n")
        }
        errors.forEachIndexed { index, entry ->
            out.append('\n')
            out.append("[").append((index + 1).toString()).append(" ")
                .append(formatLocal(entry.timestamp)).append("] ")
                .append("[").append(entry.source.label).append("] ")
                .append("tag=").append(entry.tag).append("\n")
            if (entry.exceptionType != null) out.append("    异常类型: ").append(entry.exceptionType).append("\n")
            out.append("    消息: ").append(redactor.sanitizeText(entry.message, 1024)).append("\n")
            out.append("    线程: ").append(entry.threadName).append("\n")
            out.append("    App: ").append(entry.appVersion).append(" / 设备: ").append(entry.deviceModel)
                .append(" / 系统: ").append(entry.androidVersion).append("\n")
            if (entry.breadcrumbs.isNotEmpty()) {
                out.append("    最近操作面包屑:\n")
                for (crumb in entry.breadcrumbs) {
                    out.append("      - ").append(formatTimeOnly(crumb.timestamp)).append("  ")
                        .append(redactor.sanitizeText(crumb.action, 160)).append("\n")
                }
            }
            if (entry.extra.isNotEmpty()) {
                out.append("    附加字段:\n")
                for ((key, value) in entry.extra) {
                    out.append("      ").append(key).append(": ").append(redactor.sanitizeText(value, 256)).append("\n")
                }
            }
            appendIndentedBlockTxt(out, "完整堆栈", redactor.sanitizeStackTrace(entry.stackTrace))
        }
    }

    private fun appendHeaderBlockTxt(out: Appendable, title: String, headers: Map<String, String>, redactor: LogRedactor) {
        if (headers.isEmpty()) return
        out.append("    ").append(title).append(":\n")
        for ((name, value) in redactor.redactHeaders(headers)) {
            out.append("      ").append(name).append(": ").append(value).append("\n")
        }
    }

    private fun appendIndentedBlockTxt(out: Appendable, title: String, value: String) {
        if (value.isEmpty()) return
        out.append("    ").append(title).append(":\n")
        for (line in value.split('\n')) {
            out.append("      ").append(line).append("\n")
        }
    }

    // ─── Markdown ───

    private fun renderMarkdown(
        requests: List<RequestLogEntry>,
        errors: List<ErrorLogEntry>,
        meta: LogExportMeta,
        redactor: LogRedactor,
        out: Appendable
    ) {
        out.append("# 随身书房 · 日志报告\n\n")
        out.append("> 生成时间：").append(formatLocal(meta.exportedAt))
            .append("（").append(formatIso(meta.exportedAt)).append("）\n")
        if (meta.redacted) {
            out.append("> 脱敏说明：URL query token、`Authorization` / `Cookie` / `Set-Cookie` / `X-API-Key` 等敏感头与报错文本均已清洗。\n\n")
        } else {
            out.append("> **未脱敏警示**：本报告包含原始敏感字段（`Authorization` / `Cookie` / token / 邮箱 / IP 等），仅限本地排查，请勿公开分享。\n\n")
        }
        out.append("| 项目 | 值 |\n| --- | --- |\n")
        out.append("| App 版本 | ").append(mdCell(meta.appVersion)).append(" |\n")
        out.append("| 设备 | ").append(mdCell(meta.deviceModel)).append(" |\n")
        out.append("| 系统 | ").append(mdCell(meta.androidVersion)).append(" |\n")
        out.append("| 日志总开关 | ").append(if (meta.policy.enabled) "开启" else "关闭").append(" |\n")
        out.append("| 自动删除 | ").append(mdCell(describeRetention(meta.policy))).append(" |\n")
        out.append("| 大小上限 | ").append(mdCell(describeSize(meta.policy))).append(" |\n")
        out.append("| 网络请求日志 | ").append(meta.requestCount.toString()).append(" 条 |\n")
        out.append("| 应用报错日志 | ").append(meta.errorCount.toString()).append(" 条 |\n")
        if (meta.skippedCorruptLines > 0) {
            out.append("| 跳过损坏行 | ").append(meta.skippedCorruptLines.toString()).append(" |\n")
        }
        out.append('\n')

        out.append("## 网络请求日志（").append(meta.requestCount.toString()).append(" 条）\n\n")
        if (requests.isEmpty()) {
            out.append("_无记录_\n\n")
        }
        requests.forEachIndexed { index, entry ->
            out.append("### ").append((index + 1).toString()).append(". `")
                .append(mdInline(entry.method)).append("` `")
                .append(mdInline(redactor.sanitizeUrl(entry.url))).append("` — ")
                .append(entry.statusCode?.toString() ?: "网络异常")
                .append(" · ").append(entry.durationMs.toString()).append(" ms\n\n")
            out.append("- 时间：").append(formatLocal(entry.timestamp)).append("\n")
            out.append("- 状态：").append(entry.statusCode?.toString() ?: "无响应（网络异常）")
                .append("（").append(entry.statusFamily.name).append("）\n")
            out.append("- 耗时：").append(entry.durationMs.toString()).append(" ms\n")
            if (!entry.protocol.isNullOrBlank()) out.append("- 协议：").append(mdCell(entry.protocol)).append("\n")
            if (entry.responseBytes != null) {
                out.append("- 响应大小：").append(LargePayloadOmitter.formatBytes(entry.responseBytes)).append("\n")
            }
            out.append("- 域名：").append(mdInline(entry.host)).append("　路径：").append(mdInline(entry.path)).append("\n")
            if (entry.error != null) {
                out.append("- 错误：").append(mdInline(redactor.sanitizeText(entry.error, 512))).append("\n")
            }
            out.append('\n')
            appendHeadersMd(out, "请求头", entry.requestHeaders, redactor)
            appendHeadersMd(out, "响应头", entry.responseHeaders, redactor)
            if (entry.requestBodySummary != null) {
                appendFenceMd(out, "请求体摘要", "text", redactor.sanitizeBody(entry.requestBodySummary))
            }
            if (entry.responseBodySummary != null) {
                appendFenceMd(out, "响应体摘要", "text", redactor.sanitizeBody(entry.responseBodySummary))
            }
        }

        out.append("## 应用报错日志（").append(meta.errorCount.toString()).append(" 条）\n\n")
        if (errors.isEmpty()) {
            out.append("_无记录_\n\n")
        }
        errors.forEachIndexed { index, entry ->
            out.append("### ").append((index + 1).toString()).append(". [")
                .append(mdInline(entry.source.label)).append("] `")
                .append(mdInline(entry.tag)).append("` — ")
                .append(mdInline(entry.exceptionType ?: "Error")).append("\n\n")
            out.append("- 时间：").append(formatLocal(entry.timestamp)).append("\n")
            out.append("- 来源：").append(mdInline(entry.source.label)).append("\n")
            out.append("- 线程：").append(mdInline(entry.threadName)).append("\n")
            out.append("- 消息：").append(mdInline(redactor.sanitizeText(entry.message, 1024))).append("\n")
            out.append("- App：").append(mdCell(entry.appVersion))
                .append("　设备：").append(mdCell(entry.deviceModel))
                .append("　系统：").append(mdCell(entry.androidVersion)).append("\n\n")
            if (entry.breadcrumbs.isNotEmpty()) {
                out.append("**最近操作面包屑**\n\n")
                entry.breadcrumbs.forEachIndexed { crumbIndex, crumb ->
                    out.append((crumbIndex + 1).toString()).append(". `")
                        .append(formatTimeOnly(crumb.timestamp)).append("` ")
                        .append(mdInline(redactor.sanitizeText(crumb.action, 160))).append("\n")
                }
                out.append('\n')
            }
            if (entry.extra.isNotEmpty()) {
                out.append("**附加字段**\n\n")
                for ((key, value) in entry.extra) {
                    out.append("- `").append(mdInline(key)).append("`: ")
                        .append(mdInline(redactor.sanitizeText(value, 256))).append("\n")
                }
                out.append('\n')
            }
            appendFenceMd(out, "完整堆栈", "text", redactor.sanitizeStackTrace(entry.stackTrace))
        }
    }

    private fun appendHeadersMd(out: Appendable, title: String, headers: Map<String, String>, redactor: LogRedactor) {
        if (headers.isEmpty()) return
        val sanitized = redactor.redactHeaders(headers)
        val content = sanitized.entries.joinToString("\n") { (name, value) -> "$name: $value" }
        appendFenceMd(out, title, "http", content)
    }

    private fun appendFenceMd(out: Appendable, title: String, language: String, content: String) {
        if (content.isEmpty()) return
        val fence = fenceFor(content)
        out.append("**").append(title).append("**\n\n")
        out.append(fence).append(language).append('\n')
        out.append(content)
        if (!content.endsWith('\n')) out.append('\n')
        out.append(fence).append("\n\n")
    }

    /** 选择比正文里最长反引号串更长的围栏，防止响应体/堆栈里的 ``` 截断代码块。 */
    private fun fenceFor(content: String): String {
        var longest = 2
        var current = 0
        for (ch in content) {
            if (ch == '`') {
                current += 1
                if (current > longest) longest = current
            } else {
                current = 0
            }
        }
        val length = maxOf(3, longest + 1)
        return "`".repeat(length)
    }

    private fun mdCell(value: String): String =
        value.replace("|", "\\|").replace('\n', ' ').replace('\r', ' ')

    private fun mdInline(value: String): String =
        value.replace("`", "'").replace('\n', ' ').replace('\r', ' ')

    private fun describeRetention(policy: LogRetentionPolicy): String =
        policy.retentionDays?.takeIf { it > 0 }?.let { "$it 天" } ?: "永久保留"

    private fun describeSize(policy: LogRetentionPolicy): String =
        policy.maxSizeMb?.takeIf { it > 0 }?.let { "$it MB" } ?: "无上限"

    private fun formatLocal(epochMs: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        formatter.timeZone = TimeZone.getDefault()
        return formatter.format(Date(epochMs))
    }

    private fun formatTimeOnly(epochMs: Long): String {
        val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
        formatter.timeZone = TimeZone.getDefault()
        return formatter.format(Date(epochMs))
    }

    private fun formatIso(epochMs: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US)
        formatter.timeZone = TimeZone.getDefault()
        return formatter.format(Date(epochMs))
    }
}
