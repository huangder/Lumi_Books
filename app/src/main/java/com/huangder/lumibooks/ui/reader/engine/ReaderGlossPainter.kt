package com.huangder.lumibooks.ui.reader.engine

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.TextPaint
import androidx.core.graphics.withScale
import com.huangder.lumibooks.vocabulary.GlossIndex
import com.huangder.lumibooks.vocabulary.GlossRange
import com.huangder.lumibooks.vocabulary.WordMatcher

/** How interlinear glosses look. [bandPx] is the height reserved below every line. */
data class ReaderGlossStyle(
    val textSizePx: Float,
    val color: Int,
    val gapPx: Float,
    val bandPx: Float
) {
    companion object {
        val NONE = ReaderGlossStyle(0f, 0, 0f, 0f)

        /** Gloss text is ~55% of the body size, never below 10dp; the band fits one gloss line. */
        fun forBody(bodyTextSizePx: Float, density: Float, textColor: Int): ReaderGlossStyle {
            val size = maxOf(bodyTextSizePx * 0.55f, 10f * density)
            val gap = 2f * density
            val band = kotlin.math.ceil(size * 1.25f + gap + 1f * density)
            val color = (textColor and 0x00FFFFFF) or (0x9C shl 24)
            return ReaderGlossStyle(size, color, gap, band)
        }
    }
}

/** One glossed word on a line, in Layout coordinates. */
internal data class GlossSlot(val left: Float, val wordRight: Float, val text: String)

/** A gloss placed on a line: drawn starting at [x]. */
internal data class PlacedGloss(val x: Float, val text: String, val scaleX: Float = 1f)

private const val ELLIPSIS = "…"
/** Splits `n.跑步 v.跑` into its part-of-speech groups so whole senses are dropped before any is cut. */
private val GLOSS_PART_BOUNDARY = Regex(" (?=[a-z]{1,5}\\.)")

/**
 * Places the glosses of one line left to right. Each gloss starts under its word and may
 * run on under the following words, up to the next gloss (minus [gap]) or [rightLimit].
 * When it does not fit, trailing part-of-speech groups are dropped first, then the text
 * is shortened with an ellipsis. A gloss always keeps at least its own word's width.
 */
internal fun layoutGlossLine(
    slots: List<GlossSlot>,
    rightLimit: Float,
    gap: Float,
    measure: (String) -> Float
): List<PlacedGloss> {
    if (slots.isEmpty()) return emptyList()
    val sorted = slots.sortedBy { it.left }
    val placed = ArrayList<PlacedGloss>(sorted.size)
    for ((index, slot) in sorted.withIndex()) {
        val next = sorted.getOrNull(index + 1)
        var limit = if (next != null) next.left - gap else rightLimit
        limit = maxOf(limit, slot.wordRight).coerceAtMost(rightLimit)
        val available = limit - slot.left
        val text = fitGloss(slot.text, available, measure)
        if (text.isEmpty()) continue
        val width = measure(text)
        val scaleX = if (width > available) available / width else 1f
        placed += PlacedGloss(slot.left, text, scaleX)
    }
    return placed
}

internal fun fitGloss(text: String, available: Float, measure: (String) -> Float): String {
    if (available <= 0f || text.isEmpty()) return ""
    if (measure(text) <= available) return text
    val parts = text.split(GLOSS_PART_BOUNDARY)
    for (count in parts.size - 1 downTo 1) {
        val candidate = parts.take(count).joinToString(" ")
        if (measure(candidate) <= available) return candidate
    }
    val first = parts.first().ifEmpty { text }
    var low = 0
    var high = first.length
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (measure(first.substring(0, mid) + ELLIPSIS) <= available) low = mid else high = mid - 1
    }
    // Do not split a surrogate pair.
    val end = if (low > 0 && Character.isHighSurrogate(first[low - 1])) low - 1 else low
    if (end > 0) return first.substring(0, end).trimEnd() + ELLIPSIS
    // The caller can scale one character to keep it visible in the narrowest slots.
    return first.substring(0, Character.charCount(first.codePointAt(0)))
}

/**
 * Draws glosses under the words of a laid-out page or chapter. Matches are computed
 * from the text itself against the global [GlossIndex], so looking up a new word only
 * needs a redraw — never a relayout or repagination.
 */
internal class ReaderGlossPainter {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private var style: ReaderGlossStyle = ReaderGlossStyle.NONE
    private var index: GlossIndex = GlossIndex.EMPTY
    private var cachedText: CharSequence? = null
    private var cachedLength = -1
    private var cachedVersion = -1L
    private var cachedRanges: List<GlossRange> = emptyList()

    val isActive: Boolean get() = style.bandPx > 0f && !index.isEmpty

    /** Returns true when anything visible changed. */
    fun update(style: ReaderGlossStyle, index: GlossIndex): Boolean {
        if (this.style == style && this.index.version == index.version && this.index === index) return false
        this.style = style
        this.index = index
        paint.textSize = style.textSizePx
        paint.color = style.color
        return true
    }

    private fun ranges(text: CharSequence): List<GlossRange> {
        if (cachedText !== text || cachedLength != text.length || cachedVersion != index.version) {
            cachedText = text
            cachedLength = text.length
            cachedVersion = index.version
            cachedRanges = WordMatcher.findGlosses(text, index)
        }
        return cachedRanges
    }

    /**
     * Draws in Layout coordinates (the caller has translated by the padding).
     * [rightLimit] may exceed the layout width so glosses can run into the margin.
     */
    fun draw(
        canvas: Canvas,
        layout: Layout,
        text: CharSequence,
        geometry: ReaderLineGeometry?,
        bodyDescent: Float,
        rightLimit: Float,
        lines: IntRange? = null
    ) {
        if (!isActive || layout.lineCount == 0) return
        val all = ranges(text)
        if (all.isEmpty()) return
        val visible = lines ?: 0 until layout.lineCount
        val byLine = HashMap<Int, MutableList<GlossSlot>>()
        for (range in all) {
            if (range.start >= text.length) continue
            val line = layout.getLineForOffset(range.start)
            if (line !in visible) continue
            val end = minOf(range.end, layout.getLineEnd(line))
            val horizontal = geometry?.horizontalRange(line, range.start, end)
            val left = horizontal?.left ?: layout.getPrimaryHorizontal(range.start)
            val right = horizontal?.right ?: layout.getPrimaryHorizontal(end)
            byLine.getOrPut(line) { ArrayList() } += GlossSlot(minOf(left, right), maxOf(left, right), range.text)
        }
        if (byLine.isEmpty()) return
        val ascent = -paint.fontMetrics.ascent
        val measure: (String) -> Float = { paint.measureText(it) }
        for ((line, slots) in byLine) {
            val y = layout.getLineBaseline(line) + bodyDescent + style.gapPx + ascent
            for (placed in layoutGlossLine(slots, rightLimit, style.gapPx * 2f, measure)) {
                if (placed.scaleX < 1f) {
                    canvas.withScale(placed.scaleX, 1f, placed.x, y) {
                        drawText(placed.text, placed.x, y, paint)
                    }
                } else {
                    canvas.drawText(placed.text, placed.x, y, paint)
                }
            }
        }
    }
}
