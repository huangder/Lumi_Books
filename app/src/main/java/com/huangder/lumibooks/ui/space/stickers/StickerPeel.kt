package com.huangder.lumibooks.ui.space.stickers

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal const val PEEL_UP_MS = 833
internal const val PEEL_DOWN_MS = 742

// The drawer and wall must agree even if the finger releases halfway through pickup.
internal fun drawerLiftScale(bend: Float): Float {
    val t = (bend * 2.4f).coerceIn(0f, 1f)
    return .76f + .42f * t * (2f - t)
}

/** Unit vector from the sticker centre to the contact, in the unrotated artwork. */
internal fun peelDirection(contact: Offset, rotation: Float): Offset {
    if (contact.getDistanceSquared() < 1f) return DefaultPeelDirection
    val angle = -rotation * (Math.PI / 180).toFloat()
    val c = cos(angle)
    val s = sin(angle)
    return Offset(c * contact.x - s * contact.y, s * contact.x + c * contact.y) / contact.getDistance()
}

internal val DefaultPeelDirection = Offset(.6f, -.8f)

/**
 * The moving contact line separates the adhered part from a cylindrical bend. The free edge
 * continues along its tangent. Projecting arc length keeps the printed pattern attached to
 * the paper. All coordinates are local to one cached sticker, independent of wall zoom.
 */
internal class StickerPeelMesh {
    val vertices = FloatArray((DIVISIONS + 1) * (DIVISIONS + 1) * 2)
    private var bandCenter = 0f
    private var bandWidth = 0f

    fun project(w: Float, h: Float, direction: Offset, amount: Float) {
        val p = amount.coerceIn(0f, 1f)
        val dx = direction.x
        val dy = direction.y
        val extent = w * abs(dx) + h * abs(dy)
        val origin = min(0f, w * dx) + min(0f, h * dy)
        val contact = origin + extent * (1f - .92f * p)
        val radius = extent * .41f
        // The curl relaxes once the paper is almost free of the surface.
        val turn = 1.12f - .65f * p * p
        val arc = radius * turn
        val c = cos(turn)
        val s = sin(turn)
        bandCenter = contact + radius * sin(turn * .54f)
        bandWidth = radius * s
        var i = 0
        for (row in 0..DIVISIONS) for (column in 0..DIVISIONS) {
            val x = w * column / DIVISIONS
            val y = h * row / DIVISIONS
            val distance = x * dx + y * dy - contact
            if (distance <= 0f || p == 0f) {
                vertices[i++] = x
                vertices[i++] = y
                continue
            }
            val angle = min(turn, distance / radius)
            val tail = (distance - arc).coerceAtLeast(0f)
            val projected = if (tail > 0f) radius * s + tail * c else radius * sin(angle)
            val height = if (tail > 0f) radius * (1f - c) + tail * s else radius * (1f - cos(angle))
            val inset = distance - projected
            vertices[i++] = x - dx * inset
            vertices[i++] = y - dy * inset - height * .17f
        }
    }

    companion object { const val DIVISIONS = 12 }

    // Allocate drawing resources lazily, only while the reader holds the artwork.
    private val ink by lazy { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
    private val shadow by lazy {
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = android.graphics.PorterDuffColorFilter(android.graphics.Color.BLACK, PorterDuff.Mode.SRC_IN)
        }
    }
    private val matrix by lazy { Matrix() }
    private val light by lazy {
        Paint().apply {
            shader = LinearGradient(-1f, 0f, 1f, 0f,
                intArrayOf(0x00000000, 0x38000000, 0x00ffffff, 0x88ffffff.toInt(), 0x18ffffff, 0x22000000, 0x00000000),
                floatArrayOf(0f, .2f, .38f, .5f, .62f, .81f, 1f), Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
    }

    fun draw(canvas: Canvas, bitmap: Bitmap, w: Float, h: Float, direction: Offset, amount: Float) {
        project(w, h, direction, amount)
        val rotation = Math.toDegrees(kotlin.math.atan2(direction.y, direction.x).toDouble()).toFloat()
        matrix.setScale(bandWidth, 1f)
        matrix.postRotate(rotation)
        matrix.postTranslate(direction.x * bandCenter, direction.y * bandCenter)
        light.shader?.setLocalMatrix(matrix)
        light.alpha = (255f * (amount * 4f).coerceIn(0f, 1f) * (1f - .55f * amount)).toInt()
        // Restrict the reflection to the alpha of this sticker, including die-cut edges.
        // Reuse the same alpha mask and geometry, without a second decode or a live blur.
        shadow.alpha = (48f * amount).toInt()
        val saved = canvas.save()
        canvas.translate(0f, min(w, h) * .075f * amount)
        canvas.drawBitmapMesh(bitmap, DIVISIONS, DIVISIONS, vertices, 0, null, 0, shadow)
        canvas.restoreToCount(saved)
        val pad = (w + h) * .12f
        val layer = canvas.saveLayer(-pad, -pad, w + pad, h + pad, null)
        canvas.drawBitmapMesh(bitmap, DIVISIONS, DIVISIONS, vertices, 0, null, 0, ink)
        canvas.drawRect(-pad, -pad, w + pad, h + pad, light)
        canvas.restoreToCount(layer)
    }
}
