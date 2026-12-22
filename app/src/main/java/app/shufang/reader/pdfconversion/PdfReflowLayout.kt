@file:Suppress(
    "MagicNumber",
    "ReturnCount",
    "ComplexCondition",
    "LongMethod",
    "CyclomaticComplexMethod",
    "TooManyFunctions",
    "NestedBlockDepth",
    "LongParameterList",
    "LargeClass",
    "LoopWithTooManyJumpStatements"
)

package app.shufang.reader.pdfconversion

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure JVM layout analysis for the PDF reflow pipeline.
 *
 * Follows the usual PDF-to-reflow playbook: recursive vertical projection (XY-cut style) for
 * columns and side notes, cross-page artifact/running-header removal, small-font footnote
 * extraction, Calibre-style line unwrapping with hard-break preservation for verse/titles/TOC,
 * font-size mode heading hierarchy, tabular column clustering and caption-to-image binding.
 * Kept free of Android / PDFBox types so it can be unit tested on the JVM.
 */
internal object PdfReflowLayout {
    const val MIN_MEANINGFUL_CHARS_PER_PAGE = 20
    const val MIN_MEANINGFUL_CHARS_TOTAL = 20
    private const val SCANNED_TEXT_PAGE_PERCENT = 12
    private const val SCANNED_MIN_PAGES = 6
    private const val COMPLEX_PAGE_PERCENT = 40
    private const val MAX_LAYOUT_DEPTH = 4
    private const val SHORT_LINE_RATIO = 0.62f
    private const val CLASS_LIST = "pdf-list-item"
    private const val CLASS_VERSE = "pdf-verse"
    private const val CLASS_CENTER = "pdf-center"
    private const val CLASS_NOTE = "pdf-note"
    private const val CLASS_TOC = "pdf-toc"
    private const val MATH_SYMBOLS = "=≠≤≥±×÷∑∏∫√∞≈∂∆∇∈⊂→←↔"

    private val chapterHeadingPatterns = listOf(
        Regex("^第[一二三四五六七八九十百千万零〇两\\d]+[章节回卷篇部].*"),
        Regex("^(chapter|part|section)\\s+[\\divxlcdm]+.*", RegexOption.IGNORE_CASE)
    )
    private val numberedHeadingPattern = Regex("^\\d{1,2}(?:\\.\\d{1,2}){0,3}[.、．)]?\\s*\\S.{0,38}$")
    private val bulletPattern = Regex("^(?:[•●○▪◦■□◆◇※]|[-*–—])\\s*.+")
    private val listNumberPattern = Regex("^[（(]?[一二三四五六七八九十\\d]{1,3}(?:[）)、．]|[.](?!\\d))\\s*\\S.*")
    private val pageNumberPattern = Regex("^[-–—·•\\s]*(?:第\\s*)?\\d{1,4}(?:\\s*页)?(?:\\s*/\\s*\\d{1,4})?[-–—·•\\s]*$")
    private val bleedMarksPattern = Regex("^[\\s\\d*•·\\-–—./|]+$")
    private val prepressPattern = Regex(
        ".*\\.indd\\b.*|.*\\d{4}[/-]\\d{1,2}[/-]\\d{1,2}\\s*(?:上午|下午)?\\s*\\d{1,2}:\\d{2}.*",
        RegexOption.IGNORE_CASE
    )
    private val digitSequencePattern = Regex("\\d+")
    private val whitespacePattern = Regex("[\\s\\u00A0\\u3000]+")
    private val tocTrailingPagePattern = Regex("\\s\\d{1,4}$")
    private val tocLeaderPattern = Regex("[.·…]{2,}")
    private val tocTitlePattern = Regex("^(?:第?[一二三四五六七八九十百\\d]+[课单元章节篇]|\\d{1,3}(?:\\s|[.、])).*")
    private val footnoteStartPattern = Regex("^[\\[（(]?\\s*(?:[a-zA-Z]|[①-⑳]|\\d{1,2})\\s*[\\]）).、:：]?\\s*\\S.*")
    private val captionPattern = Regex("^(?:图|圖|Figure|Fig\\.?)\\s*[\\d一二三四五六七八九十]+.*", RegexOption.IGNORE_CASE)
    private val headingRejectEndChars = charArrayOf('。', '．', '，', ',', '；', ';', '、')

    internal data class PdfTableSpan(
        val range: IntRange,
        val rows: List<List<String>>,
        val headerRow: Boolean
    )

    internal data class PdfLayoutReport(
        val pages: List<PdfAnalyzedPage>,
        val lowConfidence: Boolean
    )

    private data class PdfCell(val text: String, val left: Float, val right: Float, val bold: Boolean)
    private data class ArrangedLines(val lines: List<PdfTextLine>, val columnCount: Int)

    fun meaningfulCharCount(glyphs: List<PdfGlyph>): Int =
        glyphs.sumOf { glyph -> glyph.text.count { it.isLetterOrDigit() } }

    /** Scanned / text-less PDFs are never force-reflowed. */
    fun isLikelyScanned(stats: List<PdfPageStats>): Boolean {
        if (stats.isEmpty()) return true
        val totalChars = stats.sumOf { it.meaningfulCharCount }
        if (totalChars < MIN_MEANINGFUL_CHARS_TOTAL) return true
        val textPages = stats.count { it.meaningfulCharCount >= MIN_MEANINGFUL_CHARS_PER_PAGE }
        if (textPages == 0) return true
        return stats.size >= SCANNED_MIN_PAGES && textPages * 100 < stats.size * SCANNED_TEXT_PAGE_PERCENT
    }

    /** Runs the whole page pipeline and reports whether the layout is too complex for a clean reflow. */
    fun analyze(pages: List<PdfPageInput>): PdfLayoutReport {
        val parsed = dropRepeatedMarginalLines(pages.map { page -> parsePageLines(page) })
        val bodySize = bodyFontSize(parsed)
        val buckets = headingSizeBuckets(parsed, bodySize)
        val analyzed = parsed.map { page -> PdfAnalyzedPage(page.pageIndex, buildPageBlocks(page, bodySize, buckets)) }
        return PdfLayoutReport(analyzed, computeLowConfidence(pages, parsed))
    }

