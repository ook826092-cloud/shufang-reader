package app.shufang.reader.ui.theme

import androidx.compose.runtime.compositionLocalOf
import app.shufang.reader.domain.model.LiquidGlassSamplingQuality

val LocalLiquidGlassSamplingQuality = compositionLocalOf { LiquidGlassSamplingQuality.BALANCED }

internal val LocalSelectedLiquidGlassSamplingQuality = compositionLocalOf<LiquidGlassSamplingQuality?> { null }
internal val LocalReduceMainTabGlassSampling = compositionLocalOf { false }
