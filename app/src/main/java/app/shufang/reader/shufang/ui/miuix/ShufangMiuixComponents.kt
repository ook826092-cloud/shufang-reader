@file:Suppress("FunctionNaming", "MagicNumber", "LongParameterList", "LongMethod")

// Created by 随身书房 (2026-12-22): MIUI X 双引擎底座 —— 全 App 统一的日常基础件兜底包装。
// 所有包装件必须运行在 ShufangMiuixTheme 子树内；色彩与字阶由主题桥接层统一注入。

package app.shufang.reader.shufang.ui.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.components.MochiMenuAnchorContent
import app.shufang.reader.ui.components.ProvideMochiMenuBackdrop
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiItemLayout
import ui.feice.mochi.basic.MochiOpenMode
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonColors
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference as MiuixArrowPreference
import top.yukonga.miuix.kmp.preference.CheckboxLocation
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val DefaultCardCornerRadius = 16.dp
private val DefaultRowInsideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
private val DefaultButtonMinHeight = 44.dp
private val DefaultButtonCornerRadius = 14.dp
private val DefaultTextFieldCornerRadius = 12.dp
private val DefaultDialogCornerRadius = 20.dp
private val HairlineThickness = 0.5.dp
private val DefaultDividerStartIndent = 16.dp
private val DefaultSmallTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 8.dp)

/** MIUI X 兜底按钮语义风格。 */
enum class ShufangMiuixButtonStyle {
    /** Apple 蓝主按钮（深色 #0A84FF）。 */
    Primary,

    /** 冷灰胶囊次级按钮。 */
    Secondary,

    /** 警示红浅底危险按钮（清空 / 删除）。 */
    Destructive,

    /** 无底纯文字按钮。 */
    Text
}

/**
 * 白卡容器：包装 miuix `Card`，默认使用当前主题的卡片色（浅色纯白 / OLED #1C1C1E）与连续圆角。
 */
@Composable
fun ShufangMiuixCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = DefaultCardCornerRadius,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = ShufangTheme.colors
    val cardColors = CardDefaults.defaultColors(
        color = colors.card,
        contentColor = colors.textPrimary
    )
    if (onClick != null) {
        Card(
            modifier = modifier,
            cornerRadius = cornerRadius,
            insideMargin = insideMargin,
            colors = cardColors,
            onClick = onClick,
            content = content
        )
    } else {
        Card(
            modifier = modifier,
            cornerRadius = cornerRadius,
            insideMargin = insideMargin,
            colors = cardColors,
            content = content
        )
    }
}

/**
 * 设置行：包装 miuix `ArrowPreference` / `BasicComponent`。
 * [showChevron] 为 true 时显示右箭头（可点跳转行），false 时无箭头（信息行 / 自绘尾部内容）。
 */
@Composable
fun ShufangMiuixArrow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    insideMargin: PaddingValues = DefaultRowInsideMargin,
    startAction: (@Composable () -> Unit)? = null,
    endContent: @Composable RowScope.() -> Unit = {}
) {
    val colors = ShufangTheme.colors
    val titleColors = BasicComponentDefaults.titleColor(color = colors.textPrimary)
    val summaryColors = BasicComponentDefaults.summaryColor(color = colors.textSecondary)
    if (showChevron) {
        MiuixArrowPreference(
            title = title,
            modifier = modifier,
            titleColor = titleColors,
            summary = summary,
            summaryColor = summaryColors,
            startAction = startAction,
            endActions = endContent,
            insideMargin = insideMargin,
            onClick = onClick,
            enabled = enabled
        )
    } else {
        BasicComponent(
            modifier = modifier,
            title = title,
            titleColor = titleColors,
            summary = summary,
            summaryColor = summaryColors,
            startAction = startAction,
            endActions = { endContent() },
            insideMargin = insideMargin,
            onClick = onClick,
            enabled = enabled
        )
    }
}

/** 裸开关：包装 miuix `Switch`，颜色完全由 [ShufangMiuixTheme] 注入。 */
@Composable
fun ShufangMiuixSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors = SwitchDefaults.switchColors(),
        enabled = enabled
    )
}

