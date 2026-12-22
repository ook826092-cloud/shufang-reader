@file:Suppress("FunctionNaming", "MagicNumber", "LongMethod", "CyclomaticComplexMethod", "MaxLineLength")

package app.shufang.reader.ui.bookshare

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.domain.model.ActivityDuration
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.repository.BookRepository
import app.shufang.reader.domain.repository.ReadingRepository
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixArrow
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButton
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixButtonStyle
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixCard
import app.shufang.reader.shufang.ui.miuix.ShufangMiuixTheme
import app.shufang.reader.ui.animation.ShimmerBox
import app.shufang.reader.ui.animation.VisualMotion
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.animation.finishWithPush
import app.shufang.reader.ui.components.AppMochiToastHost
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.excerpt.ExcerptDocument
import app.shufang.reader.ui.excerpt.ExcerptImages
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.icons.directionalIcon
import app.shufang.reader.ui.statistics.ReadingFeatureTheme
import app.shufang.reader.ui.statistics.dayTitle
import app.shufang.reader.ui.statistics.insightsDuration
import app.shufang.reader.ui.statistics.insightsMotion
import app.shufang.reader.ui.statistics.readingLocalDate
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.util.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers as CoroutineDispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState

@AndroidEntryPoint
class BookShareActivity : ComponentActivity() {
    @Inject lateinit var manager: DataStoreManager
    override fun attachBaseContext(newBase: Context) { super.attachBaseContext(LocaleHelper.applyLanguage(newBase)) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        setContent { ReadingFeatureTheme(manager) {
            AppMochiToastHost()
            BookSharePage(intent.getStringExtra("date"), onBack = { finishWithPush() })
        } }
    }
    companion object {
        fun start(context: Context, bookId: String, date: LocalDate? = null) {
            context.startActivity(Intent(context, BookShareActivity::class.java).putExtra("bookId", bookId)
                .apply { date?.let { putExtra("date", it.toString()) } })
        }
    }
}

