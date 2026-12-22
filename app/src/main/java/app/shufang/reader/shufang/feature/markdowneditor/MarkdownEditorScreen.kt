@file:Suppress(
    "FunctionNaming",
    "LongMethod",
    "LongParameterList",
    "MagicNumber",
    "MaxLineLength",
    "TooManyFunctions",
    "CyclomaticComplexMethod",
    "NestedBlockDepth",
    "UnusedParameter",
    "DEPRECATION"
)

package app.shufang.reader.shufang.feature.markdowneditor

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.text.style.TextOverflow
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
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle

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
    val assetStore = remember { MarkdownEditorAssetStore(context) }
    val assetKey = MarkdownEditorAssetStore.assetKeyFor(documentUri)
    val assetDirectory = remember(assetKey) { assetStore.directoryFor(assetKey) }
    var showAttachSheet by remember { mutableStateOf(false) }

    val defaultUntitled = stringResource(R.string.md_editor_untitled)
    val displayTitle = documentTitle.ifBlank { defaultUntitled }
    // 纸面：浅色纯白 #FFFFFF，深色 OLED 纯黑 #000000（Apple Notes / Bear 质感）。
    val paper = if (isDark) Color.Black else Color.White
    val statsText = stringResource(
        R.string.md_editor_stats,
        state.characterCount.toString(),
        state.lineCount.toString()
    )
    val statusText = when {
        state.isDirty && draftPersisted -> stringResource(R.string.md_editor_status_draft)
        state.isDirty -> stringResource(R.string.md_editor_status_unsaved)
        else -> stringResource(R.string.md_editor_status_saved)
    }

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
        draftKey = MarkdownDraftPolicy.NEW_DOCUMENT_DRAFT_KEY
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
        val savedDraftKey = draftKey
        val adoptsAsDocument = kind == SaveKind.SAVE || documentUri == null
        val previousAssetKey = MarkdownEditorAssetStore.assetKeyFor(documentUri)
        val nextDraftKey = if (adoptsAsDocument) {
            MarkdownDraftPolicy.draftKeyForUri(uri.toString())
        } else {
            savedDraftKey
        }
        val nextAssetKey = if (adoptsAsDocument) MarkdownEditorAssetStore.assetKeyFor(uri) else previousAssetKey
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val written = MarkdownDocumentIo.write(context, uri, snapshotText)
                if (written) {
                    MarkdownDocumentIo.takePersistablePermissions(context, uri)
                    if (adoptsAsDocument && previousAssetKey != nextAssetKey) {
                        assetStore.migrate(previousAssetKey, nextAssetKey)
                    }
                }
                written
            }
            if (ok) {
                val name = withContext(Dispatchers.IO) { MarkdownDocumentIo.displayName(context, uri) }
                val hasNewerEdits = engine.state.text != snapshotText
                if (kind == SaveKind.SAVE || documentUri == null) {
                    documentUri = uri
                    draftKey = nextDraftKey
                    if (name != null) documentTitle = name
                    // Mark only the exact snapshot that was written as saved; input typed during
                    // the write stays dirty and keeps its own draft instead of being lost.
                    engine.markSaved(snapshotText)
                    state = engine.state
                    draftPersisted = false
                    if (adoptsAsDocument && !hasNewerEdits) {
                        withContext(Dispatchers.IO) {
                            draftStore.delete(savedDraftKey)
                            if (nextDraftKey != savedDraftKey) draftStore.delete(nextDraftKey)
                        }
                    }
                    if (returnResult) onResult(snapshotText, uri)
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
                if (hasNewerEdits) {
                    pendingAfterSave = null
                    AppToastBus.show(resources.getString(R.string.editor_saved_pending_edits), long = true)
                } else {
                    val next = pendingAfterSave
                    pendingAfterSave = null
                    next?.invoke()
                }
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
                val nextKey = MarkdownDraftPolicy.draftKeyForUri(uri.toString())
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

    fun attachUri(uri: Uri, isImage: Boolean) {
        val resourceKey = MarkdownEditorAssetStore.assetKeyFor(documentUri)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val attachedDisplayName = MarkdownDocumentIo.displayName(context, uri)
                val attachedMimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
                assetStore.copyFromUri(
                    context = context,
                    resourceKey = resourceKey,
                    uri = uri,
                    rawDisplayName = attachedDisplayName,
                    mimeType = attachedMimeType,
                    isImage = isImage
                )
            }
            result.onSuccess { asset ->
                val label = if (isImage) {
                    resources.getString(R.string.md_editor_attach_image_alt)
                } else {
                    asset.displayName
                }
                val snippet = if (isImage) {
                    MarkdownEditCommands.imageMarkdown(label, asset.relativePath)
                } else {
                    MarkdownEditCommands.linkMarkdown(label, asset.relativePath)
                }
                if (engine.insertSnippet(snippet)) {
                    state = engine.state
                    fieldValue = TextFieldValue(state.text, TextRange(state.selectionStart, state.selectionEnd))
                    AppToastBus.show(resources.getString(R.string.md_editor_attach_inserted, asset.relativePath))
                }
            }.onFailure {
                AppToastBus.show(resources.getString(R.string.md_editor_attach_failed))
            }
        }
    }

    val insertImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) attachUri(uri, isImage = true)
    }

    val insertFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) attachUri(uri, isImage = false)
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

    LaunchedEffect(draftKey, state.text, state.savedText, documentTitle, isLoading, draftCheckedKey) {
        if (isLoading || draftCheckedKey != draftKey) return@LaunchedEffect
        val text = engine.state.text
        val savedText = engine.state.savedText
        if (!MarkdownDraftPolicy.shouldAutoSave(text, savedText)) {
            // 回到已保存基线时只撤掉状态，不在这里删草稿文件：点遮罩关掉「恢复草稿」弹窗
            // 不应意外把尚未恢复的草稿删掉；草稿只由保存成功 / 明确丢弃 / 不保存退出清除。
            draftPersisted = false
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
                    updatedAtMillis = System.currentTimeMillis(),
                    title = documentTitle
                )
            )
        }
        if (saved) draftPersisted = true
    }

    BackHandler { requestExit() }

    Box(modifier.fillMaxSize().background(paper)) {
        Column(Modifier.fillMaxSize()) {
            // iOS 备忘录 / Bear 式简洁导航栏：44dp 返回圆钮 + 内联标题 + 同高纯白胶囊「保存」+ 更多圆钮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(paper)
                    .statusBarsPadding()
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShelfCircleButton(
                    icon = AppIcons.CaretLeft,
                    contentDescription = stringResource(R.string.reader_back),
                    onClick = { requestExit() }
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = displayTitle,
                    color = AppColors.TextPrimary,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val isEditing = state.mode == MarkdownEditorMode.EDIT
                ShelfCircleButton(
                    icon = if (isEditing) AppIcons.Eye else AppIcons.PencilSimple,
                    contentDescription = stringResource(
                        if (isEditing) R.string.md_editor_mode_preview else R.string.md_editor_mode_edit
                    ),
                    onClick = { switchMode(if (isEditing) 1 else 0) }
                )
                Spacer(Modifier.width(8.dp))
                val saveInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .shelfPress(saveInteraction, label = "markdownSaveButton")
                        .clip(MochiCapsule)
                        .background(paper)
                        .border(0.5.dp, AppColors.Divider, MochiCapsule)
                        .combinedClickable(
                            interactionSource = saveInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = { requestSave(SaveKind.SAVE) }
                        )
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.save),
                        color = AppColors.Accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.width(8.dp))
                ShelfCircleButton(
                    icon = AppIcons.DotsThreeVertical,
                    contentDescription = stringResource(R.string.md_editor_menu),
                    onClick = { showMenu = true }
                )
            }
            when {
                isLoading -> {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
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
                                modifier = Modifier.fillMaxSize(),
                                assetRootDirectory = assetDirectory
                            )
                        }
                    }
                }
                else -> {
                    EditorBody(
                        fieldValue = fieldValue,
                        onValueChange = { onEditorValueChange(it) },
                        headingLevel = MarkdownEditCommands.currentHeadingLevel(state.text, state.selectionStart),
                        canUndo = state.canUndo,
                        canRedo = state.canRedo,
                        isDark = isDark,
                        paper = paper,
                        onCommand = { applyCommand(it) },
                        onUndo = { applyUndo() },
                        onRedo = { applyRedo() },
                        onAttach = { showAttachSheet = true },
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                }
            }
        }

        if (showMenu) {
            // 真 MochiSheet（顶圆底方 + grabber + 跟手拖动），不再用旧 AppBottomSheet。
            val menuSheetState = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Large))
            LaunchedEffect(menuSheetState) { menuSheetState.show() }
            MochiSheet(state = menuSheetState, onDismiss = { showMenu = false }) {
                MochiSheetHeader(
                    title = stringResource(R.string.md_editor_menu_title),
                    navigationIcon = {
                        MochiBarIconButton(onClick = { showMenu = false }) {
                            ControlIcon(
                                imageVector = AppIcons.X,
                                contentDescription = stringResource(R.string.close),
                                modifier = Modifier.size(20.dp),
                                tint = AppColors.TextPrimary
                            )
                        }
                    }
                )
                MochiSheetContent {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MochiRoundedRectangle(16.dp))
                            .background(AppColors.CardBg)
                    ) {
                        EditorMenuItem(
                            text = stringResource(R.string.md_editor_menu_new),
                            onClick = {
                                showMenu = false
                                requestDocumentAction(PendingConfirm.NEW_DOCUMENT)
                            }
                        )
                        EditorMenuHairline()
                        EditorMenuItem(
                            text = stringResource(R.string.md_editor_menu_open),
                            onClick = {
                                showMenu = false
                                requestDocumentAction(PendingConfirm.OPEN_DOCUMENT)
                            }
                        )
                        EditorMenuHairline()
                        EditorMenuItem(
                            text = stringResource(R.string.md_editor_menu_export),
                            onClick = {
                                showMenu = false
                                requestSave(SaveKind.EXPORT)
                            }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = statsText, color = AppColors.TextSecondary, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text(text = statusText, color = AppColors.TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }

        if (showAttachSheet) {
            val attachSheetState = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Large))
            LaunchedEffect(attachSheetState) { attachSheetState.show() }
            MochiSheet(state = attachSheetState, onDismiss = { showAttachSheet = false }) {
                MochiSheetHeader(
                    title = stringResource(R.string.md_editor_attach_title),
                    navigationIcon = {
                        MochiBarIconButton(onClick = { showAttachSheet = false }) {
                            ControlIcon(
                                imageVector = AppIcons.X,
                                contentDescription = stringResource(R.string.close),
                                modifier = Modifier.size(20.dp),
                                tint = AppColors.TextPrimary
                            )
                        }
                    }
                )
                MochiSheetContent {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MochiRoundedRectangle(16.dp))
                            .background(AppColors.CardBg)
                    ) {
                        EditorMenuItem(
                            text = stringResource(R.string.md_editor_attach_image),
                            onClick = {
                                showAttachSheet = false
                                runCatching { insertImageLauncher.launch(arrayOf("image/*")) }
                                    .onFailure {
                                        AppToastBus.show(resources.getString(R.string.md_editor_attach_failed))
                                    }
                            }
                        )
                        EditorMenuHairline()
                        EditorMenuItem(
                            text = stringResource(R.string.md_editor_attach_file),
                            onClick = {
                                showAttachSheet = false
                                runCatching { insertFileLauncher.launch(arrayOf("*/*")) }
                                    .onFailure {
                                        AppToastBus.show(resources.getString(R.string.md_editor_attach_failed))
                                    }
                            }
                        )
                    }
                }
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
                    if (action != null) {
                        if (action == PendingConfirm.EXIT) {
                            deleteDraftAsync(draftKey)
                            performDocumentAction(action)
                        } else {
                            scope.launch {
                                withContext(Dispatchers.IO) { draftStore.delete(draftKey) }
                                performDocumentAction(action)
                            }
                        }
                    }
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
                        if (draft.title.isNotBlank()) documentTitle = draft.title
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

