package com.huangder.lumibooks.ui.reader

import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.huangder.lumibooks.ui.reader.engine.lensMesh
import com.huangder.lumibooks.ui.reader.engine.lensFollow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN")
class ReaderBubbleMotionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun lensKeepsCenterStraightAndDoesNotFoldEdges() {
        val points = lensMesh(112f, 74f, 32, 22)
        fun x(i: Int, j: Int) = points[2 * (j * 33 + i)]
        fun y(i: Int, j: Int) = points[2 * (j * 33 + i) + 1]
        for (i in 0..32) for (j in 0..22) {
            if (i > 0) assertTrue(x(i, j) > x(i - 1, j))
            if (j > 0) assertTrue(y(i, j) > y(i, j - 1))
        }
        assertEquals(70f, x(20, 11), .001f)
        assertEquals(37f, y(20, 11), .001f)
        assertEquals(101.5f, x(29, 11), .001f)
        assertTrue(x(30, 11) in 105.3f..106f)
        assertTrue(x(32, 11) > 112f)
    }

    @Test fun underlineTurnsDownAtTheRimAndNeverCurlsBack() {
        val mesh = lensMesh(112f, 74f, 64, 44)
        fun y(i: Int, j: Int) = mesh[2 * (j * 65 + i) + 1]
        val baseline = y(32, 26)
        assertEquals(baseline, y(54, 26), .001f)
        for (i in 33..64) {
            assertTrue(y(i, 26) >= y(i - 1, 26))
            assertEquals(y(i, 26), y(64 - i, 26), .001f)
            assertEquals(74f, y(i, 26) + y(i, 18), .001f)
        }
    }

    @Test fun underlineHasVisibleDeflectionInsideTheClippedRim() {
        val mesh = lensMesh(134f, 82f, 64, 44)
        val baseline = mesh[2 * (26 * 65 + 32) + 1]
        // Measure 2dp inside the right arc, clear of the 1.3dp inner highlight.
        var previousRadius = 0f
        var previousY = baseline
        for (i in 32..64) {
            val index = 2 * (26 * 65 + i)
            val y = mesh[index + 1]
            val radius = kotlin.math.hypot((mesh[index] - 93f).coerceAtLeast(0f), y - 41f)
            if (radius >= 39f) {
                val t = (39f - previousRadius) / (radius - previousRadius)
                val bend = previousY + t * (y - previousY) - baseline
                assertTrue("visible bend = $bend dp", bend in .45f.. .90f)
                return
            }
            previousRadius = radius
            previousY = y
        }
        fail("Mesh did not cover the aperture")
    }

    @Test fun changingLinesTracksWithoutJumpingOrOvershooting() {
        val first = lensFollow(100f, 150f, 16f)
        assertTrue(first in 101f..124f)
        val reversed = lensFollow(first, 80f, 16f)
        assertTrue(reversed > 80f && reversed < first)
        assertEquals(first, lensFollow(lensFollow(100f, 150f, 8f), 150f, 8f), .001f)
        var y = reversed
        repeat(20) { y = lensFollow(y, 80f, 16f) }
        assertEquals(80f, y, 0f)
    }

    @Test fun copyCanInterruptExitAndEventuallyDisappears() {
        var event by mutableIntStateOf(0)
        compose.setContent { ReaderCopyFeedback(event) { event = 0 } }
        compose.mainClock.autoAdvance = false
        fun frames(count: Int) = repeat(count) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.runOnIdle { event = 1 }
        frames(35)
        compose.onNodeWithText("\u5df2\u590d\u5236").assertExists()
        compose.runOnIdle { event = 0 }
        frames(4)
        compose.onNodeWithText("\u5df2\u590d\u5236").assertExists()
        compose.runOnIdle { event = 2 }
        frames(20)
        compose.onNodeWithText("\u5df2\u590d\u5236").assertExists()
        frames(80)
        compose.onNodeWithText("\u5df2\u590d\u5236").assertDoesNotExist()
    }
}