    fun analyzePages(pages: List<PdfPageInput>): List<PdfAnalyzedPage> = analyze(pages).pages

    fun analyzeDocument(
        pages: List<PdfPageInput>,
        outline: List<PdfOutlineEntry>,
        metadata: PdfBookMetadata,
        lowConfidence: Boolean = false
    ): PdfReflowBook {
        val analyzed = analyzePages(pages)
        return PdfReflowBookAssembler.assemble(analyzed, outline, metadata, lowConfidence)
    }

    private fun computeLowConfidence(pages: List<PdfPageInput>, parsed: List<PdfParsedPage>): Boolean {
        if (pages.size < 4) return false
        val textPages = pages.count { meaningfulCharCount(it.glyphs) >= MIN_MEANINGFUL_CHARS_PER_PAGE }
        val columnPages = parsed.count { it.columnCount >= 2 }
        val heavyImagePages = pages.count { page ->
            val area = max(1f, page.pageWidth * page.pageHeight)
            var covered = 0f
            for (image in page.images) {
                covered += max(0f, image.right - image.left) * max(0f, image.bottom - image.top)
            }
            page.images.size >= 4 || covered >= area * 0.4f
        }
        val formulaPages = parsed.count { page -> isFormulaDense(page) }
        val percent = 100
        return columnPages * percent >= pages.size * COMPLEX_PAGE_PERCENT ||
            heavyImagePages * percent >= pages.size * COMPLEX_PAGE_PERCENT ||
            formulaPages * percent >= pages.size * 30 ||
            textPages * percent < pages.size * 30
    }

    private fun isFormulaDense(page: PdfParsedPage): Boolean {
        if (page.lines.size < 2) return false
        val mathLines = page.lines.count { line -> line.text.count { it in MATH_SYMBOLS } >= 2 }
        return mathLines >= 2 && mathLines * 3 >= page.lines.size
    }

    private fun parsePageLines(page: PdfPageInput): PdfParsedPage {
        val cleaned = page.glyphs.mapNotNull { sanitizeGlyph(it) }
        if (cleaned.isEmpty()) return PdfParsedPage(page.pageIndex, page.pageWidth, page.pageHeight, emptyList(), page.images, 1)
        val sorted = cleaned.sortedWith(compareBy<PdfGlyph>({ it.y }, { it.x }))
        val rawRows = clusterRows(sorted)
        val rows = ArrayList<List<PdfGlyph>>()
        for (row in rawRows) {
            val orderedRow = row.sortedBy { it.x }
            val text = joinGlyphs(orderedRow)
            if (text.isBlank() || isPrepressMark(text)) continue
            if (isPageNumber(text, row, page.pageHeight)) continue
            rows.add(orderedRow)
        }
        val lines = ArrayList<PdfTextLine>(rows.size)
        rows.forEachIndexed { rowId, glyphs -> lines.add(makeLine(glyphs, rowId)) }
        val arranged = arrangeColumns(lines, page.pageWidth, 0)
        return PdfParsedPage(page.pageIndex, page.pageWidth, page.pageHeight, arranged.lines, page.images, arranged.columnCount)
    }

    // ---------------------------------------------------------------- lines

    private fun sanitizeGlyph(glyph: PdfGlyph): PdfGlyph? {
        val text = glyph.text.replace('\u0000', ' ')
        if (text.isBlank()) return null
        val fs = if (glyph.fontSize.isFinite() && glyph.fontSize >= 1f) glyph.fontSize else 10f
        val x = if (glyph.x.isFinite()) glyph.x else 0f
        val y = if (glyph.y.isFinite()) glyph.y else 0f
        val rawWidth = if (glyph.width.isFinite() && glyph.width > 0f) glyph.width else fs * 0.6f * text.length
        val rawHeight = if (glyph.height.isFinite() && glyph.height > 0f) glyph.height else fs
        return glyph.copy(
            text = text,
            x = x,
            y = y,
            width = rawWidth.coerceAtMost(fs * 60f * max(1, text.length)),
            height = rawHeight.coerceIn(fs * 0.2f, fs * 5f),
            fontSize = fs
        )
    }

    private fun clusterRows(sorted: List<PdfGlyph>): List<List<PdfGlyph>> {
        val rows = ArrayList<MutableList<PdfGlyph>>()
        var current = ArrayList<PdfGlyph>()
        var sumY = 0f
        var sumHeight = 0f
        for (glyph in sorted) {
            if (current.isEmpty()) {
                current.add(glyph)
                sumY = glyph.y
                sumHeight = glyph.height
                continue
            }
            val baseline = sumY / current.size
            val height = sumHeight / current.size
            // Superscript glyphs sit slightly above the baseline: widen tolerance for mixed sizes.
            val tolerance = max(2f, max(height, glyph.height) * 0.45f)
            if (abs(glyph.y - baseline) <= tolerance) {
                current.add(glyph)
                sumY += glyph.y
                sumHeight += glyph.height
            } else {
                rows.add(current)
                current = arrayListOf(glyph)
                sumY = glyph.y
                sumHeight = glyph.height
            }
        }
        if (current.isNotEmpty()) rows.add(current)
        return rows
    }

    private fun isPageNumber(text: String, row: List<PdfGlyph>, pageHeight: Float): Boolean {
        val trimmed = text.trim()
        if (!pageNumberPattern.matches(trimmed) && !bleedMarksPattern.matches(trimmed)) return false
        val baseline = median(row.map { it.y })
        return pageHeight <= 0f || baseline < pageHeight * 0.08f || baseline > pageHeight * 0.92f
    }

    private fun isPrepressMark(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return prepressPattern.matches(trimmed)
    }

