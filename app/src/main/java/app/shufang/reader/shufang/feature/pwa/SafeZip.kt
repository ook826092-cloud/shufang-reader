@file:Suppress(
    "MagicNumber", "ReturnCount", "LongMethod", "CyclomaticComplexMethod",
    "TooGenericExceptionCaught", "NestedBlockDepth", "ComplexCondition",
    "SwallowedException", "LoopWithTooManyJumpStatements"
)

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— 安全 ZIP 扫描 / 分流 / 解压（防 Zip Slip、符号链接、超限）。

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.UUID
import java.util.zip.ZipFile

data class ZipSafetyLimits(
    val maxFiles: Int = 5_000,
    val maxTotalBytes: Long = 256L * 1024L * 1024L,
    val maxSingleFileBytes: Long = 64L * 1024L * 1024L,
    val maxArchiveBytes: Long = 384L * 1024L * 1024L,
    val maxPathLength: Int = 512
)

data class ZipMember(
    val rawName: String,
    val path: String,
    val sizeBytes: Long
)

data class ZipInspection(
    val kind: PwaZipKind,
    val members: List<ZipMember> = emptyList(),
    val error: PwaInstallError? = null,
    val detail: String? = null,
    val strippedPrefix: String? = null
)

object ZipPackageInspector {
    fun inspect(zipFile: File, limits: ZipSafetyLimits = ZipSafetyLimits()): ZipInspection {
        if (!zipFile.isFile) return ZipInspection(PwaZipKind.INVALID, error = PwaInstallError.ARCHIVE_INVALID)
        if (zipFile.length() <= 0L || zipFile.length() > limits.maxArchiveBytes) {
            return ZipInspection(PwaZipKind.INVALID, error = PwaInstallError.TOO_LARGE)
        }
        if (SafeZip.hasUnixSymlinkEntry(zipFile)) {
            return ZipInspection(PwaZipKind.INVALID, error = PwaInstallError.UNSAFE_ENTRY, detail = "symlink")
        }
        val rawMembers = ArrayList<ZipMember>()
        val seen = HashSet<String>()
        var totalDeclared = 0L
        try {
            ZipFile(zipFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val rawName = entry.name ?: continue
                    if (rawName.length > limits.maxPathLength) return unsafe(rawName)
                    val normalized = PwaPathPolicy.normalizeRelativePath(rawName, decodePercent = false)
                        ?: return unsafe(rawName)
                    if (!seen.add(normalized)) {
                        return ZipInspection(PwaZipKind.INVALID, error = PwaInstallError.UNSAFE_ENTRY, detail = "duplicate")
                    }
                    val declared = if (entry.size > 0L) entry.size else 0L
                    if (declared > limits.maxSingleFileBytes) {
                        return ZipInspection(PwaZipKind.INVALID, error = PwaInstallError.TOO_LARGE, detail = normalized.take(80))
                    }
                    totalDeclared += declared
                    if (totalDeclared > limits.maxTotalBytes) {
                        return ZipInspection(PwaZipKind.INVALID, error = PwaInstallError.TOO_LARGE)
                    }
                    if (rawMembers.size >= limits.maxFiles) {
                        return ZipInspection(PwaZipKind.INVALID, error = PwaInstallError.TOO_MANY_FILES)
                    }
                    rawMembers.add(ZipMember(rawName = rawName, path = normalized, sizeBytes = declared))
                }
            }
        } catch (error: Exception) {
            return ZipInspection(PwaZipKind.INVALID, error = PwaInstallError.ARCHIVE_INVALID, detail = error.message?.take(120))
        }
        if (rawMembers.isEmpty()) {
            return ZipInspection(PwaZipKind.INVALID, error = PwaInstallError.NO_RECOGNIZED_CONTENT)
        }
        val prefix = commonSingleFolderPrefix(rawMembers.map { it.path })
        val effective = ArrayList<ZipMember>(rawMembers.size)
        val effectiveSeen = HashSet<String>()
        for (member in rawMembers) {
            val path = if (prefix != null) member.path.removePrefix(prefix) else member.path
            if (path.isEmpty() || !effectiveSeen.add(path)) return unsafe(path)
            effective.add(member.copy(path = path))
        }
        val hasManifest = effective.any { it.path.equals("manifest.json", ignoreCase = true) }
        val hasRootHtml = effective.any { !it.path.contains('/') && PwaPathPolicy.isHtmlFile(it.path) }
        val hasMarkdown = effective.any { PwaPathPolicy.isMarkdownFile(it.path) && !PwaPathPolicy.isHiddenPath(it.path) }
        val kind = when {
            hasManifest || hasRootHtml -> PwaZipKind.PWA
            hasMarkdown -> PwaZipKind.MARKDOWN_PACK
            else -> PwaZipKind.INVALID
        }
        val error = if (kind == PwaZipKind.INVALID) PwaInstallError.NO_RECOGNIZED_CONTENT else null
        return ZipInspection(
            kind = kind,
            members = effective,
            error = error,
            detail = null,
            strippedPrefix = prefix
        )
    }

    private fun unsafe(detail: String): ZipInspection =
        ZipInspection(PwaZipKind.INVALID, error = PwaInstallError.UNSAFE_ENTRY, detail = detail.take(80))

    private fun commonSingleFolderPrefix(paths: List<String>): String? {
        if (paths.isEmpty() || paths.any { !it.contains('/') }) return null
        val prefix = paths.first().substringBefore('/')
        if (prefix.isEmpty()) return null
        val withSlash = "$prefix/"
        return withSlash.takeIf { candidate -> paths.all { it.startsWith(candidate) && it.length > candidate.length } }
    }
}