@Composable
private fun EditorBody(
    fieldValue: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    headingLevel: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    isDark: Boolean,
    paper: Color,
    onCommand: (MarkdownToolbarCommand) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAttach: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (fieldValue.text.isEmpty()) {
                Text(
                    text = stringResource(R.string.md_editor_placeholder),
                    color = AppColors.TextSecondary,
                    fontSize = 17.sp,
                    lineHeight = 28.sp,
                    // 与下方 BasicTextField 的 vertical = 8.dp 完全一致，光标与提示字/首行基线严丝合缝。
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp)
                )
            }
            BasicTextField(
                value = fieldValue,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                textStyle = TextStyle(
                    color = AppColors.TextPrimary,
                    fontSize = 17.sp,
                    lineHeight = 28.sp
                ),
                cursorBrush = SolidColor(AppColors.Accent),
                visualTransformation = remember(isDark) { MarkdownHighlightTransformation(isDark) }
            )
        }
        // Bear / iOS 备忘录式悬浮胶囊工具栏：纯白毛玻璃实底 + 0.5dp 细线，
        // 键盘弹起时稳贴在键盘正上方；格式按钮横向可滑，撤销 / 重做固定右侧绝不被截断。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(MochiCapsule)
                    .background(paper.copy(alpha = 0.95f))
                    .border(0.5.dp, AppColors.Divider, MochiCapsule)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 2.dp),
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
                }
                ToolbarSeparator()
                EditorToolButton(
                    contentDescription = stringResource(R.string.md_editor_toolbar_attach),
                    icon = AppIcons.Image,
                    onClick = onAttach
                )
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
                Spacer(Modifier.width(2.dp))
            }
        }
    }
}

@Composable
private fun EditorMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .lumiRowClickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            color = AppColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun EditorMenuHairline() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.5.dp)
            .background(AppColors.Divider)
    )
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
