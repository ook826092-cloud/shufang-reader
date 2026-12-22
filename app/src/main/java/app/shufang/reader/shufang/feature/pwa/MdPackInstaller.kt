@file:Suppress(
    "MagicNumber", "ReturnCount", "TooGenericExceptionCaught", "TooManyFunctions",
    "LongMethod", "CyclomaticComplexMethod", "NestedBlockDepth",
    "SwallowedException", "LoopWithTooManyJumpStatements"
)

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): Markdown 图文包安装 / 列表 / 删除 / 预览快照（filesDir/md_packs/<id>/，纯 JVM 可测）。

import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlinx.collections.immutable.toImmutableList
import org.json.JSONArray
import org.json.JSONObject

class MdPackInstaller(
    private val rootDir: File,
    private val limits: ZipSafetyLimits = ZipSafetyLimits(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val idFactory: () -> String = { PwaPackageInstaller.newId("md-") }
) {
    companion object {
        private const val INDEX_FILE = ".index.json"
        private const val MAX_PREVIEW_MD_BYTES = 16L * 1024L * 1024L
        private const val VIEW_DIR_NAME = ".view"
    }

    private val indexFile: File get() = File(rootDir, INDEX_FILE)

    @Synchronized
    fun installZip(zipFile: File, sourceName: String): MdPackInstallResult {
        val inspection = ZipPackageInspector.inspect(zipFile, limits)
        if (inspection.error != null) return MdPackInstallResult.Failure(inspection.error, inspection.detail)
        if (inspection.kind != PwaZipKind.MARKDOWN_PACK) {
            return MdPackInstallResult.Failure(PwaInstallError.NO_RECOGNIZED_CONTENT)
        }
        return installZipWithInspection(zipFile, sourceName, inspection)
    }

    @Synchronized
    internal fun installZipWithInspection(
        zipFile: File,
        sourceName: String,
        inspection: ZipInspection
    ): MdPackInstallResult {
        if (inspection.error != null) return MdPackInstallResult.Failure(inspection.error, inspection.detail)
        if (inspection.kind != PwaZipKind.MARKDOWN_PACK) {
            return MdPackInstallResult.Failure(PwaInstallError.NO_RECOGNIZED_CONTENT)
        }
        val visibleMd = inspection.members.filter {
            PwaPathPolicy.isMarkdownFile(it.path) && !PwaPathPolicy.isHiddenPath(it.path)
        }
        if (visibleMd.isEmpty()) return MdPackInstallResult.Failure(PwaInstallError.NO_RECOGNIZED_CONTENT)
        val entries = visibleMd.map { member ->
            MdPackEntry(
                relativePath = member.path,
                title = member.path.substringAfterLast('/').substringBeforeLast('.').ifEmpty { member.path }
            )
        }.sortedWith(
            compareBy<MdPackEntry>(
                { if (it.relativePath.substringAfterLast('/').equals("index.md", ignoreCase = true)) 0 else 1 },
                { it.relativePath.count { ch -> ch == '/' } },
                { it.relativePath.length },
                { it.relativePath }
            )
        )
        val displaySource = sourceName.trim().ifEmpty { "notes.zip" }
        val packName = displaySource.substringBeforeLast('.').trim().ifEmpty { "Markdown 图文包" }
        val id = idFactory().takeIf { PwaPackageInstaller.isValidId(it) } ?: PwaPackageInstaller.newId("md-")
        if (!rootDir.isDirectory && !rootDir.mkdirs() && !rootDir.isDirectory) {
            return MdPackInstallResult.Failure(PwaInstallError.IO_ERROR)
        }
        val finalDir = File(rootDir, id)
        if (finalDir.exists()) return MdPackInstallResult.Failure(PwaInstallError.IO_ERROR, "id exists")
        val staging = SafeZip.newStagingDir(rootDir)
        val extractError = SafeZip.extract(zipFile, staging, inspection, limits)
        if (extractError != null) {
            staging.deleteRecursively()
            return MdPackInstallResult.Failure(extractError)
        }
        val actualBytes = staging.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val actualFiles = inspection.members.size
        if (!staging.renameTo(finalDir)) {
            staging.deleteRecursively()
            return MdPackInstallResult.Failure(PwaInstallError.IO_ERROR)
        }
        val pack = InstalledMdPack(
            id = id,
            name = packName,
            createdAt = clock(),
            markdownFiles = entries.toImmutableList(),
            fileCount = actualFiles,
            sizeBytes = actualBytes,
            sourceName = displaySource
        )
        if (!upsert(pack)) {
            finalDir.deleteRecursively()
            return MdPackInstallResult.Failure(PwaInstallError.IO_ERROR)
        }
        return MdPackInstallResult.Success(pack)
    }

    @Synchronized
    fun listInstalled(): List<InstalledMdPack> = readIndex().sortedWith(
        compareByDescending<InstalledMdPack> { it.createdAt }.thenBy { it.name.lowercase(Locale.ROOT) }
    )

    @Synchronized
    fun find(id: String): InstalledMdPack? {
        if (!PwaPackageInstaller.isValidId(id)) return null
        return readIndex().firstOrNull { it.id == id }
    }

    fun contentDir(id: String): File? {
        if (!PwaPackageInstaller.isValidId(id)) return null
        val root = runCatching { rootDir.canonicalFile }.getOrNull() ?: return null
        val dir = runCatching { File(root, id).canonicalFile }.getOrNull() ?: return null
        if (!dir.toPath().startsWith(root.toPath()) || !dir.isDirectory) return null
        return dir
    }

    @Synchronized
    fun delete(id: String): Boolean {
        if (!PwaPackageInstaller.isValidId(id)) return false
        val dir = File(rootDir, id)
        val removedDir = dir.exists() && runCatching { dir.deleteRecursively() }.getOrDefault(false)
        val current = readIndex()
        val remaining = current.filterNot { it.id == id }
        val removedIndex = remaining.size != current.size
        if (removedIndex && !writeIndex(remaining)) return removedDir
        return removedDir || removedIndex
    }

    /** 解压目录里的原始 `.md` 文件（供 MarkdownEditorLauncher 经 FileProvider 打开）。 */
    fun originalFile(packId: String, mdRelativePath: String): File? {
        val pack = find(packId) ?: return null
        val mdPath = PwaPathPolicy.normalizeRelativePath(mdRelativePath, decodePercent = false) ?: return null
        if (pack.markdownFiles.none { it.relativePath == mdPath }) return null
        val packRoot = contentDir(packId)?.let { runCatching { it.canonicalFile }.getOrNull() } ?: return null
        val file = runCatching { File(packRoot, mdPath).canonicalFile }.getOrNull() ?: return null
        if (!file.toPath().startsWith(packRoot.toPath()) || !file.isFile) return null
        return file
    }

    /**
     * 为既有 `MarkdownEngineReader` 生成只读预览快照：
     * `.view/<hash>/document.md`（重写图片路径后的正文）+ `.view/<hash>/assets/`（按包根相对路径保留全部图片）。
     */
    fun preparePreview(packId: String, mdRelativePath: String): MdPackPreview? {
        val pack = find(packId) ?: return null
        val mdPath = PwaPathPolicy.normalizeRelativePath(mdRelativePath, decodePercent = false) ?: return null
        val entry = pack.markdownFiles.firstOrNull { it.relativePath == mdPath } ?: return null
        val packRoot = contentDir(packId)?.let { runCatching { it.canonicalFile }.getOrNull() } ?: return null
        return try {
            val mdFile = File(packRoot, mdPath).canonicalFile
            if (!mdFile.toPath().startsWith(packRoot.toPath()) || !mdFile.isFile) return null
            if (mdFile.length() > MAX_PREVIEW_MD_BYTES) return null
            val packFiles = packRoot.walkTopDown()
                .onEnter { dir -> dir == packRoot || (!dir.name.startsWith(".") && dir.name != "__MACOSX") }
                .filter { it.isFile }
                .mapNotNull { file ->
                    runCatching { file.canonicalFile.relativeTo(packRoot).path.replace(File.separatorChar, '/') }.getOrNull()
                }
                .toList()
            val markdown = mdFile.readText(Charsets.UTF_8).ifEmpty { "\n" }
            val rewritten = MdPackMarkdownRewriter.rewrite(markdown, mdPath, packFiles.toSet())
            val viewDir = File(packRoot, "$VIEW_DIR_NAME/${sha256Hex(mdPath).take(16)}")
            if (viewDir.exists()) viewDir.deleteRecursively()
            if (!viewDir.mkdirs() && !viewDir.isDirectory) return null
            val assetsDir = File(viewDir, "assets")
            if (!assetsDir.mkdirs() && !assetsDir.isDirectory) return null
            val documentFile = File(viewDir, "document.md")
            documentFile.writeText(rewritten, Charsets.UTF_8)
            val assetsRoot = assetsDir.canonicalFile
            for (relative in packFiles) {
                if (!PwaPathPolicy.isImageFile(relative)) continue
                val source = runCatching { File(packRoot, relative).canonicalFile }.getOrNull() ?: continue
                if (!source.toPath().startsWith(packRoot.toPath()) || !source.isFile) continue
                val target = runCatching { File(assetsRoot, relative).canonicalFile }.getOrNull() ?: continue
                if (!target.toPath().startsWith(assetsRoot.toPath())) continue
                val parent = target.parentFile ?: continue
                if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) continue
                runCatching {
                    source.inputStream().use { input -> target.outputStream().use { output -> input.copyTo(output) } }
                }
            }
            MdPackPreview(documentFile = documentFile, assetsDir = assetsDir, title = entry.title)
        } catch (error: Exception) {
            null
        }
    }

    private fun upsert(pack: InstalledMdPack): Boolean {
        val existing = readIndex().filterNot { it.id == pack.id }
        return writeIndex(existing + pack)
    }

    private fun readIndex(): List<InstalledMdPack> {
        val file = indexFile
        if (!file.isFile) return emptyList()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val packs = root.optJSONArray("packs") ?: return emptyList()
            val result = ArrayList<InstalledMdPack>()
            var index = 0
            while (index < packs.length()) {
                val item = packs.optJSONObject(index)
                index++
                if (item == null) continue
                parsePack(item)?.let(result::add)
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun writeIndex(packs: List<InstalledMdPack>): Boolean = runCatching {
        if (!rootDir.isDirectory && !rootDir.mkdirs() && !rootDir.isDirectory) return false
        val array = JSONArray()
        packs.forEach { array.put(it.toJson()) }
        val payload = JSONObject().put("version", 1).put("packs", array).toString()
        val temp = File(rootDir, "$INDEX_FILE.tmp")
        temp.writeText(payload, Charsets.UTF_8)
        if (indexFile.exists()) indexFile.delete()
        if (!temp.renameTo(indexFile)) {
            indexFile.writeText(payload, Charsets.UTF_8)
            temp.delete()
        }
        indexFile.isFile
    }.getOrDefault(false)

    private fun parsePack(item: JSONObject): InstalledMdPack? = runCatching {
        val id = item.stringOrNull("id") ?: return null
        if (!PwaPackageInstaller.isValidId(id)) return null
        val filesArray = item.optJSONArray("markdownFiles") ?: JSONArray()
        val files = ArrayList<MdPackEntry>()
        var index = 0
        while (index < filesArray.length()) {
            val entry = filesArray.optJSONObject(index)
            index++
            if (entry == null) continue
            val path = PwaPathPolicy.normalizeRelativePath(entry.stringOrNull("relativePath"), decodePercent = false)
                ?: continue
            val title = entry.stringOrNull("title") ?: path.substringAfterLast('/').substringBeforeLast('.')
            files.add(MdPackEntry(relativePath = path, title = title))
        }
        InstalledMdPack(
            id = id,
            name = item.stringOrNull("name") ?: id,
            createdAt = item.longOrZero("createdAt"),
            markdownFiles = files.toImmutableList(),
            fileCount = item.intOrZero("fileCount"),
            sizeBytes = item.longOrZero("sizeBytes"),
            sourceName = item.stringOrNull("sourceName").orEmpty()
        )
    }.getOrNull()

    private fun InstalledMdPack.toJson(): JSONObject {
        val filesArray = JSONArray()
        markdownFiles.forEach { entry ->
            filesArray.put(JSONObject().put("relativePath", entry.relativePath).put("title", entry.title))
        }
        return JSONObject()
            .put("id", id)
            .put("name", name)
            .put("createdAt", createdAt)
            .put("markdownFiles", filesArray)
            .put("fileCount", fileCount)
            .put("sizeBytes", sizeBytes)
            .put("sourceName", sourceName)
    }

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
}
