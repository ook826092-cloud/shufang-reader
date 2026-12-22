@file:Suppress(
    "MagicNumber",
    "ReturnCount",
    "ComplexCondition",
    "LongMethod",
    "CyclomaticComplexMethod",
    "TooManyFunctions",
    "NestedBlockDepth",
    "LongParameterList",
    "LoopWithTooManyJumpStatements"
)

package app.shufang.reader.pdfconversion

import java.util.Locale
import kotlin.math.min

/**
 * Turns analyzed page blocks into EPUB chapters with outline / heading driven cuts and a nested TOC.
 * Pure JVM, no Android or PDFBox dependencies.
 */
internal object PdfReflowBookAssembler {
    private const val PAGES_PER_FALLBACK_CHAPTER = 10
    private const val FRONT_MATTER_TITLE = "开篇"
    private const val MAX_TOC_LEVEL = 3
    private val whitespacePattern = Regex("[\\s\\u00A0\\u3000]+")
    private val punctuationPattern = Regex("[\\p{Punct}，。、；：？！…—·“”‘’（）《》【】]")
    private val sentenceEndChars = setOf('。', '！', '？', '!', '?', '.', '：', ':')
    private val listStartPattern = Regex("^(?:[•●○▪◦■□◆◇※]|[-*–—])\\s*.+|^[（(]?[一二三四五六七八九十\\d]{1,3}[）)、.．]\\s*\\S.*")

    private data class FlatBlock(val pageIndex: Int, val block: PdfBlock)
    private data class CutPoint(val flatIndex: Int, val title: String, val anchorId: String?)
    private data class ChapterDraft(val title: String, val blocks: List<PdfBlock>)

    fun assemble(
        pages: List<PdfAnalyzedPage>,
        outline: List<PdfOutlineEntry>,
        metadata: PdfBookMetadata,
        lowConfidence: Boolean = false
    ): PdfReflowBook {
        val validOutline = outline.filter { it.pageIndex in pages.indices && it.title.isNotBlank() }
        val useOutline = validOutline.size >= 2
        val working: List<MutableList<PdfBlock>> = pages.map { it.blocks.toMutableList() }
        val topDepth = if (useOutline) validOutline.minOf { it.depth } else 0
        val normalizedOutline = if (useOutline) {
            validOutline.map { it.copy(depth = (it.depth - topDepth).coerceAtLeast(0)) }
        } else {
            emptyList()
        }
        if (useOutline) assignOutlineAnchors(working, normalizedOutline) else assignHeadingAnchors(working)
        mergeAcrossPages(working)

        val flat = ArrayList<FlatBlock>()
        working.forEachIndexed { pageIndex, blocks ->
            blocks.forEach { block -> flat.add(FlatBlock(pageIndex, block)) }
        }
        val cuts = when {
            useOutline -> outlineCuts(normalizedOutline, flat)
            hasHeadings(flat) -> headingCuts(flat)
            else -> emptyList()
        }
        val drafts = if (cuts.isNotEmpty()) draftFromCuts(flat, cuts) else draftFallback(working, flat, metadata)
        val finalDrafts = drafts.ifEmpty {
            listOf(ChapterDraft(metadata.title.ifBlank { "正文" }, flat.map { it.block }))
        }

        val anchorToFile = HashMap<String, String>()
        val chapters = ArrayList<PdfReflowChapter>()
        val headingToc = ArrayList<PdfTocItem>()
        var tableCount = 0
        var imageCount = 0
        finalDrafts.forEachIndexed { index, draft ->
            val fileName = String.format(Locale.US, "chapter_%03d.xhtml", index + 1)
            tableCount += draft.blocks.count { it is PdfBlock.Table }
            imageCount += draft.blocks.count { it is PdfBlock.Image }
            val body = renderBlocks(draft.blocks, anchorToFile, fileName)
            chapters.add(PdfReflowChapter(fileName, draft.title, body))
            if (!useOutline) {
                for (block in draft.blocks) {
                    if (block is PdfBlock.Heading && block.anchor != null && block.level <= MAX_TOC_LEVEL) {
                        headingToc.add(PdfTocItem(plainTitle(block.text), "text/$fileName#${block.anchor}", block.level - 1))
                    }
                }
            }
        }

        val toc = when {
            useOutline -> normalizedOutline.mapIndexed { index, entry ->
                val anchorId = "sec-${index + 1}"
                val file = anchorToFile[anchorId] ?: chapters.first().fileName
                PdfTocItem(plainTitle(entry.title), "text/$file#$anchorId", entry.depth)
            }
            cuts.isNotEmpty() -> headingToc
            else -> chapters.map { chapter -> PdfTocItem(chapter.title, "text/${chapter.fileName}", 0) }
        }
        return PdfReflowBook(metadata, chapters, toc, imageCount, tableCount, toc.size, lowConfidence)
    }

