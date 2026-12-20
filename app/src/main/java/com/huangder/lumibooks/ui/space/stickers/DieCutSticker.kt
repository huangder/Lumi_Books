package com.huangder.lumibooks.ui.space.stickers

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** Coil model for a bundled sticker asset. */
fun stickerAssetModel(assetPath: String): String = "file:///android_asset/$assetPath"

/**
 * Finished stickers (border, shadow and tint baked in), keyed by everything that changes the
 * pixels. A wall or a sheet full of stickers then costs one bitmap draw each per frame.
 */
private val renderSlots = Semaphore(2)

// A fast scroll must not evict the wall, or queue a decode per cell for the same asset.
internal class StickerRenderCache(maxBytes: Int) {
    private val images = object : LruCache<String, ImageBitmap>(maxBytes) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
    }
    // Bounded, even after browsing thousands of different imported stickers.
    private val locks = Array(32) { Mutex() }

    suspend fun getOrRender(key: String, render: suspend () -> ImageBitmap?): ImageBitmap? {
        images.get(key)?.let { return it }
        val lock = locks[key.hashCode() and (locks.size - 1)]
        return lock.withLock {
            images.get(key) ?: renderSlots.withPermit {
                currentCoroutineContext().ensureActive()
                render()?.also { images.put(key, it) }
            }
        }
    }
}

private val trayImages = StickerRenderCache(8 * 1024 * 1024)
private val wallImages = StickerRenderCache(24 * 1024 * 1024)

// Only the wall needs zoom headroom. Grid cells are never enlarged in place.
internal fun stickerRasterScale(size: IntSize, thumbnail: Boolean): Float {
    val longest = max(size.width, size.height).coerceAtLeast(1)
    return if (thumbnail) min(1f, 256f / longest) else min(2f, 720f / longest)
}

/**
 * A transparent sticker image printed with a die-cut border: the silhouette is stamped in
 * [edgeColor] around a ring of offsets, then the artwork goes on top. The result is rendered
 * once off the main thread and cached; drawing it is a single bitmap blit.
 *
 * [dim] darkens the artwork (night mode), [desaturate] greys it out (locked), and
 * [silhouette] flattens everything to one colour (lifted shadows).
 */
