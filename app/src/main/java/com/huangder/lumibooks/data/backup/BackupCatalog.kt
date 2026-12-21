package com.huangder.lumibooks.data.backup

import android.content.Context
import com.huangder.lumibooks.data.local.entity.BookEntity
import com.huangder.lumibooks.data.local.entity.BookFolderCrossRefEntity
import com.huangder.lumibooks.data.local.entity.FolderEntity
import com.huangder.lumibooks.util.BookFileAccess
import com.huangder.lumibooks.util.FileUtils
import java.io.File

internal const val UNGROUPED_BOOKS = "@ungrouped"

internal class BackupGroups(folders: List<FolderEntity>, links: List<BookFolderCrossRefEntity>) {
    private val parents = folders.associateBy { it.id }
    private val membership = links.associate { it.bookId to it.folderId }

    private fun path(id: String?): List<String> {
        val result = linkedSetOf<String>()
        var current = id
        while (current != null && current in parents && result.add(current)) {
            current = parents[current]?.parentId
        }
        return result.toList()
    }

    fun names() = parents.keys.associateWith { id ->
        path(id).asReversed().joinToString(" / ") { parents.getValue(it).name }
    }

    fun book(context: Context, book: BookEntity, measure: Boolean): BackupBook {
        val location = book.filePath
        val internal = FileUtils.isAppManagedBookLocation(context, location)
        val size = when {
            !measure -> 0L
            book.format == "MARKDOWN" && internal -> File(location).parentFile?.walkTopDown()
                ?.filter { it.isFile && it.name != "book.mdpack" }?.sumOf { it.length() } ?: 0L
            else -> BookFileAccess.size(context, location)
        }
        return BackupBook(book.id, book.title, book.author,
            path(membership[book.id]).ifEmpty { listOf(UNGROUPED_BOOKS) }, internal, size)
    }
}

internal fun BookEntity.hasLocalBody() = !isCloudOnly && !isMissing && filePath.isNotBlank()
