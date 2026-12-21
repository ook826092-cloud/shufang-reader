@file:Suppress(
    "FunctionNaming",
    "LongMethod",
    "LongParameterList",
    "MagicNumber",
    "MaxLineLength",
    "TooManyFunctions",
    "CyclomaticComplexMethod",
    "UnusedParameter",
    "DEPRECATION"
)

package app.shufang.reader.shufang.feature.markdowneditor

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownToolbarCommand.BOLD
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownToolbarCommand.BULLET_LIST
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownToolbarCommand.HEADING
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownToolbarCommand.INLINE_CODE
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownToolbarCommand.ITALIC
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownToolbarCommand.LINK
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownToolbarCommand.QUOTE
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownToolbarCommand.TASK_LIST
import app.shufang.reader.ui.bookshelf.ShelfCircleButton
import app.shufang.reader.ui.bookshelf.ShelfHairline
import app.shufang.reader.ui.bookshelf.ShelfPageHeader
import app.shufang.reader.ui.bookshelf.ShelfTextButton
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.components.AppBottomSheet
import app.shufang.reader.ui.components.AppDialogAction
import app.shufang.reader.ui.components.AppDialogActionRole
import app.shufang.reader.ui.components.AppDialogActions
import app.shufang.reader.ui.components.AppSheetHeader
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.appSheetMaxHeight
import app.shufang.reader.ui.components.appSheetPadding
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import java.util.UUID
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSegmentedControl

private const val DRAFT_DEBOUNCE_MILLIS = 800L

private enum class SaveKind { SAVE, EXPORT }
private enum class PendingConfirm { EXIT, NEW_DOCUMENT, OPEN_DOCUMENT }

/**
 * 原生 Markdown 编辑器主屏：顶部「编辑 / 预览」切换开关 + 编辑态原生 Compose 输入与苹果风工具栏
 * + 预览态只读 md-engine WebView。零裸 M3 控件、零系统 Toast、圆角/阴影克制。
 */
