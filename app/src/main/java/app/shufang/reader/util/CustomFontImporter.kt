@file:Suppress("MagicNumber")

package app.shufang.reader.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import app.shufang.reader.R
import app.shufang.reader.domain.model.CustomFontPreset
import java.io.File
import java.util.UUID

private const val MAX_FONT_NAME_CODE_POINTS = 12

/**
 * 本地字体文件（.ttf / .otf）的唯一导入实现：把用户通过系统文件选择器选中的字体复制到
 * `filesDir/fonts/custom_<id>.<ext>`，并返回新的 [CustomFontPreset]。
 *
 * 阅读器的字体面板与设置「全局字体」共用这条路径与同一份 DataStore `custom_fonts` 字体池，
 * 不再各自复制一份读写逻辑。
 */
object CustomFontImporter {

    /** 读取文件选择器返回的显示名（去掉扩展名并截断到 12 个码点）。 */
    fun displayNameFromUri(context: Context, uri: Uri): String {
        val rawName = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
        val withoutExtension = rawName?.substringBeforeLast('.', rawName)?.trim().orEmpty()
        val source = withoutExtension.ifBlank { context.getString(R.string.font_import_default_name) }
        return source.takeCodePoints(MAX_FONT_NAME_CODE_POINTS)
    }

    /** 把 [uri] 指向的字体写入内部存储；格式不合法或写入失败时返回 null。必须在 IO 线程调用。 */
    fun importFromUri(context: Context, uri: Uri, displayName: String = ""): CustomFontPreset? = try {
        val safeName = displayName.trim().takeCodePoints(MAX_FONT_NAME_CODE_POINTS)
        val id = UUID.randomUUID().toString().replace("-", "").take(MAX_FONT_NAME_CODE_POINTS)
        val fontDir = File(context.filesDir, "fonts").apply { mkdirs() }
        copyFontFile(context, uri, id, fontDir)?.let { destination ->
            if (destination.exists() && destination.length() > 0L) {
                CustomFontPreset(id = id, path = destination.absolutePath, name = safeName)
            } else null
        }
    } catch (_: Exception) {
        null
    }

    private fun copyFontFile(context: Context, uri: Uri, id: String, fontDir: File): File? {
        val temporary = File(fontDir, "custom_$id.tmp")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temporary.outputStream().use { output -> input.copyTo(output) }
            } != null
        }.getOrDefault(false)
        val destination = if (copied) {
            ReaderFontFileFormat.detect(temporary)?.let { format ->
                File(fontDir, "custom_$id.${format.extension}").takeIf { temporary.renameTo(it) }
            }
        } else null
        temporary.delete()
        return destination
    }

    private fun String.takeCodePoints(max: Int): String {
        val count = codePointCount(0, length)
        return substring(0, offsetByCodePoints(0, count.coerceAtMost(max)))
    }
}

/**
 * 全局自定义字体的轻量同步索引：主题层在首帧前需要同步知道当前选中的自定义字体文件路径，
 * 不能等 DataStore 协程。选中/删除字体时写入标记；若标记缺失（例如从备份恢复），
 * 回退为按自定义 ID 在 `filesDir/fonts/custom_<id>.*` 中查找。
 */
object GlobalFontMarker {
    private const val PREFS_NAME = "shufang_global_font"
    private const val KEY_ID = "selected_custom_font_id"
    private const val KEY_PATH = "selected_custom_font_path"

    fun update(context: Context, mode: String, path: String?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit {
            if (mode.startsWith("custom:") && !path.isNullOrBlank()) {
                putString(KEY_ID, mode.removePrefix("custom:"))
                putString(KEY_PATH, path)
            } else {
                remove(KEY_ID)
                remove(KEY_PATH)
            }
        }
    }

    fun pathFor(context: Context, mode: String): String? {
        val id = mode.takeIf { it.startsWith("custom:") }
            ?.removePrefix("custom:")
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedPath = prefs.getString(KEY_PATH, null)
        val markerPath = savedPath?.takeIf { prefs.getString(KEY_ID, null) == id && File(it).isFile }
        return markerPath ?: File(appContext.filesDir, "fonts").listFiles()
            ?.firstOrNull { file -> file.isFile && file.name.startsWith("custom_$id.") }
            ?.absolutePath
    }
}
