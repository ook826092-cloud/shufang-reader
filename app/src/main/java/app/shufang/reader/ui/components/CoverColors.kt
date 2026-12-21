@file:Suppress("MagicNumber")
package app.shufang.reader.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import app.shufang.reader.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 书封主色缓存：供主页继续阅读卡与书封过渡动画取色（原 AmbientGlow.kt 移除氛围光晕后保留的活代码）。 */
private val coverColorCache = LruCache<String, List<Int>>(32)

/** Normalises a swatch so it reads vividly against the page: mid lightness, enough saturation. */
private fun glowTone(argb: Int): Int {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(argb, hsl)
    hsl[1] = hsl[1].coerceIn(.35f, .85f)
    hsl[2] = hsl[2].coerceIn(.48f, .68f)
    return ColorUtils.HSLToColor(hsl)
}

private fun extractCoverColors(path: String): List<Int>? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0) return null
    val sample = (maxOf(bounds.outWidth, bounds.outHeight) / 120).coerceAtLeast(1)
    val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    try {
        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        listOfNotNull(
            palette.vibrantSwatch,
            palette.lightVibrantSwatch,
            palette.mutedSwatch,
            palette.darkVibrantSwatch,
            palette.dominantSwatch
        ).map { glowTone(it.rgb) }.distinct().take(3).takeIf { it.isNotEmpty() }
    } finally {
        bitmap.recycle()
    }
}.getOrNull()

/** Shifts a colour's hue, used to build a tonal family from a single accent. */
internal fun Color.shiftHue(degrees: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[0] = (hsl[0] + degrees + 360f) % 360f
    return Color(ColorUtils.HSLToColor(hsl))
}

/** 2–3 colours sampled from a book cover (cached), falling back to the accent family. */
@Composable
internal fun rememberCoverColors(coverPath: String?): List<Color> {
    val accent = AppColors.Accent
    val fallback = remember(accent) { listOf(accent, accent.shiftHue(28f), accent.shiftHue(-24f)) }
    val colors by produceState(coverPath?.let { coverColorCache.get(it) }, coverPath) {
        if (coverPath.isNullOrBlank()) {
            value = null
            return@produceState
        }
        value = coverColorCache.get(coverPath) ?: withContext(Dispatchers.IO) { extractCoverColors(coverPath) }
            ?.also { coverColorCache.put(coverPath, it) }
    }
    return colors?.map { Color(it) }?.let { if (it.size >= 3) it else it + fallback.drop(it.size) } ?: fallback
}
