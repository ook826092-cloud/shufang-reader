package app.shufang.reader.shufang.feature.diagnostics

import android.util.Log
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * 仅保存在应用私有沙盒中的请求原始敏感字段，供本地「显示敏感原文（仅本地）」与
 * 用户主动关闭「分享/导出时自动脱敏」时使用。仅在日志总开关打开时采集。
 */
data class RequestLogRaw(
    val url: String? = null,
    val host: String? = null,
    val requestHeaders: Map<String, String> = emptyMap(),
    val responseHeaders: Map<String, String> = emptyMap(),
    val requestBodySummary: String? = null,
    val responseBodySummary: String? = null,
    val error: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        if (url != null) put("url", url)
        if (host != null) put("host", host)
        if (requestHeaders.isNotEmpty()) put("reqHeaders", JSONObject(requestHeaders))
        if (responseHeaders.isNotEmpty()) put("respHeaders", JSONObject(responseHeaders))
        if (requestBodySummary != null) put("reqBody", requestBodySummary)
        if (responseBodySummary != null) put("respBody", responseBodySummary)
        if (error != null) put("error", error)
    }

    companion object {
        fun fromJson(json: JSONObject?): RequestLogRaw? {
            if (json == null) return null
            return RequestLogRaw(
                url = json.optStringOrNull("url"),
                host = json.optStringOrNull("host"),
                requestHeaders = json.optJSONObject("reqHeaders")?.toStringMap().orEmpty(),
                responseHeaders = json.optJSONObject("respHeaders")?.toStringMap().orEmpty(),
                requestBodySummary = json.optStringOrNull("reqBody"),
                responseBodySummary = json.optStringOrNull("respBody"),
                error = json.optStringOrNull("error")
            )
        }
    }
}

/**
 * 一条网络请求日志（对外展示与默认导出的字段均已脱敏）。首字段 `ts` 供 [LogRetentionEngine] 做时间清理。
 */
data class RequestLogEntry(
    val id: String,
    val timestamp: Long,
    val method: String,
    /** 已脱敏的完整 URL（query 中敏感参数值替换为 `[REDACTED]`）。 */
    val url: String,
    val host: String,
    val path: String,
    /** HTTP 状态码；网络异常时为 null。 */
    val statusCode: Int?,
    val durationMs: Long,
    val protocol: String? = null,
    val requestHeaders: Map<String, String> = emptyMap(),
    val responseHeaders: Map<String, String> = emptyMap(),
    val requestBodySummary: String? = null,
    val responseBodySummary: String? = null,
    val responseBytes: Long? = null,
    val error: String? = null,
    /** 私有原始字段（仅本地沙盒保存）；旧日志或没有敏感差异时为 null。 */
    val raw: RequestLogRaw? = null
) {
    /** 展示/导出原文时合并 raw 字段；没有 raw 时回退到已存（脱敏）字段。 */
    fun withRawView(): RequestLogEntry {
        val r = raw ?: return this
        return copy(
            url = r.url ?: url,
            host = r.host ?: host,
            requestHeaders = r.requestHeaders.ifEmpty { requestHeaders },
            responseHeaders = r.responseHeaders.ifEmpty { responseHeaders },
            requestBodySummary = r.requestBodySummary ?: requestBodySummary,
            responseBodySummary = r.responseBodySummary ?: responseBodySummary,
            error = r.error ?: error
        )
    }
    /** 状态码分类：2xx/3xx/4xx/5xx/异常。 */
    val statusFamily: StatusFamily
        get() {
            val code = statusCode ?: return StatusFamily.ERROR
            return when (code) {
                in 200..299 -> StatusFamily.SUCCESS
                in 300..399 -> StatusFamily.REDIRECT
                in 400..499 -> StatusFamily.CLIENT_ERROR
                in 500..599 -> StatusFamily.SERVER_ERROR
                else -> StatusFamily.ERROR
            }
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("ts", timestamp)
        put("id", id)
        put("method", method)
        put("url", url)
        put("host", host)
        put("path", path)
        if (statusCode == null) put("status", JSONObject.NULL) else put("status", statusCode)
        put("durationMs", durationMs)
        if (protocol == null) put("protocol", JSONObject.NULL) else put("protocol", protocol)
        put("reqHeaders", JSONObject(requestHeaders))
        put("respHeaders", JSONObject(responseHeaders))
        if (requestBodySummary == null) put("reqBody", JSONObject.NULL) else put("reqBody", requestBodySummary)
        if (responseBodySummary == null) put("respBody", JSONObject.NULL) else put("respBody", responseBodySummary)
        if (responseBytes == null) put("bytes", JSONObject.NULL) else put("bytes", responseBytes)
        if (error == null) put("error", JSONObject.NULL) else put("error", error)
        if (raw != null) put("raw", raw.toJson())
    }

    fun toJsonLine(): String = toJson().toString()

    companion object {
        fun fromJson(json: JSONObject): RequestLogEntry {
            val status = if (json.isNull("status")) null else json.optInt("status")
            val bytes = if (json.isNull("bytes")) null else json.optLong("bytes")
            return RequestLogEntry(
                id = json.optString("id"),
                timestamp = json.optLong("ts"),
                method = json.optString("method", "GET"),
                url = json.optString("url"),
                host = json.optString("host"),
                path = json.optString("path", "/"),
                statusCode = status,
                durationMs = json.optLong("durationMs"),
                protocol = json.optStringOrNull("protocol"),
                requestHeaders = json.optJSONObject("reqHeaders")?.toStringMap().orEmpty(),
                responseHeaders = json.optJSONObject("respHeaders")?.toStringMap().orEmpty(),
                requestBodySummary = json.optStringOrNull("reqBody"),
                responseBodySummary = json.optStringOrNull("respBody"),
                responseBytes = bytes,
                error = json.optStringOrNull("error"),
                raw = if (json.has("raw") && !json.isNull("raw")) RequestLogRaw.fromJson(json.optJSONObject("raw")) else null
            )
        }

        /** 解析单行存储 JSON；格式损坏返回 null（由导出器计入损坏行数）。 */
        fun fromJsonLine(line: String): RequestLogEntry? = try {
            fromJson(JSONObject(line))
        } catch (e: JSONException) {
            null
        }
    }
}

