package app.shufang.reader.util.parser

import app.shufang.reader.util.markdown.MarkdownEnginePolicy
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Base64
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node

class Fb2ParseException(message: String) : Exception(message)

data class Fb2TocItem(val anchor: String, val title: String, val level: Int)

data class Fb2Book(
    val title: String,
    val author: String,
    val language: String,
    val bodyHtml: String,
    val toc: List<Fb2TocItem>,
    val images: Map<String, ByteArray>,
    val coverImageName: String?
)

/**
 * Pure-JVM FictionBook 2 (XML) → XHTML converter.
 *
 * Output markup is constructed only from escaped text and a fixed set of tags, so no raw
 * markup from the FB2 document is copied into the reading document.
 */
object Fb2Converter {
    private const val MAX_XML_BYTES = 32 * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 16 * 1024 * 1024
    private const val MAX_IMAGES = 512
    private val allowedImageExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "svg")
    private const val STYLESHEET = """
        body { line-height: 1.7; }
        p { margin: .55em 0; text-indent: 1.4em; }
        h1, h2, h3 { text-indent: 0; }
        blockquote { margin: 1em 1.4em; }
        .fb2-empty-line { margin: .8em 0; }
        .fb2-text-author { text-indent: 0; text-align: end; }
        .fb2-stanza { text-indent: 0; margin: .5em 0; }
        .fb2-notes { font-size: .9em; }
        table { border-collapse: collapse; max-width: 100%; }
        th, td { border: 1px solid; padding: .25em .4em; }
        img { max-width: 100%; height: auto; }
    """

    fun parse(file: File): Fb2Book = file.inputStream().buffered().use(::parse)

    fun parse(input: InputStream): Fb2Book {
        val bytes = readBounded(input, MAX_XML_BYTES)
            ?: throw Fb2ParseException("FB2 文件为空或超过大小上限")
        return parseBytes(bytes)
    }

    fun parseBytes(bytes: ByteArray): Fb2Book {
        val probe = String(bytes, Charsets.ISO_8859_1)
        if (probe.contains("<!DOCTYPE", ignoreCase = true) || probe.contains("<!ENTITY", ignoreCase = true)) {
            throw Fb2ParseException("FB2 不允许 DOCTYPE 或实体声明")
        }
        val document = try {
            secureFactory().newDocumentBuilder().parse(bytes.inputStream())
        } catch (error: Exception) {
            throw Fb2ParseException("FB2 解析失败：${error.message ?: error.javaClass.simpleName}")
        }
        return Renderer(document).render()
    }

    private fun secureFactory(): DocumentBuilderFactory = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isXIncludeAware = false
        isExpandEntityReferences = false
        runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
    }

    private class Renderer(private val document: Document) {
        private val html = StringBuilder()
        private val toc = ArrayList<Fb2TocItem>()
        private val images = LinkedHashMap<String, ByteArray>()
        private val binaries = LinkedHashMap<String, Pair<String, String>>()
        private var idSequence = 0
        private var outlineEnabled = true

        fun render(): Fb2Book {
            val root = document.documentElement ?: throw Fb2ParseException("FB2 缺少根元素")
            if (!localName(root).equals("fictionbook", ignoreCase = true)) {
                throw Fb2ParseException("不是 FictionBook 2 文档")
            }
            val description = root.children("description").firstOrNull()
            val titleInfo = description?.children("title-info")?.firstOrNull()
            val title = titleInfo?.children("book-title")?.firstOrNull()?.textContent
                ?.replace(Regex("\\s+"), " ")?.trim().orEmpty().ifBlank { "未命名" }
            val authorElements: List<Element> = if (titleInfo != null) titleInfo.children("author") else emptyList()
            val author = authorElements
                .mapNotNull { authorName(it) }.filter { it.isNotBlank() }.distinct().joinToString(", ")
            val language = titleInfo?.children("lang")?.firstOrNull()?.textContent?.trim()
                ?.takeIf { it.isNotBlank() && it.length <= 24 } ?: "und"

            root.children("binary").forEach { binary ->
                val id = binary.attr("id").takeIf { it.isNotBlank() } ?: return@forEach
                if (binaries.size < MAX_IMAGES) {
                    binaries[id] = binary.attr("content-type") to (binary.textContent ?: "")
                }
            }

            val coverHref = titleInfo?.children("coverpage")?.firstOrNull()
                ?.children("image")?.firstOrNull()?.let(::hrefAttribute)
            val coverName = registerImage(coverHref)

            val bodies = root.children("body")
            val mainBody = bodies.firstOrNull { it.attr("name").isBlank() } ?: bodies.firstOrNull()
                ?: throw Fb2ParseException("FB2 缺少正文 body")
            mainBody.childElements.forEach { child -> renderBodyChild(child) }

            val extraBodies = bodies.filter { it !== mainBody }
            if (extraBodies.isNotEmpty()) {
                outlineEnabled = false
                html.append("<section class=\"fb2-notes\">")
                extraBodies.forEach { body ->
                    val bodyTitle = body.children("title").firstOrNull()?.textContent
                        ?.replace(Regex("\\s+"), " ")?.trim()
                    if (!bodyTitle.isNullOrBlank()) {
                        val notesId = nextId("notes")
                        html.append("<h1 id=\"").append(notesId).append("\">")
                            .append(escape(bodyTitle)).append("</h1>")
                    }
                    body.children("section").forEach { section -> renderSection(section, 1) }
                }
                html.append("</section>")
                outlineEnabled = true
            }
            if (toc.isEmpty()) toc.add(Fb2TocItem("doc-start", title, 1))
            return Fb2Book(
                title = title,
                author = author,
                language = language,
                bodyHtml = html.toString(),
                toc = toc,
                images = images,
                coverImageName = coverName
            )
        }

        private fun renderBodyChild(child: Element) {
            when (localName(child).lowercase(Locale.ROOT)) {
                "title" -> {
                    val text = child.textContent.replace(Regex("\\s+"), " ").trim()
                    if (text.isNotEmpty()) {
                        html.append("<h1 class=\"fb2-book-title\" id=\"fb2-book-title\">")
                        inline(child, html)
                        html.append("</h1>")
                    }
                }
                "section" -> renderSection(child, 1)
                else -> renderBlock(child)
            }
        }

        private fun renderSection(el: Element, depth: Int) {
            val rawId = el.attr("id").trim()
            val sectionId = if (SAFE_ID.matches(rawId)) rawId else nextId("sec")
            val titleEl = el.children("title").firstOrNull()
            val titleText = titleEl?.textContent?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            if (titleText.isNotEmpty() && titleEl != null) {
                val level = depth.coerceIn(1, 3)
                html.append("<h").append(level).append(" id=\"").append(escapeAttribute(sectionId)).append("\">")
                inline(titleEl, html)
                html.append("</h").append(level).append('>')
                if (outlineEnabled && depth <= 2 && toc.size < 500) {
                    toc.add(Fb2TocItem(sectionId, titleText.take(120), depth))
                }
            } else if (depth == 1) {
                html.append("<div id=\"").append(escapeAttribute(sectionId)).append("\"></div>")
            }
            el.childElements.forEach { child -> renderBlock(child) }
        }

        private fun renderBlock(el: Element) {
            when (localName(el).lowercase(Locale.ROOT)) {
                "title" -> Unit
                "section" -> renderSection(el, 2)
                "p" -> {
                    html.append("<p>")
                    inline(el, html)
                    html.append("</p>")
                }
                "empty-line" -> html.append("<div class=\"fb2-empty-line\"><br/></div>")
                "subtitle" -> {
                    html.append("<h3 class=\"fb2-subtitle\">")
                    inline(el, html)
                    html.append("</h3>")
                }
                "cite", "epigraph" -> {
                    html.append("<blockquote>")
                    el.childElements.forEach { child ->
                        val name = localName(child).lowercase(Locale.ROOT)
                        if (name == "p" || name == "text-author" || name == "poem" || name == "empty-line" || name == "stanza") {
                            renderBlock(child)
                        } else {
                            html.append("<p>")
                            inline(child, html)
                            html.append("</p>")
                        }
                    }
                    html.append("</blockquote>")
                }
                "annotation" -> {
                    html.append("<aside class=\"fb2-annotation\">")
                    el.childElements.forEach(::renderBlock)
                    html.append("</aside>")
                }
                "poem" -> renderPoem(el)
                "stanza" -> {
                    html.append("<p class=\"fb2-stanza\">")
                    inline(el, html)
                    html.append("</p>")
                }
                "text-author" -> {
                    html.append("<p class=\"fb2-text-author\">")
                    inline(el, html)
                    html.append("</p>")
                }
                "table" -> renderTable(el)
                "image" -> image(el, html)
                "a" -> anchor(el, html)
                else -> {
                    val children = el.childElements
                    if (children.isNotEmpty()) children.forEach(::renderBlock)
                    else if ((el.textContent ?: "").isNotBlank()) {
                        html.append("<p>")
                        inline(el, html)
                        html.append("</p>")
                    }
                }
            }
        }

        private fun renderPoem(el: Element) {
            html.append("<blockquote class=\"fb2-poem\">")
            el.childElements.forEach { child ->
                when (localName(child).lowercase(Locale.ROOT)) {
                    "title" -> {
                        html.append("<p class=\"fb2-poem-title\"><strong>")
                        inline(child, html)
                        html.append("</strong></p>")
                    }
                    "subtitle" -> {
                        html.append("<p class=\"fb2-poem-subtitle\"><em>")
                        inline(child, html)
                        html.append("</em></p>")
                    }
                    "stanza" -> {
                        html.append("<p class=\"fb2-stanza\">")
                        child.childElements.forEach { verse ->
                            when (localName(verse).lowercase(Locale.ROOT)) {
                                "title" -> {
                                    html.append("<strong>")
                                    inline(verse, html)
                                    html.append("</strong><br/>")
                                }
                                "subtitle" -> {
                                    html.append("<em>")
                                    inline(verse, html)
                                    html.append("</em><br/>")
                                }
                                "v" -> {
                                    inline(verse, html)
                                    html.append("<br/>")
                                }
                                else -> inline(verse, html)
                            }
                        }
                        html.append("</p>")
                    }
                    else -> renderBlock(child)
                }
            }
            html.append("</blockquote>")
        }

        private fun renderTable(el: Element) {
            html.append("<table>")
            el.childElements.forEach { row ->
                if (!localName(row).equals("tr", ignoreCase = true)) return@forEach
                html.append("<tr>")
                row.childElements.forEach { cell ->
                    val name = localName(cell).lowercase(Locale.ROOT)
                    if (name != "th" && name != "td") return@forEach
                    html.append('<').append(name)
                    val align = cell.attr("align").lowercase(Locale.ROOT)
                    if (align == "left" || align == "center" || align == "right") {
                        html.append(" align=\"").append(align).append('"')
                    }
                    html.append('>')
                    inline(cell, html)
                    html.append("</").append(name).append('>')
                }
                html.append("</tr>")
            }
            html.append("</table>")
        }

        private fun inline(parent: Node, out: StringBuilder) {
            var child = parent.firstChild
            while (child != null) {
                when (child.nodeType) {
                    Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> out.append(escape(child.nodeValue.orEmpty()))
                    Node.ELEMENT_NODE -> {
                        val el = child as Element
                        when (localName(el).lowercase(Locale.ROOT)) {
                            "emphasis" -> tag("em", el, out)
                            "strong" -> tag("strong", el, out)
                            "strikethrough" -> tag("s", el, out)
                            "sub" -> tag("sub", el, out)
                            "sup" -> tag("sup", el, out)
                            "code" -> tag("code", el, out)
                            "style" -> tag("span", el, out)
                            "a" -> anchor(el, out)
                            "image" -> image(el, out)
                            else -> inline(el, out)
                        }
                    }
                    else -> Unit
                }
                child = child.nextSibling
            }
        }

        private fun tag(name: String, el: Element, out: StringBuilder) {
            out.append('<').append(name).append('>')
            inline(el, out)
            out.append("</").append(name).append('>')
        }

        private fun anchor(el: Element, out: StringBuilder) {
            val raw = hrefAttribute(el)?.trim().orEmpty()
            val href = when {
                raw.startsWith("#") -> raw
                raw.startsWith("http://", true) || raw.startsWith("https://", true) ||
                    raw.startsWith("mailto:", true) -> raw
                else -> {
                    inline(el, out)
                    return
                }
            }
            out.append("<a href=\"").append(escapeAttribute(href)).append('"')
            if (el.attr("type").equals("note", ignoreCase = true)) out.append(" class=\"fb2-noteref\"")
            out.append('>')
            inline(el, out)
            out.append("</a>")
        }

        private fun image(el: Element, out: StringBuilder) {
            val name = registerImage(hrefAttribute(el)) ?: return
            out.append("<img src=\"").append(escapeAttribute(name)).append('"')
            val alt = el.attr("alt").trim()
            if (alt.isNotEmpty()) out.append(" alt=\"").append(escapeAttribute(alt)).append('"')
            val imageTitle = el.attr("title").trim()
            if (imageTitle.isNotEmpty()) out.append(" title=\"").append(escapeAttribute(imageTitle)).append('"')
            out.append("/>")
        }

        private fun registerImage(href: String?): String? {
            val id = href?.substringAfter('#', "")?.takeIf { it.isNotBlank() } ?: return null
            val binary = binaries[id] ?: return null
            if (images.size >= MAX_IMAGES) return null
            val bytes = runCatching { Base64.getMimeDecoder().decode(binary.second.filterNot(Char::isWhitespace)) }
                .getOrNull()?.takeIf { it.isNotEmpty() && it.size <= MAX_IMAGE_BYTES } ?: return null
            val extension = imageExtension(id, binary.first) ?: return null
            if (extension == "svg" && MarkdownEnginePolicy.isDynamicSvg(bytes.toString(Charsets.UTF_8))) return null
            val base = id.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "_").take(60).ifBlank { "img" }
            var name = "images/$base.$extension"
            var suffix = 2
            while (images.containsKey(name)) name = "images/${base}_${suffix++}.$extension"
            images[name] = bytes
            return name
        }

        private fun nextId(prefix: String): String = "$prefix-${++idSequence}"

        private fun authorName(el: Element): String? {
            val nickname = el.children("nickname").firstOrNull()?.textContent?.trim().orEmpty()
            if (nickname.isNotEmpty()) return nickname
            val parts = listOf("first-name", "middle-name", "last-name")
                .mapNotNull { name -> el.children(name).firstOrNull()?.textContent?.trim()?.takeIf(String::isNotEmpty) }
            return parts.joinToString(" ").takeIf(String::isNotBlank)
        }

        private fun imageExtension(id: String, contentType: String): String? {
            val fromMime = when (contentType.substringBefore(';').trim().lowercase(Locale.ROOT)) {
                "image/jpeg", "image/jpg" -> "jpg"
                "image/png" -> "png"
                "image/gif" -> "gif"
                "image/webp" -> "webp"
                "image/bmp", "image/x-ms-bmp" -> "bmp"
                "image/svg+xml" -> "svg"
                else -> null
            }
            if (fromMime != null) return fromMime
            val fromId = id.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return fromId.takeIf { it in allowedImageExtensions }
        }
    }

    fun mimeTypeForImage(path: String): String = when (path.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "svg" -> "image/svg+xml"
        else -> "image/png"
    }

    fun stylesheetCss(): String = STYLESHEET

    private val SAFE_ID = Regex("[A-Za-z0-9_.-]{1,128}")

    private fun localName(node: Node): String = node.localName ?: node.nodeName.substringAfter(':')

    private fun Element.childElementsList(): List<Element> {
        val result = ArrayList<Element>()
        var child = firstChild
        while (child != null) {
            if (child.nodeType == Node.ELEMENT_NODE) result.add(child as Element)
            child = child.nextSibling
        }
        return result
    }

    private val Element.childElements: List<Element>
        get() = childElementsList()

    private fun Element.children(name: String): List<Element> =
        childElements.filter { localName(it).equals(name, ignoreCase = true) }

    private fun Element.attr(name: String): String {
        val value = getAttribute(name)
        if (value.isNotEmpty()) return value
        val attributes = attributes ?: return ""
        for (index in 0 until attributes.length) {
            val item = attributes.item(index)
            if (localName(item).equals(name, ignoreCase = true)) return item.nodeValue.orEmpty()
        }
        return ""
    }

    private fun hrefAttribute(el: Element): String? = el.attr("href").takeIf { it.isNotBlank() }

    private fun escape(text: String): String = buildString(text.length) {
        text.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                else -> append(ch)
            }
        }
    }

    private fun escapeAttribute(text: String): String = buildString(text.length) {
        text.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private fun readBounded(input: InputStream, limit: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (output.size() + count > limit) return null
            output.write(buffer, 0, count)
        }
        return output.toByteArray().takeIf { it.isNotEmpty() }
    }
}

