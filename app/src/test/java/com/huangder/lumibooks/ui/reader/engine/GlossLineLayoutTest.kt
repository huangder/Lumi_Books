package com.huangder.lumibooks.ui.reader.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossLineLayoutTest {
    /** One unit per character keeps the expectations readable. */
    private val measure: (String) -> Float = { it.length.toFloat() }

    @Test fun aLoneGlossRunsUnderTheFollowingWords() {
        val placed = layoutGlossLine(listOf(GlossSlot(10f, 13f, "v.跑 n.跑步")), rightLimit = 100f, gap = 1f, measure)
        assertEquals(listOf(PlacedGloss(10f, "v.跑 n.跑步")), placed)
    }

    @Test fun aGlossStopsBeforeTheNextGlossDroppingWholeSensesFirst() {
        val placed = layoutGlossLine(listOf(
            GlossSlot(0f, 3f, "v.跑 n.跑步"),
            GlossSlot(6f, 9f, "n.城市")
        ), rightLimit = 100f, gap = 1f, measure)
        assertEquals(PlacedGloss(0f, "v.跑"), placed[0])
        assertEquals(PlacedGloss(6f, "n.城市"), placed[1])
    }

    @Test fun anUnfittableSenseIsEllipsizedButKeepsItsWordWidth() {
        val placed = layoutGlossLine(listOf(
            GlossSlot(0f, 4f, "n.serendipity"),
            GlossSlot(4f, 6f, "adj.x")
        ), rightLimit = 100f, gap = 1f, measure)
        assertEquals("n.s…", placed[0].text)
    }

    @Test fun nothingIsDrawnPastTheRightLimit() {
        val placed = layoutGlossLine(listOf(GlossSlot(95f, 99f, "n.longgloss")), rightLimit = 100f, gap = 1f, measure)
        assertTrue(placed.single().x + measure(placed.single().text) <= 100f)
    }

    @Test fun fitKeepsSurrogatePairsIntact() {
        assertEquals("", fitGloss("😀😀", 0f, measure))
        assertEquals("a…", fitGloss("a😀😀", 3f, measure))
    }
}
