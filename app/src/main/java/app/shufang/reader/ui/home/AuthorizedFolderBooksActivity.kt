package app.shufang.reader.ui.home

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.MotionPreference
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import app.shufang.reader.util.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import app.shufang.reader.ui.animation.finishWithPush

/**
 * 授权文件夹书籍页 —— 独立 Activity。
 *
 * 页面进出使用 Android 系统转场。
 * 迁移为 mochi-compose 页面壳后，不再需要窗口级 LiquidGlass 菜单/弹窗宿主：
 * 排序菜单走 AppDropdownMenu（MochiPopoverBox），列表与底部操作条走纯冷灰画布 + 分组白卡。
 */
@AndroidEntryPoint
class AuthorizedFolderBooksActivity : ComponentActivity() {
    private var systemDarkMode by mutableStateOf(false)

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        systemDarkMode = resources.configuration.isNightModeEnabled()

        val launchTheme = app.shufang.reader.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val appAccentColor by dataStoreManager.appAccentColor
                .collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val globalFontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val liquidGlassTransparency by dataStoreManager.liquidGlassTransparency
                .collectAsState(initial = launchTheme.liquidGlassTransparency)
            val liquidGlassHdrHighlightEnabled by dataStoreManager.liquidGlassHdrHighlightEnabled
                .collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val cardOutlinesEnabled by dataStoreManager.cardOutlinesEnabled
                .collectAsState(initial = launchTheme.cardOutlinesEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val coverReadingProgressEnabled by dataStoreManager.coverReadingProgressEnabled.collectAsState(initial = false)
            val motionPreferenceValue by dataStoreManager.motionPreference
                .collectAsState(initial = launchTheme.motionPreference)
            val predictiveBackEnabled by dataStoreManager.predictiveBackEnabled
                .collectAsState(initial = launchTheme.predictiveBackEnabled)
            val eInkMode by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val isDark = if (eInkMode) {
                false
            } else {
                when (darkMode) {
                    "dark" -> true
                    "light" -> false
                    else -> systemDarkMode
                }
            }
            val capability = rememberLiquidGlassCapability(eInkMode, LocalView.current)
            val effectiveTheme = effectiveAppTheme(appTheme, capability)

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
                darkTheme = isDark,
                dynamicColor = effectiveTheme == "material3",
                appTheme = app.shufang.reader.ui.theme.normalizeShufangAppTheme(appTheme),
                shufangBackgroundScene = app.shufang.reader.ui.theme.ShufangBackgroundScene.SECONDARY,
                appAccentColor = appAccentColor,
                liquidGlassTransparency = liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = liquidGlassHdrHighlightEnabled && !eInkMode,
                cardOutlinesEnabled = cardOutlinesEnabled,
                coverReadingProgressEnabled = coverReadingProgressEnabled,
                eInkMode = eInkMode,
                appFontSize = appFontSize,
                globalFontMode = globalFontMode,
                motionPreference = MotionPreference.fromStoredValue(motionPreferenceValue)
            ) {
                app.shufang.reader.ui.components.AppMochiToastHost()
                // 旧 LiquidGlass 菜单/弹窗宿主退场：本页排序菜单与弹窗全部走 mochi-compose 自有浮层。
                Box(modifier = Modifier.fillMaxSize().background(AppColors.PageBg)) {
                    AuthorizedFolderBooksRoute(
                        predictiveBackEnabled = predictiveBackEnabled && !eInkMode,
                        onExit = { finishWithPush() },
                        onConfirmSelection = { uris ->
                            setResult(
                                RESULT_OK,
                                Intent().putStringArrayListExtra(
                                    EXTRA_SELECTED_URIS,
                                    ArrayList(uris)
                                )
                            )
                            finish()
                        }
                    )
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        systemDarkMode = newConfig.isNightModeEnabled()
    }

    private fun Configuration.isNightModeEnabled(): Boolean =
        (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    companion object {
        private const val EXTRA_SELECTED_URIS = "authorized_folder_books_selected_uris"

        fun createIntent(context: Context): Intent =
            Intent(context, AuthorizedFolderBooksActivity::class.java)

        /** Book URIs the user confirmed; empty when the page was closed without selecting. */
        fun selectedUrisFrom(data: Intent?): Set<String> =
            data?.getStringArrayListExtra(EXTRA_SELECTED_URIS)?.toSet().orEmpty()
    }
}
