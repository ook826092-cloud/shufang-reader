@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.encryptedbackup

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.io.outputstream.ZipOutputStream as Zip4jOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** M3 #44：AES-256 加密备份 ZIP 纯 JVM 核心测试（zip4j 2.12.0）。 */
class EncryptedBackupCodecTest {
    private val tempDirs = mutableListOf<File>()

    @After
    fun tearDown() {
        tempDirs.forEach { it.deleteRecursively() }
    }

    private fun tempDir(prefix: String = "enc_backup_test_"): File =
        Files.createTempDirectory(prefix).toFile().also { tempDirs += it }

    private fun sampleEntries(): Map<String, ByteArray> {
        val payload = ByteArray(96 * 1024) { index -> (index * 31 % 251).toByte() }
        return linkedMapOf(
            "state.json" to """{"version":1,"books":[{"id":"b1","title":"随身书房"}]}""".toByteArray(),
            "assets/cover_封面.bin" to payload,
            "assets/note.txt" to "纯简体中文，无密码。".toByteArray()
        )
    }

    @Test
    fun encryptProducesAes256ArchiveAndRoundTripsWithPasswordWipe() {
        assertEquals(256, EncryptedBackupCodec.AES_KEY_STRENGTH_BITS)
        val root = tempDir()
        val plain = File(root, "plain.zip")
        val encrypted = File(root, "encrypted.zip")
        val entries = sampleEntries()
        writePlainZip(plain, entries)

        val passwordChars = encryptPlain(plain, encrypted, "正确密码-Str0ng!2026")
        assertWiped(passwordChars)
        assertTrue("加密产物必须被识别为加密 ZIP", EncryptedBackupCodec.isEncrypted(encrypted))
        assertFalse("明文 ZIP 不能误判为加密", EncryptedBackupCodec.isEncrypted(plain))

        val headers = ZipFile(encrypted).fileHeaders
        assertEquals(entries.size, headers.size)
        for (header in headers) {
            assertEquals(EncryptionMethod.AES, header.encryptionMethod)
            assertEquals(AesKeyStrength.KEY_STRENGTH_256, header.aesExtraDataRecord.aesKeyStrength)
            assertTrue(header.isEncrypted)
            assertTrue("条目未写入密码等注释", header.fileComment.isNullOrEmpty())
        }
        assertTrue("ZIP 级注释不得携带密码", ZipFile(encrypted).comment.isNullOrEmpty())

        val restored = File(root, "restored")
        val extractChars = extract(encrypted, restored, "正确密码-Str0ng!2026")
        assertWiped(extractChars)
        for ((name, expected) in entries) {
            val file = File(restored, name)
            assertTrue("缺少条目 $name", file.isFile)
            assertArrayEquals(expected, file.readBytes())
        }
        val count = EncryptedBackupCodec.extractZip(
            encrypted,
            File(root, "restored2"),
            "正确密码-Str0ng!2026".toCharArray()
        )
        assertEquals(entries.size, count)
        assertTrue(File(File(root, "restored2"), "state.json").isFile)
    }

    @Test
    fun wrongPasswordFailsAndLeavesExistingTargetDirectoryUntouched() {
        val root = tempDir()
        val plain = File(root, "plain.zip")
        val encrypted = File(root, "encrypted.zip")
        writePlainZip(plain, sampleEntries())
        encryptPlain(plain, encrypted, "right-password")

        val targetDir = File(root, "existing-data")
        targetDir.mkdirs()
        val sentinel = File(targetDir, "existing-user-data.txt")
        sentinel.writeText("用户原有数据不可被破坏")

        val wrongChars = "wrong-password".toCharArray()
        assertThrows(EncryptedBackupException.WrongPassword::class.java) {
            EncryptedBackupCodec.extractZip(encrypted, targetDir, wrongChars)
        }
        assertWiped(wrongChars)
        assertEquals(listOf("existing-user-data.txt"), targetDir.list()?.toList())
        assertEquals("用户原有数据不可被破坏", sentinel.readText())
        assertTrue(
            "失败后不得残留暂存目录",
            root.listFiles().orEmpty().none { it.name.startsWith(".shufang_restore_") }
        )
    }

