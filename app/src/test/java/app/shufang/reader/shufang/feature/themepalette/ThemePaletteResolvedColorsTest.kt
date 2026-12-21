package app.shufang.reader.shufang.feature.themepalette

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteResolvedColorsTest {

    @Test fun lightPaletteResolvesCardBrighterThanPaperAndKeepsChosenColors() {
        val palette = CustomThemePalette(
            id = "p1",
            name = "晨纸",
            backgroundArgb = 0xFFF5E6D3.toInt(),
            textArgb = 0xFF3E2723.toInt(),
            accentArgb = 0xFF007AFF.toInt(),
            isDark = false
        )
        val resolved = palette.resolveThemeColors()
        assertFalse(resolved.isDark)
        assertEquals(0xFFF5E6D3.toInt(), resolved.background.toArgb())
        assertEquals(0xFF3E2723.toInt(), resolved.textPrimary.toArgb())
        assertEquals(0xFF007AFF.toInt(), resolved.accent.toArgb())
        assertEquals(Color.White, resolved.onAccent)
        assertTrue(resolved.card.red > resolved.background.red)
        assertNotEquals(resolved.background, resolved.separator)
    }

    @Test fun darkPaletteRaisesCardAndPicksDarkTextOnBrightAccent() {
        val palette = CustomThemePalette(
            id = "p2",
            name = "夜海",
            backgroundArgb = 0xFF0B1220.toInt(),
            textArgb = 0xFFE6ECF5.toInt(),
            accentArgb = 0xFFFFCC00.toInt(),
            isDark = true
        )
        val resolved = palette.resolveThemeColors()
        assertTrue(resolved.isDark)
        assertEquals(0xFF0B1220.toInt(), resolved.background.toArgb())
        assertTrue(resolved.card.red > resolved.background.red)
        assertNotEquals(Color.White, resolved.onAccent)
    }
}
