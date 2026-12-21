@file:Suppress("ReturnCount")

package app.shufang.reader.shufang.feature.diagnostics.perf

import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * 本地异步落盘器：单后台线程按行追加 NDJSON，主线程只做非阻塞入队。
 * - 有界待写队列（[maxPending]）：队列满时丢弃最新一行并计数，绝不阻塞调用线程；
 * - 仅在真正提交时才创建目录与文件（总开关关闭时零磁盘写入）；
 * - I/O 失败只记录到 [lastError]，不向业务抛出。
 */
class PerfAsyncWriter(
    private val rootDir: File,
    private val fileName: String = DEFAULT_FILE_NAME,
    private val maxPending: Int = DEFAULT_MAX_PENDING,
    private val ioDispatcher: ExecutorService = defaultExecutor()
) : Closeable {

    private val fileLock = Any()
    private val pending = AtomicInteger(0)
    private val dropped = AtomicLong(0L)
    private val written = AtomicLong(0L)

    @Volatile
    private var closed = false

    /** 最近一次写盘失败原因（不抛出、不静默）。 */
    @Volatile
    var lastError: String? = null
        private set

    val file: File get() = File(rootDir, fileName)

    /** 非阻塞提交一行 JSON；返回是否成功入队。 */
    fun submit(jsonLine: String): Boolean {
        if (closed) return false
        val normalized = jsonLine.replace('\n', ' ').replace('\r', ' ').trim()
        if (normalized.isEmpty()) return false
        if (pending.incrementAndGet() > maxPending) {
            pending.decrementAndGet()
            dropped.incrementAndGet()
            return false
        }
        return try {
            ioDispatcher.execute {
                try {
                    appendLine(normalized)
                } finally {
                    pending.decrementAndGet()
                }
            }
            true
        } catch (e: RejectedExecutionException) {
            pending.decrementAndGet()
            lastError = "submit rejected: ${e.javaClass.simpleName}"
            false
        }
    }

    /** 等待此前已入队的写入全部落盘。 */
    fun flush(timeoutMs: Long = FLUSH_TIMEOUT_MS): Boolean {
        if (closed) return pending.get() == 0
        val latch = CountDownLatch(1)
        return try {
            ioDispatcher.execute { latch.countDown() }
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: RejectedExecutionException) {
            lastError = "flush rejected: ${e.javaClass.simpleName}"
            false
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            lastError = "flush interrupted: ${e.javaClass.simpleName}"
            false
        }
    }

    /** 清空会话文件（先等待在途写入完成）。 */
    fun clear() {
        flush(FLUSH_TIMEOUT_MS)
        synchronized(fileLock) {
            val target = file
            if (target.exists() && !target.delete()) {
                lastError = "delete failed: ${target.name}"
            }
        }
        written.set(0L)
        dropped.set(0L)
    }

    fun pendingCount(): Int = pending.get()

    fun droppedCount(): Long = dropped.get()

    fun writtenCount(): Long = written.get()

    override fun close() {
        if (closed) return
        flush(FLUSH_TIMEOUT_MS)
        closed = true
        ioDispatcher.shutdown()
        try {
            if (!ioDispatcher.awaitTermination(FLUSH_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                ioDispatcher.shutdownNow()
            }
        } catch (ignore: InterruptedException) {
            Thread.currentThread().interrupt()
            ioDispatcher.shutdownNow()
        }
    }

    private fun appendLine(line: String) {
        synchronized(fileLock) {
            try {
                if (!rootDir.exists() && !rootDir.mkdirs() && !rootDir.exists()) {
                    lastError = "cannot create directory ${rootDir.name}"
                    return
                }
                FileOutputStream(file, true).use { output ->
                    output.write(line.toByteArray(Charsets.UTF_8))
                    output.write('\n'.code)
                }
                written.incrementAndGet()
            } catch (e: IOException) {
                lastError = "append failed: ${e.javaClass.simpleName}: ${e.message}"
            } catch (e: SecurityException) {
                lastError = "append failed: ${e.javaClass.simpleName}: ${e.message}"
            }
        }
    }

    companion object {
        const val DEFAULT_FILE_NAME: String = "perf-session.ndjson"
        const val DEFAULT_MAX_PENDING: Int = 512
        const val FLUSH_TIMEOUT_MS: Long = 2000L

        private fun defaultExecutor(): ExecutorService =
            Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "shufang-perf-writer").apply { isDaemon = true }
            }
    }
}
