package com.huangder.lumibooks.ui.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageView
import com.huangder.lumibooks.BuildConfig
import com.huangder.lumibooks.util.ReaderBackgroundBlurTransformation
import com.huangder.lumibooks.ui.reader.engine.CurlFrameSource
import com.huangder.lumibooks.ui.reader.engine.CurlPageAnim
import com.huangder.lumibooks.ui.reader.engine.CurlTurnInput
import com.huangder.lumibooks.ui.reader.engine.DeferredCurlSwipe
import com.huangder.lumibooks.ui.reader.engine.BookmarkPullGestureTracker
import com.huangder.lumibooks.ui.reader.engine.PageAnimationController
import com.huangder.lumibooks.ui.reader.engine.QueuedCurlTurn
import com.huangder.lumibooks.ui.reader.engine.PageAnimationSurface
import com.huangder.lumibooks.ui.reader.engine.PageBitmapSource
import com.huangder.lumibooks.ui.reader.engine.RenderResourceLease
import com.huangder.lumibooks.ui.reader.engine.RenderResourcePool
import com.huangder.lumibooks.ui.reader.engine.ReaderCurlTurnSequencer
import com.huangder.lumibooks.ui.reader.engine.SlidePageAnim
import com.huangder.lumibooks.ui.reader.engine.WavePageAnim
import com.huangder.lumibooks.ui.reader.engine.ScrollPageAnim
import com.huangder.lumibooks.ui.reader.engine.horizontalPageFrame
import com.huangder.lumibooks.ui.reader.engine.verticalPageFrame
import com.huangder.lumibooks.ui.reader.engine.isCurlSwipeIntent
import com.huangder.lumibooks.ui.reader.engine.isSystemBackGestureStart
import com.huangder.lumibooks.ui.reader.engine.isSystemBackGestureSwipe
import com.huangder.lumibooks.domain.model.ReaderPageAnimationSettings
import com.huangder.lumibooks.util.performance.EpubGestureTrace
import com.huangder.lumibooks.util.performance.EpubTurnTrace
import com.huangder.lumibooks.util.performance.ReaderOpenPerformance
import com.huangder.lumibooks.util.performance.ReaderPageTurnPerformance
import coil.load
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private const val BUSY_CURL_TAP_MOVE_LIMIT_PX = 12f
private const val EPUB_CROSS_CHAPTER_COMMIT_FALLBACK_MS = 450L

internal data class EpubPageTarget(
    val chapterIndex: Int,
    val pageIndex: Int
)

/** Compact `chapter/page` label for EpubTurnTrace lines. */
internal fun EpubPageTarget?.traceLabel(): String =
    if (this == null) "-" else "$chapterIndex/${if (pageIndex == Int.MAX_VALUE) "end" else pageIndex}"

internal fun slideLookaheadTarget(
    current: EpubPageTarget,
    currentPageCount: Int,
    direction: Int
): EpubPageTarget? {
    if (direction == 0 || currentPageCount <= 0) return null
    val lookaheadPage = current.pageIndex.toLong() + direction.toLong() * 2L
    return lookaheadPage.takeIf { it in 0 until currentPageCount.toLong() }
        ?.let { EpubPageTarget(current.chapterIndex, it.toInt()) }
}

internal fun slideLookaheadFromDestination(
    destination: EpubPageTarget,
    destinationPageCount: Int,
    direction: Int
): EpubPageTarget? {
    if (direction == 0 || destinationPageCount <= 0) return null
    val lookaheadPage = destination.pageIndex.toLong() + direction.toLong()
    return lookaheadPage.takeIf { it in 0 until destinationPageCount.toLong() }
        ?.let { EpubPageTarget(destination.chapterIndex, it.toInt()) }
}

internal fun resolvedPreloadSlot(
    role: EpubPageTurnHost.WebViewRole?,
    callbackGeneration: Int,
    currentGeneration: Int?
): EpubPageTurnHost.PreloadSlot? {
    if (currentGeneration != callbackGeneration) return null
    return when (role) {
        EpubPageTurnHost.WebViewRole.PREVIOUS -> EpubPageTurnHost.PreloadSlot.PREVIOUS
        EpubPageTurnHost.WebViewRole.NEXT -> EpubPageTurnHost.PreloadSlot.NEXT
        EpubPageTurnHost.WebViewRole.WARM -> EpubPageTurnHost.PreloadSlot.WARM
        EpubPageTurnHost.WebViewRole.ACTIVE, null -> null
    }
}

internal fun requiresEpubPreloadBitmap(transition: String): Boolean =
    transition == "curl" || transition == "wave"

internal fun isLiveEpubPageTransition(transition: String): Boolean =
    transition == "slide" || transition == "scroll"

internal fun epubPageDirectionForHorizontalDelta(
    deltaX: Float,
    reverseAxis: Boolean,
    threshold: Float = 0f
): PageAnimationController.Direction {
    val physicalNext = when {
        deltaX < -threshold -> true
        deltaX > threshold -> false
        else -> return PageAnimationController.Direction.NONE
    }
    val logicalNext = if (reverseAxis) !physicalNext else physicalNext
    return if (logicalNext) {
        PageAnimationController.Direction.NEXT
    } else {
        PageAnimationController.Direction.PREV
    }
}

internal fun deferEpubPageNotification(animationActive: Boolean, waitingForTarget: Boolean): Boolean =
    animationActive && !waitingForTarget

internal fun supportsEpubPageRolePromotion(transition: String): Boolean =
    isLiveEpubPageTransition(transition) || transition == "curl" || transition == "wave"

internal fun isCrossChapterPageTurn(
    current: EpubPageTarget,
    target: EpubPageTarget
): Boolean = current.chapterIndex != target.chapterIndex

internal fun hasPotentialEpubPageTurn(
    current: EpubPageTarget,
    currentPageCount: Int,
    chapterCount: Int,
    direction: Int
): Boolean = when {
    current.chapterIndex !in 0 until chapterCount -> false
    direction > 0 -> current.pageIndex + 1 < currentPageCount ||
        current.chapterIndex + 1 < chapterCount
    direction < 0 -> current.pageIndex > 0 || current.chapterIndex > 0
    else -> false
}

internal data class EpubPageHandoff(val target: EpubPageTarget, val pageSerial: Long = -1L) {
    fun accepts(chapterIndex: Int, pageIndex: Int, notificationSerial: Long): Boolean =
        chapterIndex == target.chapterIndex && notificationSerial >= pageSerial &&
            (pageIndex == target.pageIndex || pageSerial >= 0L && notificationSerial > pageSerial)
}

internal fun isCapturedBusyCurlCenterTap(
    gestureClaimed: Boolean,
    direction: PageAnimationController.Direction,
    elapsedMs: Long,
    deltaX: Float,
    deltaY: Float
): Boolean = !gestureClaimed &&
    direction == PageAnimationController.Direction.NONE &&
    elapsedMs < 300L &&
    abs(deltaX) <= BUSY_CURL_TAP_MOVE_LIMIT_PX &&
    abs(deltaY) < 50f

internal fun shouldCaptureNativeMediaCenterTap(
    mediaOnlyNativePaging: Boolean,
    direction: PageAnimationController.Direction,
    elapsedMs: Long,
    deltaX: Float,
    deltaY: Float
): Boolean = mediaOnlyNativePaging && isCapturedBusyCurlCenterTap(
    gestureClaimed = false,
    direction = direction,
    elapsedMs = elapsedMs,
    deltaX = deltaX,
    deltaY = deltaY
)

private class EpubSnapshotPageView(
    context: Context,
    private val leases: RenderResourcePool<Bitmap>
) : View(context), PageBitmapSource, CurlFrameSource {
    private val bitmapPaint = Paint(Paint.DITHER_FLAG).apply {
        isAntiAlias = false
        isFilterBitmap = false
    }
    private val bitmapSourceRect = Rect()
    private val bitmapDestinationRect = Rect()
    private var bitmapLease: RenderResourceLease<Bitmap>? = null
    override val pageBitmap: Bitmap?
        get() = bitmapLease?.resource

    fun setSnapshotBitmap(bitmap: Bitmap?) {
        if (pageBitmap === bitmap) return
        bitmapLease?.close()
        bitmapLease = leases.acquire(bitmap)
        invalidate()
    }

    override fun acquireCurlFrame(): RenderResourceLease<Bitmap>? = leases.acquire(pageBitmap)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        pageBitmap?.takeUnless { it.isRecycled }?.let { bitmap ->
            bitmapSourceRect.set(0, 0, bitmap.width, bitmap.height)
            bitmapDestinationRect.set(0, 0, width, height)
            canvas.drawBitmap(bitmap, bitmapSourceRect, bitmapDestinationRect, bitmapPaint)
        }
    }
}

/**
 * Native page-turn surface for BOOK_LAYOUT EPUBs.
 *
 * The three WebViews remain independent layout sources. Slide turns move the
 * prepared WebViews directly so publisher CSS and text rendering stay exact;
 * curl turns consume leased snapshots. Adjacent WebViews finish a visual-state
 * callback and a real draw behind an opaque mask before becoming turn targets.
 */
