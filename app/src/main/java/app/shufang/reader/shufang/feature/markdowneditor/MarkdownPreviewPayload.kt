@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.markdowneditor

import org.json.JSONObject

/**
 * 构造 md-engine `open` 调用的纯 JSON 载荷（可单测）：
 * 只读预览固定用 `morning` / `oled` 两套冷色主题，外链图片一律禁用（offline）。
 */
internal fun buildPreviewOpenPayload(
    markdown: String,
    isDark: Boolean,
    assetBaseUrl: String? = null
): String {
    val theme = if (isDark) "oled" else "morning"
    val style = JSONObject()
        .put("theme", theme)
        .put("fontSize", 17)
        .put("lineHeight", 1.75)
        .put("marginX", 22)
        .put("indent", false)
        .put("fontFamily", "sans")
    val payload = JSONObject()
        .put("markdown", markdown)
        .put("theme", theme)
        .put("style", style)
        .put("externalImages", false)
    if (!assetBaseUrl.isNullOrBlank()) payload.put("assetBase", assetBaseUrl)
    return payload.toString()
}
