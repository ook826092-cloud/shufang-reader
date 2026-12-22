@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.pwa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M3 Issue #38：manifest.json / 单 HTML 兜底 / 路径与颜色策略纯 JVM 单测。 */
class PwaManifestParserTest {

    @Test
    fun parsesFullManifestFieldsAndFiltersUnsafeOrNonImageIcons() {
        val json = """
            {
              "name": "  我的 离线 应用  ",
              "short_name": "离线",
              "start_url": "./pages/home.html?ref=1#top",
              "theme_color": "#0A84FF",
              "background_color": "#FFFFFF",
              "display": "standalone",
              "icons": [
                {"src": "icons/192.png", "sizes": "192x192", "type": "image/png", "purpose": "any"},
                {"src": "../evil.png", "sizes": "512x512"},
                {"src": "https://example.com/icon.png"},
                {"src": "icons/not-image.txt"},
                {"sizes": "256x256"}
              ]
            }
        """.trimIndent()

        val manifest = PwaManifestParser.parseManifest(json, "fallback.zip")!!

        assertEquals("我的 离线 应用", manifest.name)
        assertEquals("离线", manifest.shortName)
        assertEquals("pages/home.html", manifest.startUrl)
        assertEquals("#0A84FF", manifest.themeColor)
        assertEquals("#FFFFFF", manifest.backgroundColor)
        assertEquals(PwaDisplayMode.STANDALONE, manifest.display)
        assertFalse(manifest.isHtmlFallback)
        assertEquals(listOf("icons/192.png"), manifest.icons.map { it.src })
        assertEquals("192x192", manifest.icons.first().sizes)
        assertEquals("image/png", manifest.icons.first().type)
        assertEquals("any", manifest.icons.first().purpose)
    }

    @Test
    fun fallsBackToShortNameOrSourceNameAndRejectsUnsafeStartUrl() {
        val shortNameOnly = PwaManifestParser.parseManifest(
            """{"start_url":"javascript:alert(1)","display":"unknown","short_name":"短名"}""",
            "我的应用.zip"
        )!!
        assertEquals("短名", shortNameOnly.name)
        assertEquals("短名", shortNameOnly.shortName)
        assertEquals("index.html", shortNameOnly.startUrl)
        assertEquals(PwaDisplayMode.BROWSER, shortNameOnly.display)

        val fallbackOnly = PwaManifestParser.parseManifest(
            """{"start_url":"/app/index.html","display":"fullscreen","theme_color":"red"}""",
            "我的应用"
        )!!
        assertEquals("我的应用", fallbackOnly.name)
        assertEquals("我的应用", fallbackOnly.shortName)
        assertEquals("app/index.html", fallbackOnly.startUrl)
        assertEquals(PwaDisplayMode.FULLSCREEN, fallbackOnly.display)
        assertNull(fallbackOnly.themeColor)
    }

    @Test
    fun rejectsCorruptManifestAndTraversalUrls() {
        assertNull(PwaManifestParser.parseManifest("not json", "x"))
        assertNull(PwaManifestParser.parseManifest("", "x"))
        assertNull(PwaManifestParser.parseManifest("   ", "x"))

        val traversal = PwaManifestParser.parseManifest(
            """{"name":"A","start_url":"../secret.html"}""",
            "x"
        )!!
        assertEquals("index.html", traversal.startUrl)

        val external = PwaManifestParser.parseManifest(
            """{"name":"A","start_url":"https://evil.example/app/"}""",
            "x"
        )!!
        assertEquals("index.html", external.startUrl)

        val protocolRelative = PwaManifestParser.parseManifest(
            """{"name":"A","start_url":"//evil.example/app/"}""",
            "x"
        )!!
        assertEquals("index.html", protocolRelative.startUrl)
    }

    @Test
    fun htmlFallbackParsesTitleThemeColorAndFileNameFallback() {
        val html = """
            <!doctype html>
            <html>
              <head>
                <title> 我的 笔记 &amp; 工具 </title>
                <meta content="#FF9500" name="theme-color">
              </head>
              <body>hi</body>
            </html>
        """.trimIndent()
        val manifest = PwaManifestParser.parseHtml(html, "我的网页.html")

        assertEquals("我的 笔记 & 工具", manifest.name)
        assertEquals("我的 笔记 & 工具", manifest.shortName)
        assertEquals("#FF9500", manifest.themeColor)
        assertEquals("index.html", manifest.startUrl)
        assertEquals(PwaDisplayMode.FULLSCREEN, manifest.display)
        assertTrue(manifest.isHtmlFallback)

        val noTitle = PwaManifestParser.parseHtml("<html><body>hi</body></html>", "离线手册.html")
        assertEquals("离线手册", noTitle.name)
        assertEquals(PwaDisplayMode.FULLSCREEN, noTitle.display)
        assertNull(noTitle.themeColor)
        assertTrue(noTitle.isHtmlFallback)
    }

    @Test
    fun pathPolicyBlocksTraversalAbsoluteAndControlCharacters() {
        assertNull(PwaPathPolicy.normalizeRelativePath("../a.png"))
        assertNull(PwaPathPolicy.normalizeRelativePath("%2e%2e/a.png"))
        assertNull(PwaPathPolicy.normalizeRelativePath("a/../../b.png"))
        assertNull(PwaPathPolicy.normalizeRelativePath("/abs.png"))
        assertNull(PwaPathPolicy.normalizeRelativePath("C:/windows/a.png"))
        assertNull(PwaPathPolicy.normalizeRelativePath("a/\u0000b.png"))
        assertNull(PwaPathPolicy.normalizeRelativePath(""))
        assertEquals("a b/c.png", PwaPathPolicy.normalizeRelativePath("a%20b/./c.png"))
        assertEquals("images/bg.png", PwaPathPolicy.normalizeRelativePath("images\\bg.png", decodePercent = false))
        assertEquals("root.png", PwaPathPolicy.normalizeRelativePath("/root.png", allowLeadingSlash = true))
    }

    @Test
    fun colorPolicyParsesShortLongAndAlphaHex() {
        assertEquals(0xFF0A84FF.toInt(), PwaPathPolicy.parseColorArgb("#0A84FF"))
        assertEquals(0xFF112233.toInt(), PwaPathPolicy.parseColorArgb("#123"))
        assertEquals(0x80112233.toInt(), PwaPathPolicy.parseColorArgb("#11223380"))
        assertNull(PwaPathPolicy.parseColorArgb("blue"))
        assertNull(PwaPathPolicy.parseColorArgb("#12345"))
        assertTrue(PwaPathPolicy.isDarkArgb(0xFF000000.toInt()))
        assertFalse(PwaPathPolicy.isDarkArgb(0xFFFFFFFF.toInt()))
    }

    @Test
    fun webOriginIsolatesEachAppOnItsOwnHost() {
        assertEquals("pwa-abc123.androidplatform.net", PwaWebOrigin.host("abc123"))
        assertEquals("https://pwa-abc123.androidplatform.net/index.html", PwaWebOrigin.entryUrl("abc123", "index.html"))
        assertTrue(PwaWebOrigin.isInAppUrl("abc123", "https", "pwa-abc123.androidplatform.net", -1, "/index.html"))
        assertFalse(PwaWebOrigin.isInAppUrl("abc123", "https", "pwa-other.androidplatform.net", -1, "/index.html"))
        assertFalse(PwaWebOrigin.isInAppUrl("abc123", "http", "pwa-abc123.androidplatform.net", -1, "/index.html"))
        assertFalse(PwaWebOrigin.isInAppUrl("abc123", "https", "example.com", 443, "/"))
    }
}
