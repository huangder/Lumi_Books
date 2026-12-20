package com.huangder.lumibooks.ui.reader.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import androidx.core.graphics.ColorUtils
import kotlin.math.min
import com.huangder.lumibooks.tts.TtsHighlightStyle

data class ReaderGuideLine(val startOffset: Int, val bounds: RectF)

internal fun readerGuideDimAlpha(level: Int): Int = when (level) {
    0 -> 0
    1 -> 46
    3 -> 133
    4 -> 177
    else -> 89
}

internal fun readerGuideShadeColor(backgroundColor: Int, level: Int): Int {
    val shade = if (ColorUtils.calculateLuminance(backgroundColor) < 0.42) Color.BLACK else Color.WHITE
    return ColorUtils.setAlphaComponent(shade, readerGuideDimAlpha(level))
}

internal fun drawReaderGuideOverlay(
    canvas: Canvas,
    width: Float,
    height: Float,
    band: RectF,
    shadeColor: Int,
    density: Float
) {
    if (band.isEmpty) return
    val radius = min(band.width(), band.height()) / 2f
    val highlight = Path().apply {
        addRoundRect(band, radius, radius, Path.Direction.CW)
    }
    if (Color.alpha(shadeColor) != 0) {
        val mask = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(0f, 0f, width, height, Path.Direction.CW)
            addPath(highlight)
        }
        canvas.drawPath(mask, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shadeColor })
    }

    drawReaderGuideBand(canvas, band, density, 0x05000000, highlight, radius)
}

internal fun drawReaderGuideBand(canvas: Canvas, band: RectF, density: Float, color: Int) {
    if (band.isEmpty) return
    val radius = minOf(20f * density, band.width() / 2f, band.height() / 2f)
    val highlight = Path().apply { addRoundRect(band, radius, radius, Path.Direction.CW) }
    drawReaderGuideBand(canvas, band, density, color, highlight, radius)
}

private fun drawReaderGuideBand(
    canvas: Canvas,
    band: RectF,
    density: Float,
    color: Int,
    highlight: Path,
    radius: Float
) {
    val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
    for ((depthDp, alpha) in listOf(9f to 2, 5f to 3, 2f to 5)) {
        val depth = depthDp * density
        val inner = RectF(band).apply { inset(depth, depth) }
        if (inner.isEmpty) continue
        val ring = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addPath(highlight)
            addRoundRect(inner, (radius - depth).coerceAtLeast(0f),
                (radius - depth).coerceAtLeast(0f), Path.Direction.CW)
        }
        shadow.color = ColorUtils.setAlphaComponent(color, Color.alpha(color) * alpha / 5)
        canvas.drawPath(ring, shadow)
    }
}

internal fun readerGuideStepIndex(current: Int, count: Int, direction: Int): Int? =
    (current + direction).takeIf { current in 0 until count && direction in -1..1 &&
        direction != 0 && it in 0 until count }

internal fun readerGuideScrollDistance(
    currentCenterY: Float,
    nextCenterY: Float?,
    currentHeight: Float,
    direction: Int
): Float = nextCenterY?.minus(currentCenterY) ?: direction * currentHeight.coerceAtLeast(1f)

internal fun readerGuideFocusedIndex(
    lines: List<ReaderGuideLine>,
    anchorY: Float,
    viewportHeight: Float
): Int? {
    val index = lines.indices.minByOrNull { line ->
        val bounds = lines[line].bounds
        when {
            anchorY < bounds.top -> bounds.top - anchorY
            anchorY > bounds.bottom -> anchorY - bounds.bottom
            else -> 0f
        }
    } ?: return null
    val bounds = lines[index].bounds
    val distance = when {
        anchorY < bounds.top -> bounds.top - anchorY
        anchorY > bounds.bottom -> anchorY - bounds.bottom
        else -> 0f
    }
    return index.takeIf {
        distance <= maxOf(bounds.height() * 1.5f, viewportHeight * 0.08f)
    }
}

internal fun readableGuideLines(
    text: CharSequence,
    layout: Layout,
    left: Float,
    right: Float,
    topOffset: Float,
    visibleTop: Float = Float.NEGATIVE_INFINITY,
    visibleBottom: Float = Float.POSITIVE_INFINITY,
    density: Float = 1f,
    textRange: IntRange = text.indices
): List<ReaderGuideLine> = buildList {
    if (layout.lineCount == 0 || visibleBottom <= topOffset ||
        visibleTop >= topOffset + layout.height) return@buildList
    val range = maxOf(textRange.first, 0)..minOf(textRange.last, text.lastIndex)
    if (range.isEmpty()) return@buildList
    val first = if (visibleTop.isFinite()) {
        layout.getLineForVertical((visibleTop - topOffset).toInt().coerceAtLeast(0))
    } else 0
    val last = if (visibleBottom.isFinite()) {
        layout.getLineForVertical((visibleBottom - topOffset).toInt().coerceAtLeast(0))
    } else layout.lineCount - 1
    for (line in maxOf(first, layout.getLineForOffset(range.first))..
        minOf(last, layout.getLineForOffset(range.last))) {
        val lineTop = layout.getLineTop(line)
        val naturalHeight = layout.getLineBottom(line) - lineTop
        val previousHeight = if (line == layout.lineCount - 1 && line > 0) {
            layout.getLineTop(line) - layout.getLineTop(line - 1)
        } else 0
        val pitch = maxOf(naturalHeight, previousHeight).toFloat()
        val metrics = layout.paint.fontMetrics
        val glyphHeight = metrics.descent - metrics.ascent
        val bandHeight = min(pitch, maxOf(glyphHeight + 6f * density, pitch * 0.82f))
        val glyphCenter = topOffset + layout.getLineBaseline(line) +
            (metrics.ascent + metrics.descent) / 2f
        val top = glyphCenter - bandHeight / 2f
        val bottom = glyphCenter + bandHeight / 2f
        if (bottom <= visibleTop || top >= visibleBottom) continue
        val start = layout.getLineStart(line).coerceIn(0, text.length)
        val end = layout.getLineEnd(line).coerceIn(start, text.length)
        if ((maxOf(start, range.first)..minOf(end - 1, range.last))
                .none { text[it] != '\uFFFC' && !text[it].isWhitespace() }) continue
        add(ReaderGuideLine(start, RectF(
            left, top, right, bottom
        )))
    }
}

