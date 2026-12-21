package app.shufang.reader.data.backup

import android.app.Application
import androidx.room.Room
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.data.local.database.AppDatabase
import app.shufang.reader.data.sync.SyncIdentityStore
import app.shufang.reader.shufang.feature.webbookmark.WebBookmarkEntity
import app.shufang.reader.translation.TranslationTokenStore
import app.shufang.reader.tts.ExternalTtsTokenStore
import app.shufang.reader.util.markdown.MarkdownTaskStateStore
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PortableWebBookmarkBackupTest {
    private fun entity(url: String, title: String, updatedAt: Long, id: Long = 0L) = WebBookmarkEntity(
        id = id,
        url = url,
        title = title,
        description = "desc",
        imageUrl = "https://example.com/img.png",
        siteName = "Example",
        faviconUrl = "https://example.com/favicon.ico",
        domain = "example.com",
        readState = "READING",
        createdAt = updatedAt,
        updatedAt = updatedAt,
        lastOpenedAt = updatedAt,
        fetchError = null
    )

    private fun manager(context: Application, db: AppDatabase) = PortableSnapshotManager(
        context, db, DataStoreManager(context), SyncIdentityStore(db.syncStateDao()),
        ExternalTtsTokenStore(context), TranslationTokenStore(context)
    )

    @Test
    fun webBookmarksAndTaskStatesRoundTripAndRestoreWithReplace() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val first = entity("https://example.com/a", "标题 A", 100L)
            val second = entity("https://example.com/b", "标题 B", 200L)
            db.webBookmarkDao().upsert(first)
            db.webBookmarkDao().upsert(second)
            MarkdownTaskStateStore.save(context, "book-1", mapOf("t:任务甲#0" to true, "t:任务乙#0" to false))

            val captured = PortableSnapshot.fromJson(manager(context, db).capture(includeBookFiles = false).snapshot.toJson())
            assertEquals(2, captured.webBookmarks.size)
            assertEquals(setOf("https://example.com/a", "https://example.com/b"), captured.webBookmarks.map { it.url }.toSet())
            assertEquals(mapOf("t:任务甲#0" to true, "t:任务乙#0" to false), captured.markdownTaskStates?.get("book-1"))

            // Old backups without the new fields still load cleanly.
            val legacyJson = JSONObject(captured.toJson()).apply {
                put("schemaVersion", 1)
                remove("webBookmarks")
                remove("markdownTaskStates")
            }
            val legacy = PortableSnapshot.fromJson(legacyJson.toString())
            assertTrue(legacy.webBookmarks.isEmpty())
            assertNull(legacy.markdownTaskStates)

            // replace=true clears local extra cards and restores the backup's cards and task states.
            db.webBookmarkDao().upsert(entity("https://local.extra/x", "本地多余", 300L))
            MarkdownTaskStateStore.save(context, "book-1", mapOf("t:旧任务#0" to true))
            manager(context, db).apply(captured, emptyMap(), replace = true, replaceAssetDirectories = false)
            val restored = db.webBookmarkDao().getAll()
            assertEquals(setOf("https://example.com/a", "https://example.com/b"), restored.map { it.url }.toSet())
            assertEquals(mapOf("t:任务甲#0" to true, "t:任务乙#0" to false), MarkdownTaskStateStore.load(context, "book-1"))

            // merge（replace=false）按 URL 与 updatedAt 取新，不新增重复卡片。
            db.webBookmarkDao().upsert(entity("https://example.com/a", "本地未更新", 100L))
            val newer = captured.copy(
                webBookmarks = captured.webBookmarks.map {
                    if (it.url == "https://example.com/a") it.copy(title = "远端新标题", updatedAt = 500L) else it
                }
            )
            manager(context, db).apply(newer, emptyMap(), replace = false, replaceAssetDirectories = false)
            assertEquals(2, db.webBookmarkDao().getAll().size)
            assertEquals("远端新标题", db.webBookmarkDao().findByUrl("https://example.com/a")?.title)
        } finally {
            db.close()
        }
    }

    @Test
    fun taskStateStoreIsContentKeyedAndClearsOnBookDelete() {
        val context = RuntimeEnvironment.getApplication()
        MarkdownTaskStateStore.save(context, "book-x", mapOf("t:第一条#0" to true, "legacy:1" to false))
        assertEquals(mapOf("t:第一条#0" to true), MarkdownTaskStateStore.load(context, "book-x"))
        MarkdownTaskStateStore.clear(context, "book-x")
        assertTrue(MarkdownTaskStateStore.load(context, "book-x").isEmpty())
    }

    @Test
    fun mergerKeepsNewestBookmarkPerUrlAndUnionsTaskStates() {
        val local = PortableSnapshot(
            createdAt = 10L,
            sourceDeviceId = "device-a",
            preferences = emptyList(),
            books = emptyList(),
            folders = emptyList(),
            bookFolderLinks = emptyList(),
            tags = emptyList(),
            bookTagLinks = emptyList(),
            readingRecords = emptyList(),
            bookmarks = emptyList(),
            notes = emptyList(),
            tombstones = emptyList(),
            assets = emptyList(),
            webBookmarks = listOf(entity("https://example.com/a", "本地", 100L)),
            markdownTaskStates = mapOf("book-1" to mapOf("t:a#0" to true))
        )
        val remote = local.copy(
            sourceDeviceId = "device-b",
            webBookmarks = listOf(
                entity("https://example.com/a", "远端更新", 200L),
                entity("https://example.com/b", "远端新增", 150L)
            ),
            markdownTaskStates = mapOf("book-1" to mapOf("t:b#0" to true), "book-2" to mapOf("t:c#0" to true))
        )
        val merged = PortableSnapshotMerger.merge(local, remote)
        assertEquals(
            mapOf("https://example.com/a" to "远端更新", "https://example.com/b" to "远端新增"),
            merged.webBookmarks.associate { it.url to it.title }
        )
        assertEquals(
            mapOf("t:a#0" to true, "t:b#0" to true),
            merged.markdownTaskStates?.get("book-1")
        )
        assertEquals(mapOf("t:c#0" to true), merged.markdownTaskStates?.get("book-2"))
    }
}
