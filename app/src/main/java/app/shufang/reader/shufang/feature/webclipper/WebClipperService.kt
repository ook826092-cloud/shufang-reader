@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
package app.shufang.reader.shufang.feature.webclipper

// Modified by 随身书房 (2026-12-20): 轨道 F —— 网页剪藏安全抓取 + 离线落盘服务。
//
// 安全底线（plan.md）：
// 1. 仅允许 http / https，拒绝凭据链接、超长链接与畸形 URL；
// 2. 解析 DNS 后拒绝内网 / 回环 / 链路本地 / 组播 / 保留地址（IPv4 与 IPv6，含 IPv4-mapped / 6to4 / Teredo / NAT64），
//    规则统一走 `shufang/net/SsrfGuard.kt`（轨道 B/F 唯一共享实现，禁止再复制规则表）；
// 3. 关闭 OkHttp 自动重定向，手动逐跳校验 Location 后再跟随，最多 5 跳，并检测循环；
// 4. HTML 响应体硬上限 5 MB（按解压后字节计），读满即中止并返回 RESPONSE_TOO_LARGE；
// 5. 字符集解码优先级：BOM → HTTP `Content-Type` charset → `<meta charset>` 嗅探（前 8 KB）→ UTF-8；
// 6. 可选离线图片：逐张再过一次 SSRF 校验，限制单张 2 MB / 总计 12 MB / 最多 32 张，按魔数识别 PNG/JPEG/GIF/WebP/BMP，
//    不信任服务器 Content-Type，不收 SVG（防脚本注入）；
// 7. 本地保存 `.md` 与图片一律「同目录临时文件 → 原子 move」；`ResponseBody` 与输入流全部 `use` 关闭；
// 8. 任何失败都返回结构化 WebClipResult.Failure，不吞异常、不空 catch。

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import kotlin.uuid.Uuid
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import app.shufang.reader.shufang.net.SsrfBlockReason
import app.shufang.reader.shufang.net.SsrfBlockedHostException
import app.shufang.reader.shufang.net.SsrfGuard
import app.shufang.reader.shufang.net.SsrfUrlSafetyResult
import java.util.concurrent.atomic.AtomicReference

/** 限流读取到的响应体；overflow=true 表示读满上限后仍有更多字节（已中止读取）。 */
internal data class LimitedBodyRead(val bytes: ByteArray, val overflow: Boolean)

/**
 * 最多读取 [maxBytes] 字节；当存在第 maxBytes+1 个字节时返回 overflow=true 并立即停止。
 * 流由 `use` 关闭；调用方负责关闭外层 response。
 */
internal fun readBodyLimitedStrict(input: InputStream?, maxBytes: Int): LimitedBodyRead {
    if (input == null) return LimitedBodyRead(ByteArray(0), overflow = false)
    if (maxBytes <= 0) {
        input.use { stream ->
            val probe = stream.read()
            return LimitedBodyRead(ByteArray(0), overflow = probe >= 0)
        }
    }
    val output = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
    val buffer = ByteArray(16 * 1024)
    var total = 0
    var overflow = false
    input.use { stream ->
        while (true) {
            val remaining = maxBytes + 1 - total
            if (remaining <= 0) {
                overflow = true
                break
            }
            val read = stream.read(buffer, 0, minOf(buffer.size, remaining))
            if (read < 0) break
            if (read == 0) {
                // 极少数流可能对 len > 0 返回 0：改读单字节避免忙等死循环。
                val single = stream.read()
                if (single < 0) break
                if (total >= maxBytes) {
                    overflow = true
                    break
                }
                output.write(single)
                total += 1
                continue
            }
            if (total + read > maxBytes) {
                val keep = maxBytes - total
                if (keep > 0) output.write(buffer, 0, keep)
                total = maxBytes
                overflow = true
                break
            }
            output.write(buffer, 0, read)
            total += read
        }
    }
    return LimitedBodyRead(output.toByteArray(), overflow)
}

/** HTML 字符集解码：BOM → HTTP Content-Type → `<meta charset>` / `<?xml encoding>` 嗅探 → UTF-8。 */
internal object HtmlCharsetDecoder {
    private const val META_SNIFF_BYTES = 8192
    private val CONTENT_TYPE_CHARSET_REGEX = Regex("(?i)charset\\s*=\\s*[\"']?\\s*([a-z0-9][a-z0-9._:\\-]*)")
    private val META_CHARSET_REGEX = Regex(
        "(?i)<meta[^>]+charset\\s*=\\s*[\"']?\\s*([a-z0-9][a-z0-9._:\\-]*)"
    )
    private val XML_ENCODING_REGEX = Regex("(?i)^<\\?xml[^>]+encoding\\s*=\\s*[\"']([a-z0-9][a-z0-9._:\\-]*)")

