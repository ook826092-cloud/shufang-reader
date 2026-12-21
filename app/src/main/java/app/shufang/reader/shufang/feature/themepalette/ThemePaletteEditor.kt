@file:Suppress("MagicNumber", "FunctionNaming")

package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— 颜色编辑卡（名称 / 通道 / HSB 滑块 / 预设）。

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppType
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.shape.MochiRoundedRectangle
import kotlin.math.roundToInt

private val EditorCardShape = MochiRoundedRectangle(18.dp)
private val EditorSwatchShape = MochiRoundedRectangle(10.dp)
private val PaperPresetShape = MochiRoundedRectangle(11.dp)
private val SliderThumbRadius = 13.dp
private val SliderTouchHeight = 48.dp
private val SliderTrackHeight = 10.dp
private val PresetTouchSize = 44.dp
private const val PRESET_PRESS_SCALE = 0.94f
private const val HUE_RANGE_MAX = 360f
private const val HUE_STOPS = 6

/** 当前正在编辑的颜色通道。 */
internal enum class PaletteChannel(val labelRes: Int) {
    BACKGROUND(R.string.theme_palette_channel_background),
    TEXT(R.string.theme_palette_channel_text),
    ACCENT(R.string.theme_palette_channel_accent);

    companion object {
        fun fromIndex(index: Int): PaletteChannel = entries.getOrElse(index) { BACKGROUND }
    }
}

internal fun CustomThemePalette.colorFor(channel: PaletteChannel): Int = when (channel) {
    PaletteChannel.BACKGROUND -> backgroundArgb
    PaletteChannel.TEXT -> textArgb
    PaletteChannel.ACCENT -> accentArgb
}

internal fun CustomThemePalette.edited(channel: PaletteChannel, argb: Int): CustomThemePalette = when (channel) {
    PaletteChannel.BACKGROUND -> withBackground(argb)
    PaletteChannel.TEXT -> withText(argb)
    PaletteChannel.ACCENT -> withAccent(argb)
}

@Composable
internal fun PaletteEditorCard(
    palette: CustomThemePalette,
    channel: PaletteChannel,
    hsv: PaletteHsv,
    onNameChange: (String) -> Unit,
    onChannelSelect: (PaletteChannel) -> Unit,
    onHsvChange: (PaletteHsv) -> Unit,
    onChannelColorPick: (Int) -> Unit,
    onPaperPick: (ThemePaletteColorPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(EditorCardShape)
            .background(colors.card)
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        PaletteNameField(name = palette.name, onNameChange = onNameChange)
        EditorDivider()
        PaletteChannelPicker(channel = channel, onChannelSelect = onChannelSelect)
        Spacer(Modifier.height(14.dp))
        PaletteChannelHeader(channel = channel, argb = palette.colorFor(channel))
        Spacer(Modifier.height(6.dp))
        PaletteSlidersSection(
            hsv = hsv,
            currentArgb = palette.colorFor(channel),
            onHsvChange = onHsvChange
        )
        EditorDivider()
        PalettePresetsSection(
            channel = channel,
            palette = palette,
            onChannelColorPick = onChannelColorPick,
            onPaperPick = onPaperPick
        )
    }
}

@Composable
private fun PaletteNameField(
    name: String,
    onNameChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.theme_palette_name_label),
            color = colors.textSecondary,
            fontSize = AppType.Footnote,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(6.dp))
        MochiTextField(
            value = name,
            onValueChange = { raw -> onNameChange(raw.take(CustomThemePalette.MAX_NAME_LENGTH)) },
            placeholder = stringResource(R.string.theme_palette_name_placeholder),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun EditorDivider(modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(colors.separator)
        )
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun PaletteChannelPicker(
    channel: PaletteChannel,
    onChannelSelect: (PaletteChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    val behavior = remember { MochiSegmentedDefaults.behavior(height = 44.dp) }
    MochiSegmentedControl(
        selectedIndex = channel.ordinal,
        onSelect = { index -> onChannelSelect(PaletteChannel.fromIndex(index)) },
        items = persistentListOf(
            stringResource(R.string.theme_palette_channel_background),
            stringResource(R.string.theme_palette_channel_text),
            stringResource(R.string.theme_palette_channel_accent)
        ),
        behavior = behavior,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun PaletteChannelHeader(
    channel: PaletteChannel,
    argb: Int,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val channelLabel = stringResource(channel.labelRes)
    val hex = PaletteColorMath.hex(argb)
    val swatchDesc = stringResource(R.string.theme_palette_color_swatch_desc, channelLabel, hex)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(EditorSwatchShape)
                .background(Color(argb))
                .border(0.5.dp, colors.separator, EditorSwatchShape)
                .semantics { contentDescription = swatchDesc }
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.theme_palette_channel_color_fmt, channelLabel),
                color = colors.textSecondary,
                fontSize = AppType.Footnote
            )
            Text(
                text = hex,
                color = colors.textPrimary,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.sp
            )
        }
    }
}

