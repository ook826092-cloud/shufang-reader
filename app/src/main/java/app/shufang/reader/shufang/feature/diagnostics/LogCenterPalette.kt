@file:Suppress("FunctionNaming")
package app.shufang.reader.shufang.feature.diagnostics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.ui.components.lumiRowClickable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 日志中心三态色板：纯白 / 冷灰白 / OLED 纯黑（与 ShufangPalette 对齐，严禁米黄暖黄）。
 */
data class LogCenterPalette(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val sheetBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val separator: Color,
    val bgGray: Color,
    val segmentTrack: Color,
    val segmentThumb: Color,
    val methodBg: Color,
    val codeBg: Color,
    val switchOn: Color,
    val switchOff: Color,
    val switchThumbOn: Color,
    val switchThumbOff: Color,
    val success: Color,
    val redirect: Color,
    val warning: Color,
    val danger: Color,
    val pillButton: Color,
    val onPillButton: Color,
    val scrim: Color
)

private val LightLogPalette = LogCenterPalette(
    isDark = false,
    canvas = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    sheetBg = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF111113),
    textSecondary = Color(0xFF6B6B70),
    separator = Color(0xFFE5E5EA),
    bgGray = Color(0xFFF2F2F7),
    segmentTrack = Color(0xFFECECEF),
    segmentThumb = Color(0xFFFFFFFF),
    methodBg = Color(0xFFF2F2F7),
    codeBg = Color(0xFFF5F5F7),
    switchOn = Color(0xFF111113),
    switchOff = Color(0xFFE5E5EA),
    switchThumbOn = Color(0xFFFFFFFF),
    switchThumbOff = Color(0xFFFFFFFF),
    success = Color(0xFF34C759),
    redirect = Color(0xFF007AFF),
    warning = Color(0xFFFF9500),
    danger = Color(0xFFFF3B30),
    pillButton = Color(0xFF111113),
    onPillButton = Color(0xFFFFFFFF),
    scrim = Color(0x47000000)
)

private val DarkLogPalette = LogCenterPalette(
    isDark = true,
    canvas = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    sheetBg = Color(0xFF111113),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFF98989F),
    separator = Color(0xFF2C2C2E),
    bgGray = Color(0xFF2C2C2E),
    segmentTrack = Color(0xFF1C1C1E),
    segmentThumb = Color(0xFF3A3A3C),
    methodBg = Color(0xFF2C2C2E),
    codeBg = Color(0xFF111113),
    switchOn = Color(0xFFF5F5F7),
    switchOff = Color(0xFF3A3A3C),
    switchThumbOn = Color(0xFF111113),
    switchThumbOff = Color(0xFFF5F5F7),
    success = Color(0xFF30D158),
    redirect = Color(0xFF0A84FF),
    warning = Color(0xFFFF9F0A),
    danger = Color(0xFFFF453A),
    pillButton = Color(0xFFF5F5F7),
    onPillButton = Color(0xFF111113),
    scrim = Color(0x8C000000)
)

@Composable
fun rememberLogCenterPalette(isDark: Boolean = isSystemInDarkTheme()): LogCenterPalette =
    if (isDark) DarkLogPalette else LightLogPalette

// ─── 通用按钮 / 开关 / 卡片 ───

@Composable
internal fun IconCircleButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    palette: LogCenterPalette = rememberLogCenterPalette(),
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(palette.card)
            .border(0.5.dp, palette.separator, CircleShape)
            .lumiRowClickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
internal fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: LogCenterPalette
) {
    // M2：手搓开关退役，统一 mochi-compose MochiSwitch（弹簧拇指 + 触觉）。
    @Suppress("UNUSED_VARIABLE") val unusedPalette = palette
    ui.feice.mochi.basic.MochiSwitch(
        checked = checked,
        onCheckedChange = { onCheckedChange(it) }
    )
}

@Composable
internal fun SettingToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: LogCenterPalette
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = description,
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        IosSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette
        )
    }
}

@Composable
internal fun SettingChoiceCard(
    title: String,
    description: String,
    currentLabel: String,
    options: List<Pair<Int?, String>>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    palette: LogCenterPalette
) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = description,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.bgGray)
                    .lumiRowClickable { expanded = !expanded }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = currentLabel,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for ((value, label) in options) {
                    val isSelected = value == selected
                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isSelected) palette.pillButton else palette.bgGray)
                            .lumiRowClickable {
                                onSelect(value)
                                expanded = false
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) palette.onPillButton else palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ClearAllButton(onClick: () -> Unit, palette: LogCenterPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.danger.copy(alpha = 0.1f))
            .lumiRowClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = androidx.compose.ui.res.stringResource(app.shufang.reader.R.string.log_clear_all),
            color = palette.danger,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

// ─── 详情通用排版 ───

