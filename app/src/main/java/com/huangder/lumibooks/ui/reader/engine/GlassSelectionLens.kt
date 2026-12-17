package com.huangder.lumibooks.ui.reader.engine

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.view.*
import android.view.animation.PathInterpolator
import android.widget.PopupWindow
import com.huangder.lumibooks.ui.animation.VisualMotion
import kotlin.math.*

/** Lens distortion is confined to the rim; the central text remains rectilinear. */
internal fun lensMesh(width: Float, height: Float, columns: Int, rows: Int): FloatArray {
    val mesh = FloatArray((columns + 1) * (rows + 1) * 2)
    val radius = height / 2
    val flat = width / 2 - radius
    var at = 0
    for (row in 0..rows) for (col in 0..columns) {
        val x = width * col / columns - width / 2
        val y = height * row / rows - radius
        val dx = x - x.coerceIn(-flat, flat)
        val r = (hypot(dx, y) / radius).coerceIn(0f, 1f)
        // drawBitmapMesh takes destination vertices. Extend them beyond the clip:
        // pinning the last row to the rim bends straight strokes back inwards.
        val band = ((r - .755f) / .18f).coerceIn(0f, 1f)
        val bend = .21f * band * band
        mesh[at++] = width / 2 + x + dx * bend
        mesh[at++] = radius + y + y * bend
    }
    return mesh
}

// Time-based tracking keeps the same response at 60, 90 and 120 Hz.
internal fun lensFollow(current: Float, target: Float, elapsedMs: Float): Float {
    val distance = target - current
    if (abs(distance) < .5f) return target
    return current + distance * (1f - exp(-elapsedMs.coerceIn(0f, 32f) / 34f))
}

