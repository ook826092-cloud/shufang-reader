package app.shufang.reader.shufang.feature.diagnostics

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.shufang.reader.shufang.feature.diagnostics.perf.PerfOkHttpEventListener
import app.shufang.reader.shufang.feature.diagnostics.perf.ShufangPerfMonitor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.uuid.Uuid

/**
 * 日志中心设置（持久化到 SharedPreferences）。
 * 总开关 [LogRetentionPolicy.enabled] 默认 false；[omitLargePayloads] 默认 true（与截图一致）。
 */
data class LogCenterSettings(
    val policy: LogRetentionPolicy = LogRetentionPolicy.DEFAULT,
    val omitLargePayloads: Boolean = true,
    val captureResponseBody: Boolean = true,
    /** 分享/导出时自动脱敏：默认开启；用户可手动关闭并确认导出原文。 */
    val exportRedact: Boolean = true
)

/** SharedPreferences 持久化。 */
class LogSettingsStore(private val prefs: SharedPreferences) {

    fun load(): LogCenterSettings = LogCenterSettings(
        policy = LogRetentionPolicy(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            retentionDays = prefs.getInt(KEY_RETENTION_DAYS, 0).takeIf { it > 0 },
            maxSizeMb = prefs.getInt(KEY_MAX_SIZE_MB, 0).takeIf { it > 0 }
        ),
        omitLargePayloads = prefs.getBoolean(KEY_OMIT_LARGE_PAYLOADS, true),
        captureResponseBody = prefs.getBoolean(KEY_CAPTURE_RESPONSE_BODY, true),
        exportRedact = prefs.getBoolean(KEY_EXPORT_REDACT, true)
    )

    fun save(settings: LogCenterSettings) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, settings.policy.enabled)
            .putInt(KEY_RETENTION_DAYS, settings.policy.retentionDays ?: 0)
            .putInt(KEY_MAX_SIZE_MB, settings.policy.maxSizeMb ?: 0)
            .putBoolean(KEY_OMIT_LARGE_PAYLOADS, settings.omitLargePayloads)
            .putBoolean(KEY_CAPTURE_RESPONSE_BODY, settings.captureResponseBody)
            .putBoolean(KEY_EXPORT_REDACT, settings.exportRedact)
            .apply()
    }

    companion object {
        const val PREFS_NAME: String = "shufang_log_center"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_RETENTION_DAYS = "retention_days"
        private const val KEY_MAX_SIZE_MB = "max_size_mb"
        private const val KEY_OMIT_LARGE_PAYLOADS = "omit_large_payloads"
        private const val KEY_CAPTURE_RESPONSE_BODY = "capture_response_body"
        private const val KEY_EXPORT_REDACT = "export_redact"
    }
}

/** 日志中心页面状态（Compose 可直接读取）。 */
data class LogCenterUiState(
    val settings: LogCenterSettings = LogCenterSettings(),
    /** 最新在前，最多 [LogCenterController.MAX_UI_ENTRIES] 条。 */
    val requests: List<RequestLogEntry> = emptyList(),
    val errors: List<ErrorLogEntry> = emptyList(),
    val stats: LogEngineStats = LogEngineStats(),
    val isLoading: Boolean = false,
    val lastExportPath: String? = null,
    val message: String? = null,
    /** 按天 `.txt` 归档文件（日期、分片号升序）。 */
    val dailyFiles: List<DailyLogFile> = emptyList(),
    /** 当前展开预览的按天文件名。 */
    val dailyPreviewFile: String? = null,
    /** 预览文件的最近 N 行，最新在前（尾部倒序流式读取）。 */
    val dailyPreviewLines: List<String> = emptyList(),
    val dailyPreviewLoading: Boolean = false
)

/**
 * 日志中心控制器：把引擎、拦截器、报错记录器、导出器与设置串起来。
 * UI 通过 [state] 观察、通过方法改设置/刷新/导出/清空。
 */
