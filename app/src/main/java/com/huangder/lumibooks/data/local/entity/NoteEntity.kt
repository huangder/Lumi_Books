package com.huangder.lumibooks.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["syncId"], unique = true),
        Index(value = ["bookId", "sourceRuleId", "sourceMatchKey"], unique = true)
    ]
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val bookId: String,
    val chapterIndex: Int,
    val startPosition: Int,
    val endPosition: Int,
    val startLocatorJson: String? = null,
    val endLocatorJson: String? = null,
    val selectedText: String,
    val note: String,
    val color: String,
    val createdAt: Long,
    val type: String = "highlight",
    val syncId: String = "",
    val updatedAt: Long = createdAt,
    @androidx.room.ColumnInfo(defaultValue = "0")
    val isNote: Boolean = note.isNotBlank() || type == "note",
    @androidx.room.ColumnInfo(defaultValue = "'manual'")
    val origin: String = "manual",
    val sourceRuleId: String? = null,
    val sourceMatchKey: String? = null,
    val styleSnapshotJson: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "'[]'")
    val tagsJson: String = "[]",
    @androidx.room.ColumnInfo(defaultValue = "0")
    val isStale: Boolean = false,
    /** Position within the whole book (0..1) captured at creation; null for older notes. */
    val bookProgress: Float? = null,
    @androidx.room.ColumnInfo(defaultValue = "''")
    val photoIds: String = ""
)