/** A separate, non-touchable window keeps the lens out of its own PixelCopy source. */
internal class GlassSelectionLens(
    private val host: View,
    private val window: Window,
    fallbackFactory: () -> ReaderMagnifierSink?
) : ReaderMagnifierSink, View.OnAttachStateChangeListener {
    private val density = host.resources.displayMetrics.density
    private val w = (134 * density).roundToInt()
    private val h = (82 * density).roundToInt()
    override val windowHeightPx get() = h
    private val pad = (9 * density).roundToInt()
    private val sourceWidth = (w / 1.14f).roundToInt()
    private val sourceHeight = (h / 1.14f).roundToInt()
    private val columns = 64
    private val rows = 44
    private val mesh = lensMesh(w.toFloat(), h.toFloat(), columns, rows)
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(1.07f, 1.07f, 1.07f, 1f) })
    }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f * density
        shader = LinearGradient(0f, 0f, w * .22f, h.toFloat(),
            intArrayOf(0xF5FFFFFF.toInt(), 0x55FFFFFF, 0x115C82A8, 0xADFFFFFF.toInt()),
            floatArrayOf(0f, .23f, .69f, 1f), Shader.TileMode.CLAMP)
    }
    private val clip = Path()
    private var windowX = Float.NaN
    private var targetLeft = 0f
    private var stretchX = 0f
    private var stretchY = 0f
    private val handler = Handler(Looper.getMainLooper())
    private val position = IntArray(2)
    private val fallback by lazy(fallbackFactory)
    private var failed = false
    private var visible = false
    private var generation = 0
    private var pending = false
    private var dirty = false
    private var front: Bitmap? = null
    private var spare: Bitmap? = null
    private var x = 0f
    private var y = 0f
    private var cx = 0f
    private var cy = 0f
    private var left = 0
    private var top = 0
    private var sampleY = Float.NaN
    private var windowY = Float.NaN
    private var targetY = 0f
    private var targetTop = 0f
    private var frameTime = 0L
    private var scheduled = false
    private val follow = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            scheduled = false
            if (!visible || !host.isAttachedToWindow) return
            val dt = (frameTimeNanos - frameTime).coerceAtLeast(0L) / 1_000_000f
            frameTime = frameTimeNanos
            val dx = ((targetLeft - windowX) / density).coerceIn(-32f, 32f)
            val dy = ((targetTop - windowY) / density).coerceIn(-32f, 32f)
            val horizontal = (abs(dx) - .6f * abs(dy)) / 32f
            val vertical = (abs(dy) - .6f * abs(dx)) / 32f
            val response = 1f - exp(-dt.coerceAtMost(32f) / 42f)
            stretchX += (horizontal * 3f - stretchX) * response
            stretchY += (vertical * 3f - stretchY) * response
            if (abs(stretchX) < .03f && dx == 0f && dy == 0f) stretchX = 0f
            if (abs(stretchY) < .03f && dx == 0f && dy == 0f) stretchY = 0f
            windowX = lensFollow(windowX, targetLeft, dt)
            sampleY = lensFollow(sampleY, targetY, dt)
            windowY = lensFollow(windowY, targetTop, dt)
            lens.invalidate()
            update(trackingFrame = true)
        }
    }
    private var lastSourceLeft = Int.MIN_VALUE
    private var lastSourceTop = Int.MIN_VALUE
    private var lastLeft = Int.MIN_VALUE
    private var lastTop = Int.MIN_VALUE
    private var lift = 0f
    private var amount = 0f
    private var animator: ValueAnimator? = null
    private val lens = object : View(host.context) {
        init {
            if (android.os.Build.VERSION.SDK_INT >= 29) isForceDarkAllowed = false
        }
        override fun onDraw(canvas: Canvas) {
            val image = front ?: return
            canvas.save()
            canvas.translate(pad.toFloat(), pad.toFloat())
            // Deform the aperture only. The sampled glyphs keep their aspect ratio.
            val ex = stretchX * density
            val ey = stretchY * density
            val radius = h / 2f + ey
            clip.rewind()
            clip.addRoundRect(-ex, -ey, w + ex, h + ey, radius, radius, Path.Direction.CW)
            canvas.clipPath(clip)
            canvas.drawBitmapMesh(image, columns, rows, mesh, 0, null, 0, imagePaint)
            canvas.drawPath(clip, rim)
            canvas.restore()
        }
    }
    private val popup = PopupWindow(lens, w + pad * 2, h + pad * 2, false).apply {
        isTouchable = false
        animationStyle = 0
        isClippingEnabled = false
    }

    override fun show(sourceX: Float, sourceY: Float, windowCenterX: Float, windowCenterY: Float) {
        x = sourceX
        y = sourceY
        cx = windowCenterX
        cy = windowCenterY
        if (failed) {
            fallback?.show(x, y, cx, cy)
            return
        }
        if (!visible) {
            visible = true
            generation++
            host.removeOnAttachStateChangeListener(this)
            host.addOnAttachStateChangeListener(this)
            if (popup.isShowing) animate(true)
        }
        // Let the host draw the caret before taking the first sample.
        if (!popup.isShowing && sampleY.isNaN()) {
            host.invalidate()
            return
        }
        update()
    }

    override fun update() = update(trackingFrame = false)

    private fun update(trackingFrame: Boolean) {
        if (failed) { fallback?.update(); return }
        if (!visible || !host.isAttachedToWindow) return
        host.getLocationInWindow(position)
        val root = window.decorView
        val sx = position[0] + x
        targetY = position[1] + y
        targetLeft = (position[0] + cx - w/2f).coerceIn(0f, (root.width - w).coerceAtLeast(0).toFloat()) - pad
        val above = position[1] + cy - h / 2f
        val ideal = if (above < pad) targetY + (y - cy) - h / 2f else above
        targetTop = ideal.coerceIn(0f, (root.height - h).coerceAtLeast(0).toFloat()) - pad
        if (sampleY.isNaN() || !VisualMotion.readerMotionEnabled || !ValueAnimator.areAnimatorsEnabled()) {
            sampleY = targetY
            windowX = targetLeft
            windowY = targetTop
            stretchX = 0f
            stretchY = 0f
        }
        if (!scheduled && (sampleY != targetY || windowY != targetTop || windowX != targetLeft ||
                stretchX != 0f || stretchY != 0f)) {
            scheduled = true
            if (frameTime == 0L) frameTime = System.nanoTime()
            Choreographer.getInstance().postFrameCallback(follow)
        } else if (!scheduled) frameTime = 0L
        val sy = sampleY
        left = windowX.roundToInt()
        top = windowY.roundToInt()
        lift = (sy - windowY - pad - h / 2f) * .74f
        if (popup.isShowing) moveWindow()
        val l = (sx - sourceWidth/2).roundToInt().coerceIn(0, (root.width - sourceWidth).coerceAtLeast(0))
        val t = (sy - sourceHeight/2).roundToInt().coerceIn(0, (root.height - sourceHeight).coerceAtLeast(0))
        if (trackingFrame && l == lastSourceLeft && t == lastSourceTop) return
        if (pending) { dirty = true; return }
        lastSourceLeft = l
        lastSourceTop = t
        val buffer = spare ?: Bitmap.createBitmap(sourceWidth, sourceHeight, Bitmap.Config.ARGB_8888)
        spare = null
        val requestGeneration = generation
        pending = true
        dirty = false
        try {
            PixelCopy.request(window, Rect(l, t, l + sourceWidth, t + sourceHeight), buffer, { result ->
                pending = false
                if (!visible || !host.isAttachedToWindow) return@request
                if (requestGeneration != generation) {
                    spare = buffer
                    update()
                    return@request
                }
                if (result != PixelCopy.SUCCESS) { useFallback(); return@request }
                spare = front
                front = buffer
                if (!popup.isShowing) {
                    try {
                        applyFrame(0f)
                        popup.showAtLocation(host, Gravity.TOP or Gravity.LEFT, left, top + lift.roundToInt())
                        animate(true)
                    } catch (_: WindowManager.BadTokenException) { close(); return@request }
                }
                lens.invalidate()
                if (dirty) update()
            }, handler)
        } catch (_: IllegalArgumentException) {
            pending = false
            useFallback()
        }
    }

    private fun useFallback() {
        failed = true
        close()
        runCatching { fallback?.show(x, y, cx, cy) }
    }

    private fun applyFrame(value: Float) {
        amount = value
        val t = value.coerceIn(0f, 1f)
        lens.alpha = (t * 1.5f).coerceAtMost(1f)
        lens.scaleX = .46f + .54f * value
        lens.scaleY = .64f + .36f * value + .13f * sin(t * PI.toFloat())
        if (popup.isShowing) moveWindow()
    }

    private fun moveWindow() {
        val frameTop = top + (lift * (1f - amount)).roundToInt()
        if (left == lastLeft && frameTop == lastTop) return
        lastLeft = left
        lastTop = frameTop
        popup.update(left, frameTop, -1, -1)
    }

    private fun animate(open: Boolean) {
        animator?.removeAllListeners()
        animator?.cancel()
        val target = if (open) 1f else 0f
        if (!VisualMotion.readerMotionEnabled || !ValueAnimator.areAnimatorsEnabled()) {
            applyFrame(target)
            if (!open) close()
            return
        }
        animator = ValueAnimator.ofFloat(amount, target).apply {
            duration = VisualMotion.durationMillis(if (open) 380L else 225L)
            interpolator = if (open) PathInterpolator(.24f, .46f, .27f, 1.20f)
                else PathInterpolator(.34f, .02f, .64f, .85f)
            addUpdateListener { applyFrame(it.animatedValue as Float) }
            if (!open) addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { if (!visible) close() }
            })
            start()
        }
    }

    override fun dismiss() {
        if (failed) { fallback?.dismiss(); return }
        if (!visible) return
        visible = false
        stopTracking()
        if (popup.isShowing && host.isAttachedToWindow) animate(false) else close()
    }

    private fun stopTracking() {
        if (scheduled) Choreographer.getInstance().removeFrameCallback(follow)
        scheduled = false
        frameTime = 0L
        sampleY = Float.NaN
    }

    private fun close() {
        visible = false
        stopTracking()
        host.removeOnAttachStateChangeListener(this)
        lastLeft = Int.MIN_VALUE
        popup.dismiss()
        front = null
        spare = null
    }

    override fun onViewAttachedToWindow(v: View) = Unit
    override fun onViewDetachedFromWindow(v: View) {
        animator?.removeAllListeners()
        animator?.cancel()
        close()
    }
}
