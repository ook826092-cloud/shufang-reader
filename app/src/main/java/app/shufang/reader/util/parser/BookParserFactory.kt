package app.shufang.reader.util.parser

import android.content.Context
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.util.diagnostics.DiagnosticLevel
import app.shufang.reader.util.diagnostics.DiagnosticLoggerRegistry

object BookParserFactory {
    fun createParser(format: BookFormat, context: Context): BookParser {
        DiagnosticLoggerRegistry.logger?.log(
            category = "import",
            event = "parser_created",
            level = DiagnosticLevel.DEBUG,
            bookFormat = format.name
        )
        return when (format) {
            BookFormat.EPUB -> EpubParser(context)
            BookFormat.PDF -> PdfParser(context)
            BookFormat.TXT -> TxtParser(context)
            BookFormat.MOBI, BookFormat.AZW, BookFormat.AZW3 -> KindleParser(context)
            BookFormat.CBZ -> CbzParser(context)
            BookFormat.MARKDOWN -> MarkdownParser(context)
            BookFormat.DOCX, BookFormat.DOC -> WordParser(context, format.name.lowercase())
            BookFormat.FB2 -> Fb2Parser(context)
        }
    }
}
