package app.shufang.reader.shufang.feature.licenses

import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.entity.Library
import com.mikepenz.aboutlibraries.entity.License
import org.json.JSONArray
import org.json.JSONObject

/**
 * Modified by 随身书房 (2026-12-21): M2 —— 开源许可页数据层。
 *
 * 依赖清单由 AboutLibraries Gradle 插件在编译期自动扫描并写入 `res/raw/aboutlibraries.json`，
 * 这里只负责把 AboutLibraries 的 JSON 映射成页面自用的不可变模型，并把两类非 Gradle 依赖
 * （随包内置组件 / 可选本地词典）合并进来。所有解析函数都是纯函数，便于 JVM 单测。
 */
enum class OssOrigin {
    /** Gradle 运行时依赖，由 AboutLibraries 编译期自动生成。 */
    DEPENDENCY,

    /** 随包内置、可选下载或应用自身等非 Gradle 依赖署名。 */
    EXTERNAL
}

data class OssLicenseText(
    val name: String,
    val spdxId: String? = null,
    val url: String? = null,
    val content: String? = null,
    /** 许可全文缺失时的本地回退资产路径（assets 相对路径）。 */
    val assetPath: String? = null,
    val note: String? = null
)

data class OssLicenseEntry(
    val id: String,
    val name: String,
    val origin: OssOrigin,
    val category: String? = null,
    val coordinate: String? = null,
    val version: String? = null,
    val description: String? = null,
    val website: String? = null,
    val projectUrl: String? = null,
    val authors: List<String> = emptyList(),
    val organization: String? = null,
    val notice: String? = null,
    val licenses: List<OssLicenseText> = emptyList()
) {
    val primaryLicenseLabel: String
        get() = licenses.joinToString(" / ") { it.name }.trim().ifEmpty { "—" }
}

data class OssLicenseEntries(
    val dependencies: List<OssLicenseEntry>,
    val external: List<OssLicenseEntry>
)

/** AboutLibraries 的原始 JSON（`R.raw.aboutlibraries`）→ 依赖条目。 */
internal fun mapAboutLibraries(json: String?): List<OssLicenseEntry> {
    if (json.isNullOrBlank()) return emptyList()
    val libs = runCatching { Libs.Builder().withJson(json).build() }.getOrNull() ?: return emptyList()
    return libs.libraries.map { it.toOssLicenseEntry() }
}

private fun Library.toOssLicenseEntry(): OssLicenseEntry {
    val normalizedWebsite = httpUrlOrNull(website)
    val normalizedProjectUrl = normalizeProjectUrl(scm?.url) ?: normalizedWebsite
    val authorNames = developers.mapNotNull { dev ->
        dev.name?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
    }.distinct()
    val organizationName = organization?.name?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
    return OssLicenseEntry(
        id = "dep:$uniqueId",
        name = name.trim().ifEmpty { uniqueId },
        origin = OssOrigin.DEPENDENCY,
        coordinate = uniqueId.trim().ifEmpty { null },
        version = artifactVersion?.trim()?.takeIf { it.isNotEmpty() },
        description = description?.trim()?.takeIf { it.isNotEmpty() && it != "null" },
        website = normalizedWebsite,
        projectUrl = normalizedProjectUrl,
        authors = authorNames,
        organization = organizationName,
        licenses = licenses.map { it.toOssLicenseText() }.sortedBy { it.name.lowercase() }
    )
}

private fun License.toOssLicenseText(): OssLicenseText = OssLicenseText(
    name = name.trim().ifEmpty { spdxId ?: "—" },
    spdxId = spdxId?.trim()?.takeIf { it.isNotEmpty() },
    url = httpUrlOrNull(url) ?: url?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
    content = normalizeLicenseText(licenseContent),
    assetPath = fallbackLicenseAsset(spdxId, name)
)

