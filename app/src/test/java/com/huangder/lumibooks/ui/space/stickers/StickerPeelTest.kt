package com.huangder.lumibooks.ui.space.stickers

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StickerPeelTest {
    @Test fun trayRastersAreNativeSizeAndWallZoomIsBounded() {
        val cell = IntSize(200, 200)
        assertEquals(1f, stickerRasterScale(cell, true), 0f)
        assertEquals(2f, stickerRasterScale(cell, false), 0f)
        val huge = IntSize(2700, 3000)
        assertEquals(256f, stickerRasterScale(huge, true) * huge.height, .01f)
        assertEquals(720f, stickerRasterScale(huge, false) * huge.height, .01f)
    }

    @Test fun concurrentTrayRequestsShareWorkAndRespectMemoryBudget() = runBlocking {
        val tile = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val cache = StickerRenderCache(tile.allocationByteCount * 16)
        var active = 0
        var peak = 0
        var rendered = 0
        suspend fun request(key: String) = cache.getOrRender(key) {
            rendered++
            active++
            peak = maxOf(peak, active)
            yield()
            active--
            tile.copy(Bitmap.Config.ARGB_8888, false).asImageBitmap()
        }
        val first = List(256) { async { request("tile-${it % 16}") } }.awaitAll()
        assertEquals(16, rendered)
        assertEquals(2, peak)
        repeat(256) { assertSame(first[it % 16], first[it]) }
        repeat(100) { for (i in 0..15) request("tile-$i") }
        assertEquals(16, rendered)
        request("next")
        request("tile-0")
        assertEquals(18, rendered)
        assertFalse(first.first()!!.asAndroidBitmap().isRecycled)
    }

    @Test fun dieCutMaskLeavesInkEdgeShadowAndTransparentMargin() = runBlocking {
        val source = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        Canvas(source).drawCircle(40f, 40f, 30f, Paint().apply { color = Color.BLUE })
        val spec = StickerRenderSpec("test", 100, 104, 10f, 4f, Color.WHITE, 0x40000000,
            0f, false, null, 0f, null)
        val output = renderDieCut(source, spec).asAndroidBitmap()
        assertEquals(Color.BLUE, output.getPixel(50, 50))
        assertEquals(Color.WHITE, output.getPixel(85, 50))
        assertTrue(Color.alpha(output.getPixel(50, 92)) in 1..254)
        assertEquals(Color.TRANSPARENT, output.getPixel(0, 0))
    }

    @Test fun contactRotatesWithPaperAndReleaseRestoresAllVertices() {
        val mesh = StickerPeelMesh()
        val direction = peelDirection(Offset(0f, 30f), 90f)
        assertEquals(1f, direction.x, .0001f)
        assertEquals(0f, direction.y, .0001f)
        assertEquals(DefaultPeelDirection, peelDirection(Offset.Zero, 45f))
        val v = mesh.vertices
        mesh.project(120f, 60f, direction, 0f)
        val flat = v.copyOf()
        for (step in 1..100) {
            mesh.project(120f, 60f, direction, step / 100f)
            assertSame(v, mesh.vertices)
            assertEquals(0f, v[0], .001f)
            for (i in 2 until v.size step 2) {
                if (i / 2 % (StickerPeelMesh.DIVISIONS + 1) != 0) assertTrue(v[i] > v[i - 2])
            }
        }
        assertTrue(v[v.lastIndex - 1] < 115f)
        assertTrue(v.last() < 60f)
        mesh.project(120f, 60f, direction, 0f)
        assertArrayEquals(flat, v, 0f)
    }

    @Test fun glossTravelsOverInkAndLeavesTransparentCornersClear() {
        val paper = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        Canvas(paper).drawCircle(80f, 80f, 65f, Paint().apply { color = Color.GRAY })
        val mesh = StickerPeelMesh()
        fun brightest(amount: Float): Int {
            val frame = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
            mesh.draw(Canvas(frame), paper, 160f, 160f, Offset(1f, 0f), amount)
            assertEquals(0, frame.getPixel(0, 0))
            assertEquals(0, frame.getPixel(159, 159))
            val peak = (20..140).maxBy { Color.red(frame.getPixel(it, 80)) }
            assertTrue(Color.red(frame.getPixel(peak, 80)) > Color.red(Color.GRAY) + 10)
            return peak
        }
        assertTrue(brightest(.52f) > brightest(.84f) + 30)
    }
}