@Composable
internal fun MarkdownEditorScreen(
    initialUri: Uri?,
    initialText: String?,
    initialTitle: String?,
    initialDraftKey: String,
    returnResult: Boolean,
    isDark: Boolean,
    onFinish: () -> Unit,
    onResult: (String, Uri?) -> Unit,
    modifier: Modifier = Modifier,
    addToLibrary: Boolean = false,
    onAddSavedDocument: (suspend (Uri, String) -> Boolean)? = null
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val draftStore = remember { MarkdownDraftStore(context) }
    val engine = remember {
        MarkdownEditorEngine(
            initialText = initialText.orEmpty(),
            savedText = initialText.orEmpty()
        )
    }
    var state by remember { mutableStateOf(engine.state) }
    var fieldValue by remember {
        mutableStateOf(TextFieldValue(initialText.orEmpty(), TextRange(0)))
    }
    var documentUri by remember { mutableStateOf(initialUri) }
    var documentTitle by remember { mutableStateOf(initialTitle.orEmpty()) }
    var draftKey by remember { mutableStateOf(initialDraftKey) }
    var isLoading by remember { mutableStateOf(initialUri != null && initialText == null) }
    var showMenu by remember { mutableStateOf(false) }
    var confirmAction by remember { mutableStateOf<PendingConfirm?>(null) }
    var pendingAfterSave by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingSaveKind by remember { mutableStateOf(SaveKind.SAVE) }
    var pendingDraft by remember { mutableStateOf<MarkdownDraft?>(null) }
    var draftPersisted by remember { mutableStateOf(false) }
    var draftCheckedKey by remember { mutableStateOf<String?>(null) }
    var addedToLibrary by remember { mutableStateOf(false) }

    val defaultUntitled = stringResource(R.string.md_editor_untitled)
    val displayTitle = documentTitle.ifBlank { defaultUntitled }

    fun deleteDraftAsync(key: String) {
        scope.launch { withContext(Dispatchers.IO) { draftStore.delete(key) } }
    }

    fun finishNow() {
        if (returnResult) onResult(engine.state.text, documentUri)
        onFinish()
    }

    fun requestExit() {
        when (engine.requestExit()) {
            MarkdownExitRequest.ALLOW -> finishNow()
            MarkdownExitRequest.CONFIRM_UNSAVED -> confirmAction = PendingConfirm.EXIT
        }
    }

    fun startNewDocument() {
        documentUri = null
        documentTitle = ""
        draftKey = "new:" + UUID.randomUUID()
        draftPersisted = false
        pendingDraft = null
        draftCheckedKey = null
        engine.loadDocument("", "")
        state = engine.state
        fieldValue = TextFieldValue("", TextRange(0))
        confirmAction = null
    }

    fun switchMode(index: Int) {
        val target = if (index == 0) MarkdownEditorMode.EDIT else MarkdownEditorMode.PREVIEW
        if (target == state.mode) return
        if (target == MarkdownEditorMode.PREVIEW) {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
        }
        engine.setMode(target)
        state = engine.state
        if (target == MarkdownEditorMode.EDIT) {
            fieldValue = TextFieldValue(state.text, TextRange(state.selectionStart, state.selectionEnd))
        }
    }

    fun applyCommand(command: MarkdownToolbarCommand) {
        if (engine.perform(command)) {
            state = engine.state
            fieldValue = TextFieldValue(state.text, TextRange(state.selectionStart, state.selectionEnd))
        }
    }

    fun applyUndo() {
        if (engine.undo()) {
            state = engine.state
            fieldValue = TextFieldValue(state.text, TextRange(state.selectionStart, state.selectionEnd))
        }
    }

    fun applyRedo() {
        if (engine.redo()) {
            state = engine.state
            fieldValue = TextFieldValue(state.text, TextRange(state.selectionStart, state.selectionEnd))
        }
    }

    fun onEditorValueChange(value: TextFieldValue) {
        fieldValue = value
        if (engine.onTextChanged(value.text, value.selection.min, value.selection.max)) {
            state = engine.state
        }
    }

    fun commitSave(uri: Uri, kind: SaveKind) {
        val snapshotText = engine.state.text
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val written = MarkdownDocumentIo.write(context, uri, snapshotText)
                if (written) {
                    MarkdownDocumentIo.takePersistablePermissions(context, uri)
                    draftStore.delete(draftKey)
                }
                written
            }
            if (ok) {
                val name = withContext(Dispatchers.IO) { MarkdownDocumentIo.displayName(context, uri) }
                if (kind == SaveKind.SAVE || documentUri == null) {
                    documentUri = uri
                    if (name != null) documentTitle = name
                    engine.markSaved()
                    state = engine.state
                    draftPersisted = false
                    if (returnResult) onResult(engine.state.text, uri)
                }
                var addedNow = false
                val shouldAddToLibrary = kind == SaveKind.SAVE && addToLibrary && !addedToLibrary
                val addDocument = onAddSavedDocument
                if (shouldAddToLibrary && addDocument != null) {
                    val shelfTitle = displayTitle
                    addedNow = withContext(Dispatchers.IO) {
                        runCatching { addDocument(uri, shelfTitle) }.getOrDefault(false)
                    }
                    if (addedNow) addedToLibrary = true
                }
                val shownName = name ?: MarkdownFileNames.suggestedFileName(displayTitle)
                if (kind == SaveKind.EXPORT) {
                    AppToastBus.show(resources.getString(R.string.md_editor_exported_toast, shownName))
                } else {
                    AppToastBus.show(resources.getString(
                        if (addedNow) R.string.md_editor_saved_to_shelf_toast else R.string.md_editor_saved_toast
                    ))
                }
                val next = pendingAfterSave
                pendingAfterSave = null
                next?.invoke()
            } else {
                pendingAfterSave = null
                AppToastBus.show(resources.getString(R.string.md_editor_save_failed))
            }
        }
    }

    fun openUri(uri: Uri) {
        scope.launch {
            isLoading = true
            val result = withContext(Dispatchers.IO) { MarkdownDocumentIo.read(context, uri) }
            result.onSuccess { text ->
                MarkdownDocumentIo.takePersistablePermissions(context, uri)
                documentUri = uri
                documentTitle = withContext(Dispatchers.IO) { MarkdownDocumentIo.displayName(context, uri) }
                    ?: defaultUntitled
                val nextKey = "uri:$uri"
                if (draftKey != nextKey) {
                    draftKey = nextKey
                    draftPersisted = false
                    pendingDraft = null
                    draftCheckedKey = null
                }
                engine.loadDocument(text, text)
                state = engine.state
                fieldValue = TextFieldValue(text, TextRange(0))
            }.onFailure {
                AppToastBus.show(resources.getString(R.string.md_editor_open_failed))
            }
            isLoading = false
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            commitSave(uri, pendingSaveKind)
        } else {
            pendingAfterSave = null
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) openUri(uri)
    }

    fun requestSave(kind: SaveKind) {
        val uri = documentUri
        if (kind == SaveKind.SAVE && uri != null) {
            commitSave(uri, SaveKind.SAVE)
        } else {
            pendingSaveKind = kind
            createDocumentLauncher.launch(MarkdownFileNames.suggestedFileName(displayTitle))
        }
    }

    fun performDocumentAction(kind: PendingConfirm) {
        when (kind) {
            PendingConfirm.NEW_DOCUMENT -> startNewDocument()
            PendingConfirm.OPEN_DOCUMENT -> openDocumentLauncher.launch(MarkdownEditorLauncher.OPEN_DOCUMENT_MIME_TYPES)
            PendingConfirm.EXIT -> finishNow()
        }
    }

    fun requestDocumentAction(kind: PendingConfirm) {
        when (engine.requestExit()) {
            MarkdownExitRequest.ALLOW -> performDocumentAction(kind)
            MarkdownExitRequest.CONFIRM_UNSAVED -> confirmAction = kind
        }
    }

    LaunchedEffect(initialUri, initialText) {
        val uri = initialUri
        if (uri != null && initialText == null) openUri(uri)
    }

    LaunchedEffect(draftKey, isLoading) {
        if (isLoading) return@LaunchedEffect
        val draft = withContext(Dispatchers.IO) { draftStore.load(draftKey) }
        if (MarkdownDraftPolicy.shouldOfferRestore(draft, engine.state.savedText)) {
            pendingDraft = draft
        } else {
            draftCheckedKey = draftKey
        }
    }

    LaunchedEffect(draftKey, state.text, state.savedText, isLoading, draftCheckedKey) {
        if (isLoading || draftCheckedKey != draftKey) return@LaunchedEffect
        val text = engine.state.text
        val savedText = engine.state.savedText
        if (!MarkdownDraftPolicy.shouldAutoSave(text, savedText)) {
            draftPersisted = false
            withContext(Dispatchers.IO) { draftStore.delete(draftKey) }
            return@LaunchedEffect
        }
        draftPersisted = false
        delay(DRAFT_DEBOUNCE_MILLIS)
        val selection = engine.state
        val saved = withContext(Dispatchers.IO) {
            draftStore.save(
                MarkdownDraft(
                    documentKey = draftKey,
                    text = text,
                    savedText = savedText,
                    selectionStart = selection.selectionStart,
                    selectionEnd = selection.selectionEnd,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
        if (saved) draftPersisted = true
    }

    BackHandler { requestExit() }

    Box(modifier.fillMaxSize().background(AppColors.PageBg)) {
        Column(Modifier.fillMaxSize()) {
            ShelfPageHeader(
                title = displayTitle,
                onBack = { requestExit() },
                actions = {
                    ShelfTextButton(
                        text = stringResource(R.string.save),
                        onClick = { requestSave(SaveKind.SAVE) }
                    )
                    Spacer(Modifier.width(4.dp))
                    ShelfCircleButton(
                        icon = AppIcons.DotsThreeVertical,
                        contentDescription = stringResource(R.string.md_editor_menu),
                        onClick = { showMenu = true }
                    )
                }
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                MochiSegmentedControl(
                    selectedIndex = if (state.mode == MarkdownEditorMode.EDIT) 0 else 1,
                    onSelect = { switchMode(it) },
                    items = persistentListOf(
                        stringResource(R.string.md_editor_mode_edit),
                        stringResource(R.string.md_editor_mode_preview)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
            }
            when {
                isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            MochiActivityIndicator(size = 26.dp, color = AppColors.TextSecondary)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.md_editor_loading),
                                color = AppColors.TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
                state.mode == MarkdownEditorMode.PREVIEW -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .navigationBarsPadding()
                    ) {
                        if (state.text.isBlank()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.md_editor_preview_empty),
                                    color = AppColors.TextSecondary,
                                    fontSize = 15.sp
                                )
                            }
                        } else {
                            MarkdownPreviewPane(
                                markdown = state.text,
                                isDark = isDark,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
                else -> {
                    EditorBody(
                        fieldValue = fieldValue,
                        onValueChange = { onEditorValueChange(it) },
                        statsText = stringResource(
                            R.string.md_editor_stats,
                            state.characterCount.toString(),
                            state.lineCount.toString()
                        ),
                        statusText = when {
                            state.isDirty && draftPersisted -> stringResource(R.string.md_editor_status_draft)
                            state.isDirty -> stringResource(R.string.md_editor_status_unsaved)
                            else -> stringResource(R.string.md_editor_status_saved)
                        },
                        headingLevel = MarkdownEditCommands.currentHeadingLevel(state.text, state.selectionStart),
                        canUndo = state.canUndo,
                        canRedo = state.canRedo,
                        isDark = isDark,
                        onCommand = { applyCommand(it) },
                        onUndo = { applyUndo() },
                        onRedo = { applyRedo() },
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                }
            }
        }

        if (showMenu) {
        AppBottomSheet(onDismissRequest = { showMenu = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = appSheetMaxHeight())
                    .padding(appSheetPadding())
            ) {
                AppSheetHeader(
                    title = stringResource(R.string.md_editor_menu_title),
                    onClose = { showMenu = false }
                )
                val itemTint = AppColors.BgGray
                val itemInk = AppColors.TextPrimary
                AppDialogActions(
                    listOf(
                        AppDialogAction(
                            text = stringResource(R.string.md_editor_menu_new),
                            role = AppDialogActionRole.Secondary,
                            tintedColor = itemTint,
                            contentColor = itemInk,
                            onClick = {
                                showMenu = false
                                requestDocumentAction(PendingConfirm.NEW_DOCUMENT)
                            }
                        ),
                        AppDialogAction(
                            text = stringResource(R.string.md_editor_menu_open),
                            role = AppDialogActionRole.Secondary,
                            tintedColor = itemTint,
                            contentColor = itemInk,
                            onClick = {
                                showMenu = false
                                requestDocumentAction(PendingConfirm.OPEN_DOCUMENT)
                            }
                        ),
                        AppDialogAction(
                            text = stringResource(R.string.md_editor_menu_export),
                            role = AppDialogActionRole.Secondary,
                            tintedColor = itemTint,
                            contentColor = itemInk,
                            onClick = {
                                showMenu = false
                                requestSave(SaveKind.EXPORT)
                            }
                        )
                    )
                )
            }
        }
    }

    val confirmKind = confirmAction
    MochiDialog(
        visible = confirmKind != null,
        onDismissRequest = { confirmAction = null },
        title = stringResource(R.string.md_editor_unsaved_title),
        message = stringResource(R.string.md_editor_unsaved_message),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.save),
                role = MochiDialogActionRole.Primary,
                onClick = {
                    val action = confirmKind
                    confirmAction = null
                    pendingAfterSave = { if (action != null) performDocumentAction(action) }
                    requestSave(SaveKind.SAVE)
                }
            ),
            MochiDialogAction(
                label = stringResource(R.string.md_editor_discard),
                role = MochiDialogActionRole.Destructive,
                onClick = {
                    val action = confirmKind
                    confirmAction = null
                    if (action == PendingConfirm.EXIT) deleteDraftAsync(draftKey)
                    if (action != null) performDocumentAction(action)
                }
            ),
            MochiDialogAction(
                label = stringResource(R.string.cancel),
                role = MochiDialogActionRole.Cancel,
                onClick = { confirmAction = null }
            )
        )
    )

    val draftToRestore = pendingDraft
    MochiDialog(
        visible = draftToRestore != null,
        onDismissRequest = {
            pendingDraft = null
            draftCheckedKey = draftKey
        },
        title = stringResource(R.string.md_editor_draft_title),
        message = stringResource(R.string.md_editor_draft_message),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.md_editor_draft_restore),
                role = MochiDialogActionRole.Primary,
                onClick = {
                    val draft = draftToRestore
                    pendingDraft = null
                    if (draft != null) {
                        if (engine.restoreDraft(draft)) {
                            state = engine.state
                            fieldValue = TextFieldValue(
                                state.text,
                                TextRange(state.selectionStart, state.selectionEnd)
                            )
                        }
                    }
                    draftCheckedKey = draftKey
                }
            ),
            MochiDialogAction(
                label = stringResource(R.string.md_editor_draft_discard),
                role = MochiDialogActionRole.Destructive,
                onClick = {
                    pendingDraft = null
                    draftCheckedKey = draftKey
                    deleteDraftAsync(draftKey)
                }
            )
        )
    )
    }
}

