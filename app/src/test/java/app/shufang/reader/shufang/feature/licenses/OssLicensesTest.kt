package app.shufang.reader.shufang.feature.licenses

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Modified by 随身书房 (2026-12-21): M2 —— 开源许可页数据层单测。
 *
 * 覆盖 AboutLibraries JSON 映射、外部署名 / 可选词典解析、许可全文 HTML 归一化、搜索筛选与首字母分组。
 */
class OssLicensesTest {

    private val aboutLibrariesJson = """
        {
          "libraries": [
            {
              "uniqueId": "androidx.core:core-ktx",
              "artifactVersion": "1.16.0",
              "name": "Core Kotlin Extensions",
              "description": "Kotlin extensions for core",
              "website": "https://developer.android.com/jetpack/androidx",
              "developers": [{"name": "The Android Open Source Project"}],
              "organization": {"name": "Google", "url": "https://developer.android.com"},
              "scm": {
                "connection": "scm:git:https://android.googlesource.com/platform/frameworks/support",
                "url": "scm:git:https://android.googlesource.com/platform/frameworks/support"
              },
              "licenses": ["apacheHash"]
            },
            {
              "uniqueId": "com.example:no-content",
              "artifactVersion": "1.0.0",
              "name": "No Content Lib",
              "developers": [],
              "licenses": ["apacheNoTextHash"]
            }
          ],
          "licenses": {
            "apacheHash": {
              "name": "Apache License 2.0",
              "url": "https://www.apache.org/licenses/LICENSE-2.0",
              "spdxId": "Apache-2.0",
              "content": "Apache License<br />Version 2.0 &amp; terms",
              "hash": "apacheHash"
            },
            "apacheNoTextHash": {
              "name": "Apache License 2.0",
              "url": "https://www.apache.org/licenses/LICENSE-2.0",
              "spdxId": "Apache-2.0",
              "hash": "apacheNoTextHash"
            }
          }
        }
    """.trimIndent()

    @Test
    fun mapAboutLibraries_mapsLibraryAuthorsLinksAndLicenseText() {
        val entries = mapAboutLibraries(aboutLibrariesJson)
        assertEquals(2, entries.size)

        val core = entries.first { it.coordinate == "androidx.core:core-ktx" }
        assertEquals("Core Kotlin Extensions", core.name)
        assertEquals(OssOrigin.DEPENDENCY, core.origin)
        assertEquals("1.16.0", core.version)
        assertEquals(listOf("The Android Open Source Project"), core.authors)
        assertEquals("Google", core.organization)
        assertEquals(
            "https://android.googlesource.com/platform/frameworks/support",
            core.projectUrl
        )
        assertEquals(1, core.licenses.size)
        val license = core.licenses.first()
        assertEquals("Apache License 2.0", license.name)
        assertEquals("Apache-2.0", license.spdxId)
        assertEquals("Apache License\nVersion 2.0 & terms", license.content)
        assertEquals("licenses/apache-2.0.txt", license.assetPath)

        val noContent = entries.first { it.coordinate == "com.example:no-content" }
        assertNull(noContent.licenses.first().content)
        assertEquals("licenses/apache-2.0.txt", noContent.licenses.first().assetPath)
    }

    @Test
    fun buildLicenseEntries_fallsBackToBundledAssetWhenLicenseTextMissing() {
        val entries = buildLicenseEntries(
            aboutJson = aboutLibrariesJson,
            externalJson = "{\"entries\": []}",
            catalogJson = "{\"dictionaries\": []}",
            readAsset = { path -> if (path == "licenses/apache-2.0.txt") "Bundled Apache text" else null }
        )
        val noContent = entries.dependencies.first { it.coordinate == "com.example:no-content" }
        assertEquals("Bundled Apache text", noContent.licenses.first().content)
        val core = entries.dependencies.first { it.coordinate == "androidx.core:core-ktx" }
        assertEquals("Apache License\nVersion 2.0 & terms", core.licenses.first().content)
        assertTrue(entries.external.isEmpty())
    }

