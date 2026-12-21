@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M3 第一枪 —— 书籍详情页后台统计扫描器。
// 复用现有 EpubPackageReader / Fb2Converter / MobiFile / WordEpubCache / CbzArchiveOpener / PdfBox，
// 不新增数据库列：异步计算「总字数、章节（页）数」并从书内读取「出版社、简介」，内存 LRU 缓存，失败静默降级。

import android.content.Context
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.util.BookFileAccess
import app.shufang.reader.util.epub.EpubPackage
import app.shufang.reader.util.epub.EpubPackageReader
import app.shufang.reader.util.epub.MobiFile
import app.shufang.reader.util.epub.MobiText
import app.shufang.reader.util.kindle.KindleEpubCache
import app.shufang.reader.util.kindle.KindleProbe
import app.shufang.reader.util.parser.CbzArchiveOpener
import app.shufang.reader.util.parser.Fb2Converter
import app.shufang.reader.util.word.WordEpubCache
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.NumberFormat
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.parser.Parser

data class BookDetailsStats(
    val wordCount: Int? = null,
    val chapterCount: Int? = null,
    val publisher: String? = null,
    val description: String? = null,
    val approximateWords: Boolean = false
)

internal const val DEFAULT_CHARS_PER_MINUTE = 400

internal fun countWords(text: CharSequence): Int {
    var count = 0
    var inWord = false
    var index = 0
    while (index < text.length) {
        val codePoint = Character.codePointAt(text, index)
        index += Character.charCount(codePoint)
        if (isCjkCodePoint(codePoint)) {
            count += 1
            inWord = false
        } else if (Character.isLetterOrDigit(codePoint)) {
            if (!inWord) {
                count += 1
                inWord = true
            }
        } else {
            inWord = false
        }
    }
    return count
}

private fun isCjkCodePoint(codePoint: Int): Boolean =
    codePoint in 0x3040..0x30FF ||
        codePoint in 0x3400..0x4DBF ||
        codePoint in 0x4E00..0x9FFF ||
        codePoint in 0xF900..0xFAFF ||
        codePoint in 0x20000..0x2A6DF ||
        codePoint in 0x2A700..0x2EBEF ||
        codePoint in 0x30000..0x3134F

internal fun estimateRemainingReadingMinutes(
    totalWords: Int,
    progress: Float,
    charsPerMinute: Int = DEFAULT_CHARS_PER_MINUTE
): Int {
    if (totalWords <= 0 || charsPerMinute <= 0) return 0
    val clamped = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
    val remainingWords = totalWords.toDouble() * (1.0 - clamped)
    return ceil(remainingWords / charsPerMinute.toDouble()).toInt().coerceAtLeast(0)
}

internal fun displayBookFormat(format: BookFormat): String =
    if (format == BookFormat.MARKDOWN) "MD" else format.name

internal fun formatWordCount(wordCount: Int, locale: Locale = Locale.getDefault()): String =
    NumberFormat.getIntegerInstance(locale).format(wordCount.coerceAtLeast(0))

internal object BookDetailsStatsScanner {
    private const val MAX_TEXT_BYTES = 16 * 1024 * 1024
    private const val MAX_EPUB_DOC_BYTES = 4L * 1024L * 1024L
    private const val MAX_EPUB_TOTAL_BYTES = 48L * 1024L * 1024L
    private const val MAX_EPUB_DOCUMENTS = 800
    private const val MAX_OPF_BYTES = 2L * 1024L * 1024L
    private const val MAX_PDF_TEXT_PAGES = 200
    private const val MAX_CACHE_ENTRIES = 24
    private val txtChapterPattern = Regex(
        """(?m)^[\s\u3000]*(?:第[0-9一二三四五六七八九十百千万零〇两兩]+[章节節回卷部篇]|(?:chapter|part)\s+[0-9ivxlcdm]+)""",
        RegexOption.IGNORE_CASE
    )
    private val markdownHeadingPattern = Regex("""(?m)^#{1,3}\s+\S""")

    private val cache = object : LinkedHashMap<String, BookDetailsStats>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BookDetailsStats>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    suspend fun scan(context: Context, book: Book): BookDetailsStats? {
        if (book.isCloudOnly || book.isMissing || book.filePath.isBlank()) return null
        val key = "${book.id}|${book.filePath}|${book.format.name}|${book.remoteFileName.orEmpty()}"
        return synchronized(cache) { cache[key] } ?: scanUncached(context, book, key)
    }

