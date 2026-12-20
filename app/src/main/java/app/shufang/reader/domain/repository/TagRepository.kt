package app.shufang.reader.domain.repository

import app.shufang.reader.domain.model.BookTagLink
import app.shufang.reader.domain.model.LibraryTag
import kotlinx.coroutines.flow.Flow

interface TagRepository {
    fun getAllTags(): Flow<List<LibraryTag>>
    fun getAllBookTagLinks(): Flow<List<BookTagLink>>
    /** Labels are flat; parentId is accepted for source compatibility with older callers. */
    suspend fun createAndAssignTag(bookId: String, rawName: String, parentId: String? = null): LibraryTag?
    suspend fun assignTag(bookId: String, tagId: String)
    suspend fun removeTagFromBook(bookId: String, tagId: String)
    suspend fun renameTag(tagId: String, rawName: String): Boolean
    suspend fun deleteTag(tagId: String, deleteChildren: Boolean = false)
}
