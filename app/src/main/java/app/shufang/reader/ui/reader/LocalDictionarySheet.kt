@file:Suppress(
    "FunctionNaming",
    "MagicNumber",
    "LongMethod",
    "CyclomaticComplexMethod",
    "TooManyFunctions",
    "UnusedParameter",
    "LongParameterList",
    "ReturnCount",
    "NestedBlockDepth",
    "ComplexCondition",
    "UnusedPrivateMember"
)

package app.shufang.reader.ui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shufang.reader.R
import app.shufang.reader.dictionary.*
import app.shufang.reader.translation.TranslationResultCard
import app.shufang.reader.translation.TranslationState
import app.shufang.reader.ui.animation.VisualMotion.tween
import app.shufang.reader.ui.components.ConfigurableBottomSheetBackHandler
import app.shufang.reader.ui.components.adaptiveSheetFrame
import app.shufang.reader.ui.components.animateBottomSheetIn
import app.shufang.reader.ui.components.animateBottomSheetOut
import app.shufang.reader.ui.components.materialBottomSheetMotion
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalAppTheme
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiProgressBar

/**
 * Foreign-language mode hooks of the dictionary sheet. [autoRecord] adds every looked-up word
 * to the vocabulary book; otherwise the sheet offers a manual "add" action behind [requireAccess].
 */
class DictionaryVocabularyOptions(
    val autoRecord: Boolean,
    val lookupContext: () -> app.shufang.reader.vocabulary.VocabularyLookupContext,
    val requireAccess: ((() -> Unit) -> Unit),
    val onOpenVocabulary: () -> Unit
)

@Composable
fun LocalDictionarySheet(query: String?, glassBackdrop: Backdrop?, forceSolid: Boolean,
    onDismiss: () -> Unit, onExternal: () -> Unit, onWebSearch: () -> Unit,
    vocabulary: DictionaryVocabularyOptions? = null,
    viewModel: DictionaryViewModel = hiltViewModel()) {
    if (query == null) return
    val result by viewModel.lookup.collectAsState()
    val translation by viewModel.translation.collectAsState()
    val personalEntries by viewModel.personalEntries.collectAsState(initial = emptyList())
    val personalKey = remember(query) { personalDictionaryKey(query) }
    val personalEntry = personalEntries.firstOrNull { it.normalized == personalKey }
    var personalEditor by remember(query) { mutableStateOf<Pair<String, String?>?>(null) }
    LaunchedEffect(query) { viewModel.search(query) }
    DisposableEffect(Unit) { onDispose { viewModel.stopSearch() } }
    val vocabularyBar: (@Composable () -> Unit)? = vocabulary?.let { options ->
        rememberDictionaryVocabularyBar(query, result, translation, options)
    }
    val editPersonalEntry = if (personalKey == null) null else {
        {
            personalEditor = (personalEntry?.headword ?: query.trim().replace(Regex("\\s+"), " ")) to personalEntry?.definition
        }
    }
    LocalDictionarySheetContent(query, result, glassBackdrop, forceSolid, onDismiss, onExternal, onWebSearch,
        translation = translation, onRetryTranslation = viewModel::retryTranslation,
        vocabularyBar = vocabularyBar, editPersonalEntry = editPersonalEntry,
        showingPersonalEditor = personalEditor != null) { descriptors, popupBackdrop, dismiss ->
        DictionarySourceDialog(descriptors, viewModel.repository, backdrop = popupBackdrop ?: glassBackdrop, onDismiss = dismiss)
    }
    personalEditor?.let { (headword, definition) ->
        PersonalDictionaryEditor(headword, definition, onDismiss = { personalEditor = null }, onSave = viewModel::savePersonalEntry)
    }
}

