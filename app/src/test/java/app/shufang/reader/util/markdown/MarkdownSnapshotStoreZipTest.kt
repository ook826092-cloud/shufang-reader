package app.shufang.reader.util.markdown

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MarkdownSnapshotStoreZipTest {
    private val context: Application get() = ApplicationProvider.getApplicationContext()

    private fun writeZip(file: File, entries: Map<String, ByteArray>) {
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
    }

    @Test fun zipPackageUsesIndexMdAndCopiesRelativeImages() {
        val zip = File(context.cacheDir, "vault-${System.nanoTime()}.zip")
        writeZip(
            zip,
            mapOf(
                "index.md" to "# 主入口\n\n![图](images/pic.png)\n".toByteArray(),
                "images/pic.png" to byteArrayOf(1, 2, 3, 4),
                "other.md" to "# 另一个\n".toByteArray(),
                "notes/deep/bg.jpg" to byteArrayOf(9, 9)
            )
        )
        val document = MarkdownSnapshotStore.create(context, "zipbook", zip.absolutePath)
        assertEquals("# 主入口\n\n![图](images/pic.png)\n", document.readText())
        val assetsRoot = File(document.parentFile, "assets")
        assertTrue(File(assetsRoot, "images/pic.png").isFile)
        assertTrue(File(assetsRoot, "notes/deep/bg.jpg").isFile)
        val manifest = MarkdownSnapshotStore.manifest(document)
        assertTrue(manifest?.optBoolean("zipSource") == true)
        assertEquals("index.md", manifest?.optString("zipEntry"))
        assertFalse(MarkdownSnapshotStore.sourceChanged(context, document, zip.absolutePath))
        // 源 ZIP 被移走后读取失败，不再误判「已更新」：抛错由调用方静默跳过（复审 R-02）。
        zip.delete()
        assertTrue(runCatching { MarkdownSnapshotStore.sourceChanged(context, document, zip.absolutePath) }.isFailure)
    }

    @Test fun explicitEntryResolvesRelativePathsAgainstItsOwnDirectory() {
        val zip = File(context.cacheDir, "multi-${System.nanoTime()}.zip")
        writeZip(
            zip,
            mapOf(
                "a.md" to "# A\n![a](pic-a.png)\n".toByteArray(),
                "pic-a.png" to byteArrayOf(1),
                "docs/b.md" to "# B\n![b](pics/pic-b.png)\n".toByteArray(),
                "docs/pics/pic-b.png" to byteArrayOf(2, 2),
                "unrelated/other.png" to byteArrayOf(3)
            )
        )
        val document = MarkdownSnapshotStore.create(context, "zipbook2", zip.absolutePath, zipEntry = "docs/b.md")
        assertEquals("# B\n![b](pics/pic-b.png)\n", document.readText())
        val assetsRoot = File(document.parentFile, "assets")
        assertTrue(File(assetsRoot, "pics/pic-b.png").isFile)
        assertFalse(File(assetsRoot, "../unrelated/other.png").exists())
        assertEquals("docs/b.md", MarkdownSnapshotStore.manifest(document)?.optString("zipEntry"))
    }

    @Test(expected = IllegalStateException::class)
    fun ambiguousZipWithoutIndexFailsWithClearError() {
        val zip = File(context.cacheDir, "ambiguous-${System.nanoTime()}.zip")
        writeZip(zip, mapOf("a.md" to "a".toByteArray(), "b.md" to "b".toByteArray()))
        MarkdownSnapshotStore.create(context, "zipbook3", zip.absolutePath)
    }
}