    private fun assignOutlineAnchors(working: List<MutableList<PdfBlock>>, outline: List<PdfOutlineEntry>) {
        outline.forEachIndexed { index, entry ->
            val anchorId = "sec-${index + 1}"
            val blocks = working[entry.pageIndex]
            val matchIndex = findOutlineHeading(blocks, entry.title)
            if (matchIndex >= 0) {
                val heading = blocks[matchIndex] as PdfBlock.Heading
                val level = (entry.depth + 1).coerceIn(1, 4)
                if (heading.anchor == null) {
                    blocks[matchIndex] = heading.copy(level = level, anchor = anchorId)
                } else {
                    blocks.add(matchIndex, PdfBlock.Anchor(anchorId))
                    blocks[matchIndex + 1] = heading.copy(level = level)
                }
            } else {
                var insertAt = 0
                while (insertAt < blocks.size && blocks[insertAt] is PdfBlock.Anchor) insertAt++
                blocks.add(insertAt, PdfBlock.Anchor(anchorId))
            }
        }
    }

    private fun mergeAcrossPages(pages: List<MutableList<PdfBlock>>) {
        for (pageIndex in 0 until pages.size - 1) {
            val current = pages[pageIndex]
            val next = pages[pageIndex + 1]
            if (current.isEmpty() || next.isEmpty()) continue
            val last = current.last()
            val first = next.first()
            if (last !is PdfBlock.Paragraph || first !is PdfBlock.Paragraph) continue
            if (last.className != null || first.className != null) continue
            if (endsWithSentence(last.text)) continue
            if (listStartPattern.matches(first.text.trim())) continue
            current[current.lastIndex] = last.copy(
                text = joinAcrossPages(last.text, first.text),
                bottom = first.bottom
            )
            next.removeAt(0)
        }
    }

    private fun endsWithSentence(text: String): Boolean {
        val trimmed = text.trimEnd().trimEnd(PDF_SUP_CLOSE.first())
        val withoutQuotes = trimmed.trimEnd('”', '’', '"', '\'', '」', '』', '】', '》', ')')
        return withoutQuotes.lastOrNull() in sentenceEndChars
    }

    private fun joinAcrossPages(previous: String, next: String): String {
        if (previous.endsWith('-') && next.firstOrNull()?.isLowerCase() == true) return previous.dropLast(1) + next
        val lastChar = previous.last()
        val firstChar = next.first()
        val bothLatin = !PdfReflowLayout.isCjk(lastChar) && !PdfReflowLayout.isCjk(firstChar)
        return if (bothLatin) "$previous $next" else previous + next
    }

    private fun assignHeadingAnchors(working: List<MutableList<PdfBlock>>) {
        var minLevel = Int.MAX_VALUE
        for (blocks in working) {
            for (block in blocks) {
                if (block is PdfBlock.Heading) minLevel = min(minLevel, block.level)
            }
        }
        val shift = if (minLevel == Int.MAX_VALUE) 0 else minLevel - 1
        var counter = 0
        for (blocks in working) {
            for (index in blocks.indices) {
                val block = blocks[index]
                if (block !is PdfBlock.Heading) continue
                counter++
                blocks[index] = block.copy(
                    level = (block.level - shift).coerceIn(1, 4),
                    anchor = block.anchor ?: "h-$counter"
                )
            }
        }
    }

