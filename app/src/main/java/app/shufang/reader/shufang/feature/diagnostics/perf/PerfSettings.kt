package app.shufang.reader.shufang.feature.diagnostics.perf

/** 性能监测设置（总开关默认关闭）。 */
data class PerfMonitorSettings(
    val enabled: Boolean = false
)

/** 设置持久化抽象：生产使用 SharedPreferences，单测使用内存实现。 */
interface PerfSettingsStore {
    fun load(): PerfMonitorSettings
    fun save(settings: PerfMonitorSettings)
}

/** 纯 JVM 单测用内存设置存储。 */
class InMemoryPerfSettingsStore(
    initial: PerfMonitorSettings = PerfMonitorSettings()
) : PerfSettingsStore {

    private val lock = Any()
    private var settings: PerfMonitorSettings = initial

    override fun load(): PerfMonitorSettings = synchronized(lock) { settings }

    override fun save(settings: PerfMonitorSettings) {
        synchronized(lock) {
            this.settings = settings
        }
    }
}
