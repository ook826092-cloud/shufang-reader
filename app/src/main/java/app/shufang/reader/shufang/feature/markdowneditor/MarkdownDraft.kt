@file:Suppress("MagicNumber", "ReturnCount")

package app.shufang.reader.shufang.feature.markdowneditor

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import org.json.JSONException
import org.json.JSONObject

/** 自动草稿：记录文稿键、当前文本、保存基线、选区、写入时间与（可选的）标题。 */
data class MarkdownDraft(
    val documentKey: String,
    val text: String,
    val savedText: String,
    val selectionStart: Int,
    val selectionEnd: Int,
    val updatedAtMillis: Long,
    val title: String = ""
)

/** 文件名规范化（纯逻辑，可单测）：去掉路径分隔符与控制字符并补齐 `.md` 后缀。 */
object MarkdownFileNames {
    private const val MAX_FILE_NAME_LENGTH = 120
    private const val MARKDOWN_SUFFIX = ".md"

    fun suggestedFileName(title: String): String {
        val base = title.trim()
            .replace('/', '-')
            .replace('\\', '-')
            .filter { !it.isISOControl() }
            .trim()
            .ifBlank { "untitled" }
        val withSuffix = if (base.endsWith(MARKDOWN_SUFFIX, ignoreCase = true)) base else base + MARKDOWN_SUFFIX
        return if (withSuffix.length <= MAX_FILE_NAME_LENGTH) {
            withSuffix
        } else {
            withSuffix.take(MAX_FILE_NAME_LENGTH - MARKDOWN_SUFFIX.length) + MARKDOWN_SUFFIX
        }
    }
}

/** 草稿 JSON 编解码（纯逻辑，损坏数据返回 null 而不抛异常）。 */
object MarkdownDraftCodec {
    private const val KEY_DOCUMENT = "documentKey"
    private const val KEY_TEXT = "text"
    private const val KEY_SAVED_TEXT = "savedText"
    private const val KEY_SELECTION_START = "selectionStart"
    private const val KEY_SELECTION_END = "selectionEnd"
    private const val KEY_UPDATED_AT = "updatedAtMillis"
    private const val KEY_TITLE = "title"

    fun encode(draft: MarkdownDraft): String = JSONObject()
        .put(KEY_DOCUMENT, draft.documentKey)
        .put(KEY_TEXT, draft.text)
        .put(KEY_SAVED_TEXT, draft.savedText)
        .put(KEY_SELECTION_START, draft.selectionStart)
        .put(KEY_SELECTION_END, draft.selectionEnd)
        .put(KEY_UPDATED_AT, draft.updatedAtMillis)
        .put(KEY_TITLE, draft.title)
        .toString()

    fun decode(raw: String): MarkdownDraft? {
        if (raw.isBlank()) return null
        return try {
            val obj = JSONObject(raw)
            val key = obj.optString(KEY_DOCUMENT)
            if (key.isEmpty() || !obj.has(KEY_TEXT)) return null
            MarkdownDraft(
                documentKey = key,
                text = obj.optString(KEY_TEXT),
                savedText = obj.optString(KEY_SAVED_TEXT),
                selectionStart = obj.optInt(KEY_SELECTION_START, 0),
                selectionEnd = obj.optInt(KEY_SELECTION_END, 0),
                updatedAtMillis = obj.optLong(KEY_UPDATED_AT, 0L),
                title = obj.optString(KEY_TITLE, "")
            )
        } catch (ignored: JSONException) {
            null
        }
    }
}

/** 草稿恢复策略（纯函数，可单测）。 */
object MarkdownDraftPolicy {
    /** 新建文稿的固定草稿键：重新打开编辑器即可找回上次未保存的新文稿草稿。 */
    const val NEW_DOCUMENT_DRAFT_KEY: String = "new_doc_draft"
    private const val URI_DRAFT_KEY_PREFIX: String = "uri:"

    /** 已保存文稿 / 本地 SAF 文稿按 URI 生成稳定草稿键；同一文档重开必命中同一份草稿。 */
    fun draftKeyForUri(uri: String): String = URI_DRAFT_KEY_PREFIX + uri

    /** 只有草稿确实含有与保存基线不同的内容、且与当前已加载内容不同，才提示恢复。 */
    fun shouldOfferRestore(draft: MarkdownDraft?, currentSavedText: String): Boolean =
        draft != null && draft.text.isNotEmpty() && draft.text != draft.savedText && draft.text != currentSavedText

    /** 仅在有未保存改动时自动写草稿；保存后应删除草稿文件。 */
    fun shouldAutoSave(text: String, savedText: String): Boolean = text != savedText
}

/**
 * 本地草稿文件仓库：`filesDir/md_editor_drafts/<sha256(documentKey)>.json`。
 * 写入采用「先写临时文件再替换」，避免进程被杀时留下半截 JSON。
 */
class MarkdownDraftStore(private val directory: File) {

    constructor(context: Context) : this(File(context.applicationContext.filesDir, DIRECTORY_NAME))

    fun fileFor(documentKey: String): File = File(directory, keyToken(documentKey) + FILE_SUFFIX)

    fun save(draft: MarkdownDraft): Boolean {
        if (!directory.isDirectory && !directory.mkdirs()) return false
        val target = fileFor(draft.documentKey)
        val temp = File(directory, target.name + TEMP_SUFFIX)
        return try {
            writeSynced(temp, MarkdownDraftCodec.encode(draft))
            replaceAtomically(temp, target)
        } catch (_: Exception) {
            false
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun writeSynced(file: File, text: String) {
        FileOutputStream(file).use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
    }

    /** 同目录原子替换目标文件；失败时旧草稿保持原样，绝不预先删除旧文件。 */
    private fun replaceAtomically(temp: File, target: File): Boolean {
        try {
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
            return true
        } catch (_: IOException) {
            // 文件系统不支持原子移动时回退到普通替换（仍不预先删除旧草稿）。
        }
        return runCatching {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }.isSuccess
    }

    fun load(documentKey: String): MarkdownDraft? {
        return runCatching {
            val file = fileFor(documentKey)
            if (!file.isFile) return null
            MarkdownDraftCodec.decode(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun delete(documentKey: String): Boolean {
        return runCatching {
            val file = fileFor(documentKey)
            !file.exists() || file.delete()
        }.getOrDefault(false)
    }

    companion object {
        private const val DIRECTORY_NAME = "md_editor_drafts"
        private const val FILE_SUFFIX = ".json"
        private const val TEMP_SUFFIX = ".tmp"
        private const val HEX_CHARS = "0123456789abcdef"

        /** 把任意文稿键（URI / 新文档 UUID）映射为安全的文件名（SHA-256 十六进制）。 */
        fun keyToken(documentKey: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(documentKey.toByteArray(Charsets.UTF_8))
            val output = StringBuilder(digest.size * 2)
            digest.forEach { byte ->
                val value = byte.toInt() and 0xFF
                output.append(HEX_CHARS[value ushr 4])
                output.append(HEX_CHARS[value and 0x0F])
            }
            return output.toString()
        }
    }
}