internal class EpubPageTurnHost(
    context: Context,
    initialPageBackgroundColor: Int = Color.WHITE,
    private val afterDetachedFrame: (View, () -> Unit) -> Unit = ::afterEpubDetachedFrame
) : FrameLayout(context) {
    companion object {
        private const val BUSY_TAP_MOVE_LIMIT_PX = 12f
        private const val BUSY_CURL_COMMIT_FRACTION = 0.14f
        private const val BUSY_CURL_FLING_DP_PER_SECOND = 450f
        private const val PERFORMANCE_LOG_TAG = "EpubPageTurnHost"
        /** Cold chapters can legitimately take seconds; recovery is not a turn deadline. */
        private const val CURL_TURN_FALLBACK_DELAY_MS = EPUB_NAVIGATION_TIMEOUT_MS
        /** Same-direction swipes kept while the target page loads. */
        private const val MAX_QUEUED_SLIDE_TURNS = 8
        /** Queued turns older than this since the last input are dropped, not played late. */
        private const val QUEUED_SLIDE_TURN_EXPIRY_MS = 4_000L
    }

    enum class PreloadSlot { PREVIOUS, NEXT, WARM }
    enum class WebViewRole { PREVIOUS, ACTIVE, NEXT, WARM }

    private var previousRoleView: EpubContentWebView? = null
    private var activeRoleView = ReaderOpenPerformance.trace("reader_epub_active_webview_create") {
        EpubContentWebView(context)
    }
    private var nextRoleView: EpubContentWebView? = null

    val previousWebView: EpubContentWebView get() = checkNotNull(ensurePreloadView(PreloadSlot.PREVIOUS))
    val activeWebView: EpubContentWebView get() = activeRoleView
    val nextWebView: EpubContentWebView get() = checkNotNull(ensurePreloadView(PreloadSlot.NEXT))

    fun allWebViews(): List<EpubContentWebView> =
        listOfNotNull(previousRoleView, activeRoleView, nextRoleView, warmWebView)

    fun roleOf(view: EpubContentWebView): WebViewRole? = when (view) {
        previousRoleView -> WebViewRole.PREVIOUS
        activeWebView -> WebViewRole.ACTIVE
        nextRoleView -> WebViewRole.NEXT
        warmWebView -> WebViewRole.WARM
        else -> null
    }

    fun preloadSlotOf(view: EpubContentWebView): PreloadSlot? = when (roleOf(view)) {
        WebViewRole.PREVIOUS -> PreloadSlot.PREVIOUS
        WebViewRole.NEXT -> PreloadSlot.NEXT
        WebViewRole.WARM -> PreloadSlot.WARM
        WebViewRole.ACTIVE, null -> null
    }
    var warmWebView: EpubContentWebView? = null
        private set
    private var warmTarget: EpubPageTarget? = null
    private var warmGeneration = 0
    private var warmReady = false
    private var warmPageCount = 1
    private var warmBitmap: Bitmap? = null
    private data class DeferredWarmSnapshot(
        val page: EpubTurnPage<EpubContentWebView>,
        val pageIndex: Int,
        val pageCount: Int
    )

    private var deferredWarmSnapshot: DeferredWarmSnapshot? = null
    private var warmSnapshotPosted = false
    var onPreloadViewCreated: ((EpubContentWebView) -> Unit)? = null
    var onWarmViewReleased: ((EpubContentWebView) -> Unit)? = null
    private var warmSuppressedUntil = 0L
    private var warmReleasePending = false
    private val memoryCallbacks = object : android.content.ComponentCallbacks2 {
        override fun onConfigurationChanged(config: android.content.res.Configuration) = Unit
        override fun onLowMemory() = trimWarmPage()
        override fun onTrimMemory(level: Int) {
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) trimWarmPage()
        }
    }

    private fun trimWarmPage() {
        post {
            warmSuppressedUntil = SystemClock.uptimeMillis() + 30_000L
            discardWarmPage()
            releaseHardwareCapture()
        }
    }

    /** Retain measured documents, but speculative bitmaps never belong to a hidden direction. */
    fun trimOrientationPreloads() {
        if (released) return
        discardWarmPage()
        releaseHardwareCapture()
        recyclePageBitmaps()
    }

    fun preloadView(slot: PreloadSlot): EpubContentWebView? = when (slot) {
        PreloadSlot.PREVIOUS -> previousRoleView
        PreloadSlot.NEXT -> nextRoleView
        PreloadSlot.WARM -> warmWebView
    }

    fun ensurePreloadView(slot: PreloadSlot): EpubContentWebView? {
        preloadView(slot)?.let { return it }
        if (released || slot == PreloadSlot.WARM) return null
        val view = ReaderOpenPerformance.trace("reader_epub_adjacent_webview_create") {
            EpubContentWebView(context)
        }
        if (slot == PreloadSlot.PREVIOUS) previousRoleView = view else nextRoleView = view
        view.setBackgroundColor(if (backgroundImagePath != null) Color.TRANSPARENT else pageBackgroundColor)
        placeAdjacentWebViewAtIdle(view, slot)
        addView(view, indexOfChild(preloadMask), webViewParams())
        updateLiveSlideViews()
        onPreloadViewCreated?.invoke(view)
        return view
    }

    /**
     * Curl can prepare the independent warm view while the two frozen sheets move.
     * Rasterizing its snapshot still waits until the gesture or transition settles.
     */
    fun canPrepareWarmPage(ahead: PreloadSlot? = null, allowUnreadyAhead: Boolean = false): Boolean =
        !released && !awaitingRepagination &&
        (!(pagingGesture || controller.isDragging) || allowUnreadyAhead && transition == "curl") &&
        waitingForTarget == null && chapterFade == null &&
        when (ahead) {
            PreloadSlot.PREVIOUS, PreloadSlot.NEXT ->
                preloadTarget(ahead)?.let { allowUnreadyAhead || hasPreparedPage(ahead, it) } == true
            else -> (previousTarget == null || previousReady) && (nextTarget == null || nextReady)
        }

    fun canPrepareAdjacentPage(): Boolean = !released && !awaitingRepagination && !overlayActive &&
        !pagingGesture && !controller.isRunning && !controller.isDragging &&
        waitingForTarget == null && chapterFade == null

    fun pageBeyond(
        slot: PreloadSlot,
        chapterCount: Int,
        useCurrentLayout: Boolean = false,
        reportedPageCount: Int? = null
    ): EpubPageTarget? {
        if (slot == PreloadSlot.WARM) return null
        val target = preloadTarget(slot) ?: return null
        val count = if (hasPreparedPage(slot, target)) {
            if (slot == PreloadSlot.NEXT) nextPageCount else previousPageCount
        } else if (reportedPageCount != null) {
            reportedPageCount
        } else {
            val step = if (slot == PreloadSlot.NEXT) 1 else -1
            if (!useCurrentLayout || target.chapterIndex != currentTarget.chapterIndex ||
                target.pageIndex != currentTarget.pageIndex + step || target.pageIndex !in 0 until currentPageCount
            ) return null
            currentPageCount
        }
        val page = if (target.pageIndex == Int.MAX_VALUE) count - 1 else target.pageIndex
        if (page !in 0 until count) return null
        return if (slot == PreloadSlot.NEXT) {
            when {
                page + 1 < count -> target.copy(pageIndex = page + 1)
                target.chapterIndex + 1 < chapterCount -> EpubPageTarget(target.chapterIndex + 1, 0)
                else -> null
            }
        } else {
            when {
                page > 0 -> target.copy(pageIndex = page - 1)
                target.chapterIndex > 0 -> EpubPageTarget(target.chapterIndex - 1, Int.MAX_VALUE)
                else -> null
            }
        }
    }

    fun ensureWarmPage(): Boolean {
        if (released || warmReleasePending || SystemClock.uptimeMillis() < warmSuppressedUntil) return false
        if (warmWebView != null) return true
        val view = EpubContentWebView(context).apply {
            setBackgroundColor(if (backgroundImagePath != null) Color.TRANSPARENT else pageBackgroundColor)
        }
        EpubTurnTrace.log("warm_create", "wv" to view.traceId)
        warmWebView = view
        addView(view, 1, webViewParams())
        onPreloadViewCreated?.invoke(view)
        return true
    }

    fun discardWarmPage() {
        val view = warmWebView ?: return
        EpubTurnTrace.log("warm_discard", "wv" to view.traceId, "target" to warmTarget.traceLabel(),
            "ready" to if (warmReady) 1 else 0)
        traceLoadingAt.remove(view)
        warmWebView = null
        warmTarget = null
        warmReady = false
        if (deferredWarmSnapshot?.page?.view === view) deferredWarmSnapshot = null
        preparedPages.remove(view)
        snapshotStamps.remove(view)
        pendingAppearanceSnapshots.remove(view)
        bitmapLeases.retire(warmBitmap)
        warmBitmap = null
        onWarmViewReleased?.invoke(view)
        view.beginRelease()
        removeView(view)
        warmReleasePending = true
        afterDetachedFrame(rootView) { view.destroy(); warmReleasePending = false }
    }

    /** Move a fully fenced document into an adjacent slot without loading it again. */
    fun adoptWarmPage(slot: PreloadSlot, target: EpubPageTarget): Boolean {
        if (slot == PreloadSlot.WARM) return false
        if (!hasPreparedPage(PreloadSlot.WARM, target) && !(warmTarget == target && !warmReady)) return false
        val incoming = warmWebView ?: return false
        val outgoing = preloadView(slot)
        if (outgoing != null && ownsPage(outgoing)) return false
        val outgoingBitmap = if (slot == PreloadSlot.NEXT) nextPreparedBitmap else previousPreparedBitmap
        when (slot) {
            PreloadSlot.PREVIOUS -> {
                previousRoleView = incoming
                previousTarget = warmTarget
                previousGeneration = warmGeneration
                previousPageCount = warmPageCount
                previousReady = warmReady
                previousPreparedBitmap = warmBitmap
            }
            PreloadSlot.NEXT -> {
                nextRoleView = incoming
                nextTarget = warmTarget
                nextGeneration = warmGeneration
                nextPageCount = warmPageCount
                nextReady = warmReady
                nextPreparedBitmap = warmBitmap
            }
            PreloadSlot.WARM -> return false
        }
        EpubTurnTrace.log("warm_adopt", "slot" to slot, "target" to target.traceLabel(),
            "wv" to incoming.traceId, "ready" to if (isPreloadReady(slot)) 1 else 0)
        warmWebView = outgoing
        warmTarget = null
        warmGeneration = 0
        warmPageCount = 1
        warmReady = false
        warmBitmap = null
        bitmapLeases.retire(outgoingBitmap)
        preparedPages.remove(outgoing)
        updateLiveSlideViews()
        resetLivePageViews()
        post(::resumeWaitingGestureIfReady)
        post(::resumeBusyCurlGestureIfReady)
        post(::startQueuedTurnIfReady)
        return true
    }

    /**
     * 预加载遮罩：翻页时临时盖住还没准备好的页面。
     * 它停留在 active WebView 下方且翻页后仍保持可见，所以必须画出与页面相同的底色与背景图，
     * 否则会把下方的阅读背景整块盖住（表现为"翻完页背景只剩纯色"）。
     */
    private val preloadMask = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        isClickable = false
        isFocusable = false
    }
    private val backgroundImageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        isClickable = false
        isFocusable = false
        visibility = View.GONE
    }
    private val bitmapLeases = RenderResourcePool<Bitmap> { bitmap ->
        if (!bitmap.isRecycled) bitmap.recycle()
    }

    private val previousPage = EpubSnapshotPageView(context, bitmapLeases)
    private val currentPage = EpubSnapshotPageView(context, bitmapLeases)
    private val nextPage = EpubSnapshotPageView(context, bitmapLeases)
    private val layoutPreviewPage = EpubSnapshotPageView(context, bitmapLeases)
    private var chapterHandoffFrame: RenderResourceLease<Bitmap>? = null
    private val chapterHandoffBounds = Rect()
    private var mediaOnlyNativePaging = false

    private val snapshotSurface = PageAnimationSurface(
        root = this,
        prevPageView = previousPage,
        curPageView = currentPage,
        nextPageView = nextPage,
        backgroundColorProvider = { pageBackgroundColor },
        reversePageProgressProvider = { frozenReverseAxis ?: reverseAxis },
        snapTranslationsToPixels = true,
        animatePageViewsDirectly = false
    )
    private val emptyPreviousView = View(context)
    private val emptyNextView = View(context)
    private val liveSlideSurface = PageAnimationSurface(
        root = this,
        prevPageView = emptyPreviousView,
        curPageView = activeWebView,
        nextPageView = emptyNextView,
        backgroundColorProvider = { pageBackgroundColor },
        reversePageProgressProvider = { frozenReverseAxis ?: reverseAxis },
        snapTranslationsToPixels = true,
        animatePageViewsDirectly = true
    )
    private var controller: PageAnimationController = SlidePageAnim(liveSlideSurface)
    private var transition = "slide"
    private var transitionDurationMs = ReaderPageAnimationSettings.SLIDE_DEFAULT_MS
    private var nativePagingEnabled = true
    private var nativeTouchPagingEnabled = true
    private var bookmarkPullEnabled = false
    private var footnoteTouchStream = false
    private val bookmarkPullTracker = BookmarkPullGestureTracker()
    private var reverseAxis = false
    // Both animation surfaces use the same axis until the turn has settled.
    private var frozenReverseAxis: Boolean? = null
    private var turnSerial = 0L
    private var turnContext: EpubTurnContext<EpubContentWebView>? = null
    private class ChapterFade(
        val pages: EpubTurnContext<EpubContentWebView>,
        val onComplete: () -> Unit,
        val onInvalidated: () -> Unit,
        val verticalMotion: Boolean,
        val durationMs: Int
    ) {
        var startedAtMs: Long? = null
        var completionPosted = false
    }
    private var chapterFade: ChapterFade? = null
    private var turnFrameCount = 0
    private var turnStartedAtMs = 0L
    private var lastTurnFrameAtMs = 0L
    private var longestTurnFrameGapMs = 0L
    private val preparedPages = mutableMapOf<EpubContentWebView, EpubTurnPage<EpubContentWebView>>()
    private var waitingGestureEvent: MotionEvent? = null
    private var controllerUsesSnapshots = false
    private val usesSnapshots: Boolean
        get() = nativePagingEnabled && requiresEpubPreloadBitmap(transition)

    /** All appearance callbacks must yield to the turn that owns these sheets. */
    fun ownsPage(view: EpubContentWebView): Boolean =
        chapterFade?.pages?.owns(view) == true ||
            (turnContext?.owns(view) == true && (overlayActive || pagingGesture || waitingForTarget != null))
    private var pagingGesture = false
        set(value) {
            field = value
            if (!value) postDeferredWarmSnapshot()
        }
    private var suppressTouchStream = false
    private var waitingGestureDirection = PageAnimationController.Direction.NONE
    private var slideTerminalFramePending = false
    private var slideTerminalHandoffPosted = false
    private var pendingSlideTouchActive = false
    private var capturedSlideTouchStream = false
    private var pendingSlideDownTime = 0L
    private var pendingSlideDownX = 0f
    private var pendingSlideDownY = 0f
    private var pendingSlideEventTime = 0L
    private var pendingSlideEventX = 0f
    private var pendingSlideEventY = 0f
    private var pendingSlideMetaState = 0
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var touchDownTime = 0L
    private var systemBackGestureCandidate = false
    private var systemBackGestureSuppressed = false
    private var systemBackGestureStartX = 0f
    private var systemBackGestureStartY = 0f
    private var overlayActive = false
        set(value) {
            if (field == value) return
            field = value
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                requestedFrameRate = if (value) View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
                    else View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
            }
            if (!value) postDeferredWarmSnapshot()
        }
    private var waitingForTarget: EpubPageTarget? = null
        set(value) {
            field = value
            if (value == null) postDeferredWarmSnapshot()
        }
    private var waitingForPreparedActivePage = false
    private var busyTouchStream = false
    private var busyCurlGestureClaimed = false
    private var busyCurlGestureDirection = PageAnimationController.Direction.NONE
    private var busyCurlLatestEventTime = 0L
    private var busyCurlLatestX = 0f
    private var busyCurlLatestY = 0f
    private var busyCurlLatestMetaState = 0
    private var busyCurlVelocityTracker: VelocityTracker? = null
    private var busySlideTouchStream = false
    private var currentTarget = EpubPageTarget(-1, 0)
    // A turn during reflow has a direction only. The old page number cannot
    // identify its destination after the new page count and position arrive.
    private var awaitingRepagination = false
    private var turnAfterRepagination = 0
    // The active document already contains every page in this chapter. After
    // reflow it can serve a turn while the animation's duplicate sheet catches up.
    private var repaginatedView: EpubContentWebView? = null
    private var repaginatedGeneration = -1L
    private var currentPageCount = 1
    private var pendingSlideVisualDirection = PageAnimationController.Direction.NONE
    private var queuedSlideTurn: EpubQueuedTurn? = null
        set(value) {
            field = value
            if (value == null) extraQueuedSlideSteps = 0
        }
    /** Further same-direction turns behind [queuedSlideTurn]. */
    private var extraQueuedSlideSteps = 0
    /** Last queued input or queued-turn start; the queue expires from here. */
    private var queuedSlideInputAtMs = 0L
    /** 排队翻页开始等目标页的时刻；0 表示没在等。等太久时只补播第一步。 */
    private var slideTargetWaitStartedAtMs = 0L
    private var curlTargetWaitStartedAtMs = 0L
    /** A finger is down: queued turns wait until it lifts, so they never start under a touch. */
    private var touchStreamActive = false
    private var touchStreamDownX = 0f
    private var touchStreamDownY = 0f
    private var touchStreamDownTime = 0L
    private var selectionUiAtTouchDown = false
    private var queuedSlideTurnDirection: PageAnimationController.Direction
        get() = when (queuedSlideTurn?.direction) {
            1 -> PageAnimationController.Direction.NEXT
            -1 -> PageAnimationController.Direction.PREV
            else -> PageAnimationController.Direction.NONE
        }
        set(value) { if (value == PageAnimationController.Direction.NONE) queuedSlideTurn = null }
    private val curlTurnSequencer = ReaderCurlTurnSequencer(boundTapBacklog = true)
    private var curlFallbackToken = 0
    private var curlFallbackTurn: QueuedCurlTurn? = null
    private var requestedCurlTarget: Pair<EpubPageTarget, EpubPageTarget>? = null
    /** 预加载链路最近一次有进展的时间：只要还在动，卷曲翻页就继续等目标页。 */
    private var lastPreloadActivityAtMs = 0L
    // Debug-only EpubTurnTrace state; never read by paging logic.
    private val gestureTrace = EpubGestureTrace(BUSY_TAP_MOVE_LIMIT_PX)
    private var gestureIntentPending = false
    private val traceLoadingAt = mutableMapOf<EpubContentWebView, Long>()
    private var curlPageGeneration = 0L
    private var slideVisualPositionDirty = false
    private var lastSlideVisualDirection = PageAnimationController.Direction.NONE
    private var previousTarget: EpubPageTarget? = null
    private var nextTarget: EpubPageTarget? = null
    private var previousGeneration = 0
    private var nextGeneration = 0
    private var previousReady = false
    private var nextReady = false
    private var previousPageCount = 1
    private var nextPageCount = 1
    private var frozenPreviousTarget: EpubPageTarget? = null
    private var frozenNextTarget: EpubPageTarget? = null
    private var pageBackgroundColor = initialPageBackgroundColor
    val viewportBackgroundColor: Int get() = pageBackgroundColor
    private var backgroundImagePath: String? = null
    private var backgroundImageOpacity = 1f
    private var backgroundImageBlurDp = 0f

    private var previousPreparedBitmap: Bitmap? = null
    private var nextPreparedBitmap: Bitmap? = null
    private var currentBitmap: Bitmap? = null
    private var currentBitmapTarget: EpubPageTarget? = null

    var onPageCommit: ((direction: Int, target: EpubPageTarget, pageCount: Int) -> Unit)? = null
    var onManualNavigation: (() -> Unit)? = null
    var onBookmarkPullStart: (() -> Unit)? = null
    var onBookmarkPullProgress: ((distancePx: Float, armed: Boolean) -> Unit)? = null
    var onBookmarkPullFinished: ((commit: Boolean) -> Unit)? = null
    var onCapturedTapDirection: ((x: Float, y: Float) -> Int)? = null
    var onCapturedCenterTap: (() -> Unit)? = null
    var onHasPotentialTurn: ((direction: Int, current: EpubPageTarget, pageCount: Int) -> Boolean)? = null
    var onSlideLookaheadRequested: ((PreloadSlot, EpubPageTarget) -> Unit)? = null
    var onCurlFollowupRequested: ((PreloadSlot, EpubPageTarget) -> Unit)? = null
    var onUnpreparedChapterTurn: ((Int) -> Unit)? = null
    /** A forward tap or swipe arrived while the last page of the book is visible. */
    var onBookEnd: (() -> Unit)? = null
    /** Forward drag on the last page: distance in px along the reading direction. */
    var onBookEndPull: ((Float) -> Unit)? = null
    var onBookEndPullEnd: ((cancelled: Boolean) -> Unit)? = null
    private var bookEndPulling = false
    var onSlideVisualPageAdvanced: ((EpubPageTarget, Int) -> Unit)? = null
    var onCurlLookahead: (() -> Unit)? = null
    var onInvalidatePreloads: (() -> Unit)? = null

    private var scrollViewportTopPx = 0
    private var scrollViewportBottomPx = 0

    init {
        clipChildren = true
        clipToPadding = true
        setWillNotDraw(false)
        setBackgroundColor(pageBackgroundColor)
        preloadMask.setBackgroundColor(pageBackgroundColor)
        applyWebViewBackgroundColor()

        // Reader background sits below every page so publisher paint (an image
        // background in the book itself) always wins where it exists.
        addView(backgroundImageView, matchParentParams())
        addView(preloadMask, matchParentParams())
        addView(activeWebView, webViewParams())
        addView(previousPage, matchParentParams())
        addView(currentPage, matchParentParams())
        addView(nextPage, matchParentParams())
        addView(layoutPreviewPage, matchParentParams())
        layoutPreviewPage.alpha = 0f

        preloadMask.visibility = View.INVISIBLE
        hideAnimationPages()
        bindControllerCallbacks()
        context.applicationContext.registerComponentCallbacks(memoryCallbacks)
    }

    fun setPageBackgroundColor(color: Int) {
        pageBackgroundColor = color
        setBackgroundColor(color)
        preloadMask.setBackgroundColor(color)
        applyWebViewBackgroundColor()
    }

    // Scrolling margins belong to the viewport, so they must not scroll away
    // with the chapter. Keep the background layers at the full host size.
    fun setScrollViewportInsets(topPx: Int, bottomPx: Int, contentOnly: Boolean = false) {
        // Publisher backgrounds live inside the WebView. In content-only mode
        // JS clips the foreground; resizing this View would also crop that paper.
        val top = if (contentOnly) 0 else topPx.coerceAtLeast(0)
        val bottom = if (contentOnly) 0 else bottomPx.coerceAtLeast(0)
        if (scrollViewportTopPx == top && scrollViewportBottomPx == bottom) return
        scrollViewportTopPx = top
        scrollViewportBottomPx = bottom
        allWebViews().forEach { it.layoutParams = webViewParams() }
        requestLayout()
    }

    private fun webViewParams() = matchParentParams().apply {
        topMargin = scrollViewportTopPx
        bottomMargin = scrollViewportBottomPx
    }

    /**
     * Reader background under the pages. The book's own image/gradient background
     * still paints above this, so it is only visible where the book has none.
     */
    fun setReaderBackgroundImage(path: String?, opacity: Float, blurDp: Float) {
        val resolvedPath = path?.takeIf { it.isNotBlank() && File(it).isFile }
        val normalizedOpacity = opacity.coerceIn(0f, 1f)
        val normalizedBlur = blurDp.coerceIn(0f, 40f)
        if (resolvedPath == backgroundImagePath &&
            kotlin.math.abs(normalizedOpacity - backgroundImageOpacity) < 0.001f &&
            kotlin.math.abs(normalizedBlur - backgroundImageBlurDp) < 0.001f
        ) {
            applyWebViewBackgroundColor()
            return
        }
        backgroundImagePath = resolvedPath
        backgroundImageOpacity = normalizedOpacity
        backgroundImageBlurDp = normalizedBlur
        backgroundImageView.alpha = normalizedOpacity
        if (resolvedPath == null) {
            backgroundImageView.setImageDrawable(null)
            backgroundImageView.visibility = View.GONE
            preloadMask.setImageDrawable(null)
        } else {
            backgroundImageView.visibility = View.VISIBLE
            val radiusPx = normalizedBlur * resources.displayMetrics.density
            backgroundImageView.load(File(resolvedPath)) {
                allowHardware(false)
                crossfade(false)
                if (radiusPx >= 0.5f) {
                    transformations(ReaderBackgroundBlurTransformation(radiusPx.roundToInt()))
                }
            }
            // 遮罩层同样铺这张图，避免它把阅读背景盖成纯色。
            preloadMask.load(File(resolvedPath)) {
                allowHardware(false)
                crossfade(false)
                if (radiusPx >= 0.5f) {
                    transformations(ReaderBackgroundBlurTransformation(radiusPx.roundToInt()))
                }
            }
        }
        applyWebViewBackgroundColor()
    }

    /**
     * WebViews stay transparent while a reader background image is active so the
     * image layer shows through; pages still paint their own backgrounds on top.
     */
    private fun applyWebViewBackgroundColor() {
        val color = if (backgroundImagePath != null) Color.TRANSPARENT else pageBackgroundColor
        allWebViews().forEach { it.setBackgroundColor(color) }
    }

    /** Draws the flat reader color plus the background image into a page snapshot. */
    private fun drawReaderBackground(canvas: Canvas) {
        if (backgroundImagePath == null || backgroundImageView.visibility != View.VISIBLE) return
        backgroundImageView.draw(canvas)
    }

    fun setReverseAxis(reverse: Boolean) {
        reverseAxis = reverse
    }

    fun setMediaOnlyNativePaging(enabled: Boolean) {
        if (mediaOnlyNativePaging == enabled) return
        mediaOnlyNativePaging = enabled
        if (!overlayActive && !pagingGesture && waitingForTarget == null) {
            resetLivePageViews()
        }
    }

    fun setNativePagingEnabled(enabled: Boolean) {
        nativePagingEnabled = enabled
        if (!enabled) {
            pendingSlideVisualDirection = PageAnimationController.Direction.NONE
            queuedSlideTurnDirection = PageAnimationController.Direction.NONE
            curlTurnSequencer.clear()
            slideVisualPositionDirty = false
            busyTouchStream = false
            clearBusyCurlGesture()
            busySlideTouchStream = false
            clearPendingSlideInput()
        }
        if (!enabled && (overlayActive || pagingGesture)) {
            controller.abortAnim()
            resetAnimationOverlay()
        }
    }

    fun setNativeTouchPagingEnabled(enabled: Boolean) {
        nativeTouchPagingEnabled = enabled
        if (!enabled) {
            busyTouchStream = false
            clearBusyCurlGesture()
        }
    }

    fun setBookmarkPullEnabled(enabled: Boolean) {
        if (bookmarkPullEnabled == enabled) return
        bookmarkPullEnabled = enabled
        if (!enabled) {
            val finish = bookmarkPullTracker.finish(cancelled = true)
            if (finish.wasActive) onBookmarkPullFinished?.invoke(false)
        }
    }

    private var resumeReaderViewport: Runnable? = null

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        resumeReaderViewport?.let(::removeCallbacks)
        resumeReaderViewport = null
        if (!hasWindowFocus) {
            allWebViews().filterNot { it.released }.forEach {
                it.evaluateJavascript("window.LumiReader&&window.LumiReader.setViewportFrozen(true);", null)
            }
        } else {
            val resume = Runnable {
                if (!released && hasWindowFocus()) allWebViews().filterNot { it.released }.forEach {
                    it.evaluateJavascript("window.LumiReader&&window.LumiReader.setViewportFrozen(false);", null)
                }
                resumeReaderViewport = null
            }
            resumeReaderViewport = resume
            postDelayed(resume, 350L)
        }
        if (!hasWindowFocus && bookmarkPullTracker.finish(cancelled = true).wasActive) {
            onBookmarkPullFinished?.invoke(false)
        }
        // A stream cut off by a dialog or app switch never delivers UP here.
        if (!hasWindowFocus) touchStreamActive = false
    }

    fun setTransition(
        mode: String,
        durationMs: Int = ReaderPageAnimationSettings.defaultFor(mode)
    ) {
        val normalized = when (mode) {
            "curl" -> "curl"
            "wave" -> "wave"
            "scroll" -> "scroll"
            else -> "slide"
        }
        val sanitizedDuration = ReaderPageAnimationSettings.sanitizeRuntimeDuration(
            normalized,
            durationMs
        )
        val needsSnapshots = requiresEpubPreloadBitmap(normalized)
        if (normalized == transition && controllerUsesSnapshots == needsSnapshots) {
            transitionDurationMs = sanitizedDuration
            when (val current = controller) {
                is SlidePageAnim -> current.setBaseDuration(sanitizedDuration)
                is WavePageAnim -> current.setWaveDuration(sanitizedDuration)
                is ScrollPageAnim -> current.setBaseDuration(sanitizedDuration)
                is CurlPageAnim -> current.setBaseDuration(sanitizedDuration)
            }
            return
        }
        val previousTargetBeforeChange = previousTarget
        val nextTargetBeforeChange = nextTarget
        controller.abortAnim()
        (controller as? CurlPageAnim)?.destroy()
        pendingSlideVisualDirection = PageAnimationController.Direction.NONE
        queuedSlideTurnDirection = PageAnimationController.Direction.NONE
        curlTurnSequencer.clear()
        slideVisualPositionDirty = false
        busyTouchStream = false
        clearBusyCurlGesture()
        busySlideTouchStream = false
        waitingGestureDirection = PageAnimationController.Direction.NONE
        clearPendingSlideInput()
        transition = normalized
        transitionDurationMs = sanitizedDuration
        controllerUsesSnapshots = needsSnapshots
        controller = when (normalized) {
            "curl" -> CurlPageAnim(
                snapshotSurface,
                trackCornerTouchDirectly = true,
                baseDurationMs = transitionDurationMs,
                preserveTurnFrames = true
            )
            "wave" -> WavePageAnim(snapshotSurface, transitionDurationMs)
            "scroll" -> ScrollPageAnim(liveSlideSurface, transitionDurationMs)
            else -> SlidePageAnim(liveSlideSurface, transitionDurationMs)
        }
        bindControllerCallbacks()
        resetAnimationOverlay()
        recyclePageBitmaps()
        previousReady = false
        nextReady = false
        invalidatePreloads("transition")
        post {
            previousTargetBeforeChange?.let {
                onSlideLookaheadRequested?.invoke(PreloadSlot.PREVIOUS, it)
            }
            nextTargetBeforeChange?.let {
                onSlideLookaheadRequested?.invoke(PreloadSlot.NEXT, it)
            }
        }
    }

    fun setCurrentPage(
        chapterIndex: Int,
        pageIndex: Int,
        pageCount: Int,
        onSettled: (() -> Unit)? = null
    ) {
        if (released || chapterFade != null) return
        val incomingTarget = EpubPageTarget(chapterIndex, pageIndex.coerceAtLeast(0))
        val waiting = waitingForTarget
        if (waiting != null && waiting != incomingTarget) {
            EpubTurnTrace.log("page_msg_ignored", "waiting" to waiting.traceLabel(),
                "incoming" to incomingTarget.traceLabel())
            return
        }
        // ready/page can arrive again while the same document is being animated.
        // The frozen turn owns its views until commit/cancel; a DOM callback must
        // not move the upper sheet back to x=0 or put it behind its neighbour.
        if (deferEpubPageNotification(overlayActive || pagingGesture, waiting != null)) return

        if (currentTarget != incomingTarget) {
            curlPageGeneration++
            clearChapterHandoffFrame()
        }
        currentTarget = incomingTarget
        currentPageCount = pageCount.coerceAtLeast(1)
        val deferredTurn = turnAfterRepagination
        awaitingRepagination = false
        turnAfterRepagination = 0
        preparedPages[activeWebView] = pageIdentity(activeWebView, incomingTarget, 0)
        val promotedSnapshotReady = waitingForPreparedActivePage &&
            currentBitmapTarget == incomingTarget && currentBitmap != null
        if (!promotedSnapshotReady && usesSnapshots && !snapshotMatches(activeWebView, incomingTarget)) {
            refreshCurrentSnapshot(incomingTarget)
        }
        if (waiting == null) {
            if (!overlayActive && !pagingGesture) {
                pendingSlideVisualDirection = PageAnimationController.Direction.NONE
                slideVisualPositionDirty = false
                lastSlideVisualDirection = PageAnimationController.Direction.NONE
            }
            resetLivePageViews()
            turnContext = null
            onSettled?.invoke()
            if (deferredTurn != 0) post {
                if (!released && !awaitingRepagination && currentTarget == incomingTarget) {
                    turnFromTap(deferredTurn)
                }
            }
            post(::resumeWaitingGestureIfReady)
            post(::resumeBusyCurlGestureIfReady)
            post(::startQueuedTurnIfReady)
            return
        }

        activeWebView.animate().cancel()
        activeWebView.translationX = 0f
        activeWebView.translationY = 0f
        activeWebView.scaleX = 1f
        activeWebView.scaleY = 1f
        activeWebView.translationZ = 5f
        activeWebView.alpha = 1f
        activeWebView.visibility = View.VISIBLE
        activeWebView.bringToFront()
        waitingForTarget = null
        waitingForPreparedActivePage = false
        turnContext = null
        resetLivePageViews()
        onSettled?.invoke()
        post(::resumeWaitingGestureIfReady)
        post(::resumeBusyCurlGestureIfReady)
        post(::startQueuedTurnIfReady)
        invalidate()
    }

    fun isAwaitingPage(chapterIndex: Int, pageIndex: Int): Boolean =
        waitingForTarget == EpubPageTarget(chapterIndex, pageIndex.coerceAtLeast(0))

    fun isAwaitingPreparedActivePage(chapterIndex: Int, pageIndex: Int): Boolean =
        waitingForPreparedActivePage && isAwaitingPage(chapterIndex, pageIndex)

    fun hasPendingPageHandoff(): Boolean = waitingForTarget != null

    @JvmOverloads
    fun cancelPendingInput(reason: String = "cancel") {
        if (overlayActive || queuedSlideTurn != null || curlTurnSequencer.pendingSteps != 0) {
            EpubTurnTrace.log("input_cancel", "why" to reason, "state" to traceState(),
                "queued" to queuedSlideTurn?.target.traceLabel(), "curlSteps" to curlTurnSequencer.pendingSteps)
        }
        chapterFade = null
        turnAfterRepagination = 0
        queuedSlideTurn = null
        slideTargetWaitStartedAtMs = 0L
        curlTargetWaitStartedAtMs = 0L
        pendingSlideVisualDirection = PageAnimationController.Direction.NONE
        curlTurnSequencer.clear()
        controller.abortAnim()
        clearPendingSlideInput()
        resetAnimationOverlay()
    }

    fun invalidatePreloads(reason: String = "external") {
        EpubTurnTrace.log("invalidate", "why" to reason, "state" to traceState(),
            "prev" to previousTarget.traceLabel(), "next" to nextTarget.traceLabel())
        onInvalidatePreloads?.invoke()
    }

    /** Accept document layout events before they can update page/turn state. */
    internal fun observeDocumentLayout(
        view: EpubContentWebView,
        generation: Long,
        revision: Long,
        stable: Boolean,
        pending: Boolean
    ): Boolean {
        if (released) return false
        val lifecycle = view.documentLifecycle
        val newerLayout = revision > lifecycle.layoutRevision
        if (!lifecycle.observeLayout(generation, revision, stable)) return false
        if (pending && newerLayout && nativePagingEnabled && view === activeWebView) {
            // Fonts/media can reflow after configure has already finished. The
            // old handoff and prepared pages then refer to obsolete page addresses,
            // just as they do during an explicit typography change.
            beginLayoutPreview()
            invalidateLayout("document_reflow")
        }
        return true
    }

    /** Repagination replaces page addresses as well as the prepared sheets. */
    @JvmOverloads
    fun invalidateLayout(reason: String = "layout") {
        if (released) return
        // A pending handoff is fenced on its old configuration/page. Once those
        // change, neither its draw callback nor the new page can finish it.
        // Release ownership before invalidation so neighbour work is not skipped.
        curlPageGeneration++
        curlFallbackToken++
        curlFallbackTurn = null
        requestedCurlTarget = null
        val deferredTurn = turnAfterRepagination
        cancelPendingInput(reason)
        awaitingRepagination = nativePagingEnabled
        turnAfterRepagination = deferredTurn.takeIf { awaitingRepagination } ?: 0
        repaginatedView = activeWebView.takeIf { awaitingRepagination }
        repaginatedGeneration = activeWebView.documentLifecycle.configurationGeneration
        queuedSlideTurnDirection = PageAnimationController.Direction.NONE
        slideVisualPositionDirty = false
        lastSlideVisualDirection = PageAnimationController.Direction.NONE
        busyTouchStream = false
        suppressTouchStream = false
        clearBusyCurlGesture()
        preparedPages.clear()
        snapshotStamps.clear()
        recyclePageBitmaps()
        previousReady = false
        nextReady = false
        invalidatePreloads(reason)
    }

    /** Covers intermediate WebView reflow frames while live typography is previewed. */
    fun beginLayoutPreview() {
        if (released || hasLayoutPreview()) return
        val bitmap = snapshotNow(activeWebView, null) ?: return
        layoutPreviewPage.setSnapshotBitmap(bitmap)
        bitmapLeases.retire(bitmap)
        layoutPreviewPage.alpha = 1f
        layoutPreviewPage.translationZ = 6f
        layoutPreviewPage.bringToFront()
        invalidate()
    }

    fun hasLayoutPreview(): Boolean = layoutPreviewPage.alpha > 0f

    fun endLayoutPreview() {
        if (!hasLayoutPreview()) return
        layoutPreviewPage.alpha = 0f
        layoutPreviewPage.translationZ = 0f
        layoutPreviewPage.setSnapshotBitmap(null)
        invalidate()
    }

    fun invalidateImageAdjustmentSnapshots() {
        // The next curl must capture the adjusted page rather than reuse its old pixels.
        currentBitmapTarget = null
        invalidatePreloads("image_adjustments")
    }

    fun keepActiveWebViewCoveredForHandoff() {
        activeWebView.animate().cancel()
        activeWebView.alpha = 1f
        activeWebView.visibility = View.VISIBLE
    }

    fun preloadTarget(slot: PreloadSlot): EpubPageTarget? = when (slot) {
        PreloadSlot.PREVIOUS -> previousTarget
        PreloadSlot.NEXT -> nextTarget
        PreloadSlot.WARM -> warmTarget
    }

    fun isPreloadReady(slot: PreloadSlot): Boolean = when (slot) {
        PreloadSlot.PREVIOUS -> previousReady
        PreloadSlot.NEXT -> nextReady
        PreloadSlot.WARM -> warmReady
    }

    /** A last-page sentinel and its resolved page address the same prepared sheet. */
    fun hasPreparedPage(slot: PreloadSlot, requested: EpubPageTarget): Boolean {
        val actual = preloadTarget(slot) ?: return false
        val view = preloadView(slot) ?: return false
        val count = when (slot) {
            PreloadSlot.PREVIOUS -> previousPageCount
            PreloadSlot.NEXT -> nextPageCount
            PreloadSlot.WARM -> warmPageCount
        }
        return isPreloadReady(slot) && actual.chapterIndex == requested.chapterIndex &&
            epubPageTargetMatchesPayload(requested, actual.pageIndex, count) &&
            preparedPageMatches(view, actual)
    }

    /** Keep both documents at their current positions until the last fade frame. */
    fun fadePreparedChapter(
        slot: PreloadSlot,
        target: EpubPageTarget,
        onComplete: () -> Unit,
        onInvalidated: () -> Unit,
        verticalMotion: Boolean = true,
        durationMs: Int = 360
    ): Boolean {
        if (released || chapterFade != null || overlayActive || waitingForTarget != null ||
            !hasPreparedPage(slot, target)
        ) return false
        val incoming = preloadView(slot) ?: return false
        chapterFade = ChapterFade(
            EpubTurnContext(
                ++turnSerial,
                if (slot == PreloadSlot.NEXT) PageAnimationController.Direction.NEXT
                else PageAnimationController.Direction.PREV,
                reverseAxis,
                pageIdentity(activeWebView, currentTarget, 0),
                preparedPages.getValue(incoming)
            ),
            onComplete,
            onInvalidated,
            verticalMotion,
            durationMs.coerceIn(1, 1200)
        )
        postInvalidateOnAnimation()
        return true
    }

    fun promotePreparedPage(
        slot: PreloadSlot,
        target: EpubPageTarget,
        pageCount: Int
    ): Boolean {
        val slotTarget = preloadTarget(slot)
        if (!isPreloadReady(slot) || slotTarget != target) return false

        controller.abortAnim()
        resetAnimationOverlay()
        pendingSlideVisualDirection = PageAnimationController.Direction.NONE
        queuedSlideTurnDirection = PageAnimationController.Direction.NONE
        curlTurnSequencer.clear()
        slideVisualPositionDirty = false
        lastSlideVisualDirection = PageAnimationController.Direction.NONE
        waitingForTarget = null
        waitingForPreparedActivePage = false
        awaitingRepagination = false
        turnAfterRepagination = 0
        pagingGesture = false
        busyTouchStream = false
        clearBusyCurlGesture()
        busySlideTouchStream = false
        clearPendingSlideInput()

        val direction = if (slot == PreloadSlot.NEXT) {
            PageAnimationController.Direction.NEXT
        } else {
            PageAnimationController.Direction.PREV
        }
        if (!advanceSlideRoles(direction, target, notifyLookahead = false)) return false
        currentPageCount = pageCount.coerceAtLeast(1)
        slideVisualPositionDirty = false
        lastSlideVisualDirection = PageAnimationController.Direction.NONE
        resetLivePageViews()
        invalidate()
        return true
    }

    fun currentPageTarget(): EpubPageTarget = currentTarget

    fun currentPageCount(): Int = currentPageCount

    fun curlPreloadDirection(): Int? = if (transition == "curl") {
        (turnContext?.direction ?: curlTurnSequencer.peekTurn()?.direction)?.toTurnDelta()
    } else null

    fun markPreloadLoading(
        slot: PreloadSlot,
        target: EpubPageTarget?,
        generation: Int
    ): Boolean {
        if (released) return false
        val view = (if (target == null) preloadView(slot) else ensurePreloadView(slot)) ?: return false
        if (deferredWarmSnapshot?.page?.view === view) deferredWarmSnapshot = null
        preparedPages.remove(view)
        lastPreloadActivityAtMs = android.os.SystemClock.uptimeMillis()
        if (EpubTurnTrace.enabled) {
            if (target == null) traceLoadingAt.remove(view) else traceLoadingAt[view] = lastPreloadActivityAtMs
            EpubTurnTrace.log(if (target == null) "slot_clear" else "slot_loading", "slot" to slot,
                "target" to target.traceLabel(), "wv" to view.traceId)
        }
        when (slot) {
            PreloadSlot.WARM -> {
                warmTarget = target
                warmGeneration = generation
                warmReady = false
                warmPageCount = 1
                bitmapLeases.retire(warmBitmap)
                warmBitmap = null
            }
            PreloadSlot.PREVIOUS -> {
                previousTarget = target
                previousGeneration = generation
                previousReady = false
                previousPageCount = 1
                bitmapLeases.retire(previousPreparedBitmap)
                previousPreparedBitmap = null
                placeAdjacentWebViewAtIdle(view, slot)
                view.visibility = View.VISIBLE
            }
            PreloadSlot.NEXT -> {
                nextTarget = target
                nextGeneration = generation
                nextReady = false
                nextPageCount = 1
                bitmapLeases.retire(nextPreparedBitmap)
                nextPreparedBitmap = null
                placeAdjacentWebViewAtIdle(view, slot)
                view.visibility = View.VISIBLE
            }
        }
        return false
    }

    fun markPreloadReady(
        slot: PreloadSlot,
        requested: EpubPageTarget,
        generation: Int,
        actualPageIndex: Int,
        actualPageCount: Int,
        sourceView: View
    ) {
        if (released) return
        lastPreloadActivityAtMs = android.os.SystemClock.uptimeMillis()
        val contentView = sourceView as? EpubContentWebView ?: return
        if (ownsPage(contentView)) return
        if (preloadSlotOf(contentView) != slot) return
        clearDeferredWarmSnapshot(slot, requested, generation)
        val actual = EpubPageTarget(requested.chapterIndex, actualPageIndex.coerceAtLeast(0))
        when (slot) {
            PreloadSlot.WARM -> {
                if (warmTarget != requested || warmGeneration != generation) return
                if (sourceView.width <= 0 || sourceView.height <= 0) return
                if (warmReady && warmTarget == actual && warmPageCount == actualPageCount.coerceAtLeast(1) &&
                    preparedPageMatches(contentView, actual)
                ) return
                if (transition == "curl" && usesSnapshots && blocksWarmSnapshot()) {
                    deferredWarmSnapshot = DeferredWarmSnapshot(
                        pageIdentity(contentView, requested, generation), actualPageIndex, actualPageCount
                    )
                    return
                }
                warmTarget = actual
                warmPageCount = actualPageCount.coerceAtLeast(1)
                warmBitmap = if (usesSnapshots) snapshot(sourceView, warmBitmap) else null
                warmReady = !usesSnapshots || warmBitmap != null
            }
            PreloadSlot.PREVIOUS -> {
                if (previousTarget != requested || previousGeneration != generation) return
                if (sourceView.width <= 0 || sourceView.height <= 0) return
                if (previousReady && previousTarget == actual &&
                    previousPageCount == actualPageCount.coerceAtLeast(1) &&
                    preparedPageMatches(contentView, actual) &&
                    (!usesSnapshots || previousPreparedBitmap != null)
                ) return
                previousTarget = actual
                previousPageCount = actualPageCount.coerceAtLeast(1)
                if (usesSnapshots) {
                    previousPreparedBitmap = snapshot(sourceView, previousPreparedBitmap)
                    previousReady = previousPreparedBitmap != null
                } else {
                    bitmapLeases.retire(previousPreparedBitmap)
                    previousPreparedBitmap = null
                    previousReady = true
                }
            }
            PreloadSlot.NEXT -> {
                if (nextTarget != requested || nextGeneration != generation) return
                if (sourceView.width <= 0 || sourceView.height <= 0) return
                if (nextReady && nextTarget == actual &&
                    nextPageCount == actualPageCount.coerceAtLeast(1) &&
                    preparedPageMatches(contentView, actual) &&
                    (!usesSnapshots || nextPreparedBitmap != null)
                ) return
                nextTarget = actual
                nextPageCount = actualPageCount.coerceAtLeast(1)
                if (usesSnapshots) {
                    nextPreparedBitmap = snapshot(sourceView, nextPreparedBitmap)
                    nextReady = nextPreparedBitmap != null
                } else {
                    bitmapLeases.retire(nextPreparedBitmap)
                    nextPreparedBitmap = null
                    nextReady = true
                }
            }
        }
        preparedPages[contentView] = pageIdentity(contentView, actual, generation)
        if (EpubTurnTrace.enabled) {
            val loadingAt = traceLoadingAt.remove(contentView)
            EpubTurnTrace.log("slot_ready", "slot" to slot, "target" to actual.traceLabel(),
                "wv" to contentView.traceId, "ready" to if (isPreloadReady(slot)) 1 else 0,
                "prepMs" to loadingAt?.let { lastPreloadActivityAtMs - it },
                "sinceLoadMs" to contentView.traceLoadStartedAt.takeIf { it > 0L }?.let { lastPreloadActivityAtMs - it })
        }
        post(::resumeWaitingGestureIfReady)
        Log.d(
            "EpubCurlCommit",
            "preloadReady slot=$slot requested=$requested actual=$actual " +
                "previousReady=$previousReady nextReady=$nextReady"
        )
        postInvalidateOnAnimation()
        post {
            handoffRunningCurlToHeldSwipe()
            resumeBusyCurlGestureIfReady()
        }
        post(::startQueuedTurnIfReady)
    }

    private fun blocksWarmSnapshot(): Boolean = overlayActive || pagingGesture || waitingForTarget != null

    private fun postDeferredWarmSnapshot() {
        if (deferredWarmSnapshot == null || warmSnapshotPosted || blocksWarmSnapshot()) return
        warmSnapshotPosted = true
        post {
            warmSnapshotPosted = false
            val pending = deferredWarmSnapshot ?: return@post
            if (blocksWarmSnapshot()) return@post
            deferredWarmSnapshot = null
            val page = pending.page
            val slot = preloadSlotOf(page.view) ?: return@post
            if (released || page.view.released || !usesSnapshots || transition != "curl" ||
                pageIdentity(page.view, page.target, page.requestGeneration) != page
            ) return@post
            markPreloadReady(slot, page.target, page.requestGeneration, pending.pageIndex, pending.pageCount, page.view)
        }
    }

    private fun clearDeferredWarmSnapshot(slot: PreloadSlot, requested: EpubPageTarget, generation: Int) {
        val pending = deferredWarmSnapshot?.page ?: return
        if (pending.view === preloadView(slot) && pending.target == requested && pending.requestGeneration == generation) {
            deferredWarmSnapshot = null
        }
    }

    fun hasDeferredWarmSnapshot(view: EpubContentWebView, target: EpubPageTarget, generation: Int): Boolean =
        deferredWarmSnapshot?.page == pageIdentity(view, target, generation)

    fun markPreloadFailed(
        slot: PreloadSlot,
        requested: EpubPageTarget,
        generation: Int
    ) {
        EpubTurnTrace.log("slot_failed", "slot" to slot, "target" to requested.traceLabel())
        clearDeferredWarmSnapshot(slot, requested, generation)
        when (slot) {
            PreloadSlot.WARM -> {
                if (warmTarget != requested || warmGeneration != generation) return
                warmReady = false
                bitmapLeases.retire(warmBitmap)
                warmBitmap = null
            }
            PreloadSlot.PREVIOUS -> {
                if (previousTarget != requested || previousGeneration != generation) return
                previousReady = false
                bitmapLeases.retire(previousPreparedBitmap)
                previousPreparedBitmap = null
            }
            PreloadSlot.NEXT -> {
                if (nextTarget != requested || nextGeneration != generation) return
                nextReady = false
                bitmapLeases.retire(nextPreparedBitmap)
                nextPreparedBitmap = null
            }
        }
    }

    fun turnFromTap(direction: Int): Boolean {
        if (released) return true
        if (!nativePagingEnabled || direction == 0 ||
            transition !in setOf("slide", "scroll", "curl", "wave")
        ) return false
        if (awaitingRepagination) {
            if (transition == "curl") {
                queueCurlTurn(if (direction > 0) PageAnimationController.Direction.NEXT
                    else PageAnimationController.Direction.PREV, expedited = false)
            } else turnAfterRepagination = direction
            return true
        }
        val controllerDirection = if (direction > 0) {
            PageAnimationController.Direction.NEXT
        } else {
            PageAnimationController.Direction.PREV
        }
        val requestedTarget = targetFor(controllerDirection)
        if (direction > 0 && !overlayActive && waitingForTarget == null && isAtBookEnd()) {
            // Consume the tap: the JS fallback would otherwise try a chapter turn past the end.
            EpubTurnTrace.log("tap_book_end", "from" to currentTarget.traceLabel())
            onBookEnd?.invoke()
            return true
        }
        EpubTurnTrace.log("tap", "dir" to direction, "state" to traceState(),
            "ready" to if (canFlip(controllerDirection)) 1 else 0, "from" to currentTarget.traceLabel(),
            "to" to requestedTarget.traceLabel())
        if (!overlayActive && waitingForTarget == null && requestedTarget != null) {
            ReaderPageTurnPerformance.beginIntent(
                preloaded = canFlip(controllerDirection),
                crossChapter = requestedTarget.chapterIndex != currentTarget.chapterIndex
            )
        }
        if ((isLiveEpubPageTransition(transition) || transition == "wave") && overlayActive) {
            queuePendingSlideTurn(controllerDirection, "tap_busy")
            return true
        }
        if ((isLiveEpubPageTransition(transition) || transition == "wave") && waitingForTarget != null) {
            queuePendingSlideTurn(controllerDirection, "tap_handoff")
            return true
        }
        if (transition != "curl" && tryTurnInRepaginatedChapter(controllerDirection)) return true
        if (transition == "curl") {
            val idle = !overlayActive && waitingForTarget == null &&
                !pagingGesture && !busyTouchStream && !controller.isRunning && !controller.isDragging &&
                curlTurnSequencer.peekTurn() == null
            return when (
                epubCurlTurnDisposition(
                    idle = idle,
                    targetExists = hasFlipTarget(controllerDirection) ||
                        hasPotentialTurn(controllerDirection),
                    targetReady = canFlip(controllerDirection)
                )
                ) {
                EpubCurlTurnDisposition.ACCEPT -> {
                    if (startAutomaticTurn(controllerDirection)) {
                        curlTurnSequencer.recordTap(SystemClock.uptimeMillis())
                        true
                    } else {
                        // The neighbour can be ready while the current appearance
                        // snapshot is still fenced. Keep the input in the host.
                        queueCurlTurn(controllerDirection, expedited = false)
                        post(::startQueuedCurlTurnIfReady)
                        true
                    }
                }
                EpubCurlTurnDisposition.QUEUE -> {
                    queueCurlTurn(
                        direction = controllerDirection,
                        expedited = !idle
                    )
                    post(::startQueuedCurlTurnIfReady)
                    true
                }
                EpubCurlTurnDisposition.PASS_BOUNDARY -> false
            }
        }
        if (overlayActive || waitingForTarget != null) {
            EpubTurnTrace.log("tap_passthrough", "dir" to direction, "state" to traceState())
            return false
        }
        if (!hasFlipTarget(controllerDirection) && !hasPotentialTurn(controllerDirection)) {
            queuedSlideTurn = null
            return true
        }
        if (startAutomaticTurn(controllerDirection)) return true
        if (hasFlipTarget(controllerDirection) || hasPotentialTurn(controllerDirection)) {
            queuePendingSlideTurn(controllerDirection, "tap_not_ready")
            post(::commitDirtySlideVisualPosition)
            post(::startQueuedTurnIfReady)
            return true
        }
        return false
    }

    fun requestTurn(direction: Int): Boolean = turnFromTap(direction)

    internal fun activeCurlGestureOffsetPx(): Float? {
        val curl = controller as? CurlPageAnim ?: return null
        return curl.getOffsetX().takeIf { pagingGesture && curl.isDragging }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (released) return true
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touchStreamActive = true
            touchStreamDownX = event.x
            touchStreamDownY = event.y
            touchStreamDownTime = event.eventTime
            selectionUiAtTouchDown = activeWebView.hasSelectionUi()
        }
        if (EpubTurnTrace.enabled) traceGestureBefore(event)
        val handled = dispatchPageTouchEvent(event)
        if (EpubTurnTrace.enabled) traceGestureAfter(event)
        if (!footnoteTouchStream) trackBookEndPull(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            footnoteTouchStream = false
            endTouchStream(event)
        }
        return handled
    }

    /**
     * Fast swipes and edge taps keep queued turns; a still press in the middle (menu tap,
     * long press) means the reader wants to stop, so the queue is dropped.
     */
    private fun endTouchStream(event: MotionEvent) {
        touchStreamActive = false
        if (event.actionMasked == MotionEvent.ACTION_CANCEL) curlTurnSequencer.clear()
        if (queuedSlideTurn != null && event.actionMasked == MotionEvent.ACTION_UP) {
            val still = abs(event.x - touchStreamDownX) <= BUSY_TAP_MOVE_LIMIT_PX &&
                abs(event.y - touchStreamDownY) <= BUSY_TAP_MOVE_LIMIT_PX
            val relativeX = if (width > 0) event.x / width else 0.5f
            if (still && (relativeX in 0.3f..0.7f || event.eventTime - touchStreamDownTime >= 500L)) {
                EpubTurnTrace.log("queue_drop", "why" to "still_press",
                    "target" to queuedSlideTurn?.target.traceLabel(), "steps" to 1 + extraQueuedSlideSteps)
                queuedSlideTurn = null
            }
        }
        post(::startQueuedTurnIfReady)
    }

    private fun dispatchPageTouchEvent(event: MotionEvent): Boolean {
        if (released) return true
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            footnoteTouchStream = activeWebView.footnotePopoverVisible
        }
        // Keep even an outside-dismiss stroke in WebView until UP/CANCEL. The
        // closing animation/bridge callback may finish before the finger lifts.
        if (footnoteTouchStream) return super.dispatchTouchEvent(event)
        // Owned selection handles take priority over page turns and bookmark pulls.
        if (activeWebView.handleReaderSelectionTouch(event)) return true
        if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
            queuedSlideTurn?.let { queued ->
                EpubTurnTrace.log("queue_drop", "why" to "cancel", "target" to queued.target.traceLabel(),
                    "queuedMs" to SystemClock.uptimeMillis() - queuedSlideInputAtMs)
            }
            queuedSlideTurn = null
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            systemBackGestureStartX = event.x
            systemBackGestureStartY = event.y
            systemBackGestureCandidate = isSystemBackGestureStart(
                width.toFloat(),
                height.toFloat(),
                event.x,
                event.y,
                resources.displayMetrics.density
            )
            systemBackGestureSuppressed = false
        } else if (systemBackGestureSuppressed) {
            if (event.actionMasked == MotionEvent.ACTION_UP ||
                event.actionMasked == MotionEvent.ACTION_CANCEL
            ) {
                systemBackGestureSuppressed = false
                systemBackGestureCandidate = false
            }
            return super.dispatchTouchEvent(event)
        } else if (systemBackGestureCandidate &&
            event.actionMasked == MotionEvent.ACTION_MOVE
        ) {
            val deltaX = event.x - systemBackGestureStartX
            val deltaY = event.y - systemBackGestureStartY
            if (isSystemBackGestureSwipe(deltaX, deltaY)) {
                // Reserve the complete edge stream for Android navigation.
                // In particular, do not queue turns while another curl is busy.
                systemBackGestureCandidate = false
                systemBackGestureSuppressed = true
                busyTouchStream = false
                clearBusyCurlGesture()
                busySlideTouchStream = false
                pagingGesture = false
                waitingGestureDirection = PageAnimationController.Direction.NONE
                capturedSlideTouchStream = false
                val bookmarkFinish = bookmarkPullTracker.finish(cancelled = true)
                if (bookmarkFinish.wasActive) {
                    onBookmarkPullFinished?.invoke(false)
                }
                return super.dispatchTouchEvent(event)
            }
        }
        if (chapterFade != null) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> bookmarkPullTracker.start(
                x = event.rawX,
                y = event.rawY,
                density = resources.displayMetrics.density,
                enabled = bookmarkPullEnabled &&
                    transition != "scroll" &&
                    !overlayActive &&
                    waitingForTarget == null &&
                    !controller.isRunning &&
                    !controller.isDragging &&
                    !pagingGesture &&
                    !busyTouchStream &&
                    !busySlideTouchStream,
                startRegionY = event.y,
                gestureRegionHeight = height.toFloat(),
                topExclusionPx = maxOf(32f * resources.displayMetrics.density,
                    rootWindowInsets?.systemWindowInsetTop?.toFloat() ?: 0f,
                    if (android.os.Build.VERSION.SDK_INT >= 28)
                        rootWindowInsets?.displayCutout?.safeInsetTop?.toFloat() ?: 0f else 0f)
            )
            MotionEvent.ACTION_MOVE -> {
                // A press held into WebView's long-press window is selecting text:
                // dragging to extend it, or a resting finger drifting down, must not
                // become a bookmark pull that cancels the touch and clears the range.
                if (activeWebView.hasSelectionUi() ||
                    event.eventTime - touchStreamDownTime >= ViewConfiguration.getLongPressTimeout()
                ) {
                    bookmarkPullTracker.abandonCandidate()
                }
                bookmarkPullTracker.move(event.rawX, event.rawY)?.let { update ->
                    if (update.justClaimed) {
                        cancelChildTouch(event)
                        activeWebView.clearTextSelection()
                        onBookmarkPullStart?.invoke()
                    }
                    if (update.crossedThreshold) {
                        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onBookmarkPullProgress?.invoke(update.distancePx, update.armed)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val finish = bookmarkPullTracker.finish(
                    cancelled = event.actionMasked == MotionEvent.ACTION_CANCEL
                )
                if (finish.wasActive) {
                    onBookmarkPullFinished?.invoke(finish.commit)
                    return true
                }
            }
        }
        if (!nativeTouchPagingEnabled && !overlayActive && waitingForTarget == null &&
            !busyTouchStream
        ) {
            return super.dispatchTouchEvent(event)
        }
        if (transition == "curl" && (busyTouchStream ||
                event.actionMasked == MotionEvent.ACTION_DOWN &&
                (overlayActive || waitingForTarget != null ||
                    controller.isRunning || controller.isDragging || curlTurnSequencer.peekTurn() != null))
        ) {
            return handleBusyCurlTouch(event)
        }
        if (isLiveEpubPageTransition(transition) && slideTerminalFramePending) {
            capturePendingSlideSwipe(event)
            return true
        }
        if ((isLiveEpubPageTransition(transition) || transition == "wave") && (busySlideTouchStream ||
                event.actionMasked == MotionEvent.ACTION_DOWN &&
                (overlayActive || waitingForTarget != null ||
                    controller.isRunning || controller.isDragging))
        ) {
            return handleBusySlideTouch(event)
        }
        if (suppressTouchStream) {
            if (event.actionMasked == MotionEvent.ACTION_UP ||
                event.actionMasked == MotionEvent.ACTION_CANCEL
            ) {
                suppressTouchStream = false
            }
            return true
        }
        if (waitingForTarget != null) {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) suppressTouchStream = true
            return true
        }
        if (!nativePagingEnabled || transition !in setOf("slide", "scroll", "curl", "wave")) {
            return super.dispatchTouchEvent(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = event.x
                touchStartY = event.y
                touchDownTime = event.eventTime
                pagingGesture = false
                waitingGestureDirection = PageAnimationController.Direction.NONE
                clearWaitingGestureEvent()
                capturedSlideTouchStream = false
                return super.dispatchTouchEvent(event)
            }
            MotionEvent.ACTION_MOVE -> {
                if (pagingGesture) {
                    dispatchMappedEvent(event)
                    return true
                }
                if (waitingGestureDirection != PageAnimationController.Direction.NONE) {
                    rememberWaitingGesture(event)
                    resumeWaitingGestureIfReady()
                    return true
                }
                if (tryBeginSlideGesture(event)) return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (waitingGestureDirection != PageAnimationController.Direction.NONE) {
                    val direction = waitingGestureDirection
                    waitingGestureDirection = PageAnimationController.Direction.NONE
                    clearWaitingGestureEvent()
                    val extent = if (transition == "scroll") height else width
                    val distance = if (transition == "scroll") {
                        event.y - touchStartY
                    } else {
                        horizontalGestureDelta(touchStartX, event.x)
                    }
                    val matchesTarget = transition != "wave" ||
                        epubPageDirectionForHorizontalDelta(distance, reverseAxis) == direction
                    if (event.actionMasked == MotionEvent.ACTION_UP &&
                        matchesTarget && abs(distance) >= extent * PageAnimationController.FLIP_THRESHOLD
                    ) {
                        queuePendingSlideTurn(direction, "swipe_release", isSwipe = true)
                        post(::startQueuedTurnIfReady)
                    } else {
                        EpubTurnTrace.log("queue_drop", "why" to "released_below_threshold",
                            "dir" to direction.toTurnDelta(), "distance" to distance.toInt())
                    }
                    capturedSlideTouchStream = false
                    post(::commitDirtySlideVisualPosition)
                    return true
                }
                if (pagingGesture) {
                    pagingGesture = false
                    dispatchMappedEvent(event)
                    if (supportsEpubPageRolePromotion(transition) && controller.isCompletingTurn && controller.isRunning &&
                        controller.currentDirection != PageAnimationController.Direction.NONE
                    ) {
                        recordPreparedTurn(controller.currentDirection)
                    }
                    return true
                }
                if (capturedSlideTouchStream) {
                    capturedSlideTouchStream = false
                    post(::commitDirtySlideVisualPosition)
                    return true
                }
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    val direction = capturedTapDirection(event.x, event.y)
                    if (shouldCaptureNativeMediaCenterTap(
                            mediaOnlyNativePaging = mediaOnlyNativePaging,
                            direction = direction,
                            elapsedMs = event.eventTime - touchDownTime,
                            deltaX = event.x - touchStartX,
                            deltaY = event.y - touchStartY
                        )
                    ) {
                        // Full-page images can consume touchend/click inside WebView before
                        // the injected bridge sees it. Own the center tap at the host layer.
                        cancelChildTouch(event)
                        onCapturedCenterTap?.invoke()
                        return true
                    }
                    // Once the page-turn host is idle, the child WebView must see ACTION_UP.
                    // Its DOM handler distinguishes center-menu taps from links (including
                    // footnote markers). Capture the center tap only while a native animation
                    // or handoff is actually owning the gesture stream.
                    if ((overlayActive || waitingForTarget != null ||
                        controller.isRunning || controller.isDragging) &&
                        isCapturedBusyCurlCenterTap(
                            gestureClaimed = false,
                            direction = direction,
                            elapsedMs = event.eventTime - touchDownTime,
                            deltaX = event.x - touchStartX,
                            deltaY = event.y - touchStartY
                        )
                    ) {
                        cancelChildTouch(event)
                        onCapturedCenterTap?.invoke()
                        return true
                    }
                }
            }
        }
        val handled = super.dispatchTouchEvent(event)
        if (isLiveEpubPageTransition(transition) && slideVisualPositionDirty && !overlayActive &&
            (event.actionMasked == MotionEvent.ACTION_UP ||
                event.actionMasked == MotionEvent.ACTION_CANCEL)
        ) {
            postDelayed(::commitDirtySlideVisualPosition, 80L)
        }
        return handled
    }

    override fun computeScroll() {
        if (released) return
        val needsFrame = controller.computeScroll()
        if (overlayActive && !controller.isRunning && !controller.isDragging &&
            controller.currentDirection == PageAnimationController.Direction.NONE &&
            waitingForTarget == null
        ) {
            turnContext?.let { turn ->
                EpubTurnTrace.log("turn_end", "out" to "back", "dir" to turn.direction.toTurnDelta(),
                    "from" to turn.current.target.traceLabel(), "to" to turn.target.target.traceLabel(),
                    "sinceStartMs" to SystemClock.uptimeMillis() - turnStartedAtMs)
            }
            resetAnimationOverlay()
            post(::resumeBusyCurlGestureIfReady)
            post(::startQueuedCurlTurnIfReady)
        }
        if (needsFrame) postInvalidateOnAnimation()
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (released) return
        chapterFade?.let {
            drawChapterFade(canvas, it)
            return
        }
        val turn = turnContext
        if (BuildConfig.DEBUG && overlayActive && turn != null) {
            val now = SystemClock.uptimeMillis()
            if (lastTurnFrameAtMs != 0L) {
                longestTurnFrameGapMs = maxOf(longestTurnFrameGapMs, now - lastTurnFrameAtMs)
            }
            lastTurnFrameAtMs = now
            turnFrameCount++
        }
        if (overlayActive && turn != null && listOf(turn.current, turn.target).any {
                !turn.matches(it.view, it.view.documentLifecycle.configurationGeneration,
                    it.view.documentLifecycle.layoutRevision)
            }
        ) {
            EpubTurnTrace.log("turn_end", "out" to "abort_layout", "dir" to turn.direction.toTurnDelta(),
                "from" to turn.current.target.traceLabel(), "to" to turn.target.target.traceLabel(),
                "currentChanged" to if (!turn.matches(turn.current.view, turn.current.view.documentLifecycle.configurationGeneration,
                    turn.current.view.documentLifecycle.layoutRevision)) 1 else 0)
            controller.abortAnim()
            resetAnimationOverlay()
            invalidatePreloads("turn_layout_changed")
            super.dispatchDraw(canvas)
            return
        }
        if (overlayActive && turn != null && isLiveEpubPageTransition(transition)) {
            drawTurnPages(canvas, turn)
            if (slideTerminalFramePending && !slideTerminalHandoffPosted) {
                slideTerminalHandoffPosted = true
                postOnAnimation(::finishSlideTerminalSwipeHandoff)
            }
            ReaderPageTurnPerformance.markFirstFrame()
            return
        }
        if (overlayActive && controller.drawsDirectlyOnCanvas &&
            (controller.isRunning || controller.isDragging || controller.isCompletingTurn)
        ) {
            val snapshotCurl = turn != null && usesSnapshots && controller is CurlPageAnim
            allWebViews().forEach { view ->
                if (turn?.owns(view) != true && (!snapshotCurl || needsHiddenPreloadDraw(view))) {
                    drawChild(canvas, view, drawingTime)
                }
            }
            controller.onDraw(canvas)
            ReaderPageTurnPerformance.markFirstFrame()
            return
        }
        if (overlayActive) controller.onDraw(canvas)
        super.dispatchDraw(canvas)
        if (!overlayActive && !hasLayoutPreview()) chapterHandoffFrame?.resource?.let { bitmap ->
            chapterHandoffBounds.set(0, 0, width, height)
            canvas.drawBitmap(bitmap, null, chapterHandoffBounds, null)
        }
        if (overlayActive) {
            when (val current = controller) {
                is SlidePageAnim -> current.drawOverlay(canvas)
                is ScrollPageAnim -> current.drawOverlay(canvas)
                is CurlPageAnim -> current.drawOverlay(canvas)
            }
        }
        if (slideTerminalFramePending && !slideTerminalHandoffPosted) {
            slideTerminalHandoffPosted = true
            postOnAnimation(::finishSlideTerminalSwipeHandoff)
        }
        ReaderPageTurnPerformance.markFirstFrame()
    }

    private fun needsHiddenPreloadDraw(view: EpubContentWebView): Boolean {
        if (view.hasPendingDrawCallbacks) return true
        val slot = preloadSlotOf(view) ?: return true
        val target = preloadTarget(slot) ?: return false
        return !isPreloadReady(slot) || !preparedPageMatches(view, target)
    }

    private fun chapterFadeMatches(fade: ChapterFade): Boolean =
        !released && chapterFade === fade && activeWebView === fade.pages.current.view &&
            currentTarget == fade.pages.current.target &&
            listOf(fade.pages.current, fade.pages.target).all { page ->
                !page.view.released && fade.pages.matches(page.view,
                    page.view.documentLifecycle.configurationGeneration,
                    page.view.documentLifecycle.layoutRevision)
            }

    private fun drawChapterFade(canvas: Canvas, fade: ChapterFade) {
        if (!chapterFadeMatches(fade)) {
            // The original page stays active if layout/retry invalidates the target.
            super.dispatchDraw(canvas)
            if (!fade.completionPosted) {
                fade.completionPosted = true
                post {
                    if (!released && chapterFade === fade) {
                        chapterFade = null
                        fade.onInvalidated()
                    }
                }
            }
            return
        }
        val now = SystemClock.uptimeMillis()
        val startedAt = fade.startedAtMs ?: now.also { fade.startedAtMs = it }
        val progress = ((now - startedAt) / fade.durationMs.toFloat()).coerceIn(0f, 1f)
        // Fade only the two sheets; the reader background remains stationary.
        canvas.drawColor(pageBackgroundColor)
        if (backgroundImageView.visibility == View.VISIBLE) {
            drawChild(canvas, backgroundImageView, drawingTime)
        }
        // Moving chapters stay opaque. Stationary pages crossfade over a fully
        // painted sheet, so transparent publisher CSS cannot reveal the old text.
        val eased = progress * progress * (3f - 2f * progress)
        val distance = (height.toFloat() * eased).roundToInt().toFloat()
        val outgoingY = if (!fade.verticalMotion) 0f
        else if (fade.pages.direction == PageAnimationController.Direction.NEXT) {
            -distance
        } else {
            distance
        }
        val incomingY = if (!fade.verticalMotion) 0f
        else if (fade.pages.direction == PageAnimationController.Direction.NEXT) {
            height.toFloat() - distance
        } else {
            -height.toFloat() + distance
        }
        fun draw(page: EpubContentWebView, offsetY: Float, alpha: Float) {
            val clip = canvas.save()
            canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
            canvas.translate(0f, offsetY)
            val layer = canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(),
                (alpha * 255f).roundToInt())
            if (!fade.verticalMotion) {
                canvas.drawColor(pageBackgroundColor)
                if (backgroundImageView.visibility == View.VISIBLE) {
                    drawChild(canvas, backgroundImageView, drawingTime)
                }
            }
            drawChild(canvas, page, drawingTime)
            canvas.restoreToCount(layer)
            canvas.restoreToCount(clip)
        }
        draw(fade.pages.current.view, outgoingY, 1f)
        draw(fade.pages.target.view, incomingY, if (fade.verticalMotion) 1f else eased)
        if (progress < 1f) {
            postInvalidateOnAnimation()
        } else if (!fade.completionPosted) {
            fade.completionPosted = true
            // Commit and preload only after the fully visible destination has been drawn.
            post {
                if (!released && chapterFade === fade) {
                    val valid = chapterFadeMatches(fade)
                    chapterFade = null
                    if (valid) fade.onComplete() else fade.onInvalidated()
                }
            }
        }
    }

    /** Explicit composition, independent of Android's child Z reordering. */
    private fun drawTurnPages(canvas: Canvas, turn: EpubTurnContext<EpubContentWebView>) {
        allWebViews().filterNot(turn::owns).forEach { drawChild(canvas, it, drawingTime) }
        canvas.drawColor(pageBackgroundColor)
        val offset = controller.getOffsetX()
        val horizontal = horizontalPageFrame(turn.direction, offset, width.toFloat(), turn.reverseAxis)
        val vertical = verticalPageFrame(turn.direction, offset, height.toFloat())
        fun position(page: EpubTurnPage<EpubContentWebView>): Pair<Float, Float> {
            val current = page === turn.current
            return if (transition == "scroll") {
                0f to if (current) vertical.currentY else if (turn.direction == PageAnimationController.Direction.NEXT) {
                    vertical.nextY
                } else vertical.previousY
            } else {
                (if (current) horizontal.currentX else if (turn.direction == PageAnimationController.Direction.NEXT) {
                    horizontal.nextX
                } else horizontal.previousX).roundToInt().toFloat() to 0f
            }
        }
        val (upperX, upperY) = position(turn.upper)
        fun draw(page: EpubTurnPage<EpubContentWebView>, underneath: Boolean) {
            val (x, y) = position(page)
            val save = canvas.save()
            canvas.clipRect(0, 0, width, height)
            if (underneath) canvas.clipOutRect(upperX, upperY, upperX + width, upperY + height)
            canvas.translate(x, y)
            canvas.clipRect(0, 0, width, height)
            canvas.drawColor(pageBackgroundColor)
            if (usesSnapshots) {
                val bitmap = when {
                    page === turn.current -> currentPage.pageBitmap
                    turn.direction == PageAnimationController.Direction.NEXT -> nextPage.pageBitmap
                    else -> previousPage.pageBitmap
                }
                if (bitmap != null && !bitmap.isRecycled) {
                    canvas.drawBitmap(bitmap, null, Rect(0, 0, width, height), null)
                }
            } else {
                // The sheets have disjoint clips, so transparent WebViews cannot
                // overlap. Keep their live viewport geometry instead of using a
                // software snapshot when a reader background image is present.
                if (backgroundImageView.visibility == View.VISIBLE) {
                    drawChild(canvas, backgroundImageView, drawingTime)
                }
                drawChild(canvas, page.view, drawingTime)
            }
            canvas.restoreToCount(save)
        }
        draw(turn.lower, underneath = true)
        draw(turn.upper, underneath = false)
        (controller as? SlidePageAnim)?.drawOverlay(canvas)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (oldw <= 0 || oldh <= 0 || (w == oldw && h == oldh)) return
        releaseHardwareCapture()
        controller.abortAnim()
        busyTouchStream = false
        clearBusyCurlGesture()
        resetAnimationOverlay()
        recyclePageBitmaps()
        previousReady = false
        nextReady = false
        invalidatePreloads("size")
    }

    override fun onDetachedFromWindow() {
        stopPageWork()
        super.onDetachedFromWindow()
    }

    var released = false
        private set
    private var releaseCompleted = false
    private val releaseCallbacks = mutableListOf<() -> Unit>()

    /** Detach now; destroy only after a window frame can no longer reference the views. */
    fun release(onComplete: () -> Unit = {}) {
        if (releaseCompleted) { onComplete(); return }
        releaseCallbacks += onComplete
        if (released) return
        released = true
        context.applicationContext.unregisterComponentCallbacks(memoryCallbacks)
        onPreloadViewCreated = null
        onWarmViewReleased = null
        val window = rootView
        val startedAt = SystemClock.elapsedRealtime()
        com.huangder.lumibooks.util.diagnostics.DiagnosticLoggerRegistry.logger?.log(
            category = "reader", event = "epub_release_started",
            attributes = mapOf("attached" to isAttachedToWindow, "hardware" to isHardwareAccelerated))
        val views = allWebViews().toList()
        views.forEach { it.beginRelease() }
        onPageCommit = null
        onManualNavigation = null
        onSlideLookaheadRequested = null
        onCurlFollowupRequested = null
        onUnpreparedChapterTurn = null
        onSlideVisualPageAdvanced = null
        onCurlLookahead = null
        onInvalidatePreloads = null
        onCapturedCenterTap = null
        onCapturedTapDirection = null
        stopPageWork()
        removeAllViews()
        invalidate()
        afterDetachedFrame(window) {
            views.forEach { it.destroy() }
            releaseCompleted = true
            com.huangder.lumibooks.util.diagnostics.DiagnosticLoggerRegistry.logger?.log(
                category = "reader", event = "epub_release_completed",
                durationMs = SystemClock.elapsedRealtime() - startedAt)
            val callbacks = releaseCallbacks.toList()
            releaseCallbacks.clear()
            callbacks.forEach { it() }
        }
    }

    private fun stopPageWork() {
        resumeReaderViewport?.let(::removeCallbacks)
        resumeReaderViewport = null
        releaseHardwareCapture()
        endLayoutPreview()
        chapterFade = null
        animate().cancel()
        ReaderPageTurnPerformance.cancel()
        bookmarkPullTracker.reset()
        controller.abortAnim()
        (controller as? CurlPageAnim)?.destroy()
        pendingSlideVisualDirection = PageAnimationController.Direction.NONE
        queuedSlideTurnDirection = PageAnimationController.Direction.NONE
        curlTurnSequencer.destroy()
        slideVisualPositionDirty = false
        busyTouchStream = false
        clearBusyCurlGesture()
        busySlideTouchStream = false
        clearPendingSlideInput()
        recyclePageBitmaps()
        bitmapLeases.destroy()
        preparedPages.clear()
        snapshotStamps.clear()
        pendingAppearanceSnapshots.clear()
        traceLoadingAt.clear()
        touchStreamActive = false
        clearWaitingGestureEvent()
        turnContext?.finishOnce()
        turnContext = null
        waitingForTarget = null
        waitingForPreparedActivePage = false
        repaginatedView = null
        overlayActive = false
    }

    private fun bindControllerCallbacks() {
        controller.onCanFlip = ::canFlip
        controller.onAnimationComplete = complete@{
            if (released) return@complete
            val turn = turnContext ?: return@complete
            if (!turn.finishOnce()) return@complete
            val direction = turn.direction
            curlTurnSequencer.idle()
            val target = turn.target.target
            val crossesChapter = target.chapterIndex != turn.current.target.chapterIndex
            EpubTurnTrace.log("turn_end", "out" to "flip", "dir" to direction.toTurnDelta(),
                "from" to turn.current.target.traceLabel(), "to" to target.traceLabel(),
                "cross" to if (crossesChapter) 1 else 0,
                "sinceStartMs" to SystemClock.uptimeMillis() - turnStartedAtMs,
                "frames" to turnFrameCount, "maxGapMs" to longestTurnFrameGapMs)
            if (BuildConfig.DEBUG && crossesChapter) {
                Log.d(PERFORMANCE_LOG_TAG,
                    "crossChapter turn=${turn.serial} from=${turn.current.target} to=$target " +
                        "animationMs=${SystemClock.uptimeMillis() - turnStartedAtMs} " +
                        "frames=$turnFrameCount maxFrameGapMs=$longestTurnFrameGapMs")
            }
            Log.d(
                "EpubCurlCommit",
                "complete dir=$direction current=$currentTarget target=$target " +
                    "previousReady=$previousReady nextReady=$nextReady"
            )
            pendingSlideVisualDirection = PageAnimationController.Direction.NONE
            // The role swap is the only work that must happen in the animation
            // completion callback.  Preparing another pair of adjacent chapters
            // here can synchronously call loadUrl/evaluateJavascript on the UI
            // thread and make the cross-chapter terminal frame hitch.
            val promotedPreparedTarget = supportsEpubPageRolePromotion(transition) &&
                advanceSlideRoles(direction, target, notifyLookahead = false)

            waitingForTarget = target
            waitingForPreparedActivePage = promotedPreparedTarget
            overlayActive = false
            hideAnimationPages()

            val targetView = if (promotedPreparedTarget) {
                activeWebView
            } else when (direction) {
                PageAnimationController.Direction.NEXT -> nextRoleView
                PageAnimationController.Direction.PREV -> previousRoleView
                PageAnimationController.Direction.NONE -> null
            }
            if (targetView == null) {
                resetAnimationOverlay()
                post(::startQueuedTurnIfReady)
                return@complete
            }

            activeWebView.translationX = 0f
            activeWebView.translationY = 0f
            activeWebView.scaleX = 1f
            activeWebView.scaleY = 1f
            activeWebView.translationZ = 2f
            activeWebView.alpha = 1f
            activeWebView.visibility = View.VISIBLE

            targetView.animate().cancel()
            targetView.translationX = 0f
            targetView.translationY = 0f
            targetView.scaleX = 1f
            targetView.scaleY = 1f
            targetView.translationZ = 4f
            targetView.alpha = 1f
            targetView.visibility = View.VISIBLE
            targetView.bringToFront()

            dispatchPromotedPageCommit(
                direction = direction,
                target = target,
                targetView = targetView,
                deferToNextFrame = crossesChapter
            )
            slideVisualPositionDirty = false
            lastSlideVisualDirection = PageAnimationController.Direction.NONE
            invalidate()
        }
    }

    private fun canFlip(direction: PageAnimationController.Direction): Boolean = !awaitingRepagination && when (direction) {
        PageAnimationController.Direction.NEXT -> nextReady && isAdjacentTarget(direction, nextTarget) &&
            preparedPageMatches(nextRoleView, nextTarget)
        PageAnimationController.Direction.PREV -> previousReady && isAdjacentTarget(direction, previousTarget) &&
            preparedPageMatches(previousRoleView, previousTarget)
        PageAnimationController.Direction.NONE -> false
    }

    private fun isAdjacentTarget(direction: PageAnimationController.Direction, target: EpubPageTarget?): Boolean {
        target ?: return false
        return when (direction) {
            PageAnimationController.Direction.NEXT -> if (currentTarget.pageIndex + 1 < currentPageCount) {
                target == currentTarget.copy(pageIndex = currentTarget.pageIndex + 1)
            } else target == EpubPageTarget(currentTarget.chapterIndex + 1, 0)
            PageAnimationController.Direction.PREV -> if (currentTarget.pageIndex > 0) {
                target == currentTarget.copy(pageIndex = currentTarget.pageIndex - 1)
            } else target.chapterIndex == currentTarget.chapterIndex - 1 && target.pageIndex == previousPageCount - 1
            PageAnimationController.Direction.NONE -> false
        }
    }

    /** Reuse the stable current chapter; its duplicate WebView is only needed for animation. */
    private fun tryTurnInRepaginatedChapter(direction: PageAnimationController.Direction): Boolean {
        val view = activeWebView
        val lifecycle = view.documentLifecycle
        if (released || !nativePagingEnabled || awaitingRepagination || repaginatedView !== view ||
            repaginatedGeneration != lifecycle.configurationGeneration ||
            !lifecycle.isStable(lifecycle.configurationGeneration, lifecycle.layoutRevision) ||
            direction == PageAnimationController.Direction.NONE || canFlip(direction) ||
            overlayActive || waitingForTarget != null || pagingGesture || touchStreamActive ||
            chapterFade != null || controller.isRunning || controller.isDragging
        ) return false
        val page = currentTarget.pageIndex + direction.toTurnDelta()
        if (page !in 0 until currentPageCount) return false
        val target = currentTarget.copy(pageIndex = page)
        val generation = lifecycle.configurationGeneration
        val revision = lifecycle.layoutRevision
        val pageGeneration = curlPageGeneration
        waitingForTarget = target
        waitingForPreparedActivePage = false
        EpubTurnTrace.log("reflow_direct_turn", "from" to currentTarget.traceLabel(), "to" to target.traceLabel())
        view.evaluateJavascript(
            "(function(){if(!window.LumiReader)return false;window.LumiReader.goToPage($page);return true;})();"
        ) { result ->
            if (result == "true" || released || activeWebView !== view ||
                !lifecycle.isCurrent(generation, revision) || curlPageGeneration != pageGeneration ||
                waitingForTarget != target
            ) return@evaluateJavascript
            // A missing script can recover through the normal neighbour preparation.
            waitingForTarget = null
            repaginatedView = null
            post { turnFromTap(direction.toTurnDelta()) }
        }
        return true
    }

    private fun pageIdentity(view: EpubContentWebView, target: EpubPageTarget, request: Int) =
        EpubTurnPage(view, target, view.documentLifecycle.configurationGeneration,
            view.documentLifecycle.layoutRevision, request)

    private fun preparedPageMatches(view: EpubContentWebView?, target: EpubPageTarget?): Boolean {
        view ?: return false
        val prepared = preparedPages[view] ?: return false
        return prepared.target == target && prepared.generation == view.documentLifecycle.configurationGeneration &&
            prepared.revision == view.documentLifecycle.layoutRevision &&
            (!usesSnapshots || snapshotMatches(view, target))
    }

    private fun targetFor(direction: PageAnimationController.Direction): EpubPageTarget? =
        when (direction) {
            PageAnimationController.Direction.NEXT -> nextTarget
            PageAnimationController.Direction.PREV -> previousTarget
            PageAnimationController.Direction.NONE -> null
        }

    private fun hasFlipTarget(direction: PageAnimationController.Direction): Boolean = when (direction) {
        PageAnimationController.Direction.NEXT -> nextTarget != null
        PageAnimationController.Direction.PREV -> previousTarget != null
        PageAnimationController.Direction.NONE -> false
    }

    /** Final page of the final chapter, with a measured page count. */
    private fun isAtBookEnd(): Boolean =
        !awaitingRepagination && onBookEnd != null && onHasPotentialTurn != null && currentPageCount > 0 &&
            !hasPotentialTurn(PageAnimationController.Direction.NEXT)

    /** Finger travel along the forward reading direction since touch-down. */
    private fun forwardDistance(event: MotionEvent): Float = if (transition == "scroll") {
        touchStreamDownY - event.y
    } else {
        val dx = event.x - touchStreamDownX
        if (reverseAxis) dx else -dx
    }

    /**
     * The host captures a forward swipe on the last page but has no page to turn to.
     * Report it so the finish page can follow the finger like a normal page.
     */
    private fun trackBookEndPull(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()
                val distance = forwardDistance(event)
                if (!bookEndPulling) {
                    if (!capturedSlideTouchStream || pagingGesture || !isAtBookEnd()) return
                    val dx = abs(event.x - touchStreamDownX)
                    val dy = abs(event.y - touchStreamDownY)
                    val alongAxis = if (transition == "scroll") dy > dx else dx > dy
                    if (distance < slop || !alongAxis) return
                    bookEndPulling = true
                }
                onBookEndPull?.invoke((distance - slop).coerceAtLeast(0f))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (bookEndPulling) {
                bookEndPulling = false
                onBookEndPullEnd?.invoke(event.actionMasked == MotionEvent.ACTION_CANCEL)
            }
        }
    }

    private fun hasPotentialTurn(direction: PageAnimationController.Direction): Boolean {
        val delta = direction.toTurnDelta()
        return delta != 0 && onHasPotentialTurn?.invoke(
            delta,
            currentTarget,
            currentPageCount
        ) == true
    }

    private fun horizontalGestureDelta(startX: Float, endX: Float): Float =
        controller.horizontalGestureX(endX) - controller.horizontalGestureX(startX)

    private fun tryBeginSlideGesture(event: MotionEvent): Boolean {
        val deltaX = horizontalGestureDelta(touchStartX, event.x)
        val dx = abs(deltaX)
        val dy = abs(event.y - touchStartY)
        val elapsed = event.eventTime - touchDownTime
        // 4px 阈值会把轻点链接时的正常手指抖动误判为翻页手势并取消 WebView 点击。
        // Keep link-tap jitter below 12px. Curl additionally requires horizontal dominance.
        val pageIntent = when (transition) {
            "curl" -> isCurlSwipeIntent(event.x - touchStartX, event.y - touchStartY)
            "scroll" -> dy > dx
            else -> dx > dy * 0.3f
        }
        val axisDistance = if (transition == "scroll") dy else dx
        // A selection created during this stroke owns the rest of it (drag to extend),
        // even when WebView selected the word before the 500 ms window closed.
        if (axisDistance <= BUSY_TAP_MOVE_LIMIT_PX || !pageIntent ||
            activeWebView.hasSelectionUi() && (elapsed >= 500L || !selectionUiAtTouchDown)
        ) {
            return capturedSlideTouchStream
        }
        val direction = if (transition == "scroll") {
            if (event.y < touchStartY) {
                PageAnimationController.Direction.NEXT
            } else {
                PageAnimationController.Direction.PREV
            }
        } else {
            epubPageDirectionForHorizontalDelta(
                deltaX = deltaX,
                reverseAxis = reverseAxis
            )
        }
        onManualNavigation?.invoke()
        if (awaitingRepagination) {
            waitingGestureDirection = direction
            rememberWaitingGesture(event)
            cancelChildTouch(event)
            return true
        }
        if (transition == "curl" && (hasFlipTarget(direction) || hasPotentialTurn(direction))) {
            if (canFlip(direction) && prepareAnimationPages(direction)) {
                beginPagingGesture(event)
            } else {
                beginBusyCurlGesture(event, direction)
                cancelChildTouch(event)
                if (!canFlip(direction)) requestUnpreparedTurnTarget(direction)
            }
            return true
        }
        if (!canFlip(direction)) {
            if (hasFlipTarget(direction)) {
                waitingGestureDirection = direction
                rememberWaitingGesture(event)
                capturedSlideTouchStream = false
                cancelChildTouch(event)
                targetFor(direction)?.let { target ->
                    val slot = if (direction == PageAnimationController.Direction.NEXT) {
                        PreloadSlot.NEXT
                    } else {
                        PreloadSlot.PREVIOUS
                    }
                    onSlideLookaheadRequested?.invoke(slot, target)
                }
                return true
            }
            if (hasPotentialTurn(direction)) {
                // Request a missing neighbour, then use the normal waiting gesture
                // path so releasing below the flip threshold still cancels the turn.
                // queueSlideTurn only computes the target here; earlier queued inputs stay.
                val earlierQueue = queuedSlideTurn
                val earlierSteps = extraQueuedSlideSteps
                queueSlideTurn(direction)
                val queuedTarget = queuedSlideTurn?.takeIf {
                    it.source == currentTarget && it.direction == direction.toTurnDelta()
                }?.target
                queuedSlideTurn = earlierQueue
                extraQueuedSlideSteps = earlierSteps
                waitingGestureDirection = direction
                rememberWaitingGesture(event)
                capturedSlideTouchStream = false
                cancelChildTouch(event)
                if (queuedTarget != null) {
                    val slot = if (direction == PageAnimationController.Direction.NEXT) {
                        PreloadSlot.NEXT
                    } else {
                        PreloadSlot.PREVIOUS
                    }
                    onSlideLookaheadRequested?.invoke(slot, queuedTarget)
                }
                return true
            }
            queuedSlideTurn = null
            capturedSlideTouchStream = true
            cancelChildTouch(event)
            return true
        }
        if (!prepareAnimationPages(direction = direction)) return true
        capturedSlideTouchStream = false
        beginPagingGesture(event)
        return true
    }

    private fun rememberWaitingGesture(event: MotionEvent) {
        clearWaitingGestureEvent()
        waitingGestureEvent = MotionEvent.obtain(event)
    }

    private fun clearWaitingGestureEvent() {
        waitingGestureEvent?.recycle()
        waitingGestureEvent = null
    }

    private fun resumeWaitingGestureIfReady() {
        val event = waitingGestureEvent ?: return
        val direction = waitingGestureDirection
        if (direction == PageAnimationController.Direction.NONE || !canFlip(direction)) return
        if (!prepareAnimationPages(direction)) return
        waitingGestureDirection = PageAnimationController.Direction.NONE
        beginPagingGesture(event)
        clearWaitingGestureEvent()
        postInvalidateOnAnimation()
    }

    private fun holdSlideTerminalFrameForSwipe(event: MotionEvent): Boolean {
        val pendingTarget = when (pendingSlideVisualDirection) {
            PageAnimationController.Direction.NEXT -> frozenNextTarget
            PageAnimationController.Direction.PREV -> frozenPreviousTarget
            PageAnimationController.Direction.NONE -> null
        } ?: return false
        if (!controller.holdRunningFlipAtEnd()) return false

        slideTerminalFramePending = true
        slideTerminalHandoffPosted = false
        pendingSlideTouchActive = true
        pendingSlideEventTime = event.eventTime
        pendingSlideEventX = event.x
        pendingSlideEventY = event.y
        pendingSlideMetaState = event.metaState
        busySlideTouchStream = false
        postInvalidateOnAnimation()
        return true
    }

    private fun capturePendingSlideSwipe(event: MotionEvent) {
        pendingSlideEventTime = event.eventTime
        pendingSlideEventX = event.x
        pendingSlideEventY = event.y
        pendingSlideMetaState = event.metaState
        if (event.actionMasked == MotionEvent.ACTION_UP ||
            event.actionMasked == MotionEvent.ACTION_CANCEL
        ) {
            pendingSlideTouchActive = false
        }
    }

    private fun finishSlideTerminalSwipeHandoff() {
        if (!slideTerminalFramePending) return
        val direction = pendingSlideVisualDirection
        val target = when (direction) {
            PageAnimationController.Direction.NEXT -> frozenNextTarget
            PageAnimationController.Direction.PREV -> frozenPreviousTarget
            PageAnimationController.Direction.NONE -> null
        }
        val continueTouch = pendingSlideTouchActive
        val downTime = pendingSlideDownTime
        val downX = pendingSlideDownX
        val downY = pendingSlideDownY
        val eventTime = pendingSlideEventTime
        val eventX = pendingSlideEventX
        val eventY = pendingSlideEventY
        val metaState = pendingSlideMetaState
        val crossesChapter = target != null && isCrossChapterPageTurn(currentTarget, target)

        val promoted = advancePendingSlideVisualTurn()
        controller.abortAnim()
        clearSlideTerminalState()
        resetAnimationOverlay()
        if (!promoted) return
        if (crossesChapter) commitDirtySlideVisualPosition()
        if (!continueTouch) {
            post(::commitDirtySlideVisualPosition)
            return
        }

        touchStartX = downX
        touchStartY = downY
        touchDownTime = downTime
        pagingGesture = false
        waitingGestureDirection = PageAnimationController.Direction.NONE
        capturedSlideTouchStream = true
        if (eventTime > downTime) {
            val move = MotionEvent.obtain(
                downTime,
                eventTime,
                MotionEvent.ACTION_MOVE,
                eventX,
                eventY,
                metaState
            )
            try {
                tryBeginSlideGesture(move)
            } finally {
                move.recycle()
            }
        }
    }

    private fun isCapturedSlideTap(event: MotionEvent): Boolean =
        event.eventTime - pendingSlideDownTime < 300L &&
            abs(event.x - pendingSlideDownX) <= BUSY_TAP_MOVE_LIMIT_PX &&
            abs(event.y - pendingSlideDownY) < 50f

    private fun capturedTapDirection(x: Float, y: Float): PageAnimationController.Direction =
        when (onCapturedTapDirection?.invoke(x, y) ?: 0) {
            1 -> PageAnimationController.Direction.NEXT
            -1 -> PageAnimationController.Direction.PREV
            else -> PageAnimationController.Direction.NONE
        }

    private fun clearPendingSlideInput() {
        clearSlideTerminalState()
        busySlideTouchStream = false
        capturedSlideTouchStream = false
    }

    private fun clearSlideTerminalState() {
        slideTerminalFramePending = false
        slideTerminalHandoffPosted = false
        pendingSlideTouchActive = false
    }

    private fun cancelChildTouch(source: MotionEvent) {
        val cancel = MotionEvent.obtain(source).apply { action = MotionEvent.ACTION_CANCEL }
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    private fun beginPagingGesture(event: MotionEvent) {
        if (EpubTurnTrace.enabled) {
            gestureTrace.moved(SystemClock.uptimeMillis())
            traceTurnStart("swipe")
        }
        // A drag against the queued direction cancels the queue; a drag with it keeps the
        // queued steps, which continue from the page the drag lands on.
        val draggedDirection = turnContext?.direction?.toTurnDelta()
        queuedSlideTurn?.let { queued ->
            if (draggedDirection != null && queued.direction != draggedDirection) {
                EpubTurnTrace.log("queue_drop", "why" to "reversed", "target" to queued.target.traceLabel())
                queuedSlideTurn = null
            }
        }
        bookmarkPullTracker.reset()
        pagingGesture = true
        overlayActive = true
        cancelChildTouch(event)
        val down = MotionEvent.obtain(
            touchDownTime,
            touchDownTime,
            MotionEvent.ACTION_DOWN,
            touchStartX,
            touchStartY,
            event.metaState
        )
        controller.onTouchEvent(down)
        down.recycle()
        controller.confirmPageGesture()
        dispatchMappedEvent(event)
        if (transition == "curl") onCurlLookahead?.invoke()
    }

    private fun startAutomaticTurn(
        direction: PageAnimationController.Direction,
        reuseCurrentCurlSnapshot: Boolean = false,
        expedited: Boolean = false,
        traceSource: String = "tap",
        deferredSwipe: DeferredCurlSwipe? = null
    ): Boolean {
        if (!canFlip(direction) ||
            !prepareAnimationPages(direction, reuseCurrentCurlSnapshot)
        ) return false
        traceTurnStart(traceSource)
        targetFor(direction)?.let { target ->
            ReaderPageTurnPerformance.beginIntent(
                preloaded = true,
                crossChapter = target.chapterIndex != currentTarget.chapterIndex
            )
            ReaderPageTurnPerformance.markVisualStarted()
        }
        overlayActive = true
        when (val current = controller) {
            is CurlPageAnim -> {
                val started = if (deferredSwipe == null) {
                    current.startFromTap(direction, expedited = expedited)
                } else {
                    current.startFromDeferredSwipe(direction, deferredSwipe, expedited)
                }
                if (!started) {
                    resetAnimationOverlay()
                    return false
                }
            }
            is WavePageAnim -> current.startFromTap(direction)
            is SlidePageAnim -> current.startFromTap(direction)
            is ScrollPageAnim -> current.startFromTap(direction)
        }
        if (supportsEpubPageRolePromotion(transition)) recordPreparedTurn(direction)
        if (controller is CurlPageAnim) curlTurnSequencer.settling()
        invalidate()
        return true
    }

    private fun recordPreparedTurn(direction: PageAnimationController.Direction) {
        pendingSlideVisualDirection = direction
        val destination = when (direction) {
            PageAnimationController.Direction.NEXT -> frozenNextTarget
            PageAnimationController.Direction.PREV -> frozenPreviousTarget
            PageAnimationController.Direction.NONE -> null
        } ?: return
        if (transition == "curl") {
            if (!controller.isCompletingTurn) return
            onCurlLookahead?.invoke()
        }
        if (isCrossChapterPageTurn(currentTarget, destination)) return
        val destinationPageCount = when (direction) {
            PageAnimationController.Direction.NEXT -> nextPageCount
            PageAnimationController.Direction.PREV -> previousPageCount
            PageAnimationController.Direction.NONE -> 0
        }
        val lookahead = slideLookaheadFromDestination(
            destination = destination,
            destinationPageCount = destinationPageCount,
            direction = direction.toTurnDelta()
        ) ?: return
        val stagingSlot = if (direction == PageAnimationController.Direction.NEXT) {
            PreloadSlot.PREVIOUS
        } else {
            PreloadSlot.NEXT
        }
        val turn = turnContext ?: return
        post {
            if (turnContext === turn && pendingSlideVisualDirection == direction) {
                if (transition == "curl") {
                    onCurlFollowupRequested?.invoke(stagingSlot, lookahead)
                } else {
                    onSlideLookaheadRequested?.invoke(stagingSlot, lookahead)
                }
            }
        }
    }

    private fun traceState(): String = when {
        chapterFade != null -> "fade"
        waitingForTarget != null -> "handoff"
        overlayActive || controller.isRunning || controller.isDragging -> "anim"
        else -> "idle"
    }

    private fun traceTurnStart(source: String) {
        if (!EpubTurnTrace.enabled) return
        val turn = turnContext ?: return
        EpubTurnTrace.log("turn_start", "src" to source, "dir" to turn.direction.toTurnDelta(),
            "from" to turn.current.target.traceLabel(), "to" to turn.target.target.traceLabel(),
            "cross" to if (isCrossChapterPageTurn(turn.current.target, turn.target.target)) 1 else 0,
            "wv" to turn.target.view.traceId)
    }

    /**
     * Keep one pending turn for repeated taps while a page animates or loads.
     * Each additional committed swipe in the same direction adds a step.
     */
    private fun markSlideTargetWait() {
        if (slideTargetWaitStartedAtMs == 0L) slideTargetWaitStartedAtMs = SystemClock.uptimeMillis()
    }

    private fun queuePendingSlideTurn(
        direction: PageAnimationController.Direction,
        source: String,
        isSwipe: Boolean = false
    ) {
        if (awaitingRepagination) {
            turnAfterRepagination = direction.toTurnDelta()
            return
        }
        if (queuedSlideTurn?.direction != direction.toTurnDelta()) {
            queueSlideTurn(direction)
        } else if (isSwipe) {
            extraQueuedSlideSteps = (extraQueuedSlideSteps + 1).coerceAtMost(MAX_QUEUED_SLIDE_TURNS - 1)
        }
        queuedSlideInputAtMs = SystemClock.uptimeMillis()
        EpubTurnTrace.log("queue", "src" to source, "dir" to direction.toTurnDelta(),
            "target" to queuedSlideTurn?.target.traceLabel(), "steps" to
                (if (queuedSlideTurn != null) 1 + extraQueuedSlideSteps else 0),
            "state" to traceState(), "ready" to if (canFlip(direction)) 1 else 0)
    }

    private fun traceGestureBefore(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gestureTrace.down(event.eventTime, event.x, event.y)
                gestureIntentPending = false
                if (activeWebView.hasSelectionUi()) gestureTrace.fields += "path" to "selection"
            }
            MotionEvent.ACTION_MOVE -> {
                if (!gestureTrace.move(event.eventTime, event.x, event.y, vertical = transition == "scroll")) return
                gestureIntentPending = true
                val direction = if (transition == "scroll") {
                    if (gestureTrace.deltaY < 0f) PageAnimationController.Direction.NEXT
                    else PageAnimationController.Direction.PREV
                } else {
                    epubPageDirectionForHorizontalDelta(gestureTrace.deltaX, reverseAxis)
                }
                gestureTrace.fields += listOf(
                    "dir" to direction.toTurnDelta(),
                    "state" to traceState(),
                    "ready" to if (canFlip(direction)) 1 else 0,
                    "from" to currentTarget.traceLabel(),
                    "to" to targetFor(direction).traceLabel(),
                    "transition" to transition
                )
            }
        }
    }

    private fun traceGestureAfter(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_MOVE && gestureIntentPending) {
            gestureIntentPending = false
            if (gestureTrace.fields.none { it.first == "path" }) {
                gestureTrace.fields += "path" to when {
                    systemBackGestureSuppressed -> "system_back"
                    pagingGesture -> "follow"
                    waitingGestureDirection != PageAnimationController.Direction.NONE -> "wait_target"
                    busyTouchStream -> "busy_curl"
                    busySlideTouchStream || slideTerminalFramePending -> "busy_slide"
                    suppressTouchStream -> "swallowed"
                    capturedSlideTouchStream -> "captured_no_turn"
                    else -> "child"
                }
            }
        }
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            gestureTrace.finish(event.eventTime, event.actionMasked == MotionEvent.ACTION_CANCEL)?.let { fields ->
                EpubTurnTrace.log("swipe", *fields.toTypedArray())
            }
        }
    }

    private fun queueSlideTurn(direction: PageAnimationController.Direction) {
        queuedSlideTurn = null
        if (direction == PageAnimationController.Direction.NONE || released) return
        val source = turnContext?.takeIf { overlayActive && controller.isCompletingTurn }
            ?.target?.target ?: waitingForTarget ?: currentTarget
        val count = if (source == currentTarget) currentPageCount else when (source) {
            nextTarget -> nextPageCount
            previousTarget -> previousPageCount
            else -> currentPageCount
        }
        val delta = direction.toTurnDelta()
        if (onHasPotentialTurn?.invoke(delta, source, count) == false) return
        val target = when {
            delta > 0 && source.pageIndex + 1 < count -> source.copy(pageIndex = source.pageIndex + 1)
            delta < 0 && source.pageIndex > 0 -> source.copy(pageIndex = source.pageIndex - 1)
            delta > 0 -> EpubPageTarget(source.chapterIndex + 1, 0)
            source.chapterIndex > 0 -> EpubPageTarget(source.chapterIndex - 1, Int.MAX_VALUE)
            else -> return
        }
        queuedSlideTurn = EpubQueuedTurn(source, target,
            curlPageGeneration + if (source != currentTarget) 1 else 0, delta)
    }

    private fun queueCurlTurn(
        direction: PageAnimationController.Direction,
        expedited: Boolean = true,
        deferredSwipe: DeferredCurlSwipe? = null
    ) {
        val input = if (deferredSwipe == null) CurlTurnInput.TAP else CurlTurnInput.SWIPE
        EpubTurnTrace.log("queue", "src" to "curl_" + input.name.lowercase(), "dir" to direction.toTurnDelta(),
            "state" to traceState(), "ready" to if (canFlip(direction)) 1 else 0,
            "steps" to curlTurnSequencer.pendingSteps)
        curlTurnSequencer.offer(
            direction = direction,
            input = input,
            expedited = expedited,
            pageGeneration = curlPageGeneration,
            nowMs = SystemClock.uptimeMillis(),
            deferredSwipe = deferredSwipe
        )
        if (curlTurnSequencer.peekTurn() != null) (controller as? CurlPageAnim)?.expediteRunningFlip()
    }

    private fun startQueuedTurnIfReady() {
        if (released || awaitingRepagination) return
        startQueuedSlideTurnIfReady()
        startQueuedCurlTurnIfReady()
    }

    private fun startQueuedSlideTurnIfReady() {
        if (released) return
        if ((!isLiveEpubPageTransition(transition) && transition != "wave") || overlayActive || slideTerminalFramePending ||
            waitingForTarget != null ||
            pagingGesture || controller.isRunning ||
            controller.isDragging
        ) return
        if (touchStreamActive) return
        val direction = queuedSlideTurnDirection
        if (direction == PageAnimationController.Direction.NONE) {
            slideTargetWaitStartedAtMs = 0L
            return
        }
        var queued = queuedSlideTurn ?: return
        if (SystemClock.uptimeMillis() - queuedSlideInputAtMs > QUEUED_SLIDE_TURN_EXPIRY_MS) {
            EpubTurnTrace.log("queue_drop", "why" to "expired", "target" to queued.target.traceLabel(),
                "steps" to 1 + extraQueuedSlideSteps)
            queuedSlideTurn = null
            return
        }
        if (queued.source != currentTarget || queued.generation != curlPageGeneration) {
            // The page moved under the queue (a live drag or an earlier queued step).
            // Remaining same-direction steps continue from the page now on screen.
            val steps = extraQueuedSlideSteps
            EpubTurnTrace.log("queue_rebase", "from" to queued.source.traceLabel(),
                "current" to currentTarget.traceLabel(), "steps" to 1 + steps)
            queueSlideTurn(direction)
            queued = queuedSlideTurn ?: return
            extraQueuedSlideSteps = steps
        }
        if (tryTurnInRepaginatedChapter(direction)) {
            val remaining = extraQueuedSlideSteps
            queuedSlideTurn = null
            if (remaining > 0) {
                queueSlideTurn(direction)
                extraQueuedSlideSteps = remaining - 1
                queuedSlideInputAtMs = SystemClock.uptimeMillis()
            }
            return
        }
        if (!hasFlipTarget(direction)) {
            // Right after a chapter commit the neighbour slot is still being assigned.
            if (!hasPotentialTurn(direction)) {
                queuedSlideTurnDirection = PageAnimationController.Direction.NONE
            } else {
                markSlideTargetWait()
                requestUnpreparedTurnTarget(direction)
            }
            return
        }
        if (!canFlip(direction)) {
            markSlideTargetWait()
            requestUnpreparedTurnTarget(direction)
            return
        }
        // A ready slot for another page means its preload is about to be replaced; wait for it.
        if (!queued.accepts(currentTarget, curlPageGeneration, targetFor(direction))) return
        val now = SystemClock.uptimeMillis()
        val staleBacklog = isEpubTurnBacklogStale(slideTargetWaitStartedAtMs, now)
        slideTargetWaitStartedAtMs = 0L
        if (staleBacklog && extraQueuedSlideSteps > 0) {
            EpubTurnTrace.log("queue_drop", "why" to "stale_backlog", "target" to queued.target.traceLabel(),
                "dropped" to extraQueuedSlideSteps)
            extraQueuedSlideSteps = 0
        }
        val remaining = extraQueuedSlideSteps
        queuedSlideTurnDirection = PageAnimationController.Direction.NONE
        EpubTurnTrace.log("queue_start", "target" to queued.target.traceLabel(),
            "queuedMs" to now - queuedSlideInputAtMs, "remaining" to remaining)
        if (!startAutomaticTurn(direction, traceSource = "queued")) {
            queuedSlideTurn = queued
            extraQueuedSlideSteps = remaining
            return
        }
        if (remaining > 0) {
            queueSlideTurn(direction)
            if (queuedSlideTurn != null) {
                extraQueuedSlideSteps = remaining - 1
                // Progress restarts the expiry clock; only a stalled queue expires.
                queuedSlideInputAtMs = SystemClock.uptimeMillis()
            }
        }
    }

    private fun startQueuedCurlTurnIfReady() {
        if (released || awaitingRepagination || transition != "curl" || overlayActive || waitingForTarget != null ||
            pagingGesture || controller.isRunning || controller.isDragging
        ) return
        curlTurnSequencer.discardStaleBurstTaps(SystemClock.uptimeMillis())
        val pending = curlTurnSequencer.peekTurn() ?: run {
            curlTargetWaitStartedAtMs = 0L
            return
        }
        val direction = pending.direction
        if (busyTouchStream && (!busyCurlGestureClaimed || busyCurlGestureDirection != direction)) return
        if (!hasPotentialTurn(direction) && !canFlip(direction)) {
            curlTurnSequencer.clear()
            return
        }
        if (!canFlip(direction)) {
            if (curlTargetWaitStartedAtMs == 0L) curlTargetWaitStartedAtMs = SystemClock.uptimeMillis()
            curlTurnSequencer.waitingForTarget()
            requestUnpreparedTurnTarget(direction)
            scheduleCurlTurnFallback(pending)
            return
        }
        val staleBacklog = isEpubTurnBacklogStale(curlTargetWaitStartedAtMs, SystemClock.uptimeMillis())
        curlTargetWaitStartedAtMs = 0L
        val turn = curlTurnSequencer.pollTurn()
        if (staleBacklog && curlTurnSequencer.peekTurn() != null) {
            // 卡住期间累计的同向输入不再连播；第一步已经给了用户反馈。
            EpubTurnTrace.log("queue_drop", "why" to "stale_backlog", "dropped" to curlTurnSequencer.pendingSteps)
            curlTurnSequencer.clear()
        }
        val expedited = turn.expedited || curlTurnSequencer.pendingSteps != 0
        if (!startAutomaticTurn(
                direction = turn.direction,
                reuseCurrentCurlSnapshot = true,
                expedited = expedited,
                traceSource = if (turn.deferredSwipe == null) "queued_curl" else "queued_curl_swipe",
                deferredSwipe = turn.deferredSwipe
            )
        ) {
            curlTurnSequencer.restore(turn)
            scheduleCurlTurnFallback(turn)
        }
    }

    /** Ask for the neighbour without touching the visible document or consuming input. */
    private fun requestUnpreparedTurnTarget(direction: PageAnimationController.Direction) {
        if (!hasPotentialTurn(direction)) return
        val delta = direction.toTurnDelta()
        val target = when {
            delta > 0 && currentTarget.pageIndex + 1 < currentPageCount ->
                currentTarget.copy(pageIndex = currentTarget.pageIndex + 1)
            delta < 0 && currentTarget.pageIndex > 0 ->
                currentTarget.copy(pageIndex = currentTarget.pageIndex - 1)
            delta > 0 -> EpubPageTarget(currentTarget.chapterIndex + 1, 0)
            else -> EpubPageTarget(currentTarget.chapterIndex - 1, Int.MAX_VALUE)
        }
        val slot = if (delta > 0) PreloadSlot.NEXT else PreloadSlot.PREVIOUS
        if (transition == "curl") {
            val request = currentTarget to target
            if (requestedCurlTarget == request && preloadTarget(slot)?.chapterIndex == target.chapterIndex) return
            requestedCurlTarget = request
        }
        onSlideLookaheadRequested?.invoke(slot, target)
    }

    /** A failed preload recovers through staged chapter navigation, keeping the old page. */
    private fun scheduleCurlTurnFallback(turn: QueuedCurlTurn) {
        if (curlFallbackTurn === turn) return
        curlFallbackTurn = turn
        val direction = turn.direction
        val source = currentTarget
        val token = ++curlFallbackToken
        postDelayed({
            if (token != curlFallbackToken) return@postDelayed
            curlFallbackTurn = null
            curlTurnSequencer.discardStaleBurstTaps(SystemClock.uptimeMillis())
            if (released || transition != "curl" || awaitingRepagination || currentTarget != source ||
                curlTurnSequencer.peekTurn() !== turn
            ) return@postDelayed
            val idle = !overlayActive && waitingForTarget == null && !pagingGesture &&
                !busyTouchStream && !controller.isRunning && !controller.isDragging
            // 预加载还在持续推进时就继续等，别和正常的"目标页准备好"抢时间。
            val sincePreloadActivity =
                android.os.SystemClock.uptimeMillis() - lastPreloadActivityAtMs
            if (sincePreloadActivity < CURL_TURN_FALLBACK_DELAY_MS) {
                scheduleCurlTurnFallback(turn)
                return@postDelayed
            }
            if (!shouldFallBackToDirectCurlTurn(
                    turnPending = true,
                    idle = idle,
                    waitingForTarget = waitingForTarget != null,
                    targetReady = canFlip(direction) && snapshotMatches(activeWebView, currentTarget),
                    potentialTurn = hasPotentialTurn(direction)
                )
            ) return@postDelayed
            val view = activeWebView
            android.util.Log.w(
                "EpubPageTurnHost",
                "curl target never became ready, turning directly dir=$direction"
            )
            EpubTurnTrace.log("curl_fallback", "dir" to direction.toTurnDelta(), "from" to currentTarget.traceLabel())
            val crossesChapter = if (direction == PageAnimationController.Direction.NEXT) {
                currentTarget.pageIndex + 1 >= currentPageCount
            } else {
                currentTarget.pageIndex == 0
            }
            if (crossesChapter) {
                curlTurnSequencer.clear()
                onUnpreparedChapterTurn?.invoke(direction.toTurnDelta())
                return@postDelayed
            }
            curlTurnSequencer.pollTurn()
            val target = source.copy(pageIndex = source.pageIndex + direction.toTurnDelta())
            waitingForTarget = target
            val fallbackGeneration = curlPageGeneration
            fun releaseFailedFallback() {
                if (activeWebView === view && curlPageGeneration == fallbackGeneration && waitingForTarget == target) {
                    waitingForTarget = null
                    curlTurnSequencer.clear()
                }
            }
            view.evaluateJavascript(
                "!!(window.LumiReader&&(window.LumiReader.goToPage(${target.pageIndex}),true));"
            ) { result ->
                if (result != "true") releaseFailedFallback()
            }
            postDelayed(::releaseFailedFallback, CURL_TURN_FALLBACK_DELAY_MS)
        }, CURL_TURN_FALLBACK_DELAY_MS)
    }

    private fun advancePendingSlideVisualTurn(): Boolean {
        val direction = pendingSlideVisualDirection
        val target = when (direction) {
            PageAnimationController.Direction.NEXT -> frozenNextTarget
            PageAnimationController.Direction.PREV -> frozenPreviousTarget
            PageAnimationController.Direction.NONE -> null
        } ?: return false
        pendingSlideVisualDirection = PageAnimationController.Direction.NONE
        return advanceSlideRoles(direction, target)
    }

    private fun advanceSlideRoles(
        direction: PageAnimationController.Direction,
        target: EpubPageTarget,
        notifyLookahead: Boolean = true
    ): Boolean {
        clearChapterHandoffFrame()
        val oldPreviousView = previousRoleView
        val oldActiveView = activeRoleView
        val oldNextView = nextRoleView
        val oldCurrentTarget = currentTarget
        val oldCurrentPageCount = currentPageCount
        var promotedPageCount = currentPageCount

        when (direction) {
            PageAnimationController.Direction.NEXT -> {
                val promotedView = oldNextView ?: return false
                val stagedTarget = previousTarget
                val stagedReady = previousReady
                val stagedGeneration = previousGeneration
                val stagedBitmap = previousPreparedBitmap
                val stagedPageCount = previousPageCount
                val promotedBitmap = nextPreparedBitmap
                promotedPageCount = nextPageCount

                previousRoleView = oldActiveView
                activeRoleView = promotedView
                nextRoleView = oldPreviousView
                previousTarget = oldCurrentTarget
                previousReady = true
                previousPageCount = oldCurrentPageCount
                previousGeneration = nextGeneration
                previousPreparedBitmap = currentBitmap
                currentBitmap = promotedBitmap
                currentBitmapTarget = target

                val expectedNext = target.pageIndex + 1
                val stagingMatches = expectedNext < promotedPageCount &&
                    stagedTarget == EpubPageTarget(target.chapterIndex, expectedNext)
                nextTarget = stagedTarget.takeIf { stagingMatches }
                nextReady = stagedReady && stagingMatches
                nextPageCount = stagedPageCount.takeIf { stagingMatches } ?: 1
                nextGeneration = stagedGeneration
                nextPreparedBitmap = stagedBitmap.takeIf { stagingMatches }
                if (!stagingMatches) bitmapLeases.retire(stagedBitmap)
            }
            PageAnimationController.Direction.PREV -> {
                val promotedView = oldPreviousView ?: return false
                val stagedTarget = nextTarget
                val stagedReady = nextReady
                val stagedGeneration = nextGeneration
                val stagedBitmap = nextPreparedBitmap
                val stagedPageCount = nextPageCount
                val promotedBitmap = previousPreparedBitmap
                promotedPageCount = previousPageCount

                previousRoleView = oldNextView
                activeRoleView = promotedView
                nextRoleView = oldActiveView
                nextTarget = oldCurrentTarget
                nextReady = true
                nextPageCount = oldCurrentPageCount
                nextGeneration = previousGeneration
                nextPreparedBitmap = currentBitmap
                currentBitmap = promotedBitmap
                currentBitmapTarget = target

                val expectedPrevious = target.pageIndex - 1
                val stagingMatches = expectedPrevious >= 0 &&
                    stagedTarget == EpubPageTarget(target.chapterIndex, expectedPrevious)
                previousTarget = stagedTarget.takeIf { stagingMatches }
                previousReady = stagedReady && stagingMatches
                previousPageCount = stagedPageCount.takeIf { stagingMatches } ?: 1
                previousGeneration = stagedGeneration
                previousPreparedBitmap = stagedBitmap.takeIf { stagingMatches }
                if (!stagingMatches) bitmapLeases.retire(stagedBitmap)
            }
            PageAnimationController.Direction.NONE -> return false
        }

        updateLiveSlideViews()
        if (currentTarget != target) curlPageGeneration++
        currentTarget = target
        currentPageCount = promotedPageCount.coerceAtLeast(1)
        slideVisualPositionDirty = true
        lastSlideVisualDirection = direction
        if (notifyLookahead) {
            val advancedTarget = currentTarget
            val advancedPageCount = currentPageCount
            val advancedGeneration = curlPageGeneration
            // This fast handoff is invoked after the terminal frame. Queue its
            // lookahead outside the role swap and discard superseded work.
            post {
                if (!released && currentTarget == advancedTarget &&
                    curlPageGeneration == advancedGeneration && !overlayActive &&
                    waitingForTarget == null
                ) {
                    onSlideVisualPageAdvanced?.invoke(advancedTarget, advancedPageCount)
                }
            }
        }
        return true
    }

    private fun commitDirtySlideVisualPosition() {
        if (released) return
        if (!slideVisualPositionDirty || overlayActive || waitingForTarget != null) return
        val direction = lastSlideVisualDirection
        if (direction == PageAnimationController.Direction.NONE) return
        waitingForTarget = currentTarget
        waitingForPreparedActivePage = true
        dispatchPromotedPageCommit(direction, currentTarget, activeWebView)
        slideVisualPositionDirty = false
        lastSlideVisualDirection = PageAnimationController.Direction.NONE
    }

    private fun dispatchPromotedPageCommit(
        direction: PageAnimationController.Direction,
        target: EpubPageTarget,
        targetView: EpubContentWebView,
        deferToNextFrame: Boolean = false
    ) {
        val delta = direction.toTurnDelta()
        val pageGeneration = curlPageGeneration
        val documentGeneration = targetView.documentLifecycle.configurationGeneration
        val pageCountAtPromotion = currentPageCount
        val promotedAtMs = SystemClock.uptimeMillis()
        val handoffFrame = if (deferToNextFrame && transition == "curl" && currentBitmapTarget == target) {
            bitmapLeases.acquire(currentBitmap)?.also { chapterHandoffFrame = it }
        } else null
        var dispatched = false
        fun targetDrawn() {
            if (handoffFrame != null && chapterHandoffFrame === handoffFrame) clearChapterHandoffFrame()
        }
        fun commitOnce(via: String) {
            if (!dispatched && !released && !targetView.released &&
                curlPageGeneration == pageGeneration && waitingForTarget == target &&
                currentTarget == target && activeWebView === targetView &&
                targetView.documentLifecycle.configurationGeneration == documentGeneration
            ) {
                // The host has already promoted this visual destination. A late font
                // reflow in the same document must not leave its handoff locked forever.
                dispatched = true
                EpubTurnTrace.log("commit", "via" to via, "target" to target.traceLabel(),
                    "deferred" to if (deferToNextFrame) 1 else 0,
                    "handoffMs" to SystemClock.uptimeMillis() - promotedAtMs)
                onPageCommit?.invoke(delta, target, pageCountAtPromotion)
            }
        }
        if (!mediaOnlyNativePaging || !isLiveEpubPageTransition(transition)) {
            // A plain post is not a frame fence when completion came from a
            // touch event. Wait for an actual target draw before chapter work.
            if (deferToNextFrame) {
                // A promoted chapter can be visible before WebView dispatches its
                // first draw callback. Without a bounded fallback, waitingForTarget
                // survives forever and every later turn is treated as busy.
                targetView.runAfterNextDraw {
                    targetDrawn()
                    commitOnce("draw")
                }
                targetView.postDelayed({ commitOnce("fallback") }, EPUB_CROSS_CHAPTER_COMMIT_FALLBACK_MS)
            } else commitOnce("sync")
            return
        }

        val requestId = System.nanoTime()
        targetView.postVisualStateCallback(
            requestId,
            object : android.webkit.WebView.VisualStateCallback() {
                override fun onComplete(completedRequestId: Long) {
                    if (completedRequestId == requestId) {
                        targetView.runAfterNextDraw {
                            targetDrawn()
                            commitOnce("media_draw")
                        }
                    }
                }
            }
        )
        targetView.postDelayed({ commitOnce("media_fallback") }, 180L)
    }

    private fun PageAnimationController.Direction.toTurnDelta(): Int = when (this) {
        PageAnimationController.Direction.NEXT -> 1
        PageAnimationController.Direction.PREV -> -1
        PageAnimationController.Direction.NONE -> 0
    }

    private fun handleBusyCurlTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = event.x
                touchStartY = event.y
                touchDownTime = event.eventTime
                busyTouchStream = true
                busyCurlGestureClaimed = false
                busyCurlGestureDirection = PageAnimationController.Direction.NONE
                busyCurlLatestEventTime = event.eventTime
                busyCurlLatestX = event.x
                busyCurlLatestY = event.y
                busyCurlLatestMetaState = event.metaState
                busyCurlVelocityTracker?.recycle()
                busyCurlVelocityTracker = VelocityTracker.obtain().also { it.addMovement(event) }
            }
            MotionEvent.ACTION_MOVE -> {
                busyCurlVelocityTracker?.addMovement(event)
                busyCurlLatestEventTime = event.eventTime
                busyCurlLatestX = event.x
                busyCurlLatestY = event.y
                busyCurlLatestMetaState = event.metaState
                if (!busyCurlGestureClaimed) {
                    val deltaX = event.x - touchStartX
                    val deltaY = event.y - touchStartY
                    if (abs(deltaX) > BUSY_TAP_MOVE_LIMIT_PX &&
                        isCurlSwipeIntent(deltaX, deltaY)
                    ) {
                        busyCurlGestureDirection = curlDirectionForDelta(deltaX)
                        busyCurlGestureClaimed =
                            busyCurlGestureDirection != PageAnimationController.Direction.NONE &&
                                (hasFlipTarget(busyCurlGestureDirection) ||
                                    hasPotentialTurn(busyCurlGestureDirection))
                        if (busyCurlGestureClaimed) {
                            onManualNavigation?.invoke()
                            if (!handoffRunningCurlToHeldSwipe()) (controller as? CurlPageAnim)?.expediteRunningFlip()
                        }
                    }
                } else {
                    val updatedDirection = curlDirectionForDelta(event.x - touchStartX)
                    if (updatedDirection != PageAnimationController.Direction.NONE &&
                        (hasFlipTarget(updatedDirection) || hasPotentialTurn(updatedDirection))
                    ) {
                        busyCurlGestureDirection = updatedDirection
                    }
                    handoffRunningCurlToHeldSwipe()
                }
                if (busyCurlGestureClaimed && !resumeBusyCurlGestureIfReady()) startQueuedCurlTurnIfReady()
            }
            MotionEvent.ACTION_UP -> {
                busyCurlVelocityTracker?.addMovement(event)
                val elapsed = event.eventTime - touchDownTime
                val deltaX = event.x - touchStartX
                val deltaY = event.y - touchStartY
                if (busyCurlGestureClaimed && resumeBusyCurlGestureIfReady()) {
                    pagingGesture = false
                    dispatchMappedEvent(event)
                    if (controller.isRunning &&
                        controller.currentDirection != PageAnimationController.Direction.NONE
                    ) {
                        recordPreparedTurn(controller.currentDirection)
                    }
                    clearBusyCurlGesture()
                    return true
                }

                val direction = if (busyCurlGestureClaimed) {
                    curlDirectionForDelta(deltaX)
                } else if (elapsed < 300L &&
                    abs(deltaX) <= BUSY_TAP_MOVE_LIMIT_PX && abs(deltaY) < 50f
                ) {
                    capturedTapDirection(event.x, event.y)
                } else {
                    PageAnimationController.Direction.NONE
                }
                val capturedCenterTap = isCapturedBusyCurlCenterTap(
                    gestureClaimed = busyCurlGestureClaimed,
                    direction = direction,
                    elapsedMs = elapsed,
                    deltaX = deltaX,
                    deltaY = deltaY
                )
                val input = if (busyCurlGestureClaimed) CurlTurnInput.SWIPE else CurlTurnInput.TAP
                val shouldQueue = if (input == CurlTurnInput.SWIPE) {
                    busyCurlVelocityTracker?.computeCurrentVelocity(1000)
                    val physicalVelocity = busyCurlVelocityTracker?.xVelocity ?: 0f
                    val directionalVelocity = when (direction) {
                        PageAnimationController.Direction.NEXT ->
                            physicalVelocity * if (reverseAxis) 1f else -1f
                        PageAnimationController.Direction.PREV ->
                            physicalVelocity * if (reverseAxis) -1f else 1f
                        PageAnimationController.Direction.NONE -> 0f
                    }
                    abs(deltaX) / width.coerceAtLeast(1).toFloat() >=
                        BUSY_CURL_COMMIT_FRACTION ||
                        directionalVelocity >= BUSY_CURL_FLING_DP_PER_SECOND *
                        resources.displayMetrics.density
                } else {
                    direction != PageAnimationController.Direction.NONE
                }
                if (shouldQueue && direction != PageAnimationController.Direction.NONE) {
                    queueCurlTurn(
                        direction = direction,
                        deferredSwipe = if (input == CurlTurnInput.SWIPE) {
                            DeferredCurlSwipe(touchStartX, touchStartY, event.x, event.y)
                        } else null
                    )
                }
                if (capturedCenterTap) onCapturedCenterTap?.invoke()
                busyTouchStream = false
                clearBusyCurlGesture()
                post(::startQueuedCurlTurnIfReady)
            }
            MotionEvent.ACTION_CANCEL -> {
                busyTouchStream = false
                clearBusyCurlGesture()
            }
        }
        return true
    }

    private fun curlDirectionForDelta(deltaX: Float): PageAnimationController.Direction {
        if (deltaX == 0f) return PageAnimationController.Direction.NONE
        val physicalNext = deltaX < 0f
        val logicalNext = if (reverseAxis) !physicalNext else physicalNext
        return if (logicalNext) PageAnimationController.Direction.NEXT
        else PageAnimationController.Direction.PREV
    }

    private fun handoffRunningCurlToHeldSwipe(): Boolean {
        if (!busyTouchStream || !busyCurlGestureClaimed || curlTurnSequencer.peekTurn() != null) return false
        val curl = controller as? CurlPageAnim ?: return false
        val turn = turnContext ?: return false
        if (!curl.isCompletingTurn || turn.direction != busyCurlGestureDirection ||
            isCrossChapterPageTurn(turn.current.target, turn.target.target)
        ) return false
        val forward = turn.direction == PageAnimationController.Direction.NEXT
        val staging = if (forward) PreloadSlot.PREVIOUS else PreloadSlot.NEXT
        val targetCount = if (forward) nextPageCount else previousPageCount
        val followTarget = slideLookaheadFromDestination(
            turn.target.target, targetCount, turn.direction.toTurnDelta()
        ) ?: return false
        if (!hasPreparedPage(staging, followTarget) && !hasPreparedPage(PreloadSlot.WARM, followTarget)) return false
        curl.completeRunningFlipForGestureHandoff()
        return true
    }

    private fun beginBusyCurlGesture(
        event: MotionEvent,
        direction: PageAnimationController.Direction
    ) {
        busyTouchStream = true
        busyCurlGestureClaimed = true
        busyCurlGestureDirection = direction
        busyCurlLatestEventTime = event.eventTime
        busyCurlLatestX = event.x
        busyCurlLatestY = event.y
        busyCurlLatestMetaState = event.metaState
        busyCurlVelocityTracker?.recycle()
        busyCurlVelocityTracker = VelocityTracker.obtain().also { tracker ->
            val down = MotionEvent.obtain(
                touchDownTime,
                touchDownTime,
                MotionEvent.ACTION_DOWN,
                touchStartX,
                touchStartY,
                event.metaState
            )
            try {
                tracker.addMovement(down)
                tracker.addMovement(event)
            } finally {
                down.recycle()
            }
        }
    }

    private fun resumeBusyCurlGestureIfReady(): Boolean {
        curlTurnSequencer.discardStaleBurstTaps(SystemClock.uptimeMillis())
        if (!busyTouchStream || !busyCurlGestureClaimed || transition != "curl" ||
            waitingForTarget != null || controller.isRunning || controller.isDragging ||
            overlayActive || pagingGesture || curlTurnSequencer.peekTurn() != null
        ) return false
        val direction = busyCurlGestureDirection
        // Role promotion already moved the prepared destination snapshot into
        // currentBitmap. Re-capturing ACTIVE here blocks the same MOVE for
        // tens of milliseconds and can overload WebView during rapid turns.
        if (!canFlip(direction)) {
            requestUnpreparedTurnTarget(direction)
            return false
        }
        if (!prepareAnimationPages(direction, reuseCurrentCurlSnapshot = true)) return false

        val move = MotionEvent.obtain(
            touchDownTime,
            busyCurlLatestEventTime.coerceAtLeast(touchDownTime),
            MotionEvent.ACTION_MOVE,
            busyCurlLatestX,
            busyCurlLatestY,
            busyCurlLatestMetaState
        )
        try {
            beginPagingGesture(move)
        } finally {
            move.recycle()
        }
        busyTouchStream = false
        busyCurlGestureClaimed = false
        busyCurlGestureDirection = PageAnimationController.Direction.NONE
        busyCurlVelocityTracker?.recycle()
        busyCurlVelocityTracker = null
        curlTurnSequencer.dragging()
        return true
    }

    private fun clearBusyCurlGesture() {
        busyCurlGestureClaimed = false
        busyCurlGestureDirection = PageAnimationController.Direction.NONE
        busyCurlVelocityTracker?.recycle()
        busyCurlVelocityTracker = null
    }

    /**
     * Hands a busy touch stream back to the ordinary drag path once nothing owns the
     * sheets. A running bounce-back is dropped: the sheet was returning to rest anyway.
     */
    private fun resumeBusySlideStreamAsDrag(event: MotionEvent): Boolean {
        if (waitingForTarget != null || slideTerminalFramePending || chapterFade != null ||
            pagingGesture || controller.isDragging || controller.isCompletingTurn
        ) return false
        if (controller.isRunning) controller.abortAnim()
        if (overlayActive) resetAnimationOverlay()
        busySlideTouchStream = false
        touchStartX = pendingSlideDownX
        touchStartY = pendingSlideDownY
        touchDownTime = pendingSlideDownTime
        pagingGesture = false
        waitingGestureDirection = PageAnimationController.Direction.NONE
        capturedSlideTouchStream = false
        EpubTurnTrace.log("busy_resume", "from" to currentTarget.traceLabel())
        tryBeginSlideGesture(event)
        return true
    }

    private fun handleBusySlideTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                busySlideTouchStream = true
                pendingSlideDownTime = event.downTime
                pendingSlideDownX = event.x
                pendingSlideDownY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                val deltaX = horizontalGestureDelta(pendingSlideDownX, event.x)
                val deltaY = event.y - pendingSlideDownY
                val pageIntent = if (transition == "scroll") {
                    abs(deltaY) > BUSY_TAP_MOVE_LIMIT_PX && abs(deltaY) > abs(deltaX)
                } else {
                    abs(deltaX) > BUSY_TAP_MOVE_LIMIT_PX && abs(deltaX) > abs(deltaY) * 0.3f
                }
                if (isLiveEpubPageTransition(transition) && event.eventTime - pendingSlideDownTime < 500L &&
                    pageIntent &&
                    holdSlideTerminalFrameForSwipe(event)
                ) {
                    onManualNavigation?.invoke()
                    return true
                }
                // The press landed while a turn was finishing and that turn has ended since:
                // the rest of this stream is an ordinary drag and must follow the finger.
                if (pageIntent && resumeBusySlideStreamAsDrag(event)) return true
            }
            MotionEvent.ACTION_UP -> {
                val isTap = isCapturedSlideTap(event)
                val direction = if (isTap) {
                    capturedTapDirection(event.x, event.y)
                } else {
                    val deltaX = horizontalGestureDelta(pendingSlideDownX, event.x)
                    val deltaY = event.y - pendingSlideDownY
                    val pageIntent = if (transition == "scroll") {
                        abs(deltaY) > BUSY_TAP_MOVE_LIMIT_PX && abs(deltaY) > abs(deltaX)
                    } else {
                        abs(deltaX) > BUSY_TAP_MOVE_LIMIT_PX && abs(deltaX) > abs(deltaY) * 0.3f
                    }
                    if (pageIntent) {
                        if (transition == "scroll") {
                            if (deltaY < 0f) PageAnimationController.Direction.NEXT
                            else PageAnimationController.Direction.PREV
                        } else {
                            epubPageDirectionForHorizontalDelta(deltaX, reverseAxis)
                        }
                    } else {
                        PageAnimationController.Direction.NONE
                    }
                }
                busySlideTouchStream = false
                queuePendingSlideTurn(direction, if (isTap) "busy_tap" else "busy_swipe", isSwipe = !isTap)
                post(::startQueuedSlideTurnIfReady)
            }
            MotionEvent.ACTION_CANCEL -> {
                busySlideTouchStream = false
                queuedSlideTurn = null
            }
        }
        return true
    }

    private fun prepareAnimationPages(
        direction: PageAnimationController.Direction,
        reuseCurrentCurlSnapshot: Boolean = false
    ): Boolean {
        if (width <= 0 || height <= 0 || activeWebView.width <= 0 || activeWebView.height <= 0) return false
        val targetView = when (direction) {
            PageAnimationController.Direction.NEXT -> nextRoleView
            PageAnimationController.Direction.PREV -> previousRoleView
            else -> return false
        } ?: return false
        val target = targetFor(direction) ?: return false
        fun page(view: EpubContentWebView, pageTarget: EpubPageTarget, request: Int) = EpubTurnPage(
            view, pageTarget, view.documentLifecycle.configurationGeneration,
            view.documentLifecycle.layoutRevision, request
        )
        val preparedTurn = EpubTurnContext(
            ++turnSerial, direction, reverseAxis,
            page(activeWebView, currentTarget, 0),
            page(targetView, target, if (direction == PageAnimationController.Direction.NEXT) nextGeneration else previousGeneration)
        )
        frozenReverseAxis = reverseAxis
        frozenPreviousTarget = previousTarget.takeIf { previousReady }
        frozenNextTarget = nextTarget.takeIf { nextReady }

        // Views stay at their measured geometry. Only the host canvas moves sheets.
        allWebViews().forEach { view ->
            view.animate().cancel()
            view.translationX = 0f
            view.translationY = 0f
            view.scaleX = 1f
            view.scaleY = 1f
            view.elevation = 0f
            view.translationZ = 0f
            view.alpha = 1f
            view.visibility = View.VISIBLE
        }
        fun publishTurn() {
            turnContext = preparedTurn
            turnFrameCount = 0
            turnStartedAtMs = SystemClock.uptimeMillis()
            lastTurnFrameAtMs = 0L
            longestTurnFrameGapMs = 0L
            activeWebView.documentLifecycle.markPresented()
            targetView.documentLifecycle.markPresented()
            if (BuildConfig.DEBUG) Log.d(PERFORMANCE_LOG_TAG,
                "turn=$turnSerial dir=$direction rtl=$reverseAxis from=$currentTarget to=$target backend=" +
                    if (usesSnapshots) "snapshot" else "live")
        }

        if (!usesSnapshots) {
            publishTurn()
            hideAnimationPages()
            postInvalidateOnAnimation()
            return true
        }

        if (currentBitmapTarget != currentTarget || !snapshotMatches(activeWebView, currentTarget) ||
            currentBitmap == null || currentBitmap?.isRecycled == true
        ) {
            refreshAppearanceSnapshot(activeWebView)
            return false
        }
        if (currentBitmapTarget != currentTarget ||
            currentBitmap == null || currentBitmap?.isRecycled == true
        ) return false
        if (direction == PageAnimationController.Direction.PREV && previousPreparedBitmap == null) return false
        if (direction == PageAnimationController.Direction.NEXT && nextPreparedBitmap == null) return false

        previousPage.setSnapshotBitmap(previousPreparedBitmap)
        currentPage.setSnapshotBitmap(currentBitmap)
        nextPage.setSnapshotBitmap(nextPreparedBitmap)
        previousPage.alpha = 1f
        currentPage.alpha = 1f
        nextPage.alpha = 1f
        publishTurn()
        return true
    }

    private data class SnapshotStamp(val target: EpubPageTarget, val generation: Long, val revision: Long, val paint: Long)
    private val snapshotStamps = mutableMapOf<EpubContentWebView, SnapshotStamp>()
    private val pendingAppearanceSnapshots = mutableSetOf<EpubContentWebView>()

    private fun stamp(view: EpubContentWebView, target: EpubPageTarget) = SnapshotStamp(
        target, view.documentLifecycle.configurationGeneration, view.documentLifecycle.layoutRevision, view.appearanceVersion)

    private fun snapshotMatches(view: EpubContentWebView, target: EpubPageTarget?): Boolean =
        target != null && snapshotStamps[view] == stamp(view, target)

    /** Paint changes get a new compositor fence, never a synchronous capture on touch-down. */
    fun refreshAppearanceSnapshot(view: EpubContentWebView) {
        if (released || view.released || !usesSnapshots || !pendingAppearanceSnapshots.add(view)) return
        fun retry() {
            pendingAppearanceSnapshots.remove(view)
            refreshAppearanceSnapshot(view)
        }
        if (ownsPage(view) || controller.isRunning || controller.isDragging) {
            postDelayed({ retry() }, 80L)
            return
        }
        val version = view.appearanceVersion
        view.postVisualStateCallback(version, object : WebView.VisualStateCallback() {
            override fun onComplete(requestId: Long) {
                view.runAfterNextDraw {
                    pendingAppearanceSnapshots.remove(view)
                    if (released || view.released) return@runAfterNextDraw
                    if (view.appearanceVersion != version || ownsPage(view)) {
                        refreshAppearanceSnapshot(view)
                        return@runAfterNextDraw
                    }
                    val lifecycle = view.documentLifecycle
                    if (!lifecycle.isStable(lifecycle.configurationGeneration, lifecycle.layoutRevision)) return@runAfterNextDraw
                    val target = if (view === activeWebView) currentTarget
                        else preloadSlotOf(view)?.let(::preloadTarget)
                    if (snapshotMatches(view, target)) return@runAfterNextDraw
                    when (roleOf(view)) {
                        WebViewRole.ACTIVE -> refreshCurrentSnapshot(currentTarget)
                        WebViewRole.PREVIOUS -> if (previousReady) previousPreparedBitmap = snapshot(view, previousPreparedBitmap)
                        WebViewRole.NEXT -> if (nextReady) nextPreparedBitmap = snapshot(view, nextPreparedBitmap)
                        WebViewRole.WARM -> if (warmReady) warmBitmap = snapshot(view, warmBitmap)
                        null -> Unit
                    }
                    post(::resumeWaitingGestureIfReady)
                    post(::resumeBusyCurlGestureIfReady)
                    post(::startQueuedTurnIfReady)
                }
            }
        })
    }

    private fun refreshCurrentSnapshot(target: EpubPageTarget) {
        val replacement = snapshot(activeWebView, currentBitmap) ?: return
        currentBitmap = replacement
        currentBitmapTarget = target
    }

    private fun snapshot(view: View, reusable: Bitmap?): Bitmap? {
        val startedNanos = SystemClock.elapsedRealtimeNanos()
        return try {
            snapshotNow(view, reusable)?.also {
                val content = view as? EpubContentWebView
                val target = if (content === activeWebView) currentTarget
                    else content?.let(::preloadSlotOf)?.let(::preloadTarget)
                if (content != null && target != null) snapshotStamps[content] = stamp(content, target)
            }
        } finally {
            if (BuildConfig.DEBUG) {
                val durationMs = (SystemClock.elapsedRealtimeNanos() - startedNanos) / 1_000_000f
                Log.d(
                    PERFORMANCE_LOG_TAG,
                    "snapshot role=${(view as? EpubContentWebView)?.let(::roleOf)} " +
                        "transition=$transition durationMs=$durationMs duringAnimation=" +
                        (overlayActive || pagingGesture || controller.isRunning)
                )
            }
        }
    }

    /** Independent glass pixels: never lend a mutable page-animation bitmap to Compose. */
    internal fun captureGlassBackdrop(quality: com.huangder.lumibooks.domain.model.LiquidGlassSamplingQuality): com.huangder.lumibooks.ui.components.GlassBitmapBackdrop? {
        if (released || overlayActive || waitingForTarget != null || width <= 0 || height <= 0) return null
        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            hardwareSnapshot(activeWebView, null, quality.sampleSize(androidx.compose.ui.unit.IntSize(width, height)))
        } else null
        if (bitmap == null) return null
        val origin = IntArray(2).also(this::getLocationOnScreen)
        return com.huangder.lumibooks.ui.components.GlassBitmapBackdrop(
            bitmap, androidx.compose.ui.geometry.Offset(origin[0].toFloat(), origin[1].toFloat()),
            androidx.compose.ui.unit.IntSize(width, height)
        )
    }

    internal fun copyVisiblePageForHandoff(chapter: Int): Bitmap? {
        if (released || overlayActive || chapterFade != null || waitingForTarget != null || currentTarget.chapterIndex != chapter) return null
        val frame = snapshotNow(activeWebView, null) ?: return null
        return try { frame.copy(Bitmap.Config.ARGB_8888, false) }
        finally { bitmapLeases.retire(frame) }
    }

    private fun snapshotNow(view: View, reusable: Bitmap?): Bitmap? {
        if (view.width <= 0 || view.height <= 0 || width <= 0 || height <= 0) return null
        // Sweep snapshots need the same WebView compositor geometry as curl.
        // Software WebView drawing can differ from the live page's viewport.
        if (requiresEpubPreloadBitmap(transition) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            hardwareSnapshot(view, reusable?.takeIf(bitmapLeases::canReuse))?.let { hardwareSnapshot ->
                bitmapLeases.retire(reusable?.takeUnless { it === hardwareSnapshot })
                return bitmapLeases.track(hardwareSnapshot)
            }
        }

        val bitmap = if (reusable == null || reusable.isRecycled ||
            !bitmapLeases.canReuse(reusable) ||
            reusable.width != width || reusable.height != height
        ) {
            bitmapLeases.retire(reusable)
            bitmapLeases.track(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888))
        } else reusable
        bitmap.density = resources.displayMetrics.densityDpi
        bitmap.eraseColor(pageBackgroundColor)
        val bitmapCanvas = Canvas(bitmap)
        drawReaderBackground(bitmapCanvas)
        val savedAlpha = view.alpha
        val savedTranslationX = view.translationX
        val savedTranslationY = view.translationY
        try {
            view.alpha = 1f
            view.translationX = 0f
            view.translationY = 0f
            view.draw(bitmapCanvas)
        } finally {
            view.alpha = savedAlpha
            view.translationX = savedTranslationX
            view.translationY = savedTranslationY
        }
        return bitmap
    }

    private var hardwareCapture: EpubHardwareSnapshot? = null

    private fun releaseHardwareCapture() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) hardwareCapture?.close()
        hardwareCapture = null
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun hardwareSnapshot(
        view: View,
        reusable: Bitmap?,
        sampleSize: androidx.compose.ui.unit.IntSize = androidx.compose.ui.unit.IntSize(width, height)
    ): Bitmap? = try {
        var pipeline = hardwareCapture
        if (pipeline == null || pipeline.width != sampleSize.width || pipeline.height != sampleSize.height) {
            releaseHardwareCapture()
            pipeline = EpubHardwareSnapshot(sampleSize.width, sampleSize.height)
            hardwareCapture = pipeline
        }
        pipeline.capture(view, reusable, resources.displayMetrics.densityDpi,
            scaleX = sampleSize.width.toFloat() / width, scaleY = sampleSize.height.toFloat() / height) { canvas ->
            canvas.drawColor(pageBackgroundColor)
            drawReaderBackground(canvas)
        }
    } catch (_: Exception) {
        releaseHardwareCapture()
        null
    }

    private fun dispatchMappedEvent(source: MotionEvent) {
        if (source.actionMasked == MotionEvent.ACTION_MOVE && transition != "scroll") {
            val desired = epubPageDirectionForHorizontalDelta(
                horizontalGestureDelta(touchStartX, source.x),
                frozenReverseAxis ?: reverseAxis,
                BUSY_TAP_MOVE_LIMIT_PX
            )
            val old = turnContext
            if (old != null && desired != PageAnimationController.Direction.NONE && desired != old.direction) {
                // Reversal starts a new sheet context at the flat origin.
                if (!canFlip(desired)) return
                old.finishOnce()
                if (!prepareAnimationPages(desired, reuseCurrentCurlSnapshot = true)) return
            }
        }
        // Controllers own physical-axis conversion, for both fixed and reflowable EPUBs.
        controller.onTouchEvent(source)
    }

    private fun updateLiveSlideViews() {
        liveSlideSurface.prevPageView = previousRoleView ?: emptyPreviousView
        liveSlideSurface.curPageView = activeWebView
        liveSlideSurface.nextPageView = nextRoleView ?: emptyNextView
    }

    private fun resetLivePageViews() {
        activeWebView.translationX = 0f
        activeWebView.translationY = 0f
        activeWebView.scaleX = 1f
        activeWebView.scaleY = 1f
        activeWebView.translationZ = 0f
        activeWebView.alpha = 1f
        activeWebView.visibility = View.VISIBLE

        previousRoleView?.let {
            placeAdjacentWebViewAtIdle(it, PreloadSlot.PREVIOUS)
            it.visibility = View.VISIBLE
        }
        nextRoleView?.let {
            placeAdjacentWebViewAtIdle(it, PreloadSlot.NEXT)
            it.visibility = View.VISIBLE
        }

        preloadMask.visibility = View.VISIBLE
        preloadMask.bringToFront()
        activeWebView.bringToFront()
        if (hasLayoutPreview()) layoutPreviewPage.bringToFront()
    }

    private fun placeAdjacentWebViewAtIdle(view: View, slot: PreloadSlot) {
        view.animate().cancel()
        // Pre-raster at the final viewport, hidden by the mask/current sheet.
        view.translationX = 0f
        view.translationY = 0f
        view.scaleX = 1f
        view.scaleY = 1f
        view.elevation = 0f
        view.translationZ = 0f
        view.alpha = 1f
    }

    private fun resetAnimationOverlay() {
        clearChapterHandoffFrame()
        clearWaitingGestureEvent()
        turnContext?.finishOnce()
        turnContext = null
        frozenReverseAxis = null
        overlayActive = false
        pagingGesture = false
        waitingGestureDirection = PageAnimationController.Direction.NONE
        waitingForTarget = null
        waitingForPreparedActivePage = false
        frozenPreviousTarget = null
        frozenNextTarget = null
        resetLivePageViews()
        hideAnimationPages()
        invalidate()
    }

    private fun clearChapterHandoffFrame() {
        val frame = chapterHandoffFrame ?: return
        chapterHandoffFrame = null
        frame.close()
        invalidate()
    }

    private fun hideAnimationPages() {
        previousPage.setSnapshotBitmap(null)
        currentPage.setSnapshotBitmap(null)
        nextPage.setSnapshotBitmap(null)
        previousPage.alpha = 0f
        currentPage.alpha = 0f
        nextPage.alpha = 0f
        previousPage.translationX = -width.toFloat()
        currentPage.translationX = 0f
        nextPage.translationX = width.toFloat()
        previousPage.translationY = 0f
        currentPage.translationY = 0f
        nextPage.translationY = 0f
    }

    private fun recyclePageBitmaps() {
        deferredWarmSnapshot = null
        clearChapterHandoffFrame()
        previousPage.setSnapshotBitmap(null)
        currentPage.setSnapshotBitmap(null)
        nextPage.setSnapshotBitmap(null)
        bitmapLeases.retire(previousPreparedBitmap)
        bitmapLeases.retire(nextPreparedBitmap)
        bitmapLeases.retire(currentBitmap)
        bitmapLeases.retire(warmBitmap)
        warmBitmap = null
        warmReady = false
        previousPreparedBitmap = null
        nextPreparedBitmap = null
        currentBitmap = null
        currentBitmapTarget = null
    }

    private fun matchParentParams() = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
}
