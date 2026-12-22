package app.shufang.reader.data.backup

import android.content.Context
import android.net.Uri
import android.os.StatFs
import app.shufang.reader.BuildConfig
import app.shufang.reader.edition.EditionAppThemeBackup
import app.shufang.reader.shufang.feature.encryptedbackup.EncryptedBackupCodec
import app.shufang.reader.shufang.feature.encryptedbackup.EncryptedBackupException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.DigestOutputStream
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FilterOutputStream
import java.io.OutputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class BackupArchiveResult(val sizeBytes: Long, val itemCount: Int)

@Singleton
class BackupArchiveManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val snapshotManager: PortableSnapshotManager,
    private val legacyBackupImporter: LegacyBackupImporter
) {
    private val operations = Mutex()

    suspend fun create(outputUri: Uri): BackupArchiveResult = operations.withLock {
        writeArchive(outputUri, null)
    }

    /** 导出 AES-256 加密备份 ZIP；[password] 在返回前会被清零，绝不落盘或写入元数据。 */
    suspend fun createEncrypted(outputUri: Uri, password: CharArray): BackupArchiveResult = operations.withLock {
        try {
            writeEncryptedArchive(outputUri, password)
        } finally {
            password.fill('\u0000')
        }
    }

    internal suspend fun createScheduled(outputUri: Uri): Pair<BackupArchiveResult, String> = operations.withLock {
        val digest = MessageDigest.getInstance("SHA-256")
        writeArchive(outputUri, digest) to digest.hexDigest()
    }

    private suspend fun writeArchive(outputUri: Uri, checksum: MessageDigest?) = withContext(Dispatchers.IO) {
        val staging = Files.createTempDirectory(context.cacheDir.toPath(), "backup_theme_").toFile()
        try {
            val themeFiles = EditionAppThemeBackup.capture(context, staging)
            val bundle = snapshotManager.capture(appThemeFiles = themeFiles)
            writeArchive(outputUri, checksum, bundle)
        } finally {
            staging.deleteRecursively()
        }
    }

    private suspend fun writeArchive(
        outputUri: Uri,
        checksum: MessageDigest?,
        bundle: PortableSnapshotBundle
    ): BackupArchiveResult {
        val rawOutput = context.contentResolver.openOutputStream(outputUri, "wt")
            ?: error("Unable to open backup destination")
        val counting = CountingOutputStream(if (checksum != null) DigestOutputStream(rawOutput, checksum) else rawOutput)
        val entryCount = counting.buffered().use { output -> writePlainZip(output, bundle) }
        app.shufang.reader.reading.journal.ReadingJournalSettings.recordBackup(context)
        return BackupArchiveResult(counting.count, entryCount)
    }

    /** 先写明文 ZIP 到私有缓存暂存文件，再由 [EncryptedBackupCodec] 逐条 AES-256 加密输出到用户所选 Uri。 */
    private suspend fun writeEncryptedArchive(outputUri: Uri, password: CharArray): BackupArchiveResult =
        withContext(Dispatchers.IO) {
            val staging = Files.createTempDirectory(context.cacheDir.toPath(), "backup_theme_").toFile()
            try {
                val themeFiles = EditionAppThemeBackup.capture(context, staging)
                val bundle = snapshotManager.capture(appThemeFiles = themeFiles)
                val plainZip = File(staging, "backup_plain.zip")
                plainZip.outputStream().buffered().use { output -> writePlainZip(output, bundle) }
                val rawOutput = context.contentResolver.openOutputStream(outputUri, "wt")
                    ?: error("Unable to open backup destination")
                val counting = CountingOutputStream(rawOutput)
                val entryCount = counting.buffered().use { output ->
                    EncryptedBackupCodec.encryptZip(plainZip, output, password)
                }
                app.shufang.reader.reading.journal.ReadingJournalSettings.recordBackup(context)
                BackupArchiveResult(counting.count, entryCount)
            } finally {
                staging.deleteRecursively()
            }
        }

    @Suppress("NestedBlockDepth")
    private suspend fun writePlainZip(output: OutputStream, bundle: PortableSnapshotBundle): Int {
        val entries = mutableListOf<ArchiveEntryMetadata>()
        ZipOutputStream(output).use { zip ->
            val stateBytes = bundle.snapshot.toJson().toByteArray(Charsets.UTF_8)
            entries += zip.writeBytes(STATE_PATH, stateBytes)
            for (source in bundle.assetSources.values.distinctBy { it.asset.archivePath }.sortedBy { it.asset.archivePath }) {
                val metadata = source.asset
                zip.putNextEntry(ZipEntry(metadata.archivePath))
                val digest = MessageDigest.getInstance("SHA-256")
                var size = 0L
                source.openStream().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        zip.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        size += count
                    }
                }
                zip.closeEntry()
                val sha = digest.hexDigest()
                check(sha == metadata.sha256 && size == metadata.sizeBytes) {
                    "Source changed while creating backup: ${metadata.ownerId}"
                }
                entries += ArchiveEntryMetadata(metadata.archivePath, size, sha)
            }
            val manifest = JSONObject().apply {
                put("format", FORMAT)
                put("version", FORMAT_VERSION)
                put("createdAt", bundle.snapshot.createdAt)
                put("appVersion", BuildConfig.VERSION_NAME)
                put("entries", JSONArray().apply { entries.forEach { put(it.toJson()) } })
            }.toString().toByteArray(Charsets.UTF_8)
            zip.writeBytes(MANIFEST_PATH, manifest)
        }
        return entries.size
    }

    /** 恢复备份：[password] 为 null 时仅支持明文，加密备份抛 [EncryptedBackupException.PasswordRequired]。 */
    suspend fun restore(inputUri: Uri, password: CharArray? = null): BackupArchiveResult = operations.withLock {
        try {
            restoreArchive(inputUri, password)
        } finally {
            password?.fill('\u0000')
        }
    }

    private suspend fun restoreArchive(inputUri: Uri, password: CharArray?): BackupArchiveResult = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "backup_restore_${UUID.randomUUID()}")
        val archive = File(workDir, "backup.zip")
        val extracted = File(workDir, "extracted")
        workDir.mkdirs()
        try {
            context.contentResolver.openInputStream(inputUri)?.use { input ->
                archive.outputStream().buffered().use { input.copyTo(it) }
            } ?: error("Unable to open backup")
            check(archive.length() > 0L) { "Backup is empty" }
            val freeBytes = StatFs(workDir.absolutePath).availableBytes
            check(freeBytes > archive.length() + MIN_FREE_SPACE_BYTES) { "Not enough free space to restore backup" }
            val encrypted = EncryptedBackupCodec.isEncrypted(archive)
            if (encrypted && (password == null || password.isEmpty())) throw EncryptedBackupException.PasswordRequired()
            EncryptedBackupCodec.extractZip(
                zipFile = archive,
                targetDir = extracted,
                password = if (encrypted) password else null,
                maxUncompressedBytes = freeBytes - MIN_FREE_SPACE_BYTES
            )
            val manifestFile = File(extracted, MANIFEST_PATH)
            if (!manifestFile.isFile) {
                val legacy = legacyBackupImporter.convert(extracted)
                snapshotManager.apply(legacy.snapshot, legacy.assetFiles, replace = true)
                return@withContext BackupArchiveResult(archive.length(), legacy.assetFiles.size + 1)
            }
            val manifest = JSONObject(manifestFile.readText())
            require(manifest.optString("format") == FORMAT) { "Unsupported backup format" }
            require(manifest.optInt("version") in 1..FORMAT_VERSION) { "Unsupported backup version" }
            val listed = manifest.optJSONArray("entries") ?: JSONArray()
            for (index in 0 until listed.length()) {
                val expected = ArchiveEntryMetadata.fromJson(listed.getJSONObject(index))
                val file = safeTarget(extracted, expected.path)
                require(file.isFile) { "Backup entry is missing: ${expected.path}" }
                require(file.length() == expected.sizeBytes) { "Backup entry size mismatch: ${expected.path}" }
                require(file.sha256() == expected.sha256) { "Backup entry checksum mismatch: ${expected.path}" }
            }
            val snapshot = PortableSnapshot.fromJson(File(extracted, STATE_PATH).readText())
            val assetFiles = snapshot.assets.associate { asset ->
                asset.id to safeTarget(extracted, asset.archivePath)
            }
            val themeFiles = AppThemeBackup.restoreFiles(snapshot.assets, assetFiles)
            if (themeFiles.isEmpty()) {
                snapshotManager.apply(snapshot, assetFiles, replace = true)
            } else {
                EditionAppThemeBackup.restore(context, themeFiles) {
                    snapshotManager.apply(snapshot, assetFiles, replace = true, restoreAppThemes = true)
                }
            }
            BackupArchiveResult(archive.length(), listed.length())
        } finally {
            workDir.deleteRecursively()
        }
    }

    private fun safeTarget(root: File, relativePath: String): File {
        require(relativePath.isNotBlank() && !File(relativePath).isAbsolute) { "Invalid backup path" }
        val rootPath = root.canonicalFile.toPath()
        val target = File(root, relativePath).canonicalFile
        require(target.toPath().startsWith(rootPath)) { "Backup path escapes the restore directory" }
        return target
    }

    private fun ZipOutputStream.writeBytes(path: String, bytes: ByteArray): ArchiveEntryMetadata {
        putNextEntry(ZipEntry(path))
        write(bytes)
        closeEntry()
        return ArchiveEntryMetadata(path, bytes.size.toLong(), bytes.sha256())
    }

    private data class ArchiveEntryMetadata(val path: String, val sizeBytes: Long, val sha256: String) {
        fun toJson() = JSONObject().apply {
            put("path", path); put("sizeBytes", sizeBytes); put("sha256", sha256)
        }

        companion object {
            fun fromJson(json: JSONObject) = ArchiveEntryMetadata(
                json.getString("path"), json.getLong("sizeBytes"), json.getString("sha256")
            )
        }
    }

    private class CountingOutputStream(output: OutputStream) : FilterOutputStream(output) {
        var count: Long = 0L
            private set

        override fun write(value: Int) {
            out.write(value)
            count++
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            out.write(buffer, offset, length)
            count += length
        }
    }

    companion object {
        private const val FORMAT = "lumi-portable-backup"
        private const val FORMAT_VERSION = 1
        private const val MANIFEST_PATH = "backup-manifest.json"
        private const val STATE_PATH = "state.json"
        private const val MIN_FREE_SPACE_BYTES = 32L * 1024L * 1024L
    }
}

private fun ByteArray.sha256(): String = MessageDigest.getInstance("SHA-256").digest(this).toHex()

private fun File.sha256(): String = inputStream().buffered().use { input ->
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
    }
    digest.hexDigest()
}

private fun MessageDigest.hexDigest(): String = digest().toHex()
private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
