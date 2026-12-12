package com.huangder.lumibooks.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.huangder.lumibooks.data.local.dao.BookDao
import com.huangder.lumibooks.data.local.dao.BookmarkDao
import com.huangder.lumibooks.data.local.dao.FolderDao
import com.huangder.lumibooks.data.local.dao.NoteDao
import com.huangder.lumibooks.data.local.dao.PersonalDictionaryDao
import com.huangder.lumibooks.data.local.dao.AnnotationTagDao
import com.huangder.lumibooks.data.local.dao.ReadingRecordDao
import com.huangder.lumibooks.data.local.dao.TagDao
import com.huangder.lumibooks.data.local.dao.TagGroupDao
import com.huangder.lumibooks.data.local.entity.TagGroupEntity
import com.huangder.lumibooks.data.local.dao.SyncStateDao
import com.huangder.lumibooks.data.local.entity.BookTagCrossRefEntity
import com.huangder.lumibooks.data.local.entity.BookEntity
import com.huangder.lumibooks.data.local.entity.BookmarkEntity
import com.huangder.lumibooks.data.local.entity.BookFolderCrossRefEntity
import com.huangder.lumibooks.data.local.entity.FolderEntity
import com.huangder.lumibooks.data.local.entity.NoteEntity
import com.huangder.lumibooks.data.local.entity.PersonalDictionaryEntryEntity
import com.huangder.lumibooks.data.local.entity.AnnotationTagEntity
import com.huangder.lumibooks.data.local.entity.ReadingRecordEntity
import com.huangder.lumibooks.data.local.entity.TagEntity
import com.huangder.lumibooks.data.local.entity.SyncStateEntity
import com.huangder.lumibooks.data.local.entity.SyncTombstoneEntity
import com.huangder.lumibooks.data.local.entity.HighlightRuleEntity
import com.huangder.lumibooks.data.local.entity.BookHighlightRuleStateEntity
import com.huangder.lumibooks.data.local.entity.BookHighlightSettingsEntity
import com.huangder.lumibooks.data.local.entity.HighlightRuleExclusionEntity
import com.huangder.lumibooks.data.local.dao.HighlightRuleDao
import com.huangder.lumibooks.data.local.dao.ReadingJournalDao
import com.huangder.lumibooks.data.local.entity.ReadingJournalEventEntity
import com.huangder.lumibooks.data.local.dao.VocabularyDao
import com.huangder.lumibooks.data.local.entity.VocabularyWordEntity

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
        com.huangder.lumibooks.data.local.entity.SpaceReflectionEntity::class,
        com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity::class
    ],
    version = 32,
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
    abstract fun spaceReflectionDao(): com.huangder.lumibooks.data.local.dao.SpaceReflectionDao
    abstract fun spaceWallDao(): com.huangder.lumibooks.data.local.dao.SpaceWallDao
}
