@file:Suppress("ReturnCount")

package app.shufang.reader.shufang.feature.diagnostics.perf

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.shufang.reader.shufang.feature.diagnostics.DeviceInfo
import app.shufang.reader.shufang.feature.diagnostics.LogRedactor
import app.shufang.reader.shufang.feature.diagnostics.ShufangLogCenter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.uuid.Uuid

/** 性能监测 UI 提示类型（文案走字符串资源，不硬编码）。 */
enum class PerfNotice {
    EXPORTED_JSON,
    EXPORTED_TXT,
    EXPORT_FAILED,
    CLEARED
}

/** 性能监测页面状态。 */
data class PerfUiState(
    val snapshot: PerfMonitorSnapshot,
    val isExporting: Boolean = false,
    val lastExportPath: String? = null,
    val notice: PerfNotice? = null
)

/**
 * 性能监测控制器：串起核心 [PerfMonitor]、异步导出与 Android 采集器 Hub。
 * UI 通过 Compose [state] 观察，通过方法切换总开关 / 刷新 / 导出 / 清空。
 */
class PerfMonitorController(
    val monitor: PerfMonitor,
    private val exporter: PerfExporter,
    private val exportDir: File?,
    private val hub: PerfAndroidCollectorHub? = null,
    private val application: Application? = null,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val refreshing = AtomicBoolean(false)

    var state by mutableStateOf(PerfUiState(snapshot = monitor.snapshot()))
        private set

    /** 后台重算快照并回主线程更新 UI（避免重叠刷新）。 */
    fun refresh() {
        if (!refreshing.compareAndSet(false, true)) return
        scope.launch {
            try {
                val snapshot = monitor.snapshot()
                withContext(mainDispatcher) {
                    state = state.copy(snapshot = snapshot)
                }
            } finally {
                refreshing.set(false)
            }
        }
    }

    /** 总开关：默认关闭；开启时启动 Android 采集器，关闭时立即全部停机。 */
    fun setEnabled(enabled: Boolean) {
        monitor.setEnabled(enabled)
        val app = application
        if (enabled) {
            if (app != null) hub?.start(app)
        } else {
            hub?.stop()
        }
        refresh()
    }

    fun clearAll() {
        monitor.clear()
        state = state.copy(notice = PerfNotice.CLEARED)
        refresh()
    }

    /** 异步导出性能报告为 JSON / TXT，完成后在主线程回调导出文件。 */
    fun exportAsync(format: PerfExportFormat, onReady: (File?) -> Unit = {}) {
        val dir = exportDir
        if (dir == null) {
            state = state.copy(notice = PerfNotice.EXPORT_FAILED)
            onReady(null)
            return
        }
        state = state.copy(isExporting = true)
        scope.launch {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())
            val file = File(dir, "shufang-perf-$stamp.${format.extension}")
            val snapshot = monitor.snapshot()
            val exported: File? = try {
                exporter.exportToFile(file, snapshot, format)
            } catch (e: IOException) {
                Log.w(TAG, "perf export failed", e)
                null
            } catch (e: SecurityException) {
                Log.w(TAG, "perf export denied", e)
                null
            }
            withContext(mainDispatcher) {
                state = state.copy(
                    isExporting = false,
                    lastExportPath = exported?.absolutePath ?: state.lastExportPath,
                    notice = when {
                        exported == null -> PerfNotice.EXPORT_FAILED
                        format == PerfExportFormat.JSON -> PerfNotice.EXPORTED_JSON
                        else -> PerfNotice.EXPORTED_TXT
                    }
                )
                onReady(exported)
            }
        }
    }

    fun onApplicationCreated(application: Application) {
        if (monitor.isEnabled) hub?.start(application)
    }

    fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        hub?.onActivityCreated(activity, savedInstanceState)
    }

    fun onActivityResumed(activity: Activity) {
        hub?.onActivityResumed(activity)
    }

    fun onActivityPaused(activity: Activity) {
        hub?.onActivityPaused(activity)
    }

    fun shutdown() {
        hub?.stop()
        monitor.close()
    }

    companion object {
        private const val TAG = "ShufangPerf"
    }
}

/**
 * 携带性能监测门面（进程级单例）。
 *
 * - 与日志中心共用脱敏盐、导出目录（cache/shufang-logs）与偏好文件命名空间；
 * - 总开关默认 false：此时不启动任何采集线程、不注册发热 / 帧监听、不写任何磁盘；
 * - 是否真正记录同时受日志中心总开关约束（「随 LogCenter 总开关启停」）。
 */
object ShufangPerfMonitor {

    @Volatile
    private var instance: PerfMonitorController? = null

    @Volatile
    private var logCenterGateOpen: Boolean = true

    fun getOrInit(context: Context, appVersion: String = "unknown"): PerfMonitorController {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }
            val controller = build(context.applicationContext, appVersion)
            instance = controller
            return controller
        }
    }

    fun peek(): PerfMonitorController? = instance

    /** 日志中心总开关变化时由 [ShufangLogCenter] 调用，性能监测随之启停。 */
    fun onLogCenterMasterSwitchChanged(enabled: Boolean) {
        logCenterGateOpen = enabled
    }

    fun isLogCenterGateOpen(): Boolean = logCenterGateOpen

    internal fun resetForTests() {
        synchronized(this) {
            instance?.shutdown()
            instance = null
        }
    }

    private fun build(appContext: Context, appVersion: String): PerfMonitorController {
        val prefs = appContext.getSharedPreferences(PerfAndroidSettingsStore.PREFS_NAME, Context.MODE_PRIVATE)
        val store = PerfAndroidSettingsStore(prefs)
        val redactor = PerfRedactor(LogRedactor(loadRedactionSalt(appContext)))
        val writer = PerfAsyncWriter(File(appContext.filesDir, "shufang/diagnostics/perf"))
        val center = ShufangLogCenter.peek()
        if (center != null) logCenterGateOpen = center.state.settings.policy.enabled
        val monitor = PerfMonitor(
            config = PerfConfig(),
            settingsStore = store,
            redactor = redactor,
            externalGate = { isLogCenterGateOpen() },
            asyncWriter = writer
        )
        val exporter = PerfExporter(
            redactor = redactor,
            deviceInfoProvider = { DeviceInfo.fromAndroid(appVersion) },
            appVersion = appVersion
        )
        val hub = PerfAndroidCollectorHub(monitor)
        val app = appContext as? Application
        val controller = PerfMonitorController(
            monitor = monitor,
            exporter = exporter,
            exportDir = File(appContext.cacheDir, "shufang-logs"),
            hub = hub,
            application = app
        )
        if (monitor.isEnabled && app != null) hub.start(app)
        return controller
    }

    private fun loadRedactionSalt(appContext: Context): String {
        val saltFile = File(appContext.filesDir, "diagnostics/redaction.salt")
        return try {
            if (saltFile.exists()) saltFile.readText(Charsets.UTF_8).trim().ifEmpty { LogRedactor.DEFAULT_SALT }
            else Uuid.random().toString()
        } catch (e: IOException) {
            Log.w("ShufangPerf", "read redaction salt failed", e)
            LogRedactor.DEFAULT_SALT
        }
    }
}
