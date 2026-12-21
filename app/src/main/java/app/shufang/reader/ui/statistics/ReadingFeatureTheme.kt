package app.shufang.reader.ui.statistics

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.AppUiIconStyle
import app.shufang.reader.domain.model.MenuAnimationStyle
import app.shufang.reader.ui.theme.*
import app.shufang.reader.util.LaunchThemeController

@Composable internal fun ReadingFeatureTheme(manager: DataStoreManager, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val initial = remember { LaunchThemeController.themeSnapshot(context) }
    val theme by manager.launchThemeSnapshot.collectAsState(initial = initial)
    val appUiIconStyle by manager.appUiIconStyle.collectAsState(initial = AppUiIconStyle.DEFAULT.storedValue)
    val dark = when (theme.darkMode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    EBookReaderTheme(
        liquidGlassSamplingQuality = theme.liquidGlassSamplingQuality,
        liquidGlassStyle = theme.liquidGlassStyle, reduceTransparencyEnabled = theme.reduceTransparencyEnabled,
        darkTheme = dark, dynamicColor = theme.appTheme == "material3", appTheme = app.shufang.reader.ui.theme.normalizeShufangAppTheme(theme.appTheme),
        appUiIconStyle = AppUiIconStyle.fromStoredValue(appUiIconStyle),
        appAccentColor = theme.appAccentColor, appFontSize = theme.appFontSize, globalFontMode = theme.globalFontMode,
        liquidGlassTransparency = theme.liquidGlassTransparency, liquidGlassHdrHighlightEnabled = theme.liquidGlassHdrHighlightEnabled,
        eInkMode = theme.eInkModeEnabled, motionPreference = MotionPreference.fromStoredValue(theme.motionPreference),
        menuAnimationStyle = MenuAnimationStyle.fromStoredValue(theme.menuAnimationStyle), shufangBackgroundScene = ShufangBackgroundScene.SECONDARY,
        content = content
    )
}
