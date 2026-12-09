package com.huangder.lumibooks.data.repository

import com.huangder.lumibooks.data.local.dao.BookDao
import com.huangder.lumibooks.data.local.entity.BookEntity
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.domain.repository.BookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import com.huangder.lumibooks.data.local.dao.SyncStateDao
import com.huangder.lumibooks.data.local.entity.SyncTombstoneEntity
import com.huangder.lumibooks.data.sync.SyncIdentityStore

private val highlightRuleFormats = BookFormat.entries.filter(BookFormat::supportsHighlightRules).map(BookFormat::name)

class BookRepositoryImpl @Inject constructor(
    private val bookDao: BookDao,
    private val syncStateDao: SyncStateDao,
    private val syncIdentityStore: SyncIdentityStore
) : BookRepository {

    override fun getAllBooks(): Flow<List<Book>> {
        return bookDao.getAllBooks().map { entities ->
            entities.map { it.toDomain() }
        }.flowOn(Dispatchers.Default)
    }

    override fun searchBooks(query: String): Flow<List<Book>> {
        return bookDao.searchBooks(query).map { entities ->
            entities.map { it.toDomain() }
        }.flowOn(Dispatchers.Default)
    }

    override suspend fun getBooksForWebdav(): List<Book> = bookDao.getAllBooksSnapshot().map { it.toDomain() }

    override suspend fun getBookById(bookId: String): Book? {
        return bookDao.getBookById(bookId)?.toDomain()
    }

    override suspend fun getBookBySourceDocumentKey(key: String): Book? =
        bookDao.getBookBySourceDocumentKey(key)?.toDomain()

    override suspend fun getBookBySourceUri(uri: String): Book? =
        bookDao.getBookBySourceUri(uri)?.toDomain()

    override suspend fun getBooksBySourceSha256(sha256: String): List<Book> =
        bookDao.getBooksBySourceSha256(sha256).map { it.toDomain() }

    override suspend fun insertBook(book: Book) {
        bookDao.insertBook(book.toEntity())
    }

    override suspend fun insertExternalBook(book: Book) {
        if (book.format.supportsHighlightRules) {
            bookDao.insertBookWithInheritedHighlightSwitches(book.toEntity(), highlightRuleFormats)
        } else {
            insertBook(book)
        }
    }

    override suspend fun updateBook(book: Book) {
        bookDao.updateBook(book.toEntity())
    }

    override suspend fun updateSourceSha256(bookId: String, sha256: String) {
        bookDao.updateSourceSha256(bookId, sha256)
    }

    override suspend fun updateBookMetadata(book: Book) {
        bookDao.updateBook(book.copy(metadataUpdatedAt = System.currentTimeMillis()).toEntity())
    }

    override suspend fun compareAndSetBookMetadata(
        expected: Book,
        title: String,
        author: String,
        newCoverPath: String?
    ): Boolean = bookDao.compareAndSetBookMetadata(
        id = expected.id,
        expectedTitle = expected.title,
        expectedAuthor = expected.author,
        expectedUpdatedAt = expected.metadataUpdatedAt,
        expectedFilePath = expected.filePath,
        expectedSourceUri = expected.sourceUri,
        expectedSourceName = expected.sourceDisplayName,
        expectedSourceHash = expected.sourceSha256,
        expectedSourceModified = expected.sourceLastModified,
        expectedCoverPath = expected.coverPath,
        title = title,
        author = author,
        newCoverPath = newCoverPath,
        updatedAt = System.currentTimeMillis()
    ) == 1

    override suspend fun setBooksHidden(bookIds: Collection<String>, hidden: Boolean) {
        if (bookIds.isEmpty()) return
        bookDao.setBooksHidden(bookIds.distinct(), hidden, System.currentTimeMillis())
    }

    override suspend fun setBooksArchived(bookIds: Collection<String>, archived: Boolean) {
        if (bookIds.isEmpty()) return
        bookDao.setBooksArchived(bookIds.distinct(), archived, System.currentTimeMillis())
    }

    override suspend fun setManuallyMarkedRead(bookId: String, read: Boolean) {
        bookDao.setManuallyMarkedRead(bookId, read, System.currentTimeMillis())
    }

    override suspend fun deleteBook(book: Book) {
        syncStateDao.upsertTombstones(
            listOf(
                SyncTombstoneEntity(
                    namespace = "book",
                    itemId = book.id,
                    deletedAt = System.currentTimeMillis(),
                    deviceId = syncIdentityStore.deviceId()
                )
            )
        )
        bookDao.deleteBookWithRelatedData(book.id)
    }

    override suspend fun markBookCloudOnly(bookId: String) {
        bookDao.markBookCloudOnly(bookId)
    }

    override suspend fun markBookDownloaded(bookId: String, filePath: String) {
        bookDao.markBookDownloaded(bookId, filePath)
    }

    override suspend fun clearRemoteAssociation(bookId: String) {
        bookDao.clearRemoteAssociation(bookId)
    }

    override suspend fun updateLastReadTime(bookId: String, timestamp: Long) {
        bookDao.updateLastReadTime(bookId, timestamp)
    }

    override suspend fun updateReadingProgress(bookId: String, progress: Float, locatorJson: String?) {
        bookDao.updateReadingProgress(bookId, progress, locatorJson)
    }

    override suspend fun updateReadingPosition(bookId: String, progress: Float, locatorJson: String?) {
        bookDao.updateReadingPosition(bookId, progress, locatorJson)
    }

    private fun BookEntity.toDomain(): Book {
        return Book(
            id = id,
            title = title,
            author = author,
            filePath = filePath,
            coverPath = coverPath,
            format = BookFormat.valueOf(format),
            lastReadTime = lastReadTime,
            readingProgress = readingProgress,
            locatorJson = locatorJson,
            createdAt = createdAt,
            isFavorite = isFavorite,
            isPinned = isPinned,
            isCloudOnly = isCloudOnly,
            remoteLibraryKey = remoteLibraryKey,
            remoteFileName = remoteFileName,
            remoteFileSize = remoteFileSize,
            remoteFileSha256 = remoteFileSha256,
            metadataUpdatedAt = metadataUpdatedAt,
            sourceUri = sourceUri,
            sourceDocumentKey = sourceDocumentKey,
            sourceParentUri = sourceParentUri,
            sourceSha256 = sourceSha256,
            sourceDisplayName = sourceDisplayName,
            sourceLastModified = sourceLastModified,
            isMissing = isMissing,
            isHidden = isHidden,
            isManuallyMarkedRead = isManuallyMarkedRead,
            isArchived = isArchived,
            wantToReadAt = wantToReadAt
        )
    }

    private fun Book.toEntity(): BookEntity {
        return BookEntity(
            id = id,
            title = title,
            author = author,
            filePath = filePath,
            coverPath = coverPath,
            format = format.name,
            lastReadTime = lastReadTime,
            readingProgress = readingProgress,
            locatorJson = locatorJson,
            createdAt = createdAt,
            isFavorite = isFavorite,
            isPinned = isPinned,
            isCloudOnly = isCloudOnly,
            remoteLibraryKey = remoteLibraryKey,
            remoteFileName = remoteFileName,
            remoteFileSize = remoteFileSize,
            remoteFileSha256 = remoteFileSha256,
            metadataUpdatedAt = metadataUpdatedAt,
            sourceUri = sourceUri,
            sourceDocumentKey = sourceDocumentKey,
            sourceParentUri = sourceParentUri,
            sourceSha256 = sourceSha256,
            sourceDisplayName = sourceDisplayName,
            sourceLastModified = sourceLastModified,
            isMissing = isMissing,
            isHidden = isHidden,
            isManuallyMarkedRead = isManuallyMarkedRead,
            isArchived = isArchived,
            wantToReadAt = wantToReadAt
        )
    }
}
