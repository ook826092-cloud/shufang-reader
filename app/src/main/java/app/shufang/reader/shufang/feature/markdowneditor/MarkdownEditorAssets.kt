@file:Suppress("MagicNumber", "ReturnCount", "ComplexCondition", "TooGenericExceptionCaught", "CyclomaticComplexMethod")

package app.shufang.reader.shufang.feature.markdowneditor

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.UUID

/** 附件插入结果：相对路径（写入 Markdown 的链接目标）与用户看到的原始文件名。 */
internal data class MarkdownAttachedAsset(
    val relativePath: String,
    val displayName: String
)

/** 资源文件命名 / 去重 / 相对路径校验（纯逻辑，可 JVM 单测）。 */
internal object MarkdownAssetNames {
    const val ASSET_DIRECTORY_NAME: String = "md_editor_assets"

    private const val MAX_FILE_NAME_LENGTH = 96
    private const val MAX_RELATIVE_PATH_LENGTH = 160
    private const val MAX_EXTENSION_LENGTH = 12
    private const val MAX_LABEL_LENGTH = 120
    private const val MAX_DUPLICATE_INDEX = 9999
    private const val FALLBACK_BASE = "file"
    private const val FALLBACK_IMAGE_EXTENSION = "png"

    private val RESERVED_AND_CONTROL = Regex("[\\u0000-\\u001f\\u007f\\s:*?\"<>|]")
    private val LINE_BREAKS = Regex("[\\r\\n]+")
    private val imageExtensions = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "svg")

    /**
     * 清洗用户选中的文件名：只取最后一段文件名，去掉路径分隔符 / 控制字符 / 空白与保留字符，
     * 拒绝 `.` / `..`，限制长度；[preferImageExt] 为 true 时保证带图片扩展名（用于「插入图片」）。
     */
    fun sanitizeFileName(raw: String?, mimeType: String? = null, preferImageExt: Boolean = false): String {
        val baseName = raw.orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
            .trim('.')
        val cleaned = baseName
            .replace(RESERVED_AND_CONTROL, "-")
            .trim('-', '.')
            .takeIf { it.isNotEmpty() && it != "." && it != ".." }
            ?: FALLBACK_BASE
        val dot = cleaned.lastIndexOf('.')
        var stem = if (dot > 0) cleaned.substring(0, dot) else cleaned
        var extension = if (dot > 0) cleaned.substring(dot + 1).lowercase(Locale.ROOT) else ""
        if (!isSafeExtension(extension)) extension = ""
        if (preferImageExt && extension !in imageExtensions) {
            extension = imageExtensionForMimeType(mimeType)
                ?: if (extension.isEmpty()) FALLBACK_IMAGE_EXTENSION else extension
        }
        if (stem.length > MAX_FILE_NAME_LENGTH) stem = stem.take(MAX_FILE_NAME_LENGTH).trimEnd('-', '.')
        if (stem.isEmpty()) stem = FALLBACK_BASE
        return if (extension.isEmpty()) stem else "$stem.$extension"
    }

    fun imageExtensionForMimeType(mimeType: String?): String? =
        when (mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)) {
            "image/png" -> "png"
            "image/jpeg", "image/jpg" -> "jpg"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "image/bmp", "image/x-ms-bmp" -> "bmp"
            "image/svg+xml" -> "svg"
            else -> null
        }

    /** 防重名：`photo.png` 已存在时依次尝试 `photo-1.png`、`photo-2.png`…… */
    fun uniqueFileName(preferred: String, exists: (String) -> Boolean): String {
        if (!exists(preferred)) return preferred
        val dot = preferred.lastIndexOf('.')
        val stem = if (dot > 0) preferred.substring(0, dot) else preferred
        val extension = if (dot > 0) preferred.substring(dot) else ""
        for (index in 1..MAX_DUPLICATE_INDEX) {
            val candidate = "$stem-$index$extension"
            if (!exists(candidate)) return candidate
        }
        return "$stem-${UUID.randomUUID().toString().take(8)}$extension"
    }

    /** 校验写入 Markdown / 预览资源服务的相对路径（只允许单层安全图片文件名），拒绝路径穿越。 */
    fun normalizeRelativePath(raw: String?): String? {
        val decoded = raw?.substringBefore('#')?.substringBefore('?')?.trim().orEmpty()
        if (decoded.isEmpty() || decoded.length > MAX_RELATIVE_PATH_LENGTH) return null
        if (decoded.startsWith('/') || decoded.contains('/') || decoded.contains('\\') ||
            decoded.contains(':') || decoded.contains('\u0000') || decoded.startsWith('.')
        ) {
            return null
        }
        if (RESERVED_AND_CONTROL.containsMatchIn(decoded)) return null
        val dot = decoded.lastIndexOf('.')
        if (dot <= 0) return null
        val extension = decoded.substring(dot + 1).lowercase(Locale.ROOT)
        if (extension !in imageExtensions) return null
        return decoded
    }

    /** Markdown 链接文字转义：去掉换行并转义方括号。 */
    fun escapeLinkLabel(raw: String?): String {
        val cleaned = raw.orEmpty().replace(LINE_BREAKS, " ").trim()
        if (cleaned.isEmpty()) return FALLBACK_BASE
        return cleaned.replace("[", "\\[").replace("]", "\\]").take(MAX_LABEL_LENGTH)
    }

    private fun isSafeExtension(extension: String): Boolean =
        extension.length in 1..MAX_EXTENSION_LENGTH && extension.all { it.isLetterOrDigit() }
}

