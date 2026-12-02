package com.huangder.lumibooks.vocabulary

import com.huangder.lumibooks.dictionary.DictionaryEntry
import com.huangder.lumibooks.dictionary.DictionaryLookupResult
import com.huangder.lumibooks.dictionary.normalizeDictionaryKey
import org.json.JSONArray
import org.json.JSONObject

/** The compact interlinear gloss chosen for one looked-up word. */
data class GlossChoice(
    val gloss: String,
    val source: String,
    val entry: DictionaryEntry?,
    val headword: String,
    val pronunciation: String
)

/**
 * Builds the short gloss shown under a word: one sense per part of speech (the first
 * one), each clipped to its leading clause, e.g. `n.跑步 v.跑`. Pure so it can be tested
 * without a dictionary database.
 */
object GlossFormatter {
    /** Bilingual first, then the English monolingual dictionary, then anything else installed. */
    private val dictionaryPriority = listOf("wiki-en-zh", "wordnet")
    private const val MAX_PARTS = 4
    private const val MAX_WIDE_CHARS = 12
    private const val MAX_NARROW_CHARS = 24
    const val AI_SOURCE = "ai"

    fun fromLookup(query: String, lookup: DictionaryLookupResult?): GlossChoice? {
        if (lookup == null) return null
        val key = normalizeDictionaryKey(query)
        val ordered = lookup.results.filter { it.entries.isNotEmpty() }.sortedBy { result ->
            dictionaryPriority.indexOf(result.dictionary.id).let { if (it < 0) dictionaryPriority.size else it }
        }
        for (result in ordered) {
            val entry = result.entries.firstOrNull { normalizeDictionaryKey(it.headword) == key }
                ?: result.entries.first()
            val gloss = glossFor(entry)
            if (gloss.isNotBlank()) {
                return GlossChoice(gloss, result.dictionary.id, entry, entry.headword, entry.pronunciation)
            }
        }
        return null
    }

    fun glossFor(entry: DictionaryEntry): String {
        val firstByPos = LinkedHashMap<String, String>()
        for (sense in entry.senses) {
            val pos = abbreviatePartOfSpeech(sense.partOfSpeech)
            if (pos in firstByPos) continue
            val text = shortenDefinition(sense.definition)
            if (text.isNotEmpty()) firstByPos[pos] = text
            if (firstByPos.size >= MAX_PARTS) break
        }
        return firstByPos.entries.joinToString(" ") { (pos, text) -> pos + text }
    }

    /** AI answers are free text ("跑；奔跑。指……"); keep the first clause of the first line. */
    fun fromAiText(text: String): String {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ""
        val withoutLabel = line.replace(Regex("^(翻译|譯文|译文|释义|Translation|Meaning)\\s*[:：]\\s*", RegexOption.IGNORE_CASE), "")
        return shortenDefinition(withoutLabel)
    }

    internal fun abbreviatePartOfSpeech(raw: String): String {
        val value = raw.trim().lowercase()
        if (value.isEmpty()) return ""
        val abbreviation = when (value) {
            "noun", "n", "n.", "名词", "名詞", "proper noun", "专有名词", "專有名詞" -> "n."
            "verb", "v", "v.", "动词", "動詞" -> "v."
            "adjective", "adj", "adj.", "adjective satellite", "s", "a", "形容词", "形容詞" -> "adj."
            "adverb", "adv", "adv.", "r", "副词", "副詞" -> "adv."
            "pronoun", "pron", "代词", "代詞" -> "pron."
            "preposition", "prep", "介词", "介詞" -> "prep."
            "conjunction", "conj", "连词", "連詞" -> "conj."
            "interjection", "intj", "叹词", "嘆詞", "感叹词", "感嘆詞" -> "int."
            "determiner", "det", "限定词", "限定詞" -> "det."
            "numeral", "num", "数词", "數詞" -> "num."
            "article", "冠词", "冠詞" -> "art."
            "phrase", "短语", "短語", "词组", "詞組" -> "phr."
            "prefix", "前缀", "前綴" -> "pref."
            "suffix", "后缀", "後綴" -> "suf."
            "abbreviation", "缩写", "縮寫" -> "abbr."
            else -> null
        }
        return abbreviation ?: if (value.length <= 4) "$value." else ""
    }

    internal fun shortenDefinition(raw: String): String {
        var text = raw.trim()
        // Leading usage labels such as "(informal)" or "（口语）" carry no meaning on their own.
        while (true) {
            val match = Regex("^[(（\\[【][^)）\\]】]{0,24}[)）\\]】]\\s*").find(text) ?: break
            if (match.value.length >= text.length) break
            text = text.substring(match.value.length)
        }
        val cut = text.indexOfFirst { it in "；;，,。(（" }
        if (cut > 0) text = text.substring(0, cut)
        text = text.trim().trimEnd('.', '。', ':', '：')
        if (text.isEmpty()) return ""
        val wide = text.any { isWideChar(it) }
        val limit = if (wide) MAX_WIDE_CHARS else MAX_NARROW_CHARS
        if (text.length <= limit) return text
        if (wide) return text.substring(0, limit) + "…"
        val space = text.lastIndexOf(' ', limit)
        return (if (space >= limit / 2) text.substring(0, space) else text.substring(0, limit)).trimEnd() + "…"
    }

    private fun isWideChar(c: Char): Boolean {
        val block = Character.UnicodeBlock.of(c)
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
            block == Character.UnicodeBlock.HIRAGANA || block == Character.UnicodeBlock.KATAKANA ||
            block == Character.UnicodeBlock.HANGUL_SYLLABLES
    }
}

/** Serializes the subset of [DictionaryEntry] that [DictionaryEntry.fromJson] reads back. */
fun DictionaryEntry.toJson(): JSONObject = JSONObject()
    .put("id", id).put("headword", headword).put("aliases", JSONArray(aliases))
    .put("pronunciation", pronunciation).put("kind", kind).put("sourceUrl", sourceUrl)
    .put("partiallyFiltered", partiallyFiltered)
    .put("senses", JSONArray().apply {
        senses.forEach { sense ->
            put(JSONObject().put("id", sense.id).put("definition", sense.definition)
                .put("partOfSpeech", sense.partOfSpeech)
                .put("examples", JSONArray().apply {
                    sense.examples.forEach { put(JSONObject().put("text", it.text).put("translation", it.translation)) }
                })
                .put("related", JSONArray(sense.related)))
        }
    })