@Composable
private fun PaletteSlidersSection(
    hsv: PaletteHsv,
    currentArgb: Int,
    onHsvChange: (PaletteHsv) -> Unit,
    modifier: Modifier = Modifier
) {
    val hueDegrees = hsv.hue.roundToInt().coerceIn(0, 360)
    val saturationPercent = (hsv.saturation * 100f).roundToInt().coerceIn(0, 100)
    val brightnessPercent = (hsv.brightness * 100f).roundToInt().coerceIn(0, 100)
    val hueBrush = remember { hueBrush() }
    val saturationBrush = remember(hsv.hue, hsv.brightness) { saturationBrush(hsv) }
    val brightnessBrush = remember(hsv.hue, hsv.saturation) { brightnessBrush(hsv) }
    val swatch = Color(currentArgb)
    Column(modifier = modifier.fillMaxWidth()) {
        ColorChannelSlider(
            label = stringResource(R.string.theme_palette_slider_hue),
            valueText = stringResource(R.string.theme_palette_slider_value_degree, hueDegrees),
            description = stringResource(R.string.theme_palette_slider_hue_desc, hueDegrees),
            fraction = (hsv.hue / HUE_RANGE_MAX).coerceIn(0f, 1f),
            brush = hueBrush,
            swatchColor = swatch,
            onFractionChange = { fraction ->
                onHsvChange(hsv.copy(hue = (fraction * HUE_RANGE_MAX).coerceIn(0f, HUE_RANGE_MAX)))
            }
        )
        ColorChannelSlider(
            label = stringResource(R.string.theme_palette_slider_saturation),
            valueText = stringResource(R.string.theme_palette_slider_value_percent, saturationPercent),
            description = stringResource(R.string.theme_palette_slider_saturation_desc, saturationPercent),
            fraction = hsv.saturation.coerceIn(0f, 1f),
            brush = saturationBrush,
            swatchColor = swatch,
            onFractionChange = { fraction -> onHsvChange(hsv.copy(saturation = fraction)) }
        )
        ColorChannelSlider(
            label = stringResource(R.string.theme_palette_slider_brightness),
            valueText = stringResource(R.string.theme_palette_slider_value_percent, brightnessPercent),
            description = stringResource(R.string.theme_palette_slider_brightness_desc, brightnessPercent),
            fraction = hsv.brightness.coerceIn(0f, 1f),
            brush = brightnessBrush,
            swatchColor = swatch,
            onFractionChange = { fraction -> onHsvChange(hsv.copy(brightness = fraction)) }
        )
    }
}

private fun hueBrush(): Brush = Brush.horizontalGradient(
    colors = (0..HUE_STOPS).map { index ->
        Color(PaletteColorMath.hsvToArgb(index * 60f, 1f, 1f))
    }
)

private fun saturationBrush(hsv: PaletteHsv): Brush = Brush.horizontalGradient(
    listOf(
        Color(PaletteColorMath.hsvToArgb(hsv.hue, 0f, hsv.brightness)),
        Color(PaletteColorMath.hsvToArgb(hsv.hue, 1f, hsv.brightness))
    )
)

private fun brightnessBrush(hsv: PaletteHsv): Brush = Brush.horizontalGradient(
    listOf(
        Color.Black,
        Color(PaletteColorMath.hsvToArgb(hsv.hue, hsv.saturation, 1f))
    )
)

