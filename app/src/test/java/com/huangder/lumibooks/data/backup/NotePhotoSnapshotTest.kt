package com.huangder.lumibooks.data.backup

import android.app.Application
import androidx.room.Room
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.data.local.database.AppDatabase
import com.huangder.lumibooks.data.local.entity.BookEntity
import com.huangder.lumibooks.data.local.entity.NoteEntity
import com.huangder.lumibooks.domain.model.NotePhotos
import com.huangder.lumibooks.data.sync.SyncIdentityStore
import com.huangder.lumibooks.mineru.MineruTokenStore
import com.huangder.lumibooks.translation.TranslationTokenStore
import com.huangder.lumibooks.tts.ExternalTtsTokenStore
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NotePhotoSnapshotTest {
    @Test fun archiveAndSyncShareOneAssetForTwoPhotoOnlyNotes() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        val bytes = "photo".toByteArray()
        val id = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val photo = File(app.filesDir, "${NotePhotos.DIR}/$id.jpg")
        val archive = File(app.cacheDir, "note.zip")
        try {
            photo.parentFile!!.mkdirs()
            photo.writeBytes(bytes)
            db.bookDao().insertBook(BookEntity("book", "book", "", "", null, "TXT", 0, 0f, createdAt = 1))
            for (key in listOf("a", "b")) db.noteDao().insertNote(NoteEntity(
                bookId = "book", chapterIndex = 0, startPosition = 0, endPosition = 1, selectedText = "x",
                note = "", color = "#abcdef", createdAt = 1, type = "frame", isNote = true, syncId = key, photoIds = id))
            val settings = DataStoreManager(app)
            val identity = SyncIdentityStore(db.syncStateDao())
            val manager = PortableSnapshotManager(app, db, settings, identity,
                MineruTokenStore(app), ExternalTtsTokenStore(app), TranslationTokenStore(app))
            val snapshot = manager.capture(includeBookFiles = false).snapshot
            assertEquals(id, snapshot.assets.single { it.kind == NotePhotos.KIND }.sha256)
            val backup = BackupArchiveManager(app, manager, LegacyBackupImporter(settings, identity))
            val uri = android.net.Uri.fromFile(archive)
            backup.create(uri)
            assertTrue(photo.delete())
            org.robolectric.shadows.ShadowStatFs.registerStats(app.cacheDir.absolutePath, 1_000_000, 900_000, 800_000)
            backup.restore(uri)
            assertArrayEquals(bytes, photo.readBytes())
            assertEquals(listOf(id, id), db.noteDao().getAllNotes().map { it.photoIds })
        } finally {
            db.close()
            archive.delete()
        }
    }

    @Test fun migrateExistingNotesWithoutChangingStyles() {
        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(RuntimeEnvironment.getApplication())
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(32) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            val db = helper.writableDatabase
            db.execSQL("CREATE TABLE notes (type TEXT NOT NULL)")
            db.execSQL("INSERT INTO notes VALUES ('underline')")
            com.huangder.lumibooks.data.local.database.DatabaseMigrations.MIGRATION_32_33.migrate(db)
            db.query("SELECT type, photoIds FROM notes").use {
                assertTrue(it.moveToFirst())
                assertEquals("underline", it.getString(0))
                assertEquals("", it.getString(1))
            }
        }
    }
}
