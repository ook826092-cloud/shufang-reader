@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.ui.components.DisclosureChevron
import app.shufang.reader.ui.components.PillSlider
import app.shufang.reader.ui.components.MochiMenuAnchorContent
import app.shufang.reader.ui.components.ProvideMochiMenuBackdrop
import app.shufang.reader.ui.components.SettingsIconTile
import app.shufang.reader.ui.components.SettingsIconTileGap
import app.shufang.reader.ui.components.SettingsIconTileSize
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiItemLayout
import ui.feice.mochi.basic.MochiOpenMode
import ui.feice.mochi.basic.MochiSelectionCheck
import ui.feice.mochi.basic.MochiSwitch

/** iOS Settings geometry: 16dp page margin, 14dp continuous card corners, 0.5dp inset hairline. */
internal val SettingsPageMargin = 16.dp
internal val SettingsCardRadius = 14.dp
internal val SettingsRowHorizontalPadding = 16.dp
internal val SettingsRowMinHeight = 52.dp
internal val SettingsHairlineWidth = 0.5.dp
internal val SettingsGlyphSize = 22.dp
internal val SettingsGlyphGap = 16.dp

/** Hairline start inset, aligned exactly with the row text column. */
internal object SettingsDividerInset {
    val Text: Dp = SettingsRowHorizontalPadding
    val Glyph: Dp = SettingsRowHorizontalPadding + SettingsGlyphSize + SettingsGlyphGap
    val Tile: Dp = SettingsRowHorizontalPadding + SettingsIconTileSize + SettingsIconTileGap
}

/** Pure-white grouped card on the cool-gray page; one layer, no border, no shadow. */
@Composable
internal fun DetailCard(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = SettingsPageMargin,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = AppRoundedCornerShape(SettingsCardRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .clip(shape)
            .background(AppColors.CardBg, shape),
        content = content
    )
}

/** 0.5dp hairline, left-inset to the text column (#E5E5EA in light). */
@Composable
internal fun SettingsDivider(inset: Dp = SettingsDividerInset.Text) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = inset)
            .height(SettingsHairlineWidth)
            .background(AppColors.Divider)
    )
}

/** The single row template behind every settings list item. */
@Composable
internal fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTileColor: Color? = null,
    titleColor: Color = AppColors.TextPrimary,
    value: String? = null,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    horizontalPadding: Dp = SettingsRowHorizontalPadding,
    badge: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SettingsRowMinHeight)
            .then(
                if (onClick != null) {
                    Modifier.lumiRowClickable(enabled = enabled, role = role, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .padding(horizontal = horizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            if (iconTileColor != null) {
                SettingsIconTile(icon, iconTileColor)
                Spacer(Modifier.width(SettingsIconTileGap))
            } else {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (titleColor == AppColors.Destructive) titleColor else AppColors.TextSecondary,
                    modifier = Modifier.size(SettingsGlyphSize)
                )
                Spacer(Modifier.width(SettingsGlyphGap))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = AppType.Headline,
                color = titleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = AppType.Footnote,
                    color = AppColors.TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Spacer(Modifier.width(AppSpace.sm))
            Text(
                text = value,
                fontSize = AppType.Subhead,
                color = AppColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 168.dp)
            )
        }
        if (badge != null) {
            Spacer(Modifier.width(AppSpace.sm))
            badge()
        }
        if (trailing != null) {
            Spacer(Modifier.width(AppSpace.sm))
            trailing()
        }
        if (showChevron) {
            Spacer(Modifier.width(4.dp))
            DisclosureChevron()
        }
    }
}

@NonRestartableComposable
@Composable
internal fun SettingsNavigationRow(
    label: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    icon: ImageVector? = null,
    iconTileColor: Color? = null,
    value: String? = null,
    searchLabel: Int? = null,
    enabled: Boolean = true,
    badge: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    SettingsRow(
        title = label,
        modifier = modifier.settingsSearchAnchor(searchLabel),
        subtitle = supportingText,
        icon = icon,
        iconTileColor = iconTileColor,
        value = value,
        showChevron = true,
        enabled = enabled,
        badge = badge,
        onClick = onClick,
        trailing = null
    )
}