    @Test
    fun encryptedArchiveWithoutPasswordRequiresPasswordAndSkipsWrites() {
        val root = tempDir()
        val plain = File(root, "plain.zip")
        val encrypted = File(root, "encrypted.zip")
        writePlainZip(plain, sampleEntries())
        encryptPlain(plain, encrypted, "secret-123")

        val targetDir = File(root, "target")
        assertThrows(EncryptedBackupException.PasswordRequired::class.java) {
            EncryptedBackupCodec.extractZip(encrypted, targetDir, null)
        }
        val emptyChars = CharArray(0)
        assertThrows(EncryptedBackupException.PasswordRequired::class.java) {
            EncryptedBackupCodec.extractZip(encrypted, targetDir, emptyChars)
        }
        assertWiped(emptyChars)
        assertFalse("未提供密码时不应创建目标目录", targetDir.exists())
        assertFalse(
            "未提供密码时不应留下暂存目录",
            root.listFiles().orEmpty().any { it.name.startsWith(".shufang_restore_") }
        )
    }

    @Test
    fun isEncryptedHandlesPlainEncryptedInvalidMissingAndEmptyFiles() {
        val root = tempDir()
        val plain = File(root, "plain.zip")
        val encrypted = File(root, "encrypted.zip")
        writePlainZip(plain, sampleEntries())
        encryptPlain(plain, encrypted, "secret-123")

        assertFalse(EncryptedBackupCodec.isEncrypted(plain))
        assertTrue(EncryptedBackupCodec.isEncrypted(encrypted))

        val garbage = File(root, "garbage.zip").apply { writeText("not a zip at all") }
        assertFalse(EncryptedBackupCodec.isEncrypted(garbage))

        val empty = File(root, "empty.zip").apply { writeBytes(ByteArray(0)) }
        assertFalse(EncryptedBackupCodec.isEncrypted(empty))

        assertFalse(EncryptedBackupCodec.isEncrypted(File(root, "missing.zip")))
        assertFalse(EncryptedBackupCodec.isEncrypted(root))
    }

    @Test
    fun plainZipStillExtractsWithoutPasswordForLegacyCompatibility() {
        val root = tempDir()
        val plain = File(root, "legacy.zip")
        val entries = sampleEntries()
        writePlainZip(plain, entries)

        val restored = File(root, "restored")
        extract(plain, restored, password = null)
        for ((name, expected) in entries) {
            assertArrayEquals(expected, File(restored, name).readBytes())
        }

        val unusedPassword = "ignored-password".toCharArray()
        val restoredAgain = File(root, "restored-again")
        EncryptedBackupCodec.extractZip(plain, restoredAgain, unusedPassword)
        assertWiped(unusedPassword)
        assertArrayEquals(entries.getValue("state.json"), File(restoredAgain, "state.json").readBytes())
    }

    @Test
    fun rejectsZipSlipAndIllegalEntryNamesOnExtract() {
        val root = tempDir()
        val unsafeNames = listOf(
            "../escape.txt",
            "a/../../escape.txt",
            "/abs.txt",
            "C:/evil.txt",
            "a\\b.txt",
            "a//b.txt",
            "./dot.txt",
            "nested/./dot.txt"
        )
        unsafeNames.forEachIndexed { index, name ->
            val zipFile = File(root, "bad-$index.zip")
            writePlainZip(zipFile, mapOf(name to "escape".toByteArray()))
            val targetDir = File(root, "target-$index")
            assertThrows("应拒绝非法路径 $name", EncryptedBackupException.UnsafeEntryPath::class.java) {
                EncryptedBackupCodec.extractZip(zipFile, targetDir, null)
            }
            assertFalse("不得写出越界文件 $name", File(root, "escape.txt").exists())
            assertFalse("不得写出越界文件 $name", File(root, "abs.txt").exists())
            assertFalse("失败不应创建目标目录 $name", targetDir.exists())
        }
        assertFalse(File(root.parentFile, "escape.txt").exists())
        for (name in listOf("", ".", "..", "a/../b", "a\\b", "x".repeat(2000))) {
            assertThrows(EncryptedBackupException.UnsafeEntryPath::class.java) {
                EncryptedBackupCodec.validateEntryName(name)
            }
        }
        assertEquals("a/b.txt", EncryptedBackupCodec.validateEntryName("a/b.txt"))
        assertEquals("assets/", EncryptedBackupCodec.validateEntryName("assets/"))
    }

