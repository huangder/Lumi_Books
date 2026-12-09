package com.huangder.lumibooks.vocabulary

import com.huangder.lumibooks.dictionary.DictionaryDescriptor
import com.huangder.lumibooks.dictionary.DictionaryEntry
import com.huangder.lumibooks.dictionary.DictionaryLookupResult
import com.huangder.lumibooks.dictionary.DictionaryResult
import com.huangder.lumibooks.dictionary.DictionarySense
import com.huangder.lumibooks.data.local.entity.VocabularyWordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GlossFormatterTest {
    private fun descriptor(id: String) = DictionaryDescriptor(id, id, "", "1", "", "", "", "", "", "", "", 0, 0, "", 1, 1)
    private fun entry(headword: String, vararg senses: Pair<String, String>) = DictionaryEntry(
        id = headword, headword = headword,
        senses = senses.mapIndexed { i, (pos, definition) -> DictionarySense("s$i", definition, pos) }
    )

    @Test fun takesTheFirstSenseOfEachPartOfSpeech() {
        val gloss = GlossFormatter.glossFor(entry("run",
            "verb" to "跑；奔跑", "verb" to "经营", "noun" to "跑步，赛跑", "noun" to "一段时间"))
        assertEquals("v.跑 n.跑步", gloss)
    }

    @Test fun prefersTheBilingualDictionaryOverWordNet() {
        val lookup = DictionaryLookupResult(results = listOf(
            DictionaryResult(descriptor("wordnet"), listOf(entry("run", "verb" to "move fast by using one's feet"))),
            DictionaryResult(descriptor("wiki-en-zh"), listOf(entry("run", "动词" to "跑")))
        ))
        val choice = GlossFormatter.fromLookup("Run", lookup)!!
        assertEquals("wiki-en-zh", choice.source)
        assertEquals("v.跑", choice.gloss)
    }

    @Test fun fallsBackToWordNetAndShortensEnglishDefinitions() {
        val lookup = DictionaryLookupResult(results = listOf(
            DictionaryResult(descriptor("wordnet"), listOf(entry("serendipity",
                "noun" to "(informal) good luck in making unexpected and fortunate discoveries")))
        ))
        assertEquals("n.good luck in making…", GlossFormatter.fromLookup("serendipity", lookup)!!.gloss)
    }

    @Test fun noLocalResultMeansNoGloss() {
        assertNull(GlossFormatter.fromLookup("xyz", DictionaryLookupResult()))
        assertNull(GlossFormatter.fromLookup("xyz", null))
    }

    @Test fun skipsAffixEntriesAndStripsLabelsBeforePickingASense() {
        val lookup = DictionaryLookupResult(results = listOf(
            DictionaryResult(descriptor("wiki-en-zh"), listOf(
                entry("run", "prefix" to "无关义项"),
                entry("run", "verb" to "[informal, dated]", "verb" to "［英］【口语】（旧） 跑；奔跑")
            ))
        ))
        assertEquals("v.跑", GlossFormatter.fromLookup("run", lookup)?.gloss)
        assertEquals("v.跑", GlossFormatter.glossFor(entry("run", "前綴" to "无关义项", "verb" to "跑")))
    }

    @Test fun savedDictionaryGlossesAreReformattedWhileCustomGlossesTakePriority() {
        val word = VocabularyWordEntity(
            id = "1", normalized = "run", displayWord = "Run", headword = "run",
            pronunciation = "", language = "latn", gloss = "pref.无关 v.[informal] 跑",
            glossSource = "wiki-en-zh", customGloss = null,
            entryJson = entry("run", "prefix" to "无关", "verb" to "[informal] 跑").toJson().toString(),
            firstBookId = null, lastBookId = null, contextSentence = null, chapterIndex = 0,
            charOffset = 0, locatorJson = null, lookupCount = 1, mastered = false,
            createdAt = 0, updatedAt = 0, deleted = false
        )
        assertEquals("v.跑", VocabularyRepository.buildGlossIndex(listOf(word), 1).forms["run"])
        val edited = word.copy(customGloss = "自己的解释")
        assertEquals("自己的解释", VocabularyRepository.buildGlossIndex(listOf(edited), 2).forms["run"])
    }

    @Test fun aiTextKeepsOnlyTheLeadingClause() {
        assertEquals("跑", GlossFormatter.fromAiText("翻译：跑；奔跑。\n释义：用脚快速移动"))
        assertEquals("短暂的", GlossFormatter.fromAiText("\n短暂的，转瞬即逝的"))
    }

    @Test fun longChineseDefinitionsAreClipped() {
        assertEquals("一二三四五六七八九十甲乙…", GlossFormatter.shortenDefinition("一二三四五六七八九十甲乙丙丁"))
    }
}