internal object SafeZip {
    fun extract(
        zipFile: File,
        stagingDir: File,
        inspection: ZipInspection,
        limits: ZipSafetyLimits = ZipSafetyLimits()
    ): PwaInstallError? {
        val root = runCatching { stagingDir.canonicalFile }.getOrNull() ?: return PwaInstallError.IO_ERROR
        if (!root.isDirectory && !root.mkdirs() && !root.isDirectory) return PwaInstallError.IO_ERROR
        val pathByRaw = HashMap<String, String>()
        for (member in inspection.members) {
            val rawNorm = PwaPathPolicy.normalizeRelativePath(member.rawName, decodePercent = false)
                ?: return PwaInstallError.UNSAFE_ENTRY
            pathByRaw[rawNorm] = member.path
        }
        var fileCount = 0
        var totalBytes = 0L
        try {
            ZipFile(zipFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val rawNorm = PwaPathPolicy.normalizeRelativePath(entry.name, decodePercent = false)
                        ?: return PwaInstallError.UNSAFE_ENTRY
                    val effectivePath = pathByRaw[rawNorm] ?: continue
                    val target = File(root, effectivePath).canonicalFile
                    if (!target.toPath().startsWith(root.toPath())) return PwaInstallError.UNSAFE_ENTRY
                    if (target.isDirectory) return PwaInstallError.UNSAFE_ENTRY
                    val parent = target.parentFile ?: return PwaInstallError.UNSAFE_ENTRY
                    if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) return PwaInstallError.IO_ERROR
                    if (!parent.canonicalFile.toPath().startsWith(root.toPath())) return PwaInstallError.UNSAFE_ENTRY
                    val copied = zip.getInputStream(entry).use { input ->
                        FileOutputStream(target).use { output -> copyBounded(input, output, limits.maxSingleFileBytes) }
                    }
                    if (copied == null) return PwaInstallError.TOO_LARGE
                    totalBytes += copied
                    fileCount++
                    if (fileCount > limits.maxFiles) return PwaInstallError.TOO_MANY_FILES
                    if (totalBytes > limits.maxTotalBytes) return PwaInstallError.TOO_LARGE
                }
            }
        } catch (error: Exception) {
            return PwaInstallError.IO_ERROR
        }
        return if (fileCount == inspection.members.size) null else PwaInstallError.IO_ERROR
    }

    fun readEntryBytes(zipFile: File, rawName: String, maxBytes: Long): ByteArray? = runCatching {
        ZipFile(zipFile).use { zip ->
            val entry = zip.getEntry(rawName) ?: return@use null
            zip.getInputStream(entry).use { input -> readBounded(input, maxBytes) }
        }
    }.getOrNull()

    fun newStagingDir(rootDir: File): File = File(rootDir, ".staging-${UUID.randomUUID()}")

    /**
     * 扫描 ZIP 中央目录里的 Unix 权限位，拒绝任何符号链接条目（S_IFLNK = 0xA000）。
     * 无法解析（ZIP64 / 损坏）时返回 false，后续仍由 [ZipPackageInspector] / [extract] 兜底校验。
     */
    fun hasUnixSymlinkEntry(zipFile: File): Boolean = runCatching {
        val fileLength = zipFile.length()
        if (fileLength < 22L || fileLength > Int.MAX_VALUE) return false
        RandomAccessFile(zipFile, "r").use { raf ->
            val tailSize = minOf(fileLength, 65_557L).toInt()
            val tail = ByteArray(tailSize)
            raf.seek(fileLength - tailSize)
            raf.readFully(tail)
            var eocd = -1
            for (index in tailSize - 22 downTo 0) {
                if (u32(tail, index) == 0x06054B50L) {
                    eocd = index
                    break
                }
            }
            if (eocd < 0) return false
            val totalEntries = u16(tail, eocd + 10)
            val cdSize = u32(tail, eocd + 12)
            val cdOffset = u32(tail, eocd + 16)
            if (totalEntries == 0xFFFF || cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) return false
            if (cdOffset < 0L || cdSize <= 0L || cdSize > 16L * 1024L * 1024L || cdOffset + cdSize > fileLength) return false
            val directory = ByteArray(cdSize.toInt())
            raf.seek(cdOffset)
            raf.readFully(directory)
            var position = 0
            var count = 0
            while (count < totalEntries && position + 46 <= directory.size) {
                if (u32(directory, position) != 0x02014B50L) break
                val nameLength = u16(directory, position + 28)
                val extraLength = u16(directory, position + 30)
                val commentLength = u16(directory, position + 32)
                val externalAttrs = u32(directory, position + 38)
                val unixMode = (externalAttrs ushr 16) and 0xFFFFL
                if ((unixMode and 0xF000L) == 0xA000L) return true
                position += 46 + nameLength + extraLength + commentLength
                count++
            }
            false
        }
    }.getOrDefault(false)

    private fun copyBounded(input: InputStream, output: OutputStream, limit: Long): Long? {
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            total += read
            if (total > limit) return null
            output.write(buffer, 0, read)
        }
        return total
    }

    private fun readBounded(input: InputStream, limit: Long): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            total += read
            if (total > limit) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun u32(bytes: ByteArray, offset: Int): Long =
        u16(bytes, offset).toLong() or (u16(bytes, offset + 2).toLong() shl 16)
}
