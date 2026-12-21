package app.shufang.reader.shufang.feature.diagnostics.perf

import android.content.SharedPreferences
import androidx.core.content.edit
import app.shufang.reader.shufang.feature.diagnostics.LogSettingsStore

/**
 * 生产环境设置持久化：与日志中心共用 `shufang_log_center` 偏好文件，
 * 独立键 `perf_monitor_enabled` 默认 false（不覆盖日志中心自己的键）。
 */
class PerfAndroidSettingsStore(private val prefs: SharedPreferences) : PerfSettingsStore {

    override fun load(): PerfMonitorSettings =
        PerfMonitorSettings(enabled = prefs.getBoolean(KEY_ENABLED, false))

    override fun save(settings: PerfMonitorSettings) {
        prefs.edit { putBoolean(KEY_ENABLED, settings.enabled) }
    }

    companion object {
        const val PREFS_NAME: String = LogSettingsStore.PREFS_NAME
        const val KEY_ENABLED: String = "perf_monitor_enabled"
    }
}
