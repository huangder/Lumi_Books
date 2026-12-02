package com.huangder.lumibooks.data.backup

import com.huangder.lumibooks.data.local.entity.VocabularyWordEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabularySnapshotTest {
    private fun word(id: String, normalized: String, updated: Long, mastered: Boolean = false) = VocabularyWordEntity(
        id = id, normalized = normalized, displayWord = normalized, headword = normalized, pronunciation = "/x/",
        language = "latn", gloss = "v.跑", glossSource = "wiki-en-zh", customGloss = null, entryJson = "{}",
        firstBookId = "book", lastBookId = "book", contextSentence = "He runs.", chapterIndex = 2, charOffset = 3,
        locatorJson = null, lookupCount = 2, mastered = mastered, createdAt = 1, updatedAt = updated, deleted = false
    )

    private fun snapshot(words: List<VocabularyWordEntity>) = PortableSnapshot(
        createdAt = 1, sourceDeviceId = "device", preferences = emptyList(), books = emptyList(),
        folders = emptyList(), bookFolderLinks = emptyList(), tags = emptyList(), bookTagLinks = emptyList(),
        readingRecords = emptyList(), bookmarks = emptyList(), notes = emptyList(), tombstones = emptyList(),
        assets = emptyList(), vocabulary = words
    )

    @Test fun vocabularySurvivesABackupRoundTrip() {
        val words = listOf(word("a", "run", 5, mastered = true))
        assertEquals(words, PortableSnapshot.fromJson(snapshot(words).toJson()).vocabulary)
    }

    @Test fun olderBackupsHaveNoVocabularyAndEmptyOnesWriteNone() {
        assertFalse(JSONObject(snapshot(emptyList()).toJson()).has("vocabulary"))
        assertTrue(PortableSnapshot.fromJson(snapshot(emptyList()).toJson()).vocabulary.isEmpty())
    }

    @Test fun mergeIdentifiesWordsByTheirNormalizedForm() {
        // Two devices created "run" independently, under different ids.
        val local = snapshot(listOf(word("local-id", "run", 5), word("x", "city", 9)))
        val remote = snapshot(listOf(word("remote-id", "run", 8, mastered = true)))
        val merged = PortableSnapshotMerger.merge(local, remote).vocabulary.associateBy { it.normalized }
        assertEquals(setOf("run", "city"), merged.keys)
        assertEquals("remote-id", merged.getValue("run").id)
        assertTrue(merged.getValue("run").mastered)
    }
}
