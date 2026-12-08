package com.huangder.lumibooks.dictionary

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.huangder.lumibooks.data.local.database.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class PersonalDictionaryLookupTest {
    @Test
    fun manualDefinitionIsAvailableForAQueryBlockedInOtherDictionaries() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repository = DictionaryRepository(context, database.personalDictionaryDao())
            val initial = repository.lookup("Ｔａｉｗａｎ")
            assertTrue(initial.queryBlocked)
            assertTrue(initial.results.isEmpty())

            repository.savePersonalEntry("Ｔａｉｗａｎ", "My own Taiwan definition")
            val query = repository.lookup("Taiwan")
            assertTrue(query.queryBlocked)
            val personal = query.results.single()
            assertEquals(PERSONAL_DICTIONARY_ID, personal.dictionary.id)
            val entry = personal.entries.single()
            assertEquals("My own Taiwan definition", entry.senses.single().definition)
            assertEquals(entry, repository.getEntry(PERSONAL_DICTIONARY_ID, entry.id))

            repository.deletePersonalEntry(entry.id)
            assertTrue(repository.lookup("Taiwan").results.isEmpty())
        } finally {
            database.close()
        }
    }
}
