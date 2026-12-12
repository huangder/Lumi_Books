package com.huangder.lumibooks.ui.space.wall

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The six papers the handbook wall can be laid on. Keys are what the preference stores. */
enum class WallPaper(val key: String) {
    Grid("grid"), Dots("dots"), Lines("lines"), Kraft("kraft"), Cork("cork"), Chalk("chalk");

    /** Paper that carries a printed pattern (and only a faint grain) rather than a texture. */
    val printed: Boolean get() = this == Grid || this == Dots || this == Lines

    companion object {
        fun of(key: String?): WallPaper = entries.firstOrNull { it.key == key } ?: Grid
    }
}

/** Light or dark wall: follow the app, or pinned either way. */
enum class WallTone(val key: String) {
    Auto("auto"), Light("light"), Dark("dark");

    companion object {
        fun of(key: String?): WallTone = entries.firstOrNull { it.key == key } ?: Auto
    }
}

/**
 * One resolved wall: the paper, whether it reads as dark, its base colour and the colour of the
 * printed pattern. [material] marks Material You, where printed papers take the system palette.
 */
@Immutable
data class WallSurface(
    val paper: WallPaper,
    val dark: Boolean,
    val base: Color,
    val line: Color,
    val ink: Color,
    val inkSoft: Color,
    val eInk: Boolean = false
)

private val InkLight = Color(0xFF1E1B18)
private val InkLightSoft = Color(0xFF6E665C)
private val InkDark = Color(0xFFF2ECE3)
private val InkDarkSoft = Color(0xFFB4ACA0)

/** Colours of a paper in its light or dark version. Printed papers may be re-tinted by Material You. */
fun wallSurface(paper: WallPaper, dark: Boolean, materialBase: Color? = null, materialLine: Color? = null): WallSurface {
    val printedBase = materialBase
    val printedLine = materialLine
    return when (paper) {
        WallPaper.Grid -> if (dark) {
            WallSurface(paper, true, printedBase ?: Color(0xFF24211E), printedLine ?: Color(0xFF36322D), InkDark, InkDarkSoft)
        } else {
            WallSurface(paper, false, printedBase ?: Color(0xFFF5EFE6), printedLine ?: Color(0xFFE6DCCD), InkLight, InkLightSoft)
        }
        WallPaper.Dots -> if (dark) {
            WallSurface(paper, true, printedBase ?: Color(0xFF23211F), printedLine ?: Color(0xFF4A443D), InkDark, InkDarkSoft)
        } else {
            WallSurface(paper, false, printedBase ?: Color(0xFFF6F1E8), printedLine ?: Color(0xFFCFC3B1), InkLight, InkLightSoft)
        }
        WallPaper.Lines -> if (dark) {
            WallSurface(paper, true, printedBase ?: Color(0xFF212325), printedLine ?: Color(0xFF353B40), InkDark, InkDarkSoft)
        } else {
            WallSurface(paper, false, printedBase ?: Color(0xFFF8F4EC), printedLine ?: Color(0xFFD5DEE6), InkLight, InkLightSoft)
        }
        WallPaper.Kraft -> if (dark) {
            WallSurface(paper, true, Color(0xFF3A2F25), Color.Transparent, InkDark, InkDarkSoft)
        } else {
            WallSurface(paper, false, Color(0xFFCBA77B), Color.Transparent, Color(0xFF2A2118), Color(0xFF5E4A35))
        }
        WallPaper.Cork -> if (dark) {
            WallSurface(paper, true, Color(0xFF382B20), Color.Transparent, InkDark, InkDarkSoft)
        } else {
            WallSurface(paper, false, Color(0xFFC79964), Color.Transparent, Color(0xFF2A1E14), Color(0xFF5C4430))
        }
        // A board is dark either way; its "light" version is a lighter, greener slate.
        WallPaper.Chalk -> if (dark) {
            WallSurface(paper, true, Color(0xFF212924), Color.Transparent, InkDark, InkDarkSoft)
        } else {
            WallSurface(paper, true, Color(0xFF34473C), Color.Transparent, Color(0xFFF4F1E8), Color(0xFFC9D2C9))
        }
    }
}

/** The e-ink wall: plain white grid paper, nothing else. */
val EInkWallSurface = WallSurface(WallPaper.Grid, false, Color.White, Color(0xFFCCCCCC), Color.Black, Color(0xFF444444), eInk = true)

// ── Textures ──
//
// Kraft fibres, cork grain, chalk dust and the faint grain of printed paper are painted once
// into a small seamless tile off the main thread, then repeated by a bitmap shader whose matrix
// follows the camera. Panning and zooming the wall only moves that matrix.

/** Side of a texture tile in wall units, and its pixel size (twice that, for crisp zoom-in). */
private const val TILE_UNITS = 192f
private const val TILE_PX = 384

