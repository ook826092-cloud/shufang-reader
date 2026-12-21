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
    "ComplexCondition"
)

package app.shufang.reader.ui.reader

import android.annotation.SuppressLint
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.components.AnnotationTagChips
import app.shufang.reader.ui.components.AnnotationTagSheet
import app.shufang.reader.ui.components.ConfigurableBottomSheetBackHandler
import app.shufang.reader.ui.components.ReconcileAnnotationTagDraft
import app.shufang.reader.ui.components.adaptiveSheetFrame
import app.shufang.reader.ui.components.animateBottomSheetIn
import app.shufang.reader.ui.components.animateBottomSheetOut
import app.shufang.reader.ui.components.materialBottomSheetMotion
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import com.kyant.backdrop.Backdrop

/**
 * Note / highlight text sheet with optional tag chips and a draft photo strip.
 * Presenting it inside [ReaderNoteWindow] keeps the reader page mounted behind a separate window.
 */
@SuppressLint("ComposeParameterOrder")
@Composable
internal fun NoteInputSheet(
    visible: Boolean,
    requestClose: Boolean = false,
    glassBackdrop: Backdrop? = null,
    keepReaderViewport: Boolean = false,
    initialText: String,
    onTextChange: (String) -> Unit,
    tags: List<String> = emptyList(),
    availableTags: List<String> = emptyList(),
    onTagsChange: (List<String>) -> Unit = {},
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String? = null,
    placeholder: String? = null,
    footer: String? = null,
    onCreateTag: (suspend (String) -> Unit)? = null,
    editedNote: app.shufang.reader.domain.model.Note? = null,
    saveDraft: (suspend (NoteDraft) -> Unit)? = null
) {
    if (!visible) return

    var windowCloseRequested by remember { mutableStateOf(false) }
    val sheetContent: @Composable () -> Unit = {
        NoteInputSheetContent(
            editedNote = editedNote, saveDraft = saveDraft,
            requestClose = requestClose || windowCloseRequested,
            glassBackdrop = glassBackdrop,
            forceSolid = keepReaderViewport && glassBackdrop == null,
            initialText = initialText,
            onTextChange = onTextChange,
            tags = tags,
            availableTags = availableTags,
            onTagsChange = onTagsChange,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
            title = title,
            placeholder = placeholder,
            footer = footer,
            onCreateTag = onCreateTag
        )
    }
    if (keepReaderViewport) {
        ReaderNoteWindow(onDismissRequest = { windowCloseRequested = true }) {
            sheetContent()
        }
    } else {
        sheetContent()
    }
}

@Composable
private fun NoteInputSheetContent(
    editedNote: app.shufang.reader.domain.model.Note?,
    saveDraft: (suspend (NoteDraft) -> Unit)?,
    requestClose: Boolean,
    glassBackdrop: Backdrop?,
    forceSolid: Boolean,
    initialText: String,
    onTextChange: (String) -> Unit,
    tags: List<String>,
    availableTags: List<String>,
    onTagsChange: (List<String>) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String?,
    placeholder: String?,
    footer: String?,
    onCreateTag: (suspend (String) -> Unit)?
) {
    ReconcileAnnotationTagDraft(tags, onTagsChange)
    val sheetOffset = remember { Animatable(1f) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var isClosing by remember { mutableStateOf(false) }
    var showTagSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val draft = remember { saveDraft?.let { NoteDraft(context.applicationContext, editedNote) } }
    DisposableEffect(draft) { onDispose { draft?.discard() } }
    val predictiveBackProgress = ConfigurableBottomSheetBackHandler {
        if (draft?.expanded == true) draft.expanded = false else if (draft?.busy != true) isClosing = true
    }

    LaunchedEffect(Unit) {
        sheetOffset.snapTo(1f)
        sheetOffset.animateBottomSheetIn()
        focusRequester.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(requestClose, draft?.busy) {
        if (requestClose && !isClosing && draft?.busy != true) isClosing = true
    }
    LaunchedEffect(isClosing) {
        if (isClosing) {
            sheetOffset.animateBottomSheetOut()
            keyboard?.hide()
            onDismiss()
        }
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        Box(
            Modifier.fillMaxSize()
                .background(AppColors.Scrim.copy(alpha = 0.18f * (1f - sheetOffset.value.coerceIn(0f, 1f))))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                    if (draft?.busy != true) isClosing = true
                }
        )
        Box(
            adaptiveSheetFrame(
                heightFraction = if (draft == null) 0.9f else null,
                maxHeight = if (draft != null) 560.dp else 420.dp,
                maxWidth = 600.dp
            )
                .materialBottomSheetMotion(
                    entryOffset = sheetOffset.value,
                    predictiveBackProgress = predictiveBackProgress
                )
                .clip(AppRoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(AppColors.CardBg)
        ) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)
            ) {
                AppleSheetGrabber(Modifier.align(Alignment.CenterHorizontally))
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    SheetCircleButton(
                        icon = AppIcons.X,
                        contentDescription = stringResource(R.string.cancel),
                        onClick = { if (draft?.busy != true) isClosing = true }
                    )
                    Text(
                        text = title ?: stringResource(R.string.reader_notes),
                        fontSize = AppType.Headline,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
                    )
                    SheetCircleButton(
                        icon = AppIcons.Check,
                        contentDescription = stringResource(R.string.confirm),
                        onClick = {
                            if (draft != null && saveDraft != null) {
                                draft.run(scope) {
                                    draft.commit(saveDraft)
                                    onConfirm()
                                    isClosing = true
                                }
                            } else {
                                onConfirm()
                                isClosing = true
                            }
                        },
                        containerColor = AppColors.Accent,
                        contentColor = AppColors.OnAccent
                    )
                }
                Spacer(Modifier.height(AppSpace.md))
                Column(Modifier.weight(1f, fill = draft == null).verticalScroll(rememberScrollState())) {
                    BasicTextField(
                        value = initialText,
                        enabled = draft?.busy != true,
                        onValueChange = onTextChange,
                        textStyle = TextStyle(fontSize = AppType.Body, color = AppColors.TextPrimary),
                        cursorBrush = SolidColor(AppColors.Accent),
                        decorationBox = { inner -> Box {
                            if (initialText.isEmpty()) Text(
                                placeholder ?: stringResource(R.string.note_input_placeholder),
                                fontSize = AppType.Body, color = AppColors.TextSecondary
                            )
                            inner()
                        } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 200.dp)
                            .clip(AppRoundedCornerShape(14.dp)).background(AppColors.BgGray)
                            .padding(14.dp).onFocusChanged { if (it.isFocused) draft?.expanded = false }
                            .focusRequester(focusRequester),
                        maxLines = 10
                    )
                    if (draft != null) NotePhotoStrip(draft.photos, draft)
                    AnnotationTagChips(
                        tags,
                        onEdit = if (draft != null) null else ({ keyboard?.hide(); showTagSheet = true }),
                        modifier = Modifier.padding(top = 8.dp),
                        bleedStart = AppSpace.lg
                    )
                    if (footer != null) {
                        Spacer(Modifier.height(12.dp))
                        Text(footer, fontSize = AppType.Caption, color = AppColors.TextSecondary)
                    }
                }
                if (draft != null) {
                    if (draft.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = AppColors.Accent)
                    NoteTools(draft, forceSolid) { showTagSheet = true }
                }
            }
        }
        if (showTagSheet) {
            AnnotationTagSheet(
                selected = tags,
                onCreate = onCreateTag,
                backdrop = glassBackdrop,
                available = availableTags,
                onSave = { onTagsChange(it) },
                onDismiss = { showTagSheet = false }
            )
        }
    }
}
