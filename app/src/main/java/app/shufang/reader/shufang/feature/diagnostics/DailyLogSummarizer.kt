@file:Suppress("ReturnCount")
package app.shufang.reader.shufang.feature.diagnostics

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 按天 `.txt` 日志行摘要器：把结构化 Request / Error 条目压成一行人类可读摘要。
 *
 * 只输出安全字段（时间、通道、方法/主机+路径/状态/耗时，或来源/标签/已脱敏消息），
 * 不包含请求/响应体、请求头、面包屑、完整堆栈或私有 `raw` 字段；
 * 输出随后仍会经 [DailyLogRotator] 再做一次严格脱敏与截断。
 */
internal object DailyLogSummarizer {
    private const val MAX_ERROR_MESSAGE_CHARS: Int = 200
    private const val MAX_FALLBACK_CHARS: Int = 1024
    private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)

    fun summarize(channel: LogChannel, timestamp: Long, jsonLine: String): String {
        val time = TIME_FORMATTER.format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))
        return when (channel) {
            LogChannel.REQUEST -> RequestLogEntry.fromJsonLine(jsonLine)?.let { entry ->
                val target = if (entry.path.isBlank() || entry.path == "/") {
                    entry.host
                } else {
                    "${entry.host}${entry.path}"
                }
                val status = entry.statusCode?.toString() ?: "ERR"
                "$time [请求] ${entry.method.uppercase(Locale.ROOT)} $target $status ${entry.durationMs}ms"
            } ?: fallbackSummary(time, channel, jsonLine)

            LogChannel.ERROR -> ErrorLogEntry.fromJsonLine(jsonLine)?.let { entry ->
                val detail = entry.message.ifBlank { entry.exceptionType.orEmpty() }
                    .take(MAX_ERROR_MESSAGE_CHARS)
                "$time [报错] ${entry.source.label} ${entry.tag}: $detail"
            } ?: fallbackSummary(time, channel, jsonLine)
        }
    }

    private fun fallbackSummary(time: String, channel: LogChannel, jsonLine: String): String {
        val snippet = jsonLine.take(MAX_FALLBACK_CHARS)
        return "$time [${channel.displayName}] $snippet"
    }
}
