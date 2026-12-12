package com.huangder.lumibooks.ui.space.wall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallPlacementTest {
    private val clips = setOf("binder", "pink", "mint", "paper", "bear", "washi_pink", "washi_blue", "kraft")

    @Test fun coverPoseIsDeterministicAndInRange() {
        for (i in 0 until 500) {
            val id = "book-$i"
            val p = WallPlacement.coverPose(id)
            assertEquals(p, WallPlacement.coverPose(id))
            assertTrue(p.rotation in -7f..7f)
            assertTrue(p.scale in 0.92f..1.08f)
            assertTrue(p.clip == null || p.clip in clips)
            assertTrue(p.clipOffset in -0.45f..0.45f)
        }
    }

    @Test fun sequentialPlacementKeepsOverlapBounded() {
        val boxes = mutableListOf<WallBox>()
        for (i in 0 until 30) {
            val id = "cover-$i"
            val (x, y) = WallPlacement.place(boxes, WallPlacement.COVER_WIDTH, WallPlacement.COVER_HEIGHT, WallPlacement.seedOf(id))
            boxes += WallBox(x, y, WallPlacement.COVER_WIDTH, WallPlacement.COVER_HEIGHT)
        }
        for (i in boxes.indices) for (j in i + 1 until boxes.size) {
            val limit = WallPlacement.MAX_OVERLAP * minOf(boxes[i].area, boxes[j].area) + 0.01f
            assertTrue("overlap $i/$j", boxes[i].overlap(boxes[j]) <= limit)
        }
    }

    @Test fun firstItemGoesToOrigin() {
        assertEquals(0f to 0f, WallPlacement.place(emptyList(), 100f, 100f, 1L))
    }

    @Test fun boundsOfEmptyIsNull() {
        assertNull(WallPlacement.bounds(emptyList()))
    }

    @Test fun boundsCoversAllBoxes() {
        val b = WallPlacement.bounds(listOf(WallBox(0f, 0f, 10f, 10f), WallBox(20f, 10f, 10f, 10f)))!!
        assertEquals(30f, b.w, 0.001f)
        assertEquals(20f, b.h, 0.001f)
        assertEquals(10f, b.cx, 0.001f)
        assertEquals(5f, b.cy, 0.001f)
    }
}
