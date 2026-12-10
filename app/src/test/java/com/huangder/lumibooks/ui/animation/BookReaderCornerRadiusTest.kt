package com.huangder.lumibooks.ui.animation

import org.junit.Assert.*
import org.junit.Test

class BookReaderCornerRadiusTest {
    private val fit = BookReaderMotion.SCREEN_CORNER_FIT
    private val samples = (0..100).map { it / 100f }

    @Test fun `page radius follows the reported display corner`() {
        assertEquals(10f, BookReaderMotion.cornerRadius(10f, 40f, 0f), 0f)
        assertEquals(40f, BookReaderMotion.cornerRadius(10f, 40f, 1f), 0.0001f)
        assertEquals(5f, BookReaderMotion.cornerRadius(10f, 5f, 1f), 0.0001f)
    }

    @Test fun `radius changes monotonically towards the display corner`() {
        for ((start, screen) in listOf(2f to 40f, 10f to 40f, 60f to 30f)) {
            val values = samples.map { BookReaderMotion.cornerRadius(start, screen, it) }
            val target = screen * fit
            values.zipWithNext().forEach { (a, b) ->
                if (target > start) assertTrue("$a -> $b", b + 0.0001f >= a)
                else assertTrue("$a -> $b", b <= a + 0.0001f)
            }
        }
    }

    @Test fun `each window corner follows its matching display corner`() {
        val screen = ScreenCornerRadii(topLeft = 40f, topRight = 32f, bottomRight = 24f, bottomLeft = 16f)

        val start = BookReaderMotion.cornerRadii(8f, screen, 0f)
        assertEquals(ScreenCornerRadii.uniform(8f), start)

        val end = BookReaderMotion.cornerRadii(8f, screen, 1f)
        assertEquals(screen, end)

        val middle = BookReaderMotion.cornerRadii(8f, screen, 0.5f)
        assertTrue(middle.topLeft in 8f..40f)
        assertTrue(middle.topRight in 8f..32f)
        assertTrue(middle.bottomRight in 8f..24f)
        assertTrue(middle.bottomLeft in 8f..16f)
    }

    @Test fun `square displays keep the previous curve`() {
        samples.forEach {
            val expected = BookReaderMotion.cornerRadius(12f, it)
            val actual = BookReaderMotion.cornerRadii(12f, ScreenCornerRadii.uniform(0f), it)
            assertEquals(expected, actual.topLeft, 0f)
            assertEquals(ScreenCornerRadii.uniform(expected), actual)
        }
    }
}
