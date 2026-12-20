package com.huangder.lumibooks.data.backup

import android.content.Context

/** Device-local selection shared by manual and scheduled ZIP exports. */
data class BackupScope(
    val reading: Boolean = true,
    val books: Boolean = true,
    val settings: Boolean = true
) {
    val isFull: Boolean get() = reading && books && settings
    val isEmpty: Boolean get() = !reading && !books && !settings

    fun save(context: Context) {
        require(!isEmpty)
        val mask = (if (reading) 1 else 0) or (if (books) 2 else 0) or (if (settings) 4 else 0)
        preferences(context).edit().putInt(KEY, mask).apply()
    }

    companion object {
        private const val KEY = "archive_scope"
        private fun preferences(context: Context) =
            context.getSharedPreferences("scheduled_backup", Context.MODE_PRIVATE)

        fun read(context: Context): BackupScope {
            val mask = preferences(context).getInt(KEY, 7)
            if (mask !in 1..7) return BackupScope()
            return BackupScope(mask and 1 != 0, mask and 2 != 0, mask and 4 != 0)
        }
    }
}