    private fun hasHeadings(flat: List<FlatBlock>): Boolean = flat.any { it.block is PdfBlock.Heading }

    private fun headingCuts(flat: List<FlatBlock>): List<CutPoint> {
        val cuts = ArrayList<CutPoint>()
        for (index in flat.indices) {
            val block = flat[index].block
            if (block is PdfBlock.Heading && block.level == 1) {
                cuts.add(CutPoint(index, plainTitle(block.text), block.anchor))
            }
        }
        return cuts
    }

    private fun outlineCuts(outline: List<PdfOutlineEntry>, flat: List<FlatBlock>): List<CutPoint> {
        val points = ArrayList<CutPoint>()
        outline.forEachIndexed { index, entry ->
            if (entry.depth != 0) return@forEachIndexed
            val anchorId = "sec-${index + 1}"
            val flatIndex = flatIndexOfAnchor(flat, anchorId)
            if (flatIndex >= 0) points.add(CutPoint(flatIndex, plainTitle(entry.title), anchorId))
        }
        val unique = LinkedHashMap<Int, CutPoint>()
        for (point in points.sortedBy { it.flatIndex }) unique.putIfAbsent(point.flatIndex, point)
        return unique.values.toList()
    }

    private fun flatIndexOfAnchor(flat: List<FlatBlock>, anchorId: String): Int {
        for (index in flat.indices) {
            val block = flat[index].block
            if (block is PdfBlock.Anchor && block.id == anchorId) return index
            if (block is PdfBlock.Heading && block.anchor == anchorId) return index
        }
        return -1
    }

    private fun draftFromCuts(flat: List<FlatBlock>, cuts: List<CutPoint>): List<ChapterDraft> {
        val drafts = ArrayList<ChapterDraft>()
        val pendingAnchors = ArrayList<PdfBlock>()
        val firstCut = cuts.first().flatIndex
        if (firstCut > 0) {
            val leading = flat.subList(0, firstCut).map { it.block }
            if (leading.any { it !is PdfBlock.Anchor }) drafts.add(ChapterDraft(FRONT_MATTER_TITLE, leading))
            else pendingAnchors.addAll(leading)
        }
        cuts.forEachIndexed { cutIndex, cut ->
            val end = cuts.getOrNull(cutIndex + 1)?.flatIndex ?: flat.size
            val blocks = flat.subList(cut.flatIndex, end).map { it.block }
            drafts.add(ChapterDraft(plainTitle(cut.title).ifBlank { "章节 ${cutIndex + 1}" }, blocks))
        }
        if (pendingAnchors.isNotEmpty()) {
            if (drafts.isNotEmpty()) drafts[0] = drafts[0].copy(blocks = pendingAnchors + drafts[0].blocks)
            else drafts.add(ChapterDraft(FRONT_MATTER_TITLE, pendingAnchors))
        }
        return drafts
    }

    private fun draftFallback(
        pages: List<MutableList<PdfBlock>>,
        flat: List<FlatBlock>,
        metadata: PdfBookMetadata
    ): List<ChapterDraft> {
        val drafts = ArrayList<ChapterDraft>()
        var current = ArrayList<PdfBlock>()
        var startPage = 1
        var pagesInChunk = 0
        for (pageIndex in pages.indices) {
            val blocks = pages[pageIndex]
            if (current.isNotEmpty() && pagesInChunk >= PAGES_PER_FALLBACK_CHAPTER) {
                drafts.add(ChapterDraft("第 $startPage 页", current.toList()))
                current = ArrayList()
                pagesInChunk = 0
                startPage = pageIndex + 1
            }
            if (current.isEmpty() && blocks.isNotEmpty()) startPage = pageIndex + 1
            current.addAll(blocks)
            pagesInChunk++
        }
        if (current.isNotEmpty()) drafts.add(ChapterDraft("第 $startPage 页", current.toList()))
        if (drafts.isEmpty()) drafts.add(ChapterDraft(metadata.title.ifBlank { "正文" }, flat.map { it.block }))
        return drafts
    }

