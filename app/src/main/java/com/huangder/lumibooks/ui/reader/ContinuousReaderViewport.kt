package com.huangder.lumibooks.ui.reader

import android.text.Layout
import android.text.Spanned
import android.text.style.ImageSpan
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.ui.reader.engine.ResolvedReaderTypeface
import kotlin.math.roundToInt

/** Every input that can change measured content, independent of progress/menu state. */
internal data class ContinuousLayoutKey(
    val revision: Long,
    val imageWidth: Int,
    val textWidth: Int,
    val comic: Boolean,
    val fontSize: Float,
    val bodyFontWeight: Float,
    val lineHeight: Float,
    val letterSpacing: Float,
    val paragraphSpacing: Float,
    val indent: Float,
    val alignment: ReaderTextAlignment,
    val typeface: ResolvedReaderTypeface,
    val chineseMode: String,
    val bionic: Boolean,
    val topMargin: Float,
    val bottomMargin: Float,
    val density: Float,
    val fontScale: Float,
    val viewportHeight: Int = 0,
    val paragraphSpacingOverridden: Boolean = false
)

internal data class ContinuousViewportAnchor(
    val chapter: Int,
    val character: Int,
    val lineViewportTop: Int,
    val imageFraction: Float? = null,
    val imageIndex: Int? = null
)

/** Only the return button's side matters to composition, not each scroll offset. */
@Composable
internal fun rememberContinuousReturnSide(
    targetChapter: Int?, targetCharacter: Int?, readingChapter: Int,
    anchor: State<ContinuousViewportAnchor?>,
    visibleCharacters: State<List<ReaderVisibleCharacters>>
): State<ReaderReturnSide?> = remember(targetChapter, targetCharacter, readingChapter, anchor, visibleCharacters) {
    derivedStateOf {
        if (targetChapter == null || targetCharacter == null) null else
            readerReturnSideAtCharacter(targetChapter, targetCharacter, readingChapter,
                anchor.value?.character ?: 0, visibleCharacters.value)
    }
}

internal data class ContinuousImagePosition(val character: Int, val top: Int, val height: Int)

private fun imagePositions(
    text: CharSequence,
    width: Int,
    gap: Int,
    viewportHeight: Int,
    images: List<ImageSpan> = continuousChapterImages(text),
    centerCover: Boolean = true,
): List<ContinuousImagePosition> {
    if (width <= 0) return emptyList()
    val spanned = text as? Spanned ?: return emptyList()
    var top = 0
    return images.mapIndexed { index, image ->
        val bounds = image.drawable.bounds
        var height = (width.toFloat() * bounds.height().coerceAtLeast(1) / bounds.width().coerceAtLeast(1))
            .roundToInt().coerceAtLeast(1)
        if (index == 0 && images.size == 1 && viewportHeight > 0 && continuousChapterIsCover(text)) {
            height = minOf(viewportHeight, height)
            if (centerCover) top = ((viewportHeight - height) / 2).coerceAtLeast(0)
        }
        ContinuousImagePosition(spanned.getSpanStart(image), top, height).also { top += height + gap }
    }
}

/** Shared by both viewport observers. The reader recreates this cache when its geometry changes. */
internal class ContinuousViewportImageCache(
    private val viewportWidth: Int,
    private val contentWidth: Int,
    private val gap: Int,
    private val coverHeight: Int,
    private val comic: Boolean,
) {
    private data class Entry(val source: CharSequence, val positions: List<ContinuousImagePosition>)
    private val entries = LruCache<Int, Entry>(8)

    fun positions(chapter: Int, text: CharSequence): List<ContinuousImagePosition> {
        entries.get(chapter)?.takeIf { it.source === text }?.let { return it.positions }
        val spans = continuousChapterImages(text)
        val positions = if (spans.isEmpty()) emptyList() else {
            val width = if (comic || continuousChapterIsCover(text)) viewportWidth else contentWidth
            imagePositions(text, width, gap, coverHeight, spans, centerCover = chapter == 0)
        }
        entries.put(chapter, Entry(text, positions))
        return positions
    }
}

/** Intersect content with the clipped list viewport, excluding chapter and image gaps. */
internal fun continuousVisibleCharacters(
    chapter: Int, itemOffset: Int, text: CharSequence, layout: Layout?,
    imageWidth: Int, imageGap: Int, coverHeight: Int,
    viewportStart: Int, viewportEnd: Int
): List<ReaderVisibleCharacters> = continuousVisibleCharacters(
    chapter, itemOffset, text, layout,
    imagePositions(text, imageWidth, imageGap, coverHeight, centerCover = chapter == 0),
    viewportStart, viewportEnd,
)

