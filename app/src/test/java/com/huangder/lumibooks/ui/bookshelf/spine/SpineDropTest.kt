package com.huangder.lumibooks.ui.bookshelf.spine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpineDropTest {
    @Test fun `a restored viewport includes books on both sides of a bay boundary but not their neighbours`() {
        val ids = (1..12).map { "folder:$it" }
        val pages = SpineArrangement(ids, emptyMap()).layout(100f, 140f, 3)
        val visible = mutableMapOf<String, Int>()
        SpineDrop.collectVisible(pages[0], 50f, 150f, visible)
        SpineDrop.collectVisible(pages[1], -50f, 50f, visible)
        assertEquals(mapOf("folder:2" to 0, "folder:4" to 1, "folder:6" to 2,
            "folder:7" to 0, "folder:9" to 1, "folder:11" to 2), visible)
    }

    @Test fun `empty rows and edge padding do not count as visible books`() {
        val page = SpineArrangement(listOf("folder:1"), mapOf("folder:1" to 2)).layout(100f, 140f, 3).single()
        val visible = mutableMapOf<String, Int>()
        SpineDrop.collectVisible(page, -90f, 10f, visible)
        assertTrue(visible.isEmpty())
        SpineDrop.collectVisible(page, 0f, 100f, visible)
        assertEquals(mapOf("folder:1" to 2), visible)
    }

    @Test fun `entrance stays inside the clearance and stops at the last visible row`() {
        for (rows in 1..4) {
            val end = SpineDrop.duration(rows)
            assertTrue(end <= 240)
            for (row in 0 until rows) {
                assertEquals(0f, SpineDrop.lift(0f, row), 0f)
                assertEquals(0f, SpineDrop.lift(end.toFloat(), row), 0f)
                val heights = (0..end).map { SpineDrop.lift(it.toFloat(), row) }
                assertTrue(heights.all { it in 0f..1f })
                assertEquals(1f, heights.max(), 0f)
            }
            assertTrue(SpineDrop.lift(end - 1f, rows - 1) > 0f)
        }
    }

    @Test fun `landing has a short feedback window and no late tick`() {
        val window = (0..SpineDrop.duration(4)).filter { SpineDrop.landing(it.toFloat()) }
        assertEquals(0f, SpineDrop.lift(window.first().toFloat(), 0), 0f)
        assertTrue(SpineDrop.lift(window.first() - 1f, 0) > 0f)
        assertFalse(SpineDrop.landing(SpineDrop.duration(1).toFloat()))
        assertFalse(SpineDrop.landing(2_600f))
    }

    @Test fun `each folder can claim exactly one entrance without changing scroll`() {
        val scene = "drop-test-" + System.nanoTime()
        SpineShelfSession.saveScroll(scene, 2, 110)
        assertFalse(SpineShelfSession.dropPlayed(scene))
        assertTrue(SpineShelfSession.claimDrop(scene))
        assertFalse(SpineShelfSession.claimDrop(scene))
        assertTrue(SpineShelfSession.claimDrop("$scene/child"))
        assertEquals(2 to 110, SpineShelfSession.scrollOf(scene))
    }
}
