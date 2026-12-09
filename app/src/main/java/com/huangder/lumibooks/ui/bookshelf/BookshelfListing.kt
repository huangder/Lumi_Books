package com.huangder.lumibooks.ui.bookshelf

import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookFolderLink
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.domain.model.BookTagLink
import com.huangder.lumibooks.domain.model.BookshelfLayout
import com.huangder.lumibooks.domain.model.FolderPreviewPlanner
import com.huangder.lumibooks.domain.model.LibraryFolder
import com.huangder.lumibooks.domain.model.LibraryFolderAncestry
import com.huangder.lumibooks.domain.model.LibraryTag
import com.huangder.lumibooks.ui.home.HomeUiState

internal data class BookshelfSelection(val folderId: String?, val filter: BookshelfFilter)

internal fun HomeUiState.savedBookshelfSelection(): BookshelfSelection {
    val filter = if (bookshelfLayoutMode == BookshelfLayout.CoverFlow) BookshelfFilter.All
        else BookshelfFilter.decode(bookshelfLastFilter)
    return BookshelfSelection(
        folderId = bookshelfLastFolderId?.takeIf { id -> folders.any { it.id == id } },
        filter = filter.takeUnless { it is BookshelfFilter.Tag && tags.none { tag -> tag.id == it.tagId } }
            ?: BookshelfFilter.All
    )
}

internal data class PreparedBookshelf(
    val selection: BookshelfSelection,
    val hiddenBooks: List<Book>,
    val listing: BookshelfListing
)

internal data class BookshelfListingInput(
    val books: List<Book>,
    val folders: List<LibraryFolder>,
    val folderLinks: List<BookFolderLink>,
    val tags: List<LibraryTag>,
    val tagLinks: List<BookTagLink>,
    val folderId: String?,
    val filter: BookshelfFilter
)

internal data class BookshelfListing(
    val books: List<Book> = emptyList(),
    val folders: List<LibraryFolder> = emptyList(),
    val path: List<LibraryFolder> = emptyList(),
    val totalFolderCounts: Map<String, Int> = emptyMap(),
    val folderCounts: Map<String, Int> = emptyMap(),
    val finishedFolderCounts: Map<String, Int> = emptyMap(),
    val finishedBookCount: Int = 0,
    val folderPreviews: Map<String, List<Book?>> = emptyMap(),
    val tagIdsByBook: Map<String, Set<String>> = emptyMap(),
    val tagNamesByBook: Map<String, List<String>> = emptyMap()
)

internal fun BookshelfListingInput.prepare(): BookshelfListing {
    val tagsById = tags.associateBy { it.id }
    val linksByBook = tagLinks.groupBy { it.bookId }
    val tagIdsByBook = linksByBook.mapValues { (_, links) ->
        links.flatMapTo(mutableSetOf()) { it.effectiveTagIds(tagsById) }
    }
    val tagNamesByBook = linksByBook.mapValues { (_, links) ->
        links.mapNotNull { tagsById[it.tagId]?.name }
    }
    val booksById = books.associateBy { it.id }
    // Home supplies only visible books. Exclude any stale links to hidden or archived books.
    val visibleLinks = folderLinks.filter { it.bookId in booksById }
    val folderByBook = visibleLinks.associate { it.bookId to it.folderId }
    val ancestry = LibraryFolderAncestry(folders)
    val matchingIds = if (filter == BookshelfFilter.All) booksById.keys else {
        books.asSequence().filter { book -> filter.matches(book, tagIdsByBook[book.id].orEmpty()) }
            .mapTo(HashSet()) { it.id }
    }
    val totalCounts = folders.associate { it.id to 0 }.toMutableMap()
    val counts = totalCounts.toMutableMap()
    val finishedCounts = totalCounts.toMutableMap()
    for (link in visibleLinks) {
        val matches = link.bookId in matchingIds
        val finished = matches && booksById.getValue(link.bookId).isReadingFinished
        for (ancestor in ancestry.of(link.folderId)) {
            totalCounts[ancestor] = totalCounts.getValue(ancestor) + 1
            if (matches) counts[ancestor] = counts.getValue(ancestor) + 1
            if (finished) finishedCounts[ancestor] = finishedCounts.getValue(ancestor) + 1
        }
    }
    val visibleFolders = foldersWithMatchingBooks(folders, folderId, counts, filter != BookshelfFilter.All)
    val livePreviews = FolderPreviewPlanner.selectBookIdsByFolder(books, visibleFolders, visibleLinks, ancestry)
    val folderPreviews = visibleFolders.associate { folder ->
        val preview = livePreviews.getValue(folder.id).ifEmpty { folder.previewBookIds.orEmpty() }
        val present = preview.filterTo(HashSet()) { id ->
            folderByBook[id]?.let { folder.id in ancestry.of(it) } == true
        }
        folder.id to FolderPreviewPlanner.slots(preview, booksById, present)
    }
    return BookshelfListing(
        books = books.filter { it.id in matchingIds && folderByBook[it.id] == folderId },
        folders = visibleFolders,
        path = folderPath(folders, folderId),
        totalFolderCounts = totalCounts,
        folderCounts = counts,
        finishedFolderCounts = finishedCounts,
        finishedBookCount = books.count { it.isReadingFinished },
        folderPreviews = folderPreviews,
        tagIdsByBook = tagIdsByBook,
        tagNamesByBook = tagNamesByBook
    )
}

private fun BookshelfFilter.matches(book: Book, tagIds: Set<String>): Boolean = when (this) {
    BookshelfFilter.All -> true
    BookshelfFilter.EpubMobi -> book.isEpubMobi()
    BookshelfFilter.Pdf -> book.format == BookFormat.PDF
    BookshelfFilter.Markdown -> book.format == BookFormat.MARKDOWN
    BookshelfFilter.Txt -> book.format == BookFormat.TXT
    BookshelfFilter.Comic -> book.format == BookFormat.CBZ
    BookshelfFilter.Favorites -> book.isFavorite
    is BookshelfFilter.Tag -> tagId in tagIds
}
