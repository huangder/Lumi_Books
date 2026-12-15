package com.huangder.lumibooks.ui.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.text.Spanned
import android.text.style.ImageSpan
import android.view.View
import androidx.compose.runtime.*
import com.huangder.lumibooks.domain.model.ReaderImageAdjustments
import com.huangder.lumibooks.util.parser.InlineFootnoteMarkerDrawable
import com.huangder.lumibooks.util.parser.ReaderImagePixelSource
import com.huangder.lumibooks.util.parser.ReaderPaper
import kotlinx.coroutines.*
import kotlin.math.roundToInt

internal val ReaderUiState.imageAdjustments: ReaderImageAdjustments
    get() = ReaderImageAdjustments(imageBrightness, imageContrast, imageSharpen)

internal class ReaderSharpenTransformation(private val amount: Float) : coil.transform.Transformation {
    override val cacheKey = "reader-sharpen-v1:$amount"
    override suspend fun transform(input: Bitmap, size: coil.size.Size): Bitmap = withContext(Dispatchers.Default) {
        val context = currentCoroutineContext()
        sharpenReaderBitmap(input, amount) { context.ensureActive() }
    }
}

@Composable
internal fun rememberSharpenedBitmap(source: Bitmap?, amount: Float): Bitmap? {
    if (source == null || amount == 0f) return source
    val result by produceState<Bitmap?>(null, source, amount) {
        value = null
        value = withContext(Dispatchers.Default) {
            val context = currentCoroutineContext()
            try {
                sharpenReaderBitmap(source, amount) { context.ensureActive() }
            } catch (_: OutOfMemoryError) {
                source
            }
        }
    }
    return result ?: source
}

internal fun ReaderImageAdjustments.colorMatrixValues(): FloatArray {
    val settings = normalized()
    val c = settings.contrast
    val offset = 127.5f * (1f - c) + settings.brightness * 255f
    return floatArrayOf(c, 0f, 0f, 0f, offset, 0f, c, 0f, 0f, offset,
        0f, 0f, c, 0f, offset, 0f, 0f, 0f, 1f, 0f)
}

internal fun ReaderImageAdjustments.colorFilter(): ColorMatrixColorFilter? =
    if (brightness == 0f && contrast == 1f) null else ColorMatrixColorFilter(colorMatrixValues())

/** Cross-kernel unsharp mask. Rows bound scratch memory; the source/cache is never mutated. */
internal fun sharpenReaderBitmap(source: Bitmap, amount: Float, checkCancelled: () -> Unit = {}): Bitmap {
    val strength = amount.coerceIn(0f, 1f)
    if (strength == 0f) return source
    val input = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
    val width = input.width
    val height = input.height
    val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    output.density = source.density
    var above = IntArray(width)
    var current = IntArray(width)
    var below = IntArray(width)
    val row = IntArray(width)
    input.getPixels(current, 0, width, 0, 0, width, 1)
    current.copyInto(above)
    try {
        for (y in 0 until height) {
            checkCancelled()
            input.getPixels(below, 0, width, 0, (y + 1).coerceAtMost(height - 1), width, 1)
            for (x in 0 until width) {
                val center = current[x]
                fun neighbor(pixel: Int) = if (pixel ushr 24 == 0) center else pixel
                val left = neighbor(current[(x - 1).coerceAtLeast(0)])
                val right = neighbor(current[(x + 1).coerceAtMost(width - 1)])
                val top = neighbor(above[x])
                val bottom = neighbor(below[x])
                fun channel(shift: Int): Int {
                    val c = (center ushr shift) and 255
                    val sum = ((left ushr shift) and 255) + ((right ushr shift) and 255) +
                        ((top ushr shift) and 255) + ((bottom ushr shift) and 255)
                    return (c + strength * (4 * c - sum)).roundToInt().coerceIn(0, 255)
                }
                row[x] = (center and -0x1000000) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
            }
            output.setPixels(row, 0, width, 0, y, width, 1)
            val old = above
            above = current
            current = below
            below = old
        }
        return output
    } catch (error: Throwable) {
        output.recycle()
        throw error
    } finally {
        if (input !== source) input.recycle()
    }
}

