@file:Suppress(
    "FunctionNaming",
    "MagicNumber",
    "LongMethod",
    "CyclomaticComplexMethod",
    "TooManyFunctions",
    "MaxLineLength",
    "UnusedParameter"
)

package app.shufang.reader.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.replacement.*
import app.shufang.reader.ui.animation.ShufangMotion
import app.shufang.reader.ui.components.AppDropdownMenu
import app.shufang.reader.ui.components.AppDropdownMenuItem
import app.shufang.reader.ui.components.ShufangTextField
import app.shufang.reader.ui.components.TagSelectionIndicator
import app.shufang.reader.ui.components.reorderableItemMotion
import app.shufang.reader.ui.components.rememberLazyListReorderState
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.settings.DetailPage
import app.shufang.reader.ui.settings.RuleCommandSpec
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalMotionEnabled
import java.util.UUID
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListSection

private typealias ChangeRules = ((BookReplacementRules) -> BookReplacementRules) -> Unit

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PurificationList(
    state: BookReplacementRules, change: ChangeRules,
    edit: (ReplacementRule) -> Unit, export: (Set<String>) -> Unit
) {
    val discovery = app.shufang.reader.ui.discovery()
    LaunchedEffect(Unit) { discovery.read("cleanup") }
    var folded by remember { mutableStateOf(emptySet<String>()) }
    val byGroup = remember(state.rules) { state.rules.groupBy { it.group } }
    val listColors = MochiListDefaults.colors(divider = AppColors.Divider)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MochiListSection(colors = listColors) {
            val bookLabel = stringResource(R.string.replacement_enable_book)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.replacement_enable_book),
                    Modifier.weight(1f), color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold
                )
                MochiSwitch(
                    checked = state.enabled,
                    onCheckedChange = { on -> change { it.copy(enabled = on) } },
                    modifier = Modifier.semantics { contentDescription = bookLabel }
                )
            }
            InsetHairline(startIndent = 16.dp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(if (state.followsDefaults) R.string.pur_follow else R.string.pur_local),
                    Modifier.weight(1f), fontSize = AppType.Caption, color = AppColors.TextSecondary
                )
                if (!state.followsDefaults) {
                    val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
                    MochiButton(
                        onClick = { change { it.copy(restoreDefaults = true) } },
                        style = MochiButtonStyle.Tonal,
                        colors = tonal.copy(container = AppColors.BgGray, content = AppColors.TextPrimary),
                        cornerRadius = 14.dp,
                        minHeight = 44.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        Text(stringResource(R.string.pur_reset), fontSize = AppType.BodySmall)
                    }
                }
            }
        }
        for (name in state.orderedGroups()) key(name) {
            val items = byGroup[name].orEmpty()
            val count = items.count { it.enabled }
            val open = name !in folded
            MochiListSection(colors = listColors) {
                Row(
                    Modifier.fillMaxWidth().clickable {
                        folded = if (open) folded + name else folded - name
                    }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (open) AppIcons.CaretDown else AppIcons.CaretRight, null,
                        Modifier.size(16.dp), tint = AppColors.TextSecondary
                    )
                    Text(
                        name.ifEmpty { stringResource(R.string.pur_none) },
                        Modifier.weight(1f).padding(start = 6.dp),
                        color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text("$count/${items.size}", color = AppColors.TextSecondary, fontSize = AppType.Caption)
                    if (items.isNotEmpty()) TagSelectionIndicator(
                        count == items.size,
                        Modifier.clickable {
                            val on = count != items.size
                            change { s ->
                                s.copy(enabled = s.enabled || on,
                                    rules = s.rules.map { if (it.group == name) it.copy(enabled = on) else it })
                            }
                        }.padding(11.dp),
                        indeterminate = count in 1 until items.size
                    )
                }
                AnimatedVisibility(open) {
                    Column(Modifier.fillMaxWidth()) {
                        items.forEach { rule -> key(rule.id) {
                            InsetHairline(startIndent = 16.dp)
                            val mode = stringResource(
                                if (rule.regex) R.string.replacement_regex else R.string.replacement_plain
                            )
                            val description = if (rule.nestedQuotes) stringResource(R.string.pur_quotes)
                            else listOf(rule.name, mode, mappingDescription(rule))
                                .filter(String::isNotBlank).joinToString(", ")
                            Row(
                                Modifier.fillMaxWidth()
                                    .semantics { contentDescription = description }
                                    .clickable { edit(rule) }
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    rule.name.ifBlank { rule.find }, Modifier.weight(1f).padding(end = 8.dp),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, color = AppColors.TextPrimary
                                )
                                MochiSwitch(
                                    checked = rule.enabled,
                                    onCheckedChange = { on ->
                                        change { it.upsert(rule.copy(enabled = on)).copy(enabled = it.enabled || on) }
                                    }
                                )
                            }
                        } }
                    }
                }
            }
        }
    }
}

