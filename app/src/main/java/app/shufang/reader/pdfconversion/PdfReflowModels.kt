package app.shufang.reader.pdfconversion

/** Inline superscript markers carried through plain text and expanded into `<sup>` by the assembler. */
internal const val PDF_SUP_OPEN = "\u0001"
internal const val PDF_SUP_CLOSE = "\u0002"

/** One positioned glyph collected from a PDF text layer. Coordinates are page display points (top-left origin). */
internal data class PdfGlyph(
    val text: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val fontSize: Float,
    val bold: Boolean
)

/** One placed illustration on a page in display coordinates; [assetName] points at a packed EPUB image. */
internal data class PdfImageBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val assetName: String
)

/** A visual text row (or one column segment of it) after line clustering. */
internal data class PdfTextLine(
    val glyphs: List<PdfGlyph>,
    val text: String,
    val left: Float,
    val right: Float,
    val baseline: Float,
    val top: Float,
    val bottom: Float,
    val fontSize: Float,
    val bold: Boolean,
    val rowId: Int,
    val segmentIndex: Int = 0,
    val segmentCount: Int = 1,
    val laneLeft: Float = Float.NaN,
    val laneRight: Float = Float.NaN
)

/** Structured reflow blocks emitted for one or more PDF pages. */
internal sealed interface PdfBlock {
    val top: Float
    val bottom: Float

    data class Heading(
        val level: Int,
        val text: String,
        override val top: Float,
        override val bottom: Float,
        val fontSize: Float,
        val anchor: String? = null
    ) : PdfBlock

    data class Paragraph(
        val text: String,
        override val top: Float,
        override val bottom: Float,
        val className: String? = null
    ) : PdfBlock

    data class Table(
        val rows: List<List<String>>,
        val headerRow: Boolean,
        override val top: Float,
        override val bottom: Float
    ) : PdfBlock

    data class Image(
        val assetName: String,
        override val top: Float,
        override val bottom: Float,
        val left: Float,
        val caption: String? = null
    ) : PdfBlock

    data class Footnote(
        val text: String,
        override val top: Float,
        override val bottom: Float
    ) : PdfBlock

    data class Anchor(
        val id: String,
        override val top: Float = -1f,
        override val bottom: Float = -1f
    ) : PdfBlock
}

/** Raw material for one PDF page: positioned glyphs and extracted illustration boxes. */
internal data class PdfPageInput(
    val pageIndex: Int,
    val pageWidth: Float,
    val pageHeight: Float,
    val glyphs: List<PdfGlyph>,
    val images: List<PdfImageBox> = emptyList()
)

internal data class PdfPageStats(
    val pageIndex: Int,
    val meaningfulCharCount: Int,
    val glyphCount: Int
)

internal data class PdfParsedPage(
    val pageIndex: Int,
    val pageWidth: Float,
    val pageHeight: Float,
    val lines: List<PdfTextLine>,
    val images: List<PdfImageBox>,
    val columnCount: Int = 1
)

internal data class PdfAnalyzedPage(
    val pageIndex: Int,
    val blocks: List<PdfBlock>
)

internal data class PdfOutlineEntry(
    val title: String,
    val depth: Int,
    val pageIndex: Int
)

internal data class PdfBookMetadata(
    val title: String,
    val author: String,
    val language: String = "zh-CN"
)

internal data class PdfTocItem(
    val title: String,
    val href: String,
    val depth: Int
)

internal data class PdfReflowChapter(
    val fileName: String,
    val title: String,
    val bodyHtml: String
)

internal data class PdfReflowBook(
    val metadata: PdfBookMetadata,
    val chapters: List<PdfReflowChapter>,
    val toc: List<PdfTocItem>,
    val imageCount: Int,
    val tableCount: Int,
    val tocEntryCount: Int,
    val lowConfidence: Boolean = false
)

internal class PdfEpubImage(
    val fileName: String,
    val mediaType: String,
    val bytes: ByteArray
)
