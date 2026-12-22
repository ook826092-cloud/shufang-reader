package app.shufang.reader.ui.components

/*
 * Liquid Glass rendering and motion are adapted and modified from
 * AndroidLiquidGlass' LiquidToggle sample.
 * Copyright 2025 Kyant. Licensed under Apache-2.0.
 * Source: https://github.com/Kyant0/AndroidLiquidGlass
 */

import app.shufang.reader.ui.theme.LocalReduceTransparency
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import ui.feice.mochi.basic.MochiSwitch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.LocalAppTheme
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.LocalLiquidGlassTransparency
import app.shufang.reader.ui.theme.LocalMotionEnabled
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.abs
import kotlin.math.roundToInt

private val LiquidSwitchWidth = 58.dp
private val LiquidSwitchHeight = 30.dp
private val LiquidSwitchThumbWidth = 32.dp
private val LiquidSwitchThumbHeight = 24.dp
private val LiquidSwitchThumbInset = 3.dp

@Composable
fun LiquidGlassSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val eInkMode = LocalEInkMode.current
    if (eInkMode) {
        EInkSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled
        )
        return
    }

    app.shufang.reader.ui.theme.LocalAppSurfaceCustomization.current?.switchRenderer()?.let { renderer ->
        renderer.Switch(checked, onCheckedChange, modifier, enabled)
        return
    }

    // Modified by 随身书房 (2026-12-21): M2 Apple HIG 换血 —— 不再退回 Material 3 Switch，
    // 统一改走 mochi-compose 的 MochiSwitch（iOS 26 轨道比例、弹簧拇指、拖动与确认触觉）。
    MochiSwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier
    )
}

internal fun resolveSwitchTarget(
    currentChecked: Boolean,
    hasDragged: Boolean,
    dragValue: Float
): Boolean = if (hasDragged) dragValue >= 0.5f else !currentChecked

@Composable
private fun EInkSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier,
    enabled: Boolean
) {
    val interactionSource = remember { MutableInteractionSource() }
    val trackColor = if (checked) Color.Black else Color.White
    val thumbColor = if (checked) Color.White else Color(0xFF444444)
    val borderColor = if (enabled) Color.Black else Color(0xFF8A8A8A)
    val thumbAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    Box(
        modifier = modifier
            .size(width = LiquidSwitchWidth, height = LiquidSwitchHeight)
            .clip(CircleShape)
            .background(trackColor)
            .border(1.dp, borderColor, CircleShape)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .semantics {
                role = Role.Switch
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                if (!enabled) disabled()
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled && onCheckedChange != null,
                role = Role.Switch
            ) { onCheckedChange?.invoke(!checked) },
        contentAlignment = thumbAlignment
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = LiquidSwitchThumbInset)
                .size(width = LiquidSwitchThumbWidth, height = LiquidSwitchThumbHeight)
                .clip(CircleShape)
                .background(thumbColor)
                .border(1.dp, borderColor, CircleShape)
        )
    }
}