/** 解析随包内置 / 非 Gradle 组件的手工署名数据（`assets/licenses/external_attributions.json`）。 */
internal fun parseExternalAttributions(json: String?): List<OssLicenseEntry> {
    if (json.isNullOrBlank()) return emptyList()
    val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
    val entries = root.optJSONArray("entries") ?: return emptyList()
    return buildList {
        for (index in 0 until entries.length()) {
            val item = entries.optJSONObject(index) ?: continue
            val name = item.optStringOrNull("name") ?: continue
            val id = item.optStringOrNull("id") ?: "external:$index"
            val licensesJson = item.optJSONArray("licenses")
            val licenses = buildList {
                if (licensesJson != null) {
                    for (licenseIndex in 0 until licensesJson.length()) {
                        val licenseJson = licensesJson.optJSONObject(licenseIndex) ?: continue
                        val licenseName = licenseJson.optStringOrNull("name") ?: continue
                        add(
                            OssLicenseText(
                                name = licenseName,
                                spdxId = licenseJson.optStringOrNull("spdxId"),
                                url = httpUrlOrNull(licenseJson.optStringOrNull("url")),
                                content = normalizeLicenseText(licenseJson.optStringOrNull("content")),
                                assetPath = licenseJson.optStringOrNull("asset"),
                                note = licenseJson.optStringOrNull("note")
                            )
                        )
                    }
                }
            }
            add(
                OssLicenseEntry(
                    id = id,
                    name = name,
                    origin = OssOrigin.EXTERNAL,
                    category = item.optStringOrNull("category"),
                    coordinate = item.optStringOrNull("coordinate"),
                    version = item.optStringOrNull("version"),
                    description = item.optStringOrNull("description"),
                    website = httpUrlOrNull(item.optStringOrNull("website")),
                    projectUrl = normalizeProjectUrl(item.optStringOrNull("website"))
                        ?: normalizeProjectUrl(item.optStringOrNull("projectUrl")),
                    authors = item.optStringArray("authors"),
                    organization = item.optStringOrNull("organization"),
                    notice = item.optStringOrNull("notice"),
                    licenses = licenses
                )
            )
        }
    }
}

/** 解析可选本地词典清单（`assets/dictionaries/catalog.json`），保留每个词库的署名、版本与修改说明。 */
internal fun parseDictionaryAttributions(json: String?): List<OssLicenseEntry> {
    if (json.isNullOrBlank()) return emptyList()
    val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
    val dictionaries = root.optJSONArray("dictionaries") ?: return emptyList()
    return buildList {
        for (index in 0 until dictionaries.length()) {
            val item = dictionaries.optJSONObject(index) ?: continue
            val id = item.optStringOrNull("id") ?: continue
            val name = item.optStringOrNull("name") ?: continue
            val licenseName = item.optStringOrNull("license") ?: "未标注许可证"
            val sourceUrl = httpUrlOrNull(item.optStringOrNull("sourceUrl"))
            add(
                OssLicenseEntry(
                    id = "dictionary:$id",
                    name = name,
                    origin = OssOrigin.EXTERNAL,
                    category = "可选本地词典",
                    coordinate = item.optStringOrNull("source"),
                    version = item.optStringOrNull("upstreamVersion"),
                    description = item.optStringOrNull("description"),
                    website = sourceUrl,
                    projectUrl = sourceUrl,
                    authors = listOfNotNull(item.optStringOrNull("attribution")),
                    notice = item.optStringOrNull("modifications"),
                    licenses = listOf(
                        OssLicenseText(
                            name = licenseName,
                            url = dictionaryLicenseUrl(licenseName),
                            assetPath = dictionaryLicenseAsset(id),
                            note = if (licenseName.contains("WordNet", ignoreCase = true)) {
                                "Princeton WordNet License: https://wordnet.princeton.edu/license-and-commercial-use"
                            } else {
                                null
                            }
                        )
                    )
                )
            )
        }
    }
}

