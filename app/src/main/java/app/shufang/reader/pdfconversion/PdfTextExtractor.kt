@file:Suppress("ReturnCount", "ComplexCondition", "TooManyFunctions", "CyclomaticComplexMethod", "MagicNumber", "NestedBlockDepth",
    "ThrowsCount"
)

package app.shufang.reader.pdfconversion

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

data class PdfExtractionResult(
    val textPageCount: Int,
    val totalPageCount: Int,
    val meaningfulCharacterCount: Int,
    val imageCount: Int = 0,
    val tableCount: Int = 0,
    val tocEntryCount: Int = 0,
    val lowConfidence: Boolean = false
)

class NoPdfTextException : Exception("No readable PDF text layer")

class PdfTextExtractor @javax.inject.Inject constructor() {
    /**
     * Reflows a text-layer PDF into a book-style EPUB: restores illustrations, table grids and a
     * chapter TOC (outline bookmarks / font-size hierarchy) on top of the existing text base.
     */
    suspend fun extract(
        source: File,
        output: File,
        onProgress: suspend (currentPage: Int, totalPages: Int, progress: Int) -> Unit
    ): PdfExtractionResult {
        require(source.isFile) { "PDF file not found: ${source.absolutePath}" }
        output.parentFile?.mkdirs()

        val memoryUsage = MemoryUsageSetting.setupMixed(MEMORY_LIMIT_BYTES).apply {
            tempDir = output.parentFile
        }
        PDDocument.load(source, memoryUsage).use { document ->
            val totalPages = document.numberOfPages
            if (totalPages <= 0) throw NoPdfTextException()
            val stripper = PdfGlyphStripper()
            val pages = ArrayList<PdfPageInput>(totalPages)
            val assets = ArrayList<PdfEpubImage>()
            val budget = PdfImageExtractor.ImageBudget()

            for (pageNumber in 1..totalPages) {
                currentCoroutineContext().ensureActive()
                stripper.beginPage()
                stripper.startPage = pageNumber
                stripper.endPage = pageNumber
                stripper.getText(document)
                val glyphs = stripper.takeGlyphs()

                val page = document.getPage(pageNumber - 1)
                val crop = page.cropBox
                val pageWidth = crop.width
                val pageHeight = crop.height
                val pageChars = PdfReflowLayout.meaningfulCharCount(glyphs)
                val images = if (budget.canAccept() && pageWidth > 0f && pageHeight > 0f) {
                    val placements = PdfImageExtractor.collectPlacements(page)
                    PdfImageExtractor.extractPageImages(
                        pageWidth = pageWidth,
                        pageHeight = pageHeight,
                        placements = placements,
                        pageHasText = pageChars >= PdfReflowLayout.MIN_MEANINGFUL_CHARS_PER_PAGE,
                        assets = assets,
                        budget = budget
                    )
                } else {
                    emptyList()
                }
                pages.add(PdfPageInput(pageNumber - 1, pageWidth, pageHeight, glyphs, images))

                val progress = pageNumber * 100 / totalPages
                onProgress(pageNumber, totalPages, progress)
            }

            val stats = pages.map { page ->
                PdfPageStats(page.pageIndex, PdfReflowLayout.meaningfulCharCount(page.glyphs), page.glyphs.size)
            }
            if (PdfReflowLayout.isLikelyScanned(stats)) throw NoPdfTextException()

            val textPages = stats.count { it.meaningfulCharCount >= PdfReflowLayout.MIN_MEANINGFUL_CHARS_PER_PAGE }
            val meaningfulCharacters = stats.sumOf { it.meaningfulCharCount }
            val outline = readOutline(document, totalPages)
            val metadata = PdfBookMetadata(title = source.nameWithoutExtension.ifBlank { "PDF" }, author = "")
            val report = PdfReflowLayout.analyze(pages)
            val book = PdfReflowBookAssembler.assemble(report.pages, outline, metadata, report.lowConfidence)
            if (book.chapters.isEmpty()) throw NoPdfTextException()

            val key = Integer.toHexString(source.absolutePath.hashCode())
            PdfReflowEpubWriter.write(book, assets, key, output)
            return PdfExtractionResult(
                textPageCount = textPages,
                totalPageCount = totalPages,
                meaningfulCharacterCount = meaningfulCharacters,
                imageCount = assets.size,
                tableCount = book.tableCount,
                tocEntryCount = book.tocEntryCount,
                lowConfidence = report.lowConfidence
            )
        }
    }