    private fun normalize(value: String): String = punctuationPattern.replace(
        whitespacePattern.replace(value.replace(PDF_SUP_OPEN, "").replace(PDF_SUP_CLOSE, ""), ""),
        ""
    ).lowercase(Locale.ROOT)

    private fun findOutlineHeading(blocks: List<PdfBlock>, title: String): Int {
        val target = normalize(title)
        if (target.isEmpty()) return -1
        var containsIndex = -1
        for (index in blocks.indices) {
            val block = blocks[index]
            if (block !is PdfBlock.Heading) continue
            val candidate = normalize(block.text)
            if (candidate.isEmpty()) continue
            if (candidate == target) return index
            val shorter = min(candidate.length, target.length)
            if (containsIndex < 0 && shorter >= 2 && (candidate.contains(target) || target.contains(candidate))) {
                containsIndex = index
            }
        }
        return containsIndex
    }

    private fun plainTitle(raw: String): String = raw.replace(PDF_SUP_OPEN, "").replace(PDF_SUP_CLOSE, "").trim()

    private fun inlineText(raw: String): String = escapeXml(raw)
        .replace(PDF_SUP_OPEN, "<sup>")
        .replace(PDF_SUP_CLOSE, "</sup>")

    private fun renderBlocks(blocks: List<PdfBlock>, anchorToFile: MutableMap<String, String>, fileName: String): String {
        val out = StringBuilder()
        for (block in blocks) {
            when (block) {
                is PdfBlock.Heading -> {
                    val level = block.level.coerceIn(1, 4)
                    val anchor = block.anchor
                    out.append("<h").append(level)
                    if (anchor != null) {
                        anchorToFile[anchor] = fileName
                        out.append(" id=\"").append(escapeXml(anchor)).append("\"")
                    }
                    out.append(">").append(inlineText(block.text)).append("</h").append(level).append(">")
                }
                is PdfBlock.Paragraph -> {
                    val className = block.className
                    if (className.isNullOrBlank()) {
                        out.append("<p>")
                    } else {
                        out.append("<p class=\"").append(escapeXml(className)).append("\">")
                    }
                    out.append(inlineText(block.text)).append("</p>")
                }
                is PdfBlock.Table -> {
                    out.append("<div class=\"pdf-table-wrap\"><table>")
                    block.rows.forEachIndexed { rowIndex, row ->
                        val tag = if (block.headerRow && rowIndex == 0) "th" else "td"
                        out.append("<tr>")
                        for (cell in row) {
                            out.append("<").append(tag).append(">")
                                .append(inlineText(cell)).append("</").append(tag).append(">")
                        }
                        out.append("</tr>")
                    }
                    out.append("</table></div>")
                }
                is PdfBlock.Image -> {
                    out.append("<figure class=\"pdf-figure\"><img src=\"../images/")
                        .append(escapeXml(block.assetName)).append("\" alt=\"\"/>")
                    val caption = block.caption
                    if (!caption.isNullOrBlank()) {
                        out.append("<figcaption>").append(inlineText(caption)).append("</figcaption>")
                    }
                    out.append("</figure>")
                }
                is PdfBlock.Footnote -> {
                    out.append("<aside class=\"footnote\"><p>").append(inlineText(block.text)).append("</p></aside>")
                }
                is PdfBlock.Anchor -> {
                    anchorToFile[block.id] = fileName
                    out.append("<span id=\"").append(escapeXml(block.id)).append("\"></span>")
                }
            }
        }
        return out.toString()
    }
}
