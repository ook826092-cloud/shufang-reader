@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 书评编辑页：
// 纯白 16dp 分组卡、系统无衬线字体（去掉楷体）、44dp 圆钮、MochiDialog 未保存确认；去掉 LiquidGlass 与封面背景色晕染。

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.ui.animation.ShufangMotion
import app.shufang.reader.ui.animation.VisualMotion
import app.shufang.reader.ui.animation.finishWithPush
import app.shufang.reader.ui.components.AppMochiToastHost
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.ConfigurableActivityBack
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.ui.theme.MotionPreference
import app.shufang.reader.ui.theme.effectiveAppTheme
import app.shufang.reader.ui.theme.normalizeShufangAppTheme
import app.shufang.reader.ui.theme.rememberLiquidGlassCapability
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import javax.inject.Inject
import kotlin.math.ceil
import kotlin.math.roundToInt

@AndroidEntryPoint
class BookReviewActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_BOOK_ID = "bookId"
        private const val EXTRA_BOOK_TITLE = "bookTitle"
        private const val EXTRA_BOOK_AUTHOR = "bookAuthor"
        private const val EXTRA_BOOK_COVER = "bookCover"

        fun start(context: Context, bookId: String, title: String, author: String, coverPath: String?) {
            context.startActivity(
                Intent(context, BookReviewActivity::class.java)
                    .putExtra(EXTRA_BOOK_ID, bookId)
                    .putExtra(EXTRA_BOOK_TITLE, title)
                    .putExtra(EXTRA_BOOK_AUTHOR, author)
                    .putExtra(EXTRA_BOOK_COVER, coverPath)
            )
        }
    }

    @Inject lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(app.shufang.reader.util.LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val bookId = intent.getStringExtra(EXTRA_BOOK_ID).orEmpty()
        val title = intent.getStringExtra(EXTRA_BOOK_TITLE).orEmpty()
        val author = intent.getStringExtra(EXTRA_BOOK_AUTHOR).orEmpty()
        val coverPath = intent.getStringExtra(EXTRA_BOOK_COVER)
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
            val motion by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val animationStyle by dataStoreManager.menuAnimationStyle.collectAsState(initial = launchTheme.menuAnimationStyle)
            val isDark = if (eInk) false else when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            }
            val capability = rememberLiquidGlassCapability(eInk, LocalView.current)
            val resolvedTheme = effectiveAppTheme(appTheme, capability)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle.collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality.collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled.collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            EBookReaderTheme(
                liquidGlassStyle = liquidGlassStyle,
                liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                reduceTransparencyEnabled = reduceTransparencyEnabled,
                menuAnimationStyle = app.shufang.reader.domain.model.MenuAnimationStyle.fromStoredValue(animationStyle),
                motionPreference = MotionPreference.fromStoredValue(motion),
                darkTheme = isDark,
                dynamicColor = resolvedTheme == "material3",
                appTheme = normalizeShufangAppTheme(appTheme),
                shufangBackgroundScene = app.shufang.reader.ui.theme.ShufangBackgroundScene.HOME,
                themePageGroup = app.shufang.reader.ui.theme.AppPageGroup.LIBRARY,
                appAccentColor = accent,
                liquidGlassTransparency = transparency,
                liquidGlassHdrHighlightEnabled = hdr && !eInk,
                eInkMode = eInk,
                appFontSize = appFontSize,
                globalFontMode = font
            ) {
                AppMochiToastHost()
                ConfigurableActivityBack(predictiveBackEnabled = predictiveBack, onBack = { finishWithPush() })
                Box(Modifier.fillMaxSize().background(AppColors.PageBg)) {
                    BookReviewScreen(
                        bookId = bookId,
                        bookTitle = title,
                        bookAuthor = author,
                        coverPath = coverPath,
                        dataStoreManager = dataStoreManager,
                        onBack = { finishWithPush() }
                    )
                }
            }
        }
    }
}