enum class StatusFamily {
    SUCCESS,
    REDIRECT,
    CLIENT_ERROR,
    SERVER_ERROR,
    ERROR
}

/**
 * 大载荷省略器：按开关把内联 base64 图片/文件、超大二进制与长文本替换成占位符。
 */
object LargePayloadOmitter {
    const val DEFAULT_MAX_BODY_CHARS: Int = 4096
    const val PREVIEW_CHARS: Int = 256
    private const val BASE64_RUN_MIN_LENGTH = 256

    private val DATA_URI_BASE64_REGEX = Regex(
        "data:([A-Za-z0-9.+/%-]+);base64,[A-Za-z0-9+/=\\s]{64,}"
    )
    private val BASE64_RUN_REGEX = Regex("[A-Za-z0-9+/]{$BASE64_RUN_MIN_LENGTH,}={0,2}")

    private val BINARY_MIME_PREFIXES = listOf(
        "image/",
        "audio/",
        "video/",
        "font/",
        "application/octet-stream",
        "application/pdf",
        "application/zip",
        "application/gzip",
        "application/x-gzip",
        "application/x-rar",
        "application/x-7z",
        "application/x-tar",
        "application/epub",
        "application/vnd.",
        "application/msword",
        "application/wasm",
        "application/protobuf"
    )

    fun isBinaryContentType(contentType: String?): Boolean {
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) ?: return false
        if (mime.isEmpty()) return false
        return BINARY_MIME_PREFIXES.any { mime.startsWith(it) }
    }

    fun isTextualContentType(contentType: String?): Boolean {
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (mime.isEmpty()) return true
        if (isBinaryContentType(mime)) return false
        return mime.startsWith("text/") ||
            mime.contains("json") ||
            mime.contains("xml") ||
            mime.contains("javascript") ||
            mime.contains("x-www-form-urlencoded") ||
            mime.contains("graphql") ||
            mime.contains("ndjson")
    }

    /**
     * 处理响应体摘要。
     *
     * @param raw 通过 `peekBody` 读到的原始文本
     * @param omitLargePayloads 用户「省略大载荷」开关
     * @param maxChars 文本摘要上限
     * @param truncatedByPeek 是否因 `peekBody` 字节上限而被截断（尾部未读全）
     */
    fun processTextSummary(
        raw: String,
        omitLargePayloads: Boolean,
        maxChars: Int = DEFAULT_MAX_BODY_CHARS,
        truncatedByPeek: Boolean = false
    ): String {
        if (raw.isEmpty()) return if (truncatedByPeek) "<载荷超过读取上限，已省略>" else ""
        var text = raw
        if (omitLargePayloads) {
            text = replaceDataUriBase64(text)
            text = replaceLongBase64Runs(text)
        }
        if (text.length > maxChars) {
            if (omitLargePayloads) {
                val preview = text.take(minOf(PREVIEW_CHARS, maxChars))
                text = "$preview\n…[长文本已省略 · 共 ${text.length} 字符]"
            } else {
                text = text.take(maxChars) + "\n…[已截断 · 共 ${text.length} 字符]"
            }
        } else if (truncatedByPeek) {
            text = if (omitLargePayloads) {
                "$text\n…[载荷超过读取上限，后续内容已省略]"
            } else {
                "$text\n…[已截断 · 后续内容超过读取上限]"
            }
        }
        return text
    }

    fun describeBinaryPayload(contentType: String?, contentLength: Long): String {
        val mime = contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() } ?: "application/octet-stream"
        val size = if (contentLength >= 0) formatBytes(contentLength) else "大小未知"
        return "<二进制载荷已省略 · $mime · $size>"
    }

    fun describeOmittedLargePayload(contentType: String?, contentLength: Long): String {
        val mime = contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() } ?: "text/plain"
        val size = if (contentLength >= 0) formatBytes(contentLength) else "大小未知"
        return "<大载荷已省略 · $mime · $size>"
    }

    private fun replaceDataUriBase64(text: String): String =
        DATA_URI_BASE64_REGEX.replace(text) { match ->
            val mime = match.groupValues[1]
            val payload = match.value.substringAfter("base64,")
            val payloadBytes = (payload.count { !it.isWhitespace() } * 3) / 4
            "data:$mime;base64,[BASE64_OMITTED · ${formatBytes(payloadBytes.toLong())}]"
        }

    private fun replaceLongBase64Runs(text: String): String =
        BASE64_RUN_REGEX.replace(text) { match ->
            "[BASE64_OMITTED · ${match.value.length} 字符]"
        }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "0 B"
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.2f MB", mb)
    }
}

