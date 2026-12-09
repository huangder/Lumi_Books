package com.huangder.lumibooks.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabMenuHoldTrackerTest {
    private fun tracker() = TabMenuHoldTracker(holdMillis = 400L, stillRadius = 10f)

    @Test fun restingOnTheSlotOpensAfterTheHold() {
        val hold = tracker()
        assertFalse(hold.update(100f, 20f, inSlot = true, timeMillis = 0L))
        assertEquals(400L, hold.deadline())
        assertFalse(hold.update(104f, 22f, inSlot = true, timeMillis = 399L))
        assertTrue(hold.update(103f, 21f, inSlot = true, timeMillis = 400L))
    }

    @Test fun aFastSwipeAcrossTheSlotNeverOpens() {
        val hold = tracker()
        var time = 0L
        var x = 0f
        // 40px every 16ms: a quick fling that keeps moving through and past the slot.
        while (x < 400f) {
            assertFalse(hold.update(x, 20f, inSlot = x in 200f..300f, timeMillis = time))
            x += 40f
            time += 16L
        }
    }

    @Test fun keepMovingInsideTheSlotRestartsTheWait() {
        val hold = tracker()
        hold.update(200f, 20f, inSlot = true, timeMillis = 0L)
        assertFalse(hold.update(215f, 20f, inSlot = true, timeMillis = 300L))
        assertEquals(700L, hold.deadline())
        assertFalse(hold.update(216f, 20f, inSlot = true, timeMillis = 699L))
        assertTrue(hold.update(216f, 20f, inSlot = true, timeMillis = 700L))
    }

    @Test fun leavingTheSlotResets() {
        val hold = tracker()
        hold.update(200f, 20f, inSlot = true, timeMillis = 0L)
        assertFalse(hold.update(120f, 20f, inSlot = false, timeMillis = 350L))
        assertNull(hold.deadline())
        assertFalse(hold.update(200f, 20f, inSlot = true, timeMillis = 500L))
        assertFalse(hold.update(200f, 20f, inSlot = true, timeMillis = 899L))
        assertTrue(hold.update(200f, 20f, inSlot = true, timeMillis = 900L))
    }
}

class TabMenuRowTrackerTest {
    @Test fun rowsWaitUntilTheFingerLeavesTheOpenPoint() {
        val rows = TabMenuRowTracker(armDistance = 12f)
        rows.start(100f, 150f, armed = false)
        rows.move(104f, 145f)
        assertFalse(rows.armed)
        // Lifting here keeps the menu open for a tap instead of picking the row under the finger.
        assertEquals(TabMenuRelease.Stay, rows.release(row = 2, insidePanel = true))
        rows.move(104f, 130f)
        assertTrue(rows.armed)
        assertEquals(TabMenuRelease.Select, rows.release(row = 1, insidePanel = true))
    }

    @Test fun aLongSidewaysTravelAlsoArms() {
        val rows = TabMenuRowTracker(armDistance = 12f)
        rows.start(100f, 150f, armed = false)
        rows.move(120f, 150f)
        assertFalse(rows.armed)
        rows.move(130f, 150f)
        assertTrue(rows.armed)
    }

    @Test fun releaseOutsideThePanelCloses() {
        val rows = TabMenuRowTracker(armDistance = 12f)
        rows.start(100f, 150f, armed = true)
        assertEquals(TabMenuRelease.Close, rows.release(row = -1, insidePanel = false))
        assertEquals(TabMenuRelease.Stay, rows.release(row = -1, insidePanel = true))
    }
}

class TabMenuGeometryTest {
    // Three 48px rows with 8px padding: a 160px panel.
    private val geometry = TabMenuGeometry(rowCount = 3, rowHeight = 48f, padding = 8f)

    @Test fun rowsAreAnchoredToTheBottomEdge() {
        assertEquals(160f, geometry.panelHeight)
        assertEquals(0, geometry.rowAt(50f, 8f, width = 300f, height = 160f))
        assertEquals(2, geometry.rowAt(50f, 151f, width = 300f, height = 160f))
        // Half grown (height 108): the rows keep their distance from the bottom edge.
        assertEquals(2, geometry.rowAt(50f, 99f, width = 300f, height = 108f))
        assertEquals(1, geometry.rowAt(50f, 50f, width = 300f, height = 108f))
    }

    @Test fun paddingAndOutsideHitNothing() {
        assertEquals(-1, geometry.rowAt(50f, 4f, width = 300f, height = 160f))
        assertEquals(-1, geometry.rowAt(50f, 156f, width = 300f, height = 160f))
        assertEquals(-1, geometry.rowAt(-1f, 60f, width = 300f, height = 160f))
        assertTrue(geometry.contains(10f, 10f, width = 300f, height = 160f))
        assertFalse(geometry.contains(10f, -20f, width = 300f, height = 160f))
    }

    @Test fun motionCurvesStayInRange() {
        assertEquals(1f, tabMenuTabsAlpha(0f))
        assertEquals(0f, tabMenuTabsAlpha(0.6f))
        assertEquals(0f, tabMenuRowAlpha(0.1f, row = 2, rowCount = 3))
        assertEquals(1f, tabMenuRowAlpha(1f, row = 0, rowCount = 3))
        // The row nearest the bar shows up before the one furthest away.
        assertTrue(tabMenuRowAlpha(0.5f, row = 2, rowCount = 3) > tabMenuRowAlpha(0.5f, row = 0, rowCount = 3))
    }
}
