package app.shufang.reader.util.markdown

import android.content.Context
import app.shufang.reader.util.BookFileAccess
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Detects Markdown ZIP packages (Obsidian-style bundles with relative images).
 *
 * Entry selection: root `index.md` wins; otherwise a single Markdown entry is used
 * automatically; with several entries and no `index.md` the caller asks the user to pick.
 */
object MarkdownZipPackage {
    data class Candidate(val entryName: String, val title: String)

    data class Inspection(
        val isMarkdownZip: Boolean = false,
        val preferredEntry: String? = null,
        val candidates: List<Candidate> = emptyList(),
        val error: String? = null,
        /** 包内含根 `manifest.json` 或根 HTML（位于可选单层外壳目录下）——应进 PWA 容器。 */
        val isPwaPackage: Boolean = false,
        /** 包内含本地图片资源（排除隐藏目录）——应进 Markdown 图文包（MdPack）。 */
        val hasLocalImages: Boolean = false
    ) {
        val needsPicker: Boolean get() = isMarkdownZip && preferredEntry == null && candidates.size > 1
    }

    private const val MAX_ENTRIES = 5000
    private val markdownExtensions = setOf("md", "markdown", "mdown", "mkd")
    private val imageExtensions = setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "bmp")
    private val htmlExtensions = setOf("html", "htm")

    fun isZipName(name: String?): Boolean =
        name?.substringBefore('?')?.substringBefore('#')?.endsWith(".zip", ignoreCase = true) == true

    fun inspect(file: File): Inspection = runCatching {
        ZipFile(file).use { zip ->
            val names = zip.entries().asSequence()
                .filter { !it.isDirectory }
                .map { it.name }
                .toList()
            classify(names)
        }
    }.getOrElse { Inspection(error = it.message ?: "无法读取 ZIP") }

    fun inspect(input: InputStream): Inspection = runCatching {
        val names = ArrayList<String>()
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && names.size <= MAX_ENTRIES) {
                if (!entry.isDirectory) names.add(entry.name)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (names.size > MAX_ENTRIES) Inspection(error = "ZIP 条目过多") else classify(names)
    }.getOrElse { Inspection(error = it.message ?: "无法读取 ZIP") }

    fun inspect(context: Context, uriOrPath: String): Inspection = runCatching {
        if (BookFileAccess.isContentUri(uriOrPath)) {
            BookFileAccess.openInputStream(context, uriOrPath).use(::inspect)
        } else {
            inspect(File(uriOrPath))
        }
    }.getOrElse { Inspection(error = it.message ?: "无法读取 ZIP") }

    private fun classify(rawNames: List<String>): Inspection {
        if (rawNames.size > MAX_ENTRIES) return Inspection(error = "ZIP 条目过多")
        val packagePaths = packageRelativePaths(rawNames)
        val isPwaPackage = packagePaths.any { it.equals("manifest.json", ignoreCase = true) } ||
            packagePaths.any { path ->
                !path.contains('/') && path.substringAfterLast('.', "").lowercase(Locale.ROOT) in htmlExtensions
            }
        val hasLocalImages = packagePaths.any { path ->
            path.substringAfterLast('.', "").lowercase(Locale.ROOT) in imageExtensions
        }
        val candidates = rawNames.mapNotNull { raw ->
            val name = MarkdownEnginePolicy.normalizeSnapshotPath(raw, requireImageExtension = false)
                ?: return@mapNotNull null
            if (name.startsWith("__MACOSX/") || name.substringAfterLast('/').startsWith(".")) return@mapNotNull null
            val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (extension !in markdownExtensions) return@mapNotNull null
            Candidate(entryName = name, title = name.substringAfterLast('/').substringBeforeLast('.'))
        }.sortedWith(compareBy({ it.entryName.count { ch -> ch == '/' } }, { it.entryName.length }, { it.entryName }))
        if (candidates.isEmpty()) {
            return Inspection(
                isMarkdownZip = false,
                isPwaPackage = isPwaPackage,
                hasLocalImages = hasLocalImages
            )
        }
        val preferred = candidates
            .filter { it.entryName.substringAfterLast('/').equals("index.md", ignoreCase = true) }
            .minByOrNull { it.entryName.count { ch -> ch == '/' } }
            ?: candidates.singleOrNull()
        return Inspection(
            isMarkdownZip = true,
            preferredEntry = preferred?.entryName,
            candidates = candidates,
            isPwaPackage = isPwaPackage,
            hasLocalImages = hasLocalImages
        )
    }

    /** 去掉隐藏目录与可选单层外壳目录后的相对路径，用于判定 PWA / 图文包特征。 */
    private fun packageRelativePaths(rawNames: List<String>): List<String> {
        val relative = rawNames.mapNotNull { raw ->
            val parts = raw.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
            val hidden = parts.any { it == ".." || it.startsWith(".") || it == "__MACOSX" }
            parts.takeUnless { hidden || it.isEmpty() }?.joinToString("/")
        }
        if (relative.isEmpty() || relative.any { !it.contains('/') }) return relative
        val prefix = relative.first().substringBefore('/') + "/"
        return if (relative.all { it.startsWith(prefix) && it.length > prefix.length }) {
            relative.map { it.removePrefix(prefix) }
        } else {
            relative
        }
    }
}
