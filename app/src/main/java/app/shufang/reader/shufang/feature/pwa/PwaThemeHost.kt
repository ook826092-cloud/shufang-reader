@file:Suppress("MagicNumber", "FunctionNaming", "LongMethod", "NestedBlockDepth")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— 网页迷你应用 / Markdown 图文包页面共享主题桥接。

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.MenuAnimationStyle
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.design.ShufangThemeMode
import app.shufang.reader.ui.components.AppMochiToastHost
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.MotionPreference
import app.shufang.reader.ui.theme.ShufangBackgroundScene
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.normalizeShufangAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import app.shufang.reader.util.LaunchThemeSnapshot

/**
 * 与 MarkdownEditorActivity / ToolboxActivity 相同的 `ShufangTheme` + `EBookReaderTheme` 双桥接，
 * 保证冷白 / 冷灰 / OLED 纯黑与全 App 一致；[content] 收到解析后的 isDark。
 */
@Composable
internal fun PwaThemeHost(
    dataStoreManager: DataStoreManager,
    launchTheme: LaunchThemeSnapshot,
    modifier: Modifier = Modifier,
    content: @Composable (isDark: Boolean) -> Unit
) {
    val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
    val accent by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
    val fontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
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
    val eInkMode by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
    val motion by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
    val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle
        .collectAsState(initial = launchTheme.menuAnimationStyle)
    val liquidGlassStyle by dataStoreManager.liquidGlassStyle.collectAsState(initial = launchTheme.liquidGlassStyle)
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
            Box(modifier = modifier.fillMaxSize()) {
                content(isDark)
                AppMochiToastHost()
            }
        }
    }
}
