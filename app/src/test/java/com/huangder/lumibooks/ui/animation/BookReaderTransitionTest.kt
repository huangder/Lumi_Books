package com.huangder.lumibooks.ui.animation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class BookReaderTransitionTest {
    @Test
    fun `cover crossfades around the thirty percent handoff`() {
        assertEquals(0f, BookReaderMotion.coverFade(0.30f - BookReaderMotion.COVER_CROSSFADE_FRACTION), 0f)
        assertEquals(0.5f, BookReaderMotion.coverFade(0.30f), 0.001f)
        assertEquals(1f, BookReaderMotion.coverFade(0.30f + BookReaderMotion.COVER_CROSSFADE_FRACTION), 0f)
    }

    @Test
    fun `shared key is stable per book`() {
        assertEquals("book-window-abc", BookReaderMotion.sharedKey("abc"))
    }

    @Test
    fun `control point stays close to the straight path`() {
        val start = Offset(100f, 1800f)
        val end = Offset(540f, 1200f)
        val control = BookReaderMotion.controlPoint(
            start = start,
            end = end,
            screenCenter = end,
            offsetPx = 28f
        )
        val midpoint = Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f)
        val distanceFromMidpoint = hypot(
            control.x - midpoint.x,
            control.y - midpoint.y
        )

        assertEquals(28f, distanceFromMidpoint, 0.001f)
        assertTrue(distanceFromMidpoint >= 20f)
        assertTrue(distanceFromMidpoint <= 40f)
    }

    @Test
    fun `quadratic path starts and ends at the requested centers`() {
        val start = Offset(100f, 1800f)
        val end = Offset(540f, 1200f)
        val control = Offset(200f, 1200f)

        assertEquals(start, BookReaderMotion.quadraticPoint(start, control, end, 0f))
        assertEquals(end, BookReaderMotion.quadraticPoint(start, control, end, 1f))
    }

    @Test
    fun `window motion keeps position and size on the same 650 millisecond path`() {
        assertEquals(650, BookReaderMotion.WINDOW_DURATION_MS)
        assertEquals(650, BookReaderMotion.POSITION_DURATION_MS)
        assertEquals(650, BookReaderMotion.SIZE_DURATION_MS)
        assertEquals(0.30f, BookReaderMotion.COVER_STAGE_FRACTION, 0f)
        assertEquals(195, BookReaderMotion.COVER_STAGE_MS)
        assertEquals(BookReaderMotion.WINDOW_DURATION_MS, BookReaderMotion.POSITION_DURATION_MS)
        assertEquals(BookReaderMotion.WINDOW_DURATION_MS, BookReaderMotion.SIZE_DURATION_MS)
    }

    @Test
    fun `cover fit keeps the source aspect instead of stretching`() {
        val source = androidx.compose.ui.geometry.Rect(0f, 0f, 300f, 400f)
        val scale = BookReaderMotion.coverFitScale(
            source = source,
            windowWidth = 1080f,
            windowHeight = 2400f
        )

        assertEquals(3.6f, scale, 0.001f)
        assertEquals(300f / 400f, (source.width * scale) / (source.height * scale), 0.001f)
    }

    @Test
    fun `cover keeps side margins and stops growing before the page window fills the screen`() {
        val screen = Rect(0f, 0f, 400f, 900f)
        val tile = Rect(10f, 100f, 230f, 394f)
        val wideTile = Rect(10f, 100f, 340f, 540f)
        assertEquals(1f, BookReaderMotion.coverScale(tile, tile, screen.width), 0f)
        assertEquals(2.1f, BookReaderMotion.coverScale(Rect(0f, 0f, 100f, 180f), screen, screen.width), 0.001f)
        assertEquals(screen.width * BookReaderMotion.MAX_COVER_WIDTH_FRACTION,
            tile.width * BookReaderMotion.coverScale(tile, screen, screen.width), 0.001f)
        assertEquals(wideTile.width,
            wideTile.width * BookReaderMotion.coverScale(wideTile, screen, screen.width), 0.001f)
    }

    @Test
    fun `library backdrop has a visible but restrained depth effect`() {
        assertTrue(BookReaderMotion.LIBRARY_DIM_ALPHA in 0.2f..0.4f)
        assertEquals(0.90f, BookReaderMotion.LIBRARY_SCALE, 0.001f)
        assertEquals(18f, BookReaderMotion.LIBRARY_BLUR_DP, 0.001f)
    }

    @Test
    fun `phase machine allows open loading ready reader close path`() {
        assertTrue(
            BookReaderTransitionPhase.Library.canTransitionTo(
                BookReaderTransitionPhase.Opening
            )
        )
        assertTrue(
            BookReaderTransitionPhase.Opening.canTransitionTo(
                BookReaderTransitionPhase.ReaderLoading
            )
        )
        assertTrue(
            BookReaderTransitionPhase.ReaderLoading.canTransitionTo(
                BookReaderTransitionPhase.Ready
            )
        )
        assertTrue(
            BookReaderTransitionPhase.Ready.canTransitionTo(
                BookReaderTransitionPhase.Reader
            )
        )
        assertTrue(
            BookReaderTransitionPhase.Reader.canTransitionTo(
                BookReaderTransitionPhase.Closing
            )
        )
        assertTrue(
            BookReaderTransitionPhase.Closing.canTransitionTo(
                BookReaderTransitionPhase.Library
            )
        )
        assertFalse(
            BookReaderTransitionPhase.Library.canTransitionTo(
                BookReaderTransitionPhase.Reader
            )
        )
    }
}