internal data class BookShareInput(val book: Book, val review: String, val rating: Float, val daily: Map<LocalDate, ActivityDuration>)
internal data class BookShareState(val input: BookShareInput? = null, val loading: Boolean = true)
@HiltViewModel
internal class BookShareViewModel @Inject constructor(
    handle: SavedStateHandle, books: BookRepository, repository: ReadingRepository, manager: DataStoreManager
) : ViewModel() {
    private val id = handle.get<String>("bookId").orEmpty()
    val state = combine(
        books.getAllBooks(), repository.getBookDailyActivity(id),
        manager.bookReview(id), manager.bookReviewRating(id)
    ) { library, days, review, rating ->
        BookShareState(library.firstOrNull { it.id == id }?.let { BookShareInput(it, review, rating,
            days.associate { readingLocalDate(it.date) to ActivityDuration(it.readingDuration, it.listeningDuration) }) }, false)
    }.catch { emit(BookShareState(loading = false)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BookShareState())
}

@Composable private fun BookSharePage(initialDate: String?, onBack: () -> Unit, model: BookShareViewModel = hiltViewModel()) {
    val state by model.state.collectAsState()
    val input = state.input
    val context = LocalContext.current; val resources = androidx.compose.ui.platform.LocalResources.current
    var kind by rememberSaveable { mutableStateOf(if (initialDate == null) BookShareKind.REVIEW else BookShareKind.CHECK_IN) }
    var style by rememberSaveable { mutableStateOf(BookShareStyle.SIMPLE) }
    val activeStyle = style.takeIf { it in BookShareEdition.styles } ?: BookShareStyle.SIMPLE
    var dateString by rememberSaveable { mutableStateOf(initialDate ?: LocalDate.now().toString()) }
    val date = runCatching { LocalDate.parse(dateString) }.getOrDefault(LocalDate.now())
    var chooseDate by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val permission = rememberBookShareExportPermission()
    val snapshot = remember(input, date) { input?.let {
        createBookShareSnapshot(it.book, it.review, it.rating, it.daily, date, LocalDate.now())
    } }
    val valid = snapshot?.let { shareHasContent(it, kind) } == true
    val document by key(snapshot, kind, activeStyle, retry) { produceState<ExcerptDocument?>(null) {
        value = null; failed = false
        if (snapshot != null && valid) try {
            value = withContext(CoroutineDispatchers.Default) { BookShareRenderer.prepare(context, snapshot, kind, activeStyle) }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
        catch (_: OutOfMemoryError) { failed = true }
    } }
    fun export(share: Boolean) {
        val rendered = document ?: return
        if (busy || failed) return
        busy = true
        scope.launch {
            try {
                val uri = withContext(CoroutineDispatchers.IO) { ExcerptImages.write(context, rendered, share, "SHUFANG_book_") }
                if (share) context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"; putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newUri(context.contentResolver, "Shufang", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }, resources.getString(R.string.insights_share)))
                else AppToastBus.show(resources.getString(R.string.insights_saved))
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { AppToastBus.show(resources.getString(R.string.insights_export_failed), long = true) }
            catch (_: OutOfMemoryError) { AppToastBus.show(resources.getString(R.string.insights_export_failed), long = true) }
            finally { busy = false }
        }
    }
    val canExport = document != null && valid && !busy && !failed
    Box(Modifier.fillMaxSize().background(AppColors.PageBg)) {
        ShufangMiuixTheme {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
                        .heightIn(min = 52.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MochiBarIconButton(onClick = onBack) {
                        ControlIcon(
                            imageVector = directionalIcon(AppIcons.ArrowLeft, AppIcons.ArrowRight),
                            contentDescription = stringResource(R.string.back),
                            modifier = Modifier.size(20.dp),
                            tint = AppColors.TextPrimary
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.insights_share_card),
                        color = AppColors.TextPrimary,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = AppSpace.md + 4.dp).padding(bottom = AppSpace.sm),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MochiSegmentedControl(
                        selectedIndex = BookShareKind.entries.indexOf(kind).coerceAtLeast(0),
                        onSelect = { index -> BookShareKind.entries.getOrNull(index)?.let { kind = it } },
                        items = persistentListOf(
                            stringResource(R.string.insights_review_card),
                            stringResource(R.string.insights_check_in)
                        ),
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    // Equal-width chips spanning the same edges as the segmented control above.
                    if (BookShareEdition.styles.size > 1) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BookShareEdition.styles.forEach { value ->
                            ShareStyleChip(
                                value, value == activeStyle, enabled = !busy,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) { style = value }
                        }
                    }
                    if (kind == BookShareKind.CHECK_IN) {
                        ShufangMiuixCard(modifier = Modifier.fillMaxWidth(), cornerRadius = AppRadius.md) {
                            ShufangMiuixArrow(
                                title = stringResource(R.string.insights_select_date),
                                enabled = !busy,
                                showChevron = false,
                                onClick = { chooseDate = true },
                                endContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(dayTitle(date), color = AppColors.TextSecondary, fontSize = AppType.Subhead, maxLines = 1)
                                        ControlIcon(
                                            imageVector = AppIcons.CaretDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = AppColors.TextSecondary
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
                val view: ShareView = when {
                    state.loading -> ShareView.Loading
                    input == null -> ShareView.Message(R.string.insights_load_failed)
                    !valid -> ShareView.Message(R.string.insights_no_day_activity)
                    failed -> ShareView.Failed
                    document != null -> ShareView.Ready(document!!)
                    else -> ShareView.Loading
                }
                val body: @Composable (ShareView) -> Unit = { current ->
                    Box(Modifier.fillMaxSize().padding(horizontal = AppSpace.lg), Alignment.Center) {
                        when (current) {
                            ShareView.Loading -> Box(Modifier.fillMaxWidth(.82f).aspectRatio(.62f).clip(AppRoundedCornerShape(18.dp))) {
                                if (insightsMotion()) {
                                    ShimmerBox(Modifier.fillMaxSize())
                                } else {
                                    Box(Modifier.fillMaxSize().background(AppColors.BgGray))
                                }
                            }
                            is ShareView.Message -> MochiEmptyState(
                                title = stringResource(current.text),
                                icon = {
                                    ControlIcon(
                                        imageVector = AppIcons.Image, contentDescription = null,
                                        modifier = Modifier.size(40.dp), tint = AppColors.TextSecondary
                                    )
                                }
                            )
                            ShareView.Failed -> MochiEmptyState(
                                title = stringResource(R.string.insights_export_failed),
                                icon = {
                                    ControlIcon(
                                        imageVector = AppIcons.ImageBroken, contentDescription = null,
                                        modifier = Modifier.size(40.dp), tint = AppColors.TextSecondary
                                    )
                                },
                                action = {
                                    ShufangMiuixButton(
                                        text = stringResource(R.string.insights_retry),
                                        onClick = { retry++ },
                                        style = ShufangMiuixButtonStyle.Secondary,
                                        minHeight = 44.dp,
                                        cornerRadius = 12.dp
                                    )
                                }
                            )
                            is ShareView.Ready -> ShareDocumentPreview(current.document, Modifier.fillMaxSize().widthIn(max = 520.dp),
                                contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp)) { failed = true }
                        }
                    }
                }
                if (!insightsMotion()) {
                    Box(Modifier.fillMaxWidth().weight(1f)) { body(view) }
                } else AnimatedContent(view, Modifier.fillMaxWidth().weight(1f), transitionSpec = {
                    (fadeIn(VisualMotion.tween(260)) +
                        scaleIn(VisualMotion.spring(dampingRatio = .8f, stiffness = 300f), initialScale = .94f))
                        .togetherWith(fadeOut(VisualMotion.tween(140)) + scaleOut(VisualMotion.tween(140), targetScale = .98f))
                }, contentKey = { (it as? ShareView.Ready)?.document ?: it::class }, label = "sharePreview") { body(it) }
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = AppSpace.md + 4.dp, vertical = AppSpace.md),
                    horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
                    ShufangMiuixButton(
                        onClick = { permission(activeStyle) { export(true) } },
                        enabled = canExport,
                        modifier = Modifier.weight(1f),
                        style = ShufangMiuixButtonStyle.Secondary,
                        minHeight = 48.dp,
                        cornerRadius = 14.dp
                    ) {
                        val tint = MiuixContentColor.current
                        ControlIcon(
                            imageVector = AppIcons.ShareNetwork, contentDescription = null,
                            modifier = Modifier.size(18.dp), tint = tint
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.insights_share), color = tint, fontWeight = FontWeight.SemiBold,
                            fontSize = AppType.Subhead, maxLines = 1)
                        BookShareExportBadge(activeStyle)
                    }
                    ShufangMiuixButton(
                        onClick = { permission(activeStyle) { export(false) } },
                        enabled = canExport,
                        modifier = Modifier.weight(1f),
                        style = ShufangMiuixButtonStyle.Primary,
                        minHeight = 48.dp,
                        cornerRadius = 14.dp
                    ) {
                        val tint = MiuixContentColor.current
                        if (busy) MochiActivityIndicator(size = 16.dp, color = tint)
                        else ControlIcon(
                            imageVector = AppIcons.DownloadSimple, contentDescription = null,
                            modifier = Modifier.size(18.dp), tint = tint
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.insights_save_image), color = tint, fontWeight = FontWeight.SemiBold,
                            fontSize = AppType.Subhead, maxLines = 1)
                        BookShareExportBadge(activeStyle)
                    }
                }
            }
        }
    }
    if (chooseDate) BookShareDateSheet(
        days = input?.daily.orEmpty().filter { it.value.totalDuration > 0 && it.key <= LocalDate.now() }.keys.sortedDescending(),
        selected = date,
        daily = input?.daily.orEmpty(),
        onSelect = { day -> dateString = day.toString(); chooseDate = false },
        onDismiss = { chooseDate = false }
    )
}

@Composable
private fun BookShareDateSheet(
    days: List<LocalDate>,
    selected: LocalDate,
    daily: Map<LocalDate, ActivityDuration>,
    onSelect: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large
    )
    LaunchedEffect(sheetState) { sheetState.show() }
    MochiSheet(
        state = sheetState,
        modifier = modifier,
        onDismiss = onDismiss,
        color = AppColors.WindowBg,
        grabber = true
    ) {
        ShufangMiuixTheme {
            Column(Modifier.fillMaxWidth().weight(1f)) {
                MochiSheetHeader(
                    title = stringResource(R.string.insights_select_date),
                    navigationIcon = {
                        MochiBarIconButton(onClick = { sheetState.hide() }) {
                            ControlIcon(
                                imageVector = AppIcons.X,
                                contentDescription = stringResource(R.string.close),
                                modifier = Modifier.size(18.dp),
                                tint = AppColors.TextPrimary
                            )
                        }
                    }
                )
                if (days.isEmpty()) {
                    Text(
                        stringResource(R.string.no_reading_records),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Footnote,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f).navigationBarsPadding(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(days.size) { index ->
                            val day = days[index]
                            ShufangMiuixCard(modifier = Modifier.fillMaxWidth(), cornerRadius = AppRadius.md) {
                                ShufangMiuixArrow(
                                    title = dayTitle(day),
                                    summary = insightsDuration(daily.getValue(day).totalDuration),
                                    showChevron = false,
                                    onClick = { onSelect(day) },
                                    endContent = {
                                        if (day == selected) {
                                            ControlIcon(
                                                imageVector = AppIcons.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = AppColors.Accent
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private sealed interface ShareView {
    data object Loading : ShareView
    data object Failed : ShareView
    data class Message(val text: Int) : ShareView
    data class Ready(val document: ExcerptDocument) : ShareView
}

@Composable private fun ShareStyleChip(
    style: BookShareStyle, selected: Boolean, enabled: Boolean,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    val swatch = when (style) {
        BookShareStyle.SIMPLE -> Color.White
        BookShareStyle.COVER -> Color(0xFF6E6E73)
        BookShareStyle.TICKET -> AppColors.Accent
    }
    MochiChip(
        label = stringResource(when (style) {
            BookShareStyle.SIMPLE -> R.string.insights_style_simple
            BookShareStyle.COVER -> R.string.insights_style_cover
            BookShareStyle.TICKET -> R.string.insights_style_ticket
        }),
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = {
            Box(Modifier.size(14.dp).clip(CircleShape).background(swatch))
        }
    )
}
