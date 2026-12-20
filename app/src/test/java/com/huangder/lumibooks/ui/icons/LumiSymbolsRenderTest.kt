package com.huangder.lumibooks.ui.icons

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LumiSymbolsRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun renderCoreSymbolsAtToolbarAndCaptionSizes() {
        val icons = with(LumiSymbols) { listOf(
            home, library, stats, search, edit, add, more, list,
            back, forward, left, right, up, down, check, close,
            folder, book, open, bookmark, heart, note, marker, translate,
            share, trash, download, upload, sync, cloud, refresh, grid,
            settings, font, sun, moon, palette, lock, eye, hide,
            previous, play, pause, next, headphones, stop, confirmed, tag
        ) }
        assertEquals(48, icons.distinctBy { it.name }.size)
        icons.forEach { assertSame(it, controlIcon(it)) }
        lateinit var painters: List<Painter>
        compose.setContent { painters = icons.map { rememberVectorPainter(it) } }
        compose.runOnIdle {
            for (pixels in listOf(16, 24, 96)) {
                val sheet = Bitmap.createBitmap(8 * pixels, 6 * pixels, Bitmap.Config.ARGB_8888)
                val out = android.graphics.Canvas(sheet)
                painters.forEachIndexed { index, painter ->
                    val bitmap = Bitmap.createBitmap(pixels, pixels, Bitmap.Config.ARGB_8888)
                    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()),
                        Size(pixels.toFloat(), pixels.toFloat())) {
                        with(painter) { draw(size) }
                    }
                    var ink = 0L
                    for (y in 0 until pixels) for (x in 0 until pixels) {
                        ink += android.graphics.Color.alpha(bitmap.getPixel(x, y))
                    }
                    val fraction = ink / (pixels * pixels * 255f)
                    assertTrue("${icons[index].name} at $pixels px: $fraction", fraction in 0.04f..0.65f)
                    out.drawBitmap(bitmap, (index % 8 * pixels).toFloat(), (index / 8 * pixels).toFloat(), null)
                    bitmap.recycle()
                }
                val file = File("build/reports/lumi-symbols/core-$pixels.png")
                file.parentFile.mkdirs()
                file.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
                sheet.recycle()
            }
        }
    }
}
