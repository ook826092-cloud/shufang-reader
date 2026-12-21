package app.shufang.reader.shufang.feature.webbookmark

// Modified by 随身书房 (2026-12-21): M2-A —— OG 网页收藏数据仓库（Room + OpenGraphFetcher）。
// 唯一写入入口：分享链接 / 收藏页粘贴链接 / 刷新卡片都走 ingestUrl / refresh，URL 唯一索引去重。

import app.shufang.reader.data.local.dao.SyncStateDao
import app.shufang.reader.data.local.dao.WebBookmarkDao
import app.shufang.reader.data.local.entity.SyncTombstoneEntity
import app.shufang.reader.data.sync.SyncIdentityStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class WebBookmarkRepository @Inject constructor(
    private val dao: WebBookmarkDao,
    private val fetcher: OpenGraphFetcher,
    private val syncStateDao: SyncStateDao,
    private val syncIdentityStore: SyncIdentityStore
) {
    /** 收藏卡片墙数据源，按收藏时间倒序。 */
    val bookmarks: Flow<List<WebBookmarkEntity>> = dao.observeAll()

    /**
     * 从分享文本或原始网址抓取 OG 卡片并入库。
     * 同一 URL 命中已有记录时保留原 id / 收藏时间，只刷新元数据。
     */
    suspend fun ingestUrl(rawInput: String): WebBookmarkShareUiState {
        val candidate = SharedTextUrlExtractor.extractFirst(rawInput)
            ?: rawInput.trim().takeIf { it.isNotEmpty() }
            ?: return WebBookmarkShareUiState.Failed(
                url = null,
                reason = OpenGraphFailureReason.INVALID_URL,
                message = "没有找到可抓取的 http/https 链接"
            )
        return when (val result = fetcher.fetchAsync(candidate)) {
            is OpenGraphFetchResult.Success -> {
                val preview = result.preview
                val existing = dao.findByUrl(preview.url)
                val entity = preview.toEntity(existing)
                val rowId = dao.upsert(entity)
                val saved = entity.copy(id = if (entity.id == 0L) rowId else entity.id)
                WebBookmarkShareUiState.Ready(saved.toUiModel(), reusedExisting = existing != null)
            }
            is OpenGraphFetchResult.Failure -> WebBookmarkShareUiState.Failed(
                url = result.url.takeIf { it.isNotBlank() },
                reason = result.reason,
                message = result.message
            )
        }
    }

    /** 重新抓取已有卡片；失败时保留旧元数据并写入 fetchError。 */
    suspend fun refresh(id: Long): WebBookmarkShareUiState {
        val existing = dao.getById(id)
            ?: return WebBookmarkShareUiState.Failed(null, OpenGraphFailureReason.UNEXPECTED, "卡片已不存在")
        return when (val result = fetcher.fetchAsync(existing.url)) {
            is OpenGraphFetchResult.Success -> {
                val entity = result.preview.toEntity(existing)
                val rowId = dao.upsert(entity)
                val saved = entity.copy(id = if (entity.id == 0L) rowId else entity.id)
                WebBookmarkShareUiState.Ready(saved.toUiModel(), reusedExisting = true)
            }
            is OpenGraphFetchResult.Failure -> {
                dao.setFetchError(id, result.message, System.currentTimeMillis())
                WebBookmarkShareUiState.Failed(existing.url, result.reason, result.message)
            }
        }
    }

    suspend fun markOpened(id: Long) {
        val now = System.currentTimeMillis()
        dao.markOpened(id, WebBookmarkReadingState.READING.stored, now, now)
    }

    /** 切换「喜欢」并刷新 updatedAt，保证备份 / WebDAV 以最新时间戳合并。 */
    suspend fun toggleFavorite(id: Long) {
        dao.toggleFavorite(id, System.currentTimeMillis())
    }

    /** 删除网页收藏；同时写入 `web_bookmark` 删除墓碑，避免 WebDAV 合并时被远端旧快照复活。 */
    suspend fun delete(id: Long) {
        val existing = dao.getById(id)
        if (existing != null) {
            syncStateDao.upsertTombstones(
                listOf(
                    SyncTombstoneEntity(
                        namespace = WEB_BOOKMARK_TOMBSTONE_NAMESPACE,
                        itemId = existing.url,
                        deletedAt = System.currentTimeMillis(),
                        deviceId = syncIdentityStore.deviceId()
                    )
                )
            )
        }
        dao.deleteById(id)
    }
}
