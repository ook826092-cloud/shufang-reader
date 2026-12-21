@file:Suppress("ReturnCount")

package app.shufang.reader.shufang.feature.diagnostics.perf

import android.content.Context
import android.os.PowerManager
import android.util.Log

/**
 * 维六：Android 14+ `PowerManager` 发热降频监听（minSdk 34，API 29+ 可用）。
 */
class PerfThermalObserver(private val monitor: PerfMonitor) {

    private var powerManager: PowerManager? = null
    private var listener: PowerManager.OnThermalStatusChangedListener? = null

    fun attach(context: Context) {
        if (listener != null) return
        val manager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val statusListener = object : PowerManager.OnThermalStatusChangedListener {
            override fun onThermalStatusChanged(thermalStatus: Int) {
                monitor.recordThermal(thermalStatus)
            }
        }
        try {
            manager.addThermalStatusListener(context.mainExecutor, statusListener)
        } catch (e: RuntimeException) {
            Log.w(TAG, "register thermal listener failed", e)
            return
        }
        powerManager = manager
        listener = statusListener
        monitor.recordThermal(manager.currentThermalStatus)
    }

    fun detach() {
        val manager = powerManager ?: return
        val statusListener = listener ?: return
        try {
            manager.removeThermalStatusListener(statusListener)
        } catch (ignore: RuntimeException) {
            // 监听已随系统释放时忽略。
        }
        powerManager = null
        listener = null
    }

    companion object {
        private const val TAG = "ShufangPerf"
    }
}
