@file:Suppress("MagicNumber", "FunctionNaming")

package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— iOS 26+ / 27.2 极简 Liquid Glass 界面。
// 纯白 / 冷灰 #F2F2F7 / OLED 纯黑 #000000，胶囊主次按钮、0.5dp 细线、克制按压反馈，全量简体中文来自 strings.xml。

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.shape.MochiRoundedRectangle

private val PageMargin = 16.dp
private val PreviewShape = MochiRoundedRectangle(22.dp)
private val TileSwatchShape = MochiRoundedRectangle(14.dp)
private val TileShape = MochiRoundedRectangle(18.dp)
private val StatusGreen = Color(0xFF34C759)
private val StatusOrange = Color(0xFFFF9500)
private val StatusRed = Color(0xFFFF3B30)

private val CustomThemePaletteSaver: Saver<CustomThemePalette, Any> = listSaver(
    save = { palette ->
        listOf(
            palette.id,
            palette.name,
            palette.backgroundArgb,
            palette.textArgb,
            palette.accentArgb,
            palette.isDark
        )
    },
    restore = { values ->
        CustomThemePalette(
            id = values[0] as String,
            name = values[1] as String,
            backgroundArgb = values[2] as Int,
            textArgb = values[3] as Int,
            accentArgb = values[4] as Int,
            isDark = values[5] as Boolean
        )
    }
)

@Composable
internal fun ThemePaletteScreen(
    repository: ThemePaletteRepository,
    modifier: Modifier = Modifier,
    initialPaletteId: String? = null,
    onFinish: () -> Unit = {}
) {
    val state by repository.state.collectAsState()
    val resources = LocalResources.current
    val colors = ShufangTheme.colors
    val defaultName = stringResource(R.string.theme_palette_default_name)
    val untitledName = stringResource(R.string.theme_palette_untitled)
    var channelIndex by rememberSaveable { mutableIntStateOf(PaletteChannel.BACKGROUND.ordinal) }
    val channel = PaletteChannel.fromIndex(channelIndex)
    var draft by rememberSaveable(stateSaver = CustomThemePaletteSaver) {
        mutableStateOf(resolveInitialDraft(state, initialPaletteId, defaultName))
    }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }

    BackHandler { onFinish() }

    val persistDraft: () -> CustomThemePalette = {
        val name = CustomThemePalette.normalizeName(draft.name).ifEmpty { defaultName }
        val saved = repository.save(draft.copy(name = name))
        draft = saved
        saved
    }
    val onSave: () -> Unit = {
        val saved = persistDraft()
        AppToastBus.show(resources.getString(R.string.theme_palette_saved_toast, saved.name))
    }
    val onApply: () -> Unit = {
        val saved = persistDraft()
        repository.applyPalette(saved.id)
        AppToastBus.show(resources.getString(R.string.theme_palette_applied_toast, saved.name))
    }
    val onConfirmDelete: () -> Unit = {
        showDeleteDialog = false
        val target = draft
        val wasActive = repository.state.value.activeId == target.id
        if (target.id.isNotBlank() && repository.deletePalette(target.id)) {
            draft = resolveAfterDelete(repository.state.value, defaultName)
            val shownName = target.name.ifBlank { untitledName }
            val messageRes = if (wasActive) R.string.theme_palette_deleted_active_toast
                else R.string.theme_palette_deleted_toast
            AppToastBus.show(resources.getString(messageRes, shownName))
        }
    }

    Box(modifier = modifier.fillMaxSize().background(colors.groupedBackground)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            ThemePaletteTopBar(onBack = onFinish)
            ThemePaletteContent(
                state = state,
                draft = draft,
                channel = channel,
                untitledName = untitledName,
                onDraftChange = { draft = it },
                onChannelChange = { channelIndex = it.ordinal },
                modifier = Modifier.weight(1f)
            )
            ThemePaletteActionBar(
                canDelete = draft.id.isNotBlank(),
                onSave = onSave,
                onApply = onApply,
                onDelete = { if (draft.id.isNotBlank()) showDeleteDialog = true }
            )
        }
        if (showDeleteDialog) {
            DeletePaletteDialog(
                paletteName = draft.name.ifBlank { untitledName },
                onConfirm = onConfirmDelete,
                onDismiss = { showDeleteDialog = false }
            )
        }
    }
}

