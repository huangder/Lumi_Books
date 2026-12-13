package com.huangder.lumibooks.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.huangder.lumibooks.data.local.entity.SpaceReflectionEntity
import kotlinx.coroutines.flow.Flow

private const val VISIBLE = "deleted = 0 AND (bookId IS NULL OR bookId NOT IN (SELECT id FROM books WHERE isHidden = 1))"

@Dao
interface SpaceReflectionDao {
    @Query("SELECT * FROM space_reflections WHERE $VISIBLE ORDER BY createdAt DESC, id")
    fun observeActive(): Flow<List<SpaceReflectionEntity>>

    @Query("SELECT * FROM space_reflections ORDER BY updatedAt, id")
    suspend fun getAll(): List<SpaceReflectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(reflection: SpaceReflectionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(reflections: List<SpaceReflectionEntity>)

    @Query("UPDATE space_reflections SET deleted = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun softDelete(id: String, updatedAt: Long)

    /** Only toggle the version the reader actually saw or just deleted. */
    @Query("""
        UPDATE space_reflections SET deleted = :deleted, updatedAt = :updatedAt
        WHERE id = :id AND updatedAt = :expectedAt AND deleted != :deleted
    """)
    suspend fun setDeleted(id: String, expectedAt: Long, deleted: Boolean, updatedAt: Long): Int

    @Query("DELETE FROM space_reflections")
    suspend fun deleteAll()
}
