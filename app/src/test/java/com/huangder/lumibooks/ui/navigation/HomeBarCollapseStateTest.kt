package com.huangder.lumibooks.ui.navigation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeBarCollapseStateTest {
    private fun state(enabled: Boolean = true) = HomeBarCollapseState(thresholdPx = 24f).also { it.enabled = enabled }

    @Test fun readingFurtherDownCollapsesOnlyAfterTheThreshold() {
        val state = state()
        state.onVerticalScroll(consumedY = -10f, availableY = 0f)
        assertFalse(state.collapsed)
        state.onVerticalScroll(consumedY = -14f, availableY = 0f)
        assertTrue(state.collapsed)
    }

    @Test fun scrollingBackUpExpandsAgain() {
        val state = state()
        state.onVerticalScroll(-30f, 0f)
        assertTrue(state.collapsed)
        state.onVerticalScroll(12f, 0f)
        assertTrue(state.collapsed)
        state.onVerticalScroll(12f, 0f)
        assertFalse(state.collapsed)
    }

    @Test fun directionChangeRestartsTheMeasurement() {
        val state = state()
        state.onVerticalScroll(-20f, 0f)
        state.onVerticalScroll(5f, 0f)
        // The earlier downward travel must not count toward a new collapse.
        state.onVerticalScroll(-20f, 0f)
        assertFalse(state.collapsed)
        state.onVerticalScroll(-4f, 0f)
        assertTrue(state.collapsed)
    }

    @Test fun pullingPastTheTopExpands() {
        val state = state()
        state.onVerticalScroll(-40f, 0f)
        assertTrue(state.collapsed)
        state.onVerticalScroll(consumedY = 0f, availableY = 8f)
        assertFalse(state.collapsed)
    }

    @Test fun disabledStateIgnoresScrollAndDisablingExpands() {
        val disabled = state(enabled = false)
        disabled.onVerticalScroll(-100f, 0f)
        assertFalse(disabled.collapsed)

        val enabled = state()
        enabled.onVerticalScroll(-100f, 0f)
        assertTrue(enabled.collapsed)
        enabled.enabled = false
        assertFalse(enabled.collapsed)
    }

    @Test fun horizontalPagerScrollDoesNotCollapse() {
        val state = state()
        state.connection.onPostScroll(Offset(-200f, 0f), Offset(-50f, 0f), NestedScrollSource.UserInput)
        assertFalse(state.collapsed)
        state.connection.onPostScroll(Offset(0f, -30f), Offset.Zero, NestedScrollSource.UserInput)
        assertTrue(state.collapsed)
    }
}