private fun resolveInitialDraft(
    state: ThemePaletteState,
    initialPaletteId: String?,
    defaultName: String
): CustomThemePalette {
    val requested = initialPaletteId?.let { state.find(it) }
    val palette = requested ?: state.activePalette ?: state.palettes.firstOrNull()
    return palette?.normalized() ?: ThemePalettePresets.defaultDraft(defaultName)
}

private fun resolveAfterDelete(state: ThemePaletteState, defaultName: String): CustomThemePalette =
    state.activePalette ?: state.palettes.firstOrNull() ?: ThemePalettePresets.defaultDraft(defaultName)

@Composable
private fun ThemePaletteTopBar(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PaletteRoundButton(
            contentDescription = stringResource(R.string.back),
            onClick = onBack
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.theme_palette_title),
            color = colors.textPrimary,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PaletteRoundButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(44.dp)
            .shelfPress(interactionSource = interactionSource, pressedScale = 0.97f, label = "paletteBack")
            .clip(CircleShape)
            .background(colors.card)
            .border(0.5.dp, colors.separator, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = AppIcons.CaretLeft,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
            tint = colors.textPrimary
        )
    }
}

@Composable
private fun ThemePaletteContent(
    state: ThemePaletteState,
    draft: CustomThemePalette,
    channel: PaletteChannel,
    untitledName: String,
    onDraftChange: (CustomThemePalette) -> Unit,
    onChannelChange: (PaletteChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val currentArgb = draft.colorFor(channel)
    var hsv by remember(draft.id, channel) { mutableStateOf(PaletteColorMath.argbToHsv(currentArgb)) }
    LaunchedEffect(currentArgb, channel, draft.id) {
        if (PaletteColorMath.hsvToArgb(hsv) != currentArgb) {
            hsv = PaletteColorMath.argbToHsv(currentArgb)
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp)
    ) {
        PaletteSectionTitle(stringResource(R.string.theme_palette_section_preview))
        ThemePalettePreviewCard(palette = draft, modifier = Modifier.padding(horizontal = PageMargin))
        ContrastStatusRow(
            palette = draft,
            modifier = Modifier
                .padding(horizontal = PageMargin)
                .padding(top = 10.dp)
        )
        if (state.palettes.isNotEmpty()) {
            PaletteSectionTitle(stringResource(R.string.theme_palette_section_saved))
            SavedPaletteStrip(
                palettes = state.palettes,
                activeId = state.activeId,
                selectedId = draft.id,
                untitledName = untitledName,
                onSelect = { selected -> onDraftChange(selected.normalized()) }
            )
        }
        PaletteSectionTitle(stringResource(R.string.theme_palette_section_colors))
        PaletteEditorCard(
            palette = draft,
            channel = channel,
            hsv = hsv,
            onNameChange = { name -> onDraftChange(draft.copy(name = name)) },
            onChannelSelect = onChannelChange,
            onHsvChange = { next ->
                hsv = next
                onDraftChange(draft.edited(channel, PaletteColorMath.hsvToArgb(next)))
            },
            onChannelColorPick = { argb -> onDraftChange(draft.edited(channel, argb)) },
            onPaperPick = { preset ->
                onChannelChange(PaletteChannel.BACKGROUND)
                onDraftChange(draft.withBackground(preset.argb))
            },
            modifier = Modifier.padding(horizontal = PageMargin)
        )
        Text(
            text = stringResource(R.string.theme_palette_footer),
            color = colors.textSecondary,
            fontSize = AppType.Footnote,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        )
    }
}

@Composable
private fun PaletteSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = ShufangTheme.colors.textSecondary,
        fontSize = AppType.Footnote,
        fontWeight = FontWeight.Medium,
        modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)
    )
}

