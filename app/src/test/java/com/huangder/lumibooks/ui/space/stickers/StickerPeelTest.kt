package com.huangder.lumibooks.ui.space.stickers

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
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
