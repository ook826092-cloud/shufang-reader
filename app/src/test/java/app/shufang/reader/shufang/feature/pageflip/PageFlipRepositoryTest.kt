@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.pageflip

import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** M3 第三枪：翻页快照入口 —— 元数据合并 / styleHash 切换自动失效 / conflated 队列落盘。 */
class PageFlipRepositoryTest {
    private lateinit var root: File
    private lateinit var scope: CoroutineScope
    private var now = 1_700_000_000_000L

    @Before
    fun setUp() {
        root = File(System.getProperty("java.io.tmpdir"), "shufang-pageflip-repo-${UUID.randomUUID()}")
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        now = 1_700_000_000_000L
    }

    @After
    fun tearDown() {
        scope.cancel()
        root.deleteRecursively()
    }

    private fun newRepo(): PageFlipRepository =
        PageFlipRepository(rootDir = root, scope = scope, clock = { ++now })

    @Test
    fun recordPageKeepsExistingMetadataWhenBlankFieldsArrive() = runBlocking {
        val repo = newRepo()
        val key = PageFlipKey("book-repo", "style-1")
        repo.recordPage(
            key,
            PageFlipPage(0, chapterTitle = "第一章 起风", locator = "cfi-0", charOffset = 12, totalPages = 4)
        )
        repo.recordPage(key, PageFlipPage(0, chapterTitle = "", locator = null, charOffset = 40))
        val entry = repo.entries(key).single()
        assertEquals("第一章 起风", entry.chapterTitle)
        assertEquals("cfi-0", entry.locator)
        assertEquals(40, entry.charOffset)
        assertEquals(4, repo.snapshot(key).totalPages)
        assertNull(entry.thumbnailPath)
        repo.close()
    }

    @Test
    fun switchingStyleHashAutomaticallyInvalidatesOldStyle() = runBlocking {
        val repo = newRepo()
        val oldKey = PageFlipKey("book-switch", "old-style")
        val newKey = PageFlipKey("book-switch", "new-style")
        repo.recordPage(oldKey, PageFlipPage(0, chapterTitle = "旧样式", totalPages = 2))
        assertTrue(repo.entries(oldKey).isNotEmpty())

        repo.recordPage(newKey, PageFlipPage(0, chapterTitle = "新样式", totalPages = 2))
        assertTrue(repo.entries(oldKey).isEmpty())
        assertEquals("新样式", repo.entries(newKey).single().chapterTitle)
        repo.close()
    }

    @Test
    fun onPageSettledEntryWritesThroughConflatedQueue() {
        val repo = newRepo()
        val key = PageFlipKey("book-settled", "style")
        repo.onPageSettled(
            key,
            PageFlipPage(3, chapterTitle = "第三章", locator = "cfi-3", charOffset = 300, totalPages = 8)
        )
        val entry = awaitSingleEntry(repo, key)
        assertEquals(3, entry?.pageIndex)
        assertEquals("第三章", entry?.chapterTitle)
        assertEquals("cfi-3", entry?.locator)
        assertNull(entry?.thumbnailPath)
        assertEquals(8, repo.snapshot(key).totalPages)

        repo.clearBook("book-settled")
        assertTrue(repo.entries(key).isEmpty())
        assertNull(repo.thumbnailPath(key, 3))
        repo.close()
    }

    @Test
    fun negativePageIndexIsIgnored() = runBlocking {
        val repo = newRepo()
        val key = PageFlipKey("book-negative", "style")
        repo.recordPage(key, PageFlipPage(-1, chapterTitle = "无效页"))
        assertTrue(repo.entries(key).isEmpty())
        repo.close()
    }

    private fun awaitSingleEntry(repo: PageFlipRepository, key: PageFlipKey): PageFlipEntry? {
        val deadline = System.nanoTime() + 2_000_000_000L
        while (System.nanoTime() < deadline) {
            val entry = repo.entries(key).singleOrNull()
            if (entry != null) return entry
            Thread.sleep(5)
        }
        return null
    }
}
