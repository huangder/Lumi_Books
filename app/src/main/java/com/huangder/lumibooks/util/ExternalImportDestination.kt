package com.huangder.lumibooks.util

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

/** An unset destination means "ask". Only a currently writable tree can be selected for moves. */
internal sealed interface ExternalImportDestination {
    val key: String

    data object CopyIntoApp : ExternalImportDestination {
        override val key = "copy"
    }

    data class Folder(val name: String, val treeUri: String) : ExternalImportDestination {
        override val key get() = treeUri
    }

    companion object {
        fun resolve(key: String?, folders: List<Folder>): ExternalImportDestination? =
            if (key == CopyIntoApp.key) CopyIntoApp else folders.firstOrNull { it.treeUri == key }
    }
}

/** Called on IO. A saved URI alone does not imply the provider still accepts new files. */
internal fun Context.externalImportFolders(directories: List<String>): List<ExternalImportDestination.Folder> {
    if (directories.isEmpty()) return emptyList()
    val writable = contentResolver.persistedUriPermissions
        .filter { it.isReadPermission && it.isWritePermission }
        .mapTo(mutableSetOf()) { it.uri.toString() }
    return directories.filter { it in writable }.mapNotNull { value ->
        runCatching {
            val tree = Uri.parse(value)
            val id = DocumentsContract.getTreeDocumentId(tree)
            val root = DocumentsContract.buildDocumentUriUsingTree(tree, id)
            contentResolver.query(
                root, arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_FLAGS), null, null, null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val flags = cursor.getColumnIndex(Document.COLUMN_FLAGS)
                if (flags >= 0 && !cursor.isNull(flags) &&
                    (cursor.getInt(flags) and Document.FLAG_DIR_SUPPORTS_CREATE) == 0
                ) return@use null
                val name = cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
                    .takeIf { it >= 0 }?.let { cursor.getString(it) }?.takeIf(String::isNotBlank)
                    ?: id.substringAfter(':').trim('/').substringAfterLast('/').ifBlank { id }
                ExternalImportDestination.Folder(name, value)
            }
        }.getOrNull()
    }
}