@Composable
private fun ThemePalettePreviewCard(palette: CustomThemePalette, modifier: Modifier = Modifier) {
    val shape = PreviewShape
    val background = Color(palette.backgroundArgb)
    val foreground = Color(palette.textArgb)
    val accent = Color(palette.accentArgb)
    val hairline = if (palette.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
    val previewDesc = stringResource(
        R.string.theme_palette_preview_desc,
        PaletteColorMath.hex(palette.backgroundArgb),
        PaletteColorMath.hex(palette.textArgb),
        PaletteColorMath.hex(palette.accentArgb)
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(0.5.dp, hairline, shape)
            .semantics { contentDescription = previewDesc }
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        PreviewHeaderRow(foreground = foreground, accent = accent)
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.theme_palette_preview_heading),
            color = foreground,
            fontSize = 21.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.theme_palette_preview_body),
            color = foreground,
            fontSize = 15.sp,
            lineHeight = 27.sp,
            letterSpacing = 0.sp
        )
        Spacer(Modifier.height(14.dp))
        PreviewFooterRow(foreground = foreground, accent = accent)
    }
}

@Composable
private fun PreviewHeaderRow(foreground: Color, accent: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.theme_palette_preview_chapter),
            color = accent,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.sp
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = stringResource(R.string.theme_palette_preview_progress),
            color = foreground,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun PreviewFooterRow(foreground: Color, accent: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.theme_palette_preview_footer),
            color = foreground,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accent)
        )
    }
}

@Composable
private fun ContrastStatusRow(palette: CustomThemePalette, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    val ratio = palette.contrastRatio
    val level = PaletteContrastLevel.fromRatio(ratio)
    val statusRes = when (level) {
        PaletteContrastLevel.AAA -> R.string.theme_palette_contrast_aaa
        PaletteContrastLevel.AA -> R.string.theme_palette_contrast_aa
        PaletteContrastLevel.AA_LARGE -> R.string.theme_palette_contrast_large
        PaletteContrastLevel.INSUFFICIENT -> R.string.theme_palette_contrast_fail
    }
    val dotColor = when (level) {
        PaletteContrastLevel.AAA, PaletteContrastLevel.AA -> StatusGreen
        PaletteContrastLevel.AA_LARGE -> StatusOrange
        PaletteContrastLevel.INSUFFICIENT -> StatusRed
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 28.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(statusRes),
                color = colors.textPrimary,
                fontSize = AppType.Footnote,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.theme_palette_contrast_ratio, ratio),
                color = colors.textSecondary,
                fontSize = AppType.Footnote,
                fontWeight = FontWeight.Medium
            )
        }
        if (palette.hasLowContrast) {
            Text(
                text = stringResource(R.string.theme_palette_contrast_hint),
                color = colors.textSecondary,
                fontSize = AppType.Caption,
                lineHeight = 16.sp,
                modifier = Modifier.padding(start = 16.dp, top = 2.dp)
            )
        }
    }
}

@Composable
private fun SavedPaletteStrip(
    palettes: List<CustomThemePalette>,
    activeId: String?,
    selectedId: String,
    untitledName: String,
    onSelect: (CustomThemePalette) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = PageMargin),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(palettes, key = { it.id }) { palette ->
            SavedPaletteTile(
                palette = palette,
                isActive = palette.id == activeId,
                isSelected = selectedId.isNotBlank() && palette.id == selectedId,
                displayName = palette.name.ifBlank { untitledName },
                onClick = { onSelect(palette) }
            )
        }
    }
}

