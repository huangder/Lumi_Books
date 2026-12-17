package com.huangder.lumibooks.ui.components

import androidx.compose.ui.unit.IntSize
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.ui.reader.swatchAt
import com.kyant.backdrop.backdropSampleSize
import org.junit.Assert.assertEquals
import org.junit.Test

class LumiInteractionTest {
    @Test fun cyclicClockRoundTripsEveryMinute() {
        for (minute in 0 until 1440) {
            val hour = minute / 60
            val tick = 60000 + minute % 60
            assertEquals(minute, wheelTime(hour + 24000, tick, false, true))
            assertEquals(minute, wheelTime(hour % 12 + 12000, tick, hour >= 12, false))
        }
    }

    @Test fun swatchDragCancelsOutsideAndUsesNearestSlot() {
        assertEquals(-1, swatchAt(-1f, 182f, 6))
        assertEquals(-1, swatchAt(182f, 182f, 6))
        for (slot in 0..5) {
            assertEquals(slot, swatchAt((11 + slot * 32) * 3f, 546f, 6))
        }
    }

    @Test fun motionBufferUsesQuarterResolutionAndRoundsUp() {
        assertEquals(IntSize(251, 50), backdropSampleSize(IntSize(1001, 200), VisualMotion.MovingGlassScale))
    }
}
