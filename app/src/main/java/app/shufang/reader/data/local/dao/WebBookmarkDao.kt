package app.shufang.reader.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.shufang.reader.shufang.feature.webbookmark.WebBookmarkEntity
import kotlinx.coroutines.flow.Flow

/** 网页收藏（OG 卡片）的唯一数据访问层。表 `web_bookmarks` 在 MIGRATION_34_35 创建。 */
@Dao
interface WebBookmarkDao {
    @Query("SELECT * FROM web_bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<WebBookmarkEntity>>

    @Query("SELECT * FROM web_bookmarks ORDER BY createdAt DESC")
    suspend fun getAll(): List<WebBookmarkEntity>

    @Query("SELECT * FROM web_bookmarks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): WebBookmarkEntity?

    @Query("SELECT * FROM web_bookmarks WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): WebBookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WebBookmarkEntity): Long

    @Query("DELETE FROM web_bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "UPDATE web_bookmarks SET isFavorite = CASE WHEN isFavorite = 1 THEN 0 ELSE 1 END, " +
            "updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun toggleFavorite(id: Long, updatedAt: Long)

    @Query("DELETE FROM web_bookmarks")
    suspend fun clearAll()

    @Query(
        "UPDATE web_bookmarks SET readState = :state, lastOpenedAt = :openedAt, updatedAt = :updatedAt " +
            "WHERE id = :id"
    )
    suspend fun markOpened(id: Long, state: String, openedAt: Long, updatedAt: Long)

    @Query("UPDATE web_bookmarks SET fetchError = :error, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setFetchError(id: Long, error: String?, updatedAt: Long)
}
