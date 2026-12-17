package com.huangder.lumibooks.di

import com.huangder.lumibooks.reading.ReadingActivityTracker
import android.content.Context
import androidx.room.Room
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.data.local.dao.BookDao
import com.huangder.lumibooks.data.local.dao.BookmarkDao
import com.huangder.lumibooks.data.local.dao.FolderDao
import com.huangder.lumibooks.data.local.dao.NoteDao
import com.huangder.lumibooks.data.local.dao.PersonalDictionaryDao
import com.huangder.lumibooks.data.local.dao.ReadingRecordDao
import com.huangder.lumibooks.data.local.dao.TagDao
import com.huangder.lumibooks.data.local.dao.SyncStateDao
import com.huangder.lumibooks.data.local.dao.HighlightRuleDao
import com.huangder.lumibooks.data.local.database.AppDatabase
import com.huangder.lumibooks.data.local.database.DatabaseMigrations
import com.huangder.lumibooks.data.repository.BookRepositoryImpl
import com.huangder.lumibooks.data.repository.FolderRepositoryImpl
import com.huangder.lumibooks.data.repository.ReadingRepositoryImpl
import com.huangder.lumibooks.data.repository.TagRepositoryImpl
import com.huangder.lumibooks.data.repository.HighlightRuleRepositoryImpl
import com.huangder.lumibooks.domain.repository.BookRepository
import com.huangder.lumibooks.domain.repository.FolderRepository
import com.huangder.lumibooks.domain.repository.ReadingRepository
import com.huangder.lumibooks.domain.repository.TagRepository
import com.huangder.lumibooks.domain.repository.HighlightRuleRepository
import com.huangder.lumibooks.tts.TtsController
import com.huangder.lumibooks.tts.TtsEngine
import com.huangder.lumibooks.tts.ExternalTtsEngine
import com.huangder.lumibooks.tts.TtsTextExtractor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import com.huangder.lumibooks.util.diagnostics.DefaultDiagnosticLogger
import com.huangder.lumibooks.util.diagnostics.DefaultDiagnosticSessionManager
import com.huangder.lumibooks.util.diagnostics.DiagnosticLogger
import com.huangder.lumibooks.util.diagnostics.DiagnosticSessionManager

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
            DatabaseMigrations.MIGRATION_32_33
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
    fun provideReadingJournalDao(database: AppDatabase): com.huangder.lumibooks.data.local.dao.ReadingJournalDao =
        database.readingJournalDao()

    @Provides
    @Singleton
    fun provideVocabularyDao(database: AppDatabase): com.huangder.lumibooks.data.local.dao.VocabularyDao =
        database.vocabularyDao()

    @Provides
    @Singleton
    fun providePersonalDictionaryDao(database: AppDatabase): PersonalDictionaryDao =
        database.personalDictionaryDao()

    @Provides
    @Singleton
    fun provideSpaceReflectionDao(database: AppDatabase): com.huangder.lumibooks.data.local.dao.SpaceReflectionDao =
        database.spaceReflectionDao()

    @Provides
    @Singleton
    fun provideSpaceWallDao(database: AppDatabase): com.huangder.lumibooks.data.local.dao.SpaceWallDao =
        database.spaceWallDao()

    @Provides
    @Singleton
    fun provideHighlightRuleRepository(
        dao: HighlightRuleDao,
        noteDao: NoteDao,
        database: AppDatabase,
        syncIdentityStore: com.huangder.lumibooks.data.sync.SyncIdentityStore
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
    fun provideBookRepository(
        bookDao: BookDao,
        database: AppDatabase,
        syncIdentityStore: com.huangder.lumibooks.data.sync.SyncIdentityStore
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
        syncIdentityStore: com.huangder.lumibooks.data.sync.SyncIdentityStore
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
        syncIdentityStore: com.huangder.lumibooks.data.sync.SyncIdentityStore
    ): TagRepository {
        return TagRepositoryImpl(tagDao, database.syncStateDao(), syncIdentityStore)
    }

    @Provides
    @Singleton
    fun provideFolderRepository(
        folderDao: FolderDao,
        database: AppDatabase,
        syncIdentityStore: com.huangder.lumibooks.data.sync.SyncIdentityStore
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
