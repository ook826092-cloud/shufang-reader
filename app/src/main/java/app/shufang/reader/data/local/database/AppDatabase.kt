package app.shufang.reader.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import app.shufang.reader.data.local.dao.BookDao
import app.shufang.reader.data.local.dao.BookmarkDao
import app.shufang.reader.data.local.dao.FolderDao
import app.shufang.reader.data.local.dao.NoteDao
import app.shufang.reader.data.local.dao.PersonalDictionaryDao
import app.shufang.reader.data.local.dao.AnnotationTagDao
import app.shufang.reader.data.local.dao.ReadingRecordDao
import app.shufang.reader.data.local.dao.TagDao
import app.shufang.reader.data.local.dao.TagGroupDao
import app.shufang.reader.data.local.entity.TagGroupEntity
import app.shufang.reader.data.local.dao.SyncStateDao
import app.shufang.reader.data.local.entity.BookTagCrossRefEntity
import app.shufang.reader.data.local.entity.BookEntity
import app.shufang.reader.data.local.entity.BookmarkEntity
import app.shufang.reader.data.local.entity.BookFolderCrossRefEntity
import app.shufang.reader.data.local.entity.FolderEntity
import app.shufang.reader.data.local.entity.NoteEntity
import app.shufang.reader.data.local.entity.PersonalDictionaryEntryEntity
import app.shufang.reader.data.local.entity.AnnotationTagEntity
import app.shufang.reader.data.local.entity.ReadingRecordEntity
import app.shufang.reader.data.local.entity.TagEntity
import app.shufang.reader.data.local.entity.SyncStateEntity
import app.shufang.reader.data.local.entity.SyncTombstoneEntity
import app.shufang.reader.data.local.entity.HighlightRuleEntity
import app.shufang.reader.data.local.entity.BookHighlightRuleStateEntity
import app.shufang.reader.data.local.entity.BookHighlightSettingsEntity
import app.shufang.reader.data.local.entity.HighlightRuleExclusionEntity
import app.shufang.reader.data.local.dao.HighlightRuleDao
import app.shufang.reader.data.local.dao.ReadingJournalDao
import app.shufang.reader.data.local.entity.ReadingJournalEventEntity
import app.shufang.reader.data.local.dao.VocabularyDao
import app.shufang.reader.data.local.entity.VocabularyWordEntity

@Database(
    entities = [
        BookEntity::class,
        FolderEntity::class,
        BookFolderCrossRefEntity::class,
        TagEntity::class,
        TagGroupEntity::class,
        BookTagCrossRefEntity::class,
        ReadingRecordEntity::class,
        BookmarkEntity::class,
        NoteEntity::class,
        AnnotationTagEntity::class,
        SyncStateEntity::class,
        SyncTombstoneEntity::class,
        HighlightRuleEntity::class,
        BookHighlightRuleStateEntity::class,
        BookHighlightSettingsEntity::class,
        HighlightRuleExclusionEntity::class,
        ReadingJournalEventEntity::class,
        VocabularyWordEntity::class,
        PersonalDictionaryEntryEntity::class,
        app.shufang.reader.data.local.entity.SpaceReflectionEntity::class,
        app.shufang.reader.data.local.entity.SpaceWallItemEntity::class
    ],
    version = 33,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun readingRecordDao(): ReadingRecordDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun noteDao(): NoteDao
    abstract fun annotationTagDao(): AnnotationTagDao
    abstract fun tagDao(): TagDao
    abstract fun tagGroupDao(): TagGroupDao
    abstract fun folderDao(): FolderDao
    abstract fun syncStateDao(): SyncStateDao
    abstract fun highlightRuleDao(): HighlightRuleDao
    abstract fun readingJournalDao(): ReadingJournalDao
    abstract fun vocabularyDao(): VocabularyDao
    abstract fun personalDictionaryDao(): PersonalDictionaryDao
    abstract fun spaceReflectionDao(): app.shufang.reader.data.local.dao.SpaceReflectionDao
    abstract fun spaceWallDao(): app.shufang.reader.data.local.dao.SpaceWallDao
}
