package app.shufang.reader.data.backup

import android.app.Application
import androidx.room.Room
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.data.local.database.AppDatabase
import app.shufang.reader.data.sync.SyncIdentityStore
import app.shufang.reader.shufang.feature.webbookmark.OpenGraphFetcher
import app.shufang.reader.shufang.feature.webbookmark.OpenGraphPreview
import app.shufang.reader.shufang.feature.webbookmark.WEB_BOOKMARK_TOMBSTONE_NAMESPACE
import app.shufang.reader.shufang.feature.webbookmark.WebBookmarkEntity
import app.shufang.reader.shufang.feature.webbookmark.WebBookmarkRepository
import app.shufang.reader.shufang.feature.webbookmark.toEntity
import app.shufang.reader.translation.TranslationTokenStore
import app.shufang.reader.tts.ExternalTtsTokenStore
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** M2 复审 C 回归：N-01 喜欢持久化 + N-02 收藏删除墓碑防 WebDAV 复活。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WebBookmarkFavoriteTombstoneTest {
    private fun repository(db: AppDatabase) = WebBookmarkRepository(
        dao = db.webBookmarkDao(),
        fetcher = OpenGraphFetcher(),
        syncStateDao = db.syncStateDao(),
        syncIdentityStore = SyncIdentityStore(db.syncStateDao())
    )

    private fun manager(context: Application, db: AppDatabase) = PortableSnapshotManager(
        context, db, DataStoreManager(context), SyncIdentityStore(db.syncStateDao()),
        ExternalTtsTokenStore(context), TranslationTokenStore(context)
    )

    private fun entity(url: String, title: String, updatedAt: Long, isFavorite: Boolean = false) =
        WebBookmarkEntity(
            url = url,
            title = title,
            description = "desc",
            imageUrl = null,
            siteName = "Example",
            faviconUrl = null,
            domain = "example.com",
            readState = "UNREAD",
            createdAt = updatedAt,
            updatedAt = updatedAt,
            lastOpenedAt = null,
            fetchError = null,
            isFavorite = isFavorite
        )

    @Test
    fun favoriteIsPersistedInRoomAndTravelsInSnapshotWithLegacyDefault() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val id = db.webBookmarkDao().upsert(entity("https://example.com/a", "A", 100L))
            val repository = repository(db)

            repository.toggleFavorite(id)
            val toggled = db.webBookmarkDao().getById(id)!!
            assertTrue(toggled.isFavorite)
            assertTrue(toggled.updatedAt > 100L)

            // 重新抓取 / 刷新元数据时不能把已存的「喜欢」冲掉。
            val preview = OpenGraphPreview(url = toggled.url, title = "新标题", domain = "example.com")
            assertTrue(preview.toEntity(existing = toggled, now = toggled.updatedAt + 10).isFavorite)

            val snapshot = manager(context, db).capture(includeBookFiles = false).snapshot
            val roundTrip = PortableSnapshot.fromJson(snapshot.toJson())
            assertTrue(roundTrip.webBookmarks.single().isFavorite)

            // 旧快照没有 isFavorite 字段时按 false 兼容读取。
            val legacyJson = JSONObject(snapshot.toJson()).apply {
                getJSONArray("webBookmarks").getJSONObject(0).remove("isFavorite")
            }
            assertFalse(PortableSnapshot.fromJson(legacyJson.toString()).webBookmarks.single().isFavorite)

            // 再次点击取消喜欢也会落库。
            repository.toggleFavorite(id)
            assertFalse(db.webBookmarkDao().getById(id)!!.isFavorite)
        } finally {
            db.close()
        }
    }

    @Test
    fun deletedBookmarkTombstonePreventsResurrectionAndNewerReAddWins() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val deviceA = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val deviceB = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val idA = deviceA.webBookmarkDao().upsert(entity("https://example.com/a", "A", 100L))
            val oldCard = deviceA.webBookmarkDao().getById(idA)!!
            repository(deviceA).delete(idA)
            assertNull(deviceA.webBookmarkDao().getById(idA))

            val tombstone = deviceA.syncStateDao().getAllTombstones().single()
            assertEquals(WEB_BOOKMARK_TOMBSTONE_NAMESPACE, tombstone.namespace)
            assertEquals(oldCard.url, tombstone.itemId)
            assertTrue(tombstone.deviceId.isNotBlank())

            // B 机仍保留旧卡片：把 A 机删除后的快照与 B 机旧快照按 WebDAV 方式合并，
            // 墓碑必须压过旧收藏；replace=false 应用时也必须真正从 B 机库里删掉。
            deviceB.webBookmarkDao().upsert(oldCard.copy(id = 0L))
            val staleOnB = manager(context, deviceB).capture(includeBookFiles = false).snapshot
            val fromA = manager(context, deviceA).capture(includeBookFiles = false).snapshot
            val merged = PortableSnapshotMerger.merge(staleOnB, fromA)
            assertTrue(merged.webBookmarks.isEmpty())
            manager(context, deviceB).apply(merged, emptyMap(), replace = false, replaceAssetDirectories = false)
            assertNull(deviceB.webBookmarkDao().findByUrl("https://example.com/a"))

            // 删除之后重新收藏（updatedAt 新于墓碑）应当复活并保留下来。
            val readded = entity("https://example.com/a", "重新收藏", tombstone.deletedAt + 1_000)
            val newerSnapshot = fromA.copy(webBookmarks = listOf(readded))
            val mergedAgain = PortableSnapshotMerger.merge(fromA, newerSnapshot)
            assertEquals(listOf("重新收藏"), mergedAgain.webBookmarks.map { it.title })
            manager(context, deviceA).apply(mergedAgain, emptyMap(), replace = false, replaceAssetDirectories = false)
            assertEquals("重新收藏", deviceA.webBookmarkDao().findByUrl("https://example.com/a")?.title)
        } finally {
            deviceA.close()
            deviceB.close()
        }
    }
}
