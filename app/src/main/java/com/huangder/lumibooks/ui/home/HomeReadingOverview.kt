package com.huangder.lumibooks.ui.home

import com.huangder.lumibooks.domain.model.Book

internal data class HomeReadingOverview(
    val books: List<Book>,
    val lastRead: Book?,
    val recent: List<Book>,
    val toReadCount: Int
)

internal fun prepareHomeReadingOverview(books: List<Book>): HomeReadingOverview {
    // Keep the original library order when timestamps tie. Only thirteen books can be shown.
    val mostRecent = ArrayList<Book>(13)
    var toReadCount = 0
    for (book in books) {
        if (book.isWantToRead) toReadCount++
        if (mostRecent.size == 13 && book.lastReadTime <= mostRecent.last().lastReadTime) continue
        val index = mostRecent.indexOfFirst { it.lastReadTime < book.lastReadTime }
        if (index < 0) mostRecent.add(book) else mostRecent.add(index, book)
        if (mostRecent.size > 13) mostRecent.removeAt(13)
    }
    return HomeReadingOverview(books, mostRecent.firstOrNull(), mostRecent.drop(1), toReadCount)
}
