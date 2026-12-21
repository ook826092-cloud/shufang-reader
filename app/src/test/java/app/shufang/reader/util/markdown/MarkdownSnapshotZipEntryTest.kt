package app.shufang.reader.util.markdown

import android.app.Application
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MarkdownSnapshotZipEntryTest {
    @Rule @JvmField val tempFolder = TemporaryFolder()

    private fun writeZip(file: File, entryName: String, content: String) {
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry(entryName))
            zip.write(content.toByteArray())
            zip.closeEntry()
        }
    }

    @Test
    fun dotSlashAndBackslashZipEntriesDoNotReportPhantomUpdates() {
        val context = RuntimeEnvironment.getApplication()
        val dotSlash = tempFolder.newFile("dot.zip")
        writeZip(dotSlash, "./book.md", "# 标题\n\n正文")
        val dotDoc = MarkdownSnapshotStore.create(context, "zipdot01", dotSlash.absolutePath)
        assertEquals("book.md", MarkdownSnapshotStore.manifest(dotDoc)?.optString("zipEntry"))
        assertFalse(MarkdownSnapshotStore.sourceChanged(context, dotDoc, dotSlash.absolutePath))

        val backslash = tempFolder.newFile("slash.zip")
        writeZip(backslash, "docs\\ch1.md", "# 章一\n\n正文")
        val slashDoc = MarkdownSnapshotStore.create(context, "zipslash01", backslash.absolutePath)
        assertEquals("docs/ch1.md", MarkdownSnapshotStore.manifest(slashDoc)?.optString("zipEntry"))
        assertFalse(MarkdownSnapshotStore.sourceChanged(context, slashDoc, backslash.absolutePath))

        writeZip(dotSlash, "./book.md", "# 标题\n\n更新后的正文")
        assertTrue(MarkdownSnapshotStore.sourceChanged(context, dotDoc, dotSlash.absolutePath))
    }
}
