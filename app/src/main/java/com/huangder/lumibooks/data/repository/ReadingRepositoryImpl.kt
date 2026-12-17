package com.huangder.lumibooks.data.repository

import com.huangder.lumibooks.data.local.dao.BookDuration
import com.huangder.lumibooks.data.local.dao.BookmarkDao
import com.huangder.lumibooks.data.local.dao.NoteDao
import com.huangder.lumibooks.data.local.dao.ReadingRecordDao
import com.huangder.lumibooks.data.local.database.AppDatabase
import com.huangder.lumibooks.data.local.entity.BookmarkEntity
import com.huangder.lumibooks.data.local.entity.AnnotationTagEntity
import com.huangder.lumibooks.data.local.entity.NoteEntity
import com.huangder.lumibooks.data.local.entity.ReadingRecordEntity
import com.huangder.lumibooks.domain.model.AnnotationEditPlan
import com.huangder.lumibooks.domain.model.AnnotationTags
import com.huangder.lumibooks.domain.model.Bookmark
import com.huangder.lumibooks.domain.model.DailyTotal
import com.huangder.lumibooks.domain.model.Note
import com.huangder.lumibooks.domain.model.ReadingRecord
import com.huangder.lumibooks.domain.repository.ReadingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import androidx.room.withTransaction
import javax.inject.Inject
import java.util.UUID
import com.huangder.lumibooks.data.sync.SyncIdentityStore
import com.huangder.lumibooks.data.local.dao.SyncStateDao
import com.huangder.lumibooks.data.local.entity.SyncTombstoneEntity