/** 开关行：标题 + 说明 + 尾部开关，包装 miuix `SwitchPreference`。 */
@Composable
fun ShufangMiuixSwitchRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    insideMargin: PaddingValues = DefaultRowInsideMargin
) {
    val colors = ShufangTheme.colors
    SwitchPreference(
        checked = checked,
        onCheckedChange = onCheckedChange,
        title = title,
        modifier = modifier,
        titleColor = BasicComponentDefaults.titleColor(color = colors.textPrimary),
        summary = summary,
        summaryColor = BasicComponentDefaults.summaryColor(color = colors.textSecondary),
        switchColors = SwitchDefaults.switchColors(),
        insideMargin = insideMargin,
        enabled = enabled
    )
}

/** 复选行：尾部勾选，包装 miuix `CheckboxPreference`。 */
@Composable
fun ShufangMiuixCheckRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    insideMargin: PaddingValues = DefaultRowInsideMargin
) {
    val colors = ShufangTheme.colors
    CheckboxPreference(
        title = title,
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        titleColor = BasicComponentDefaults.titleColor(color = colors.textPrimary),
        summary = summary,
        summaryColor = BasicComponentDefaults.summaryColor(color = colors.textSecondary),
        checkboxLocation = CheckboxLocation.End,
        insideMargin = insideMargin,
        enabled = enabled
    )
}

/** 对话框：包装 miuix `OverlayDialog`（自带遮罩、进出场动画、返回键关闭与 20dp 连续圆角）。 */
@Composable
fun ShufangMiuixDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    content: @Composable () -> Unit
) {
    OverlayDialog(
        show = show,
        modifier = modifier,
        title = title,
        summary = summary,
        onDismissRequest = onDismissRequest,
        cornerRadius = DefaultDialogCornerRadius,
        content = content
    )
}

/** 纯文字按钮：包装 miuix `TextButton`，按风格取色。 */
@Composable
fun ShufangMiuixButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: ShufangMiuixButtonStyle = ShufangMiuixButtonStyle.Primary,
    minHeight: Dp = DefaultButtonMinHeight,
    cornerRadius: Dp = DefaultButtonCornerRadius
) {
    if (style == ShufangMiuixButtonStyle.Text) {
        val colors = ShufangTheme.colors
        TextButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            cornerRadius = cornerRadius,
            minHeight = minHeight,
            colors = ButtonDefaults.textButtonColors(
                color = Color.Transparent,
                disabledColor = Color.Transparent,
                textColor = colors.textPrimary,
                disabledTextColor = colors.textSecondary
            ),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        )
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            cornerRadius = cornerRadius,
            minHeight = minHeight,
            colors = shufangButtonColors(style),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
        ) {
            MiuixText(text = text, style = MiuixTheme.textStyles.button)
        }
    }
}

/** 自定义内容按钮（图标 + 文字等）：包装 miuix `Button`，内容可用 miuix 注入的前景色 LocalContentColor。 */
@Composable
fun ShufangMiuixButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: ShufangMiuixButtonStyle = ShufangMiuixButtonStyle.Primary,
    minHeight: Dp = DefaultButtonMinHeight,
    cornerRadius: Dp = DefaultButtonCornerRadius,
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        cornerRadius = cornerRadius,
        minHeight = minHeight,
        colors = shufangButtonColors(style),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        content = content
    )
}

@Composable
private fun shufangButtonColors(style: ShufangMiuixButtonStyle): ButtonColors {
    val colors = ShufangTheme.colors
    val scheme = MiuixTheme.colorScheme
    return when (style) {
        ShufangMiuixButtonStyle.Primary -> ButtonDefaults.buttonColorsPrimary()
        ShufangMiuixButtonStyle.Secondary -> ButtonDefaults.buttonColors(
            color = scheme.secondaryContainer,
            disabledColor = scheme.secondaryContainer,
            contentColor = colors.textPrimary,
            disabledContentColor = colors.textSecondary
        )
        ShufangMiuixButtonStyle.Destructive -> ButtonDefaults.buttonColors(
            color = scheme.errorContainer,
            disabledColor = scheme.errorContainer,
            contentColor = scheme.onErrorContainer,
            disabledContentColor = colors.textSecondary
        )
        ShufangMiuixButtonStyle.Text -> ButtonDefaults.buttonColors(
            color = Color.Transparent,
            disabledColor = Color.Transparent,
            contentColor = colors.textPrimary,
            disabledContentColor = colors.textSecondary
        )
    }
}

