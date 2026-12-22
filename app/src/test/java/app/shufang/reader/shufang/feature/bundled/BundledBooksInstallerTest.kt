package app.shufang.reader.shufang.feature.bundled

import android.app.Application
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.data.local.database.AppDatabase
import app.shufang.reader.data.local.dataStore
import app.shufang.reader.data.repository.BookRepositoryImpl
import app.shufang.reader.data.sync.SyncIdentityStore
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.util.FileUtils
import app.shufang.reader.util.epub.EpubPackageReader
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BundledBooksInstallerTest {

    @Test
    fun freshInstallSeedsBothChineseBundledBooksWithCoversAndFiles() = withInstaller { installer, books, manager ->
        installer.installMissing()

        val seeded = books.getAllBooks().first()
        assertEquals(setOf(SHUFANG_GUIDE_ID, XU_MINGYUAN_ID), seeded.map { it.id }.toSet())
        assertEquals(
            setOf(SHUFANG_GUIDE_ID, XU_MINGYUAN_ID),
            manager.bundledBooksSeededIds.first()
        )
        seeded.forEach { book ->
            assertEquals(BookFormat.EPUB, book.format)
            assertTrue(book.title.isNotBlank())
            assertTrue(book.author.isNotBlank())
            assertTrue(File(book.filePath).isFile)
            assertTrue(book.filePath.startsWith(FileUtils.getBooksDirectory(app).absolutePath))
            assertNotNull(book.coverPath)
            assertTrue(File(checkNotNull(book.coverPath)).length() > 0L)
            assertTrue(!book.sourceSha256.isNullOrBlank())
            assertEquals(0f, book.readingProgress, 0f)
        }
        assertEquals("随身书房使用指南", books.getBookById(SHUFANG_GUIDE_ID)?.title)
        assertEquals("许明远", books.getBookById(XU_MINGYUAN_ID)?.title)
    }

    @Test
    fun bundledGuideCoversEveryDocumentedChineseTopic() = withInstaller { installer, books, _ ->
        installer.installMissing()
        val guide = books.getBookById(SHUFANG_GUIDE_ID)
        assertNotNull(guide)
        val epub = EpubPackageReader.read(checkNotNull(guide).filePath)
        assertEquals("随身书房使用指南", epub.title)
        val nav = epub.navigation.joinToString("\n") { it.title }
        listOf(
            "导入书籍",
            "整理书架",
            "阅读与翻页",
            "高亮、划线与笔记",
            "Markdown 记笔记",
            "页面总览与主题调色",
            "WebDAV 同步与备份恢复",
            "双日志诊断中心"
        ).forEach { topic -> assertTrue("目录缺少主题：$topic", nav.contains(topic)) }
    }

    @Test
    fun rescanIsIdempotentAndDeletedBundledBookNeverComesBack() = withInstaller { installer, books, _ ->
        installer.installMissing()
        installer.installMissing()
        assertEquals(2, books.getAllBooks().first().size)

        val guide = checkNotNull(books.getBookById(SHUFANG_GUIDE_ID))
        books.deleteBook(guide)
        FileUtils.deleteAppManagedBookFile(app, guide.filePath)

        installer.installMissing()
        assertNull(books.getBookById(SHUFANG_GUIDE_ID))
        assertEquals(listOf(XU_MINGYUAN_ID), books.getAllBooks().first().map { it.id })
    }

    @Test
    fun existingProgressForBundledBookIdIsPreserved() = withInstaller { installer, books, _ ->
        books.insertBook(
            Book(
                id = SHUFANG_GUIDE_ID,
                title = "随身书房使用指南",
                author = "随身书房",
                filePath = "/restored/shufang_guide.epub",
                coverPath = null,
                format = BookFormat.EPUB,
                lastReadTime = 7L,
                readingProgress = 0.42f,
                createdAt = 5L
            )
        )
        installer.installMissing()

        val kept = checkNotNull(books.getBookById(SHUFANG_GUIDE_ID))
        assertEquals(0.42f, kept.readingProgress, 0f)
        assertEquals("/restored/shufang_guide.epub", kept.filePath)
        assertEquals(1, books.getAllBooks().first().count { it.id == SHUFANG_GUIDE_ID })
    }

    private lateinit var app: Application

    private fun withInstaller(
        block: suspend (BundledBooksInstaller, BookRepositoryImpl, DataStoreManager) -> Unit
    ) = runBlocking(Dispatchers.IO) {
        app = RuntimeEnvironment.getApplication()
        app.dataStore.edit { preferences -> preferences.clear() }
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        try {
            val identity = SyncIdentityStore(db.syncStateDao())
            val books = BookRepositoryImpl(db.bookDao(), db.syncStateDao(), identity)
            val manager = DataStoreManager(app)
            block(BundledBooksInstaller(app, books, manager), books, manager)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val SHUFANG_GUIDE_ID = "bundled-shufang-guide-v1"
        const val XU_MINGYUAN_ID = "bundled-xumingyuan-v1"
    }
}
