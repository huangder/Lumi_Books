package com.huangder.lumibooks.ui.animation

import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.withFrameNanos
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.huangder.lumibooks.data.sync.BookDownloadState
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily
import com.huangder.lumibooks.ui.reader.readerTransitionPaperColor
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

internal enum class BookReaderTransitionPhase {
    Library,
    Opening,
    ReaderLoading,
    Ready,
    Reader,
    Closing
}

internal fun BookReaderTransitionPhase.canTransitionTo(
    next: BookReaderTransitionPhase
): Boolean = when {
    next == BookReaderTransitionPhase.Opening -> true
    next == BookReaderTransitionPhase.Library -> true
    this == BookReaderTransitionPhase.Library -> false
    this == BookReaderTransitionPhase.Opening ->
        next == BookReaderTransitionPhase.ReaderLoading ||
            next == BookReaderTransitionPhase.Ready ||
            next == BookReaderTransitionPhase.Closing
    this == BookReaderTransitionPhase.ReaderLoading ->
        next == BookReaderTransitionPhase.Ready ||
            next == BookReaderTransitionPhase.Closing
    this == BookReaderTransitionPhase.Ready ->
        next == BookReaderTransitionPhase.Reader ||
            next == BookReaderTransitionPhase.Closing
    this == BookReaderTransitionPhase.Reader -> next == BookReaderTransitionPhase.Closing
    else -> false
}

internal data class BookCoverAnchor(
    val key: Any,
    val bookId: String,
    val bounds: Rect,
    val cornerRadiusDp: Float,
    val titleStyle: BookCoverTitleStyle?,
    val showReadingProgress: Boolean = true,
    val presentation: BookReaderPresentation = BookReaderPresentation.Window
)

internal enum class BookReaderPresentation { Window, CoverFlow }

internal enum class BookCoverTitleColor {
    Primary,
    Secondary
}

internal data class BookCoverTitleStyle(
    val fontSizeSp: Float,
    val maxLines: Int,
    val paddingDp: Float,
    val color: BookCoverTitleColor,
    val useKaiTi: Boolean,
    val textAlignCenter: Boolean,
    val takeCharacters: Int? = null
)

internal object BookReaderMotion {
    const val WINDOW_DURATION_MS = 650
    // Position and size share one 650 ms window so the paper handoff stays on
    // the same path at every stage of the hero transition.
    const val POSITION_DURATION_MS = WINDOW_DURATION_MS
    const val SIZE_DURATION_MS = 650
    const val COVER_STAGE_FRACTION = 0.30f
    const val COVER_STAGE_MS = 195
    // Keep a short overlap at the handoff so the cover does not visibly pop into
    // the paper shell on a busy frame. The midpoint remains the 30% handoff.
    const val COVER_CROSSFADE_FRACTION = 0.16f
    const val MAX_COVER_SCALE = 2.1f
    const val MAX_COVER_WIDTH_FRACTION = 0.74f
    const val CONTENT_REVEAL_MS = 180
    const val CONTENT_EXIT_MS = 180
    const val PAGE_HANDOFF_MS = 240
    const val CONTROL_POINT_OFFSET_DP = 28f
    const val LIBRARY_BLUR_DP = 18f
    const val LIBRARY_DIM_ALPHA = 0.28f
    const val LIBRARY_SCALE = 0.90f
    const val DEFAULT_CORNER_RADIUS_DP = 14f

    // Opening eases at both ends; closing remaps this shared geometry below.
    val PositionEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val SizeEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    val CloseEasing = CubicBezierEasing(0f, 0f, 0.2f, 1f)

    // Undo the opening easing so returning along the shared path starts fast
    // and decelerates, including a return interrupted partway through opening.
    fun closingTimelineEasing(startProgress: Float): androidx.compose.animation.core.Easing =
        androidx.compose.animation.core.Easing { elapsed ->
            if (elapsed <= 0f || elapsed >= 1f || startProgress <= 0f) elapsed
            else {
                val geometry = PositionEasing.transform(startProgress) *
                    (1f - CloseEasing.transform(elapsed))
                var low = 0f
                var high = startProgress
                repeat(20) {
                    val middle = (low + high) / 2f
                    if (PositionEasing.transform(middle) < geometry) low = middle else high = middle
                }
                1f - (low + high) / (2f * startProgress)
            }
        }

    fun sharedKey(bookId: String): String = "book-window-$bookId"

    fun scaledWindowDuration(): Int = VisualMotion.durationMillis(WINDOW_DURATION_MS)

    fun scaledCoverStageDuration(): Int =
        VisualMotion.durationMillis(COVER_STAGE_MS)

    fun coverFade(progress: Float): Float {
        val halfWindow = COVER_CROSSFADE_FRACTION / 2f
        return ((progress - (COVER_STAGE_FRACTION - halfWindow)) /
            COVER_CROSSFADE_FRACTION).coerceIn(0f, 1f)
    }

    const val SCREEN_CORNER_FIT = 1f

    /** Start at the tile's radius and settle into the reported display radius. */
    fun cornerRadius(startRadius: Float, screenRadius: Float, progress: Float): Float {
        if (screenRadius <= 0f) return cornerRadius(startRadius, progress)
        val target = screenRadius * SCREEN_CORNER_FIT
        return lerp(startRadius, target, FastOutSlowInEasing.transform(progress.coerceIn(0f, 1f)))
    }

    fun cornerRadius(startRadius: Float, progress: Float): Float {
        val elapsed = WINDOW_DURATION_MS * progress.coerceIn(0f, 1f)
        val middleRadius = minOf(startRadius, 8f)
        return when {
            elapsed <= 100f -> startRadius
            elapsed <= 340f -> lerp(startRadius, middleRadius,
                FastOutSlowInEasing.transform((elapsed - 100f) / 240f))
            else -> lerp(middleRadius, 0f,
                FastOutSlowInEasing.transform((elapsed - 340f) / (WINDOW_DURATION_MS - 340f)))
        }
    }

    fun cornerRadii(
        startRadius: Float,
        screenRadii: ScreenCornerRadii?,
        progress: Float
    ): ScreenCornerRadii {
        if (screenRadii == null || maxOf(
                screenRadii.topLeft,
                screenRadii.topRight,
                screenRadii.bottomRight,
                screenRadii.bottomLeft
            ) <= 0f
        ) {
            return ScreenCornerRadii.uniform(cornerRadius(startRadius, progress))
        }
        val fraction = FastOutSlowInEasing.transform(progress.coerceIn(0f, 1f))
        return screenRadii.map { lerp(startRadius, it * SCREEN_CORNER_FIT, fraction) }
    }