    /** Extracts only the requested zero-based pages for bookmark export. */
    suspend fun extractPages(source: File, pageIndices: Set<Int>): Map<Int, String> {
        require(source.isFile) { "PDF file not found: ${source.absolutePath}" }
        if (pageIndices.isEmpty()) return emptyMap()

        val memoryUsage = MemoryUsageSetting.setupMixed(MEMORY_LIMIT_BYTES).apply {
            tempDir = source.parentFile
        }
        return PDDocument.load(source, memoryUsage).use { document ->
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
                lineSeparator = "\n"
                paragraphStart = "\n"
                paragraphEnd = "\n"
                pageStart = ""
                pageEnd = ""
            }
            buildMap {
                pageIndices.sorted().forEach { pageIndex ->
                    currentCoroutineContext().ensureActive()
                    if (pageIndex !in 0 until document.numberOfPages) return@forEach
                    stripper.startPage = pageIndex + 1
                    stripper.endPage = pageIndex + 1
                    put(
                        pageIndex,
                        PdfTextReflowFormatter.reflow(stripper.getText(document))
                    )
                }
            }
        }
    }

    private companion object {
        const val MEMORY_LIMIT_BYTES = 32L * 1024L * 1024L
    }
}

/** Collects positioned glyphs per page (page-rotation adjusted, top-left origin). */
private class PdfGlyphStripper : PDFTextStripper() {
    private val glyphs = ArrayList<PdfGlyph>()
    private val seen = HashSet<String>()

    fun beginPage() {
        glyphs.clear()
        seen.clear()
    }

    fun takeGlyphs(): List<PdfGlyph> {
        val result = ArrayList<PdfGlyph>(glyphs)
        glyphs.clear()
        seen.clear()
        return result
    }

    override fun processTextPosition(text: TextPosition) {
        val unicode = text.unicode
        if (unicode.isNullOrEmpty() || unicode.isBlank()) return
        val x = text.x
        val y = text.y
        if (!x.isFinite() || !y.isFinite()) return
        val dedupeKey = unicode + "|" + (x * 2f).roundToInt() + "|" + (y * 2f).roundToInt()
        if (!seen.add(dedupeKey)) return
        val fontSize = when {
            text.fontSizeInPt >= 2f -> text.fontSizeInPt
            text.fontSize.isFinite() && text.fontSize >= 1f -> text.fontSize
            else -> 10f
        }
        val rawHeight = text.heightDir
        val height = if (rawHeight.isFinite() && rawHeight > 0f) rawHeight else fontSize
        val rawWidth = text.width
        val width = if (rawWidth.isFinite() && rawWidth > 0f) rawWidth else fontSize * 0.6f * unicode.length
        glyphs.add(
            PdfGlyph(
                text = unicode,
                x = x,
                y = y,
                width = width,
                height = maxOf(height, fontSize * 0.5f),
                fontSize = fontSize,
                bold = isBoldFont(text.font)
            )
        )
    }

    private fun isBoldFont(font: PDFont?): Boolean {
        if (font == null) return false
        val descriptor = runCatching { font.fontDescriptor }.getOrNull() ?: return false
        if (runCatching { descriptor.isForceBold }.getOrDefault(false)) return true
        val name = runCatching { descriptor.fontName }.getOrNull().orEmpty().lowercase(Locale.ROOT)
        return BOLD_FONT_TOKENS.any { name.contains(it) }
    }

    private companion object {
        val BOLD_FONT_TOKENS = listOf("bold", "black", "heavy", "semibold", "demibold", "extrabold", "medi", "demi")
    }
}

/** Reads outline bookmarks (titles, nesting depth, destination page index) from the PDF catalog. */
private fun readOutline(document: PDDocument, totalPages: Int): List<PdfOutlineEntry> {
    val catalog = runCatching { document.documentCatalog }.getOrNull() ?: return emptyList()
    val outline = runCatching { catalog.documentOutline }.getOrNull() ?: return emptyList()
    val result = ArrayList<PdfOutlineEntry>()
    val pageTree = document.pages

    fun visit(node: PDOutlineNode, depth: Int) {
        var next: PDOutlineItem? = runCatching { node.firstChild }.getOrNull()
        var guard = 0
        while (guard < MAX_OUTLINE_ITEMS) {
            val item: PDOutlineItem = next ?: break
            guard++
            val title = runCatching { item.title }.getOrNull()?.trim().orEmpty()
            if (title.isNotEmpty()) {
                val target = runCatching { item.findDestinationPage(document) }.getOrNull()
                val pageIndex = if (target != null) runCatching { pageTree.indexOf(target) }.getOrDefault(-1) else -1
                if (pageIndex in 0 until totalPages) {
                    result.add(PdfOutlineEntry(title, depth.coerceAtMost(MAX_OUTLINE_DEPTH), pageIndex))
                }
            }
            if (depth < MAX_OUTLINE_DEPTH) visit(item, depth + 1)
            next = runCatching { item.nextSibling }.getOrNull()
        }
    }

    visit(outline, 0)
    return result
}

