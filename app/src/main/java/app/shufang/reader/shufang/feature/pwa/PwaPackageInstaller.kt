@file:Suppress(
    "MagicNumber", "ReturnCount", "TooGenericExceptionCaught", "TooManyFunctions",
    "LongMethod", "CyclomaticComplexMethod", "NestedBlockDepth"
)

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— PWA 包安装 / 列表 / 删除（filesDir/pwa/<id>/，纯 JVM 可测）。

import java.io.File
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

class PwaPackageInstaller(
    private val rootDir: File,
    private val limits: ZipSafetyLimits = ZipSafetyLimits(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val idFactory: () -> String = { newId("pwa-") }
) {
    companion object {
        private const val INDEX_FILE = ".index.json"
        private const val MAX_HTML_BYTES = 8L * 1024L * 1024L
        private const val MAX_MANIFEST_BYTES = 1L * 1024L * 1024L
        private val ID_PATTERN = Regex("^[a-z0-9][a-z0-9_-]{1,60}$")

        internal fun newId(prefix: String): String =
            prefix + UUID.randomUUID().toString().replace("-", "").take(10)

        internal fun isValidId(id: String): Boolean = ID_PATTERN.matches(id)
    }

    private val indexFile: File get() = File(rootDir, INDEX_FILE)

    @Synchronized
    fun installZip(zipFile: File, sourceName: String): PwaInstallResult {
        val inspection = ZipPackageInspector.inspect(zipFile, limits)
        if (inspection.error != null) return PwaInstallResult.Failure(inspection.error, inspection.detail)
        if (inspection.kind != PwaZipKind.PWA) return PwaInstallResult.Failure(PwaInstallError.NO_RECOGNIZED_CONTENT)
        return installZipWithInspection(zipFile, sourceName, inspection)
    }

    @Synchronized
    internal fun installZipWithInspection(
        zipFile: File,
        sourceName: String,
        inspection: ZipInspection
    ): PwaInstallResult {
        if (inspection.error != null) return PwaInstallResult.Failure(inspection.error, inspection.detail)
        if (inspection.kind != PwaZipKind.PWA) return PwaInstallResult.Failure(PwaInstallError.NO_RECOGNIZED_CONTENT)
        val displaySource = sourceName.trim().ifEmpty { "app.zip" }
        val fallbackStem = displaySource.substringBeforeLast('.').ifEmpty { "网页应用" }
        val rawByPath = inspection.members.associate { it.path to it.rawName }
        val rootHtmlCandidates = inspection.members.filter { !it.path.contains('/') && PwaPathPolicy.isHtmlFile(it.path) }
        val manifestMember = inspection.members.firstOrNull { it.path.equals("manifest.json", ignoreCase = true) }
        val parsedManifest: PwaManifest? = if (manifestMember != null) {
            val bytes = SafeZip.readEntryBytes(zipFile, manifestMember.rawName, MAX_MANIFEST_BYTES)
            if (bytes != null) PwaManifestParser.parseManifest(bytes.toString(Charsets.UTF_8), fallbackStem) else null
        } else {
            null
        }
        val preferredHtml = rootHtmlCandidates.firstOrNull {
            it.path.equals("index.html", ignoreCase = true) || it.path.equals("index.htm", ignoreCase = true)
        } ?: rootHtmlCandidates.minByOrNull { it.path.length }
        val startUrl: String
        val manifest: PwaManifest
        if (parsedManifest != null) {
            val resolved = resolveEntryPath(parsedManifest.startUrl, inspection.members)
            if (resolved != null) {
                startUrl = resolved
                manifest = parsedManifest
            } else {
                val htmlPath = preferredHtml?.path ?: return PwaInstallResult.Failure(PwaInstallError.NO_ENTRY_PAGE)
                startUrl = htmlPath
                manifest = parsedManifest.copy(startUrl = htmlPath)
            }
        } else {
            val htmlPath = preferredHtml?.path ?: return PwaInstallResult.Failure(PwaInstallError.NO_ENTRY_PAGE)
            val htmlMember = inspection.members.first { it.path == htmlPath }
            val bytes = SafeZip.readEntryBytes(zipFile, rawByPath[htmlMember.path] ?: htmlMember.rawName, MAX_HTML_BYTES)
                ?: return PwaInstallResult.Failure(PwaInstallError.TOO_LARGE)
            manifest = PwaManifestParser.parseHtml(bytes.toString(Charsets.UTF_8), displaySource)
            startUrl = htmlPath
        }
        val id = idFactory().takeIf { isValidId(it) } ?: newId("pwa-")
        if (!rootDir.isDirectory && !rootDir.mkdirs() && !rootDir.isDirectory) {
            return PwaInstallResult.Failure(PwaInstallError.IO_ERROR)
        }
        val finalDir = File(rootDir, id)
        if (finalDir.exists()) return PwaInstallResult.Failure(PwaInstallError.IO_ERROR, "id exists")
        val staging = SafeZip.newStagingDir(rootDir)
        val extractError = SafeZip.extract(zipFile, staging, inspection, limits)
        if (extractError != null) {
            staging.deleteRecursively()
            return PwaInstallResult.Failure(extractError)
        }
        val entryFile = File(staging, startUrl)
        if (!entryFile.isFile) {
            staging.deleteRecursively()
            return PwaInstallResult.Failure(PwaInstallError.NO_ENTRY_PAGE)
        }
        val actualBytes = staging.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val actualFiles = inspection.members.size
        if (!staging.renameTo(finalDir)) {
            staging.deleteRecursively()
            return PwaInstallResult.Failure(PwaInstallError.IO_ERROR)
        }
        val pwa = InstalledPwa(
            id = id,
            name = manifest.name,
            shortName = manifest.shortName,
            startUrl = startUrl,
            display = manifest.display,
            themeColor = manifest.themeColor,
            backgroundColor = manifest.backgroundColor,
            isHtmlFallback = manifest.isHtmlFallback,
            fileCount = actualFiles,
            sizeBytes = actualBytes,
            installedAt = clock(),
            sourceName = displaySource
        )
        if (!upsert(pwa)) {
            finalDir.deleteRecursively()
            return PwaInstallResult.Failure(PwaInstallError.IO_ERROR)
        }
        return PwaInstallResult.Success(pwa)
    }

    @Synchronized
    fun installHtml(htmlFile: File, sourceName: String): PwaInstallResult {
        if (!htmlFile.isFile) return PwaInstallResult.Failure(PwaInstallError.ARCHIVE_INVALID)
        val length = htmlFile.length()
        if (length <= 0L) return PwaInstallResult.Failure(PwaInstallError.ARCHIVE_INVALID)
        if (length > MAX_HTML_BYTES) return PwaInstallResult.Failure(PwaInstallError.TOO_LARGE)
        val bytes = runCatching { htmlFile.readBytes() }.getOrNull()
            ?: return PwaInstallResult.Failure(PwaInstallError.IO_ERROR)
        return installHtmlBytes(bytes, sourceName)
    }

    @Synchronized
    internal fun installHtmlBytes(bytes: ByteArray, sourceName: String): PwaInstallResult {
        if (bytes.isEmpty()) return PwaInstallResult.Failure(PwaInstallError.ARCHIVE_INVALID)
        if (bytes.size.toLong() > MAX_HTML_BYTES) return PwaInstallResult.Failure(PwaInstallError.TOO_LARGE)
        val displaySource = sourceName.trim().ifEmpty { "page.html" }
        val manifest = PwaManifestParser.parseHtml(bytes.toString(Charsets.UTF_8), displaySource)
        val id = idFactory().takeIf { isValidId(it) } ?: newId("pwa-")
        if (!rootDir.isDirectory && !rootDir.mkdirs() && !rootDir.isDirectory) {
            return PwaInstallResult.Failure(PwaInstallError.IO_ERROR)
        }
        val finalDir = File(rootDir, id)
        if (finalDir.exists()) return PwaInstallResult.Failure(PwaInstallError.IO_ERROR, "id exists")
        val staging = SafeZip.newStagingDir(rootDir)
        val written = runCatching {
            if (!staging.mkdirs() && !staging.isDirectory) error("staging")
            File(staging, "index.html").writeBytes(bytes)
        }.isSuccess
        if (!written || !staging.renameTo(finalDir)) {
            staging.deleteRecursively()
            return PwaInstallResult.Failure(PwaInstallError.IO_ERROR)
        }
        val pwa = InstalledPwa(
            id = id,
            name = manifest.name,
            shortName = manifest.shortName,
            startUrl = "index.html",
            display = manifest.display,
            themeColor = manifest.themeColor,
            backgroundColor = manifest.backgroundColor,
            isHtmlFallback = true,
            fileCount = 1,
            sizeBytes = bytes.size.toLong(),
            installedAt = clock(),
            sourceName = displaySource
        )
        if (!upsert(pwa)) {
            finalDir.deleteRecursively()
            return PwaInstallResult.Failure(PwaInstallError.IO_ERROR)
        }
        return PwaInstallResult.Success(pwa)
    }

    @Synchronized
    fun listInstalled(): List<InstalledPwa> = readIndex().sortedWith(
        compareByDescending<InstalledPwa> { it.installedAt }.thenBy { it.name.lowercase(Locale.ROOT) }
    )

    @Synchronized
    fun find(id: String): InstalledPwa? {
        if (!isValidId(id)) return null
        return readIndex().firstOrNull { it.id == id }
    }

    fun contentDir(id: String): File? {
        if (!isValidId(id)) return null
        val root = runCatching { rootDir.canonicalFile }.getOrNull() ?: return null
        val dir = runCatching { File(root, id).canonicalFile }.getOrNull() ?: return null
        if (!dir.toPath().startsWith(root.toPath()) || !dir.isDirectory) return null
        return dir
    }

    @Synchronized
    fun delete(id: String): Boolean {
        if (!isValidId(id)) return false
        val dir = File(rootDir, id)
        val removedDir = dir.exists() && runCatching { dir.deleteRecursively() }.getOrDefault(false)
        val current = readIndex()
        val remaining = current.filterNot { it.id == id }
        val removedIndex = remaining.size != current.size
        if (removedIndex && !writeIndex(remaining)) return removedDir
        return removedDir || removedIndex
    }

    private fun resolveEntryPath(candidate: String, members: List<ZipMember>): String? {
        val path = PwaPathPolicy.normalizeRelativePath(candidate, decodePercent = true, allowLeadingSlash = true)
            ?: return null
        if (members.any { it.path == path }) return path
        val nestedIndex = "$path/index.html"
        if (members.any { it.path == nestedIndex }) return nestedIndex
        return null
    }

    private fun upsert(pwa: InstalledPwa): Boolean {
        val existing = readIndex().filterNot { it.id == pwa.id }
        return writeIndex(existing + pwa)
    }

    private fun readIndex(): List<InstalledPwa> {
        val file = indexFile
        if (!file.isFile) return emptyList()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val apps = root.optJSONArray("apps") ?: return emptyList()
            val result = ArrayList<InstalledPwa>()
            var index = 0
            while (index < apps.length()) {
                val item = apps.optJSONObject(index)
                index++
                if (item == null) continue
                parsePwa(item)?.let(result::add)
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun writeIndex(apps: List<InstalledPwa>): Boolean = runCatching {
        if (!rootDir.isDirectory && !rootDir.mkdirs() && !rootDir.isDirectory) return false
        val array = JSONArray()
        apps.forEach { array.put(it.toJson()) }
        val payload = JSONObject().put("version", 1).put("apps", array).toString()
        val temp = File(rootDir, "$INDEX_FILE.tmp")
        temp.writeText(payload, Charsets.UTF_8)
        if (indexFile.exists()) indexFile.delete()
        if (!temp.renameTo(indexFile)) {
            indexFile.writeText(payload, Charsets.UTF_8)
            temp.delete()
        }
        indexFile.isFile
    }.getOrDefault(false)

    private fun parsePwa(item: JSONObject): InstalledPwa? = runCatching {
        val id = item.stringOrNull("id") ?: return null
        if (!isValidId(id)) return null
        val name = item.stringOrNull("name") ?: id
        InstalledPwa(
            id = id,
            name = name,
            shortName = item.stringOrNull("shortName") ?: name,
            startUrl = PwaPathPolicy.sanitizeStartUrl(item.stringOrNull("startUrl")),
            display = PwaDisplayMode.fromManifest(item.stringOrNull("display")),
            themeColor = PwaPathPolicy.normalizeColor(item.stringOrNull("themeColor")),
            backgroundColor = PwaPathPolicy.normalizeColor(item.stringOrNull("backgroundColor")),
            isHtmlFallback = item.optBoolean("isHtmlFallback", false),
            fileCount = item.intOrZero("fileCount"),
            sizeBytes = item.longOrZero("sizeBytes"),
            installedAt = item.longOrZero("installedAt"),
            sourceName = item.stringOrNull("sourceName").orEmpty()
        )
    }.getOrNull()

    private fun InstalledPwa.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("shortName", shortName)
        .put("startUrl", startUrl)
        .put("display", display.manifestValue)
        .optionalPut("themeColor", themeColor)
        .optionalPut("backgroundColor", backgroundColor)
        .put("isHtmlFallback", isHtmlFallback)
        .put("fileCount", fileCount)
        .put("sizeBytes", sizeBytes)
        .put("installedAt", installedAt)
        .put("sourceName", sourceName)
}
