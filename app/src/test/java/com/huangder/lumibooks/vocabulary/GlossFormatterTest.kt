package com.huangder.lumibooks.vocabulary

import com.huangder.lumibooks.dictionary.DictionaryDescriptor
import com.huangder.lumibooks.dictionary.DictionaryEntry
import com.huangder.lumibooks.dictionary.DictionaryLookupResult
import com.huangder.lumibooks.dictionary.DictionaryResult
import com.huangder.lumibooks.dictionary.DictionarySense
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

    @Test fun aiTextKeepsOnlyTheLeadingClause() {
        assertEquals("跑", GlossFormatter.fromAiText("翻译：跑；奔跑。\n释义：用脚快速移动"))
        assertEquals("短暂的", GlossFormatter.fromAiText("\n短暂的，转瞬即逝的"))
    }

    @Test fun longChineseDefinitionsAreClipped() {
        assertEquals("一二三四五六七八九十甲乙…", GlossFormatter.shortenDefinition("一二三四五六七八九十甲乙丙丁"))
    }
}