    fun windowBounds(source: Rect, target: Rect, position: Float, size: Float, offsetPx: Float): Rect {
        val center = quadraticPoint(source.center,
            controlPoint(source.center, target.center, target.center, offsetPx), target.center, position)
        val width = lerp(source.width, target.width, size)
        val height = lerp(source.height, target.height, size)
        return Rect(center.x - width / 2f, center.y - height / 2f,
            center.x + width / 2f, center.y + height / 2f)
    }

    fun controlPoint(
        start: Offset,
        end: Offset,
        screenCenter: Offset,
        offsetPx: Float
    ): Offset {
        val midpoint = Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f)
        val dx = end.x - start.x
        val dy = end.y - start.y
        val distance = hypot(dx, dy)
        if (distance <= 0.001f) return midpoint

        val perpendicular = Offset(-dy / distance, dx / distance)
        val towardCenter = Offset(screenCenter.x - midpoint.x, screenCenter.y - midpoint.y)
        val dot = perpendicular.x * towardCenter.x + perpendicular.y * towardCenter.y
        val sign = when {
            abs(dot) > 0.5f -> if (dot > 0f) 1f else -1f
            start.x <= screenCenter.x -> 1f
            else -> -1f
        }
        return Offset(
            x = midpoint.x + perpendicular.x * offsetPx * sign,
            y = midpoint.y + perpendicular.y * offsetPx * sign
        )
    }

    fun quadraticPoint(
        start: Offset,
        control: Offset,
        end: Offset,
        progress: Float
    ): Offset {
        val p = progress.coerceIn(0f, 1f)
        val inverse = 1f - p
        return Offset(
            x = inverse * inverse * start.x + 2f * inverse * p * control.x + p * p * end.x,
            y = inverse * inverse * start.y + 2f * inverse * p * control.y + p * p * end.y
        )
    }

    fun lerp(start: Float, stop: Float, fraction: Float): Float =
        start + (stop - start) * fraction.coerceIn(0f, 1f)

    fun coverFitScale(source: Rect, windowWidth: Float, windowHeight: Float): Float {
        if (source.width <= 0f || source.height <= 0f) return 1f
        return minOf(
            windowWidth / source.width,
            windowHeight / source.height
        )
    }

    fun coverScale(source: Rect, window: Rect, targetWidth: Float): Float {
        val availableWidth = maxOf(source.width, targetWidth * MAX_COVER_WIDTH_FRACTION)
        return minOf(
            coverFitScale(source, window.width, window.height),
            MAX_COVER_SCALE,
            availableWidth / source.width
        )
    }
}

internal fun bookCoverMemoryCacheKey(bookId: String, coverPath: String?): String =
    "${bookId}_${coverPath.orEmpty()}"

/** Match Compose's integer placement and measurement in every window layer. */
internal fun readerWindowPixelBounds(bounds: Rect): Rect {
    val left = bounds.left.roundToInt().toFloat()
    val top = bounds.top.roundToInt().toFloat()
    return Rect(left, top, left + bounds.width.roundToInt(), top + bounds.height.roundToInt())
}

private val nextCoverAnchorId = AtomicLong(1L)

