package app.shufang.reader.shufang.feature.diagnostics.perf

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 维五：主线程卡顿看门狗。
 *
 * 后台线程循环向主线程 `Handler` 投递心跳；若超过阈值（默认 100 ms）仍未执行，
 * 判定主线程阻塞，抓取主线程顶部堆栈摘要（脱敏后只记一次，直到本轮阻塞结束）。
 */
class PerfMainThreadStallDetector(
    private val monitor: PerfMonitor,
    private val pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS
) {
    @Volatile
    private var running = false
    private var worker: Thread? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainThread: Thread = Looper.getMainLooper().thread
    private val awaitingAck = AtomicBoolean(false)

    fun start() {
        if (running) return
        running = true
        worker = Thread({ loop() }, THREAD_NAME).apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        worker?.interrupt()
        worker = null
    }

    private fun loop() {
        var postedAt = 0L
        var blockedRecorded = false
        while (running) {
            if (!monitor.isRecording) {
                blockedRecorded = false
                sleepQuietly()
            } else if (!awaitingAck.get()) {
                postedAt = SystemClock.uptimeMillis()
                blockedRecorded = false
                awaitingAck.set(true)
                mainHandler.post { awaitingAck.set(false) }
                sleepQuietly()
            } else {
                val elapsed = SystemClock.uptimeMillis() - postedAt
                if (!blockedRecorded && elapsed > monitor.config.mainThreadBlockThresholdMs) {
                    val summary = monitor.summarizeStack(mainThread.stackTrace)
                    monitor.recordMainThreadBlock(elapsed, summary)
                    blockedRecorded = true
                }
                sleepQuietly()
            }
        }
        awaitingAck.set(false)
    }

    private fun sleepQuietly() {
        try {
            Thread.sleep(pollIntervalMs)
        } catch (ignore: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    companion object {
        private const val THREAD_NAME = "shufang-perf-stall"
        const val DEFAULT_POLL_INTERVAL_MS: Long = 50L
    }
}
