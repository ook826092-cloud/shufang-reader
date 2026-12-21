package app.shufang.reader.util.parser

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Fb2ConverterTest {
    private val pngBytes = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01, 0x02, 0x03
    )
    private val pngBase64 = Base64.getEncoder().encodeToString(pngBytes)

    private fun sampleFb2() = """
        <?xml version="1.0" encoding="UTF-8"?>
        <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
          <description>
            <title-info>
              <genre>sf</genre>
              <author><first-name>刘</first-name><middle-name>慈</middle-name><last-name>欣</last-name></author>
              <book-title>三体 &amp; 测试</book-title>
              <coverpage><image l:href="#cover.png"/></coverpage>
              <lang>zh</lang>
            </title-info>
          </description>
          <body>
            <title><p>三体</p></title>
            <section id="ch1">
              <title><p>第一章 科学边界</p></title>
              <p>这是<emphasis>斜体</emphasis>、<strong>粗体</strong>、<strikethrough>删</strikethrough>、<sub>下</sub>、<sup>上</sup>和<code>code</code>。</p>
              <empty-line/>
              <p><a l:href="#note1" type="note">[1]</a> 注释链接，<a l:href="https://example.com">外链</a>，<a l:href="javascript:alert(1)">危险链接</a>。</p>
              <poem><title><p>诗</p></title><stanza><v>第一行</v><v>第二行</v></stanza><text-author>作者</text-author></poem>
              <table><tr><th align="center">列</th></tr><tr><td>值</td></tr></table>
              <image l:href="#pic.png" alt="插图"/>
              <section>
                <title><p>第一节</p></title>
                <p>嵌套内容 &lt;script&gt;alert(1)&lt;/script&gt;</p>
              </section>
            </section>
          </body>
          <body name="notes">
            <title><p>注释</p></title>
            <section id="note1"><title><p>1</p></title><p>注释内容。</p></section>
          </body>
          <binary id="cover.png" content-type="image/png">$pngBase64</binary>
          <binary id="pic.png" content-type="image/png">$pngBase64</binary>
        </FictionBook>
    """.trimIndent()

    @Test fun parsesMetadataBodyMarkupTocAndImages() {
        val book = Fb2Converter.parse(ByteArrayInputStream(sampleFb2().toByteArray()))
        assertEquals("三体 & 测试", book.title)
        assertEquals("刘 慈 欣", book.author)
        assertEquals("zh", book.language)
        assertTrue(book.bodyHtml.contains("<em>斜体</em>"))
        assertTrue(book.bodyHtml.contains("<strong>粗体</strong>"))
        assertTrue(book.bodyHtml.contains("<s>删</s>"))
        assertTrue(book.bodyHtml.contains("<sub>下</sub>"))
        assertTrue(book.bodyHtml.contains("<sup>上</sup>"))
        assertTrue(book.bodyHtml.contains("<code>code</code>"))
        assertTrue(book.bodyHtml.contains("href=\"#note1\""))
        assertTrue(book.bodyHtml.contains("href=\"https://example.com\""))
        assertFalse(book.bodyHtml.contains("javascript:"))
        assertTrue(book.bodyHtml.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertFalse(book.bodyHtml.contains("<script>"))
        assertTrue(book.bodyHtml.contains("<table>"))
        assertTrue(book.bodyHtml.contains("align=\"center\""))
        assertTrue(book.bodyHtml.contains("<img src=\"images/pic.png\" alt=\"插图\"/>"))
        assertTrue(book.bodyHtml.contains("id=\"note1\""))
        assertEquals(listOf("ch1", "sec-1"), book.toc.map { it.anchor })
        assertEquals(listOf(1, 2), book.toc.map { it.level })
        assertEquals(listOf("第一章 科学边界", "第一节"), book.toc.map { it.title })
        assertNotNull(book.coverImageName)
        assertArrayEquals(pngBytes, book.images.getValue("images/cover.png"))
        assertArrayEquals(pngBytes, book.images.getValue("images/pic.png"))
        assertNull(book.images["images/missing.png"])
    }

    @Test fun escapesAuthorAndTitleAndHandlesNickname() {
        val xml = """
            <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
              <description><title-info>
                <author><nickname>A &lt;B&gt;</nickname></author>
                <book-title>T &amp; "Q"</book-title>
              </title-info></description>
              <body><section><p>body</p></section></body>
            </FictionBook>
        """.trimIndent()
        val book = Fb2Converter.parse(ByteArrayInputStream(xml.toByteArray()))
        assertEquals("A <B>", book.author)
        assertEquals("T & \"Q\"", book.title)
        assertEquals("und", book.language)
        assertTrue(book.toc.size == 1)
        assertEquals("doc-start", book.toc.single().anchor)
    }

    @Test(expected = Fb2ParseException::class)
    fun rejectsMalformedXml() {
        Fb2Converter.parse(ByteArrayInputStream("<FictionBook><body>".toByteArray()))
    }

    @Test(expected = Fb2ParseException::class)
    fun rejectsNonFictionBookRoot() {
        Fb2Converter.parse(ByteArrayInputStream("<html><body>no</body></html>".toByteArray()))
    }

    @Test
    fun rejectsDoctypeEntities() {
        val xml = """<?xml version="1.0"?><!DOCTYPE x [<!ENTITY a "b">]><FictionBook><body><section><p>&a;</p></section></body></FictionBook>"""
        var failed = false
        try {
            Fb2Converter.parse(ByteArrayInputStream(xml.toByteArray()))
        } catch (_: Fb2ParseException) {
            failed = true
        }
        assertTrue("DOCTYPE with entities must be rejected", failed)
    }

    @Test fun writesValidEpubArchiveWithNavigationAndImages() {
        val book = Fb2Converter.parse(ByteArrayInputStream(sampleFb2().toByteArray()))
        val bytes = ByteArrayOutputStream()
        Fb2EpubWriter.write(book, "abc123", bytes)
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes.toByteArray())).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes()
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        assertEquals("mimetype", entries.keys.first())
        assertEquals("application/epub+zip", entries.getValue("mimetype").toString(Charsets.UTF_8))
        assertTrue(entries.containsKey("META-INF/container.xml"))
        val opf = entries.getValue("OEBPS/content.opf").toString(Charsets.UTF_8)
        assertTrue(opf.contains("三体 &amp; 测试"))
        assertTrue(opf.contains("刘 慈 欣"))
        assertTrue(opf.contains("properties=\"cover-image\""))
        assertTrue(opf.contains("href=\"images/pic.png\""))
        assertTrue(opf.contains("urn:sha256:abc123"))
        val nav = entries.getValue("OEBPS/nav.xhtml").toString(Charsets.UTF_8)
        assertTrue(nav.contains("document.xhtml#ch1"))
        assertTrue(nav.contains("document.xhtml#sec-1"))
        val doc = entries.getValue("OEBPS/document.xhtml").toString(Charsets.UTF_8)
        assertTrue(doc.contains("第一章 科学边界"))
        assertArrayEquals(pngBytes, entries.getValue("OEBPS/images/pic.png"))
        assertArrayEquals(pngBytes, entries.getValue("OEBPS/images/cover.png"))

        // Every XML resource must be well-formed XHTML/XML.
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        listOf("OEBPS/document.xhtml", "OEBPS/nav.xhtml", "OEBPS/content.opf", "META-INF/container.xml").forEach { name ->
            factory.newDocumentBuilder().parse(ByteArrayInputStream(entries.getValue(name)))
        }
    }

    @Test fun dynamicSvgBinaryIsNotImported() {
        val svg = Base64.getEncoder().encodeToString("<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".toByteArray())
        val staticSvg = Base64.getEncoder().encodeToString("<svg xmlns=\"http://www.w3.org/2000/svg\"><rect width=\"1\" height=\"1\"/></svg>".toByteArray())
        val xml = """
            <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
              <description><title-info><book-title>S</book-title></title-info></description>
              <body><section><p>t</p><image l:href="#bad.svg"/><image l:href="#good.svg"/></section></body>
              <binary id="bad.svg" content-type="image/svg+xml">$svg</binary>
              <binary id="good.svg" content-type="image/svg+xml">$staticSvg</binary>
            </FictionBook>
        """.trimIndent()
        val book = Fb2Converter.parse(ByteArrayInputStream(xml.toByteArray()))
        assertFalse(book.images.containsKey("images/bad.svg"))
        assertTrue(book.images.containsKey("images/good.svg"))
        assertFalse(book.bodyHtml.contains("bad.svg"))
    }
}