@Stable
internal class BookReaderTransitionState internal constructor(
    private val scope: CoroutineScope
) {
    private val phaseState = mutableStateOf(BookReaderTransitionPhase.Library)
    private val windowProgressAnim = Animatable(0f)
    private val shellAlphaAnim = Animatable(1f)
    private val readerExitAlphaAnim = Animatable(1f)
    private val libraryProgressAnim = Animatable(0f)
    private val coverFlowProgressAnim = Animatable(0f)
    private val readerRevealAnim = Animatable(0f)
    val coverFlowProgressSnapshot: State<Float> = coverFlowProgressAnim.asState()
    val readerRevealSnapshot: State<Float> = readerRevealAnim.asState()

    /** The page this book was closed on; the window grows into it instead of blank paper. */
    var openingSnapshot by mutableStateOf<ImageBitmap?>(null)
        private set
    private var closingSnapshot by mutableStateOf<ImageBitmap?>(null)
    val transitionPage: ImageBitmap?
        get() = if (phase == BookReaderTransitionPhase.Closing) closingSnapshot else openingSnapshot
    var preparesReaderInMotion by mutableStateOf(false)
        private set
    private var pagePresented = false
    var presentation by mutableStateOf(BookReaderPresentation.Window)
        private set
    private val coverAnchors = mutableMapOf<Any, BookCoverAnchor>()
    private var motionJob: Job? = null
    private var revealJob: Job? = null
    var windowMotionComplete by mutableStateOf(false)
        private set
    private var closeSourceLocked = false
    private var closeNavigationIssued by mutableStateOf(false)
    private var closeGeometryStarted = false
    var sessionId by mutableStateOf(0L)
        private set

    val phaseSnapshot: State<BookReaderTransitionPhase> = phaseState
    val windowProgressSnapshot: State<Float> = windowProgressAnim.asState()
    val positionSnapshot: State<Float> = derivedStateOf {
        BookReaderMotion.PositionEasing.transform(windowProgressAnim.value)
    }
    val sizeSnapshot: State<Float> = derivedStateOf {
        BookReaderMotion.SizeEasing.transform(windowProgressAnim.value)
    }
    val cornerRadiiSnapshot: State<ScreenCornerRadii> = derivedStateOf {
        BookReaderMotion.cornerRadii(sourceCornerRadiusDp, screenCornerRadiiDp, windowProgressAnim.value)
    }
    val cornerRadiusSnapshot: State<Float> = derivedStateOf { cornerRadiiSnapshot.value.topLeft }
    private val openingProgress: Float
        get() = if (presentation == BookReaderPresentation.CoverFlow) coverFlowProgressAnim.value
            else windowProgressAnim.value

    val retainsOpeningCover: Boolean
        get() = preparesReaderInMotion && openingSnapshot == null &&
            (phase == BookReaderTransitionPhase.Opening ||
                phase == BookReaderTransitionPhase.ReaderLoading ||
                phase == BookReaderTransitionPhase.Ready)

    val coverFadeSnapshot: State<Float> = derivedStateOf {
        if (retainsOpeningCover) 0f else BookReaderMotion.coverFade(openingProgress)
    }
    val shellAlphaSnapshot: State<Float> = shellAlphaAnim.asState()
    val readerExitAlphaSnapshot: State<Float> = readerExitAlphaAnim.asState()
    val libraryProgressSnapshot: State<Float> = libraryProgressAnim.asState()

    val phase: BookReaderTransitionPhase
        get() = phaseState.value

    fun windowBounds(source: Rect, target: Rect, controlOffsetPx: Float): Rect {
        val isCoverFlow = presentation == BookReaderPresentation.CoverFlow
        val progress = if (isCoverFlow) coverFlowProgressAnim.value else windowProgressAnim.value
        val window = if (isCoverFlow) {
            CoverFlowReaderMotion.windowBounds(source, target, progress)
        } else {
            BookReaderMotion.windowBounds(source, target, positionSnapshot.value, sizeSnapshot.value, controlOffsetPx)
        }
        return readerWindowPixelBounds(window)
    }

    // The reader sits below the paper shell during the handoff. Both use the
    // resolved paper color, so their crossfade keeps the shelf from leaking while
    // allowing the actual page content to fade in visibly.
    val readerLayerAlpha: Float
        get() = if (phase == BookReaderTransitionPhase.Closing && transitionPage != null) {
            0f
        } else if (presentation == BookReaderPresentation.CoverFlow) {
            CoverFlowReaderMotion.readerAlpha(coverFlowProgressAnim.value) *
                when (phase) {
                    BookReaderTransitionPhase.Ready, BookReaderTransitionPhase.Reader -> 1f
                    BookReaderTransitionPhase.Closing -> readerExitAlphaAnim.value
                    else -> 0f
                }
        } else when (phase) {
            BookReaderTransitionPhase.Opening, BookReaderTransitionPhase.ReaderLoading -> 0f
            // Keep paper opaque beneath the shell; fading both layers exposes the shelf.
            BookReaderTransitionPhase.Ready -> 1f
            BookReaderTransitionPhase.Closing -> if (readerExitAlphaAnim.value > 0f) 1f else 0f
            BookReaderTransitionPhase.Reader -> 1f
            BookReaderTransitionPhase.Library -> 0f
        }

    val overlayAlpha: Float
        get() = if (phase == BookReaderTransitionPhase.Closing) {
            if (transitionPage != null) 1f
            else maxOf(shellAlphaAnim.value, 1f - readerExitAlphaAnim.value)
        } else if (presentation == BookReaderPresentation.CoverFlow) {
            1f - readerRevealAnim.value
        } else shellAlphaAnim.value

    fun coverLayerAlpha(dissolve: Float): Float = 1f - dissolve

    fun transitionPageAlpha(dissolve: Float): Float =
        if (phase == BookReaderTransitionPhase.Ready) 1f else dissolve

    fun markTransitionPageDrawn() {
        if (pagePresented) return
        pagePresented = true
        com.huangder.lumibooks.ui.reader.traceOpeningSnapshot(
            if (phase == BookReaderTransitionPhase.Closing) "close_preview_presented" else "preview_presented"
        )
    }

    var activeBookId by mutableStateOf<String?>(null)
        private set

    var coverPath by mutableStateOf<String?>(null)
        private set

    var coverTitle by mutableStateOf("")
        private set

    var coverBook by mutableStateOf<Book?>(null)
        private set

    var coverDownloadState by mutableStateOf<BookDownloadState?>(null)
        private set

    var coverTitleStyle by mutableStateOf<BookCoverTitleStyle?>(null)
        private set

    var coverShowsReadingProgress by mutableStateOf(true)
        private set

    var sourceBounds by mutableStateOf<Rect?>(null)
        private set

    var sourceCornerRadiusDp by mutableFloatStateOf(BookReaderMotion.DEFAULT_CORNER_RADIUS_DP)
        private set
    /** Physical display corner radii; each window corner lands on its matching display corner. */
    var screenCornerRadiiDp by mutableStateOf<ScreenCornerRadii?>(null)

    var readerReady by mutableStateOf(false)
        private set

    var activeAnchorKey by mutableStateOf<Any?>(null)
        private set

    var closeAnchorKey by mutableStateOf<Any?>(null)
        private set

    var readerPaperColorArgb by mutableStateOf<Int?>(null)
        private set

    val closeNavigationReady: Boolean
        get() = phase == BookReaderTransitionPhase.Closing && closeNavigationIssued

    val usesHeroTransition: Boolean
        get() = activeBookId != null && phase != BookReaderTransitionPhase.Library

    private var coverFlowReturnReady = false

    fun updateCoverFlowReturnSource(bookId: String, bounds: Rect) {
        if (presentation != BookReaderPresentation.CoverFlow || activeBookId != bookId ||
            phase != BookReaderTransitionPhase.Closing || closeSourceLocked ||
            bounds.width <= 0f || bounds.height <= 0f) return
        sourceBounds = bounds
        coverFlowReturnReady = true
    }

    fun registerCoverAnchor(
        anchorKey: Any,
        bookId: String,
        bounds: Rect,
        cornerRadiusDp: Float,
        titleStyle: BookCoverTitleStyle?,
        showReadingProgress: Boolean = true,
        presentation: BookReaderPresentation = BookReaderPresentation.Window
    ) {
        if (bounds.width <= 0f || bounds.height <= 0f) return
        val anchor = BookCoverAnchor(
            key = anchorKey,
            bookId = bookId,
            bounds = bounds,
            cornerRadiusDp = cornerRadiusDp.coerceAtLeast(0f),
            titleStyle = titleStyle,
            showReadingProgress = showReadingProgress,
            presentation = presentation
        )
        if (coverAnchors[anchorKey] != anchor) {
            coverAnchors[anchorKey] = anchor
            refreshCloseSource(bookId)
        }
    }

    fun unregisterCoverAnchor(anchorKey: Any) {
        coverAnchors.remove(anchorKey)
    }

    fun sourceCoverAlpha(bookId: String, anchorKey: Any): Float {
        if (activeBookId != bookId) return 1f
        if (presentation == BookReaderPresentation.CoverFlow && phase != BookReaderTransitionPhase.Library) return 0f
        return when (phaseState.value) {
            BookReaderTransitionPhase.Opening ->
                if (activeAnchorKey == anchorKey) 0f else 1f
            BookReaderTransitionPhase.Closing ->
                if (closeAnchorKey == null || closeAnchorKey == anchorKey) 0f else 1f
            BookReaderTransitionPhase.Library -> 1f
            else -> 0f
        }
    }

    suspend fun startOpen(
        book: Book,
        downloadState: BookDownloadState?,
        sourceBounds: Rect?,
        sourceCornerRadiusDp: Float,
        sourcePresentation: BookReaderPresentation? = null,
        initialPaperColorArgb: Int? = null,
        openingSnapshot: ImageBitmap? = null,
        holdCoverForReader: Boolean = false
    ): Boolean {
        val bookId = book.id
        val anchor = selectCoverAnchor(bookId, sourceBounds, sourcePresentation)
            ?: if (sourcePresentation == BookReaderPresentation.CoverFlow &&
                sourceBounds != null && sourceBounds.width > 0f && sourceBounds.height > 0f) {
                BookCoverAnchor(
                    key = "cover-flow-launch-$bookId",
                    bookId = bookId,
                    bounds = sourceBounds,
                    cornerRadiusDp = 2f,
                    titleStyle = null,
                    presentation = sourcePresentation
                )
            } else return false
        val startRadius = if (sourceCornerRadiusDp > 0f) {
            sourceCornerRadiusDp
        } else {
            anchor.cornerRadiusDp
        }.coerceAtLeast(0f)

        motionJob?.cancel()
        revealJob?.cancel()
        sessionId++
        windowMotionComplete = false
        closeSourceLocked = false
        closeNavigationIssued = false
        closeGeometryStarted = false
        activeBookId = bookId
        closeAnchorKey = null
        coverBook = book
        coverDownloadState = downloadState
        coverPath = book.coverPath
        coverTitle = book.title
        coverTitleStyle = anchor.titleStyle
        coverShowsReadingProgress = anchor.showReadingProgress
        this.sourceBounds = if (sourcePresentation == BookReaderPresentation.CoverFlow && sourceBounds != null) {
            sourceBounds
        } else anchor.bounds
        this.sourceCornerRadiusDp = startRadius
        activeAnchorKey = anchor.key
        readerReady = false
        readerPaperColorArgb = initialPaperColorArgb
        pagePresented = false
        closingSnapshot = null
        preparesReaderInMotion = holdCoverForReader
        presentation = sourcePresentation ?: anchor.presentation
        this.openingSnapshot = openingSnapshot
        setPhase(BookReaderTransitionPhase.Opening)

        windowProgressAnim.snapTo(0f)
        shellAlphaAnim.snapTo(1f)
        readerExitAlphaAnim.snapTo(1f)
        libraryProgressAnim.snapTo(0f)
        coverFlowProgressAnim.snapTo(0f)
        readerRevealAnim.snapTo(0f)

        if (presentation == BookReaderPresentation.CoverFlow) {
            setPhase(BookReaderTransitionPhase.ReaderLoading)
            motionJob = scope.launch {
                coverFlowProgressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = VisualMotion.tween(620, easing = FastOutSlowInEasing)
                )
                windowMotionComplete = true
                if (readerReady && phase == BookReaderTransitionPhase.ReaderLoading) revealReader()
                if (phase == BookReaderTransitionPhase.Ready && readerRevealAnim.value >= 0.999f) {
                    setPhase(BookReaderTransitionPhase.Reader)
                }
            }
            return true
        }

        motionJob = scope.launch {
            coroutineScope {
                launch {
                    windowProgressAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = VisualMotion.tween(
                            durationMillis = BookReaderMotion.WINDOW_DURATION_MS,
                            easing = LinearEasing
                        )
                    )
                }
                launch {
                    libraryProgressAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = VisualMotion.tween(
                            durationMillis = BookReaderMotion.WINDOW_DURATION_MS,
                            easing = FastOutSlowInEasing
                        )
                    )
                }
            }
            windowMotionComplete = true
            if (phase == BookReaderTransitionPhase.Opening) {
                setPhase(BookReaderTransitionPhase.ReaderLoading)
                if (readerReady) revealReader()
            }
        }
        return true
    }

    fun markReaderReady(expectedSessionId: Long = sessionId) {
        if (expectedSessionId != sessionId || phase !in setOf(
                BookReaderTransitionPhase.Opening, BookReaderTransitionPhase.ReaderLoading)) return
        readerReady = true
        if (phaseState.value == BookReaderTransitionPhase.ReaderLoading &&
            canRevealReader()
        ) {
            revealReader()
        }
    }

    fun updateReaderPaperColor(colorArgb: Int, expectedSessionId: Long = sessionId) {
        if (expectedSessionId != sessionId || activeBookId == null) return
        readerPaperColorArgb = colorArgb
    }

    fun startClose(snapshot: ImageBitmap? = null): Boolean {
        if (phase == BookReaderTransitionPhase.Closing) return true
        val bookId = activeBookId ?: return false
        val anchorKey = activeAnchorKey ?: return false
        if (phaseState.value == BookReaderTransitionPhase.Library) return false
        val visibleReaderAlpha = when (phase) {
            BookReaderTransitionPhase.Reader -> 1f
            BookReaderTransitionPhase.Ready -> 1f - overlayAlpha
            else -> 0f
        }
        val anchor = coverAnchors[anchorKey]
        val targetBounds = sourceBounds ?: anchor?.bounds ?: return false
        val targetRadius = sourceCornerRadiusDp.takeIf { it > 0f }
            ?: anchor?.cornerRadiusDp
            ?: BookReaderMotion.DEFAULT_CORNER_RADIUS_DP
        coverTitleStyle = anchor?.titleStyle ?: coverTitleStyle
        coverShowsReadingProgress = anchor?.showReadingProgress ?: coverShowsReadingProgress

        motionJob?.cancel()
        revealJob?.cancel()
        sourceBounds = targetBounds
        sourceCornerRadiusDp = targetRadius
        closeAnchorKey = anchorKey
        closeSourceLocked = false
        coverFlowReturnReady = false
        closeNavigationIssued = false
        closeGeometryStarted = false
        closingSnapshot = snapshot ?: openingSnapshot.takeUnless { phase == BookReaderTransitionPhase.Reader }
        openingSnapshot = null
        pagePresented = false
        setPhase(BookReaderTransitionPhase.Closing)

        motionJob = scope.launch {
            val exitAlpha = if (transitionPage == null) visibleReaderAlpha else 0f
            readerExitAlphaAnim.snapTo(exitAlpha)
            if (presentation == BookReaderPresentation.CoverFlow) {
                if (exitAlpha > 0f) {
                    readerExitAlphaAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = VisualMotion.tween(BookReaderMotion.CONTENT_EXIT_MS)
                    )
                }
                // The focused cover can move while the reader body fades. Wait for
                // its latest measured bounds, then lock it before the return path.
                if (!coverFlowReturnReady) {
                    for (frame in 0 until 18) {
                        withFrameNanos { }
                        if (phase != BookReaderTransitionPhase.Closing || activeBookId != bookId) {
                            return@launch
                        }
                        if (coverFlowReturnReady) break
                    }
                }
                closeSourceLocked = true
                coverFlowProgressAnim.animateTo(
                    0f,
                    VisualMotion.tween(380, easing = FastOutSlowInEasing)
                )
                clearToLibrary()
                return@launch
            }
            if (exitAlpha > 0f) {
                readerExitAlphaAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = VisualMotion.tween(
                        durationMillis = BookReaderMotion.CONTENT_EXIT_MS,
                        easing = FastOutSlowInEasing
                    )
                )
            }
            if (transitionPage != null) withFrameNanos { }
            closeNavigationIssued = true
        }
        return true
    }

    /** Called after the reader route has been popped and the destination cover can register. */
    fun completeCloseAfterNavigation() {
        val bookId = activeBookId ?: return
        if (presentation != BookReaderPresentation.Window ||
            phase != BookReaderTransitionPhase.Closing || closeGeometryStarted
        ) return
        closeGeometryStarted = true
        closeNavigationIssued = false
        motionJob?.cancel()
        motionJob = scope.launch {
            shellAlphaAnim.snapTo(1f)
            runCloseGeometry(bookId)
        }
    }

    fun consumeCloseNavigation(): Boolean {
        if (!closeNavigationReady) return false
        closeNavigationIssued = false
        return true
    }

    fun fallbackToLibrary() {
        motionJob?.cancel()
        revealJob?.cancel()
        clearToLibrary()
    }

    private fun canRevealReader(): Boolean = windowMotionComplete ||
        (presentation == BookReaderPresentation.CoverFlow && !preparesReaderInMotion && openingSnapshot == null)

    private fun revealReader() {
        if (phase != BookReaderTransitionPhase.ReaderLoading || !canRevealReader()) return
        revealJob?.cancel()
        setPhase(BookReaderTransitionPhase.Ready)
        revealJob = scope.launch {
            val duration = if (preparesReaderInMotion || openingSnapshot != null) {
                // Let the live WebView be composited below the image before we fade it away.
                withFrameNanos { }
                BookReaderMotion.PAGE_HANDOFF_MS
            } else BookReaderMotion.CONTENT_REVEAL_MS
            if (presentation == BookReaderPresentation.CoverFlow) {
                readerRevealAnim.animateTo(
                    1f,
                    VisualMotion.tween(duration, easing = FastOutSlowInEasing)
                )
                if (phaseState.value == BookReaderTransitionPhase.Ready && coverFlowProgressAnim.value >= 0.999f) {
                    setPhase(BookReaderTransitionPhase.Reader)
                    openingSnapshot = null
                }
                return@launch
            }
            coroutineScope {
                launch {
                    readerRevealAnim.animateTo(
                        1f,
                        VisualMotion.tween(
                            duration,
                            easing = FastOutSlowInEasing
                        )
                    )
                }
                launch {
                    shellAlphaAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = VisualMotion.tween(
                            durationMillis = duration,
                            easing = FastOutSlowInEasing
                        )
                    )
                }
            }
            if (phaseState.value == BookReaderTransitionPhase.Ready && windowMotionComplete) {
                setPhase(BookReaderTransitionPhase.Reader)
                openingSnapshot = null
            }
        }
    }

    private suspend fun runCloseGeometry(bookId: String) {
        if (sourceBounds == null) return
        var previousCandidate: BookCoverAnchor? = null
        var stableFrames = 0
        for (frame in 0 until 18) {
            withFrameNanos { }
            if (phase != BookReaderTransitionPhase.Closing || activeBookId != bookId) return
            val candidate = returnAnchor(bookId, allowFallback = frame >= 12)
            stableFrames = if (candidate != null && candidate == previousCandidate) stableFrames + 1 else 0
            previousCandidate = candidate
            if (candidate != null && stableFrames >= 2) {
                coverTitleStyle = candidate.titleStyle
                coverShowsReadingProgress = candidate.showReadingProgress
                sourceBounds = candidate.bounds
                sourceCornerRadiusDp = candidate.cornerRadiusDp
                closeAnchorKey = candidate.key
                break
            }
        }
        closeSourceLocked = true

        val closeWindowBaseDuration = (BookReaderMotion.WINDOW_DURATION_MS *
            windowProgressAnim.value.coerceIn(0f, 1f)).roundToInt()
        val closeEasing = BookReaderMotion.closingTimelineEasing(windowProgressAnim.value)

        coroutineScope {
            launch {
                windowProgressAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = VisualMotion.tween(
                        durationMillis = closeWindowBaseDuration,
                        easing = closeEasing
                    )
                )
            }
            launch {
                libraryProgressAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = VisualMotion.tween(
                        durationMillis = closeWindowBaseDuration,
                        easing = BookReaderMotion.CloseEasing
                    )
                )
            }
        }
        refreshCloseSource(bookId)
        clearToLibrary()
    }

    private fun clearToLibrary() {
        openingSnapshot = null
        closingSnapshot = null
        setPhase(BookReaderTransitionPhase.Library)
        activeBookId = null
        activeAnchorKey = null
        closeAnchorKey = null
        coverPath = null
        coverTitle = ""
        coverTitleStyle = null
        coverBook = null
        coverDownloadState = null
        sourceBounds = null
        readerReady = false
        readerPaperColorArgb = null
        closeNavigationIssued = false
        closeGeometryStarted = false
    }

    private fun selectCoverAnchor(bookId: String, sourceBounds: Rect?, presentation: BookReaderPresentation?): BookCoverAnchor? {
        val candidates = coverAnchors.values.filter { it.bookId == bookId && (presentation == null || it.presentation == presentation) }
        if (candidates.isEmpty()) return null
        if (sourceBounds == null) return candidates.last()
        return candidates.minByOrNull { anchor ->
            rectDistance(anchor.bounds, sourceBounds)
        }
    }

    private fun refreshCloseSource(bookId: String) {
        // CF bounds are supplied after focus restoration. A graphics-layer movement does not
        // necessarily run onGloballyPositioned, so its previously registered rectangle is stale.
        if (presentation == BookReaderPresentation.CoverFlow || closeSourceLocked) return
        if (
            phaseState.value != BookReaderTransitionPhase.Closing ||
            activeBookId != bookId
        ) {
            return
        }
        val refreshed = returnAnchor(bookId, allowFallback = false) ?: return
        sourceBounds = refreshed.bounds
        sourceCornerRadiusDp = refreshed.cornerRadiusDp
        coverShowsReadingProgress = refreshed.showReadingProgress
        closeAnchorKey = refreshed.key
    }

    private fun returnAnchor(bookId: String, allowFallback: Boolean = true): BookCoverAnchor? {
        val candidates = coverAnchors.values.filter {
            it.bookId == bookId && it.presentation == presentation
        }
        return candidates.firstOrNull { it.key == activeAnchorKey }
            ?: candidates.takeIf { allowFallback }?.minByOrNull { anchor ->
                sourceBounds?.let { rectDistance(anchor.bounds, it) } ?: 0f
            }
    }

    private fun rectDistance(first: Rect, second: Rect): Float {
        val left = abs(first.left - second.left)
        val top = abs(first.top - second.top)
        val right = abs(first.right - second.right)
        val bottom = abs(first.bottom - second.bottom)
        return left + top + right + bottom
    }

    private fun setPhase(next: BookReaderTransitionPhase) {
        if (
            phaseState.value == next ||
            phaseState.value.canTransitionTo(next)
        ) {
            phaseState.value = next
        }
    }
}