    fun decode(bytes: ByteArray, headerCharset: String?): String {
        if (bytes.isEmpty()) return ""
        val bom = detectBom(bytes)
        val header = headerCharset?.trim()?.takeIf { it.isNotEmpty() }?.let(::resolveCharset)
        val meta = if (bom.charset == null && header == null) sniffMetaCharset(bytes)?.let(::resolveCharset) else null
        val charset = bom.charset ?: header ?: meta ?: Charsets.UTF_8
        val offset = if (bom.charset != null) bom.length else 0
        return decodeWithReplacement(bytes, offset, charset)
    }

    fun charsetFromContentType(contentType: String?): String? {
        if (contentType.isNullOrBlank()) return null
        val match = CONTENT_TYPE_CHARSET_REGEX.find(contentType) ?: return null
        return match.groupValues[1].trim().takeIf { it.isNotEmpty() }
    }

    private fun sniffMetaCharset(bytes: ByteArray): String? {
        val prefix = String(bytes, 0, minOf(bytes.size, META_SNIFF_BYTES), Charsets.ISO_8859_1)
        XML_ENCODING_REGEX.find(prefix)?.let { return it.groupValues[1].trim() }
        val meta = META_CHARSET_REGEX.find(prefix) ?: return null
        return meta.groupValues[1].trim().takeIf { it.isNotEmpty() }
    }

    private fun resolveCharset(name: String): Charset? {
        val normalized = name.trim().lowercase(Locale.ROOT)
        val mapped = when (normalized) {
            "gb2312", "gbk", "gb_2312-80", "x-gbk", "gb_2312" -> "GB18030"
            "utf8", "utf-8" -> "UTF-8"
            "big5", "big5-hkscs" -> "Big5-HKSCS"
            else -> normalized
        }
        return try {
            if (Charset.isSupported(mapped)) Charset.forName(mapped) else null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private fun detectBom(bytes: ByteArray): Bom {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            return Bom(Charsets.UTF_8, 3)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return Bom(Charsets.UTF_16LE, 2)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return Bom(Charsets.UTF_16BE, 2)
        }
        return Bom(null, 0)
    }

    private fun decodeWithReplacement(bytes: ByteArray, offset: Int, charset: Charset): String {
        if (offset >= bytes.size) return ""
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
        } catch (e: CharacterCodingException) {
            // REPLACE 模式理论上不会抛；万一抛出也不静默吞掉：退回同样带替换字符的 String 构造。
            String(bytes, offset, bytes.size - offset, charset)
        }
    }

    private data class Bom(val charset: Charset?, val length: Int)
}

/**
 * 网页剪藏服务：安全抓取 HTML（或接收 WebView DOM）→ 提取干净文章 → 可选离线图片 → 原子保存 `.md`。
 *
 * 用法：
 * - 协程里调用 [fetchAndClipAsync] / [clipAsync]（内部切 `Dispatchers.IO`）；
 * - 或自行在 IO 线程调用阻塞的 [fetchAndClip] / [clip]；
 * - 任何失败都不会抛出到调用方，而是返回结构化 [WebClipResult.Failure]。
 */