/** Records the lookup once per query (re-searches after dictionary changes must not count twice). */
@Composable
private fun rememberDictionaryVocabularyBar(
    query: String,
    result: DictionaryLookupResult?,
    translation: TranslationState,
    options: DictionaryVocabularyOptions
): (@Composable () -> Unit)? {
    val vocabularyViewModel: app.shufang.reader.vocabulary.VocabularyReaderViewModel = hiltViewModel()
    val receipt by vocabularyViewModel.receipt.collectAsState()
    val key = remember(query) { app.shufang.reader.vocabulary.WordMatcher.vocabularyKey(query) }
    var recordedQuery by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) { if (recordedQuery != query) vocabularyViewModel.clearReceipt() }
    LaunchedEffect(query, result, options.autoRecord) {
        val lookup = result ?: return@LaunchedEffect
        val hasPersonalResult = lookup.results.any { it.dictionary.id == PERSONAL_DICTIONARY_ID }
        if (options.autoRecord && key != null && recordedQuery != query && (!lookup.queryBlocked || hasPersonalResult)) {
            recordedQuery = query
            vocabularyViewModel.record(query, lookup, options.lookupContext())
        }
    }
    val current = receipt?.takeIf { it.normalized == key }
    LaunchedEffect(translation, current) {
        val text = (translation as? TranslationState.Success)?.text
        if (text != null && current != null) vocabularyViewModel.applyAiFallback(current.normalized, text)
    }
    if (key == null) return null
    return {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (current != null) {
                ControlIcon(AppIcons.Check, null, Modifier.size(16.dp), tint = AppColors.Accent)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.dictionary_vocabulary_added), fontSize = AppType.BodySmall,
                    color = AppColors.TextSecondary, modifier = Modifier.weight(1f))
                DictionaryVocabularyChip(stringResource(R.string.dictionary_vocabulary_undo)) {
                    vocabularyViewModel.undo(current)
                }
                Spacer(Modifier.width(8.dp))
                DictionaryVocabularyChip(stringResource(R.string.dictionary_vocabulary_open), options.onOpenVocabulary)
            } else if (!options.autoRecord && result != null) {
                Spacer(Modifier.weight(1f))
                DictionaryVocabularyChip(stringResource(R.string.dictionary_vocabulary_add)) {
                    options.requireAccess {
                        recordedQuery = query
                        vocabularyViewModel.record(query, result, options.lookupContext())
                    }
                }
            }
        }
    }
}

@Composable
private fun DictionaryVocabularyChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(AppRoundedCornerShape(12.dp))
            .pressClickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = AppColors.Accent)
    }
}