private enum class RulePrompt { GROUP, MOVE, DELETE }

@Composable
internal fun PurificationPage(
    state: BookReplacementRules, back: () -> Unit, change: ChangeRules,
    edit: (ReplacementRule) -> Unit, export: (Set<String>) -> Unit,
    commands: @Composable (RuleCommandSpec) -> Unit
) {
    val discovery = app.shufang.reader.ui.discovery()
    LaunchedEffect(Unit) { discovery.read("cleanup") }
    val list = rememberLazyListState()
    val groupDrag = rememberLazyListReorderState<String>(list) { "group:$it" }
    val childDrag = rememberLazyListReorderState<String>(list) { it }
    val haptic = LocalHapticFeedback.current
    val motion = LocalMotionEnabled.current && !LocalEInkMode.current
    var folded by remember { mutableStateOf(emptySet<String>()) }
    var picked by remember { mutableStateOf<Set<String>?>(null) }
    var prompt by remember { mutableStateOf<RulePrompt?>(null) }
    var original by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    val groups = state.orderedGroups()
    val preview = childDrag.draftOrder?.let { state.dropRule(childDrag.draggedItem!!, it) } ?: state
    val members = preview.rules.groupBy { it.group }
    val byId = state.rules.associateBy { it.id }
    val selection = picked.orEmpty()
    val latest by rememberUpdatedState(change)
    val latestState by rememberUpdatedState(state)
    fun handle(key: String, child: Boolean = false): Modifier {
        val drag = if (!child) groupDrag else childDrag
        return Modifier.pointerInput(key, drag) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    val order = if (!child) latestState.orderedGroups()
                    else latestState.visibleRuleKeys(folded)
                    // Heading, command grid and selection row precede the collapsed group cards.
                    if (drag.start(key, order, collapsedStart = if (!child) 3 else null)) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
                onDragCancel = { drag.cancel() },
                onDragEnd = {
                    val order = drag.finish(motion)
                    if (child && order != null) folded = folded - order.destination(key).orEmpty()
                    if (order != null) latest { current ->
                        if (!child) current.arrangeGroups(order)
                        else current.dropRule(key, order)
                    }
                }
            ) { event, amount -> event.consume(); drag.dragBy(amount.y) }
        }
    }
    BackHandler(picked != null && prompt == null) { picked = null }
    var menu by remember { mutableStateOf(false) }
    val enter = if (motion) ShufangMotion.MenuEnterMillis else 0
    val exit = if (motion) ShufangMotion.MenuExitMillis else 0
    BackHandler(menu || prompt != null) { menu = false; prompt = null }
    val addLabel = stringResource(R.string.replacement_add)
    val cancelLabel = stringResource(R.string.cancel)
    val saveLabel = stringResource(R.string.save)
    val deleteLabel = stringResource(R.string.delete)
    val canSaveGroup = name.isNotBlank() && name.trim() !in groups
    fun saveGroup() {
        val next = name.trim()
        val old = original
        change { s ->
            s.copy(
                groups = s.groups - old + next,
                groupOrder = s.orderedGroups().map { if (old.isNotEmpty() && it == old) next else it },
                rules = s.rules.map { if (old.isNotEmpty() && it.group == old) it.copy(group = next) else it }
            )
        }
        prompt = null
    }
    fun deleteGroup() {
        val old = original
        change { s ->
            s.copy(
                groups = s.groups - old,
                rules = s.rules.map { if (it.group == old) it.copy(group = "") else it }
            )
        }
        prompt = null
    }
    fun moveSelected(dest: String) {
        change { s -> s.copy(rules = s.rules.map { if (it.id in selection) it.copy(group = dest) else it }) }
        picked = null
        prompt = null
    }
    fun deleteSelected() {
        change { s -> s.copy(rules = s.rules.filterNot { it.id in selection }) }
        picked = null
        prompt = null
    }
    DetailPage(stringResource(R.string.rules_replacement), back, lazyState = list, overlay = {
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().padding(AppSpace.page),
            contentAlignment = Alignment.BottomEnd
        ) {
            AppDropdownMenu(
                expanded = menu,
                onExpandedChange = { menu = it },
                width = 220.dp,
                anchor = {
                    MochiBarIconButton(
                        onClick = { menu = !menu },
                        modifier = Modifier.size(56.dp).semantics {
                            contentDescription = addLabel
                        }
                    ) {
                        ControlIcon(AppIcons.Plus, null, Modifier.size(24.dp), tint = AppColors.TextPrimary)
                    }
                }
            ) {
                AppDropdownMenuItem(
                    text = { Text(stringResource(R.string.replacement_new), color = AppColors.TextPrimary) },
                    onClick = {
                        menu = false
                        edit(ReplacementRule(UUID.randomUUID().toString(), enabled = false))
                    }
                )
                AppDropdownMenuItem(
                    text = { Text(stringResource(R.string.pur_add), color = AppColors.TextPrimary) },
                    onClick = {
                        menu = false
                        original = ""
                        name = ""
                        prompt = RulePrompt.GROUP
                    }
                )
            }
        }
        when (prompt) {
            RulePrompt.GROUP -> MochiDialog(
                visible = true,
                onDismissRequest = { prompt = null },
                title = stringResource(if (original.isBlank()) R.string.pur_add else R.string.rename),
                actions = persistentListOf()
            ) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ShufangTextField(name, { name = it }, Modifier.fillMaxWidth())
                    if (original.isNotEmpty()) {
                        val textColors = MochiButtonDefaults.colors(MochiButtonStyle.Text)
                        MochiButton(
                            onClick = ::deleteGroup,
                            style = MochiButtonStyle.Text,
                            colors = textColors.copy(content = AppColors.Destructive),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            cornerRadius = 12.dp,
                            minHeight = 44.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                        ) {
                            ControlIcon(AppIcons.TrashSimple, null, Modifier.size(18.dp), tint = AppColors.Destructive)
                            Spacer(Modifier.width(6.dp))
                            Text(deleteLabel, color = AppColors.Destructive, fontSize = AppType.BodySmall,
                                fontWeight = FontWeight.Medium)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
                        MochiButton(
                            onClick = { prompt = null },
                            style = MochiButtonStyle.Tonal,
                            colors = tonal.copy(
                                container = AppColors.BgGray,
                                content = AppColors.TextPrimary,
                                disabledContainer = AppColors.BgGray,
                                disabledContent = AppColors.TextSecondary
                            ),
                            cornerRadius = 14.dp,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .semantics(mergeDescendants = true) {}
                        ) {
                            Text(cancelLabel, fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold,
                                maxLines = 1)
                        }
                        val filled = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
                        MochiButton(
                            onClick = ::saveGroup,
                            enabled = canSaveGroup,
                            style = MochiButtonStyle.Filled,
                            colors = filled.copy(
                                container = AppColors.Accent,
                                content = AppColors.OnAccent,
                                disabledContainer = AppColors.BgGray,
                                disabledContent = AppColors.TextSecondary
                            ),
                            cornerRadius = 14.dp,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .semantics(mergeDescendants = true) {}
                        ) {
                            Text(saveLabel, fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold,
                                maxLines = 1)
                        }
                    }
                }
            }
            RulePrompt.MOVE -> MochiDialog(
                visible = true,
                onDismissRequest = { prompt = null },
                title = stringResource(R.string.pur_group),
                actions = persistentListOf(
                    MochiDialogAction(label = cancelLabel, role = MochiDialogActionRole.Cancel,
                        onClick = { prompt = null })
                )
            ) {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState())
                ) {
                    (groups + "").distinct().forEachIndexed { index, dest ->
                        if (index > 0) InsetHairline(startIndent = 0.dp)
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .pressClickable(onClickLabel = dest) { moveSelected(dest) }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                dest.ifBlank { stringResource(R.string.pur_none) },
                                color = AppColors.TextPrimary,
                                fontSize = AppType.Body
                            )
                        }
                    }
                }
            }
            RulePrompt.DELETE -> MochiDialog(
                visible = true,
                onDismissRequest = { prompt = null },
                title = deleteLabel,
                message = stringResource(R.string.pur_confirm),
                actions = persistentListOf(
                    MochiDialogAction(label = cancelLabel, role = MochiDialogActionRole.Cancel,
                        onClick = { prompt = null }),
                    MochiDialogAction(label = deleteLabel, role = MochiDialogActionRole.Destructive,
                        onClick = ::deleteSelected)
                )
            )
            null -> Unit
        }
    }, lazyBody = {
        item("commands") {
            val label = if (picked == null) stringResource(R.string.rules_select)
            else stringResource(R.string.done) + " (${selection.size})"
            commands(RuleCommandSpec(label,
                AppIcons.CheckCircle, enabled = picked != null || byId.isNotEmpty()) {
                picked = if (picked == null) emptySet() else null
            })
        }
        item("selection") {
            Column(Modifier.padding(bottom = AppSpace.md)) {
                AnimatedVisibility(
                    visible = picked != null,
                    enter = expandVertically(tween(enter)) + fadeIn(tween(enter)),
                    exit = shrinkVertically(tween(exit)) + fadeOut(tween(exit))
                ) {
                    PurificationSelectionBar(
                        selection = selection,
                        allIds = byId.keys,
                        onSelectionChange = { picked = it },
                        onMove = { prompt = RulePrompt.MOVE },
                        onExport = { export(selection) },
                        onDelete = { prompt = RulePrompt.DELETE }
                    )
                }
            }
        }
        for (group in groupDrag.draftOrder ?: groups) {
            val rules = members[group].orEmpty()
            val open = group !in folded && groupDrag.draggedItem == null
            item("group:$group") {
                val roundedBottom = !open || rules.isEmpty()
                val shape = AppRoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomEnd = if (roundedBottom) 16.dp else 0.dp,
                    bottomStart = if (roundedBottom) 16.dp else 0.dp
                )
                Row(
                    reorderableItemMotion(group, groupDrag, motion)
                        .padding(start = AppSpace.page, end = AppSpace.page, top = 8.dp,
                            bottom = if (roundedBottom) 8.dp else 0.dp)
                        .fillMaxWidth()
                        .clip(shape)
                        .background(AppColors.CardBg, shape)
                        .then(handle(group))
                        .clickable { folded = if (group in folded) folded - group else folded + group }
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (open) AppIcons.CaretDown else AppIcons.CaretRight, null,
                        Modifier.size(16.dp), tint = AppColors.TextSecondary
                    )
                    Text(
                        group.ifBlank { stringResource(R.string.pur_none) },
                        Modifier.weight(1f).padding(start = 6.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold
                    )
                    Text(rules.size.toString(), color = AppColors.TextSecondary, fontSize = AppType.Caption)
                    if (group.isNotBlank()) Icon(
                        AppIcons.DotsThreeVertical, stringResource(R.string.rename),
                        Modifier.clickable { original = group; name = group; prompt = RulePrompt.GROUP }
                            .padding(13.dp).size(18.dp), tint = AppColors.TextSecondary
                    )
                }
            }
            val visible = if (open) rules else rules.filter { "child:${it.id}" == childDrag.draggedItem }
            itemsIndexed(visible.map { it.id }, key = { _, id -> "child:$id" }) { index, id ->
                val rule = byId.getValue(id)
                val isLast = index == visible.lastIndex
                val shape = AppRoundedCornerShape(
                    bottomEnd = if (isLast) 16.dp else 0.dp,
                    bottomStart = if (isLast) 16.dp else 0.dp
                )
                val rowMotion = if (motion && !childDrag.isFloating("child:$id")) Modifier.animateItem()
                else reorderableItemMotion("child:$id", childDrag, motion)
                Column(
                    rowMotion
                        .padding(start = AppSpace.page, end = AppSpace.page,
                            bottom = if (isLast) 8.dp else 0.dp)
                        .fillMaxWidth()
                        .clip(shape)
                        .background(AppColors.CardBg, shape)
                        .clickable {
                            if (picked == null) edit(rule)
                            else picked = if (id in selection) selection - id else selection + id
                        }
                ) {
                    InsetHairline(startIndent = 16.dp)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            rule.name.ifBlank { rule.find },
                            Modifier.weight(1f).padding(end = 6.dp),
                            color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (picked != null) TagSelectionIndicator(id in selection, Modifier.padding(end = 4.dp))
                        Icon(
                            AppIcons.List, stringResource(R.string.pur_drag),
                            Modifier.then(handle("child:$id", child = true)).padding(14.dp).size(20.dp),
                            tint = AppColors.TextSecondary
                        )
                    }
                }
            }
        }
        item("bottomSpace") { Spacer(Modifier.height(80.dp)) }
    }) {}
}

