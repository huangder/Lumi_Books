package com.huangder.lumibooks.ui.reader

import com.huangder.lumibooks.ui.icons.ControlIcon
import com.huangder.lumibooks.ui.icons.AppIcons

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.content.pm.PackageManager
import android.widget.Toast
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.exponentialDecay
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Offset
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.core.content.ContextCompat
import com.huangder.lumibooks.tts.TtsPlaybackState
import com.huangder.lumibooks.ui.animation.AppEasing
import com.huangder.lumibooks.ui.animation.cardPressEffect
import com.huangder.lumibooks.ui.components.AppLoadingIndicator
import com.huangder.lumibooks.ui.components.ConfigurableBottomSheetBackHandler
import com.huangder.lumibooks.ui.components.ConfigurableBackHandler
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import com.huangder.lumibooks.ui.components.LiquidGlassIconButton
import com.huangder.lumibooks.ui.components.SwipeRevealItem
import com.huangder.lumibooks.ui.components.LiquidGlassMenuHost
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.huangder.lumibooks.ui.components.animateBottomSheetIn
import com.huangder.lumibooks.ui.components.animateBottomSheetOut
import com.huangder.lumibooks.ui.components.LiquidGlassColumnSheetContainer
import com.huangder.lumibooks.ui.components.LiquidGlassSegmentedControl
import com.huangder.lumibooks.ui.components.materialBottomSheetMotion
import com.huangder.lumibooks.ui.components.adaptiveSheetFrame
import com.huangder.lumibooks.ui.components.ReaderSystemBarStyle
import com.huangder.lumibooks.ui.components.readerStatusBarPadding
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily
import com.huangder.lumibooks.R
import com.huangder.lumibooks.util.BookFileAccess
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.huangder.lumibooks.MainActivity
import com.huangder.lumibooks.domain.model.ReaderVolumeKeyAction
import com.huangder.lumibooks.domain.model.CatalogProgressScope
import com.huangder.lumibooks.domain.model.Bookmark
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.domain.model.ReaderBarLayout
import com.huangder.lumibooks.domain.model.ReaderControl
import com.huangder.lumibooks.domain.model.ReaderKind
import com.huangder.lumibooks.domain.model.CbzReadingDirection
import com.huangder.lumibooks.ui.layout.currentAdaptiveWindowInfo
import com.huangder.lumibooks.domain.model.PdfPageMode
import com.huangder.lumibooks.domain.model.PageRenderMode
import com.huangder.lumibooks.pdfconversion.PdfConversionContract
import com.huangder.lumibooks.pdfconversion.PdfConversionEngine
import com.huangder.lumibooks.pdfconversion.PdfConversionState
import com.huangder.lumibooks.mineru.MineruMode
import com.huangder.lumibooks.ui.settings.DetailActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import java.io.Closeable
import java.util.LinkedHashMap
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.Backdrop
import com.huangder.lumibooks.ui.components.AppSheetHeader
import com.huangder.lumibooks.ui.theme.AppPresentation
import com.huangder.lumibooks.ui.components.LiquidGlassSwitch

internal enum class PdfMultiTouchMode {
    UNDECIDED,
    PAN,
    ZOOM
}

private const val PDF_ZOOM_EPSILON = 1.01f
private const val PDF_PAGE_TURN_THRESHOLD_PX = 48f
private const val PDF_ANNOTATION_ZOOM_SLOP_MULTIPLIER = 1.5f
private const val PDF_ANNOTATION_ZOOM_DOMINANCE = 1.35f
private const val PDF_VELOCITY_IDLE_TIMEOUT_MS = 120L
private const val PDF_MAX_FLING_VELOCITY = 12_000f

private const val PAGE_RENDER_MIN_WIDTH_PX = 720
private const val THUMBNAIL_RENDER_WIDTH_PX = 240
private const val CATALOG_PREVIEW_WIDTH_PX = 640
/** 快速翻页时先显示的阅读页预览；清晰图到达后立即覆盖且不会反向降级。 */
private const val PREVIEW_RENDER_WIDTH_PX = 240

/** 漫画双页对开时封面单独成屏，与实体单行本的排布一致。 */
private const val COVER_ALONE_FIRST_PAGE = true

/** 单页渲染失败（被取消 / 内存不足）后的重试次数与退避间隔。 */
private const val PAGE_RENDER_MAX_ATTEMPTS = 3
/** 高分辨率档的单页位图很大，失败重试只会反复分配，这里只给一次重试。 */
private const val PAGE_RENDER_HIGH_RES_MAX_ATTEMPTS = 2
private const val PAGE_RENDER_RETRY_DELAY_MS = 300L
private const val CBZ_BITMAP_FALLBACK_DELAY_MS = 260L
private const val PDF_ZOOM_RENDER_DEBOUNCE_MS = 140L

/** 低清预览宽度：足够铺满页面区域，解码成本极低。 */

internal data class PdfPanResult(
    val offset: Float,
    val edgeDrag: Float
)

/** Applies a finger delta to a bounded zoom offset and returns any outward drag. */
internal fun consumePdfPanDelta(
    offset: Float,
    maxOffset: Float,
    delta: Float,
    edgeDrag: Float = 0f
): PdfPanResult {
    val boundedMax = maxOffset.coerceAtLeast(0f)
    val nextOffset = (offset + delta).coerceIn(-boundedMax, boundedMax)
    val consumed = nextOffset - offset
    val residual = delta - consumed
    val nextEdgeDrag = when {
        residual != 0f -> {
            if (edgeDrag == 0f || kotlin.math.sign(edgeDrag) == kotlin.math.sign(residual)) {
                edgeDrag + residual
            } else {
                residual
            }
        }
        edgeDrag != 0f && delta != 0f && kotlin.math.sign(edgeDrag) != kotlin.math.sign(delta) -> {
            val reduced = edgeDrag + delta
            if (kotlin.math.sign(reduced) == kotlin.math.sign(edgeDrag)) reduced else 0f
        }
        else -> edgeDrag
    }
    return PdfPanResult(nextOffset, nextEdgeDrag)
}

/** Resolves a two-finger gesture without treating small finger-spacing jitter as a pinch. */
internal fun resolvePdfTransformMode(
    panMotion: Float,
    zoomMotion: Float,
    touchSlop: Float,
    preferPan: Boolean,
    zoomLocked: Boolean = false
): PdfMultiTouchMode {
    val boundedSlop = touchSlop.coerceAtLeast(0f)
    // Ignore changes in finger spacing while locked, but keep panning and page turns.
    if (zoomLocked) {
        return if (panMotion >= boundedSlop) PdfMultiTouchMode.PAN else PdfMultiTouchMode.UNDECIDED
    }
    if (preferPan) {
        return when {
            panMotion >= boundedSlop &&
                panMotion >= zoomMotion / PDF_ANNOTATION_ZOOM_DOMINANCE -> PdfMultiTouchMode.PAN
            zoomMotion >= boundedSlop * PDF_ANNOTATION_ZOOM_SLOP_MULTIPLIER &&
                zoomMotion > panMotion * PDF_ANNOTATION_ZOOM_DOMINANCE -> PdfMultiTouchMode.ZOOM
            else -> PdfMultiTouchMode.UNDECIDED
        }
    }
    return when {
        maxOf(panMotion, zoomMotion) < boundedSlop -> PdfMultiTouchMode.UNDECIDED
        zoomMotion > panMotion -> PdfMultiTouchMode.ZOOM
        else -> PdfMultiTouchMode.PAN
    }
}

/** A pinch may end with a pan while both fingers remain down, so release cannot rely on PAN alone. */
internal fun shouldStartPdfPanDecay(
    scale: Float,
    mode: PdfMultiTouchMode,
    navigationGesture: Boolean
): Boolean = navigationGesture && (
    mode == PdfMultiTouchMode.PAN ||
        (scale > PDF_ZOOM_EPSILON && mode == PdfMultiTouchMode.ZOOM)
    )

/** Tracks centroid deltas directly, surviving pointer-count changes that can reset platform velocity. */
internal class PdfPanVelocityEstimator(
    private val idleTimeoutMillis: Long = PDF_VELOCITY_IDLE_TIMEOUT_MS
) {
    private var lastEventTimeMillis = 0L
    private var lastMotionTimeMillis = Long.MIN_VALUE
    private var velocity = Offset.Zero

    fun reset(uptimeMillis: Long) {
        lastEventTimeMillis = uptimeMillis
        lastMotionTimeMillis = Long.MIN_VALUE
        velocity = Offset.Zero
    }

    fun addPan(uptimeMillis: Long, pan: Offset) {
        val elapsedMillis = (uptimeMillis - lastEventTimeMillis).coerceAtLeast(1L)
        lastEventTimeMillis = uptimeMillis
        if (pan.getDistance() < 0.01f) return

        val instantaneous = pan * (1_000f / elapsedMillis)
        velocity = if (lastMotionTimeMillis == Long.MIN_VALUE) {
            instantaneous
        } else {
            velocity * 0.35f + instantaneous * 0.65f
        }
        lastMotionTimeMillis = uptimeMillis
    }

    fun velocityAt(uptimeMillis: Long): Offset {
        if (lastMotionTimeMillis == Long.MIN_VALUE) return Offset.Zero
        val idleMillis = (uptimeMillis - lastMotionTimeMillis).coerceAtLeast(0L)
        if (idleMillis >= idleTimeoutMillis) return Offset.Zero
        val idleFactor = 1f - idleMillis.toFloat() / idleTimeoutMillis
        return velocity * idleFactor
    }
}

internal fun resolvePdfReleaseVelocity(tracked: Offset, estimated: Offset): Offset {
    fun axisVelocity(trackedAxis: Float, estimatedAxis: Float): Float {
        val selected = if (kotlin.math.abs(trackedAxis) >= PDF_MIN_FLING_VELOCITY) {
            trackedAxis
        } else {
            estimatedAxis
        }
        return selected.coerceIn(-PDF_MAX_FLING_VELOCITY, PDF_MAX_FLING_VELOCITY)
    }
    return Offset(
        axisVelocity(tracked.x, estimated.x),
        axisVelocity(tracked.y, estimated.y)
    )
}

internal fun pdfPageForEdgeDrag(
    currentPage: Int,
    pageCount: Int,
    edgeDrag: Float,
    threshold: Float = PDF_PAGE_TURN_THRESHOLD_PX
): Int {
    val target = when {
        edgeDrag <= -threshold -> currentPage + 1
        edgeDrag >= threshold -> currentPage - 1
        else -> currentPage
    }
    return target.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
}

internal fun pdfPageForEdgeTap(
    pageMode: PdfPageMode,
    currentIndex: Int,
    pageCount: Int,
    position: Offset,
    viewport: IntSize,
    edgeSizePx: Float,
    isRightToLeft: Boolean = false
): Int? {
    if (pageCount <= 0 || viewport.width <= 0 || viewport.height <= 0) return null
    if (pageMode == PdfPageMode.VERTICAL_SCROLL) return null
    val edge = edgeSizePx.coerceAtMost(viewport.width / 4f)
    val reverse = pageMode == PdfPageMode.HORIZONTAL_PAGING && isRightToLeft
    val delta = when {
        position.x <= edge -> if (reverse) 1 else -1
        position.x >= viewport.width - edge -> if (reverse) -1 else 1
        else -> return null
    }
    return (currentIndex + delta).coerceIn(0, pageCount - 1)
}

private const val PDF_MIN_FLING_VELOCITY = 80f

/** Continues a zoomed page pan after release until velocity decays or an edge is reached. */
private suspend fun animatePdfPanDecay(
    initialOffset: Float,
    initialVelocity: Float,
    maxOffset: Float,
    initialEdgeDrag: Float = 0f,
    onOffsetChange: (Float) -> Unit,
    onUnconsumedDelta: (Float) -> Unit = {}
): Float {
    if (kotlin.math.abs(initialVelocity) < PDF_MIN_FLING_VELOCITY) return initialEdgeDrag

    val animation = Animatable(initialOffset)
    var currentOffset = initialOffset
    var previousAnimationValue = initialOffset
    var edgeDrag = initialEdgeDrag
    animation.animateDecay(
        initialVelocity = initialVelocity,
        animationSpec = exponentialDecay()
    ) {
        // Animatable.value is the absolute decay position. Compare consecutive animation
        // frames rather than the clamped content offset, otherwise edge residuals compound.
        val delta = value - previousAnimationValue
        previousAnimationValue = value
        val result = consumePdfPanDelta(
            offset = currentOffset,
            maxOffset = maxOffset,
            delta = delta,
            edgeDrag = edgeDrag
        )
        val consumed = result.offset - currentOffset
        currentOffset = result.offset
        edgeDrag = result.edgeDrag
        onOffsetChange(currentOffset)
        onUnconsumedDelta(delta - consumed)
    }
    return edgeDrag
}

private enum class PdfPagerAxis {
    HORIZONTAL,
    VERTICAL
}

private sealed interface PdfConversionSheet {
    data class Confirm(val replaceExisting: Boolean = false) : PdfConversionSheet
    data class Existing(val convertedBookId: String) : PdfConversionSheet
    data class MineruNotConfigured(val replaceExisting: Boolean) : PdfConversionSheet
    data class MineruManual(val replaceExisting: Boolean) : PdfConversionSheet
    data object Progress : PdfConversionSheet
    data class Completed(
        val convertedBookId: String,
        val textPages: Int,
        val totalPages: Int,
        val manualImport: Boolean = false
    ) : PdfConversionSheet
    data object Cancel : PdfConversionSheet
    data class Failure(val errorCode: String) : PdfConversionSheet
}