@Stable
internal class BookReaderAnchorScope(
    val transitionState: BookReaderTransitionState
)

internal val LocalBookReaderAnchorScope =
    staticCompositionLocalOf<BookReaderAnchorScope?> { null }

private class LibraryCoordinateSpace {
    var coordinates: LayoutCoordinates? = null
}

private val LocalLibraryCoordinateSpace = staticCompositionLocalOf<LibraryCoordinateSpace?> { null }

@Composable
internal fun rememberBookReaderTransitionState(): BookReaderTransitionState {
    val scope = rememberCoroutineScope()
    return remember(scope) { BookReaderTransitionState(scope) }
}

@Composable
internal fun Modifier.bookCoverTransitionAnchor(
    bookId: String,
    cornerRadiusDp: Float,
    anchorId: Any? = null,
    titleStyle: BookCoverTitleStyle? = null,
    showReadingProgress: Boolean = com.huangder.lumibooks.ui.theme.LocalCoverReadingProgressEnabled.current,
    presentation: BookReaderPresentation = BookReaderPresentation.Window
): Modifier {
    val anchors = LocalBookReaderAnchorScope.current ?: return this
    val librarySpace = LocalLibraryCoordinateSpace.current
    val anchorKey = remember(bookId, anchorId) {
        anchorId ?: "${BookReaderMotion.sharedKey(bookId)}-${nextCoverAnchorId.getAndIncrement()}"
    }
    DisposableEffect(anchorKey) {
        onDispose { anchors.transitionState.unregisterCoverAnchor(anchorKey) }
    }
    return this
        .onGloballyPositioned { coordinates ->
            val state = anchors.transitionState
            val root = coordinates.findRootCoordinates()
            val library = librarySpace?.coordinates?.takeIf { it.isAttached }
            if (library != null && library.findRootCoordinates() !== root) {
                state.unregisterCoverAnchor(anchorKey)
                return@onGloballyPositioned
            }
            // boundsInRoot clips lazy-list cells to the viewport. The return cover
            // needs its complete rectangle, including a partially visible edge.
            val bounds = root.localBoundingBoxOf(coordinates, clipBounds = false)
            val rootSize = root.size
            val scale = if (state.presentation == BookReaderPresentation.Window && state.usesHeroTransition)
                BookReaderMotion.lerp(1f, BookReaderMotion.LIBRARY_SCALE, state.libraryProgressSnapshot.value)
            else 1f
            val centerX = rootSize.width / 2f
            val centerY = rootSize.height / 2f
            val stableBounds = if (library != null) {
                // Measure inside the transformed library, so scale changes do not
                // alter the return anchor or depend on the previous render frame.
                val localBounds = library.localBoundingBoxOf(coordinates, clipBounds = false)
                val localCenter = Offset(library.size.width / 2f, library.size.height / 2f)
                val origin = root.localPositionOf(library, localCenter) - localCenter
                localBounds.translate(origin)
            } else Rect(
                centerX + (bounds.left - centerX) / scale, centerY + (bounds.top - centerY) / scale,
                centerX + (bounds.right - centerX) / scale, centerY + (bounds.bottom - centerY) / scale)
            anchors.transitionState.registerCoverAnchor(
                anchorKey = anchorKey,
                bookId = bookId,
                bounds = stableBounds,
                cornerRadiusDp = cornerRadiusDp,
                titleStyle = titleStyle,
                showReadingProgress = showReadingProgress,
                presentation = presentation
            )
        }
        .then(
            if (anchors.transitionState.activeBookId == bookId) {
                Modifier.graphicsLayer {
                    alpha = anchors.transitionState.sourceCoverAlpha(
                        bookId = bookId,
                        anchorKey = anchorKey
                    )
                }
            } else {
                Modifier
            }
        )
}

