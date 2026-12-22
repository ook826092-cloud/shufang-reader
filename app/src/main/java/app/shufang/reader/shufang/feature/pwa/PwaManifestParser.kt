@file:Suppress("MagicNumber", "ReturnCount", "TooManyFunctions", "LoopWithTooManyJumpStatements")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— PWA manifest.json / 单 HTML 兜底解析（纯 Kotlin）。

import java.util.Locale
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.json.JSONArray
import org.json.JSONObject

object PwaManifestParser {
    private const val MAX_NAME_LENGTH = 80
    private const val MAX_FIELD_LENGTH = 200
    private const val MAX_ICONS = 32
    private const val DEFAULT_NAME = "网页应用"
    private const val DEFAULT_START_URL = "index.html"

    private val TITLE_PATTERN = Regex("""<title\b[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TAG_PATTERN = Regex("""<[^>]+>""")
    private val META_PATTERN = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val ATTR_PATTERN = Regex(
        """([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))"""
    )
    private val WHITESPACE_PATTERN = Regex("""\s+""")
    private val DEC_ENTITY_PATTERN = Regex("""&#(\d{1,7});""")
    private val HEX_ENTITY_PATTERN = Regex("""&#[xX]([0-9a-fA-F]{1,6});""")

    fun parseManifest(json: String, fallbackName: String): PwaManifest? {
        val text = json.trim().removePrefix("\uFEFF").trim()
        if (text.isEmpty()) return null
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val fallback = cleanName(fallbackName) ?: DEFAULT_NAME
        val rawName = cleanName(root.stringOrNull("name"))
        val rawShortName = cleanName(root.stringOrNull("short_name"))
        val name = rawName ?: rawShortName ?: fallback
        val shortName = rawShortName ?: name
        val startUrl = PwaPathPolicy.sanitizeStartUrl(root.stringOrNull("start_url"), DEFAULT_START_URL)
        val icons = parseIcons(root.optJSONArray("icons"))
        val themeColor = PwaPathPolicy.normalizeColor(root.stringOrNull("theme_color"))
        val backgroundColor = PwaPathPolicy.normalizeColor(root.stringOrNull("background_color"))
        val display = PwaDisplayMode.fromManifest(root.stringOrNull("display"))
        return PwaManifest(
            name = name,
            shortName = shortName,
            startUrl = startUrl,
            icons = icons,
            themeColor = themeColor,
            backgroundColor = backgroundColor,
            display = display,
            isHtmlFallback = false
        )
    }

    /** 单个 `.html` 或没有 manifest 的入口页面兜底：标题、theme-color 与文件名回退。 */
    fun parseHtml(html: String, fallbackName: String): PwaManifest {
        val title = extractTitle(html)
        val fallback = cleanName(fallbackName.substringBeforeLast('.')) ?: DEFAULT_NAME
        val name = title ?: fallback
        val themeColor = extractMetaContent(html, "theme-color")?.let(PwaPathPolicy::normalizeColor)
        return PwaManifest(
            name = name,
            shortName = name,
            startUrl = DEFAULT_START_URL,
            icons = persistentListOf(),
            themeColor = themeColor,
            backgroundColor = null,
            display = PwaDisplayMode.FULLSCREEN,
            isHtmlFallback = true
        )
    }

    private fun parseIcons(array: JSONArray?): ImmutableList<PwaIcon> {
        if (array == null) return persistentListOf()
        val icons = ArrayList<PwaIcon>()
        var index = 0
        while (index < array.length() && icons.size < MAX_ICONS) {
            val item = array.optJSONObject(index)
            index++
            if (item == null) continue
            val rawSrc = item.stringOrNull("src") ?: continue
            val src = PwaPathPolicy.normalizeRelativePath(rawSrc, decodePercent = true, allowLeadingSlash = true)
                ?: continue
            if (!PwaPathPolicy.isImageFile(src)) continue
            icons.add(
                PwaIcon(
                    src = src,
                    sizes = item.stringOrNull("sizes")?.take(MAX_FIELD_LENGTH),
                    type = item.stringOrNull("type")?.take(MAX_FIELD_LENGTH),
                    purpose = item.stringOrNull("purpose")?.take(MAX_FIELD_LENGTH)
                )
            )
        }
        return icons.toPersistentList()
    }

    private fun extractTitle(html: String): String? {
        val raw = TITLE_PATTERN.find(html)?.groupValues?.getOrNull(1) ?: return null
        val withoutTags = TAG_PATTERN.replace(raw, " ")
        return cleanName(decodeHtmlEntities(withoutTags))
    }

    private fun extractMetaContent(html: String, name: String): String? {
        for (tag in META_PATTERN.findAll(html)) {
            val attrs = parseAttributes(tag.value)
            if (attrs["name"].equals(name, ignoreCase = true)) {
                return attrs["content"]?.trim()?.takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    private fun parseAttributes(tag: String): Map<String, String> {
        val result = HashMap<String, String>()
        for (match in ATTR_PATTERN.findAll(tag)) {
            val value = match.groupValues[2].ifEmpty { match.groupValues[3].ifEmpty { match.groupValues[4] } }
            result[match.groupValues[1].lowercase(Locale.ROOT)] = decodeHtmlEntities(value)
        }
        return result
    }

    private fun decodeHtmlEntities(value: String): String {
        var decoded = value
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
        decoded = DEC_ENTITY_PATTERN.replace(decoded) { match ->
            val code = match.groupValues[1].toIntOrNull()?.takeIf { Character.isValidCodePoint(it) } ?: return@replace " "
            String(Character.toChars(code))
        }
        decoded = HEX_ENTITY_PATTERN.replace(decoded) { match ->
            val code = match.groupValues[1].toIntOrNull(16)?.takeIf { Character.isValidCodePoint(it) }
                ?: return@replace " "
            String(Character.toChars(code))
        }
        return decoded
    }

    private fun cleanName(raw: String?): String? {
        val collapsed = raw?.replace(WHITESPACE_PATTERN, " ")?.trim().orEmpty()
        if (collapsed.isEmpty()) return null
        return collapsed.take(MAX_NAME_LENGTH)
    }
}
