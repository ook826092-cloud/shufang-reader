package app.shufang.reader.ui.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.DEFAULT_APP_ACCENT_HEX
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import app.shufang.reader.util.diagnostics.DiagnosticLogger
import app.shufang.reader.util.diagnostics.DiagnosticSessionManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import app.shufang.reader.ui.animation.finishWithPush

@AndroidEntryPoint
class DiagnosticActivity : ComponentActivity() {
    @Inject lateinit var dataStoreManager: DataStoreManager
    @Inject lateinit var diagnosticSessionManager: DiagnosticSessionManager
    @Inject lateinit var diagnosticLogger: DiagnosticLogger

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(app.shufang.reader.util.LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val launchTheme = app.shufang.reader.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val accent by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val fontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val transparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val hdr by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val predictiveBack by dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled)
            val isDark = when (darkMode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            val resolved = effectiveAppTheme(appTheme, rememberLiquidGlassCapability(view = LocalView.current))
            val eInkMode by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val motion by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle.collectAsState(initial = launchTheme.menuAnimationStyle)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle
                .collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality
                .collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled
                .collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            EBookReaderTheme(
                liquidGlassStyle = liquidGlassStyle,
                liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                reduceTransparencyEnabled = reduceTransparencyEnabled,
                menuAnimationStyle = app.shufang.reader.domain.model.MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                darkTheme = isDark, dynamicColor = resolved == "material3", appTheme = app.shufang.reader.ui.theme.normalizeShufangAppTheme(appTheme),
                appAccentColor = accent, liquidGlassTransparency = transparency,
                appFontSize = appFontSize,
                liquidGlassHdrHighlightEnabled = hdr, globalFontMode = fontMode,
                eInkMode = eInkMode,
                motionPreference = app.shufang.reader.ui.theme.MotionPreference.fromStoredValue(motion),
                shufangBackgroundScene = app.shufang.reader.ui.theme.ShufangBackgroundScene.SECONDARY
            ) {
                app.shufang.reader.ui.components.AppMochiToastHost()
                app.shufang.reader.ui.components.ConfigurableActivityBack(predictiveBackEnabled = predictiveBack, onBack = { finishWithPush() })
                DiagnosticPage(onBack = { finishWithPush() }, diagnosticSessionManager = diagnosticSessionManager, diagnosticLogger = diagnosticLogger)
            }
        }
    }
}
