@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M3 第一枪 —— Apple Books 级书籍详情页重做。
// 本文件只保留 BookDetailsActivity + Hilt ViewModel + 通用时长格式化；全部 UI 位于 BookDetailsScreen.kt，
// 元数据/字数/章节/出版社/简介扫描位于 BookDetailsStats.kt。

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.ActivityDuration
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.repository.BookRepository
import app.shufang.reader.domain.repository.ReadingRepository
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
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@AndroidEntryPoint
class BookDetailsActivity : ComponentActivity() {
    companion object {
        const val EXTRA_BOOK_ID = "bookId"
        fun start(context: Context, bookId: String) =
            context.startActivity(Intent(context, BookDetailsActivity::class.java).putExtra(EXTRA_BOOK_ID, bookId))
    }

    @Inject lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(app.shufang.reader.util.LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val bookId = intent.getStringExtra(EXTRA_BOOK_ID).orEmpty()
        val launchTheme = app.shufang.reader.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val accent by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val font by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val transparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val hdr by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val eInk by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val predictiveBack by dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled)
            val isDark = if (eInk) false else when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            }
            val capability = rememberLiquidGlassCapability(eInk, LocalView.current)
            val resolvedTheme = effectiveAppTheme(appTheme, capability)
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
                BookDetailsScreen(
                    bookId = bookId,
                    onBack = { finishWithPush() },
                    onOpenReader = { id ->
                        startActivity(
                            Intent(this@BookDetailsActivity, app.shufang.reader.MainActivity::class.java)
                                .putExtra(app.shufang.reader.MainActivity.EXTRA_OPEN_BOOK_ID, id)
                        )
                        finish()
                    }
                )
            }
        }
    }
}

data class BookDetailsUiState(
    val book: Book? = null,
    val activeDays: Int = 0,
    val bookmarkCount: Int = 0,
    val noteCount: Int = 0,
    val activityDuration: ActivityDuration = ActivityDuration(),
    val review: String = "",
    val reviewRating: Float = 0f,
    val stats: BookDetailsStats? = null,
    val statsLoading: Boolean = false
)

@HiltViewModel
class BookDetailsViewModel @Inject constructor(
    private val bookRepository: BookRepository,
    private val readingRepository: ReadingRepository,
    private val dataStoreManager: DataStoreManager,
    @ApplicationContext private val appContext: Context
) : androidx.lifecycle.ViewModel() {
    private val _uiState = MutableStateFlow(BookDetailsUiState())
    val uiState = _uiState.asStateFlow()
    private var loadJob: Job? = null
    private var statsJob: Job? = null
    private var statsKey: String? = null

    fun load(bookId: String) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            combine(
                combine(
                    bookRepository.getAllBooks(),
                    readingRepository.getActivityDurationByBookId(bookId),
                    readingRepository.getActiveDaysByBookId(bookId),
                    readingRepository.getBookmarksByBookId(bookId),
                    readingRepository.getNotesByBookId(bookId)
                ) { books, duration, days, bookmarks, notes ->
                    BookDetailsUiState(
                        book = books.firstOrNull { it.id == bookId },
                        activeDays = days,
                        bookmarkCount = bookmarks.size,
                        noteCount = notes.count { !it.isInkStroke },
                        activityDuration = duration
                    )
                },
                dataStoreManager.bookReview(bookId),
                dataStoreManager.bookReviewRating(bookId)
            ) { state, review, rating ->
                state.copy(review = review, reviewRating = rating)
            }.collect { state ->
                _uiState.value = state.copy(
                    stats = if (statsKey != null && statsKey == state.book?.let(::keyFor)) _uiState.value.stats else null,
                    statsLoading = if (statsKey != null && statsKey == state.book?.let(::keyFor)) _uiState.value.statsLoading else false
                )
                requestStats(state.book)
            }
        }
    }

    private fun keyFor(book: Book): String =
        "${book.id}|${book.filePath}|${book.format.name}|${book.remoteFileName.orEmpty()}"

    private fun requestStats(book: Book?) {
        val eligible = book?.takeIf { !it.isCloudOnly && !it.isMissing && it.filePath.isNotBlank() }
        if (eligible == null) {
            statsKey = null
            statsJob?.cancel()
            if (book != null) _uiState.update { it.copy(stats = null, statsLoading = false) }
            return
        }
        val key = keyFor(eligible)
        if (key != statsKey) {
            statsKey = key
            statsJob?.cancel()
            _uiState.update { it.copy(stats = null, statsLoading = true) }
            statsJob = viewModelScope.launch {
                val result = runCatching { BookDetailsStatsScanner.scan(appContext, eligible) }.getOrNull()
                if (statsKey == key) {
                    _uiState.update { it.copy(stats = result, statsLoading = false) }
                }
            }
        }
    }
}

internal fun compactReadingDuration(durationMillis: Long, unitColor: Color): AnnotatedString {
    val totalMinutes = java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(durationMillis)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    val values = when {
        hours > 0 -> listOf(hours to "H", minutes to "M")
        minutes > 0 -> listOf(minutes to "M")
        else -> listOf(java.util.concurrent.TimeUnit.MILLISECONDS.toSeconds(durationMillis) to "S")
    }
    return buildAnnotatedString {
        values.forEachIndexed { index, (value, unit) ->
            if (index > 0) append(' ')
            append(value.toString())
            withStyle(SpanStyle(fontSize = 10.sp, color = unitColor, fontWeight = FontWeight.Medium)) {
                append(unit)
            }
        }
    }
}
