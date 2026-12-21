@file:Suppress("MagicNumber", "TooGenericExceptionCaught")

package app.shufang.reader.shufang.feature.markdowneditor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** SAF / content URI 读写与文件名校验（Markdown 文稿，纯 UTF-8 无损读写）。 */
internal object MarkdownDocumentIo {
    const val MAX_DOCUMENT_BYTES: Long = 4L * 1024L * 1024L

    fun read(context: Context, uri: Uri): Result<String> = runCatching {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Empty stream for $uri")
        stream.use { input ->
            val bytes = readBounded(input, MAX_DOCUMENT_BYTES)
                ?: throw IOException("Document exceeds $MAX_DOCUMENT_BYTES bytes")
            bytes.toString(Charsets.UTF_8)
        }
    }

    fun write(context: Context, uri: Uri, text: String): Boolean = runCatching {
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Empty output stream for $uri")
        stream.use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
            output.flush()
        }
        true
    }.getOrDefault(false)

    fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull()

    fun takePersistablePermissions(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
    }

    private fun readBounded(input: InputStream, limit: Long): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > limit) return null
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}
