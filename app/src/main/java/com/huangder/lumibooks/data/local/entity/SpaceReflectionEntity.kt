package com.huangder.lumibooks.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A sentence the reader wrote in LUMI Space: a reply to a daily reunion, or a line sealed
 * when finishing a book. Rows are soft-deleted so backups and WebDAV merges can carry the
 * deletion; [noteSyncId] points at the highlight by its device-independent sync id.
 */
@Entity(
    tableName = "space_reflections",
    indices = [Index(value = ["createdAt"]), Index(value = ["noteSyncId"]), Index(value = ["bookId"])]
)
data class SpaceReflectionEntity(
    @PrimaryKey
    val id: String,
    val kind: String,
    val text: String,
    val noteSyncId: String? = null,
    val bookId: String? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
    val deleted: Boolean = false
) {
    companion object {
        const val KIND_REUNION_REPLY = "reunion_reply"
        const val KIND_BOOK_SEAL = "book_seal"
        /** Written on the back of a cover in the memory card. */
        const val KIND_BOOK_WORDS = "book_words"
    }
}
