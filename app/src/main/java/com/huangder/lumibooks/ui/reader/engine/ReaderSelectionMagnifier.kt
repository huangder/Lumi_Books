package com.huangder.lumibooks.ui.reader.engine

import android.os.Build
import com.huangder.lumibooks.ui.reader.readerActivity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.Magnifier
import androidx.annotation.RequiresApi

/** Selection geometry and rendering are independently testable. */
internal interface ReaderMagnifierSink {
    val windowHeightPx: Int

    fun show(sourceX: Float, sourceY: Float, windowCenterX: Float, windowCenterY: Float)

    fun update()

    fun dismiss()
}

// Line bottom includes paragraph and inter-line spacing. Use the typeface's baseline instead.
internal fun lensTextCenter(layout: android.text.Layout, line: Int): Float {
    val paint = layout.paint
    return (layout.getLineBaseline(line) + (paint.ascent() + paint.descent()) * .5f)
        .coerceIn(layout.getLineTop(line).toFloat(), layout.getLineBottom(line).toFloat())
}

/** Tracks the source window while a selection gesture owns the lens. */
internal class ReaderSelectionMagnifier(
    private val host: View,
    private val sinkFactory: (View) -> ReaderMagnifierSink? = { view -> createPlatformSink(view) }
) {
    private var sink: ReaderMagnifierSink? = null
    private var drawListener: ViewTreeObserver.OnDrawListener? = null
    private val updateRunnable = Runnable { refreshContent() }
    // Position of the magnified view when the floating window was last placed.
    private val shownHostLocation = IntArray(2)
    private val currentHostLocation = IntArray(2)
    private var shownHostLocationValid = false

    /** Test-only override. When set, it takes precedence over [sinkFactory]. */
    internal var sinkOverride: ReaderMagnifierSink? = null

    var isShowing: Boolean = false
        private set

    /**
     * Shows (or repositions) the system magnifier.
     *
     * [anchorX]/[anchorY] are host-view coordinates of the point that should appear in
     * the center of the magnified content. [lineHeightPx] is used to keep the floating
     * window above the anchored text line, matching the framework behavior.
     */
    fun showAt(anchorX: Float, anchorY: Float, lineHeightPx: Float) {
        val ready = sinkOverride != null || host.isAttachedToWindow
        if (!ready || host.width <= 0 || host.height <= 0) return
        if (!anchorX.isFinite() || !anchorY.isFinite()) return
        val activeSink = ensureSink() ?: return
        val density = host.resources.displayMetrics.density
        val windowCenterX = anchorX
        val windowCenterY = readerMagnifierWindowCenterY(
            anchorY = anchorY,
            windowHeightPx = activeSink.windowHeightPx,
            lineHeightPx = lineHeightPx,
            density = density
        )
        val shown = runCatching {
            activeSink.show(anchorX, anchorY, windowCenterX, windowCenterY)
        }.isSuccess
        if (isShowing != shown) host.invalidate()
        isShowing = shown
        if (shown) {
            rememberHostLocation()
            attachDrawListener()
        }
    }

    /** Refreshes the copied content, e.g. after the selection highlight itself changed. */
    fun update() {
        if (isShowing) runCatching { activeSink()?.update() }
    }

    fun dismiss() {
        detachDrawListener()
        host.removeCallbacks(updateRunnable)
        runCatching { activeSink()?.dismiss() }
        if (isShowing) host.invalidate()
        isShowing = false
        shownHostLocationValid = false
    }

    private fun refreshContent() {
        if (!isShowing || !host.isAttachedToWindow) return
        if (hostMovedSinceShown()) {
            // The floating window sits at the screen position captured on show(); once
            // the page itself moves (page-turn animation, continuous scroll, jump) the
            // copied content would be left hanging over the old spot with no touch left
            // to close it, so the magnifier is closed here instead.
            dismiss()
            return
        }
        runCatching { activeSink()?.update() }
    }

    private fun rememberHostLocation() {
        host.getLocationOnScreen(shownHostLocation)
        shownHostLocationValid = true
    }

    private fun hostMovedSinceShown(): Boolean {
        if (!shownHostLocationValid || !host.isAttachedToWindow) return false
        host.getLocationOnScreen(currentHostLocation)
        return currentHostLocation[0] != shownHostLocation[0] ||
            currentHostLocation[1] != shownHostLocation[1]
    }

    private fun activeSink(): ReaderMagnifierSink? = sinkOverride ?: sink

    private fun ensureSink(): ReaderMagnifierSink? {
        sinkOverride?.let { return it }
        sink?.let { return it }
        val created = runCatching { sinkFactory(host) }.getOrNull() ?: return null
        sink = created
        return created
    }

    private fun attachDrawListener() {
        if (drawListener != null || !host.isAttachedToWindow) return
        val observer = host.viewTreeObserver
        if (!observer.isAlive) return
        val listener = ViewTreeObserver.OnDrawListener {
            if (!isShowing) return@OnDrawListener
            // update() copies the window surface, so it must run after this frame's
            // selection highlight and handles have been committed to the surface.
            host.removeCallbacks(updateRunnable)
            host.post(updateRunnable)
        }
        drawListener = listener
        observer.addOnDrawListener(listener)
    }

    private fun detachDrawListener() {
        val listener = drawListener ?: return
        drawListener = null
        val observer = host.viewTreeObserver
        if (observer.isAlive) observer.removeOnDrawListener(listener)
    }
}

