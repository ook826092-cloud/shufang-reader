package app.shufang.reader.shufang.feature.diagnostics.perf

import app.shufang.reader.shufang.feature.diagnostics.LogRedactor

/**
 * 性能监测脱敏门面：复用日志中心的 [LogRedactor] 规则与盐值。
 * - 书名等隐私字段在模型里根本不存在，开书记录只允许保存 [hashBookId] 的 16 位哈希；
 * - 文本摘要（操作名 / 堆栈摘要 / 网络错误 / 路径）入库与导出前各清洗一次。
 */
class PerfRedactor(private val logRedactor: LogRedactor = LogRedactor()) {

    fun sanitizeText(value: String, maxLength: Int = DEFAULT_TEXT_LIMIT): String =
        logRedactor.sanitizeText(value, maxLength)

    fun sanitizeUrl(url: String): String = logRedactor.sanitizeUrl(url)

    fun sanitizeHost(host: String): String = logRedactor.sanitizeText(host, HOST_LIMIT)

    fun hashBookId(bookId: String): String = logRedactor.hashIdentifier(bookId)

    /** 确保书籍标识是 16 位十六进制哈希：已是哈希则保留，否则重新哈希（防止误传书名）。 */
    fun ensureBookIdHash(value: String): String {
        val trimmed = value.trim()
        return if (BOOK_ID_HASH_REGEX.matches(trimmed)) trimmed else hashBookId(trimmed)
    }

    /**
     * 主线程堆栈摘要：只保留顶部若干帧，逐行拼接后交给 [LogRedactor] 清洗凭据 / 邮箱 / IP。
     */
    fun formatStackSummary(frames: Array<StackTraceElement>, maxFrames: Int = DEFAULT_STACK_FRAMES): String {
        if (frames.isEmpty()) return ""
        val text = frames.take(maxFrames).joinToString("\n") { frame -> "at $frame" }
        return sanitizeText(text, STACK_SUMMARY_LIMIT)
    }

    companion object {
        const val DEFAULT_TEXT_LIMIT: Int = 512
        const val HOST_LIMIT: Int = 255
        const val STACK_SUMMARY_LIMIT: Int = 1024
        const val DEFAULT_STACK_FRAMES: Int = 8
        const val OPERATION_LIMIT: Int = 64
        const val METHOD_LIMIT: Int = 16
        const val PATH_LIMIT: Int = 256
        const val PROTOCOL_LIMIT: Int = 32
        private val BOOK_ID_HASH_REGEX = Regex("^[0-9a-f]{16}$")
    }
}
