package com.huangder.lumibooks.data.sync

import com.huangder.lumibooks.data.backup.PortableBook
import com.huangder.lumibooks.data.backup.PortableSnapshot
import com.huangder.lumibooks.data.backup.PortableSnapshotMerger
import com.huangder.lumibooks.data.local.entity.BookHighlightRuleStateEntity
import com.huangder.lumibooks.data.local.entity.BookHighlightSettingsEntity
import com.huangder.lumibooks.data.local.entity.HighlightRuleEntity
import com.huangder.lumibooks.data.local.entity.HighlightRuleExclusionEntity
import com.huangder.lumibooks.data.local.entity.NoteEntity
import com.huangder.lumibooks.data.local.entity.BookmarkEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebdavPortableStateSelectionTest {

    @Test
    fun `WebDAV preserves tags and newer tag deletion wins without detaching rules`() {
        val mark = NoteEntity(bookId = "b1", chapterIndex = 0, startPosition = 0, endPosition = 4,
            selectedText = "text", note = "", color = "red", createdAt = 1, syncId = "n1", updatedAt = 10,
            origin = "highlight_rule", sourceRuleId = "r1", sourceMatchKey = "match", tagsJson = "[\"Study\",\"Quote\"]")
        val bookmark = BookmarkEntity(bookId = "b1", chapterIndex = 0, position = 0f, title = "Chapter",
            createdAt = 1, syncId = "m1", updatedAt = 10, tagsJson = "[\"Study\"]")
        val original = snapshot(listOf(book("b1", true))).copy(notes = listOf(mark), bookmarks = listOf(bookmark))
        val stripped = stripHighlightRuleLibraryForWebdav(original)
        assertEquals(mark.tagsJson, stripped.notes.single().tagsJson)
        assertEquals(bookmark.tagsJson, stripped.bookmarks.single().tagsJson)
        val changed = original.copy(notes = listOf(mark.copy(tagsJson = "[]", updatedAt = 20)),
            bookmarks = listOf(bookmark.copy(tagsJson = "[\"Renamed\"]", updatedAt = 20)))
        val merged = PortableSnapshotMerger.merge(stripped, stripHighlightRuleLibraryForWebdav(changed))
        assertEquals("[]", merged.notes.single().tagsJson)
        assertEquals("[\"Renamed\"]", merged.bookmarks.single().tagsJson)
        assertEquals("highlight_rule", merged.notes.single().origin)
        assertEquals("match", merged.notes.single().sourceMatchKey)
        assertEquals(merged, PortableSnapshotMerger.merge(merged, stripped))
    }

    @Test
    fun `automatic WebDAV state excludes rule library but keeps deletion exclusions`() {
        val source = snapshot(emptyList()).copy(
            highlightRules = listOf(
                HighlightRuleEntity(
                    "r1", "Rule", "a", true, 0, 0, null, 0, 2f, 1f, 400,
                    false, sampleText = "", rawJson = "{}", updatedAt = 10
                )
            ),
            bookHighlightRuleStates = listOf(BookHighlightRuleStateEntity("b1", "r1", true, 0)),
            bookHighlightSettings = listOf(BookHighlightSettingsEntity("b1", true, 1)),
            highlightRuleExclusions = listOf(HighlightRuleExclusionEntity("b1", "r1", "match", 10))
        )

        val stripped = stripHighlightRuleLibraryForWebdav(source)

        assertTrue(stripped.highlightRules.isEmpty())
        assertTrue(stripped.bookHighlightRuleStates.isEmpty())
        assertTrue(stripped.bookHighlightSettings.isEmpty())
        assertEquals(source.highlightRuleExclusions, stripped.highlightRuleExclusions)
    }

    @Test
    fun `local downloaded book stays downloaded while remote placeholder stays cloud-only`() {
        val local = snapshot(listOf(book(id = "b1", isCloudOnly = false, metadataUpdatedAt = 2_000L)))
        val remote = snapshot(listOf(book(id = "b1", isCloudOnly = true, metadataUpdatedAt = 1_000L)))
        val merged = PortableSnapshotMerger.merge(local, remote)

        // The generic merger has no body assets in WebDAV snapshots, so it still derives a
        // cloud-only marker. This test documents why the per-device selection below must
        // override it before anything is applied or uploaded.
        assertTrue(merged.books.single().isCloudOnly)

        val forLocal = chooseWebdavBooksForDevice(
            localBooks = local.books,
            remoteBooks = remote.books,
            mergedBooks = merged.books,
            syncLibraryOrganization = true,
            syncReadingData = true,
            forLocal = true
        )
        val forRemote = chooseWebdavBooksForDevice(
            localBooks = local.books,
            remoteBooks = remote.books,
            mergedBooks = merged.books,
            syncLibraryOrganization = true,
            syncReadingData = true,
            forLocal = false
        )

        assertFalse(forLocal.single().isCloudOnly)
        assertTrue(forRemote.single().isCloudOnly)
    }

    @Test
    fun `both placeholders stay cloud-only on both sides`() {
        val local = snapshot(listOf(book(id = "b1", isCloudOnly = true)))
        val remote = snapshot(listOf(book(id = "b1", isCloudOnly = true)))
        val merged = PortableSnapshotMerger.merge(local, remote)

        val forLocal = chooseWebdavBooksForDevice(
            local.books, remote.books, merged.books,
            syncLibraryOrganization = true, syncReadingData = true, forLocal = true
        )
        val forRemote = chooseWebdavBooksForDevice(
            local.books, remote.books, merged.books,
            syncLibraryOrganization = true, syncReadingData = true, forLocal = false
        )

        assertTrue(forLocal.single().isCloudOnly)
        assertTrue(forRemote.single().isCloudOnly)
    }

    @Test
    fun `book present on one side keeps that side value`() {
        val localDownloaded = snapshot(listOf(book(id = "b1", isCloudOnly = false)))
        val emptyRemote = snapshot(emptyList())
        val mergedLocalOnly = PortableSnapshotMerger.merge(localDownloaded, emptyRemote)

        val forLocal = chooseWebdavBooksForDevice(
            localDownloaded.books, emptyRemote.books, mergedLocalOnly.books,
            syncLibraryOrganization = true, syncReadingData = true, forLocal = true
        )
        val forRemote = chooseWebdavBooksForDevice(
            localDownloaded.books, emptyRemote.books, mergedLocalOnly.books,
            syncLibraryOrganization = true, syncReadingData = true, forLocal = false
        )

        assertFalse(forLocal.single().isCloudOnly)
        assertFalse(forRemote.single().isCloudOnly)

        val emptyLocal = snapshot(emptyList())
        val remotePlaceholder = snapshot(listOf(book(id = "b2", isCloudOnly = true)))
        val mergedRemoteOnly = PortableSnapshotMerger.merge(emptyLocal, remotePlaceholder)

        val forLocalRemoteOnly = chooseWebdavBooksForDevice(
            emptyLocal.books, remotePlaceholder.books, mergedRemoteOnly.books,
            syncLibraryOrganization = true, syncReadingData = true, forLocal = true
        )
        val forRemoteOnly = chooseWebdavBooksForDevice(
            emptyLocal.books, remotePlaceholder.books, mergedRemoteOnly.books,
            syncLibraryOrganization = true, syncReadingData = true, forLocal = false
        )

        assertTrue(forLocalRemoteOnly.single().isCloudOnly)
        assertTrue(forRemoteOnly.single().isCloudOnly)
    }

    @Test
    fun `local cloud placeholder remains in local payload when state snapshot omits it`() {
        val local = snapshot(listOf(book(id = "cloud-book", isCloudOnly = true)))
        val remote = snapshot(emptyList())
        val merged = PortableSnapshotMerger.merge(local, remote)

        val localPayload = chooseWebdavBooksForDevice(
            localBooks = local.books,
            remoteBooks = remote.books,
            mergedBooks = merged.books,
            syncLibraryOrganization = true,
            syncReadingData = true,
            forLocal = true
        )

        assertEquals(listOf("cloud-book"), localPayload.map { it.id })
        assertTrue(localPayload.single().isCloudOnly)
    }

    @Test
    fun `partial toggles keep device-local availability and merge only enabled fields`() {
        val local = snapshot(listOf(book(id = "b1", isCloudOnly = false).copy(lastReadTime = 10L)))
        val remote = snapshot(listOf(book(id = "b1", isCloudOnly = true).copy(lastReadTime = 20L)))
        val merged = PortableSnapshotMerger.merge(local, remote)

        // 书架组织开、阅读数据关：元数据用合并结果，进度与 availability 用本机值。
        val orgOnly = chooseWebdavBooksForDevice(
            local.books, remote.books, merged.books,
            syncLibraryOrganization = true, syncReadingData = false, forLocal = true
        )
        assertFalse(orgOnly.single().isCloudOnly)
        assertEquals(10L, orgOnly.single().lastReadTime)

        // 书架组织关、阅读数据开：元数据与本机 availability 用本机值，进度用合并结果。
        val readingOnly = chooseWebdavBooksForDevice(
            local.books, remote.books, merged.books,
            syncLibraryOrganization = false, syncReadingData = true, forLocal = true
        )
        assertFalse(readingOnly.single().isCloudOnly)
        assertEquals(20L, readingOnly.single().lastReadTime)
    }

    @Test
    fun `disabling cover sync strips local cover overwrite while preserving remote cover reference`() {
        val local = snapshot(listOf(book(id = "b1", isCloudOnly = false).copy(coverAssetId = null)))
        val remote = snapshot(listOf(book(id = "b1", isCloudOnly = false).copy(coverAssetId = "remote-cover-1")))
        val merged = PortableSnapshotMerger.merge(local, remote)

        val forLocal = chooseWebdavBooksForDevice(
            localBooks = local.books,
            remoteBooks = remote.books,
            mergedBooks = merged.books,
            syncLibraryOrganization = true,
            syncReadingData = true,
            forLocal = true,
            syncBookCovers = false
        )
        val forRemote = chooseWebdavBooksForDevice(
            localBooks = local.books,
            remoteBooks = remote.books,
            mergedBooks = merged.books,
            syncLibraryOrganization = true,
            syncReadingData = true,
            forLocal = false,
            syncBookCovers = false
        )

        assertEquals(null, forLocal.single().coverAssetId)
        assertEquals("remote-cover-1", forRemote.single().coverAssetId)
    }

    private fun book(
        id: String,
        isCloudOnly: Boolean,
        metadataUpdatedAt: Long = 1_000L
    ) = PortableBook(
        id = id,
        title = "Title",
        author = "Author",
        format = "EPUB",
        lastReadTime = 0L,
        readingProgress = 0f,
        locatorJson = null,
        createdAt = 1_000L,
        isFavorite = false,
        isCloudOnly = isCloudOnly,
        metadataUpdatedAt = metadataUpdatedAt,
        bodyAssetId = null,
        coverAssetId = null,
        remoteLibraryKey = "library",
        remoteFileName = "book.epub",
        remoteFileSize = 100L,
        remoteFileSha256 = null
    )

    private fun snapshot(books: List<PortableBook>) = PortableSnapshot(
        createdAt = 1_000L,
        sourceDeviceId = "device-a",
        preferences = emptyList(),
        books = books,
        folders = emptyList(),
        bookFolderLinks = emptyList(),
        tags = emptyList(),
        bookTagLinks = emptyList(),
        readingRecords = emptyList(),
        bookmarks = emptyList(),
        notes = emptyList(),
        tombstones = emptyList(),
        assets = emptyList()
    )
}
