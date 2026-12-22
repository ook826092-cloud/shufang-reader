package app.shufang.reader.shufang.feature.encryptedbackup

// Created by 随身书房 (2026-12-22): M3 #44 可选 AES-256 加密备份 ZIP —— 纯 Kotlin 核心编解码。
// 基于 zip4j 2.12.0（Apache-2.0）AES-256 加密；密码仅以 CharArray 在内存流转并即时清零，
// 绝不落盘、绝不进日志、绝不写入备份元数据；解包前逐条校验路径，严格防 Zip Slip。

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.io.outputstream.ZipOutputStream as Zip4jOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val BUFFER_SIZE = 64 * 1024

/** 加密备份编解码过程中抛出的可识别异常；用户文案由上层按类型映射到字符串资源。 */
sealed class EncryptedBackupException(message: String, cause: Throwable? = null) : IOException(message, cause) {
    /** 备份 ZIP 已加密，但本次调用没有提供密码。 */
    class PasswordRequired : EncryptedBackupException("Backup is encrypted and requires a password")

    /** 密码为空（不允许用空密码加密或解密）。 */
    class InvalidPassword : EncryptedBackupException("Password must not be empty")

    /** 密码校验失败（zip4j 密码校验器不匹配）。 */
    class WrongPassword(cause: Throwable? = null) : EncryptedBackupException("Backup password is incorrect", cause)

    /** 备份内存在路径穿越或非法条目名（Zip Slip 防护）。 */
    class UnsafeEntryPath(val entryName: String) : EncryptedBackupException("Unsafe entry path in backup: $entryName")

    /** 超过条目数或解压总大小上限。 */
    class ArchiveTooLarge : EncryptedBackupException("Backup exceeds the size or entry limit")

    /** 目标目录已存在且非空（避免覆盖或混入既有数据）。 */
    class TargetNotEmpty : EncryptedBackupException("Restore target directory must be empty")

    /** ZIP 损坏、不是合法 ZIP 或解密校验失败。 */
    class CorruptArchive(cause: Throwable? = null) : EncryptedBackupException("Backup archive is corrupt or unsupported", cause)
}

/**
 * AES-256 加密备份 ZIP 的纯 JVM 核心。
 *
 * 约定：所有带 `password: CharArray` 参数的公开方法都会在返回前（无论成功或失败）把传入数组
 * 清零（`fill('\u0000')`），调用方不要在其返回后复用该数组。
 */
object EncryptedBackupCodec {
    /** zip4j AES-256 密钥强度（256 bit / 32 字节）。 */
    const val AES_KEY_STRENGTH_BITS: Int = 256

    /** 单次操作允许的最大条目数（与纯 ZIP 恢复保持一致）。 */
    const val DEFAULT_MAX_ENTRY_COUNT: Int = 100_000

    /** 未显式传上限时的解压总字节上限（8 GiB）。 */
    const val DEFAULT_MAX_UNCOMPRESSED_BYTES: Long = 8L * 1024L * 1024L * 1024L

    private const val MAX_ENTRY_NAME_LENGTH = 1024
    private val DRIVE_PREFIX = Regex("^[A-Za-z]:")

    /**
     * 探测 ZIP 是否含加密条目；不是合法 ZIP、文件不存在或为空时返回 false。
     * 明文备份 ZIP 返回 false，zip4j AES 加密备份返回 true。
     */
    fun isEncrypted(zipFile: File): Boolean {
        if (!zipFile.isFile || zipFile.length() <= 0L) return false
        val probe = ZipFile(zipFile)
        return try {
            probe.isValidZipFile && probe.isEncrypted
        } catch (_: IOException) {
            false
        }
    }

    /**
     * 把一份明文 ZIP 重新打包为 zip4j AES-256（`EncryptionMethod.AES` + `AesKeyStrength.KEY_STRENGTH_256`）
     * 加密 ZIP 并写入 [output]（写完或失败时都会关闭 [output]）。
     *
     * @return 写入的条目数
     * @throws EncryptedBackupException.UnsafeEntryPath 源 ZIP 含非法路径（加密前先校验）
     * @throws EncryptedBackupException.InvalidPassword 密码为空
     * @throws EncryptedBackupException.CorruptArchive 源 ZIP 损坏或不是合法 ZIP
     */
    fun encryptZip(sourcePlainZip: File, output: OutputStream, password: CharArray): Int {
        val working = password.copyOf()
        try {
            if (working.isEmpty()) throw EncryptedBackupException.InvalidPassword()
            if (!isValidZipFile(sourcePlainZip)) throw EncryptedBackupException.CorruptArchive()
            return encryptInternal(sourcePlainZip, output, working)
        } finally {
            working.fill('\u0000')
            password.fill('\u0000')
        }
    }