/** Retains the original pixels across edits, so adjustments never compound. */
internal class AdjustedReaderDrawable(val source: Drawable) : Drawable(), InlineFootnoteMarkerDrawable {
    override val isInlineFootnoteMarker: Boolean
        get() = (source as? InlineFootnoteMarkerDrawable)?.isInlineFootnoteMarker == true
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var settings = ReaderImageAdjustments()
    private var rendered: Bitmap? = null
    private var originalPixels: Bitmap? = null
    private var job: Job? = null
    private var requestedSharpness = -1f
    private var onPixelsChanged: () -> Unit = {}
    private var imageScope: CoroutineScope? = null
    private var decodeJob: Job? = null
    /** A failed ZIP read must never make the next frame retry on the UI thread. */
    private var decodeFailed = false
    init { bounds = Rect(source.bounds) }

    private var deferUntilDraw = false

    /** A cached chapter keeps dimensions and spans, never an old view or its pixel buffers. */
    fun releasePixels() {
        job?.cancel()
        job = null
        decodeJob?.cancel()
        decodeJob = null
        originalPixels = null
        rendered = null
        requestedSharpness = -1f
        decodeFailed = false
        imageScope = null
        onPixelsChanged = {}
    }

    fun update(value: ReaderImageAdjustments, scope: CoroutineScope, eager: Boolean = true, onChanged: () -> Unit) {
        onPixelsChanged = onChanged
        imageScope = scope
        // Long galleries share the parser's bounded bitmap cache. Prepare visible pictures
        // on their first draw instead of dispatching dozens of decodes/sharpen jobs at once.
        if (!eager && source is ReaderImagePixelSource && requestedSharpness < 0f) {
            settings = value
            deferUntilDraw = true
            return
        }
        deferUntilDraw = false
        val next = value.normalized()
        val changed = settings != next
        settings = next
        if (changed || requestedSharpness < 0f) paint.colorFilter = settings.colorFilter()
        if (source is ReaderImagePixelSource) {
            // Decode once for display and sharpening. Both paths used to queue work on the ZIP.
            prefetchPixels(scope)
            if (originalPixels == null) return
        }
        val strength = settings.sharpen
        if (requestedSharpness != strength || (strength > 0f && rendered == null && job?.isActive != true)) {
            requestedSharpness = strength
            job?.cancel()
            if (strength == 0f) rendered = null
            if (strength > 0f) {
                job = scope.launch {
                    try {
                        val original = originalPixels ?: when (source) {
                            is BitmapDrawable -> source.bitmap
                            is ReaderImagePixelSource -> return@launch
                            else -> {
                                val w = source.bounds.width().coerceAtLeast(1)
                                val h = source.bounds.height().coerceAtLeast(1)
                                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap ->
                                    val previous = Rect(source.bounds)
                                    try {
                                        source.setBounds(0, 0, w, h)
                                        source.draw(Canvas(bitmap))
                                    } finally {
                                        source.bounds = previous
                                    }
                                }
                            }
                        }
                        originalPixels = original
                        val result = withContext(Dispatchers.Default) {
                            val coroutineContext = currentCoroutineContext()
                            sharpenReaderBitmap(original, strength) { coroutineContext.ensureActive() }
                        }
                        rendered = result
                        invalidateSelf()
                        onPixelsChanged()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: OutOfMemoryError) {
                        rendered = null // Keep the sampled original visible on constrained devices.
                    } catch (error: Exception) {
                        android.util.Log.w("ReaderImageFilters", "Image adjustment failed", error)
                    }
                }
            }
        }
        if (changed) {
            invalidateSelf()
            onChanged()
        }
    }

    /**
     * Decodes a lazy source off the main thread. Drawing used to decode on first draw, on the main
     * thread and behind the parser's zip lock, which a background chapter parse may be holding.
     */
    private fun prefetchPixels(scope: CoroutineScope) {
        val pixelSource = source as? ReaderImagePixelSource ?: return
        if (originalPixels?.isRecycled == false || decodeJob?.isActive == true || decodeFailed) return
        pixelSource.peekReaderBitmap()?.let { originalPixels = it; return }
        decodeJob = scope.launch {
            var pixels: Bitmap? = null
            for (attempt in 0..3) {
                if (attempt > 0) delay(250L * attempt)
                pixels = withContext(Dispatchers.IO) { pixelSource.acquireReaderBitmap() }
                if (pixels != null) break
            }
            originalPixels = pixels
            decodeFailed = pixels == null
            if (pixels != null) update(settings, scope, onChanged = onPixelsChanged)
            invalidateSelf()
            onPixelsChanged()
        }
    }

    override fun draw(canvas: Canvas) {
        val pixelSource = source as? ReaderImagePixelSource
        val scope = imageScope
        if (deferUntilDraw && scope != null) update(settings, scope, onChanged = onPixelsChanged)
        val original = originalPixels?.takeUnless { it.isRecycled }
            ?: (source as? BitmapDrawable)?.bitmap?.takeUnless { it.isRecycled }
            ?: pixelSource?.let { if (scope != null) it.peekReaderBitmap() else it.acquireReaderBitmap() }
        if (original != null) originalPixels = original
        val bitmap = rendered?.takeUnless { it.isRecycled } ?: original
        if (bitmap != null) {
            canvas.drawBitmap(bitmap, null, bounds, paint)
        } else if (pixelSource != null && scope != null) {
            if (decodeFailed) {
                paint.color = 0x1f888888
                canvas.drawRect(bounds, paint)
                paint.color = android.graphics.Color.BLACK
            } else prefetchPixels(scope)
        } else {
            val save = if (paint.colorFilter == null && paint.alpha == 255) canvas.save()
                else canvas.saveLayer(android.graphics.RectF(canvas.clipBounds), paint)
            // The parser's lazy drawable is shared by all cached chapter spans.
            // ImageSpan measures bounds.bottom/right, not just height/width: a
            // leftover screen offset grows the line on every slot rotation.
            val previous = Rect(source.bounds)
            try {
                source.bounds = bounds
                source.draw(canvas)
            } finally {
                source.bounds = previous
                canvas.restoreToCount(save)
            }
        }
    }
    override fun getIntrinsicWidth() = source.intrinsicWidth
    override fun getIntrinsicHeight() = source.intrinsicHeight
    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Create view-owned wrappers once; changing pixels must not replace the selectable buffer. */