/** 把三类来源合成页面所需的两组条目，并为缺失全文的许可证读取本地回退文本。 */
internal fun buildLicenseEntries(
    aboutJson: String?,
    externalJson: String?,
    catalogJson: String?,
    readAsset: (String) -> String?
): OssLicenseEntries {
    fun resolve(entry: OssLicenseEntry): OssLicenseEntry = entry.copy(
        licenses = entry.licenses.map { license ->
            if (!license.content.isNullOrBlank()) {
                license
            } else {
                val loaded = license.assetPath
                    ?.let { path -> runCatching { readAsset(path) }.getOrNull() }
                    ?.let { normalizeLicenseText(it) }
                if (loaded != null) license.copy(content = loaded) else license
            }
        }
    )

    val dependencies = mapAboutLibraries(aboutJson).map(::resolve)
    val external = (parseDictionaryAttributions(catalogJson) + parseExternalAttributions(externalJson)).map(::resolve)
    return OssLicenseEntries(dependencies = dependencies, external = external)
}

/** 依赖库名称首字母分组（A–Z 在前，# 在后），供冷白分组白卡展示。 */
internal fun groupDependencyEntries(entries: List<OssLicenseEntry>): List<Pair<String, List<OssLicenseEntry>>> {
    return entries
        .sortedWith(compareBy<OssLicenseEntry> { it.name.lowercase() }.thenBy { it.id })
        .groupBy { initialKey(it.name) }
        .toSortedMap(compareBy<String> { it == "#" }.thenBy { it })
        .toList()
}

internal fun initialKey(name: String): String {
    val first = name.trim().firstOrNull() ?: return "#"
    return if (first in 'A'..'Z' || first in 'a'..'z') first.uppercaseChar().toString() else "#"
}

/** 顶部搜索框筛选：空格分词、全部命中；匹配库名、坐标、版本、作者、组织与许可证名称。 */
internal fun filterEntries(entries: List<OssLicenseEntry>, query: String): List<OssLicenseEntry> {
    val terms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return entries
    return entries.filter { entry ->
        val haystack = buildString {
            append(entry.name).append(' ')
            entry.coordinate?.let { append(it).append(' ') }
            entry.version?.let { append(it).append(' ') }
            entry.category?.let { append(it).append(' ') }
            entry.organization?.let { append(it).append(' ') }
            entry.authors.forEach { append(it).append(' ') }
            entry.licenses.forEach { license ->
                append(license.name).append(' ')
                license.spdxId?.let { append(it).append(' ') }
            }
        }.lowercase()
        terms.all { haystack.contains(it) }
    }
}

internal fun fallbackLicenseAsset(spdxId: String?, name: String?): String? {
    val key = (spdxId ?: name.orEmpty()).trim().lowercase()
    return when {
        key.contains("apache-2.0") || key.contains("apache license 2") -> "licenses/apache-2.0.txt"
        key == "gpl-3.0" || key == "gpl-3.0-only" || key == "gpl-3.0-or-later" ||
            key.contains("gnu general public license v3") -> "licenses/gpl-3.0.txt"
        else -> null
    }
}

private fun dictionaryLicenseAsset(dictionaryId: String): String? = when (dictionaryId) {
    "chinese-xinhua" -> "licenses/chinese-xinhua-mit.txt"
    else -> null
}

private fun dictionaryLicenseUrl(licenseName: String): String? {
    val key = licenseName.lowercase()
    return when {
        key.contains("cc by-sa 4.0") -> "https://creativecommons.org/licenses/by-sa/4.0/legalcode"
        key.contains("cc by 4.0") -> "https://creativecommons.org/licenses/by/4.0/legalcode"
        key.contains("mit") -> "https://opensource.org/license/mit"
        key.contains("apache") -> "https://www.apache.org/licenses/LICENSE-2.0"
        else -> null
    }
}

