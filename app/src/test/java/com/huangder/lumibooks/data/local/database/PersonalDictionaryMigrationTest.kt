package com.huangder.lumibooks.data.local.database

import android.app.Application
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PersonalDictionaryMigrationTest {
    @Test
    fun migrationCreatesRoomTableAndPreservesExistingRows() {
        val context = RuntimeEnvironment.getApplication()
        val room = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val expected = try {
            columns(room.openHelper.writableDatabase)
        } finally {
            room.close()
        }
        val old = SupportSQLiteOpenHelper.Configuration.builder(context)
            .callback(object : SupportSQLiteOpenHelper.Callback(29) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    DatabaseMigrations.MIGRATION_28_29.migrate(db)
                    db.execSQL(
                        "INSERT INTO vocabulary_words VALUES ('id','run','Run','run','','latn','move','wordnet'," +
                            "NULL,NULL,NULL,NULL,NULL,0,0,NULL,1,0,1,1,0)"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        FrameworkSQLiteOpenHelperFactory().create(old).use { helper ->
            val db = helper.writableDatabase
            DatabaseMigrations.MIGRATION_29_30.migrate(db)
            assertEquals(5, expected.size)
            assertEquals(expected, columns(db))
            db.query("SELECT gloss FROM vocabulary_words WHERE normalized = 'run'").use {
                assertTrue(it.moveToFirst())
                assertEquals("move", it.getString(0))
            }
        }
    }

    private fun columns(db: SupportSQLiteDatabase): List<List<String>> =
        db.query("PRAGMA table_info(personal_dictionary_entries)").use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(listOf(cursor.getString(1), cursor.getString(2), cursor.getString(3), cursor.getString(5)))
                }
            }
        }
}
