package com.huangder.lumibooks.ui.reader.engine

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ClickableSpan
import android.text.style.ImageSpan
import android.text.style.LeadingMarginSpan
import android.text.style.LineHeightSpan
import android.text.style.URLSpan
import android.text.style.ReplacementSpan
import com.huangder.lumibooks.util.parser.ReaderArt
import com.huangder.lumibooks.util.parser.ReaderBlock
import com.huangder.lumibooks.util.parser.ReaderBlockRole
import com.huangder.lumibooks.util.parser.ReaderPaper
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Reserve a gutter using Android paragraph metrics so StaticLayout and the selectable TextView
 * break at the same offsets. For right floats the shared ink/selection geometry moves the gutter
 * from the leading edge to the trailing edge. The source image and all text offsets stay intact.
 */
// The source drawable is shared between cache entries, page views and orientation previews.
// Keep the displayed size local to the measured layout, including hit testing.
internal class ReaderFloat(val right: Boolean, val width: Int, val height: Int)
internal class ReaderKeepTogether

private class PartialGutter(private val size: Int, private val lines: Int) :
    LeadingMarginSpan.LeadingMarginSpan2 {
    override fun getLeadingMargin(first: Boolean): Int = if (first) size else 0
    override fun getLeadingMarginLineCount() = lines
    override fun drawLeadingMargin(canvas: Canvas, paint: Paint, x: Int, dir: Int, top: Int,
        baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, first: Boolean,
        layout: Layout) = Unit
}

internal class Gutter(val count: Int, val shift: Int, val indent: Int)

/**
 * Android applies every "first" margin for all N lines of LeadingMarginSpan2.
 * A partial float needs three widths instead. Reserve the paragraph indent once
 * in the leading glyph's advance, keeping text, selection offsets and styles intact.
 */
internal class ReaderOpeningInset(val pixels: Int) : ReplacementSpan() {
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        return pixels + paint.measureText(text, start, end).roundToInt()
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float,
        top: Int, y: Int, bottom: Int, paint: Paint) {
        canvas.drawText(text, start, end, x + pixels, y.toFloat(), paint)
    }
}


/** Image rows already have an intrinsic height. Don't multiply it by the prose line spacing. */
private class ArtRowHeight(private val height: Int) : LineHeightSpan {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, v: Int,
                              fm: Paint.FontMetricsInt) {
        fm.top = -height
        fm.ascent = -height
        fm.descent = 0
        fm.bottom = 0
    }
}

internal fun Layout.imageGutter(line: Int, spanned: Spanned): Gutter? {
    val start = getLineStart(line)
    if (start >= spanned.length) return null
    val gutter = spanned.getSpans(start, start + 1, Gutter::class.java).firstOrNull() ?: return null
    val local = line - getLineForOffset(spanned.getSpanStart(gutter))
    return gutter.takeIf { local in 0 until gutter.count }
}