/** A ready tile and the paint that repeats it. Drawn on the main thread only. */
class WallTexture internal constructor(bitmap: Bitmap) {
    private val shader = BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    internal val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = this@WallTexture.shader }
    private val matrix = android.graphics.Matrix()

    internal fun place(origin: Offset, pxPerUnit: Float) {
        val s = pxPerUnit * TILE_UNITS / TILE_PX
        matrix.setScale(s, s)
        matrix.postTranslate(origin.x, origin.y)
        shader.setLocalMatrix(matrix)
    }
}

private val textureCache = LruCache<String, WallTexture>(6)

/** The surface's texture tile, built in the background the first time it is needed. */
@Composable
fun rememberWallTexture(surface: WallSurface): State<WallTexture?> {
    val key = "${surface.paper.key}|${surface.base.toArgb()}|${surface.dark}"
    return produceState(textureCache.get(key), key) {
        if (surface.eInk) {
            value = null
            return@produceState
        }
        value = textureCache.get(key) ?: withContext(Dispatchers.Default) {
            WallTexture(paintTile(surface)).also { textureCache.put(key, it) }
        }
    }
}

private fun paintTile(surface: WallSurface): Bitmap {
    val n = TILE_PX
    val random = Random(surface.paper.ordinal * 7919 + if (surface.dark) 1 else 0)
    val bitmap = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    // Grain: each pixel nudged lighter or darker. Printed papers keep it barely there.
    val base = surface.base.toArgb()
    val strength = when (surface.paper) {
        WallPaper.Kraft -> 7
        WallPaper.Cork -> 11
        WallPaper.Chalk -> 4
        else -> if (surface.dark) 3 else 4
    }
    val pixels = IntArray(n * n)
    val br = android.graphics.Color.red(base)
    val bg = android.graphics.Color.green(base)
    val bb = android.graphics.Color.blue(base)
    for (i in pixels.indices) {
        val d = random.nextInt(-strength, strength + 1)
        pixels[i] = android.graphics.Color.rgb((br + d).coerceIn(0, 255), (bg + d).coerceIn(0, 255), (bb + d).coerceIn(0, 255))
    }
    bitmap.setPixels(pixels, 0, n, 0, 0, n, n)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Draw at the point and at its wrapped copies, so the tile repeats without seams. */
    fun wrapped(x: Float, y: Float, reach: Float, draw: (Float, Float) -> Unit) {
        for (dx in -1..1) for (dy in -1..1) {
            val px = x + dx * n
            val py = y + dy * n
            if (px + reach < 0 || px - reach > n || py + reach < 0 || py - reach > n) continue
            draw(px, py)
        }
    }

    fun shade(color: Int, amount: Float): Int {
        val r = android.graphics.Color.red(color)
        val g = android.graphics.Color.green(color)
        val b = android.graphics.Color.blue(color)
        return if (amount >= 0f) {
            android.graphics.Color.rgb((r + (255 - r) * amount).toInt(), (g + (255 - g) * amount).toInt(), (b + (255 - b) * amount).toInt())
        } else {
            val k = 1f + amount
            android.graphics.Color.rgb((r * k).toInt(), (g * k).toInt(), (b * k).toInt())
        }
    }

    when (surface.paper) {
        WallPaper.Kraft -> {
            // Long pale and dark fibres, mostly running one way, like recycled paper.
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            repeat(900) {
                val light = random.nextFloat() < 0.45f
                paint.color = shade(base, if (light) 0.12f + random.nextFloat() * 0.10f else -(0.10f + random.nextFloat() * 0.14f))
                paint.alpha = 50 + random.nextInt(90)
                paint.strokeWidth = 0.6f + random.nextFloat() * 1.0f
                val length = 6f + random.nextFloat() * 28f
                val angle = (random.nextFloat() - 0.5f) * 1.2f
                val x = random.nextFloat() * n
                val y = random.nextFloat() * n
                val ex = cos(angle) * length
                val ey = sin(angle) * length
                wrapped(x, y, length) { px, py -> canvas.drawLine(px, py, px + ex, py + ey, paint) }
            }
            // A few darker flecks of bark.
            paint.style = Paint.Style.FILL
            repeat(140) {
                paint.color = shade(base, -(0.25f + random.nextFloat() * 0.2f))
                paint.alpha = 70 + random.nextInt(80)
                val r = 0.5f + random.nextFloat() * 1.1f
                wrapped(random.nextFloat() * n, random.nextFloat() * n, r) { px, py -> canvas.drawCircle(px, py, r, paint) }
            }
        }
        WallPaper.Cork -> {
            // Dense granules of lighter and darker cork, with the odd deep pit.
            paint.style = Paint.Style.FILL
            repeat(3200) {
                val roll = random.nextFloat()
                paint.color = when {
                    roll < 0.42f -> shade(base, 0.10f + random.nextFloat() * 0.16f)
                    roll < 0.92f -> shade(base, -(0.08f + random.nextFloat() * 0.18f))
                    else -> shade(base, -(0.35f + random.nextFloat() * 0.15f))
                }
                paint.alpha = 110 + random.nextInt(120)
                val rx = 0.8f + random.nextFloat() * 2.4f
                val ry = rx * (0.6f + random.nextFloat() * 0.6f)
                val x = random.nextFloat() * n
                val y = random.nextFloat() * n
                wrapped(x, y, rx) { px, py -> canvas.drawOval(px - rx, py - ry, px + rx, py + ry, paint) }
            }
        }
        WallPaper.Chalk -> {
            // Old chalk wiped away: soft clouds of dust, a few broad erased strokes, fine specks.
            paint.style = Paint.Style.FILL
            repeat(34) {
                val r = 40f + random.nextFloat() * 90f
                val x = random.nextFloat() * n
                val y = random.nextFloat() * n
                val a = 8 + random.nextInt(12)
                wrapped(x, y, r) { px, py ->
                    paint.shader = RadialGradient(px, py, r, android.graphics.Color.argb(a, 255, 255, 255), 0, Shader.TileMode.CLAMP)
                    canvas.drawCircle(px, py, r, paint)
                }
            }
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            repeat(7) {
                paint.color = android.graphics.Color.argb(7 + random.nextInt(6), 255, 255, 255)
                paint.strokeWidth = 14f + random.nextFloat() * 18f
                val length = 80f + random.nextFloat() * 160f
                val angle = (random.nextFloat() - 0.5f) * 0.6f
                val x = random.nextFloat() * n
                val y = random.nextFloat() * n
                val ex = cos(angle) * length
                val ey = sin(angle) * length
                wrapped(x, y, length + 20f) { px, py -> canvas.drawLine(px, py, px + ex, py + ey, paint) }
            }
            paint.style = Paint.Style.FILL
            repeat(700) {
                paint.color = android.graphics.Color.argb(18 + random.nextInt(40), 255, 255, 255)
                val r = 0.4f + random.nextFloat() * 0.8f
                wrapped(random.nextFloat() * n, random.nextFloat() * n, r) { px, py -> canvas.drawCircle(px, py, r, paint) }
            }
        }
        else -> Unit
    }
    return bitmap
}