    private fun makeLine(glyphs: List<PdfGlyph>, rowId: Int): PdfTextLine {
        val ordered = glyphs.sortedBy { it.x }
        val baseline = median(ordered.map { it.y })
        val fontSize = median(ordered.map { it.fontSize })
        val text = removeSpacesBetweenCjk(joinGlyphsWithSup(ordered, baseline, fontSize))
        val left = ordered.minOf { it.x }
        val right = ordered.maxOf { it.x + it.width }
        val top = ordered.minOf { it.y - it.height }
        val bottom = ordered.maxOf { it.y + it.height * 0.25f }
        val boldCount = ordered.count { it.bold }
        return PdfTextLine(
            glyphs = ordered,
            text = text,
            left = left,
            right = right,
            baseline = baseline,
            top = top,
            bottom = bottom,
            fontSize = fontSize,
            bold = boldCount * 5 >= ordered.size * 3,
            rowId = rowId
        )
    }

    private fun median(values: List<Float>): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }

    private fun isSuperscriptGlyph(glyph: PdfGlyph, baseline: Float, lineFontSize: Float): Boolean {
        if (glyph.text.length > 4) return false
        if (glyph.fontSize > lineFontSize * 0.86f) return false
        if (glyph.y > baseline - lineFontSize * 0.2f) return false
        val first = glyph.text.firstOrNull() ?: return false
        if (isCjk(first)) return false
        return glyph.text.any { it.isLetterOrDigit() || it in "①②③④⑤⑥⑦⑧⑨⑩" }
    }

    private fun joinGlyphsWithSup(glyphs: List<PdfGlyph>, baseline: Float, lineFontSize: Float): String {
        if (glyphs.isEmpty()) return ""
        val builder = StringBuilder()
        var previousEnd = glyphs[0].x
        val mixedSizes = glyphs.any { it.fontSize < lineFontSize * 0.86f }
        for (index in glyphs.indices) {
            val glyph = glyphs[index]
            if (index > 0) {
                val gap = glyph.x - previousEnd
                val previousChar = builder.lastOrNull()
                val nextChar = glyph.text.firstOrNull()
                if (previousChar != null && nextChar != null &&
                    previousChar != ' ' && nextChar != ' ' &&
                    previousChar != PDF_SUP_CLOSE.first() && nextChar != PDF_SUP_OPEN.first()
                ) {
                    val reference = minOf(glyphs[index - 1].fontSize, glyph.fontSize)
                    val threshold = if (isCjk(previousChar) && isCjk(nextChar)) reference * 1.3f else reference * 0.16f
                    if (gap > threshold) builder.append(' ')
                }
            }
            val superscript = mixedSizes && glyphs.size > 1 && isSuperscriptGlyph(glyph, baseline, lineFontSize)
            if (superscript) builder.append(PDF_SUP_OPEN).append(glyph.text.trim()).append(PDF_SUP_CLOSE)
            else builder.append(glyph.text)
            previousEnd = max(previousEnd, glyph.x + glyph.width)
        }
        return builder.toString().trim()
    }

    private fun joinGlyphs(glyphs: List<PdfGlyph>): String {
        if (glyphs.isEmpty()) return ""
        val builder = StringBuilder()
        var previousEnd = glyphs[0].x
        for (index in glyphs.indices) {
            val glyph = glyphs[index]
            if (index > 0) {
                val gap = glyph.x - previousEnd
                val previousChar = builder.lastOrNull()
                val nextChar = glyph.text.firstOrNull()
                if (previousChar != null && nextChar != null && previousChar != ' ' && nextChar != ' ') {
                    val reference = minOf(glyphs[index - 1].fontSize, glyph.fontSize)
                    val threshold = if (isCjk(previousChar) && isCjk(nextChar)) reference * 1.3f else reference * 0.16f
                    if (gap > threshold) builder.append(' ')
                }
            }
            builder.append(glyph.text)
            previousEnd = max(previousEnd, glyph.x + glyph.width)
        }
        return builder.toString().trim()
    }

    private fun removeSpacesBetweenCjk(text: String): String {
        if (' ' !in text) return text
        val cjkSpaces = text.indices.count { index ->
            text[index] == ' ' &&
                text.getOrNull(index - 1)?.let(::isCjk) == true &&
                text.getOrNull(index + 1)?.let(::isCjk) == true
        }
        if (cjkSpaces < 2) return text
        return buildString(text.length) {
            text.forEachIndexed { index, character ->
                val previous = text.getOrNull(index - 1)
                val next = text.getOrNull(index + 1)
                val drop = character == ' ' && previous != null && next != null && isCjk(previous) && isCjk(next)
                if (!drop) append(character)
            }
        }
    }

    internal fun isCjk(character: Char): Boolean = when (Character.UnicodeScript.of(character.code)) {
        Character.UnicodeScript.HAN,
        Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.HANGUL -> true
        else -> false
    }

    // --------------------------------------------- columns (vertical projection)

    private fun arrangeColumns(lines: List<PdfTextLine>, pageWidth: Float, depth: Int): ArrangedLines {
        if (lines.size < 3 || pageWidth <= 0f || depth >= MAX_LAYOUT_DEPTH) {
            return ArrangedLines(lines.sortedBy { it.top }, 1)
        }
        val gutter = findGutter(lines, pageWidth) ?: return ArrangedLines(lines.sortedBy { it.top }, 1)
        val leftLines = ArrayList<PdfTextLine>()
        val rightLines = ArrayList<PdfTextLine>()
        val crossing = ArrayList<PdfTextLine>()
        for (line in lines) {
            val split = splitLineAtGutter(line, gutter)
            if (split != null) {
                leftLines.add(split.first)
                rightLines.add(split.second)
            } else if (line.right <= gutter + 1f) {
                leftLines.add(line)
            } else if (line.left >= gutter - 1f) {
                rightLines.add(line)
            } else {
                crossing.add(line)
            }
        }
        if (leftLines.size < 2 || rightLines.size < 2) return ArrangedLines(lines.sortedBy { it.top }, 1)
        val leftBounds = laneBounds(leftLines)
        val rightBounds = laneBounds(rightLines)
        val orderedLeft = arrangeColumns(leftLines, pageWidth, depth + 1)
        val orderedRight = arrangeColumns(rightLines, pageWidth, depth + 1)
        val leftTagged = orderedLeft.lines.map { line ->
            if (line.laneLeft.isNaN()) line.copy(laneLeft = leftBounds.first, laneRight = leftBounds.second) else line
        }
        val rightTagged = orderedRight.lines.map { line ->
            if (line.laneLeft.isNaN()) line.copy(laneLeft = rightBounds.first, laneRight = rightBounds.second) else line
        }
        val combined = combineLanes(leftTagged, rightTagged, crossing.sortedBy { it.top })
        return ArrangedLines(combined, max(2, max(orderedLeft.columnCount, orderedRight.columnCount)))
    }

    private fun laneBounds(lines: List<PdfTextLine>): Pair<Float, Float> =
        percentile(lines.map { it.left }, 0.25f) to percentile(lines.map { it.right }, 0.7f)

    /**
     * Finds the best vertical empty strip (gutter) by projecting glyph intervals onto the x axis:
     * a position is a gutter when several lines have an inter-glyph gap there, an empty strip of
     * at least [minGap] exists, and both sides carry real content.
     */
    private fun findGutter(lines: List<PdfTextLine>, pageWidth: Float): Float? {
        val tableLike = BooleanArray(lines.size) { index -> isTableRow(lines[index], splitCells(lines[index])) }
        val effectiveCount = tableLike.count { !it }
        if (effectiveCount < 3) return null
        var regionLeft = Float.MAX_VALUE
        var regionRight = -Float.MAX_VALUE
        for (index in lines.indices) {
            if (tableLike[index]) continue
            regionLeft = min(regionLeft, lines[index].left)
            regionRight = max(regionRight, lines[index].right)
        }
        val span = regionRight - regionLeft
        if (span <= 0f) return null
        val minGap = max(8f, min(pageWidth, span) * 0.012f)
        val startX = regionLeft + span * 0.15f
        val endX = regionRight - span * 0.15f
        if (endX <= startX) return null
        val step = max(2f, span * 0.004f)

        var bestScore = 0f
        var bestSum = 0f
        var bestCount = 0
        var x = startX
        while (x <= endX) {
            var leftCount = 0
            var rightCount = 0
            var gapCount = 0
            var crossCount = 0
            for (index in lines.indices) {
                if (tableLike[index]) continue
                val line = lines[index]
                when {
                    line.right <= x + 0.5f -> leftCount++
                    line.left >= x - 0.5f -> rightCount++
                    hasGapAt(line, x) -> gapCount++
                    else -> crossCount++
                }
            }
            val leftSide = leftCount + gapCount
            val rightSide = rightCount + gapCount
            if (leftSide >= 2 && rightSide >= 2) {
                val smaller = min(leftSide, rightSide)
                val strongColumn = gapCount >= 2 && gapCount * 100 >= effectiveCount * 12
                val splitSection = gapCount >= 2 && crossCount * 2 <= effectiveCount
                val separateLanes = gapCount == 0 && leftCount >= 2 && rightCount >= 2 && crossCount * 10 <= effectiveCount * 3
                val strip = if (strongColumn || splitSection || separateLanes) {
                    verticalStripBounds(lines, tableLike, x)
                } else {
                    null
                }
                if (strip != null && strip.second - strip.first >= minGap) {
                    val score = gapCount * 2f + smaller - crossCount * 0.35f
                    if (score > bestScore + 0.001f) {
                        bestScore = score
                        bestSum = x
                        bestCount = 1
                    } else if (abs(score - bestScore) <= 0.001f) {
                        bestSum += x
                        bestCount++
                    }
                }
            }
            x += step
        }
        if (bestScore <= 0f || bestCount == 0) return null
        val bestX = bestSum / bestCount
        val bounds = verticalStripBounds(lines, tableLike, bestX) ?: return bestX
        return (bounds.first + bounds.second) / 2f
    }

    /**
     * Horizontal bounds of the empty vertical strip at [position]. Lines that cross the strip
     * continuously (full-width headings, footers) do not break a gutter; they are skipped, not
     * treated as walls. Returns null when no line contributes an edge on either side.
     */
    private fun verticalStripBounds(lines: List<PdfTextLine>, tableLike: BooleanArray, position: Float): Pair<Float, Float>? {
        var leftEdge = -Float.MAX_VALUE
        var rightEdge = Float.MAX_VALUE
        var contributing = 0
        for (index in lines.indices) {
            if (tableLike[index]) continue
            var covered = false
            var lineLeftEdge = -Float.MAX_VALUE
            var lineRightEdge = Float.MAX_VALUE
            for (glyph in lines[index].glyphs) {
                val start = glyph.x
                val end = glyph.x + glyph.width
                if (start < position && end > position) {
                    covered = true
                    break
                }
                if (end <= position) {
                    if (end > lineLeftEdge) lineLeftEdge = end
                } else if (start < lineRightEdge) {
                    lineRightEdge = start
                }
            }
            if (covered) continue
            if (lineLeftEdge > leftEdge) leftEdge = lineLeftEdge
            if (lineRightEdge < rightEdge) rightEdge = lineRightEdge
            contributing++
        }
        if (contributing == 0 || leftEdge == -Float.MAX_VALUE || rightEdge == Float.MAX_VALUE || rightEdge <= leftEdge) {
            return null
        }
        return leftEdge to rightEdge
    }

    private fun hasGapAt(line: PdfTextLine, position: Float): Boolean {
        val glyphs = line.glyphs
        if (glyphs.isEmpty()) return false
        var end = glyphs[0].x + glyphs[0].width
        for (index in 1 until glyphs.size) {
            val glyph = glyphs[index]
            if (end <= position && glyph.x >= position) return true
            end = max(end, glyph.x + glyph.width)
        }
        return false
    }

    private fun splitLineAtGutter(line: PdfTextLine, gutter: Float): Pair<PdfTextLine, PdfTextLine>? {
        val glyphs = line.glyphs
        if (glyphs.size < 2) return null
        var splitIndex = -1
        var end = glyphs[0].x + glyphs[0].width
        for (index in 1 until glyphs.size) {
            val glyph = glyphs[index]
            if (end <= gutter && glyph.x >= gutter) {
                splitIndex = index
                break
            }
            end = max(end, glyph.x + glyph.width)
        }
        if (splitIndex <= 0 || splitIndex >= glyphs.size) return null
        val leftPart = makeLine(glyphs.subList(0, splitIndex), line.rowId).copy(segmentIndex = 0, segmentCount = 2)
        val rightPart = makeLine(glyphs.subList(splitIndex, glyphs.size), line.rowId).copy(segmentIndex = 1, segmentCount = 2)
        return leftPart to rightPart
    }

    private fun combineLanes(
        left: List<PdfTextLine>,
        right: List<PdfTextLine>,
        crossing: List<PdfTextLine>
    ): List<PdfTextLine> {
        val sortedLeft = left.sortedBy { it.top }
        val sortedRight = right.sortedBy { it.top }
        if (crossing.isEmpty()) return sortedLeft + sortedRight
        val out = ArrayList<PdfTextLine>(left.size + right.size + crossing.size)
        var cursorTop = -Float.MAX_VALUE
        for (cross in crossing) {
            out.addAll(sortedLeft.filter { it.top >= cursorTop && it.top < cross.top })
            out.addAll(sortedRight.filter { it.top >= cursorTop && it.top < cross.top })
            out.add(cross)
            cursorTop = max(cursorTop, cross.top)
        }
        out.addAll(sortedLeft.filter { it.top >= cursorTop })
        out.addAll(sortedRight.filter { it.top >= cursorTop })
        return out
    }

    private fun percentile(values: List<Float>, fraction: Float): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        val index = ((sorted.size - 1) * fraction).roundToInt().coerceIn(0, sorted.lastIndex)
        return sorted[index]
    }

    // --------------------------------------------- running headers (artifacts)

    private fun dropRepeatedMarginalLines(parsed: List<PdfParsedPage>): List<PdfParsedPage> {
        if (parsed.size < 2) return parsed
        val keyPages = HashMap<String, MutableSet<Int>>()
        for (page in parsed) {
            for (line in page.lines) {
                if (!isMarginalZone(page, line)) continue
                val key = marginalKey(line.text)
                if (key.isEmpty()) continue
                keyPages.getOrPut(key) { HashSet() }.add(page.pageIndex)
            }
        }
        return parsed.map { page ->
            val kept = page.lines.filter { line ->
                if (!isMarginalZone(page, line)) return@filter true
                val key = marginalKey(line.text)
                val repeated = (keyPages[key]?.size ?: 0) >= 2
                val numeric = pageNumberPattern.matches(line.text.trim())
                !(repeated || numeric)
            }
            page.copy(lines = kept)
        }
    }

    private fun isMarginalZone(page: PdfParsedPage, line: PdfTextLine): Boolean {
        if (page.pageHeight <= 0f) return false
        if (line.text.trim().length > 40) return false
        return line.baseline < page.pageHeight * 0.1f || line.baseline > page.pageHeight * 0.9f
    }

    private fun marginalKey(text: String): String =
        digitSequencePattern.replace(whitespacePattern.replace(text.trim(), ""), "#").lowercase()

    // ------------------------------------------------------------- typography

    private fun roundToHalf(value: Float): Float = (value * 2f).roundToInt() / 2f

    private fun bodyFontSize(parsed: List<PdfParsedPage>): Float {
        val weight = HashMap<Float, Int>()
        for (page in parsed) {
            for (line in page.lines) {
                val key = roundToHalf(line.fontSize)
                weight[key] = (weight[key] ?: 0) + max(1, line.text.length)
            }
        }
        return weight.maxByOrNull { it.value }?.key ?: 12f
    }

    private fun headingSizeBuckets(parsed: List<PdfParsedPage>, bodySize: Float): List<Float> {
        val sizes = ArrayList<Float>()
        for (page in parsed) {
            for (line in page.lines) {
                if (isHeadingCandidate(line, bodySize) && line.fontSize > bodySize * 1.05f) {
                    sizes.add(roundToHalf(line.fontSize))
                }
            }
        }
        return sizes.distinct().sortedDescending()
    }

    private fun isHeadingCandidate(line: PdfTextLine, bodySize: Float): Boolean {
        val text = line.text.trim()
        if (text.isEmpty() || text.length > 80) return false
        if (text.last() in headingRejectEndChars) return false
        if (bulletPattern.matches(text) || listNumberPattern.matches(text)) return false
        if (text.length > 6 && text.count { it.isDigit() } > text.length * 2 / 3) return false
        val ratio = if (bodySize > 0f) line.fontSize / bodySize else 1f
        if (ratio >= 1.18f) return true
        if (chapterHeadingPatterns.any { it.matches(text) }) return true
        if (line.bold && ratio >= 1.02f && text.length <= 48) return true
        return ratio >= 1.02f && text.length <= 40 && numberedHeadingPattern.matches(text)
    }

    private fun headingLevel(line: PdfTextLine, bodySize: Float, buckets: List<Float>): Int {
        val size = roundToHalf(line.fontSize)
        val bucketIndex = buckets.indexOfFirst { abs(it - size) <= 0.51f }
        if (bucketIndex >= 0 && line.fontSize > bodySize * 1.05f) return (bucketIndex + 1).coerceIn(1, 4)
        return (buckets.size + 1).coerceIn(1, 4)
    }

    // ---------------------------------------------------------------- tables

    private fun splitCells(line: PdfTextLine): List<PdfCell> {
        val glyphs = line.glyphs
        if (glyphs.size < 2) return emptyList()
        val threshold = max(line.fontSize * 0.9f, 6f)
        val cells = ArrayList<PdfCell>()
        var start = 0
        var end = glyphs[0].x + glyphs[0].width
        for (index in 1 until glyphs.size) {
            val glyph = glyphs[index]
            if (glyph.x - end > threshold) {
                cells.add(makeCell(glyphs.subList(start, index)))
                start = index
            }
            end = max(end, glyph.x + glyph.width)
        }
        cells.add(makeCell(glyphs.subList(start, glyphs.size)))
        return cells.filter { it.text.isNotBlank() }
    }

    private fun makeCell(glyphs: List<PdfGlyph>): PdfCell {
        val ordered = glyphs.sortedBy { it.x }
        val text = removeSpacesBetweenCjk(joinGlyphs(ordered)).trim()
        val left = ordered.minOf { it.x }
        val right = ordered.maxOf { it.x + it.width }
        val boldCount = ordered.count { it.bold }
        return PdfCell(text, left, right, boldCount * 2 >= ordered.size)
    }

    private fun isTableRow(line: PdfTextLine, cells: List<PdfCell>): Boolean {
        if (cells.size < 2 || cells.size > 8) return false
        if (line.text.length > 220) return false
        if (cells.count { it.text.isNotBlank() } < 2) return false
        if (cells.any { it.text.length > 80 }) return false
        if (chapterHeadingPatterns.any { it.matches(line.text.trim()) }) return false
        // Two prose-like cells (dual-column text rows or side-note rows) are not a table row.
        if (cells.size == 2 && cells.any { it.text.length >= 12 } && cells.none { NUMERIC_CELL.matches(it.text) }) return false
        return true
    }

    private val NUMERIC_CELL = Regex("^[\\d\\s.,%+\\-–—()（）]+$")

    private fun nearestAnchor(left: Float, anchors: List<Float>): Int {
        var bestIndex = 0
        var bestDistance = Float.MAX_VALUE
        for (index in anchors.indices) {
            val distance = abs(left - anchors[index])
            if (distance < bestDistance) {
                bestDistance = distance
                bestIndex = index
            }
        }
        return bestIndex
    }

    private fun anchorsAligned(cells: List<PdfCell>, anchors: List<Float>, size: Float): Boolean {
        if (cells.isEmpty()) return false
        val tolerance = max(6f, size * 1.2f)
        return cells.all { cell -> anchors.any { anchor -> abs(cell.left - anchor) <= tolerance } }
    }

    private fun looksLikeHeaderRow(rows: List<List<String>>): Boolean {
        if (rows.size < 3) return false
        val numericPattern = Regex("^[\\d\\s.,%+\\-–—()（）]+$")
        val firstIsText = rows.first().any { it.isNotBlank() && !numericPattern.matches(it) }
        val laterNumeric = rows.drop(1).any { row -> row.any { it.isNotBlank() && numericPattern.matches(it) } }
        return firstIsText && laterNumeric
    }

    private fun detectTables(lines: List<PdfTextLine>): List<PdfTableSpan> {
        val result = ArrayList<PdfTableSpan>()
        var index = 0
        while (index < lines.size) {
            val firstCells = splitCells(lines[index])
            if (!isTableRow(lines[index], firstCells)) {
                index++
                continue
            }
            val anchors = firstCells.map { it.left }
            val rows = ArrayList<MutableList<String>>()
            rows.add(MutableList(anchors.size) { column -> firstCells.getOrNull(column)?.text.orEmpty() })
            val headerBold = firstCells.all { it.bold }
            var lastRowIndex = index
            var cursor = index + 1
            while (cursor < lines.size) {
                val previous = lines[lastRowIndex]
                val line = lines[cursor]
                val size = max(previous.fontSize, line.fontSize)
                val gap = line.top - previous.bottom
                val closeVertical = gap <= size * 2.4f && line.baseline - previous.baseline <= size * 3.4f
                if (!closeVertical) break
                val cells = splitCells(line)
                if (isTableRow(line, cells) && anchorsAligned(cells, anchors, size)) {
                    val row = MutableList(anchors.size) { "" }
                    for (cell in cells) {
                        val column = nearestAnchor(cell.left, anchors)
                        row[column] = if (row[column].isEmpty()) cell.text else row[column] + " " + cell.text
                    }
                    rows.add(row)
                    lastRowIndex = cursor
                    cursor++
                    continue
                }
                if (cells.size == 1 && cells[0].text.isNotBlank() && gap <= size * 0.9f) {
                    val column = nearestAnchor(cells[0].left, anchors)
                    if (abs(cells[0].left - anchors[column]) <= size * 1.5f) {
                        val row = rows.last()
                        row[column] = joinWrappedText(row[column], cells[0].text)
                        lastRowIndex = cursor
                        cursor++
                        continue
                    }
                }
                break
            }
            val dataRows = rows.count { row -> row.count { it.isNotBlank() } >= 2 }
            if (rows.size >= 2 && dataRows >= 2 && anchors.size >= 2) {
                result.add(PdfTableSpan(index..lastRowIndex, rows.map { it.toList() }, headerBold || looksLikeHeaderRow(rows)))
                index = lastRowIndex + 1
            } else {
                index++
            }
        }
        return result
    }

    // ------------------------------------------------------------- paragraphs

    private fun endsSentence(text: String): Boolean {
        val trimmed = text.trimEnd()
        if (trimmed.isEmpty()) return false
        val withoutMarkers = trimmed.trimEnd(PDF_SUP_CLOSE.first())
        if (withoutMarkers.isEmpty()) return false
        if (withoutMarkers.last() == ')' || withoutMarkers.last() == '）') return true
        val withoutQuotes = withoutMarkers.trimEnd('”', '’', '"', '\'', '」', '』', '】', '》')
        return withoutQuotes.lastOrNull() in setOf('。', '！', '？', '!', '?', '.')
    }

    private fun endsBlock(text: String): Boolean {
        val trimmed = text.trimEnd().trimEnd(PDF_SUP_CLOSE.first())
        return endsSentence(trimmed) || trimmed.endsWith("：") || trimmed.endsWith(":")
    }

    private fun isListMarker(text: String): Boolean =
        bulletPattern.matches(text) || listNumberPattern.matches(text)

    private fun isTocEntry(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length > 70 || !tocTrailingPagePattern.containsMatchIn(trimmed)) return false
        return tocLeaderPattern.containsMatchIn(trimmed) || tocTitlePattern.matches(trimmed) ||
            trimmed.startsWith("单元") || trimmed.startsWith("第")
    }

    private fun isCaptionText(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.length <= 90 && captionPattern.containsMatchIn(trimmed)
    }

    private fun joinWrappedText(previous: String, next: String): String {
        if (previous.isEmpty()) return next
        if (next.isEmpty()) return previous
        if (previous.endsWith('-') && next.firstOrNull()?.isLowerCase() == true) return previous.dropLast(1) + next
        val lastChar = previous.last()
        val firstChar = next.first()
        return if (!isCjk(lastChar) && !isCjk(firstChar)) "$previous $next" else previous + next
    }

    private fun isCentered(line: PdfTextLine, bodyLeft: Float, bodyRight: Float): Boolean {
        val columnWidth = bodyRight - bodyLeft
        if (columnWidth <= 0f) return false
        val lineCenter = (line.left + line.right) / 2f
        val columnCenter = (bodyLeft + bodyRight) / 2f
        val width = line.right - line.left
        return width < columnWidth * 0.78f && abs(lineCenter - columnCenter) <= max(12f, columnWidth * 0.055f)
    }

    private fun sameLane(previous: PdfTextLine, line: PdfTextLine): Boolean {
        val previousHasLane = !previous.laneLeft.isNaN()
        val lineHasLane = !line.laneLeft.isNaN()
        if (!previousHasLane && !lineHasLane) return true
        if (previousHasLane != lineHasLane) return false
        return previous.laneLeft == line.laneLeft
    }

    private fun startsNewParagraph(previous: PdfTextLine, line: PdfTextLine, bodyLeft: Float, bodyRight: Float): Boolean {
        val size = max(previous.fontSize, line.fontSize)
        if (!sameLane(previous, line)) return true
        if (line.top - previous.bottom > size * 0.6f) return true
        if (line.baseline - previous.baseline > size * 1.9f) return true
        val previousEnds = endsSentence(previous.text)
        if (previousEnds && line.left - bodyLeft > size * 0.9f) return true
        if (previousEnds && previous.right < bodyRight - size * 1.6f) return true
        return false
    }

    private fun normalizeVerseRuns(blocks: List<PdfBlock>): List<PdfBlock> {
        val result = ArrayList<PdfBlock>(blocks.size)
        var index = 0
        while (index < blocks.size) {
            val block = blocks[index]
            if (block is PdfBlock.Paragraph && block.className == CLASS_VERSE) {
                var end = index
                while (end < blocks.size) {
                    val candidate = blocks[end]
                    if (candidate is PdfBlock.Paragraph && candidate.className == CLASS_VERSE) end++ else break
                }
                val run = blocks.subList(index, end)
                if (run.size >= 2) {
                    result.addAll(run)
                } else {
                    result.add((run[0] as PdfBlock.Paragraph).copy(className = null))
                }
                index = end
            } else {
                result.add(block)
                index++
            }
        }
        return result
    }

    private fun buildPageBlocks(page: PdfParsedPage, bodySize: Float, buckets: List<Float>): List<PdfBlock> {
        val lines = page.lines
        if (lines.isEmpty()) return mergeImages(emptyList(), page.images)
        val tableSpans = detectTables(lines)
        val spanByStart = tableSpans.associateBy { it.range.first }
        val tableLines = BooleanArray(lines.size)
        for (span in tableSpans) for (lineIndex in span.range) tableLines[lineIndex] = true

        val textLefts = ArrayList<Float>()
        val textRights = ArrayList<Float>()
        for (lineIndex in lines.indices) {
            val line = lines[lineIndex]
            if (tableLines[lineIndex] || isHeadingCandidate(line, bodySize) || !line.laneLeft.isNaN()) continue
            textLefts.add(line.left)
            textRights.add(line.right)
        }
        if (textLefts.isEmpty()) {
            for (lineIndex in lines.indices) {
                if (tableLines[lineIndex] || isHeadingCandidate(lines[lineIndex], bodySize)) continue
                textLefts.add(lines[lineIndex].left)
                textRights.add(lines[lineIndex].right)
            }
        }
        val bodyLeft = percentile(textLefts, 0.15f)
        val bodyRight = percentile(textRights, 0.8f)

        val blocks = ArrayList<PdfBlock>()
        val paragraph = StringBuilder()
        var paragraphOpen = false
        var paragraphTop = 0f
        var paragraphBottom = 0f
        var paragraphClass: String? = null
        var previousLine: PdfTextLine? = null

        fun flushParagraph() {
            val text = paragraph.toString().trim()
            if (paragraphOpen && text.isNotEmpty()) {
                blocks.add(PdfBlock.Paragraph(text, paragraphTop, paragraphBottom, paragraphClass))
            }
            paragraph.setLength(0)
            paragraphOpen = false
            paragraphClass = null
        }

        var index = 0
        while (index < lines.size) {
            val span = spanByStart[index]
            if (span != null) {
                flushParagraph()
                blocks.add(PdfBlock.Table(span.rows, span.headerRow, lines[span.range.first].top, lines[span.range.last].bottom))
                previousLine = lines[span.range.last]
                index = span.range.last + 1
                continue
            }
            val line = lines[index]
            if (tableLines[index]) {
                index++
                continue
            }
            val text = line.text.trim()
            if (text.isEmpty()) {
                index++
                continue
            }
            if (isHeadingCandidate(line, bodySize)) {
                flushParagraph()
                val level = headingLevel(line, bodySize, buckets)
                val lastBlock = blocks.lastOrNull()
                if (lastBlock is PdfBlock.Heading && lastBlock.level == level &&
                    abs(lastBlock.fontSize - line.fontSize) <= 0.6f &&
                    line.top - lastBlock.bottom <= line.fontSize * 2.2f
                ) {
                    blocks[blocks.lastIndex] = lastBlock.copy(
                        text = joinWrappedText(lastBlock.text, text),
                        bottom = line.bottom
                    )
                } else {
                    blocks.add(PdfBlock.Heading(level, text, line.top, line.bottom, line.fontSize))
                }
                previousLine = line
                index++
                continue
            }

            val laneLeft = if (line.laneLeft.isNaN()) bodyLeft else line.laneLeft
            val laneRight = if (line.laneRight.isNaN()) bodyRight else line.laneRight
            val columnWidth = (laneRight - laneLeft).coerceAtLeast(1f)
            val lineWidth = line.right - line.left
            val isShort = columnWidth > line.fontSize * 5f && lineWidth < columnWidth * SHORT_LINE_RATIO
            val centered = isCentered(line, laneLeft, laneRight)
            val smallFont = bodySize > 0f && line.fontSize <= bodySize * 0.82f
            val listLike = isListMarker(text) && (isShort || text.length <= 40)
            val style = when {
                isTocEntry(text) -> CLASS_TOC
                listLike -> CLASS_LIST
                centered && isShort -> CLASS_CENTER
                smallFont -> CLASS_NOTE
                else -> null
            }
            val previous = previousLine
            if (style != null) {
                flushParagraph()
                paragraphOpen = true
                paragraphClass = style
                paragraphTop = line.top
                paragraphBottom = line.bottom
                paragraph.append(text)
                val wraps = line.right >= laneRight - line.fontSize * 1.6f
                if (!wraps || style == CLASS_CENTER || style == CLASS_VERSE || style == CLASS_TOC) flushParagraph()
                previousLine = line
                index++
                continue
            }
            if (isShort) {
                val tailGap = previous != null && sameLane(previous, line) &&
                    line.top - previous.bottom <= line.fontSize * 1.0f &&
                    line.baseline - previous.baseline <= line.fontSize * 2.0f
                val canAppendTail = paragraphOpen && tailGap && !centered && previous != null &&
                    when (paragraphClass) {
                        null -> !endsBlock(previous.text)
                        CLASS_LIST, CLASS_NOTE -> true
                        else -> false
                    }
                if (canAppendTail && previous != null) {
                    val joined = joinWrappedText(paragraph.toString(), text)
                    paragraph.setLength(0)
                    paragraph.append(joined)
                    paragraphBottom = line.bottom
                    flushParagraph()
                } else {
                    flushParagraph()
                    val verseClass = if (text.length <= 30 && lineWidth < columnWidth * 0.62f) CLASS_VERSE else null
                    paragraphOpen = true
                    paragraphClass = verseClass
                    paragraphTop = line.top
                    paragraphBottom = line.bottom
                    paragraph.append(text)
                    flushParagraph()
                }
                previousLine = line
                index++
                continue
            }
            // Full-width flowing line.
            if (paragraphOpen && previous != null) {
                val breakNeeded = if (paragraphClass == null) {
                    startsNewParagraph(previous, line, laneLeft, laneRight)
                } else {
                    !sameLane(previous, line) || line.top - previous.bottom > line.fontSize * 0.8f
                }
                if (breakNeeded) flushParagraph()
            }
            if (!paragraphOpen) {
                paragraphOpen = true
                paragraphClass = null
                paragraphTop = line.top
                paragraphBottom = line.bottom
                paragraph.append(text)
            } else {
                val joined = joinWrappedText(paragraph.toString(), text)
                paragraph.setLength(0)
                paragraph.append(joined)
                paragraphBottom = line.bottom
            }
            previousLine = line
            index++
        }
        flushParagraph()
        return finalizeBlocks(blocks, page)
    }

    private fun finalizeBlocks(blocks: List<PdfBlock>, page: PdfParsedPage): List<PdfBlock> {
        val content = ArrayList<PdfBlock>(blocks.size)
        val footnotes = ArrayList<PdfBlock>()
        for (block in normalizeVerseRuns(blocks)) {
            if (block is PdfBlock.Paragraph && block.className == CLASS_NOTE && footnoteStartPattern.matches(block.text)) {
                footnotes.add(PdfBlock.Footnote(block.text, block.top, block.bottom))
            } else {
                content.add(block)
            }
        }
        val merged = mergeImages(content, page.images)
        return if (footnotes.isEmpty()) merged else merged + footnotes
    }

    private fun mergeImages(blocks: List<PdfBlock>, images: List<PdfImageBox>): List<PdfBlock> {
        if (images.isEmpty()) return blocks
        val combined = ArrayList<PdfBlock>(blocks.size + images.size)
        combined.addAll(blocks)
        for (image in images) {
            if (image.right - image.left <= 0f || image.bottom - image.top <= 0f) continue
            combined.add(PdfBlock.Image(image.assetName, image.top, image.bottom, image.left))
        }
        val sorted = combined.sortedWith(
            compareBy<PdfBlock>({ it.top }, { if (it is PdfBlock.Image) 1 else 0 }, { it.bottom })
        ).toMutableList()
        bindCaptions(sorted)
        return sorted
    }

    private fun bindCaptions(blocks: MutableList<PdfBlock>) {
        var index = 0
        while (index < blocks.size) {
            val image = blocks[index] as? PdfBlock.Image
            if (image == null) {
                index++
                continue
            }
            val tolerance = max(28f, (image.bottom - image.top) * 0.25f)
            val before = blocks.getOrNull(index - 1) as? PdfBlock.Paragraph
            val after = blocks.getOrNull(index + 1) as? PdfBlock.Paragraph
            val captionBefore = before != null && isCaptionText(before.text) && image.top - before.bottom <= tolerance
            val captionAfter = after != null && isCaptionText(after.text) && after.top - image.bottom <= tolerance
            when {
                captionBefore && before != null -> {
                    blocks[index] = image.copy(caption = before.text)
                    blocks.removeAt(index - 1)
                }
                captionAfter && after != null -> {
                    blocks[index] = image.copy(caption = after.text)
                    blocks.removeAt(index + 1)
                    index++
                }
                else -> index++
            }
        }
    }
}