internal fun layoutReaderIllustrations(
    text: CharSequence, width: Int, height: Int, paint: TextPaint, extra: Float, multiplier: Float,
    continuous: Boolean = false
): CharSequence {
    if (text !is Spanned || width < 1 || height < 1 || text.isEmpty()) return text
    val images = text.getSpans(0, text.length, ReaderArt::class.java)
    if (images.all { it.spec.inline } ||
        text.nextSpanTransition(-1, text.length, ArtRowHeight::class.java) < text.length) return text
    val result = SpannableStringBuilder(text)
    val em = paint.textSize
    val gap = (em * .5f).roundToInt()
    // A custom font or positive tracking can make eight ideographs wider than eight em.
    val minText = if (images.any { it.spec.side != null })
        ceil(maxOf(8 * em, paint.measureText("田田田田田田田田"))).toInt() else 0
    val flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE

    fun paragraphEnd(start: Int) = result.indexOf('\n', start).takeIf { it >= 0 } ?: result.length
    fun nextContent(start: Int): Int {
        var pos = start
        while (pos < result.length && result[pos].isWhitespace()) pos++
        return pos
    }
    fun floatEnd(start: Int, target: Int, reserve: Int, right: Boolean): Int? {
        // Probe only lines alongside this picture, never remeasure the rest of the chapter.
        var pos = start
        var remaining = target
        val changes = mutableListOf<Triple<IntRange, LeadingMarginSpan, Gutter>>()
        while (pos < result.length && remaining > 0) {
            val end = paragraphEnd(pos)
            if (end <= pos || changes.size >= 48 ||
                result.getSpans(pos, end, ReaderArt::class.java).isNotEmpty() ||
                result.getSpans(pos, end, ReaderBlock::class.java).any {
                    it.role !in setOf(ReaderBlockRole.TEXT, ReaderBlockRole.SUBHEADING)
                }) return null
            val indent = result.getSpans(pos, end, LeadingMarginSpan::class.java).sumOf { it.getLeadingMargin(true) }
            if (width - reserve - indent < minText) return null
            val following = nextContent(end)
            // Include separator metrics and the line break. Otherwise Android omits
            // the last line's spacing on every probe and reserves too many rows.
            val segment = result.subSequence(pos, following)
            val probe = StaticLayout.Builder.obtain(segment, 0, segment.length, paint, width - reserve)
                .setIncludePad(false).setLineSpacing(extra, multiplier)
                .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).build()
            if (probe.getParagraphDirection(0) != Layout.DIR_LEFT_TO_RIGHT) return null
            var count = 0
            while (count < probe.lineCount && probe.getLineStart(count) < end - pos &&
                probe.getLineTop(count) < remaining) count++
            if (count == 0) return null
            val partial = count < probe.lineCount && probe.getLineStart(count) < end - pos
            val margin = if (partial) PartialGutter(reserve, count) else LeadingMarginSpan.Standard(reserve, reserve)
            val lastWrapped = minOf(end, pos + probe.getLineEnd(count - 1))
            changes += Triple(pos until lastWrapped, margin, Gutter(count, if (right) reserve else 0,
                if (partial && count > 1) indent else 0))
            remaining -= if (partial) probe.getLineBottom(count - 1)
                else probe.getLineTop(probe.getLineForOffset(segment.length)).coerceAtLeast(probe.getLineBottom(count - 1))
            if (remaining <= 0 || partial) {
                for ((range, m, gutter) in changes) {
                    if (gutter.indent > 0) {
                        result.getSpans(range.first, range.first + 1, LeadingMarginSpan.Standard::class.java)
                            .filter { it.getLeadingMargin(false) == 0 }.forEach(result::removeSpan)
                        val glyphEnd = Character.offsetByCodePoints(result, range.first, 1)
                        result.setSpan(ReaderOpeningInset(gutter.indent), range.first, glyphEnd, flags)
                    }
                    // LeadingMarginSpan2 must cover the paragraph for StaticLayout, but
                    // the x correction stops at the last wrapped line. A following page can
                    // start mid-paragraph and contain another image further down.
                    result.setSpan(m, range.first, paragraphEnd(range.first), flags)
                    result.setSpan(gutter, range.first, range.last + 1, flags)
                }
                return pos + probe.getLineEnd(count - 1)
            }
            pos = following
        }
        return null
    }

    for (art in images) {
        val spec = art.spec
        if (spec.inline) continue
        val start = result.getSpanStart(art)
        val end = result.getSpanEnd(art)
        if (start < 0 || end <= start) continue
        val image = result.getSpans(start, end, ImageSpan::class.java).firstOrNull() ?: continue
        val box = image.drawable.bounds
        val after = nextContent(end)
        val right = spec.side == "right"
        val eligible = spec.side != null && !spec.caption && box.width() > 0 && box.height() > 0 &&
            box.width() + gap <= width * .55f && after < result.length
        // Preserve the publisher width whenever possible. A small increase in font size
        // should make a side illustration a little narrower before it becomes a block.
        val floating = if (eligible) {
            val indent = result.getSpans(after, after + 1, LeadingMarginSpan::class.java)
                .sumOf { it.getLeadingMargin(true) }
            val w = minOf(box.width(), width - gap - indent - minText)
            if (w > 0 && (w == box.width() || w >= 3.5f * em && w >= box.width() * .6f)) {
                val h = (box.height().toDouble() * w / box.width()).roundToInt().coerceAtLeast(1)
                if (h + 2 * em < height) ReaderFloat(right, w, h) else null
            } else null
        } else null
        val tail = floating?.let { floatEnd(after, it.height, it.width + gap, right) }
        if (floating != null && tail != null) {
            result.setSpan(floating, start, tail, flags)
            result.setSpan(ReaderKeepTogether(), start, tail, flags)
            result.setSpan(ArtRowHeight(0), start, end, flags)
        } else {
            if (!continuous) {
                val adjusted = if (end == result.length) box.height()
                    else ceil((box.height() - extra) / multiplier.coerceAtLeast(.1f)).toInt()
                result.setSpan(ArtRowHeight(adjusted.coerceAtLeast(1)), start, end, flags)
            }
            if (after < result.length && (spec.caption || spec.banner)) {
                val expected = if (spec.caption) ReaderBlockRole.CAPTION else ReaderBlockRole.HEADING
                val block = result.getSpans(after, after + 1, ReaderBlock::class.java)
                    .firstOrNull { it.role == expected }
                if (block != null) result.setSpan(ReaderKeepTogether(), start, result.getSpanEnd(block), flags)
            }
        }
    }
    return result
}

