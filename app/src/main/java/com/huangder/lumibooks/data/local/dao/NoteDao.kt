package com.huangder.lumibooks.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.huangder.lumibooks.data.local.entity.NoteEntity
import com.huangder.lumibooks.data.local.model.BookLatestExcerpt
import com.huangder.lumibooks.data.local.model.QuoteWidgetData
import kotlinx.coroutines.flow.Flow

/** Cross-book feeds and statistics leave out marks made in hidden books. */
private const val NOTE_NOT_IN_HIDDEN_BOOK = "bookId NOT IN (SELECT id FROM books WHERE isHidden = 1)"

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE bookId = :bookId ORDER BY createdAt DESC")
    fun getNotesByBookId(bookId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes")
    suspend fun getAllNotes(): List<NoteEntity>

    @Query("SELECT photoIds FROM notes WHERE photoIds != ''")
    fun observePhotoReferences(): Flow<List<String>>

    /** Highlights, underlines and notes of every visible book; ink strokes share this table and are skipped. */
    @Query(
        "SELECT * FROM notes WHERE type NOT LIKE 'pdf_ink_%' AND type NOT LIKE 'epub_comic_ink_%' " +
            "AND $NOTE_NOT_IN_HIDDEN_BOOK ORDER BY createdAt DESC, id DESC"
    )
    fun observeTextNotes(): Flow<List<NoteEntity>>

    @Query(
        "SELECT * FROM notes WHERE createdAt >= :startMs AND createdAt < :endMs " +
            "AND type NOT LIKE 'pdf_ink_%' AND type NOT LIKE 'epub_comic_ink_%' " +
            "AND $NOTE_NOT_IN_HIDDEN_BOOK"
    )
    fun observeTextNotesCreatedBetween(startMs: Long, endMs: Long): Flow<List<NoteEntity>>

    @Query("SELECT tagsJson FROM notes")
    fun observeTagLists(): Flow<List<String>>

    @Query("UPDATE notes SET tagsJson = :tagsJson, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateTags(id: Long, tagsJson: String, updatedAt: Long)

    @Query(
        "SELECT notes.id AS noteId, notes.bookId AS bookId, " +
            "notes.selectedText AS selectedText, notes.note AS noteText, " +
            "books.title AS bookTitle, books.author AS bookAuthor " +
            "FROM notes INNER JOIN books ON books.id = notes.bookId " +
            "WHERE TRIM(notes.selectedText) <> '' AND books.isHidden = 0 AND books.isArchived = 0 " +
            "ORDER BY RANDOM() LIMIT 1"
    )
    suspend fun getRandomWidgetQuote(): QuoteWidgetData?

    @Query(
        "SELECT notes.id AS noteId, notes.bookId AS bookId, " +
            "notes.selectedText AS selectedText, notes.note AS noteText, " +
            "books.title AS bookTitle, books.author AS bookAuthor " +
            "FROM notes INNER JOIN books ON books.id = notes.bookId " +
            "WHERE TRIM(notes.selectedText) <> '' AND books.isHidden = 0 AND books.isArchived = 0 " +
            "ORDER BY notes.id"
    )
    fun observeWidgetQuotes(): Flow<List<QuoteWidgetData>>

    /** Newest hand-made excerpt of every book, for the back of bookshelf tiles. */
    @Query(
        "SELECT n.bookId AS bookId, n.selectedText AS selectedText, n.note AS noteText FROM notes n " +
            "WHERE n.id = (SELECT n2.id FROM notes n2 WHERE n2.bookId = n.bookId " +
            "AND TRIM(n2.selectedText) <> '' AND n2.origin <> 'highlight_rule' " +
            "ORDER BY n2.createdAt DESC, n2.id DESC LIMIT 1)"
    )
    fun observeLatestBookExcerpts(): Flow<List<BookLatestExcerpt>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotes(notes: List<NoteEntity>)

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Update
    suspend fun updateNotes(notes: List<NoteEntity>)

    @Delete
    suspend fun deleteNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id IN (:ids)")
    suspend fun deleteNotesByIds(ids: List<Long>)

    @Transaction
    suspend fun applyAnnotationEdit(
        deleteIds: List<Long>,
        updates: List<NoteEntity>,
        inserts: List<NoteEntity>
    ) {
        if (deleteIds.isNotEmpty()) deleteNotesByIds(deleteIds)
        if (updates.isNotEmpty()) updateNotes(updates)
        if (inserts.isNotEmpty()) insertNotes(inserts)
    }

    @Query("DELETE FROM notes WHERE bookId = :bookId")
    suspend fun deleteAllNotesByBookId(bookId: String)

    @Query("SELECT * FROM notes WHERE bookId = :bookId AND origin = 'highlight_rule'")
    suspend fun getGeneratedNotesByBookId(bookId: String): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE sourceRuleId = :ruleId AND origin = 'highlight_rule'")
    suspend fun getGeneratedNotesForRule(ruleId: String): List<NoteEntity>

    @Query("DELETE FROM notes WHERE bookId = :bookId AND origin = 'highlight_rule'")
    suspend fun deleteGeneratedNotesByBookId(bookId: String)

    @Query("DELETE FROM notes WHERE sourceRuleId = :ruleId AND origin = 'highlight_rule'")
    suspend fun deleteGeneratedNotesForRule(ruleId: String)

}
