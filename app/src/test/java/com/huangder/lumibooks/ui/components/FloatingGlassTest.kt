package com.huangder.lumibooks.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.theme.AppSurfaceRole
import com.huangder.lumibooks.ui.icons.LumiSymbols
import com.huangder.lumibooks.ui.icons.controlIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingGlassTest {
    @Test fun lensDisplacementSurvivesDefaultBlurAndFullTransparency() {
        for (profile in FloatingGlass.entries) {
            assertEquals(12.dp, profile.lensHeight)
            assertEquals(24.dp, profile.lensAmount)
            assertTrue(profile.blurRadius(0.55f) < 3.2.dp)
            assertEquals(0.dp, profile.blurRadius(1f))
        }
    }

    @Test fun neutralControlsUseFloatingMaterialWithoutOverridingSpecialSurfaces() {
        fun resolve(
            base: Color = Color.White,
            scrim: Color = Color.Transparent,
            dark: Boolean = false,
            round: Boolean = false,
            edge: Boolean = true,
            role: AppSurfaceRole = AppSurfaceRole.Control,
            preserve: Boolean = false,
            requested: FloatingGlass? = null
        ) = resolveFloatingGlass(requested, role, edge, round, base, scrim, dark, preserve)

        assertSame(FloatingGlass.Filter, resolve())
        assertSame(FloatingGlass.Action, resolve(round = true))
        assertSame(FloatingGlass.Filter, resolve(Color(0xFF1C1C1E), Color.Black, dark = true))
        assertSame(FloatingGlass.Search, resolve(requested = FloatingGlass.Search))
        assertEquals(null, resolve(edge = false))
        assertEquals(null, resolve(Color.Red))
        assertEquals(null, resolve(scrim = Color.Blue))
        assertEquals(null, resolve(Color.Black))
        assertEquals(null, resolve(dark = true))
        assertEquals(null, resolve(role = AppSurfaceRole.Overlay))
        assertEquals(null, resolve(role = AppSurfaceRole.Content))
        assertEquals(null, resolve(preserve = true, requested = FloatingGlass.Navigation))
    }

    @Test fun washFollowsTransparencyAndKeepsTheSearchLabelProtected() {
        for (dark in listOf(false, true)) {
            for (glass in FloatingGlass.entries) {
                val opacity = (0..100).map { glass.opacity(it / 100f, dark) }
                assertTrue(opacity.zipWithNext().all { (a, b) -> a >= b })
                assertTrue(opacity.all { it in 0f..1f })
                assertEquals(0.96f, glass.opacity(-1f, dark), 0.001f)
                assertEquals(0.22f, glass.opacity(2f, dark), 0.001f)
            }
            assertTrue(FloatingGlass.Search.opacity(0.55f, dark) > FloatingGlass.Action.opacity(0.55f, dark))
        }
    }

    @Test fun customVectorsAreDistinctAndKeepTheirOpticalWeight() {
        val icons = with(LumiSymbols) { listOf(edit, more, search, down, list, add, home, library, stats) }
        assertEquals(9, icons.distinctBy { it.name }.size)
        icons.forEach {
            assertSame(it, controlIcon(it))
            assertEquals(24f, it.viewportWidth, 0f)
            assertTrue(it.root.size > 0)
        }
    }
}
