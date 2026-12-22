@file:Suppress(
    "FunctionNaming",
    "TooManyFunctions",
    "LongMethod",
    "LongParameterList",
    "MagicNumber",
    "MaxLineLength",
    "UnusedParameter",
    "UnusedPrivateProperty",
    "UnusedPrivateMember",
    "SpreadOperator",
    "ComplexCondition",
    "CyclomaticComplexMethod",
    "InstanceOfCheckForException"
)

package app.shufang.reader.ui.components

// Modified by 随身书房 (2026-12-22): 批 6 分类 / 批量标签弹层精雕 —— Sheet 改冷灰 / OLED 黑分组底，
// 分类与标签列表统一 16dp 连续圆角分组白卡 + 0.5dp 左缩进细线（ShelfGroupCard / ShelfHairline，保持懒加载）；
// 新建与行尾管理圆钮换 44dp MochiBarIconButton 玻璃圆钮，保留全部分类 / 重命名 / 删除 / 持久化重试行为。

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import app.shufang.reader.ui.bookshelf.ShelfGroupCard
import app.shufang.reader.ui.bookshelf.ShelfHairline
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.icons.ControlIcon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.domain.model.AnnotationTags
import app.shufang.reader.domain.model.TagTypes
import app.shufang.reader.domain.model.ManagedTag
import app.shufang.reader.data.local.entity.TagGroupEntity
import app.shufang.reader.edition.EditionTagManagementButton
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalMotionEnabled
import app.shufang.reader.ui.theme.LocalEInkMode
import com.kyant.backdrop.Backdrop
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.shape.MochiContinuity
import ui.feice.mochi.shape.MochiRoundedRectangle

private const val SHORT_TAG_LIST_MAX = 6
private const val COMPACT_DETENT_MIN_SCREEN_HEIGHT_DP = 600

private val TagCardShape: Shape = MochiRoundedRectangle(16.dp)
private val TagCardTopShape: Shape = ContinuousRoundedRectangle(16.dp, 16.dp, 0.dp, 0.dp, MochiContinuity)
private val TagCardBottomShape: Shape = ContinuousRoundedRectangle(0.dp, 0.dp, 16.dp, 16.dp, MochiContinuity)

private data class TagSheetPage(
    val categories: Boolean,
    val groupId: String?,
    val renameKey: String?,
    val deleteKey: String?
) {
    val secondary: Boolean get() = renameKey != null || deleteKey != null
}