/** Writes a converted FB2 book as a minimal, valid EPUB 3 archive (same pipeline as Word/Kindle). */
object Fb2EpubWriter {
    private const val CONTAINER =
        """<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""

    fun write(book: Fb2Book, key: String, output: File) {
        output.parentFile?.mkdirs()
        output.outputStream().buffered().use { write(book, key, it) }
    }

    fun write(book: Fb2Book, key: String, output: OutputStream) {
        ZipOutputStream(output).use { zip ->
            val mime = "application/epub+zip".toByteArray(Charsets.US_ASCII)
            zip.putNextEntry(ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mime.size.toLong()
                compressedSize = size
                crc = CRC32().apply { update(mime) }.value
                time = 0L
            })
            zip.write(mime)
            zip.closeEntry()
            fun text(path: String, content: String) {
                zip.putNextEntry(ZipEntry(path).apply { time = 0L })
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            val title = xml(book.title)
            val author = xml(book.author)
            val coverName = book.coverImageName
            val sortedImages = book.images.entries.sortedBy { it.key }
            val imageItems = sortedImages.mapIndexed { index, (path, _) ->
                val properties = if (path == coverName) " properties=\"cover-image\"" else ""
                "<item id=\"img$index\" href=\"${xml(path)}\" media-type=\"${xml(Fb2Converter.mimeTypeForImage(path))}\"$properties/>"
            }.joinToString("")
            val coverMeta = coverName?.let { name ->
                val id = sortedImages.indexOfFirst { it.key == name }
                if (id >= 0) "<meta name=\"cover\" content=\"img$id\"/>" else ""
            }.orEmpty()
            text("META-INF/container.xml", CONTAINER)
            text(
                "OEBPS/content.opf",
                """<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="book-id"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="book-id">urn:sha256:$key</dc:identifier><dc:title>$title</dc:title><dc:creator>$author</dc:creator><dc:language>${xml(book.language)}</dc:language><meta property="dcterms:modified">2000-01-01T00:00:00Z</meta>$coverMeta</metadata><manifest><item id="body" href="document.xhtml" media-type="application/xhtml+xml"/><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>$imageItems</manifest><spine><itemref idref="body"/></spine></package>"""
            )
            text(
                "OEBPS/document.xhtml",
                xhtml(title, "<div id=\"doc-start\"></div>${book.bodyHtml}", Fb2Converter.stylesheetCss())
            )
            text("OEBPS/nav.xhtml", xhtml(title, "<nav epub:type=\"toc\"><ol>${navigation(book.toc)}</ol></nav>"))
            for ((path, bytes) in book.images) {
                zip.putNextEntry(ZipEntry("OEBPS/$path").apply { time = 0L })
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    private fun xhtml(title: String, body: String, css: String = ""): String =
        """<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>$title</title><meta charset="UTF-8"/>${if (css.isEmpty()) "" else "<style>$css</style>"}</head><body>$body</body></html>"""

    private fun navigation(toc: List<Fb2TocItem>): String {
        if (toc.isEmpty()) return "<li><a href=\"document.xhtml#doc-start\">开始</a></li>"
        val levels = mutableListOf<Int>()
        val out = StringBuilder()
        for (item in toc) {
            val level = item.level.coerceIn(1, 3)
            if (levels.isEmpty()) levels.add(level)
            else if (level > levels.last()) {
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
            out.append("<li><a href=\"document.xhtml#${xml(item.anchor)}\">${xml(item.title)}</a>")
        }
        if (levels.isNotEmpty()) {
            out.append("</li>")
            repeat(levels.size - 1) { out.append("</ol></li>") }
        }
        return out.toString()
    }

    private fun xml(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }
}