    /**
     * 把备份 ZIP 安全解包到 [targetDir]：自动识别明文 / 加密（AES-256）。
     *
     * - 加密 ZIP 必须提供 [password]，否则抛 [EncryptedBackupException.PasswordRequired]；
     * - 密码错误抛 [EncryptedBackupException.WrongPassword]，其余任何失败都不会改动 [targetDir]；
     * - 每个条目名都经过 Zip Slip / 非法路径校验，并限制条目数与解压总大小；
     * - 先解到同父目录临时暂存目录，全部成功后才原子替换到 [targetDir]；
     * - [targetDir] 已存在且非空时抛 [EncryptedBackupException.TargetNotEmpty]。
     *
     * @return 解包出的条目数
     */
    fun extractZip(
        zipFile: File,
        targetDir: File,
        password: CharArray? = null,
        maxUncompressedBytes: Long = DEFAULT_MAX_UNCOMPRESSED_BYTES,
        maxEntryCount: Int = DEFAULT_MAX_ENTRY_COUNT
    ): Int {
        val working = password?.copyOf()
        try {
            if (isEncrypted(zipFile)) {
                if (working == null || working.isEmpty()) throw EncryptedBackupException.PasswordRequired()
                return withStagingDirectory(targetDir) { staging ->
                    extractEncrypted(zipFile, staging, working, maxUncompressedBytes, maxEntryCount)
                }
            }
            return withStagingDirectory(targetDir) { staging ->
                extractPlain(zipFile, staging, maxUncompressedBytes, maxEntryCount)
            }
        } finally {
            working?.fill('\u0000')
            password?.fill('\u0000')
        }
    }

    /**
     * 校验并规范化 ZIP 条目名：拒绝绝对路径、盘符、反斜杠、NUL、`.`/`..` 与空路径段。
     * 目录条目保留末尾 `/`。
     */
    internal fun validateEntryName(rawName: String): String {
        val isDirectory = rawName.endsWith('/')
        val trimmed = if (isDirectory) rawName.dropLast(1) else rawName
        val rawInvalid = rawName.isEmpty() || rawName.length > MAX_ENTRY_NAME_LENGTH ||
            rawName.any { it == '\u0000' || it == '\\' }
        val trimmedInvalid = trimmed.isEmpty() || trimmed.startsWith('/') || DRIVE_PREFIX.containsMatchIn(trimmed)
        val segmentInvalid = trimmed.split('/').any { it.isEmpty() || it == "." || it == ".." }
        val invalid = rawInvalid || trimmedInvalid || segmentInvalid
        if (invalid) throw EncryptedBackupException.UnsafeEntryPath(rawName)
        return if (isDirectory) "$trimmed/" else trimmed
    }

    /** 把条目名解析到 [root] 内规范路径；越界（含符号链接逃逸）抛 [EncryptedBackupException.UnsafeEntryPath]。 */
    internal fun resolveTarget(root: File, entryName: String): File {
        val normalized = validateEntryName(entryName)
        val rootPath = root.canonicalFile.toPath()
        val target = File(root, normalized).canonicalFile
        val targetPath = target.toPath()
        if (targetPath == rootPath || !targetPath.startsWith(rootPath)) {
            throw EncryptedBackupException.UnsafeEntryPath(entryName)
        }
        return target
    }

    private fun isValidZipFile(zipFile: File): Boolean {
        if (!zipFile.isFile || zipFile.length() <= 0L) return false
        return try {
            ZipFile(zipFile).isValidZipFile
        } catch (_: IOException) {
            false
        }
    }

    @Suppress("NestedBlockDepth")
    private fun encryptInternal(sourcePlainZip: File, output: OutputStream, workingPassword: CharArray): Int {
        var count = 0
        ZipInputStream(sourcePlainZip.inputStream().buffered()).use { source ->
            Zip4jOutputStream(output, workingPassword).use { encrypted ->
                var entry = source.nextEntry
                while (entry != null) {
                    val normalized = validateEntryName(entry.name)
                    if (++count > DEFAULT_MAX_ENTRY_COUNT) throw EncryptedBackupException.ArchiveTooLarge()
                    val parameters = ZipParameters().apply {
                        isEncryptFiles = true
                        encryptionMethod = EncryptionMethod.AES
                        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                        compressionMethod = CompressionMethod.DEFLATE
                        fileNameInZip = normalized
                    }
                    encrypted.putNextEntry(parameters)
                    if (!entry.isDirectory) copyStream(source, encrypted)
                    encrypted.closeEntry()
                    source.closeEntry()
                    entry = source.nextEntry
                }
            }
        }
        return count
    }

