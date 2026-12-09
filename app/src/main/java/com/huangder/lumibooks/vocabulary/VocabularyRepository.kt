package com.huangder.lumibooks.vocabulary

import com.huangder.lumibooks.data.local.dao.VocabularyDao
import com.huangder.lumibooks.data.local.entity.VocabularyWordEntity
import com.huangder.lumibooks.dictionary.DictionaryLookupResult
import com.huangder.lumibooks.dictionary.PERSONAL_DICTIONARY_ID
import com.huangder.lumibooks.dictionary.normalizeDictionaryKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/** Where a word was looked up, used for "back to the text" in the vocabulary book. */
data class VocabularyLookupContext(
    val bookId: String?,
    val sentence: String? = null,
    val chapterIndex: Int = -1,
    val charOffset: Int = -1,
    val locatorJson: String? = null
)

/** Undo token returned by [VocabularyRepository.record]. */
data class VocabularyRecordReceipt(val wordId: String, val normalized: String, val previous: VocabularyWordEntity?)

@Singleton
class VocabularyRepository @Inject constructor(private val dao: VocabularyDao) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val writeLock = Mutex()
    private val versions = AtomicLong()

    /** Words to gloss right now: active, not mastered, with a non-empty gloss. */
    val glossIndex: StateFlow<GlossIndex> = dao.observeActive()
        .map { words -> buildGlossIndex(words, versions.incrementAndGet()) }
        .stateIn(scope, SharingStarted.Eagerly, GlossIndex.EMPTY)

    fun observeActive(): Flow<List<VocabularyWordEntity>> = dao.observeActive()
    fun observeByBook(bookId: String): Flow<List<VocabularyWordEntity>> = dao.observeByBook(bookId)
    fun observeCountByBook(bookId: String): Flow<Int> = dao.observeCountByBook(bookId)
    suspend fun getById(id: String): VocabularyWordEntity? = dao.getById(id)

    /**
     * Adds a looked-up word, or bumps its lookup count. Returns null when the selection
     * is not a word or short phrase (sentences are not vocabulary).
     */
    suspend fun record(
        query: String,
        lookup: DictionaryLookupResult?,
        context: VocabularyLookupContext,
        now: Long = System.currentTimeMillis()
    ): VocabularyRecordReceipt? = writeLock.withLock {
        val normalized = WordMatcher.vocabularyKey(query) ?: return@withLock null
        val display = query.trim().trim { !it.isLetterOrDigit() }
        val choice = GlossFormatter.fromLookup(display, lookup)
        val previous = dao.getByNormalized(normalized)
        val next = if (previous == null) {
            VocabularyWordEntity(
                id = UUID.randomUUID().toString(),
                normalized = normalized,
                displayWord = display,
                headword = choice?.headword?.takeIf { it.isNotBlank() } ?: display,
                pronunciation = choice?.pronunciation.orEmpty(),
                language = guessLanguage(display),
                gloss = choice?.gloss.orEmpty(),
                glossSource = choice?.source.orEmpty(),
                customGloss = null,
                entryJson = choice?.entry?.toJson()?.toString(),
                firstBookId = context.bookId,
                lastBookId = context.bookId,
                contextSentence = context.sentence?.take(MAX_CONTEXT_CHARS),
                chapterIndex = context.chapterIndex,
                charOffset = context.charOffset,
                locatorJson = context.locatorJson,
                lookupCount = 1,
                mastered = false,
                createdAt = now,
                updatedAt = now,
                deleted = false
            )
        } else {
            val replacement = choice?.takeIf {
                it.source == PERSONAL_DICTIONARY_ID || previous.glossSource == GlossFormatter.AI_SOURCE || previous.deleted ||
                    GlossFormatter.fromSavedEntry(previous.entryJson, previous.gloss).isBlank()
            }
            previous.copy(
                headword = replacement?.headword?.ifBlank { previous.headword } ?: previous.headword,
                pronunciation = replacement?.pronunciation ?: previous.pronunciation,
                gloss = replacement?.gloss ?: previous.gloss,
                glossSource = replacement?.source ?: previous.glossSource,
                entryJson = if (replacement != null) replacement.entry?.toJson()?.toString() else previous.entryJson,
                firstBookId = if (previous.deleted) context.bookId else previous.firstBookId ?: context.bookId,
                lastBookId = context.bookId,
                contextSentence = context.sentence?.take(MAX_CONTEXT_CHARS) ?: previous.contextSentence,
                chapterIndex = if (context.chapterIndex >= 0) context.chapterIndex else previous.chapterIndex,
                charOffset = if (context.chapterIndex >= 0) context.charOffset else previous.charOffset,
                locatorJson = context.locatorJson ?: previous.locatorJson,
                lookupCount = if (previous.deleted) 1 else previous.lookupCount + 1,
                // Looking a "mastered" word up again means it is not mastered after all.
                mastered = false,
                updatedAt = now,
                deleted = false
            )
        }
        dao.upsert(next)
        VocabularyRecordReceipt(next.id, normalized, previous)
    }

    /** Undoes [record]: restores the previous row, or removes a word that was new. */
    suspend fun undo(receipt: VocabularyRecordReceipt, now: Long = System.currentTimeMillis()) = writeLock.withLock {
        val previous = receipt.previous
        if (previous == null) dao.softDelete(receipt.wordId, now)
        else dao.upsert(previous.copy(updatedAt = now))
    }

    /** Fills the gloss from the AI translation when no local dictionary answered. */
    suspend fun applyAiFallback(normalized: String, translation: String, now: Long = System.currentTimeMillis()) =
        writeLock.withLock {
            val word = dao.getByNormalized(normalized) ?: return@withLock
            if (word.deleted || word.gloss.isNotBlank()) return@withLock
            val gloss = GlossFormatter.fromAiText(translation)
            if (gloss.isBlank()) return@withLock
            dao.upsert(word.copy(gloss = gloss, glossSource = GlossFormatter.AI_SOURCE, updatedAt = now))
        }

    suspend fun setMastered(id: String, mastered: Boolean) =
        dao.setMastered(id, mastered, System.currentTimeMillis())

    suspend fun setCustomGloss(id: String, gloss: String?) =
        dao.setCustomGloss(id, gloss?.trim()?.takeIf { it.isNotEmpty() }, System.currentTimeMillis())

    suspend fun delete(id: String) = dao.softDelete(id, System.currentTimeMillis())

    companion object {
        const val MAX_CONTEXT_CHARS = 400

        fun buildGlossIndex(words: List<VocabularyWordEntity>, version: Long): GlossIndex {
            val forms = HashMap<String, String>()
            for (word in words) {
                if (word.deleted || word.mastered) continue
                val gloss = (word.customGloss?.takeIf { it.isNotBlank() }
                    ?: GlossFormatter.fromSavedEntry(word.entryJson, word.gloss)).trim()
                if (gloss.isEmpty()) continue
                forms.putIfAbsent(word.normalized, gloss)
                val headword = normalizeDictionaryKey(word.headword)
                if (headword.isNotEmpty()) forms.putIfAbsent(headword, gloss)
            }
            return GlossIndex(version, forms)
        }

        internal fun guessLanguage(word: String): String {
            val letter = word.firstOrNull { it.isLetter() } ?: return ""
            return when (Character.UnicodeScript.of(letter.code)) {
                Character.UnicodeScript.LATIN -> "latn"
                Character.UnicodeScript.CYRILLIC -> "cyrl"
                Character.UnicodeScript.GREEK -> "grek"
                Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> "ja"
                Character.UnicodeScript.HANGUL -> "ko"
                Character.UnicodeScript.HAN -> "hani"
                else -> ""
            }
        }
    }
}
