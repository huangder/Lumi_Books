package com.huangder.lumibooks.data.backup

import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.File

class SpacePhotoAssetsTest {
    private val filesDir = File("/data/files")
    private val assetId = "a".repeat(64) + "-" + "b".repeat(16)

    private fun photo(file: String, deleted: Boolean = false) = SpaceWallItemEntity(
        id = "sticker-1", type = SpaceWallItemEntity.TYPE_STICKER, x = 0f, y = 0f, rotation = 0f, z = 0, createdAt = 1L,
        styleJson = JSONObject().put("w", 120).put("file", file).toString(), deleted = deleted
    )

    private fun fileOf(item: SpaceWallItemEntity) = JSONObject(item.styleJson).getString("file")

    @Test
    fun photoPathBecomesAssetReferenceAndBack() {
        var registered: Pair<String, File>? = null
        val portable = photo("$SPACE_PHOTO_DIR/abc.webp").toPortableSpacePhoto(filesDir) { owner, file ->
            registered = owner to file
            assetId
        }
        assertEquals("abc" to File(filesDir, "$SPACE_PHOTO_DIR/abc.webp"), registered)
        assertEquals("asset://$assetId", fileOf(portable))
        assertEquals(assetId, portable.spacePhotoAssetId())
        assertEquals(120, JSONObject(portable.styleJson).getInt("w"))

        val restored = portable.fromPortableSpacePhoto(
            filesDir, mapOf(assetId to File(filesDir, "$SPACE_PHOTO_DIR/abc.webp").path), existing = null
        )
        assertEquals("$SPACE_PHOTO_DIR/abc.webp", fileOf(restored))
    }

    @Test
    fun missingAssetKeepsThisDevicesPhoto() {
        val local = photo("$SPACE_PHOTO_DIR/local.webp")
        val restored = photo("asset://$assetId").fromPortableSpacePhoto(filesDir, emptyMap(), local)
        assertEquals("$SPACE_PHOTO_DIR/local.webp", fileOf(restored))
    }

    @Test
    fun bundledStickersAndRemovedItemsAreLeftAlone() {
        val bundled = SpaceWallItemEntity(id = "s", type = SpaceWallItemEntity.TYPE_STICKER, x = 0f, y = 0f, rotation = 0f, z = 0, createdAt = 1L, styleJson = """{"src":"free/a.webp"}""")
        assertSame(bundled, bundled.toPortableSpacePhoto(filesDir) { _, _ -> error("not a photo") })
        val removed = photo("$SPACE_PHOTO_DIR/abc.webp", deleted = true)
        assertSame(removed, removed.toPortableSpacePhoto(filesDir) { _, _ -> error("removed") })
        assertNull(photo("asset://$assetId", deleted = true).spacePhotoAssetId())
    }
}
