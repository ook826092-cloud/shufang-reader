package app.shufang.reader.shufang.feature.diagnostics.perf

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.lang.ref.WeakReference

/**
 * Android 运行时采集器总控：总开关打开时启动内存 / 主线程 / 发热采集，关闭时全部停止；
 * 帧采集随当前前台 Activity 绑定与解绑。
 */
class PerfAndroidCollectorHub(private val monitor: PerfMonitor) {

    private val frameCollector = PerfFrameCollector(monitor)
    private val memorySampler = PerfMemorySampler(monitor)
    private val stallDetector = PerfMainThreadStallDetector(monitor)
    private val thermalObserver = PerfThermalObserver(monitor)
    private val startupCollector = PerfStartupCollector(monitor)
    private var started = false
    private var resumedActivity: WeakReference<Activity>? = null

    fun start(application: Application) {
        if (started) return
        started = true
        thermalObserver.attach(application)
        memorySampler.start(application)
        stallDetector.start()
        val current = resumedActivity?.get()
        if (current != null && monitor.isRecording) frameCollector.attach(current)
    }

    fun stop() {
        if (!started) {
            frameCollector.detach()
            return
        }
        started = false
        frameCollector.detach()
        memorySampler.stop()
        stallDetector.stop()
        thermalObserver.detach()
    }

    fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        startupCollector.onActivityCreated(activity, savedInstanceState)
    }

    fun onActivityResumed(activity: Activity) {
        resumedActivity = WeakReference(activity)
        startupCollector.onActivityResumed(activity)
        if (started && monitor.isRecording) frameCollector.attach(activity)
    }

    fun onActivityPaused(activity: Activity) {
        if (resumedActivity?.get() === activity) {
            frameCollector.detach()
            resumedActivity = null
        }
    }
}
