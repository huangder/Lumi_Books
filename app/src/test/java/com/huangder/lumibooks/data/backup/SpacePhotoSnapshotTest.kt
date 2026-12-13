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