internal fun addListeningGuideBounds(
    bounds: RectF,
    layout: Layout,
    geometry: ReaderLineGeometry,
    range: IntRange,
    density: Float,
    offsetX: Float = 0f,
    offsetY: Float = 0f
) {
    val text = layout.text
    val padding = 6f * density
    val lines = readableGuideLines(text, layout, 0f, layout.width.toFloat(), offsetY,
        density = density, textRange = range)
    for (line in lines) {
        val index = layout.getLineForOffset(line.startOffset)
        val start = maxOf(line.startOffset, range.first)
        val end = minOf(layout.getLineEnd(index), range.last + 1)
        val glyphs = geometry.horizontalRange(index, start, end) ?: continue
        val left = minOf(glyphs.left, glyphs.right)
        val right = maxOf(glyphs.left, glyphs.right)
        if (right <= left) continue
        bounds.union(offsetX + left - padding, line.bounds.top,
            offsetX + right + padding, line.bounds.bottom)
    }
}

internal data class TtsHighlightAppearance(val style: TtsHighlightStyle, val color: Int, val shade: Int = 0) {
    companion object {
        fun onPaper(paper: Int, style: TtsHighlightStyle = TtsHighlightStyle.TEXT): TtsHighlightAppearance {
            val color = if (!style.lineBand) TtsSentenceHighlightSpan.computeHighlightColor(paper)
                else if (ColorUtils.calculateLuminance(paper) < 0.42) 0x14FFFFFF else 0x14000000
            return TtsHighlightAppearance(style, color, readerGuideShadeColor(paper, style.depth))
        }
    }
}

/** Clip to the visible viewport even when the canvas is a translated chapter. */
internal fun drawListeningFocus(canvas: Canvas, bounds: RectF, color: Int, vertical: Boolean = false) {
    if (bounds.isEmpty) return
    val clip = canvas.clipBounds
    val save = canvas.save()
    if (vertical) canvas.clipOutRect(bounds.left, clip.top.toFloat(), bounds.right, clip.bottom.toFloat())
    else canvas.clipOutRect(clip.left.toFloat(), bounds.top, clip.right.toFloat(), bounds.bottom)
    canvas.drawColor(color)
    canvas.restoreToCount(save)
}

/** Source offsets select display lines. Only the viewport determines the horizontal edges. */
internal fun continuousListeningBand(
    layout: Layout, start: Int, end: Int, textTop: Float, width: Float,
    visibleTop: Float, visibleBottom: Float, density: Float
): RectF? {
    val inset = 8f * density
    if (end <= start || width <= inset * 2 || visibleBottom <= visibleTop) return null
    val lines = readableGuideLines(layout.text, layout, inset, width - inset, textTop,
        visibleTop, visibleBottom, density, start until end)
    if (lines.isEmpty()) return null
    return RectF(inset, maxOf(visibleTop, lines.first().bounds.top), width - inset,
        minOf(visibleBottom, lines.last().bounds.bottom)).takeUnless { it.isEmpty }
}

internal fun drawContinuousListeningBackground(
    canvas: Canvas, band: RectF, appearance: TtsHighlightAppearance, density: Float
) {
    if (appearance.style.lineBand) {
        drawReaderGuideBand(canvas, band, density, appearance.color)
    } else {
        val radius = continuousBandRadius(band, appearance, density)
        canvas.drawRoundRect(band, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = appearance.color })
    }
}

private fun continuousBandRadius(band: RectF, appearance: TtsHighlightAppearance, density: Float) =
    minOf((if (appearance.style.lineBand) 20f else 8f) * density, band.width() / 2f, band.height() / 2f)

internal fun drawContinuousListeningShade(
    canvas: Canvas, width: Float, height: Float, band: RectF, appearance: TtsHighlightAppearance, density: Float
) {
    if (!appearance.style.focus || band.isEmpty) return
    val radius = continuousBandRadius(band, appearance, density)
    val mask = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(0f, 0f, width, height, Path.Direction.CW)
        addRoundRect(band, radius, radius, Path.Direction.CW)
    }
    canvas.drawPath(mask, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = appearance.shade })
}