@Composable
fun AnnotationTagSheet(
    selected: List<String>, available: List<String>,
    onSave: suspend (List<String>) -> Unit, onDismiss: () -> Unit,
    onRename: ((String, String) -> Unit)? = null,
    onDelete: ((String) -> Unit)? = null,
    managementOnly: Boolean = false,
    backdrop: Backdrop? = null,
    onCreate: (suspend (String) -> Unit)? = null,
    catalogType: String = TagTypes.ANNOTATION,
    subtitle: String? = null,
    categoryCatalog: TagPickerCatalog? = null
) {
    val repository = rememberTagPickerRepository()
    val observedCatalog by (remember(repository, catalogType) { repository?.observeCatalog(catalogType) }
        ?: remember { kotlinx.coroutines.flow.flowOf(emptyList<ManagedTag>()) })
        .collectAsState(initial = emptyList())
    val observedGroups by (remember(repository, catalogType) { repository?.observeGroups(catalogType) }
        ?: remember { kotlinx.coroutines.flow.flowOf(emptyList<TagGroupEntity>()) })
        .collectAsState(initial = emptyList())
    val catalog = categoryCatalog?.tags ?: observedCatalog
    val groups = categoryCatalog?.groups ?: observedGroups
    val categorized = repository != null || categoryCatalog != null
    var groupOpen by rememberSaveable { mutableStateOf(false) }
    var groupId by rememberSaveable { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val saveFailed = stringResource(R.string.tag_picker_save_failed)
    val duplicateName = stringResource(R.string.tag_name_exists)
    val invalidName = stringResource(R.string.tag_management_invalid_name)
    fun operationError(code: String?): String = when (code) {
        "duplicate_name" -> duplicateName
        "invalid_name" -> invalidName
        else -> saveFailed
    }
    // Preserve the unsaved selection when global operations update the Room flow.
    var chosen by rememberSaveable { mutableStateOf(selected.toSet()) }
    var newName by rememberSaveable { mutableStateOf("") }
    var renaming by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<String?>(null) }
    var created by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var isCreating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(repository, catalogType) {
        repository?.mutations?.collect { mutation ->
            if (mutation.type == catalogType) {
                chosen = chosen.mapNotNull { if (it == mutation.oldKey) mutation.newKey else it }.toSet()
                created = created.mapNotNull { if (it == mutation.oldKey) mutation.newKey else it }.toSet()
            }
        }
    }
    LaunchedEffect(groups) {
        if (groupId != null && groups.none { it.id == groupId }) groupId = null
    }
    val catalogByKey = remember(catalog) { catalog.associateBy { it.key } }
    val names = remember(available, chosen, created, catalogByKey) {
        ((if (categorized) catalogByKey.keys.toList() else available) + chosen + created)
            .distinct().sortedBy { key -> catalogByKey[key]?.name ?: key }
    }
    val groupNames = groups.associate { it.id to it.name }
    val effectiveGroup: (String) -> String? = { key -> catalogByKey[key]?.groupId?.takeIf { it in groupNames } }
    val inCategories = categorized && !managementOnly && !groupOpen
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val motionEnabled = LocalMotionEnabled.current && !LocalEInkMode.current
    val compactHeight = screenHeight < 480
    var pendingSave by remember { mutableStateOf<List<String>?>(null) }
    val secondary = renaming != null || deleting != null
    val largeCatalog = names.size > SHORT_TAG_LIST_MAX || screenHeight < COMPACT_DETENT_MIN_SCREEN_HEIGHT_DP
    val forcedPage = compactHeight || managementOnly || inCategories
    val sheetDetents = remember {
        if (forcedPage || largeCatalog) {
            listOf(MochiSheetDetent.Large)
        } else {
            listOf(MochiSheetDetent.Medium)
        }
    }
    val sheetState = rememberMochiSheetState(
        detents = sheetDetents,
        initial = sheetDetents.first()
    )
    LaunchedEffect(sheetState) { sheetState.show() }
    val close = { if (pendingSave == null && !isCreating) sheetState.hide() }
    val dismiss = {
        if (pendingSave == null && !isCreating) {
            if (secondary) { renaming = null; deleting = null }
            else if (groupOpen) { groupOpen = false; newName = "" }
            else { sheetState.hide() }
        }
    }
    LaunchedEffect(pendingSave) {
        pendingSave?.let { tags ->
            try {
                onSave(tags)
                sheetState.hide()
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                error = saveFailed
                pendingSave = null
            }
        }
    }

    val page = TagSheetPage(inCategories, groupId, renaming, deleting)
    val sheetBackdrop = backdrop ?: LocalLiquidGlassBackdrop.current
    // Keep the sheet above page chrome, while retaining its page backdrop.
    FullscreenOverlay {
    // 页内透明输入盾：MochiSheet 挂在窗口浮层视图上，这层同窗遮罩保证背景 chrome 收不到点击（测试与预测式返回同源）。
    Box(Modifier.fillMaxSize()
        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = close))
    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        // 冷灰 / OLED 黑分组底：16dp 纯白（暗色 #1C1C1E）分组卡层出层次。
        color = AppColors.WindowBg,
        grabber = true
    ) {
    LiquidGlassMenuHost(Modifier.fillMaxSize(), backdrop = sheetBackdrop) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = if (compactHeight) 10.dp else 16.dp)
        ) {
            AppSheetHeader(
                    title = when {
                        renaming != null -> stringResource(R.string.annotation_tag_rename)
                        deleting != null -> stringResource(R.string.annotation_tag_delete_title, catalog.firstOrNull { it.key == deleting }?.name ?: deleting.orEmpty())
                        managementOnly -> stringResource(R.string.annotation_tag_manage)
                        groupOpen -> groupNames[groupId] ?: stringResource(R.string.tag_picker_uncategorized)
                        catalogType == TagTypes.BOOK -> stringResource(R.string.tag_sheet_title)
                        else -> stringResource(R.string.annotation_tags)
                    },
                    onClose = close,
                    onBack = if (secondary || groupOpen) dismiss else null,
                    actions = {
                        if (repository != null && !secondary) {
                            EditionTagManagementButton(catalogType, Modifier.padding(start = 8.dp))
                        }
                    }
            )
                subtitle?.let { Text(it, color = AppColors.TextSecondary, fontSize = AppType.Caption) }
                error?.let { Text(it, color = AppColors.Destructive, fontSize = AppType.BodySmall) }
                Spacer(Modifier.height(12.dp))
                AnimatedContent(
                    targetState = page,
                    modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                    transitionSpec = {
                        if (!motionEnabled) {
                            EnterTransition.None.togetherWith(ExitTransition.None)
                                .using(SizeTransform(clip = true) { _, _ -> snap() })
                        } else {
                            (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 5 })
                                .togetherWith(fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it / 5 })
                                .using(SizeTransform(clip = true))
                        }
                    },
                    label = "tagSheetContent"
                ) { currentPage ->
                val visibleNames = if (!categorized || managementOnly) names
                    else names.filter { effectiveGroup(it) == currentPage.groupId }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().testTag("annotation-tag-choices"),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    when {
                        currentPage.secondary -> {
                            item(key = "tag-operation", contentType = "operation") {
                                ShelfGroupCard {
                                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                        Text(stringResource(R.string.annotation_tag_global_hint),
                                            color = AppColors.TextSecondary, fontSize = AppType.BodySmall)
                                        if (currentPage.renameKey != null) {
                                            Spacer(Modifier.height(12.dp))
                                            AnnotationTagNameField(renameText, { renameText = it },
                                                stringResource(R.string.annotation_tag_new), enabled = !isCreating)
                                        }
                                    }
                                }
                            }
                        }
                        currentPage.categories -> {
                            item(key = "tag-groups", contentType = "groups") {
                                ShelfGroupCard {
                                    val groupIds = listOf<String?>(null) + groups.map { it.id }
                                    groupIds.forEachIndexed { index, id ->
                                        if (index > 0) ShelfHairline(startInset = 16.dp)
                                        val members = names.filter { effectiveGroup(it) == id }
                                        AnnotationTagGroupRow(
                                            title = groupNames[id] ?: stringResource(R.string.tag_picker_uncategorized),
                                            count = stringResource(
                                                R.string.tag_picker_group_count,
                                                members.size,
                                                members.count { it in chosen }
                                            ),
                                            onClick = { groupId = id; groupOpen = true; newName = "" }
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                            // 懒加载分组白卡：首行上圆 / 末行下圆，中间直边，相邻行连成一张 16dp 连续圆角卡。
                            itemsIndexed(
                                visibleNames,
                                key = { _, name -> "tag:$name" },
                                contentType = { _, _ -> "choice" }
                            ) { index, name ->
                                val cardShape = when {
                                    visibleNames.size == 1 -> TagCardShape
                                    index == 0 -> TagCardTopShape
                                    index == visibleNames.lastIndex -> TagCardBottomShape
                                    else -> RectangleShape
                                }
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(cardShape)
                                        .background(AppColors.CardBg, cardShape)
                                ) {
                                    AnnotationTagChoice(
                                        catalogByKey[name]?.name ?: name, name in chosen, managementOnly,
                                        onChecked = { checked -> chosen = if (checked) chosen + name else chosen - name },
                                        onRename = if (onRename != null || repository != null) ({
                                            renaming = name; renameText = catalogByKey[name]?.name ?: name
                                        }) else null,
                                        onDelete = if (onDelete != null || repository != null) ({ deleting = name }) else null
                                    )
                                    if (index < visibleNames.lastIndex) ShelfHairline(startInset = 16.dp)
                                }
                            }
                            if (!managementOnly || onCreate != null) {
                                item(key = "tag-create", contentType = "create") {
                                    Row(Modifier.fillMaxWidth().padding(top = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        AnnotationTagNameField(newName, { newName = it }, stringResource(R.string.annotation_tag_new),
                                            modifier = Modifier.weight(1f), enabled = !isCreating && pendingSave == null)
                                        val canAdd = newName.isNotBlank() && !isCreating && pendingSave == null
                                        MochiBarIconButton(
                                            onClick = {
                                                val name = newName.trim()
                                                isCreating = true
                                                scope.launch {
                                                    try {
                                                        val result = repository?.createTag(catalogType, name, groupId)
                                                        if (result != null && !result.success) { error = operationError(result.message); return@launch }
                                                        if (repository == null) onCreate?.invoke(name)
                                                        val key = if (catalogType == TagTypes.BOOK && repository != null) {
                                                            repository.observeCatalog(catalogType).first().first { it.name == name }.key
                                                        } else name
                                                        created = created + key
                                                        if (!managementOnly) chosen = chosen + key
                                                        newName = ""
                                                        error = null
                                                    } catch (failure: Exception) {
                                                        if (failure is kotlinx.coroutines.CancellationException) throw failure
                                                        error = saveFailed
                                                    } finally {
                                                        isCreating = false
                                                    }
                                                }
                                            },
                                            enabled = canAdd,
                                            modifier = Modifier.size(44.dp).semantics(mergeDescendants = true) {},
                                            colors = MochiButtonDefaults.barColors().copy(
                                                content = AppColors.Accent,
                                                disabledContent = AppColors.TextSecondary
                                            )
                                        ) {
                                            ControlIcon(
                                                imageVector = AppIcons.Plus,
                                                contentDescription = stringResource(R.string.annotation_tag_add),
                                                modifier = Modifier.size(20.dp),
                                                tint = if (canAdd) AppColors.Accent else AppColors.TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val cancelEnabled = pendingSave == null && !isCreating
                    val confirmEnabled = cancelEnabled && (renaming == null || renameText.isNotBlank())
                    val confirmContainer = if (deleting != null) AppColors.Destructive else AppColors.Accent
                    val confirmContent = if (deleting != null) Color.White else AppColors.OnAccent
                    val cancelColors = MochiButtonDefaults.colors(MochiButtonStyle.Text)
                    val filledColors = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
                    MochiButton(
                        onClick = close,
                        enabled = cancelEnabled,
                        style = MochiButtonStyle.Text,
                        colors = cancelColors.copy(
                            content = AppColors.TextPrimary,
                            disabledContent = AppColors.TextSecondary
                        ),
                        cornerRadius = 16.dp,
                        modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
                        minHeight = 50.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cancel),
                            color = if (cancelEnabled) AppColors.TextPrimary else AppColors.TextSecondary,
                            fontSize = AppType.BodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    MochiButton(
                        onClick = {
                            val old = renaming
                            val removed = deleting
                            when {
                                old != null -> {
                                    val next = renameText.trim()
                                    isCreating = true
                                    scope.launch {
                                        try {
                                            val result = repository?.renameTag(catalogType, old, next)
                                            if (result != null && !result.success) { error = operationError(result.message); return@launch }
                                            if (repository == null) {
                                                chosen = AnnotationTags.rename(chosen.toList(), old, next).toSet()
                                                created = AnnotationTags.rename(created.toList(), old, next).toSet()
                                                onRename?.invoke(old, next)
                                            }
                                            renaming = null
                                            error = null
                                        } catch (failure: Exception) {
                                            if (failure is kotlinx.coroutines.CancellationException) throw failure
                                            error = saveFailed
                                        } finally { isCreating = false }
                                    }
                                }
                                removed != null -> {
                                    isCreating = true
                                    scope.launch {
                                        try {
                                            val result = repository?.deleteTag(catalogType, removed)
                                            if (result != null && !result.success) { error = operationError(result.message); return@launch }
                                            chosen = chosen - removed
                                            created = created - removed
                                            if (repository == null) onDelete?.invoke(removed)
                                            deleting = null
                                            error = null
                                        } catch (failure: Exception) {
                                            if (failure is kotlinx.coroutines.CancellationException) throw failure
                                            error = saveFailed
                                        } finally { isCreating = false }
                                    }
                                }
                                else -> {
                                    isCreating = true
                                    scope.launch {
                                        try {
                                            if (newName.isNotBlank()) {
                                                val name = newName.trim()
                                                val result = repository?.createTag(catalogType, name, groupId)
                                                if (result != null && !result.success) { error = operationError(result.message); return@launch }
                                                if (repository == null) onCreate?.invoke(name)
                                                val key = if (catalogType == TagTypes.BOOK && repository != null) {
                                                    repository.observeCatalog(catalogType).first().first { it.name == name }.key
                                                } else name
                                                chosen = chosen + key
                                            }
                                            val currentKeys = repository?.observeCatalog(catalogType)?.first()?.map { it.key }?.toSet()
                                            pendingSave = AnnotationTags.normalize(chosen.filter { currentKeys == null || it in currentKeys })
                                        } catch (failure: Exception) {
                                            if (failure is kotlinx.coroutines.CancellationException) throw failure
                                            error = saveFailed
                                        } finally { isCreating = false }
                                    }
                                }
                            }
                        },
                        enabled = confirmEnabled,
                        style = MochiButtonStyle.Filled,
                        colors = filledColors.copy(
                            container = confirmContainer,
                            content = confirmContent,
                            disabledContainer = AppColors.BgGray,
                            disabledContent = AppColors.TextSecondary
                        ),
                        cornerRadius = 16.dp,
                        modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
                        minHeight = 50.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = stringResource(if (deleting != null) R.string.delete else R.string.confirm),
                            color = if (confirmEnabled) confirmContent else AppColors.TextSecondary,
                            fontSize = AppType.BodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun AnnotationTagChoice(
    name: String, checked: Boolean, managementOnly: Boolean, onChecked: (Boolean) -> Unit,
    onRename: (() -> Unit)?, onDelete: (() -> Unit)?, modifier: Modifier = Modifier
) {
    val host = LocalLiquidGlassMenuHost.current
    val sourceId = remember { Any() }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val renameLabel = stringResource(R.string.annotation_tag_rename)
    val deleteLabel = stringResource(R.string.delete)
    val menuWidth = annotationMenuWidth(buildList {
        if (onRename != null) add(renameLabel)
        if (onDelete != null) add(deleteLabel)
    }, extraWidth = 66.dp)
    val interaction = remember { MutableInteractionSource() }
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp)
        .padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f).heightIn(min = 56.dp).clip(AppRoundedCornerShape(12.dp))
            .shelfPress(interaction, pressedScale = 0.985f, label = "annotationTagChoice")
            .then(if (managementOnly) Modifier else Modifier.toggleable(
                checked, interactionSource = interaction, indication = null, role = Role.Checkbox, onValueChange = onChecked))
            .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!managementOnly) TagSelectionIndicator(checked)
            Text(name, modifier = Modifier.weight(1f), color = AppColors.TextPrimary,
                fontSize = AppType.BodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (onRename != null || onDelete != null) {
            MochiBarIconButton(
                onClick = { host?.toggle(LiquidGlassMenuSpec(bounds, menuWidth, sourceId = sourceId, keepTriggerInteractive = false,
                    items = buildList {
                        onRename?.let { add(LiquidGlassMenuItem(renameLabel, icon = AppIcons.PencilSimple, onClick = it)) }
                        onDelete?.let { add(LiquidGlassMenuItem(deleteLabel, icon = AppIcons.Trash, destructive = true, onClick = it)) }
                    })) },
                modifier = Modifier.liquidGlassMenuAnchor(sourceId).onGloballyPositioned { bounds = it.boundsInRoot() }
                    .size(44.dp).semantics(mergeDescendants = true) {},
                colors = MochiButtonDefaults.barColors().copy(
                    content = AppColors.TextSecondary,
                    disabledContent = AppColors.TextSecondary
                )
            ) {
                ControlIcon(
                    imageVector = AppIcons.DotsThreeVertical,
                    contentDescription = stringResource(R.string.annotation_tag_manage),
                    modifier = Modifier.size(20.dp),
                    tint = AppColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun AnnotationTagGroupRow(
    title: String,
    count: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .shelfPress(interaction, pressedScale = 0.985f, label = "tagGroupRow")
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlIcon(
            imageVector = AppIcons.Folder,
            contentDescription = null,
            tint = AppColors.TextSecondary,
            modifier = Modifier.size(22.dp)
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(text = title, color = AppColors.TextPrimary, fontSize = AppType.Body,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = count, color = AppColors.TextSecondary, fontSize = AppType.Caption)
        }
        DisclosureChevron()
    }
}

@Composable
private fun AnnotationTagNameField(
    value: String, onChange: (String) -> Unit, hint: String,
    modifier: Modifier = Modifier, enabled: Boolean = true
) {
    TagTextField(value, onChange, hint, modifier, enabled)
}
