@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.themepalette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M3 Issue #45 调色器纯 JVM 单测：WCAG 对比度边界、Hex、HSV 换算与深浅底判定。 */
class PaletteColorMathTest {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test
    fun blackOnWhiteAndWhiteOnBlackReachWcagMaximum() {
        assertEquals(21.0, PaletteColorMath.contrastRatio(black, white), 1e-9)
        assertEquals(21.0, PaletteColorMath.contrastRatio(white, black), 1e-9)
        assertEquals(1.0, PaletteColorMath.contrastRatio(black, black), 1e-9)
        assertEquals(
            PaletteColorMath.contrastRatio(0xFF007AFF.toInt(), white),
            PaletteColorMath.contrastRatio(white, 0xFF007AFF.toInt()),
            1e-9
        )
    }

    @Test
    fun wcagContrastThresholdsAreInclusiveAtBoundaries() {
        assertEquals(PaletteContrastLevel.AAA, PaletteContrastLevel.fromRatio(7.0))
        assertEquals(PaletteContrastLevel.AA, PaletteContrastLevel.fromRatio(6.9999))
        assertEquals(PaletteContrastLevel.AA, PaletteContrastLevel.fromRatio(4.5))
        assertEquals(PaletteContrastLevel.AA_LARGE, PaletteContrastLevel.fromRatio(4.4999))
        assertEquals(PaletteContrastLevel.AA_LARGE, PaletteContrastLevel.fromRatio(3.0))
        assertEquals(PaletteContrastLevel.INSUFFICIENT, PaletteContrastLevel.fromRatio(2.9999))
        assertEquals(PaletteContrastLevel.INSUFFICIENT, PaletteContrastLevel.fromRatio(Double.NaN))
        assertEquals(PaletteContrastLevel.INSUFFICIENT, PaletteContrastLevel.fromRatio(Double.POSITIVE_INFINITY))
    }

    @Test
    fun knownWcagGrayPairsLandOnExpectedLevels() {
        // #767676 on white ≈ 4.54:1 (AA pass); #777777 on white ≈ 4.48:1 (AA fail, large only).
        val passesAa = PaletteColorMath.contrastRatio(0xFF767676.toInt(), white)
        val failsAa = PaletteColorMath.contrastRatio(0xFF777777.toInt(), white)
        assertTrue(passesAa >= 4.5)
        assertTrue(failsAa < 4.5)
        assertEquals(PaletteContrastLevel.AA, PaletteContrastLevel.fromRatio(passesAa))
        assertEquals(PaletteContrastLevel.AA_LARGE, PaletteContrastLevel.fromRatio(failsAa))
    }

    @Test
    fun hexFormattingAndParsingAreTolerantYetStrict() {
        val appleBlue = 0xFF007AFF.toInt()
        assertEquals("#007AFF", PaletteColorMath.hex(appleBlue))
        assertEquals("#000000", PaletteColorMath.hex(0x00000000))
        assertEquals(appleBlue, PaletteColorMath.parseHex("#007aff"))
        assertEquals(appleBlue, PaletteColorMath.parseHex("  007AFF  "))
        assertEquals(0xFFFFFFFF.toInt(), PaletteColorMath.parseHex("#fff"))
        assertEquals(0xFF112233.toInt(), PaletteColorMath.parseHex("#123"))
        assertNull(PaletteColorMath.parseHex(""))
        assertNull(PaletteColorMath.parseHex("#12"))
        assertNull(PaletteColorMath.parseHex("#12345"))
        assertNull(PaletteColorMath.parseHex("#GGGGGG"))
        assertNull(PaletteColorMath.parseHex("blue"))
        assertEquals(appleBlue, PaletteColorMath.opaque(0x00007AFF))
    }

    @Test
    fun hsvConvertsPrimaryAndBoundaryColors() {
        assertEquals(0xFFFF0000.toInt(), PaletteColorMath.hsvToArgb(0f, 1f, 1f))
        assertEquals(0xFFFFFF00.toInt(), PaletteColorMath.hsvToArgb(60f, 1f, 1f))
        assertEquals(0xFF00FF00.toInt(), PaletteColorMath.hsvToArgb(120f, 1f, 1f))
        assertEquals(0xFF00FFFF.toInt(), PaletteColorMath.hsvToArgb(180f, 1f, 1f))
        assertEquals(0xFF0000FF.toInt(), PaletteColorMath.hsvToArgb(240f, 1f, 1f))
        assertEquals(0xFFFF00FF.toInt(), PaletteColorMath.hsvToArgb(300f, 1f, 1f))
        assertEquals(0xFFFF0000.toInt(), PaletteColorMath.hsvToArgb(360f, 1f, 1f))
        assertEquals(0xFFFF0000.toInt(), PaletteColorMath.hsvToArgb(-360f, 1f, 1f))
        assertEquals(white, PaletteColorMath.hsvToArgb(200f, 0f, 1f))
        assertEquals(black, PaletteColorMath.hsvToArgb(200f, 1f, 0f))
        // 超额输入的饱和度 / 明度被收敛到合法范围。
        assertEquals(0xFF0000FF.toInt(), PaletteColorMath.hsvToArgb(240f, 5f, 9f))
    }

    @Test
    fun argbToHsvRoundTripsThroughHsvToArgb() {
        val samples = listOf(
            0xFF007AFF.toInt(),
            0xFFFF3B30.toInt(),
            0xFFFFCC00.toInt(),
            0xFF1C1C1E.toInt(),
            0xFFF2F2F7.toInt(),
            0xFF34C759.toInt(),
            0xFFA2845E.toInt()
        )
        samples.forEach { argb ->
            val hsv = PaletteColorMath.argbToHsv(argb)
            assertTrue(hsv.hue in 0f..360f)
            assertTrue(hsv.saturation in 0f..1f)
            assertTrue(hsv.brightness in 0f..1f)
            assertEquals(argb, PaletteColorMath.hsvToArgb(hsv))
        }
        val red = PaletteColorMath.argbToHsv(0xFFFF0000.toInt())
        assertEquals(0f, red.hue, 1e-3f)
        assertEquals(1f, red.saturation, 1e-3f)
        assertEquals(1f, red.brightness, 1e-3f)
        val gray = PaletteColorMath.argbToHsv(0xFF808080.toInt())
        assertEquals(0f, gray.saturation, 1e-4f)
    }

    @Test
    fun darkBackgroundClassificationMatchesReaderThreshold() {
        assertTrue(PaletteColorMath.isDarkBackground(0xFF000000.toInt()))
        assertTrue(PaletteColorMath.isDarkBackground(0xFF1C1C1E.toInt()))
        assertTrue(PaletteColorMath.isDarkBackground(0xFF007AFF.toInt()))
        assertFalse(PaletteColorMath.isDarkBackground(0xFFFFFFFF.toInt()))
        assertFalse(PaletteColorMath.isDarkBackground(0xFFF2F2F7.toInt()))
        assertFalse(PaletteColorMath.isDarkBackground(0xFFFFCC00.toInt()))
    }

    @Test
    fun suggestedTextColorPicksHigherContrastSide() {
        assertEquals(0xFFF5F5F7.toInt(), PaletteColorMath.suggestedTextColor(black))
        assertEquals(0xFF111113.toInt(), PaletteColorMath.suggestedTextColor(white))
        assertEquals(0xFF111113.toInt(), PaletteColorMath.suggestedTextColor(0xFFFFCC00.toInt()))
        assertEquals(0xFFF5F5F7.toInt(), PaletteColorMath.suggestedTextColor(0xFF1C1C1E.toInt()))
    }
}
