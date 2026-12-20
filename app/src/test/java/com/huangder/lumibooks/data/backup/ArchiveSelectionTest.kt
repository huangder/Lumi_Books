package com.huangder.lumibooks.data.backup

import android.app.Application
import android.net.Uri
import com.huangder.lumibooks.data.local.entity.ReadingRecordEntity
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import org.json.JSONObject
import androidx.room.Room
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.data.local.database.AppDatabase
import com.huangder.lumibooks.data.local.entity.BookEntity
import com.huangder.lumibooks.data.local.entity.NoteEntity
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

class ArchiveSelectionTest {
    @Test fun allSelectionsRoundTripWithoutReplayingHistory() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        val settings = DataStoreManager(app)
        val identity = SyncIdentityStore(db.syncStateDao())
        val manager = PortableSnapshotManager(app, db, settings, identity,
            MineruTokenStore(app), ExternalTtsTokenStore(app), TranslationTokenStore(app))
        val backup = BackupArchiveManager(app, manager, LegacyBackupImporter(settings, identity))
        val dao = db.bookDao()
        val sync = db.syncStateDao()
        val body = File(app.filesDir, "sample.txt").apply { writeText("contents") }
        val cover = File(app.filesDir, "cover.jpg").apply { writeText("cover") }
        val font = File(app.filesDir, "fonts/test.ttf").apply { parentFile!!.mkdirs(); writeText("font") }
        val book = BookEntity("a", "title", "", body.path, cover.path, "TXT", 100, .5f, createdAt = 1)
        val note = NoteEntity(bookId = "a", chapterIndex = 0, startPosition = 0, endPosition = 1,
            selectedText = "x", note = "old", color = "#abcdef", createdAt = 1, updatedAt = 10, syncId = "n")
        org.robolectric.shadows.ShadowStatFs.registerStats(app.cacheDir.absolutePath, 1_000_000, 900_000, 800_000)
        try {
            dao.insertBook(book)
            db.noteDao().insertNote(note)
            sync.upsertReadingRecords(listOf(ReadingRecordEntity(bookId = "a", date = "2026-01-01",
                duration = 60, startTime = 1, endTime = 61, sourceDeviceId = "device")))
            fun zip(mask: Int) = File(app.cacheDir, "selection-$mask.zip")
            for (mask in 1..7) {
                val scope = BackupScope(mask and 1 != 0, mask and 2 != 0, mask and 4 != 0)
                scope.save(app)
                val result = backup.createScheduled(Uri.fromFile(zip(mask))).first
                assertEquals(scope.isFull, result.isFull)
                ZipFile(zip(mask)).use { file ->
                    val snapshot = PortableSnapshot.fromJson(file.getInputStream(file.getEntry("state.json")).reader().readText())
                    val kinds = snapshot.assets.map { it.kind }
                    assertEquals(scope.books, "book" in kinds)
                    assertEquals(scope.books, "book_cover" in kinds)
                    assertEquals(scope.settings, "font" in kinds)
                    assertEquals(scope.reading, snapshot.notes.isNotEmpty())
                    assertEquals(scope.reading, snapshot.readingRecords.isNotEmpty())
                    assertEquals(scope.reading, snapshot.books.any { it.readingProgress > 0f })
                    if (!scope.settings) assertTrue(snapshot.preferences.isEmpty())
                    assertEquals(snapshot.assets.map { it.archivePath }.toSet() + setOf("state.json", "backup-manifest.json"),
                        file.entries().asSequence().map { it.name }.toSet())
                }
            }
            ZipFile(zip(7)).use { file ->
                ZipOutputStream(zip(0).outputStream()).use { out ->
                    file.entries().asSequence().forEach { entry ->
                        out.putNextEntry(ZipEntry(entry.name))
                        val bytes = file.getInputStream(entry).readBytes()
                        if (entry.name == "backup-manifest.json") {
                            val manifest = JSONObject(String(bytes)).put("version", 1)
                            listOf("reading", "books", "settings").forEach { manifest.remove(it) }
                            out.write(manifest.toString().toByteArray())
                        } else out.write(bytes)
                        out.closeEntry()
                    }
                }
            }
            dao.upsertBooks(listOf(book.copy(lastReadTime = 200, readingProgress = .2f)))
            sync.upsertNotes(listOf(sync.getAllNotes().single().copy(note = "new", updatedAt = 20)))
            repeat(2) {
                for (mask in 0..7) backup.restore(Uri.fromFile(zip(mask)))
            }
            assertEquals(.2f, dao.getBookById("a")!!.readingProgress)
            assertEquals("new", sync.getAllNotes().single().note)
            assertEquals(60L, sync.getAllReadingRecords().single().duration)
            assertEquals(body.path, dao.getBookById("a")!!.filePath)
            assertTrue(font.isFile)
            val newFont = File(font.parentFile, "new.ttf").apply { writeText("new") }
            val photo = File(app.filesDir, "$SPACE_PHOTO_DIR/local.webp").apply {
                parentFile!!.mkdirs()
                writeText("local")
            }
            dao.clearBooks()
            backup.restore(Uri.fromFile(zip(1)))
            assertEquals("local", photo.readText())
            assertEquals("new", newFont.readText())
            val missing = dao.getBookById("a")!!
            assertTrue(missing.isMissing && missing.isCloudOnly && missing.filePath.isBlank())
            assertEquals(64, missing.sourceSha256?.length)
            backup.restore(Uri.fromFile(zip(2)))
            val linked = dao.getBookById("a")!!
            assertFalse(linked.isMissing || linked.isCloudOnly)
            assertEquals("contents", File(linked.filePath).readText())
            assertEquals(.5f, linked.readingProgress)
        } finally {
            db.close()
        }
    }
}