@Composable
private fun BookReviewScreen(
    bookId: String,
    bookTitle: String,
    bookAuthor: String,
    coverPath: String?,
    dataStoreManager: DataStoreManager,
    onBack: () -> Unit
) {
    val storedReview by dataStoreManager.bookReview(bookId).collectAsState(initial = "")
    val storedRating by dataStoreManager.bookReviewRating(bookId).collectAsState(initial = 0f)
    var review by remember(bookId, storedReview) { mutableStateOf(storedReview) }
    var rating by remember(bookId, storedRating) { mutableStateOf(storedRating) }
    val dirty = review.ifBlank { "" } != storedReview || rating != storedRating
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val focusManager = LocalFocusManager.current
    val (actionColor, _) = reviewActionColors()
    var confirmDiscard by remember { mutableStateOf(false) }
    val guardedBack: () -> Unit = { if (dirty) confirmDiscard = true else onBack() }
    BackHandler(enabled = dirty) { confirmDiscard = true }
    val save: () -> Unit = {
        focusManager.clearFocus()
        scope.launch {
            dataStoreManager.saveBookReview(bookId, review, rating)
            AppToastBus.show(resources.getString(R.string.book_review_saved))
        }
    }
    if (confirmDiscard) {
        MochiDialog(
            visible = true,
            onDismissRequest = { confirmDiscard = false },
            title = stringResource(R.string.book_review_unsaved_title),
            actions = persistentListOf(
                MochiDialogAction(
                    label = stringResource(R.string.book_review_save),
                    role = MochiDialogActionRole.Primary,
                    onClick = {
                        confirmDiscard = false
                        focusManager.clearFocus()
                        scope.launch {
                            dataStoreManager.saveBookReview(bookId, review, rating)
                            AppToastBus.show(resources.getString(R.string.book_review_saved))
                            onBack()
                        }
                    }
                ),
                MochiDialogAction(
                    label = stringResource(R.string.book_review_discard),
                    role = MochiDialogActionRole.Destructive,
                    onClick = {
                        confirmDiscard = false
                        onBack()
                    }
                ),
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                    onClick = { confirmDiscard = false }
                )
            )
        ) {
            Text(
                text = stringResource(R.string.book_review_unsaved_message),
                color = AppColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        }
    }

    Column(Modifier.fillMaxSize().background(AppColors.PageBg).imePadding()) {
        ShelfPageHeader(
            title = stringResource(R.string.book_review),
            onBack = guardedBack,
            actions = {
                ShelfTextButton(
                    text = stringResource(R.string.book_review_save),
                    onClick = save,
                    enabled = dirty,
                    color = if (dirty) actionColor else AppColors.TextSecondary
                )
            }
        )
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val editorHeight = (maxHeight * 0.65f).coerceIn(160.dp, 480.dp)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp)
            ) {
                BookReviewHero(
                    title = bookTitle,
                    author = bookAuthor,
                    coverPath = coverPath,
                    rating = rating,
                    onRatingChange = { rating = it }
                )
                Spacer(Modifier.height(14.dp))
                ReviewEditor(
                    review = review,
                    onReviewChange = { review = it.take(BOOK_REVIEW_MAX_LENGTH) },
                    editorHeight = editorHeight
                )
            }
        }
    }
}

@Composable
private fun BookReviewHero(
    title: String,
    author: String,
    coverPath: String?,
    rating: Float,
    onRatingChange: (Float) -> Unit
) {
    val shape = AppRoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardBg, shape)
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ReviewCover(title, coverPath)
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            color = AppColors.TextPrimary,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (author.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = author,
                color = AppColors.TextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(12.dp))
        ReviewRatingBar(rating = rating, onRatingChange = onRatingChange)
        ReviewScoreLine(rating = rating)
    }
}

@Composable
private fun ReviewCover(title: String, coverPath: String?) {
    val shape = AppRoundedCornerShape(4.dp)
    Box(
        Modifier
            .size(104.dp, 148.dp)
            .clip(shape)
            .background(AppColors.BgGray, shape),
        contentAlignment = Alignment.Center
    ) {
        if (coverPath != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(coverPath).crossfade(true).build(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                text = title,
                modifier = Modifier.padding(10.dp).clearAndSetSemantics {},
                color = AppColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReviewScoreLine(rating: Float) {
    val label = reviewRatingLabel(rating)
    val unit = stringResource(R.string.book_review_score_unit)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 28.dp).clearAndSetSemantics {},
        contentAlignment = Alignment.Center
    ) {
        if (label == null) {
            Text(stringResource(R.string.book_review_rating_hint), color = AppColors.TextSecondary, fontSize = 13.sp)
        } else {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)) {
                        append(formatReviewScore(rating))
                    }
                    withStyle(SpanStyle(fontSize = 13.sp, color = AppColors.TextSecondary)) { append(" $unit") }
                    withStyle(SpanStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)) {
                        append(" · $label")
                    }
                }
            )
        }
    }
}