@Composable
internal fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    searchLabel: Int? = null,
    icon: ImageVector? = null,
    iconTileColor: Color? = null,
    enabled: Boolean = true
) {
    SettingsRow(
        title = label,
        modifier = modifier.settingsSearchAnchor(searchLabel),
        subtitle = supportingText,
        icon = icon,
        iconTileColor = iconTileColor,
        showChevron = false,
        enabled = enabled,
        role = Role.Switch,
        onClick = onCheckedChange?.let { change -> { change(!checked) } },
        trailing = {
            MochiSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
    )
}

@NonRestartableComposable
@Composable
internal fun SettingsActionRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    searchLabel: Int? = null,
    enabled: Boolean = true
) {
    SettingsRow(
        title = label,
        modifier = modifier.settingsSearchAnchor(searchLabel),
        icon = icon,
        titleColor = if (destructive) AppColors.Destructive else AppColors.TextPrimary,
        showChevron = false,
        enabled = enabled,
        onClick = onClick
    )
}

@Composable
internal fun SettingsCheckRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTileColor: Color? = null,
    enabled: Boolean = true,
    horizontalPadding: Dp = SettingsRowHorizontalPadding
) {
    SettingsRow(
        title = title,
        modifier = modifier.semantics { this.selected = selected },
        subtitle = subtitle,
        icon = icon,
        iconTileColor = iconTileColor,
        showChevron = false,
        enabled = enabled,
        role = Role.RadioButton,
        horizontalPadding = horizontalPadding,
        onClick = onClick
    ) {
        MochiSelectionCheck(selected = selected)
    }
}

/**
 * iOS-style value row: label on the left, current choice + caret on the right.
 * Tapping opens mochi-compose's [MochiDropdown] selection panel.
 */