@Composable
private fun ColorChannelSlider(
    label: String,
    valueText: String,
    description: String,
    fraction: Float,
    brush: Brush,
    swatchColor: Color,
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val latestOnChange by rememberUpdatedState(onFractionChange)
    val thumbRadiusPx = with(LocalDensity.current) { SliderThumbRadius.toPx() }
    val clampedFraction = fraction.coerceIn(0f, 1f)
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        ChannelSliderHeader(label = label, valueText = valueText)
        Spacer(Modifier.height(2.dp))
        val trackHairline = colors.outline.copy(alpha = 0.35f)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(SliderTouchHeight)
                .pointerInput(thumbRadiusPx) {
                    detectTapGestures { offset ->
                        val usable = (size.width - thumbRadiusPx * 2f).coerceAtLeast(1f)
                        latestOnChange(((offset.x - thumbRadiusPx) / usable).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(thumbRadiusPx) {
                    fun applyX(x: Float) {
                        val usable = (size.width - thumbRadiusPx * 2f).coerceAtLeast(1f)
                        latestOnChange(((x - thumbRadiusPx) / usable).coerceIn(0f, 1f))
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> applyX(offset.x) },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            applyX(change.position.x)
                        }
                    )
                }
                .semantics {
                    contentDescription = description
                    stateDescription = "$label $valueText"
                }
        ) {
            val centerY = size.height / 2f
            val trackHeightPx = SliderTrackHeight.toPx()
            val trackTop = centerY - trackHeightPx / 2f
            val trackRadius = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)
            val trackPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = trackTop,
                        right = size.width,
                        bottom = trackTop + trackHeightPx,
                        cornerRadius = trackRadius
                    )
                )
            }
            drawPath(path = trackPath, brush = brush)
            drawPath(
                path = trackPath,
                color = trackHairline,
                style = Stroke(width = 0.5.dp.toPx())
            )
            val thumbX = thumbRadiusPx + (size.width - thumbRadiusPx * 2f) * clampedFraction
            val thumbCenter = Offset(thumbX, centerY)
            drawCircle(color = Color.White, radius = thumbRadiusPx, center = thumbCenter)
            drawCircle(color = swatchColor, radius = thumbRadiusPx * 0.52f, center = thumbCenter)
            drawCircle(
                color = Color.Black.copy(alpha = 0.14f),
                radius = thumbRadiusPx,
                center = thumbCenter,
                style = Stroke(width = 0.5.dp.toPx())
            )
        }
    }
}

@Composable
private fun ChannelSliderHeader(label: String, valueText: String, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = valueText,
            color = colors.textSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun PalettePresetsSection(
    channel: PaletteChannel,
    palette: CustomThemePalette,
    onChannelColorPick: (Int) -> Unit,
    onPaperPick: (ThemePaletteColorPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val currentArgb = palette.colorFor(channel)
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.theme_palette_section_paper),
            color = colors.textSecondary,
            fontSize = AppType.Footnote,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ThemePalettePresets.paperPresets.forEach { preset ->
                PresetColorDot(
                    preset = preset,
                    selected = channel == PaletteChannel.BACKGROUND && palette.backgroundArgb == preset.argb,
                    onClick = { onPaperPick(preset) },
                    shape = PaperPresetShape,
                    visualSize = 30.dp
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.theme_palette_section_presets),
            color = colors.textSecondary,
            fontSize = AppType.Footnote,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(4.dp))
        Column {
            ThemePalettePresets.applePresetRows().forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowPresets.forEach { preset ->
                        PresetColorDot(
                            preset = preset,
                            selected = currentArgb == preset.argb,
                            onClick = { onChannelColorPick(preset.argb) },
                            shape = CircleShape,
                            visualSize = 30.dp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetColorDot(
    preset: ThemePaletteColorPreset,
    selected: Boolean,
    onClick: () -> Unit,
    shape: Shape,
    visualSize: Dp,
    modifier: Modifier = Modifier
) {
    val label = stringResource(preset.labelRes)
    val interactionSource = remember { MutableInteractionSource() }
    val swatch = Color(preset.argb)
    val darkSwatch = PaletteColorMath.isDarkBackground(preset.argb)
    val checkTint = if (darkSwatch) Color.White else Color(0xFF111113)
    val hairline = if (darkSwatch) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.12f)
    Box(
        modifier = modifier
            .size(PresetTouchSize)
            .shelfPress(
                interactionSource = interactionSource,
                pressedScale = PRESET_PRESS_SCALE,
                label = "palettePresetDot"
            )
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                contentDescription = label
                this.selected = selected
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .clip(shape)
                .background(swatch)
                .border(0.5.dp, hairline, shape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                ControlIcon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = checkTint
                )
            }
        }
    }
}