@Composable
private fun EditorBody(
    fieldValue: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    statsText: String,
    statusText: String,
    headingLevel: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    isDark: Boolean,
    onCommand: (MarkdownToolbarCommand) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (fieldValue.text.isEmpty()) {
                Text(
                    text = stringResource(R.string.md_editor_placeholder),
                    color = AppColors.TextSecondary.copy(alpha = 0.7f),
                    fontSize = 16.sp,
                    lineHeight = 26.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }
            BasicTextField(
                value = fieldValue,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                textStyle = TextStyle(
                    color = AppColors.TextPrimary,
                    fontSize = 16.sp,
                    lineHeight = 26.sp
                ),
                cursorBrush = SolidColor(AppColors.Accent),
                visualTransformation = remember(isDark) { MarkdownHighlightTransformation(isDark) }
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = statsText,
                color = AppColors.TextSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = statusText,
                color = AppColors.TextSecondary,
                fontSize = 12.sp
            )
        }
        ShelfHairline(startInset = 0.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .background(AppColors.PageBg)
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorToolButton(
                    contentDescription = stringResource(R.string.md_editor_toolbar_heading),
                    label = if (headingLevel in 1..3) "H$headingLevel" else "H1",
                    active = headingLevel > 0,
                    onClick = { onCommand(HEADING) }
                )
                EditorToolButton(
                    contentDescription = stringResource(R.string.md_editor_toolbar_bold),
                    icon = AppIcons.TextB,
                    onClick = { onCommand(BOLD) }
                )
                EditorToolButton(
                    contentDescription = stringResource(R.string.md_editor_toolbar_italic),
                    icon = MarkdownEditorIcons.Italic,
                    onClick = { onCommand(ITALIC) }
                )
                EditorToolButton(
                    contentDescription = stringResource(R.string.md_editor_toolbar_code),
                    icon = AppIcons.Code,
                    onClick = { onCommand(INLINE_CODE) }
                )
                EditorToolButton(
                    contentDescription = stringResource(R.string.md_editor_toolbar_quote),
                    icon = MarkdownEditorIcons.Quote,
                    onClick = { onCommand(QUOTE) }
                )
                EditorToolButton(
                    contentDescription = stringResource(R.string.md_editor_toolbar_bullet_list),
                    icon = AppIcons.ListBullets,
                    onClick = { onCommand(BULLET_LIST) }
                )
                EditorToolButton(
                    contentDescription = stringResource(R.string.md_editor_toolbar_task_list),
                    icon = MarkdownEditorIcons.TaskList,
                    onClick = { onCommand(TASK_LIST) }
                )
                EditorToolButton(
                    contentDescription = stringResource(R.string.md_editor_toolbar_link),
                    icon = AppIcons.Link,
                    onClick = { onCommand(LINK) }
                )
                ToolbarSeparator()
                EditorToolButton(
                    contentDescription = stringResource(R.string.md_editor_toolbar_undo),
                    icon = AppIcons.ArrowCounterClockwise,
                    enabled = canUndo,
                    onClick = onUndo
                )
                EditorToolButton(
                    contentDescription = stringResource(R.string.md_editor_toolbar_redo),
                    icon = AppIcons.ArrowClockwise,
                    enabled = canRedo,
                    onClick = onRedo
                )
            }
        }
    }
}

@Composable
private fun ToolbarSeparator(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(horizontal = 4.dp)
            .width(0.5.dp)
            .height(22.dp)
            .background(AppColors.Divider)
    )
}

@Composable
private fun EditorToolButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    icon: ImageVector? = null,
    label: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val tint: Color = when {
        !enabled -> AppColors.TextSecondary.copy(alpha = 0.35f)
        active -> AppColors.Accent
        else -> AppColors.TextPrimary
    }
    Box(
        modifier = modifier
            .size(44.dp)
            .shelfPress(interactionSource, enabled = enabled, label = "mdEditorToolButton")
            .clip(AppRoundedCornerShape(10.dp))
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            ControlIcon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = tint
            )
        } else {
            Text(
                text = label.orEmpty(),
                color = tint,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
