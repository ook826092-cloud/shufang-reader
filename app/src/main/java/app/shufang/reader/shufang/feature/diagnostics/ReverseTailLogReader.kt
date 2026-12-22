@file:Suppress("ReturnCount")
package app.shufang.reader.shufang.feature.diagnostics

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/**
 * 日志尾部倒序流式读取器（纯 Kotlin，可直接 JVM 单测）。
 *
 * 设计目标：
 * - 只用 [RandomAccessFile] 从文件末尾按 [chunkSize] 字节块向前扫描，**不** `readLines()` 全量载入；
 * - 凑够 [maxLines] 行立刻停止，大文件只触碰尾部；
 * - 以 `\n` 字节切行（UTF-8 续字节不可能等于 0x0A），整行字节收齐后再统一解码，
 *   所以中文 / Emoji 等多字节字符跨块边界也不会截断乱码；
 * - 同时兼容 `\n` 与 `\r\n`（去掉行尾 `\r`），空行自动跳过；
 * - 单行超过 [maxLineBytes] 时只保留最靠后的 [maxLineBytes] 字节，并在字符边界裁掉残缺首字符，
 *   避免超长行拖垮内存。
 */
object ReverseTailLogReader {
    const val DEFAULT_CHUNK_BYTES: Int = 8 * 1024
    const val DEFAULT_MAX_LINE_BYTES: Int = 256 * 1024

    /** 最近一次读取失败原因（不抛异常，供调用方或诊断界面读取）。 */
    @Volatile
    var lastError: String? = null
        private set

    /**
     * 读取文件尾部最多 [maxLines] 行，返回顺序为**最新一行在前**（倒序）。
     * 文件不存在 / 为空 / 读取异常时返回已收集到的行（通常为空列表），不向调用方抛异常。
     */
    fun readLastLines(
        file: File,
        maxLines: Int,
        chunkSize: Int = DEFAULT_CHUNK_BYTES,
        maxLineBytes: Int = DEFAULT_MAX_LINE_BYTES
    ): List<String> {
        if (maxLines <= 0 || chunkSize <= 0 || maxLineBytes <= 0) return emptyList()
        if (!file.isFile) return emptyList()
        val length = file.length()
        if (length <= 0L) return emptyList()

        val state = TailScanState(maxLines, maxLineBytes)
        try {
            RandomAccessFile(file, "r").use { raf ->
                val chunk = ByteArray(chunkSize)
                var position = length
                while (position > 0L && !state.isFull) {
                    val readStart = maxOf(0L, position - chunkSize.toLong())
                    val toRead = (position - readStart).toInt()
                    raf.seek(readStart)
                    raf.readFully(chunk, 0, toRead)
                    state.consumeBackwards(chunk, toRead)
                    position = readStart
                }
                state.finishTrailingLine()
            }
        } catch (e: IOException) {
            lastError = "tail read failed: ${e.javaClass.simpleName}: ${e.message}"
        } catch (e: SecurityException) {
            lastError = "tail read failed: ${e.javaClass.simpleName}: ${e.message}"
        }
        return state.result
    }

    /** 倒序扫描状态机：逐字节收集当前行（反向存储），满行后解码并追加到最新在前的结果里。 */
    private class TailScanState(
        private val maxLines: Int,
        private val maxLineBytes: Int
    ) {
        companion object {
            private const val LF: Byte = '\n'.code.toByte()
            private const val CR: Byte = '\r'.code.toByte()
            private const val UTF8_CONT_MASK: Int = 0xC0
            private const val UTF8_CONT_PREFIX: Int = 0x80
            private const val INITIAL_CAPACITY: Int = 64
        }

        val result = ArrayList<String>(minOf(maxLines, INITIAL_CAPACITY))
        val isFull: Boolean get() = result.size >= maxLines

        private val reversedLine = ByteArray(maxLineBytes)
        private var lineLength = 0

        fun consumeBackwards(chunk: ByteArray, length: Int) {
            var index = length - 1
            while (index >= 0 && !isFull) {
                val byte = chunk[index]
                if (byte == LF) {
                    finishLine()
                } else if (lineLength < maxLineBytes) {
                    reversedLine[lineLength++] = byte
                }
                index--
            }
        }

        fun finishTrailingLine() {
            if (!isFull && lineLength > 0) finishLine()
        }

        private fun finishLine() {
            if (lineLength > 0) {
                val dropTrailingCr = reversedLine[0] == CR
                val line = decodeLine(lineLength, dropTrailingCr)
                if (line.isNotEmpty() && !isFull) result.add(line)
            }
            lineLength = 0
        }

        /**
         * 把倒序收集的字节还原成 UTF-8 字符串：
         * `rev[0]` 是行尾字节，`rev[lineLen - 1]` 是最早保留的字节；
         * 若发生超长截断，最早保留的字节可能落在多字节字符中间，先向行尾方向跳过 UTF-8 续字节。
         */
        private fun decodeLine(lineLen: Int, dropTrailingCr: Boolean): String {
            val lo = if (dropTrailingCr) 1 else 0
            var hi = lineLen - 1
            while (hi >= lo && isContinuationByte(reversedLine[hi])) hi--
            val count = hi - lo + 1
            if (count <= 0) return ""
            val forward = ByteArray(count)
            for (index in 0 until count) {
                forward[index] = reversedLine[hi - index]
            }
            return String(forward, Charsets.UTF_8)
        }

        private fun isContinuationByte(byte: Byte): Boolean =
            (byte.toInt() and UTF8_CONT_MASK) == UTF8_CONT_PREFIX
    }
}