    @Suppress("NestedBlockDepth", "ThrowsCount")
    private fun extractPlain(zipFile: File, targetDir: File, maxBytes: Long, maxEntries: Int): Int {
        if (!isValidZipFile(zipFile)) throw EncryptedBackupException.CorruptArchive()
        var total = 0L
        var count = 0
        try {
            ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (++count > maxEntries) throw EncryptedBackupException.ArchiveTooLarge()
                    total += writePlainEntry(zip, entry, targetDir, maxBytes - total)
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (e: java.util.zip.ZipException) {
            throw EncryptedBackupException.CorruptArchive(e)
        }
        return count
    }

    @Suppress("NestedBlockDepth", "ThrowsCount")
    private fun extractEncrypted(
        zipFile: File,
        targetDir: File,
        workingPassword: CharArray,
        maxBytes: Long,
        maxEntries: Int
    ): Int {
        val zip = ZipFile(zipFile, workingPassword)
        try {
            val headers = try {
                zip.fileHeaders
            } catch (e: IOException) {
                throw mapIOException(e)
            }
            if (headers.size > maxEntries) throw EncryptedBackupException.ArchiveTooLarge()
            // 先整体校验路径与声明大小，任何坏条目都在写盘前拒绝。
            var declaredTotal = 0L
            for (header in headers) {
                resolveTarget(targetDir, header.fileName)
                if (!header.isDirectory && header.uncompressedSize > 0L) {
                    declaredTotal += header.uncompressedSize
                    if (declaredTotal > maxBytes) throw EncryptedBackupException.ArchiveTooLarge()
                }
            }
            var total = 0L
            var count = 0
            for (header in headers) {
                count++
                val target = resolveTarget(targetDir, header.fileName)
                if (header.isDirectory) {
                    target.mkdirs()
                    continue
                }
                target.parentFile?.mkdirs()
                val input = try {
                    zip.getInputStream(header)
                } catch (e: IOException) {
                    throw mapIOException(e)
                }
                input.use { source ->
                    total += writeEncryptedEntry(source, target, maxBytes - total)
                }
            }
            return count
        } finally {
            try {
                zip.close()
            } catch (_: IOException) {
                // 关闭失败不影响已完成的解包结果。
            }
        }
    }

    private fun withStagingDirectory(targetDir: File, block: (File) -> Int): Int {
        val target = targetDir.absoluteFile
        val parent = target.parentFile ?: throw IOException("Restore target has no parent directory")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Unable to create restore directory")
        val staging = Files.createTempDirectory(parent.toPath(), ".shufang_restore_").toFile()
        try {
            val count = block(staging)
            commitStaging(staging, target)
            return count
        } finally {
            staging.deleteRecursively()
        }
    }
}

private fun writePlainEntry(
    zip: ZipInputStream,
    entry: java.util.zip.ZipEntry,
    targetDir: File,
    remainingBytes: Long
): Long {
    val target = EncryptedBackupCodec.resolveTarget(targetDir, entry.name)
    if (entry.isDirectory) {
        target.mkdirs()
        return 0L
    }
    target.parentFile?.mkdirs()
    return target.outputStream().buffered().use { fileOutput ->
        copyPlainEntry(zip, fileOutput, remainingBytes)
    }
}

private fun copyPlainEntry(source: InputStream, target: OutputStream, maxBytes: Long): Long {
    val buffer = ByteArray(BUFFER_SIZE)
    var written = 0L
    while (true) {
        val read = source.read(buffer)
        if (read < 0) break
        written += read
        if (written > maxBytes) throw EncryptedBackupException.ArchiveTooLarge()
        target.write(buffer, 0, read)
    }
    return written
}

private fun writeEncryptedEntry(source: InputStream, target: File, maxBytes: Long): Long =
    target.outputStream().buffered().use { fileOutput ->
        val buffer = ByteArray(BUFFER_SIZE)
        var written = 0L
        while (true) {
            val read = readEncrypted(source, buffer)
            if (read < 0) break
            written += read
            if (written > maxBytes) throw EncryptedBackupException.ArchiveTooLarge()
            fileOutput.write(buffer, 0, read)
        }
        written
    }

private fun readEncrypted(source: InputStream, buffer: ByteArray): Int =
    try {
        source.read(buffer)
    } catch (e: IOException) {
        throw mapIOException(e)
    }

private fun copyStream(source: InputStream, target: OutputStream) {
    val buffer = ByteArray(BUFFER_SIZE)
    while (true) {
        val read = source.read(buffer)
        if (read < 0) break
        target.write(buffer, 0, read)
    }
}

private fun commitStaging(staging: File, target: File) {
    if (target.exists()) {
        val children = target.listFiles()
        if (children == null || children.isNotEmpty()) throw EncryptedBackupException.TargetNotEmpty()
        check(target.delete()) { "Unable to replace restore directory" }
    }
    check(staging.renameTo(target)) { "Unable to finalize restore directory" }
}

private fun mapIOException(error: IOException): EncryptedBackupException = when {
    error is ZipException && error.type == ZipException.Type.WRONG_PASSWORD ->
        EncryptedBackupException.WrongPassword(error)
    else -> EncryptedBackupException.CorruptArchive(error)
}
