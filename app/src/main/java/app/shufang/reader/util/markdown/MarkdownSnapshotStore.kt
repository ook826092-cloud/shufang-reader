package app.shufang.reader.util.markdown

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import app.shufang.reader.util.BookFileAccess
import app.shufang.reader.util.AuthorizedStorageManager
import app.shufang.reader.util.FileUtils
import app.shufang.reader.util.parser.BookNameMetadata
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Immutable, versioned snapshots survive cache eviction, permission loss and deferred updates. */
object MarkdownSnapshotStore {
    private const val MAX_DOCUMENT = 64L * 1024 * 1024
    private const val MAX_PACKAGE = 256L * 1024 * 1024
    private const val MAX_ENTRIES = 5002
    private val imageExtensions = setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "bmp")

    fun sourceLastModified(context: Context, source: String): Long =
        if (BookFileAccess.isContentUri(source)) AuthorizedStorageManager().queryLastModified(context, Uri.parse(source))
        else File(source).lastModified()
    private fun bookRoot(context: Context, bookId: String): File {
        require(bookId.matches(Regex("[A-Za-z0-9_-]+")))
        return File(FileUtils.getBooksDirectory(context), "markdown/$bookId").apply { mkdirs() }
    }

    fun create(context: Context, bookId: String, source: String, parentUri: String? = null, zipEntry: String? = null): File =
        createWithMetadata(context, bookId, source, parentUri, zipEntry = zipEntry).file

    internal data class CreatedSnapshot(val file: File, val metadata: BookNameMetadata)

    internal fun createWithMetadata(
        context: Context, bookId: String, source: String, parentUri: String?, isolated: Boolean = false,
        zipEntry: String? = null, fallbackAssetDirectory: File? = null
    ): CreatedSnapshot {
        val stage = File(bookRoot(context, bookId), "stage-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val markdown = File(stage, "document.md")
            val zipSource = isZipSource(context, source)
            var chosenZipEntry: String? = null
            val assets: JSONObject
            if (zipSource) {
                val extracted = extractZipSnapshot(context, source, stage, markdown, zipEntry)
                assets = extracted.first
                chosenZipEntry = extracted.second
            } else {
                assets = copyLocalMarkdownWithAssets(
                    context, source, parentUri, stage, markdown, fallbackAssetDirectory
                )
            }
            val raw = markdown.readText(Charsets.UTF_8)
            val parsed = app.shufang.reader.util.markdown.native.MarkdownNativeParser.inspect(raw)
            val hash = sha256(markdown)
            val displayName = BookFileAccess.displayName(context, source) ?: "document.md"
            val manifest = JSONObject().put("version", 1).put("sourceSha256", hash)
                .put("sourceSize", markdown.length()).put("sourceLastModified", sourceLastModified(context, source))
                .put("originalName", displayName)
                .put("title", parsed.title ?: displayName.substringBeforeLast('.').orEmpty())
                .put("author", parsed.author.orEmpty()).put("assets", assets)
                .put("zipSource", zipSource)
            if (zipSource) manifest.put("zipEntry", chosenZipEntry.orEmpty())
            File(stage, "manifest.json").writeText(manifest.toString())
            return CreatedSnapshot(commit(stage, bookRoot(context, bookId), isolated), BookNameMetadata(parsed.title, parsed.author))
        } catch (error: Throwable) { stage.deleteRecursively(); throw error }
    }

    /**
     * Copies a plain Markdown source plus sibling (or editor-asset fallback) local images into the
     * snapshot stage and returns the manifest `assets` map.
     */
    private fun copyLocalMarkdownWithAssets(
        context: Context,
        source: String,
        parentUri: String?,
        stage: File,
        markdown: File,
        fallbackAssetDirectory: File?
    ): JSONObject {
        BookFileAccess.openInputStream(context, source).use { input ->
            markdown.outputStream().use { copyBounded(input, it, MAX_DOCUMENT) }
        }
        val assets = JSONObject()
        val parsedForAssets =
            app.shufang.reader.util.markdown.native.MarkdownNativeParser.inspect(markdown.readText(Charsets.UTF_8))
        var total = markdown.length()
        parsedForAssets.images.forEach { src ->
            val relative = MarkdownRenderer.safeRelativePath(src) ?: return@forEach
            if (relative.substringAfterLast('.', "").lowercase() !in imageExtensions ||
                assets.length() >= MAX_ENTRIES - 2
            ) {
                return@forEach
            }
            val input = resolveAsset(context, source, parentUri, relative, fallbackAssetDirectory)
                ?: return@forEach
            val target = File(stage, "assets/$relative")
            target.parentFile?.mkdirs()
            // Missing images are non-fatal; resource-limit failures must not discard the document.
            val copied = runCatching { copyIntoFile(input, target, MAX_PACKAGE - total) }.isSuccess
            if (copied) {
                total += target.length()
                assets.put(relative, sha256(target))
            } else {
                target.delete()
            }
        }
        return assets
    }

    private fun copyIntoFile(input: InputStream, target: File, limit: Long) {
        input.use { stream ->
            target.outputStream().buffered().use { output -> copyBounded(stream, output, limit) }
        }
    }

    private fun isZipSource(context: Context, source: String): Boolean {
        val path = source.substringBefore('?').substringBefore('#')
        if (path.endsWith(".zip", ignoreCase = true)) return true
        val name = runCatching { BookFileAccess.displayName(context, source) }.getOrNull()
        return MarkdownZipPackage.isZipName(name)
    }

    /** Extracts the chosen Markdown entry and all sibling image resources into the snapshot stage. */
    private fun extractZipSnapshot(
        context: Context, source: String, stage: File, markdown: File, entryOverride: String?
    ): Pair<JSONObject, String> {
        val archiveCopy = File(stage, "archive-${UUID.randomUUID()}.tmp")
        val local = if (!BookFileAccess.isContentUri(source)) File(source) else null
        val zipFile = if (local != null && local.isFile) local else {
            BookFileAccess.openInputStream(context, source).use { input ->
                archiveCopy.outputStream().use { copyBounded(input, it, MAX_PACKAGE) }
            }
            archiveCopy
        }
        try {
            ZipFile(zipFile).use { zip ->
                val inspection = MarkdownZipPackage.inspect(zipFile)
                require(inspection.isMarkdownZip) { "ZIP 内没有 Markdown 文件" }
                val requested = entryOverride?.let { MarkdownEnginePolicy.normalizeSnapshotPath(it, requireImageExtension = false) }
                val entryName = requested ?: inspection.preferredEntry
                    ?: error("ZIP 内有多个 Markdown 文件，请选择主入口")
                val entry = zip.entries().asSequence().firstOrNull { candidate ->
                    !candidate.isDirectory &&
                        MarkdownEnginePolicy.normalizeSnapshotPath(candidate.name, requireImageExtension = false) == entryName
                } ?: error("ZIP 中找不到主入口：$entryName")
                zip.getInputStream(entry).use { input ->
                    markdown.outputStream().use { copyBounded(input, it, MAX_DOCUMENT) }
                }
                val chosenDir = entryName.substringBeforeLast('/', "")
                val assets = JSONObject()
                val assetsRoot = File(stage, "assets").canonicalFile
                var total = markdown.length()
                val names = mutableSetOf<String>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val candidate = entries.nextElement()
                    if (candidate.isDirectory) continue
                    val normalized = MarkdownEnginePolicy.normalizeSnapshotPath(candidate.name, requireImageExtension = false) ?: continue
                    if (normalized.substringAfterLast('.', "").lowercase() !in imageExtensions) continue
                    val relative = when {
                        chosenDir.isEmpty() -> normalized
                        normalized.startsWith("$chosenDir/") -> normalized.removePrefix("$chosenDir/")
                        else -> continue
                    }
                    if (!names.add(relative) || assets.length() >= MAX_ENTRIES - 2) continue
                    val target = File(assetsRoot, relative).canonicalFile
                    if (!target.toPath().startsWith(assetsRoot.toPath())) continue
                    target.parentFile?.mkdirs()
                    val copied = runCatching {
                        zip.getInputStream(candidate).use { input ->
                            target.outputStream().use { copyBounded(input, it, MAX_PACKAGE - total) }
                        }
                    }.isSuccess
                    if (copied) { total += target.length(); assets.put(relative, sha256(target)) } else target.delete()
                }
                return assets to entryName
            }
        } finally {
            if (zipFile == archiveCopy) archiveCopy.delete()
        }
    }

    private fun commit(stage: File, root: File, isolated: Boolean = false): File {
        val manifest = File(stage, "manifest.json").readText()
        val key = if (isolated) "webdav-${UUID.randomUUID()}" else sha256(manifest.toByteArray())
        val destination = File(root, key)
        if (destination.isDirectory) stage.deleteRecursively()
        else check(stage.renameTo(destination)) { "Unable to install Markdown snapshot" }
        return File(destination, "document.md")
    }

    fun manifest(document: File): JSONObject? = runCatching {
        JSONObject(File(document.parentFile, "manifest.json").readText())
    }.getOrNull()

    /** No provider timestamps are assumed reliable. Hash the MD on open off the UI thread. */
    fun sourceChanged(context: Context, document: File, source: String): Boolean {
        val metadata = manifest(document)
        val original = metadata?.optString("sourceSha256") ?: sha256(document)
        if (metadata?.optBoolean("zipSource") == true) {
            val entry = metadata.optString("zipEntry")
            // 读取失败（授权失效 / 条目缺失）时不能把 null 当作「已更新」；与普通文件源抛异常一致，
            // 由调用方静默跳过更新检查（复审 R-02）。
            val current = sha256ZipEntry(context, source, entry)
                ?: error("无法读取 ZIP 源文件以比对更新")
            return current != original
        }
        val isZip = isZipSource(context, source)
        if (isZip) return true
        return BookFileAccess.openInputStream(context, source).use { sha256(it, MAX_DOCUMENT) } != original
    }

    private fun sha256ZipEntry(context: Context, source: String, entryName: String): String? = runCatching {
        val normalizedTarget = MarkdownEnginePolicy.normalizeSnapshotPath(entryName, requireImageExtension = false)
            ?: return@runCatching null
        fun matches(rawName: String): Boolean =
            MarkdownEnginePolicy.normalizeSnapshotPath(rawName, requireImageExtension = false) == normalizedTarget
        if (!BookFileAccess.isContentUri(source) && File(source).isFile) {
            ZipFile(File(source)).use { zip ->
                val entry = zip.entries().asSequence().firstOrNull { !it.isDirectory && matches(it.name) }
                    ?: return@runCatching null
                zip.getInputStream(entry).use { sha256(it, MAX_DOCUMENT) }
            }
        } else {
            BookFileAccess.openInputStream(context, source).use { stream ->
                ZipInputStream(stream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && matches(entry.name)) return@runCatching sha256(zip, MAX_DOCUMENT)
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                    null
                }
            }
        }
    }.getOrNull()

    fun assets(document: File): Map<String, File> {
        val root = File(document.parentFile, "assets").canonicalFile
        val entries = manifest(document)?.optJSONObject("assets") ?: return emptyMap()
        return entries.keys().asSequence().mapNotNull { path ->
            val safe = MarkdownRenderer.safeRelativePath(path) ?: return@mapNotNull null
            val file = File(root, safe).canonicalFile
            if (file.toPath().startsWith(root.toPath()) && file.isFile &&
                safe.substringAfterLast('.', "").lowercase() in imageExtensions) safe to file else null
        }.toMap()
    }

    fun packageFile(document: File): File {
        require(document.isFile && manifest(document) != null) { "Markdown snapshot is missing" }
        val output = File(document.parentFile, "book.mdpack")
        if (output.isFile) return output
        val temporary = File(document.parentFile, "package-${UUID.randomUUID()}.tmp")
        try {
            ZipOutputStream(temporary.outputStream().buffered()).use { zip ->
                val files = listOf("manifest.json" to File(document.parentFile, "manifest.json"), "document.md" to document) +
                    assets(document).toSortedMap().map { (path, file) -> "assets/$path" to file }
                files.forEach { (path, file) ->
                    zip.putNextEntry(ZipEntry(path).apply { time = 0 })
                    file.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                }
            }
            check(temporary.renameTo(output) || output.isFile) { "Unable to write Markdown package" }
            return output
        } finally { temporary.delete() }
    }

    fun unpack(context: Context, bookId: String, archive: File, isolated: Boolean = false): File {
        val root = bookRoot(context, bookId)
        val stage = File(root, "stage-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            ZipFile(archive).use { zip ->
                var total = 0L
                val names = mutableSetOf<String>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    require(names.add(entry.name) && names.size <= MAX_ENTRIES) { "Duplicate or excessive Markdown package entries" }
                    val path = MarkdownRenderer.safeRelativePath(entry.name)
                    require(path == entry.name && (path == "document.md" || path == "manifest.json" || path.startsWith("assets/"))) { "Unsafe Markdown package path" }
                    if (entry.isDirectory) continue
                    val output = File(stage, path).canonicalFile
                    require(output.toPath().startsWith(stage.canonicalFile.toPath()))
                    output.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input -> output.outputStream().use {
                        val bound = if (path == "document.md") minOf(MAX_DOCUMENT, MAX_PACKAGE - total) else MAX_PACKAGE - total
                        total += copyBounded(input, it, bound)
                    } }
                }
            }
            val document = File(stage, "document.md")
            val metadata = manifest(document) ?: error("Markdown package manifest is missing")
            require(metadata.optInt("version") == 1 && metadata.optString("sourceSha256") == sha256(document)) { "Markdown package checksum mismatch" }
            val files = metadata.optJSONObject("assets") ?: JSONObject()
            require(assets(document).size == files.length()) { "Markdown package assets are missing" }
            val allowedFiles = files.keys().asSequence().map { "assets/$it" }.toSet() + setOf("document.md", "manifest.json")
            require(stage.walkTopDown().filter { it.isFile }.all {
                it.relativeTo(stage).invariantSeparatorsPath in allowedFiles
            }) { "Markdown package has undeclared resources" }
            assets(document).forEach { (path, file) -> require(sha256(file) == files.getString(path)) { "Markdown asset checksum mismatch" } }
            return commit(stage, root, isolated)
        } catch (error: Throwable) { stage.deleteRecursively(); throw error }
    }

    /** 编辑器复制到文稿资源目录（不位于 SAF 源旁）的本地图片兜底读取；仍做规范路径防穿越。 */
    private fun resolveFallbackAsset(directory: File?, path: String): InputStream? = runCatching {
        val root = directory?.canonicalFile ?: return@runCatching null
        if (!root.isDirectory) return@runCatching null
        val asset = File(root, path).canonicalFile
        if (!asset.toPath().startsWith(root.toPath()) || !asset.isFile) return@runCatching null
        asset.inputStream()
    }.getOrNull()

    private fun resolveAsset(
        context: Context,
        source: String,
        parentUri: String?,
        path: String,
        fallbackDirectory: File? = null
    ): InputStream? = resolvePrimaryAsset(context, source, parentUri, path)
        ?: resolveFallbackAsset(fallbackDirectory, path)

    private fun resolvePrimaryAsset(context: Context, source: String, parentUri: String?, path: String): InputStream? = runCatching {
        if (!BookFileAccess.isContentUri(source)) {
            val root = File(source).canonicalFile.parentFile ?: return@runCatching null
            val asset = File(root, path).canonicalFile
            if (!asset.toPath().startsWith(root.toPath()) || !asset.isFile) return@runCatching null
            return@runCatching asset.inputStream()
        }
        val parent = parentUri?.let(Uri::parse) ?: return@runCatching null
        var current = parent
        for (part in path.split('/')) {
            val id = DocumentsContract.getDocumentId(current)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(parent, id)
            val childId = context.contentResolver.query(children,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null)?.use { cursor ->
                var found: String? = null
                while (cursor.moveToNext()) if (cursor.getString(1) == part) { found = cursor.getString(0); break }
                found
            } ?: return@runCatching null
            current = DocumentsContract.buildDocumentUriUsingTree(parent, childId)
        }
        context.contentResolver.openInputStream(current)
    }.getOrNull()

    fun sha256(file: File): String = file.inputStream().use { sha256(it, MAX_PACKAGE) }
    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private fun sha256(input: InputStream, limit: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) { val count = input.read(buffer); if (count < 0) break; total += count
            require(total <= limit) { "Markdown file exceeds size limit" }; digest.update(buffer, 0, count) }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
    private fun copyBounded(input: InputStream, output: OutputStream, limit: Long): Long {
        var total = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) { val count = input.read(buffer); if (count < 0) break; total += count
            require(total <= limit) { "Markdown package exceeds size limit" }; output.write(buffer, 0, count) }
        return total
    }
}
