package com.huangder.lumibooks.ui.reader

import android.app.Application
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ImageSpan
import android.text.style.LineHeightSpan
import android.text.style.DynamicDrawableSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.URLSpan
import com.huangder.lumibooks.util.parser.EpubParser
import com.huangder.lumibooks.util.parser.InlineFootnoteMarkerDrawable
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ContinuousImageLayoutTest {
    private class FootnoteMarkerDrawable : ColorDrawable(Color.RED), InlineFootnoteMarkerDrawable {
        override val isInlineFootnoteMarker: Boolean = true
    }

    private fun image(text: SpannableStringBuilder, height: Int, source: String? = null) {
        val start = text.length
        text.append("\uFFFC\n")
        val drawable = ColorDrawable(Color.RED).apply { setBounds(0, 0, 240, height) }
        val span = if (source == null) ImageSpan(drawable) else ImageSpan(drawable, source)
        text.setSpan(span, start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    @Test fun mediaChapterPreservesOrderEvenWithoutSourcePaths() {
        val text = SpannableStringBuilder()
        image(text, 800)
        image(text, 1400, "../images/page.png")
        val images = continuousChapterImages(text)
        assertEquals(listOf(800, 1400), images.map { it.drawable.bounds.height() })
        assertEquals(0, continuousImageCharacterTop(text, 480, 8, 0))
        assertEquals(1608, continuousImageCharacterTop(text, 480, 8, 2))
        assertEquals(800, continuousImageCharacterTop(text, 240, 0, 2))
        assertNull(continuousImageCharacterTop(text, 0, 8, 2))
    }

    @Test fun noteAfterIllustrationsUsesCurrentTextLayoutRatherThanChapterStartOrTextRatio() {
        val text = SpannableStringBuilder("before\n")
        image(text, 800)
        text.append("paragraph ".repeat(100))
        val noteOffset = text.length
        text.append("note target\nend")
        protectContinuousImageHeights(text)
        fun layout(width: Int) = StaticLayout.Builder.obtain(text, 0, text.length,
            TextPaint().apply { textSize = 20f }, width).setIncludePad(false).build()
        val oldLayout = layout(600)
        val currentLayout = layout(300)
        val target = continuousCharacterTop(currentLayout, noteOffset)
        assertTrue(target > 800)
        assertTrue(target > continuousCharacterTop(oldLayout, noteOffset))
        assertEquals(currentLayout.getLineTop(currentLayout.getLineForOffset(noteOffset)), target)
    }

    @Test fun mixedChapterKeepsTextAndImageSpans() {
        val text = SpannableStringBuilder("before\n")
        image(text, 800)
        text.append("after")
        assertTrue(continuousChapterImages(text).isEmpty())
        protectContinuousImageHeights(text)
        assertEquals("before\n\uFFFC\nafter", text.toString())
        assertEquals(1, text.getSpans(0, text.length, ImageSpan::class.java).size)
        assertTrue(continuousChapterImages("plain novel").isEmpty())
    }

    @Test fun glossSpacingReflowsTheSameTextThroughIntermediateHeights() {
        val chapter = SpannableStringBuilder("before\n")
        image(chapter, 80)
        chapter.append("after")
        protectContinuousImageHeights(chapter, lineSpacingExtraPx = 2.5f)
        fun layout(band: Float): StaticLayout {
            val text = continuousTextWithGlossSpacing(chapter, band)
            assertEquals(chapter.toString(), text.toString())
            return StaticLayout.Builder.obtain(text, 0, text.length,
                TextPaint().apply { textSize = 20f }, 300).setIncludePad(false).build()
        }

        val original = layout(0f).getLineTop(1)
        for (band in listOf(4, 9, 15, 9, 4, 0)) {
            val current = layout(band.toFloat())
            assertEquals(original + band, current.getLineTop(1))
            assertEquals(80, current.getLineTop(2) - current.getLineTop(1))
        }
        assertSame(chapter, continuousTextWithGlossSpacing(chapter, 0f))
    }

    @Test fun imageHeightStaysFixedAndParagraphGapUsesTextLineSpacingOnce() {
        for (imageHeight in listOf(40, 800, 1800)) for (multiplier in listOf(1f, 1.5f, 2.8f)) {
            val text = SpannableStringBuilder("before\n")
            image(text, imageHeight)
            val spacer = text.length
            text.append("\nafter\nlast")
            text.setSpan(com.huangder.lumibooks.util.parser.EpubParser.ParagraphLineHeightSpan(14),
                spacer, spacer + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            protectContinuousImageHeights(text, multiplier)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length,
                TextPaint().apply { textSize = 20f }, 300).setIncludePad(false).build()
            assertEquals("image=$imageHeight multiplier=$multiplier", imageHeight,
                layout.getLineTop(2) - layout.getLineTop(1))
            assertEquals("paragraph gap is scaled once", kotlin.math.round(14 * multiplier).toInt(),
                layout.getLineTop(3) - layout.getLineTop(2))
        }
    }

    @Test fun imageRowsReserveFullHeightDespitePublisherLineHeight() {
        val text = SpannableStringBuilder()
        image(text, 800)
        image(text, 1400)
        text.append("after")
        text.setSpan(LineHeightSpan { _, _, _, _, _, fm ->
            fm.ascent = -20; fm.top = -20; fm.descent = 0; fm.bottom = 0
        }, 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        protectContinuousImageHeights(text)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length,
            TextPaint().apply { textSize = 20f }, 300).setIncludePad(false).build()
        assertTrue(layout.getLineTop(1) >= 800)
        assertTrue(layout.getLineTop(2) >= 2200)
        assertEquals(layout.getLineTop(2), continuousCharacterTop(layout, 4))
        assertEquals(0, continuousCharacterTop(layout, -1))
        assertEquals(layout.getLineTop(2), continuousCharacterTop(layout, Int.MAX_VALUE))
    }

    @Test fun imageHitGeometryMatchesNativeDrawingForEveryAlignment() {
        for (alignment in listOf(ImageSpan.ALIGN_BOTTOM, ImageSpan.ALIGN_BASELINE, ImageSpan.ALIGN_CENTER)) {
            val text = SpannableStringBuilder("before\nX\uFFFC after\nlast")
            val span = ImageSpan(ColorDrawable(Color.RED).apply { setBounds(0, 0, 30, 12) }, alignment)
            text.setSpan(span, 8, 9, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            protectContinuousImageHeights(text, 2f)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length,
                TextPaint().apply { textSize = 24f; color = Color.BLACK }, 300).setIncludePad(false).build()
            val bounds = continuousImageBounds(layout, span, android.text.Layout.JUSTIFICATION_MODE_NONE)!!
            val bitmap = android.graphics.Bitmap.createBitmap(300, layout.height, android.graphics.Bitmap.Config.ARGB_8888)
            layout.draw(android.graphics.Canvas(bitmap))
            val x = ((bounds.left + bounds.right) / 2).toInt()
            val rows = (0 until bitmap.height).filter { bitmap.getPixel(x, it) == Color.RED }
            assertEquals("alignment=$alignment top", bounds.top.toInt(), rows.first())
            assertEquals("alignment=$alignment bottom", bounds.bottom.toInt() - 1, rows.last())
            bitmap.recycle()
        }
    }

    @Test fun footnoteImageAndLabelAreMovedToTheTextBaseline() {
        val text = SpannableStringBuilder("A\uFFFC[1] x2")
        val marker = ImageSpan(
            FootnoteMarkerDrawable().apply { setBounds(0, 0, 20, 20) },
            "note.png",
            DynamicDrawableSpan.ALIGN_BOTTOM
        )
        text.setSpan(marker, 1, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(URLSpan("#fn1"), 1, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(SubscriptSpan(), 1, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(SuperscriptSpan(), 2, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val regularSuperscript = SuperscriptSpan()
        text.setSpan(regularSuperscript, 7, 8, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        EpubParser.normalizeFootnoteReferenceSpans(text, setOf("#fn1"))

        val alignedMarker = text.getSpans(1, 2, ImageSpan::class.java).single()
        assertEquals(DynamicDrawableSpan.ALIGN_BASELINE, alignedMarker.verticalAlignment)
        assertTrue(text.getSpans(1, 5, SubscriptSpan::class.java).isEmpty())
        assertTrue(text.getSpans(1, 5, SuperscriptSpan::class.java).isEmpty())
        assertTrue(text.getSpans(7, 8, SuperscriptSpan::class.java).single() === regularSuperscript)
    }

    @Test fun wrappedParagraphDoesNotAccumulateLineSpacingAcrossLines() {
        val text = SpannableStringBuilder("A long paragraph with consistent wrapped text spacing. ".repeat(40))
        protectContinuousImageHeights(text, 1.5f)
        val paint = TextPaint().apply { textSize = 24f }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, 300).setIncludePad(false).build()
        val first = layout.getLineTop(1) - layout.getLineTop(0)
        for (line in 1 until layout.lineCount - 1) {
            assertEquals("wrapped line $line", first, layout.getLineTop(line + 1) - layout.getLineTop(line))
        }
    }
}
