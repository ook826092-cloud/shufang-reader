package app.shufang.reader.ui.reader

import android.app.Application
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import app.shufang.reader.domain.model.ReaderImageAdjustments
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.Selection
import android.text.Spannable
import android.text.style.ImageSpan
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import app.shufang.reader.domain.model.ReaderTextAlignment
import app.shufang.reader.replacement.ReplacementProgram
import app.shufang.reader.replacement.ReplacementRule
import app.shufang.reader.ui.reader.engine.ResolvedReaderTypeface
import app.shufang.reader.util.epub.epub3Entries
import app.shufang.reader.util.epub.writeEpub
import app.shufang.reader.util.parser.EpubParser
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.rules.TemporaryFolder
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ContinuousScrollReaderTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporaryFolder = TemporaryFolder()
    private val text = (1..120).joinToString("\n") { "Paragraph $it: reading text with a stable character anchor." }
    private val targetOffset = text.indexOf("Paragraph 70:")
    private val requests = MutableStateFlow<ContinuousScrollRequest?>(null)
    private val list = LazyListState()
    private var restored = false
    private lateinit var composeRoot: View
    private lateinit var readerScope: CoroutineScope
    private var chapterCount = 3
    private var currentChapter = 1
    private var loadChapter: (Int, Int?) -> CharSequence? = { _, _ -> text }
    private val selectionController = ContinuousSelectionController()

    /** 宽松真实时间上限：CI 慢 10 倍或高负载并行时只会多等，不会误判超时。 */
    private val waitTimeoutMs = 60_000L

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
    }

    private fun attachedTextViews(): List<ContinuousSelectableTextView> =
        descendants(composeRoot.rootView).filterIsInstance<ContinuousSelectableTextView>()
            .filter { it.isAttachedToWindow && it.text.isNotEmpty() }.toList()

    private fun visibleTextView(): ContinuousSelectableTextView = attachedTextViews().first()

    /** Robolectric 下 onRestoreComplete 可能先于首个非空正文 TextView 挂载/测量，先等它可见且布局完成。 */
    private fun awaitVisibleTextView(): ContinuousSelectableTextView {
        compose.waitUntil(waitTimeoutMs) { attachedTextViews().isNotEmpty() }
        compose.waitUntil(waitTimeoutMs) {
            attachedTextViews().any { it.layout != null && !it.isLayoutRequested && it.width > 0 && it.height > 0 }
        }
        return compose.runOnIdle { visibleTextView() }
    }

    /** 推进一帧虚拟时钟（Robolectric 主线程 Looper 16ms + Compose 帧），不依赖真实墙钟速度。 */
    private fun advanceFrame() {
        compose.runOnIdle {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(16))
        }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    private fun advanceFrames(count: Int = 12) = repeat(count) { advanceFrame() }

    /** 有界虚拟时钟推进直到条件成立；用于 postDelayed / 帧时钟驱动的选区与滚动。 */
    private fun advanceUntil(description: String, timeoutMs: Long = waitTimeoutMs, condition: () -> Boolean) {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        var frames = 0
        while (true) {
            if (condition()) return
            if (System.nanoTime() >= deadline) fail("Timed out after $frames frame(s) waiting for: $description")
            advanceFrame()
            frames++
        }
    }

    /** 等列表首条目连续 3 个虚拟帧完全稳定，避免恢复/重排刚落地就取几何。 */
    private fun awaitViewportSettled() {
        var last: Triple<Int, Int, Int>? = null
        var stable = 0
        advanceUntil("viewport settled (last=$last)") {
            val snap = runCatching {
                val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == list.firstVisibleItemIndex }
                Triple(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, item?.size ?: -1)
            }.getOrNull()
            if (snap != null && snap.third > 0) {
                if (snap == last) stable++ else stable = 1
                last = snap
            } else {
                stable = 0
            }
            stable >= 3
        }
    }

    /** 等请求被消费且滚动落位，再断言几何/像素，避免后台解码慢一拍即抖动。 */
    private fun awaitScrollRequest(chapter: Int? = null, minOffset: Int = 0) {
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                requests.value == null &&
                    (chapter == null || list.firstVisibleItemIndex == chapter) &&
                    list.firstVisibleItemScrollOffset >= minOffset
            }.getOrDefault(false)
        }
    }

    private fun recordWidth(widths: ConcurrentHashMap<Int, MutableSet<Int>>, index: Int, width: Int?) {
        if (width != null) widths.computeIfAbsent(index) { ConcurrentHashMap.newKeySet() }.add(width)
    }

    private fun widthsOf(widths: ConcurrentHashMap<Int, MutableSet<Int>>, index: Int): Set<Int> =
        widths[index].orEmpty()

    /** 手柄圆点在本测试根视图（performTouchInput）坐标系中的位置。 */
    private fun handlePoint(view: ContinuousSelectableTextView, offset: Int, trailing: Boolean): Offset {
        val location = IntArray(2).also(view::getLocationOnScreen)
        val rootLocation = IntArray(2).also(composeRoot::getLocationOnScreen)
        val point = view.readerHandleCirclePosition(offset, trailing)!!
        return Offset(location[0] - rootLocation[0] + point.x, location[1] - rootLocation[1] + point.y)
    }

    private fun show(
        initialOffset: Int? = null,
        mounted: androidx.compose.runtime.State<Boolean> = mutableStateOf(true),
        comicMode: androidx.compose.runtime.State<Boolean> = mutableStateOf(false),
        imageAdjustments: androidx.compose.runtime.State<ReaderImageAdjustments> = mutableStateOf(ReaderImageAdjustments()),
        leftMargin: androidx.compose.runtime.State<Float> = mutableStateOf(16f),
        background: androidx.compose.runtime.State<Int> = mutableStateOf(Color.WHITE),
        revision: androidx.compose.runtime.State<Long> = mutableStateOf(0L),
        fontSize: androidx.compose.runtime.State<Float> = mutableStateOf(18f),
        bodyFontWeight: androidx.compose.runtime.State<Float> = mutableStateOf(400f),
        lineHeight: Float = 1.5f,
        lineGuide: Boolean = false,
        bionic: Boolean = false,
        verticalMargin: Float = 20f,
        mirrorProgress: Boolean = false,
        onSelectionChanging: () -> Unit = {},
        onSelection: (Int, ContinuousTextSelection) -> Unit = { _, _ -> },
        onSelectionCleared: () -> Unit = {},
        onMenuToggle: () -> Unit = {},
        ttsSentence: androidx.compose.runtime.State<TtsSentencePosition?> = mutableStateOf(null),
        ttsFollow: androidx.compose.runtime.State<Boolean> = mutableStateOf(true),
        ttsManualResume: androidx.compose.runtime.State<TtsSentencePosition?> = mutableStateOf(null),
        onManualScrollStarted: () -> Unit = {},
        notes: List<app.shufang.reader.domain.model.Note> = emptyList(),
        onChapterVisible: (Int, Float) -> Unit = { _, _ -> }
    ) {
        val reported = mutableStateOf(currentChapter to 0f)
        compose.setContent {
            readerScope = androidx.compose.runtime.rememberCoroutineScope()
            composeRoot = androidx.compose.ui.platform.LocalView.current
            // 单测以预览模式只渲染当前方向；对向预渲染会额外共享解码锁/门闩与宽度探针。
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                Box(Modifier.fillMaxSize()) {
                if (mounted.value) ContinuousScrollReader(
                    chapterCount = chapterCount,
                    currentChapter = if (mirrorProgress) reported.value.first else currentChapter,
                    initialChapterFraction = if (mirrorProgress) reported.value.second else 0f,
                    initialCharacterOffset = initialOffset,
                    fontSize = fontSize.value, lineHeight = lineHeight, letterSpacingDp = 0f,
                    textAlignment = ReaderTextAlignment.NATURAL,
                    readerTypeface = ResolvedReaderTypeface(
                        Typeface.DEFAULT,
                        bodyFontWeight.value >= 600
                    ),
                    textColor = Color.BLACK, backgroundColor = background.value,
                    backgroundImagePath = null, backgroundImageOpacity = 0f, backgroundImageBlurDp = 0f,
                    marginLeft = leftMargin.value, marginRight = 16f, marginTop = verticalMargin, marginBottom = verticalMargin,
                    paragraphSpacing = 0f, firstLineIndent = 0f, bionicReadingEnabled = bionic,
                    lineGuideEnabled = lineGuide,
                    contentRevision = revision.value,
                    loadChapterText = { index, width -> loadChapter(index, width) },
                    onContentSizeChanged = { _, _ -> },
                    notes = notes, searchHighlight = null, scrollRequests = requests,
                    onSearchHighlightFinished = {}, onMenuToggle = onMenuToggle,
                    onLinkClick = { _, _, _, _ -> },
                    onImageLongPress = { _, _ -> }, selectionController = selectionController,
                    onSelectionChanging = onSelectionChanging, onSelection = onSelection,
                    onSelectionCleared = onSelectionCleared,
                    onChapterVisible = { index, fraction, _ ->
                        if (mirrorProgress) reported.value = index to fraction
                        onChapterVisible(index, fraction)
                    },
                    onRestoreComplete = { restored = true }, onSentenceDoubleTap = { _, _ -> },
                    ttsSentenceJumpEnabled = false, comicModeEnabled = comicMode.value, listState = list,
                    imageAdjustments = imageAdjustments.value,
                    bodyFontWeight = bodyFontWeight.value,
                    ttsCurrentSentence = ttsSentence.value,
                    ttsFollowEnabled = ttsFollow.value,
                    ttsManualResumeSentence = ttsManualResume.value,
                    onManualScrollStarted = onManualScrollStarted
                )
            }
            }
        }
    }

    @Test fun adjacentChaptersArePreparedBeforeAnOngoingScrollStops() {
        currentChapter = 0
        chapterCount = 8
        val loaded = ConcurrentHashMap.newKeySet<Int>()
        val scrollGate = CompletableDeferred<Unit>()
        loadChapter = { index, _ -> loaded.add(index); text }
        show()
        compose.waitUntil(waitTimeoutMs) { restored && loaded.containsAll(listOf(0, 1, 2)) }
        compose.runOnIdle {
            readerScope.launch {
                list.scrollToItem(4)
                list.scroll { scrollGate.await() }
            }
        }
        try {
            compose.waitUntil(waitTimeoutMs) {
                list.firstVisibleItemIndex == 4 && list.isScrollInProgress && loaded.contains(3)
            }
            compose.runOnIdle {
                assertTrue("Previous chapter must be ready while the fling is still active", loaded.contains(3))
                assertTrue(list.isScrollInProgress)
            }
        } finally {
            scrollGate.complete(Unit)
        }
    }

    @Test fun continuousTextUsesThePagedReadersLineSpacingMetrics() {
        currentChapter = 0
        chapterCount = 1
        val requestedLineHeight = 1.7f
        show(lineHeight = requestedLineHeight)
        compose.waitUntil(waitTimeoutMs) { restored }
        val view = awaitVisibleTextView()
        compose.waitUntil(waitTimeoutMs) { view.layout.lineCount > 1 && view.layout.getLineTop(1) > 0 }

        compose.runOnIdle {
            val measuredLineHeight = view.layout.getLineTop(1) - view.layout.getLineTop(0)
            val expectedLineHeight = view.paint.fontSpacing * requestedLineHeight +
                2.5f * view.resources.displayMetrics.density
            assertEquals(expectedLineHeight, measuredLineHeight.toFloat(), 3f)
        }
    }

    @Test fun lineGuideTapScrollsOneLineWithoutOpeningMenuOrSelectingText() {
        currentChapter = 0
        chapterCount = 1
        var menuTaps = 0
        show(lineGuide = true, onMenuToggle = { menuTaps++ })
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        val before = compose.runOnIdle { list.firstVisibleItemScrollOffset }
        var tap = Offset.Zero
        compose.runOnIdle {
            tap = Offset(composeRoot.width / 2f, composeRoot.height * 0.72f)
        }

        compose.onRoot().performTouchInput {
            down(tap)
            up()
        }
        compose.waitUntil(waitTimeoutMs) {
            runCatching { list.firstVisibleItemScrollOffset > before }.getOrDefault(false)
        }
        compose.runOnIdle {
            assertEquals(0, menuTaps)
            assertTrue(visibleTextView().lineGuideMode)
            assertNull(selectionController.currentSelection())
        }
    }

    @Test fun plainTextTapTogglesReaderMenuExactlyOnce() {
        currentChapter = 0
        chapterCount = 1
        var menuToggleCount = 0
        show(onMenuToggle = { menuToggleCount++ })
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        var target = Offset.Zero
        compose.runOnIdle {
            val view = visibleTextView()
            val location = IntArray(2).also(view::getLocationOnScreen)
            val rootLocation = IntArray(2).also(composeRoot::getLocationOnScreen)
            target = Offset(
                location[0] - rootLocation[0] + view.totalPaddingLeft +
                    (view.readerHorizontalPosition(20) ?: view.layout.getPrimaryHorizontal(20)),
                location[1] - rootLocation[1] + view.totalPaddingTop +
                    (view.layout.getLineTop(1) + view.layout.getLineBottom(1)) / 2f
            )
        }

        compose.onRoot().performTouchInput { down(target); up() }
        advanceUntil("single tap toggles reader menu") { menuToggleCount >= 1 }
        // 多推几帧，确保迟到的重复点击/双击判定不会二次触发。
        advanceFrames(4)
        compose.runOnIdle {
            assertEquals("one physical tap must toggle the reader chrome once", 1, menuToggleCount)
        }
    }

    @Test fun bionicChapterKeepsVisibleTextAndSelectionAfterScrollingToTheMiddle() {
        currentChapter = 0
        chapterCount = 1
        show(bionic = true)
        // Chapter formatting now completes on a worker. A bounded position
        // restore may finish first; wait for its published text before selecting.
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        val liveText = compose.runOnIdle { visibleTextView().text }
        compose.runOnIdle {
            requests.tryEmit(ContinuousScrollRequest(0, characterOffset = targetOffset))
        }
        awaitScrollRequest(chapter = 0, minOffset = 1001)
        awaitViewportSettled()
        compose.runOnIdle {
            val view = visibleTextView()
            assertSame("Scrolling must reuse the formatted chapter", liveText, view.text)
            val bitmap = Bitmap.createBitmap(composeRoot.width, composeRoot.height, Bitmap.Config.ARGB_8888)
            composeRoot.draw(Canvas(bitmap))
            assertTrue("The newly exposed viewport must contain text",
                (bitmap.height / 3 until bitmap.height * 2 / 3).any { y ->
                    (bitmap.width / 4 until bitmap.width * 3 / 4).any { x ->
                        val pixel = bitmap.getPixel(x, y)
                        Color.alpha(pixel) > 128 && Color.red(pixel) < 100
                    }
                })
            bitmap.recycle()
            view.requestFocus()
            Selection.setSelection(view.text as Spannable, targetOffset, targetOffset + 9)
            assertEquals(targetOffset, Selection.getSelectionStart(view.text))
            assertEquals("Paragraph", view.text.subSequence(targetOffset, targetOffset + 9).toString())
        }
    }

    private fun imageChapter(vararg heights: Int): CharSequence = SpannableStringBuilder().apply {
        heights.forEach { height ->
            val start = length
            append("\uFFFC\n")
            val drawable = ColorDrawable(Color.RED).apply { setBounds(0, 0, 240, height) }
            setSpan(ImageSpan(drawable), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    @Test fun mixedImageRowsDoNotMultiplyImageHeightByTextLineSpacing() {
        currentChapter = 0
        chapterCount = 1
        val mixed = SpannableStringBuilder("before\n").apply {
            append(imageChapter(100))
            append("caption one\n")
            append(imageChapter(800))
            append("caption two\nend")
        }
        loadChapter = { _, _ -> mixed }
        show(lineHeight = 2f)
        // Restoring the anchor can finish while the item still shows its decode placeholder.
        compose.waitUntil(waitTimeoutMs) {
            restored && descendants(composeRoot.rootView).filterIsInstance<ContinuousSelectableTextView>()
                .any { it.isAttachedToWindow && it.layout != null && !it.isLayoutRequested &&
                    it.width > 0 && it.text.toString() == mixed.toString() }
        }
        awaitViewportSettled()
        compose.runOnIdle {
            val layout = visibleTextView().layout
            val small = layout.getLineForOffset(mixed.indexOf('\uFFFC'))
            val large = layout.getLineForOffset(mixed.lastIndexOf('\uFFFC'))
            val smallExtra = layout.getLineTop(small + 1) - layout.getLineTop(small) - 100
            val largeExtra = layout.getLineTop(large + 1) - layout.getLineTop(large) - 800
            assertTrue("small image extra=$smallExtra", smallExtra in 0..2)
            assertTrue("large image extra=$largeExtra", largeExtra in 0..2)
            assertTrue("body still has double line spacing",
                layout.getLineTop(1) >= visibleTextView().paint.fontSpacing * 1.8f)
        }
    }

    @Test fun selectionInMixedChapterSurvivesParentRecompositionAndImageAdjustment() {
        currentChapter = 0
        chapterCount = 1
        val background = mutableStateOf(Color.WHITE)
        val settings = mutableStateOf(ReaderImageAdjustments())
        loadChapter = { _, _ -> SpannableStringBuilder(text).append(imageChapter(100)) }
        show(background = background, imageAdjustments = settings)
        compose.waitUntil(waitTimeoutMs) { restored }
        val view = awaitVisibleTextView()
        awaitViewportSettled()
        compose.runOnIdle {
            view.requestFocus()
            Selection.setSelection(view.text as Spannable, 4, 18)
        }
        compose.waitForIdle()
        compose.runOnIdle {
            background.value = Color.LTGRAY
            settings.value = ReaderImageAdjustments(brightness = 0.2f)
        }
        compose.waitForIdle()
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                val current = visibleTextView().text
                Selection.getSelectionStart(current) == 4 && Selection.getSelectionEnd(current) == 18
            }.getOrDefault(false)
        }
        compose.runOnIdle {
            val current = visibleTextView()
            assertEquals(4, Selection.getSelectionStart(current.text))
            assertEquals(18, Selection.getSelectionEnd(current.text))
        }
    }

    @Test
    @Config(shadows = [ContinuousSelectionMagnifierShadow::class])
    fun longPressCanSelectTextAgainAfterDismissingThePreviousSelection() {
        currentChapter = 0
        chapterCount = 1
        loadChapter = { _, _ -> SpannableStringBuilder("Selectable paragraph before image.\n")
            .append(imageChapter(100)).append(text) }
        show()
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        var target = Offset.Zero
        compose.runOnIdle {
            val view = visibleTextView()
            val location = IntArray(2).also(view::getLocationOnScreen)
            val rootLocation = IntArray(2).also(composeRoot::getLocationOnScreen)
            target = Offset(location[0] - rootLocation[0] + view.layout.getPrimaryHorizontal(4),
                location[1] - rootLocation[1] + view.layout.getLineBottom(0) / 2f)
        }
        repeat(2) {
            // TextView's long-press timer runs on the Android looper, independently
            // of Compose's virtual input-event clock. Keep the finger down while
            // advancing that timer before injecting ACTION_UP.
            compose.onRoot().performTouchInput { down(target) }
            compose.runOnIdle {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(
                    java.time.Duration.ofMillis(android.view.ViewConfiguration.getLongPressTimeout() + 100L))
            }
            compose.onRoot().performTouchInput { up() }
            compose.waitForIdle()
            advanceUntil("long press $it creates a live selection") {
                runCatching { selectionController.currentSelection() != null }.getOrDefault(false)
            }
            compose.runOnIdle {
                val view = visibleTextView()
                assertNotNull("long press $it creates a live selection: " +
                    "${Selection.getSelectionStart(view.text)}..${Selection.getSelectionEnd(view.text)} " +
                    "selectable=${view.isTextSelectable} controller=${selectionController.selection}",
                    selectionController.currentSelection())
                selectionController.clear()
                assertNull(selectionController.currentSelection())
            }
            compose.waitForIdle()
        }
    }

    @Test fun tappingSavedUnderlineKeepsItsAnnotationMenuOpen() {
        currentChapter = 0
        chapterCount = 1
        val annotation = app.shufang.reader.domain.model.Note(
            bookId = "book",
            chapterIndex = 0,
            startPosition = 0,
            endPosition = 9,
            selectedText = text.substring(0, 9),
            note = "",
            color = "#448AFF",
            createdAt = 1L,
            type = "underline"
        )
        var menuSelection: ContinuousTextSelection? = null
        var clearCount = 0
        var menuToggleCount = 0
        show(
            notes = listOf(annotation),
            onSelection = { _, selection -> menuSelection = selection },
            onSelectionCleared = { clearCount++ },
            onMenuToggle = { menuToggleCount++ }
        )
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        compose.runOnIdle { list.dispatchRawDelta(4f) }
        compose.waitUntil(waitTimeoutMs) { runCatching { list.firstVisibleItemScrollOffset > 0 }.getOrDefault(false) }
        awaitViewportSettled()
        var target = Offset.Zero
        var scrollOffsetBeforeTap = 0
        compose.runOnIdle {
            val view = visibleTextView()
            val location = IntArray(2).also(view::getLocationOnScreen)
            val rootLocation = IntArray(2).also(composeRoot::getLocationOnScreen)
            target = Offset(
                location[0] - rootLocation[0] + view.totalPaddingLeft +
                    (view.readerHorizontalPosition(4) ?: view.layout.getPrimaryHorizontal(4)),
                location[1] - rootLocation[1] + view.totalPaddingTop + view.layout.getLineBottom(0) / 2f
            )
            scrollOffsetBeforeTap = list.firstVisibleItemScrollOffset
        }

        compose.onRoot().performTouchInput { down(target); up() }
        advanceUntil("annotation tap opens its menu") { menuSelection?.annotationOnly == true }
        advanceFrames(4)
        compose.runOnIdle {
            assertTrue("selection=$menuSelection clears=$clearCount toggles=$menuToggleCount target=$target",
                menuSelection?.annotationOnly == true)
            assertEquals(annotation.startPosition, menuSelection?.start)
            assertEquals(annotation.endPosition, menuSelection?.end)
            assertEquals("annotation tap must not enqueue a selection clear", 0, clearCount)
            assertEquals("annotation tap must not toggle the reader chrome", 0, menuToggleCount)
            assertEquals("opening the annotation menu must preserve the exact scroll offset",
                scrollOffsetBeforeTap, list.firstVisibleItemScrollOffset)
        }
    }

    @Test
    @Config(shadows = [ContinuousSelectionMagnifierShadow::class])
    fun longPressAndDragExtendsSelectionWithoutScrollingTheList() {
        currentChapter = 0
        chapterCount = 1
        var menuSelection: ContinuousTextSelection? = null
        show(onSelection = { _, selection -> menuSelection = selection })
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        var start = Offset.Zero
        var target = Offset.Zero
        var targetOffset = 0
        var listOffset = 0
        compose.runOnIdle {
            val view = visibleTextView()
            val location = IntArray(2).also(view::getLocationOnScreen)
            val rootLocation = IntArray(2).also(composeRoot::getLocationOnScreen)
            val originX = location[0] - rootLocation[0] + view.totalPaddingLeft
            val originY = location[1] - rootLocation[1] + view.totalPaddingTop
            val startOffset = 4
            val targetLine = 5
            targetOffset = view.layout.getLineStart(targetLine) + 6
            start = Offset(
                originX + (view.readerHorizontalPosition(startOffset)
                    ?: view.layout.getPrimaryHorizontal(startOffset)),
                originY + (view.layout.getLineTop(0) + view.layout.getLineBottom(0)) / 2f
            )
            target = Offset(
                originX + (view.readerHorizontalPosition(targetOffset)
                    ?: view.layout.getPrimaryHorizontal(targetOffset)),
                originY + (view.layout.getLineTop(targetLine) + view.layout.getLineBottom(targetLine)) / 2f
            )
            listOffset = list.firstVisibleItemScrollOffset
        }

        compose.onRoot().performTouchInput { down(start) }
        compose.runOnIdle {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(
                java.time.Duration.ofMillis(android.view.ViewConfiguration.getLongPressTimeout() + 100L)
            )
        }
        var initialEnd = 0
        advanceUntil("long press establishes the initial word selection") {
            runCatching { (selectionController.currentSelection()?.end ?: 0) > 0 }.getOrDefault(false)
        }
        compose.runOnIdle {
            initialEnd = selectionController.currentSelection()?.end ?: 0
            assertTrue("long press must establish the initial word selection", initialEnd > 0)
        }
        compose.onRoot().performTouchInput { moveTo(target, delayMillis = 200); up() }
        advanceUntil("drag extends selection to the target line") {
            runCatching { (selectionController.currentSelection()?.end ?: 0) >= targetOffset }.getOrDefault(false)
        }
        advanceUntil("released selection dispatch reaches menu") { menuSelection != null }
        compose.runOnIdle {
            val selection = selectionController.currentSelection()
            assertNotNull("selection=$selection menu=$menuSelection initialEnd=$initialEnd target=$targetOffset " +
                "native=${Selection.getSelectionStart(visibleTextView().text)}.." +
                Selection.getSelectionEnd(visibleTextView().text), selection)
            assertTrue("selection must follow the held finger", selection!!.end >= targetOffset)
            assertTrue(selection.end > initialEnd)
            assertEquals("the chapter must stay still during selection drag", listOffset,
                list.firstVisibleItemScrollOffset)
            assertEquals(selection.start, menuSelection?.start)
            assertEquals(selection.end, menuSelection?.end)
        }
    }

    @Test fun revisionKeepsVisibleTextWhileReplacementDecodeIsBlocked() {
        currentChapter = 0
        chapterCount = 1
        val revision = mutableStateOf(0L)
        val gate = java.util.concurrent.CountDownLatch(1)
        val delayDecode = java.util.concurrent.atomic.AtomicBoolean(false)
        val decodeBlocked = java.util.concurrent.atomic.AtomicBoolean(false)
        loadChapter = { _, _ ->
            if (delayDecode.get()) {
                decodeBlocked.set(true)
                gate.await(30, java.util.concurrent.TimeUnit.SECONDS)
            }
            text
        }
        show(revision = revision, initialOffset = targetOffset)
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        // 先确认初始恢复已经落到目标字符处的视口且静下来，再触发重排。
        compose.waitUntil(waitTimeoutMs) {
            runCatching { list.firstVisibleItemScrollOffset > 1000 }.getOrDefault(false)
        }
        awaitViewportSettled()
        try {
            compose.runOnIdle { delayDecode.set(true); revision.value++ }
            compose.waitForIdle()
            // 等排版键更新真正发起新的解码请求（此刻仍被 gate 阻塞），再检查旧正文与视口。
            compose.waitUntil(waitTimeoutMs) { decodeBlocked.get() }
            compose.waitForIdle()
            compose.runOnIdle {
                assertTrue("keep the displayed chapter during reflow",
                    runCatching { visibleTextView().text.isNotEmpty() }.getOrDefault(false))
                assertTrue("keep the existing viewport", list.firstVisibleItemScrollOffset > 1000)
            }
        } finally {
            gate.countDown()
        }
    }

    @Test fun replacementRevisionReloadsTheVisibleEpubChapter() {
        val epub = temporaryFolder.newFile("replacement.epub")
        writeEpub(epub, epub3Entries() + ("OPS/Text/chapter 1.xhtml" to
            """<html xmlns="http://www.w3.org/1999/xhtml"><body>
                <p id="start">门外的小<b>明</b>抬起头。</p>
                </body></html>"""))
        val parser = EpubParser(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        try {
            runBlocking { parser.parse(epub.absolutePath) }
            assertTrue(parser.isReflowableChapter(0))
            val decoded = parser.getChapterContent(0, 400, 0)
            assertTrue("Unexpected decoded EPUB text: $decoded", "小明" in decoded)
            val enabled = ReplacementProgram(listOf(ReplacementRule("rename", find = "小明", replacement = "阿明")))
            val edited = enabled.applyToReaderText(decoded, txt = false)
            assertTrue("Unexpected replacement result: ${edited.display}", "阿明" in edited.display)
            assertEquals(edited.display, edited.styledDisplay(decoded).toString())
            currentChapter = 0
            chapterCount = 1
            val revision = mutableStateOf(0L)
            val program = AtomicReference(ReplacementProgram.Empty)
            val loadedText = AtomicReference("")
            loadChapter = { _, _ ->
                loadedText.set("loading ${program.get().active}")
                program.get().applyToReaderText(decoded, txt = false).styledDisplay(decoded)
                    .also { loadedText.set(it.toString()) }
            }
            show(revision = revision)
            fun shows(word: String) = descendants(composeRoot.rootView)
                .filterIsInstance<ContinuousSelectableTextView>()
                .any { it.isAttachedToWindow && word in it.text }
            compose.waitUntil(waitTimeoutMs) { restored && shows("小明") }

            compose.runOnIdle {
                program.set(enabled)
                revision.value = 1L
            }
            compose.waitForIdle()
            try {
                compose.waitUntil(waitTimeoutMs) { "阿明" in loadedText.get() }
            } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
                throw AssertionError("Revision ${revision.value}, decoded: $decoded, loader returned: ${loadedText.get()}", e)
            }
            compose.waitUntil(waitTimeoutMs) { shows("阿明") }
            compose.runOnIdle {
                assertEquals(0, list.firstVisibleItemIndex)
                assertFalse("小明" in visibleTextView().text)
                program.set(ReplacementProgram.Empty)
                revision.value = 2L
            }
            compose.waitForIdle()
            compose.waitUntil(waitTimeoutMs) { shows("小明") }
        } finally {
            parser.close()
        }
    }

    @Test fun parentProgressUpdatesAndReflowPreserveCurrentCharacterInsteadOfChapterStart() {
        currentChapter = 0
        chapterCount = 1
        val font = mutableStateOf(18f)
        show(initialOffset = targetOffset, fontSize = font, mirrorProgress = true)
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        var character = 0
        compose.runOnIdle {
            val layout = visibleTextView().layout
            character = layout.getLineStart(layout.getLineForVertical(list.firstVisibleItemScrollOffset))
            font.value = 26f
        }
        compose.waitForIdle()
        // 等 26sp 新布局真正生效并恢复同一字符行首；旧布局下的旧偏移不能算通过。
        var expected = 0
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                val view = visibleTextView()
                val layout = view.layout
                val newSize = 26f * view.resources.displayMetrics.density
                if (view.textSize < newSize - 0.5f) return@runCatching false
                expected = layout.getLineTop(layout.getLineForOffset(character))
                list.firstVisibleItemIndex == 0 &&
                    kotlin.math.abs(expected - list.firstVisibleItemScrollOffset) <= 2
            }.getOrDefault(false)
        }
        compose.runOnIdle {
            assertTrue("expected=$expected actual=${list.firstVisibleItemScrollOffset}",
                kotlin.math.abs(expected - list.firstVisibleItemScrollOffset) <= 2)
        }
    }

    @Test fun fontSizeAndWeightChangesReachTheVisibleTextView() {
        currentChapter = 0
        chapterCount = 1
        val font = mutableStateOf(18f)
        val weight = mutableStateOf(400f)
        show(fontSize = font, bodyFontWeight = weight)
        compose.waitUntil(waitTimeoutMs) { restored }
        val view = awaitVisibleTextView()

        val initialSize = compose.runOnIdle {
            view.textSize to view.resources.displayMetrics.density
        }
        assertEquals(18f * initialSize.second, initialSize.first, 0.01f)
        compose.runOnIdle {
            font.value = 24f
            weight.value = 700f
        }
        compose.waitForIdle()

        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                val views = descendants(composeRoot.rootView).filterIsInstance<ContinuousSelectableTextView>()
                    .filter { it.isAttachedToWindow && it.text.isNotEmpty() }
                views.any { it.textSize > initialSize.first } && views.any { it.paint.isFakeBoldText }
            }.getOrDefault(false)
        }
        compose.runOnIdle {
            val views = descendants(composeRoot.rootView)
                .filterIsInstance<ContinuousSelectableTextView>()
                .filter { it.isAttachedToWindow }
                .toList()
            assertTrue(
                "initial=$initialSize attached=${views.map { it.textSize to it.text.length }}",
                views.any { it.text.isNotEmpty() && it.textSize > initialSize.first }
            )
            assertTrue(
                "attached=${views.map { it.paint.isFakeBoldText to it.text.length }}",
                views.any { it.text.isNotEmpty() && it.paint.isFakeBoldText }
            )
        }
    }

    @Test fun focusedTextCannotPullViewportBackToItsCursorAfterRecomposition() {
        currentChapter = 0
        chapterCount = 1
        val background = mutableStateOf(Color.WHITE)
        loadChapter = { _, _ -> SpannableStringBuilder(text).append(imageChapter(100)) }
        show(initialOffset = targetOffset, background = background, mirrorProgress = true)
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        var offset = 0
        compose.runOnIdle {
            offset = list.firstVisibleItemScrollOffset
            val view = visibleTextView()
            view.requestFocus()
            assertFalse(view.bringPointIntoView(0))
            assertFalse(view.requestRectangleOnScreen(android.graphics.Rect(0, 0, 40, 40), true))
            view.scrollTo(0, -200)
            assertEquals("TextView must not create its own offset inside the chapter", 0, view.scrollY)
            background.value = Color.LTGRAY
        }
        compose.waitForIdle()
        advanceFrames(4)
        compose.runOnIdle { assertEquals(offset, list.firstVisibleItemScrollOffset) }
    }

    @Test
    @Config(shadows = [ContinuousSelectionMagnifierShadow::class])
    fun draggingSelectionHandleKeepsTheListStillAndTheSelectionAlive() {
        currentChapter = 0
        chapterCount = 1
        show()
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        var handle = Offset.Zero
        var target = Offset.Zero
        var listOffset = 0
        compose.runOnIdle {
            val view = visibleTextView()
            view.requestFocus()
            Selection.setSelection(view.text as Spannable, 2, 3)
        }
        compose.waitForIdle()
        compose.runOnIdle {
            val view = visibleTextView()
            val location = IntArray(2).also(view::getLocationOnScreen)
            val rootLocation = IntArray(2).also(composeRoot::getLocationOnScreen)
            val point = view.readerHandleCirclePosition(3, trailing = true)!!
            handle = Offset(location[0] - rootLocation[0] + point.x,
                location[1] - rootLocation[1] + point.y)
            target = handle + Offset(80f, 45f)
            listOffset = list.firstVisibleItemScrollOffset
        }
        compose.onRoot().performTouchInput { down(handle) }
        advanceUntil("right selection handle press is recognized") {
            runCatching { visibleTextView().readerDraggingStartHandle != null }.getOrDefault(false)
        }
        compose.runOnIdle {
            assertEquals("overlapping handle targets must choose the nearest handle",
                false, visibleTextView().readerDraggingStartHandle)
        }
        compose.onRoot().performTouchInput {
            moveTo(target, delayMillis = 400)
            up()
        }
        advanceUntil("handle drag expands the selection") {
            runCatching { (selectionController.currentSelection()?.end ?: 0) > 3 }.getOrDefault(false)
        }
        advanceFrames(4)
        compose.runOnIdle {
            val selection = selectionController.currentSelection()
            assertNotNull("handle drag must keep the live selection", selection)
            assertEquals("dragging the right handle keeps the start", 2, selection!!.start)
            assertTrue("handle drag expands the range", selection.end > 3)
            assertEquals("handle drag does not scroll the chapter", listOffset, list.firstVisibleItemScrollOffset)
        }
    }

    @Test
    @Config(shadows = [ContinuousSelectionMagnifierShadow::class])
    fun holdingSelectionHandleAtBottomKeepsScrollingAndExtendingUntilReleased() {
        currentChapter = 0
        chapterCount = 1
        // Compose clips the reader above its footer; that is the selection edge,
        // even when the embedded Android view reports a larger visible rectangle.
        var menuSelection: ContinuousTextSelection? = null
        show(verticalMargin = 64f, mirrorProgress = true,
            onSelectionChanging = { menuSelection = null },
            onSelection = { _, selection -> menuSelection = selection })
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        var handle = Offset.Zero
        var bottom = Offset.Zero
        compose.runOnIdle {
            val view = visibleTextView()
            view.requestFocus()
            Selection.setSelection(view.text as Spannable, 2, 3)
        }
        compose.waitForIdle()
        compose.runOnIdle {
            val view = visibleTextView()
            handle = handlePoint(view, 3, trailing = true)
            bottom = Offset(handle.x, composeRoot.height - with(compose.density) { 64.dp.toPx() } - 2f)
        }
        compose.onRoot().performTouchInput { down(handle); moveTo(bottom, delayMillis = 100) }
        advanceUntil("bottom edge handle starts scrolling and extending") {
            runCatching {
                val end = selectionController.currentSelection()?.end ?: 0
                list.firstVisibleItemScrollOffset > 0 && end > 3
            }.getOrDefault(false)
        }
        var firstScroll = 0
        var secondEnd = 0
        compose.runOnIdle {
            firstScroll = list.firstVisibleItemScrollOffset
            secondEnd = selectionController.currentSelection()!!.end
            assertTrue("holding the handle must scroll inside the padded viewport", firstScroll > 0)
            assertTrue("the range follows newly revealed text", secondEnd > 3)
            assertEquals(2, selectionController.currentSelection()!!.start)
            assertNull("do not reopen a stale menu under the held finger", menuSelection)
        }
        // No further MOVE events: keeping the finger down must keep selecting.
        advanceUntil("holding without MOVE keeps scrolling and extending") {
            runCatching {
                list.firstVisibleItemScrollOffset > firstScroll &&
                    (selectionController.currentSelection()?.end ?: 0) > secondEnd
            }.getOrDefault(false)
        }
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        // 先排空释放前已入队的 scrollBy，再取静止快照；后续断言不得再动。
        advanceFrames(6)
        var releasedScroll = 0
        var releasedEnd = 0
        compose.runOnIdle {
            releasedScroll = list.firstVisibleItemScrollOffset
            releasedEnd = selectionController.currentSelection()!!.end
        }
        advanceFrames(12)
        compose.runOnIdle {
            assertEquals("release stops scrolling", releasedScroll, list.firstVisibleItemScrollOffset)
            assertEquals(releasedEnd, selectionController.currentSelection()!!.end)
            assertEquals(0, visibleTextView().scrollY)
            assertEquals("menu actions use the entire extended selection",
                visibleTextView().text.subSequence(2, releasedEnd).toString(), menuSelection?.selectedText)
        }
    }

    @Test
    @Config(shadows = [ContinuousSelectionMagnifierShadow::class])
    fun holdingSelectionHandleAtTopScrollsUpAndStopsWhenLeavingTheEdgeOrCancelling() {
        currentChapter = 0
        chapterCount = 1
        show(initialOffset = targetOffset, verticalMargin = 64f, mirrorProgress = true)
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        // 等恢复定位真正落位且稳定再按已滚动视口计算手柄，避免 offset=0 或半途偏移。
        compose.waitUntil(waitTimeoutMs) { runCatching { list.firstVisibleItemScrollOffset > 1_000 }.getOrDefault(false) }
        awaitViewportSettled()
        var handle = Offset.Zero
        var top = Offset.Zero
        var middle = Offset.Zero
        var initialScroll = 0
        var fixedEnd = 0
        compose.runOnIdle {
            val view = visibleTextView()
            val line = view.layout.getLineForVertical(
                list.firstVisibleItemScrollOffset + list.layoutInfo.viewportSize.height / 2)
            val start = view.layout.getLineStart(line) + 2
            fixedEnd = start + 12
            view.requestFocus()
            Selection.setSelection(view.text as Spannable, start, fixedEnd)
        }
        compose.waitForIdle()
        compose.runOnIdle {
            val view = visibleTextView()
            handle = handlePoint(view, fixedEnd - 12, trailing = false)
            top = Offset(handle.x, with(compose.density) { 64.dp.toPx() } + 2f)
            middle = Offset(handle.x, composeRoot.height / 2f)
            initialScroll = list.firstVisibleItemScrollOffset
        }
        compose.onRoot().performTouchInput { down(handle); moveTo(top, delayMillis = 100) }
        advanceUntil("top selection handle press is recognized") {
            runCatching { visibleTextView().readerDraggingStartHandle != null }.getOrDefault(false)
        }
        var firstStart = 0
        compose.runOnIdle {
            firstStart = selectionController.currentSelection()!!.start
            assertTrue("top selection handle must be dragging", visibleTextView().readerDraggingStartHandle != null)
        }
        // 按住边缘自动滚动依赖主线程 Runnable + 帧时钟；虚拟帧时钟推进到真的开始滚动。
        advanceUntil("top edge must scroll and extend selection (from $initialScroll)") {
            runCatching {
                list.firstVisibleItemScrollOffset < initialScroll &&
                    (selectionController.currentSelection()?.start ?: Int.MAX_VALUE) < firstStart
            }.getOrDefault(false)
        }
        compose.runOnIdle {
            assertTrue("top edge must scroll (from $initialScroll -> ${list.firstVisibleItemScrollOffset})",
                list.firstVisibleItemScrollOffset < initialScroll)
            assertTrue(selectionController.currentSelection()!!.start < firstStart)
            assertEquals(fixedEnd, selectionController.currentSelection()!!.end)
        }
        compose.onRoot().performTouchInput { moveTo(middle, delayMillis = 100) }
        compose.waitForIdle()
        advanceFrames(6)
        var stoppedScroll = 0
        compose.runOnIdle { stoppedScroll = list.firstVisibleItemScrollOffset }
        advanceFrames(12)
        compose.runOnIdle {
            assertEquals("leaving the edge stops scrolling", stoppedScroll, list.firstVisibleItemScrollOffset)
        }
        compose.onRoot().performTouchInput { moveTo(top, delayMillis = 100) }
        advanceUntil("re-entering top edge resumes scrolling") {
            runCatching { list.firstVisibleItemScrollOffset < stoppedScroll }.getOrDefault(false)
        }
        compose.onRoot().performTouchInput { cancel() }
        compose.waitForIdle()
        advanceFrames(6)
        compose.runOnIdle { stoppedScroll = list.firstVisibleItemScrollOffset }
        advanceFrames(12)
        compose.runOnIdle {
            assertEquals("CANCEL stops the edge loop", stoppedScroll, list.firstVisibleItemScrollOffset)
            assertEquals(fixedEnd, selectionController.currentSelection()!!.end)
        }
    }

    @Test
    @Config(shadows = [ContinuousSelectionMagnifierShadow::class])
    fun clearingSelectionDuringEdgeScrollStopsQueuedScrolls() {
        currentChapter = 0
        chapterCount = 1
        show(verticalMargin = 64f)
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        var handle = Offset.Zero
        var bottom = Offset.Zero
        compose.runOnIdle {
            val view = visibleTextView()
            view.requestFocus()
            Selection.setSelection(view.text as Spannable, 2, 3)
        }
        compose.waitForIdle()
        compose.runOnIdle {
            val view = visibleTextView()
            handle = handlePoint(view, 3, trailing = true)
            bottom = Offset(handle.x, composeRoot.height - with(compose.density) { 64.dp.toPx() } - 2f)
        }
        compose.onRoot().performTouchInput { down(handle); moveTo(bottom, delayMillis = 100) }
        advanceUntil("bottom edge starts scrolling before clearing selection") {
            runCatching { list.firstVisibleItemScrollOffset > 0 }.getOrDefault(false)
        }
        compose.runOnIdle { selectionController.clear() }
        compose.waitForIdle()
        // 排空 clear 前已入队的 scrollBy 再取静止快照。
        advanceFrames(6)
        var stoppedScroll = 0
        compose.runOnIdle { stoppedScroll = list.firstVisibleItemScrollOffset }
        advanceFrames(12)
        compose.runOnIdle {
            assertEquals(stoppedScroll, list.firstVisibleItemScrollOffset)
            assertNull(selectionController.currentSelection())
        }
        compose.onRoot().performTouchInput { cancel() }
    }

    @Test fun majorFontShrinkRecomposesAndRestoresTheOriginalChapterAnchor() {
        currentChapter = 0
        val font = mutableStateOf(36f)
        show(initialOffset = targetOffset, fontSize = font, mirrorProgress = true)
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        var character = 0
        compose.runOnIdle {
            val layout = visibleTextView().layout
            character = layout.getLineStart(layout.getLineForVertical(list.firstVisibleItemScrollOffset))
            font.value = 12f
        }
        compose.waitForIdle()
        // 等 12sp 新布局真正生效并恢复同一字符；旧 36sp 布局的旧偏移不能算通过。
        var expected = 0
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                val view = visibleTextView()
                val layout = view.layout
                val newSize = 12f * view.resources.displayMetrics.density
                if (view.textSize > newSize + 0.5f) return@runCatching false
                expected = layout.getLineTop(layout.getLineForOffset(character))
                list.firstVisibleItemIndex == 0 &&
                    kotlin.math.abs(expected - list.firstVisibleItemScrollOffset) <= 2
            }.getOrDefault(false)
        }
        compose.runOnIdle {
            assertEquals("still in the anchored chapter", 0, list.firstVisibleItemIndex)
            val layout = visibleTextView().layout
            expected = layout.getLineTop(layout.getLineForOffset(character))
            assertTrue("expected=$expected actual=${list.firstVisibleItemScrollOffset}",
                kotlin.math.abs(expected - list.firstVisibleItemScrollOffset) <= 2)
        }
    }

    @Test fun clearingSelectionAndDetachingViewAlsoClearTheMenuSession() {
        currentChapter = 0
        chapterCount = 1
        val mounted = mutableStateOf(true)
        var clearCount = 0
        show(mounted = mounted, onSelectionCleared = { clearCount++ })
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()
        fun select() = compose.runOnIdle {
            val view = visibleTextView()
            view.requestFocus()
            Selection.setSelection(view.text as Spannable, 2, 12)
        }
        select()
        compose.waitForIdle()
        compose.runOnIdle {
            assertNotNull(selectionController.selection)
            assertNotNull(selectionController.currentSelection())
            // Menu actions must reject an empty live range even before the deferred
            // native selection-clear notification has reached Compose.
            Selection.removeSelection(visibleTextView().text as Spannable)
            assertNull(selectionController.currentSelection())
            selectionController.clear()
            assertNull(selectionController.selection)
            assertEquals(1, clearCount)
        }
        select()
        compose.waitForIdle()
        compose.runOnIdle { mounted.value = false }
        compose.waitForIdle()
        compose.waitUntil(waitTimeoutMs) {
            runCatching { selectionController.activeView == null && clearCount == 2 }.getOrDefault(false)
        }
        compose.runOnIdle {
            assertNull(selectionController.activeView)
            assertNull(selectionController.selection)
            assertEquals(2, clearCount)
        }
    }

    @Test fun manualDragKeepsViewportDuringTtsUpdatesUntilExplicitReturn() {
        currentChapter = 0
        chapterCount = 1
        fun sentence(paragraph: Int): TtsSentencePosition {
            val start = text.indexOf("Paragraph $paragraph:")
            return TtsSentencePosition(0, start, text.indexOf('\n', start).takeIf { it >= 0 } ?: text.length)
        }
        val highlighted = mutableStateOf<TtsSentencePosition?>(sentence(70))
        val following = mutableStateOf(true)
        var dragStarts = 0
        show(ttsSentence = highlighted, ttsFollow = following,
            onManualScrollStarted = { dragStarts++ })
        compose.waitUntil(waitTimeoutMs) { restored && list.firstVisibleItemScrollOffset > 1_000 }
        awaitVisibleTextView()
        awaitViewportSettled()
        compose.onRoot().performTouchInput {
            down(center)
            moveBy(Offset(0f, -100f), delayMillis = 100)
        }
        compose.waitForIdle()
        advanceUntil("manual navigation is reported before finger-up") { dragStarts > 0 }
        var browsingOffset = 0
        compose.runOnIdle {
            assertTrue("manual navigation is reported before finger-up", dragStarts > 0)
            browsingOffset = list.firstVisibleItemScrollOffset
            highlighted.value = sentence(90)
        }
        advanceFrames(4)
        compose.runOnIdle { assertEquals(browsingOffset, list.firstVisibleItemScrollOffset) }
        compose.onRoot().performTouchInput {
            repeat(3) { moveBy(Offset(0f, -30f), delayMillis = 60) }
        }
        compose.waitForIdle()
        compose.runOnIdle {
            browsingOffset = list.firstVisibleItemScrollOffset
            highlighted.value = sentence(95)
        }
        advanceFrames(4)
        compose.runOnIdle { assertEquals(browsingOffset, list.firstVisibleItemScrollOffset) }
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        compose.waitUntil(waitTimeoutMs) { runCatching { !list.isScrollInProgress }.getOrDefault(false) }
        compose.runOnIdle {
            browsingOffset = list.firstVisibleItemScrollOffset
            highlighted.value = sentence(100)
            following.value = false
        }
        advanceFrames(4)
        compose.runOnIdle { assertEquals(browsingOffset, list.firstVisibleItemScrollOffset) }
        compose.runOnIdle { following.value = true }
        compose.waitForIdle()
        compose.waitUntil(waitTimeoutMs) {
            runCatching { list.firstVisibleItemScrollOffset > browsingOffset + 500 }.getOrDefault(false)
        }
        compose.runOnIdle {
            assertTrue("Explicit return should advance from $browsingOffset toward paragraph 100; " +
                "actual=${list.firstVisibleItemScrollOffset}, scrolling=${list.isScrollInProgress}",
                list.firstVisibleItemScrollOffset > browsingOffset + 500)
        }
    }

    @Test fun resumingFollowKeepsTheSettledViewportUntilTheSpokenRangeChanges() {
        currentChapter = 0
        chapterCount = 1
        fun sentence(paragraph: Int): TtsSentencePosition {
            val start = text.indexOf("Paragraph $paragraph:")
            return TtsSentencePosition(0, start, text.indexOf('\n', start).takeIf { it >= 0 } ?: text.length)
        }
        val highlighted = mutableStateOf<TtsSentencePosition?>(sentence(70))
        val following = mutableStateOf(true)
        val resumedAt = mutableStateOf<TtsSentencePosition?>(null)
        show(ttsSentence = highlighted, ttsFollow = following, ttsManualResume = resumedAt)
        compose.waitUntil(waitTimeoutMs) { restored && list.firstVisibleItemScrollOffset > 1_000 }
        awaitVisibleTextView()
        awaitViewportSettled()
        var settledOffset = 0
        compose.runOnIdle {
            following.value = false
            highlighted.value = sentence(90)
        }
        advanceFrames(6)
        compose.runOnIdle {
            settledOffset = list.firstVisibleItemScrollOffset
            resumedAt.value = highlighted.value
            following.value = true
        }
        advanceFrames(6)
        compose.runOnIdle {
            assertEquals(settledOffset, list.firstVisibleItemScrollOffset)
            highlighted.value = sentence(110)
        }
        compose.waitForIdle()
        compose.waitUntil(waitTimeoutMs) {
            runCatching { list.firstVisibleItemScrollOffset > settledOffset + 500 }.getOrDefault(false)
        }
        compose.runOnIdle { assertTrue(list.firstVisibleItemScrollOffset > settledOffset + 500) }
    }

    @Test fun crossChapterFlingKeepsItsSettledPositionAfterParentProgressFeedback() {
        currentChapter = 0
        chapterCount = 8
        val background = mutableStateOf(Color.WHITE)
        loadChapter = { chapter, _ -> "Chapter $chapter\n" + "Reading a short paragraph.\n".repeat(8) }
        show(background = background, mirrorProgress = true)
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitViewportSettled()
        compose.onRoot().performTouchInput { swipeUp(durationMillis = 150) }
        compose.waitForIdle()
        compose.waitUntil(waitTimeoutMs) {
            runCatching { !list.isScrollInProgress && (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0) }
                .getOrDefault(false)
        }
        advanceFrames(6)
        var settled = 0 to 0
        compose.runOnIdle {
            settled = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
            assertTrue("fling moved the reader: $settled", settled.first > 0 || settled.second > 0)
            background.value = Color.LTGRAY
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        advanceFrames(6)
        compose.runOnIdle {
            assertEquals(settled, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset)
        }
    }

    @Test fun olderDecodeCannotReplaceNewerLayoutAfterSettingsChange() {
        currentChapter = 0
        chapterCount = 1
        val revision = mutableStateOf(0L)
        val loadVersion = java.util.concurrent.atomic.AtomicInteger(0)
        val oldStarted = java.util.concurrent.CountDownLatch(1)
        val releaseOld = java.util.concurrent.CountDownLatch(1)
        loadChapter = { _, _ ->
            val version = loadVersion.get()
            if (version == 1) {
                oldStarted.countDown()
                releaseOld.await(10, java.util.concurrent.TimeUnit.SECONDS)
            }
            "Version $version\n$text"
        }
        show(revision = revision)
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        compose.waitUntil(waitTimeoutMs) {
            runCatching { visibleTextView().text.startsWith("Version 0") }.getOrDefault(false)
        }
        awaitViewportSettled()
        try {
            compose.runOnIdle { loadVersion.set(1); revision.value = 1 }
            compose.waitForIdle()
            compose.waitUntil(waitTimeoutMs) { oldStarted.count == 0L }
            compose.runOnIdle { loadVersion.set(2); revision.value = 2 }
            compose.waitForIdle()
            releaseOld.countDown()
            compose.waitUntil(waitTimeoutMs) {
                runCatching { visibleTextView().text.startsWith("Version 2") }.getOrDefault(false)
            }
            compose.runOnIdle { assertFalse(visibleTextView().text.startsWith("Version 1")) }
        } finally { releaseOld.countDown() }
    }

    @Test fun coverAndBodyKeepTheSameReaderBackgroundWhileScrolling() {
        currentChapter = 0
        chapterCount = 2
        val background = mutableStateOf(Color.rgb(245, 239, 220))
        val bitmap = Bitmap.createBitmap(240, 60, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
            setHasAlpha(false)
        }
        val cover = SpannableStringBuilder("\uFFFC").apply {
            setSpan(ImageSpan(BitmapDrawable(null, bitmap).apply { setBounds(0, 0, 240, 60) }),
                0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(EpubParser.CoverPageSpan(), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        loadChapter = { index, _ -> if (index == 0) cover else text }
        show(background = background)
        compose.waitUntil(waitTimeoutMs) { restored }
        fun capture(): Bitmap = compose.runOnIdle {
            Bitmap.createBitmap(composeRoot.width, composeRoot.height, Bitmap.Config.ARGB_8888)
                .also { composeRoot.draw(Canvas(it)) }
        }
        fun capturePixel(x: Int, y: Int): Int = compose.runOnIdle {
            val pixels = Bitmap.createBitmap(composeRoot.width, composeRoot.height, Bitmap.Config.ARGB_8888)
            composeRoot.draw(Canvas(pixels))
            pixels.getPixel(x, y).also { pixels.recycle() }
        }
        fun assertBackground() {
            val pixels = capture()
            assertEquals(background.value, pixels.getPixel(2, 2))
            assertEquals(background.value, pixels.getPixel(2, pixels.height - 3))
            pixels.recycle()
        }
        awaitViewportSettled()
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                composeRoot.width > 0 && composeRoot.height > 0 &&
                    capturePixel(composeRoot.width / 2, composeRoot.height / 2) == Color.RED
            }.getOrDefault(false)
        }
        assertBackground()
        val coverPixels = capture()
        assertEquals("cover stays centered", Color.RED,
            coverPixels.getPixel(coverPixels.width / 2, coverPixels.height / 2))
        coverPixels.recycle()
        compose.runOnIdle { requests.tryEmit(ContinuousScrollRequest(1, characterOffset = 0)) }
        awaitScrollRequest(chapter = 1)
        awaitViewportSettled()
        assertBackground()
        compose.runOnIdle {
            background.value = Color.rgb(20, 42, 26)
            requests.tryEmit(ContinuousScrollRequest(0, characterOffset = 0))
        }
        awaitScrollRequest(chapter = 0)
        awaitViewportSettled()
        assertBackground()
    }

    @Test fun comicSettingKeepsTextMarginsAtChapterStartAndAfterScrolling() {
        currentChapter = 0
        chapterCount = 1
        val leftMargin = mutableStateOf(32f)
        show(comicMode = mutableStateOf(true), leftMargin = leftMargin)
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        awaitViewportSettled()

        fun descendants(view: View): Sequence<View> = sequence {
            yield(view)
            if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
        }
        fun assertMargins() {
            val textView = descendants(composeRoot.rootView).filterIsInstance<ContinuousSelectableTextView>().first()
            val rootLocation = IntArray(2).also(composeRoot::getLocationInWindow)
            val textLocation = IntArray(2).also(textView::getLocationInWindow)
            val left = with(compose.density) { leftMargin.value.dp.roundToPx() }
            val right = with(compose.density) { 16.dp.roundToPx() }
            val vertical = with(compose.density) { 20.dp.roundToPx() }
            val viewLeft = textLocation[0] - rootLocation[0]
            val textLeft = viewLeft + textView.compoundPaddingLeft
            val textRight = viewLeft + textView.width - textView.compoundPaddingRight
            assertEquals("text starts at the configured left margin", left, textLeft)
            assertEquals("text ends at the configured right margin", right, composeRoot.width - textRight)
            assertEquals("vertical margins belong to the viewport and survive scrolling",
                composeRoot.height - 2 * vertical, list.layoutInfo.viewportSize.height)
            assertEquals(0, list.layoutInfo.beforeContentPadding)
            assertEquals(0, list.layoutInfo.afterContentPadding)
        }

        fun marginsMatchLeft(expectedDp: Float): Boolean = runCatching {
            val textView = visibleTextView()
            val rootLocation = IntArray(2).also(composeRoot::getLocationInWindow)
            val textLocation = IntArray(2).also(textView::getLocationInWindow)
            val expectedLeft = with(compose.density) { expectedDp.dp.roundToPx() }
            textLocation[0] - rootLocation[0] + textView.compoundPaddingLeft == expectedLeft
        }.getOrDefault(false)

        compose.runOnIdle { assertMargins() }
        compose.runOnIdle { requests.tryEmit(ContinuousScrollRequest(0, characterOffset = targetOffset)) }
        awaitScrollRequest(chapter = 0, minOffset = 1001)
        awaitViewportSettled()
        compose.runOnIdle { assertMargins(); leftMargin.value = 48f }
        compose.waitForIdle()
        compose.waitUntil(waitTimeoutMs) { marginsMatchLeft(48f) }
        awaitViewportSettled()
        compose.runOnIdle { assertMargins() }
    }

    @Test fun mixedChapterUsesTextWidthWhileNeighboringComicImagesStayFullWidth() {
        currentChapter = 0
        chapterCount = 2
        val widths = ConcurrentHashMap<Int, MutableSet<Int>>()
        loadChapter = { index, width ->
            recordWidth(widths, index, width)
            if (index == 0) SpannableStringBuilder(text).append(imageChapter(100)) else imageChapter(1200)
        }
        show(comicMode = mutableStateOf(true))
        val marginPx = with(compose.density) { 16.dp.roundToPx() }
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                val viewportWidth = list.layoutInfo.viewportSize.width
                restored && viewportWidth > 0 &&
                    widthsOf(widths, 0).contains(viewportWidth - 2 * marginPx) &&
                    widthsOf(widths, 1).contains(viewportWidth)
            }.getOrDefault(false)
        }
        awaitViewportSettled()
        compose.runOnIdle {
            val viewportWidth = list.layoutInfo.viewportSize.width
            assertTrue("mixed text column width requested: $widths", widthsOf(widths, 0).contains(viewportWidth - 2 * marginPx))
            assertTrue("pure image chapter stays full width: $widths", widthsOf(widths, 1).contains(viewportWidth))
        }
        compose.runOnIdle { requests.tryEmit(ContinuousScrollRequest(1, characterOffset = 0)) }
        awaitScrollRequest(chapter = 1)
        compose.waitUntil(waitTimeoutMs) {
            runCatching { list.layoutInfo.viewportSize.height == composeRoot.height }.getOrDefault(false)
        }
        compose.runOnIdle {
            assertEquals("pure image chapter restores the full-height viewport", composeRoot.height,
                list.layoutInfo.viewportSize.height)
        }
    }

    @Test fun mixedComicImagesReachScreenEdgesWhileTextKeepsItsColumn() {
        currentChapter = 0
        chapterCount = 1
        val source = SpannableStringBuilder("Title and preface\n").append(imageChapter(120, 120))
            .append("Caption stays selectable.\n")
        loadChapter = { _, _ -> source }
        show(comicMode = mutableStateOf(true))
        compose.waitUntil(waitTimeoutMs) { restored }
        awaitVisibleTextView()
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                val reader = visibleTextView()
                val margin = with(compose.density) { 16.dp.roundToPx() }
                reader.text.toString() == source.toString() &&
                    reader.totalPaddingLeft == margin && reader.totalPaddingRight == margin &&
                    reader.layout != null && reader.layout.width == reader.width - 2 * margin
            }.getOrDefault(false)
        }
        awaitViewportSettled()
        compose.runOnIdle {
            val reader = visibleTextView()
            val margin = with(compose.density) { 16.dp.roundToPx() }
            assertEquals(list.layoutInfo.viewportSize.width, reader.width)
            assertEquals(margin, reader.totalPaddingLeft)
            assertEquals(margin, reader.totalPaddingRight)
            assertEquals(reader.width - 2 * margin, reader.layout.width)
            assertEquals(source.toString(), reader.text.toString())
            val text = reader.text as Spanned
            val images = text.getSpans(0, text.length, ImageSpan::class.java)
            val rects = images.map { continuousImageBounds(reader.layout, it, reader.readerJustificationMode)!! }
            assertEquals(0f, rects.first().left + reader.totalPaddingLeft, 0.1f)
            assertEquals(reader.width.toFloat(), rects.first().right + reader.totalPaddingLeft, 0.1f)
            assertEquals(rects[0].bottom, rects[1].top, 0.1f)
            val pixels = Bitmap.createBitmap(composeRoot.width, composeRoot.height, Bitmap.Config.ARGB_8888)
            composeRoot.draw(Canvas(pixels))
            val location = IntArray(2).also(reader::getLocationInWindow)
            val origin = IntArray(2).also(composeRoot::getLocationInWindow)
            val y = (location[1] - origin[1] + rects[0].centerY()).toInt()
            assertTrue(y in 0 until pixels.height)
            for (x in listOf(0, pixels.width / 2, pixels.width - 1)) {
                assertEquals("composed comic reaches x=$x", Color.RED, pixels.getPixel(x, y))
            }
            pixels.recycle()
        }
    }

    @Test fun interiorSingleImageChaptersDoNotEachReserveAnEntireScreen() {
        currentChapter = 1
        chapterCount = 3
        val loaded = ConcurrentHashMap.newKeySet<Int>()
        loadChapter = { index, _ ->
            loaded.add(index)
            SpannableStringBuilder(imageChapter(60)).apply {
                setSpan(EpubParser.CoverPageSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        show()
        compose.waitUntil(waitTimeoutMs) { restored && loaded.containsAll(listOf(1, 2)) }
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                val items = list.layoutInfo.visibleItemsInfo
                items.any { it.index == 1 } && items.any { it.index == 2 }
            }.getOrDefault(false)
        }
        awaitViewportSettled()
        compose.runOnIdle {
            val items = list.layoutInfo.visibleItemsInfo
            val first = items.first { it.index == 1 }
            val next = items.first { it.index == 2 }
            assertEquals("interior single image should be one quarter-screen tall",
                list.layoutInfo.viewportSize.width / 4, first.size)
            assertEquals(first.offset + first.size, next.offset)
        }
    }

    @Test fun comicImagePixelsUpdateWithoutMovingOrResizingThePage() {
        currentChapter = 0
        chapterCount = 1
        val settings = mutableStateOf(ReaderImageAdjustments())
        val bitmap = Bitmap.createBitmap(5, 3, Bitmap.Config.ARGB_8888).apply {
            for (y in 0..2) for (x in 0..4) {
                val shade = intArrayOf(80, 80, 120, 160, 160)[x]
                setPixel(x, y, Color.rgb(shade, shade, shade))
            }
        }
        val chapter = SpannableStringBuilder("\uFFFC").apply {
            setSpan(ImageSpan(BitmapDrawable(null, bitmap).apply { setBounds(0, 0, 5, 3) }, "comic.png"),
                0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        loadChapter = { _, _ -> chapter }
        show(comicMode = mutableStateOf(true), imageAdjustments = settings)
        compose.waitUntil(waitTimeoutMs) { restored }
        fun descendants(view: View): Sequence<View> = sequence {
            yield(view)
            if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
        }
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                descendants(composeRoot.rootView).filterIsInstance<ImageView>()
                    .any { it.drawable is AdjustedReaderDrawable }
            }.getOrDefault(false)
        }
        awaitViewportSettled()
        fun pixels(): Int {
            val image = descendants(composeRoot.rootView).filterIsInstance<ImageView>()
                .first { it.drawable is AdjustedReaderDrawable }
            val drawable = image.drawable
            val bounds = android.graphics.Rect(drawable.bounds)
            drawable.setBounds(0, 0, 5, 3)
            val output = Bitmap.createBitmap(5, 3, Bitmap.Config.ARGB_8888)
            return try {
                drawable.draw(Canvas(output))
                Color.red(output.getPixel(1, 1))
            } finally {
                drawable.bounds = bounds
                output.recycle()
            }
        }
        var originalHeight = 0
        compose.runOnIdle {
            originalHeight = list.layoutInfo.visibleItemsInfo.first().size
            assertEquals(80, pixels())
            settings.value = ReaderImageAdjustments(brightness = 1f)
        }
        fun awaitPixel(value: Int) = compose.waitUntil(waitTimeoutMs) {
            runCatching { compose.runOnIdle { pixels() == value } }.getOrDefault(false)
        }
        awaitPixel(255)
        compose.runOnIdle { settings.value = ReaderImageAdjustments(contrast = 2f) }
        compose.waitUntil(waitTimeoutMs) {
            runCatching { compose.runOnIdle { pixels() < 40 } }.getOrDefault(false)
        }
        compose.runOnIdle { settings.value = ReaderImageAdjustments(sharpen = 1f) }
        // At x=1 the right neighbour is 40 brighter and the other three match.
        awaitPixel(40)
        compose.runOnIdle { settings.value = ReaderImageAdjustments() }
        awaitPixel(80)
        awaitViewportSettled()
        compose.runOnIdle {
            assertEquals(originalHeight, list.layoutInfo.visibleItemsInfo.first { it.index == 0 }.size)
            assertEquals(0, list.firstVisibleItemScrollOffset)
        }
    }

    @Test fun comicImagesFillViewportAndJoinWithinAndAcrossChapters() {
        currentChapter = 0
        val widths = ConcurrentHashMap<Int, MutableSet<Int>>()
        val loaded = ConcurrentHashMap.newKeySet<Int>()
        loadChapter = { index, width ->
            loaded.add(index)
            recordWidth(widths, index, width)
            if (index == 0) imageChapter(80, 120) else imageChapter(90)
        }
        show(comicMode = mutableStateOf(true))
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                val viewportWidth = list.layoutInfo.viewportSize.width
                restored && viewportWidth > 0 && loaded.containsAll(listOf(0, 1)) &&
                    widthsOf(widths, 0).contains(viewportWidth) && widthsOf(widths, 1).contains(viewportWidth)
            }.getOrDefault(false)
        }
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                val info = list.layoutInfo
                val vw = info.viewportSize.width
                val first = info.visibleItemsInfo.firstOrNull { it.index == 0 }
                val second = info.visibleItemsInfo.firstOrNull { it.index == 1 }
                first != null && second != null && info.viewportSize.height == composeRoot.height &&
                    first.size == (vw / 3f).roundToInt() + (vw / 2f).roundToInt() &&
                    second.size == (vw * 90f / 240f).roundToInt()
            }.getOrDefault(false)
        }
        awaitViewportSettled()
        compose.runOnIdle {
            val viewportWidth = list.layoutInfo.viewportSize.width
            assertTrue(viewportWidth > 0)
            assertTrue("decode images at full viewport width: $widths",
                widths.values.all { set -> set.all { it == viewportWidth } })
            assertEquals(0, list.layoutInfo.beforeContentPadding)
            assertEquals(0, list.layoutInfo.afterContentPadding)
            val first = list.layoutInfo.visibleItemsInfo.first { it.index == 0 }
            val second = list.layoutInfo.visibleItemsInfo.first { it.index == 1 }
            val expectedFirstHeight = (viewportWidth / 3f).roundToInt() + (viewportWidth / 2f).roundToInt()
            assertEquals("no gap between images or after the chapter", expectedFirstHeight, first.size)
            assertEquals("next chapter begins at the preceding image edge", first.offset + first.size, second.offset)
            assertEquals((viewportWidth * 90f / 240f).roundToInt(), second.size)
        }
    }

    @Test fun disablingComicModeRestoresReaderMarginsAndImageAndChapterSpacing() {
        currentChapter = 0
        val comicMode = mutableStateOf(true)
        val widths = ConcurrentHashMap<Int, MutableSet<Int>>()
        loadChapter = { index, width ->
            recordWidth(widths, index, width)
            if (index == 0) imageChapter(80, 120) else imageChapter(90)
        }
        show(comicMode = comicMode)
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                val viewportWidth = list.layoutInfo.viewportSize.width
                restored && viewportWidth > 0 &&
                    widthsOf(widths, 0).contains(viewportWidth) && widthsOf(widths, 1).contains(viewportWidth)
            }.getOrDefault(false)
        }
        awaitViewportSettled()
        val marginPx = with(compose.density) { 16.dp.roundToPx() }
        val imageGapPx = with(compose.density) { 8.dp.roundToPx() }
        val chapterGapPx = with(compose.density) { 28.dp.roundToPx() }
        val verticalMarginPx = with(compose.density) { 20.dp.roundToPx() }
        val viewportWidth = compose.runOnIdle { list.layoutInfo.viewportSize.width }
        val contentWidth = viewportWidth - 2 * marginPx
        val expectedHeight = (contentWidth / 3f).roundToInt() + (contentWidth / 2f).roundToInt() +
            imageGapPx + chapterGapPx
        compose.runOnIdle { comicMode.value = false }
        compose.waitForIdle()
        // 漫画开关会重排并重新解码：等新宽度解码、条目高度和视口高度都真正落位再断言。
        compose.waitUntil(waitTimeoutMs) {
            runCatching {
                val info = list.layoutInfo
                val first = info.visibleItemsInfo.firstOrNull { it.index == 0 }
                widthsOf(widths, 0).contains(contentWidth) && first != null &&
                    first.size == expectedHeight &&
                    info.viewportSize.width == viewportWidth &&
                    info.viewportSize.height == composeRoot.height - 2 * verticalMarginPx
            }.getOrDefault(false)
        }
        compose.runOnIdle {
            val info = list.layoutInfo
            assertTrue("decode width after turning off comic mode: $widths",
                widthsOf(widths, 0).contains(contentWidth))
            assertEquals(composeRoot.height - 2 * verticalMarginPx, info.viewportSize.height)
            assertEquals(0, info.beforeContentPadding)
            assertEquals(0, info.afterContentPadding)
            val first = info.visibleItemsInfo.first { it.index == 0 }
            assertEquals(expectedHeight, first.size)
        }
    }

    @Test fun enteringContinuousReaderRestoresCharacterAfterWidthMeasurement() {
        show(initialOffset = targetOffset)
        compose.waitUntil(waitTimeoutMs) { restored }
        // 恢复宽度的滚动锚点可能晚一两帧落地；与其他恢复用例一致，等滚动偏移到位再断言。
        compose.waitUntil(waitTimeoutMs) { list.firstVisibleItemIndex == 1 && list.firstVisibleItemScrollOffset > 1000 }
        awaitVisibleTextView()
        awaitViewportSettled()
        compose.runOnIdle {
            assertEquals(1, list.firstVisibleItemIndex)
            assertTrue("restored offset=${list.firstVisibleItemScrollOffset}", list.firstVisibleItemScrollOffset > 1000)
        }
    }

    @Test fun noteJumpUsesMeasuredTextInAnotherChapterAndCanRepeat() {
        show()
        compose.waitUntil(waitTimeoutMs) { restored }
        repeat(2) {
            compose.runOnIdle { requests.tryEmit(ContinuousScrollRequest(2, characterOffset = targetOffset)) }
            awaitScrollRequest(chapter = 2, minOffset = 1001)
            compose.runOnIdle { requests.tryEmit(ContinuousScrollRequest(1, characterOffset = 0)) }
            awaitScrollRequest(chapter = 1)
            compose.waitUntil(waitTimeoutMs) {
                runCatching { list.firstVisibleItemScrollOffset == 0 }.getOrDefault(false)
            }
        }
    }

    @Test fun noteRequestedDuringReaderModeTransitionSurvivesMounting() {
        val mounted = mutableStateOf(false)
        show(mounted = mounted)
        compose.mainClock.autoAdvance = false
        compose.runOnIdle {
            requests.value = ContinuousScrollRequest(2, characterOffset = targetOffset)
            mounted.value = true
        }
        // 手动时钟：逐帧推进并让出真实时间给后台解码线程，直到恢复/跳转完成。
        val deadline = System.nanoTime() + waitTimeoutMs * 1_000_000L
        var done = false
        while (!done) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
            done = runCatching {
                restored && requests.value == null && list.firstVisibleItemIndex == 2 &&
                    list.firstVisibleItemScrollOffset > 1000
            }.getOrDefault(false)
            if (done) break
            if (System.nanoTime() >= deadline) {
                fail("note request during transition did not land: restored=$restored " +
                    "requests=${requests.value} index=${list.firstVisibleItemIndex} " +
                    "offset=${list.firstVisibleItemScrollOffset}")
            }
            Thread.sleep(4)
        }
    }

    /**
     * 未解码章节必须预留占位高度。
     *
     * 空条目只有 28dp 时，一屏能塞下二十多章，滚动会连着跨过四五章：章节标题 / 进度与正文
     * 一起乱跳；可见区域全是空条目时列表总高度接近视口，还会表现为“完全滚不动”。
     */
    @Test fun unloadedChapterReservesPlaceholderHeightInsteadOfEmptyItem() {
        currentChapter = 0
        loadChapter = { _, _ -> null }
        show()
        compose.waitUntil(waitTimeoutMs) {
            list.layoutInfo.visibleItemsInfo.any { it.index == 0 && it.size > 200 }
        }
        compose.runOnIdle {
            val first = list.layoutInfo.visibleItemsInfo.first { it.index == 0 }
            assertTrue("placeholder height=${first.size}px", first.size > 200)
        }
    }

    /**
     * 解码失败不能写成空缓存：旧实现把空串写进 rawChapterTextCache，该章整场会话都渲染成
     * 空条目、且不再重试；现在失败不落缓存，后续重试成功要能正常显示。
     */
    @Test fun chapterThatFailsToDecodeIsRetriedAndRendersWhenItSucceedsLater() {
        val attempts = ConcurrentHashMap<Int, Int>()
        loadChapter = { index, _ ->
            val attempt = attempts.merge(index, 1, Int::plus) ?: 1
            if (attempt <= 2) null else text
        }
        show()
        compose.waitUntil(waitTimeoutMs) {
            list.layoutInfo.visibleItemsInfo.any { it.index == 1 && it.size > 2_000 }
        }
    }

    /**
     * 解码卡住时恢复流程仍要有界收尾（旧实现会一直等，表现为滚不动 / 卡死），
     * 而且迟到的解码结果仍要渲染出来。
     */
    @Test fun restoreFinishesWhileDecodeIsPendingAndLateTextStillLands() {
        val decodeGate = CompletableDeferred<Unit>()
        loadChapter = { _, _ ->
            runBlocking { decodeGate.await() }
            text
        }
        show()
        compose.waitUntil(waitTimeoutMs) { restored }
        compose.runOnIdle {
            val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 1 }
            assertNotNull("restore should still land on the target chapter", item)
            assertTrue("chapter size=${item!!.size}", item.size < 2_000)
        }
        decodeGate.complete(Unit)
        compose.waitUntil(waitTimeoutMs) {
            list.layoutInfo.visibleItemsInfo.any { it.index == 1 && it.size > 2_000 }
        }
    }

    /**
     * 恢复定位期间用户自己拖动：必须让位给用户，不能把位置拉回目标章顶部。
     */
    @Test fun restoreYieldsToUserDragInsteadOfYankingBack() {
        val decodeGate = CompletableDeferred<Unit>()
        loadChapter = { _, _ ->
            runBlocking { decodeGate.await() }
            text
        }
        show()
        // 先让首帧真的布局出来再拖，仍在解码门未开、恢复未完成的窗口内。
        compose.waitUntil(waitTimeoutMs) {
            runCatching { list.layoutInfo.viewportSize.width > 0 && composeRoot.height > 0 }.getOrDefault(false)
        }
        compose.waitForIdle()
        compose.onRoot().performTouchInput {
            down(Offset(centerX, centerY + 60f))
            repeat(4) { moveBy(Offset(0f, -30f), delayMillis = 60) }
            up()
        }
        compose.waitUntil(waitTimeoutMs) { restored }
        compose.waitUntil(waitTimeoutMs) { runCatching { !list.isScrollInProgress }.getOrDefault(false) }
        compose.runOnIdle {
            val index = list.firstVisibleItemIndex
            val offset = list.firstVisibleItemScrollOffset
            assertFalse(
                "restore must not snap back to the target chapter top (index=$index offset=$offset)",
                index == 1 && offset == 0
            )
        }
        decodeGate.complete(Unit)
    }

    /**
     * 正文在本条目之外补拉回来（恢复定位 / 相邻章节预加载）时，条目必须按缓存重新渲染。
     * 条目的 produceState 早就以“失败”结束，不会再跑，只有以缓存为准才能显示出来。
     */
    @Test fun chapterDecodedOutsideTheItemStillRenders() {
        var decodeAllowed = false
        // 其它章节用短正文，目标章用长正文：这样“占位 / 已渲染”能靠条目高度区分
        // （占位高度取全书典型高度，目标章一旦渲染出来会明显高得多）。
        val shortText = "Short chapter body."
        loadChapter = { index, _ ->
            when {
                index != 1 -> shortText
                decodeAllowed -> text
                else -> null
            }
        }
        show()
        compose.waitUntil(waitTimeoutMs) { restored }
        compose.runOnIdle {
            val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 1 }
            assertTrue("chapter should still be a placeholder, size=${item?.size}", item == null || item.size < 2_000)
        }
        decodeAllowed = true
        compose.runOnIdle { requests.tryEmit(ContinuousScrollRequest(1, characterOffset = 0)) }
        compose.waitUntil(waitTimeoutMs) {
            list.layoutInfo.visibleItemsInfo.any { it.index == 1 && it.size > 2_000 }
        }
    }
}

/** Robolectric has no window Surface for PixelCopy. Only the magnifier window is
 * stubbed; touch dispatch, native word selection, handles and menu state stay real. */
@org.robolectric.annotation.Implements(android.widget.Magnifier::class)
@Suppress("UnusedParameter")
class ContinuousSelectionMagnifierShadow {
    @org.robolectric.annotation.Implementation
    fun show(sourceX: Float, sourceY: Float) = Unit
    @org.robolectric.annotation.Implementation
    fun show(sourceX: Float, sourceY: Float, magnifierX: Float, magnifierY: Float) = Unit
    @org.robolectric.annotation.Implementation
    fun update() = Unit
    @org.robolectric.annotation.Implementation
    fun dismiss() = Unit
}
