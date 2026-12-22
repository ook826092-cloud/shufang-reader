package app.shufang.reader.ui.welcome

import app.shufang.reader.util.diagnostics.StartupTrace
import android.content.Context
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.util.LaunchThemeController
import app.shufang.reader.util.WelcomeLaunchSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Resolves the synchronous state needed before any welcome UI is allowed to draw. */
internal fun resolveWelcomeLaunchSnapshot(
    context: Context,
    dataStoreManager: DataStoreManager,
    installState: WelcomeInstallState = context.readWelcomeInstallState()
): WelcomeLaunchSnapshot {
    // Check completeness before reading: the background mirror may be hydrated concurrently.
    val cached = if (LaunchThemeController.hasWelcomeSnapshot(context)) {
        LaunchThemeController.welcomeSnapshot(context)
    } else {
        null
    }
    val resolvedInstallMarker = LaunchThemeController.welcomeResolvedInstallMarker(context)
    StartupTrace.event(
        "welcome_resolve",
        mapOf(
            "cacheComplete" to (cached != null),
            "cached" to cached?.toString(),
            "firstInstallTime" to installState.firstInstallTime,
            "installMarker" to installState.installMarker,
            "resolvedInstallMarker" to resolvedInstallMarker
        )
    )
    return resolveWelcomeLaunchSnapshot(installState, cached, resolvedInstallMarker) {
        runBlocking { dataStoreManager.welcomeLaunchSnapshot.first() }.also { hydrated ->
            StartupTrace.event("welcome_persisted_read", mapOf("snapshot" to hydrated.toString()))
            LaunchThemeController.updateWelcomeSnapshot(
                context = context,
                completedInstallTime = hydrated.completedInstallTime,
                splashEnabled = hydrated.splashEnabled,
                hasCompletedLanguageSetup = hydrated.hasCompletedLanguageSetup
            )
            // Upgrade compatibility: remember that this install marker was already verified so
            // later cold starts do not runBlocking on DataStore again just because the package
            // was updated once.
            LaunchThemeController.updateWelcomeResolvedInstallMarker(context, installState.installMarker)
        }
    }.also { resolved ->
        val fastPath = cached != null && installState.installMarker > 0L &&
            (cached.completedInstallTime == installState.installMarker ||
                resolvedInstallMarker == installState.installMarker)
        val destination = if (installState.shouldShowWelcome(resolved.completedInstallTime)) {
            "WelcomeActivity"
        } else {
            "MainActivity"
        }
        StartupTrace.event(
            "welcome_route_decision",
            mapOf(
                "source" to if (fastPath) "cache" else "datastore",
                "snapshot" to resolved.toString(),
                "destination" to destination
            )
        )
    }
}

/** A mirror may skip welcome, but must never authorize showing it without checking DataStore. */
internal fun resolveWelcomeLaunchSnapshot(
    installState: WelcomeInstallState,
    cached: WelcomeLaunchSnapshot?,
    readPersisted: () -> WelcomeLaunchSnapshot
): WelcomeLaunchSnapshot = resolveWelcomeLaunchSnapshot(installState, cached, 0L, readPersisted)

/**
 * [resolvedInstallMarker] is the lightweight SharedPreferences marker of the install marker for
 * which the mirror was last verified. It keeps upgraded installs on the fast path after one check.
 */
internal fun resolveWelcomeLaunchSnapshot(
    installState: WelcomeInstallState,
    cached: WelcomeLaunchSnapshot?,
    resolvedInstallMarker: Long,
    readPersisted: () -> WelcomeLaunchSnapshot
): WelcomeLaunchSnapshot {
    // Modified by 随身书房 (2026-12-20): 仅当镜像已对应当前安装标记时才走快速通道；
    // 版本升级（isUpdate）不再弹更新欢迎页，但仍读取一次持久化快照以刷新启动页等设置。
    val marker = installState.installMarker
    val usableCached = cached?.takeIf { snapshot ->
        marker > 0L && (snapshot.completedInstallTime == marker || resolvedInstallMarker == marker)
    }
    // Includes old installations without a mirror and stale mirrors after process death.
    // Resolve before creating any welcome content; don't render welcome as a loading state.
    return usableCached ?: readPersisted()
}
