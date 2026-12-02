package com.huangder.lumibooks.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One word the reader looked up while foreign-language mode was on. Rows are kept
 * (soft-deleted) so WebDAV merges can carry removals; [normalized] is unique so the
 * same word looked up in different books accumulates into one entry.
 */
@Entity(
    tableName = "vocabulary_words",
    indices = [Index(value = ["normalized"], unique = true), Index(value = ["updatedAt"])]
)
data class VocabularyWordEntity(
    @PrimaryKey
    val id: String,
    /** Lower-case NFKC form of [displayWord]; the identity of the word. */
    val normalized: String,
    val displayWord: String,
    /** Dictionary headword (base form) when it differs from what was selected. */
    val headword: String,
    val pronunciation: String,
    val language: String,
    /** Compact interlinear gloss, e.g. `n.跑步 v.跑`. Empty until a source answers. */
    val gloss: String,
    /** Dictionary id the gloss came from, or `ai`. */
    val glossSource: String,
    /** User-edited gloss; shown instead of [gloss] when not null. */
    val customGloss: String?,
    /** Full dictionary entry JSON for the detail page. */
    val entryJson: String?,
    val firstBookId: String?,
    val lastBookId: String?,
    val contextSentence: String?,
    val chapterIndex: Int,
    val charOffset: Int,
    val locatorJson: String?,
    val lookupCount: Int,
    val mastered: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean
) {
    val effectiveGloss: String get() = customGloss?.takeIf { it.isNotBlank() } ?: gloss
}