internal fun wrapReaderImages(text: CharSequence?): CharSequence? {
    val spanned = text as? Spanned ?: return text
    val images = spanned.getSpans(0, spanned.length, ImageSpan::class.java)
    val papers = spanned.getSpans(0, spanned.length, ReaderPaper::class.java)
    if (images.isEmpty() && papers.isEmpty()) return text
    val copy = android.text.SpannableStringBuilder(spanned)
    papers.forEach { paper ->
        if (paper.drawable is AdjustedReaderDrawable) return@forEach
        val replacement = ReaderPaper(AdjustedReaderDrawable(paper.drawable).apply { alpha = 42 })
        copy.setSpan(replacement, copy.getSpanStart(paper), copy.getSpanEnd(paper), copy.getSpanFlags(paper))
        copy.removeSpan(paper)
    }
    images.forEach { image ->
        if (image.drawable is AdjustedReaderDrawable) return@forEach
        val replacement = ImageSpan(AdjustedReaderDrawable(image.drawable), image.source.orEmpty(), image.verticalAlignment)
        val start = copy.getSpanStart(image)
        val end = copy.getSpanEnd(image)
        val flags = copy.getSpanFlags(image)
        copy.removeSpan(image)
        copy.setSpan(replacement, start, end, flags)
    }
    return copy
}

internal fun releaseReaderImages(text: CharSequence) {
    if (text !is Spanned) return
    text.getSpans(0, text.length, ImageSpan::class.java).forEach {
        (it.drawable as? AdjustedReaderDrawable)?.releasePixels()
    }
    text.getSpans(0, text.length, ReaderPaper::class.java).forEach {
        (it.drawable as? AdjustedReaderDrawable)?.releasePixels()
    }
}

internal fun updateReaderImages(
    text: CharSequence?, settings: ReaderImageAdjustments, scope: CoroutineScope, onChanged: () -> Unit
) {
    val spanned = text as? Spanned ?: return
    val images = spanned.getSpans(0, spanned.length, ImageSpan::class.java)
    images.forEachIndexed { index, image ->
        (image.drawable as? AdjustedReaderDrawable)?.update(settings, scope, index < 4, onChanged)
    }
    spanned.getSpans(0, spanned.length, ReaderPaper::class.java).forEach { paper ->
        (paper.drawable as? AdjustedReaderDrawable)?.update(ReaderImageAdjustments(), scope, onChanged = onChanged)
    }
}

/** Copy spans, not text or geometry; never filter publisher text/backgrounds. */
internal fun adjustedReaderImages(
    text: CharSequence?, settings: ReaderImageAdjustments, scope: CoroutineScope, onChanged: () -> Unit
): CharSequence? {
    val copy = wrapReaderImages(text)
    updateReaderImages(copy, settings, scope, onChanged)
    return copy
}