@Composable
fun RasterReaderScreen(
    bookId: String,
    onNavigateBack: () -> Unit,
    onOpenBook: (String) -> Unit,
    onFirstContentDrawn: () -> Unit = {},
    readerActive: Boolean = true,
    consumeListeningResume: (() -> Boolean)? = null,
    viewModel: ReaderViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val ttsState by viewModel.ttsState.collectAsState()
    val readerTtsPosition by viewModel.readerTtsPosition.collectAsState(com.huangder.lumibooks.tts.ReaderTtsPosition())
    val floatingSubtitlesEnabled by viewModel.floatingSubtitlesEnabled.collectAsState(true)
    var ttsCatalogBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var ttsRevealKey by remember(bookId) { mutableIntStateOf(0) }
    var readerViewportOrigin by remember { mutableStateOf(Offset.Zero) }
    var menuViewportCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val ttsCurrentPage by viewModel.ttsCurrentPage.collectAsState()
    val ttsCurrentSentence by viewModel.ttsSentencePosition.collectAsState()
    val listeningResumePrompt by viewModel.listeningResumePrompt.collectAsState()
    val listeningResumeJumpRequest by viewModel.listeningResumeJumpRequest.collectAsState()
    val ttsStartPrompt by viewModel.ttsStartPrompt.collectAsState()
    val ttsReaderFollowEnabled by viewModel.ttsReaderFollowEnabled.collectAsState()
    val manualListeningBrowse by viewModel.manualListeningBrowse.collectAsState()
    val storedBookmarks by viewModel.bookmarks.collectAsState()
    val bookmarks = remember(storedBookmarks, uiState.epubComicIndex) {
        val index = uiState.epubComicIndex
        if (index == null) storedBookmarks else storedBookmarks.mapNotNull { bookmark ->
            val position = com.huangder.lumibooks.util.epub.EpubComicPosition.decode(bookmark.locatorJson)
                ?: return@mapNotNull null
            index.find(position)?.let { bookmark.copy(chapterIndex = it) }
        }
    }
    val notes by viewModel.notes.collectAsState()
    val conversionState by viewModel.pdfConversionState.collectAsState()
    val mineruMode by viewModel.mineruMode.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = context as? MainActivity

    DisposableEffect(viewModel) {
        onDispose { viewModel.saveAndPause() }
    }

    val book = uiState.book
    val filePath = book?.filePath
    val comicIndex = uiState.epubComicIndex
    val pdfText = rememberPdfTextAnnotations(context, filePath, book?.format == BookFormat.PDF, uiState.contentRevision)
    SideEffect {
        pdfText?.notes = notes
        pdfText?.range = uiState.longPressSelectionRange
        pdfText?.annotationStyle = uiState.annotationStyle
    }
    val pageCount = comicIndex?.pages?.size ?: uiState.chapterCount
    val bookmarkedPages = remember(bookmarks) {
        bookmarks.mapTo(mutableSetOf()) { it.chapterIndex }
    }
    var showMenu by remember { mutableStateOf(false) }
    var showPdfToc by remember { mutableStateOf(false) }
    var showPdfBookmarks by remember { mutableStateOf(false) }
    var pendingBookmarkRemarkId by remember(bookId) { mutableStateOf<String?>(null) }
    var bookmarkRemarkTags by remember(bookId) { mutableStateOf<List<String>>(emptyList()) }
    val availableAnnotationTags by viewModel.annotationTags.collectAsState(initial = emptyList())
    var quickTagTarget by remember(bookId) { mutableStateOf<Pair<String, Boolean>?>(null) }
    var tagEditorTarget by remember(bookId) { mutableStateOf<Pair<String, Boolean>?>(null) }
    LaunchedEffect(quickTagTarget) {
        if (quickTagTarget != null) {
            kotlinx.coroutines.delay(5_000L)
            quickTagTarget = null
        }
    }
    var bookmarkRemarkText by remember(bookId) { mutableStateOf("") }
    var showImageAdjustments by remember { mutableStateOf(false) }
    var annotationMode by remember(bookId) { mutableStateOf(false) }
    var selectedInkTool by remember(bookId) { mutableStateOf(PdfInkTool.PEN) }
    var selectedInkColorSlot by remember(bookId) { mutableStateOf(0) }
    var inkColorExpanded by remember(bookId) { mutableStateOf(false) }
    var conversionSheet by remember { mutableStateOf<PdfConversionSheet?>(null) }
    var showTtsExitDialog by remember(bookId) { mutableStateOf(false) }
    var exitRequested by remember(bookId) { mutableStateOf(false) }
    val completeReaderExit: (Boolean) -> Unit = { keepListening ->
        if (!exitRequested) {
            exitRequested = true
            showTtsExitDialog = false
            val finishExit: () -> Unit = {
                if (uiState.epubComicReader) scope.launch {
                    viewModel.flushEpubComicProgress()
                    onNavigateBack()
                } else onNavigateBack()
            }
            if (keepListening) viewModel.continueTtsOutsideReader(finishExit) else {
                if (viewModel.isListeningToThisBook()) viewModel.stopTts()
                finishExit()
            }
        }
    }
    val exitReader: () -> Unit = {
        viewModel.requestTtsReaderExit(onAsk = { showTtsExitDialog = true }, onExit = completeReaderExit)
    }
    val openBookFromReader: (String) -> Unit = { targetBookId ->
        onOpenBook(targetBookId)
    }
    val isAnySheetOpen = tagEditorTarget != null || showPdfToc || showPdfBookmarks || pendingBookmarkRemarkId != null || conversionSheet != null || showImageAdjustments || pdfText?.editing == true || pdfText?.showNotes == true || pdfText?.actionSheetOpen == true || pdfText?.selection != null
    // 返回手势只负责触发退出：不走"内容跟随手指"的预见式动画，避免与阅读页既有的退出动画叠加。
    ConfigurableBackHandler(
        enabled = !isAnySheetOpen,
        onBack = exitReader
    )
    var pendingReplaceAfterMineruSettings by remember { mutableStateOf(false) }
    var pendingManualReplace by remember { mutableStateOf(false) }
    var observedActiveConversion by remember { mutableStateOf(false) }
    var pendingModePage by remember { mutableStateOf<Int?>(null) }
    val eInkMode = LocalEInkMode.current || uiState.eInkModeEnabled
    val rasterBackgroundColor = if (eInkMode) Color.White else AppColors.WindowBg
    val darkMaskOpacity = uiState.activeThemeDarkMaskOpacity()
    // NavHost keeps the outgoing reader composed during pop animations; it must not
    // overwrite the home screen's system-bar style after navigation has switched.
    if (readerActive) {
        ReaderSystemBarStyle(
            backgroundColor = rasterBackgroundColor,
            useDarkIcons = eInkMode || !LocalIsDarkTheme.current
        )
    }
    val motionEnabled = LocalMotionEnabled.current
    val effectivePdfPageMode = uiState.pdfPageMode
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !eInkMode
    LaunchedEffect(ttsState.errorMessage) {
        val message = ttsState.errorMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        viewModel.clearTtsError()
    }
    val pdfGlassContentScrim = AppColors.WindowBg.copy(alpha = 0.18f)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val mineruSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        conversionSheet = PdfConversionSheet.Confirm(pendingReplaceAfterMineruSettings)
    }
    val manualResultPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            observedActiveConversion = true
            conversionSheet = PdfConversionSheet.Progress
            viewModel.importManualMineruResult(uri, pendingManualReplace)
        }
    }

    fun startConversion(
        replaceExisting: Boolean,
        engine: PdfConversionEngine,
        selectedMineruMode: MineruMode = MineruMode.DISABLED
    ) {
        observedActiveConversion = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        viewModel.startPdfConversion(replaceExisting, engine, selectedMineruMode)
    }

    LaunchedEffect(conversionState) {
        when (val state = conversionState) {
            is PdfConversionState.Running -> observedActiveConversion = true
            is PdfConversionState.Succeeded -> {
                if (observedActiveConversion && state.bookId.isNotEmpty()) {
                    conversionSheet = PdfConversionSheet.Completed(
                        convertedBookId = state.bookId,
                        textPages = state.textPages,
                        totalPages = state.totalPages,
                        manualImport = state.manualImport
                    )
                    observedActiveConversion = false
                }
            }
            is PdfConversionState.Failed -> {
                if (observedActiveConversion) {
                    conversionSheet = PdfConversionSheet.Failure(state.errorCode)
                    observedActiveConversion = false
                }
            }
            PdfConversionState.Cancelled -> observedActiveConversion = false
            PdfConversionState.Idle -> Unit
        }
    }

    if (filePath == null || pageCount <= 0) {
        Box(
            Modifier.fillMaxSize().background(rasterBackgroundColor),
            Alignment.Center
        ) {
            AppLoadingIndicator(background = rasterBackgroundColor)
        }
        return
    }

    // One page source stays alive for the whole reader session: PDF keeps a PdfRenderer open and
    // CBZ keeps the ZIP index open, so rapid scrolling never pays for per-page setup.
    val bookFormat = book?.format
    val contentRevision = uiState.contentRevision
    val catalogScope by viewModel.catalogProgressScope.collectAsState()
    val chapterCatalog = catalogScope == CatalogProgressScope.CHAPTER
    var pdfOutline by remember(filePath, bookFormat, contentRevision) {
        mutableStateOf<List<PdfOutlineEntry>?>(if (bookFormat == BookFormat.PDF) null else emptyList())
    }
    val needsPdfOutline = bookFormat == BookFormat.PDF && (showPdfToc || chapterCatalog)
    LaunchedEffect(filePath, contentRevision, needsPdfOutline) {
        if (needsPdfOutline && pdfOutline == null) {
            pdfOutline = loadPdfOutline(context, filePath)
        }
    }
    val comicChapterGroups = remember(comicIndex, uiState.comicChapterEntries) {
        comicIndex?.let { index ->
            index.pages.mapIndexedNotNull { pageIndex, page ->
                if (index.pages.getOrNull(pageIndex - 1)?.chapterIndex == page.chapterIndex) null
                else index.chapterTitles.getOrNull(page.chapterIndex).orEmpty() to pageIndex
            }
        } ?: uiState.comicChapterEntries.map { it.title to it.chapterIndex }
    }
    var pageSource by remember(filePath, bookFormat, contentRevision) {
        mutableStateOf<BitmapPageSource?>(null)
    }
    var pageSourceFailed by remember(filePath, bookFormat, contentRevision) {
        mutableStateOf(false)
    }
    LaunchedEffect(filePath, bookFormat, contentRevision) {
        pageSourceFailed = false
        pageSource = null
        val source = bookFormat?.let { format ->
            BitmapPageSourceFactory.create(context, filePath, format, comicIndex)
        }
        if (source == null) pageSourceFailed = true else pageSource = source
    }
    DisposableEffect(filePath, bookFormat, contentRevision) {
        onDispose {
            pageSource?.close()
            pageSource = null
        }
    }

    // 页面宽高比（按页缓存）：列表项在首次组合时就能拿到正确高度。
    // 若等到可见后再异步测量，项目高度会从兜底值跳到真实值，
    // 快速滑动（尤其是往回滑）时列表会被这种高度变化打断，表现为"卡在几页之间"。
    val pageAspectRatios = remember(pageSource) { mutableStateMapOf<Int, Float>() }
    val pageHorizontalCrops = remember(pageSource) { mutableStateMapOf<Int, RasterHorizontalCrop>() }
    val pageOriginalWidths = remember(pageSource) { mutableStateMapOf<Int, Int>() }

    val inkStrokes = remember(notes, comicIndex) {
        val decoded = notes.asSequence()
            .filter { if (comicIndex != null) isEpubComicInk(it.type) else it.type == PdfInkPenType || it.type == PdfInkHighlighterType }
            .mapNotNull { note ->
                val imagePage = if (comicIndex != null) {
                    val position = comicPositionFromLocator(note.startLocatorJson) ?: return@mapNotNull null
                    comicIndex.find(position) ?: return@mapNotNull null
                } else note.chapterIndex
                PdfInkStrokeLocatorV1.decode(
                    encoded = note.startLocatorJson,
                    id = note.id,
                    fallbackPage = note.chapterIndex,
                    fallbackColor = note.color
                )?.copy(
                    page = imagePage,
                    createdAt = note.createdAt,
                    tool = if (note.type == PdfInkHighlighterType || note.type == EpubComicInkHighlighterType) PdfInkTool.HIGHLIGHTER else PdfInkTool.PEN,
                    color = note.color
                )
            }
            .toList()
        bridgeLegacyCrossPageStrokes(decoded)
    }

    val startPage = remember(bookId, pageCount) {
        comicIndex?.let { index -> uiState.epubComicPosition?.let(index::restore) }
            ?: restoredRasterPageIndex(book.readingProgress, pageCount)
    }
    val pageMode = PdfPageMode.fromKey(effectivePdfPageMode)
    SideEffect {
        pdfText?.enabled = !annotationMode && !showPdfToc && !showPdfBookmarks &&
            pdfText.editing != true && pdfText.showNotes != true && pdfText.actionSheetOpen != true && tagEditorTarget == null &&
            conversionSheet == null && !showImageAdjustments
        pdfText?.onSelectionStarted = { showMenu = false }
    }
    LaunchedEffect(pageMode, annotationMode, uiState.rasterHorizontalCropEnabled,
        uiState.rasterManualCropEnabled, uiState.rasterManualCrop) {
        pdfText?.clear()
    }
    // 解码清晰度档位（正常 / 高清 / 原图）：跟随全局设置，在顶部栏直接切换。
    val renderMode = PageRenderMode.fromKey(uiState.pageRenderMode)
    val imageAdjustments = uiState.imageAdjustments.forDisplay(eInkMode)
    val manualCropEnabled = uiState.rasterManualCropEnabled
    val manualCrop = uiState.rasterManualCrop
    val horizontalCropEnabled = uiState.rasterHorizontalCropEnabled || manualCropEnabled
    LaunchedEffect(pageSource, horizontalCropEnabled, manualCropEnabled, manualCrop) {
        pageHorizontalCrops.clear()
        if (manualCropEnabled) {
            pageOriginalWidths.forEach { (page, width) ->
                pageHorizontalCrops[page] = manualCrop.forWidth(width)
            }
        }
    }
    val isHorizontal = pageMode == PdfPageMode.HORIZONTAL_PAGING
    val isVerticalPaging = pageMode == PdfPageMode.VERTICAL_PAGING

    // 漫画：双页对开在宽屏或接近正方形的内屏窗口下生效，仍要求横向翻页。
    val isComic = book?.format == BookFormat.CBZ || uiState.epubComicReader
    val readingDirection = CbzReadingDirection.fromKey(uiState.cbzReadingDirection)
        ?: CbzReadingDirection.LEFT_TO_RIGHT
    val isRightToLeft = isComic && readingDirection.isRightToLeft
    val spreadEnabled = isComic && isHorizontal && uiState.twoPageSpreadEnabled &&
        currentAdaptiveWindowInfo().usesWideLayout
    // 分屏（display）序号即阅读顺序序号；从右往左只翻转 HorizontalPager 的排布方向，
    // 页序本身不镜像，这样手绘批注坐标、页码与书签始终是同一套逻辑页号。
    val displayCount = if (spreadEnabled) {
        CbzSpreadPlanner.spreadCount(pageCount, COVER_ALONE_FIRST_PAGE)
    } else {
        pageCount
    }

    fun readingIndexForPage(page: Int): Int =
        if (spreadEnabled) {
            CbzSpreadPlanner.spreadIndexOfPage(page, pageCount, COVER_ALONE_FIRST_PAGE)
        } else {
            page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        }

    fun pageForReadingIndex(readingIndex: Int): Int = if (spreadEnabled) {
        CbzSpreadPlanner
            .spreadFor(readingIndex, pageCount, COVER_ALONE_FIRST_PAGE)
            ?.firstPage
            ?: 0
    } else {
        readingIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startPage)
    val openingPages = remember(startPage, spreadEnabled, pageCount) {
        if (spreadEnabled) {
            val spread = CbzSpreadPlanner.spreadFor(
                readingIndexForPage(startPage), pageCount, COVER_ALONE_FIRST_PAGE)
            listOfNotNull(spread?.firstPage, spread?.secondPage).toSet()
        } else setOf(startPage)
    }
    val openingReadiness = remember(bookId, openingPages) { RasterOpeningReadiness(openingPages) }
    var firstPagePrepared by remember(bookId) { mutableStateOf(false) }
    val currentFirstContentCallback by rememberUpdatedState(onFirstContentDrawn)
    val reportPagePrepared: (Int) -> Unit = remember(openingReadiness) {
        { page -> if (openingReadiness.pagePrepared(page)) {
            firstPagePrepared = true
            currentFirstContentCallback()
        } }
    }
    LaunchedEffect(pageSourceFailed) {
        if (pageSourceFailed) {
            androidx.compose.runtime.withFrameNanos { }
            currentFirstContentCallback()
        }
    }
    val pagerState = rememberPagerState(initialPage = readingIndexForPage(startPage)) { displayCount }
    val verticalPagerState = rememberPagerState(initialPage = startPage) { pageCount }
    val verticalPage by remember {
        derivedStateOf {
            val lastPage = (pageCount - 1).coerceAtLeast(0)
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            when {
                visible.isEmpty() -> startPage.coerceIn(0, lastPage)
                // 已经滚到底：最后一项完整落在视口内，直接算作最后一页，
                // 否则"页码/进度"永远到不了 100%。
                visible.last().index >= lastPage &&
                    visible.last().offset + visible.last().size <= info.viewportEndOffset ->
                    lastPage
                else -> {
                    // 其余情况以视口中线所在的页为准：漫画页很高，
                    // 用"首屏页 + 200px"这类固定阈值会长期停留在一页上。
                    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
                    (visible.firstOrNull { it.offset <= center && it.offset + it.size > center }
                        ?: visible.last()).index.coerceIn(0, lastPage)
                }
            }
        }
    }
    val initialComicFraction = remember(bookId, contentRevision) { uiState.epubComicPosition?.scrollFraction ?: 0f }
    var comicScrollRestored by remember(bookId, contentRevision) { mutableStateOf(initialComicFraction == 0f) }
    LaunchedEffect(pageSource, pageMode) {
        if (!comicScrollRestored && pageMode == PdfPageMode.VERTICAL_SCROLL) {
            val source = pageSource ?: return@LaunchedEffect
            source.pageAspectRatio(startPage)?.let { pageAspectRatios[startPage] = it }
            androidx.compose.runtime.snapshotFlow { listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == startPage }?.size ?: 0 }
                .first { it > 0 }.let { size -> listState.scrollToItem(startPage, (size * initialComicFraction).toInt()) }
        }
        if (pageSource != null) comicScrollRestored = true
    }
    val currentPage = when (pageMode) {
        PdfPageMode.HORIZONTAL_PAGING -> pageForReadingIndex(pagerState.currentPage)
        PdfPageMode.VERTICAL_PAGING -> verticalPagerState.currentPage
        PdfPageMode.VERTICAL_SCROLL -> verticalPage
    }
    LaunchedEffect(comicIndex, pageMode, comicScrollRestored, spreadEnabled) {
        if (comicIndex == null || !comicScrollRestored) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow {
            if (pageMode == PdfPageMode.VERTICAL_SCROLL) {
                val info = listState.layoutInfo
                val first = info.visibleItemsInfo.firstOrNull { it.offset + it.size > info.viewportStartOffset }
                (first?.index ?: startPage) to (first?.let { ((info.viewportStartOffset - it.offset).toFloat() / it.size.coerceAtLeast(1)).coerceIn(0f, 1f) } ?: 0f)
            } else (if (pageMode == PdfPageMode.HORIZONTAL_PAGING) pageForReadingIndex(pagerState.currentPage) else verticalPagerState.currentPage) to 0f
        }.distinctUntilChanged().collect { (page, fraction) ->
            viewModel.onEpubComicPageVisible(page, fraction, contentRevision, pageMode != PdfPageMode.VERTICAL_SCROLL)
        }
    }
    LaunchedEffect(pageSource, horizontalCropEnabled, manualCropEnabled, manualCrop, currentPage, pageCount) {
        val source = pageSource ?: return@LaunchedEffect
        if (!horizontalCropEnabled) return@LaunchedEffect
        coroutineScope {
            (currentPage - 2..currentPage + 2).filter { it in 0 until pageCount }.forEach { page ->
                if (page !in pageHorizontalCrops) launch {
                    val crop = if (manualCropEnabled) {
                        val width = pageOriginalWidths[page] ?: source.pageWidth(page)?.also {
                            pageOriginalWidths[page] = it
                        } ?: 0
                        manualCrop.forWidth(width)
                    } else source.horizontalCrop(page)
                    pageHorizontalCrops[page] = crop
                }
            }
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestCurrentPage by rememberUpdatedState(currentPage)
    val latestPageSource by rememberUpdatedState(pageSource)
    DisposableEffect(lifecycleOwner, bookId, pageCount) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    latestPageSource?.saveResumeSnapshot()
                    if (pageCount > 0) {
                        viewModel.saveProgressDirect(
                            bookId,
                            rasterReadingProgress(latestCurrentPage, pageCount)
                        )
                    }
                    viewModel.onAppBackgrounded()
                }
                Lifecycle.Event.ON_RESUME -> {
                    latestPageSource?.resumeLoading()
                    viewModel.onAppForegrounded()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.onAppForegrounded()
        }
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 先把整本的页面宽高比量好（从当前页向两端扩散），列表项首次组合就能拿到正确高度。
    LaunchedEffect(pageSource, pageCount, startPage) {
        val source = pageSource ?: return@LaunchedEffect
        val lastPage = (pageCount - 1).coerceAtLeast(0)
        val anchor = startPage.coerceIn(0, lastPage)
        (0..lastPage)
            .sortedBy { page -> kotlin.math.abs(page - anchor) }
            .forEach { page ->
                if (pageAspectRatios[page] == null) {
                    source.pageAspectRatio(page, background = true)?.let { ratio -> pageAspectRatios[page] = ratio }
                }
                // 让出主线程，避免整本测量挡住可见页的解码。
                if (page % 4 == 0) yield()
            }
    }

    var returnPage by remember(bookId) { mutableStateOf<Int?>(null) }
    var manualRasterBrowseFrom by remember(bookId, pageMode, spreadEnabled) { mutableStateOf<Int?>(null) }
    val trackListeningBrowse = pageMode != PdfPageMode.VERTICAL_PAGING
    var returnPageToken by remember(bookId) { mutableIntStateOf(0) }
    fun rememberRasterReturnPage() {
        returnPage = currentPage
        returnPageToken++
    }
    fun beginManualRasterNavigation() {
        manualRasterBrowseFrom = null
        if (viewModel.listeningResumePrompt.value != null) rememberRasterReturnPage()
        viewModel.onListeningReaderManualNavigation()
    }
    fun beginManualRasterBrowsing() {
        if (trackListeningBrowse && viewModel.isListeningToThisBook()) {
            manualRasterBrowseFrom = if (pageMode == PdfPageMode.HORIZONTAL_PAGING) pagerState.settledPage
                else listState.firstVisibleItemIndex
            viewModel.onListeningReaderBrowseStarted()
        } else {
            viewModel.onListeningReaderPageTurn()
        }
    }
    suspend fun scrollToPdfPage(targetPage: Int, animate: Boolean = !eInkMode,
        manual: Boolean = true, pageTurn: Boolean = false) {
        // 页面还没准备好时（pageCount 为 0）不能做 coerceIn，否则会抛出空区间异常。
        if (pageCount <= 0) return
        if (manual) {
            pdfText?.clear()
            if (pageTurn) beginManualRasterBrowsing() else beginManualRasterNavigation()
        }
        val page = targetPage.coerceIn(0, pageCount - 1)
        // Announce a distant target before the pager/list has measured it.
        pageSource?.updateViewport(RasterViewport(visiblePages = setOf(page), anchor = page, scrolling = true))
        when (pageMode) {
            PdfPageMode.HORIZONTAL_PAGING -> {
                val displayIndex = readingIndexForPage(page)
                if (animate) pagerState.animateScrollToPage(displayIndex)
                else pagerState.scrollToPage(displayIndex)
            }
            PdfPageMode.VERTICAL_PAGING -> {
                if (animate) verticalPagerState.animateScrollToPage(page)
                else verticalPagerState.scrollToPage(page)
            }
            PdfPageMode.VERTICAL_SCROLL -> {
                if (animate) listState.animateScrollToItem(page) else listState.scrollToItem(page)
            }
        }
    }

    LaunchedEffect(pageMode, pendingModePage) {
        val targetPage = pendingModePage ?: return@LaunchedEffect
        scrollToPdfPage(targetPage, animate = false, manual = false)
        pendingModePage = null
    }

    // 双页对开开关或窗口尺寸变化后，停在原来那一页所在的分屏。
    var settledDisplayPage by remember(bookId) { mutableStateOf(startPage) }
    LaunchedEffect(spreadEnabled, pageMode, pagerState) {
        if (pageMode != PdfPageMode.HORIZONTAL_PAGING) return@LaunchedEffect
        pagerState.scrollToPage(readingIndexForPage(settledDisplayPage))
    }
    LaunchedEffect(spreadEnabled, pageMode, pagerState) {
        if (pageMode != PdfPageMode.HORIZONTAL_PAGING) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { displayIndex -> settledDisplayPage = pageForReadingIndex(displayIndex) }
    }
    // 竖向两种模式直接以页号为准，切换回横向时用它恢复位置。
    LaunchedEffect(pageMode, currentPage) {
        if (pageMode != PdfPageMode.HORIZONTAL_PAGING) settledDisplayPage = currentPage
    }
    LaunchedEffect(pageMode, listState, pagerState, verticalPagerState) {
        val interactions = when (pageMode) {
            PdfPageMode.VERTICAL_SCROLL -> listState.interactionSource
            PdfPageMode.HORIZONTAL_PAGING -> pagerState.interactionSource
            PdfPageMode.VERTICAL_PAGING -> verticalPagerState.interactionSource
        }
        interactions.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) beginManualRasterBrowsing()
        }
    }
    LaunchedEffect(pagerState, listState, pageMode, manualRasterBrowseFrom, manualListeningBrowse?.generation) {
        val from = manualRasterBrowseFrom ?: return@LaunchedEffect
        fun scrolling() = if (pageMode == PdfPageMode.HORIZONTAL_PAGING) pagerState.isScrollInProgress
            else listState.isScrollInProgress
        androidx.compose.runtime.snapshotFlow { scrolling() }.collectLatest { inProgress ->
            if (inProgress) return@collectLatest
            androidx.compose.runtime.withFrameNanos { }
            if (!scrolling() && manualRasterBrowseFrom == from) {
                manualRasterBrowseFrom = null
                viewModel.onListeningReaderBrowseSettled(canPrompt = pageMode == PdfPageMode.VERTICAL_SCROLL ||
                    pagerState.settledPage != from)
            }
        }
    }
    LaunchedEffect(
        bookId,
        pageCount,
        pageMode,
        ttsReaderFollowEnabled,
        ttsState.activeBookId,
        ttsState.playbackState
    ) {
        viewModel.ttsPageTurnRequests.collect { request ->
            if (!viewModel.ttsReaderFollowEnabled.value || !viewModel.isTtsPageTurnRequestActive(request) ||
                request.bookId != bookId ||
                ttsState.activeBookId != bookId ||
                ttsState.playbackState == TtsPlaybackState.IDLE ||
                request.location.pageIndex != 0
            ) return@collect
            val targetPage = request.location.chapterIndex
            if (targetPage !in 0 until pageCount) return@collect
            scrollToPdfPage(targetPage, manual = false)
        }
    }

    val visibleRasterPages = when {
        spreadEnabled -> CbzSpreadPlanner.spreadFor(readingIndexForPage(currentPage),
            pageCount, COVER_ALONE_FIRST_PAGE).let { setOfNotNull(it?.firstPage, it?.secondPage) }
        pageMode == PdfPageMode.VERTICAL_SCROLL -> listState.layoutInfo.let { viewport ->
            viewport.visibleItemsInfo.filter { it.offset < viewport.viewportEndOffset &&
                it.offset + it.size > viewport.viewportStartOffset }.map { it.index }.toSet()
        }
        else -> setOf(currentPage)
    }
    val canShowListeningBrowsePrompt = readerActive && !showMenu && !showPdfToc && !showPdfBookmarks &&
        conversionSheet == null
    val listeningPage = ttsCurrentSentence?.chapterIndex ?: ttsCurrentPage?.location?.chapterIndex
    val listeningPageVisible = listeningPage?.let { it in visibleRasterPages }
    LaunchedEffect(manualListeningBrowse?.generation, manualListeningBrowse?.settled, listeningPageVisible,
        canShowListeningBrowsePrompt, readerActive, trackListeningBrowse, ttsState.activeBookId, ttsState.playbackState) {
        val browse = manualListeningBrowse ?: return@LaunchedEffect
        viewModel.updateManualListeningBrowse(browse.generation,
            listeningPageVisible.takeIf { readerActive && trackListeningBrowse },
            canShowListeningBrowsePrompt && trackListeningBrowse,
            promptWhileBrowsing = pageMode == PdfPageMode.VERTICAL_SCROLL)
    }
    ObserveListeningResume(viewModel, firstPagePrepared && !uiState.isLoading,
        readerActive, currentPage, 0, visibleChapters = visibleRasterPages)

    LaunchedEffect(listeningResumeJumpRequest, readerActive, firstPagePrepared, uiState.isLoading) {
        val position = listeningResumeJumpRequest ?: return@LaunchedEffect
        if (!readerActive || !firstPagePrepared || uiState.isLoading) return@LaunchedEffect
        if (!viewModel.isListeningResumeJumpCurrent(position)) return@LaunchedEffect
        scrollToPdfPage(position.chapterIndex, animate = false, manual = false)
        viewModel.completeListeningResumeJump(position)
    }

    // 当前页是否已收藏（PDF 每页 = 一个 chapterIndex）
    val isCurrentPageBookmarked = bookmarks.any { it.chapterIndex == currentPage }

    LaunchedEffect(currentPage, ttsState.activeBookId, ttsState.playbackState) {
        if (ttsState.activeBookId == bookId &&
            ttsState.playbackState != TtsPlaybackState.IDLE
        ) {
            viewModel.onPdfTtsPageVisible(bookId, currentPage)
        }
    }

    // 目录胶囊拖动定位：拖动中实时跳页，松手时按落点收尾。
    var isCatalogScrubbing by remember(bookId) { mutableStateOf(false) }
    val catalogSeekJob = remember(bookId) { mutableStateOf<Job?>(null) }

    // 进度保存（节流：每翻 3 页才保存一次）
    var lastSavedPage by remember { mutableStateOf(-1) }
    LaunchedEffect(currentPage) {
        if (pageCount <= 0) return@LaunchedEffect
        if (kotlin.math.abs(currentPage - lastSavedPage) < 3) return@LaunchedEffect
        lastSavedPage = currentPage
        // 拖动定位时一帧能跨过几十页，这里只记账不写库，松手后统一保存落点。
        if (isCatalogScrubbing) return@LaunchedEffect
        viewModel.saveProgressDirect(bookId, rasterReadingProgress(currentPage, pageCount))
    }

    // 缩放状态
    var scale by remember { mutableStateOf(1f) }
    var offsetX by remember { mutableStateOf(0f) }
    var offsetY by remember { mutableStateOf(0f) }
    SideEffect { pdfText?.viewportTransform = Triple(scale, offsetX, offsetY) }
    LaunchedEffect(currentPage, spreadEnabled) {
        if (pageMode != PdfPageMode.VERTICAL_SCROLL && pdfText?.dragging != true) pdfText?.clear()
    }
    // A locked zoom is restored when the book opens and retained across paged navigation.
    LaunchedEffect(bookId, uiState.rasterZoomLocked, uiState.rasterZoomScale) {
        if (uiState.rasterZoomLocked) {
            scale = uiState.rasterZoomScale.coerceIn(1f, 5f)
            offsetX = 0f
            offsetY = 0f
        }
    }
    // 惯性平移的收尾动画：新手势开始时取消，避免它继续用旧缩放级别写回位移。
    val zoomPanDecayJob = remember { mutableStateOf<Job?>(null) }
    val rasterDisplayWidth = (LocalConfiguration.current.screenWidthDp * LocalDensity.current.density *
        if (spreadEnabled) 0.5f else 1f).toInt().coerceAtLeast(PAGE_RENDER_MIN_WIDTH_PX)
    val openingComplete = LocalReaderOpeningComplete.current
    LaunchedEffect(pageSource, pageMode, spreadEnabled, rasterDisplayWidth, openingComplete) {
        val source = pageSource ?: return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow {
            val visible = when (pageMode) {
                PdfPageMode.VERTICAL_SCROLL -> listState.layoutInfo.visibleItemsInfo.map { it.index }
                PdfPageMode.HORIZONTAL_PAGING -> pagerState.layoutInfo.visiblePagesInfo.flatMap {
                    if (spreadEnabled) {
                        val pair = CbzSpreadPlanner.spreadFor(it.index, pageCount, COVER_ALONE_FIRST_PAGE)
                        listOfNotNull(pair?.firstPage, pair?.secondPage)
                    } else listOf(it.index)
                }
                PdfPageMode.VERTICAL_PAGING -> verticalPagerState.layoutInfo.visiblePagesInfo.map { it.index }
            }
            val scrolling = isCatalogScrubbing || when (pageMode) {
                PdfPageMode.VERTICAL_SCROLL -> listState.isScrollInProgress
                PdfPageMode.HORIZONTAL_PAGING -> pagerState.isScrollInProgress
                PdfPageMode.VERTICAL_PAGING -> verticalPagerState.isScrollInProgress
            }
            val positions = when (pageMode) {
                PdfPageMode.VERTICAL_SCROLL -> listOf(listState.firstVisibleItemIndex.toFloat(), listState.firstVisibleItemScrollOffset.toFloat())
                PdfPageMode.HORIZONTAL_PAGING -> listOf(pagerState.currentPage.toFloat(), pagerState.currentPageOffsetFraction)
                PdfPageMode.VERTICAL_PAGING -> listOf(verticalPagerState.currentPage.toFloat(), verticalPagerState.currentPageOffsetFraction)
            }
            val anchor = when (pageMode) {
                PdfPageMode.VERTICAL_SCROLL -> verticalPage
                PdfPageMode.HORIZONTAL_PAGING -> pageForReadingIndex(pagerState.currentPage)
                PdfPageMode.VERTICAL_PAGING -> verticalPagerState.currentPage
            }
            RasterViewport(visible.toSet().ifEmpty { setOf(anchor) }, anchor, rasterDisplayWidth,
                spreadEnabled, scrolling, positions + listOf(scale, offsetX, offsetY),
                backgroundPreparationEnabled = openingComplete)
        }.collect(source::updateViewport)
    }
    // 缩放回到 1 时位移必须归零。否则残留的平移会把内容推离屏幕边缘，
    // 在顶部/底部露出一条背景色"白块"，而且只能靠再次缩放才被重新夹取。
    LaunchedEffect(scale) {
        if (scale <= PDF_ZOOM_EPSILON) {
            offsetX = 0f
            offsetY = 0f
            zoomPanDecayJob.value?.cancel()
            zoomPanDecayJob.value = null
        }
    }
    val startTtsWithPermission = rememberTtsStartWithNotificationPermission(bookId) { restore ->
        viewModel.startPdfTts(filePath, currentPage, pageCount, restoreSavedPosition = restore)
    }
    val listeningResumeReady = readerActive && firstPagePrepared && !uiState.isLoading && !isComic
    LaunchedEffect(consumeListeningResume != null, listeningResumeReady) {
        if (listeningResumeReady && consumeListeningResume?.invoke() == true) startTtsWithPermission(true)
    }
    val requestTtsStart: () -> Unit = {
        ttsRevealKey++
        showMenu = false
        viewModel.requestTtsStart(startTtsWithPermission)
    }
    val latestRequestTtsStart by rememberUpdatedState(requestTtsStart)
    val shouldHandleVolumeKeys = readerActive &&
        (uiState.volumeKeyUpAction != ReaderVolumeKeyAction.SYSTEM_VOLUME ||
            uiState.volumeKeyDownAction != ReaderVolumeKeyAction.SYSTEM_VOLUME) &&
        !showMenu &&
        !showPdfToc &&
        !annotationMode &&
        conversionSheet == null &&
        scale <= PDF_ZOOM_EPSILON

    DisposableEffect(
        activity,
        shouldHandleVolumeKeys,
        uiState.volumeKeyUpAction,
        uiState.volumeKeyDownAction,
        isComic,
        pageMode,
        currentPage,
        pageCount
    ) {
        if (!shouldHandleVolumeKeys || activity == null) {
            return@DisposableEffect onDispose { }
        }

        val handler: (KeyEvent) -> Boolean = { event ->
            val action = when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> uiState.volumeKeyUpAction
                KeyEvent.KEYCODE_VOLUME_DOWN -> uiState.volumeKeyDownAction
                else -> ReaderVolumeKeyAction.SYSTEM_VOLUME
            }
            val effectiveAction = resolveReaderVolumeKeyAction(
                action,
                supportsFontSize = false,
                supportsListening = !isComic
            )
            when {
                effectiveAction == ReaderVolumeKeyAction.SYSTEM_VOLUME -> false
                else -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        when (effectiveAction) {
                            ReaderVolumeKeyAction.PREVIOUS_PAGE,
                            ReaderVolumeKeyAction.NEXT_PAGE -> {
                                val delta = if (action == ReaderVolumeKeyAction.PREVIOUS_PAGE) -1 else 1
                                val targetPage = (currentPage + delta).coerceIn(0, pageCount - 1)
                                if (targetPage != currentPage) {
                                    scope.launch { scrollToPdfPage(targetPage, pageTurn = true) }
                                }
                            }
                            ReaderVolumeKeyAction.BRIGHTNESS_DOWN,
                            ReaderVolumeKeyAction.BRIGHTNESS_UP -> {
                                viewModel.adjustBrightnessBy(
                                    if (effectiveAction == ReaderVolumeKeyAction.BRIGHTNESS_UP) 0.05f else -0.05f
                                )
                            }
                            ReaderVolumeKeyAction.TOGGLE_BOOKMARK -> {
                                if (isCurrentPageBookmarked) {
                                    bookmarks.firstOrNull { it.chapterIndex == currentPage }
                                        ?.let(viewModel::deleteBookmark)
                                } else {
                                    val addedId = viewModel.addPdfBookmark(currentPage, book?.title ?: "")
                                    if (addedId != null) quickTagTarget = addedId to true
                                    if (uiState.bookmarkRemarkPromptEnabled) {
                                        pendingBookmarkRemarkId = addedId
                                        bookmarkRemarkText = ""
                                        bookmarkRemarkTags = emptyList()
                                    }
                                }
                            }
                            ReaderVolumeKeyAction.TOGGLE_TTS_SESSION -> viewModel.toggleTtsSession(latestRequestTtsStart)
                            ReaderVolumeKeyAction.TOGGLE_TTS_PLAY_PAUSE -> viewModel.toggleTtsPlayPause()
                            ReaderVolumeKeyAction.SYSTEM_VOLUME,
                            ReaderVolumeKeyAction.FONT_SIZE_DOWN,
                            ReaderVolumeKeyAction.FONT_SIZE_UP -> Unit
                        }
                    }
                    true
                }
            }
        }
        activity.readerVolumeKeyHandler = handler
        onDispose {
            if (activity.readerVolumeKeyHandler === handler) {
                activity.readerVolumeKeyHandler = null
            }
        }
    }

    LaunchedEffect(currentPage, pageMode) {
        // Continuous scrolling uses one transformed document surface, so changing the
        // visible page must not reset the user's zoom or viewport. Pager modes still
        // reset per-page transforms when the page changes.
        if (pageMode != PdfPageMode.VERTICAL_SCROLL) {
            scale = if (uiState.rasterZoomLocked) {
                uiState.rasterZoomScale.coerceIn(1f, 5f)
            } else {
                1f
            }
            offsetX = 0f
            offsetY = 0f
        }
    }

    val toggleRasterBookmark: () -> Unit = {
        if (isCurrentPageBookmarked) {
            bookmarks.firstOrNull { it.chapterIndex == currentPage }
                ?.let { viewModel.deleteBookmark(it) }
        } else {
            val addedId = viewModel.addPdfBookmark(currentPage, book?.title ?: "")
            if (addedId != null) quickTagTarget = addedId to true
            if (uiState.bookmarkRemarkPromptEnabled) {
                pendingBookmarkRemarkId = addedId
                bookmarkRemarkText = ""
                bookmarkRemarkTags = emptyList()
            }
        }
    }
    val toggleRasterPageMode: () -> Unit = {
        pendingModePage = currentPage
        scale = if (uiState.rasterZoomLocked) {
            uiState.rasterZoomScale.coerceIn(1f, 5f)
        } else {
            1f
        }
        offsetX = 0f
        offsetY = 0f
        viewModel.togglePdfPageMode()
    }
    val openRasterConversion: () -> Unit = {
        showMenu = false
        if (conversionState is PdfConversionState.Running) {
            conversionSheet = PdfConversionSheet.Progress
        } else {
            scope.launch {
                val convertedBookId = viewModel.findConvertedPdfBookId()
                conversionSheet = if (convertedBookId == null) {
                    PdfConversionSheet.Confirm()
                } else {
                    PdfConversionSheet.Existing(convertedBookId)
                }
            }
        }
    }

    // Customizable reader menu; null keeps the built-in PDF and comic menus.
    val readerControlSettings = uiState.readerControlSettings
    val rasterControlBinding: ReaderControlBinding? = if (ReaderCustomization.enabled) {
        ReaderControlBinding(
            kind = ReaderKind.RASTER,
            isAvailable = { control ->
                control.supports(ReaderKind.RASTER) && when (control) {
                    ReaderControl.LISTEN, ReaderControl.TTS_PLAY_PAUSE -> !isComic
                    ReaderControl.READING_DIRECTION -> isComic
                    ReaderControl.TWO_PAGE_SPREAD -> isComic && isHorizontal
                    ReaderControl.NOTES -> !isComic && pdfText != null
                    ReaderControl.CONVERT -> !isComic
                    ReaderControl.RENDER_MODE -> !eInkMode
                    else -> true
                }
            },
            isActive = { control ->
                when (control) {
                    ReaderControl.LISTEN -> ttsState.activeBookId == bookId &&
                        ttsState.playbackState != TtsPlaybackState.IDLE
                    ReaderControl.BOOKMARK -> isCurrentPageBookmarked
                    ReaderControl.ZOOM_LOCK -> uiState.rasterZoomLocked
                    ReaderControl.TWO_PAGE_SPREAD -> spreadEnabled
                    else -> false
                }
            },
            perform = { control ->
                when (control) {
                    ReaderControl.PREVIOUS_PAGE, ReaderControl.NEXT_PAGE -> {
                        val delta = if (control == ReaderControl.NEXT_PAGE) 1 else -1
                        val currentIndex = if (isHorizontal) pagerState.currentPage else verticalPagerState.currentPage
                        val limit = if (isHorizontal) displayCount else pageCount
                        val targetIndex = (currentIndex + delta).coerceIn(0, (limit - 1).coerceAtLeast(0))
                        if (targetIndex != currentIndex) {
                            val targetPage = if (isHorizontal) pageForReadingIndex(targetIndex) else targetIndex
                            scope.launch { scrollToPdfPage(targetPage, pageTurn = true) }
                        }
                    }
                    ReaderControl.BACK -> exitReader()
                    ReaderControl.CATALOG -> { showMenu = false; showPdfToc = true }
                    ReaderControl.NOTES -> pdfText?.let { controller ->
                        controller.clear()
                        controller.showNotes = true
                        showMenu = false
                    }
                    ReaderControl.LISTEN -> requestTtsStart()
                    ReaderControl.TTS_PLAY_PAUSE -> viewModel.playOrPauseTts(requestTtsStart)
                    ReaderControl.BOOKMARK -> toggleRasterBookmark()
                    ReaderControl.PAGE_MODE -> toggleRasterPageMode()
                    ReaderControl.ZOOM_LOCK -> viewModel.setRasterZoomLocked(!uiState.rasterZoomLocked, scale)
                    ReaderControl.RENDER_MODE -> viewModel.togglePageRenderMode()
                    ReaderControl.READING_DIRECTION -> viewModel.toggleCbzReadingDirection()
                    ReaderControl.TWO_PAGE_SPREAD -> viewModel.setTwoPageSpreadEnabled(!uiState.twoPageSpreadEnabled)
                    ReaderControl.ANNOTATE -> {
                        annotationMode = !annotationMode
                        inkColorExpanded = false
                        showMenu = true
                    }
                    ReaderControl.BOOKMARK_LIST -> { showMenu = false; showPdfBookmarks = true }
                    ReaderControl.IMAGE_ADJUST -> { showMenu = false; showImageAdjustments = true }
                    ReaderControl.CONVERT -> openRasterConversion()
                    ReaderControl.BRIGHTNESS_UP -> viewModel.adjustBrightnessBy(0.05f)
                    ReaderControl.BRIGHTNESS_DOWN -> viewModel.adjustBrightnessBy(-0.05f)
                    ReaderControl.MENU -> showMenu = !showMenu
                    else -> Unit
                }
            },
            sliderValue = { control ->
                if (control == ReaderControl.BRIGHTNESS_SLIDER) {
                    uiState.brightness.takeIf { it >= 0f } ?: systemBrightnessFraction(context)
                } else 0f
            },
            onSliderChange = { control, value, finished -> applyReaderSlider(viewModel, control, value, finished) },
            progressPercent = if (pageCount > 0) ((currentPage + 1).toFloat() / pageCount * 100f).coerceIn(0f, 100f) else 0f,
            pageLabel = readerPhysicalPageLabel(currentPage, pageCount),
            chapterTitle = book?.title ?: "",
            onCustomize = {
                showMenu = false
                context.startActivity(ReaderCustomization.intent(context, ReaderKind.RASTER))
            }
        )
    } else null
    val rasterTapZones = readerControlSettings.tapZones?.takeIf { rasterControlBinding != null }
    val latestRasterBinding by rememberUpdatedState(rasterControlBinding)
    DisposableEffect(rasterTapZones) {
        val token = rasterTapZones?.let { zones ->
            ReaderTapZoneHook.install(zones) { control ->
                runReaderTapZone(control, latestRasterBinding) { showMenu = !showMenu }
            }
        }
        onDispose { token?.let(ReaderTapZoneHook::uninstall) }
    }

    // 菜单动画（同时淡入+移动，不是先后）
    val menuAlpha = remember { Animatable(0f) }
    LaunchedEffect(showMenu, eInkMode, motionEnabled) {
        if (eInkMode) {
            menuAlpha.snapTo(if (showMenu) 1f else 0f)
        } else if (!motionEnabled) {
            menuAlpha.animateTo(if (showMenu) 1f else 0f, tween(if (showMenu) 120 else 100))
        } else if (showMenu) {
            menuAlpha.animateTo(1f, tween(260, easing = AppEasing.Smooth))
        } else {
            menuAlpha.animateTo(0f, tween(180, easing = AppEasing.Accelerate))
        }
    }

    // In vertical scroll mode the first page is the book cover. Keep a short cover
    // vertically centered in the viewport instead of pinning it to the list top.
    // The measured height is only used as a minimum: tall covers retain their
    // natural scrollable height.
    var scrollViewportHeightPx by remember(bookId) { mutableStateOf(0) }

    val pdfGlassBackdrop = rememberLayerBackdrop()
    val capturePdfBackdrop = isLiquidGlass && openingComplete
    TtsStartDialog(
        position = ttsStartPrompt.takeIf { readerActive },
        chapterTitle = ttsStartPrompt?.let {
            stringResource(R.string.pdf_page_number, it.chapterIndex + 1)
        }.orEmpty(),
        paperColor = rasterBackgroundColor, contentColor = AppColors.TextPrimary,
        eInkMode = eInkMode, backdrop = pdfGlassBackdrop.takeIf { capturePdfBackdrop },
        onDismiss = viewModel::dismissTtsStart, onChoose = viewModel::chooseTtsStart
    )
    TtsExitDialog(
        visible = showTtsExitDialog && readerActive,
        floatingSubtitlesEnabled = floatingSubtitlesEnabled,
        paperColor = rasterBackgroundColor, contentColor = AppColors.TextPrimary,
        eInkMode = eInkMode, backdrop = pdfGlassBackdrop.takeIf { capturePdfBackdrop },
        onDismiss = { showTtsExitDialog = false },
        onExit = { keep, remember -> viewModel.chooseTtsReaderExit(keep, remember, completeReaderExit) }
    )
    val inkPageLayouts = remember(pageSource) { mutableStateMapOf<Int, LayoutCoordinates>() }
    CompositionLocalProvider(LocalRasterPagePrepared provides reportPagePrepared, LocalPdfTextAnnotations provides pdfText,
        LocalRasterInkPages provides inkPageLayouts) {
    LiquidGlassMenuHost(Modifier.fillMaxSize(), backdrop = pdfGlassBackdrop.takeIf { capturePdfBackdrop }) {
    Box(
        Modifier
            .fillMaxSize()
            .background(rasterBackgroundColor)
            .readerStatusBarPadding()
            .onGloballyPositioned { readerViewportOrigin = it.boundsInWindow().topLeft }
    ) {
        // PDF 页面（上下连续滚动 / 上下分页 / 相册式左右分页）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { scrollViewportHeightPx = it.height }
                .then(
                    if (capturePdfBackdrop) Modifier.layerBackdrop(pdfGlassBackdrop)
                    else Modifier
                )
                .pointerInput(pageMode, annotationMode, scale, isRightToLeft, spreadEnabled, pageCount, currentPage, showMenu, inkColorExpanded) {
                    detectTapGestures { position ->
                        if (!showMenu && !annotationMode && scale <= PDF_ZOOM_EPSILON &&
                            ReaderTapZoneHook.dispatch(position.x, position.y, size.width, size.height)
                        ) return@detectTapGestures
                        val currentIndex = if (isHorizontal) pagerState.currentPage else verticalPagerState.currentPage
                        val targetIndex = if (!annotationMode && scale <= PDF_ZOOM_EPSILON) {
                            pdfPageForEdgeTap(
                                pageMode = pageMode,
                                currentIndex = currentIndex,
                                pageCount = if (isHorizontal) displayCount else pageCount,
                                position = position,
                                viewport = size,
                                edgeSizePx = 72.dp.toPx(),
                                isRightToLeft = isRightToLeft
                            )
                        } else null
                        if (targetIndex != null) {
                            if (targetIndex != currentIndex) {
                                val targetPage = if (isHorizontal) pageForReadingIndex(targetIndex) else targetIndex
                                scope.launch { scrollToPdfPage(targetPage, pageTurn = true) }
                            }
                        } else if (annotationMode && inkColorExpanded) {
                            inkColorExpanded = false
                        } else {
                            showMenu = !showMenu
                        }
                    }
                }
                .drawWithContent {
                    drawContent()
                    if (uiState.pageTransition == "wave" && !eInkMode &&
                        (isHorizontal || isVerticalPaging)
                    ) {
                        val progress = (if (isHorizontal) pagerState.currentPageOffsetFraction
                            else verticalPagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                        if (kotlin.math.abs(progress) > 0.001f) {
                            val horizontal = isHorizontal
                            val extent = if (horizontal) size.width else size.height
                            val edge = if (progress < 0f) extent * (1f + progress)
                                else extent * progress
                            val amplitude = (if (horizontal) size.height else size.width) * 0.018f
                            val wavelength = (if (horizontal) size.height else size.width) * 0.72f
                            val path = androidx.compose.ui.graphics.Path()
                            val steps = 24
                            for (step in 0..steps) {
                                val cross = (if (horizontal) size.height else size.width) * step / steps
                                val wave = kotlin.math.sin(cross / wavelength.coerceAtLeast(1f) * (Math.PI * 2.0)).toFloat() * amplitude
                                val x = if (horizontal) edge + wave else cross
                                val y = if (horizontal) cross else edge + wave
                                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path,
                                Color.Black.copy(alpha = 0.28f * kotlin.math.abs(progress)),
                                style = Stroke(width = 12.dp.toPx())
                            )
                            drawPath(
                                path,
                                Color.White.copy(alpha = 0.38f * kotlin.math.abs(progress)),
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                    }
                }
        ) {
            when {
                pageSourceFailed -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (book?.format == BookFormat.CBZ) {
                                stringResource(R.string.cbz_open_failed)
                            } else {
                                stringResource(R.string.pdf_page_load_failed, currentPage + 1)
                            },
                            fontSize = AppType.BodySmall,
                            color = AppColors.TextSecondary
                        )
                    }
                }
                isHorizontal -> {
                    HorizontalPager(
                        state = pagerState,
                        userScrollEnabled = !annotationMode && pdfText?.dragging != true,
                        // 从右往左阅读时整条页序反向排布，使"向右滑动 = 向后翻页"。
                        reverseLayout = isRightToLeft,
                        modifier = Modifier.fillMaxSize()
                    ) { displayIndex ->
                        val spread = if (spreadEnabled) {
                            CbzSpreadPlanner.spreadFor(
                                displayIndex,
                                pageCount,
                                COVER_ALONE_FIRST_PAGE
                            )
                        } else {
                            null
                        }
        if (spread != null) {
                            PdfSpreadPage(
                                firstPage = spread.firstPage,
                                secondPage = spread.secondPage,
                                isRightToLeft = isRightToLeft,
                                pageSource = pageSource,
                                aspectRatios = pageAspectRatios,
                                horizontalCrops = pageHorizontalCrops,
                                horizontalCropEnabled = horizontalCropEnabled,
                                renderMode = renderMode,
                                imageAdjustments = imageAdjustments,
                                annotationMode = annotationMode,
                                activeInkTool = selectedInkTool,
                                activeInkColor = ReaderHighlightPalette
                                    .getOrNull(selectedInkColorSlot)?.first
                                    ?: DefaultReaderHighlightColor,
                                existingStrokes = inkStrokes,
                                onStrokeCommitted = viewModel::addPdfInkStroke,
                                onStrokeErased = viewModel::deletePdfInkStroke
                            )
                        } else {
                            PdfPagerPage(
                                pageIndex = displayIndex,
                                pageCount = displayCount,
                                axis = PdfPagerAxis.HORIZONTAL,
                                pagerState = pagerState,
                                scope = scope,
                                pageSource = pageSource,
                                aspectRatios = pageAspectRatios,
                                horizontalCrops = pageHorizontalCrops,
                                horizontalCropEnabled = horizontalCropEnabled,
                                renderMode = renderMode,
                                imageAdjustments = imageAdjustments,
                                scale = scale,
                                isZoomLocked = uiState.rasterZoomLocked,
                                offsetX = offsetX,
                                offsetY = offsetY,
                                onScaleChange = { scale = it },
                                onOffsetChange = { x, y -> offsetX = x; offsetY = y },
                                annotationMode = annotationMode,
                                activeInkTool = selectedInkTool,
                                activeInkColor = ReaderHighlightPalette
                                    .getOrNull(selectedInkColorSlot)?.first
                                    ?: DefaultReaderHighlightColor,
                                existingStrokes = inkStrokes,
                                onStrokeCommitted = viewModel::addPdfInkStroke,
                                onStrokeErased = viewModel::deletePdfInkStroke,
                                onManualNavigation = ::beginManualRasterBrowsing
                            )
                        }
                    }
                }
                isVerticalPaging -> {
                    VerticalPager(
                        state = verticalPagerState,
                        userScrollEnabled = !annotationMode && pdfText?.dragging != true,
                        modifier = Modifier.fillMaxSize()
                    ) { pageIndex ->
                        PdfPagerPage(
                            pageIndex = pageIndex,
                            pageCount = pageCount,
                            axis = PdfPagerAxis.VERTICAL,
                            pagerState = verticalPagerState,
                            scope = scope,
                            pageSource = pageSource,
                            aspectRatios = pageAspectRatios,
                            horizontalCrops = pageHorizontalCrops,
                            horizontalCropEnabled = horizontalCropEnabled,
                            renderMode = renderMode,
                            imageAdjustments = imageAdjustments,
                            scale = scale,
                            isZoomLocked = uiState.rasterZoomLocked,
                            offsetX = offsetX,
                            offsetY = offsetY,
                            onScaleChange = { scale = it },
                            onOffsetChange = { x, y -> offsetX = x; offsetY = y },
                            annotationMode = annotationMode,
                            activeInkTool = selectedInkTool,
                            activeInkColor = ReaderHighlightPalette.getOrNull(selectedInkColorSlot)?.first
                                ?: DefaultReaderHighlightColor,
                            existingStrokes = inkStrokes,
                            onStrokeCommitted = viewModel::addPdfInkStroke,
                            onStrokeErased = viewModel::deletePdfInkStroke,
                            onManualNavigation = ::beginManualRasterBrowsing
                        )
                    }
                }
                else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(pageMode, annotationMode, uiState.rasterZoomLocked) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                // Let the previous fling run while idle; only a real new touch stops it.
                                zoomPanDecayJob.value?.cancel()
                                zoomPanDecayJob.value = null
                                val velocityTracker = VelocityTracker()
                                val velocityEstimator = PdfPanVelocityEstimator()
                                var trackedPanPosition = Offset.Zero
                                velocityTracker.addPosition(down.uptimeMillis, trackedPanPosition)
                                velocityEstimator.reset(down.uptimeMillis)
                                var releaseUptimeMillis = down.uptimeMillis
                                var transformGesture = false
                                var gestureMode = PdfMultiTouchMode.UNDECIDED
                                var pendingPan = Offset.Zero
                                var pendingZoom = 1f
                                var gestureScale = scale
                                var gestureOffsetX = offsetX
                                var gestureOffsetY = offsetY
                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val eventUptimeMillis = event.changes.maxOfOrNull { it.uptimeMillis }
                                        ?: releaseUptimeMillis
                                    releaseUptimeMillis = eventUptimeMillis
                                    val pressed = event.changes.count { it.pressed }
                                    if (pressed >= 2) {
                                        transformGesture = true
                                        pdfText?.clear()
                                    }
                                    if (pressed == 0) {
                                        break
                                    } else if (pdfText?.dragging != true && pdfText?.holding != true && (transformGesture ||
                                        (!annotationMode && gestureScale > PDF_ZOOM_EPSILON))
                                    ) {
                                        val pan = event.calculatePan()
                                        val zoom = event.calculateZoom()
                                        velocityEstimator.addPan(eventUptimeMillis, pan)
                                        trackedPanPosition += pan
                                        event.changes.maxOfOrNull { it.uptimeMillis }?.let { uptimeMillis ->
                                            velocityTracker.addPosition(uptimeMillis, trackedPanPosition)
                                        }
                                        pendingPan += pan
                                        pendingZoom *= zoom
                                        if (gestureMode == PdfMultiTouchMode.UNDECIDED) {
                                            val zoomMotion = kotlin.math.abs(1f - pendingZoom) *
                                                event.calculateCentroidSize(useCurrent = false)
                                            gestureMode = resolvePdfTransformMode(
                                                panMotion = pendingPan.getDistance(),
                                                zoomMotion = zoomMotion,
                                                touchSlop = viewConfiguration.touchSlop,
                                                preferPan = annotationMode && transformGesture,
                                                zoomLocked = uiState.rasterZoomLocked
                                            )
                                        }
                                        if (gestureMode == PdfMultiTouchMode.ZOOM) {
                                            val newScale = (gestureScale * pendingZoom).coerceIn(1f, 5f)
                                            val maxOffsetX = (newScale - 1f) * size.width / 2f
                                            val maxOffsetY = (newScale - 1f) * size.height / 2f
                                            gestureScale = newScale
                                            gestureOffsetX = (gestureOffsetX + pendingPan.x).coerceIn(-maxOffsetX, maxOffsetX)
                                            gestureOffsetY = (gestureOffsetY + pendingPan.y).coerceIn(-maxOffsetY, maxOffsetY)
                                            scale = gestureScale
                                            offsetX = gestureOffsetX
                                            offsetY = gestureOffsetY
                                            if (gestureScale <= PDF_ZOOM_EPSILON) {
                                                gestureOffsetX = 0f
                                                gestureOffsetY = 0f
                                                offsetX = 0f
                                                offsetY = 0f
                                            }
                                            pendingPan = Offset.Zero
                                            pendingZoom = 1f
                                        } else if (gestureMode == PdfMultiTouchMode.PAN) {
                                            if (gestureScale > PDF_ZOOM_EPSILON) {
                                                val maxOffsetX = (gestureScale - 1f) * size.width / 2f
                                                val maxOffsetY = (gestureScale - 1f) * size.height / 2f
                                                val xResult = consumePdfPanDelta(
                                                    offset = gestureOffsetX,
                                                    maxOffset = maxOffsetX,
                                                    delta = pendingPan.x
                                                )
                                                val beforeOffsetY = gestureOffsetY
                                                val yResult = consumePdfPanDelta(
                                                    offset = beforeOffsetY,
                                                    maxOffset = maxOffsetY,
                                                    delta = pendingPan.y
                                                )
                                                gestureOffsetX = xResult.offset
                                                gestureOffsetY = yResult.offset
                                                offsetX = gestureOffsetX
                                                offsetY = gestureOffsetY
                                                val consumed = gestureOffsetY - beforeOffsetY
                                                val residual = pendingPan.y - consumed
                                                if (residual != 0f) {
                                                    listState.dispatchRawDelta(-residual)
                                                }
                                            } else {
                                                listState.dispatchRawDelta(-pendingPan.y)
                                            }
                                            pendingPan = Offset.Zero
                                            pendingZoom = 1f
                                        }
                                        event.changes.forEach { change ->
                                            if (gestureMode != PdfMultiTouchMode.UNDECIDED && change.positionChanged()) change.consume()
                                        }
                                    }
                                }
                                val navigationGesture = !annotationMode || transformGesture
                                if (shouldStartPdfPanDecay(gestureScale, gestureMode, navigationGesture)) {
                                    val trackedVelocity = velocityTracker.calculateVelocity()
                                    val estimatedVelocity = velocityEstimator.velocityAt(releaseUptimeMillis)
                                    val velocity = resolvePdfReleaseVelocity(
                                        tracked = Offset(trackedVelocity.x, trackedVelocity.y),
                                        estimated = estimatedVelocity
                                    )
                                    zoomPanDecayJob.value = scope.launch {
                                        coroutineScope {
                                            if (gestureScale > PDF_ZOOM_EPSILON) {
                                                launch {
                                                    animatePdfPanDecay(
                                                        initialOffset = gestureOffsetX,
                                                        initialVelocity = velocity.x,
                                                        maxOffset = (gestureScale - 1f) * size.width / 2f,
                                                        onOffsetChange = { value ->
                                                            val liveMax = ((scale - 1f) * size.width / 2f)
                                                                .coerceAtLeast(0f)
                                                            offsetX = value.coerceIn(-liveMax, liveMax)
                                                        }
                                                    )
                                                }
                                            }
                                            animatePdfPanDecay(
                                                initialOffset = gestureOffsetY,
                                                initialVelocity = velocity.y,
                                                maxOffset = (gestureScale - 1f) * size.height / 2f,
                                                onOffsetChange = { value ->
                                                    // 每次写回都按"当前"缩放级别夹取：
                                                    // 若用户在这段动画里缩回原始大小，位移立即归零。
                                                    val liveMax = ((scale - 1f) * size.height / 2f)
                                                        .coerceAtLeast(0f)
                                                    offsetY = value.coerceIn(-liveMax, liveMax)
                                                },
                                                onUnconsumedDelta = { residual ->
                                                    if (residual != 0f) listState.dispatchRawDelta(-residual)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        }
                ) {
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = !annotationMode && pdfText?.dragging != true,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(pageCount) {
                            // A cover shorter than the viewport gets a centered
                            // landing position; subsequent pages keep normal list sizing.
                            val coverMinHeight = if (it == 0 && scrollViewportHeightPx > 0) {
                                with(LocalDensity.current) { scrollViewportHeightPx.toDp() }
                            } else {
                                0.dp
                            }
                            Box(
                                modifier = (if (coverMinHeight > 0.dp) {
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = coverMinHeight)
                                } else {
                                    Modifier
                                }).background(rasterBackgroundColor),
                                contentAlignment = Alignment.Center
                            ) {
                                PdfPageItem(
                                    pageSource = pageSource,
                                    aspectRatios = pageAspectRatios,
                                    horizontalCrops = pageHorizontalCrops,
                                    horizontalCropEnabled = horizontalCropEnabled,
                                    pageIndex = it,
                                    fitToViewport = false,
                                    zoomScale = scale,
                                    renderMode = renderMode,
                                    imageAdjustments = imageAdjustments,
                                    requestSelectedQuality = it == currentPage,
                                    annotationEnabled = true,
                                    annotationInteractive = false,
                                    activeInkTool = selectedInkTool,
                                    activeInkColor = ReaderHighlightPalette.getOrNull(selectedInkColorSlot)?.first
                                        ?: DefaultReaderHighlightColor,
                                    existingStrokes = inkStrokes,
                                    onStrokeCommitted = viewModel::addPdfInkStroke,
                                    onStrokeErased = viewModel::deletePdfInkStroke
                                )
                            }
                        }
                    }
                    if (annotationMode) {
                        PdfDocumentInkCanvas(
                            pageCount = pageCount,
                            listState = listState,
                            horizontalCrops = pageHorizontalCrops,
                            horizontalCropEnabled = horizontalCropEnabled,
                            activeTool = selectedInkTool,
                            activeColor = ReaderHighlightPalette.getOrNull(selectedInkColorSlot)?.first
                                ?: DefaultReaderHighlightColor,
                            strokes = inkStrokes,
                            onStrokeCommitted = viewModel::addPdfInkStroke,
                            onStrokeErased = viewModel::deletePdfInkStroke
                        )
                    }
                }
            }
            }
        }

        val listeningTarget = listeningResumePrompt.takeIf { returnPage == null }
        val cornerTarget = returnPage ?: listeningTarget?.chapterIndex
        val visibleSpread = if (spreadEnabled) CbzSpreadPlanner.spreadFor(
            readingIndexForPage(currentPage), pageCount, COVER_ALONE_FIRST_PAGE) else null
        val targetSide = cornerTarget?.takeUnless { it in visibleRasterPages }?.let { readerReturnSide(it, 0f, currentPage, 0f,
            visibleSpread?.secondPage, visibleSpread?.secondPage?.let { 0f }) }
        val cornerVisible = readerActive && targetSide != null && !showMenu && !isAnySheetOpen &&
            !annotationMode && ttsStartPrompt == null && firstPagePrepared
        ListeningResumeHintExpiry(listeningResumePrompt,
            cornerVisible && listeningTarget != null, viewModel::keepReadingPosition)
        ListeningResumeHintExpiry(returnPage?.let { it to returnPageToken },
            cornerVisible && returnPage != null, { returnPage = null })
        if (cornerVisible) {
            ReaderReturnChip(pageLabel = cornerTarget?.plus(1)?.toString(), side = targetSide ?: ReaderReturnSide.LEFT,
                headphones = listeningTarget != null, paperColor = rasterBackgroundColor,
                contentColor = AppColors.TextPrimary, eInkMode = eInkMode,
                description = stringResource(if (listeningTarget != null)
                    R.string.tts_listening_resume_jump else R.string.reader_link_return),
                entryKey = listeningTarget ?: returnPageToken,
                onClick = {
                    if (listeningTarget != null) {
                        if (viewModel.listeningResumePrompt.value != null) {
                            viewModel.chooseListeningResume(
                                com.huangder.lumibooks.tts.TtsReaderResumeChoice.LISTENING_POSITION, false)
                            rememberRasterReturnPage()
                        }
                    } else cornerTarget?.let { target ->
                        viewModel.onListeningReaderManualNavigation()
                        returnPage = null
                        scope.launch { scrollToPdfPage(target, manual = false) }
                    }
                },
                modifier = Modifier.align(if (targetSide == ReaderReturnSide.RIGHT)
                    Alignment.TopEnd else Alignment.TopStart).statusBarsPadding().padding(
                    start = uiState.readerCornerMargins.resolvedLeftDp(uiState.marginLeftDp).coerceAtLeast(0f).dp,
                    end = uiState.readerCornerMargins.resolvedRightDp(uiState.marginRightDp).coerceAtLeast(0f).dp,
                    top = (uiState.readerCornerMargins.resolvedTopDp() - 10f).coerceAtLeast(0f).dp))
        }

        // ── 顶部栏（淡入淡出）──
        AnimatedVisibility(
            visible = showMenu,
            enter = when {
                eInkMode -> EnterTransition.None
                !motionEnabled -> fadeIn(tween(120))
                else -> slideInVertically(initialOffsetY = { -it }, animationSpec = tween(180, easing = AppEasing.Smooth)) + fadeIn(tween(180))
            },
            exit = when {
                eInkMode -> ExitTransition.None
                !motionEnabled -> fadeOut(tween(100))
                else -> slideOutVertically(targetOffsetY = { -it }, animationSpec = tween(140, easing = AppEasing.Accelerate)) + fadeOut(tween(140))
            },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            if (rasterControlBinding != null) {
                ReaderCustomTopBar(
                    title = book?.title ?: "",
                    onBack = exitReader,
                    layout = readerControlSettings.rasterTop,
                    bottomLayout = readerControlSettings.rasterBottom,
                    binding = rasterControlBinding,
                    style = ReaderControlStyle(AppColors.BgGray, AppColors.TextPrimary, pdfGlassContentScrim, false),
                    bgColor = AppColors.WindowBg
                )
            } else PdfTopBar(
                title = book?.title ?: "",
                currentPage = currentPage,
                pageCount = pageCount,
                pageLabel = readerPhysicalPageLabel(currentPage, pageCount,
                    visibleRasterPages.maxOrNull().takeIf { spreadEnabled }),
                isBookmarked = isCurrentPageBookmarked,
                pageMode = pageMode,
                renderMode = renderMode,
                isZoomLocked = uiState.rasterZoomLocked,
                eInkModeEnabled = eInkMode,
                glassContentScrimColor = pdfGlassContentScrim,
                showTtsAction = !isComic,
                isTtsActive = ttsState.activeBookId == bookId &&
                    ttsState.playbackState != TtsPlaybackState.IDLE,
                onBack = exitReader,
                onPageModeToggle = toggleRasterPageMode,
                onRenderModeToggle = viewModel::togglePageRenderMode,
                onZoomLockToggle = {
                    viewModel.setRasterZoomLocked(!uiState.rasterZoomLocked, scale)
                },
                onTtsToggle = requestTtsStart,
                onBookmarkToggle = toggleRasterBookmark
            )
        }

        // 普通主题使用阅读辅助渐变；液态玻璃直接采样原始书页。
        if (!isLiquidGlass) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = menuAlpha.value }
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to AppColors.WindowBg.copy(alpha = 0f),
                                0.2f to AppColors.WindowBg.copy(alpha = 0.4f),
                                0.5f to AppColors.WindowBg.copy(alpha = 0.8f),
                                0.8f to AppColors.WindowBg.copy(alpha = 0.95f),
                                1.0f to AppColors.WindowBg
                            )
                        )
                    )
            )
        }

        // ── 底部胶囊菜单（淡入+从底部上移）──
        AnimatedVisibility(
            visible = showMenu,
            enter = slideInVertically(
                initialOffsetY = { it / 3 },
                animationSpec = tween(280, easing = AppEasing.Smooth)
            ) + fadeIn(tween(240)),
            exit = slideOutVertically(
                targetOffsetY = { it / 3 },
                animationSpec = tween(220, easing = AppEasing.Accelerate)
            ) + fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize().onGloballyPositioned { menuViewportCoordinates = it }) {
                val chapterStarts = remember(pdfOutline, comicChapterGroups) {
                    pdfOutline.orEmpty().mapNotNull { it.pageIndex } + comicChapterGroups.map { it.second }
                }
                val catalogPages = when {
                    !chapterCatalog -> 0 until pageCount
                    pdfOutline == null -> null
                    else -> rasterCatalogChapterRange(currentPage, pageCount, chapterStarts)
                }
                val catalogProgress = when {
                    catalogPages == null || pageCount <= 0 -> 0f
                    chapterCatalog -> catalogPageProgressPercent(
                        currentPage - catalogPages.first, catalogPages.last - catalogPages.first + 1
                    )
                    else -> ((currentPage + 1).toFloat() / pageCount * 100f).coerceIn(0f, 100f)
                }
                PdfBottomMenu(
                    onCatalogBoundsChanged = { bounds ->
                        val origin = menuViewportCoordinates?.takeIf { it.isAttached }?.boundsInWindow(clipBounds = false)?.topLeft
                        if (origin != null) ttsCatalogBounds = bounds.translate(readerViewportOrigin - origin)
                    },
                    onImageAdjustmentsClick = { showMenu = false; showImageAdjustments = true },
                    chapterTitle = if (isComic) {
                        comicIndex?.pages?.getOrNull(currentPage)?.let { comicIndex.chapterTitles.getOrNull(it.chapterIndex) }
                            ?: uiState.chapterTitles.getOrNull(currentPage) ?: (book?.title ?: "")
                    } else {
                        book?.title ?: ""
                    },
                    chapterProgress = catalogProgress,
                    pageSource = pageSource,
                    catalogPages = catalogPages,
                    conversionState = conversionState,
                    glassContentScrimColor = pdfGlassContentScrim,
                    isComic = isComic,
                    onSwitchBackToEpub = if (uiState.epubComicReader) ({ viewModel.switchBackFromEpubComicReader() }) else null,
                    readingDirection = readingDirection,
                    // 只有当前窗口真正能双页对开时才高亮，避免竖屏下开关看起来"开了但没效果"。
                    twoPageSpreadEnabled = spreadEnabled,
                    showTwoPageSpreadToggle = isHorizontal,
                    onDirectionToggle = {
                        viewModel.toggleCbzReadingDirection()
                    },
                    onTwoPageSpreadToggle = {
                        viewModel.setTwoPageSpreadEnabled(!uiState.twoPageSpreadEnabled)
                    },
                    onConversionClick = openRasterConversion,
                     onCatalogClick = {
                         showMenu = false
                         showPdfToc = true
                     },
                     onCatalogProgressDragStart = {
                         isCatalogScrubbing = true
                     },
                     onCatalogProgressPageChange = { page ->
                         // 拖动过程中就跳到目标页：上一帧还没落地的跳转直接取消，不排队，
                         // 这样松手前页面已经加载好，不会再有"从远处滚动过去"的延迟。
                         catalogSeekJob.value?.cancel()
                         catalogSeekJob.value = scope.launch { scrollToPdfPage(page, animate = false) }
                     },
                     onCatalogProgressDragEnd = { targetPage ->
                         isCatalogScrubbing = false
                         lastSavedPage = targetPage
                         viewModel.saveProgressDirect(
                             bookId,
                             rasterReadingProgress(targetPage, pageCount)
                         )
                         catalogSeekJob.value?.cancel()
                         catalogSeekJob.value = scope.launch {
                             scrollToPdfPage(targetPage, animate = false)
                         }
                     },
                     onAnnotationClick = {
                        annotationMode = !annotationMode
                        inkColorExpanded = false
                        showMenu = true
                    },
                    onNotesClick = pdfText?.let { controller -> {
                        controller.clear()
                        controller.showNotes = true
                        showMenu = false
                    } },
                    onBookmarksClick = {
                        showMenu = false
                        showPdfBookmarks = true
                    },
                    customLayout = rasterControlBinding?.let { readerControlSettings.rasterBottom },
                    controlBinding = rasterControlBinding,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
        val annotationBottomPadding by animateDpAsState(
            targetValue = if (showMenu) 190.dp else 8.dp,
            animationSpec = tween(300, easing = AppEasing.Smooth),
            label = "pdfAnnotationToolBottomPadding"
        )
        AnimatedVisibility(
            visible = annotationMode,
            enter = fadeIn(tween(220)) + slideInVertically(
                initialOffsetY = { it / 2 },
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 360f)
            ),
            exit = fadeOut(tween(180)) + slideOutVertically(
                targetOffsetY = { it / 2 },
                animationSpec = tween(220, easing = AppEasing.Accelerate)
            ),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = 24.dp,
                    bottom = annotationBottomPadding
                )
        ) {
            PdfAnnotationToolCapsule(
                selectedTool = selectedInkTool,
                colorExpanded = inkColorExpanded,
                selectedColorSlot = selectedInkColorSlot,
                onToolSelected = { tool ->
                    if (tool == selectedInkTool && tool != PdfInkTool.ERASER) {
                        inkColorExpanded = !inkColorExpanded
                    } else {
                        selectedInkTool = tool
                        inkColorExpanded = false
                    }
                },
                onColorSelected = { slot ->
                    selectedInkColorSlot = slot
                    inkColorExpanded = false
                }
            )
        }
        ReaderTtsFloatingHost(
            visible = ttsState.activeBookId == bookId &&
                ttsState.playbackState != TtsPlaybackState.IDLE &&
                !showPdfToc && !showPdfBookmarks && conversionSheet == null,
            readerMenuVisible = showMenu,
            position = readerTtsPosition,
            onPositionChange = viewModel::saveReaderTtsPosition,
            catalogBoundsInWindow = ttsCatalogBounds,
            revealKey = ttsRevealKey,
            menuEnterMillis = 280,
            menuExitMillis = 220
        ) { placement ->
            val allowConcurrentPlayback by viewModel.ttsAllowConcurrentPlayback.collectAsState(false)
            TtsPlayerPanel(
                placement = placement,
                allowConcurrentPlayback = allowConcurrentPlayback,
                onAllowConcurrentPlaybackChange = viewModel::saveTtsAllowConcurrentPlayback,
                chapterTitle = comicIndex?.pages?.getOrNull(currentPage)?.let { page ->
                    comicIndex.chapterTitles.getOrNull(page.chapterIndex)
                } ?: uiState.chapterTitles.getOrNull(currentPage) ?: (book?.title ?: ""),
                playbackState = ttsState.playbackState,
                pauseDuration = ttsState.pauseDuration,
                onPauseDurationChange = viewModel::setTtsPauseDuration,
                speechRate = ttsState.speechRate,
                speechRateMode = ttsState.speechRateMode,
                pitch = ttsState.pitch,
                pitchMode = ttsState.pitchMode,
                usesAndroidTts = ttsState.usesAndroidTts,
                sleepTimerRemainingMs = ttsState.sleepTimerRemainingMs,
                sleepTimerDurationMs = ttsState.sleepTimerDurationMs,
                autoPageTurn = ttsState.autoPageTurn,
                onPlayPause = viewModel::toggleTtsPlayPause,
                onStop = viewModel::stopTts,
                onOpenFullscreen = { viewModel.openFullScreenTts(context) },
                onSkipForward = viewModel::ttsSkipForward,
                onSkipBackward = viewModel::ttsSkipBackward,
                onRateChange = viewModel::setTtsSpeechRate,
                onRateModeChange = viewModel::setTtsSpeechRateMode,
                onPitchChange = viewModel::setTtsPitch,
                onPitchModeChange = viewModel::setTtsPitchMode,
                onSetSleepTimer = viewModel::setSleepTimer,
                onCancelSleepTimer = viewModel::cancelSleepTimer,
                onAutoPageTurnChange = viewModel::setTtsAutoPageTurn,
                onReturnToProgress = {
                    viewModel.enableListeningReaderFollow()
                    listeningPage?.let { targetPage ->
                        rememberRasterReturnPage()
                        scope.launch { scrollToPdfPage(targetPage, manual = false) }
                    }
                },
                onStartFromCurrentPage = {
                    viewModel.dismissManualListeningBrowsePrompt()
                    filePath?.let { path ->
                        viewModel.startPdfTts(
                            path,
                            currentPage,
                            pageCount,
                            restoreSavedPosition = false
                        )
                    }
                },
                showFromCurrentPage = canShowListeningBrowsePrompt && trackListeningBrowse &&
                    manualListeningBrowse?.showPrompt == true,
                canReturnToProgress = listeningPageVisible == false,
                readerMenuVisible = showMenu,
                readerBackgroundColor = rasterBackgroundColor,
                readerContentColor = AppColors.TextPrimary
            )
        }

        if (darkMaskOpacity > 0f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = darkMaskOpacity)))
        }

        if (showImageAdjustments) {
            var adjustmentPageWidth by remember(pageSource, currentPage) { mutableStateOf<Int?>(null) }
            LaunchedEffect(pageSource, currentPage) {
                adjustmentPageWidth = pageOriginalWidths[currentPage]
                    ?: pageSource?.pageWidth(currentPage)?.also { pageOriginalWidths[currentPage] = it }
            }
            RasterImageAdjustmentSheet(
                settings = uiState.imageAdjustments,
                onShowReaderStatusBarChange = viewModel::saveShowReaderStatusBar,
                eInk = eInkMode,
                cropMode = if (manualCropEnabled) 2 else if (uiState.rasterHorizontalCropEnabled) 1 else 0,
                manualCrop = manualCrop,
                pageWidth = adjustmentPageWidth,
                onCropModeChange = { mode ->
                    when (mode) {
                        0 -> {
                            viewModel.saveRasterHorizontalCropEnabled(false)
                            viewModel.saveRasterManualCrop(false)
                        }
                        1 -> viewModel.saveRasterHorizontalCropEnabled(true)
                        2 -> viewModel.saveRasterManualCrop(true)
                    }
                },
                onManualCropChange = { viewModel.saveRasterManualCrop(true, it) },
                onManualCropPreview = viewModel::previewRasterManualCrop,
                onBrightness = viewModel::saveImageBrightness,
                onContrast = viewModel::saveImageContrast,
                onSharpen = viewModel::saveImageSharpen,
                onReset = {
                    viewModel.saveImageAdjustments(com.huangder.lumibooks.domain.model.ReaderImageAdjustments())
                    viewModel.saveRasterHorizontalCropEnabled(false)
                    viewModel.saveRasterManualCrop(false, RasterManualCrop())
                },
                onDismiss = {
                    if (viewModel.uiState.value.rasterManualCropEnabled) viewModel.saveRasterManualCrop(true)
                    showImageAdjustments = false
                }
            )
        }

        // ── PDF 目录缩略图 Sheet ──
        pdfText?.let { controller ->
            var annotationJumpJob by remember(controller) { mutableStateOf<Job?>(null) }
            PdfTextAnnotationOverlays(controller, viewModel, uiState.selectionMenuItems, availableAnnotationTags,
                pdfGlassBackdrop.takeIf { capturePdfBackdrop }, pageCount = pageCount,
                showSearchNavigation = readerActive && openingComplete && !showMenu && !isAnySheetOpen && !annotationMode,
                searchNavigationModifier = Modifier.align(Alignment.BottomCenter),
                solidSearchNavigation = eInkMode,
                onEditTags = { tagEditorTarget = it.syncId to false },
                onJump = { note ->
                    controller.showNotes = false
                    controller.clear()
                    controller.flash = null
                    annotationJumpJob?.cancel()
                    annotationJumpJob = scope.launch {
                        scale = 1f
                        offsetX = 0f
                        offsetY = 0f
                        scrollToPdfPage(note.chapterIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0)), animate = false)
                        val locator = PdfTextLocator.decode(note.startLocatorJson)
                        val model = try { if (locator != null) controller.session.page(note.chapterIndex) else null }
                            catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) { null }
                        if (model != null && locator?.matches(model) == true) {
                            if (pageMode == PdfPageMode.VERTICAL_SCROLL) {
                                androidx.compose.runtime.withFrameNanos { }
                                val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == note.chapterIndex }
                                if (item != null) {
                                    val top = locator.quads.minOf { it.top }
                                    listState.scrollBy(top * item.size - scrollViewportHeightPx * 0.3f)
                                }
                            }
                            controller.flash = note
                            delay(1600)
                            if (controller.flash == note) controller.flash = null
                        }
                    }
                })
        }

        PdfTocSheet(
            visible = showPdfToc,
            pageSource = pageSource,
            pageCount = pageCount,
            currentPage = currentPage,
            bookmarkedPages = bookmarkedPages,
            outline = pdfOutline,
            chapterGroups = comicChapterGroups,
            onPageSelected = { page ->
                scope.launch {
                    scrollToPdfPage(page)
                }
                showPdfToc = false
            },
            onDismiss = { showPdfToc = false },
            motionEnabled = motionEnabled,
            eInkModeEnabled = eInkMode
        )

        PdfBookmarksSheet(
            visible = showPdfBookmarks,
            glassBackdrop = pdfGlassBackdrop.takeIf { capturePdfBackdrop },
            bookmarks = bookmarks,
            currentPage = currentPage,
            bookmarkRemarkPromptEnabled = uiState.bookmarkRemarkPromptEnabled,
            onBookmarkRemarkPromptEnabledChange = viewModel::saveBookmarkRemarkPromptEnabled,
            onPageSelected = { page ->
                scope.launch { scrollToPdfPage(page) }
                showPdfBookmarks = false
            },
            onDelete = viewModel::deleteBookmark,
            availableTags = availableAnnotationTags,
            onEditRemark = { bookmark, remark, tags -> viewModel.updateBookmarkRemarkAndTags(bookmark.syncId, remark, tags) },
            onCreateTag = viewModel::createAnnotationTag,
            onEditTags = { tagEditorTarget = it.syncId to true },
            onDismiss = { showPdfBookmarks = false },
            eInkModeEnabled = eInkMode
        )

        ReaderBookmarkRemarkSheet(
            onCreateTag = viewModel::createAnnotationTag,
            bookmarkId = pendingBookmarkRemarkId,
            text = bookmarkRemarkText,
            onTextChange = { bookmarkRemarkText = it },
            tags = bookmarkRemarkTags,
            availableTags = availableAnnotationTags,
            onTagsChange = { bookmarkRemarkTags = it },
            onConfirm = { id, remark -> viewModel.updateBookmarkRemarkAndTags(id, remark, bookmarkRemarkTags); quickTagTarget = null },
            onDismiss = { pendingBookmarkRemarkId = null; bookmarkRemarkText = "" }
        )
        ReaderAnnotationTagControls(
            backdrop = pdfGlassBackdrop.takeIf { capturePdfBackdrop },
            quickTarget = quickTagTarget.takeIf { pendingBookmarkRemarkId == null },
            editingTarget = tagEditorTarget,
            bookmarks = bookmarks,
            notes = notes,
            availableTags = availableAnnotationTags,
            viewModel = viewModel,
            onQuickClick = { tagEditorTarget = it; quickTagTarget = null },
            onEditorDismiss = { tagEditorTarget = null }
        )

        conversionSheet?.let { sheet ->
            PdfConversionBottomSheet(
                sheet = sheet,
                conversionState = conversionState,
                onDismiss = { conversionSheet = null },
                onSheetChange = { conversionSheet = it },
                mineruMode = mineruMode,
                onStartLocal = { replaceExisting ->
                    startConversion(
                        replaceExisting = replaceExisting,
                        engine = PdfConversionEngine.LOCAL
                    )
                },
                onStartMineru = { replaceExisting, selectedMode ->
                    startConversion(
                        replaceExisting = replaceExisting,
                        engine = PdfConversionEngine.MINERU,
                        selectedMineruMode = selectedMode
                    )
                },
                onOpenMineruSettings = { replaceExisting ->
                    pendingReplaceAfterMineruSettings = replaceExisting
                    runCatching {
                        mineruSettingsLauncher.launch(
                            android.content.Intent(context, DetailActivity::class.java)
                                .putExtra("category", "mineru")
                        )
                    }.onFailure {
                        Toast.makeText(
                            context,
                            R.string.pdf_convert_error_mineru_not_configured,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                onOpenMineruWebsite = {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(com.huangder.lumibooks.mineru.MineruConfig.MANUAL_WEB_URL)
                            )
                        )
                    }.onFailure {
                        Toast.makeText(context, R.string.network_error, Toast.LENGTH_LONG).show()
                    }
                },
                onPickManualResult = { replaceExisting ->
                    pendingManualReplace = replaceExisting
                    runCatching {
                        manualResultPicker.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "text/markdown",
                                "text/plain",
                                "application/octet-stream"
                            )
                        )
                    }.onFailure {
                        Toast.makeText(context, R.string.mineru_manual_import_failed, Toast.LENGTH_LONG).show()
                    }
                },
                onOpenExisting = openBookFromReader,
                onCancelConversion = viewModel::cancelPdfConversion,
                onStayPdf = viewModel::consumePdfConversionResult,
                onOpenConverted = { convertedBookId ->
                    viewModel.consumePdfConversionResult()
                    openBookFromReader(convertedBookId)
                }
            )
        }
    }
}
}

}

