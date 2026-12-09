package com.huangder.lumibooks.ui.components

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabShortcutHoldTest {
    @Test
    fun menuBrieflySqueezesAndReturnsToTabBarWidth() {
        val source = Rect(36f, 720f, 312f, 776f)
        val target = Rect(36f, 628f, 312f, 776f)
        assertEquals(source, LiquidGlassMenuMorph.capsuleBounds(source, target, 0f))
        val lifted = LiquidGlassMenuMorph.capsuleBounds(source, target, 0.20f)
        assertTrue(lifted.width < source.width)
        assertEquals(source.center.x, lifted.center.x, 0.0001f)
        assertEquals(source.bottom, lifted.bottom, 0f)
        assertTrue(lifted.top < source.top)
        assertEquals(target, LiquidGlassMenuMorph.capsuleBounds(source, target, 1f))
    }

    @Test
    fun navigationGlassHonorsBothEndsOfTheTransparencySetting() {
        for (dark in listOf(false, true)) {
            val opaque = navigationGlassScrimAlpha(0f, dark)
            val middle = navigationGlassScrimAlpha(0.55f, dark)
            val clear = navigationGlassScrimAlpha(1f, dark)
            assertTrue(opaque > middle)
            assertTrue(middle > clear)
            assertTrue(opaque > 0.90f)
            assertTrue(clear < 0.20f)
        }
    }

    @Test
    fun openingFadesTheTabsAndRevealsRowsFromTheBottom() {
        val morph = LiquidGlassMenuMorph
        assertEquals(1f, morph.capsuleTabsAlpha(0f), 0f)
        assertEquals(0f, morph.capsuleTabsAlpha(1f), 0f)
        assertTrue(morph.capsuleRowReveal(0.4f, 2, 3) > morph.capsuleRowReveal(0.4f, 0, 3))
        assertEquals(1f, morph.capsuleRowReveal(1f, 0, 3), 0f)
    }
}
