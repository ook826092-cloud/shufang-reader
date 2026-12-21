package app.shufang.reader.ui.reader

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.shufang.reader.util.markdown.MarkdownRenderer
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Regression tests for md-engine asset routing (B-01), TOC anchor fallback (C-01) and slug parity. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MarkdownEngineReaderWiringTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun snapshotAssetRouteWinsBeforeGenericAssetsHandler() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = temporaryFolder.newFolder("snapshot")
        val image = File(root, "assets/images/pic.png").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        val document = File(root, "document.md").apply { writeText("# 标题\n\n正文") }
        val loader = buildMarkdownEngineAssetLoader(context, File(root, "assets"), document)

        val response = loader.shouldInterceptRequest(
            Uri.parse("https://appassets.androidplatform.net/assets/md_engine/assets/images/pic.png")
        )
        assertNotNull("snapshot handler must answer before AssetsPathHandler 404", response)
        val ready = response!!
        assertEquals("image/png", ready.mimeType)
        val bytes = ready.data!!.use { it.readBytes() }
        assertArrayEquals(image.readBytes(), bytes)
    }

    @Test
    fun rebuiltLoaderServesTheNewSnapshotDocumentAndAssets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val firstRoot = temporaryFolder.newFolder("v1")
        val secondRoot = temporaryFolder.newFolder("v2")
        val firstDoc = File(firstRoot, "document.md").apply { writeText("# 旧稿") }
        val secondDoc = File(secondRoot, "document.md").apply { writeText("# 新稿") }
        File(secondRoot, "assets/a.png").apply { parentFile?.mkdirs(); writeBytes(byteArrayOf(9)) }

        val first = buildMarkdownEngineAssetLoader(context, File(firstRoot, "assets"), firstDoc)
        val second = buildMarkdownEngineAssetLoader(context, File(secondRoot, "assets"), secondDoc)

        val firstBody = first.shouldInterceptRequest(
            Uri.parse("https://appassets.androidplatform.net/md-document/document.md")
        )?.data?.use { it.readBytes() }?.decodeToString()
        val secondBody = second.shouldInterceptRequest(
            Uri.parse("https://appassets.androidplatform.net/md-document/document.md")
        )?.data?.use { it.readBytes() }?.decodeToString()
        assertEquals("# 旧稿", firstBody)
        assertEquals("# 新稿", secondBody)
        assertNotNull(
            second.shouldInterceptRequest(
                Uri.parse("https://appassets.androidplatform.net/assets/md_engine/assets/a.png")
            )
        )
    }

    @Test
    fun packagedReaderHtmlAndVendorAreServedThroughTheMdEnginePrefix() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val loader = buildMarkdownEngineAssetLoader(context, null, null)
        val reader = loader.shouldInterceptRequest(
            Uri.parse("https://appassets.androidplatform.net/assets/md_engine/reader.html")
        )
        assertNotNull("reader.html must resolve to assets/md_engine/reader.html", reader)
        assertEquals("text/html", reader!!.mimeType)
        assertEquals("utf-8", reader.encoding)
        val html = reader.data!!.use { it.readBytes().decodeToString() }
        assertTrue(html.contains("sf-flow"))
        val engine = loader.shouldInterceptRequest(
            Uri.parse("https://appassets.androidplatform.net/assets/md_engine/md-engine.js")
        )
        assertEquals("application/javascript", engine?.mimeType)
        assertNull(
            "path traversal must not escape md_engine/",
            loader.shouldInterceptRequest(
                Uri.parse("https://appassets.androidplatform.net/assets/md_engine/%2E%2E/html/privacy.html")
            )?.data?.use { input -> input.readBytes().takeIf { bytes -> bytes.isNotEmpty() } }
        )
    }

    @Test
    fun anchorNavigationFallsBackToHeadingIndexWhenAnchorMisses() {
        val js = markdownAnchorNavigationJs("第一章概述", 3)
        assertNotNull(js)
        assertTrue(js!!.contains("window.ShufangMd.goToAnchor(\"第一章概述\""))
        assertTrue(js.contains("|| window.ShufangMd && window.ShufangMd.goToHeading(3,{smooth:true,flash:true})"))
        assertNull(markdownAnchorNavigationJs(null, -1))
        assertEquals(
            "window.ShufangMd && window.ShufangMd.goToHeading(0,{smooth:true,flash:true})",
            markdownAnchorNavigationJs("", 0)
        )
    }

    @Test
    fun slugRulesMatchEngineTitlesForColonLongAndUnderscoreCases() {
        // 中文冒号：旧引擎把冒号折成连字符，原生解析器删除标点 → 统一为删除标点。
        assertEquals("第一章概述", MarkdownRenderer.slug("第一章：概述"))
        // 超过 30 字符不再被截断。
        val longTitle = "第一章 从鸦片战争到五四运动的历史转折与中国近代社会转型（1840-1919）"
        val longSlug = MarkdownRenderer.slug(longTitle)
        assertTrue(longSlug.length > 30)
        assertEquals("第一章-从鸦片战争到五四运动的历史转折与中国近代社会转型1840-1919", longSlug)
        // 词内下划线按 CommonMark 保留为文本，再统一折成连字符。
        assertEquals("foo-bar-的概念", MarkdownRenderer.slug("foo_bar 的概念"))
        assertEquals("c-与-rust对比", MarkdownRenderer.slug("C++ 与 Rust：对比"))

        val engineJs = locateEngineJs().readText()
        assertTrue("engine slugify must keep combining marks", engineJs.contains("\\p{M}"))
        assertTrue("engine must de-duplicate repeated heading slugs", engineJs.contains("usedSlugs"))
        assertFalse("engine must not truncate slugs to 30 chars", engineJs.contains("slice(0, 30)"))
    }

    @Test
    fun snapshotHandlerStillServesStaticSvgAsImageButRejectsDynamicSvg() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = temporaryFolder.newFolder("svg")
        val assets = File(root, "assets").apply { mkdirs() }
        File(assets, "ok.svg").writeText(
            """<svg xmlns="http://www.w3.org/2000/svg"><rect width="1" height="1"/></svg>"""
        )
        File(assets, "bad.svg").writeText("""<svg><script>alert(1)</script></svg>""")
        val loader = buildMarkdownEngineAssetLoader(context, assets, File(root, "document.md"))
        assertNotNull(
            loader.shouldInterceptRequest(
                Uri.parse("https://appassets.androidplatform.net/assets/md_engine/assets/ok.svg")
            )
        )
        val blocked = loader.shouldInterceptRequest(
            Uri.parse("https://appassets.androidplatform.net/assets/md_engine/assets/bad.svg")
        )
        assertNull(blocked?.data?.let { input -> input.use { it.readBytes().takeIf { bytes -> bytes.isNotEmpty() } } })
    }

    private fun locateEngineJs(): File = listOf(
        File("src/main/assets/md_engine/md-engine.js"),
        File("app/src/main/assets/md_engine/md-engine.js")
    ).first { it.isFile }
}
