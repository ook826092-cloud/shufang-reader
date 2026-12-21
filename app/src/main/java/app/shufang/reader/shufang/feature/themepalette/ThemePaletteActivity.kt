package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— 独立 Activity 宿主。

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.MenuAnimationStyle
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.design.ShufangThemeMode
import app.shufang.reader.ui.animation.finishWithPush
import app.shufang.reader.ui.components.AppMochiToastHost
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.MotionPreference
import app.shufang.reader.ui.theme.ShufangBackgroundScene
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.normalizeShufangAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import app.shufang.reader.util.LaunchThemeController
import app.shufang.reader.util.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * 自定义主题调色器宿主（Issue #45 极简版）。
 *
 * 由 [ThemePaletteLauncher.createIntent] 启动；沿用工具箱页同一套 `ShufangTheme` +
 * `EBookReaderTheme` 双桥接，保证纯白 / 冷灰 / OLED 纯黑与全 App 一致。
 */
@AndroidEntryPoint
class ThemePaletteActivity : ComponentActivity() {

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    private val repository: ThemePaletteRepository by lazy {
        createThemePaletteRepository(applicationContext)
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val initialPaletteId = intent?.getStringExtra(ThemePaletteLauncher.EXTRA_PALETTE_ID)
        val launchTheme = LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val accent by dataStoreManager.appAccentColor
                .collectAsState(initial = launchTheme.appAccentColor)
            val fontMode by dataStoreManager.globalFontMode
                .collectAsState(initial = launchTheme.globalFontMode)
            val transparency by dataStoreManager.liquidGlassTransparency
                .collectAsState(initial = launchTheme.liquidGlassTransparency)
            val hdr by dataStoreManager.liquidGlassHdrHighlightEnabled
                .collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val isDark = when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            val resolved = effectiveAppTheme(appTheme, rememberLiquidGlassCapability(view = LocalView.current))
            val eInkMode by dataStoreManager.eInkModeEnabled
                .collectAsState(initial = launchTheme.eInkModeEnabled)
            val motion by dataStoreManager.motionPreference
                .collectAsState(initial = launchTheme.motionPreference)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle
                .collectAsState(initial = launchTheme.menuAnimationStyle)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle
                .collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality
                .collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled
                .collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            val shufangMode = if (isDark) ShufangThemeMode.OLED_BLACK else ShufangThemeMode.COOL_GRAY
            ShufangTheme(mode = shufangMode) {
                EBookReaderTheme(
                    liquidGlassStyle = liquidGlassStyle,
                    liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                    reduceTransparencyEnabled = reduceTransparencyEnabled,
                    menuAnimationStyle = MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                    darkTheme = isDark,
                    dynamicColor = resolved == "material3",
                    appTheme = normalizeShufangAppTheme(appTheme),
                    appAccentColor = accent,
                    liquidGlassTransparency = transparency,
                    liquidGlassHdrHighlightEnabled = hdr,
                    globalFontMode = fontMode,
                    eInkMode = eInkMode,
                    motionPreference = MotionPreference.fromStoredValue(motion),
                    shufangBackgroundScene = ShufangBackgroundScene.SECONDARY
                ) {
                    AppMochiToastHost()
                    ThemePaletteScreen(
                        repository = repository,
                        initialPaletteId = initialPaletteId,
                        onFinish = { finishWithPush() }
                    )
                }
            }
        }
    }
}
