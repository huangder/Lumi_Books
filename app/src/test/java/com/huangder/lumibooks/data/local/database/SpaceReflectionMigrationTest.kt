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
class SpaceReflectionMigrationTest {
    private fun schema(db: SupportSQLiteDatabase): Pair<Set<String>, Set<String>> {
        val columns = mutableSetOf<String>()
        db.query("PRAGMA table_info(space_reflections)").use { c ->
            while (c.moveToNext()) {
                columns += listOf(c.getString(1), c.getString(2), c.getInt(3), c.getInt(5)).joinToString(":")
            }
        }
        val indices = mutableSetOf<String>()
        db.query("PRAGMA index_list(space_reflections)").use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1)
                if (!name.startsWith("sqlite_autoindex")) indices += name + ":" + c.getInt(2)
            }
        }
        return columns to indices
    }

    /** Room validates migrated tables against the entity; the migration must create exactly that schema. */
    @Test fun migrationCreatesTheSchemaRoomExpects() {
        val room = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val expected = schema(room.openHelper.writableDatabase)
        room.close()

        val config = SupportSQLiteOpenHelper.Configuration.builder(RuntimeEnvironment.getApplication())
            .callback(object : SupportSQLiteOpenHelper.Callback(30) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            val db = helper.writableDatabase
            DatabaseMigrations.MIGRATION_30_31.migrate(db)
            val migrated = schema(db)
            assertTrue(expected.first.isNotEmpty())
            assertEquals(expected, migrated)
            db.execSQL("INSERT INTO space_reflections VALUES ('r1','reunion_reply','此刻','n1','b',1,1,0)")
            db.query("SELECT text FROM space_reflections WHERE id='r1'").use {
                assertTrue(it.moveToFirst()); assertEquals("此刻", it.getString(0))
            }
        }
    }
}