/** One full-screen coordinate space is shared by library content and the floating tab bar. */
@Composable
internal fun Modifier.bookReaderLibraryLayer(
    transition: BookReaderTransitionState,
    blurEnabled: Boolean
): Modifier {
    val allowBlur = blurEnabled && !LocalReduceTransparency.current
    val effects = remember(transition, LocalDensity.current.density, allowBlur) {
        if (allowBlur) arrayOfNulls<androidx.compose.ui.graphics.RenderEffect>(37) else emptyArray()
    }
    return graphicsLayer {
        val active = transition.phase != BookReaderTransitionPhase.Library
        val isCoverFlow = transition.presentation == BookReaderPresentation.CoverFlow
        val progress = if (!active) 0f else if (isCoverFlow)
            transition.coverFlowProgressSnapshot.value.coerceIn(0f, 1f)
        else transition.libraryProgressSnapshot.value.coerceIn(0f, 1f)
        val transitionAlpha = when {
            else -> BookReaderMotion.lerp(1f,
                if (isCoverFlow) 0.65f else BookReaderMotion.LIBRARY_DIM_ALPHA, progress)
        }
        // Restore the shelf as the reader fades, before reversing the cover-flow motion.
        // Otherwise both layers are transparent for one beat and the window background flashes.
        alpha = if (isCoverFlow && transition.phase == BookReaderTransitionPhase.Closing) {
            maxOf(transitionAlpha, 1f - transition.readerExitAlphaSnapshot.value)
        } else transitionAlpha
        val scale = when {
            isCoverFlow -> 1f
            else -> BookReaderMotion.lerp(1f, BookReaderMotion.LIBRARY_SCALE, progress)
        }
        scaleX = scale
        scaleY = scale
        // Half-dp steps reuse effects in both directions instead of allocating one per frame.
        val step = (BookReaderMotion.LIBRARY_BLUR_DP * 2f * progress).roundToInt().coerceIn(0, 36)
        // Avoid rasterizing a full-screen blur alongside EPUB's first WebView frames.
        renderEffect = if (allowBlur && !transition.preparesReaderInMotion &&
            step > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            effects[step] ?: RenderEffect.createBlurEffect(
                step * 0.5f * density, step * 0.5f * density, Shader.TileMode.CLAMP
            ).asComposeRenderEffect().also { effects[step] = it }
        } else null
    }
}