internal fun continuousVisibleCharacters(
    chapter: Int, itemOffset: Int, text: CharSequence, layout: Layout?,
    images: List<ContinuousImagePosition>, viewportStart: Int, viewportEnd: Int,
): List<ReaderVisibleCharacters> {
    if (viewportEnd <= viewportStart) return emptyList()
    val top = viewportStart - itemOffset
    val bottom = viewportEnd - itemOffset
    if (images.isNotEmpty()) {
        return images.mapIndexedNotNull { index, image ->
            if (image.top >= bottom || image.top + image.height <= top) null
            else ReaderVisibleCharacters(chapter, image.character,
                images.getOrNull(index + 1)?.character ?: text.length)
        }
    }
    layout ?: return emptyList()
    if (layout.lineCount == 0 || top >= layout.height || bottom <= 0) return emptyList()
    val first = layout.getLineForVertical(top.coerceAtLeast(0))
    val last = layout.getLineForVertical((bottom - 1).coerceAtMost(layout.height - 1))
    return listOf(ReaderVisibleCharacters(chapter, layout.getLineStart(first), layout.getLineEnd(last)))
}

internal fun captureContinuousViewportAnchor(
    chapter: Int, itemOffset: Int, text: CharSequence, layout: Layout?,
    imageWidth: Int, imageGap: Int, viewportHeight: Int
): ContinuousViewportAnchor? = captureContinuousViewportAnchor(
    chapter, itemOffset, layout, imagePositions(text, imageWidth, imageGap, viewportHeight, centerCover = chapter == 0),
)

internal fun captureContinuousViewportAnchor(
    chapter: Int, itemOffset: Int, layout: Layout?, images: List<ContinuousImagePosition>,
): ContinuousViewportAnchor? {
    val y = (-itemOffset).coerceAtLeast(0)
    if (images.isNotEmpty()) {
        val index = images.indexOfLast { it.top <= y }.coerceAtLeast(0)
        val image = images[index]
        val inside = y >= image.top && y < image.top + image.height
        return ContinuousViewportAnchor(chapter, image.character, itemOffset + image.top,
            if (inside) (y - image.top).toFloat() / image.height else null, index)
    }
    layout ?: return null
    if (layout.lineCount == 0) return null
    val line = layout.getLineForVertical(y)
    val top = layout.getLineTop(line)
    val start = layout.getLineStart(line)
    val end = layout.getLineEnd(line)
    val image = (layout.text as? Spanned)?.getSpans(start, end, ImageSpan::class.java)?.firstOrNull()
    val imageOnly = image != null && (start until end).all { layout.text[it].isWhitespace() || layout.text[it] == '\uFFFC' }
    val imageBounds = if (imageOnly) continuousImageBounds(layout, image, Layout.JUSTIFICATION_MODE_NONE) else null
    val fraction = imageBounds?.takeIf { y >= it.top && y < it.bottom }
        ?.let { (y - it.top) / it.height().coerceAtLeast(1f) }
    return ContinuousViewportAnchor(chapter, start, itemOffset + top, fraction)
}

internal fun continuousViewportAnchorOffset(
    anchor: ContinuousViewportAnchor, text: CharSequence, layout: Layout?,
    imageWidth: Int, imageGap: Int, viewportHeight: Int
): Int? {
    val images = imagePositions(text, imageWidth, imageGap, viewportHeight, centerCover = anchor.chapter == 0)
    anchor.imageIndex?.let { index ->
        images.getOrNull(index)?.let { image ->
            return if (anchor.imageFraction != null) image.top + (image.height * anchor.imageFraction).roundToInt()
            else image.top - anchor.lineViewportTop
        }
    }
    layout ?: return null
    val line = layout.getLineForOffset(anchor.character.coerceIn(0, layout.text.length))
    val top = layout.getLineTop(line)
    return if (anchor.imageFraction != null) {
        val image = (layout.text as? Spanned)?.getSpans(layout.getLineStart(line),
            layout.getLineEnd(line), ImageSpan::class.java)?.firstOrNull()
        val bounds = image?.let { continuousImageBounds(layout, it, Layout.JUSTIFICATION_MODE_NONE) }
        if (bounds != null) (bounds.top + bounds.height() * anchor.imageFraction).roundToInt()
        else top - anchor.lineViewportTop
    } else top - anchor.lineViewportTop
}