@Composable
internal fun DropdownSettingRow(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    supportingText: String? = null,
    searchLabel: Int? = null,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedIndex = options.indexOfFirst { it.first == selected }
    val selectedLabel = options.getOrNull(selectedIndex)?.second.orEmpty()
    val items = remember(options) {
        persistentListOf(*options.map { (_, display) -> MochiItem(label = display) }.toTypedArray())
    }
    val colors = MochiDropdownDefaults.dropdownColors(
        buttonColor = Color.Transparent,
        buttonContentColor = AppColors.TextSecondary,
        panelContentColor = AppColors.TextPrimary,
        destructiveColor = AppColors.Destructive
    )
    val behavior = remember {
        MochiDropdownDefaults.behavior(
            openMode = MochiOpenMode.Detach,
            itemLayout = MochiItemLayout.Ios,
            align = MochiAlign.End,
            dismissDelayMillis = 0L
        )
    }
    Row(
        modifier = modifier
            .settingsSearchAnchor(searchLabel)
            .fillMaxWidth()
            .heightIn(min = SettingsRowMinHeight)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .padding(start = SettingsRowHorizontalPadding, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(SettingsGlyphSize)
            )
            Spacer(Modifier.width(SettingsGlyphGap))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = AppType.Headline,
                color = AppColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!supportingText.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = supportingText,
                    fontSize = AppType.Footnote,
                    color = AppColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        ProvideMochiMenuBackdrop(expanded) {
            MochiDropdown(
                expanded = expanded,
                onExpandedChange = { expanded = it },
                items = items,
                onItemClick = { index ->
                    options.getOrNull(index)?.let { onSelect(it.first) }
                    expanded = false
                },
                modifier = Modifier.heightIn(min = 44.dp),
                enabled = enabled,
                selectedIndex = selectedIndex,
                colors = colors,
                behavior = behavior,
                menuWidth = 220.dp,
                buttonPadding = PaddingValues(horizontal = 8.dp),
                buttonMinHeight = 44.dp,
                buttonCornerRadius = 10.dp
            ) {
                // 按钮内容画在页面录制层内，强制 LocalMochiBackdrop = null（见 MochiMenuBackdrop.kt 无环证明）。
                MochiMenuAnchorContent {
                    Text(
                        text = selectedLabel,
                        fontSize = AppType.Subhead,
                        color = AppColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(4.dp))
                    ControlIcon(
                        AppIcons.CaretDown,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = AppColors.TextSecondary.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsSliderItem(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    steps: Int = 0,
    step: Float = 0.1f,
    verticalPadding: Dp = 12.dp,
    onValueClick: (() -> Unit)? = null,
    onDragChange: ((Float) -> Unit)? = null,
    searchLabel: Int? = null
) {
    Column(
        modifier = modifier
            .settingsSearchAnchor(searchLabel)
            .fillMaxWidth()
            .padding(horizontal = SettingsRowHorizontalPadding, vertical = verticalPadding)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(SettingsGlyphSize)
                )
                Spacer(Modifier.width(SettingsGlyphGap))
            }
            Text(
                text = label,
                fontSize = AppType.Headline,
                color = AppColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (onValueClick != null) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(AppRoundedCornerShape(8.dp))
                        .lumiRowClickable(onClick = onValueClick)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = valueText,
                        fontSize = AppType.Subhead,
                        color = AppColors.Accent,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            } else {
                Text(
                    text = valueText,
                    fontSize = AppType.Subhead,
                    color = AppColors.Accent,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(AppSpace.xs))
        PillSlider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            step = if (steps > 0) {
                (range.endInclusive - range.start) / (steps + 1)
            } else {
                step
            },
            onDragValueChange = onDragChange
        )
    }
}

internal data class SettingsChoiceOption(
    val key: String,
    val label: String,
    val subtitle: String? = null,
    val enabled: Boolean = true
)

/** Single-choice list inside a mochi dialog (iOS checkmark rows). */
@Composable
internal fun SettingsChoiceDialog(
    visible: Boolean,
    title: String,
    options: List<SettingsChoiceOption>,
    selectedKey: String?,
    onDismissRequest: () -> Unit,
    onSelect: (SettingsChoiceOption) -> Unit,
    modifier: Modifier = Modifier
) {
    val cancelLabel = stringResource(R.string.cancel)
    MochiDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = title,
        actions = persistentListOf(
            MochiDialogAction(label = cancelLabel, role = MochiDialogActionRole.Cancel, onClick = {})
        ),
        modifier = modifier,
        content = {
            Column(Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, option ->
                    if (index > 0) SettingsDivider(inset = 0.dp)
                    SettingsCheckRow(
                        title = option.label,
                        selected = option.key == selectedKey,
                        subtitle = option.subtitle,
                        enabled = option.enabled,
                        horizontalPadding = 0.dp,
                        onClick = {
                            onSelect(option)
                            onDismissRequest()
                        }
                    )
                }
            }
        }
    )
}

/** iOS alert card with one or two mochi capsule actions. */
@Composable
internal fun SettingsAlertDialog(
    visible: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    dismissLabel: String? = null,
    confirmRole: MochiDialogActionRole = MochiDialogActionRole.Primary,
    confirmEnabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    val actions = buildList {
        if (dismissLabel != null) {
            add(MochiDialogAction(label = dismissLabel, role = MochiDialogActionRole.Cancel, onClick = {}))
        }
        add(
            MochiDialogAction(
                label = confirmLabel,
                role = confirmRole,
                enabled = confirmEnabled,
                onClick = onConfirm
            )
        )
    }.toImmutableList()
    // iOS 26 / 27.2 弹窗：标题与说明居中排布，主操作胶囊跟随主题强调色（不再用黑实心块）。
    MochiDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = "",
        actions = actions,
        modifier = modifier,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (icon != null) {
                    Spacer(Modifier.height(4.dp))
                    icon()
                }
                if (title.isNotEmpty()) {
                    Text(
                        text = title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (message != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = message,
                        fontSize = 15.sp,
                        color = AppColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (content != null) {
                    Spacer(Modifier.height(6.dp))
                    content()
                }
            }
        }
    )
}
