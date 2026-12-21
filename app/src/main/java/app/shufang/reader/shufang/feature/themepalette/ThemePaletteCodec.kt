@file:Suppress("ReturnCount")

package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— JSON 编解码（org.json，纯 JVM 可测）。

import org.json.JSONArray
import org.json.JSONObject

/**
 * 调色器 JSON 编解码：
 * ```json
 * { "version": 1, "activeId": "palette_ab12cd34", "palettes": [ { ... } ] }
 * ```
 * 解码对脏数据宽容：非法 JSON 返回空状态；单条坏数据只跳过该条；重复 id 只保留第一条。
 */
object ThemePaletteCodec {
    const val VERSION: Int = 1

    private const val KEY_VERSION = "version"
    private const val KEY_ACTIVE_ID = "activeId"
    private const val KEY_PALETTES = "palettes"
    private const val KEY_ID = "id"
    private const val KEY_NAME = "name"
    private const val KEY_BACKGROUND = "background"
    private const val KEY_TEXT = "text"
    private const val KEY_ACCENT = "accent"
    private const val KEY_DARK = "dark"

    fun encode(state: ThemePaletteState): String {
        val root = JSONObject()
        root.put(KEY_VERSION, VERSION)
        state.activeId?.takeIf { it.isNotBlank() }?.let { root.put(KEY_ACTIVE_ID, it) }
        val palettes = JSONArray()
        state.palettes.forEach { palette -> palettes.put(palette.toJson()) }
        root.put(KEY_PALETTES, palettes)
        return root.toString()
    }

    fun decode(raw: String?): ThemePaletteState {
        if (raw.isNullOrBlank()) return ThemePaletteState()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return ThemePaletteState()
        val array = root.optJSONArray(KEY_PALETTES) ?: return ThemePaletteState()
        val seenIds = mutableSetOf<String>()
        val palettes = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val palette = item.toPalette() ?: continue
                if (seenIds.add(palette.id)) add(palette)
            }
        }
        val requestedActiveId = root.optString(KEY_ACTIVE_ID, "").trim().takeIf { it.isNotEmpty() }
        val activeId = requestedActiveId?.takeIf { id -> palettes.any { it.id == id } }
        return ThemePaletteState(palettes = palettes, activeId = activeId)
    }

    private fun CustomThemePalette.toJson(): JSONObject = JSONObject().apply {
        put(KEY_ID, id)
        put(KEY_NAME, name)
        put(KEY_BACKGROUND, PaletteColorMath.hex(backgroundArgb))
        put(KEY_TEXT, PaletteColorMath.hex(textArgb))
        put(KEY_ACCENT, PaletteColorMath.hex(accentArgb))
        put(KEY_DARK, isDark)
    }

    private fun JSONObject.toPalette(): CustomThemePalette? {
        val id = optString(KEY_ID, "").trim().takeIf { it.isNotEmpty() } ?: return null
        val background = PaletteColorMath.parseHex(optString(KEY_BACKGROUND, "")) ?: return null
        val text = PaletteColorMath.parseHex(optString(KEY_TEXT, "")) ?: return null
        val accent = PaletteColorMath.parseHex(optString(KEY_ACCENT, "")) ?: return null
        val name = CustomThemePalette.normalizeName(optString(KEY_NAME, ""))
        return CustomThemePalette(
            id = id,
            name = name,
            backgroundArgb = background,
            textArgb = text,
            accentArgb = accent,
            isDark = PaletteColorMath.isDarkBackground(background)
        ).normalized()
    }
}