@Composable
private fun PdfPagerPage(
    pageIndex: Int,
    pageCount: Int,
    axis: PdfPagerAxis,
    pagerState: androidx.compose.foundation.pager.PagerState,
    scope: kotlinx.coroutines.CoroutineScope,
    pageSource: BitmapPageSource?,
    aspectRatios: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, Float>,
    horizontalCrops: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, RasterHorizontalCrop>,
    horizontalCropEnabled: Boolean,
    renderMode: PageRenderMode,
    imageAdjustments: com.huangder.lumibooks.domain.model.ReaderImageAdjustments,
    scale: Float,
    isZoomLocked: Boolean,
    offsetX: Float,
    offsetY: Float,
    onScaleChange: (Float) -> Unit,
    onOffsetChange: (Float, Float) -> Unit,
    annotationMode: Boolean,
    activeInkTool: PdfInkTool,
    activeInkColor: String,
    existingStrokes: List<PdfInkStroke>,
    onStrokeCommitted: (PdfInkStroke) -> Unit,
    onStrokeErased: (PdfInkStroke) -> Unit,
    onManualNavigation: () -> Unit
) {
    val textAnnotations = LocalPdfTextAnnotations.current
    val latestScale = rememberUpdatedState(scale)
    val latestOffsetX = rememberUpdatedState(offsetX)
    val latestOffsetY = rememberUpdatedState(offsetY)
    val panDecayJob = remember { mutableStateOf<Job?>(null) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(pageIndex, axis, annotationMode, isZoomLocked) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Let the previous fling run while idle; only a real new touch stops it.
                    panDecayJob.value?.cancel()
                    panDecayJob.value = null
                    val velocityTracker = VelocityTracker()
                    val velocityEstimator = PdfPanVelocityEstimator()
                    var trackedPanPosition = Offset.Zero
                    velocityTracker.addPosition(down.uptimeMillis, trackedPanPosition)
                    velocityEstimator.reset(down.uptimeMillis)
                    var releaseUptimeMillis = down.uptimeMillis
                    var pointersPressed: Boolean
                    var transformGesture = false
                    var gestureMode = PdfMultiTouchMode.UNDECIDED
                    var documentPan = 0f
                    var edgeDrag = 0f
                    var pendingPan = Offset.Zero
                    var pendingZoom = 1f
                    var gestureScale = latestScale.value
                    var gestureOffsetX = latestOffsetX.value
                    var gestureOffsetY = latestOffsetY.value
                    do {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val eventUptimeMillis = event.changes.maxOfOrNull { it.uptimeMillis }
                            ?: releaseUptimeMillis
                        releaseUptimeMillis = eventUptimeMillis
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            transformGesture = true
                            textAnnotations?.clear()
                        }
                        if (textAnnotations?.dragging != true && textAnnotations?.holding != true && (transformGesture || (!annotationMode && gestureScale > PDF_ZOOM_EPSILON))) {
                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            velocityEstimator.addPan(eventUptimeMillis, pan)
                            trackedPanPosition += pan
                            event.changes.maxOfOrNull { it.uptimeMillis }?.let { uptimeMillis ->
                                velocityTracker.addPosition(uptimeMillis, trackedPanPosition)
                            }
                            pendingPan += pan
                            pendingZoom *= zoom
                            if (gestureMode == PdfMultiTouchMode.UNDECIDED) {
                                val zoomMotion = kotlin.math.abs(1f - pendingZoom) *
                                    event.calculateCentroidSize(useCurrent = false)
                                gestureMode = resolvePdfTransformMode(
                                    panMotion = pendingPan.getDistance(),
                                    zoomMotion = zoomMotion,
                                    touchSlop = viewConfiguration.touchSlop,
                                    preferPan = annotationMode && transformGesture,
                                    zoomLocked = isZoomLocked
                                )
                            }
                            if (gestureMode == PdfMultiTouchMode.PAN) {
                                val delta = if (axis == PdfPagerAxis.HORIZONTAL) pendingPan.x else pendingPan.y
                                if (gestureScale > PDF_ZOOM_EPSILON) {
                                    val xResult = consumePdfPanDelta(
                                        offset = gestureOffsetX,
                                        maxOffset = (gestureScale - 1f) * size.width / 2f,
                                        delta = pendingPan.x,
                                        edgeDrag = if (axis == PdfPagerAxis.HORIZONTAL) edgeDrag else 0f
                                    )
                                    val yResult = consumePdfPanDelta(
                                        offset = gestureOffsetY,
                                        maxOffset = (gestureScale - 1f) * size.height / 2f,
                                        delta = pendingPan.y,
                                        edgeDrag = if (axis == PdfPagerAxis.VERTICAL) edgeDrag else 0f
                                    )
                                    edgeDrag = if (axis == PdfPagerAxis.HORIZONTAL) {
                                        xResult.edgeDrag
                                    } else {
                                        yResult.edgeDrag
                                    }
                                    gestureOffsetX = xResult.offset
                                    gestureOffsetY = yResult.offset
                                    onOffsetChange(gestureOffsetX, gestureOffsetY)
                                } else {
                                    documentPan += delta
                                    pagerState.dispatchRawDelta(-delta)
                                }
                                pendingPan = Offset.Zero
                                pendingZoom = 1f
                            } else if (gestureMode == PdfMultiTouchMode.ZOOM) {
                                val newScale = (gestureScale * pendingZoom).coerceIn(1f, 5f)
                                val maxOffsetX = (newScale - 1f) * size.width / 2f
                                val maxOffsetY = (newScale - 1f) * size.height / 2f
                                gestureScale = newScale
                                gestureOffsetX = (gestureOffsetX + pendingPan.x).coerceIn(-maxOffsetX, maxOffsetX)
                                gestureOffsetY = (gestureOffsetY + pendingPan.y).coerceIn(-maxOffsetY, maxOffsetY)
                                onScaleChange(newScale)
                                onOffsetChange(gestureOffsetX, gestureOffsetY)
                                pendingPan = Offset.Zero
                                pendingZoom = 1f
                            }
                            event.changes.forEach { change ->
                                if (gestureMode != PdfMultiTouchMode.UNDECIDED && change.positionChanged()) change.consume()
                            }
                        }
                        pointersPressed = event.changes.any { it.pressed }
                    } while (pointersPressed)
                    panDecayJob.value = scope.launch {
                        var finalEdgeDrag = edgeDrag
                        val navigationGesture = !annotationMode || transformGesture
                        if (shouldStartPdfPanDecay(gestureScale, gestureMode, navigationGesture)) {
                            val trackedVelocity = velocityTracker.calculateVelocity()
                            val estimatedVelocity = velocityEstimator.velocityAt(releaseUptimeMillis)
                            val velocity = resolvePdfReleaseVelocity(
                                tracked = Offset(trackedVelocity.x, trackedVelocity.y),
                                estimated = estimatedVelocity
                            )
                            val initialOffset = if (axis == PdfPagerAxis.HORIZONTAL) gestureOffsetX else gestureOffsetY
                            val maxOffset = (gestureScale - 1f) *
                                (if (axis == PdfPagerAxis.HORIZONTAL) size.width else size.height) / 2f
                            coroutineScope {
                                if (gestureScale > PDF_ZOOM_EPSILON) {
                                    launch {
                                        val crossInitial = if (axis == PdfPagerAxis.HORIZONTAL) {
                                            gestureOffsetY
                                        } else {
                                            gestureOffsetX
                                        }
                                        val crossVelocity = if (axis == PdfPagerAxis.HORIZONTAL) {
                                            velocity.y
                                        } else {
                                            velocity.x
                                        }
                                        val crossMax = (gestureScale - 1f) *
                                            (if (axis == PdfPagerAxis.HORIZONTAL) size.height else size.width) / 2f
                                        animatePdfPanDecay(
                                            initialOffset = crossInitial,
                                            initialVelocity = crossVelocity,
                                            maxOffset = crossMax,
                                            onOffsetChange = { offset ->
                                                val liveMax = ((latestScale.value - 1f) *
                                                    (if (axis == PdfPagerAxis.HORIZONTAL) size.height else size.width) / 2f)
                                                    .coerceAtLeast(0f)
                                                val clamped = offset.coerceIn(-liveMax, liveMax)
                                                if (axis == PdfPagerAxis.HORIZONTAL) {
                                                    gestureOffsetY = clamped
                                                } else {
                                                    gestureOffsetX = clamped
                                                }
                                                onOffsetChange(gestureOffsetX, gestureOffsetY)
                                            }
                                        )
                                    }
                                }
                                finalEdgeDrag = animatePdfPanDecay(
                                    initialOffset = initialOffset,
                                    initialVelocity = if (axis == PdfPagerAxis.HORIZONTAL) velocity.x else velocity.y,
                                    maxOffset = maxOffset,
                                    initialEdgeDrag = edgeDrag,
                                    onOffsetChange = { offset ->
                                        // 按"当前"缩放级别夹取，缩回原始大小后不会再被旧的位移量推回去。
                                        val liveMax = ((latestScale.value - 1f) *
                                            (if (axis == PdfPagerAxis.HORIZONTAL) size.width else size.height) / 2f)
                                            .coerceAtLeast(0f)
                                        val clamped = offset.coerceIn(-liveMax, liveMax)
                                        if (axis == PdfPagerAxis.HORIZONTAL) {
                                            gestureOffsetX = clamped
                                        } else {
                                            gestureOffsetY = clamped
                                        }
                                        onOffsetChange(gestureOffsetX, gestureOffsetY)
                                    }
                                )
                            }
                        }
                        val targetPage = if (navigationGesture &&
                            gestureScale > PDF_ZOOM_EPSILON && gestureMode == PdfMultiTouchMode.PAN
                        ) {
                            pdfPageForEdgeDrag(pageIndex, pageCount, finalEdgeDrag)
                        } else if (navigationGesture && transformGesture && gestureMode == PdfMultiTouchMode.PAN) {
                            when {
                                documentPan + finalEdgeDrag < -PDF_PAGE_TURN_THRESHOLD_PX -> pageIndex + 1
                                documentPan + finalEdgeDrag > PDF_PAGE_TURN_THRESHOLD_PX -> pageIndex - 1
                                else -> pageIndex
                            }.coerceIn(0, pageCount - 1)
                        } else {
                            pageIndex
                        }
                        val shouldSettlePager = navigationGesture &&
                            transformGesture &&
                            gestureScale <= PDF_ZOOM_EPSILON &&
                            gestureMode == PdfMultiTouchMode.PAN
                        if (targetPage != pageIndex || shouldSettlePager) {
                            onManualNavigation()
                            pagerState.animateScrollToPage(targetPage)
                        }
                    }
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offsetX
                translationY = offsetY
            },
        contentAlignment = Alignment.Center
    ) {
        PdfPageItem(
            pageSource = pageSource,
            aspectRatios = aspectRatios,
            horizontalCrops = horizontalCrops,
            horizontalCropEnabled = horizontalCropEnabled,
            pageIndex = pageIndex,
            fitToViewport = true,
            // Pager 会预组合相邻页；只给当前页补缩放分辨率，避免同时分配三张大图。
            zoomScale = if (pageIndex == pagerState.currentPage) scale else 1f,
            renderMode = renderMode,
            imageAdjustments = imageAdjustments,
            requestSelectedQuality = pageIndex == pagerState.currentPage,
            annotationEnabled = true,
            annotationInteractive = annotationMode,
            activeInkTool = activeInkTool,
            activeInkColor = activeInkColor,
            existingStrokes = existingStrokes,
            onStrokeCommitted = onStrokeCommitted,
            onStrokeErased = onStrokeErased
        )
    }
}

