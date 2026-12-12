package com.huangder.lumibooks.data.backup

import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity
import org.json.JSONObject
import java.io.File

/**
 * Photos readers turned into LUMI Space stickers live in [SPACE_PHOTO_DIR] and are referenced
 * from a wall item's style as `"file": "<dir>/<name>"`. In a portable snapshot the reference
 * becomes `"file": "asset://<id>"` so the photo travels with backups and WebDAV sync.
 */
internal const val SPACE_PHOTO_ASSET_KIND = "space_photo"
internal const val SPACE_PHOTO_DIR = "space_stickers_imported"

private fun styleFile(styleJson: String): String? =
    runCatching { JSONObject(styleJson).optString("file").takeIf { it.isNotBlank() } }.getOrNull()

private fun withStyleFile(styleJson: String, value: String): String =
    runCatching { JSONObject(styleJson).put("file", value).toString() }.getOrDefault(styleJson)

/** The asset a live wall item points at, if any (removed items don't need theirs). */
internal fun SpaceWallItemEntity.spacePhotoAssetId(): String? =
    if (deleted) null else styleFile(styleJson)?.let(::portableAssetId)

/** Swaps a local photo path for an asset reference, registering the file with [addFile]. */
internal inline fun SpaceWallItemEntity.toPortableSpacePhoto(filesDir: File, addFile: (owner: String, file: File) -> String?): SpaceWallItemEntity {
    if (deleted) return this
    val path = styleFile(styleJson)?.takeIf { portableAssetId(it) == null } ?: return this
    val file = File(filesDir, path)
    val id = addFile(file.nameWithoutExtension, file) ?: return this
    return copy(styleJson = withStyleFile(styleJson, "asset://$id"))
}

/**
 * Points a restored wall item back at its photo on this device. When the photo couldn't be
 * restored, keeps whatever this device already had for the item.
 */
internal fun SpaceWallItemEntity.fromPortableSpacePhoto(
    filesDir: File,
    assetPaths: Map<String, String>,
    existing: SpaceWallItemEntity?
): SpaceWallItemEntity {
    val file = styleFile(styleJson) ?: return this
    val id = portableAssetId(file) ?: return this
    val restored = assetPaths[id]?.let { File(it).relativeToOrNull(filesDir)?.invariantSeparatorsPath }
    val local = existing?.let { styleFile(it.styleJson) }?.takeIf { portableAssetId(it) == null }
    val path = restored ?: local ?: return this
    return copy(styleJson = withStyleFile(styleJson, path))
}
