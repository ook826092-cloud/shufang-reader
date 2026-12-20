package app.shufang.reader.domain.repository

import app.shufang.reader.domain.model.ActivityDuration
import app.shufang.reader.data.local.dao.BookDuration
import app.shufang.reader.domain.model.AnnotationEditPlan
import app.shufang.reader.domain.model.Bookmark
import app.shufang.reader.domain.model.DailyTotal
import app.shufang.reader.domain.model.Note
import app.shufang.reader.domain.model.ReadingRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import app.shufang.reader.domain.model.ReadingDayActivity
import app.shufang.reader.domain.model.ReadingBookActivity
import app.shufang.reader.domain.model.aggregateReadingDays
import app.shufang.reader.domain.model.aggregateReadingBooks

interface ReadingRepository {
    fun getDailyActivity(startDate: String, endDate: String): Flow<List<ReadingDayActivity>> =
        getRecordsBetweenDates(startDate, endDate).map(::aggregateReadingDays)
    fun getBookActivity(startDate: String, endDate: String): Flow<List<ReadingBookActivity>> =
        getRecordsBetweenDates(startDate, endDate).map(::aggregateReadingBooks)
    fun getBookDailyActivity(bookId: String): Flow<List<ReadingDayActivity>> =
        getRecordsBetweenDates("1970-01-01", "9999-12-31").map { rows -> aggregateReadingDays(rows.filter { it.bookId == bookId }) }
    suspend fun appendActivityDuration(bookId: String, date: String, readingDuration: Long, listeningDuration: Long, startTime: Long, endTime: Long)
    fun getActivityDurationByBookId(bookId: String): Flow<ActivityDuration>
    fun getActivityDurationBetweenDates(startDate: String, endDate: String): Flow<ActivityDuration>

    fun getRecordsByDate(date: String): Flow<List<ReadingRecord>>
    fun getRecordsBetweenDates(startDate: String, endDate: String): Flow<List<ReadingRecord>>
    fun getTotalDurationByDate(date: String): Flow<Long?>
    fun getTotalDurationBetweenDates(startDate: String, endDate: String): Flow<Long?>
    suspend fun insertRecord(record: ReadingRecord)
    suspend fun getRecordByBookAndDate(bookId: String, date: String): ReadingRecord?
    suspend fun updateRecordDuration(recordId: Long, additionalDuration: Long, endTime: Long)
    fun getBookmarksByBookId(bookId: String): Flow<List<Bookmark>>
    /** Every book's bookmarks, newest first. */
    fun observeAllBookmarks(): Flow<List<Bookmark>>
    fun observeBookmarksCreatedBetween(startMs: Long, endMs: Long): Flow<List<Bookmark>>
    suspend fun insertBookmark(bookmark: Bookmark)
    suspend fun updateBookmark(bookmark: Bookmark)
    suspend fun updateBookmarkTags(bookmark: Bookmark, tags: List<String>)
    suspend fun deleteBookmark(bookmark: Bookmark)
    suspend fun deleteAllBookmarksByBookId(bookId: String)
    fun getNotesByBookId(bookId: String): Flow<List<Note>>
    /** Every book's highlights, underlines and notes (no ink strokes), newest first. */
    fun observeTextNotes(): Flow<List<Note>>
    fun observeTextNotesCreatedBetween(startMs: Long, endMs: Long): Flow<List<Note>>
    suspend fun insertNote(note: Note)
    suspend fun updateNote(note: Note)
    suspend fun updateNoteTags(note: Note, tags: List<String>)
    fun observeAnnotationTags(): Flow<List<String>>
    suspend fun createAnnotationTag(name: String)
    suspend fun renameAnnotationTag(old: String, new: String)
    suspend fun deleteAnnotationTag(name: String)
    suspend fun deleteNote(note: Note)
    suspend fun applyAnnotationEdit(plan: AnnotationEditPlan)
    suspend fun applyTxtResegmentation(
        bookmarkUpdates: List<Bookmark>,
        noteUpdates: List<Note>,
        noteInserts: List<Note>
    )
    suspend fun deleteAllNotesByBookId(bookId: String)
    fun getMostReadBooksBetween(startDate: String, endDate: String, limit: Int = 5): Flow<List<BookDuration>>
    fun getDailyTotalsBetween(startDate: String, endDate: String): Flow<List<DailyTotal>>
    fun getTotalDurationByBookId(bookId: String): Flow<Long?>
    fun getActiveDaysByBookId(bookId: String): Flow<Int>
}