/** Vertical window center that keeps the floating magnifier above the anchored line. */
internal fun readerMagnifierWindowCenterY(
    anchorY: Float,
    windowHeightPx: Int,
    lineHeightPx: Float,
    density: Float
): Float = anchorY -
    (windowHeightPx / 2f + lineHeightPx.coerceAtLeast(0f) / 2f + 8f * density)

/**
 * 系统放大镜默认圆角只有 2dp（框架 default_magnifier_corner_radius，窗口 100×48dp），
 * 在阅读页里显得偏方。这里取接近胶囊的 22dp —— 与选区菜单胶囊（RoundedCornerShape(22.dp)）
 * 保持同一圆润度；要更圆或更方，只改这一个常量即可。
 */
private const val READER_MAGNIFIER_CORNER_RADIUS_DP = 22f

private fun createPlatformSink(view: View): ReaderMagnifierSink? =
    view.context.readerActivity()?.window?.takeIf { it.decorView === view.rootView }?.let { window ->
        GlassSelectionLens(view, window) { fallbackSink(view) }
    } ?: fallbackSink(view)

private fun fallbackSink(view: View): ReaderMagnifierSink? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching { PlatformReaderMagnifierSink(view) }.getOrNull()
    } else null

/**
 * Public-API wrapper around the system magnifier. Size, zoom, elevation and overlay keep
 * the framework defaults; only the corner radius is enlarged (see
 * [READER_MAGNIFIER_CORNER_RADIUS_DP]), because the platform default (2dp on a 100x48dp
 * window) reads as a square next to the reader's capsule-styled menus.
 */
@RequiresApi(Build.VERSION_CODES.Q)
private class PlatformReaderMagnifierSink(view: View) : ReaderMagnifierSink {
    private val magnifier: Magnifier = Magnifier.Builder(view)
        .setCornerRadius(
            READER_MAGNIFIER_CORNER_RADIUS_DP * view.resources.displayMetrics.density
        )
        .build()

    override val windowHeightPx: Int
        get() = magnifier.height

    override fun show(
        sourceX: Float,
        sourceY: Float,
        windowCenterX: Float,
        windowCenterY: Float
    ) {
        magnifier.show(sourceX, sourceY, windowCenterX, windowCenterY)
    }

    override fun update() = magnifier.update()

    override fun dismiss() = magnifier.dismiss()
}
