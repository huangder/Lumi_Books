package com.huangder.lumibooks.ui.reader.engine

import android.app.Application
import android.text.SpannableString
import android.text.Spanned
import android.text.style.URLSpan
import com.huangder.lumibooks.domain.model.ReaderPunctuationWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ReaderPunctuationFormatterTest {
    @Test
    fun convertsOnlyPunctuationAndPreservesOffsetsAndSpans() {
        val link = URLSpan("chapter.xhtml#section")
        val source = SpannableString("「书，A1😀。」").apply {
            setSpan(link, 1, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        val half = formatReaderPunctuation(source, ReaderPunctuationWidth.HALF) as Spanned
        assertEquals("｢书,A1😀｡｣", half.toString())
        assertEquals(source.length, half.length)
        assertEquals(1, half.getSpanStart(link))
        assertEquals(3, half.getSpanEnd(link))
        assertEquals(source.toString(), formatReaderPunctuation(half, ReaderPunctuationWidth.FULL).toString())
        assertSame(source, formatReaderPunctuation(source, ReaderPunctuationWidth.DEFAULT))
    }

    @Test
    fun leavesInlineCodeUnchanged() {
        val display = formatReaderPunctuation("f(x), 正文!", ReaderPunctuationWidth.FULL, listOf(0 until 4))
        assertEquals("f(x)， 正文！", display.toString())
    }
}
