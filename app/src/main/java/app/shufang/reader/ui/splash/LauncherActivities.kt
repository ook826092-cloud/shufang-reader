package app.shufang.reader.ui.splash

import app.shufang.reader.util.diagnostics.StartupTrace
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.ui.welcome.readWelcomeInstallState
import app.shufang.reader.ui.welcome.resolveWelcomeLaunchSnapshot
import app.shufang.reader.ui.welcome.WelcomeActivity
import app.shufang.reader.util.LaunchThemeController
import app.shufang.reader.util.performance.tracePerformance

abstract class BaseLauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StartupTrace.activity(this, "launcher_entry", savedInstanceState != null)
        val destination = tracePerformance("Shufang.start.launcher_route") { createDestinationIntent() }
        StartupTrace.event("launcher_destination", StartupTrace.intentFields(destination))
        startActivity(destination)
        finish()
        overridePendingTransition(0, 0)
    }

    protected abstract fun createDestinationIntent(): Intent
}

class SplashLaunchActivity : BaseLauncherActivity() {
    override fun createDestinationIntent(): Intent = welcomeOrMainIntent()
}

class DirectLaunchActivity : BaseLauncherActivity() {
    override fun createDestinationIntent(): Intent = welcomeOrMainIntent()
}

/**
 * Resolve the launcher route before any welcome Activity can draw a frame.
 *
 * Some launchers cache the previously enabled alias for a while after the splash setting is
 * changed. Both aliases therefore need the same guard; checking only the direct alias still
 * lets a stale splash alias show the welcome screen for one frame on affected devices.
 */
private fun Activity.welcomeOrMainIntent(): Intent {
    val installState = readWelcomeInstallState()
    val welcomeLaunch = resolveWelcomeLaunchSnapshot(
        context = this,
        dataStoreManager = DataStoreManager(applicationContext),
        installState = installState
    )
    val shouldShowWelcome = installState.shouldShowWelcome(welcomeLaunch.completedInstallTime)
    return if (shouldShowWelcome) {
        Intent(this, WelcomeActivity::class.java)
    } else {
        // Use the persisted preference rather than the alias that happened to be cached by the
        // launcher. This also prevents a stale splash alias from re-enabling the Compose splash.
        LaunchThemeController.mainIntent(this, welcomeLaunch.splashEnabled)
    }
}
