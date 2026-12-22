@file:Suppress("MagicNumber", "FunctionNaming", "MatchingDeclarationName", "MaxLineLength")

package app.shufang.reader.ui.components

// Modified by 随身书房 (2026-12-22): iOS 27 视觉精雕 —— 封面吸色极淡氛围光晕。
// 从当前书封提取主色，在页面顶部铺一层峰值 8%–14% 的柔和渐变 + 径向色雾，
// 向下自然渐变至纯白 / 纯黑（透明即露出画布底色）；电子墨水、减少透明度、
// 自定义背景画布时自动隐藏，绝不污染冷灰白底线。

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import app.shufang.reader.ui.theme.LocalEInkMode
import app.shufang.reader.ui.theme.LocalIsDarkTheme
import app.shufang.reader.ui.theme.LocalReduceTransparency
import app.shufang.reader.ui.theme.LocalShufangBackgroundPresent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 书封氛围主色缓存：0 表示无封面 / 近中性封面（不画光晕）。 */
private val coverAmbientCache = LruCache<String, Int>(24)

/** 从本地书封文件提取柔和氛围主色；白 / 黑 / 灰等中性封面返回 null。 */
private fun extractCoverAmbientColor(path: String): Int? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 96 || bounds.outHeight / sample > 96) sample *= 2
    val bitmap = BitmapFactory.decodeFile(
        path,
        BitmapFactory.Options().apply { inSampleSize = sample }
    ) ?: return null
    try {
        val palette = Palette.from(bitmap).maximumColorCount(12).generate()
        val swatch = palette.vibrantSwatch
            ?: palette.lightVibrantSwatch
            ?: palette.mutedSwatch
            ?: palette.darkVibrantSwatch
            ?: palette.dominantSwatch
            ?: return null
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(swatch.rgb, hsl)
        if (hsl[1] < 0.14f) return null
        hsl[1] = hsl[1].coerceIn(0.38f, 0.72f)
        hsl[2] = hsl[2].coerceIn(0.42f, 0.62f)
        ColorUtils.HSLToColor(hsl)
    } finally {
        bitmap.recycle()
    }
}.getOrNull()

/** 取出书封氛围主色（IO 线程提取 + [coverAmbientCache] 缓存），无封面或中性色时返回 null。 */
@Composable
internal fun rememberCoverAmbientColor(coverPath: String?): Color? {
    val path = coverPath?.takeIf { it.isNotBlank() }
    val cached = remember(path) { path?.let { coverAmbientCache.get(it) } }
    val color by produceState(
        initialValue = cached?.takeIf { it != 0 }?.let { Color(it) },
        key1 = path
    ) {
        if (path == null) {
            value = null
            return@produceState
        }
        val hit = coverAmbientCache.get(path)
        if (hit != null) {
            value = hit.takeIf { it != 0 }?.let { Color(it) }
            return@produceState
        }
        val argb = withContext(Dispatchers.IO) { extractCoverAmbientColor(path) ?: 0 }
        coverAmbientCache.put(path, argb)
        value = argb.takeIf { it != 0 }?.let { Color(it) }
    }
    return color
}

/**
 * 封面吸色极淡氛围光晕：纯装饰背景层，放在页面内容下方（背景层）。
 *
 * 顶部垂直色雾约 8%–9%，叠加顶部中央径向柔光晕后峰值约 12%–14%，向下自然渐变至纯白 / 纯黑。
 * 电子墨水、减少透明度、自定义背景画布或无封面色时自动不绘制。
 *
 * @param coverPath 当前书封本地文件路径；为空则无光晕
 * @param height 光晕渐隐高度（默认 460dp）
 */
@Composable
internal fun CoverAmbientGlow(
    coverPath: String?,
    modifier: Modifier = Modifier,
    height: Dp = 460.dp
) {
    if (LocalEInkMode.current || LocalReduceTransparency.current || LocalShufangBackgroundPresent.current) return
    val tint = rememberCoverAmbientColor(coverPath) ?: return
    val dark = LocalIsDarkTheme.current
    val intensity = if (dark) 0.10f else 0.09f
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        drawRect(
            brush = Brush.verticalGradient(
                0f to tint.copy(alpha = intensity * 0.9f),
                0.42f to tint.copy(alpha = intensity * 0.4f),
                1f to Color.Transparent,
                endY = h
            )
        )
        val haloRadius = w * 0.78f
        val haloCenter = Offset(w * 0.5f, h * 0.22f)
        drawCircle(
            brush = Brush.radialGradient(
                0f to tint.copy(alpha = intensity * 0.45f),
                0.55f to tint.copy(alpha = intensity * 0.18f),
                1f to Color.Transparent,
                center = haloCenter,
                radius = haloRadius
            ),
            radius = haloRadius,
            center = haloCenter
        )
    }
}