/**
 * 输入框：包装 miuix `TextField`。miuix 0.9.4 仍保留 String 重载，这里统一收口，
 * 避免各页散落重复的字段配置。
 */
@Suppress("DEPRECATION")
@Composable
fun ShufangMiuixTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    cornerRadius: Dp = DefaultTextFieldCornerRadius,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    MiuixTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        cornerRadius = cornerRadius,
        label = label,
        useLabelAsPlaceholder = label.isNotEmpty(),
        enabled = enabled,
        readOnly = readOnly,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        singleLine = singleLine
    )
}

/**
 * 下拉选择：改用 mochi-compose 官方 [MochiDropdown] 液态玻璃选择面板
 * （Thick 玻璃采样 + 边缘高光 + 弹簧开合 + 对勾选中态），替换原先的纯白 miuix 弹层。
 */
@Composable
fun ShufangMiuixDropdown(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    insideMargin: PaddingValues = DefaultRowInsideMargin
) {
    val colors = ShufangTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val mochiItems = remember(items) {
        items.map { MochiItem(label = it) }.toImmutableList()
    }
    val mochiColors = MochiDropdownDefaults.dropdownColors(
        buttonColor = Color.Transparent,
        buttonContentColor = colors.textPrimary,
        panelContentColor = colors.textPrimary,
        destructiveColor = colors.accent
    )
    val behavior = remember {
        MochiDropdownDefaults.behavior(
            openMode = MochiOpenMode.Detach,
            itemLayout = MochiItemLayout.Ios,
            align = MochiAlign.End,
            dismissDelayMillis = 0L
        )
    }
    ProvideMochiMenuBackdrop(expanded) {
        MochiDropdown(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            items = mochiItems,
            onItemClick = { index ->
                onSelectedIndexChange(index)
                expanded = false
            },
            modifier = modifier,
            enabled = enabled,
            selectedIndex = selectedIndex,
            colors = mochiColors,
            behavior = behavior,
            menuWidth = 240.dp,
            buttonPadding = PaddingValues(0.dp),
            buttonMinHeight = 56.dp,
            buttonCornerRadius = 16.dp
        ) {
            // 按钮内容画在页面录制层内，强制 LocalMochiBackdrop = null（见 MochiMenuBackdrop.kt 无环证明）。
            MochiMenuAnchorContent {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(insideMargin),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontSize = 16.sp,
                            color = if (enabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.5f)
                        )
                        if (!summary.isNullOrBlank()) {
                            Text(
                                text = summary,
                                fontSize = 13.sp,
                                color = colors.textSecondary
                            )
                        }
                    }
                    Text(
                        text = items.getOrNull(selectedIndex).orEmpty(),
                        fontSize = 14.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 140.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    ControlIcon(
                        imageVector = AppIcons.CaretDown,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = colors.textSecondary
                    )
                }
            }
        }
    }
}

/** 0.5dp 左缩进细线分隔（#E5E5EA / 深色 #2C2C2E）。 */
@Composable
fun ShufangMiuixDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = DefaultDividerStartIndent
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent),
        thickness = HairlineThickness,
        color = ShufangTheme.colors.separator
    )
}

/** 分组小标题：包装 miuix `SmallTitle`，使用当前主题的次级文字色。 */
@Composable
fun ShufangMiuixSmallTitle(
    text: String,
    modifier: Modifier = Modifier,
    insideMargin: PaddingValues = DefaultSmallTitleMargin
) {
    SmallTitle(
        text = text,
        modifier = modifier,
        textColor = ShufangTheme.colors.textSecondary,
        insideMargin = insideMargin
    )
}
