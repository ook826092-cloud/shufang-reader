@file:Suppress("MagicNumber", "ReturnCount", "LongMethod", "TooManyFunctions", "MaxLineLength")

package app.shufang.reader.pdfconversion

import java.io.File
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Packages a reflowed PDF as an EPUB 3 book (nav + NCX, shared table/figure stylesheet, packed images).
 * Pure JVM so the archive shape can be verified by JVM unit tests.
 */
internal object PdfReflowEpubWriter {
    private const val CONTAINER =
        """<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""

    private val STYLE_CSS = """
        html, body { margin: 0; padding: 0; }
        body { padding: 18px 16px 28px; padding-top: max(18px, env(safe-area-inset-top)); line-height: 1.75; overflow-wrap: break-word; }
        h1, h2, h3, h4 { line-height: 1.3; margin: 1.4em 0 0.6em; }
        p { margin: 0 0 0.75em; }
        sup { font-size: 0.72em; line-height: 0; vertical-align: super; }
        p.pdf-list-item { margin-left: 1em; text-indent: -1em; }
        p.pdf-verse { margin: 0.15em 0 0.15em 1em; }
        p.pdf-center { text-align: center; margin: 0.6em 0; }
        p.pdf-note { font-size: 0.86em; color: #6E6E73; margin: 0.35em 0; }
        p.pdf-toc { margin: 0.15em 0; }
        aside.footnote { margin: 0.8em 0 0; padding-top: 0.5em; border-top: 0.5px solid #D1D1D6; font-size: 0.86em; line-height: 1.55; color: #48484A; }
        aside.footnote p { margin: 0 0 0.35em; }
        .pdf-table-wrap { width: 100%; overflow-x: auto; -webkit-overflow-scrolling: touch; margin: 1em 0; }
        .pdf-table-wrap table { border-collapse: collapse; border-top: 0.5px solid #C7C7CC; border-bottom: 0.5px solid #C7C7CC; width: max-content; min-width: 100%; }
        .pdf-table-wrap th, .pdf-table-wrap td { border-bottom: 0.5px solid #D1D1D6; padding: 0.4em 0.6em; text-align: left; vertical-align: top; overflow-wrap: anywhere; }
        .pdf-table-wrap th { font-weight: 600; }
        .pdf-figure { margin: 1em 0; text-align: center; }
        .pdf-figure img { max-width: 100%; height: auto; }
        .pdf-figure figcaption { margin-top: 0.4em; font-size: 0.86em; color: #6E6E73; text-align: center; }
    """.trimIndent()

    fun write(book: PdfReflowBook, images: List<PdfEpubImage>, key: String, output: File) {
        output.parentFile?.mkdirs()
        ZipOutputStream(output.outputStream().buffered()).use { zip -> writeArchive(book, images, key, zip) }
    }

    fun write(book: PdfReflowBook, images: List<PdfEpubImage>, key: String, output: OutputStream) {
        ZipOutputStream(output).use { zip -> writeArchive(book, images, key, zip) }
    }

    private fun writeArchive(book: PdfReflowBook, images: List<PdfEpubImage>, key: String, zip: ZipOutputStream) {
        val title = book.metadata.title.ifBlank { "PDF" }
        val author = book.metadata.author
        val language = book.metadata.language.ifBlank { "zh-CN" }
        val identifier = "urn:shufang:pdf:$key"
        val mime = "application/epub+zip".toByteArray(Charsets.US_ASCII)
        zip.putNextEntry(
            ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mime.size.toLong()
                compressedSize = size
                crc = CRC32().apply { update(mime) }.value
                time = 0L
            }
        )
        zip.write(mime)
        zip.closeEntry()
        zip.text("META-INF/container.xml", CONTAINER)

        val manifestChapters = book.chapters.mapIndexed { index, chapter ->
            """<item id="chap${index + 1}" href="text/${escapeXml(chapter.fileName)}" media-type="application/xhtml+xml"/>"""
        }.joinToString("")
        val manifestImages = images.mapIndexed { index, image ->
            """<item id="img${index + 1}" href="images/${escapeXml(image.fileName)}" media-type="${escapeXml(image.mediaType)}"/>"""
        }.joinToString("")
        val spine = book.chapters.indices.joinToString("") { index -> """<itemref idref="chap${index + 1}"/>""" }
        val opf = """<?xml version="1.0" encoding="UTF-8"?>""" +
            """<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="book-id" xml:lang="${escapeXml(language)}">""" +
            """<metadata xmlns:dc="http://purl.org/dc/elements/1.1/">""" +
            """<dc:identifier id="book-id">${escapeXml(identifier)}</dc:identifier>""" +
            """<dc:title>${escapeXml(title)}</dc:title><dc:creator>${escapeXml(author)}</dc:creator>""" +
            """<dc:language>${escapeXml(language)}</dc:language>""" +
            """<meta property="dcterms:modified">2000-01-01T00:00:00Z</meta></metadata>""" +
            """<manifest><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>""" +
            """<item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>""" +
            """<item id="css" href="style.css" media-type="text/css"/>$manifestChapters$manifestImages</manifest>""" +
            """<spine toc="ncx">$spine</spine></package>"""
        zip.text("OEBPS/content.opf", opf)
        zip.text("OEBPS/style.css", STYLE_CSS)

        val firstChapterHref = book.chapters.firstOrNull()?.let { "text/${escapeXml(it.fileName)}" } ?: "nav.xhtml"
        val navBody = """<nav epub:type="toc" id="toc"><h1>${escapeXml(title)}</h1><ol>${navigation(book.toc, firstChapterHref)}</ol></nav>"""
        zip.text("OEBPS/nav.xhtml", xhtml(title, navBody, language))
        zip.text("OEBPS/toc.ncx", ncx(book, identifier, title, firstChapterHref))
        for (chapter in book.chapters) {
            zip.text(
                "OEBPS/text/${chapter.fileName}",
                xhtml(chapter.title, chapter.bodyHtml, language, cssHref = "../style.css")
            )
        }
        for (image in images) {
            zip.putNextEntry(ZipEntry("OEBPS/images/${image.fileName}").apply { time = 0L })
            zip.write(image.bytes)
            zip.closeEntry()
        }
    }

    private fun xhtml(title: String, body: String, language: String, cssHref: String? = null): String {
        val css = if (cssHref == null) "" else """<link rel="stylesheet" type="text/css" href="$cssHref"/>"""
        return """<?xml version="1.0" encoding="UTF-8"?>""" +
            """<!DOCTYPE html><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" xml:lang="${escapeXml(language)}" lang="${escapeXml(language)}">""" +
            """<head><title>${escapeXml(title)}</title><meta charset="UTF-8"/><meta name="viewport" content="width=device-width, initial-scale=1"/>$css</head><body>$body</body></html>"""
    }

    private fun navigation(items: List<PdfTocItem>, fallbackHref: String): String {
        if (items.isEmpty()) return """<li><a href="${escapeXml(fallbackHref)}">开始</a></li>"""
        val levels = ArrayList<Int>()
        val out = StringBuilder()
        for (item in items) {
            val level = item.depth.coerceIn(0, 5) + 1
            if (levels.isEmpty()) {
                levels.add(level)
            } else if (level > levels.last()) {
                out.append("<ol>")
                levels.add(level)
            } else {
                out.append("</li>")
                while (levels.size > 1 && level < levels.last()) {
                    levels.removeAt(levels.lastIndex)
                    out.append("</ol></li>")
                }
                levels[levels.lastIndex] = level
            }
            out.append("<li><a href=\"").append(escapeXml(item.href)).append("\">")
                .append(escapeXml(item.title)).append("</a>")
        }
        out.append("</li>")
        repeat(levels.size - 1) { out.append("</ol></li>") }
        return out.toString()
    }

    private fun ncx(book: PdfReflowBook, identifier: String, title: String, fallbackHref: String): String {
        val items = book.toc.ifEmpty { listOf(PdfTocItem("开始", fallbackHref, 0)) }
        val out = StringBuilder()
        val levels = ArrayList<Int>()
        var order = 0
        for (item in items) {
            val level = item.depth.coerceIn(0, 5) + 1
            if (levels.isEmpty()) {
                levels.add(level)
            } else if (level > levels.last()) {
                levels.add(level)
            } else {
                out.append("</navPoint>")
                while (levels.size > 1 && level < levels.last()) {
                    levels.removeAt(levels.lastIndex)
                    out.append("</navPoint>")
                }
                levels[levels.lastIndex] = level
            }
            order++
            out.append("<navPoint id=\"np-").append(order).append("\" playOrder=\"").append(order).append("\">")
                .append("<navLabel><text>").append(escapeXml(item.title)).append("</text></navLabel>")
                .append("<content src=\"").append(escapeXml(item.href)).append("\"/>")
        }
        out.append("</navPoint>")
        repeat(levels.size - 1) { out.append("</navPoint>") }
        return """<?xml version="1.0" encoding="UTF-8"?>""" +
            """<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">""" +
            """<head><meta name="dtb:uid" content="${escapeXml(identifier)}"/><meta name="dtb:depth" content="4"/>""" +
            """<meta name="dtb:totalPageCount" content="0"/><meta name="dtb:maxPageNumber" content="0"/></head>""" +
            """<docTitle><text>${escapeXml(title)}</text></docTitle><navMap>$out</navMap></ncx>"""
    }

    private fun ZipOutputStream.text(path: String, content: String) {
        putNextEntry(ZipEntry(path).apply { time = 0L })
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }
}

internal fun escapeXml(value: String): String = buildString(value.length) {
    value.forEach { character ->
        when (character) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> append(character)
        }
    }
}
