@file:Suppress("MagicNumber", "TooGenericExceptionCaught", "ReturnCount", "SwallowedException", "LoopWithTooManyJumpStatements")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): SAF 选中文件 → 缓存临时文件 → 分流器（Android 侧 IO）。

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.shufang.reader.R
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

internal const val MAX_PICKED_FILE_BYTES: Long = 384L * 1024L * 1024L

/** 导入结果的用户可见文案（PWA / 图文包成功提示与各类拒绝原因）。 */
fun packageImportMessage(context: Context, result: PackageImportResult): String = when (result) {
    is PackageImportResult.PwaInstalled -> context.getString(R.string.pwa_home_imported_pwa, result.pwa.name)
    is PackageImportResult.MarkdownPackInstalled ->
        context.getString(R.string.pwa_home_imported_mdpack, result.pack.name)
    is PackageImportResult.Rejected -> packageImportError(context, result.error)
}

/** 拒绝原因的纯简中文案（分流器 / 书架主导入共用）。 */
fun packageImportError(context: Context, error: PwaInstallError): String = when (error) {
    PwaInstallError.UNSAFE_ENTRY -> context.getString(R.string.pwa_home_import_unsafe)
    PwaInstallError.TOO_LARGE, PwaInstallError.TOO_MANY_FILES -> context.getString(R.string.pwa_home_import_too_large)
    PwaInstallError.NO_ENTRY_PAGE -> context.getString(R.string.pwa_home_import_no_entry)
    PwaInstallError.UNSUPPORTED_FILE -> context.getString(R.string.pwa_home_import_unsupported)
    PwaInstallError.NO_RECOGNIZED_CONTENT -> context.getString(R.string.pwa_home_import_empty)
    else -> context.getString(R.string.pwa_home_import_failed)
}

internal fun importPickedDocument(context: Context, uri: Uri, router: PackageImportRouter): PackageImportResult {
    val displayName = queryDisplayName(context, uri)
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "import"
    val temp = runCatching { File(context.cacheDir, "pwa-import-${UUID.randomUUID()}.tmp") }.getOrNull()
        ?: return PackageImportResult.Rejected(PwaInstallError.IO_ERROR)
    return try {
        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { output -> copyPicked(input, output, MAX_PICKED_FILE_BYTES) }
        } ?: return PackageImportResult.Rejected(PwaInstallError.ARCHIVE_INVALID)
        if (!copied) return PackageImportResult.Rejected(PwaInstallError.TOO_LARGE)
        router.importFile(temp, displayName)
    } catch (error: Exception) {
        PackageImportResult.Rejected(PwaInstallError.IO_ERROR)
    } finally {
        runCatching { temp.delete() }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0)?.trim()?.takeIf { it.isNotEmpty() } else null
    }
}.getOrNull()

private fun copyPicked(input: InputStream, output: OutputStream, limit: Long): Boolean {
    val buffer = ByteArray(32 * 1024)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        if (read == 0) continue
        total += read
        if (total > limit) return false
        output.write(buffer, 0, read)
    }
    output.flush()
    return true
}