@Composable
fun DieCutSticker(
    model: Any,
    modifier: Modifier = Modifier,
    edgeColor: Color = Color.White,
    edgeWidth: Dp = 3.dp,
    dim: Float = 0f,
    desaturate: Boolean = false,
    shadowColor: Color = Color.Black.copy(alpha = 0.16f),
    shadowOffset: Dp = 1.5.dp,
    decodeSize: Int = 512,
    /** Draw the whole sticker as one flat colour (used for lifted shadows). */
    silhouette: Color? = null,
    /** A photo uses a rounded frame instead of a traced silhouette. */
    photoVeil: Color? = null,
    peelAmount: (() -> Float)? = null,
    direction: Offset = DefaultPeelDirection,
    preview: ImageBitmap? = null,
    onRendered: ((ImageBitmap) -> Unit)? = null,
    onReady: ((Boolean) -> Unit)? = null,
    thumbnail: Boolean = false
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    var size by remember { mutableStateOf(IntSize.Zero) }
    val spec = remember(model, size, thumbnail, decodeSize, edgeColor, edgeWidth, dim, desaturate, shadowColor, shadowOffset, silhouette, photoVeil, density) {
        if (size.width <= 0 || size.height <= 0) null else {
            val k = stickerRasterScale(size, thumbnail)
            StickerRenderSpec(
                key = "$model|$decodeSize|$k|${(size.width * k).roundToInt()}x${(size.height * k).roundToInt()}|${edgeColor.toArgb()}|$edgeWidth|$dim|$desaturate|" +
                    "${shadowColor.toArgb()}|$shadowOffset|${silhouette?.toArgb()}|$photoVeil|$density",
                width = (size.width * k).roundToInt().coerceAtLeast(1),
                height = (size.height * k).roundToInt().coerceAtLeast(1),
                edgePx = edgeWidth.value * density * k,
                shadowPx = shadowOffset.value * density * k,
                edge = edgeColor.toArgb(),
                shadow = shadowColor.toArgb(),
                dim = dim,
                desaturate = desaturate,
                photoVeil = photoVeil?.toArgb(),
                cornerPx = 8f * density * k,
                silhouette = silhouette?.toArgb()
            )
        }
    }
    val latestRendered by rememberUpdatedState(onRendered)
    val latestReady by rememberUpdatedState(onReady)
    var image by remember(model) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(spec) {
        val s = spec ?: return@LaunchedEffect
        val cache = if (thumbnail) trayImages else wallImages
        val result = cache.getOrRender(s.key) {
            withContext(Dispatchers.Default) {
                val source = if (model is Bitmap) model else {
                    val request = ImageRequest.Builder(context).data(model).size(decodeSize).allowHardware(false).build()
                    ((context.imageLoader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                } ?: return@withContext null
                ensureActive()
                renderDieCut(source, s)
            }
        }
        image = result
        if (result != null) latestRendered?.invoke(result)
        latestReady?.invoke(result != null)
    }
    val mesh = if (peelAmount != null) remember { StickerPeelMesh() } else null
    Canvas(modifier.onSizeChanged { size = it }) {
        val img = image ?: preview ?: return@Canvas
        // The tray thumbnail is square with transparent margins. Keep its aspect ratio.
        val fallback = image == null && preview != null
        val side = max(this.size.width, this.size.height)
        val w = if (fallback) side else this.size.width
        val h = if (fallback) side else this.size.height
        if (fallback) drawContext.canvas.translate((this.size.width - w) / 2f, (this.size.height - h) / 2f)
        val amount = peelAmount?.invoke()?.coerceIn(0f, 1f) ?: 0f
        if (mesh != null && amount > .001f && !this.size.isEmpty()) {
            mesh.draw(drawContext.canvas.nativeCanvas, img.asAndroidBitmap(), w, h, direction, amount)
            return@Canvas
        }
        drawImage(
            img,
            srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
            srcSize = IntSize(img.width, img.height),
            dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
            dstSize = IntSize(w.roundToInt(), h.roundToInt()),
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium
        )
    }
}

internal class StickerRenderSpec(
    val key: String,
    val width: Int,
    val height: Int,
    val edgePx: Float,
    val shadowPx: Float,
    val edge: Int,
    val shadow: Int,
    val dim: Float,
    val desaturate: Boolean,
    val photoVeil: Int?,
    val cornerPx: Float,
    val silhouette: Int?
)

internal suspend fun renderDieCut(src: Bitmap, s: StickerRenderSpec): ImageBitmap {
    val out = Bitmap.createBitmap(s.width, s.height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    if (s.photoVeil != null) {
        val rect = RectF(0f, 0f, s.width.toFloat(), s.height.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.color = s.edge
        canvas.drawRoundRect(rect, s.cornerPx, s.cornerPx, paint)
        val inset = min(s.edgePx, (min(s.width, s.height) - 1) / 2f)
        rect.inset(inset, inset)
        val scale = max(rect.width() / src.width, rect.height() / src.height)
        val transform = android.graphics.Matrix().apply {
            setScale(scale, scale)
            postTranslate(rect.centerX() - src.width * scale / 2, rect.centerY() - src.height * scale / 2)
        }
        val clamp = android.graphics.Shader.TileMode.CLAMP
        paint.color = android.graphics.Color.WHITE
        paint.shader = android.graphics.BitmapShader(src, clamp, clamp).apply { setLocalMatrix(transform) }
        val radius = max(s.cornerPx - inset, s.cornerPx / 2)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null
        paint.color = s.photoVeil
        canvas.drawRoundRect(rect, radius, radius, paint)
        return out.asImageBitmap()
    }
    val fit = min((s.width - s.edgePx * 2) / src.width, (s.height - s.edgePx * 2 - s.shadowPx) / src.height).coerceAtLeast(0.01f)
    val w = src.width * fit
    val h = src.height * fit
    val left = (s.width - w) / 2f
    val top = (s.height - h - s.shadowPx) / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val rect = RectF(left, top, left + w, top + h)
    val shadow = android.graphics.Color.alpha(s.shadow) > 0
    if (shadow || s.edgePx > 0f) {
        // Resample just once for all border/shadow passes. Integer translations of an
        // alpha mask avoid scaling and colour-filtering the full artwork 80 times.
        canvas.drawBitmap(src, null, rect, paint)
        val mask = out.extractAlpha()
        out.eraseColor(android.graphics.Color.TRANSPARENT)
        val tint = Paint()
        fun ring(radius: Float, y: Float, steps: Int) {
            for (i in 0 until steps) {
                val a = Math.PI * 2 * i / steps
                val dx = (cos(a) * radius).roundToInt()
                val dy = (sin(a) * radius + y).roundToInt()
                canvas.drawBitmap(mask, dx.toFloat(), dy.toFloat(), tint)
            }
        }
        try {
            if (shadow) {
                tint.color = s.shadow
                ring(s.edgePx, s.shadowPx, 8)
            }
            if (s.edgePx > 0f) {
                tint.color = s.silhouette ?: s.edge
                for (factor in floatArrayOf(1f, .6f, .3f)) {
                    currentCoroutineContext().ensureActive()
                    ring(s.edgePx * factor, 0f, 24)
                }
            }
        } finally {
            // This temporary mask is only ever read by the software canvas above.
            mask.recycle()
        }
    }
    paint.colorFilter = s.silhouette?.let { PorterDuffColorFilter(it, PorterDuff.Mode.SRC_IN) }
        ?: artFilter(s.dim, s.desaturate)
    canvas.drawBitmap(src, null, rect, paint)
    return out.asImageBitmap()
}

private fun artFilter(dim: Float, desaturate: Boolean): android.graphics.ColorFilter? {
    if (dim <= 0f && !desaturate) return null
    val m = android.graphics.ColorMatrix()
    if (desaturate) m.setSaturation(0.25f)
    if (dim > 0f) {
        val k = 1f - dim
        m.postConcat(android.graphics.ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
    }
    return android.graphics.ColorMatrixColorFilter(m)
}
