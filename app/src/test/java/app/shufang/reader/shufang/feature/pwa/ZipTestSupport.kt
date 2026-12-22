@file:Suppress("MagicNumber", "MaxLineLength", "ComplexCondition")

package app.shufang.reader.shufang.feature.pwa

import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 纯 JVM 测试共用的临时目录与 ZIP 工具。 */
internal object ZipTestSupport {

    fun newTempRoot(prefix: String): File =
        File(System.getProperty("java.io.tmpdir"), "shufang-$prefix-${UUID.randomUUID()}").apply { mkdirs() }

    fun writeZip(target: File, entries: List<Pair<String, ByteArray>>): File {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return target
    }

    fun writeZipText(target: File, entries: Map<String, String>): File =
        writeZip(target, entries.map { (name, text) -> name to text.toByteArray(Charsets.UTF_8) })

    /** 把指定条目改写为 Unix 符号链接（version made by = Unix，external attrs = S_IFLNK | 0777）。 */
    fun markEntryAsUnixSymlink(zipFile: File, entryName: String) {
        val bytes = zipFile.readBytes()
        var position = 0
        while (position + 46 <= bytes.size) {
            val index = findCentralDirectoryHeader(bytes, position)
            require(index >= 0) { "central directory not found" }
            val nameLength = u16(bytes, index + 28)
            val extraLength = u16(bytes, index + 30)
            val commentLength = u16(bytes, index + 32)
            val name = String(bytes, index + 46, nameLength, Charsets.UTF_8)
            if (name == entryName) {
                bytes[index + 5] = 3
                bytes[index + 38] = 0x00
                bytes[index + 39] = 0x00
                bytes[index + 40] = 0xFF.toByte()
                bytes[index + 41] = 0xA1.toByte()
                zipFile.writeBytes(bytes)
                return
            }
            position = index + 46 + nameLength + extraLength + commentLength
        }
        error("entry not found: $entryName")
    }

    private fun findCentralDirectoryHeader(bytes: ByteArray, start: Int): Int {
        for (index in start until bytes.size - 3) {
            if (bytes[index] == 0x50.toByte() && bytes[index + 1] == 0x4B.toByte() &&
                bytes[index + 2] == 0x01.toByte() && bytes[index + 3] == 0x02.toByte()
            ) {
                return index
            }
        }
        return -1
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
}
