@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.pageflip

import java.io.File
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** M3 第三枪：磁盘 WebP 缩略图缓存 —— 增查替换 / 限额 LRU 淘汰回收 / 按 styleHash 清理。 */
class PageFlipThumbnailStoreTest {
    private lateinit var root: File
    private var now = 1_700_000_000_000L

    @Before
    fun setUp() {
        root = File(System.getProperty("java.io.tmpdir"), "shufang-pageflip-thumbs-${UUID.randomUUID()}")
        now = 1_700_000_000_000L
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun newStore(maxBytes: Long): PageFlipThumbnailStore =
        PageFlipThumbnailStore(rootDir = root, maxDiskBytes = maxBytes, clock = { ++now })

    private fun bytes(size: Int, seed: Int = 1): ByteArray =
        ByteArray(size) { index -> ((index + seed) % 251).toByte() }

    @Test
    fun putFindAndReplaceTrackDiskUsage() {
        val store = newStore(1_000)
        val key = PageFlipKey("book-a", "style-1")
        val path = store.put(key, 0, bytes(100))
        assertNotNull(path)
        assertTrue(File(path!!).isFile)
        assertEquals(100L, store.diskBytes)
        assertEquals(1, store.fileCount)
        assertEquals(path, store.find(key, 0))
        assertNull(store.find(key, 1))

        val replaced = store.put(key, 0, bytes(40, seed = 7))
        assertEquals(path, replaced)
        assertEquals(40L, store.diskBytes)
        assertEquals(1, store.fileCount)
        assertEquals(40L, File(replaced!!).length())
        assertEquals(bytes(40, seed = 7).toList(), File(replaced).readBytes().toList())
    }

    @Test
    fun evictsLeastRecentlyUsedWhenQuotaExceeded() {
        val store = newStore(300)
        val key = PageFlipKey("book-lru", "style-1")
        assertNotNull(store.put(key, 0, bytes(100, 1)))
        assertNotNull(store.put(key, 1, bytes(100, 2)))
        assertNotNull(store.put(key, 2, bytes(100, 3)))
        assertEquals(300L, store.diskBytes)

        assertNotNull(store.find(key, 0)) // 命中刷新 LRU：page 1 变为最久未用
        assertNotNull(store.put(key, 3, bytes(100, 4)))

        assertEquals(300L, store.diskBytes)
        assertEquals(3, store.fileCount)
        assertNull(store.find(key, 1))
        assertNotNull(store.find(key, 0))
        assertNotNull(store.find(key, 2))
        assertNotNull(store.find(key, 3))
    }

    @Test
    fun rejectsOversizeAndEmptyThumbnails() {
        val store = newStore(150)
        val key = PageFlipKey("book-oversize", "s")
        assertNull(store.put(key, 0, bytes(200)))
        assertNull(store.put(key, 1, ByteArray(0)))
        assertNull(store.put(key, -1, bytes(10)))
        assertEquals(0L, store.diskBytes)
        assertEquals(0, store.fileCount)
        assertNotNull(store.put(key, 2, bytes(100)))
        assertNull(store.put(key, 3, bytes(200))) // 拒收不挤掉已有缓存
        assertEquals(100L, store.diskBytes)
        assertNotNull(store.find(key, 2))
    }

    @Test
    fun invalidateOtherStylesKeepsOnlyCurrentStyle() {
        val store = newStore(10_000)
        val bookId = "book-invalidate"
        val oldKey = PageFlipKey(bookId, "old")
        val newKey = PageFlipKey(bookId, "new")
        assertNotNull(store.put(oldKey, 0, bytes(50)))
        assertNotNull(store.put(oldKey, 1, bytes(50)))
        assertNotNull(store.put(newKey, 0, bytes(50)))
        assertEquals(150L, store.diskBytes)

        val removed = store.invalidateOtherStyles(bookId, keepStyleHash = "new")
        assertEquals(2, removed)
        assertNull(store.find(oldKey, 0))
        assertNotNull(store.find(newKey, 0))
        assertEquals(50L, store.diskBytes)
    }

    @Test
    fun deleteBookAndClearRemoveFilesAndAccounting() {
        val store = newStore(10_000)
        assertNotNull(store.put(PageFlipKey("book-1", "s"), 0, bytes(30)))
        assertNotNull(store.put(PageFlipKey("book-2", "s"), 0, bytes(60)))
        assertEquals(1, store.deleteBook("book-1"))
        assertEquals(60L, store.diskBytes)
        assertNull(store.find(PageFlipKey("book-1", "s"), 0))
        assertEquals(1, store.clear())
        assertEquals(0L, store.diskBytes)
        assertEquals(0, store.fileCount)
    }

    @Test
    fun reloadsExistingDiskCacheOnNewInstance() {
        val key = PageFlipKey("book-reload", "s")
        val first = newStore(10_000)
        val path = first.put(key, 0, bytes(80))
        assertNotNull(path)
        val second = newStore(10_000)
        assertEquals(path, second.find(key, 0))
        assertEquals(80L, second.diskBytes)
        assertEquals(1, second.fileCount)
    }
}
