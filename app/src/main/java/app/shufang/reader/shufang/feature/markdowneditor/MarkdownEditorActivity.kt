package app.shufang.reader.shufang.feature.markdowneditor

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.net.toUri
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.shufang.design.ShufangThemeMode
import app.shufang.reader.ui.animation.finishWithPush
import app.shufang.reader.ui.components.AppMochiToastHost
import app.shufang.reader.ui.home.BookImportPipeline
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID
import javax.inject.Inject

/** 原生 Markdown 编辑器页面宿主：编辑 / 只读预览切换、SAF 打开保存、自动草稿与导出。 */
@AndroidEntryPoint
class MarkdownEditorActivity : ComponentActivity() {

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    @Inject
    lateinit var bookImportPipeline: BookImportPipeline

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(app.shufang.reader.util.LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val initialUri = intent.getStringExtra(MarkdownEditorLauncher.EXTRA_DOCUMENT_URI)
            ?.toUri()
        val initialText = intent.getStringExtra(MarkdownEditorLauncher.EXTRA_INITIAL_TEXT)
        val initialTitle = intent.getStringExtra(MarkdownEditorLauncher.EXTRA_TITLE)
        val initialDraftKey = intent.getStringExtra(MarkdownEditorLauncher.EXTRA_DRAFT_KEY)
            ?: if (initialUri != null) "uri:$initialUri" else "new:${UUID.randomUUID()}"
        val returnResult = intent.getBooleanExtra(MarkdownEditorLauncher.EXTRA_RETURN_RESULT, false)
        val addToLibrary = intent.getBooleanExtra(MarkdownEditorLauncher.EXTRA_ADD_TO_LIBRARY, false)

        val launchTheme = app.shufang.reader.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val accent by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val fontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val transparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val hdr by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val isDark = when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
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
            val shufangMode = if (isDark) ShufangThemeMode.OLED_BLACK else ShufangThemeMode.COOL_GRAY
            ShufangTheme(mode = shufangMode) {
                EBookReaderTheme(
                    liquidGlassStyle = liquidGlassStyle,
                    liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                    reduceTransparencyEnabled = reduceTransparencyEnabled,
                    menuAnimationStyle = app.shufang.reader.domain.model.MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                    darkTheme = isDark,
                    dynamicColor = resolved == "material3",
                    appTheme = app.shufang.reader.ui.theme.normalizeShufangAppTheme(appTheme),
                    appAccentColor = accent,
                    liquidGlassTransparency = transparency,
                    liquidGlassHdrHighlightEnabled = hdr,
                    globalFontMode = fontMode,
                    eInkMode = eInkMode,
                    motionPreference = app.shufang.reader.ui.theme.MotionPreference.fromStoredValue(motion),
                    shufangBackgroundScene = app.shufang.reader.ui.theme.ShufangBackgroundScene.SECONDARY
                ) {
                    AppMochiToastHost()
                    MarkdownEditorScreen(
                        initialUri = initialUri,
                        initialText = initialText,
                        initialTitle = initialTitle,
                        initialDraftKey = initialDraftKey,
                        returnResult = returnResult,
                        isDark = isDark,
                        onFinish = { finishWithPush() },
                        onResult = { text, uri ->
                            setResult(
                                RESULT_OK,
                                Intent().apply {
                                    putExtra(MarkdownEditorLauncher.EXTRA_RESULT_TEXT, text)
                                    uri?.let { putExtra(MarkdownEditorLauncher.EXTRA_RESULT_URI, it.toString()) }
                                }
                            )
                        },
                        addToLibrary = addToLibrary,
                        onAddSavedDocument = { uri, title ->
                            val savedName = MarkdownDocumentIo.displayName(this@MarkdownEditorActivity, uri)
                                ?: MarkdownFileNames.suggestedFileName(title)
                            val result = bookImportPipeline.import(
                                context = this@MarkdownEditorActivity,
                                documents = listOf(
                                    BookImportPipeline.Document(
                                        uri = uri,
                                        name = savedName,
                                        persistSourceUri = false,
                                        titleOverride = title.takeIf { it.isNotBlank() }
                                    )
                                ),
                                copyIntoApp = true,
                                targetFolderId = null,
                                groupByAuthorizedSource = false
                            )
                            val status = result.outcomes.firstOrNull()?.status
                            status == BookImportPipeline.Status.IMPORTED ||
                                status == BookImportPipeline.Status.DUPLICATE
                        }
                    )
                }
            }
        }
    }
}