    @Test
    fun rejectsUnsafeEntryNameWhenEncryptingPlainZip() {
        val root = tempDir()
        val plain = File(root, "plain.zip")
        writePlainZip(plain, mapOf("../escape.txt" to "escape".toByteArray()))
        val encrypted = File(root, "encrypted.zip")
        val passwordChars = "secret-123".toCharArray()

        assertThrows(EncryptedBackupException.UnsafeEntryPath::class.java) {
            encrypted.outputStream().buffered().use { output ->
                EncryptedBackupCodec.encryptZip(plain, output, passwordChars)
            }
        }
        assertWiped(passwordChars)
    }

    @Test
    fun rejectsZipSlipInsideEncryptedArchive() {
        val root = tempDir()
        val malicious = File(root, "malicious-encrypted.zip")
        val password = "secret-123".toCharArray()
        Zip4jOutputStream(malicious.outputStream().buffered(), password).use { zip ->
            val parameters = ZipParameters().apply {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                fileNameInZip = "../escape.txt"
            }
            zip.putNextEntry(parameters)
            zip.write("escape".toByteArray())
            zip.closeEntry()
        }
        assertTrue(EncryptedBackupCodec.isEncrypted(malicious))

        val targetDir = File(root, "target")
        val attempt = "secret-123".toCharArray()
        assertThrows(EncryptedBackupException.UnsafeEntryPath::class.java) {
            EncryptedBackupCodec.extractZip(malicious, targetDir, attempt)
        }
        assertWiped(attempt)
        assertFalse(File(root, "escape.txt").exists())
        assertFalse(targetDir.exists())
    }

    @Test
    fun passwordNeverAppearsInEncryptedArchiveOrExtractedMetadata() {
        val root = tempDir()
        val password = "S3cret-Passw0rd-XYZZY-九键"
        val plain = File(root, "plain.zip")
        val manifest = """{"format":"lumi-portable-backup","version":1,"entries":[{"path":"state.json","sizeBytes":2,"sha256":"abc"}]}"""
        writePlainZip(
            plain,
            mapOf("state.json" to "{}".toByteArray(), "backup-manifest.json" to manifest.toByteArray())
        )
        val encrypted = File(root, "encrypted.zip")
        encryptPlain(plain, encrypted, password)

        val raw = encrypted.readBytes()
        assertFalse("加密产物原始字节不得含明文密码", containsBytes(raw, password.toByteArray(Charsets.UTF_8)))
        assertFalse("加密产物原始字节不得含 UTF-16LE 密码", containsBytes(raw, password.toByteArray(Charsets.UTF_16LE)))
        assertFalse("加密产物原始字节不得含 UTF-16BE 密码", containsBytes(raw, password.toByteArray(Charsets.UTF_16BE)))

        val restored = File(root, "restored")
        val chars = extract(encrypted, restored, password)
        assertWiped(chars)
        for (file in restored.walkTopDown().filter { it.isFile }) {
            assertFalse("解出的 ${file.name} 不应含密码", file.readText().contains(password))
        }
        assertFalse(restored.listFiles().orEmpty().any { it.name.contains("S3cret") })
        assertTrue(
            "无密码无法解包",
            runCatching { extract(encrypted, File(root, "nope"), "other-password") }.isFailure
        )
    }

    @Test
    fun passwordArrayIsWipedOnSuccessAndFailurePaths() {
        val root = tempDir()
        val plain = File(root, "plain.zip")
        writePlainZip(plain, sampleEntries())
        val encrypted = File(root, "encrypted.zip")

        val encryptChars = encryptPlain(plain, encrypted, "wipe-me-1")
        assertWiped(encryptChars)

        val badChars = "wipe-me-2".toCharArray()
        assertThrows(EncryptedBackupException.WrongPassword::class.java) {
            EncryptedBackupCodec.extractZip(encrypted, File(root, "out-wrong"), badChars)
        }
        assertWiped(badChars)

        val goodChars = "wipe-me-1".toCharArray()
        EncryptedBackupCodec.extractZip(encrypted, File(root, "out-ok"), goodChars)
        assertWiped(goodChars)

        val emptyChars = CharArray(0)
        assertThrows(EncryptedBackupException.InvalidPassword::class.java) {
            plain.outputStream().buffered().use { EncryptedBackupCodec.encryptZip(plain, it, emptyChars) }
        }
        assertWiped(emptyChars)
    }

