@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 分类书单页容器：
// 去掉 LiquidGlassDialogHost / Material Surface 外壳，直接以 AppColors.PageBg 承载 BookshelfCategoryBooksRoute。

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
import app.shufang.reader.MainActivity
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.DEFAULT_APP_ACCENT_HEX
import app.shufang.reader.ui.animation.finishWithPush
import app.shufang.reader.ui.components.ConfigurableActivityBack
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.normalizeShufangAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import app.shufang.reader.util.LaunchThemeController
import app.shufang.reader.util.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class BookshelfCategoryBooksActivity : ComponentActivity() {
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
        val target = intent.toCategoryTarget() ?: run {
            finish()
            return
        }
        val launchTheme = LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val appAccentColor by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val globalFontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val liquidGlassTransparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val liquidGlassHdrHighlightEnabled by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val coverReadingProgressEnabled by dataStoreManager.coverReadingProgressEnabled.collectAsState(initial = false)
            val eInkMode by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val predictiveBackEnabled by dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled)
            val isDark = if (eInkMode) false else when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> systemDarkMode
            }
            val capability = rememberLiquidGlassCapability(eInkMode, LocalView.current)
            val effectiveTheme = effectiveAppTheme(appTheme, capability)
            val motion by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle.collectAsState(initial = launchTheme.menuAnimationStyle)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle.collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality.collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled.collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            EBookReaderTheme(
                liquidGlassStyle = liquidGlassStyle,
                liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                reduceTransparencyEnabled = reduceTransparencyEnabled,
                menuAnimationStyle = app.shufang.reader.domain.model.MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                motionPreference = app.shufang.reader.ui.theme.MotionPreference.fromStoredValue(motion),
                darkTheme = isDark,
                dynamicColor = effectiveTheme == "material3",
                appTheme = normalizeShufangAppTheme(appTheme),
                coverReadingProgressEnabled = coverReadingProgressEnabled,
                shufangBackgroundScene = app.shufang.reader.ui.theme.ShufangBackgroundScene.SECONDARY,
                themePageGroup = app.shufang.reader.ui.theme.AppPageGroup.LIBRARY,
                appAccentColor = appAccentColor,
                liquidGlassTransparency = liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = liquidGlassHdrHighlightEnabled && !eInkMode,
                eInkMode = eInkMode,
                appFontSize = appFontSize,
                globalFontMode = globalFontMode
            ) {
                ConfigurableActivityBack(
                    predictiveBackEnabled = predictiveBackEnabled,
                    onBack = { finishWithPush() }
                )
                Box(modifier = Modifier.fillMaxSize().background(AppColors.PageBg)) {
                    BookshelfCategoryBooksRoute(
                        selectedTarget = target,
                        onBack = { finishWithPush() },
                        onOpenBook = { book ->
                            startActivity(
                                Intent(this@BookshelfCategoryBooksActivity, MainActivity::class.java)
                                    .putExtra(MainActivity.EXTRA_OPEN_BOOK_ID, book.id)
                            )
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
        private const val EXTRA_KIND = "bookshelf_category_kind"
        private const val EXTRA_TITLE = "bookshelf_category_title"
        private const val EXTRA_TAG_ID = "bookshelf_category_tag_id"
        private const val EXTRA_FOLDER_ID = "bookshelf_category_folder_id"

        internal fun createIntent(context: Context, target: BookshelfCategoryTarget): Intent {
            val kind = when (target) {
                is BookshelfCategoryTarget.All -> "all"
                is BookshelfCategoryTarget.EpubMobi -> "epub_mobi"
                is BookshelfCategoryTarget.Pdf -> "pdf"
                is BookshelfCategoryTarget.Txt -> "txt"
                is BookshelfCategoryTarget.Markdown -> "markdown"
                is BookshelfCategoryTarget.Comic -> "cbz"
                is BookshelfCategoryTarget.Favorites -> "favorites"
                is BookshelfCategoryTarget.Tag -> "tag"
                is BookshelfCategoryTarget.Folder -> "folder"
            }
            return Intent(context, BookshelfCategoryBooksActivity::class.java)
                .putExtra(EXTRA_KIND, kind)
                .putExtra(EXTRA_TITLE, target.title)
                .apply {
                    if (target is BookshelfCategoryTarget.Tag) putExtra(EXTRA_TAG_ID, target.id)
                    if (target is BookshelfCategoryTarget.Folder) putExtra(EXTRA_FOLDER_ID, target.id)
                }
        }

        private fun Intent.toCategoryTarget(): BookshelfCategoryTarget? {
            val title = getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: return null
            val kind = getStringExtra(EXTRA_KIND)
            val tagId = getStringExtra(EXTRA_TAG_ID)?.takeIf { it.isNotBlank() }
            val folderId = getStringExtra(EXTRA_FOLDER_ID)?.takeIf { it.isNotBlank() }
            return when (kind) {
                "all" -> BookshelfCategoryTarget.All(title)
                "epub_mobi" -> BookshelfCategoryTarget.EpubMobi(title)
                "pdf" -> BookshelfCategoryTarget.Pdf(title)
                "txt" -> BookshelfCategoryTarget.Txt(title)
                "markdown" -> BookshelfCategoryTarget.Markdown(title)
                "cbz" -> BookshelfCategoryTarget.Comic(title)
                "favorites" -> BookshelfCategoryTarget.Favorites(title)
                "tag" -> tagId?.let { BookshelfCategoryTarget.Tag(it, title) }
                "folder" -> folderId?.let { BookshelfCategoryTarget.Folder(it, title) }
                else -> null
            }
        }
    }
}
