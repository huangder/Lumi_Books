package com.huangder.lumibooks.data.backup

import com.huangder.lumibooks.data.local.entity.PersonalDictionaryEntryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PersonalDictionarySnapshotTest {
    @Test
    fun absentFieldAndExplicitEmptyFieldRemainDistinctThroughSerialization() {
        val old = PortableSnapshot.fromJson("""{"schemaVersion":1}""")
        assertNull(PortableSnapshot.fromJson(old.toJson()).personalDictionary)
        assertEquals(emptyList<PersonalDictionaryEntryEntity>(),
            PortableSnapshot.fromJson(old.copy(personalDictionary = emptyList()).toJson()).personalDictionary)

        val entries = listOf(
            PersonalDictionaryEntryEntity("bear", "Bear", "1. An animal\n2. To carry", 12, false),
            PersonalDictionaryEntryEntity("gone", "Gone", "", 15, true)
        )
        assertEquals(entries, PortableSnapshot.fromJson(old.copy(personalDictionary = entries).toJson()).personalDictionary)
    }
}
