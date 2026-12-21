package com.huangder.lumibooks.ui.reader

import com.huangder.lumibooks.domain.model.Note
import com.huangder.lumibooks.ui.reader.engine.ReaderAnnotationStyle
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubHighlightRoutingTest {
    @Test
    fun reusesCommandsAcrossPageTurnsAndInvalidatesChanges() {
        val cache = EpubHighlightCommands()
        val notes = mutableListOf(note().copy(styleSnapshotJson = """{"fontType":"serif"}"""))
        val fonts = mutableMapOf("serif" to EpubRuleFont("first.ttf"))
        val style = ReaderAnnotationStyle()
        val first = cache.script(notes, fonts, style)
        assertSame(first, cache.script(notes.toList(), fonts.toMap(), style.copy()))
        fonts["serif"] = EpubRuleFont("second.ttf")
        val updated = cache.script(notes, fonts, style)
        assertTrue(updated.contains("second.ttf"))
        assertNotSame(updated, cache.script(notes, fonts, style.copy(highlightHeightDp = 2f)))
        notes.clear()
        val empty = cache.script(notes, fonts, style)
        assertTrue(empty.contains("setHighlights([],"))
        cache.clear()
        assertNotSame(empty, cache.script(notes, fonts, style))
    }

    @Test
    fun bundledAndCustomRuleFontsCarryTheirRegisteredFontUrls() {
        val fonts = mapOf("serif" to "LumiRuleSerif", "kaiti" to "LumiRuleKaiTi",
            "fangsong" to "LumiRuleFangSong", "custom:font-id" to "LumiRule_font-id")
        fonts.forEach { (type, family) ->
            val styled = note().copy(styleSnapshotJson = """{"fontType":"$type"}""")
            val url = "https://reader.local/$type.ttf"
            val descriptor = if (type == "kaiti" || type == "fangsong") "400" else "200 900"
            val style = highlightsJson(listOf(styled), mapOf(type to EpubRuleFont(url, descriptor)))
                .getJSONObject(0).getJSONObject("ruleStyle")
            assertEquals(family, style.getString("fontFamily"))
            assertEquals(url, style.getString("fontUrl"))
            assertEquals(descriptor, style.getString("fontWeightDescriptor"))
        }
    }

    @Test
    fun routesOnlyNotesForTheRenderedChapterAndKeepsOrder() {
        val notes = listOf(
            note(id = 1, chapterIndex = 3, text = "first"),
            note(id = 2, chapterIndex = 1, text = "other"),
            note(id = 3, chapterIndex = 3, text = "second")
        )

        assertEquals(
            listOf(1L, 3L),
            epubNotesForChapter(notes, chapterIndex = 3).map { it.id }
        )
    }

    @Test
    fun missingChapterHasNoNotes() {
        assertEquals(emptyList<Note>(), epubNotesForChapter(listOf(note()), chapterIndex = 9))
    }

    @Test
    fun ruleMarksKeepTheirRenderingButCarryTheirOriginToTheTapHandler() {
        val generated = note().copy(
            origin = Note.ORIGIN_HIGHLIGHT_RULE,
            sourceRuleId = "rule",
            sourceMatchKey = "match",
            styleSnapshotJson = """{"textColor":-65536,"underlineMode":1}""",
            tags = listOf("tag")
        )
        val payload = highlightsJson(listOf(generated, generated.copy(styleSnapshotJson = null)))

        assertEquals(2, payload.length())
        assertTrue(payload.getJSONObject(0).getBoolean("generatedByRule"))
        assertEquals(generated.selectedText, payload.getJSONObject(0).getString("exact"))
        assertEquals(1, payload.getJSONObject(0).getJSONObject("ruleStyle").getInt("underlineMode"))
        assertEquals("#ff0000ff", payload.getJSONObject(0).getJSONObject("ruleStyle").getString("textColor"))
        assertTrue(payload.getJSONObject(1).getBoolean("generatedByRule"))
    }

    @Test
    fun manualUnderlinesAndDetachedRuleMarksRemainTappableWithStyleSnapshots() {
        val manual = note().copy(
            type = "underline",
            styleSnapshotJson = """{"textColor":-65536,"underlineMode":2}"""
        )
        val detached = manual.copy(
            origin = Note.ORIGIN_HIGHLIGHT_RULE, sourceRuleId = "rule", sourceMatchKey = "match"
        ).detachFromHighlightRule()
        val payload = highlightsJson(listOf(note(), manual, detached))

        for (index in 0 until payload.length()) {
            assertFalse(payload.getJSONObject(index).getBoolean("generatedByRule"))
        }
        assertEquals(2, payload.getJSONObject(1).getJSONObject("ruleStyle").getInt("underlineMode"))
        assertEquals(2, payload.getJSONObject(2).getJSONObject("ruleStyle").getInt("underlineMode"))
        assertFalse(payload.getJSONObject(1).getJSONObject("ruleStyle").has("textColor"))
        assertFalse(payload.getJSONObject(2).getJSONObject("ruleStyle").has("textColor"))
        assertEquals(2, payload.getJSONObject(1).getJSONObject("ruleStyle").getInt("highlightMode"))
        assertEquals(2, payload.getJSONObject(2).getJSONObject("ruleStyle").getInt("highlightMode"))
    }

    private fun note(
        id: Long = 1,
        chapterIndex: Int = 0,
        text: String = "text"
    ) = Note(
        id = id,
        bookId = "book",
        chapterIndex = chapterIndex,
        startPosition = 0,
        endPosition = text.length,
        selectedText = text,
        note = "",
        color = "#FFEB3B",
        createdAt = 1
    )
}