    @Test
    fun parseDictionaryAttributions_keepsLicenseAttributionAndModificationNotes() {
        val catalog = """
            {
              "dictionaries": [
                {
                  "id": "chinese-xinhua",
                  "name": "中文词典（社区版）",
                  "description": "汉字与词语",
                  "source": "pwxcoo/chinese-xinhua",
                  "sourceUrl": "https://github.com/pwxcoo/chinese-xinhua",
                  "license": "MIT",
                  "attribution": "Copyright (c) 2018 PWXCOO",
                  "upstreamVersion": "fe6d6c2e8baa82187f4c96bbe042e43f96c05666",
                  "modifications": "随身书房：转换 SQLite、建立检索索引、按版本化内容规则删除部分词条。"
                },
                {
                  "id": "wordnet",
                  "name": "Open English WordNet",
                  "source": "Open English WordNet",
                  "sourceUrl": "https://github.com/globalwordnet/english-wordnet",
                  "license": "CC BY 4.0 + Princeton WordNet License",
                  "attribution": "Open English WordNet Team; Princeton University",
                  "upstreamVersion": "2025-edition",
                  "modifications": "随身书房：转换 SQLite。"
                }
              ]
            }
        """.trimIndent()

        val entries = buildLicenseEntries(
            aboutJson = "{}",
            externalJson = """
                {
                  "entries": [
                    {
                      "id": "external:libmobi",
                      "name": "libmobi",
                      "category": "内置原生库",
                      "version": "0.12",
                      "website": "https://github.com/bfabiszewski/libmobi",
                      "authors": ["Copyright 2014-2022 Bartek Fabiszewski and contributors"],
                      "notice": "LGPL v3",
                      "licenses": [
                        {"name": "LGPL-3.0-or-later", "spdxId": "LGPL-3.0-or-later", "asset": "licenses/libmobi/LGPL.txt"}
                      ]
                    }
                  ]
                }
            """.trimIndent(),
            catalogJson = catalog,
            readAsset = { path ->
                when (path) {
                    "licenses/chinese-xinhua-mit.txt" -> "MIT License\r\nCopyright (c) 2018 PWXCOO"
                    "licenses/libmobi/LGPL.txt" -> "GNU LESSER GENERAL PUBLIC LICENSE"
                    else -> null
                }
            }
        )

        assertEquals(3, entries.external.size)
        val xinhua = entries.external.first { it.id == "dictionary:chinese-xinhua" }
        assertEquals("中文词典（社区版）", xinhua.name)
        assertEquals("可选本地词典", xinhua.category)
        assertEquals(listOf("Copyright (c) 2018 PWXCOO"), xinhua.authors)
        assertEquals("fe6d6c2e8baa82187f4c96bbe042e43f96c05666", xinhua.version)
        assertEquals("https://github.com/pwxcoo/chinese-xinhua", xinhua.projectUrl)
        assertTrue(xinhua.notice.orEmpty().contains("转换 SQLite"))
        val xinhuaLicense = xinhua.licenses.single()
        assertEquals("MIT", xinhuaLicense.name)
        assertEquals("https://opensource.org/license/mit", xinhuaLicense.url)
        assertEquals("MIT License\nCopyright (c) 2018 PWXCOO", xinhuaLicense.content)

        val wordnet = entries.external.first { it.id == "dictionary:wordnet" }
        assertNull(wordnet.licenses.single().content)
        assertEquals(
            "https://creativecommons.org/licenses/by/4.0/legalcode",
            wordnet.licenses.single().url
        )
        assertTrue(wordnet.licenses.single().note.orEmpty().contains("Princeton WordNet License"))

        val libmobi = entries.external.first { it.id == "external:libmobi" }
        assertEquals("内置原生库", libmobi.category)
        assertEquals("GNU LESSER GENERAL PUBLIC LICENSE", libmobi.licenses.single().content)
        assertEquals("https://github.com/bfabiszewski/libmobi", libmobi.projectUrl)
    }