    private suspend fun scanUncached(context: Context, book: Book, key: String): BookDetailsStats? {
        val result = withContext(Dispatchers.IO) {
            try {
                when (book.format) {
                    BookFormat.EPUB -> BookFileAccess.openSeekable(context, book.filePath).use { scanEpub(it.path) }
                    BookFormat.MARKDOWN, BookFormat.TXT ->
                        scanPlainText(context, book.filePath, markdown = book.format == BookFormat.MARKDOWN)
                    BookFormat.FB2 -> scanFb2(context, book.filePath)
                    BookFormat.DOCX, BookFormat.DOC ->
                        WordEpubCache.acquire(context, book.filePath, book.format.name.lowercase()).use {
                            scanEpub(it.file.absolutePath)
                        }
                    BookFormat.MOBI, BookFormat.AZW, BookFormat.AZW3 -> scanKindle(context, book.filePath)
                    BookFormat.PDF -> scanPdf(context, book.filePath)
                    BookFormat.CBZ -> scanCbz(context, book.filePath)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        }
        if (result != null) {
            synchronized(cache) { cache[key] = result }
        }
        return result
    }

    private fun scanEpub(path: String): BookDetailsStats {
        val pkg = EpubPackageReader.read(path)
        return ZipFile(path).use { zip ->
            val entries = zip.entries().asSequence().associateBy { it.name.lowercase() }
            val (publisher, description) = readEpubPublisherAndDescription(zip, entries, pkg.opfPath)
            val words = countEpubWords(zip, entries, pkg)
            val navigationCount = pkg.navigation.size
            val chapterCount = when {
                navigationCount > 0 -> navigationCount
                pkg.spine.any { it.linear } -> pkg.spine.count { it.linear }
                else -> pkg.spine.size
            }
            BookDetailsStats(
                wordCount = words.takeIf { it > 0 },
                chapterCount = chapterCount.takeIf { it > 0 },
                publisher = publisher,
                description = description
            )
        }
    }

    private fun readEpubPublisherAndDescription(
        zip: ZipFile,
        entries: Map<String, ZipEntry>,
        opfPath: String
    ): Pair<String?, String?> {
        val opfEntry = zip.getEntry(opfPath) ?: entries[opfPath.lowercase()]
        val opfSize = opfEntry?.size ?: 0L
        if (opfEntry == null || opfSize !in 1L..MAX_OPF_BYTES) return null to null
        val xml = zip.getInputStream(opfEntry).use { it.readBytes() }.toString(Charsets.UTF_8)
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        val publisher = readOpfField(doc, "dc:publisher", "publisher")
        return publisher to readOpfField(doc, "dc:description", "description")
    }

    private fun countEpubWords(zip: ZipFile, entries: Map<String, ZipEntry>, pkg: EpubPackage): Int {
        val spinePaths = pkg.spine.filter { it.linear }.ifEmpty { pkg.spine }
            .map { it.manifestItem.fullPath }
            .distinct()
            .take(MAX_EPUB_DOCUMENTS)
        var totalBytes = 0L
        var words = 0
        for (spinePath in spinePaths) {
            val entry = zip.getEntry(spinePath) ?: entries[spinePath.lowercase()]
            val entrySize = entry?.size ?: 0L
            val fits = totalBytes + entrySize <= MAX_EPUB_TOTAL_BYTES
            if (entry != null && entrySize in 1L..MAX_EPUB_DOC_BYTES && fits) {
                totalBytes += entrySize
                words += countEpubEntryWords(zip, entry)
            }
        }
        return words
    }

    private fun countEpubEntryWords(zip: ZipFile, entry: ZipEntry): Int {
        val bytes = zip.getInputStream(entry).use { it.readBytes() }
        val doc = ByteArrayInputStream(bytes).use { input -> Jsoup.parse(input, null, "") }
        doc.select("script, style, svg").remove()
        return countWords(doc.body().text())
    }

    private fun readOpfField(doc: org.jsoup.nodes.Document, vararg names: String): String? {
        val element = doc.allElements.firstOrNull { el ->
            names.any { el.tagName().equals(it, ignoreCase = true) }
        }
        val raw = element?.text()?.trim().orEmpty()
        val plain = if (raw.contains('<')) Jsoup.parse(raw).text().trim() else raw
        return plain.takeIf { it.isNotEmpty() }
    }

    private fun scanPlainText(context: Context, location: String, markdown: Boolean): BookDetailsStats {
        val limited = readLimitedText(context, location, MAX_TEXT_BYTES) ?: return BookDetailsStats()
        val words = countWords(limited.text)
        val chapters = if (markdown) countMarkdownChapters(limited.text) else countTxtChapters(limited.text)
        return BookDetailsStats(
            wordCount = words.takeIf { it > 0 },
            chapterCount = (chapters.takeIf { it > 0 } ?: 1).takeIf { limited.text.isNotBlank() },
            approximateWords = limited.truncated || markdown
        )
    }

    private fun countTxtChapters(text: String): Int = txtChapterPattern.findAll(text).count()

    private fun countMarkdownChapters(text: String): Int = markdownHeadingPattern.findAll(text).count()

    private fun scanFb2(context: Context, location: String): BookDetailsStats =
        BookFileAccess.openInputStream(context, location).use { input ->
            val fb2 = Fb2Converter.parse(input)
            val doc = Jsoup.parse(fb2.bodyHtml)
            val text = doc.body().text()
            BookDetailsStats(
                wordCount = countWords(text).takeIf { it > 0 },
                chapterCount = fb2.toc.size.takeIf { it > 0 }
            )
        }

    private fun scanKindle(context: Context, location: String): BookDetailsStats =
        BookFileAccess.openSeekable(context, location).use { source ->
            val probe = KindleProbe.read(File(source.path))
            if (probe.needsReconstruction) {
                KindleEpubCache.acquire(context, source.path).use { lease -> scanEpub(lease.file.absolutePath) }
            } else {
                readMobiStats(source.path)
            }
        }

    private fun readMobiStats(path: String): BookDetailsStats =
        MobiFile.open(path).use { mobi ->
            val header = mobi.header
            val bytes = mobi.decompressedText()
            val charset = MobiText.resolveCharset(
                bytes.copyOfRange(0, minOf(bytes.size, 4096)),
                header.textEncoding
            )
            val doc = Jsoup.parse(String(bytes, charset))
            doc.select("script, style").remove()
            val text = doc.body().text()
            BookDetailsStats(
                wordCount = countWords(text).takeIf { it > 0 },
                chapterCount = countTxtChapters(text).takeIf { it > 0 },
                approximateWords = true
            )
        }

    private fun scanPdf(context: Context, location: String): BookDetailsStats =
        BookFileAccess.openSeekable(context, location).use { source ->
            readPdfStats(File(source.path), context.cacheDir)
        }

    private fun readPdfStats(file: File, cacheDir: File): BookDetailsStats {
        val memory = MemoryUsageSetting.setupMixed(32L * 1024 * 1024).apply { tempDir = cacheDir }
        return PDDocument.load(file, memory).use { document ->
            val pages = document.numberOfPages
            val limit = pages.coerceAtMost(MAX_PDF_TEXT_PAGES)
            val text = runCatching { pdfText(document, limit) }.getOrNull()
            val words = text?.let(::countWords)?.takeIf { it > 0 }
            BookDetailsStats(
                wordCount = words,
                chapterCount = pages.takeIf { it > 0 },
                approximateWords = words != null && pages > MAX_PDF_TEXT_PAGES
            )
        }
    }

    private fun pdfText(document: PDDocument, limit: Int): String {
        if (limit <= 0) return ""
        val stripper = PDFTextStripper().apply {
            sortByPosition = true
            startPage = 1
            endPage = limit
        }
        return stripper.getText(document)
    }

    private fun scanCbz(context: Context, location: String): BookDetailsStats =
        CbzArchiveOpener.open(context, location).use { archive ->
            val info = archive.comicInfo
            BookDetailsStats(
                chapterCount = archive.index.pages.size.takeIf { it > 0 },
                description = info?.summary?.trim()?.takeIf { it.isNotEmpty() }
            )
        }

    private data class LimitedText(val text: String, val truncated: Boolean)

    private fun readLimitedText(context: Context, location: String, maxBytes: Int): LimitedText? = runCatching {
        BookFileAccess.openInputStream(context, location).use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0
            while (total < maxBytes) {
                val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
                if (read < 0) break
                output.write(buffer, 0, read)
                total += read
            }
            var truncated = total >= maxBytes
            if (truncated) {
                truncated = runCatching { input.read() >= 0 }.getOrDefault(false)
            }
            LimitedText(decodeTextBytes(output.toByteArray()), truncated)
        }
    }.getOrNull()

    private fun decodeTextBytes(bytes: ByteArray): String = when {
        bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
            String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
            String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
            String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        else -> try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            runCatching { String(bytes, Charset.forName("GB18030")) }.getOrElse { String(bytes, Charsets.UTF_8) }
        }
    }
}
