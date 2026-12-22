package app.shufang.reader

// Modified by 随身书房 (2026-12-22): 进程启动后在后台执行一次内置纯中文样书播种
// （Issue #43）。
import app.shufang.reader.domain.model.NotePhotos
import app.shufang.reader.util.diagnostics.StartupTrace
import android.app.Application
import android.app.Activity
import android.content.Context
import android.os.Bundle
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.service.FloatingSubtitleOverlayController
import app.shufang.reader.util.LaunchThemeController
import app.shufang.reader.util.LocaleHelper
import app.shufang.reader.widget.WidgetRefreshCoordinator
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import app.shufang.reader.data.sync.WebdavAutoSyncScheduler
import app.shufang.reader.util.diagnostics.DiagnosticLevel
import app.shufang.reader.util.diagnostics.DiagnosticLogger
import app.shufang.reader.util.diagnostics.DiagnosticLoggerRegistry
import app.shufang.reader.util.ErrorHandler
import app.shufang.reader.util.performance.tracePerformance
import app.shufang.reader.shufang.feature.diagnostics.HistoricalExitReasonCollector
import app.shufang.reader.shufang.feature.diagnostics.ShufangLogCenter
import app.shufang.reader.shufang.feature.diagnostics.perf.ShufangPerfMonitor

@HiltAndroidApp
class EBookReaderApp : Application(), Application.ActivityLifecycleCallbacks, Configuration.Provider {

    @Inject
    lateinit var noteDao: dagger.Lazy<app.shufang.reader.data.local.dao.NoteDao>

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var widgetRefreshCoordinator: dagger.Lazy<WidgetRefreshCoordinator>

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    @Inject
    lateinit var floatingSubtitleOverlayController: FloatingSubtitleOverlayController

    @Inject
    lateinit var webdavAutoSyncScheduler: WebdavAutoSyncScheduler

    @Inject
    lateinit var dictionaryRepository: dagger.Lazy<app.shufang.reader.dictionary.DictionaryRepository>

    @Inject
    lateinit var diagnosticLogger: DiagnosticLogger

    @Inject
    lateinit var hiddenLibrarySession: app.shufang.reader.privacy.HiddenLibrarySession

    @Inject
    lateinit var readingJournalRecorder: dagger.Lazy<app.shufang.reader.reading.journal.ReadingJournalRecorder>

    @Inject
    lateinit var editionAccess: dagger.Lazy<app.shufang.reader.edition.PremiumAccess>