/** A tap picks a whole star, a drag keeps tenths, and TalkBack adjusts in half stars. */
@Composable
internal fun ReviewRatingBar(rating: Float, onRatingChange: (Float) -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptic = LocalHapticFeedback.current
    val motionEnabled = LocalMotionEnabled.current
    val latestOnChange by rememberUpdatedState(onRatingChange)
    val lastSent = remember { floatArrayOf(rating) }
    SideEffect { lastSent[0] = rating }
    var interacted by remember { mutableStateOf(false) }

    fun emit(value: Float, forceTick: Boolean = false) {
        val previous = lastSent[0]
        if (value == previous && !forceTick) return
        interacted = true
        lastSent[0] = value
        if (value != previous) latestOnChange(value)
        if (forceTick || ceil(value) != ceil(previous)) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    val ratingLabel = stringResource(R.string.book_review_rating_label)
    val stateText = reviewRatingLabel(rating)
        ?.let { stringResource(R.string.book_review_rating_state, formatReviewScore(rating), it) }
        ?: stringResource(R.string.book_review_unrated)
    Row(
        modifier = Modifier
            .width(240.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = ratingLabel
                stateDescription = stateText
                progressBarRangeInfo = ProgressBarRangeInfo(rating, 0f..5f, steps = 9)
                setProgress { target ->
                    emit(((target * 2f).roundToInt() / 2f).coerceIn(0f, 5f))
                    true
                }
            }
            .pointerInput(rtl) {
                detectTapGestures { offset ->
                    emit(reviewRatingAt(starFraction(offset.x, size.width, rtl), wholeStar = true), forceTick = true)
                }
            }
            .pointerInput(rtl) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        emit(reviewRatingAt(starFraction(offset.x, size.width, rtl), wholeStar = false))
                    }
                ) { change, _ ->
                    change.consume()
                    emit(reviewRatingAt(starFraction(change.position.x, size.width, rtl), wholeStar = false))
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(5) { index ->
            ReviewStarSlot(fill = (rating - index).coerceIn(0f, 1f), popEnabled = interacted && motionEnabled)
        }
    }
}

private fun starFraction(x: Float, width: Int, rtl: Boolean): Float {
    if (width <= 0) return 0f
    val fraction = (x / width).coerceIn(0f, 1f)
    return if (rtl) 1f - fraction else fraction
}

@Composable
private fun RowScope.ReviewStarSlot(fill: Float, popEnabled: Boolean) {
    val lit = fill >= 1f
    val scale = remember { Animatable(1f) }
    LaunchedEffect(lit) {
        if (lit && popEnabled) {
            scale.snapTo(0.72f)
            scale.animateTo(1f, ShufangMotion.GestureSpring)
        } else {
            scale.snapTo(1f)
        }
    }
    Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
        ReviewStar(
            fill = fill,
            emptyColor = reviewStarEmptyColor,
            fillColor = reviewStarFillColor,
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
        )
    }
}

@Composable
internal fun ReviewEditor(
    review: String,
    onReviewChange: (String) -> Unit,
    editorHeight: Dp = 320.dp
) {
    val (actionColor, _) = reviewActionColors()
    val shape = AppRoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardBg, shape)
            .padding(16.dp)
    ) {
        BasicTextField(
            value = review,
            onValueChange = onReviewChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minOf(240.dp, editorHeight), max = editorHeight),
            textStyle = TextStyle(
                color = AppColors.TextPrimary,
                fontSize = 16.sp,
                lineHeight = 27.sp
            ),
            cursorBrush = SolidColor(actionColor),
            decorationBox = { innerTextField ->
                if (review.isEmpty()) {
                    Text(
                        text = stringResource(R.string.book_review_hint),
                        color = AppColors.TextSecondary,
                        fontSize = 16.sp,
                        lineHeight = 27.sp
                    )
                }
                innerTextField()
            }
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.book_review_count, review.length),
            modifier = Modifier.align(Alignment.End),
            color = if (review.length >= BOOK_REVIEW_MAX_LENGTH * 9 / 10) actionColor else AppColors.TextSecondary,
            fontSize = 12.sp
        )
    }
}
