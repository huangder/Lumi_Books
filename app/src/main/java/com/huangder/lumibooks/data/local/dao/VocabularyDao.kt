package com.huangder.lumibooks.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.huangder.lumibooks.data.local.entity.VocabularyWordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VocabularyDao {
    @Query("SELECT * FROM vocabulary_words WHERE deleted = 0 ORDER BY updatedAt DESC, id")
    fun observeActive(): Flow<List<VocabularyWordEntity>>

    @Query(
        "SELECT * FROM vocabulary_words WHERE deleted = 0 AND (firstBookId = :bookId OR lastBookId = :bookId) " +
            "ORDER BY updatedAt DESC, id"
    )
    fun observeByBook(bookId: String): Flow<List<VocabularyWordEntity>>

    @Query(
        "SELECT COUNT(*) FROM vocabulary_words WHERE deleted = 0 AND (firstBookId = :bookId OR lastBookId = :bookId)"
    )
    fun observeCountByBook(bookId: String): Flow<Int>

    @Query("SELECT * FROM vocabulary_words WHERE normalized = :normalized LIMIT 1")
    suspend fun getByNormalized(normalized: String): VocabularyWordEntity?

    @Query("SELECT * FROM vocabulary_words WHERE id = :id")
    suspend fun getById(id: String): VocabularyWordEntity?

    @Query("SELECT * FROM vocabulary_words ORDER BY updatedAt, id")
    suspend fun getAll(): List<VocabularyWordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(word: VocabularyWordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(words: List<VocabularyWordEntity>)

    @Query("UPDATE vocabulary_words SET mastered = :mastered, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setMastered(id: String, mastered: Boolean, updatedAt: Long)

    @Query("UPDATE vocabulary_words SET customGloss = :customGloss, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setCustomGloss(id: String, customGloss: String?, updatedAt: Long)

    @Query("UPDATE vocabulary_words SET deleted = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun softDelete(id: String, updatedAt: Long)

    @Query("DELETE FROM vocabulary_words")
    suspend fun deleteAll()
}