@Composable
internal fun LocalDictionarySheetContent(query: String, result: DictionaryLookupResult?, glassBackdrop: Backdrop?, forceSolid: Boolean,
    onDismiss: () -> Unit, onExternal: () -> Unit, onWebSearch: () -> Unit,
    translation: TranslationState = TranslationState.Hidden,
    onRetryTranslation: () -> Unit = {},
    vocabularyBar: (@Composable () -> Unit)? = null,
    editPersonalEntry: (() -> Unit)? = null,
    showingPersonalEditor: Boolean = false,
    sourceDialog: @Composable (List<DictionaryDescriptor>, Backdrop?, () -> Unit) -> Unit) {
    val context = LocalContext.current
    var detailId by remember(query) { mutableStateOf<String?>(null) }
    var showSource by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val offset = remember { Animatable(1f) }
    val motion = LocalMotionEnabled.current && !LocalEInkMode.current
    val listState = rememberLazyListState()
    val detailState = rememberLazyListState()
    LaunchedEffect(query, result) { listState.scrollToItem(0) }
    val popupBackdrop = rememberLayerBackdrop()
    val capturePopupBackdrop = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    LaunchedEffect(query) { if (motion) offset.animateBottomSheetIn() else offset.snapTo(0f) }
    LaunchedEffect(closing) { if (closing) { if (motion) offset.animateBottomSheetOut() else offset.snapTo(1f); onDismiss() } }
    val backProgress = key(detailId) {
        ConfigurableBottomSheetBackHandler(enabled = !showSource && !showingPersonalEditor) {
            if (detailId != null) detailId = null else closing = true
        }
    }
    val detail = result?.results?.firstOrNull { it.dictionary.id == detailId }
    LaunchedEffect(detailId) { detailState.scrollToItem(0) }
    val pageId = detailId
    val headerTitle = if (pageId == null) query else detail?.dictionary?.name ?: stringResource(R.string.menu_dictionary)

    Box(Modifier.fillMaxSize().then(if (capturePopupBackdrop) Modifier.layerBackdrop(popupBackdrop) else Modifier)) {
        Box(
            Modifier.fillMaxSize()
                .background(AppColors.Scrim.copy(alpha = 0.20f * (1f - offset.value.coerceIn(0f, 1f))))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { closing = true }
        )
        Box(
            adaptiveSheetFrame(heightFraction = 0.70f)
                .materialBottomSheetMotion(offset.value, if (detailId == null) backProgress else 0f)
                .clip(AppRoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(AppColors.CardBg)
        ) {
            Column(
                Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp)
            ) {
                AppleSheetGrabber(Modifier.align(Alignment.CenterHorizontally))
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SheetCircleButton(
                        icon = if (pageId == null) AppIcons.X else AppIcons.ArrowLeft,
                        contentDescription = if (pageId == null) stringResource(R.string.close)
                        else stringResource(R.string.dictionary_back_results),
                        onClick = { if (pageId == null) closing = true else detailId = null }
                    )
                    AnimatedContent(
                        targetState = pageId,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                        transitionSpec = { dictionaryPageTransition(initialState != null, targetState != null, motion).using(null) },
                        label = "dictionaryHeader"
                    ) { id ->
                        Text(
                            text = if (id == null) query else result?.results?.firstOrNull { it.dictionary.id == id }
                                ?.dictionary?.name ?: stringResource(R.string.menu_dictionary),
                            color = AppColors.TextPrimary,
                            fontSize = AppType.Headline,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (result != null && editPersonalEntry != null &&
                        (pageId == null || pageId == PERSONAL_DICTIONARY_ID)) {
                        val addEntryLabel = stringResource(R.string.personal_dictionary_add_entry)
                        Box(
                            modifier = Modifier
                                .height(44.dp)
                                .widthIn(min = 44.dp)
                                .clip(AppRoundedCornerShape(22.dp))
                                .background(AppColors.BgGray)
                                .pressClickable(onClickLabel = addEntryLabel, onClick = editPersonalEntry)
                                .semantics(mergeDescendants = true) {}
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = addEntryLabel,
                                fontSize = AppType.BodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = AppColors.TextPrimary,
                                maxLines = 1
                            )
                        }
                    } else if (pageId != null) {
                        SheetCircleButton(
                            icon = AppIcons.X,
                            contentDescription = stringResource(R.string.close),
                            onClick = { closing = true }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (detailId == null) vocabularyBar?.invoke()
                if (result == null) {
                    MochiProgressBar(
                        modifier = Modifier.fillMaxWidth(),
                        color = AppColors.Accent,
                        trackColor = AppColors.BgGray,
                        height = 3.dp
                    )
                    Spacer(Modifier.height(6.dp))
                }
                AnimatedContent(
                    targetState = detailId,
                    modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                    transitionSpec = { dictionaryPageTransition(initialState != null, targetState != null, motion).using(null) },
                    label = "dictionaryPage"
                ) { id ->
                    if (id == null) {
                        Column(Modifier.fillMaxSize()) {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth().testTag("dictionary-results"),
                                state = listState
                            ) {
                                items(result?.results.orEmpty(), key = { it.dictionary.id }) { hit ->
                                    DictionaryResultRow(hit) { detailId = hit.dictionary.id }
                                    InsetHairline(startIndent = 0.dp)
                                }
                                if (result != null && result.results.isEmpty()) item {
                                    Text(
                                        stringResource(when {
                                            result.filtered -> R.string.dictionary_all_filtered
                                            result.enabledCount == 0 -> R.string.dictionary_no_installed
                                            else -> R.string.dictionary_no_result
                                        }),
                                        modifier = Modifier.padding(vertical = 20.dp),
                                        color = AppColors.TextSecondary,
                                        fontSize = AppType.Body
                                    )
                                }
                                if (result?.failedDictionaries?.isNotEmpty() == true) item {
                                    Text(stringResource(R.string.dictionary_lookup_failed),
                                        color = AppColors.TextSecondary, fontSize = AppType.BodySmall,
                                        modifier = Modifier.padding(vertical = 8.dp))
                                }
                                if (translation != TranslationState.Hidden) item(key = "ai-translation") {
                                    Box(Modifier.padding(vertical = 10.dp)) {
                                        TranslationResultCard(translation, onRetryTranslation)
                                    }
                                }
                                item {
                                    Column(Modifier.padding(vertical = 10.dp)) {
                                        DictionaryDisclaimerFooter { showSource = true }
                                    }
                                }
                            }
                            InsetHairline(startIndent = 0.dp)
                            DictionaryAction(stringResource(R.string.dictionary_web), AppIcons.Globe, onWebSearch)
                            InsetHairline(startIndent = 0.dp)
                            DictionaryAction(stringResource(R.string.dictionary_external), AppIcons.BookOpen, onExternal)
                            InsetHairline(startIndent = 0.dp)
                            DictionaryAction(stringResource(R.string.dictionary_manage), AppIcons.Gear) {
                                openDictionarySettings(context)
                            }
                        }
                    } else {
                        val selected = result?.results?.firstOrNull { it.dictionary.id == id }
                        LazyColumn(Modifier.fillMaxSize(), state = detailState) {
                            val isPersonal = id == PERSONAL_DICTIONARY_ID
                            items(selected?.entries.orEmpty(), key = { it.id }) { entry ->
                                DictionaryEntryContent(entry, numberSenses = !isPersonal)
                                InsetHairline(startIndent = 0.dp)
                            }
                            if (selected?.partiallyFiltered == true && selected.entries.none { it.partiallyFiltered }) item {
                                Text(stringResource(R.string.dictionary_partial_filtered), fontSize = AppType.Caption,
                                    color = AppColors.TextSecondary, modifier = Modifier.padding(vertical = 8.dp))
                            }
                            if (result != null && selected == null) item {
                                Text(stringResource(R.string.dictionary_all_filtered), color = AppColors.TextSecondary)
                            }
                            if (!isPersonal) item {
                                Column(Modifier.padding(vertical = 10.dp)) {
                                    DictionaryDisclaimerFooter { showSource = true }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showSource) {
        val descriptors = detail?.let { listOf(it.dictionary) }
            ?: result?.results?.map { it.dictionary }?.filter { it.id != PERSONAL_DICTIONARY_ID }.orEmpty()
        sourceDialog(descriptors, popupBackdrop.takeIf { capturePopupBackdrop }) { showSource = false }
    }
}

@Composable
private fun DictionaryResultRow(hit: DictionaryResult, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .pressClickable(onClickLabel = hit.dictionary.name, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val first = hit.entries.firstOrNull() ?: return@Column
        Text(first.headword, color = AppColors.TextPrimary, fontSize = AppType.Section, fontWeight = FontWeight.Bold)
        if (first.pronunciation.isNotBlank()) {
            Text(first.pronunciation, fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
        }
        Text(
            hit.entries.flatMap { it.senses }.take(2).joinToString("\n") {
                if (it.partOfSpeech.isBlank()) it.definition else "${it.partOfSpeech}  ${it.definition}"
            },
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            fontSize = AppType.Body,
            color = AppColors.TextPrimary
        )
        Text(hit.dictionary.name, fontSize = AppType.Caption, color = AppColors.TextSecondary)
        if (hit.partiallyFiltered) {
            Text(stringResource(R.string.dictionary_partial_filtered), fontSize = AppType.Caption,
                color = AppColors.TextSecondary)
        }
    }
}

private fun dictionaryPageTransition(fromDetail: Boolean, toDetail: Boolean, motion: Boolean) =
    if (!motion) {
        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
    } else if (!fromDetail && toDetail) {
        (slideInHorizontally(tween(280), initialOffsetX = { it }) + fadeIn(tween(280))) togetherWith
            (slideOutHorizontally(tween(280), targetOffsetX = { -it }) + fadeOut(tween(280)))
    } else {
        (slideInHorizontally(tween(280), initialOffsetX = { -it }) + fadeIn(tween(280))) togetherWith
            (slideOutHorizontally(tween(280), targetOffsetX = { it }) + fadeOut(tween(280)))
    }

@Composable
private fun DictionaryAction(text: String, icon: ImageVector, action: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).pressClickable(onClickLabel = text, onClick = action)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ControlIcon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = AppColors.TextSecondary)
        Text(text, color = AppColors.TextSecondary, fontSize = AppType.Body)
    }
}

@Composable
internal fun DictionaryEntryContent(entry: DictionaryEntry, numberSenses: Boolean = true) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(entry.headword, fontSize = AppType.Section, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
        if (entry.pronunciation.isNotBlank()) Text(entry.pronunciation, color = AppColors.TextSecondary, fontSize = AppType.BodySmall)
        if (entry.kind.isNotBlank()) Text(entry.kind, color = AppColors.TextSecondary, fontSize = AppType.Caption)
        entry.senses.forEachIndexed { index, sense ->
            if (sense.partOfSpeech.isNotBlank()) Text(sense.partOfSpeech, color = AppColors.TextSecondary, fontSize = AppType.BodySmall)
            Text(if (numberSenses) "${index + 1}. ${sense.definition}" else sense.definition,
                color = AppColors.TextPrimary, fontSize = AppType.Body)
            sense.examples.forEach { example ->
                Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(example.text, color = AppColors.TextPrimary, fontSize = AppType.BodySmall)
                    if (example.translation.isNotBlank()) {
                        Text(example.translation, color = AppColors.TextSecondary, fontSize = AppType.BodySmall)
                    }
                }
            }
            if (sense.related.isNotEmpty()) {
                Text(sense.related.joinToString(" · "), color = AppColors.TextSecondary, fontSize = AppType.BodySmall)
            }
        }
        if (entry.partiallyFiltered) {
            Text(stringResource(R.string.dictionary_partial_filtered), fontSize = AppType.Caption,
                color = AppColors.TextSecondary)
        }
        if (entry.sourceUrl.startsWith("https://")) Text(stringResource(R.string.dictionary_entry_source),
            modifier = Modifier.pressClickable {
                app.shufang.reader.util.AppBrowser.open(context, entry.sourceUrl)
            }.padding(vertical = 10.dp), fontSize = AppType.Caption, color = AppColors.TextSecondary)
    }
}
