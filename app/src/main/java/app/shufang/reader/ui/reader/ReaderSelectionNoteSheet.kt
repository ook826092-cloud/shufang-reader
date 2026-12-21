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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.ui.components.AnnotationTagChips
import app.shufang.reader.ui.components.AnnotationTagSheet
import app.shufang.reader.ui.components.ConfigurableBottomSheetBackHandler
import app.shufang.reader.ui.components.LiquidGlassSurface
import app.shufang.reader.ui.components.ReconcileAnnotationTagDraft
import app.shufang.reader.ui.components.adaptiveSheetFrame
import app.shufang.reader.ui.components.animateBottomSheetIn
import app.shufang.reader.ui.components.animateBottomSheetOut
import app.shufang.reader.ui.components.ios26GlassBase
import app.shufang.reader.ui.components.ios26GlassHighlight
import app.shufang.reader.ui.components.materialBottomSheetMotion
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.LocalLiquidGlassCapability
import com.kyant.backdrop.Backdrop
import ui.feice.mochi.basic.MochiProgressBar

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
    quoteText: String? = null,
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
            quoteText = quoteText,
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
    quoteText: String?,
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
                .background(AppColors.Scrim.copy(alpha = 0.22f * (1f - sheetOffset.value.coerceIn(0f, 1f))))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                    if (draft?.busy != true) isClosing = true
                }
        )
        val sheetShape = AppRoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        val darkSheet = LocalIsDarkTheme.current
        val eInk = LocalEInkMode.current
        val forceGlassSheet = !eInk && LocalLiquidGlassCapability.current.supported
        LiquidGlassSurface(
            forceGlass = forceGlassSheet,
            controlEdge = forceGlassSheet,
            interactive = false,
            shape = sheetShape,
            fallbackColor = if (eInk) AppColors.CardBg else ios26GlassBase(),
            backdrop = glassBackdrop,
            contentScrimColor = if (eInk) {
                Color.Transparent
            } else if (forceSolid) {
                if (darkSheet) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.14f)
            } else {
                ios26GlassHighlight()
            },
            forceFallback = eInk,
            modifier = adaptiveSheetFrame(
                heightFraction = if (draft == null) 0.9f else null,
                maxHeight = if (draft != null) 560.dp else 440.dp,
                maxWidth = 600.dp
            ).materialBottomSheetMotion(
                entryOffset = sheetOffset.value,
                predictiveBackProgress = predictiveBackProgress
            )
        ) {
            // 完整 imePadding 已在根 Box 上，键盘弹出时整张玻璃纸面自动上浮，绝不吞字。
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp)
            ) {
                AppleSheetGrabber(Modifier.align(Alignment.CenterHorizontally))
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    SheetCircleButton(
                        icon = AppIcons.X,
                        contentDescription = stringResource(R.string.cancel),
                        onClick = { if (draft?.busy != true) isClosing = true },
                        containerColor = AppColors.BgGray.copy(alpha = 0.9f)
                    )
                    Text(
                        text = title ?: stringResource(R.string.reader_notes),
                        fontSize = AppType.Headline,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.TextPrimary,
                        textAlign = TextAlign.Center,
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
                if (!quoteText.isNullOrBlank()) {
                    // iOS 备忘录质感摘录条：3dp Apple 蓝细竖线 + 最多三行优雅预览，不占大片空间。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 12.dp)
                            .clip(AppRoundedCornerShape(16.dp))
                            .background(AppColors.BgGray.copy(alpha = 0.66f))
                            .height(IntrinsicSize.Min)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(AppRoundedCornerShape(1.5.dp))
                                .background(AppColors.Accent)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = quoteText.trim(),
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = AppColors.TextSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.weight(1f, fill = draft == null).verticalScroll(rememberScrollState())) {
                    if (draft != null) {
                        val activeSlot = readerHighlightSlotForColor(draft.color)
                        Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                            Text(
                                text = stringResource(R.string.note_sheet_color_label),
                                fontSize = AppType.Footnote,
                                color = AppColors.TextSecondary,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ReaderHighlightPalette.forEachIndexed { index, (_, swatch) ->
                                    val selected = activeSlot == index
                                    val label = stringResource(R.string.note_tool_color, index + 1)
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .semantics {
                                                contentDescription = label
                                                this.selected = selected
                                            }
                                            .pressClickable(enabled = draft.busy != true) {
                                                draft.color = readerHighlightColorReference(index, draft.type)
                                                if (draft.type == "frame" || draft.type == "note") draft.type = "highlight"
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(swatch.copy(alpha = 1f))
                                                .then(
                                                    if (selected) Modifier.border(2.dp, AppColors.Accent, CircleShape)
                                                    else Modifier.border(0.5.dp, Color.Black.copy(alpha = 0.10f), CircleShape)
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    val inputShape = AppRoundedCornerShape(20.dp)
                    BasicTextField(
                        value = initialText,
                        enabled = draft?.busy != true,
                        onValueChange = onTextChange,
                        textStyle = TextStyle(fontSize = 17.sp, lineHeight = 25.sp, color = AppColors.TextPrimary),
                        cursorBrush = SolidColor(AppColors.Accent),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                                if (initialText.isEmpty()) Text(
                                    placeholder ?: stringResource(R.string.note_input_placeholder),
                                    fontSize = 17.sp, lineHeight = 25.sp, color = AppColors.TextSecondary
                                )
                                inner()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 150.dp, max = 260.dp)
                            .clip(inputShape)
                            .background(AppColors.BgGray.copy(alpha = 0.55f))
                            .border(0.5.dp, AppColors.Divider, inputShape)
                            .onFocusChanged { if (it.isFocused) draft?.expanded = false }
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
                    if (draft.busy) MochiProgressBar(Modifier.fillMaxWidth(), color = AppColors.Accent, height = 3.dp)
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
