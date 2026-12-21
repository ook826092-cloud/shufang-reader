@file:Suppress("ReturnCount")

package app.shufang.reader.shufang.feature.diagnostics.perf

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.util.Log

/**
 * 维四：周期性采集 Java Heap、Native Heap、可用内存与 ART GC 统计。
 * 仅在总开关开启时由 Hub 启动；内部采样周期默认 30 秒，每次采样本身轻量。
 */
class PerfMemorySampler(
    private val monitor: PerfMonitor,
    private val intervalMs: Long = DEFAULT_INTERVAL_MS
) {
    @Volatile
    private var running = false
    private var worker: Thread? = null
    private var appContext: Context? = null

    fun start(context: Context) {
        appContext = context.applicationContext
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

    /** 立即采样一次；总开关关闭或无法取得系统服务时返回 false。 */
    fun sampleOnce(): Boolean {
        if (!monitor.isRecording) return false
        val context = appContext ?: return false
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        val runtime = Runtime.getRuntime()
        val javaUsed = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
        val javaMax = runtime.maxMemory().coerceAtLeast(0L)
        val nativeUsed = Debug.getNativeHeapAllocatedSize().coerceAtLeast(0L)
        val gcCount = Debug.getRuntimeStat(RUNTIME_STAT_GC_COUNT)?.toLongOrNull() ?: 0L
        val gcTimeMs = Debug.getRuntimeStat(RUNTIME_STAT_GC_TIME)?.toLongOrNull() ?: 0L
        val reading = PerfMemoryReading(
            javaHeapUsedBytes = javaUsed,
            javaHeapMaxBytes = javaMax,
            nativeHeapUsedBytes = nativeUsed,
            availableBytes = memoryInfo.availMem,
            totalBytes = memoryInfo.totalMem,
            systemLowMemory = memoryInfo.lowMemory,
            gcCount = gcCount,
            gcTimeMs = gcTimeMs
        )
        return monitor.recordMemory(reading)
    }

    private fun loop() {
        while (running) {
            try {
                if (monitor.isRecording) sampleOnce()
            } catch (e: RuntimeException) {
                Log.w(TAG, "memory sample failed", e)
            }
            sleepQuietly()
        }
    }

    private fun sleepQuietly() {
        try {
            Thread.sleep(intervalMs)
        } catch (ignore: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    companion object {
        private const val TAG = "ShufangPerf"
        private const val THREAD_NAME = "shufang-perf-memory"
        private const val RUNTIME_STAT_GC_COUNT = "art.gc.gc-count"
        private const val RUNTIME_STAT_GC_TIME = "art.gc.gc-time"
        const val DEFAULT_INTERVAL_MS: Long = 30_000L
    }
}