@Composable
private fun PurificationSelectionBar(
    selection: Set<String>,
    allIds: Set<String>,
    onSelectionChange: (Set<String>?) -> Unit,
    onMove: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = AppSpace.page).padding(top = 10.dp)) {
        val gap = 6.dp
        val size = 44.dp
        val labelWidth = ((maxWidth - size * 3 - gap * 4) / 2).coerceAtLeast(68.dp)
        val labelButton = Modifier.widthIn(min = labelWidth).heightIn(min = size)
        val all = selection == allIds
        val enabled = selection.isNotEmpty()
        val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
        val cardButtonColors = tonal.copy(
            container = AppColors.CardBg,
            content = AppColors.TextPrimary,
            disabledContainer = AppColors.CardBg,
            disabledContent = AppColors.TextSecondary
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).widthIn(min = maxWidth),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MochiButton(
                onClick = { onSelectionChange(if (all) emptySet() else allIds) },
                modifier = labelButton.semantics(mergeDescendants = true) {},
                style = MochiButtonStyle.Tonal,
                colors = cardButtonColors,
                cornerRadius = 22.dp,
                minHeight = 44.dp,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) {
                Text(
                    stringResource(if (all) R.string.rules_select_none else R.string.rules_select_all),
                    fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, maxLines = 1
                )
            }
            MochiButton(
                onClick = { onSelectionChange(allIds - selection) },
                modifier = labelButton.semantics(mergeDescendants = true) {},
                style = MochiButtonStyle.Tonal,
                colors = cardButtonColors,
                cornerRadius = 22.dp,
                minHeight = 44.dp,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) {
                Text(
                    stringResource(R.string.pur_invert),
                    fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, maxLines = 1
                )
            }
            PurificationIconAction(AppIcons.Folder, stringResource(R.string.pur_group), enabled, onClick = onMove)
            PurificationIconAction(
                AppIcons.UploadSimple, stringResource(R.string.rules_export_selected), enabled, onClick = onExport
            )
            PurificationIconAction(
                AppIcons.TrashSimple, stringResource(R.string.rules_delete_selected), enabled,
                tint = AppColors.Destructive, onClick = onDelete
            )
        }
    }
}

@Composable
private fun PurificationIconAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tint: Color = AppColors.TextSecondary
) {
    val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
    MochiIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.semantics(mergeDescendants = true) {},
        style = MochiButtonStyle.Tonal,
        colors = tonal.copy(
            container = AppColors.CardBg,
            content = tint,
            disabledContainer = AppColors.CardBg,
            disabledContent = AppColors.TextSecondary
        ),
        size = 44.dp
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(21.dp),
            tint = if (enabled) tint else AppColors.TextSecondary
        )
    }
}