/** 把许可证中的简单 HTML（`<br />`、`<p>` 等）转成纯文本，保留 `<year>` 这类占位符原貌。 */
internal fun normalizeLicenseText(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    var text = raw.replace("\r\n", "\n").replace('\r', '\n')
    text = HTML_BREAK_REGEX.replace(text, "\n")
    text = HTML_BLOCK_END_REGEX.replace(text, "\n")
    text = HTML_TAG_REGEX.replace(text, "")
    text = HTML_ENTITY_REGEX.replace(text) { match ->
        when (match.groupValues[1].lowercase()) {
            "nbsp" -> " "
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos", "#39" -> "'"
            else -> match.value
        }
    }
    text = HTML_NUMERIC_ENTITY_REGEX.replace(text) { match ->
        val code = match.groupValues[1].let { digits ->
            if (match.groupValues[0].startsWith("&#x", ignoreCase = true)) {
                digits.toIntOrNull(16)
            } else {
                digits.toIntOrNull()
            }
        }
        if (code != null && code in 0..0x10FFFF) String(Character.toChars(code)) else match.value
    }
    val lines = text.split('\n').map { it.trimEnd() }
    val cleaned = lines.joinToString("\n").trim()
    val collapsed = MULTIPLE_BLANK_LINES_REGEX.replace(cleaned, "\n\n")
    return collapsed.ifBlank { null }
}

/** 规范化 POM 中常见的 SCM 地址（`scm:git:`、`git@github.com:`、`git://` 等）为可点击的网页地址。 */
internal fun normalizeProjectUrl(raw: String?): String? {
    var value = raw?.trim().orEmpty()
    if (value.isEmpty()) return null
    if (value.startsWith("scm:git:")) {
        value = value.removePrefix("scm:git:")
    } else if (value.startsWith("scm:svn:") || value.startsWith("scm:hg:")) {
        value = value.substringAfterLast("scm:").substringAfter(":").trim()
    }
    if (value.startsWith("git@github.com:")) {
        value = "https://github.com/" + value.removePrefix("git@github.com:")
    }
    if (value.startsWith("git@gitlab.com:")) {
        value = "https://gitlab.com/" + value.removePrefix("git@gitlab.com:")
    }
    if (value.startsWith("git://")) value = "https://" + value.removePrefix("git://")
    if (value.startsWith("ssh://git@")) value = "https://" + value.removePrefix("ssh://git@")
    if (value.endsWith(".git")) value = value.removeSuffix(".git")
    return when {
        value.startsWith("https://") || value.startsWith("http://") -> value
        value.startsWith("github.com/") || value.startsWith("gitlab.com/") -> "https://$value"
        else -> null
    }
}

private fun httpUrlOrNull(raw: String?): String? {
    val value = raw?.trim().orEmpty()
    return value.takeIf { it.startsWith("https://") || it.startsWith("http://") }
}

internal fun JSONObject.optStringOrNull(key: String): String? {
    val value = opt(key) ?: return null
    if (value == JSONObject.NULL) return null
    return value.toString().trim().takeIf { it.isNotEmpty() && it != "null" }
}

internal fun JSONObject.optStringArray(key: String): List<String> {
    val array: JSONArray = optJSONArray(key) ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            array.optString(index).trim().takeIf { it.isNotEmpty() && it != "null" }?.let(::add)
        }
    }
}

private val HTML_BREAK_REGEX = Regex("(?i)<br\\s*/?>")
private val HTML_BLOCK_END_REGEX = Regex("(?i)</(?:p|div|li|h[1-6]|tr|blockquote|pre)>")
private val HTML_TAG_REGEX = Regex(
    "(?i)</?(?:p|div|span|b|i|strong|em|u|ul|ol|li|a|h[1-6]|table|tr|td|th|pre|code|blockquote)\\b[^>]*>"
)
private val HTML_ENTITY_REGEX = Regex("(?i)&(nbsp|amp|lt|gt|quot|apos|#39);")
private val HTML_NUMERIC_ENTITY_REGEX = Regex("(?i)&#(x[0-9a-f]+|[0-9]+);")
private val MULTIPLE_BLANK_LINES_REGEX = Regex("\\n{3,}")