// ── Drawing ──

/** Pattern spacing in wall units. Ruled lines sit a little wider apart, like a notebook. */
internal const val WALL_GRID_UNITS = 28f
private const val WALL_RULE_UNITS = 34f

/**
 * Paints [surface] across the whole draw area. [origin] is where wall (0, 0) lands on screen
 * and [pxPerUnit] the on-screen size of one wall unit; [alpha] fades the whole paper in.
 */
internal fun DrawScope.drawWallSurface(
    surface: WallSurface,
    texture: WallTexture?,
    origin: Offset,
    pxPerUnit: Float,
    alpha: Float = 1f
) {
    if (alpha <= 0f) return
    if (texture != null) {
        texture.place(origin, pxPerUnit)
        texture.paint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, texture.paint) }
    } else {
        drawRect(surface.base, alpha = alpha)
    }
    if (!surface.paper.printed) return
    val stroke = (density * 0.8f).coerceAtLeast(1f)
    when (surface.paper) {
        WallPaper.Grid -> {
            val step = WALL_GRID_UNITS * pxPerUnit
            if (step < 6f) return
            val line = surface.line.copy(alpha = surface.line.alpha * ((step - 6f) / 10f).coerceIn(0f, 1f) * alpha)
            var x = origin.x.mod(step)
            while (x < size.width) {
                drawLine(line, Offset(x, 0f), Offset(x, size.height), stroke)
                x += step
            }
            var y = origin.y.mod(step)
            while (y < size.height) {
                drawLine(line, Offset(0f, y), Offset(size.width, y), stroke)
                y += step
            }
        }
        WallPaper.Dots -> {
            val step = WALL_GRID_UNITS * pxPerUnit
            if (step < 8f) return
            val dot = surface.line.copy(alpha = surface.line.alpha * ((step - 8f) / 10f).coerceIn(0f, 1f) * alpha)
            val radius = (1.15f * pxPerUnit).coerceIn(0.9f * density * 0.5f, 2.2f * density)
            var y = origin.y.mod(step)
            while (y < size.height) {
                var x = origin.x.mod(step)
                while (x < size.width) {
                    drawCircle(dot, radius, Offset(x, y))
                    x += step
                }
                y += step
            }
        }
        WallPaper.Lines -> {
            val step = WALL_RULE_UNITS * pxPerUnit
            if (step < 6f) return
            val line = surface.line.copy(alpha = surface.line.alpha * ((step - 6f) / 10f).coerceIn(0f, 1f) * alpha)
            var y = origin.y.mod(step)
            while (y < size.height) {
                drawLine(line, Offset(0f, y), Offset(size.width, y), stroke)
                y += step
            }
        }
        else -> Unit
    }
}
