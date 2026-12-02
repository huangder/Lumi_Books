package com.huangder.lumibooks.vocabulary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordMatcherTest {
    private val index = GlossIndex(1, mapOf("run" to "v.跑", "city" to "n.城市", "stop" to "v.停", "make up" to "v.编造"))

    private fun glossed(text: String) = WordMatcher.findGlosses(text, index).map { text.substring(it.start, it.end) to it.text }

    @Test fun matchesExactWordsCaseInsensitively() {
        assertEquals(listOf("Run" to "v.跑"), glossed("Run, Forrest."))
    }

    @Test fun matchesCommonInflections() {
        assertEquals(
            listOf("running" to "v.跑", "cities" to "n.城市", "stopped" to "v.停", "runs" to "v.跑"),
            glossed("running cities stopped runs")
        )
    }

    @Test fun doesNotMatchInsideOtherWords() {
        assertTrue(glossed("brunch rerun").isEmpty())
    }

    @Test fun phrasesWinOverTheirFirstWord() {
        assertEquals(listOf("make  up" to "v.编造"), glossed("they make  up stories"))
    }

    @Test fun unspacedScriptsMatchBySubstring() {
        val japanese = GlossIndex(2, mapOf("猫" to "cat"))
        val text = "吾輩は猫である"
        assertEquals(listOf(3 to 4), WordMatcher.findGlosses(text, japanese).map { it.start to it.end })
    }

    @Test fun vocabularyKeyRejectsSentences() {
        assertEquals("run", WordMatcher.vocabularyKey(" Run! "))
        assertEquals("make up", WordMatcher.vocabularyKey("make up"))
        assertNull(WordMatcher.vocabularyKey("This is a whole sentence, not a word."))
        assertNull(WordMatcher.vocabularyKey("1234"))
    }

    @Test fun contextSentenceStopsAtSentenceBoundaries() {
        val text = "First one. The quick fox runs away! Next sentence."
        val start = text.indexOf("runs")
        assertEquals("The quick fox runs away!", ContextSentence.extract(text, start, start + 4))
    }
}
