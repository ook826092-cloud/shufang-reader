@file:Suppress("FunctionNaming", "MagicNumber")

package app.shufang.reader.ui.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.DEFAULT_APP_ACCENT_HEX
import app.shufang.reader.ui.components.ConfigurableActivityBack
import app.shufang.reader.ui.settings.DetailPage
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.util.LaunchThemeController
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import app.shufang.reader.ui.animation.finishWithPush

@AndroidEntryPoint
class TxtTocRuleHelpActivity : ComponentActivity() {
    @Inject
    lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(app.shufang.reader.util.LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val launchTheme = LaunchThemeController.themeSnapshot(this)

        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val appAccentColor by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val globalFontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val liquidGlassTransparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val liquidGlassHdrHighlightEnabled by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val isDark = when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            val capability = rememberLiquidGlassCapability(view = LocalView.current)
            val resolvedTheme = effectiveAppTheme(appTheme, capability)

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
                motionPreference = app.shufang.reader.ui.theme.MotionPreference.fromStoredValue(motion),
                eInkMode = eInkMode,
                darkTheme = isDark,
                dynamicColor = resolvedTheme == "material3",
                appTheme = app.shufang.reader.ui.theme.normalizeShufangAppTheme(appTheme),
                shufangBackgroundScene = app.shufang.reader.ui.theme.ShufangBackgroundScene.SECONDARY,
                appAccentColor = appAccentColor.ifBlank { DEFAULT_APP_ACCENT_HEX },
                liquidGlassTransparency = liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = liquidGlassHdrHighlightEnabled,
                appFontSize = appFontSize,
                globalFontMode = globalFontMode
            ) {
                ConfigurableActivityBack(
                    predictiveBackEnabled = dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled).value,
                    onBack = { finishWithPush() }
                )
                Box(Modifier.fillMaxSize().background(AppColors.PageBg)) {
                    DetailPage(
                        title = stringResource(R.string.txt_toc_rule_help),
                        onBack = { finishWithPush() }
                    ) {
                        TxtTocRuleHelpContent()
                    }
                }
            }
        }
    }
}

@Composable
private fun TxtTocRuleHelpContent() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        HelpSection(
            title = stringResource(R.string.txt_toc_help_intro_title),
            body = stringResource(R.string.txt_toc_help_intro_body)
        )
        HelpSection(
            title = stringResource(R.string.txt_toc_help_step_one_title),
            body = stringResource(R.string.txt_toc_help_step_one_body)
        )
        HelpSection(
            title = stringResource(R.string.txt_toc_help_step_two_title),
            body = stringResource(R.string.txt_toc_help_step_two_body)
        )
        HelpSection(
            title = stringResource(R.string.txt_toc_help_step_three_title),
            body = stringResource(R.string.txt_toc_help_step_three_body)
        )
        HelpSection(
            title = stringResource(R.string.txt_toc_help_custom_title),
            body = stringResource(R.string.txt_toc_help_custom_body)
        )
        HelpSection(
            title = stringResource(R.string.txt_toc_help_template_title),
            body = stringResource(R.string.txt_toc_help_template_body)
        )
        HelpSection(
            title = stringResource(R.string.txt_toc_help_notes_title),
            body = stringResource(R.string.txt_toc_help_notes_body)
        )
        HelpSection(
            title = stringResource(R.string.txt_toc_help_compat_title),
            body = stringResource(R.string.txt_toc_help_compat_body)
        )
    }
}

@Composable
private fun HelpSection(title: String, body: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(
            text = title,
            color = AppColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = body,
            color = AppColors.TextSecondary,
            fontSize = AppType.BodySmall,
            lineHeight = 22.sp
        )
    }
}
