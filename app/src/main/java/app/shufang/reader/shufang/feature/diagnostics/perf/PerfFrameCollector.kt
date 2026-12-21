@file:Suppress("ReturnCount")

package app.shufang.reader.shufang.feature.diagnostics.perf

import android.app.Activity
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window

/**
 * 维三：`Window.addOnFrameMetricsAvailableListener` 帧耗时采集。
 * 每帧只把纳秒差转毫秒写入内存环形缓冲（不写盘、不分配 JSON）；
 * 总开关关闭时监听器第一行直接返回。
 */
class PerfFrameCollector(private val monitor: PerfMonitor) {

    private var boundWindow: Window? = null
    private var frameThread: HandlerThread? = null
    private var refreshProvider: (() -> Float)? = null
    private var attached = false
    private val deduplicator = PerfFrameDeduplicator()

    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        if (!monitor.isRecording) return@OnFrameMetricsAvailableListener
        val durationNs = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        if (durationNs <= 0L) return@OnFrameMetricsAvailableListener
        // 同一帧在部分 ROM 上会重复回调：按 INTENDED_VSYNC_TIMESTAMP 去重，避免帧数翻倍。
        val frameStampNs = metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
        if (!deduplicator.accept(frameStampNs)) return@OnFrameMetricsAvailableListener
        val hz = refreshProvider?.invoke() ?: PerfStatistics.DEFAULT_REFRESH_HZ
        monitor.recordFrame(durationNs / NANOS_PER_MILLI, hz)
    }

    fun attach(activity: Activity) {
        val window = activity.window ?: return
        if (attached && boundWindow === window) return
        detach()
        val thread = HandlerThread(THREAD_NAME).also { it.start() }
        val handler = Handler(thread.looper)
        refreshProvider = { readRefreshHz(activity) }
        try {
            window.addOnFrameMetricsAvailableListener(listener, handler)
        } catch (ignore: RuntimeException) {
            thread.quitSafely()
            refreshProvider = null
            return
        }
        boundWindow = window
        frameThread = thread
        attached = true
        deduplicator.reset()
    }

    fun detach() {
        if (attached) {
            try {
                boundWindow?.removeOnFrameMetricsAvailableListener(listener)
            } catch (ignore: RuntimeException) {
                // 窗口已销毁时解绑失败可忽略。
            }
        }
        frameThread?.quitSafely()
        frameThread = null
        boundWindow = null
        refreshProvider = null
        attached = false
        deduplicator.reset()
    }

    private fun readRefreshHz(activity: Activity): Float = try {
        val rate = activity.window?.decorView?.display?.refreshRate ?: PerfStatistics.DEFAULT_REFRESH_HZ
        PerfStatistics.normalizeRefreshHz(rate)
    } catch (ignore: RuntimeException) {
        PerfStatistics.DEFAULT_REFRESH_HZ
    }

    companion object {
        private const val THREAD_NAME = "shufang-perf-frames"
        private const val NANOS_PER_MILLI = 1_000_000.0
    }
}
