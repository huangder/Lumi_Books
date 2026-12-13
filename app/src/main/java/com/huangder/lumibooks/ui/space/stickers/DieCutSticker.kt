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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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

/** Coil model for a bundled sticker asset. */
fun stickerAssetModel(assetPath: String): String = "file:///android_asset/$assetPath"

/**
 * Finished stickers (border, shadow and tint baked in), keyed by everything that changes the
 * pixels. A wall or a sheet full of stickers then costs one bitmap draw each per frame.
 */
private val rendered = object : LruCache<String, ImageBitmap>(32 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
}

/** Render at up to this many times the on-screen size, so zooming in and lifting stay crisp. */
private const val OVERSAMPLE = 2f
private const val MAX_SIDE = 720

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
    onReady: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    var size by remember { mutableStateOf(IntSize.Zero) }
    val spec = remember(model, size, edgeColor, edgeWidth, dim, desaturate, shadowColor, shadowOffset, silhouette, density) {
        if (size.width <= 0 || size.height <= 0) null else {
            val k = min(OVERSAMPLE, MAX_SIDE / max(size.width, size.height).toFloat()).coerceAtLeast(0.5f)
            RenderSpec(
                key = "$model|${(size.width * k).roundToInt()}x${(size.height * k).roundToInt()}|${edgeColor.toArgb()}|$edgeWidth|$dim|$desaturate|" +
                    "${shadowColor.toArgb()}|$shadowOffset|${silhouette?.toArgb()}",
                width = (size.width * k).roundToInt().coerceAtLeast(1),
                height = (size.height * k).roundToInt().coerceAtLeast(1),
                edgePx = edgeWidth.value * density * k,
                shadowPx = shadowOffset.value * density * k,
                edge = edgeColor.toArgb(),
                shadow = shadowColor.toArgb(),
                dim = dim,
                desaturate = desaturate,
                silhouette = silhouette?.toArgb()
            )
        }
    }
    val image by produceState(initialValue = spec?.let { rendered.get(it.key) }, spec, decodeSize) {
        val s = spec ?: return@produceState
        rendered.get(s.key)?.let { value = it; onReady?.invoke(true); return@produceState }
        val source = withContext(Dispatchers.IO) {
            if (model is Bitmap) return@withContext model
            val request = ImageRequest.Builder(context).data(model).size(decodeSize).allowHardware(false).build()
            ((context.imageLoader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
        } ?: run { onReady?.invoke(false); return@produceState }
        val out = withContext(Dispatchers.Default) { renderDieCut(source, s) }
        rendered.put(s.key, out)
        value = out
        onReady?.invoke(true)
    }
    Canvas(modifier.onSizeChanged { size = it }) {
        val img = image ?: return@Canvas
        drawImage(
            img,
            srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
            srcSize = IntSize(img.width, img.height),
            dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
            dstSize = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt()),
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium
        )
    }
}

private class RenderSpec(
    val key: String,
    val width: Int,
    val height: Int,
    val edgePx: Float,
    val shadowPx: Float,
    val edge: Int,
    val shadow: Int,
    val dim: Float,
    val desaturate: Boolean,
    val silhouette: Int?
)

private fun renderDieCut(src: Bitmap, s: RenderSpec): ImageBitmap {
    val out = Bitmap.createBitmap(s.width, s.height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val fit = min((s.width - s.edgePx * 2) / src.width, (s.height - s.edgePx * 2 - s.shadowPx) / src.height).coerceAtLeast(0.01f)
    val w = src.width * fit
    val h = src.height * fit
    val left = (s.width - w) / 2f
    val top = (s.height - h - s.shadowPx) / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val rect = RectF()
    fun stamp(dx: Float, dy: Float, filter: android.graphics.ColorFilter?) {
        paint.colorFilter = filter
        rect.set(left + dx, top + dy, left + dx + w, top + dy + h)
        canvas.drawBitmap(src, null, rect, paint)
    }
    val silhouette = s.silhouette?.let { PorterDuffColorFilter(it, PorterDuff.Mode.SRC_IN) }
    if (android.graphics.Color.alpha(s.shadow) > 0) {
        val f = PorterDuffColorFilter(s.shadow, PorterDuff.Mode.SRC_IN)
        for (i in 0 until 8) {
            val a = Math.PI * 2 * i / 8
            stamp((cos(a) * s.edgePx).toFloat(), (sin(a) * s.edgePx).toFloat() + s.shadowPx, f)
        }
    }
    if (s.edgePx > 0f) {
        val f = silhouette ?: PorterDuffColorFilter(s.edge, PorterDuff.Mode.SRC_IN)
        val steps = 24
        for (ring in floatArrayOf(s.edgePx, s.edgePx * 0.6f, s.edgePx * 0.3f)) {
            for (i in 0 until steps) {
                val a = Math.PI * 2 * i / steps
                stamp((cos(a) * ring).toFloat(), (sin(a) * ring).toFloat(), f)
            }
        }
    }
    stamp(0f, 0f, silhouette ?: artFilter(s.dim, s.desaturate))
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