private const val MAX_OUTLINE_ITEMS = 4000
private const val MAX_OUTLINE_DEPTH = 6

internal object PdfTextReflowFormatter {
    private val chapterHeadingPatterns = listOf(
        Regex("^第[一二三四五六七八九十百千万零〇两\\d]+[章节回卷篇部].*"),
        Regex("^(chapter|part)\\s+[\\divxlcdm]+.*", RegexOption.IGNORE_CASE)
    )
    private val bulletItemPattern = Regex("^(?:[•●○▪◦]|[-*])\\s*.+")
    private val numberedHeadingPattern = Regex("^\\d{1,3}[.)、]\\s*.+")

    fun reflow(rawText: String): String {
        if (rawText.isBlank()) return ""

        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        var pendingParagraphBreak = false

        fun flushCurrent() {
            val value = current.toString().trim()
            if (value.isNotEmpty()) paragraphs += value
            current.clear()
        }

        rawText
            .replace('\u0000', ' ')
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .forEach { rawLine ->
                val line = removeSpacesBetweenCjk(
                    rawLine.trim().replace(Regex("[\\t ]+"), " ")
                )
                when {
                    line.isEmpty() -> pendingParagraphBreak = true
                    looksLikeStandaloneLine(line) -> {
                        flushCurrent()
                        paragraphs += line
                        pendingParagraphBreak = false
                    }
                    current.isEmpty() -> {
                        current.append(line)
                        pendingParagraphBreak = false
                    }
                    pendingParagraphBreak && endsParagraph(current) -> {
                        flushCurrent()
                        current.append(line)
                        pendingParagraphBreak = false
                    }
                    else -> {
                        appendSoftWrappedLine(current, line)
                        pendingParagraphBreak = false
                    }
                }
            }
        flushCurrent()

        return paragraphs.joinToString("\n\n")
    }

    private fun looksLikeStandaloneLine(line: String): Boolean {
        if (line.length > 80) return false
        if (chapterHeadingPatterns.any { it.matches(line) }) return true
        if (bulletItemPattern.matches(line)) return true
        return line.length <= 32 && numberedHeadingPattern.matches(line)
    }

    fun separatorBetween(previousText: String, nextText: String): String {
        if (previousText.isBlank() || nextText.isBlank()) return ""
        if (endsParagraph(previousText)) return "\n\n"
        val previous = previousText.lastOrNull { !it.isWhitespace() }
        val next = nextText.firstOrNull { !it.isWhitespace() }
        return if (previous != null && next != null && !isCjk(previous) && !isCjk(next)) " " else ""
    }

    private fun endsParagraph(text: CharSequence): Boolean {
        val trimmed = text.toString().trimEnd()
        if (trimmed.isEmpty()) return false
        if (trimmed.last() == ')' || trimmed.last() == '）') return true
        val withoutClosingQuotes = trimmed.trimEnd('”', '’', '"', '\'', '」', '』', '】', '》')
        return withoutClosingQuotes.lastOrNull() in setOf('。', '！', '？', '!', '?', '.')
    }

    private fun appendSoftWrappedLine(target: StringBuilder, nextLine: String) {
        val previous = target.lastOrNull()
        val next = nextLine.firstOrNull()
        if (previous == '-' && next?.isLowerCase() == true) {
            target.deleteCharAt(target.lastIndex)
            target.append(nextLine)
            return
        }

        if (previous != null && next != null && !isCjk(previous) && !isCjk(next)) {
            target.append(' ')
        }
        target.append(nextLine)
    }

    private fun removeSpacesBetweenCjk(line: String): String {
        if (' ' !in line) return line
        val cjkSpaceCount = line.indices.count { index ->
            line[index] == ' ' &&
                line.getOrNull(index - 1)?.let(::isCjk) == true &&
                line.getOrNull(index + 1)?.let(::isCjk) == true
        }
        if (cjkSpaceCount < 2) return line
        return buildString(line.length) {
            line.forEachIndexed { index, character ->
                val previous = line.getOrNull(index - 1)
                val next = line.getOrNull(index + 1)
                if (character != ' ' || previous == null || next == null || !isCjk(previous) || !isCjk(next)) {
                    append(character)
                }
            }
        }
    }

    private fun isCjk(character: Char): Boolean {
        return when (Character.UnicodeScript.of(character.code)) {
            Character.UnicodeScript.HAN,
            Character.UnicodeScript.HIRAGANA,
            Character.UnicodeScript.KATAKANA,
            Character.UnicodeScript.HANGUL -> true
            else -> false
        }
    }
}