/**
 * OkHttp 统一网络请求日志拦截器。
 *
 * - 总开关关闭时直接 `chain.proceed`，不做任何记录（零磁盘写入）。
 * - 记录：method、脱敏 URL、状态码、耗时 ms、脱敏请求/响应头、可选响应体摘要（peekBody，不消费原响应流）。
 * - 网络异常同样记录（status = null、error 摘要）后原样抛出。
 * - 「省略大载荷」开启时把 base64 图片/文件、二进制、长文本替换为占位符。
 */
class NetworkLogInterceptor(
    private val engine: LogRetentionEngine,
    private val redactor: LogRedactor = LogRedactor(),
    private val omitLargePayloads: () -> Boolean = { true },
    /** 是否记录成功响应的响应体摘要；关闭后 HTTP 4xx/5xx 错误响应仍会记录摘要。 */
    private val captureResponseBody: () -> Boolean = { true },
    private val maxBodySummaryChars: Int = LargePayloadOmitter.DEFAULT_MAX_BODY_CHARS,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : Interceptor {

    companion object {
        /** 开启省略大载荷时最多 peek 32 KB 文本，超过直接占位。 */
        const val PEEK_BYTES_OMIT: Long = 32L * 1024L

        /** 关闭省略时最多 peek 128 KB，作为硬上限避免 OOM。 */
        const val PEEK_BYTES_KEEP: Long = 128L * 1024L

        private val sequence = AtomicLong(0L)
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        // 总开关关闭：零记录、零磁盘写入，直接放行。
        if (!engine.policy.enabled) return chain.proceed(request)

        val startedAt = clock()
        val startNs = System.nanoTime()
        val method = request.method
        val rawUrl = request.url.toString()
        val host = request.url.host
        val path = buildDisplayPath(request)
        val rawRequestHeaders = headersToMap(request.headers)
        val sanitizedUrl = redactor.sanitizeUrl(rawUrl)
        val requestHeaders = redactor.redactHeaders(rawRequestHeaders)

        val response: Response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            val durationMs = elapsedMillis(startNs)
            val rawError = "${e.javaClass.simpleName}: ${e.message.orEmpty()}"
            val stored = RequestLogEntry(
                id = nextId(startedAt),
                timestamp = startedAt,
                method = method,
                url = sanitizedUrl,
                host = host,
                path = path,
                statusCode = null,
                durationMs = durationMs,
                requestHeaders = requestHeaders,
                error = redactor.sanitizeText(rawError, 512)
            )
            val rawFields = RequestLogRaw(
                url = rawUrl,
                host = host,
                requestHeaders = rawRequestHeaders,
                error = rawError
            )
            recordEntry(withPrivateRaw(stored, rawFields))
            throw e
        }

        val durationMs = elapsedMillis(startNs)
        try {
            val rawResponseHeaders = headersToMap(response.headers)
            val responseHeaders = redactor.redactHeaders(rawResponseHeaders)
            val bodySummaries = buildResponseBodySummaries(response)
            val contentLength = response.body?.contentLength()?.takeIf { it >= 0 }
            val stored = RequestLogEntry(
                id = nextId(startedAt),
                timestamp = startedAt,
                method = method,
                url = sanitizedUrl,
                host = host,
                path = path,
                statusCode = response.code,
                durationMs = durationMs,
                protocol = response.protocol.toString(),
                requestHeaders = requestHeaders,
                responseHeaders = responseHeaders,
                responseBodySummary = bodySummaries?.sanitized,
                responseBytes = contentLength
            )
            val rawFields = RequestLogRaw(
                url = rawUrl,
                host = host,
                requestHeaders = rawRequestHeaders,
                responseHeaders = rawResponseHeaders,
                responseBodySummary = bodySummaries?.raw
            )
            recordEntry(withPrivateRaw(stored, rawFields))
        } catch (loggingError: RuntimeException) {
            // 日志记录失败绝不能影响正常响应返回。
            Log.w("ShufangLog", "failed to record response log", loggingError)
        }
        return response
    }

    private fun recordEntry(entry: RequestLogEntry) {
        try {
            engine.append(LogChannel.REQUEST, entry.timestamp, entry.toJsonLine())
        } catch (loggingError: RuntimeException) {
            Log.w("ShufangLog", "failed to append request log", loggingError)
        }
    }

    /** 仅当原始字段与脱敏字段确实不同时才附带 raw，避免无谓放大私有日志文件。 */
    private fun withPrivateRaw(stored: RequestLogEntry, raw: RequestLogRaw): RequestLogEntry {
        val differs = raw.url != stored.url ||
            raw.host != stored.host ||
            raw.requestHeaders != stored.requestHeaders ||
            raw.responseHeaders != stored.responseHeaders ||
            raw.requestBodySummary != stored.requestBodySummary ||
            raw.responseBodySummary != stored.responseBodySummary ||
            raw.error != stored.error
        return if (differs) stored.copy(raw = raw) else stored
    }

    private data class ResponseBodySummaries(val raw: String?, val sanitized: String?)

    private fun buildResponseBodySummaries(response: Response): ResponseBodySummaries? {
        val isHttpError = response.code >= 400
        if (!captureResponseBody() && !isHttpError) return null
        val body = response.body ?: return null
        val contentType = body.contentType()?.toString()
        val contentLength = body.contentLength()

        if (!LargePayloadOmitter.isTextualContentType(contentType)) {
            val placeholder = LargePayloadOmitter.describeBinaryPayload(contentType, contentLength)
            return ResponseBodySummaries(raw = placeholder, sanitized = placeholder)
        }

        val omit = omitLargePayloads()
        if (omit && contentLength > PEEK_BYTES_OMIT) {
            val placeholder = LargePayloadOmitter.describeOmittedLargePayload(contentType, contentLength)
            return ResponseBodySummaries(raw = placeholder, sanitized = placeholder)
        }

        val peekLimit = if (omit) PEEK_BYTES_OMIT else PEEK_BYTES_KEEP
        val rawBody = try {
            response.peekBody(peekLimit).string()
        } catch (e: IOException) {
            val placeholder = "<响应体读取失败 · ${e.javaClass.simpleName}>"
            return ResponseBodySummaries(raw = placeholder, sanitized = placeholder)
        } catch (e: IllegalStateException) {
            val placeholder = "<响应体读取失败 · ${e.javaClass.simpleName}>"
            return ResponseBodySummaries(raw = placeholder, sanitized = placeholder)
        }
        val truncatedByPeek = contentLength > peekLimit || (contentLength < 0 && rawBody.toByteArray(Charsets.UTF_8).size.toLong() >= peekLimit)
        val sanitized = LargePayloadOmitter.processTextSummary(
            raw = redactor.sanitizeBody(rawBody),
            omitLargePayloads = omit,
            maxChars = maxBodySummaryChars,
            truncatedByPeek = truncatedByPeek
        ).ifEmpty { null }
        val raw = LargePayloadOmitter.processTextSummary(
            raw = rawBody,
            omitLargePayloads = omit,
            maxChars = maxBodySummaryChars,
            truncatedByPeek = truncatedByPeek
        ).ifEmpty { null }
        return ResponseBodySummaries(raw = raw, sanitized = sanitized)
    }

    private fun buildDisplayPath(request: Request): String {
        val encodedPath = request.url.encodedPath.ifEmpty { "/" }
        return encodedPath
    }

    private fun headersToMap(headers: Headers): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (name in headers.names()) {
            val values = headers.values(name)
            result[name] = values.joinToString(" | ")
        }
        return result
    }

    private fun elapsedMillis(startNs: Long): Long = (System.nanoTime() - startNs) / 1_000_000L

    private fun nextId(timestamp: Long): String =
        "${timestamp.toString(36)}-${sequence.incrementAndGet().toString(36)}-${Thread.currentThread().id.toString(36)}"
}

private fun JSONObject.toStringMap(): Map<String, String> {
    val keys = keys()
    val result = LinkedHashMap<String, String>()
    while (keys.hasNext()) {
        val key = keys.next()
        result[key] = optString(key)
    }
    return result
}

private fun JSONObject.optStringOrNull(name: String): String? =
    if (!has(name) || isNull(name)) null else optString(name).takeIf { it.isNotEmpty() }