@Composable
internal fun BookReaderLibraryLayer(
    transition: BookReaderTransitionState,
    blurEnabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val coordinateSpace = remember { LibraryCoordinateSpace() }
    val view = LocalView.current
    val density = LocalDensity.current.density
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    // Insets can arrive after the first composition, so wait for attachment and sample
    // again on the next frames instead of permanently falling back to square corners.
    LaunchedEffect(view, density, configuration) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            transition.screenCornerRadiiDp = ScreenCornerRadii.uniform(0f)
            return@LaunchedEffect
        }
        while (!view.isAttachedToWindow) withFrameNanos { }
        withFrameNanos { }
        var radii = screenCornerRadiiPx(view)
        while (radii == null && view.isAttachedToWindow) {
            withFrameNanos { }
            radii = screenCornerRadiiPx(view)
        }
        transition.screenCornerRadiiDp = radii?.map { it / density }
    }
    CompositionLocalProvider(LocalLibraryCoordinateSpace provides coordinateSpace) {
        Box(modifier.fillMaxSize().bookReaderLibraryLayer(transition, blurEnabled)
            .onPlaced { coordinateSpace.coordinates = it }) { content() }
    }
}

/** Clip the incoming full-size reader to the same moving window as its cover shell.
 * The tab bar uses the inverse clip because its host is above Navigation's destinations.
 */
