package com.huangder.lumibooks.data.backup

import android.app.Application
import androidx.room.Room
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.data.local.database.AppDatabase
import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity as Item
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
class SpacePhotoSnapshotTest {
    @Test fun localZipRestoresUnusedCutoutsWithoutPublishingThemToSync() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        val directory = File(app.filesDir, SPACE_PHOTO_DIR).apply { mkdirs() }
        val archive = File(app.cacheDir, "tray.zip")
        val pinned = File(directory, "pinned.webp").apply { writeText("wall") }
        val unused = File(directory, "cut-loose.webp").apply { writeText("tray") }
        val sameBytes = File(directory, "copy.webp").apply { writeText("tray") }
        val pending = File(directory, ".pending.tmp").apply { writeText("partial") }
        try {
            val settings = DataStoreManager(app)
            val identity = SyncIdentityStore(db.syncStateDao())
            val manager = PortableSnapshotManager(app, db, settings, identity,
                MineruTokenStore(app), ExternalTtsTokenStore(app), TranslationTokenStore(app))
            val photo = Item("p", Item.TYPE_STICKER, x = 0f, y = 0f, rotation = 0f, z = 0, createdAt = 1L,
                styleJson = """{"file":"$SPACE_PHOTO_DIR/pinned.webp"}""")
            db.spaceWallDao().upsertAll(listOf(photo))
            val sync = manager.capture(includeBookFiles = false)
            assertEquals(listOf("pinned"), sync.snapshot.assets.filter { it.kind == SPACE_PHOTO_ASSET_KIND }.map { it.ownerId })
            val backups = BackupArchiveManager(app, manager, LegacyBackupImporter(settings, identity))
            val uri = android.net.Uri.fromFile(archive)
            backups.create(uri)
            java.util.zip.ZipFile(archive).use { zip ->
                val snapshot = zip.getInputStream(zip.getEntry("state.json")).bufferedReader().use {
                    PortableSnapshot.fromJson(it.readText())
                }
                val paths = snapshot.assets.filter { it.kind == SPACE_PHOTO_ASSET_KIND }.map { it.archivePath }.toSet()
                assertEquals(2, paths.size)
                assertTrue(paths.all { zip.getEntry(it) != null })
            }
            // Simulate a new device. An in-flight import must not be archived or
            // restored, and merging the archive must leave new local images alone.
            val local = File(directory, "new-local.webp").apply { writeText("new") }
            val importing = File(directory, ".other.tmp").apply { writeText("in progress") }
            listOf(pinned, unused, sameBytes, pending).forEach { assertTrue(it.delete()) }
            org.robolectric.shadows.ShadowStatFs.registerStats(app.cacheDir.absolutePath, 1_000_000, 900_000, 800_000)
            backups.restore(uri)
            assertEquals("wall", pinned.readText())
            assertEquals("tray", unused.readText())
            assertEquals("tray", sameBytes.readText())
            assertEquals("$SPACE_PHOTO_DIR/pinned.webp",
                org.json.JSONObject(db.spaceWallDao().getAll().single().styleJson).getString("file"))
            assertFalse(pending.exists())
            assertEquals("new", local.readText())
            assertEquals("in progress", importing.readText())
        } finally {
            db.close()
            archive.delete()
        }
    }

    @Test fun wallPhotosAreInTheManifestEvenWhenPreferenceSyncIsOff() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        val file = File(app.filesDir, "$SPACE_PHOTO_DIR/sample.webp")
        file.parentFile!!.mkdirs()
        file.writeBytes(byteArrayOf(1, 2, 3, 4))
        try {
            val manager = PortableSnapshotManager(app, db, DataStoreManager(app), SyncIdentityStore(db.syncStateDao()),
                MineruTokenStore(app), ExternalTtsTokenStore(app), TranslationTokenStore(app))
            val photo = Item("p", Item.TYPE_STICKER, x = 0f, y = 0f, rotation = 0f, z = 0, createdAt = 1L,
                styleJson = """{"file":"$SPACE_PHOTO_DIR/sample.webp"}""")
            db.spaceWallDao().upsertAll(listOf(photo, photo.copy(id = "copy")))
            val bundle = manager.capture(includePreferences = false, includeBookFiles = false)
            val snapshot = PortableSnapshot.fromJson(bundle.snapshot.toJson())
            val asset = snapshot.assets.single()
            assertEquals(SPACE_PHOTO_ASSET_KIND, asset.kind)
            assertEquals(setOf(asset.id), snapshot.referencedAssetIds())
            assertEquals(listOf(asset.id, asset.id), snapshot.spaceWallItems.map { it.spacePhotoAssetId() })
            assertArrayEquals(file.readBytes(), bundle.assetSources.getValue(asset.id).openStream().use { it.readBytes() })
        } finally {
            db.close()
            file.delete()
        }
    }
}
