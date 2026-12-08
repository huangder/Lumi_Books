package com.huangder.lumibooks.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.huangder.lumibooks.dictionary.normalizeDictionaryKey

@Entity(tableName = "personal_dictionary_entries")
data class PersonalDictionaryEntryEntity(
    @PrimaryKey val normalized: String,
    val headword: String,
    val definition: String,
    val updatedAt: Long,
    val deleted: Boolean
) {
    companion object {
        const val MAX_HEADWORD_LENGTH = 256
        const val MAX_DEFINITION_LENGTH = 8_000
    }
}

internal fun PersonalDictionaryEntryEntity.requireValid(): PersonalDictionaryEntryEntity = apply {
    require(headword == headword.trim() && headword.length in 1..PersonalDictionaryEntryEntity.MAX_HEADWORD_LENGTH)
    require(normalized == normalizeDictionaryKey(headword) &&
        normalized.length in 1..PersonalDictionaryEntryEntity.MAX_HEADWORD_LENGTH)
    require(updatedAt in 1 until Long.MAX_VALUE)
    require(
        if (deleted) definition.isEmpty()
        else definition.isNotBlank() && definition.length <= PersonalDictionaryEntryEntity.MAX_DEFINITION_LENGTH
    )
}

private val personalDictionaryVersionOrder = compareBy(
    PersonalDictionaryEntryEntity::updatedAt,
    PersonalDictionaryEntryEntity::deleted,
    PersonalDictionaryEntryEntity::headword,
    PersonalDictionaryEntryEntity::definition
)

internal fun mergePersonalDictionaryEntries(
    local: List<PersonalDictionaryEntryEntity>,
    incoming: List<PersonalDictionaryEntryEntity>
): List<PersonalDictionaryEntryEntity> {
    val byWord = local.associateByTo(mutableMapOf()) { it.normalized }
    for (entry in incoming) {
        val old = byWord[entry.normalized]
        if (old == null || personalDictionaryVersionOrder.compare(entry, old) > 0) {
            byWord[entry.normalized] = entry
        }
    }
    return byWord.values.sortedBy { it.normalized }
}
