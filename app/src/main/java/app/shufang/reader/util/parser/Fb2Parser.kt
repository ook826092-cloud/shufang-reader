package app.shufang.reader.util.parser

import android.content.Context
import app.shufang.reader.util.BookFileAccess
import app.shufang.reader.util.epub.BookRenderSource
import app.shufang.reader.util.epub.BookSearchSource
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile

/**
 * FB2 (FictionBook 2) parser: converts the XML to a cached EPUB 3 publication and reuses the
 * existing EPUB reader engine (chapters, TOC, images, links, search and book layout).
 */
class Fb2Parser(
    private val context: Context,
    internal val epubParser: EpubParser = EpubParser(context)
) : BookParser by epubParser, BookRenderSource by epubParser, BookSearchSource by epubParser {
    override fun parse(filePath: String): BookContent {
        close()
        val publication = Fb2EpubCache.acquire(context, filePath)
        return epubParser.parse(publication.absolutePath)
    }

    override fun extractCoverPath(filePath: String): String? = runCatching {
        val publication = Fb2EpubCache.acquire(context, filePath)
        epubParser.extractCoverPath(publication.absolutePath)
    }.getOrNull()

    override fun close() {
        epubParser.close()
    }
}

internal object Fb2EpubCache {
    private const val DIRECTORY = "fb2_epubs"
    private const val VERSION = "v1"
    private const val MAX_SOURCE_BYTES = 64L * 1024 * 1024
    private const val MAX_CACHED_BOOKS = 4

    @Synchronized
    fun acquire(context: Context, location: String): File {
        val root = File(context.cacheDir, DIRECTORY).apply { mkdirs() }
        val stage = File(root, ".stage-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val source = File(stage, "source.fb2")
            val digest = MessageDigest.getInstance("SHA-256")
            val total = BookFileAccess.openInputStream(context, location).use { input ->
                DigestOutputStream(source.outputStream().buffered(), digest).use { output ->
                    copyBounded(input, output, MAX_SOURCE_BYTES)
                }
            }
            require(total > 0L) { "FB2 文件为空" }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            val target = File(root, "$hash-$VERSION.epub")
            if (!isReadable(target)) {
                val book = Fb2Converter.parse(source)
                val temp = File(stage, "publication.epub")
                Fb2EpubWriter.write(book, hash, temp)
                require(temp.isFile && temp.length() > 0L) { "FB2 转换失败" }
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            trim(root)
            return target
        } finally {
            stage.deleteRecursively()
        }
    }

    private fun isReadable(file: File): Boolean = file.isFile && file.length() > 0L && runCatching {
        ZipFile(file).use { zip -> zip.getEntry("OEBPS/content.opf") != null }
    }.getOrDefault(false)

    private fun trim(root: File) {
        root.listFiles { file -> file.extension == "epub" }
            ?.sortedByDescending { it.lastModified() }
            ?.forEachIndexed { index, file -> if (index >= MAX_CACHED_BOOKS) file.delete() }
    }

    private fun copyBounded(input: InputStream, output: OutputStream, limit: Long): Long {
        var total = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= limit) { "FB2 文件超过大小上限" }
            output.write(buffer, 0, count)
        }
        return total
    }
}
