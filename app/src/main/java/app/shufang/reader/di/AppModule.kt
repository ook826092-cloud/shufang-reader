package app.shufang.reader.di

import app.shufang.reader.reading.ReadingActivityTracker
import android.content.Context
import androidx.room.Room
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.data.local.dao.BookDao
import app.shufang.reader.data.local.dao.BookmarkDao
import app.shufang.reader.data.local.dao.FolderDao
import app.shufang.reader.data.local.dao.NoteDao
import app.shufang.reader.data.local.dao.PersonalDictionaryDao
import app.shufang.reader.data.local.dao.ReadingRecordDao
import app.shufang.reader.data.local.dao.TagDao
import app.shufang.reader.data.local.dao.SyncStateDao
import app.shufang.reader.data.local.dao.WebBookmarkDao
import app.shufang.reader.data.local.dao.HighlightRuleDao
import app.shufang.reader.data.local.database.AppDatabase
import app.shufang.reader.data.local.database.DatabaseMigrations
import app.shufang.reader.data.repository.BookRepositoryImpl
import app.shufang.reader.data.repository.FolderRepositoryImpl
import app.shufang.reader.data.repository.ReadingRepositoryImpl
import app.shufang.reader.data.repository.TagRepositoryImpl
import app.shufang.reader.data.repository.HighlightRuleRepositoryImpl
import app.shufang.reader.domain.repository.BookRepository
import app.shufang.reader.domain.repository.FolderRepository
import app.shufang.reader.domain.repository.ReadingRepository
import app.shufang.reader.domain.repository.TagRepository
import app.shufang.reader.domain.repository.HighlightRuleRepository
import app.shufang.reader.tts.TtsController
import app.shufang.reader.tts.TtsEngine
import app.shufang.reader.tts.ExternalTtsEngine
import app.shufang.reader.tts.TtsTextExtractor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import app.shufang.reader.util.diagnostics.DefaultDiagnosticLogger
import app.shufang.reader.util.diagnostics.DefaultDiagnosticSessionManager
import app.shufang.reader.util.diagnostics.DiagnosticLogger
import app.shufang.reader.util.diagnostics.DiagnosticSessionManager

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDiagnosticLogger(logger: DefaultDiagnosticLogger): DiagnosticLogger = logger

    @Provides
    @Singleton
    fun provideDiagnosticSessionManager(manager: DefaultDiagnosticSessionManager): DiagnosticSessionManager = manager

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "ebook_reader_database"
        ).addMigrations(
            DatabaseMigrations.MIGRATION_1_2,
            DatabaseMigrations.MIGRATION_2_3,
            DatabaseMigrations.MIGRATION_3_4,
            DatabaseMigrations.MIGRATION_4_5,
            DatabaseMigrations.MIGRATION_5_6,
            DatabaseMigrations.MIGRATION_6_7,
            DatabaseMigrations.MIGRATION_7_8,
            DatabaseMigrations.MIGRATION_8_9,
            DatabaseMigrations.MIGRATION_9_10,
            DatabaseMigrations.MIGRATION_10_11,
            DatabaseMigrations.MIGRATION_11_12,
            DatabaseMigrations.MIGRATION_12_13,
            DatabaseMigrations.MIGRATION_13_14,
            DatabaseMigrations.MIGRATION_14_15,
            DatabaseMigrations.MIGRATION_15_16,
            DatabaseMigrations.MIGRATION_16_17,
            DatabaseMigrations.MIGRATION_17_18,
            DatabaseMigrations.MIGRATION_18_19,
            DatabaseMigrations.MIGRATION_19_20,
            DatabaseMigrations.MIGRATION_20_21,
            DatabaseMigrations.MIGRATION_21_22,
            DatabaseMigrations.MIGRATION_22_23,
            DatabaseMigrations.MIGRATION_23_24,
            DatabaseMigrations.MIGRATION_24_25,
            DatabaseMigrations.MIGRATION_25_26,
            DatabaseMigrations.MIGRATION_26_27,
            DatabaseMigrations.MIGRATION_27_28,
            DatabaseMigrations.MIGRATION_28_29,
            DatabaseMigrations.MIGRATION_29_30,
            DatabaseMigrations.MIGRATION_30_31,
            DatabaseMigrations.MIGRATION_31_32,
            DatabaseMigrations.MIGRATION_32_33,
            DatabaseMigrations.MIGRATION_33_34,
            DatabaseMigrations.MIGRATION_34_35,
            DatabaseMigrations.MIGRATION_35_36
        )
            .build()
    }

    @Provides
    @Singleton
    fun provideBookDao(database: AppDatabase): BookDao {
        return database.bookDao()
    }

    @Provides
    @Singleton
    fun provideReadingRecordDao(database: AppDatabase): ReadingRecordDao {
        return database.readingRecordDao()
    }

    @Provides
    @Singleton
    fun provideBookmarkDao(database: AppDatabase): BookmarkDao {
        return database.bookmarkDao()
    }

    @Provides
    @Singleton
    fun provideNoteDao(database: AppDatabase): NoteDao {
        return database.noteDao()
    }

    @Provides
    @Singleton
    fun provideHighlightRuleDao(database: AppDatabase): HighlightRuleDao = database.highlightRuleDao()

    @Provides
    @Singleton
    fun provideReadingJournalDao(database: AppDatabase): app.shufang.reader.data.local.dao.ReadingJournalDao =
        database.readingJournalDao()

    @Provides
    @Singleton
    fun provideVocabularyDao(database: AppDatabase): app.shufang.reader.data.local.dao.VocabularyDao =
        database.vocabularyDao()

    @Provides
    @Singleton
    fun providePersonalDictionaryDao(database: AppDatabase): PersonalDictionaryDao =
        database.personalDictionaryDao()

    @Provides
    @Singleton
    fun provideHighlightRuleRepository(
        dao: HighlightRuleDao,
        noteDao: NoteDao,
        database: AppDatabase,
        syncIdentityStore: app.shufang.reader.data.sync.SyncIdentityStore
    ): HighlightRuleRepository = HighlightRuleRepositoryImpl(dao, noteDao, database, syncIdentityStore)

    @Provides
    @Singleton
    fun provideTagDao(database: AppDatabase): TagDao {
        return database.tagDao()
    }

    @Provides
    @Singleton
    fun provideSyncStateDao(database: AppDatabase): SyncStateDao = database.syncStateDao()

    @Provides
    @Singleton
    fun provideFolderDao(database: AppDatabase): FolderDao = database.folderDao()

    @Provides
    @Singleton
    fun provideWebBookmarkDao(database: AppDatabase): WebBookmarkDao = database.webBookmarkDao()

    @Provides
    @Singleton
    fun provideSsrfGuard(): app.shufang.reader.shufang.net.SsrfGuard =
        app.shufang.reader.shufang.net.SsrfGuard()

    @Provides
    @Singleton
    fun provideOpenGraphFetcher(
        guard: app.shufang.reader.shufang.net.SsrfGuard
    ): app.shufang.reader.shufang.feature.webbookmark.OpenGraphFetcher =
        app.shufang.reader.shufang.feature.webbookmark.OpenGraphFetcher(guard)

    @Provides
    @Singleton
    fun provideWebClipperService(
        guard: app.shufang.reader.shufang.net.SsrfGuard
    ): app.shufang.reader.shufang.feature.webclipper.WebClipperService =
        app.shufang.reader.shufang.feature.webclipper.WebClipperService(guard = guard)

    @Provides
    @Singleton
    fun provideBookRepository(
        bookDao: BookDao,
        database: AppDatabase,
        syncIdentityStore: app.shufang.reader.data.sync.SyncIdentityStore
    ): BookRepository {
        return BookRepositoryImpl(bookDao, database.syncStateDao(), syncIdentityStore)
    }

    @Provides
    @Singleton
    fun provideReadingRepository(
        readingRecordDao: ReadingRecordDao,
        bookmarkDao: BookmarkDao,
        noteDao: NoteDao,
        database: AppDatabase,
        syncIdentityStore: app.shufang.reader.data.sync.SyncIdentityStore
    ): ReadingRepository {
        return ReadingRepositoryImpl(
            readingRecordDao,
            bookmarkDao,
            noteDao,
            database.syncStateDao(),
            syncIdentityStore,
            database
        )
    }

    @Provides
    @Singleton
    fun provideTagRepository(
        tagDao: TagDao,
        database: AppDatabase,
        syncIdentityStore: app.shufang.reader.data.sync.SyncIdentityStore
    ): TagRepository {
        return TagRepositoryImpl(tagDao, database.syncStateDao(), syncIdentityStore)
    }

    @Provides
    @Singleton
    fun provideFolderRepository(
        folderDao: FolderDao,
        database: AppDatabase,
        syncIdentityStore: app.shufang.reader.data.sync.SyncIdentityStore
    ): FolderRepository = FolderRepositoryImpl(folderDao, database.syncStateDao(), syncIdentityStore)

    @Provides
    @Singleton
    fun provideDataStoreManager(@ApplicationContext context: Context): DataStoreManager {
        return DataStoreManager(context)
    }

    @Provides
    @Singleton
    fun provideTtsEngine(@ApplicationContext context: Context): TtsEngine {
        return TtsEngine(context)
    }

    @Provides
    @Singleton
    fun provideTtsTextExtractor(): TtsTextExtractor {
        return TtsTextExtractor()
    }

    @Provides
    @Singleton
    fun provideTtsController(
        systemTtsEngine: TtsEngine,
        externalTtsEngine: ExternalTtsEngine,
        textExtractor: TtsTextExtractor,
        dataStoreManager: DataStoreManager,
        activityTracker: ReadingActivityTracker
    ): TtsController {
        return TtsController(systemTtsEngine, externalTtsEngine, textExtractor, dataStoreManager, activityTracker::setListeningBook)
    }
}
