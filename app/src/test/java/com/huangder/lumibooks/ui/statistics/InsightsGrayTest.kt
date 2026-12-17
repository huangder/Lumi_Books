package com.huangder.lumibooks.ui.statistics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsGrayTest {
    @Test
    fun preservesAlphaAndSeparatesSeriesInBothThemes() {
        for (dark in listOf(false, true)) {
            val source = InsightsHue.Teal.copy(alpha = .14f)
            val gray = insightsGray(source, dark)
            assertEquals(gray, insightsGray(gray, dark))
            assertEquals(gray.red, gray.green, 0f)
            assertEquals(gray.red, gray.blue, 0f)
            assertEquals(source.alpha, gray.alpha, 0f)
            assertNotEquals(insightsGray(InsightsHue.Teal, dark), insightsGray(InsightsHue.Orange, dark))
            assertTrue((gray.red > .5f) == dark)
        }
    }
}
