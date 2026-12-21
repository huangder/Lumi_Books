package com.huangder.lumibooks.data.backup

import android.content.Context

enum class BookBackupMode { NONE, ALL, INTERNAL, CUSTOM }

data class BookSelection(
    val folderIds: Set<String> = emptySet(),
    val included: Set<String> = emptySet(),
    val excluded: Set<String> = emptySet()
) {
    fun contains(book: BackupBook): Boolean =
        book.id !in excluded && (book.id in included || book.groups.any(folderIds::contains))

    fun toggle(book: BackupBook): BookSelection = if (contains(book)) {
        copy(included = included - book.id, excluded = excluded + book.id)
    } else copy(included = included + book.id, excluded = excluded - book.id)

    fun folder(id: String, members: List<BackupBook>, select: Boolean): BookSelection {
        val ids = members.mapTo(mutableSetOf()) { it.id }
        return copy(
            folderIds = if (select) folderIds + id else folderIds - id,
            included = included - ids,
            excluded = if (select) excluded - ids else excluded + ids
        )
    }
}

data class BackupScope(
    val reading: Boolean = true,
    val books: Boolean = true,
    val settings: Boolean = true,
    val mode: BookBackupMode = if (books) BookBackupMode.ALL else BookBackupMode.NONE,
    val selection: BookSelection = BookSelection()
) {
    init { require(books == (mode != BookBackupMode.NONE)) }
    val isFull: Boolean get() = reading && mode == BookBackupMode.ALL && settings
    val isEmpty: Boolean get() = !reading && !books && !settings

    fun selects(book: BackupBook): Boolean = when (mode) {
        BookBackupMode.NONE -> false
        BookBackupMode.ALL -> true
        BookBackupMode.INTERNAL -> book.internalFile
        BookBackupMode.CUSTOM -> selection.contains(book)
    }

    fun save(context: Context, scheduled: Boolean = false) {
        require(!isEmpty)
        val key = key(scheduled)
        val mask = (if (reading) 1 else 0) or (if (books) 2 else 0) or (if (settings) 4 else 0)
        preferences(context).edit().putInt(key, mask).putString("$key.mode", mode.name)
            .putStringSet("$key.folders", selection.folderIds)
            .putStringSet("$key.include", selection.included)
            .putStringSet("$key.exclude", selection.excluded).apply()
    }

    companion object {
        private fun key(scheduled: Boolean) = if (scheduled) "scheduled_scope" else "manual_scope"
        private fun preferences(context: Context) =
            context.getSharedPreferences("scheduled_backup", Context.MODE_PRIVATE)

        fun read(context: Context, scheduled: Boolean = false): BackupScope {
            val prefs = preferences(context)
            val key = key(scheduled)
            // Leave the old shared value intact until both profiles have independent choices.
            val fallback = if (scheduled) 5 else 7
            val mask = prefs.getInt(key, prefs.getInt("archive_scope", fallback)).takeIf { it in 1..7 } ?: fallback
            val books = mask and 2 != 0
            val mode = if (!books) BookBackupMode.NONE else BookBackupMode.entries
                .find { it.name == prefs.getString("$key.mode", null) && it != BookBackupMode.NONE } ?: BookBackupMode.ALL
            fun ids(suffix: String) = prefs.getStringSet("$key.$suffix", null).orEmpty().toSet()
            return BackupScope(mask and 1 != 0, books, mask and 4 != 0, mode,
                BookSelection(ids("folders"), ids("include"), ids("exclude")))
        }
    }
}

data class BackupBook(
    val id: String, val title: String, val author: String, val groups: List<String>,
    val internalFile: Boolean, val bytes: Long
)

data class BackupCatalog(
    val books: List<BackupBook>,
    val folders: Map<String, String>,
    val readingBytes: Long,
    val settingsBytes: Long
)
