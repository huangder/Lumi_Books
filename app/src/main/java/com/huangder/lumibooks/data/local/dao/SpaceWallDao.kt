package com.huangder.lumibooks.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SpaceWallDao {
    /** Every row, deleted ones included: they record covers the reader took down. */
    @Query("SELECT * FROM space_wall_items ORDER BY z, id")
    fun observeAll(): Flow<List<SpaceWallItemEntity>>

    @Query("SELECT * FROM space_wall_items ORDER BY updatedAt, id")
    suspend fun getAll(): List<SpaceWallItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SpaceWallItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<SpaceWallItemEntity>)

    @Query("UPDATE space_wall_items SET deleted = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun softDelete(id: String, updatedAt: Long)

    @Query("DELETE FROM space_wall_items")
    suspend fun deleteAll()
}