@Composable
internal fun Modifier.bookReaderWindowClip(
    transition: BookReaderTransitionState,
    outside: Boolean = false
): Modifier {
    return drawWithCache {
        val path = Path()
        onDrawWithContent {
            val source = transition.sourceBounds
            val phase = transition.phase
            // Navigation may retain AnimatedVisibility for a frame after Ready. Keep
            // its outside layer occluded when the window becomes the full reader.
            if (outside && phase == BookReaderTransitionPhase.Reader) return@onDrawWithContent
            val isCoverFlow = transition.presentation == BookReaderPresentation.CoverFlow
            val active = source != null &&
                phase != BookReaderTransitionPhase.Library && phase != BookReaderTransitionPhase.Reader
            if (active) {
                val bounds = transition.windowBounds(
                    source, Rect(Offset.Zero, size), BookReaderMotion.CONTROL_POINT_OFFSET_DP.dp.toPx()
                )
                val radii = if (isCoverFlow) {
                    BookReaderMotion.cornerRadii(
                        transition.sourceCornerRadiusDp,
                        transition.screenCornerRadiiDp,
                        transition.coverFlowProgressSnapshot.value
                    )
                } else transition.cornerRadiiSnapshot.value
                fun cornerRadius(value: Float) =
                    value.dp.toPx().coerceIn(0f, bounds.minDimension / 2f)
                path.reset()
                path.addRoundRect(
                    RoundRect(
                        bounds,
                        topLeft = CornerRadius(cornerRadius(radii.topLeft)),
                        topRight = CornerRadius(cornerRadius(radii.topRight)),
                        bottomRight = CornerRadius(cornerRadius(radii.bottomRight)),
                        bottomLeft = CornerRadius(cornerRadius(radii.bottomLeft))
                    )
                )
                clipPath(path, if (outside) ClipOp.Difference else ClipOp.Intersect) { this@onDrawWithContent.drawContent() }
            } else {
                drawContent()
            }
        }
    }
}

@Composable
internal fun rememberBookLoadingIndicatorVisible(transition: BookReaderTransitionState): Boolean {
    val waiting = transition.openingSnapshot == null &&
        (transition.phase == BookReaderTransitionPhase.ReaderLoading ||
        (transition.phase == BookReaderTransitionPhase.Ready &&
            transition.readerRevealSnapshot.value < 0.999f))
    var visible by remember(transition.sessionId) { mutableStateOf(false) }
    LaunchedEffect(transition.sessionId, waiting) {
        visible = false
        if (waiting) {
        delay(if (transition.retainsOpeningCover) 900 else 250)
            visible = true
        }
    }
    return waiting && visible
}