class LogCenterController(
    val engine: LogRetentionEngine,
    val redactor: LogRedactor,
    val errorLogger: CrashAndErrorLogger,
    val networkInterceptor: NetworkLogInterceptor,
    val exporter: LogExporter,
    private val settingsStore: LogSettingsStore? = null,
    private val exportDir: File? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
) {
    companion object {
        const val MAX_UI_ENTRIES: Int = 300
        const val DAILY_PREVIEW_MAX_LINES: Int = 200
    }

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val refreshGeneration = AtomicLong(0L)
    private val previewGeneration = AtomicLong(0L)

    var state by mutableStateOf(LogCenterUiState(settings = settingsStore?.load() ?: LogCenterSettings()))
        private set

    init {
        refresh()
    }

    /** 重新读取引擎数据（后台线程，回主线程更新状态）；慢的旧请求完成时不得覆盖更新的状态。 */
    fun refresh() {
        val generation = refreshGeneration.incrementAndGet()
        val previewGenerationAtStart = previewGeneration.get()
        val previewName = state.dailyPreviewFile
        state = state.copy(isLoading = true)
        scope.launch {
            val stats = engine.stats()
            val requests = engine.readAll(LogChannel.REQUEST, MAX_UI_ENTRIES)
                .mapNotNull { RequestLogEntry.fromJsonLine(it) }
                .asReversed()
            val errors = engine.readAll(LogChannel.ERROR, MAX_UI_ENTRIES)
                .mapNotNull { ErrorLogEntry.fromJsonLine(it) }
                .asReversed()
            val dailyFiles = engine.dailyFiles()
            val previewTarget = previewName?.let { name -> dailyFiles.firstOrNull { it.name == name } }
            val previewLines = previewTarget?.let {
                engine.readDailyTail(it.name, DAILY_PREVIEW_MAX_LINES)
            }.orEmpty()
            withContext(mainDispatcher) {
                if (generation != refreshGeneration.get()) return@withContext
                if (previewGenerationAtStart == previewGeneration.get()) {
                    state = state.copy(
                        requests = requests,
                        errors = errors,
                        stats = stats,
                        dailyFiles = dailyFiles,
                        dailyPreviewFile = previewTarget?.name,
                        dailyPreviewLines = previewLines,
                        dailyPreviewLoading = false,
                        isLoading = false
                    )
                } else {
                    state = state.copy(
                        requests = requests,
                        errors = errors,
                        stats = stats,
                        dailyFiles = dailyFiles,
                        isLoading = false
                    )
                }
            }
        }
    }

    /** 展开某个按天日志文件的尾部预览（最近 [maxLines] 行，最新在前）。 */
    fun loadDailyTail(fileName: String, maxLines: Int = DAILY_PREVIEW_MAX_LINES) {
        val generation = previewGeneration.incrementAndGet()
        state = state.copy(
            dailyPreviewFile = fileName,
            dailyPreviewLines = emptyList(),
            dailyPreviewLoading = true
        )
        scope.launch {
            val target = engine.dailyFiles().firstOrNull { it.name == fileName }
            val lines = target?.let { engine.readDailyTail(it.name, maxLines) }.orEmpty()
            withContext(mainDispatcher) {
                if (generation != previewGeneration.get()) return@withContext
                state = state.copy(
                    dailyPreviewFile = target?.name,
                    dailyPreviewLines = lines,
                    dailyPreviewLoading = false
                )
            }
        }
    }

    /** 清理超过保留天数的按天日志文件，后台完成后在主线程回调删除数量。 */
    fun cleanupExpiredDailyLogs(onDone: (Int) -> Unit = {}) {
        val generation = refreshGeneration.incrementAndGet()
        val previewGenerationAtStart = previewGeneration.get()
        val previewName = state.dailyPreviewFile
        scope.launch {
            val removed = engine.cleanupExpiredDailyLogs()
            val dailyFiles = engine.dailyFiles()
            val target = previewName?.let { name -> dailyFiles.firstOrNull { it.name == name } }
            val lines = target?.let { engine.readDailyTail(it.name, DAILY_PREVIEW_MAX_LINES) }.orEmpty()
            withContext(mainDispatcher) {
                if (generation == refreshGeneration.get()) {
                    val previewIsCurrent = previewGenerationAtStart == previewGeneration.get()
                    state = if (previewIsCurrent) {
                        state.copy(
                            dailyFiles = dailyFiles,
                            dailyPreviewFile = target?.name,
                            dailyPreviewLines = lines,
                            dailyPreviewLoading = false
                        )
                    } else {
                        state.copy(dailyFiles = dailyFiles)
                    }
                }
                onDone(removed)
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        updateSettings { it.copy(policy = it.policy.copy(enabled = enabled)) }
        ShufangPerfMonitor.onLogCenterMasterSwitchChanged(enabled)
    }

    fun setOmitLargePayloads(omit: Boolean) {
        updateSettings { it.copy(omitLargePayloads = omit) }
    }

    fun setCaptureResponseBody(capture: Boolean) {
        updateSettings { it.copy(captureResponseBody = capture) }
    }

    fun setExportRedact(redact: Boolean) {
        updateSettings { it.copy(exportRedact = redact) }
    }

    /** null = 永久保留；否则按天数自动删除。 */
    fun setRetentionDays(days: Int?) {
        updateSettings { it.copy(policy = it.policy.copy(retentionDays = days)) }
    }

    /** null = 无上限；否则按 MB 上限 FIFO 自动删除。 */
    fun setMaxSizeMb(maxSizeMb: Int?) {
        updateSettings { it.copy(policy = it.policy.copy(maxSizeMb = maxSizeMb)) }
    }

    fun clearAll() {
        engine.clearAll()
        errorLogger.clearBreadcrumbs()
        state = state.copy(message = "日志已清空")
        refresh()
    }

    fun recordBreadcrumb(action: String) = errorLogger.recordBreadcrumb(action)

    /** 同步导出到缓存目录（生成后可直接用 FileProvider 分享）。默认脱敏，`redact=false` 时导出原文。 */
    fun exportNow(
        format: LogExportFormat,
        scope: LogExportScope = LogExportScope.ALL,
        limitPerChannel: Int = Int.MAX_VALUE,
        redact: Boolean = true
    ): File? {
        val dir = exportDir ?: return null
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "shufang-logs-$stamp.${format.extension}")
        return try {
            exporter.exportToFile(file, format, scope, limitPerChannel, redact)
            file
        } catch (e: IOException) {
            state = state.copy(message = "导出失败：${e.message ?: e.javaClass.simpleName}")
            null
        } catch (e: SecurityException) {
            state = state.copy(message = "导出失败：${e.message ?: e.javaClass.simpleName}")
            null
        }
    }

    /** 后台导出，完成后在主线程回调。默认脱敏；`redact=false` 时导出原文并在提示中标注未脱敏。 */
    fun exportAsync(
        format: LogExportFormat,
        scope: LogExportScope = LogExportScope.ALL,
        limitPerChannel: Int = Int.MAX_VALUE,
        redact: Boolean = true,
        onReady: (File?) -> Unit = {}
    ) {
        this@LogCenterController.scope.launch {
            val file = exportNow(format, scope, limitPerChannel, redact)
            withContext(mainDispatcher) {
                state = state.copy(
                    lastExportPath = file?.absolutePath ?: state.lastExportPath,
                    message = when {
                        file == null -> state.message ?: "导出失败"
                        redact -> "已导出 ${format.displayName} 报告"
                        else -> "已导出未脱敏 ${format.displayName} 报告，请注意分享范围"
                    }
                )
                onReady(file)
            }
        }
    }

    private fun updateSettings(transform: (LogCenterSettings) -> LogCenterSettings) {
        val current = state.settings
        val rawNext = transform(current)
        val next = rawNext.copy(policy = rawNext.policy.normalized())
        // 先落策略到引擎（内部同步清理），再持久化设置，最后刷新列表。
        engine.updatePolicy(next.policy)
        settingsStore?.save(next)
        state = state.copy(settings = next)
        refresh()
    }
}

/**
 * 随身书房日志中心门面（进程级单例）。
 *
 * 用法（Application.onCreate）：
 * ```
 * val logCenter = ShufangLogCenter.getOrInit(this, BuildConfig.VERSION_NAME)
 * val client = OkHttpClient.Builder().addInterceptor(logCenter.networkInterceptor).build()
 * val scope = CoroutineScope(SupervisorJob() + logCenter.errorLogger.coroutineExceptionHandler("sync"))
 * ```
 * 初始化时自动安装全局未捕获异常处理器（记录后链式转发原 handler）。
 */
object ShufangLogCenter {
    @Volatile
    private var instance: LogCenterController? = null

    fun getOrInit(context: Context, appVersion: String = "unknown"): LogCenterController {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }
            val controller = build(context.applicationContext, appVersion)
            instance = controller
            return controller
        }
    }

    fun peek(): LogCenterController? = instance

    /** Adds the process-wide request-log interceptor to [builder] when the center is initialized. */
    fun attachNetworkInterceptor(builder: OkHttpClient.Builder): OkHttpClient.Builder {
        peek()?.networkInterceptor?.let { builder.addInterceptor(it) }
        ShufangPerfMonitor.peek()?.let { perf ->
            builder.eventListener(PerfOkHttpEventListener(perf.monitor))
        }
        return builder
    }

    /** 测试用：释放单例（不会卸载全局异常处理器）。 */
    internal fun resetForTests() {
        synchronized(this) { instance = null }
    }

    private fun build(appContext: Context, appVersion: String): LogCenterController {
        val prefs = appContext.getSharedPreferences(LogSettingsStore.PREFS_NAME, Context.MODE_PRIVATE)
        val store = LogSettingsStore(prefs)
        val settings = store.load()
        val redactor = LogRedactor(loadRedactionSalt(appContext))
        val logsDir = File(appContext.filesDir, "shufang/diagnostics/logs")
        val engine = LogRetentionEngine(rootDir = logsDir, initialPolicy = settings.policy)
        val deviceProvider: () -> DeviceInfo = { DeviceInfo.fromAndroid(appVersion) }
        val errorLogger = CrashAndErrorLogger(
            engine = engine,
            redactor = redactor,
            deviceInfoProvider = deviceProvider
        )
        val interceptor = NetworkLogInterceptor(
            engine = engine,
            redactor = redactor,
            omitLargePayloads = { store.load().omitLargePayloads },
            captureResponseBody = { store.load().captureResponseBody }
        )
        val exporter = LogExporter(
            engine = engine,
            redactor = redactor,
            deviceInfoProvider = deviceProvider,
            appVersion = appVersion
        )
        val exportDir = File(appContext.cacheDir, "shufang-logs")
        val controller = LogCenterController(
            engine = engine,
            redactor = redactor,
            errorLogger = errorLogger,
            networkInterceptor = interceptor,
            exporter = exporter,
            settingsStore = store,
            exportDir = exportDir
        )
        // 安装全局未捕获异常处理器：总开关关闭时只转发原 handler，不写任何磁盘。
        errorLogger.install()
        return controller
    }

    /**
     * 盐值优先复用上游 `filesDir/diagnostics/redaction.salt`（与旧诊断面板哈希一致）；
     * 不存在时用内存随机盐，不主动写盘（遵守「关闭时零磁盘写入」）。
     */
    private fun loadRedactionSalt(appContext: Context): String {
        val saltFile = File(appContext.filesDir, "diagnostics/redaction.salt")
        return try {
            if (saltFile.exists()) saltFile.readText(Charsets.UTF_8).trim().ifEmpty { LogRedactor.DEFAULT_SALT }
            else Uuid.random().toString()
        } catch (e: IOException) {
            Log.w("ShufangLog", "read redaction salt failed", e)
            LogRedactor.DEFAULT_SALT
        }
    }
}