/** Called for the active page and during background counting after validating the page slice. */
internal fun keepReaderIllustrations(layout: Layout, text: Spanned, first: Int, end: Int): Int {
    if (end >= layout.lineCount || end <= first + 1) return end
    val cut = layout.getLineStart(end)
    if (cut >= text.length) return end
    var adjusted = end
    for (group in text.getSpans(cut, cut + 1, ReaderKeepTogether::class.java)) {
        val start = layout.getLineForOffset(text.getSpanStart(group))
        if (start > first && start < adjusted) adjusted = start
    }
    return adjusted
}

internal fun Spanned.isFloatingAnchor(image: ImageSpan): Boolean {
    val start = getSpanStart(image)
    return start in indices && getSpans(start, start + 1, ReaderFloat::class.java).any { getSpanStart(it) == start }
}

internal fun Spanned.floatBounds(layout: Layout, span: ReaderFloat): Pair<ImageSpan, RectF>? {
    val start = getSpanStart(span)
    if (start !in indices) return null
    val image = getSpans(start, start + 1, ImageSpan::class.java).firstOrNull() ?: return null
    val left = if (span.right) layout.width.toFloat() - span.width else 0f
    var first = start + 1
    while (first < length && this[first].isWhitespace()) first++
    val top = layout.getLineTop(layout.getLineForOffset(first)).toFloat()
    return image to RectF(left, top, left + span.width, top + span.height)
}

internal fun Spanned.floatHit(layout: Layout, x: Float, y: Float, dx: Float, dy: Float): ReaderImageHit? {
    val line = layout.getLineForVertical(y.toInt())
    for (span in getSpans(layout.getLineStart(line), layout.getLineEnd(line), ReaderFloat::class.java)) {
        val (image, rect) = floatBounds(layout, span) ?: continue
        if (!rect.contains(x, y)) continue
        val start = getSpanStart(image)
        return ReaderImageHit(image.source.orEmpty(), rect.left + dx, rect.top + dy, rect.right + dx,
            rect.bottom + dy, image.drawable.intrinsicWidth, image.drawable.intrinsicHeight,
            getSpans(start, start + 1, URLSpan::class.java).firstOrNull()?.url,
            getSpans(start, start + 1, ClickableSpan::class.java).isNotEmpty())
    }
    return null
}

internal fun drawReaderIllustrations(canvas: Canvas, layout: Layout, text: Spanned) {
    val lines = readerVisibleLines(canvas, layout)
    if (lines.isEmpty()) return
    val start = layout.getLineStart(lines.first)
    val end = layout.getLineEnd(lines.last)
    text.getSpans(start, end, ReaderPaper::class.java).firstOrNull()?.let { paper ->
        val drawable = paper.drawable
        val box = drawable.bounds
        if (box.width() > 0 && box.height() > 0) {
            val saved = canvas.save()
            val top = layout.getLineTop(layout.getLineForOffset(text.getSpanStart(paper)))
            canvas.clipRect(0, top, layout.width, top + box.height())
            canvas.translate((layout.width - box.width()) / 2f, top.toFloat())
            drawable.draw(canvas)
            canvas.restoreToCount(saved)
        }
    }
    for (span in text.getSpans(start, end, ReaderFloat::class.java)) {
        val (image, rect) = text.floatBounds(layout, span) ?: continue
        val box = image.drawable.bounds
        if (box.isEmpty) continue
        val saved = canvas.save()
        canvas.translate(rect.left, rect.top)
        canvas.scale(rect.width() / box.width(), rect.height() / box.height())
        canvas.translate(-box.left.toFloat(), -box.top.toFloat())
        image.drawable.draw(canvas)
        canvas.restoreToCount(saved)
    }
}

/** Do not mutate the parser's cached source when the column width or orientation changes. */
internal fun ChapterLayout.illustratedText(source: CharSequence): CharSequence {
    val measured = staticLayout.text as? Spanned ?: return source
    if (measured === source ||
        measured.nextSpanTransition(-1, measured.length, ArtRowHeight::class.java) == measured.length) return source
    if (measured.length == source.length) return measured
    // The slider only measures nearby pages. Keep book-relative offsets for notes and
    // selection, and take page slices from that measured window without copying a chapter.
    return object : CharSequence by source {
        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
            if (startIndex >= windowStart && endIndex - windowStart <= measured.length)
                measured.subSequence(startIndex - windowStart, endIndex - windowStart)
            else source.subSequence(startIndex, endIndex)
        override fun toString() = source.toString()
    }
}
