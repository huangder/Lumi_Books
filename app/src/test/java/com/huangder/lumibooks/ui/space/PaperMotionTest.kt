package com.huangder.lumibooks.ui.space

import com.huangder.lumibooks.ui.space.stickers.drawerLiftScale
import org.junit.Assert.*
import org.junit.Test

class PaperMotionTest {
    @Test fun coverLiftsOnlyInTransit() {
        assertEquals(0f, coverDepth(-.1f), .0001f)
        assertEquals(0f, coverDepth(0f), .0001f)
        assertEquals(1f, coverDepth(.5f), .0001f)
        assertEquals(coverDepth(.2f), coverDepth(.8f), .0001f)
        assertEquals(0f, coverDepth(1f), .0001f)
        assertEquals(0f, coverDepth(1.1f), .0001f)
    }

    @Test fun drawerGrowsSmoothlyAndSettlesBeforePeelingEnds() {
        val sizes = (0..100).map { drawerLiftScale(it / 100f) }
        assertTrue(sizes.first() < 1f)
        assertTrue(sizes.zipWithNext().all { (a, b) -> b - a in 0f..0.021f })
        assertEquals(1.18f, sizes[50], .0001f)
        assertEquals(sizes[50], sizes.last(), .0001f)
    }
}
