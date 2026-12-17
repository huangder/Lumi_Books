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
