package com.huangder.lumibooks.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.huangder.lumibooks.data.local.entity.PersonalDictionaryEntryEntity
import com.huangder.lumibooks.data.local.entity.mergePersonalDictionaryEntries
import com.huangder.lumibooks.data.local.entity.requireValid
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PersonalDictionaryDao {
    @Query("SELECT * FROM personal_dictionary_entries WHERE deleted = 0 ORDER BY normalized")
    abstract fun observeActive(): Flow<List<PersonalDictionaryEntryEntity>>

    @Query("SELECT * FROM personal_dictionary_entries WHERE normalized = :normalized")
    abstract suspend fun getByNormalized(normalized: String): PersonalDictionaryEntryEntity?

    @Query("SELECT * FROM personal_dictionary_entries ORDER BY normalized")
    abstract suspend fun getAll(): List<PersonalDictionaryEntryEntity>

    @Upsert
    protected abstract suspend fun upsert(entries: List<PersonalDictionaryEntryEntity>)

    @Transaction
    open suspend fun save(normalized: String, headword: String, definition: String) {
        val previous = getByNormalized(normalized)
        val entry = PersonalDictionaryEntryEntity(
            normalized = normalized,
            headword = headword.trim(),
            definition = definition.trim(),
            updatedAt = nextTimestamp(previous?.updatedAt ?: 0L),
            deleted = false
        ).requireValid()
        if (previous == null || previous != entry.copy(updatedAt = previous.updatedAt)) upsert(listOf(entry))
    }

    @Transaction
    open suspend fun delete(normalized: String) {
        val previous = getByNormalized(normalized)?.takeUnless { it.deleted } ?: return
        upsert(listOf(previous.copy(updatedAt = nextTimestamp(previous.updatedAt), deleted = true, definition = "")))
    }

    @Transaction
    open suspend fun applySnapshot(incoming: List<PersonalDictionaryEntryEntity>, replace: Boolean) {
        val current = getAll()
        val currentByKey = current.associateBy { it.normalized }
        val result = if (!replace) {
            mergePersonalDictionaryEntries(current, incoming)
        } else {
            val restored = mergePersonalDictionaryEntries(emptyList(), incoming).associateBy { it.normalized }
            val deleted = current.filter { !it.deleted && it.normalized !in restored }
                .map { it.copy(updatedAt = nextTimestamp(it.updatedAt), deleted = true, definition = "") }
            restored.values.map { entry ->
                val old = currentByKey[entry.normalized]
                when {
                    old == null || entry.updatedAt > old.updatedAt -> entry
                    entry.copy(updatedAt = old.updatedAt) == old -> old
                    else -> entry.copy(updatedAt = nextTimestamp(old.updatedAt))
                }
            } + deleted
        }
        val changes = result.filter { currentByKey[it.normalized] != it }
        if (changes.isNotEmpty()) upsert(changes)
    }

    private fun nextTimestamp(previous: Long): Long =
        maxOf(System.currentTimeMillis(), previous + 1)
}