class WebClipperService(
    private val guard: SsrfGuard = SsrfGuard(),
    private val extractor: ArticleExtractor = ArticleExtractor(),
    private val maxResponseBytes: Int = WebClipLimits.MAX_RESPONSE_BYTES,
    private val maxImageBytes: Int = WebClipLimits.MAX_IMAGE_BYTES,
    private val maxTotalImageBytes: Long = WebClipLimits.MAX_TOTAL_IMAGE_BYTES.toLong(),
    private val connectTimeoutSeconds: Long = WebClipLimits.CONNECT_TIMEOUT_SECONDS,
    private val readTimeoutSeconds: Long = WebClipLimits.READ_TIMEOUT_SECONDS,
    private val callTimeoutSeconds: Long = WebClipLimits.CALL_TIMEOUT_SECONDS
) {
    private val client: OkHttpClient = app.shufang.reader.shufang.feature.diagnostics.ShufangLogCenter
        .attachNetworkInterceptor(OkHttpClient.Builder())
        .connectTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
        .writeTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
        // 总超时由 fetchResourceSafe 跨跳累计并设置到每一跳 call.timeout() 上。
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .cache(null)
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = guard.resolveForConnection(hostname)
        })
        .build()

    private val callHolder = ThreadLocal<AtomicReference<Call?>?>()
    private val jobHolder = ThreadLocal<Job?>()

    suspend fun clipAsync(request: WebClipRequest): WebClipResult = withContext(Dispatchers.IO) {
        val activeCall = AtomicReference<Call?>(null)
        val job = coroutineContext[Job]
        val handle = job?.invokeOnCompletion(
            onCancelling = true,
            invokeImmediately = true
        ) { cause ->
            if (cause != null) activeCall.get()?.cancel()
        }
        callHolder.set(activeCall)
        jobHolder.set(job)
        try {
            clip(request)
        } finally {
            callHolder.remove()
            jobHolder.remove()
            activeCall.set(null)
            handle?.dispose()
        }
    }

    suspend fun fetchAndClipAsync(
        url: String,
        outputDirectory: File? = null,
        downloadImagesOffline: Boolean = true,
        fileNameStem: String? = null,
        savedAtEpochMillis: Long = System.currentTimeMillis(),
        zoneId: String = java.time.ZoneId.systemDefault().id
    ): WebClipResult = clipAsync(
        WebClipRequest(
            url = url,
            outputDirectory = outputDirectory,
            downloadImagesOffline = downloadImagesOffline,
            fileNameStem = fileNameStem,
            savedAtEpochMillis = savedAtEpochMillis,
            zoneId = zoneId
        )
    )

    suspend fun clipHtmlAsync(
        html: String,
        url: String,
        outputDirectory: File? = null,
        downloadImagesOffline: Boolean = true,
        fileNameStem: String? = null,
        savedAtEpochMillis: Long = System.currentTimeMillis(),
        zoneId: String = java.time.ZoneId.systemDefault().id
    ): WebClipResult = clipAsync(
        WebClipRequest(
            url = url,
            html = html,
            outputDirectory = outputDirectory,
            downloadImagesOffline = downloadImagesOffline,
            fileNameStem = fileNameStem,
            savedAtEpochMillis = savedAtEpochMillis,
            zoneId = zoneId
        )
    )

    /** 阻塞抓取并剪藏（调用方确保不在主线程）。 */
    fun fetchAndClip(
        url: String,
        outputDirectory: File? = null,
        downloadImagesOffline: Boolean = true,
        fileNameStem: String? = null,
        savedAtEpochMillis: Long = System.currentTimeMillis(),
        zoneId: String = java.time.ZoneId.systemDefault().id
    ): WebClipResult = clip(
        WebClipRequest(
            url = url,
            outputDirectory = outputDirectory,
            downloadImagesOffline = downloadImagesOffline,
            fileNameStem = fileNameStem,
            savedAtEpochMillis = savedAtEpochMillis,
            zoneId = zoneId
        )
    )

    /** 阻塞剪藏 WebView 已提供的 HTML（调用方确保不在主线程）。 */
    fun clipHtml(
        html: String,
        url: String,
        outputDirectory: File? = null,
        downloadImagesOffline: Boolean = true,
        fileNameStem: String? = null,
        savedAtEpochMillis: Long = System.currentTimeMillis(),
        zoneId: String = java.time.ZoneId.systemDefault().id
    ): WebClipResult = clip(
        WebClipRequest(
            url = url,
            html = html,
            outputDirectory = outputDirectory,
            downloadImagesOffline = downloadImagesOffline,
            fileNameStem = fileNameStem,
            savedAtEpochMillis = savedAtEpochMillis,
            zoneId = zoneId
        )
    )

    /** 核心入口（阻塞）：按 [WebClipRequest] 决定走网络抓取还是 WebView HTML，并可选原子落盘。 */
    fun clip(request: WebClipRequest): WebClipResult {
        val requestedUrl = request.url.trim()
        val webViewHtml = request.html
        val html: String
        val finalUrl: String
        val sourceKind: WebClipSource
        if (webViewHtml != null) {
            if (webViewHtml.isBlank()) {
                return WebClipResult.Failure(requestedUrl, WebClipFailureReason.EMPTY_BODY, "WebView 提供的 HTML 为空")
            }
            val syntax = try {
                guard.validateSyntax(requestedUrl)
            } catch (e: RuntimeException) {
                return WebClipResult.Failure(
                    requestedUrl,
                    WebClipFailureReason.UNEXPECTED,
                    "校验链接时发生意外错误：${e.message ?: e.javaClass.simpleName}",
                    cause = e
                )
            }
            if (syntax is SsrfUrlSafetyResult.Blocked) {
                return WebClipResult.Failure(
                    requestedUrl,
                    syntax.reason.toWebClipFailureReason(),
                    syntax.message
                )
            }
            if (webViewHtml.length > WebClipLimits.MAX_WEBVIEW_HTML_CHARS) {
                return WebClipResult.Failure(
                    requestedUrl,
                    WebClipFailureReason.RESPONSE_TOO_LARGE,
                    "WebView HTML 超过 ${WebClipLimits.MAX_WEBVIEW_HTML_CHARS / (1024 * 1024)}M 字符上限"
                )
            }
            val parsed = try {
                requestedUrl.toHttpUrlOrNull()
            } catch (e: IllegalArgumentException) {
                null
            } ?: return WebClipResult.Failure(requestedUrl, WebClipFailureReason.INVALID_URL, "无法解析链接格式")
            html = webViewHtml.removePrefix("\uFEFF")
            finalUrl = parsed.toString()
            sourceKind = WebClipSource.WEBVIEW_HTML
        } else {
            when (val fetched = fetchHtml(requestedUrl)) {
                is HtmlFetchOutcome.Failure -> return WebClipResult.Failure(
                    url = fetched.url,
                    reason = fetched.reason,
                    message = fetched.message,
                    httpStatus = fetched.httpStatus,
                    cause = fetched.cause
                )
                is HtmlFetchOutcome.Success -> {
                    html = fetched.html
                    finalUrl = fetched.finalUrl
                    sourceKind = WebClipSource.NETWORK_FETCH
                }
            }
        }

        val extraction = try {
            extractor.extract(html, finalUrl, request.savedAtEpochMillis, request.zoneId)
        } catch (e: RuntimeException) {
            return WebClipResult.Failure(
                finalUrl,
                WebClipFailureReason.PARSE_ERROR,
                "提取正文时发生意外错误：${e.message ?: e.javaClass.simpleName}",
                cause = e
            )
        }
        return when (extraction) {
            is ArticleExtractionResult.Failure -> WebClipResult.Failure(finalUrl, extraction.reason, extraction.message)
            is ArticleExtractionResult.Success -> finalizeArticle(extraction.article.copy(source = sourceKind), request)
        }
    }

    // ------------------------------------------------------------------
    // 落盘与离线图片
    // ------------------------------------------------------------------

    private fun finalizeArticle(initialArticle: ClippedArticle, request: WebClipRequest): WebClipResult {
        var article = initialArticle
        val warnings = ArrayList<String>()
        val outputDirectory = request.outputDirectory
            ?: return WebClipResult.Success(article = article)

        if (!outputDirectory.isDirectory && !outputDirectory.mkdirs() && !outputDirectory.isDirectory) {
            return WebClipResult.Failure(
                article.sourceUrl,
                WebClipFailureReason.SAVE_FAILED,
                "无法创建保存目录：${outputDirectory.absolutePath}"
            )
        }
        val stem = SafeFileName.sanitizeStem(
            request.fileNameStem?.takeIf { it.isNotBlank() } ?: article.title
        )
        var savedAssets: List<SavedAsset> = emptyList()
        if (request.downloadImagesOffline && article.images.isNotEmpty()) {
            val offline = downloadOfflineImages(article, outputDirectory, stem)
            warnings.addAll(offline.warnings)
            savedAssets = offline.savedAssets
            if (offline.replacements.isNotEmpty()) {
                val rewrittenBody = rewriteImageDestinations(article.markdownBody, offline.replacements)
                val rewrittenImages = article.images.map { image ->
                    val local = offline.replacements[image.url]
                    if (local == null) image else image.copy(localAssetPath = local)
                }
                article = article.copy(markdownBody = rewrittenBody, images = rewrittenImages)
            }
        }
        val fileName = SafeFileName.fileName(stem, "md")
        val target = File(outputDirectory, fileName)
        val markdown = article.toMarkdown()
        return try {
            writeBytesAtomically(target, markdown.toByteArray(Charsets.UTF_8))
            WebClipResult.Success(
                article = article,
                savedFile = target,
                savedAssets = savedAssets,
                warnings = warnings
            )
        } catch (e: IOException) {
            WebClipResult.Failure(
                article.sourceUrl,
                WebClipFailureReason.SAVE_FAILED,
                "写入离线文章失败：${e.message ?: e.javaClass.simpleName}",
                cause = e
            )
        }
    }

    private data class OfflineImageOutcome(
        val replacements: Map<String, String>,
        val savedAssets: List<SavedAsset>,
        val warnings: List<String>
    )

    private fun downloadOfflineImages(article: ClippedArticle, outputDirectory: File, stem: String): OfflineImageOutcome {
        val replacements = LinkedHashMap<String, String>()
        val savedAssets = ArrayList<SavedAsset>()
        val warnings = ArrayList<String>()
        var totalBytes = 0L
        var sequence = 0
        for (image in article.images) {
            // 协程已取消时立即停止后续图片下载，避免逐张拖到单跳超时（复审 R-03）。
            jobHolder.get()?.ensureActive()
            if (savedAssets.size >= WebClipLimits.MAX_IMAGE_COUNT) break
            val remaining = maxTotalImageBytes - totalBytes
            if (remaining <= 0) {
                warnings.add("离线图片总预算已用尽，其余图片保留原链接")
                break
            }
            val limit = minOf(maxImageBytes.toLong(), remaining).toInt().coerceAtLeast(1)
            val fetched = fetchBinary(image.url, limit, "图片")
            if (fetched is BinaryFetchOutcome.Failure) {
                warnings.add("图片未离线化（保留原链接）：${image.url} — ${fetched.message}")
                continue
            }
            val success = fetched as BinaryFetchOutcome.Success
            if (success.overflow) {
                warnings.add("图片超过单张 ${maxImageBytes / (1024 * 1024)} MB 上限：${image.url}")
                continue
            }
            val detected = detectImageType(success.bytes)
            if (detected == null) {
                warnings.add("图片格式不受支持（仅 PNG/JPEG/GIF/WebP/BMP）：${image.url}")
                continue
            }
            sequence += 1
            val assetName = "${SafeFileName.sanitizeStem(stem, maxCodePoints = 32)}-${sequence.toString().padStart(2, '0')}.${detected.extension}"
            val relativePath = "assets/$assetName"
            val target = File(File(outputDirectory, "assets"), assetName)
            try {
                writeBytesAtomically(target, success.bytes)
            } catch (e: IOException) {
                warnings.add("保存图片失败（保留原链接）：$relativePath — ${e.message ?: e.javaClass.simpleName}")
                continue
            }
            savedAssets.add(
                SavedAsset(
                    sourceUrl = image.url,
                    relativePath = relativePath,
                    file = target,
                    byteCount = success.bytes.size.toLong(),
                    mediaType = detected.mediaType
                )
            )
            replacements[image.url] = relativePath
            totalBytes += success.bytes.size
        }
        return OfflineImageOutcome(replacements, savedAssets, warnings)
    }

    private fun rewriteImageDestinations(markdown: String, replacements: Map<String, String>): String {
        var result = markdown
        for ((url, relativePath) in replacements) {
            val destination = if (relativePath.any { it == '(' || it == ')' || it == '<' || it == '>' || it.isWhitespace() }) {
                "<$relativePath>"
            } else {
                relativePath
            }
            result = result.replace("]($url)", "]($destination)")
            result = result.replace("](<$url>)", "]($destination)")
        }
        return result
    }

    private data class DetectedImage(val extension: String, val mediaType: String)

    private fun detectImageType(bytes: ByteArray): DetectedImage? {
        if (bytes.size < 8) return null
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() && bytes[4] == 0x0D.toByte() && bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() && bytes[7] == 0x0A.toByte()
        ) {
            return DetectedImage("png", "image/png")
        }
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return DetectedImage("jpg", "image/jpeg")
        }
        if (bytes.size >= 6 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == '8'.code.toByte() &&
            (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) && bytes[5] == 'a'.code.toByte()
        ) {
            return DetectedImage("gif", "image/gif")
        }
        if (bytes.size >= 12 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            return DetectedImage("webp", "image/webp")
        }
        if (bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte() && bytes.size >= 26) {
            return DetectedImage("bmp", "image/bmp")
        }
        return null
    }

    private fun writeBytesAtomically(target: File, bytes: ByteArray) {
        val parent = target.parentFile ?: throw IOException("目标文件没有父目录：${target.path}")
        if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            throw IOException("无法创建目录：${parent.absolutePath}")
        }
        val temp = File(parent, ".${target.name}.${Uuid.random()}.tmp")
        try {
            FileOutputStream(temp).use { output ->
                output.write(bytes)
                output.flush()
                val synced = try {
                    output.fd.sync()
                    true
                } catch (e: java.io.SyncFailedException) {
                    // 个别文件系统不支持 fsync：数据已 flush，后续原子 move 仍保证不会留下半截文件。
                    false
                }
                if (!synced) {
                    // 显式占位，避免编译器对未使用变量告警；不改变主流程。
                    output.flush()
                }
            }
            try {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            if (temp.exists()) temp.delete() // 清理失败残留的临时文件；目标文件不受影响
        }
    }

    // ------------------------------------------------------------------
    // 安全抓取：HTML 与图片共用同一套逐跳重定向 + SSRF 校验 + 限流读取
    // ------------------------------------------------------------------

    private sealed interface HtmlFetchOutcome {
        data class Success(val html: String, val finalUrl: String) : HtmlFetchOutcome
        data class Failure(
            val url: String,
            val reason: WebClipFailureReason,
            val message: String,
            val httpStatus: Int? = null,
            val cause: Throwable? = null
        ) : HtmlFetchOutcome
    }

    private sealed interface BinaryFetchOutcome {
        data class Success(val bytes: ByteArray, val finalUrl: String, val overflow: Boolean) : BinaryFetchOutcome
        data class Failure(val url: String, val reason: WebClipFailureReason, val message: String) : BinaryFetchOutcome
    }

    private data class RawFetchOutcome(
        val bytes: ByteArray? = null,
        val finalUrl: String = "",
        val contentType: String? = null,
        val overflow: Boolean = false,
        val failure: WebClipResult.Failure? = null
    )

    private fun fetchHtml(rawUrl: String): HtmlFetchOutcome {
        val outcome = fetchResourceSafe(
            rawUrl = rawUrl,
            maxBytes = maxResponseBytes,
            acceptMime = { mime -> mime.isEmpty() || mime == "text/html" || mime == "application/xhtml+xml" },
            acceptHeader = "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5",
            resourceLabel = "HTML",
            unsupportedMessagePrefix = "不是 HTML 网页"
        )
        outcome.failure?.let { failure ->
            return HtmlFetchOutcome.Failure(failure.url, failure.reason, failure.message, failure.httpStatus, failure.cause)
        }
        val bytes = outcome.bytes ?: return HtmlFetchOutcome.Failure(
            outcome.finalUrl, WebClipFailureReason.EMPTY_BODY, "响应正文为空"
        )
        return try {
            val headerCharset = HtmlCharsetDecoder.charsetFromContentType(outcome.contentType)
            val html = HtmlCharsetDecoder.decode(bytes, headerCharset)
            HtmlFetchOutcome.Success(html, outcome.finalUrl)
        } catch (e: RuntimeException) {
            HtmlFetchOutcome.Failure(
                outcome.finalUrl,
                WebClipFailureReason.PARSE_ERROR,
                "解码网页字符集失败：${e.message ?: e.javaClass.simpleName}",
                cause = e
            )
        }
    }

    private fun fetchBinary(url: String, maxBytes: Int, resourceLabel: String): BinaryFetchOutcome {
        val outcome = fetchResourceSafe(
            rawUrl = url,
            maxBytes = maxBytes,
            acceptMime = { mime ->
                mime.isEmpty() || mime.startsWith("image/") || mime == "application/octet-stream"
            },
            acceptHeader = "image/avif,image/webp,image/apng,image/*,*/*;q=0.5",
            resourceLabel = resourceLabel,
            unsupportedMessagePrefix = "不是图片"
        )
        outcome.failure?.let { failure ->
            return BinaryFetchOutcome.Failure(failure.url, failure.reason, failure.message)
        }
        val bytes = outcome.bytes ?: return BinaryFetchOutcome.Failure(url, WebClipFailureReason.EMPTY_BODY, "图片响应为空")
        return BinaryFetchOutcome.Success(bytes, outcome.finalUrl, outcome.overflow)
    }

    private fun fetchResourceSafe(
        rawUrl: String,
        maxBytes: Int,
        acceptMime: (String) -> Boolean,
        acceptHeader: String,
        resourceLabel: String,
        unsupportedMessagePrefix: String
    ): RawFetchOutcome {
        val activeCall = callHolder.get()
        val deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(callTimeoutSeconds)
        val trimmed = rawUrl.trim()
        val initialSafety = try {
            guard.validate(trimmed)
        } catch (e: RuntimeException) {
            return RawFetchOutcome(
                failure = WebClipResult.Failure(
                    trimmed,
                    WebClipFailureReason.UNEXPECTED,
                    "校验链接时发生意外错误：${e.message ?: e.javaClass.simpleName}",
                    cause = e
                )
            )
        }
        if (initialSafety is SsrfUrlSafetyResult.Blocked) {
            return RawFetchOutcome(
                failure = WebClipResult.Failure(
                    trimmed,
                    initialSafety.reason.toWebClipFailureReason(),
                    initialSafety.message
                )
            )
        }
        var currentUrl = try {
            trimmed.toHttpUrlOrNull()
        } catch (e: IllegalArgumentException) {
            null
        } ?: return RawFetchOutcome(
            failure = WebClipResult.Failure(trimmed, WebClipFailureReason.INVALID_URL, "无法解析链接格式")
        )
        val visited = LinkedHashSet<String>()
        var redirectCount = 0
        while (true) {
            val currentKey = currentUrl.toString()
            if (!visited.add(currentKey)) {
                return RawFetchOutcome(
                    failure = WebClipResult.Failure(
                        currentKey,
                        WebClipFailureReason.INVALID_REDIRECT,
                        "检测到重定向循环：$currentKey"
                    )
                )
            }
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", WebClipLimits.USER_AGENT)
                .header("Accept", acceptHeader)
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.6")
                // 不手动设置 Accept-Encoding：由 OkHttp 透明处理 gzip，上限按解压后的字节计。
                .build()

            val remainingMs = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime())
            if (remainingMs <= 0L) {
                return RawFetchOutcome(
                    failure = WebClipResult.Failure(
                        currentKey,
                        WebClipFailureReason.TIMEOUT,
                        "请求总时长超过 ${callTimeoutSeconds}s"
                    )
                )
            }
            val call = client.newCall(request)
            call.timeout().timeout(remainingMs, TimeUnit.MILLISECONDS)
            activeCall?.set(call)
            val response = try {
                call.execute()
            } catch (e: SocketTimeoutException) {
                activeCall?.compareAndSet(call, null)
                return RawFetchOutcome(
                    failure = WebClipResult.Failure(
                        currentKey,
                        WebClipFailureReason.TIMEOUT,
                        "请求超时（连接 ${connectTimeoutSeconds}s / 读取 ${readTimeoutSeconds}s）",
                        cause = e
                    )
                )
            } catch (e: InterruptedIOException) {
                activeCall?.compareAndSet(call, null)
                // OkHttp callTimeout 抛出 InterruptedIOException("timeout")，同样归类为超时。
                return RawFetchOutcome(
                    failure = WebClipResult.Failure(
                        currentKey,
                        WebClipFailureReason.TIMEOUT,
                        "请求超时（总时限 / IO 中断）：${e.message ?: e.javaClass.simpleName}",
                        cause = e
                    )
                )
            } catch (e: SsrfBlockedHostException) {
                activeCall?.compareAndSet(call, null)
                return RawFetchOutcome(
                    failure = WebClipResult.Failure(
                        currentKey,
                        WebClipFailureReason.BLOCKED_HOST,
                        e.message ?: "目标地址被 SSRF 防护拦截",
                        cause = e
                    )
                )
            } catch (e: UnknownHostException) {
                activeCall?.compareAndSet(call, null)
                return RawFetchOutcome(
                    failure = WebClipResult.Failure(
                        currentKey,
                        WebClipFailureReason.DNS_FAILURE,
                        "无法解析域名 ${currentUrl.host}：${e.message ?: "未知原因"}",
                        cause = e
                    )
                )
            } catch (e: SSLException) {
                activeCall?.compareAndSet(call, null)
                return RawFetchOutcome(
                    failure = WebClipResult.Failure(
                        currentKey,
                        WebClipFailureReason.NETWORK_ERROR,
                        "TLS 握手失败：${e.message ?: "证书或连接错误"}",
                        cause = e
                    )
                )
            } catch (e: IOException) {
                activeCall?.compareAndSet(call, null)
                return RawFetchOutcome(
                    failure = WebClipResult.Failure(
                        currentKey,
                        WebClipFailureReason.NETWORK_ERROR,
                        "网络请求失败：${e.message ?: e.javaClass.simpleName}",
                        cause = e
                    )
                )
            } catch (e: RuntimeException) {
                activeCall?.compareAndSet(call, null)
                return RawFetchOutcome(
                    failure = WebClipResult.Failure(
                        currentKey,
                        WebClipFailureReason.UNEXPECTED,
                        "请求阶段意外错误：${e.message ?: e.javaClass.simpleName}",
                        cause = e
                    )
                )
            }

            val outcome: RawFetchOutcome? = try { response.use { resp ->
                val status = resp.code
                if (status in REDIRECT_STATUS_CODES) {
                    val location = resp.header("Location")?.trim().orEmpty()
                    if (location.isEmpty()) {
                        return@use RawFetchOutcome(
                            failure = WebClipResult.Failure(
                                currentKey,
                                WebClipFailureReason.INVALID_REDIRECT,
                                "HTTP $status 重定向缺少 Location 头",
                                httpStatus = status
                            )
                        )
                    }
                    if (redirectCount >= WebClipLimits.MAX_REDIRECTS) {
                        return@use RawFetchOutcome(
                            failure = WebClipResult.Failure(
                                currentKey,
                                WebClipFailureReason.TOO_MANY_REDIRECTS,
                                "重定向超过 ${WebClipLimits.MAX_REDIRECTS} 跳",
                                httpStatus = status
                            )
                        )
                    }
                    val nextUrl = currentUrl.resolve(location)
                    if (nextUrl == null) {
                        return@use RawFetchOutcome(
                            failure = WebClipResult.Failure(
                                currentKey,
                                WebClipFailureReason.INVALID_REDIRECT,
                                "无法解析重定向目标：$location",
                                httpStatus = status
                            )
                        )
                    }
                    val hopSafety = try {
                        guard.validateHttpUrl(nextUrl)
                    } catch (e: RuntimeException) {
                        return@use RawFetchOutcome(
                            failure = WebClipResult.Failure(
                                nextUrl.toString(),
                                WebClipFailureReason.UNEXPECTED,
                                "校验重定向目标时发生意外错误：${e.message ?: e.javaClass.simpleName}",
                                httpStatus = status,
                                cause = e
                            )
                        )
                    }
                    if (hopSafety is SsrfUrlSafetyResult.Blocked) {
                        return@use RawFetchOutcome(
                            failure = WebClipResult.Failure(
                                nextUrl.toString(),
                                hopSafety.reason.toWebClipFailureReason(),
                                "重定向第 ${redirectCount + 1} 跳被拦截：${hopSafety.message}",
                                httpStatus = status
                            )
                        )
                    }
                    redirectCount += 1
                    currentUrl = nextUrl
                    return@use null
                }
                if (status !in 200..299) {
                    return@use RawFetchOutcome(
                        failure = WebClipResult.Failure(
                            currentKey,
                            WebClipFailureReason.HTTP_ERROR,
                            "服务器返回 HTTP $status ${resp.message}".trim(),
                            httpStatus = status
                        )
                    )
                }
                val contentType = resp.header("Content-Type")
                val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
                if (!acceptMime(mime)) {
                    return@use RawFetchOutcome(
                        failure = WebClipResult.Failure(
                            currentKey,
                            WebClipFailureReason.UNSUPPORTED_CONTENT_TYPE,
                            "$unsupportedMessagePrefix（Content-Type: $mime）",
                            httpStatus = status
                        )
                    )
                }
                val declaredLength = resp.header("Content-Length")?.trim()?.toLongOrNull()
                if (declaredLength != null && declaredLength > maxBytes.toLong()) {
                    return@use RawFetchOutcome(
                        failure = WebClipResult.Failure(
                            currentKey,
                            WebClipFailureReason.RESPONSE_TOO_LARGE,
                            "$resourceLabel 超过上限（Content-Length $declaredLength 字节 > ${formatBytes(maxBytes)}）",
                            httpStatus = status
                        )
                    )
                }
                val body = resp.body
                if (body == null) {
                    return@use RawFetchOutcome(
                        failure = WebClipResult.Failure(
                            currentKey,
                            WebClipFailureReason.EMPTY_BODY,
                            "响应没有正文",
                            httpStatus = status
                        )
                    )
                }
                val limited = try {
                    readBodyLimitedStrict(body.byteStream(), maxBytes)
                } catch (e: IOException) {
                    return@use RawFetchOutcome(
                        failure = WebClipResult.Failure(
                            currentKey,
                            WebClipFailureReason.NETWORK_ERROR,
                            "读取响应正文失败：${e.message ?: e.javaClass.simpleName}",
                            httpStatus = status,
                            cause = e
                        )
                    )
                }
                if (limited.overflow) {
                    if (resourceLabel == "HTML") {
                        return@use RawFetchOutcome(
                            failure = WebClipResult.Failure(
                                currentKey,
                                WebClipFailureReason.RESPONSE_TOO_LARGE,
                                "网页 HTML 超过 ${formatBytes(maxBytes)} 上限，已停止加载",
                                httpStatus = status
                            )
                        )
                    }
                    // 图片超限：返回 overflow 标记，由调用方记 warning 并跳过，不让整篇文章失败。
                    return@use RawFetchOutcome(
                        bytes = limited.bytes,
                        finalUrl = currentKey,
                        contentType = contentType,
                        overflow = true
                    )
                }
                if (limited.bytes.isEmpty()) {
                    return@use RawFetchOutcome(
                        failure = WebClipResult.Failure(
                            currentKey,
                            WebClipFailureReason.EMPTY_BODY,
                            "响应正文为空",
                            httpStatus = status
                        )
                    )
                }
                RawFetchOutcome(
                    bytes = limited.bytes,
                    finalUrl = currentKey,
                    contentType = contentType,
                    overflow = false
                )
            } } finally {
                activeCall?.compareAndSet(call, null)
            }
            if (outcome != null) return outcome
            // outcome == null 表示已把 currentUrl / redirectCount 更新到下一跳，继续 while 循环。
        }
    }

    private fun formatBytes(bytes: Int): String = when {
        bytes >= 1024 * 1024 -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024 -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    private fun SsrfBlockReason.toWebClipFailureReason(): WebClipFailureReason = when (this) {
        SsrfBlockReason.INVALID_URL -> WebClipFailureReason.INVALID_URL
        SsrfBlockReason.UNSUPPORTED_SCHEME -> WebClipFailureReason.UNSUPPORTED_SCHEME
        SsrfBlockReason.BLOCKED_HOST -> WebClipFailureReason.BLOCKED_HOST
        SsrfBlockReason.DNS_FAILURE -> WebClipFailureReason.DNS_FAILURE
    }

    private companion object {
        val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)
    }
}
