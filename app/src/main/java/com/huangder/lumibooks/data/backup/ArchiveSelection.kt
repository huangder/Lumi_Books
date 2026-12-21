package com.huangder.lumibooks.data.backup

import com.huangder.lumibooks.data.local.entity.BookEntity
import com.huangder.lumibooks.data.sync.readingPositionTimestamp
import com.huangder.lumibooks.domain.model.NotePhotos

/** Apply the same category boundary on export and import. WebDAV snapshots bypass it. */
internal fun PortableSnapshot.forArchive(scope: BackupScope, legacyCovers: Boolean = false): PortableSnapshot {
    require(!scope.isEmpty)
    val selectedAssets = assets.filter {
        when (it.kind) {
            "book" -> scope.books
            "book_cover", "folder_cover" -> scope.reading || (legacyCovers && scope.books)
            NotePhotos.KIND -> scope.reading
            else -> scope.settings
        }
    }
    val selectedPreferences = if (scope.settings) preferences else emptyList()
    val wall = if (scope.settings) spaceWallItems else emptyList()
    if (!scope.reading) {
        // A file needs an identity to attach it to an existing book, but no reading history.
        val files = if (!scope.books) emptyList() else books.filter { it.bodyAssetId != null }.map {
            it.copy(coverAssetId = it.coverAssetId.takeIf { legacyCovers }, lastReadTime = 0, readingProgress = 0f, locatorJson = null, isFavorite = false,
                isPinned = false, isManuallyMarkedRead = false, isHidden = false, isArchived = null,
                wantToReadAt = null, metadataUpdatedAt = it.createdAt)
        }
        return PortableSnapshot(
            createdAt = createdAt, sourceDeviceId = sourceDeviceId, preferences = selectedPreferences,
            books = files, folders = emptyList(), bookFolderLinks = emptyList(), tags = emptyList(),
            bookTagLinks = emptyList(), readingRecords = emptyList(), bookmarks = emptyList(),
            notes = emptyList(), tombstones = emptyList(), assets = selectedAssets, spaceWallItems = wall
        )
    }
    return copy(
        preferences = selectedPreferences, assets = selectedAssets, spaceWallItems = wall,
        books = if (scope.books) books else books.map { it.copy(bodyAssetId = null) },
        // A backup adds records. Replaying old sync deletions could erase newer local data.
        tombstones = emptyList()
    )
}

private fun BookEntity.positionTime() = readingPositionTimestamp(
    lastReadTime, createdAt, readingProgress, locatorJson, isManuallyMarkedRead
)

internal fun BookEntity.mergeArchiveBook(
    local: BookEntity?,
    incoming: PortableBook,
    scope: BackupScope
): BookEntity {
    val missing = filePath.isBlank() && (incoming.missingLocalFile || !incoming.isCloudOnly)
    val restored = copy(sourceSha256 = incoming.sourceSha256, isMissing = missing)
    if (local == null) return restored
    val metadata = if (!scope.reading || local.metadataUpdatedAt >= metadataUpdatedAt) local else restored
    val position = if (!scope.reading || local.positionTime() >= positionTime()) local else restored
    val file = if (incoming.bodyAssetId == null || (local.filePath.isNotBlank() && !local.isMissing)) local else restored
    return metadata.copy(
        lastReadTime = position.lastReadTime, readingProgress = position.readingProgress,
        locatorJson = position.locatorJson, isManuallyMarkedRead = position.isManuallyMarkedRead,
        filePath = file.filePath, isCloudOnly = file.isCloudOnly, isMissing = file.isMissing,
        sourceUri = file.sourceUri, sourceDocumentKey = file.sourceDocumentKey,
        sourceParentUri = file.sourceParentUri, sourceSha256 = file.sourceSha256 ?: incoming.sourceSha256,
        sourceDisplayName = file.sourceDisplayName, sourceLastModified = file.sourceLastModified,
        coverPath = coverPath ?: local.coverPath
    )
}