internal fun Modifier.bookTransitionCover(
    transition: BookReaderTransitionState,
    source: Rect,
    target: Rect,
    density: androidx.compose.ui.unit.Density,
    clipCover: Boolean = true
): Modifier = with(density) {
    offset { IntOffset(source.left.roundToInt(), source.top.roundToInt()) }
        .size(source.width.toDp(), source.height.toDp())
        .graphicsLayer {
            val dissolve = transition.coverFadeSnapshot.value
            alpha = transition.coverLayerAlpha(dissolve)
            if (alpha <= 0f) return@graphicsLayer
            val window = transition.windowBounds(source, target, BookReaderMotion.CONTROL_POINT_OFFSET_DP.dp.toPx())
            val scale = BookReaderMotion.coverScale(source, window, target.width)
            val halfWidth = source.width * scale / 2f
            val minCenter = (target.width - source.width * scale) / 2f
            val maxCenter = target.width - minCenter
            val center = if (minCenter <= maxCenter) {
                BookReaderMotion.lerp(window.center.x, window.center.x.coerceIn(minCenter, maxCenter), dissolve)
            } else window.center.x
            scaleX = scale
            scaleY = scale
            translationX = center - source.center.x
            translationY = window.center.y - source.center.y
            if (clipCover) {
                val startRadius = transition.sourceCornerRadiusDp
                shape = RoundedCornerShape(startRadius.dp)
                clip = true
            }
        }
}

/** Fit the whole page inside the moving window, including text near its edges. */
@Composable
internal fun BookTransitionPage(
    page: ImageBitmap,
    transition: BookReaderTransitionState,
    source: Rect,
    target: Rect,
    fadeOverReader: Boolean
) {
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val alpha = if (fadeOverReader) transition.overlayAlpha
                    else transition.transitionPageAlpha(transition.coverFadeSnapshot.value)
                if (alpha <= 0f) return@drawBehind
                val window = transition.windowBounds(source, target, BookReaderMotion.CONTROL_POINT_OFFSET_DP.dp.toPx())
                val fit = minOf(window.width / page.width, window.height / page.height)
                val width = (page.width * fit).roundToInt()
                val height = (page.height * fit).roundToInt()
                if (width <= 0 || height <= 0) return@drawBehind
                drawImage(
                    image = page,
                    dstOffset = IntOffset(
                        (window.center.x - width / 2f).roundToInt(),
                        (window.center.y - height / 2f).roundToInt()
                    ),
                    dstSize = IntSize(width, height),
                    alpha = alpha,
                    filterQuality = FilterQuality.Low
                )
                transition.markTransitionPageDrawn()
            }
    )
}

@Composable
internal fun BookHeroWindowOverlay(
    transition: BookReaderTransitionState,
    modifier: Modifier = Modifier
) {
    if (transition.presentation == BookReaderPresentation.CoverFlow) {
        CoverFlowReaderOverlay(transition, modifier)
        return
    }
    val phase = transition.phase
    if (
        phase != BookReaderTransitionPhase.Opening &&
        phase != BookReaderTransitionPhase.ReaderLoading &&
        phase != BookReaderTransitionPhase.Ready &&
        phase != BookReaderTransitionPhase.Closing
    ) {
        return
    }
    val source = transition.sourceBounds ?: return
    if (source.width <= 0f || source.height <= 0f) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val pageColor = transition.readerPaperColorArgb?.let { Color(readerTransitionPaperColor(it)) }
        ?: AppColors.PageBg
    val page = transition.transitionPage
    val fadeOverReader = page != null && phase == BookReaderTransitionPhase.Ready
    BoxWithConstraints(
        modifier.fillMaxSize().bookReaderWindowClip(transition)
            .then(if (fadeOverReader) Modifier else Modifier.graphicsLayer { alpha = transition.overlayAlpha })
    ) {
        val target = Rect(
            left = 0f,
            top = 0f,
            right = constraints.maxWidth.toFloat(),
            bottom = constraints.maxHeight.toFloat()
        )
        val titleStyle = transition.coverTitleStyle ?: BookCoverTitleStyle(
            fontSizeSp = 14f,
            maxLines = 3,
            paddingDp = 8f,
            color = BookCoverTitleColor.Primary,
            useKaiTi = true,
            textAlignCenter = true
        )
        val titleColor = when (titleStyle.color) {
            BookCoverTitleColor.Primary -> AppColors.TextPrimary
            BookCoverTitleColor.Secondary -> AppColors.TextSecondary
        }
        val titleText = titleStyle.takeCharacters
            ?.let(transition.coverTitle::take)
            ?: transition.coverTitle
        if (!fadeOverReader) {
            Box(Modifier.fillMaxSize().drawBehind {
                val alpha = transition.coverFadeSnapshot.value
                if (alpha > 0f) drawRect(pageColor, alpha = alpha)
            })
        }
        if (page != null) BookTransitionPage(page, transition, source, target, fadeOverReader)

        if (transition.coverBook != null && (phase != BookReaderTransitionPhase.Ready || transition.retainsOpeningCover)) {
            Box(
                modifier = Modifier.bookTransitionCover(transition, source, target, density)
            ) {
                transition.coverPath?.let { coverPath ->
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(coverPath)
                            .memoryCacheKey(
                                bookCoverMemoryCacheKey(
                                    bookId = transition.activeBookId.orEmpty(),
                                    coverPath = coverPath
                                )
                            )
                            .build(),
                        contentDescription = transition.coverTitle.ifBlank { null },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } ?: Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AppColors.BgGray),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = titleText,
                        modifier = Modifier.padding(titleStyle.paddingDp.dp),
                        fontSize = titleStyle.fontSizeSp.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = if (titleStyle.useKaiTi) {
                            resolveAppFontFamily(KaiTi)
                        } else {
                            null
                        },
                        color = titleColor,
                        textAlign = if (titleStyle.textAlignCenter) {
                            TextAlign.Center
                        } else {
                            TextAlign.Start
                        },
                        maxLines = titleStyle.maxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (transition.coverShowsReadingProgress) {
                    transition.coverBook?.let { book ->
                        com.huangder.lumibooks.ui.components.BookCoverReadingProgress(book, compact = true)
                    }
                }

            }
        }

        if (rememberBookLoadingIndicatorVisible(transition)) {
            val retainsCover = transition.retainsOpeningCover
            com.huangder.lumibooks.ui.components.AppLoadingIndicator(
                modifier = Modifier
                    .align(if (retainsCover) Alignment.BottomCenter else Alignment.Center)
                    .padding(bottom = if (retainsCover) 56.dp else 0.dp)
                    .graphicsLayer {
                        alpha = 0.72f * (1f - transition.readerRevealSnapshot.value.coerceIn(0f, 1f))
                    },
                size = 28.dp
            )
        }
    }
}
