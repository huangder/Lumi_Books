package com.huangder.lumibooks.ui.components

import android.app.Application
import android.graphics.*
import android.view.View
import androidx.compose.ui.geometry.Rect
import com.huangder.lumibooks.ui.theme.detectLiquidGlassCapability
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassFusionTest {
    @Test fun onlyCloseAlignedShellsConnect() {
        val a = Rect(0f, 0f, 248f, 56f)
        val b = Rect(260f, 0f, 316f, 56f)
        assertTrue(canFuse(a, b, 1f))
        assertFalse(canFuse(a, b.translate(5f, 0f), 1f))
        assertFalse(canFuse(a, b.translate(0f, 5f), 1f))
        assertFalse(canFuse(a, b.translate(-15f, 0f), 1f))
    }

    @Test fun androidCompilesTheFusionProgramAndBindsTheBackdrop() {
        val shader = RuntimeShader(GlassFusionShader)
        shader.setFloatUniform("leftCap", 134f, 38f, 96f, 28f)
        shader.setFloatUniform("rightCap", 298f, 38f, 0f, 28f)
        shader.setFloatUniform("material", 0.46f, 0.46f, 0f, 1f)
        shader.setFloatUniform("optics", 1f, 1f, 1f, 0f)
        shader.setFloatUniform("lens", 12f, 24f)
        assertNotNull(RenderEffect.createRuntimeShaderEffect(shader, "content"))
    }

    @Test @Config(sdk = [30])
    fun preRenderEffectStillOffersGlassOnHardwareExceptEInk() {
        val view = object : View(RuntimeEnvironment.getApplication()) {
            override fun isHardwareAccelerated() = true
        }
        assertTrue(detectLiquidGlassCapability(view).supported)
        assertFalse(detectLiquidGlassCapability(view).hdrSupported)
        assertFalse(detectLiquidGlassCapability(view, eInkMode = true).supported)
    }
}
