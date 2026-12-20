package com.huangder.lumibooks.ui.reader

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderProgressFillTest {
    @Test fun foregroundFollowsFillAcrossDayNightAndBack() {
        val fills = listOf(Color(0xFFD0D0D0), Color(0xFF555555), Color.White, Color(0xFFA5D6A7))
        assertEquals(listOf(Color.Black, Color.White, Color.Black, Color.Black), fills.map(::readerOnFill))
    }

    @Test fun horizontalFillStartsAtReadingEdge() {
        val size = Size(320f, 48f)
        assertEquals(Rect(0f, 0f, 80f, 48f), readerFillBounds(size, 0.25f, false, false))
        assertEquals(Rect(240f, 0f, 320f, 48f), readerFillBounds(size, 0.25f, false, true))
    }

    @Test fun brightnessFillsFromBottomAndClampsAtEndpoints() {
        val size = Size(48f, 160f)
        assertEquals(Rect(0f, 120f, 48f, 160f), readerFillBounds(size, 0.25f, true, true))
        assertEquals(Rect(0f, 160f, 48f, 160f), readerFillBounds(size, -1f, true, false))
        assertEquals(Rect(0f, 0f, 48f, 160f), readerFillBounds(size, 2f, true, false))
    }
}