/**
 * 双页对开的一屏：两页并排铺满可用宽度。从右往左阅读时较前的一页放在右侧，
 * 每页各自维护自己的手绘批注层，坐标不受镜像影响。
 */
@Composable
private fun PdfSpreadPage(
    firstPage: Int?,
    secondPage: Int?,
    isRightToLeft: Boolean,
    pageSource: BitmapPageSource?,
    aspectRatios: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, Float>,
    horizontalCrops: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, RasterHorizontalCrop>,
    horizontalCropEnabled: Boolean,
    renderMode: PageRenderMode,
    imageAdjustments: com.huangder.lumibooks.domain.model.ReaderImageAdjustments,
    annotationMode: Boolean,
    activeInkTool: PdfInkTool,
    activeInkColor: String,
    existingStrokes: List<PdfInkStroke>,
    onStrokeCommitted: (PdfInkStroke) -> Unit,
    onStrokeErased: (PdfInkStroke) -> Unit
) {
    val leftPage = if (isRightToLeft) secondPage else firstPage
    val rightPage = if (isRightToLeft) firstPage else secondPage
    Row(modifier = Modifier.fillMaxSize()) {
        PdfSpreadSlot(
            pageIndex = leftPage,
            pageSource = pageSource,
            aspectRatios = aspectRatios,
            horizontalCrops = horizontalCrops,
            horizontalCropEnabled = horizontalCropEnabled,
            renderMode = renderMode,
            imageAdjustments = imageAdjustments,
            annotationMode = annotationMode,
            activeInkTool = activeInkTool,
            activeInkColor = activeInkColor,
            existingStrokes = existingStrokes,
            onStrokeCommitted = onStrokeCommitted,
            onStrokeErased = onStrokeErased,
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
        PdfSpreadSlot(
            pageIndex = rightPage,
            pageSource = pageSource,
            aspectRatios = aspectRatios,
            horizontalCrops = horizontalCrops,
            horizontalCropEnabled = horizontalCropEnabled,
            renderMode = renderMode,
            imageAdjustments = imageAdjustments,
            annotationMode = annotationMode,
            activeInkTool = activeInkTool,
            activeInkColor = activeInkColor,
            existingStrokes = existingStrokes,
            onStrokeCommitted = onStrokeCommitted,
            onStrokeErased = onStrokeErased,
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
    }
}

@Composable
private fun PdfSpreadSlot(
    pageIndex: Int?,
    pageSource: BitmapPageSource?,
    aspectRatios: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, Float>,
    horizontalCrops: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, RasterHorizontalCrop>,
    horizontalCropEnabled: Boolean,
    renderMode: PageRenderMode,
    imageAdjustments: com.huangder.lumibooks.domain.model.ReaderImageAdjustments,
    annotationMode: Boolean,
    activeInkTool: PdfInkTool,
    activeInkColor: String,
    existingStrokes: List<PdfInkStroke>,
    onStrokeCommitted: (PdfInkStroke) -> Unit,
    onStrokeErased: (PdfInkStroke) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (pageIndex == null) return@Box
        PdfPageItem(
            pageSource = pageSource,
            aspectRatios = aspectRatios,
            horizontalCrops = horizontalCrops,
            horizontalCropEnabled = horizontalCropEnabled,
            pageIndex = pageIndex,
            fitToViewport = true,
            displayWidthFactor = 0.5f,
            renderMode = renderMode,
            imageAdjustments = imageAdjustments,
            annotationEnabled = true,
            annotationInteractive = annotationMode,
            activeInkTool = activeInkTool,
            activeInkColor = activeInkColor,
            existingStrokes = existingStrokes,
            onStrokeCommitted = onStrokeCommitted,
            onStrokeErased = onStrokeErased
        )
    }
}

// ── 顶部栏（与 EPUB ReaderTopBar 一致，增加 PDF 专属页码显示）──
@Composable
private fun PdfTopBar(
    title: String,
    currentPage: Int,
    pageCount: Int,
    pageLabel: String = readerPhysicalPageLabel(currentPage, pageCount),
    isBookmarked: Boolean = false,
    pageMode: PdfPageMode,
    renderMode: PageRenderMode = PageRenderMode.NORMAL,
    isZoomLocked: Boolean = false,
    eInkModeEnabled: Boolean = false,
    glassContentScrimColor: Color,
    /** 漫画没有文字层，朗读入口不适用。 */
    showTtsAction: Boolean = true,
    isTtsActive: Boolean,
    onBack: () -> Unit,
    onPageModeToggle: () -> Unit,
    onRenderModeToggle: () -> Unit = {},
    onZoomLockToggle: () -> Unit = {},
    onTtsToggle: () -> Unit,
    onBookmarkToggle: () -> Unit = {}
) {
    val eInkMode = eInkModeEnabled || LocalEInkMode.current
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !eInkMode
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // The right rail contains four 36 dp controls (plus spacing). Keep
            // enough measured height for the full rail so the last button is
            // not constrained into a flattened sliver by the top bar.
            .height(240.dp)
            .then(
                if (isLiquidGlass) {
                    Modifier
                } else {
                    Modifier.background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to AppColors.WindowBg,
                                0.3f to AppColors.WindowBg,
                                0.6f to AppColors.WindowBg.copy(alpha = 0.85f),
                                1.0f to AppColors.WindowBg.copy(alpha = 0f)
                            )
                        )
                    )
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(start = 28.dp, top = 42.dp, end = 28.dp, bottom = 0.dp),
            verticalAlignment = Alignment.Top
        ) {
            // 左侧：返回按钮 + 页码（内部垂直居中，整体与右侧第一个按钮对齐）
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassSurface(
                    controlEdge = true,
                    shape = CircleShape,
                    fallbackColor = AppColors.BgGray.copy(alpha = 0.8f),
                    contentScrimColor = glassContentScrimColor,
                    modifier = Modifier
                        .size(36.dp),
                    onClick = onBack,
                    contentAlignment = Alignment.Center
                ) {
                    ControlIcon(AppIcons.ArrowLeft, stringResource(R.string.pdf_back), tint = AppColors.TextPrimary, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                // 页码徽章：与返回键等高的胶囊，左侧控件保持同一视觉高度
                LiquidGlassSurface(
                    controlEdge = true,
                    shape = AppRoundedCornerShape(18.dp),
                    fallbackColor = Color.Black.copy(alpha = 0.35f),
                    contentScrimColor = glassContentScrimColor,
                    modifier = Modifier
                        .height(36.dp)
                ) {
                    Text(
                        text = pageLabel,
                        fontSize = AppType.Caption,
                        color = if (isLiquidGlass) AppColors.TextPrimary else Color.White,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
                // 渲染清晰度档位：正常 → 高清 → 原图 → 正常。
                if (!eInkMode) {
                    Spacer(Modifier.width(6.dp))
                    val renderModeLabel = stringResource(
                        when (renderMode) {
                            PageRenderMode.NORMAL -> R.string.page_render_mode_normal
                            PageRenderMode.HIGH -> R.string.page_render_mode_high
                            PageRenderMode.NATIVE -> R.string.page_render_mode_native
                        }
                    )
                    LiquidGlassSurface(
                        controlEdge = true,
                        shape = AppRoundedCornerShape(18.dp),
                        fallbackColor = if (renderMode == PageRenderMode.NORMAL) {
                            AppColors.BgGray.copy(alpha = 0.8f)
                        } else {
                            AppColors.Accent.copy(alpha = 0.18f)
                        },
                        contentScrimColor = glassContentScrimColor,
                        modifier = Modifier.height(36.dp),
                        onClick = onRenderModeToggle
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ControlIcon(
                                imageVector = AppIcons.Image,
                                contentDescription = stringResource(
                                    R.string.page_render_mode_desc,
                                    renderModeLabel
                                ),
                                tint = if (renderMode == PageRenderMode.NORMAL) {
                                    AppColors.TextSecondary
                                } else {
                                    AppColors.Accent
                                },
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = renderModeLabel,
                                fontSize = AppType.Caption,
                                fontWeight = FontWeight.Medium,
                                color = if (isLiquidGlass) AppColors.TextPrimary else AppColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // 中间：书名
            ReaderTitleCapsule(
                title = title,
                contentColor = if (isLiquidGlass) Color.White else AppColors.TextSecondary.copy(alpha = 0.7f),
                fallbackColor = if (isLiquidGlass) Color(0xFF303033) else AppColors.BgGray.copy(alpha = 0.8f),
                glassContentScrimColor = if (isLiquidGlass) Color.Black.copy(alpha = 0.8f)
                    else glassContentScrimColor,
                isLiquidGlass = isLiquidGlass,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart,
                textAlign = TextAlign.Start
            )

            // 右侧按钮：竖向排列
            Column(
                modifier = Modifier.width(36.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Top),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LiquidGlassSurface(
                    controlEdge = true,
                    shape = CircleShape,
                    fallbackColor = AppColors.BgGray.copy(alpha = 0.8f),
                    contentScrimColor = glassContentScrimColor,
                    modifier = Modifier.size(36.dp),
                    onClick = onPageModeToggle,
                    contentAlignment = Alignment.Center
                ) {
                    val nextPageMode = pageMode.next()
                    ControlIcon(
                        when (pageMode) {
                            PdfPageMode.HORIZONTAL_PAGING -> AppIcons.Cards
                            PdfPageMode.VERTICAL_PAGING -> AppIcons.Rows
                            PdfPageMode.VERTICAL_SCROLL -> AppIcons.Rows
                        },
                        contentDescription = stringResource(
                            when (nextPageMode) {
                                PdfPageMode.HORIZONTAL_PAGING -> R.string.pdf_switch_to_horizontal
                                PdfPageMode.VERTICAL_PAGING -> R.string.pdf_switch_to_vertical_paging
                                PdfPageMode.VERTICAL_SCROLL -> R.string.pdf_switch_to_vertical
                            }
                        ),
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                LiquidGlassSurface(
                    controlEdge = true,
                    shape = CircleShape,
                    fallbackColor = if (isZoomLocked) {
                        AppColors.Accent.copy(alpha = 0.18f)
                    } else {
                        AppColors.BgGray.copy(alpha = 0.8f)
                    },
                    contentScrimColor = glassContentScrimColor,
                    modifier = Modifier.size(36.dp),
                    onClick = onZoomLockToggle,
                    contentAlignment = Alignment.Center
                ) {
                    ControlIcon(
                        imageVector = if (isZoomLocked) AppIcons.Lock else AppIcons.LockOpen,
                        contentDescription = stringResource(
                            if (isZoomLocked) R.string.pdf_zoom_unlock else R.string.pdf_zoom_lock
                        ),
                        tint = if (isZoomLocked) AppColors.Accent else AppColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (showTtsAction) {
                    LiquidGlassSurface(
                        controlEdge = true,
                        shape = CircleShape,
                        fallbackColor = AppColors.BgGray.copy(alpha = 0.8f),
                        contentScrimColor = glassContentScrimColor,
                        modifier = Modifier.size(36.dp),
                        onClick = onTtsToggle,
                        contentAlignment = Alignment.Center
                    ) {
                        ControlIcon(
                            AppIcons.Headphones,
                            contentDescription = stringResource(R.string.tts_listen),
                            tint = if (isTtsActive) AppColors.Accent else AppColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                LiquidGlassSurface(
                    controlEdge = true,
                    shape = CircleShape,
                    fallbackColor = AppColors.BgGray.copy(alpha = 0.8f),
                    contentScrimColor = glassContentScrimColor,
                    modifier = Modifier
                        .size(36.dp),
                    onClick = onBookmarkToggle,
                    contentAlignment = Alignment.Center
                ) {
                    ControlIcon(
                        AppIcons.Bookmark.resolve(isBookmarked),
                        contentDescription = stringResource(R.string.pdf_bookmark),
                        tint = if (isBookmarked) AppColors.Accent else AppColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

// ── 底部胶囊菜单 ──
@Composable
private fun PdfBottomMenu(
    onImageAdjustmentsClick: () -> Unit,
    chapterTitle: String,
    chapterProgress: Float,
    pageSource: BitmapPageSource?,
    catalogPages: IntRange?,
    conversionState: PdfConversionState,
    glassContentScrimColor: Color,
    isComic: Boolean = false,
    onSwitchBackToEpub: (() -> Unit)? = null,
    readingDirection: CbzReadingDirection = CbzReadingDirection.LEFT_TO_RIGHT,
    twoPageSpreadEnabled: Boolean = false,
    /** 双页对开只在横向翻页下有意义，其他页模式隐藏该开关。 */
    showTwoPageSpreadToggle: Boolean = true,
    onConversionClick: () -> Unit,
    onDirectionToggle: () -> Unit = {},
    onTwoPageSpreadToggle: () -> Unit = {},
    onCatalogClick: () -> Unit,
    onCatalogProgressDragStart: (() -> Unit)? = null,
    onCatalogProgressPageChange: ((Int) -> Unit)? = null,
    onCatalogProgressDragEnd: ((Int) -> Unit)? = null,
    onAnnotationClick: () -> Unit,
    onNotesClick: (() -> Unit)? = null,
    onBookmarksClick: () -> Unit,
    onCatalogBoundsChanged: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    customLayout: ReaderBarLayout? = null,
    controlBinding: ReaderControlBinding? = null,
    modifier: Modifier = Modifier
) {
    if (customLayout != null && controlBinding != null) {
        Column(modifier.fillMaxWidth()) {
            if (onSwitchBackToEpub != null || (!isComic && conversionState is PdfConversionState.Running)) {
                Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onSwitchBackToEpub != null) {
                        androidx.compose.material3.TextButton(onClick = onSwitchBackToEpub) {
                            Text(stringResource(R.string.epub_comic_switch_back))
                        }
                    }
                    if (!isComic && conversionState is PdfConversionState.Running) {
                        PdfConversionCapsule(
                            conversionState = conversionState,
                            glassContentScrimColor = glassContentScrimColor,
                            onClick = onConversionClick
                        )
                    }
                }
            }
            ReaderCustomBottomBar(
                layout = customLayout,
                binding = controlBinding,
                style = ReaderControlStyle(AppColors.BgGray, AppColors.TextPrimary, glassContentScrimColor, false),
                visible = true,
                catalogFull = {
                    PdfCatalogCapsule(
                        title = chapterTitle,
                        progress = chapterProgress,
                        pageSource = pageSource,
                        pages = catalogPages,
                        glassContentScrimColor = glassContentScrimColor,
                        onClick = onCatalogClick,
                        onProgressDragStart = onCatalogProgressDragStart,
                        onProgressPageChange = onCatalogProgressPageChange,
                        onProgressDragEnd = onCatalogProgressDragEnd
                    )
                },
                infoFull = {},
                onBoundsChanged = onCatalogBoundsChanged
            )
        }
        return
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (onSwitchBackToEpub != null) {
            androidx.compose.material3.TextButton(onClick = onSwitchBackToEpub) {
                Text(stringResource(R.string.epub_comic_switch_back))
            }
        }
        if (isComic) {
            // 漫画没有可重排文本，这里换成阅读方向与双页对开两个开关。
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PdfActionCapsule(
                    icon = AppIcons.ArrowsLeftRight,
                    label = stringResource(
                        if (readingDirection.isRightToLeft) R.string.cbz_direction_rtl
                        else R.string.cbz_direction_ltr
                    ),
                    modifier = Modifier.weight(1f),
                    onClick = onDirectionToggle
                )
                if (showTwoPageSpreadToggle) {
                    PdfActionCapsule(
                        icon = AppIcons.Cards,
                        label = stringResource(R.string.cbz_two_page_spread),
                        active = twoPageSpreadEnabled,
                        modifier = Modifier.weight(1f),
                        onClick = onTwoPageSpreadToggle
                    )
                }
            }
        } else if (conversionState is PdfConversionState.Running) {
            PdfConversionCapsule(
                conversionState = conversionState,
                glassContentScrimColor = glassContentScrimColor,
                onClick = onConversionClick
            )
        }
        // 目录胶囊
        Box(Modifier.onGloballyPositioned { onCatalogBoundsChanged?.invoke(it.boundsInWindow(clipBounds = false)) }) {
            PdfCatalogCapsule(
                title = chapterTitle,
                progress = chapterProgress,
                pageSource = pageSource,
                pages = catalogPages,
                glassContentScrimColor = glassContentScrimColor,
                onClick = onCatalogClick,
                onProgressDragStart = onCatalogProgressDragStart,
                onProgressPageChange = onCatalogProgressPageChange,
                onProgressDragEnd = onCatalogProgressDragEnd
            )
        }
        RasterReaderActionRow(
            isComic = isComic,
            onAnnotationClick = onAnnotationClick,
            onNotesClick = onNotesClick,
            onBookmarksClick = onBookmarksClick,
            onImageAdjustmentsClick = onImageAdjustmentsClick,
            onConversionClick = onConversionClick,
            glassContentScrimColor = glassContentScrimColor
        )
    }
}

@Composable
private fun PdfConversionCapsule(
    conversionState: PdfConversionState,
    glassContentScrimColor: Color,
    onClick: () -> Unit
) {
    val running = conversionState as? PdfConversionState.Running
    LiquidGlassSurface(
        controlEdge = true,
        shape = AppRoundedCornerShape(24.dp),
        fallbackColor = AppColors.BgGray,
        contentScrimColor = glassContentScrimColor,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (running != null) {
                CircularProgressIndicator(
                    progress = { running.progress / 100f },
                    modifier = Modifier.size(18.dp),
                    color = AppColors.Accent,
                    strokeWidth = 2.dp
                )
            } else {
                ControlIcon(
                    AppIcons.Books,
                    contentDescription = null,
                    tint = AppColors.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (running == null) {
                    stringResource(R.string.pdf_convert_action)
                } else {
                    stringResource(R.string.pdf_convert_running, running.progress)
                },
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary
            )
            if (running != null && running.totalPages > 0) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${running.currentPage} / ${running.totalPages}",
                    fontSize = AppType.Caption,
                    color = AppColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun PdfConversionBottomSheet(
    sheet: PdfConversionSheet,
    conversionState: PdfConversionState,
    onDismiss: () -> Unit,
    onSheetChange: (PdfConversionSheet) -> Unit,
    mineruMode: MineruMode,
    onStartLocal: (Boolean) -> Unit,
    onStartMineru: (Boolean, MineruMode) -> Unit,
    onOpenMineruSettings: (Boolean) -> Unit,
    onOpenMineruWebsite: () -> Unit,
    onPickManualResult: (Boolean) -> Unit,
    onOpenExisting: (String) -> Unit,
    onCancelConversion: () -> Unit,
    onStayPdf: () -> Unit,
    onOpenConverted: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val eInkMode = LocalEInkMode.current
    val offset = remember { Animatable(1f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        offset.snapTo(1f)
        if (eInkMode) offset.snapTo(0f) else offset.animateBottomSheetIn()
    }

    fun closeThen(action: () -> Unit = {}) {
        if (isClosing) return
        isClosing = true
        scope.launch {
            if (eInkMode) offset.snapTo(1f) else offset.animateBottomSheetOut()
            onDismiss()
            action()
        }
    }

    fun dismissForCurrentState() {
        when (sheet) {
            PdfConversionSheet.Cancel -> onSheetChange(PdfConversionSheet.Progress)
            is PdfConversionSheet.Completed -> closeThen(onStayPdf)
            else -> closeThen()
        }
    }

    val predictiveBackProgress = ConfigurableBottomSheetBackHandler { dismissForCurrentState() }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    AppColors.Scrim.copy(
                        alpha = 0.28f * (1f - offset.value)
                    )
                )
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { dismissForCurrentState() }
        )
        LiquidGlassColumnSheetContainer(
            modifier = adaptiveSheetFrame(maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.85f)
                .materialBottomSheetMotion(offset.value, predictiveBackProgress),
            contentModifier = Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            fallbackColor = AppColors.CardBg,
            shape = AppRoundedCornerShape(topStart = AppPresentation.SheetCorner, topEnd = AppPresentation.SheetCorner),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(AppRoundedCornerShape(2.dp))
                    .background(AppColors.TextSecondary.copy(alpha = 0.25f))
            )
            Spacer(Modifier.height(4.dp))
            AnimatedContent(
                targetState = sheet,
                transitionSpec = {
                    if (eInkMode) {
                        EnterTransition.None.togetherWith(ExitTransition.None)
                            .using(SizeTransform(clip = true))
                    } else {
                        (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 5 })
                            .togetherWith(
                                fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it / 5 }
                            )
                            .using(SizeTransform(clip = true))
                    }
                },
                label = "pdfConversionSheetContent"
            ) { currentSheet ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (currentSheet) {
                        is PdfConversionSheet.Confirm -> {
                            PdfSheetText(
                                title = stringResource(R.string.pdf_convert_choose_method_title),
                                message = stringResource(R.string.pdf_convert_choose_method_body)
                            )
                            PdfConversionMethodButton(
                                icon = AppIcons.DeviceMobile,
                                title = stringResource(R.string.pdf_convert_local_title),
                                description = stringResource(R.string.pdf_convert_sheet_body),
                                onClick = {
                                    onStartLocal(currentSheet.replaceExisting)
                                    onSheetChange(PdfConversionSheet.Progress)
                                }
                            )
                            PdfConversionMethodButton(
                                icon = AppIcons.CloudArrowUp,
                                title = stringResource(R.string.pdf_convert_mineru_title),
                                description = if (mineruMode == MineruMode.DISABLED) {
                                    stringResource(R.string.pdf_convert_mineru_not_configured_short)
                                } else {
                                    stringResource(
                                        R.string.pdf_convert_mineru_mode_description,
                                        if (mineruMode == MineruMode.AGENT) {
                                            stringResource(R.string.mineru_mode_agent_short)
                                        } else {
                                            stringResource(R.string.mineru_mode_precise_short)
                                        }
                                    )
                                },
                                cloud = true,
                                onClick = {
                                    if (mineruMode == MineruMode.DISABLED) {
                                        onSheetChange(
                                            PdfConversionSheet.MineruNotConfigured(
                                                currentSheet.replaceExisting
                                            )
                                        )
                                    } else {
                                        onStartMineru(currentSheet.replaceExisting, mineruMode)
                                        onSheetChange(PdfConversionSheet.Progress)
                                    }
                                }
                            )
                            PdfConversionMethodButton(
                                icon = AppIcons.File,
                                title = stringResource(R.string.pdf_convert_mineru_manual_title),
                                description = stringResource(R.string.pdf_convert_mineru_manual_description),
                                cloud = true,
                                onClick = {
                                    onSheetChange(
                                        PdfConversionSheet.MineruManual(currentSheet.replaceExisting)
                                    )
                                }
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.cancel),
                                onClick = { closeThen() }
                            )
                        }
                        is PdfConversionSheet.MineruNotConfigured -> {
                            PdfSheetText(
                                title = stringResource(R.string.pdf_convert_mineru_not_configured_title),
                                message = stringResource(R.string.pdf_convert_mineru_not_configured_body)
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.pdf_convert_go_to_mineru_settings),
                                primary = true,
                                onClick = {
                                    closeThen { onOpenMineruSettings(currentSheet.replaceExisting) }
                                }
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.cancel),
                                onClick = { closeThen() }
                            )
                        }
                        is PdfConversionSheet.MineruManual -> {
                            PdfSheetText(
                                title = stringResource(R.string.pdf_convert_mineru_manual_sheet_title),
                                message = stringResource(R.string.pdf_convert_mineru_manual_sheet_body)
                            )
                            PdfConversionMethodButton(
                                icon = AppIcons.Globe,
                                title = stringResource(R.string.mineru_manual_open_website),
                                description = stringResource(R.string.pdf_convert_mineru_manual_website_hint),
                                cloud = true,
                                onClick = onOpenMineruWebsite
                            )
                            PdfConversionMethodButton(
                                icon = AppIcons.File,
                                title = stringResource(R.string.mineru_manual_import_result),
                                description = stringResource(R.string.pdf_convert_mineru_manual_import_hint),
                                onClick = { onPickManualResult(currentSheet.replaceExisting) }
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.back),
                                onClick = {
                                    onSheetChange(
                                        PdfConversionSheet.Confirm(currentSheet.replaceExisting)
                                    )
                                }
                            )
                        }
                        is PdfConversionSheet.Existing -> {
                            PdfSheetText(
                                title = stringResource(R.string.pdf_convert_existing_title),
                                message = stringResource(R.string.pdf_convert_existing_body)
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.pdf_convert_open_existing),
                                primary = true,
                                onClick = {
                                    closeThen { onOpenExisting(currentSheet.convertedBookId) }
                                }
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.pdf_convert_replace),
                                destructive = true,
                                onClick = { onSheetChange(PdfConversionSheet.Confirm(replaceExisting = true)) }
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.cancel),
                                onClick = { closeThen() }
                            )
                        }
                        PdfConversionSheet.Progress -> {
                            val running = conversionState as? PdfConversionState.Running
                            PdfConversionProgressContent(running)
                            PdfSheetButton(
                                label = stringResource(R.string.pdf_convert_cancel_action),
                                onClick = { onSheetChange(PdfConversionSheet.Cancel) }
                            )
                        }
                        is PdfConversionSheet.Completed -> {
                            PdfSheetText(
                                title = stringResource(R.string.pdf_convert_complete_title),
                                message = if (currentSheet.manualImport) {
                                    stringResource(R.string.pdf_convert_mineru_manual_complete_body)
                                } else {
                                    stringResource(
                                        R.string.pdf_convert_complete_body,
                                        currentSheet.textPages,
                                        currentSheet.totalPages
                                    )
                                }
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.pdf_convert_open_result),
                                primary = true,
                                onClick = {
                                    closeThen {
                                        onOpenConverted(currentSheet.convertedBookId)
                                    }
                                }
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.pdf_convert_stay_pdf),
                                onClick = { closeThen(onStayPdf) }
                            )
                        }
                        PdfConversionSheet.Cancel -> {
                            PdfSheetText(
                                title = stringResource(R.string.pdf_convert_cancel_title),
                                message = stringResource(R.string.pdf_convert_cancel_body)
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.pdf_convert_cancel_action),
                                destructive = true,
                                onClick = { closeThen(onCancelConversion) }
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.pdf_convert_keep_running),
                                primary = true,
                                onClick = { onSheetChange(PdfConversionSheet.Progress) }
                            )
                        }
                        is PdfConversionSheet.Failure -> {
                            PdfSheetText(
                                title = stringResource(R.string.pdf_convert_failed_title),
                                message = stringResource(
                                    pdfConversionErrorResource(currentSheet.errorCode)
                                )
                            )
                            PdfSheetButton(
                                label = stringResource(R.string.close),
                                primary = true,
                                onClick = { closeThen() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfConversionMethodButton(
    icon: ImageVector,
    title: String,
    description: String,
    cloud: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppRoundedCornerShape(8.dp))
            .background(AppColors.BgGray)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            tint = if (cloud) AppColors.Accent else AppColors.TextPrimary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = AppType.Subhead,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                fontSize = AppType.Caption,
                lineHeight = 18.sp,
                color = AppColors.TextSecondary
            )
        }
    }
}

@Composable
private fun PdfSheetText(title: String, message: String) {
    Text(
        text = title,
        fontSize = AppType.Section,
        fontWeight = FontWeight.Bold,
        fontFamily = resolveAppFontFamily(KaiTi),
        color = AppColors.TextPrimary
    )
    Text(
        text = message,
        fontSize = AppType.BodySmall,
        lineHeight = 22.sp,
        color = AppColors.TextSecondary
    )
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.PdfConversionProgressContent(
    running: PdfConversionState.Running?
) {
    val progress = running?.progress?.coerceIn(0, 100) ?: 0
    Text(
        text = stringResource(
            if (running?.manualImport == true) {
                R.string.pdf_convert_mineru_manual_progress_title
            } else {
                R.string.pdf_convert_progress_title
            }
        ),
        fontSize = AppType.Section,
        fontWeight = FontWeight.Bold,
        fontFamily = resolveAppFontFamily(KaiTi),
        color = AppColors.TextPrimary
    )
    Box(
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .size(76.dp),
        contentAlignment = Alignment.Center
    ) {
        if (running == null || running.totalPages <= 0) {
            CircularProgressIndicator(
                modifier = Modifier.fillMaxSize(),
                color = AppColors.Accent,
                strokeWidth = 5.dp
            )
        } else {
            CircularProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxSize(),
                color = AppColors.Accent,
                trackColor = AppColors.BgGray,
                strokeWidth = 5.dp
            )
            Text(
                text = "$progress%",
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary
            )
        }
    }
    Text(
        text = if (running != null && running.totalPages > 0) {
            stringResource(
                R.string.pdf_convert_progress_pages,
                running.currentPage,
                running.totalPages
            )
        } else {
            stringResource(R.string.pdf_convert_preparing)
        },
        modifier = Modifier.align(Alignment.CenterHorizontally),
        fontSize = AppType.Footnote,
        color = AppColors.TextSecondary
    )
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun PdfSheetButton(
    label: String,
    primary: Boolean = false,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val background = when {
        destructive -> AppColors.Destructive
        primary -> AppColors.Accent
        else -> AppColors.BgGray
    }
    val contentColor = if (primary) AppColors.OnAccent else if (destructive) Color.White else AppColors.TextPrimary
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(AppRoundedCornerShape(24.dp))
            .background(background)
            .cardPressEffect()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor
        )
    }
}

private fun pdfConversionErrorResource(errorCode: String): Int {
    return when (errorCode) {
        PdfConversionContract.ERROR_NO_TEXT -> R.string.pdf_convert_error_no_text
        PdfConversionContract.ERROR_ENCRYPTED -> R.string.pdf_convert_error_encrypted
        PdfConversionContract.ERROR_FILE_MISSING -> R.string.pdf_convert_error_file_missing
        PdfConversionContract.ERROR_STORAGE -> R.string.pdf_convert_error_storage
        PdfConversionContract.ERROR_MINERU_NOT_CONFIGURED -> R.string.pdf_convert_error_mineru_not_configured
        PdfConversionContract.ERROR_MINERU_FILE_LIMIT -> R.string.pdf_convert_error_mineru_file_limit
        PdfConversionContract.ERROR_MINERU_PAGE_LIMIT -> R.string.pdf_convert_error_mineru_page_limit
        PdfConversionContract.ERROR_MINERU_AUTH -> R.string.pdf_convert_error_mineru_auth
        PdfConversionContract.ERROR_MINERU_RATE_LIMIT -> R.string.pdf_convert_error_mineru_rate_limit
        PdfConversionContract.ERROR_MINERU_NETWORK -> R.string.pdf_convert_error_mineru_network
        PdfConversionContract.ERROR_MINERU_UPLOAD -> R.string.pdf_convert_error_mineru_upload
        PdfConversionContract.ERROR_MINERU_SERVICE -> R.string.pdf_convert_error_mineru_service
        PdfConversionContract.ERROR_MINERU_RESULT -> R.string.pdf_convert_error_mineru_result
        PdfConversionContract.ERROR_MINERU_MANUAL_FORMAT -> R.string.pdf_convert_error_mineru_manual_format
        PdfConversionContract.ERROR_MINERU_MANUAL_TOO_LARGE -> R.string.pdf_convert_error_mineru_manual_too_large
        PdfConversionContract.ERROR_MINERU_MANUAL_IMPORT -> R.string.pdf_convert_error_mineru_manual_import
        else -> R.string.pdf_convert_error_unknown
    }
}

@Composable
private fun PdfCatalogCapsule(
    title: String,
    progress: Float,
    pageSource: BitmapPageSource?,
    pages: IntRange?,
    glassContentScrimColor: Color,
    onClick: () -> Unit,
    onProgressDragStart: (() -> Unit)? = null,
    onProgressPageChange: ((Int) -> Unit)? = null,
    onProgressDragEnd: ((Int) -> Unit)? = null
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    var dragProgress by remember { mutableFloatStateOf(progress) }
    var isDragging by remember { mutableStateOf(false) }
    var dragPages by remember { mutableStateOf<IntRange?>(null) }
    var previewBitmap by remember(pageSource) { mutableStateOf<Bitmap?>(null) }
    val dragSession = remember { CatalogProgressDragSession() }
    val scrubTracker = remember { CatalogProgressScrubTracker() }
    val latestOnClick = rememberUpdatedState(onClick)
    val latestOnDragStart = rememberUpdatedState(onProgressDragStart)
    val latestOnPageChange = rememberUpdatedState(onProgressPageChange)
    val latestOnDragEnd = rememberUpdatedState(onProgressDragEnd)
    val latestExternalProgress = rememberUpdatedState(progress)
    val latestPages = rememberUpdatedState(pages)

    LaunchedEffect(progress) {
        if (!isDragging) dragProgress = progress
    }

    val displayProgress = if (isDragging) dragProgress else progress
    val previewPage = dragPages?.let {
        it.first + pdfPageIndexForProgress(displayProgress, it.last - it.first + 1)
    }
    val previewWidth = (LocalConfiguration.current.screenWidthDp - 120)
        .coerceIn(224, 248)
        .dp
    // Use the actual page ratio when available; the portrait ratio is only a loading fallback.
    val previewAspectRatio = previewBitmap?.let { bitmap ->
        bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
    } ?: (1f / 1.414f)
    val previewHeight = previewWidth / previewAspectRatio.coerceAtLeast(0.1f)

    // Render a reasonably dense bitmap once, then let Compose scale it into the large card.
    LaunchedEffect(pageSource, previewPage, isDragging) {
        if (previewPage == null || !isDragging) {
            previewBitmap = null
            return@LaunchedEffect
        }
        previewBitmap = pageSource?.renderThumbnail(previewPage, CATALOG_PREVIEW_WIDTH_PX)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        if (isDragging && previewPage != null) {
            LiquidGlassSurface(
                shape = AppRoundedCornerShape(16.dp),
                fallbackColor = AppColors.CardBg,
                contentScrimColor = glassContentScrimColor.copy(alpha = if (isLiquidGlass) 0.28f else 0.12f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    // Keep the preview prominent enough to identify a page while leaving
                    // the progress capsule visible below it.
                    .offset(y = -(previewHeight + 12.dp))
                    // The catalog capsule is only 48dp tall and passes that max constraint
                    // to its children; required* keeps this preview from being flattened.
                    .requiredWidth(previewWidth)
                    .requiredHeight(previewHeight)
                    .shadow(16.dp, AppRoundedCornerShape(20.dp)),
                onClick = null,
                interactive = false,
                contentAlignment = Alignment.Center
            ) {
                val bitmap = previewBitmap
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.pdf_page_desc, previewPage + 1),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(2.dp)
                            .clip(AppRoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(30.dp),
                        strokeWidth = 2.dp,
                        color = if (isLiquidGlass) AppColors.TextPrimary else AppColors.Accent
                    )
                }
                Text(
                    text = stringResource(R.string.pdf_page_desc, previewPage + 1),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .background(
                            if (isLiquidGlass) AppColors.WindowBg.copy(alpha = 0.65f)
                            else AppColors.CardBg.copy(alpha = 0.90f),
                            AppRoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary
                )
            }
        }
        LiquidGlassSurface(
            controlEdge = true,
            shape = AppRoundedCornerShape(24.dp),
            fallbackColor = AppColors.BgGray,
            contentScrimColor = glassContentScrimColor,
            modifier = Modifier.fillMaxSize(),
            onClick = null,
            interactive = false,
            contentAlignment = Alignment.TopStart
        ) {
            if (isLiquidGlass) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 5.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(AppColors.TextPrimary.copy(alpha = 0.10f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((displayProgress / 100f).coerceIn(0f, 1f))
                            .clip(CircleShape)
                            .background(AppColors.Accent.copy(alpha = 0.82f))
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth((displayProgress / 100f).coerceIn(0f, 1f))
                        .clip(AppRoundedCornerShape(24.dp))
                        .background(AppColors.Accent.copy(alpha = 0.8f))
                )
            }
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val foreground = if (isLiquidGlass || displayProgress <= 5f) AppColors.TextPrimary else Color.White
                ControlIcon(AppIcons.Bookmark.filled, null, tint = foreground, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.pdf_toc), fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = foreground)
                Spacer(Modifier.weight(1f))
                Text(
                    formatReadingProgressPercent(displayProgress),
                    fontSize = AppType.Footnote,
                    fontWeight = FontWeight.Bold,
                    color = if (!isLiquidGlass && displayProgress > 70f) Color.White.copy(alpha = 0.9f)
                    else AppColors.TextSecondary
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onProgressDragEnd != null && pages?.isEmpty() == false) {
                    if (latestOnDragEnd.value == null || latestPages.value?.isEmpty() != false) {
                        detectTapGestures(onTap = { latestOnClick.value() })
                        return@pointerInput
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val targetPages = latestPages.value ?: return@awaitEachGesture
                        val targetPageCount = targetPages.last - targetPages.first + 1
                        var cumulativeDrag = 0f
                        var dragging = false
                        var committed = false
                        // 拖动中"拖到哪就跳到哪"：一次拖动会跨过很多页，
                        // 只把目标页真正变化的那些帧转成跳转请求。
                        fun applyDrag(deltaPx: Float) {
                            val dragDp = with(density) { deltaPx.toDp().value }
                            val nextProgress = dragSession.dragBy(dragDp * 0.25f)
                            dragProgress = nextProgress
                            scrubTracker
                                .nextSeek(nextProgress, targetPageCount)
                                ?.let { page -> latestOnPageChange.value?.invoke(targetPages.first + page) }
                        }
                        fun finishDrag() {
                            dragSession.finish { percent ->
                                val page = pdfPageIndexForProgress(percent, targetPageCount)
                                latestOnDragEnd.value?.invoke(targetPages.first + page)
                            }
                        }
                        try {
                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val dx = change.positionChange().x
                                if (!dragging) {
                                    cumulativeDrag += dx
                                    if (kotlin.math.abs(cumulativeDrag) >= viewConfiguration.touchSlop) {
                                        dragging = true
                                        isDragging = true
                                        dragPages = targetPages
                                        dragSession.begin(latestExternalProgress.value)
                                        scrubTracker.reset()
                                        latestOnDragStart.value?.invoke()
                                        applyDrag(cumulativeDrag)
                                        change.consume()
                                    }
                                } else {
                                    change.consume()
                                    applyDrag(dx)
                                }

                                if (change.changedToUpIgnoreConsumed()) {
                                    if (!dragging) {
                                        latestOnClick.value()
                                    } else {
                                        committed = true
                                        finishDrag()
                                    }
                                    break
                                }
                                if (!change.pressed) break
                            }
                        } finally {
                            if (dragging && !committed) {
                                // 手势被系统抢占打断时，阅读位置在拖动中已经跟着走了，
                                // 这里仍然按当前进度收尾，避免停留在"跳到一半"的状态。
                                finishDrag()
                            }
                            isDragging = false
                            dragPages = null
                        }
                    }
                }
        )
    }
}

@Composable
private fun PdfAnnotationToolCapsule(
    selectedTool: PdfInkTool,
    colorExpanded: Boolean,
    selectedColorSlot: Int,
    onToolSelected: (PdfInkTool) -> Unit,
    onColorSelected: (Int) -> Unit
) {
    val capsuleWidth by animateDpAsState(
        targetValue = if (colorExpanded) 246.dp else 174.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "pdfAnnotationCapsuleWidth"
    )
    LiquidGlassSurface(
        controlEdge = true,
        shape = AppRoundedCornerShape(24.dp),
        fallbackColor = AppColors.BgGray,
        contentScrimColor = AppColors.WindowBg.copy(alpha = 0.18f),
        modifier = Modifier
            .width(capsuleWidth)
            .height(48.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = colorExpanded,
            transitionSpec = {
                (fadeIn(tween(170)) + androidx.compose.animation.scaleIn(initialScale = 0.82f, animationSpec = spring(dampingRatio = 0.72f)))
                    .togetherWith(fadeOut(tween(100)) + androidx.compose.animation.scaleOut(spring(stiffness = 400f), targetScale = 0.82f))
                    .using(SizeTransform(clip = false))
            },
            contentAlignment = Alignment.Center,
            label = "pdfAnnotationColorTransition"
        ) { expanded ->
            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReaderHighlightPalette.forEachIndexed { index, (_, color) ->
                        Box(
                            modifier = Modifier
                                .size(if (index == selectedColorSlot) 25.dp else 21.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (index == selectedColorSlot) {
                                        Modifier.border(2.dp, AppColors.TextPrimary, CircleShape)
                                    } else Modifier
                                )
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() }
                                ) { onColorSelected(index) }
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .wrapContentWidth(),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    PdfAnnotationToolButton(
                        tool = PdfInkTool.PEN,
                        selected = selectedTool == PdfInkTool.PEN,
                        onClick = { onToolSelected(PdfInkTool.PEN) }
                    )
                    PdfAnnotationToolButton(
                        tool = PdfInkTool.HIGHLIGHTER,
                        selected = selectedTool == PdfInkTool.HIGHLIGHTER,
                        onClick = { onToolSelected(PdfInkTool.HIGHLIGHTER) }
                    )
                    PdfAnnotationToolButton(
                        tool = PdfInkTool.ERASER,
                        selected = selectedTool == PdfInkTool.ERASER,
                        onClick = { onToolSelected(PdfInkTool.ERASER) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfAnnotationToolButton(
    tool: PdfInkTool,
    selected: Boolean,
    onClick: () -> Unit
) {
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1.16f else 0.94f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 430f),
        label = "pdfAnnotationToolScale"
    )
    val icon = when (tool) {
        PdfInkTool.PEN -> AppIcons.PencilSimple
        PdfInkTool.HIGHLIGHTER -> AppIcons.PaintBrush
        PdfInkTool.ERASER -> AppIcons.Trash
    }
    val contentDescription = when (tool) {
        PdfInkTool.PEN -> stringResource(R.string.pdf_annotation_pen)
        PdfInkTool.HIGHLIGHTER -> stringResource(R.string.pdf_annotation_highlighter)
        PdfInkTool.ERASER -> stringResource(R.string.pdf_annotation_eraser)
    }
    Box(
        modifier = Modifier
            .width(50.dp)
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
            }
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) AppColors.Accent else AppColors.TextPrimary,
            modifier = Modifier.size(22.dp)
        )
    }
}

// ── PDF 页面渲染（阅读器会话内复用 renderer，并串行化页面访问）──

@Composable
private fun PdfPageItem(
    pageSource: BitmapPageSource?,
    /** 全文档共用的页面宽高比缓存，避免同一页重复测量、也避免首帧兜底高度跳变。 */
    aspectRatios: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, Float>,
    horizontalCrops: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, RasterHorizontalCrop>,
    horizontalCropEnabled: Boolean,
    pageIndex: Int,
    fitToViewport: Boolean,
    /** 这一页在屏幕上的显示宽度占屏幕宽度的比例；双页对开的半屏页传 0.5f。 */
    displayWidthFactor: Float = 1f,
    /** 当前手势缩放倍率；达到新的半倍档时后台补一张更高分辨率页。 */
    zoomScale: Float = 1f,
    /** 解码清晰度档位：正常只解到够显示用，高清 / 原图按原图解码。 */
    renderMode: PageRenderMode = PageRenderMode.NORMAL,
    /** Only the reading anchor may consume the single high-resolution render slot. */
    imageAdjustments: com.huangder.lumibooks.domain.model.ReaderImageAdjustments = com.huangder.lumibooks.domain.model.ReaderImageAdjustments(),
    requestSelectedQuality: Boolean = true,
    annotationEnabled: Boolean,
    annotationInteractive: Boolean,
    activeInkTool: PdfInkTool,
    activeInkColor: String,
    existingStrokes: List<PdfInkStroke>,
    onStrokeCommitted: (PdfInkStroke) -> Unit,
    onStrokeErased: (PdfInkStroke) -> Unit
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current.density
    val screenWidthPx = configuration.screenWidthDp * density
    val baseDisplayWidthPx = (screenWidthPx * displayWidthFactor)
        .toInt()
        .coerceAtLeast(PAGE_RENDER_MIN_WIDTH_PX)
    val crop = if (horizontalCropEnabled) horizontalCrops[pageIndex] ?: RasterHorizontalCrop.FULL
        else RasterHorizontalCrop.FULL
    // 缩放时按半倍档补高分辨率图，不在手势每一帧重新分配 Bitmap。
    val zoomRenderBucket = pdfZoomRenderBucket(zoomScale)
    val renderTargetWidthPx = (baseDisplayWidthPx * zoomRenderBucket / crop.width).toInt()
    val openingComplete = LocalReaderOpeningComplete.current
    var retryGeneration by remember(pageSource, pageIndex) { mutableStateOf(0) }
    var decodeFailed by remember(pageSource, pageIndex) { mutableStateOf(false) }
    var bitmap by remember(pageSource, pageIndex) { mutableStateOf(pageSource?.cachedReadablePage(pageIndex)) }
    var bitmapTargetWidthPx by remember(pageSource, pageIndex) { mutableStateOf(0) }
    var bitmapRenderMode by remember(pageSource, pageIndex) { mutableStateOf(PageRenderMode.NORMAL) }
    // 快速翻页的低清首帧。它只用于阅读区过渡，不参与最终画质和续读缓存。
    var previewBitmap by remember(pageSource, pageIndex) { mutableStateOf<Bitmap?>(null) }
    // 高分辨率档先铺一张“正常”档的解码结果：1× 显示下就是清晰的，
    // 不用让用户对着 240px 预览等原图解码。
    var baseBitmap by remember(pageSource, pageIndex) {
        mutableStateOf(pageSource?.cachedReadablePage(pageIndex))
    }
    var tileSource by remember(pageSource, pageIndex) { mutableStateOf<RasterTileSource?>(null) }
    var tileSourceResolved by remember(pageSource, pageIndex) { mutableStateOf(false) }
    var tileLoaded by remember(pageSource, pageIndex) { mutableStateOf(false) }
    var tileFailed by remember(pageSource, pageIndex) { mutableStateOf(false) }
    val visible = pageSource?.visiblePages?.collectAsState()?.value?.contains(pageIndex) == true
    // 载入中按页面真实宽高比占位：占位尺寸与最终图片完全一致，
    // 快速滚动时列表不会因为页面变高/变矮而反复回弹。
    val pageAspectRatio = aspectRatios[pageIndex] ?: pageSource?.cachedAspectRatio(pageIndex)
    // The page source owns decoded bitmaps (they are cached, never recycled by callers).
    LaunchedEffect(pageSource, pageIndex, retryGeneration) {
        if (aspectRatios[pageIndex] == null) {
            pageSource?.pageAspectRatio(pageIndex)?.let { ratio -> aspectRatios[pageIndex] = ratio }
        }
    }
    LaunchedEffect(pageSource, pageIndex, retryGeneration) {
        tileSourceResolved = false
        tileLoaded = false
        tileFailed = false
        tileSource = pageSource?.tiledPage(pageIndex)
        baseBitmap = pageSource?.cachedReadablePage(pageIndex)
        tileSourceResolved = true
    }
    // 预览和清晰图并行请求：快速移动时先给出旧版的低清首帧，停留后由
    // PDF NORMAL、CBZ 分块图或普通位图覆盖。迟到的预览不会覆盖已到达的清晰图。
    LaunchedEffect(pageSource, pageIndex, retryGeneration) {
        val source = pageSource ?: return@LaunchedEffect
        val preview = source.renderPreview(pageIndex, PREVIEW_RENDER_WIDTH_PX) ?: return@LaunchedEffect
        if (bitmap == null && baseBitmap == null && !tileLoaded) {
            previewBitmap = preview
        }
    }
    val activeTileSource = tileSource?.takeUnless { tileFailed }
    // Every composed page must obtain a readable NORMAL bitmap even if visibility reporting lags
    // behind a fast fling or a tiled source fails. Visible PDF pages can then refine to the selected
    // quality; CBZ tiles provide their own high-detail refinement above this bitmap.
    val useSelectedQuality = visible && activeTileSource == null && requestSelectedQuality && openingComplete
    val bitmapRequestMode = if (useSelectedQuality) renderMode else PageRenderMode.NORMAL
    val bitmapRequestWidthPx = if (visible && activeTileSource == null) renderTargetWidthPx
        else (baseDisplayWidthPx / crop.width).toInt()
    LaunchedEffect(
        pageSource,
        pageIndex,
        bitmapRequestWidthPx,
        bitmapRequestMode,
        useSelectedQuality,
        retryGeneration,
        tileSourceResolved,
        activeTileSource,
        tileLoaded,
        visible
    ) {
        val source = pageSource ?: return@LaunchedEffect
        if (!tileSourceResolved) return@LaunchedEffect
        decodeFailed = false
        if (activeTileSource != null) {
            val readableFallback = bitmap ?: baseBitmap
            if (readableFallback != null || tileLoaded || !visible) return@LaunchedEffect
            // SSIV usually produces the first clear CBZ frame faster than a full-page decode.
            // Keep a short timeout so a slow codec can never strand the page blank.
            delay(CBZ_BITMAP_FALLBACK_DELAY_MS)
        }
        // 缩小但未切档时复用已有位图。当前页切档后要重新请求，即使切向更低的档位。
        // 页面暂时离开阅读焦点时保留已完成的清晰图，避免翻页和滚动引发反复解码。
        if (bitmap != null && bitmapTargetWidthPx >= bitmapRequestWidthPx &&
            (bitmapRenderMode == bitmapRequestMode || !useSelectedQuality && bitmapRenderMode.ordinal > bitmapRequestMode.ordinal)
        ) {
            return@LaunchedEffect
        }
        // 解码可能因为快速滑动/缩放被取消，或在内存紧张时失败；只要这一页还显示在屏幕上
        // 就重试几次，否则会留下一块永远不消失的空白。
        // 高分辨率档的单页位图很大，失败重试只会反复分配，所以重试上限压到 2 次。
        val maxAttempts = if (bitmapRequestMode == PageRenderMode.NORMAL) {
            PAGE_RENDER_MAX_ATTEMPTS
        } else {
            PAGE_RENDER_HIGH_RES_MAX_ATTEMPTS
        }
        var attempt = 0
        while (attempt < maxAttempts) {
            val rendered = source.renderPage(pageIndex, bitmapRequestWidthPx, bitmapRequestMode)
            if (rendered != null) {
                bitmap = rendered
                bitmapTargetWidthPx = bitmapRequestWidthPx
                bitmapRenderMode = bitmapRequestMode
                return@LaunchedEffect
            }
            attempt++
            delay(PAGE_RENDER_RETRY_DELAY_MS * attempt)
        }
        decodeFailed = true
        android.util.Log.w(
            "RasterReader",
            "Page $pageIndex rendered no bitmap after $attempt attempt(s) in $bitmapRequestMode"
        )
    }

    val fullRatio = pageAspectRatio ?: activeTileSource?.dimensions?.ratio
        ?: (bitmap ?: baseBitmap)?.let { it.width.toFloat() / it.height }
    val stableRatio = fullRatio?.times(crop.width)
    val loadingBackground = if (LocalEInkMode.current) Color.White else AppColors.WindowBg
    val reportPagePrepared = LocalRasterPagePrepared.current
    val prepared = bitmap != null || baseBitmap != null || previewBitmap != null || tileLoaded || decodeFailed
    LaunchedEffect(pageSource, pageIndex, prepared, reportPagePrepared) {
        if (prepared) {
            // The ready image (or error/retry surface) must reach layout before
            // navigation uncovers it; precomposed neighboring pages are filtered.
            androidx.compose.runtime.withFrameNanos { }
            reportPagePrepared(pageIndex)
        }
    }
    Box(
        modifier = (if (fitToViewport) Modifier.fillMaxSize() else Modifier.fillMaxWidth().then(
            if (stableRatio != null) Modifier.aspectRatio(stableRatio) else Modifier.height(600.dp)
        )).background(loadingBackground),
        contentAlignment = Alignment.Center
    ) {
        val tiled = activeTileSource
        val renderedPage = rememberSharpenedBitmap(bitmap ?: baseBitmap ?: previewBitmap, imageAdjustments.sharpen)
        if (tiled != null) {
            CbzTiledPage(
                source = tiled,
                zoomScale = zoomScale,
                foreground = visible,
                fallback = renderedPage.takeUnless { tileLoaded },
                crop = crop,
                fitToViewport = fitToViewport,
                adjustments = imageAdjustments,
                modifier = Modifier.fillMaxSize(),
                onImageLoaded = {
                    tileLoaded = true
                    pageSource?.pageDrawn(pageIndex, true)
                },
                onError = { tileFailed = true }
            )
        } else if (renderedPage != null) {
            RasterCroppedBitmap(
                bitmap = renderedPage,
                crop = crop,
                fitToViewport = fitToViewport,
                modifier = Modifier.fillMaxSize(),
                onDrawn = {
                    pageSource?.pageDrawn(pageIndex, bitmap != null && bitmapTargetWidthPx >= renderTargetWidthPx)
                },
                colorFilter = ColorFilter.colorMatrix(ColorMatrix(imageAdjustments.colorMatrixValues()))
            )
            if (pageSource?.supportsPdfTiles == true && visible && fullRatio != null &&
                bitmap != null && renderedPage.width < renderTargetWidthPx
            ) {
                PdfTileLayer(pageSource, pageIndex, fullRatio, crop, fitToViewport,
                    renderedPage.width, bitmapRequestMode, imageAdjustments, Modifier.matchParentSize())
            }
        } else {
            Box(
                modifier = if (fitToViewport) {
                    Modifier.fillMaxSize()
                } else {
                    val ratio = stableRatio
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (ratio != null && ratio > 0f) Modifier.aspectRatio(ratio)
                            else Modifier.height(600.dp)
                        )
                },
                contentAlignment = Alignment.Center
            ) {
                if (decodeFailed) {
                    androidx.compose.material3.TextButton(onClick = { retryGeneration++ }) {
                        Text(stringResource(R.string.epub_comic_page_retry, pageIndex + 1))
                    }
                } else CircularProgressIndicator(
                    Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = AppColors.TextSecondary.copy(alpha = 0.4f)
                )
            }
        }
        if (annotationEnabled) {
            PdfPageInkCanvas(
                pageIndex = pageIndex,
                crop = crop,
                fullRatio = fullRatio ?: 1f,
                fitToViewport = fitToViewport,
                activeTool = activeInkTool,
                activeColor = activeInkColor,
                strokes = existingStrokes,
                interactive = annotationInteractive,
                onStrokeCommitted = onStrokeCommitted,
                onStrokeErased = onStrokeErased
            )
        }
        PdfPageTextLayer(pageIndex, visible, crop, fullRatio ?: 1f, fitToViewport, zoomScale)
    }
}

@Composable
internal fun BoxScope.PdfPageInkCanvas(
    pageIndex: Int,
    crop: RasterHorizontalCrop,
    fullRatio: Float,
    fitToViewport: Boolean,
    activeTool: PdfInkTool,
    activeColor: String,
    strokes: List<PdfInkStroke>,
    interactive: Boolean,
    onStrokeCommitted: (PdfInkStroke) -> Unit,
    onStrokeErased: (PdfInkStroke) -> Unit
) {
    val pageLayouts = LocalRasterInkPages.current
    val ownLayout = remember(pageIndex) { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(pageLayouts, pageIndex) {
        onDispose {
            if (pageLayouts?.get(pageIndex) === ownLayout[0]) pageLayouts?.remove(pageIndex)
        }
    }
    var canvasSize by remember(pageIndex) { mutableStateOf(IntSize.Zero) }
    var livePoints by remember(pageIndex) { mutableStateOf<List<PdfInkPoint>>(emptyList()) }
    val pageStrokes = remember(strokes, pageIndex) { strokes.filter { it.page == pageIndex } }
    val inkTransform = RasterInkTransform(crop, fullRatio, canvasSize.width.toFloat().coerceAtLeast(1f),
        canvasSize.height.toFloat().coerceAtLeast(1f), fitToViewport)

    fun normalize(position: Offset): PdfInkPoint {
        val width = canvasSize.width.coerceAtLeast(1)
        val height = canvasSize.height.coerceAtLeast(1)
        return inkTransform.toOriginal(PdfInkPoint(
            (position.x / width).coerceIn(0f, 1f),
            (position.y / height).coerceIn(0f, 1f)
        )).let { PdfInkPoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }
    }

    val gestureModifier = if (interactive) {
        Modifier.pointerInput(pageIndex, activeTool, activeColor, canvasSize, crop, fullRatio) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val points = ArrayList<PdfInkPoint>(32)
                    val pointsErased = mutableSetOf<Long>()
                    val pendingErasedStrokes = linkedMapOf<Long, PdfInkStroke>()
                    var cancelled = false
                    points += normalize(down.position)
                    livePoints = points.toList()

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.size > 1) {
                            cancelled = true
                            livePoints = emptyList()
                            // Leave this event unconsumed so the parent transform detector can
                            // take over as a normal two-finger zoom/pan gesture.
                        } else if (pressedChanges.isEmpty()) {
                            break
                        } else if (!cancelled) {
                            val change = pressedChanges.first()
                            val point = normalize(change.position)
                            points += point
                            livePoints = points.toList()
                            change.consume()
                            if (activeTool == PdfInkTool.ERASER) {
                                val erased = pageStrokes.filter { stroke ->
                                    val key = stroke.id.takeIf { it > 0L }
                                        ?: PdfInkStrokeLocatorV1.encode(stroke.copy(id = 0L)).hashCode().toLong()
                                    key !in pointsErased && strokeHitsPoint(stroke, point)
                                }
                                erased.forEach { stroke ->
                                    val key = stroke.id.takeIf { it > 0L }
                                        ?: PdfInkStrokeLocatorV1.encode(stroke.copy(id = 0L)).hashCode().toLong()
                                    pointsErased += key
                                    pendingErasedStrokes[key] = stroke
                                }
                            }
                        }
                    }

                    val completed = points.toList()
                    livePoints = emptyList()
                    if (!cancelled) {
                        if (activeTool == PdfInkTool.ERASER) {
                            pendingErasedStrokes.values.forEach(onStrokeErased)
                        } else if (completed.size >= 2) {
                            onStrokeCommitted(
                                PdfInkStroke(
                                    page = pageIndex,
                                    points = simplifyInkPoints(completed),
                                    tool = activeTool,
                                    color = activeColor,
                                    width = if (activeTool == PdfInkTool.HIGHLIGHTER) 0.018f else 0.006f
                                )
                            )
                        }
                    }
                }
            }
    } else {
        Modifier
    }
    Canvas(
        modifier = Modifier
            .matchParentSize()
            .onSizeChanged { canvasSize = it }
            .onGloballyPositioned {
                ownLayout[0] = it
                pageLayouts?.set(pageIndex, it)
            }
            .then(gestureModifier)
    ) {
        pageStrokes.forEach { stroke ->
            drawInkStroke(stroke.copy(points = stroke.points.map(inkTransform::toDisplay)))
        }
        if (livePoints.size >= 2 && activeTool != PdfInkTool.ERASER) {
            drawInkStroke(
                PdfInkStroke(
                    page = pageIndex,
                    points = livePoints.map(inkTransform::toDisplay),
                    tool = activeTool,
                    color = activeColor,
                    width = if (activeTool == PdfInkTool.HIGHLIGHTER) 0.018f else 0.006f
                )
            )
        }
    }
}

