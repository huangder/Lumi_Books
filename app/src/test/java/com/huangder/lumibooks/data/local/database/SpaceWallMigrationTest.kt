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
class SpaceWallMigrationTest {
    private fun schema(db: SupportSQLiteDatabase): Pair<Set<String>, Set<String>> {
        val columns = mutableSetOf<String>()
        db.query("PRAGMA table_info(space_wall_items)").use { c ->
            while (c.moveToNext()) {
                columns += listOf(c.getString(1), c.getString(2), c.getInt(3), c.getInt(5)).joinToString(":")
            }
        }
        val indices = mutableSetOf<String>()
        db.query("PRAGMA index_list(space_wall_items)").use { c ->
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
            .callback(object : SupportSQLiteOpenHelper.Callback(31) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            val db = helper.writableDatabase
            DatabaseMigrations.MIGRATION_31_32.migrate(db)
            val migrated = schema(db)
            assertTrue(expected.first.isNotEmpty())
            assertEquals(expected, migrated)
            db.execSQL(
                "INSERT INTO space_wall_items VALUES ('w1','book','b1',NULL,1.5,2.5,3.0,1.0,4,NULL,0.0,'',0,10,10,0)"
            )
            db.query("SELECT x FROM space_wall_items WHERE id='w1'").use {
                assertTrue(it.moveToFirst()); assertEquals(1.5f, it.getFloat(0), 0f)
            }
        }
    }
}