@Composable
private fun SavedPaletteTile(
    palette: CustomThemePalette,
    isActive: Boolean,
    isSelected: Boolean,
    displayName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val descRes = if (isActive) R.string.theme_palette_tile_desc_active
        else R.string.theme_palette_tile_desc
    val tileDesc = stringResource(descRes, displayName)
    val activeBadge = stringResource(R.string.theme_palette_active_badge)
    Column(
        modifier = modifier
            .width(72.dp)
            .shelfPress(interactionSource = interactionSource, pressedScale = 0.96f, label = "paletteTile")
            .clip(TileShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) { contentDescription = tileDesc }
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SavedPaletteSwatch(palette = palette, isActive = isActive, isSelected = isSelected)
        Spacer(Modifier.height(5.dp))
        Text(
            text = displayName,
            color = colors.textPrimary,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(modifier = Modifier.height(15.dp), contentAlignment = Alignment.Center) {
            if (isActive) {
                Text(
                    text = activeBadge,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SavedPaletteSwatch(
    palette: CustomThemePalette,
    isActive: Boolean,
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val glyph = stringResource(R.string.theme_palette_tile_glyph)
    Box(
        modifier = modifier
            .size(64.dp)
            .clip(TileSwatchShape)
            .background(Color(palette.backgroundArgb))
            .border(
                width = if (isSelected) 2.dp else 0.5.dp,
                color = if (isSelected) colors.pillButton else colors.separator,
                shape = TileSwatchShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = glyph,
            color = Color(palette.textArgb),
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.sp
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 9.dp)
                .width(14.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(Color(palette.accentArgb))
        )
        if (isActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(colors.pillButton),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                    tint = colors.onPillButton
                )
            }
        }
    }
}

@Composable
private fun ThemePaletteActionBar(
    canDelete: Boolean,
    onSave: () -> Unit,
    onApply: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val tonalColors = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
    val filledColors = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
    val destructive = AppColors.Destructive
    val deleteColors = tonalColors.copy(content = if (canDelete) destructive else tonalColors.disabledContent)
    Column(modifier.fillMaxWidth().background(colors.groupedBackground)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(colors.separator)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = PageMargin, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ActionButton(
                label = stringResource(R.string.delete),
                enabled = canDelete,
                style = MochiButtonStyle.Tonal,
                colors = deleteColors,
                modifier = Modifier.weight(1f),
                onClick = onDelete
            )
            ActionButton(
                label = stringResource(R.string.theme_palette_save),
                enabled = true,
                style = MochiButtonStyle.Tonal,
                colors = tonalColors,
                modifier = Modifier.weight(1f),
                onClick = onSave
            )
            ActionButton(
                label = stringResource(R.string.theme_palette_apply),
                enabled = true,
                style = MochiButtonStyle.Filled,
                colors = filledColors,
                modifier = Modifier.weight(1f),
                onClick = onApply
            )
        }
    }
}

@Composable
private fun ActionButton(
    label: String,
    enabled: Boolean,
    style: MochiButtonStyle,
    colors: ui.feice.mochi.basic.MochiButtonColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    MochiButton(
        onClick = onClick,
        enabled = enabled,
        style = style,
        colors = colors,
        modifier = modifier.heightIn(min = 50.dp),
        minHeight = 50.dp,
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
        Text(
            text = label,
            color = colors.content,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun DeletePaletteDialog(
    paletteName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.theme_palette_delete_confirm_title),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.cancel),
                role = MochiDialogActionRole.Cancel,
                onClick = onDismiss
            ),
            MochiDialogAction(
                label = stringResource(R.string.delete),
                role = MochiDialogActionRole.Destructive,
                onClick = onConfirm
            )
        ),
        modifier = modifier
    ) {
        Text(
            text = stringResource(R.string.theme_palette_delete_confirm_message, paletteName),
            color = AppColors.TextSecondary,
            fontSize = AppType.Subhead,
            lineHeight = 21.sp
        )
    }
}
