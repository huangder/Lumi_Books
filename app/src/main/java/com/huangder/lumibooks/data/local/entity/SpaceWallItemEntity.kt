package com.huangder.lumibooks.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One thing pinned to the LUMI Space handbook wall: a book cover, a sticker, a line of text
 * or a note. Positions are in wall units (dp at 100% zoom) around an unbounded origin.
 * Rows are soft-deleted so a cover the reader took down is never put back automatically,
 * and so backups and WebDAV merges carry the removal.
 */
@Entity(
    tableName = "space_wall_items",
    indices = [Index(value = ["refId"]), Index(value = ["updatedAt"])]
)
data class SpaceWallItemEntity(
    @PrimaryKey
    val id: String,
    val type: String,
    /** Book id for covers, sticker id for stickers; null for text and notes. */
    val refId: String? = null,
    val text: String? = null,
    val x: Float,
    val y: Float,
    val rotation: Float,
    val scale: Float = 1f,
    val z: Int,
    /** Clip decoration on covers ("binder", "pink", "mint", "paper", "tape"); null for none. */
    val clip: String? = null,
    /** Clip position along the top edge, -1..1. */
    val clipOffset: Float = 0f,
    /** Free-form style for text and notes (font, colour, paper); JSON, may be empty. */
    val styleJson: String = "",
    val locked: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
    val deleted: Boolean = false
) {
    companion object {
        const val TYPE_BOOK = "book"
        const val TYPE_STICKER = "sticker"
        const val TYPE_TEXT = "text"
        const val TYPE_NOTE = "note"
    }
}