    @Test
    fun enforcesUncompressedSizeAndEntryCountLimits() {
        val root = tempDir()
        val plain = File(root, "plain.zip")
        writePlainZip(
            plain,
            mapOf(
                "a.bin" to ByteArray(2048) { 7 },
                "b.bin" to ByteArray(2048) { 9 },
                "c.bin" to ByteArray(16) { 1 }
            )
        )
        val encrypted = File(root, "encrypted.zip")
        encryptPlain(plain, encrypted, "limit-password")

        val limitTarget = File(root, "limit-target")
        assertThrows(EncryptedBackupException.ArchiveTooLarge::class.java) {
            EncryptedBackupCodec.extractZip(plain, limitTarget, null, maxUncompressedBytes = 1024)
        }
        assertFalse(limitTarget.exists())

        val encryptedChars = "limit-password".toCharArray()
        assertThrows(EncryptedBackupException.ArchiveTooLarge::class.java) {
            EncryptedBackupCodec.extractZip(encrypted, limitTarget, encryptedChars, maxUncompressedBytes = 1024)
        }
        assertWiped(encryptedChars)
        assertFalse(limitTarget.exists())

        assertThrows(EncryptedBackupException.ArchiveTooLarge::class.java) {
            EncryptedBackupCodec.extractZip(plain, limitTarget, null, maxEntryCount = 2)
        }
        assertThrows(EncryptedBackupException.ArchiveTooLarge::class.java) {
            EncryptedBackupCodec.extractZip(encrypted, limitTarget, "limit-password".toCharArray(), maxEntryCount = 2)
        }
        assertFalse(limitTarget.exists())
    }

    @Test
    fun refusesNonEmptyTargetDirectoryEvenWithCorrectPassword() {
        val root = tempDir()
        val plain = File(root, "plain.zip")
        val encrypted = File(root, "encrypted.zip")
        writePlainZip(plain, sampleEntries())
        encryptPlain(plain, encrypted, "secret-123")

        val targetDir = File(root, "occupied").apply { mkdirs() }
        val sentinel = File(targetDir, "keep.txt").apply { writeText("keep") }
        assertThrows(EncryptedBackupException.TargetNotEmpty::class.java) {
            EncryptedBackupCodec.extractZip(encrypted, targetDir, "secret-123".toCharArray())
        }
        assertEquals("keep", sentinel.readText())
        assertEquals(listOf("keep.txt"), targetDir.list()?.toList())
    }

    @Test
    fun allowsEmptyExistingTargetDirectory() {
        val root = tempDir()
        val plain = File(root, "plain.zip")
        val encrypted = File(root, "encrypted.zip")
        writePlainZip(plain, mapOf("state.json" to "{}".toByteArray()))
        encryptPlain(plain, encrypted, "secret-123")

        val targetDir = File(root, "empty-existing").apply { mkdirs() }
        val chars = "secret-123".toCharArray()
        val count = EncryptedBackupCodec.extractZip(encrypted, targetDir, chars)
        assertWiped(chars)
        assertEquals(1, count)
        assertArrayEquals("{}".toByteArray(), File(targetDir, "state.json").readBytes())
    }
}

private fun writePlainZip(target: File, entries: Map<String, ByteArray>) {
    ZipOutputStream(target.outputStream().buffered()).use { zip ->
        for ((name, bytes) in entries) {
            zip.putNextEntry(ZipEntry(name))
            if (!name.endsWith("/")) zip.write(bytes)
            zip.closeEntry()
        }
    }
}

private fun encryptPlain(plain: File, target: File, password: String): CharArray {
    val chars = password.toCharArray()
    target.outputStream().buffered().use { output ->
        EncryptedBackupCodec.encryptZip(plain, output, chars)
    }
    return chars
}

private fun extract(archive: File, targetDir: File, password: String?): CharArray? {
    val chars = password?.toCharArray()
    EncryptedBackupCodec.extractZip(archive, targetDir, chars)
    return chars
}

private fun assertWiped(chars: CharArray?) {
    assertNotNull(chars)
    assertTrue("密码 CharArray 必须在返回前清零", chars!!.all { it == '\u0000' })
}

private fun containsBytes(haystack: ByteArray, needle: ByteArray): Boolean {
    if (needle.isEmpty() || needle.size > haystack.size) return false
    var found = false
    outer@ for (start in 0..haystack.size - needle.size) {
        for (offset in needle.indices) {
            if (haystack[start + offset] != needle[offset]) continue@outer
        }
        found = true
        break
    }
    return found
}
