@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.pageflip

import java.io.File
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** M3 第三枪：索引增查 / 按 styleHash 失效 / 内存 LRU / 编解码回环。 */
class PageFlipIndexStoreTest {
    private lateinit var root: File
    private var now = 1_700_000_000_000L

    @Before
    fun setUp() {
        root = File(System.getProperty("java.io.tmpdir"), "shufang-pageflip-index-${UUID.randomUUID()}")
        now = 1_700_000_000_000L
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun newStore(maxMemory: Int = 8): PageFlipIndexStore =
        PageFlipIndexStore(rootDir = root, clock = { now }, maxMemorySnapshots = maxMemory)

    private fun entry(
        page: Int,
        title: String = "第${page + 1}章",
        locator: String? = "epubcfi(/6/${page * 2}!/4/2)",
        char: Int = page * 500,
        thumb: String? = null,
        updated: Long = ++now
    ): PageFlipEntry = PageFlipEntry(page, title, locator, char, thumb, updated)

    @Test
    fun styleHashChangesWithFontThemeOrViewport() {
        val base = PageFlipStyleSpec(
            fontSizeSp = 18f,
            lineHeightMultiplier = 1.6f,
            fontFamilyKey = "lxgw",
            themeKey = "light",
            viewportWidthPx = 1080,
            viewportHeightPx = 2400
        )
        val hash = pageFlipStyleHash(base)
        assertEquals(hash, pageFlipStyleHash(base.copy()))
        assertEquals(16, hash.length)
        assertNotEquals(hash, pageFlipStyleHash(base.copy(fontSizeSp = 20f)))
        assertNotEquals(hash, pageFlipStyleHash(base.copy(lineHeightMultiplier = 1.8f)))
        assertNotEquals(hash, pageFlipStyleHash(base.copy(letterSpacingSp = 0.5f)))
        assertNotEquals(hash, pageFlipStyleHash(base.copy(themeKey = "oled")))
        assertNotEquals(hash, pageFlipStyleHash(base.copy(fontFamilyKey = "serif")))
        assertNotEquals(hash, pageFlipStyleHash(base.copy(viewportWidthPx = 720)))
        assertNotEquals(hash, pageFlipStyleHash(base.copy(viewportHeightPx = 1600)))
        assertNotEquals(hash, pageFlipStyleHash(base.copy(layoutVersion = 2)))
        assertEquals("${bookToken("book-1")}_${styleToken("abc")}", PageFlipKey("book-1", "abc").indexFileStem)
        assertEquals(PageFlipKey("book-1", hash), pageFlipKey("book-1", base))
    }

    @Test
    fun upsertSortsDeduplicatesAndPersistsAcrossInstances() {
        val key = PageFlipKey("book-a", "style-1")
        val store = newStore()
        store.upsertEntry(key, entry(page = 2, title = "旧标题", updated = 10L))
        store.upsertEntry(key, entry(page = 0, title = "序章", updated = 11L))
        store.upsertEntry(key, entry(page = 2, title = "新标题", updated = 12L), totalPages = 5)

        val snapshot = store.snapshot(key)
        assertEquals(listOf(0, 2), snapshot.entries.map { it.pageIndex })
        assertEquals("新标题", snapshot.entry(2)?.chapterTitle)
        assertEquals(5, snapshot.totalPages)
        assertEquals(5, snapshot.pageCount)
        assertNull(snapshot.entry(1))

        val reopened = newStore()
        val persisted = reopened.snapshot(key)
        assertEquals(listOf(0, 2), persisted.entries.map { it.pageIndex })
        assertEquals("新标题", persisted.entry(2)?.chapterTitle)
        assertEquals(5, persisted.totalPages)
        assertEquals("epubcfi(/6/4!/4/2)", persisted.entry(2)?.locator)
        assertNull(reopened.lastError)
    }

    @Test
    fun styleHashesAreIsolatedAndOldStylesAreInvalidated() {
        val bookId = "book-style"
        val store = newStore()
        val oldKey = PageFlipKey(bookId, "hash-old")
        val newKey = PageFlipKey(bookId, "hash-new")
        store.upsertEntry(oldKey, entry(page = 0, title = "旧样式页"))
        store.upsertEntry(newKey, entry(page = 0, title = "新样式页"))
        assertEquals("旧样式页", store.entry(oldKey, 0)?.chapterTitle)
        assertEquals("新样式页", store.entry(newKey, 0)?.chapterTitle)

        val removed = store.invalidateOtherStyles(bookId, keepStyleHash = "hash-new")
        assertEquals(1, removed)
        assertTrue(store.entries(oldKey).isEmpty())
        assertEquals("新样式页", store.entry(newKey, 0)?.chapterTitle)
        assertEquals(0, store.invalidateOtherStyles(bookId, keepStyleHash = "hash-new"))
    }

    @Test
    fun deleteBookRemovesEveryStyleSnapshot() {
        val store = newStore()
        store.upsertEntry(PageFlipKey("book-del", "s1"), entry(page = 0))
        store.upsertEntry(PageFlipKey("book-del", "s2"), entry(page = 0))
        store.upsertEntry(PageFlipKey("book-keep", "s1"), entry(page = 0))
        assertEquals(2, store.deleteBook("book-del"))
        assertTrue(store.entries(PageFlipKey("book-del", "s1")).isEmpty())
        assertTrue(store.entries(PageFlipKey("book-del", "s2")).isEmpty())
        assertFalse(store.entries(PageFlipKey("book-keep", "s1")).isEmpty())
    }

    @Test
    fun memoryCacheKeepsOnlyMostRecentSnapshots() {
        val store = newStore(maxMemory = 2)
        val k1 = PageFlipKey("book-1", "s")
        val k2 = PageFlipKey("book-2", "s")
        val k3 = PageFlipKey("book-3", "s")
        store.upsertEntry(k1, entry(page = 0))
        store.upsertEntry(k2, entry(page = 0))
        assertEquals(2, store.memoryCacheSize)
        store.snapshot(k1) // 访问命中，k2 成为最久未用
        store.upsertEntry(k3, entry(page = 0))
        assertEquals(2, store.memoryCacheSize)
        // k1 仍在内存与磁盘；被淘汰的 k2 仍可从磁盘读回
        assertEquals(0, store.entry(k1, 0)?.pageIndex)
        assertEquals(0, store.entry(k2, 0)?.pageIndex)
        assertEquals(2, store.memoryCacheSize)
        store.trimMemory()
        assertEquals(0, store.memoryCacheSize)
        assertEquals(0, store.entry(k3, 0)?.pageIndex)
    }

    @Test
    fun snapshotCodecRoundTripsSpecialCharactersAndNulls() {
        val key = PageFlipKey("book-codec", "style-x")
        val trickyTitle = "第一章\t带制表符\n与换行 · 繁简混排"
        val store = newStore()
        val saved = store.upsertEntries(
            key,
            listOf(
                PageFlipEntry(0, trickyTitle, null, 0, null, 100L),
                PageFlipEntry(
                    pageIndex = 3,
                    chapterTitle = "",
                    locator = "epubcfi(/6/8!/4/2/1:0)",
                    charOffset = 2048,
                    thumbnailPath = "/data/user/0/app/files/pageflip/thumbs/a/0.webp",
                    updatedAt = 200L
                )
            ),
            totalPages = 9
        )
        val reopened = newStore().snapshot(key)
        assertEquals(saved.entries, reopened.entries)
        assertEquals(9, reopened.totalPages)
        assertNull(reopened.entry(0)?.locator)
        assertNull(reopened.entry(0)?.thumbnailPath)
        assertEquals(trickyTitle, reopened.entry(0)?.chapterTitle)
        assertEquals("", reopened.entry(3)?.chapterTitle)
        assertEquals("/data/user/0/app/files/pageflip/thumbs/a/0.webp", reopened.entry(3)?.thumbnailPath)
    }

    @Test
    fun removeEntryDeletesPageFromSnapshot() {
        val key = PageFlipKey("book-remove", "s")
        val store = newStore()
        store.upsertEntries(key, listOf(entry(page = 0), entry(page = 1)))
        store.removeEntry(key, 0)
        assertEquals(listOf(1), store.entries(key).map { it.pageIndex })
        assertEquals(listOf(1), newStore().entries(key).map { it.pageIndex })
    }

    @Test
    fun genericLruCacheEvictsByWeightAndRejectsOversize() {
        val cache = PageFlipLruCache<String, String>(maxWeight = 10L) { _, value -> value.length.toLong() }
        cache.put("a", "12345")
        cache.put("b", "67890")
        assertEquals(10L, cache.weight)
        cache.get("a")
        cache.put("c", "xyz")
        assertEquals(listOf("a", "c"), cache.keysSnapshot())
        assertEquals(8L, cache.weight)
        assertNull(cache.put("big", "12345678901"))
        assertEquals(listOf("a", "c"), cache.keysSnapshot())
        assertEquals("12345", cache.get("a"))
        assertEquals(listOf("c", "a"), cache.keysSnapshot())
        cache.remove("a")
        assertEquals(3L, cache.weight)
        cache.clear()
        assertEquals(0, cache.size)
        assertEquals(0L, cache.weight)
    }
}
