package com.huangder.lumibooks.ui.reader.engine

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.text.SpannableString
import android.text.Spanned
import com.huangder.lumibooks.tts.TtsHighlightStyle
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderTtsHighlightRenderTest {
    @Test fun continuousFocusFollowsWholeLinesAndShadesAcrossMargins() {
        val text = "远处传来一阵歌声。\n每首歌，都有自己的旋律。\n小路一直通向山顶。\n风吹过树梢。"
        val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 32f
            color = Color.DKGRAY
        }
        val layout = android.text.StaticLayout.Builder.obtain(text, 0, text.length, paint, 480)
            .setLineSpacing(18f, 1f).build()
        fun band(start: Int, end: Int, y: Float = 48f) =
            continuousListeningBand(layout, start, end, y, 640f, 40f, 320f, 2f)
        val start = text.indexOf("歌，")
        val rect = requireNotNull(band(start, start + 1))
        assertEquals(band(layout.getLineStart(1), layout.getLineEnd(1)), rect)
        assertEquals(16f, rect.left)
        assertEquals(624f, rect.right)
        assertTrue(requireNotNull(band(start, layout.getLineStart(2) + 1)).bottom > rect.bottom)
        assertEquals(null, band(start, start + 1, -320f))
        for (lineBand in listOf(true, false)) {
            val bitmap = Bitmap.createBitmap(640, 380, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paper = Color.rgb(210, 224, 243)
            bitmap.eraseColor(paper)
            canvas.drawCircle(420f, 245f, 215f, android.graphics.Paint().apply { color = 0x22357598 })
            val appearance = TtsHighlightAppearance.onPaper(paper, TtsHighlightStyle(lineBand, 3))
            drawContinuousListeningBackground(canvas, rect, appearance, 2f)
            canvas.save()
            canvas.translate(80f, 48f)
            layout.draw(canvas)
            canvas.restore()
            drawContinuousListeningShade(canvas, 640f, 380f, rect, appearance, 2f)
            val y = rect.centerY().toInt()
            assertEquals(bitmap.getPixel(0, 0), bitmap.getPixel(0, y))
            assertEquals(bitmap.getPixel(0, 0), bitmap.getPixel(639, y))
            assertEquals(bitmap.getPixel(17, y), bitmap.getPixel(622, y))
            assertTrue(bitmap.getPixel(17, y) != paper)
            assertEquals(bitmap.getPixel(0, 0), bitmap.getPixel(110, 379))
            assertEquals(bitmap.getPixel(110, 319), bitmap.getPixel(110, 321))
            assertTrue(Color.red(bitmap.getPixel(110, 379)) > Color.red(paper))
            val file = File("build/reports/replacement/scroll-focus-$lineBand.png")
            file.parentFile!!.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun visiblePageDimsOnlyOutsideTheSpokenLine() {
        val view = JustifiedTextView(RuntimeEnvironment.getApplication())
        view.setTextSize(36f)
        view.setLineSpacing(16f, 1f)
        view.setPadding(24, 12, 24, 12)
        view.layout(0, 0, 720, 340)
        val lines = listOf("窗外的风渐渐停了。", "远处传来几声鸟鸣。", "他抬起头，望向窗外。", "阳光落在摊开的书页上。", "今天又是晴朗的一天。")
        val text = SpannableString(lines.joinToString("\n"))
        view.text = text
        val start = text.indexOf(lines[2])
        for (dark in listOf(false, true)) {
            val paper = if (dark) Color.BLACK else Color.WHITE
            view.setDefaultTextColor(if (dark) Color.WHITE else Color.BLACK)
            var baseline: Bitmap? = null
            var previous = Int.MAX_VALUE
            for (level in 0..4) {
                val span = TtsSentenceHighlightSpan(TtsHighlightAppearance.onPaper(paper, TtsHighlightStyle(dark, level)))
                text.setSpan(span, start, start + lines[2].length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                val bitmap = Bitmap.createBitmap(720, 340, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(paper)
                view.draw(Canvas(bitmap))
                text.removeSpan(span)
                val file = File("build/reports/replacement/listening-$dark-$level.png")
                file.parentFile!!.mkdirs()
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                if (baseline == null) baseline = bitmap
                val contrast = (12..80).sumOf { y ->
                    (24..500).sumOf { x -> kotlin.math.abs(Color.red(bitmap.getPixel(x,y)) - Color.red(paper)) }
                }
                assertTrue("level=$level contrast=$contrast previous=$previous", contrast in 1 until previous)
                previous = contrast
                for (x in 24..350) assertEquals(baseline.getPixel(x, 150), bitmap.getPixel(x, 150))
            }
        }
    }
}