/**
 * 文稿附件资源仓库：`filesDir/md_editor_assets/<sha256(resourceKey)>/`。
 *
 * - 目录与文稿一一对应（`resourceKey` = `uri:<文档 URI>` 或新建草稿 `new_doc_draft`），
 *   模拟「文档旁的资源目录」；复制时清洗文件名、自动去重并校验规范路径，防路径穿越；
 * - 写入先落地 `.tmp` 再原子改名，复制不占用主线程（调用方负责切 IO）；
 * - 预览时相对路径直接作为 `assetBase` 下的文件请求，由图稿自有 PathHandler 提供服务。
 */
internal class MarkdownEditorAssetStore(private val rootDirectory: File) {

    constructor(context: Context) : this(
        File(context.applicationContext.filesDir, MarkdownAssetNames.ASSET_DIRECTORY_NAME)
    )

    fun directoryFor(resourceKey: String): File = File(rootDirectory, MarkdownDraftStore.keyToken(resourceKey))

    /** 把选中文稿外的本地文件复制到 `resourceKey` 对应的资源目录，返回相对路径与原始文件名。 */
    fun copyFromUri(
        context: Context,
        resourceKey: String,
        uri: Uri,
        rawDisplayName: String?,
        mimeType: String?,
        isImage: Boolean
    ): Result<MarkdownAttachedAsset> = runCatching {
        val directory = directoryFor(resourceKey)
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Unable to create asset directory")
        val directoryCanonical = directory.canonicalFile
        val originalName = rawDisplayName?.trim().orEmpty().ifEmpty {
            uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        }
        val preferred = MarkdownAssetNames.sanitizeFileName(originalName, mimeType, preferImageExt = isImage)
        val fileName = MarkdownAssetNames.uniqueFileName(preferred) { candidate ->
            File(directoryCanonical, candidate).exists()
        }
        val relativePath = MarkdownAssetNames.normalizeRelativePath(fileName) ?: fileName
        val target = File(directoryCanonical, relativePath).canonicalFile
        if (!target.toPath().startsWith(directoryCanonical.toPath())) throw IOException("Unsafe asset path")
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Empty stream for $uri")
        val temp = File(directoryCanonical, target.name + TEMP_PREFIX + UUID.randomUUID())
        try {
            input.use { source ->
                temp.outputStream().buffered().use { destination -> copyBounded(source, destination) }
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) throw IOException("Unable to store asset")
        } catch (error: Throwable) {
            temp.delete()
            target.delete()
            throw error
        }
        MarkdownAttachedAsset(relativePath = target.name, displayName = originalName.ifBlank { target.name })
    }

    /** 新建文稿首次保存到 SAF 后，把 `new_doc_draft` 资源目录迁移到 `uri:<文档 URI>` 对应目录。 */
    fun migrate(fromKey: String, toKey: String): Boolean {
        if (fromKey == toKey) return true
        return runCatching {
            val from = directoryFor(fromKey)
            val to = directoryFor(toKey)
            if (!from.isDirectory) return@runCatching true
            if (!to.isDirectory && !to.mkdirs()) return@runCatching false
            val toCanonical = to.canonicalFile
            from.listFiles().orEmpty().forEach { source ->
                if (!source.isFile || source.name.startsWith(TEMP_PREFIX) || source.name.contains(TEMP_PREFIX)) {
                    return@forEach
                }
                val dest = File(toCanonical, source.name).canonicalFile
                if (!dest.toPath().startsWith(toCanonical.toPath())) return@forEach
                source.copyTo(dest, overwrite = true)
            }
            from.deleteRecursively()
            true
        }.getOrDefault(false)
    }

    private fun copyBounded(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_ASSET_BYTES) throw IOException("Asset exceeds $MAX_ASSET_BYTES bytes")
            output.write(buffer, 0, count)
        }
        if (total <= 0L) throw IOException("Empty asset")
    }

    companion object {
        const val MAX_ASSET_BYTES: Long = 32L * 1024L * 1024L
        private const val TEMP_PREFIX = ".tmp-"

        /** 文稿身份键：已保存文稿按 URI 区分，新建草稿固定为 `new_doc_draft`。 */
        fun assetKeyFor(documentUri: Uri?): String =
            if (documentUri != null) MarkdownDraftPolicy.draftKeyForUri(documentUri.toString())
            else MarkdownDraftPolicy.NEW_DOCUMENT_DRAFT_KEY
    }
}