class ReadingRepositoryImpl @Inject constructor(
    private val readingRecordDao: ReadingRecordDao,
    private val bookmarkDao: BookmarkDao,
    private val noteDao: NoteDao,
    private val syncStateDao: SyncStateDao,
    private val syncIdentityStore: SyncIdentityStore,
    private val database: AppDatabase
) : ReadingRepository {
    override fun getDailyActivity(startDate: String, endDate: String) = readingRecordDao.getDailyActivity(startDate, endDate)
    override fun getBookActivity(startDate: String, endDate: String) = readingRecordDao.getBookActivity(startDate, endDate)
    override fun getBookDailyActivity(bookId: String) = readingRecordDao.getBookDailyActivity(bookId)
    override suspend fun appendActivityDuration(bookId: String, date: String, readingDuration: Long, listeningDuration: Long, startTime: Long, endTime: Long) {
        require(readingDuration >= 0 && listeningDuration >= 0)
        if (readingDuration == 0L && listeningDuration == 0L) return
        val deviceId = syncIdentityStore.deviceId()
        database.withTransaction {
            val existing = readingRecordDao.getRecordByBookAndDate(bookId, date, deviceId)
            if (existing == null) {
                readingRecordDao.insertRecord(ReadingRecordEntity(bookId = bookId, date = date,
                    duration = readingDuration, listeningDuration = listeningDuration,
                    startTime = startTime, endTime = endTime, sourceDeviceId = deviceId))
            } else {
                readingRecordDao.appendActivityDuration(existing.id, readingDuration, listeningDuration, startTime, endTime)
            }
        }
    }

    override fun getActivityDurationByBookId(bookId: String) = readingRecordDao.getActivityDurationByBookId(bookId)
    override fun getActivityDurationBetweenDates(startDate: String, endDate: String) =
        readingRecordDao.getActivityDurationBetweenDates(startDate, endDate)


    override fun getRecordsByDate(date: String): Flow<List<ReadingRecord>> {
        return readingRecordDao.getRecordsByDate(date).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun getRecordsBetweenDates(startDate: String, endDate: String): Flow<List<ReadingRecord>> {
        return readingRecordDao.getRecordsBetweenDates(startDate, endDate).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun getTotalDurationByDate(date: String): Flow<Long?> {
        return readingRecordDao.getTotalDurationByDate(date)
    }

    override fun getTotalDurationBetweenDates(startDate: String, endDate: String): Flow<Long?> {
        return readingRecordDao.getTotalDurationBetweenDates(startDate, endDate)
    }

    override suspend fun insertRecord(record: ReadingRecord) {
        val deviceId = record.sourceDeviceId.ifBlank { syncIdentityStore.deviceId() }
        readingRecordDao.insertRecord(record.copy(sourceDeviceId = deviceId).toEntity())
    }

    override suspend fun getRecordByBookAndDate(bookId: String, date: String): ReadingRecord? {
        return readingRecordDao.getRecordByBookAndDate(
            bookId,
            date,
            syncIdentityStore.deviceId()
        )?.toDomain()
    }

    override suspend fun updateRecordDuration(recordId: Long, additionalDuration: Long, endTime: Long) {
        readingRecordDao.updateRecordDuration(recordId, additionalDuration, endTime)
    }

    override fun getBookmarksByBookId(bookId: String): Flow<List<Bookmark>> {
        return bookmarkDao.getBookmarksByBookId(bookId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeAllBookmarks(): Flow<List<Bookmark>> =
        bookmarkDao.observeAllBookmarks().map { entities -> entities.map { it.toDomain() } }

    override fun observeBookmarksCreatedBetween(startMs: Long, endMs: Long): Flow<List<Bookmark>> =
        bookmarkDao.observeBookmarksCreatedBetween(startMs, endMs).map { entities -> entities.map { it.toDomain() } }

    override suspend fun insertBookmark(bookmark: Bookmark) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            rememberAnnotationTags(bookmark.tags, now)
            bookmarkDao.insertBookmark(
                bookmark.copy(
                    syncId = bookmark.syncId.ifBlank { UUID.randomUUID().toString() },
                    updatedAt = maxOf(bookmark.updatedAt, now)
                ).toEntity()
            )
        }
    }

    override suspend fun updateBookmark(bookmark: Bookmark) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            rememberAnnotationTags(bookmark.tags, now)
            bookmarkDao.updateBookmark(bookmark.copy(updatedAt = now).toEntity())
        }
    }

    override suspend fun updateBookmarkTags(bookmark: Bookmark, tags: List<String>) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            rememberAnnotationTags(bookmark.tags, now)
            rememberAnnotationTags(tags, now, revive = true)
            if (bookmark.id > 0L) bookmarkDao.updateTags(bookmark.id, AnnotationTags.encode(tags), now)
        }
    }

    override suspend fun deleteBookmark(bookmark: Bookmark) {
        val syncId = bookmark.syncId.ifBlank { "legacy-bookmark-${bookmark.id}" }
        syncStateDao.upsertTombstones(
            listOf(SyncTombstoneEntity("bookmark", syncId, System.currentTimeMillis(), syncIdentityStore.deviceId()))
        )
        bookmarkDao.deleteBookmark(bookmark.toEntity())
    }

    override suspend fun deleteAllBookmarksByBookId(bookId: String) {
        bookmarkDao.deleteAllBookmarksByBookId(bookId)
    }

    override fun getNotesByBookId(bookId: String): Flow<List<Note>> {
        return noteDao.getNotesByBookId(bookId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeTextNotes(): Flow<List<Note>> =
        noteDao.observeTextNotes().map { entities -> entities.map { it.toDomain() } }

    override fun observeTextNotesCreatedBetween(startMs: Long, endMs: Long): Flow<List<Note>> =
        noteDao.observeTextNotesCreatedBetween(startMs, endMs).map { entities -> entities.map { it.toDomain() } }

    override suspend fun insertNote(note: Note) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            rememberAnnotationTags(note.tags, now)
            // Manual marks are made on the page being read, so the saved position places them in the book.
            val bookProgress = note.bookProgress ?: if (note.origin == Note.ORIGIN_MANUAL) {
                database.bookDao().getBookById(note.bookId)?.readingProgress
                    ?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            } else null
            noteDao.insertNote(
                note.copy(
                    syncId = note.syncId.ifBlank { UUID.randomUUID().toString() },
                    updatedAt = maxOf(note.updatedAt, now),
                    bookProgress = bookProgress
                ).toEntity()
            )
        }
    }

    override suspend fun updateNote(note: Note) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            rememberAnnotationTags(note.tags, now)
            noteDao.updateNote(note.copy(updatedAt = now).toEntity())
        }
    }

    override suspend fun updateNoteTags(note: Note, tags: List<String>) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            rememberAnnotationTags(note.tags, now)
            rememberAnnotationTags(tags, now, revive = true)
            if (note.id > 0L) noteDao.updateTags(note.id, AnnotationTags.encode(tags), now)
        }
    }

    override fun observeAnnotationTags(): Flow<List<String>> = combine(
        database.annotationTagDao().observeTags(), noteDao.observeTagLists(), bookmarkDao.observeTagLists()
    ) { catalog, notes, bookmarks ->
        val deleted = catalog.filter { it.isDeleted }.mapTo(mutableSetOf()) { it.name }
        (catalog.filterNot { it.isDeleted }.map { it.name } + (notes + bookmarks).flatMap(AnnotationTags::decode))
            .filterNot { it in deleted }.distinct().sorted()
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    override suspend fun createAnnotationTag(name: String) {
        database.withTransaction {
            rememberAnnotationTags(listOf(name), System.currentTimeMillis(), revive = true)
        }
    }

    private suspend fun rememberAnnotationTags(tags: List<String>, updatedAt: Long, revive: Boolean = false) {
        val existing = if (revive) database.annotationTagDao().getAllTags().associateBy { it.name } else emptyMap()
        val entries = AnnotationTags.normalize(tags).map { name ->
            AnnotationTagEntity(name, maxOf(updatedAt, (existing[name]?.updatedAt ?: 0L) + 1), groupId = existing[name]?.groupId)
        }
        if (entries.isEmpty()) return
        if (revive) database.annotationTagDao().upsertTags(entries)
        else database.annotationTagDao().ensureTags(entries)
    }

    override suspend fun renameAnnotationTag(old: String, new: String) {
        val from = old.trim()
        val to = new.trim()
        if (from.isEmpty() || to.isEmpty() || from == to) return
        database.withTransaction {
            val now = nextAnnotationTagTime(setOf(from, to))
            val catalog = database.annotationTagDao().getAllTags().associateBy { it.name }
            val destination = catalog[to]?.takeUnless { it.isDeleted }
            val groupId = if (destination != null) destination.groupId else catalog[from]?.groupId
            database.annotationTagDao().upsertTags(listOf(
                AnnotationTagEntity(from, now, isDeleted = true, groupId = catalog[from]?.groupId),
                AnnotationTagEntity(to, now, groupId = groupId)
            ))
            noteDao.getAllNotes().forEach { item ->
                val tags = AnnotationTags.decode(item.tagsJson)
                if (from in tags) noteDao.updateTags(item.id, AnnotationTags.encode(AnnotationTags.rename(tags, from, to)), now)
            }
            bookmarkDao.getAllBookmarks().forEach { item ->
                val tags = AnnotationTags.decode(item.tagsJson)
                if (from in tags) bookmarkDao.updateTags(item.id, AnnotationTags.encode(AnnotationTags.rename(tags, from, to)), now)
            }
        }
    }

    override suspend fun deleteAnnotationTag(name: String) {
        val target = name.trim()
        if (target.isEmpty()) return
        database.withTransaction {
            val now = nextAnnotationTagTime(setOf(target))
            database.annotationTagDao().upsertTags(listOf(AnnotationTagEntity(target, now, isDeleted = true)))
            noteDao.getAllNotes().forEach { item ->
                val tags = AnnotationTags.decode(item.tagsJson)
                if (target in tags) noteDao.updateTags(item.id, AnnotationTags.encode(tags - target), now)
            }
            bookmarkDao.getAllBookmarks().forEach { item ->
                val tags = AnnotationTags.decode(item.tagsJson)
                if (target in tags) bookmarkDao.updateTags(item.id, AnnotationTags.encode(tags - target), now)
            }
        }
    }

    override suspend fun deleteNote(note: Note) {
        val syncId = note.syncId.ifBlank { "legacy-note-${note.id}" }
        syncStateDao.upsertTombstones(
            listOf(SyncTombstoneEntity("note", syncId, System.currentTimeMillis(), syncIdentityStore.deviceId()))
        )
        noteDao.deleteNote(note.toEntity())
    }

    private suspend fun nextAnnotationTagTime(names: Set<String>): Long = maxOf(
        System.currentTimeMillis(),
        (database.annotationTagDao().getAllTags().filter { it.name in names }.maxOfOrNull { it.updatedAt } ?: 0L) + 1
    )

    override suspend fun applyAnnotationEdit(plan: AnnotationEditPlan) {
        val now = System.currentTimeMillis()
        val deviceId = syncIdentityStore.deviceId()
        database.withTransaction {
            val deleted = plan.deletes.filter { it.id > 0L && it.syncId.isNotBlank() }
            if (deleted.isNotEmpty()) {
                syncStateDao.upsertTombstones(
                    deleted.map { SyncTombstoneEntity("note", it.syncId, now, deviceId) }
                )
            }
            noteDao.applyAnnotationEdit(
                deleteIds = plan.deletes.map { it.id }.filter { it > 0L },
                updates = plan.updates.map { it.copy(updatedAt = now).toEntity() },
                inserts = plan.inserts.map {
                    it.copy(
                        id = 0,
                        syncId = UUID.randomUUID().toString(),
                        updatedAt = now
                    ).toEntity()
                }
            )
        }
    }

    override suspend fun applyTxtResegmentation(
        bookmarkUpdates: List<Bookmark>,
        noteUpdates: List<Note>,
        noteInserts: List<Note>
    ) {
        if (bookmarkUpdates.isEmpty() && noteUpdates.isEmpty() && noteInserts.isEmpty()) return
        val now = System.currentTimeMillis()
        database.withTransaction {
            if (bookmarkUpdates.isNotEmpty()) {
                bookmarkDao.updateBookmarks(bookmarkUpdates.map { it.copy(updatedAt = now).toEntity() })
            }
            if (noteUpdates.isNotEmpty()) noteDao.updateNotes(noteUpdates.map { it.copy(updatedAt = now).toEntity() })
            if (noteInserts.isNotEmpty()) {
                noteDao.insertNotes(noteInserts.map {
                    it.copy(id = 0L, syncId = UUID.randomUUID().toString(), updatedAt = now).toEntity()
                })
            }
        }
    }

    override suspend fun deleteAllNotesByBookId(bookId: String) {
        noteDao.deleteAllNotesByBookId(bookId)
    }

    override fun getMostReadBooksBetween(startDate: String, endDate: String, limit: Int): Flow<List<BookDuration>> =
        readingRecordDao.getMostReadBooksBetween(startDate, endDate, limit)

    override fun getDailyTotalsBetween(startDate: String, endDate: String): Flow<List<DailyTotal>> {
        return readingRecordDao.getDailyTotalsBetween(startDate, endDate)
    }

    override fun getTotalDurationByBookId(bookId: String): Flow<Long?> =
        readingRecordDao.getTotalDurationByBookId(bookId)

    override fun getActiveDaysByBookId(bookId: String): Flow<Int> =
        readingRecordDao.getActiveDaysByBookId(bookId)

    private fun ReadingRecordEntity.toDomain(): ReadingRecord {
        return ReadingRecord(
            id = id,
            bookId = bookId,
            date = date,
            duration = duration,
            listeningDuration = listeningDuration,
            startTime = startTime,
            endTime = endTime,
            sourceDeviceId = sourceDeviceId,
            updatedAt = updatedAt
        )
    }

    private fun ReadingRecord.toEntity(): ReadingRecordEntity {
        return ReadingRecordEntity(
            id = id,
            bookId = bookId,
            date = date,
            duration = duration,
            listeningDuration = listeningDuration,
            startTime = startTime,
            endTime = endTime,
            sourceDeviceId = sourceDeviceId,
            updatedAt = updatedAt
        )
    }

    private fun BookmarkEntity.toDomain(): Bookmark {
        return Bookmark(
            id = id,
            bookId = bookId,
            chapterIndex = chapterIndex,
            position = position,
            locatorJson = locatorJson,
            title = title,
            createdAt = createdAt,
            syncId = syncId,
            updatedAt = updatedAt,
            remark = remark,
            tags = AnnotationTags.decode(tagsJson),
            isStale = isStale
        )
    }

    private fun Bookmark.toEntity(): BookmarkEntity {
        return BookmarkEntity(
            id = id,
            bookId = bookId,
            chapterIndex = chapterIndex,
            position = position,
            locatorJson = locatorJson,
            title = title,
            createdAt = createdAt,
            syncId = syncId,
            updatedAt = updatedAt,
            remark = remark,
            tagsJson = AnnotationTags.encode(tags),
            isStale = isStale
        )
    }

    private fun NoteEntity.toDomain(): Note {
        return Note(
            id = id,
            bookId = bookId,
            chapterIndex = chapterIndex,
            startPosition = startPosition,
            endPosition = endPosition,
            startLocatorJson = startLocatorJson,
            endLocatorJson = endLocatorJson,
            selectedText = selectedText,
            note = note,
            color = color,
            createdAt = createdAt,
            type = type,
            syncId = syncId,
            updatedAt = updatedAt,
            isNote = isNote,
            origin = origin,
            sourceRuleId = sourceRuleId,
            sourceMatchKey = sourceMatchKey,
            styleSnapshotJson = styleSnapshotJson,
            photos = com.huangder.lumibooks.domain.model.NotePhotos.decode(photoIds),
            tags = AnnotationTags.decode(tagsJson),
            isStale = isStale,
            bookProgress = bookProgress
        )
    }

    private fun Note.toEntity(): NoteEntity {
        return NoteEntity(
            id = id,
            bookId = bookId,
            chapterIndex = chapterIndex,
            startPosition = startPosition,
            endPosition = endPosition,
            startLocatorJson = startLocatorJson,
            endLocatorJson = endLocatorJson,
            selectedText = selectedText,
            note = note,
            color = color,
            createdAt = createdAt,
            type = type,
            syncId = syncId,
            updatedAt = updatedAt,
            isNote = isNote,
            origin = origin,
            sourceRuleId = sourceRuleId,
            sourceMatchKey = sourceMatchKey,
            styleSnapshotJson = styleSnapshotJson,
            photoIds = photos.joinToString(","),
            tagsJson = AnnotationTags.encode(tags),
            isStale = isStale,
            bookProgress = bookProgress
        )
    }
}
