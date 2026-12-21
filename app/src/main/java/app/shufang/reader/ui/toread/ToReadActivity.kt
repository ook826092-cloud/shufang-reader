@file:Suppress(
    "FunctionNaming",
    "TooManyFunctions",
    "LongMethod",
    "LongParameterList",
    "MagicNumber",
    "MaxLineLength",
    "UnusedParameter"
)

package app.shufang.reader.ui.toread

// Created by 随身书房 (2026-12-22): M3 接线 —— 待读清单真实只读页入口。
// 主页顶栏 44dp 书单按钮（rememberToReadHomeAction）1 击直达「待读清单」；
// 页面只读展示 wantToReadAt 已落库的书，点书 1 击进阅读，行尾可移出待读。

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import app.shufang.reader.MainActivity
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.ui.animation.finishWithPush
import app.shufang.reader.ui.components.AppMochiToastHost
import app.shufang.reader.ui.components.ConfigurableActivityBack
import app.shufang.reader.ui.theme.AppPageGroup
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.MotionPreference
import app.shufang.reader.ui.theme.ShufangBackgroundScene
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.normalizeShufangAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class ToReadActivity : ComponentActivity() {
    companion object {
        fun start(context: Context) =
            context.startActivity(Intent(context, ToReadActivity::class.java))
    }

    @Inject lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: Context) {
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
            val font by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val transparency by dataStoreManager.liquidGlassTransparency
                .collectAsState(initial = launchTheme.liquidGlassTransparency)
            val hdr by dataStoreManager.liquidGlassHdrHighlightEnabled
                .collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val eInk by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val predictiveBack by dataStoreManager.predictiveBackEnabled
                .collectAsState(initial = launchTheme.predictiveBackEnabled)
            val isDark = if (eInk) false else when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
            }
            val capability = rememberLiquidGlassCapability(eInk, LocalView.current)
            val resolvedTheme = effectiveAppTheme(appTheme, capability)
            val motion by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle
                .collectAsState(initial = launchTheme.menuAnimationStyle)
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
                menuAnimationStyle = app.shufang.reader.domain.model.MenuAnimationStyle
                    .fromStoredValue(menuAnimationStyleValue),
                motionPreference = MotionPreference.fromStoredValue(motion),
                darkTheme = isDark,
                dynamicColor = resolvedTheme == "material3",
                appTheme = normalizeShufangAppTheme(appTheme),
                shufangBackgroundScene = ShufangBackgroundScene.SECONDARY,
                themePageGroup = AppPageGroup.LIBRARY,
                appAccentColor = accent,
                liquidGlassTransparency = transparency,
                liquidGlassHdrHighlightEnabled = hdr && !eInk,
                eInkMode = eInk,
                appFontSize = appFontSize,
                globalFontMode = font
            ) {
                AppMochiToastHost()
                ConfigurableActivityBack(predictiveBackEnabled = predictiveBack, onBack = { finishWithPush() })
                ToReadScreen(
                    onBack = { finishWithPush() },
                    onOpenBook = { bookId ->
                        startActivity(
                            Intent(this@ToReadActivity, MainActivity::class.java)
                                .putExtra(MainActivity.EXTRA_OPEN_BOOK_ID, bookId)
                        )
                        finish()
                    }
                )
            }
        }
    }
}