@Composable
internal fun ThinDivider(palette: LogCenterPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .height(0.5.dp)
            .background(palette.separator)
    )
}

@Composable
internal fun DetailLabel(text: String, palette: LogCenterPalette) {
    Text(
        text = text,
        color = palette.textSecondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )
}

@Composable
internal fun SelectableValue(
    text: String,
    palette: LogCenterPalette,
    colorOverride: Color? = null
) {
    Text(
        text = text,
        color = colorOverride ?: palette.textPrimary,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontFamily = FontFamily.Monospace
    )
}

@Composable
internal fun CodeBlock(text: String, palette: LogCenterPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.codeBg)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = palette.textSecondary,
            fontSize = 10.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

// ─── 图标（纯 Canvas 绘制，不依赖额外图标库） ───

@Composable
internal fun ChevronLeftIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = 2.dp.toPx()
        val w = size.width
        val h = size.height
        drawLine(tint, Offset(w * 0.62f, h * 0.18f), Offset(w * 0.32f, h * 0.5f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.32f, h * 0.5f), Offset(w * 0.62f, h * 0.82f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

private const val CHEVRON_RIGHT_START_X = 0.38f
private const val CHEVRON_RIGHT_TIP_X = 0.68f
private const val CHEVRON_RIGHT_TOP_Y = 0.16f
private const val CHEVRON_RIGHT_MID_Y = 0.5f
private const val CHEVRON_RIGHT_BOTTOM_Y = 0.84f

@Composable
internal fun ChevronRightIcon(tint: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val stroke = 1.9.dp.toPx()
        val w = size.width
        val h = size.height
        drawLine(
            tint,
            Offset(w * CHEVRON_RIGHT_START_X, h * CHEVRON_RIGHT_TOP_Y),
            Offset(w * CHEVRON_RIGHT_TIP_X, h * CHEVRON_RIGHT_MID_Y),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            tint,
            Offset(w * CHEVRON_RIGHT_TIP_X, h * CHEVRON_RIGHT_MID_Y),
            Offset(w * CHEVRON_RIGHT_START_X, h * CHEVRON_RIGHT_BOTTOM_Y),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
internal fun RefreshIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = 1.9.dp.toPx()
        val w = size.width
        val h = size.height
        val inset = w * 0.16f
        val arcSize = Size(w - inset * 2, h - inset * 2)
        drawArc(
            color = tint,
            startAngle = -40f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        val ax = w * 0.78f
        val ay = h * 0.28f
        drawLine(tint, Offset(ax, ay), Offset(ax - w * 0.17f, ay - h * 0.02f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(ax, ay), Offset(ax + w * 0.03f, ay + h * 0.17f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
internal fun SlidersIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = 1.9.dp.toPx()
        val w = size.width
        val h = size.height
        val rows = listOf(0.26f to 0.38f, 0.5f to 0.64f, 0.74f to 0.44f)
        for ((yFraction, knobFraction) in rows) {
            val y = h * yFraction
            val knobX = w * knobFraction
            drawLine(tint, Offset(w * 0.14f, y), Offset(knobX - w * 0.11f, y), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(tint, Offset(knobX + w * 0.11f, y), Offset(w * 0.86f, y), strokeWidth = stroke, cap = StrokeCap.Round)
            drawCircle(tint, radius = w * 0.085f, center = Offset(knobX, y), style = Stroke(width = stroke))
        }
    }
}

@Composable
internal fun DocumentIcon(tint: Color, modifier: Modifier = Modifier, iconSize: Dp = 18.dp) {
    Canvas(modifier.size(iconSize)) {
        val stroke = 1.6.dp.toPx()
        val w = size.width
        val h = size.height
        val left = w * 0.24f
        val right = w * 0.76f
        val top = h * 0.12f
        val bottom = h * 0.88f
        drawLine(tint, Offset(left, top), Offset(right, top), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(left, top), Offset(left, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(right, top), Offset(right, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(left, bottom), Offset(right, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.36f, h * 0.42f), Offset(w * 0.64f, h * 0.42f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.36f, h * 0.62f), Offset(w * 0.58f, h * 0.62f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

// ─── 辅助函数 ───

internal fun statusColor(statusCode: Int?, palette: LogCenterPalette): Color = when (statusCode) {
    null -> palette.danger
    in 200..299 -> palette.success
    in 300..399 -> palette.redirect
    in 400..499 -> palette.warning
    else -> palette.danger
}

internal fun formatByteSize(bytes: Long): String = LargePayloadOmitter.formatBytes(bytes)

internal fun formatSummaryTime(epochMs: Long): String {
    val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    return formatter.format(Date(epochMs))
}

internal fun formatErrorTime(epochMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
    return formatter.format(Date(epochMs))
}

internal fun formatTimeOnly(epochMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
    return formatter.format(Date(epochMs))
}