/**
 * Document-level ink surface for continuous vertical reading. A gesture is split into
 * page-local normalized segments as it crosses page boundaries, so each segment remains
 * aligned after relayout, zoom, or reopening the document.
 */
@Composable
internal fun BoxScope.PdfDocumentInkCanvas(
    pageCount: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    horizontalCrops: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, RasterHorizontalCrop>,
    horizontalCropEnabled: Boolean,
    activeTool: PdfInkTool,
    activeColor: String,
    strokes: List<PdfInkStroke>,
    onStrokeCommitted: (PdfInkStroke) -> Unit,
    onStrokeErased: (PdfInkStroke) -> Unit
) {
    val pageLayouts = LocalRasterInkPages.current
    var documentLayout by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var liveSegments by remember { mutableStateOf<Map<Int, List<PdfInkPoint>>>(emptyMap()) }

    fun pageCrop(page: Int): RasterHorizontalCrop =
        if (horizontalCropEnabled) horizontalCrops[page] ?: RasterHorizontalCrop.FULL
        else RasterHorizontalCrop.FULL

    fun displayX(page: Int, x: Float): Float {
        val crop = pageCrop(page)
        return (x - crop.left) / crop.width
    }

    fun originalX(page: Int, x: Float): Float {
        val crop = pageCrop(page)
        return (crop.left + x * crop.width).coerceIn(0f, 1f)
    }

    fun geometry(page: Int): RasterDocumentInkPage? {
        val document = documentLayout?.takeIf { it.isAttached } ?: return null
        val layout = pageLayouts?.get(page)?.takeIf { it.isAttached } ?: return null
        if (layout.size.width <= 0 || layout.size.height <= 0) return null
        return RasterDocumentInkPage(document.localPositionOf(layout, Offset.Zero),
            layout.size.width.toFloat(), layout.size.height.toFloat(), pageCrop(page))
    }

    fun locate(position: Offset): Pair<Int, PdfInkPoint>? {
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val item = visibleItems.firstOrNull {
            position.y >= it.offset && position.y <= it.offset + it.size
        } ?: visibleItems.minByOrNull {
            kotlin.math.abs(position.y - (it.offset + it.size / 2f))
        } ?: return null
        val page = item.index.coerceIn(0, pageCount - 1)
        return page to (geometry(page)?.toOriginal(position) ?: return null)
    }

    Canvas(
        modifier = Modifier
            .matchParentSize()
            .onSizeChanged { canvasSize = it }
            .onGloballyPositioned { documentLayout = it }
            .pointerInput(pageCount, activeTool, activeColor, canvasSize, horizontalCropEnabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val segments = linkedMapOf<Int, MutableList<PdfInkPoint>>()
                    val erasedKeys = mutableSetOf<Long>()
                    val pendingErasedStrokes = linkedMapOf<Long, PdfInkStroke>()
                    var cancelled = false
                    var previousLocated: Pair<Int, PdfInkPoint>? = null

                    fun addPoint(position: Offset) {
                        val located = locate(position) ?: return
                        val (page, point) = located
                        previousLocated?.let { (previousPage, previousPoint) ->
                            if (previousPage != page) {
                                val boundaryX = ((displayX(previousPage, previousPoint.x) +
                                    displayX(page, point.x)) / 2f).coerceIn(0f, 1f)
                                if (previousPage < page) {
                                    segments.getOrPut(previousPage) { mutableListOf() }
                                        .add(PdfInkPoint(originalX(previousPage, boundaryX), 1f))
                                    for (bridgePage in previousPage + 1 until page) {
                                        segments.getOrPut(bridgePage) { mutableListOf() }.apply {
                                            add(PdfInkPoint(originalX(bridgePage, boundaryX), 0f))
                                            add(PdfInkPoint(originalX(bridgePage, boundaryX), 1f))
                                        }
                                    }
                                    segments.getOrPut(page) { mutableListOf() }
                                        .add(PdfInkPoint(originalX(page, boundaryX), 0f))
                                } else {
                                    segments.getOrPut(previousPage) { mutableListOf() }
                                        .add(PdfInkPoint(originalX(previousPage, boundaryX), 0f))
                                    for (bridgePage in previousPage - 1 downTo page + 1) {
                                        segments.getOrPut(bridgePage) { mutableListOf() }.apply {
                                            add(PdfInkPoint(originalX(bridgePage, boundaryX), 1f))
                                            add(PdfInkPoint(originalX(bridgePage, boundaryX), 0f))
                                        }
                                    }
                                    segments.getOrPut(page) { mutableListOf() }
                                        .add(PdfInkPoint(originalX(page, boundaryX), 1f))
                                }
                            }
                        }
                        segments.getOrPut(page) { mutableListOf() }.add(point)
                        previousLocated = located
                        liveSegments = if (activeTool == PdfInkTool.ERASER) {
                            emptyMap()
                        } else {
                            segments.mapValues { (_, points) -> points.toList() }
                        }
                        if (activeTool == PdfInkTool.ERASER) {
                            strokes.asSequence()
                                .filter { it.page == page }
                                .filter { stroke ->
                                    val key = stroke.id.takeIf { it > 0L }
                                        ?: PdfInkStrokeLocatorV1.encode(stroke.copy(id = 0L)).hashCode().toLong()
                                    key !in erasedKeys && strokeHitsPoint(stroke, point)
                                }
                                .forEach { stroke ->
                                    val key = stroke.id.takeIf { it > 0L }
                                        ?: PdfInkStrokeLocatorV1.encode(stroke.copy(id = 0L)).hashCode().toLong()
                                    erasedKeys += key
                                    pendingErasedStrokes[key] = stroke
                                }
                        }
                    }

                    addPoint(down.position)
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            cancelled = true
                            liveSegments = emptyMap()
                        } else if (pressed.isEmpty()) {
                            break
                        } else if (!cancelled) {
                            val change = pressed.first()
                            val y = change.position.y
                            // Keep the document moving while the pen reaches an edge. The next
                            // event is then mapped against the newly visible page.
                            if (y > size.height - 56f) {
                                listState.dispatchRawDelta(18f)
                            }
                            if (y < 56f) {
                                listState.dispatchRawDelta(-18f)
                            }
                            addPoint(change.position)
                            change.consume()
                        }
                    }

                    liveSegments = emptyMap()
                    if (!cancelled) {
                        if (activeTool == PdfInkTool.ERASER) {
                            pendingErasedStrokes.values.forEach(onStrokeErased)
                        } else {
                            segments.forEach { (page, points) ->
                                if (points.size >= 2) {
                                    onStrokeCommitted(
                                        PdfInkStroke(
                                            page = page,
                                            points = simplifyInkPoints(points),
                                            tool = activeTool,
                                            color = activeColor,
                                            width = if (activeTool == PdfInkTool.HIGHLIGHTER) 0.018f else 0.006f
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
    ) {
        liveSegments.forEach { (page, points) ->
            if (activeTool != PdfInkTool.ERASER && points.size >= 2) {
                drawDocumentInkStroke(
                    PdfInkStroke(
                        page = page,
                        points = points,
                        tool = activeTool,
                        color = activeColor,
                        width = if (activeTool == PdfInkTool.HIGHLIGHTER) 0.018f else 0.006f
                    ),
                    geometry(page).takeIf { listState.layoutInfo.visibleItemsInfo.any { it.index == page } }
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDocumentInkStroke(
    stroke: PdfInkStroke,
    page: RasterDocumentInkPage?
) {
    if (page == null || stroke.points.isEmpty()) return
    val path = Path()
    stroke.points.forEachIndexed { index, point ->
        val position = page.toDisplay(point)
        if (index == 0) path.moveTo(position.x, position.y) else path.lineTo(position.x, position.y)
    }
    val parsedColor = runCatching {
        Color(android.graphics.Color.parseColor(resolveReaderHighlightColor(stroke.color)))
    }.getOrDefault(Color(0xFFD6C58D))
    drawPath(
        path = path,
        color = if (stroke.tool == PdfInkTool.HIGHLIGHTER) {
            parsedColor.copy(alpha = 0.34f)
        } else {
            parsedColor.copy(alpha = 0.94f)
        },
        style = Stroke(
            width = (stroke.width * page.width).coerceAtLeast(2f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawInkStroke(stroke: PdfInkStroke) {
    if (stroke.points.isEmpty()) return
    val path = Path()
    stroke.points.forEachIndexed { index, point ->
        val x = point.x * size.width
        val y = point.y * size.height
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    val parsedColor = runCatching {
        Color(android.graphics.Color.parseColor(resolveReaderHighlightColor(stroke.color)))
    }.getOrDefault(Color(0xFFD6C58D))
    val color = if (stroke.tool == PdfInkTool.HIGHLIGHTER) {
        parsedColor.copy(alpha = 0.34f)
    } else {
        parsedColor.copy(alpha = 0.94f)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = (stroke.width * size.width).coerceAtLeast(2f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private fun simplifyInkPoints(points: List<PdfInkPoint>): List<PdfInkPoint> {
    if (points.size <= 800) return points
    val step = (points.size / 800f).toInt().coerceAtLeast(2)
    return points.filterIndexed { index, _ -> index % step == 0 || index == points.lastIndex }
}

private fun bridgeLegacyCrossPageStrokes(strokes: List<PdfInkStroke>): List<PdfInkStroke> {
    if (strokes.size < 2) return strokes
    val bridged = strokes.toMutableList()
    val chronologicalIndices = strokes.indices.sortedBy { strokes[it].createdAt }
    chronologicalIndices.zipWithNext().forEach { (fromIndex, toIndex) ->
        val from = bridged[fromIndex]
        val to = bridged[toIndex]
        if (from.createdAt <= 0L || to.createdAt <= 0L ||
            kotlin.math.abs(to.createdAt - from.createdAt) > 1_500L ||
            from.tool != to.tool || from.color != to.color ||
            from.points.isEmpty() || to.points.isEmpty()
        ) return@forEach

        val fromPoint = from.points.last()
        val toPoint = to.points.first()
        if (kotlin.math.abs(fromPoint.x - toPoint.x) > 0.16f) return@forEach
        val boundaryX = ((fromPoint.x + toPoint.x) / 2f).coerceIn(0f, 1f)
        when {
            to.page == from.page + 1 && fromPoint.y >= 0.72f && toPoint.y <= 0.28f -> {
                bridged[fromIndex] = from.copy(
                    points = if (fromPoint.y >= 0.999f) from.points
                    else from.points + PdfInkPoint(boundaryX, 1f)
                )
                bridged[toIndex] = to.copy(
                    points = if (toPoint.y <= 0.001f) to.points
                    else listOf(PdfInkPoint(boundaryX, 0f)) + to.points
                )
            }
            to.page == from.page - 1 && fromPoint.y <= 0.28f && toPoint.y >= 0.72f -> {
                bridged[fromIndex] = from.copy(
                    points = if (fromPoint.y <= 0.001f) from.points
                    else from.points + PdfInkPoint(boundaryX, 0f)
                )
                bridged[toIndex] = to.copy(
                    points = if (toPoint.y >= 0.999f) to.points
                    else listOf(PdfInkPoint(boundaryX, 1f)) + to.points
                )
            }
        }
    }
    return bridged
}

private fun strokeHitsPoint(stroke: PdfInkStroke, point: PdfInkPoint): Boolean {
    val threshold = (stroke.width * 1.8f).coerceAtLeast(0.022f)
    if (stroke.points.size == 1) return distanceSquared(stroke.points.first(), point) <= threshold * threshold
    return stroke.points.zipWithNext().any { (start, end) ->
        distanceToSegmentSquared(point, start, end) <= threshold * threshold
    }
}

private fun distanceSquared(first: PdfInkPoint, second: PdfInkPoint): Float {
    val dx = first.x - second.x
    val dy = first.y - second.y
    return dx * dx + dy * dy
}

private fun distanceToSegmentSquared(point: PdfInkPoint, start: PdfInkPoint, end: PdfInkPoint): Float {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val lengthSquared = dx * dx + dy * dy
    if (lengthSquared <= 0.000001f) return distanceSquared(point, start)
    val projection = ((point.x - start.x) * dx + (point.y - start.y) * dy) / lengthSquared
    val t = projection.coerceIn(0f, 1f)
    return distanceSquared(
        point,
        PdfInkPoint(start.x + t * dx, start.y + t * dy)
    )
}

// ── PDF 目录与缩略图 Sheet ──

@Composable
private fun PdfTocSheet(
    visible: Boolean,
    pageSource: BitmapPageSource?,
    pageCount: Int,
    currentPage: Int,
    bookmarkedPages: Set<Int>,
    outline: List<PdfOutlineEntry>?,
    /** 漫画的"话"分组（分组标题 → 首页页号）；为空时退化为纯页缩略图网格。 */
    chapterGroups: List<Pair<String, Int>> = emptyList(),
    onPageSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
    motionEnabled: Boolean = true,
    eInkModeEnabled: Boolean = false
) {
    if (!visible || pageCount <= 0) return

    val eInkMode = eInkModeEnabled || LocalEInkMode.current
    val sheetOffset = remember { Animatable(1f) }
    var isClosing by remember { mutableStateOf(false) }
    var pendingPage by remember { mutableStateOf<Int?>(null) }
    var thumbnailsSelected by remember { mutableStateOf(false) }
    val showTabs = outline == null || outline.isNotEmpty()
    val showOutline = showTabs && !thumbnailsSelected
    val gridState = rememberLazyGridState()
    val outlineState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val predictiveBackProgress = ConfigurableBottomSheetBackHandler { isClosing = true }

    val gridEntries = remember(pageCount, chapterGroups, showOutline) {
        if (showOutline) emptyList() else buildList {
            val groupLabelsByPage = chapterGroups
                .filter { (_, firstPage) -> firstPage in 0 until pageCount }
                .associate { (label, firstPage) -> firstPage to label }
            (0 until pageCount).forEach { pageIndex ->
                groupLabelsByPage[pageIndex]?.let { label ->
                    add(PdfTocGridEntry.ChapterHeader(label, pageIndex))
                }
                add(PdfTocGridEntry.Page(pageIndex))
            }
        }
    }
    val currentGridIndex = remember(gridEntries, currentPage) {
        gridEntries.indexOfFirst { it is PdfTocGridEntry.Page && it.pageIndex == currentPage }
    }

    LaunchedEffect(currentGridIndex) {
        if (currentGridIndex < 0) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { gridState.layoutInfo.viewportSize.height }
            .first { it > 0 }
        gridState.scrollToItem(currentGridIndex)
        androidx.compose.runtime.withFrameNanos { }
        val currentItem = gridState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == currentGridIndex }
        if (currentItem != null) {
            val layoutInfo = gridState.layoutInfo
            val centeredItemOffset = layoutInfo.viewportStartOffset +
                (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset - currentItem.size.height) / 2
            gridState.scrollBy((currentItem.offset.y - centeredItemOffset).toFloat())
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            sheetOffset.snapTo(1f)
            if (eInkMode) sheetOffset.snapTo(0f) else sheetOffset.animateBottomSheetIn()
        }
    }

    LaunchedEffect(isClosing) {
        if (isClosing) {
            if (eInkMode) sheetOffset.snapTo(1f) else sheetOffset.animateBottomSheetOut()
            pendingPage?.let { onPageSelected(it) }
            pendingPage = null
            onDismiss()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 半透明遮罩
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    AppColors.Scrim.copy(
                        alpha = 0.24f * (1f - sheetOffset.value.coerceIn(0f, 1f))
                    )
                )
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                    isClosing = true
                }
        )

        // Sheet 面板（70% 屏幕高度）；平板为居中卡片
        LiquidGlassColumnSheetContainer(
            modifier = adaptiveSheetFrame(heightFraction = 0.7f)
                .materialBottomSheetMotion(sheetOffset.value, predictiveBackProgress),
            contentModifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(start = 24.dp, top = 24.dp, end = 24.dp),
            fallbackColor = AppColors.CardBg,
            shape = AppRoundedCornerShape(topStart = AppPresentation.SheetCorner, topEnd = AppPresentation.SheetCorner)
        ) {
            // 标题栏
            AppSheetHeader(title = stringResource(R.string.pdf_toc), onClose = { isClosing = true })

            Spacer(Modifier.height(16.dp))

            if (showTabs) {
                LiquidGlassSegmentedControl(
                    itemCount = 2,
                    selectedIndex = if (showOutline) 0 else 1,
                    onSelected = { thumbnailsSelected = it == 1 },
                    modifier = Modifier.fillMaxWidth()
                ) { index, selected ->
                    Text(
                        text = stringResource(if (index == 0) R.string.pdf_toc else R.string.pdf_toc_thumbnails),
                        fontSize = AppType.BodySmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            if (showOutline) {
                if (outline == null) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        AppLoadingIndicator(background = AppColors.CardBg)
                    }
                } else {
                    PdfOutlineList(
                        entries = outline,
                        currentPage = currentPage,
                        listState = outlineState,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        onPageSelected = { page ->
                            pendingPage = page
                            isClosing = true
                        }
                    )
                }
                return@LiquidGlassColumnSheetContainer
            }

            // 缩略图网格（3 列）
            Box(Modifier.fillMaxWidth().weight(1f)) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(
                        count = gridEntries.size,
                        key = { index ->
                            when (val entry = gridEntries[index]) {
                                is PdfTocGridEntry.ChapterHeader -> "header_${entry.firstPageIndex}"
                                is PdfTocGridEntry.Page -> "page_${entry.pageIndex}"
                            }
                        },
                        span = { index ->
                            if (gridEntries[index] is PdfTocGridEntry.ChapterHeader) {
                                GridItemSpan(maxLineSpan)
                            } else {
                                GridItemSpan(1)
                            }
                        }
                    ) { index ->
                        when (val entry = gridEntries[index]) {
                            is PdfTocGridEntry.ChapterHeader -> ChapterHeaderLabel(entry.label)
                            is PdfTocGridEntry.Page -> PdfThumbnailItem(
                                pageSource = pageSource,
                                pageIndex = entry.pageIndex,
                                isCurrentPage = entry.pageIndex == currentPage,
                                isBookmarked = entry.pageIndex in bookmarkedPages,
                                onClick = {
                                    pendingPage = entry.pageIndex
                                    isClosing = true
                                }
                            )
                        }
                    }
                }

                val currentPageVisible = gridState.layoutInfo.visibleItemsInfo.any { it.index == currentGridIndex }
                TocReturnToCurrentButton(
                    visible = currentGridIndex >= 0 && !currentPageVisible,
                    motionEnabled = motionEnabled,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = 16.dp),
                    onClick = {
                        if (currentGridIndex >= 0) {
                            scope.launch { gridState.animateScrollToItem(currentGridIndex) }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PdfOutlineList(
    entries: List<PdfOutlineEntry>,
    currentPage: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier,
    onPageSelected: (Int) -> Unit
) {
    val activeIndex = remember(entries, currentPage) {
        var bestPage = -1
        var bestIndex = -1
        entries.forEachIndexed { index, entry ->
            val page = entry.pageIndex
            if (page != null && page in bestPage..currentPage) {
                bestPage = page
                bestIndex = index
            }
        }
        bestIndex
    }
    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) listState.scrollToItem(activeIndex)
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items(entries.size) { index ->
            val entry = entries[index]
            val page = entry.pageIndex
            val active = index == activeIndex
            val titleColor = when {
                active -> AppColors.Accent
                page == null -> AppColors.TextSecondary
                else -> AppColors.TextPrimary
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppRoundedCornerShape(8.dp))
                    .background(if (active) AppColors.Accent.copy(alpha = 0.12f) else Color.Transparent)
                    .then(if (page != null) Modifier.clickable { onPageSelected(page) } else Modifier)
                    .heightIn(min = 48.dp)
                    .padding(start = (8 + 14 * entry.depth.coerceAtMost(5)).dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = entry.title,
                    modifier = Modifier.weight(1f),
                    fontSize = AppType.BodySmall,
                    fontWeight = if (active || page == null) FontWeight.SemiBold else FontWeight.Normal,
                    color = titleColor
                )
                if (page != null) {
                    Text(
                        text = stringResource(R.string.pdf_page_desc, page + 1),
                        fontSize = AppType.Footnote,
                        color = titleColor
                    )
                }
            }
        }
    }
}

private sealed interface PdfTocGridEntry {
    data class ChapterHeader(val label: String, val firstPageIndex: Int) : PdfTocGridEntry
    data class Page(val pageIndex: Int) : PdfTocGridEntry
}

@Composable
private fun ChapterHeaderLabel(label: String) {
    Text(
        text = label,
        fontSize = AppType.Footnote,
        fontWeight = FontWeight.SemiBold,
        color = AppColors.TextSecondary,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun PdfBookmarksSheet(
    visible: Boolean,
    glassBackdrop: Backdrop? = null,
    bookmarks: List<Bookmark>,
    currentPage: Int,
    bookmarkRemarkPromptEnabled: Boolean,
    onBookmarkRemarkPromptEnabledChange: (Boolean) -> Unit,
    onPageSelected: (Int) -> Unit,
    onDelete: (Bookmark) -> Unit,
    availableTags: List<String>,
    onEditRemark: (Bookmark, String, List<String>) -> Unit,
    onCreateTag: (suspend (String) -> Unit)? = null,
    onEditTags: (Bookmark) -> Unit,
    onDismiss: () -> Unit,
    eInkModeEnabled: Boolean = false
) {
    if (!visible) return
    val eInkMode = eInkModeEnabled || LocalEInkMode.current
    val sheetOffset = remember { Animatable(1f) }
    var closing by remember { mutableStateOf(false) }
    var editingRemark by remember { mutableStateOf<Bookmark?>(null) }
    var remarkText by remember { mutableStateOf("") }
    var remarkTags by remember { mutableStateOf<List<String>>(emptyList()) }
    val predictiveBackProgress = ConfigurableBottomSheetBackHandler { closing = true }

    LaunchedEffect(visible) {
        sheetOffset.snapTo(1f)
        if (eInkMode) sheetOffset.snapTo(0f) else sheetOffset.animateBottomSheetIn()
    }
    LaunchedEffect(closing) {
        if (closing) {
            if (eInkMode) sheetOffset.snapTo(1f) else sheetOffset.animateBottomSheetOut()
            onDismiss()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()
            .background(AppColors.Scrim.copy(alpha = 0.24f * (1f - sheetOffset.value)))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                closing = true
            })
        LiquidGlassColumnSheetContainer(
            modifier = adaptiveSheetFrame(heightFraction = 0.8f)
                .materialBottomSheetMotion(sheetOffset.value, predictiveBackProgress),
            contentModifier = Modifier.fillMaxSize().navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            fallbackColor = AppColors.CardBg,
            shape = AppRoundedCornerShape(topStart = AppPresentation.SheetCorner, topEnd = AppPresentation.SheetCorner)
        ) {
            AppSheetHeader(title = stringResource(R.string.reader_bookmark), onClose = { closing = true })
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .clip(AppRoundedCornerShape(8.dp)).background(AppColors.BgGray)
                    .clickable { onBookmarkRemarkPromptEnabledChange(!bookmarkRemarkPromptEnabled) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.bookmark_remark_prompt_setting),
                    modifier = Modifier.weight(1f), fontSize = AppType.BodySmall,
                    color = AppColors.TextPrimary)
                LiquidGlassSwitch(checked = bookmarkRemarkPromptEnabled,
                    onCheckedChange = onBookmarkRemarkPromptEnabledChange)
            }
            Spacer(Modifier.height(10.dp))
            PdfBookmarkEntries(
                bookmarks = bookmarks,
                currentPage = currentPage,
                onPageSelected = { page -> onPageSelected(page); closing = true },
                onDelete = onDelete,
                onEditRemark = { bookmark -> editingRemark = bookmark; remarkText = bookmark.remark; remarkTags = bookmark.tags },
                onEditTags = onEditTags,
                modifier = Modifier.weight(1f)
            )
        }
    }
    NoteInputSheet(
        visible = editingRemark != null,
        glassBackdrop = glassBackdrop,
        initialText = remarkText,
        onTextChange = { remarkText = it },
        tags = remarkTags,
        availableTags = availableTags,
        onTagsChange = { remarkTags = it },
        onConfirm = { editingRemark?.let { onEditRemark(it, remarkText, remarkTags) } },
        onCreateTag = onCreateTag,
        onDismiss = { editingRemark = null; remarkText = "" },
        title = stringResource(R.string.bookmark_remark_title),
        placeholder = stringResource(R.string.bookmark_remark_placeholder),
        footer = stringResource(R.string.bookmark_remark_setting_hint)
    )
}

@Composable
private fun PdfBookmarkEntries(
    bookmarks: List<Bookmark>,
    currentPage: Int,
    onPageSelected: (Int) -> Unit,
    onDelete: (Bookmark) -> Unit,
    onEditRemark: (Bookmark) -> Unit,
    onEditTags: (Bookmark) -> Unit,
    modifier: Modifier = Modifier
) {
            if (bookmarks.isEmpty()) {
                Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.no_bookmarks),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.BodySmall
                    )
                }
            } else {
                LazyColumn(
                    modifier = modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(bookmarks, key = { it.id }) { bookmark ->
                        SwipeRevealItem(
                            onEdit = { onEditRemark(bookmark) },
                            onEditTags = { onEditTags(bookmark) },
                            onDelete = { onDelete(bookmark) },
                            onClick = { onPageSelected(bookmark.chapterIndex) }
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 64.dp)
                                    .clip(AppRoundedCornerShape(16.dp))
                                    .border(1.dp, AppColors.TextSecondary.copy(alpha = 0.24f), AppRoundedCornerShape(16.dp))
                                    .background(
                                        if (bookmark.chapterIndex == currentPage) AppColors.Accent.copy(alpha = 0.12f)
                                        else AppColors.BgGray
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(AppIcons.Bookmark.filled, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        bookmark.title.ifBlank { stringResource(R.string.reader_bookmark) },
                                        fontSize = AppType.BodySmall,
                                        color = AppColors.TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        stringResource(R.string.pdf_page_desc, bookmark.chapterIndex + 1),
                                        fontSize = AppType.Caption,
                                        color = AppColors.TextSecondary
                                    )
                                    if (bookmark.remark.isNotBlank()) {
                                        Text(bookmark.remark, fontSize = AppType.Caption,
                                            color = AppColors.TextSecondary)
                                    }
                                    com.huangder.lumibooks.ui.components.AnnotationTagChips(
                                        bookmark.tags, modifier = Modifier.padding(top = 4.dp), bleedEnd = 16.dp
                                    )
                                }
                            }
                        }
                    }
                }
            }
}

@Composable
private fun PdfThumbnailItem(
    pageSource: BitmapPageSource?,
    pageIndex: Int,
    isCurrentPage: Boolean,
    isBookmarked: Boolean,
    onClick: () -> Unit
) {
    val accentColor = AppColors.Accent
    var thumbnail by remember(pageSource, pageIndex) { mutableStateOf<Bitmap?>(null) }

    // Thumbnails are cached by the page source, so they are never recycled by callers.
    LaunchedEffect(pageSource, pageIndex) {
        thumbnail = pageSource?.renderThumbnail(pageIndex, THUMBNAIL_RENDER_WIDTH_PX)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clip(AppRoundedCornerShape(8.dp))
                .then(
                    if (isCurrentPage) Modifier.border(3.dp, accentColor, AppRoundedCornerShape(8.dp))
                    else Modifier
                )
                .background(AppColors.BgGray)
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                    onClick()
                },
            contentAlignment = Alignment.Center
        ) {
            val renderedThumbnail = thumbnail
            if (renderedThumbnail != null) {
                Image(
                    bitmap = renderedThumbnail.asImageBitmap(),
                    contentDescription = stringResource(R.string.pdf_page_desc, pageIndex + 1),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )
            } else {
                CircularProgressIndicator(
                    Modifier.size(16.dp), strokeWidth = 2.dp,
                    color = AppColors.TextSecondary.copy(alpha = 0.4f)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.height(16.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${pageIndex + 1}",
                fontSize = AppType.Caption2,
                color = AppColors.TextSecondary,
                maxLines = 1
            )
            if (isBookmarked) {
                Icon(
                    imageVector = AppIcons.Bookmark.filled,
                    contentDescription = stringResource(R.string.pdf_bookmark),
                    tint = accentColor,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

