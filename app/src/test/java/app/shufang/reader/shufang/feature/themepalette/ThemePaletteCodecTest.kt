@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.themepalette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M3 Issue #45 调色器 JSON 序列化 / 反序列化与脏数据容错边界。 */
class ThemePaletteCodecTest {

    private fun palette(
        id: String = "palette_night",
        name: String = "夜读",
        background: Int = 0xFF101014.toInt(),
        text: Int = 0xFFF5F5F7.toInt(),
        accent: Int = 0xFF5856D6.toInt()
    ): CustomThemePalette = CustomThemePalette(
        id = id,
        name = name,
        backgroundArgb = background,
        textArgb = text,
        accentArgb = accent,
        isDark = PaletteColorMath.isDarkBackground(background)
    )

    @Test
    fun roundTripPreservesPalettesAndActiveId() {
        val state = ThemePaletteState(
            palettes = listOf(
                palette(),
                palette(
                    id = "palette_paper",
                    name = "晨白",
                    background = 0xFFFFFFFF.toInt(),
                    text = 0xFF111113.toInt(),
                    accent = 0xFF007AFF.toInt()
                )
            ),
            activeId = "palette_night"
        )
        val encoded = ThemePaletteCodec.encode(state)
        assertTrue(encoded.contains("\"version\":1"))
        assertTrue(encoded.contains("\"background\":\"#101014\""))
        val decoded = ThemePaletteCodec.decode(encoded)
        assertEquals(state, decoded)
        assertEquals("palette_night", decoded.activePalette?.id)
    }

    @Test
    fun nullBlankAndCorruptPayloadsYieldEmptyState() {
        assertEquals(ThemePaletteState(), ThemePaletteCodec.decode(null))
        assertEquals(ThemePaletteState(), ThemePaletteCodec.decode(""))
        assertEquals(ThemePaletteState(), ThemePaletteCodec.decode("   "))
        assertEquals(ThemePaletteState(), ThemePaletteCodec.decode("not json"))
        assertEquals(ThemePaletteState(), ThemePaletteCodec.decode("{\"version\":1}"))
        assertEquals(ThemePaletteState(), ThemePaletteCodec.decode("{\"palettes\":\"oops\"}"))
    }

    @Test
    fun malformedEntriesAreSkippedWhileValidEntriesSurvive() {
        val raw = """
            {
              "version": 1,
              "activeId": "palette_ok",
              "palettes": [
                {"id":"palette_ok","name":" 晨白 ","background":"#FFFFFF","text":"#111113","accent":"#007AFF","dark":false},
                {"id":"","name":"无 id","background":"#FFFFFF","text":"#111113","accent":"#007AFF"},
                {"id":"palette_bad_hex","name":"坏颜色","background":"oops","text":"#111113","accent":"#007AFF"},
                {"id":"palette_missing","name":"缺正文"},
                {"id":"palette_ok","name":"重复 id","background":"#000000","text":"#FFFFFF","accent":"#FF3B30"},
                "not-an-object",
                null,
                {"id":"palette_dark","name":"通宵","background":"#000","text":"#fff","accent":"#FF9500","dark":false}
              ]
            }
        """.trimIndent()
        val decoded = ThemePaletteCodec.decode(raw)
        assertEquals(listOf("palette_ok", "palette_dark"), decoded.palettes.map { it.id })
        assertEquals("晨白", decoded.palettes.first().name)
        assertEquals("palette_ok", decoded.activeId)
        // #RGB 短格式被展开；即使存储的 dark 标错，也从背景亮度重新推导。
        assertEquals(0xFF000000.toInt(), decoded.palettes[1].backgroundArgb)
        assertTrue(decoded.palettes[1].isDark)
    }

    @Test
    fun activeIdPointingToMissingPaletteIsCleared() {
        val raw = """
            {"version":1,"activeId":"ghost","palettes":[
              {"id":"palette_a","name":"A","background":"#FFFFFF","text":"#111113","accent":"#007AFF"}
            ]}
        """.trimIndent()
        val decoded = ThemePaletteCodec.decode(raw)
        assertEquals(1, decoded.palettes.size)
        assertNull(decoded.activeId)
        assertNull(decoded.activePalette)
    }

    @Test
    fun decodeNormalizesNameTrimAndLengthAndOpaqueColors() {
        val longName = "一二三四五六七八九十十一十二十三十四十五十六十七十八十九二十二十一二十二"
        val raw = """
            {"palettes":[{"id":"p","name":" $longName ","background":"#fff","text":"#111","accent":"#007AFF"}]}
        """.trimIndent()
        val decoded = ThemePaletteCodec.decode(raw)
        val only = decoded.palettes.single()
        assertEquals(CustomThemePalette.MAX_NAME_LENGTH, only.name.length)
        assertEquals(longName.trim().take(CustomThemePalette.MAX_NAME_LENGTH), only.name)
        assertEquals(0xFFFFFFFF.toInt(), only.backgroundArgb)
        assertEquals(0xFF111111.toInt(), only.textArgb)
    }

    @Test
    fun emptyStateRoundTripsWithoutActiveId() {
        val encoded = ThemePaletteCodec.encode(ThemePaletteState())
        val decoded = ThemePaletteCodec.decode(encoded)
        assertEquals(ThemePaletteState(), decoded)
        assertNull(decoded.activeId)
    }
}