    @Test
    fun filterEntries_matchesNameAuthorLicenseAndAllTerms() {
        val entries = listOf(
            OssLicenseEntry(
                id = "dep:1",
                name = "Core Kotlin Extensions",
                origin = OssOrigin.DEPENDENCY,
                coordinate = "androidx.core:core-ktx",
                version = "1.16.0",
                authors = listOf("The Android Open Source Project"),
                licenses = listOf(OssLicenseText(name = "Apache License 2.0", spdxId = "Apache-2.0"))
            ),
            OssLicenseEntry(
                id = "dep:2",
                name = "Jsoup",
                origin = OssOrigin.DEPENDENCY,
                coordinate = "org.jsoup:jsoup",
                version = "1.22.2",
                authors = listOf("Jonathan Hedley"),
                licenses = listOf(OssLicenseText(name = "MIT License", spdxId = "MIT"))
            ),
            OssLicenseEntry(
                id = "external:x",
                name = "中文词典（社区版）",
                origin = OssOrigin.EXTERNAL,
                category = "可选本地词典",
                version = "2026.09.27.1",
                authors = listOf("Copyright (c) 2018 PWXCOO"),
                licenses = listOf(OssLicenseText(name = "MIT License"))
            )
        )

        assertEquals(3, filterEntries(entries, "   ").size)
        assertEquals(listOf("Jsoup"), filterEntries(entries, "JS").map { it.name })
        assertEquals(listOf("Jsoup"), filterEntries(entries, "hedley").map { it.name })
        assertEquals(listOf("中文词典（社区版）"), filterEntries(entries, "mit pwxcoo").map { it.name })
        assertEquals(listOf("Core Kotlin Extensions"), filterEntries(entries, "kotlin apache").map { it.name })
        assertEquals(listOf("中文词典（社区版）"), filterEntries(entries, "本地词典").map { it.name })
        assertTrue(filterEntries(entries, "no-such-library").isEmpty())
    }

    @Test
    fun groupDependencyEntries_sortsLettersAndPlacesOthersLast() {
        val entries = listOf(
            OssLicenseEntry(id = "dep:z", name = "zeta", origin = OssOrigin.DEPENDENCY),
            OssLicenseEntry(id = "dep:a", name = "Alpha", origin = OssOrigin.DEPENDENCY),
            OssLicenseEntry(id = "dep:n", name = "123 Lib", origin = OssOrigin.DEPENDENCY),
            OssLicenseEntry(id = "dep:c", name = "中文库", origin = OssOrigin.DEPENDENCY),
            OssLicenseEntry(id = "dep:b", name = "beta", origin = OssOrigin.DEPENDENCY),
            OssLicenseEntry(id = "dep:a2", name = "androidx", origin = OssOrigin.DEPENDENCY)
        )

        val groups = groupDependencyEntries(entries)
        assertEquals(listOf("A", "B", "Z", "#"), groups.map { it.first })
        assertEquals(listOf("Alpha", "androidx"), groups.first().second.map { it.name })
        assertEquals(listOf("beta"), groups[1].second.map { it.name })
        assertEquals(listOf("123 Lib", "中文库"), groups.last().second.map { it.name })
        assertEquals("A", initialKey(" androidx "))
        assertEquals("#", initialKey(""))
    }

    @Test
    fun normalizeLicenseText_handlesHtmlBreaksAndKeepsPlaceholders() {
        val raw = "Copyright (c) <year> <copyright holders>\r\n<br />\r\nPermission &amp; notice.<br>THE SOFTWARE IS PROVIDED &quot;AS IS&quot;.\n\n\n\nExtra &lt;tag&gt;."
        val normalized = normalizeLicenseText(raw)
        assertNotNull(normalized)
        assertEquals(
            "Copyright (c) <year> <copyright holders>\n\nPermission & notice.\nTHE SOFTWARE IS PROVIDED \"AS IS\".\n\nExtra <tag>.",
            normalized
        )
        assertNull(normalizeLicenseText(null))
        assertNull(normalizeLicenseText("   \n  "))
        assertFalse(normalizeLicenseText(raw)!!.contains("<br"))
    }

    @Test
    fun normalizeProjectUrl_handlesScmFormatsAndRejectsNonWebUrls() {
        assertEquals(
            "https://github.com/Kyant0/AndroidLiquidGlass",
            normalizeProjectUrl("scm:git:git@github.com:Kyant0/AndroidLiquidGlass.git")
        )
        assertEquals(
            "https://github.com/square/okhttp",
            normalizeProjectUrl("scm:git:https://github.com/square/okhttp.git")
        )
        assertEquals(
            "https://github.com/example/lib",
            normalizeProjectUrl("github.com/example/lib")
        )
        assertEquals(
            "https://gitlab.com/example/lib",
            normalizeProjectUrl("git@gitlab.com:example/lib.git")
        )
        assertNull(normalizeProjectUrl("scm:git:https://example.com/private.git".replace("https://", "svn://")))
        assertNull(normalizeProjectUrl(""))
        assertNull(normalizeProjectUrl(null))
    }
}
