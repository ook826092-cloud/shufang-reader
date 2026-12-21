@file:Suppress("ReturnCount", "UnusedParameter")

package app.shufang.reader.shufang.feature.diagnostics.perf

import android.app.Activity
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver

/**
 * 维一：启动耗时 TTID / TTFD 打点。
 *
 * - 仅在进程内第一个 Activity 上工作；[onActivityCreated] 记录启动类型与进程起点，
 *   [onActivityResumed] 监听第一次绘制：绘制回调记 TTID，紧接着的下一个主线程任务记 TTFD。
 * - 总开关关闭时 [onActivityCreated] 只置位「已见过首个 Activity」，不注册任何监听、零开销；
 *   下次冷启动开关已打开时即可完整记录。
 */
class PerfStartupCollector(private val monitor: PerfMonitor) {

    private var firstActivitySeen = false
    private var recorded = false
    private var startupKind = StartupKind.COLD
    private var processStartElapsedMs = 0L

    fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (firstActivitySeen) return
        firstActivitySeen = true
        if (!monitor.isRecording) return
        startupKind = if (savedInstanceState == null) StartupKind.COLD else StartupKind.WARM
        processStartElapsedMs = safeProcessStartElapsed()
    }

    fun onActivityResumed(activity: Activity) {
        if (!monitor.isRecording || recorded) return
        if (processStartElapsedMs <= 0L) return
        val decor: View = activity.window?.decorView ?: return
        val observer = decor.viewTreeObserver
        val drawListener = object : ViewTreeObserver.OnDrawListener {
            override fun onDraw() {
                if (recorded) return
                recorded = true
                val firstFrameAt = SystemClock.elapsedRealtime()
                val ttid = (firstFrameAt - baseElapsed()).coerceAtLeast(0L)
                decor.post {
                    if (monitor.isRecording) {
                        val ttfd = (SystemClock.elapsedRealtime() - baseElapsed()).coerceAtLeast(ttid)
                        monitor.recordStartup(startupKind, ttid, ttfd)
                    }
                    try {
                        decor.viewTreeObserver.removeOnDrawListener(this)
                    } catch (ignore: RuntimeException) {
                        // 视图已销毁时忽略解绑失败。
                    }
                }
            }
        }
        try {
            observer.addOnDrawListener(drawListener)
        } catch (ignore: RuntimeException) {
            recorded = false
        }
    }

    private fun baseElapsed(): Long =
        if (processStartElapsedMs > 0L) processStartElapsedMs else SystemClock.elapsedRealtime()

    private fun safeProcessStartElapsed(): Long = try {
        Process.getStartElapsedRealtime()
    } catch (ignore: RuntimeException) {
        SystemClock.elapsedRealtime()
    }

}