    @Inject
    lateinit var bundledBooksInstaller: dagger.Lazy<app.shufang.reader.shufang.feature.bundled.BundledBooksInstaller>

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    private var startedActivityCount = 0
    private val postFirstFrameStarted = AtomicBoolean(false)
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.applyLanguage(base))
    }

    override fun onCreate() {
        super.onCreate()
        installDiagnosticExceptionHandler()
        // 双日志诊断中心：链式挂在既有诊断异常处理器外层（记录后无条件转发，不吞上游处理器）。
        // 必须先于任何网络客户端创建，后续 OkHttpClient 才能在构造时挂上请求日志拦截器。
        val logCenter = ShufangLogCenter.getOrInit(applicationContext, BuildConfig.VERSION_NAME)
        // Native 闪退 / ANR 等进程级退出不走 UncaughtExceptionHandler，冷启动时后台补齐历史退出原因。
        HistoricalExitReasonCollector.collectAsync(applicationContext, logCenter)
        ShufangPerfMonitor.getOrInit(applicationContext, BuildConfig.VERSION_NAME).onApplicationCreated(this)
        tracePerformance("Shufang.start.dictionary") { dictionaryRepository.get().start() }
        ErrorHandler.installDiagnosticLogger(diagnosticLogger)
        DiagnosticLoggerRegistry.logger = diagnosticLogger
        diagnosticLogger.log("app", "process_started", DiagnosticLevel.INFO)
        StartupTrace.event("process_started", mapOf(
            "buildType" to BuildConfig.BUILD_TYPE,
            "version" to BuildConfig.VERSION_NAME,
            "startupTraceEnabled" to BuildConfig.STARTUP_TRACE_ENABLED,
            "diagnosticBuild" to BuildConfig.DIAGNOSTIC_BUILD,
            "debuggable" to ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0)
        ))
        registerActivityLifecycleCallbacks(this)
        tracePerformance("Shufang.start.webdav_scheduler") { webdavAutoSyncScheduler.start() }
        // 首次安装自动把内置两本纯中文原创样书放入书架；
        // 按书 ID 只播种一次，删除后不复活。
        applicationScope.launch(Dispatchers.IO) {
            runCatching { bundledBooksInstaller.get().installMissing() }
                .onFailure { error ->
                    diagnosticLogger.log(
                        category = "app",
                        event = "bundled_books_install_failed",
                        level = DiagnosticLevel.WARN,
                        throwable = error
                    )
                }
                .onSuccess {
                    diagnosticLogger.log("app", "bundled_books_checked", DiagnosticLevel.INFO)
                }
        }
        applicationScope.launch(Dispatchers.IO) {
            val folder = java.io.File(filesDir, NotePhotos.DIR)
            // Keep a grace period for in-flight saves, restores and concurrent readers.
            noteDao.get().observePhotoReferences().distinctUntilChanged().collectLatest { rows ->
                val live = rows.flatMap(NotePhotos::decode).toSet()
                val cutoff = System.currentTimeMillis() - 86_400_000L
                folder.listFiles()?.forEach { file ->
                    if (file.extension == "jpg" && file.lastModified() < cutoff &&
                        file.nameWithoutExtension !in live) file.delete()
                }
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            dataStoreManager.launchThemeSnapshot.collectLatest { snapshot ->
                LaunchThemeController.updateThemeSnapshot(this@EBookReaderApp, snapshot)
                LaunchThemeController.synchronizeLauncherComponents(this@EBookReaderApp)
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            dataStoreManager.startupNavigationSnapshot.distinctUntilChanged().collect { snapshot ->
                LaunchThemeController.updateStartupNavigationSnapshot(this@EBookReaderApp, snapshot)
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            dataStoreManager.welcomeLaunchSnapshot.collectLatest { snapshot ->
                if (BuildConfig.STARTUP_TRACE_ENABLED) StartupTrace.event("persisted_welcome_observed", mapOf("completedInstallTime" to snapshot.completedInstallTime, "splashEnabled" to snapshot.splashEnabled, "languageCompleted" to snapshot.hasCompletedLanguageSetup, "mirrorBefore" to LaunchThemeController.welcomeSnapshot(this@EBookReaderApp).toString(), "mirrorMismatch" to (LaunchThemeController.welcomeSnapshot(this@EBookReaderApp) != snapshot)))
                LaunchThemeController.updateWelcomeSnapshot(
                    context = this@EBookReaderApp,
                    completedInstallTime = snapshot.completedInstallTime,
                    splashEnabled = snapshot.splashEnabled,
                    hasCompletedLanguageSetup = snapshot.hasCompletedLanguageSetup
                )
                LaunchThemeController.synchronizeLauncherComponents(this@EBookReaderApp)
            }
        }
    }

    override fun onActivityStarted(activity: Activity) {
        StartupTrace.activity(activity, "activity_started")
        val wasInBackground = startedActivityCount == 0
        startedActivityCount++
        if (wasInBackground) floatingSubtitleOverlayController.setAppInForeground(true)
        diagnosticLogger.log("app", "activity_started", screen = activity.javaClass.simpleName)
    }

    override fun onActivityStopped(activity: Activity) {
        StartupTrace.activity(activity, "activity_stopped")
        startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
        if (startedActivityCount == 0 && !activity.isChangingConfigurations) {
            // Home, recents, screen off or another app: the hidden library needs the passcode again.
            hiddenLibrarySession.lock()
            floatingSubtitleOverlayController.setAppInForeground(false)
            LaunchThemeController.applyPendingSplashSetting(this)
            webdavAutoSyncScheduler.onAppBackgrounded()
            diagnosticLogger.log("app", "app_backgrounded", screen = activity.javaClass.simpleName)
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        StartupTrace.activity(activity, "activity_created", savedInstanceState != null)
        StartupTrace.observeFirstDraw(activity)
        ShufangPerfMonitor.peek()?.onActivityCreated(activity, savedInstanceState)
    }
    override fun onActivityResumed(activity: Activity) {
        StartupTrace.activity(activity, "activity_resumed")
        ShufangPerfMonitor.peek()?.onActivityResumed(activity)
        if (!postFirstFrameStarted.compareAndSet(false, true)) return
        activity.window.decorView.post {
            activity.window.decorView.post {
                applicationScope.launch {
                    PDFBoxResourceLoader.init(this@EBookReaderApp)
                    widgetRefreshCoordinator.get().start()
                    readingJournalRecorder.get().start()
                    dataStoreManager.hasAcceptedBundledPolicies.first { it }
                    editionAccess.get().start()
                }
            }
        }
    }
    override fun onActivityPaused(activity: Activity) {
        ShufangPerfMonitor.peek()?.onActivityPaused(activity)
        StartupTrace.activity(activity, "activity_paused")
    }
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) { StartupTrace.activity(activity, "activity_destroyed") }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        floatingSubtitleOverlayController.onDisplayConfigurationChanged()
    }

    private fun installDiagnosticExceptionHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            diagnosticLogger.recordCrashSynchronously(throwable, thread.name)
            previous?.uncaughtException(thread, throwable)
        }
    }
}
