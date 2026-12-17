package com.huangder.lumibooks.ui.reader.engine
import com.huangder.lumibooks.domain.model.LongPressSelectionRange
import com.huangder.lumibooks.domain.model.selectionRangeAt
import com.huangder.lumibooks.domain.model.ReaderImageAdjustments

import android.content.Context
import android.animation.ValueAnimator
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Typeface
import androidx.core.animation.doOnEnd
import android.text.Selection
import android.text.Spannable
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.os.SystemClock
import android.widget.FrameLayout
import kotlinx.coroutines.*
import com.huangder.lumibooks.ui.reader.ReaderViewportPredictor
import com.huangder.lumibooks.ui.reader.ReaderOrientationPreparation
import com.huangder.lumibooks.domain.model.Note
import com.huangder.lumibooks.domain.model.HighlightRule
import com.huangder.lumibooks.highlight.RuleStyleJson
import com.huangder.lumibooks.util.performance.ReaderPageTurnPerformance
import com.huangder.lumibooks.domain.model.ReaderEdgeTapAction
import com.huangder.lumibooks.domain.model.ReaderEdgeTapMode
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.domain.model.ReaderPageAnimationSettings
import com.huangder.lumibooks.domain.model.ReaderWritingMode
import com.huangder.lumibooks.ui.reader.BionicReadingFormatter
import com.huangder.lumibooks.ui.reader.pageIndexForChapterFraction
import com.huangder.lumibooks.ui.layout.isLandscapeOrNearSquare
import com.huangder.lumibooks.tts.TtsPageChangeOrigin
import com.huangder.lumibooks.tts.TtsHighlightStyle
import com.huangder.lumibooks.util.ChineseConverter
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun calculateReaderVerticalBalanceOffset(
    availableHeightPx: Float,
    lineHeightPx: Float,
    maxShiftPx: Float
): Float {
    if (availableHeightPx <= 0f || lineHeightPx <= 0f || maxShiftPx <= 0f) return 0f
    val completeLines = (availableHeightPx / lineHeightPx).toInt()
    if (completeLines <= 0) return 0f
    val remainder = availableHeightPx - completeLines * lineHeightPx
    return (remainder / 2f).coerceIn(0f, maxShiftPx)
}

/**
 * Resolves one vertical margin pair for the whole paged reader.
 *
 * The page breaker can only place complete lines, so a viewport usually has a
 * small remainder after the last complete line. Move half of that remainder
 * from the bottom margin to the top margin once per reader configuration. The
 * result is quantized to the same integer pixels used by [TextView] padding
 * and preserves the total inset exactly.
 *
 * With [bottomAligned] every full page is stretched to the bottom margin by
 * [applyReaderPageBottomAlignment], so both margins are used exactly as set.
 * The total inset, and therefore pagination, is the same in both modes.
 */
internal data class ReaderVerticalMargins(
    val topPx: Int,
    val bottomPx: Int
)

internal fun resolveReaderVerticalMargins(
    heightPx: Int,
    baseMarginTopPx: Float,
    baseMarginBottomPx: Float,
    fontSizePx: Float,
    lineHeightMultiplier: Float,
    lineSpacingExtraPx: Float,
    typeface: Typeface,
    protectedBottomInsetPx: Float = 0f,
    bottomAligned: Boolean = false
): ReaderVerticalMargins {
    val baseTopPx = baseMarginTopPx.toInt().coerceAtLeast(0)
    val baseBottomPx = baseMarginBottomPx.toInt().coerceAtLeast(0)
    if (bottomAligned) return ReaderVerticalMargins(baseTopPx, baseBottomPx)
    val protectedBottomPx = protectedBottomInsetPx
        .toInt()
        .coerceIn(0, baseBottomPx)
    val maxShiftPx = (baseBottomPx - protectedBottomPx).coerceAtLeast(0)

    val fontSpacing = Paint(Paint.ANTI_ALIAS_FLAG).run {
        textSize = fontSizePx
        this.typeface = typeface
        fontSpacing
    }
    val estimatedLineHeight = fontSpacing * lineHeightMultiplier + lineSpacingExtraPx
    val availableHeightPx = (heightPx - baseTopPx - baseBottomPx).coerceAtLeast(0)
    val shiftPx = calculateReaderVerticalBalanceOffset(
        availableHeightPx = availableHeightPx.toFloat(),
        lineHeightPx = estimatedLineHeight,
        maxShiftPx = maxShiftPx.toFloat()
    ).roundToInt().coerceIn(0, maxShiftPx)

    return ReaderVerticalMargins(
        topPx = baseTopPx + shiftPx,
        bottomPx = baseBottomPx - shiftPx
    )
}

/**
 * 核心阅读视图。
 *
 * FrameLayout 包含 3 个 [PageContentView] 槽位，使用 [PageAnimationController]
 * 管理翻页动画。文字选择由系统 TextView 原生处理。
 */
/**
 * 选区信息快照，供 Compose 层自定义菜单使用。
 *
 * @param selectedText        选中的文本
 * @param chapterIndex        所在章节索引
 * @param chapterStartOffset  本页在章节中的字符起始偏移（用于计算章节级坐标）
 * @param pageStart           页面内选区起始字符偏移
 * @param pageEnd             页面内选区结束字符偏移
 * @param selTopY             选区顶边屏幕 Y 坐标（px）
 * @param selBottomY          选区底边屏幕 Y 坐标（px）
 * @param selStartX           选区起点屏幕 X 坐标（px）
 * @param selEndX             选区终点屏幕 X 坐标（px）
 */
data class SelectionInfo(
    val selectedText: String,
    val chapterIndex: Int,
    val chapterStartOffset: Int,
    val pageStart: Int,
    val pageEnd: Int,
    val selTopY: Float,
    val selBottomY: Float,
    val selStartX: Float,
    val selEndX: Float,
    /** 章节级选区起始偏移；与页面内偏移无关，任何模式下都有效。 */
    val startPosition: Int = chapterStartOffset + pageStart,
    /** 章节级选区结束偏移（半开区间）。 */
    val endPosition: Int = chapterStartOffset + pageEnd,
    /** true 表示选区由 ReadView 自持（跨页），false 表示来自系统 TextView 选区。 */
    val owned: Boolean = false,
    /** 普通单击命中已有标注时，仅显示该标注的颜色/删除操作。 */
    val annotationOnly: Boolean = false,
    /** 普通单击直接命中的完整标注，避免菜单层再次按可能已重定位的字符范围查找。 */
    val annotation: Note? = null
)

data class ReaderTextAnchor(
    val chapterIndex: Int,
    val characterOffset: Int
)

internal data class TtsHighlightRange(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val style: TtsHighlightStyle
)

class ReadView(context: Context, externalLayoutEngine: PageLayoutEngine? = null) : FrameLayout(context) {

    companion object {
        private const val TAG = "ReadView"
        private const val JUMP_SETTLE_TIMEOUT_MS = 5_000L
        /** 手指拖出正文区多远后触发跨页选择翻页。 */
        private const val CONTENT_SELECTION_EDGE_THRESHOLD_DP = 8f
        /** 翻一页后需把手指带回正文区这么多 dp 才允许再次触发（防连翻）。 */
        private const val CONTENT_SELECTION_EDGE_REARM_DP = 24f
        /** 自持选区手柄的命中半径。 */
        private const val CONTENT_SELECTION_HANDLE_HIT_RADIUS_DP = 26f
    }

    // ── 子组件 ──
    val layoutEngine: PageLayoutEngine = externalLayoutEngine ?: PageLayoutEngine()
    private val ownsLayoutEngine: Boolean = externalLayoutEngine == null
    private val orientationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val orientationPreparation = ReaderOrientationPreparation(orientationScope)
    private val viewportPredictor = ReaderViewportPredictor()
    private val rotationTrace = com.huangder.lumibooks.ui.reader.ReaderRotationTrace("native-pagination")
    var orientationContentProvider: (suspend (Int, Int, Int) -> CharSequence?)? = null
    private var focusedSpreadAnchor: ReaderTextAnchor? = null
    // Keep the original character through successive layout changes. Using each
    // intermediate page's start would round backwards again on every rotation.
    private var relayoutAnchor: ReaderTextAnchor? = null
    private var relayoutAnchorPage: Pair<Int, Int>? = null
    private var restoringRelayoutAnchor = false
    private val typographyLayoutEngine = PageLayoutEngine()
    private var typographyPreviewJob: Job? = null
    private var typographyPreviewActive = false
    private var typographyRelayoutPending = false
    private data class TypographyAnchor(val chapter: Int, val text: CharSequence, val offset: Int, val pageChars: Int)
    private var typographyAnchor: TypographyAnchor? = null
    private var typographyWindowLayout: ChapterLayout? = null
    private var typographyPageIndex = -1
    private var typographySourceNeedsRefresh = false
    private var typographyText: CharSequence? = null

    private fun clearRelayoutAnchor() {
        relayoutAnchor = null
        relayoutAnchorPage = null
        restoringRelayoutAnchor = false
    }

    private val memoryCallbacks = object : android.content.ComponentCallbacks2 {
        override fun onConfigurationChanged(config: android.content.res.Configuration) = Unit
        override fun onLowMemory() { orientationPreparation.cancel(); layoutEngine.trimAlternate() }
        override fun onTrimMemory(level: Int) {
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) onLowMemory()
        }
    }
    lateinit var slotManager: PageSlotManager
        private set
    lateinit var animationController: PageAnimationController
        private set

    /** 当前实际生效的双页对开状态（供 Compose 层上报内容宽度等） */
    val isTwoPageSpreadActive: Boolean get() = currentTwoPageSpread

    // ── 3 个整屏跨页容器（动画控制器操作对象） ──
    private val spreadBackground = com.huangder.lumibooks.ui.reader.ReaderSpreadBackground(context) {
        listOf(prevSpreadView, curSpreadView, nextSpreadView).forEach { it.invalidate() }
        invalidate()
    }
    private inner class SpreadView : FrameLayout(context) {
        init { clipChildren = false; setWillNotDraw(false) }
        override fun onDraw(canvas: android.graphics.Canvas) {
            if (currentTwoPageSpread && spreadBackground.hasImage &&
                !(animationController is FadePageAnim && animationController.isRunning)) spreadBackground.draw(canvas, width, height)
        }
    }
    private val prevSpreadView = SpreadView()
    private val curSpreadView = SpreadView()
    private val nextSpreadView = SpreadView()

    // ── 页槽：左半页 + 右半页（单页模式只用左半页） ──
    val prevPageView = PageContentView(context)
    val curPageView = PageContentView(context)
    val nextPageView = PageContentView(context)
    private val prevPageRightView = PageContentView(context)
    private val curPageRightView = PageContentView(context)
    private val nextPageRightView = PageContentView(context)

    // ── 中缝遮挡条：翻页动画时下层页面从缝隙透出，用阅读背景色盖住 ──
    private val prevGutterView = View(context)
    private val curGutterView = View(context)
    private val nextGutterView = View(context)

    private val animationSurface by lazy {
        PageAnimationSurface(
            root = this,
            prevPageView = prevSpreadView,
            curPageView = curSpreadView,
            nextPageView = nextSpreadView,
            backgroundColorProvider = { bgColor },
            reversePageProgressProvider = { currentWritingMode.isVertical },
            directPageRenderer = { canvas, page ->
                when (page) {
                    prevSpreadView, curSpreadView, nextSpreadView -> {
                        if (currentTwoPageSpread && spreadBackground.hasImage) spreadBackground.draw(canvas, page.width, page.height)
                        drawReaderCurlChildren(canvas, page as FrameLayout)
                        true
                    }
                    else -> false
                }
            }
        )
    }

    // ── 外部回调 ──
    private var callbacks: ReadViewCallbacks? = null
    private var lineGuideEnabled = false
    private var lineGuideDimLevel = 2
    private var lineGuideAnchor: Pair<Int, Int>? = null
    private var lineGuidePreferLast = false
    private var lineGuidePendingDirection = 0
    private var lineGuideDownX = 0f
    private var lineGuideDownY = 0f
    private var lineGuideDownTime = 0L

    fun setLineGuide(enabled: Boolean, dimLevel: Int) {
        val wasEnabled = lineGuideEnabled
        val safeLevel = dimLevel.coerceIn(0, 4)
        if (wasEnabled == enabled && lineGuideDimLevel == safeLevel) return
        lineGuideEnabled = enabled
        lineGuideDimLevel = safeLevel
        if (!enabled) {
            lineGuideAnchor = null
            lineGuidePendingDirection = 0
        } else if (!wasEnabled) {
            clearActiveTextSelection()
            lineGuideAnchor = null
            lineGuidePreferLast = false
        }
        invalidate()
    }

    private data class GuideTarget(val chapter: Int, val line: ReaderGuideLine)

    private fun guideTargets(): List<GuideTarget> {
        val slot = slotManager.getCurSlot()
        val views = if (curPageRightView.visibility == View.VISIBLE) {
            listOf(curPageView, curPageRightView)
        } else listOf(curPageView)
        val rootLocation = IntArray(2).also(::getLocationInWindow)
        return views.flatMap { view ->
            val viewLocation = IntArray(2).also(view::getLocationInWindow)
            val dx = (viewLocation[0] - rootLocation[0]).toFloat()
            val dy = (viewLocation[1] - rootLocation[1]).toFloat()
            val chapter = chapterIndexForSpreadView(slot, view)
            view.guideLines().map { line ->
                GuideTarget(chapter, line.copy(bounds = android.graphics.RectF(line.bounds).apply {
                    offset(dx, dy)
                }))
            }.filter { it.line.bounds.bottom > 0f && it.line.bounds.top < height }
        }
    }

    private fun selectedGuideIndex(lines: List<GuideTarget>): Int {
        if (lines.isEmpty()) return -1
        val anchor = lineGuideAnchor
        val found = lines.indexOfFirst { it.chapter == anchor?.first && it.line.startOffset == anchor.second }
        if (found >= 0) return found
        if (anchor != null) {
            val nearby = lines.indexOfLast {
                it.chapter == anchor.first && it.line.startOffset <= anchor.second
            }
            if (nearby >= 0) return nearby
        }
        return if (lineGuidePreferLast) lines.lastIndex else 0
    }

    private fun stepLineGuide(direction: Int) {
        val lines = guideTargets()
        val selected = selectedGuideIndex(lines)
        if (selected < 0) return
        val next = readerGuideStepIndex(selected, lines.size, direction)
        if (next != null) {
            lineGuideAnchor = lines[next].chapter to lines[next].line.startOffset
            invalidate()
        } else {
            lineGuidePendingDirection = direction
            val accepted = if (direction > 0) turnToNextPage() else turnToPreviousPage()
            if (accepted) lineGuidePreferLast = direction < 0
            else lineGuidePendingDirection = 0
        }
    }

    private fun handleLineGuideTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lineGuideDownX = event.x
                lineGuideDownY = event.y
                lineGuideDownTime = event.eventTime
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - lineGuideDownX
                val dy = event.y - lineGuideDownY
                val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
                if (abs(dx) > maxOf(slop * 3f, 36f * resources.displayMetrics.density) && abs(dx) > abs(dy)) {
                    val accepted = if (dx < 0f) turnToNextPage() else turnToPreviousPage()
                    if (accepted) {
                        lineGuideAnchor = null
                        lineGuidePreferLast = dx > 0f
                    }
                } else if (abs(dx) < slop && abs(dy) < slop && event.eventTime - lineGuideDownTime < 500L) {
                    val lines = guideTargets()
                    val selected = selectedGuideIndex(lines)
                    if (selected >= 0) {
                        val center = lines[selected].line.bounds.centerY()
                        stepLineGuide(if (lineGuideDownY < center) -1 else 1)
                    }
                }
            }
        }
        return true
    }
    private var bookmarkPullEnabled = true
    private var contentProvider: (suspend (Int) -> CharSequence?)? = null

    private var savedNotes: List<Note> = emptyList()
    private data class SearchHighlight(val chapterIndex: Int, val start: Int, val end: Int)
    private var searchHighlight: SearchHighlight? = null
    private var searchHighlightAnimator: ValueAnimator? = null
    private val jumpGenerationGate = JumpGenerationGate()
    private val isJumpSettling: Boolean
        get() = jumpGenerationGate.isSettling
    private var jumpTimeoutRunnable: Runnable? = null
    private val curlTurnSequencer = ReaderCurlTurnSequencer()
    private var curlPageGeneration = 0L
    private var rvDeferredCurlGesture = false
    private var rvDeferredCurlDirection = PageAnimationController.Direction.NONE
    private var rvDeferredCurlLatestX = 0f
    private var rvDeferredCurlLatestY = 0f
    private var rvDeferredCurlLatestTime = 0L
    private var rvDeferredCurlMetaState = 0
    private val pendingPageTurns = ReaderPageTurnQueue()
    private var pendingPageChangeOrigin = TtsPageChangeOrigin.LAYOUT
    /** 听书进行中时启用“双击句子跳句”，单击动作需等待双击超时以区分两种手势。 */
    private var ttsSentenceJumpEnabled = false
    private var rvPendingTapAction: Runnable? = null
    private val rvSentenceJumpGate = SentenceJumpDoubleTapGate(
        timeoutMs = ViewConfiguration.getDoubleTapTimeout().toLong(),
        slopPx = ViewConfiguration.get(context).scaledDoubleTapSlop.toFloat()
    )

    /** 设置已保存的笔记/高亮并刷新当前页。 */
    fun setSavedNotes(notes: List<Note>) {
        // 🔥 引用相同或内容相同则跳过，防止 Compose recomposition 触发无意义的页面刷新
        if (notes === savedNotes) return
        if (notes == savedNotes) return
        savedNotes = notes
        // 鍒锋柊鎵€鏈夊凡鍔犺浇妲戒綅锛堝寘鍚缁勮繃椤电殑绗竴椤碉級锛岄槻姝㈣法椤甸珮浜彧鏄剧ず鍦ㄥ綋鍓嶉〉
        slotManager.refreshAllHighlights()
    }

    // ── 触摸分类追踪（ReadView 层统一拦截） ──
    private var rvTouchStartX = 0f
    private var rvTouchStartY = 0f
    private var rvSystemBackGestureCandidate = false
    private var rvSystemBackGestureSuppressed = false
    private var rvTouchDownTime = 0L
    private var rvHasMoved = false
    /**
     * 本次触摸已经被判定为滑动翻页。
     *
     * 只在滑动路径上置位（不含点按），用于避免"甩动翻页"的收尾 UP 又被当成短按去开菜单。
     * 点按路径永远读不到 true，因此不会影响边缘点击翻页。
     */
    private var rvSwipeTurnClaimed = false
    private var rvIsEdgeTouch = false
    private var rvDownX = 0f
    private var rvDownY = 0f

    /** Customized tap zones get a plain tap after links, annotations and selections. */
    private fun dispatchTapZone(x: Float, y: Float): Boolean =
        com.huangder.lumibooks.ui.reader.ReaderTapZoneHook.dispatch(x, y, width, height)
    private var rvIsHandlingPageGesture = false
    // Track the actual stream before selection/guide routing can consume its
    // terminal event. Gesture ownership alone can otherwise outlive the pointer.
    private var rvPointerStreamActive = false
    private var rvTouchStartedDuringPageTurn = false
    private var rvBoundaryGestureSuppressed = false
    // Forward drag past the last page, reported so the finish page can follow the finger.
    private var rvBookEndPulling = false
    private var rvBookEndPullSign = 0f
    private var rvBookEndPullVertical = false
    private val bookmarkPullTracker = BookmarkPullGestureTracker()
    private var rvPendingImageLongPress: ReaderImageHit? = null
    private var rvPendingImageView: PageContentView? = null
    private var rvImageLongPressHandled = false
    private val rvImageLongPressRunnable = Runnable { handlePendingImageLongPress() }

    // ── 配置状态 ──
    private var isConfigured = false
    private var currentFontSizePx: Float = 56f
    private var currentTheme: String = "day"
    private var currentChapterCount: Int = 0
    private var currentLineHeightMult: Float = 1.5f
    private var currentLetterSpacingDp: Float = 0f
    private var currentTextAlignment: ReaderTextAlignment = ReaderTextAlignment.NATURAL
    private var currentFontType: String = "system"
    private var currentCustomFontPath: String? = null
    private var currentMarginLeftDp: Float = 38f
    private var currentMarginRightDp: Float = 38f
    private var currentMarginTopDp: Float = 64f
    private var currentMarginBottomDp: Float = 64f
    private var currentTopOverlayInsetDp: Float = 0f
    private var currentBottomOverlayInsetDp: Float = 0f
    private var currentParagraphSpacingDp: Float = 0f
    private var currentFirstLineIndent: Float = 2f
    private var currentBodyFontWeight: Float = 400f
    private var currentBionicReadingEnabled: Boolean = false
    /** Foreign-language mode: extra height under every line where glosses are drawn. */
    private var currentGlossBandPx: Float = 0f
    /** 整页正文对齐到同一条下边线（用户开关，默认关闭）。 */
    private var currentPageBottomAligned: Boolean = false
    private var currentUseDisplayDensityForSpans: Boolean = false
    private var currentChineseMode: String = "original"
    private var currentAnnotationStyle: ReaderAnnotationStyle = ReaderAnnotationStyle.DEFAULT
    private var currentPageTransition: String = "slide"
    private var slideTransitionDurationMs = ReaderPageAnimationSettings.SLIDE_DEFAULT_MS
    private var scrollTransitionDurationMs = ReaderPageAnimationSettings.SCROLL_DEFAULT_MS
    private var fadeTransitionDurationMs = ReaderPageAnimationSettings.FADE_DEFAULT_MS
    private var curlTransitionDurationMs = ReaderPageAnimationSettings.CURL_DEFAULT_MS
    private var waveTransitionDurationMs = ReaderPageAnimationSettings.WAVE_DEFAULT_MS
    private var currentEdgeTapMode: ReaderEdgeTapMode = ReaderEdgeTapMode.LEFT_PREVIOUS_RIGHT_NEXT
    private var selectionMenuVisible = false
    private var currentWritingMode: ReaderWritingMode = ReaderWritingMode.HORIZONTAL
    /** 双页开关（不含方向）：设备/设置允许时 true，是否启用由实测宽高决定 */
    private var currentTwoPageSpreadEnabled: Boolean = false
    /** 当前实际生效的双页模式（= 开关 && 横屏） */
    private var currentTwoPageSpread: Boolean = false
    private var currentReaderBackgroundColor: Int? = null
    private var currentReaderBackgroundImagePath: String? = null
    private var currentReaderBackgroundImageOpacity: Float = 1f
    private var currentReaderBackgroundImageBlurDp: Float = 0f
    private var currentReaderTextColor: Int? = null
    private var lastRenderConfig: ReaderRenderConfig? = null
    private var pendingStartChapter: Int = 0
    private var pendingStartPage: Int = 0
    private val positionRequestTracker = ReaderPositionRequestTracker()
    private var configuredWidth: Int = 0
    private var configuredHeight: Int = 0

    // ── 跨页选择（ReadView 自持） ──
    /**
     * 系统选区只负责当前页内的选词与拖动；手柄拖出页边界后，选区所有权交回
     * ReadView，此后以章节级偏移为唯一真相，与页面解析/槽位轮转解耦。
     */
    private var contentSelection: ReaderContentSelection? = null
    /** 越界后等待下一帧接管手势流（先让系统选区安全退场，再翻页）。 */
    private var contentSelectionHandoffPending = false
    private data class InitialSelectionExtension(
        val view: PageContentView,
        val selection: ReaderContentSelection,
        val localRange: Pair<Int, Int>
    )
    private var initialSelectionExtension: InitialSelectionExtension? = null
    private var contentSelectionHandoffStartHandle = false
    /** 手势流已经归 ReadView 所有，后续 MOVE/UP 由跨页选区逻辑处理。 */
    private var contentSelectionDragActive = false
    /** 每翻一页后需要手指先回到正文区才允许再次触发，避免连翻。 */
    private var contentSelectionEdgeArmed = true
    /** 目标页尚未加载时挂起的翻页请求。 */
    private var pendingContentSelectionTurn: ReaderSelectionDirection? = null
    private var contentSelectionNoTargetNotified = false
    private var contentSelectionColor = 0x40007AFF
    private var contentSelectionHandleColor = 0xFF448AFF.toInt()
    private val contentSelectionHandlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    /** 褰撳墠鍙ュ彞 TTS 楂樹寒鑼冨洿锛堝叏灞€绔犺妭鍐呭亸绉伙級锛屼负绌哄垯涓嶆樉绀?*/
    internal var ttsHighlightRange: TtsHighlightRange? = null
        set(value) {
            if (field == value) return
            field = value
            if (::slotManager.isInitialized) slotManager.updateTtsHighlight(value)
        }

    /** 当前阅读背景色（供 CurlPageAnim 背面绘制使用）。 */
    var bgColor: Int = 0xFFFBFBFC.toInt()
        private set

    init {
        isClickable = true
        isFocusable = true
        // 🔥 禁用裁剪：翻页动画需要子 View 在屏幕外绘制（左右滑动时上/下一页在屏幕外）
        clipChildren = false
        clipToPadding = false

        // 每个跨页容器内放左/右半页；单页模式下右半页隐藏
        fun addHalfPages(
            container: FrameLayout,
            gutter: View,
            left: PageContentView,
            right: PageContentView
        ) {
            container.addView(gutter, LayoutParams(0, LayoutParams.MATCH_PARENT))
            gutter.visibility = View.GONE
            container.addView(left, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            container.addView(right, LayoutParams(0, LayoutParams.MATCH_PARENT))
            right.visibility = View.GONE
        }
        addHalfPages(prevSpreadView, prevGutterView, prevPageView, prevPageRightView)
        addHalfPages(curSpreadView, curGutterView, curPageView, curPageRightView)
        addHalfPages(nextSpreadView, nextGutterView, nextPageView, nextPageRightView)
        addView(prevSpreadView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(curSpreadView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(nextSpreadView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // 初始化管理器
        slotManager = PageSlotManager(
            layoutEngine,
            prevPageView,
            curPageView,
            nextPageView,
            prevPageRightView,
            curPageRightView,
            nextPageRightView,
            spreadEnabled = { currentTwoPageSpread }
        )
        slotManager.contentProvider = { chapterIndex ->
            contentProvider?.invoke(chapterIndex)
        }
        slotManager.highlightProvider = { chapterIndex ->
            buildHighlights(chapterIndex)
        }
        slotManager.onJumpFinishedCallback = { generation, result ->
            finishJumpSettling(generation, result)
        }

        // 初始化动画控制器
        animationController = SlidePageAnim(animationSurface, slideTransitionDurationMs)

        animationController.onCanFlip = { dir ->
            if (isJumpSettling || isPageTurnBlockedAtBoundary(dir)) false else when (dir) {
                PageAnimationController.Direction.NEXT -> {
                    val next = slotManager.getNextSlot()
                    if (next.isLoaded) {
                        true
                    } else {
                        // A cross-chapter target can be waiting for the next
                        // chapter layout. Let the slot manager prefetch it and
                        // replay this direction when the slot becomes ready.
                        if (animationController !is CurlPageAnim &&
                            slotManager.hasPotentialNextPage()
                        ) {
                            pendingPageTurns.offer(PageAnimationController.Direction.NEXT)
                        }
                        false
                    }
                }
                PageAnimationController.Direction.PREV -> {
                    slotManager.getPrevSlot().isLoaded
                }
                else -> false
            }
        }

        animationController.onAnimationComplete = {
            val before = slotManager.getCurSlot()
            Log.d(
                "ReadViewCurlState",
                "complete direction=${animationController.currentDirection} " +
                    "cur=${before.chapterIndex}:${before.pageIndex} loaded=${before.isLoaded} " +
                    "next=${slotManager.getNextSlot().chapterIndex}:${slotManager.getNextSlot().pageIndex} " +
                    "nextLoaded=${slotManager.getNextSlot().isLoaded}"
            )
            when (animationController.currentDirection) {
                PageAnimationController.Direction.NEXT -> slotManager.shiftForward()
                PageAnimationController.Direction.PREV -> slotManager.shiftBackward()
                else -> {}
            }
            if (animationController is CurlPageAnim) {
                curlTurnSequencer.idle()
                val after = slotManager.getCurSlot()
                Log.d(
                    "ReadViewCurlState",
                    "shifted cur=${after.chapterIndex}:${after.pageIndex} loaded=${after.isLoaded} " +
                        "pending=${curlTurnSequencer.pendingSteps}"
                )
                post {
                    if (!resumeDeferredCurlGestureIfReady()) drainPendingCurlTurns()
                }
            } else {
                post(::drainPendingPageTurn)
            }
        }

        animationController.onTapLeft = {
            if (!dispatchTapZone(rvDownX, rvDownY)) {
                performEdgeTap(effectiveEdgeTapAction(currentEdgeTapMode.leftAction))
            }
        }
        animationController.onTapCenter = centerTap@{
            // 滑动接管时旧触摸流会收到 CANCEL。即使某个动画控制器错误地把它
            // 当成点击，也不能让已认领的翻页手势再次打开中央菜单。
            if (rvSwipeTurnClaimed || rvIsHandlingPageGesture) return@centerTap
            clearCurrentSelection()
            if (!dispatchTapZone(rvDownX, rvDownY)) callbacks?.onMenuToggle()
        }
        animationController.onTapRight = {
            if (!dispatchTapZone(rvDownX, rvDownY)) {
                performEdgeTap(effectiveEdgeTapAction(currentEdgeTapMode.rightAction))
            }
        }

        // 🔥 长按回调保留（边缘长按时触发），执行程序化选词
        animationController.onLongPress = { x, y ->
            Log.d(TAG, "onLongPress triggered at x=$x y=$y")
            val hitView = pageViewAt(x, y) ?: curPageView
            val result = hitView.selectWordAt(x - hitView.left, y - hitView.top)
            if (result != null) {
                val (pageStart, pageEnd, text) = result
                Log.d(TAG, "selected text=\"$text\" pageOffsets=($pageStart, $pageEnd)")
            } else {
                Log.w(TAG, "selectWordAt returned null at x=$x y=$y")
            }
        }

        // 🔥 为全部页面槽位设置选区检测 + 压制系统浮动工具栏
        // SpanWatcher 在每次文本设置后注册（因为 setPageContent 创建新 Spannable）
        for (pageView in listOf(
            prevPageView, curPageView, nextPageView,
            prevPageRightView, curPageRightView, nextPageRightView
        )) {
            setupSelectionWatcher(pageView)
            pageView.initialSelectionRangeProvider = { offset, line ->
                resolveInitialSelectionRange(pageView, offset, line)
            }
            pageView.suppressSystemToolbar()
            pageView.onReaderHandleDragBeyondEdge = { direction, draggingStartHandle ->
                handleHandleDragBeyondEdge(direction, draggingStartHandle)
            }
        }

        // 翻页后刷新高亮
        slotManager.onPageChangedCallback = { globalPage, chapterIdx, pageInChapter, chapterTotal ->
            val location = chapterIdx to pageInChapter
            if (restoringRelayoutAnchor) {
                if (slotManager.getCurSlot().isLoaded) {
                    relayoutAnchorPage = location
                    restoringRelayoutAnchor = false
                }
            } else if (relayoutAnchorPage != null && relayoutAnchorPage != location) {
                // An actual page turn establishes a new reading position. Refreshes
                // of the same page leave the layout-independent character intact.
                clearRelayoutAnchor()
            }
            focusedSpreadAnchor = null
            if (lineGuidePendingDirection != 0) {
                lineGuideAnchor = null
                lineGuidePreferLast = lineGuidePendingDirection < 0
                lineGuidePendingDirection = 0
            }
            curlPageGeneration++
            val origin = pendingPageChangeOrigin
            pendingPageChangeOrigin = TtsPageChangeOrigin.LAYOUT
            callbacks?.onPageChanged(globalPage, chapterIdx, pageInChapter, chapterTotal, origin)
            startSearchHighlightAnimationIfReady(chapterIdx)
            configureCurrentPageView()
            invalidate()
        }
        slotManager.onSpreadPageChangedCallback = { rightGlobalPage, rightChapterIdx, rightPage, rightChapterTotal ->
            callbacks?.onSpreadPageChanged(
                rightGlobalPage,
                rightChapterIdx,
                rightPage,
                rightChapterTotal
            )
        }
        slotManager.onSlotReadyCallback = {
            prepareOtherOrientation()
            postOnAnimation {
                if (!resumeDeferredCurlGestureIfReady()) drainPendingCurlTurns()
                drainPendingPageTurn()
                drainPendingContentSelectionTurn()
            }
        }
        slotManager.onTypographyPositionChanged = { chapter, offset ->
            callbacks?.onVisiblePageTextChanged(chapter, offset)
        }

        setWillNotDraw(false)
    }

    // Every slot load (three per page turn) rebuilds a chapter's highlights; parsing each note's
    // color and style JSON again each time is wasted while the notes list is unchanged.
    private var savedHighlightSource: List<Note>? = null
    private val savedHighlightsByChapter = HashMap<Int, List<Triple<Int, Int, Int>>>()

    private fun savedHighlightsFor(chapterIndex: Int): List<Triple<Int, Int, Int>> {
        val notes = savedNotes
        if (savedHighlightSource !== notes) {
            savedHighlightsByChapter.clear()
            savedHighlightSource = notes
        }
        return savedHighlightsByChapter.getOrPut(chapterIndex) { parseSavedHighlights(notes, chapterIndex) }
    }

    private fun parseSavedHighlights(notes: List<Note>, chapterIndex: Int): List<Triple<Int, Int, Int>> =
        notes.filter { it.chapterIndex == chapterIndex && !it.isGeneratedByHighlightRule }
            .map { note ->
                if (note.type == "underline") {
                    val color = try {
                        android.graphics.Color.parseColor(note.color)
                    } catch (_: IllegalArgumentException) {
                        0xFF333333.toInt()
                    }
                    val mode = RuleStyleJson.decode(note.styleSnapshotJson)?.underlineMode
                        ?.takeIf { it in 1..4 }
                        ?: HighlightRule.UNDERLINE_WAVE
                    val flag = when (mode) {
                        HighlightRule.UNDERLINE_STRAIGHT -> PageContentView.STRAIGHT_UNDERLINE_FLAG
                        HighlightRule.UNDERLINE_DOUBLE -> PageContentView.DOUBLE_UNDERLINE_FLAG
                        HighlightRule.UNDERLINE_DASHED -> PageContentView.DASHED_UNDERLINE_FLAG
                        else -> PageContentView.UNDERLINE_FLAG
                    }
                    Triple(note.startPosition, note.endPosition, (flag shl 24) or (color and 0x00FFFFFF))
                } else {
                    val color = try {
                        android.graphics.Color.parseColor(note.color)
                    } catch (_: IllegalArgumentException) {
                        0x40FFEB3B.toInt()
                    }
                    Triple(note.startPosition, note.endPosition,
                        if (note.type == "frame") (PageContentView.FRAME_FLAG shl 24) or (color and 0xFFFFFF) else color)
                }
            }

    private var savedNoteMarkerSource: List<Note>? = null
    private val savedNoteMarkersByChapter = HashMap<Int, List<Triple<Int, Int, Int>>>()

    /** 带笔记的标注在末字符上追加一个哨兵三元组，由 PageContentView 转成消息图标。 */
    private fun savedNoteMarkersFor(chapterIndex: Int): List<Triple<Int, Int, Int>> {
        val notes = savedNotes
        if (savedNoteMarkerSource !== notes) {
            savedNoteMarkersByChapter.clear()
            savedNoteMarkerSource = notes
        }
        return savedNoteMarkersByChapter.getOrPut(chapterIndex) {
            notes.filter { it.chapterIndex == chapterIndex && it.hasReaderNoteMarker() &&
                it.endPosition > it.startPosition }
                .map { Triple(it.startPosition, it.endPosition, PageContentView.NOTE_MARKER_SENTINEL) }
        }
    }

    private fun noteTextForMarker(pageView: PageContentView, marker: ReaderNoteMarker): String? {
        val slot = slotManager.getSlotForView(pageView) ?: return null
        val chapterIndex = chapterIndexForSpreadView(slot, pageView)
        val texts = marker.chapterEnds.flatMap { end ->
            savedNotes.filter { it.chapterIndex == chapterIndex && it.endPosition == end && it.hasReaderNoteMarker() }
                .map { it.syncId.ifBlank { it.id.toString() } }
        }
        return joinReaderNoteTexts(texts).takeIf { it.isNotEmpty() }
    }

    /** 构建某章的高亮列表（savedNotes → Triple(start, end, color)） */
    private fun buildHighlights(chapterIndex: Int): List<Triple<Int, Int, Int>> {
        val savedHighlights = savedHighlightsFor(chapterIndex)
        val transientHighlight = searchHighlight
            ?.takeIf { it.chapterIndex == chapterIndex }
            ?.let { Triple(it.start, it.end, 0x00FFE082) }
        val ttsHighlight = ttsHighlightRange
            ?.takeIf { it.chapterIndex == chapterIndex }
            ?.let { Triple(it.start, it.end, PageContentView.TTS_HIGHLIGHT_RGB) }
        // 跨页选择期间由 ReadView 自持的瞬态选区（不落库）；页面加载/重渲染时随高亮一起带上。
        val ownedSelection = contentSelection
            ?.takeIf { it.chapterIndex == chapterIndex && !it.isEmpty }
            ?.let {
                Triple(
                    it.start,
                    it.end,
                    (PageContentView.READER_SELECTION_FLAG shl 24) or (contentSelectionColor and 0x00FFFFFF)
                )
            }
        return buildList {
            addAll(savedHighlights)
            addAll(savedNoteMarkersFor(chapterIndex))
            if (transientHighlight != null) add(transientHighlight)
            if (ttsHighlight != null) add(ttsHighlight)
            if (ownedSelection != null) add(ownedSelection)
        }
    }

    /** Extra spacing below each line: the base 2.5dp plus the foreign-language gloss band. */
    private fun readerLineSpacingExtraPx(): Float = 2.5f * resources.displayMetrics.density + currentGlossBandPx

    /** 配置所有 PageContentView 的 TextView 样式（防止翻页错版） */
    private fun configureCurrentPageView(viewportHeightPx: Int = height) {
        val (themeBgColor, themeTextColor, accentColor) = getThemeColors(currentTheme)
        val bgColor = currentReaderBackgroundColor ?: themeBgColor
        val textColor = currentReaderTextColor ?: themeTextColor
        val density = resources.displayMetrics.density
        val marginLeft = currentMarginLeftDp * density
        val marginRight = currentMarginRightDp * density
        val gutterMargin = if (currentTwoPageSpread) {
            (currentMarginLeftDp.coerceAtMost(currentMarginRightDp) / 2f).coerceAtLeast(12f) * density
        } else {
            marginLeft
        }
        val baseMarginTop = (currentMarginTopDp + currentTopOverlayInsetDp) * density
        val baseMarginBottom = (currentMarginBottomDp + currentBottomOverlayInsetDp) * density
        val lineSpacingExtra = readerLineSpacingExtraPx()

        // 选择高亮色jian
        // = accent + 25% alpha
        val highlightColor = (accentColor and 0x00FFFFFF) or 0x40000000.toInt()
        // 跨页自持选区与其手柄沿用同一套配色，避免拖拽中途「换手」时出现视觉跳变。
        contentSelectionColor = highlightColor
        contentSelectionHandleColor = accentColor

        val resolvedTypeface = resolveReaderTypeface(
            context = context,
            fontType = currentFontType,
            customFontPath = currentCustomFontPath,
            weight = currentBodyFontWeight
        )
        val verticalMargins = if (currentWritingMode.isVertical) {
            ReaderVerticalMargins(
                topPx = baseMarginTop.toInt().coerceAtLeast(0),
                bottomPx = baseMarginBottom.toInt().coerceAtLeast(0)
            )
        } else {
            resolveReaderVerticalMargins(
                heightPx = viewportHeightPx,
                baseMarginTopPx = baseMarginTop,
                baseMarginBottomPx = baseMarginBottom,
                fontSizePx = currentFontSizePx,
                lineHeightMultiplier = currentLineHeightMult,
                lineSpacingExtraPx = lineSpacingExtra,
                typeface = resolvedTypeface.typeface,
                protectedBottomInsetPx = currentBottomOverlayInsetDp * density,
                bottomAligned = currentPageBottomAligned
            )
        }
        // 全部槽位都配置，确保翻页时样式一致；双页时左/右半页镜像边距
        for ((left, right) in listOf(
            prevPageView to prevPageRightView,
            curPageView to curPageRightView,
            nextPageView to nextPageRightView
        )) {
            left.configure(
                fontSizePx = currentFontSizePx,
                textColor = textColor,
                lineHeightMult = currentLineHeightMult,
                lineSpacingExtraPx = lineSpacingExtra,
                letterSpacingPx = currentLetterSpacingDp * density,
                typeface = resolvedTypeface.typeface,
                marginLeftPx = marginLeft,
                marginTopPx = verticalMargins.topPx.toFloat(),
                marginRightPx = if (currentTwoPageSpread) gutterMargin else marginRight,
                marginBottomPx = verticalMargins.bottomPx.toFloat(),
                highlightColor = highlightColor,
                accentColor = accentColor,
                textAlignment = currentTextAlignment,
                writingMode = currentWritingMode,
                boldText = resolvedTypeface.fakeBold,
                glossBandPx = currentGlossBandPx,
                bottomAligned = currentPageBottomAligned
            )
            right.configure(
                fontSizePx = currentFontSizePx,
                textColor = textColor,
                lineHeightMult = currentLineHeightMult,
                lineSpacingExtraPx = lineSpacingExtra,
                letterSpacingPx = currentLetterSpacingDp * density,
                typeface = resolvedTypeface.typeface,
                marginLeftPx = if (currentTwoPageSpread) gutterMargin else marginLeft,
                marginTopPx = verticalMargins.topPx.toFloat(),
                marginRightPx = marginRight,
                marginBottomPx = verticalMargins.bottomPx.toFloat(),
                highlightColor = highlightColor,
                accentColor = accentColor,
                textAlignment = currentTextAlignment,
                writingMode = currentWritingMode,
                boldText = resolvedTypeface.fakeBold,
                glossBandPx = currentGlossBandPx,
                bottomAligned = currentPageBottomAligned
            )
        }
        applyAnnotationStyleToPages()
        applyGlossToPages()
        applyReaderBackgroundToPages(bgColor)
        setBackgroundColor(bgColor)
        val gutterColor = if (currentTwoPageSpread && spreadBackground.hasImage) android.graphics.Color.TRANSPARENT else bgColor
        prevGutterView.setBackgroundColor(gutterColor)
        curGutterView.setBackgroundColor(gutterColor)
        nextGutterView.setBackgroundColor(gutterColor)
        this.bgColor = bgColor
    }

    private fun applyReaderBackgroundToPages(backgroundColor: Int) {
        spreadBackground.configure(backgroundColor, currentReaderBackgroundImagePath.takeIf { currentTwoPageSpread },
            currentReaderBackgroundImageOpacity, currentReaderBackgroundImageBlurDp)
        val sharedPhoto = currentTwoPageSpread && spreadBackground.hasImage
        listOf(prevPageView, curPageView, nextPageView, prevPageRightView, curPageRightView, nextPageRightView)
            .forEach { page ->
                page.setReaderBackground(
                    if (sharedPhoto) android.graphics.Color.TRANSPARENT else backgroundColor,
                    if (sharedPhoto) null else currentReaderBackgroundImagePath,
                    currentReaderBackgroundImageOpacity,
                    currentReaderBackgroundImageBlurDp
                )
            }
    }

    private fun retryReaderBackgroundOnPages() {
        if (currentTwoPageSpread) spreadBackground.configure(currentReaderBackgroundColor ?: bgColor,
            currentReaderBackgroundImagePath, currentReaderBackgroundImageOpacity, currentReaderBackgroundImageBlurDp)
        listOf(prevPageView, curPageView, nextPageView, prevPageRightView, curPageRightView, nextPageRightView)
            .forEach { it.retryReaderBackground() }
    }

    fun setImageAdjustments(settings: ReaderImageAdjustments) {
        listOf(prevPageView, curPageView, nextPageView, prevPageRightView, curPageRightView, nextPageRightView)
            .forEach { it.setImageAdjustments(settings) }
    }

    fun setReaderBackground(
        backgroundColor: Int,
        textColor: Int,
        imagePath: String?,
        imageOpacity: Float = 1f,
        imageBlurDp: Float = 0f
    ) {
        if (currentReaderBackgroundColor == backgroundColor &&
            currentReaderTextColor == textColor &&
            currentReaderBackgroundImagePath == imagePath &&
            currentReaderBackgroundImageOpacity == imageOpacity &&
            currentReaderBackgroundImageBlurDp == imageBlurDp
        ) {
            // Keep successful/in-flight requests intact while allowing a failed
            // background request to recover on the next preview update.
            retryReaderBackgroundOnPages()
            return
        }

        animationController.abortAnim()
        currentReaderBackgroundColor = backgroundColor
        currentReaderTextColor = textColor
        currentReaderBackgroundImagePath = imagePath
        currentReaderBackgroundImageOpacity = imageOpacity.coerceIn(0f, 1f)
        currentReaderBackgroundImageBlurDp = imageBlurDp.coerceIn(0f, 40f)
        configureCurrentPageView()
        invalidate()
    }

    // ── 配置 ──

    fun setCallbacks(cbs: ReadViewCallbacks) {
        callbacks = cbs
    }

    fun setSelectionMenuVisible(visible: Boolean) {
        selectionMenuVisible = visible
    }

    /**
     * 听书进行中开启双击句子跳句：单击（菜单/翻页/链接）会延后一个双击超时再执行，
     * 以便区分双击。关闭时恢复即时响应并丢弃未决的延后动作。
     */
    fun setTtsSentenceJumpEnabled(enabled: Boolean) {
        if (ttsSentenceJumpEnabled == enabled) return
        ttsSentenceJumpEnabled = enabled
        rvSentenceJumpGate.reset()
        if (!enabled) cancelPendingReaderTap()
    }

    fun setBookmarkPullEnabled(enabled: Boolean) {
        if (bookmarkPullEnabled == enabled) return
        bookmarkPullEnabled = enabled
        if (!enabled) {
            val finish = bookmarkPullTracker.finish(cancelled = true)
            if (finish.wasActive) callbacks?.onBookmarkPullFinished(false)
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus && bookmarkPullTracker.finish(cancelled = true).wasActive) {
            callbacks?.onBookmarkPullFinished(false)
        }
    }

    fun setContentProvider(provider: suspend (Int) -> CharSequence?) {
        clearRelayoutAnchor()
        slotManager.clearContentCache()
        val formattedProvider: suspend (Int) -> CharSequence? = { chapterIndex ->
            provider(chapterIndex)?.let { content ->
                BionicReadingFormatter.format(content, currentBionicReadingEnabled)
            }
        }
        contentProvider = formattedProvider
        slotManager.contentProvider = formattedProvider
    }

    fun configure(
        fontSizePx: Float,
        theme: String,
        chapterCount: Int,
        startChapter: Int,
        startPage: Int,
        lineHeightMult: Float = 1.5f,
        letterSpacingDp: Float = 0f,
        textAlignment: ReaderTextAlignment = ReaderTextAlignment.NATURAL,
        fontType: String = "system",
        customFontPath: String? = null,
        marginLeftDp: Float = 38f,
        marginRightDp: Float = 38f,
        marginTopDp: Float = 64f,
        marginBottomDp: Float = 64f,
        topOverlayInsetDp: Float = 0f,
        bottomOverlayInsetDp: Float = 0f,
        paragraphSpacingDp: Float = 2f,
        firstLineIndent: Float = 2f,
        bodyFontWeight: Float = 400f,
        bionicReadingEnabled: Boolean = false,
        pageBottomAligned: Boolean = false,
        useDisplayDensityForSpans: Boolean = false,
        writingMode: ReaderWritingMode = ReaderWritingMode.HORIZONTAL,
        twoPageSpread: Boolean = false,
        width: Int = this.width,
        height: Int = this.height,
        previewTypography: Boolean = false,
        glossBandPx: Float = currentGlossBandPx
    ) {
        val finishTypographyPreview = typographyRelayoutPending && !previewTypography
        typographyPreviewActive = previewTypography
        val positionRequestChanged = positionRequestTracker.observe(startChapter, startPage)
        if (width <= 0 || height <= 0 || chapterCount <= 0) {
            // 仅在拿到真实起始位置时更新锚点；书籍尚未加载（chapterCount<=0）
            // 或起始章节无效时保留上一次的有效锚点，避免用 0 覆盖真实进度。
            if (chapterCount > 0 && startChapter >= 0) {
                pendingStartChapter = startChapter
                pendingStartPage = startPage
            }
            currentFontSizePx = fontSizePx
            currentTheme = theme
            currentChapterCount = chapterCount
            currentLineHeightMult = lineHeightMult
            currentLetterSpacingDp = letterSpacingDp
            currentTextAlignment = textAlignment
            currentFontType = fontType
            currentCustomFontPath = customFontPath
            currentMarginLeftDp = marginLeftDp
            currentMarginRightDp = marginRightDp
            currentMarginTopDp = marginTopDp
            currentMarginBottomDp = marginBottomDp
            currentTopOverlayInsetDp = topOverlayInsetDp
            currentBottomOverlayInsetDp = bottomOverlayInsetDp
            currentParagraphSpacingDp = paragraphSpacingDp
            currentFirstLineIndent = firstLineIndent
            currentBodyFontWeight = (bodyFontWeight * 10f).roundToInt().coerceIn(1000, 9000) / 10f
            currentBionicReadingEnabled = bionicReadingEnabled
            currentPageBottomAligned = pageBottomAligned
            currentUseDisplayDensityForSpans = useDisplayDensityForSpans
            currentWritingMode = writingMode
            currentTwoPageSpreadEnabled = twoPageSpread
            currentTwoPageSpread = twoPageSpread && isLandscapeOrNearSquare(width, height)
            currentGlossBandPx = glossBandPx
            return
        }

        val themeChanged = currentTheme != theme
        val chapterCountChanged = currentChapterCount != chapterCount
        val fontSizeChanged = Math.abs(currentFontSizePx - fontSizePx) > 0.01f
        val lineHeightChanged = Math.abs(currentLineHeightMult - lineHeightMult) > 0.01f
        val letterSpacingChanged = Math.abs(currentLetterSpacingDp - letterSpacingDp) > 0.05f
        val textAlignmentChanged = currentTextAlignment != textAlignment
        val fontTypeChanged = currentFontType != fontType
        val customFontPathChanged = currentCustomFontPath != customFontPath
        val marginChanged = Math.abs(currentMarginLeftDp - marginLeftDp) > 0.5f ||
            Math.abs(currentMarginRightDp - marginRightDp) > 0.5f ||
            Math.abs(currentMarginTopDp - marginTopDp) > 0.5f ||
            Math.abs(currentMarginBottomDp - marginBottomDp) > 0.5f
        val overlayInsetChanged = Math.abs(currentTopOverlayInsetDp - topOverlayInsetDp) > 0.5f ||
            Math.abs(currentBottomOverlayInsetDp - bottomOverlayInsetDp) > 0.5f
        val paragraphSpacingChanged = Math.abs(currentParagraphSpacingDp - paragraphSpacingDp) > 0.01f
        val firstLineIndentChanged = Math.abs(currentFirstLineIndent - firstLineIndent) > 0.01f
        val normalizedBodyFontWeight = (bodyFontWeight * 10f).roundToInt().coerceIn(1000, 9000) / 10f
        val bodyFontWeightChanged = currentBodyFontWeight != normalizedBodyFontWeight
        val bionicReadingChanged = currentBionicReadingEnabled != bionicReadingEnabled
        val pageBottomAlignedChanged = currentPageBottomAligned != pageBottomAligned
        val paginationLayoutChanged =
            currentUseDisplayDensityForSpans != useDisplayDensityForSpans
        val writingModeChanged = currentWritingMode != writingMode
        val glossBandChanged = Math.abs(currentGlossBandPx - glossBandPx) > 0.5f
        val resolvedSpread = twoPageSpread && width >= 600f * resources.displayMetrics.density && isLandscapeOrNearSquare(width, height)
        val spreadModeChanged = currentTwoPageSpread != resolvedSpread
        val writingModeAnchor = if (writingModeChanged) {
            slotManager.getCurSlot().takeIf { it.isLoaded }?.contentView?.chapterStartOffset
        } else {
            null
        }
        if (writingModeChanged) animationController.abortAnim()
        val sizeChanged = !isConfigured || configuredWidth != width || configuredHeight != height
        val needsRelayout = themeChanged || chapterCountChanged || fontSizeChanged || lineHeightChanged ||
                letterSpacingChanged || textAlignmentChanged || fontTypeChanged || customFontPathChanged || marginChanged ||
                overlayInsetChanged || paragraphSpacingChanged || bionicReadingChanged || pageBottomAlignedChanged ||
                firstLineIndentChanged || bodyFontWeightChanged || paginationLayoutChanged ||
                writingModeChanged || spreadModeChanged || sizeChanged || finishTypographyPreview || glossBandChanged
        // 旋转/进出双页/窗口 resize（含 ColorOS 小窗）时，重新分页必须基于“当前真实槽位”的章与页，
        // 而不是 onLayout 传进来的过期 pendingStartChapter/pendingStartPage，
        // 否则整本书会跳回第 1 页（锚点只修正章内页码，不修正章节）。
        // 槽位在异步加载中（isLoaded=false）时 chapterIndex/pageIndex 仍是本次目标位置，
        // 必须继续作为锚点；否则连续 resize 期间会回退到 startChapter/pendingStartChapter
        // （初始化早期可能为 0），把阅读进度清零。
        val chapterFormattingChanged = fontSizeChanged || paragraphSpacingChanged || firstLineIndentChanged
        val typographyChanged = chapterFormattingChanged || lineHeightChanged || letterSpacingChanged || glossBandChanged
        val relayoutToCurrent = sizeChanged || spreadModeChanged || marginChanged || pageBottomAlignedChanged ||
            typographyChanged || finishTypographyPreview
        val curSlotForRelayout = slotManager.getCurSlot()
        val hasCurrentAnchor = curSlotForRelayout.chapterIndex >= 0
        val effectiveStartChapter = if (relayoutToCurrent && hasCurrentAnchor) {
            focusedSpreadAnchor?.chapterIndex ?: relayoutAnchor?.chapterIndex ?: curSlotForRelayout.chapterIndex
        } else {
            startChapter
        }
        val effectiveStartPage = if (relayoutToCurrent && hasCurrentAnchor) {
            curSlotForRelayout.pageIndex.coerceAtLeast(0)
        } else {
            startPage
        }

        // 🔥 无变化时提前返回，避免菜单切换等 recomposition 触发不必要的重配置
        if (isConfigured && !needsRelayout) {
            // Unfolding can enable spreads while the current view is still portrait. The
            // active layout stays single-page, but onMeasure must retain the new eligibility
            // for the next resize or rotation (including a later return to the cover display).
            currentTwoPageSpreadEnabled = twoPageSpread
            val currentSlot = slotManager.getCurSlot()
            // A direct TOC jump advances the slot before Compose receives its page callback.
            // Repeated old snapshots must not command the slot back to the previous page.
            if (positionRequestChanged && startChapter >= 0 &&
                (currentSlot.chapterIndex != startChapter ||
                    slotManager.publishedPageIndex(currentSlot.chapterIndex, currentSlot.pageIndex) != startPage)
            ) {
                jumpToChapter(startChapter, startPage)
            }
            return
        }

        val needsTypographyWindow = typographyChanged || finishTypographyPreview && typographyPreviewJob?.isActive == true
        // Gloss spacing is previewed on the current page before repaginating the whole book.
        val useTypographyPreview = (previewTypography || finishTypographyPreview || glossBandChanged) &&
            needsTypographyWindow && isConfigured && !sizeChanged &&
            !spreadModeChanged && !writingModeChanged && !chapterCountChanged && !positionRequestChanged
        if (useTypographyPreview && typographyAnchor == null && curSlotForRelayout.isLoaded) {
            val chapter = curSlotForRelayout.chapterIndex
            val page = slotManager.displayedPage()
            val source = slotManager.cachedChapterText(chapter)
            if (source != null && page != null) {
                typographyAnchor = TypographyAnchor(chapter, source, page.startCharOffset,
                    page.endCharOffset - page.startCharOffset)
            }
        }
        val localTypography = typographyAnchor?.takeIf { useTypographyPreview }
        currentFontSizePx = fontSizePx
        currentTheme = theme
        currentChapterCount = chapterCount
        currentLineHeightMult = lineHeightMult
        currentLetterSpacingDp = letterSpacingDp
        currentTextAlignment = textAlignment
        currentFontType = fontType
        currentCustomFontPath = customFontPath
        currentMarginLeftDp = marginLeftDp
        currentMarginRightDp = marginRightDp
        currentMarginTopDp = marginTopDp
        currentMarginBottomDp = marginBottomDp
        currentTopOverlayInsetDp = topOverlayInsetDp
        currentBottomOverlayInsetDp = bottomOverlayInsetDp
        currentParagraphSpacingDp = paragraphSpacingDp
        currentFirstLineIndent = firstLineIndent
        currentBodyFontWeight = normalizedBodyFontWeight
        currentBionicReadingEnabled = bionicReadingEnabled
        currentPageBottomAligned = pageBottomAligned
        currentUseDisplayDensityForSpans = useDisplayDensityForSpans
        currentWritingMode = writingMode
        currentTwoPageSpreadEnabled = twoPageSpread
        currentTwoPageSpread = resolvedSpread
        currentGlossBandPx = glossBandPx
        if (localTypography == null) updatePaginationLayoutIdentity()
        // 双页对开/竖排不在自持跨页选择的支持范围内：切换过去时直接结束自持选区，
        // 否则手柄与翻页语义都会对不上。
        if (!isContentSelectionSupported()) clearReaderSelection()
        pendingStartChapter = effectiveStartChapter
        pendingStartPage = effectiveStartPage
        if (writingModeChanged || spreadModeChanged) resetPageViewPositions()
        if (spreadModeChanged || sizeChanged) applyPageViewLayout(width, height)
        configuredWidth = width
        configuredHeight = height

        val (_, textColor, _) = getThemeColors(theme)
        val density = resources.displayMetrics.density
        val marginLeft = marginLeftDp * density
        val marginRight = marginRightDp * density
        val gutterMargin = if (resolvedSpread) {
            (marginLeftDp.coerceAtMost(marginRightDp) / 2f).coerceAtLeast(12f) * density
        } else {
            marginLeft
        }
        val gutterPx = if (resolvedSpread) (16f * density).toInt() else 0
        val pageWidth = if (resolvedSpread) {
            ((width - gutterPx) / 2).coerceAtLeast(1)
        } else {
            width
        }
        val baseMarginTop = (marginTopDp + topOverlayInsetDp) * density
        val baseMarginBottom = (marginBottomDp + bottomOverlayInsetDp) * density
        val lineSpacing = readerLineSpacingExtraPx()
        val lsPx = letterSpacingDp * density

        val resolvedTypeface = resolveReaderTypeface(
            context = context,
            fontType = fontType,
            customFontPath = customFontPath,
            weight = currentBodyFontWeight
        )
        val verticalMargins = if (writingMode.isVertical) {
            ReaderVerticalMargins(
                topPx = baseMarginTop.toInt().coerceAtLeast(0),
                bottomPx = baseMarginBottom.toInt().coerceAtLeast(0)
            )
        } else {
            resolveReaderVerticalMargins(
                heightPx = height,
                baseMarginTopPx = baseMarginTop,
                baseMarginBottomPx = baseMarginBottom,
                fontSizePx = fontSizePx,
                lineHeightMultiplier = lineHeightMult,
                lineSpacingExtraPx = lineSpacing,
                typeface = resolvedTypeface.typeface,
                protectedBottomInsetPx = bottomOverlayInsetDp * density,
                bottomAligned = currentPageBottomAligned
            )
        }

        val targetEngine = if (localTypography != null) typographyLayoutEngine else layoutEngine
        targetEngine.configure(
            width = pageWidth,
            height = height,
            fontSizePx = fontSizePx,
            lineSpacingPx = lineSpacing,
            lineSpacingMult = lineHeightMult,
            letterSpacingPx = lsPx,
            fontType = fontType,
            customTypeface = resolvedTypeface.typeface,
            typeface = resolvedTypeface.typeface,
            fontWeight = currentBodyFontWeight,
            marginLeftPx = marginLeft,
            marginRightPx = if (resolvedSpread) gutterMargin else marginRight,
            marginTopPx = verticalMargins.topPx.toFloat(),
            marginBottomPx = verticalMargins.bottomPx.toFloat(),
            textColor = textColor,
            chapterCount = chapterCount,
            useDisplayDensityForSpans = useDisplayDensityForSpans,
            textAlignment = textAlignment,
            writingMode = writingMode,
            fontIdentity = com.huangder.lumibooks.ui.reader.readerPaginationFontKey(
                context, fontType, customFontPath, currentBodyFontWeight),
            glossBandPx = glossBandPx
        )

        typographyPreviewJob?.cancel()
        typographyPreviewJob = null
        if (localTypography != null) {
            typographyLayoutEngine.sharedTextPaint = android.text.TextPaint().apply {
                set(curPageView.textView.paint)
                textSize = fontSizePx
                typeface = resolvedTypeface.typeface
                isFakeBoldText = resolvedTypeface.fakeBold
                letterSpacing = com.huangder.lumibooks.util.readerLetterSpacingEm(lsPx, fontSizePx)
            }
            typographyRelayoutPending = true
            clearCurlTurnIntent()
            animationController.abortAnim()
            val provider = slotManager.contentProvider
            val job = orientationScope.launch {
                typographyWindowLayout = null
                try {
                    val text = if (typographySourceNeedsRefresh || chapterFormattingChanged) {
                        typographySourceNeedsRefresh = true
                        withContext(Dispatchers.IO) { provider?.invoke(localTypography.chapter) }
                    } else typographyText ?: localTypography.text
                    if (text.isNullOrEmpty()) return@launch
                    val offset = withContext(Dispatchers.Default) {
                        typographyOffset(localTypography.text, text, localTypography.offset).coerceAtMost(text.lastIndex)
                    }
                    val window = typographyWindow(text, offset, localTypography.pageChars)
                    // Keep the first visible text fixed while line gaps change.
                    val start = if (glossBandChanged) offset else window.first
                    val local = targetEngine.layoutWindow(localTypography.chapter, text, start, window.last + 1)
                    val pages = local.pages.dropLastWhile {
                        it.endCharOffset == window.last + 1 && it.endCharOffset < text.length
                    }
                    val index = pages.indexOfFirst { offset in it.startCharOffset until it.endCharOffset }
                    val page = pages.getOrNull(index) ?: return@launch
                    val current = slotManager.getCurSlot()
                    if (current.chapterIndex != localTypography.chapter || !current.isLoaded) return@launch
                    val right = if (resolvedSpread && current.rightIsLoaded) {
                        if (current.rightChapterIndex != current.chapterIndex) return@launch
                        pages.getOrNull(index + 1)?.takeUnless {
                            it.endCharOffset == window.last + 1 && it.endCharOffset < text.length
                        } ?: return@launch
                    } else null
                    configureCurrentPageView(height)
                    slotManager.displayTypographyPreview(local.illustratedText(text), page, right)
                    typographyWindowLayout = local.copy(pages = pages, totalPages = pages.size)
                    typographyPageIndex = index
                    typographyText = text
                    typographySourceNeedsRefresh = false
                    invalidate()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Log.d(TAG, "Typography preview could not be prepared", failure)
                }
            }
            typographyPreviewJob = job
            if (!previewTypography) job.invokeOnCompletion {
                post {
                    if (typographyPreviewJob === job && typographyRelayoutPending && !typographyPreviewActive) {
                        typographyPreviewJob = null
                        configure(
                            fontSizePx, theme, chapterCount, startChapter, startPage, lineHeightMult,
                            letterSpacingDp, textAlignment, fontType, customFontPath, marginLeftDp,
                            marginRightDp, marginTopDp, marginBottomDp, topOverlayInsetDp, bottomOverlayInsetDp,
                            paragraphSpacingDp, firstLineIndent, bodyFontWeight, bionicReadingEnabled,
                            pageBottomAligned, useDisplayDensityForSpans, writingMode, twoPageSpread,
                            width, height, previewTypography = false
                        )
                    }
                }
            }
            return
        }

        val heldTypographyLayout = typographyWindowLayout.takeIf {
            finishTypographyPreview && !typographyChanged
        }
        val heldTypographyText = typographyText
        val heldTypographyPage = heldTypographyLayout?.pages?.getOrNull(typographyPageIndex)
        val oldTypographyAnchor = typographyAnchor
        typographyAnchor = null
        typographyWindowLayout = null
        typographyPageIndex = -1
        typographyText = null
        typographySourceNeedsRefresh = false
        typographyRelayoutPending = false
        configureCurrentPageView(height)

        // 🔥 共用 TextPaint：让 PageLayoutEngine 的 StaticLayout 使用与 TextView 完全相同的 Paint
        // 对象，消除两个引擎的字体度量（font metrics）差异。这是根除分页不一致的关键。
        layoutEngine.sharedTextPaint = curPageView.textView.paint
        rotationTrace.begin(com.huangder.lumibooks.ui.reader.ReaderViewport(width, height),
            layoutEngine.getChapterLayout(effectiveStartChapter) != null, layoutEngine.layoutBuildCount)

        if (needsRelayout) {
            clearCurlTurnIntent()
            if (animationController is CurlPageAnim) animationController.abortAnim()
            slotManager.clearContentCache()
            if (writingModeChanged) {
                slotManager.pendingStartCharOffset = writingModeAnchor ?: -1
            }
            // Capture the visible character before any pagination-affecting
            // change so the new page geometry can restore the same content.
            if (
                fontSizeChanged || lineHeightChanged || letterSpacingChanged ||
                textAlignmentChanged || fontTypeChanged || customFontPathChanged ||
                marginChanged || overlayInsetChanged || paragraphSpacingChanged ||
                firstLineIndentChanged || bodyFontWeightChanged ||
                bionicReadingChanged || paginationLayoutChanged || writingModeChanged ||
                sizeChanged || spreadModeChanged || glossBandChanged
            ) {
                val curSlot = slotManager.getCurSlot()
                val visibleAnchor = if (curSlot.isLoaded) {
                    val primaryOffset = slotManager.getPrimaryContentView().chapterStartOffset
                    (primaryOffset.takeIf { it >= 0 } ?: curSlot.contentView.chapterStartOffset)
                        .takeIf { it >= 0 }?.let { ReaderTextAnchor(curSlot.chapterIndex, it) }
                } else null
                val anchor = oldTypographyAnchor?.let { ReaderTextAnchor(it.chapter, it.offset) }
                    ?: focusedSpreadAnchor ?: relayoutAnchor ?: visibleAnchor
                if (anchor != null) {
                    relayoutAnchor = anchor
                    restoringRelayoutAnchor = true
                    slotManager.pendingStartCharOffset = anchor.characterOffset
                }
            }
            // Metric changes were invalidated by configure/identity; a theme refresh
            // only evicts the styled layouts, keeping the independent book index.
            if (themeChanged && !sizeChanged && !spreadModeChanged) layoutEngine.refreshLayouts()
        }

        if (!isConfigured || needsRelayout) {
            slotManager.setChapterCount(chapterCount)
            if (oldTypographyAnchor != null && heldTypographyText != null && heldTypographyLayout != null &&
                heldTypographyPage != null && !sizeChanged && !positionRequestChanged
            ) {
                slotManager.startTypographyHandoff(heldTypographyText, heldTypographyLayout, heldTypographyPage,
                    oldPageIndex = effectiveStartPage,
                    idle = { !typographyPreviewActive && !typographyRelayoutPending &&
                        !animationController.isRunning && !animationController.isDragging &&
                        !animationController.isCompletingTurn && !rvIsHandlingPageGesture })
                return
            }
            if (oldTypographyAnchor != null) {
                slotManager.reconcileTypography(
                    oldTypographyAnchor.chapter, oldTypographyAnchor.text, oldTypographyAnchor.offset
                )
            }
            slotManager.initialize(
                effectiveStartChapter,
                effectiveStartPage,
                preserveCurrentContent = isConfigured && (marginChanged || typographyChanged || finishTypographyPreview) &&
                    !chapterCountChanged && !writingModeChanged && !spreadModeChanged
            )
            isConfigured = true
        }
    }

    /**
     * 强制重新分页并刷新当前页。
     * 用于段间距/首行缩进等文本内容变化后，
     * 需要在 configure() 之外单独触发的场景。
     */
    /** 鍙縅forceRelayout 杞伙細鍙己鍒堕噸鏂颁慨娓?SLOT_CUR 椤靛唴瀹癸紙甯︽渶鏂癶ighlight锛?*/
    fun refreshCurrentPage() {
        if (!isConfigured) return
        slotManager.refreshCurrent()
    }

    fun forceRelayout() {
        if (!isConfigured) return
        if (typographyRelayoutPending) return
        clearRelayoutAnchor()
        val current = slotManager.getCurSlot()
        if (current.isLoaded) {
            val primaryOffset = slotManager.getPrimaryContentView().chapterStartOffset
            slotManager.pendingStartCharOffset =
                primaryOffset.takeIf { it >= 0 } ?: current.contentView.chapterStartOffset
        }
        slotManager.clearContentCache()
        layoutEngine.refreshLayouts()
        if (current.chapterIndex >= 0) {
            slotManager.initialize(current.chapterIndex, current.pageIndex.coerceAtLeast(0))
        }
    }

    /** 跳转到指定章节指定页 */
    fun jumpToChapter(
        chapterIndex: Int,
        pageInChapter: Int = 0,
        origin: TtsPageChangeOrigin = TtsPageChangeOrigin.USER
    ) {
        pendingPageChangeOrigin = origin
        slotManager.pendingStartCharOffset = -1
        slotManager.pendingStartPageFraction = null
        jumpToChapterInternal(chapterIndex, pageInChapter)
    }

    private fun jumpToChapterInternal(chapterIndex: Int, pageInChapter: Int) {
        clearRelayoutAnchor()
        val generation = beginJumpSettling()
        clearCurlTurnIntent()
        animationController.abortAnim()
        slotManager.jumpTo(chapterIndex, pageInChapter, generation)
    }

    fun jumpToChapterFraction(chapterIndex: Int, fraction: Float) {
        if (chapterIndex !in 0 until layoutEngine.getChapterCount()) return
        val chapterLayout = layoutEngine.getChapterLayout(chapterIndex)
        val targetPage = if (chapterLayout != null && chapterLayout.totalPages > 0) {
            pageIndexForChapterFraction(fraction, chapterLayout.totalPages)
        } else {
            0
        }
        pendingPageChangeOrigin = TtsPageChangeOrigin.USER
        slotManager.pendingStartCharOffset = -1
        slotManager.pendingStartPageFraction = fraction.takeIf { chapterLayout == null }
        jumpToChapterInternal(chapterIndex, targetPage)
    }

    /** 跳转到章节内包含指定字符偏移的页面。 */
    fun jumpToCharacter(chapterIndex: Int, characterOffset: Int,
        origin: TtsPageChangeOrigin = TtsPageChangeOrigin.USER) {
        pendingPageChangeOrigin = origin
        val targetOffset = characterOffset.coerceAtLeast(0)
        val cachedLayout = layoutEngine.getChapterLayout(chapterIndex)
        val cachedPage = cachedLayout?.pages?.indexOfFirst { page ->
            targetOffset >= page.startCharOffset && targetOffset < page.endCharOffset
        } ?: -1

        slotManager.pendingStartPageFraction = null
        if (cachedPage >= 0) {
            slotManager.pendingStartCharOffset = -1
            jumpToChapterInternal(chapterIndex, cachedPage)
        } else {
            slotManager.pendingStartCharOffset = targetOffset
            jumpToChapterInternal(chapterIndex, 0)
        }
    }

    /** Opens the exact page containing a search match and flashes only that match twice. */
    fun jumpToSearchResult(chapterIndex: Int, startOffset: Int, matchLength: Int) {
        searchHighlightAnimator?.cancel()
        searchHighlight = SearchHighlight(
            chapterIndex = chapterIndex,
            start = startOffset.coerceAtLeast(0),
            end = (startOffset + matchLength).coerceAtLeast(startOffset + 1)
        )
        jumpToCharacter(chapterIndex, startOffset)
    }

    /** Returns the first visible character of the current page for a layout-independent bookmark. */
    fun getCurrentPageStartCharacterOffset(): Int? {
        val current = slotManager.getCurSlot()
        val primary = slotManager.getPrimaryContentView()
        return primary.chapterStartOffset.takeIf { current.isLoaded && it >= 0 }
    }

    /** Returns the first actually visible text glyph and its owning chapter. */
    fun getCurrentPageTextAnchor(): ReaderTextAnchor? {
        val current = slotManager.getCurSlot()
        if (!current.isLoaded || current.chapterIndex < 0) return null
        val characterOffset = slotManager.getPrimaryContentView().firstVisibleCharacterOffset() ?: return null
        return ReaderTextAnchor(current.chapterIndex, characterOffset)
    }

    fun getCurrentPageBookmarkTitle(): String? {
        return slotManager.getPrimaryContentView().textView.text
            ?.toString()
            ?.lineSequence()
            ?.firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.take(80)
    }

    /** 当前真实槽位位置，供书内链接保存返回点。 */
    fun getCurrentLocation(): Pair<Int, Int>? {
        val current = slotManager.getCurSlot()
        if (current.chapterIndex < 0 || current.pageIndex < 0) return null
        return current.chapterIndex to slotManager.publishedPageIndex(current.chapterIndex, current.pageIndex)
    }

    /** 查询下一页位置，不执行翻页。 */
    fun getNextPageLocation(): Pair<Int, Int> {
        val (chapter, page) = slotManager.getNextPageLocation()
        return chapter to slotManager.publishedPageIndex(chapter, page)
    }

    /** 查询上一页位置，不执行翻页。 */
    fun getPrevPageLocation(): Pair<Int, Int> {
        val (chapter, page) = slotManager.getPrevPageLocation()
        return chapter to slotManager.publishedPageIndex(chapter, page)
    }

    /** 设置简繁转换模式，刷新当前页 */
    fun setChineseMode(mode: String) {
        if (currentChineseMode == mode) return
        currentChineseMode = mode
        updatePaginationLayoutIdentity()
        for (pageView in listOf(
            prevPageView, curPageView, nextPageView,
            prevPageRightView, curPageRightView, nextPageRightView
        )) {
            pageView.chineseMode = mode
        }
        slotManager.refreshCurrentPage()
    }

    /** 正文字重开关（PR #19 #24）：仅横排分页生效 */
    fun setBoldText(enabled: Boolean) {
        setBodyFontWeight(if (enabled) 700f else 400f)
    }

    fun setLongPressSelectionRange(range: LongPressSelectionRange) {
        contentSelectionViews().forEach { it.longPressSelectionRange = range }
    }

    private fun resolveInitialSelectionRange(view: PageContentView, offset: Int, line: IntRange): IntRange? {
        if (!isContentSelectionSupported()) return null
        val slot = slotManager.getSlotForView(view) ?: return null
        val chapterIndex = chapterIndexForSpreadView(slot, view)
        val chapterText = slotManager.cachedChapterText(chapterIndex) ?: return null
        val pageStart = view.chapterStartOffset
        val length = view.textView.text?.length ?: return null
        val range = chapterText.selectionRangeAt(pageStart + offset, view.longPressSelectionRange,
            pageStart + line.first..pageStart + line.last) ?: return null
        val localStart = (range.first - pageStart).coerceIn(0, length)
        val localEnd = (range.last + 1 - pageStart).coerceIn(localStart, length)
        if (localEnd <= localStart) return null
        initialSelectionExtension = if (range.first < pageStart || range.last + 1 > pageStart + length) {
            InitialSelectionExtension(view, ReaderContentSelection(chapterIndex, chapterText.length,
                range.first, range.last + 1), localStart to localEnd)
        } else null
        return localStart until localEnd
    }

    private fun finishInitialSelectionExtension() {
        val pending = initialSelectionExtension ?: return
        initialSelectionExtension = null
        // Dragging after the long press deliberately changes the initial range.
        if (pending.view.getSelectionRange() != pending.localRange) return
        endNativeSelectionOnAllPages()
        contentSelection = pending.selection
        applyReaderSelectionToPages()
        notifyReaderSelectionChanged()
        invalidate()
    }

    fun applyRenderConfig(config: ReaderRenderConfig) {
        val previous = lastRenderConfig
        if (previous == config) {
            // A cached Compose configuration does not mean asynchronous image
            // loading succeeded. Recover failed requests without reopening the book.
            retryReaderBackgroundOnPages()
            return
        }
        lastRenderConfig = config

        if (!config.layout.typographyPreviewActive) {
            layoutEngine.setPaginationIdentity(config.paginationContentIdentity)
        }

        if (previous?.layout != config.layout) {
            with(config.layout) {
                configure(
                    fontSizePx = fontSizePx,
                    theme = theme,
                    chapterCount = chapterCount,
                    startChapter = startChapter,
                    startPage = startPage,
                    lineHeightMult = lineHeightMult,
                    letterSpacingDp = letterSpacingDp,
                    textAlignment = textAlignment,
                    fontType = fontType,
                    customFontPath = customFontPath,
                    marginLeftDp = marginLeftDp,
                    marginRightDp = marginRightDp,
                    marginTopDp = marginTopDp,
                    marginBottomDp = marginBottomDp,
                    topOverlayInsetDp = 0f,
                    bottomOverlayInsetDp = 0f,
                    paragraphSpacingDp = paragraphSpacingDp,
                    firstLineIndent = firstLineIndent,
                    bodyFontWeight = bodyFontWeight,
                    bionicReadingEnabled = bionicReadingEnabled,
                    pageBottomAligned = pageBottomAligned,
                    useDisplayDensityForSpans = useDisplayDensityForSpans,
                    writingMode = writingMode,
                    twoPageSpread = twoPageSpread,
                    previewTypography = this.typographyPreviewActive,
                    glossBandPx = glossBandPx
                )
            }
        }
        if (previous?.background != config.background) {
            with(config.background) {
                setReaderBackground(color, textColor, imagePath, imageOpacity, imageBlurDp)
            }
        } else {
            retryReaderBackgroundOnPages()
        }
        if (previous?.chineseMode != config.chineseMode) setChineseMode(config.chineseMode)
        if (previous?.glossStyle != config.glossStyle) setGlossStyle(config.glossStyle)
        if (previous?.annotationStyle != config.annotationStyle) setAnnotationStyle(config.annotationStyle)
        if (previous != null && previous.layout == config.layout &&
            previous.paginationContentIdentity != config.paginationContentIdentity) forceRelayout()
        if (previous?.pageTransitionDurationMs != config.pageTransitionDurationMs ||
            previous.pageTransition != config.pageTransition
        ) {
            setPageTransitionTiming(config.pageTransition, config.pageTransitionDurationMs)
        }
        if (previous?.pageTransition != config.pageTransition) setPageTransition(config.pageTransition)
        if (previous?.edgeTapMode != config.edgeTapMode) setEdgeTapMode(config.edgeTapMode)
    }

    private var currentGlossStyle: ReaderGlossStyle = ReaderGlossStyle.NONE
    private var currentGlossIndex: com.huangder.lumibooks.vocabulary.GlossIndex =
        com.huangder.lumibooks.vocabulary.GlossIndex.EMPTY

    /** Gloss appearance (foreign-language mode). Display only. */
    fun setGlossStyle(style: ReaderGlossStyle) {
        if (currentGlossStyle == style) return
        currentGlossStyle = style
        applyGlossToPages()
    }

    /** Words to gloss. A new lookup only redraws the pages; pagination is untouched. */
    fun setGlossIndex(index: com.huangder.lumibooks.vocabulary.GlossIndex) {
        if (currentGlossIndex === index) return
        currentGlossIndex = index
        applyGlossToPages()
    }

    private fun applyGlossToPages() {
        // Glosses appear only once the pages are laid out with the matching band;
        // otherwise they would overlap the next line during the switch.
        val style = currentGlossStyle.takeIf {
            it.bandPx > 0f && !currentWritingMode.isVertical && Math.abs(it.bandPx - currentGlossBandPx) < 0.5f
        } ?: ReaderGlossStyle.NONE
        listOf(
            prevPageView, prevPageRightView,
            curPageView, curPageRightView,
            nextPageView, nextPageRightView
        ).forEach { it.setGloss(style, currentGlossIndex) }
    }

    /** 笔记高亮/划线的用户几何参数；只重绘全部页槽，不触发重新分页。 */
    fun setAnnotationStyle(style: ReaderAnnotationStyle) {
        if (currentAnnotationStyle == style) return
        currentAnnotationStyle = style
        applyAnnotationStyleToPages()
    }

    private fun applyAnnotationStyleToPages() {
        listOf(
            prevPageView, prevPageRightView,
            curPageView, curPageRightView,
            nextPageView, nextPageRightView
        ).forEach { it.setAnnotationStyle(currentAnnotationStyle) }
    }

    fun setBodyFontWeight(weight: Float) {
        val normalized = (weight * 10f).roundToInt().coerceIn(1000, 9000) / 10f
        if (currentBodyFontWeight == normalized) return
        currentBodyFontWeight = normalized
        updatePaginationLayoutIdentity()
        configureCurrentPageView()
        forceRelayout()
    }

    private fun updatePaginationLayoutIdentity() {
        layoutEngine.setPaginationLayoutIdentity(listOf(
            com.huangder.lumibooks.ui.reader.readerPaginationFontKey(context, currentFontType,
                currentCustomFontPath, currentBodyFontWeight),
            currentParagraphSpacingDp, currentFirstLineIndent, currentBionicReadingEnabled,
            currentChineseMode
        ).joinToString("|"))
    }

    /** 设置翻页动画类型 */
    fun setPageTransition(mode: String) {
        if (currentPageTransition == mode) return
        clearCurlTurnIntent()
        currentPageTransition = mode

        val oldController = animationController
        oldController.abortAnim()
        (oldController as? CurlPageAnim)?.destroy()

        val newController = when (mode) {
            "none", "instant", "no_animation" -> NoPageAnim(animationSurface)
            "fade" -> FadePageAnim(animationSurface, fadeTransitionDurationMs)
            "scroll" -> ScrollPageAnim(animationSurface, scrollTransitionDurationMs)
            "curl" -> CurlPageAnim(animationSurface, baseDurationMs = curlTransitionDurationMs)
            "wave" -> WavePageAnim(animationSurface, waveTransitionDurationMs)
            else -> SlidePageAnim(animationSurface, slideTransitionDurationMs)
        }
        // 重新绑定回调
        newController.onCanFlip = animationController.onCanFlip
        newController.onAnimationComplete = animationController.onAnimationComplete
        newController.onTapLeft = animationController.onTapLeft
        newController.onTapCenter = animationController.onTapCenter
        newController.onTapRight = animationController.onTapRight
        newController.onLongPress = animationController.onLongPress

        animationController = newController
        if (newController is CurlPageAnim) {
            newController.onMotionStateChanged = { state ->
                when (state) {
                    CurlPageAnim.MotionState.IDLE -> {
                        curlTurnSequencer.idle()
                        post {
                            if (!resumeDeferredCurlGestureIfReady()) drainPendingCurlTurns()
                        }
                    }
                    CurlPageAnim.MotionState.DRAGGING -> curlTurnSequencer.dragging()
                    CurlPageAnim.MotionState.SETTLING -> curlTurnSequencer.settling()
                    CurlPageAnim.MotionState.DESTROYED -> curlTurnSequencer.clear()
                }
            }
        }
        // 重置页面位置状态（防止切换时残留偏移）
        resetPageViewPositions()
        invalidate()
    }

    /** Updates the selected transition's timing without restarting an in-flight turn. */
    fun setPageTransitionTiming(mode: String, durationMs: Int) {
        val sanitized = ReaderPageAnimationSettings.sanitizeRuntimeDuration(mode, durationMs)
        when (mode) {
            ReaderPageAnimationSettings.MODE_SCROLL -> scrollTransitionDurationMs = sanitized
            ReaderPageAnimationSettings.MODE_FADE -> fadeTransitionDurationMs = sanitized
            ReaderPageAnimationSettings.MODE_CURL -> curlTransitionDurationMs = sanitized
            ReaderPageAnimationSettings.MODE_WAVE -> waveTransitionDurationMs = sanitized
            else -> slideTransitionDurationMs = sanitized
        }
        if (mode != currentPageTransition) return
        when (val controller = animationController) {
            is SlidePageAnim -> controller.setBaseDuration(sanitized)
            is ScrollPageAnim -> controller.setBaseDuration(sanitized)
            is FadePageAnim -> controller.setBaseDuration(sanitized)
            is CurlPageAnim -> controller.setBaseDuration(sanitized)
            is WavePageAnim -> controller.setWaveDuration(sanitized)
        }
    }

    private fun resetPageViewPositions() {
        // Instant turns hide adjacent spreads with INVISIBLE. A later animated
        // controller must receive drawable pages as well as fresh offsets/alpha.
        // Otherwise slide moves the hidden next page until this reader is recreated.
        listOf(prevSpreadView, curSpreadView, nextSpreadView).forEach {
            it.visibility = View.VISIBLE
            it.translationZ = 0f
        }
        val pageWidth = width.toFloat()
        prevSpreadView.translationX = if (currentWritingMode.isVertical) pageWidth else -pageWidth
        prevSpreadView.translationY = 0f
        prevSpreadView.alpha = 0f
        curSpreadView.translationX = 0f
        curSpreadView.translationY = 0f
        curSpreadView.alpha = 1f
        nextSpreadView.translationX = if (currentWritingMode.isVertical) -pageWidth else pageWidth
        nextSpreadView.translationY = 0f
        nextSpreadView.alpha = 0f
    }

    /**
     * 单页模式下所有页槽全宽显示、右半页隐藏；
     * 双页对开模式下每页槽拆成左/右半页（中缝 16dp）。
     */
    private fun applyPageViewLayout(viewportWidth: Int, viewportHeight: Int) {
        if (viewportWidth <= 0 || viewportHeight <= 0) return
        val density = resources.displayMetrics.density
        val gutterPx = (16f * density).toInt()
        val halfWidth = ((viewportWidth - gutterPx) / 2).coerceAtLeast(1)
        for ((gutter, left, right) in listOf(
            Triple(prevGutterView, prevPageView, prevPageRightView),
            Triple(curGutterView, curPageView, curPageRightView),
            Triple(nextGutterView, nextPageView, nextPageRightView)
        )) {
            if (currentTwoPageSpread) {
                gutter.layoutParams = LayoutParams(gutterPx, LayoutParams.MATCH_PARENT).apply {
                    leftMargin = halfWidth
                }
                gutter.visibility = View.VISIBLE
                left.layoutParams = LayoutParams(halfWidth, LayoutParams.MATCH_PARENT).apply {
                    leftMargin = 0
                }
                right.layoutParams = LayoutParams(halfWidth, LayoutParams.MATCH_PARENT).apply {
                    leftMargin = halfWidth + gutterPx
                }
                right.visibility = View.VISIBLE
            } else {
                gutter.layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT)
                gutter.visibility = View.GONE
                left.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                right.layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT)
                right.visibility = View.GONE
            }
        }
    }

    /** 设置左右边缘短按的翻页方向；滑动手势方向保持不变。 */
    fun setEdgeTapMode(mode: ReaderEdgeTapMode) {
        currentEdgeTapMode = mode
    }

    private fun performEdgeTap(action: ReaderEdgeTapAction) {
        when (action) {
            ReaderEdgeTapAction.PREVIOUS_PAGE -> turnToPreviousPage()
            ReaderEdgeTapAction.NEXT_PAGE -> turnToNextPage()
        }
    }

    /** 获取指定章节的页数（需已布局） */
    fun getChapterPageCount(chapterIndex: Int): Int {
        return layoutEngine.getChapterPageCount(chapterIndex)
    }

    fun turnToPreviousPage(
        origin: TtsPageChangeOrigin = TtsPageChangeOrigin.USER
    ): Boolean {
        if (isPageTurnBlockedAtBoundary(PageAnimationController.Direction.PREV)) return false
        if (animationController is CurlPageAnim) {
            return requestCurlTurn(PageAnimationController.Direction.PREV).also { accepted ->
                if (accepted) pendingPageChangeOrigin = origin
            }
        }
        if (isJumpSettling) return false
        finishRunningPageTurnForNewInput()
        val current = slotManager.getCurSlot()
        val previous = slotManager.getPrevSlot()
        if (!previous.isLoaded) return false
        clearCurrentSelection()
        ReaderPageTurnPerformance.beginIntent(
            preloaded = true,
            crossChapter = previous.chapterIndex != current.chapterIndex
        )
        ReaderPageTurnPerformance.markVisualStarted()
        pendingPageChangeOrigin = origin
        startTapAnimation(PageAnimationController.Direction.PREV)
        return true
    }

    private fun effectiveEdgeTapAction(action: ReaderEdgeTapAction): ReaderEdgeTapAction =
        if (currentWritingMode.isVertical) action.reversed() else action

    fun turnToNextPage(
        origin: TtsPageChangeOrigin = TtsPageChangeOrigin.USER
    ): Boolean {
        if (isPageTurnBlockedAtBoundary(PageAnimationController.Direction.NEXT)) {
            if (origin == TtsPageChangeOrigin.USER) notifyForwardPastBookEnd()
            return false
        }
        if (animationController is CurlPageAnim) {
            return requestCurlTurn(PageAnimationController.Direction.NEXT).also { accepted ->
                if (accepted) pendingPageChangeOrigin = origin
            }
        }
        if (isJumpSettling) return false
        finishRunningPageTurnForNewInput()
        val next = slotManager.getNextSlot()
        if (!next.isLoaded) {
            if (slotManager.hasPotentialNextPage()) {
                pendingPageTurns.offer(PageAnimationController.Direction.NEXT)
                pendingPageChangeOrigin = origin
                return true
            }
            return false
        }
        clearCurrentSelection()
        val current = slotManager.getCurSlot()
        ReaderPageTurnPerformance.beginIntent(
            preloaded = true,
            crossChapter = next.chapterIndex != current.chapterIndex
        )
        ReaderPageTurnPerformance.markVisualStarted()
        pendingPageChangeOrigin = origin
        startTapAnimation(PageAnimationController.Direction.NEXT)
        return true
    }

    // ── 触摸 ──

    /**
     * 🔥 统一触摸分类器（在所有子 View 之前执行）。
     *
     * 解决 setTextIsSelectable(true) 导致的触摸事件分发问题：
     * - TextView 消费触摸 → ReadView.onTouchEvent 不触发 → 菜单/翻页失效
     * - PageContentView 拦截后事件丢失 → PageAnimationController late-init 死代码
     *
     * 分类逻辑：
     * - 全区域 DOWN → 不拦截，穿透给 TextView（支持任意位置长按选词）
     * - 水平 MOVE（卷曲达到 touch slop；其他模式 500ms 内）→ 拦截翻页
     * - 边缘短 UP → 触发 animationController.onTapLeft/Right（点击翻页）
     * - 中间短 UP → 触发 callbacks.onMenuToggle（菜单切换）
     * - 长按（非卷曲模式 >500ms 或无明显移动）→ 不拦截，TextView 原生触发选词
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) callbacks?.onReadingTouchStarted()
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> rvPointerStreamActive = true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> rvPointerStreamActive = false
        }
        if (ev.actionMasked == MotionEvent.ACTION_DOWN || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            initialSelectionExtension = null
        }
        if (lineGuideEnabled) return handleLineGuideTouch(ev)
        // ── 自持跨页选区：整段手势（含交接帧）直接在 ReadView 处理 ──
        // 不依赖 ViewGroup 拦截：拦截会吞掉触发帧、还要等下一帧才生效，
        // 表现为「翻页后手柄停在第一个字，必须松手再重新抓手柄」。
        if (contentSelectionDragActive && ev.actionMasked == MotionEvent.ACTION_DOWN) {
            // 上一段拖拽没收到终帧的极端情况：先收尾，再按新手势重新判断。
            finishContentSelectionDrag()
        }
        if (contentSelectionDragActive) {
            return handleContentSelectionDragTouch(ev)
        }
        if (contentSelectionHandoffPending) {
            val takeoverFinished = beginContentSelectionTakeover(ev)
            return takeoverFinished || handleContentSelectionDragTouch(ev)
        }
        // 按在自绘手柄上：本帧起由 ReadView 独占，子 View 不会看到这个 DOWN。
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && contentSelection != null) {
            val hit = contentSelectionHandleHit(ev.x, ev.y)
            if (hit != null) {
                contentSelectionDragActive = true
                grabContentSelectionHandle(hit)
                return handleContentSelectionDragTouch(ev)
            }
        }
        // Selection renderers own their handle streams. Once a handle accepts DOWN,
        // keep the complete stream away from page-swipe classification until UP/CANCEL.
        // This must be checked before the normal MOVE classifier: a short horizontal
        // move is otherwise interpreted as a page turn and cancels the TextView drag.
        if (ev.actionMasked != MotionEvent.ACTION_DOWN &&
            (isVerticalSelectionHandleDragActive() || isReaderSelectionHandleDragActive())
        ) {
            return dispatchTouchToChildren(ev)
        }
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            val density = resources.displayMetrics.density
            rvSystemBackGestureCandidate = isSystemBackGestureStart(
                width.toFloat(), height.toFloat(), ev.x, ev.y, density
            )
            rvSystemBackGestureSuppressed = false
        } else if (rvSystemBackGestureSuppressed) {
            if (ev.actionMasked == MotionEvent.ACTION_UP ||
                ev.actionMasked == MotionEvent.ACTION_CANCEL
            ) {
                rvSystemBackGestureSuppressed = false
                rvSystemBackGestureCandidate = false
            }
            return dispatchTouchToChildren(ev)
        }
        if (rvBoundaryGestureSuppressed && ev.actionMasked != MotionEvent.ACTION_DOWN) {
            if (rvBookEndPulling) {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_MOVE -> callbacks?.onBookEndPull(bookEndPullDistance(ev))
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        rvBookEndPulling = false
                        callbacks?.onBookEndPullEnd(ev.actionMasked == MotionEvent.ACTION_CANCEL)
                    }
                }
            }
            if (ev.actionMasked == MotionEvent.ACTION_UP ||
                ev.actionMasked == MotionEvent.ACTION_CANCEL
            ) {
                rvBoundaryGestureSuppressed = false
            }
            return true
        }
        // A few OEMs deliver the selection-handle popup's stream back through
        // the parent. Once a long-press selection exists, keep that stream with
        // TextView instead of classifying its horizontal movement as a page turn.
        // The initial DOWN still goes through the normal classifier so a fresh
        // tap can clear the old selection and start a new gesture.
        if (ev.actionMasked != MotionEvent.ACTION_DOWN &&
            !rvIsHandlingPageGesture &&
            hasActiveTextSelection() &&
            ev.eventTime - rvTouchDownTime >= 500L
        ) {
            return dispatchTouchToChildren(ev)
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pendingPageChangeOrigin = TtsPageChangeOrigin.USER
                removeCallbacks(rvImageLongPressRunnable)
                rvTouchStartedDuringPageTurn = animationController.isRunning ||
                    animationController.isCompletingTurn
                // A committed curl belongs to the page the user can already see. Commit it
                // before classifying the next pointer stream so rapid swipes start from that
                // visible page instead of repeatedly reusing the old current slot.
                (animationController as? CurlPageAnim)
                    ?.takeIf { it.isRunning }
                    ?.completeRunningFlipForGestureHandoff()
                // A child can consume the terminal event of a curl stream. If
                // the next gesture arrives while that stale drag is still
                // active, clear it before classifying the new intent.
                if (animationController is CurlPageAnim && animationController.isDragging) {
                    animationController.abortAnim()
                }
                // Keep already accepted turns. A quick sequence must advance once per
                // gesture even when the following chapter/page is still being laid out.
                rvTouchStartX = ev.x
                rvTouchStartY = ev.y
                // MotionEvent timestamps use uptime; keep gesture classification
                // on the same clock so delayed/coalesced events cannot skew it.
                rvTouchDownTime = ev.eventTime
                rvHasMoved = false
                rvIsHandlingPageGesture = false
                rvSwipeTurnClaimed = false
                rvDeferredCurlGesture = false
                rvDeferredCurlDirection = PageAnimationController.Direction.NONE
                rvBoundaryGestureSuppressed = false
                cancelBookEndPull()
                bookmarkPullTracker.start(
                    x = ev.rawX,
                    y = ev.rawY,
                    density = resources.displayMetrics.density,
                    enabled = bookmarkPullEnabled &&
                        animationController !is ScrollPageAnim &&
                        !animationController.isRunning &&
                        !animationController.isDragging &&
                        !isJumpSettling,
                    startRegionY = ev.y,
                    gestureRegionHeight = height.toFloat(),
                    topExclusionPx = maxOf(32f * resources.displayMetrics.density,
                        rootWindowInsets?.systemWindowInsetTop?.toFloat() ?: 0f,
                        if (android.os.Build.VERSION.SDK_INT >= 28)
                            rootWindowInsets?.displayCutout?.safeInsetTop?.toFloat() ?: 0f else 0f)
                )
                rvImageLongPressHandled = false
                val hitView = if (rvTouchStartedDuringPageTurn) null else pageViewAt(ev.x, ev.y)
                rvPendingImageView = hitView
                rvPendingImageLongPress = hitView?.getImageAt(
                    ev.x - hitView.left,
                    ev.y - hitView.top
                )?.takeIf { image ->
                    image.link == null && !image.hasAction && image.source.isNotBlank()
                }
                if (rvPendingImageLongPress != null) {
                    postDelayed(
                        rvImageLongPressRunnable,
                        android.view.ViewConfiguration.getLongPressTimeout().toLong()
                    )
                }
                val w = width.toFloat()
                rvIsEdgeTouch = w > 0 && (ev.x / w < 0.3f || ev.x / w > 0.7f)
                rvDownX = ev.x
                rvDownY = ev.y
                return dispatchTouchToChildren(ev)
            }

            MotionEvent.ACTION_MOVE -> {
                if (rvIsHandlingPageGesture) {
                    if (rvDeferredCurlGesture) {
                        updateDeferredCurlEvent(ev)
                        resumeDeferredCurlGestureIfReady()
                        return true
                    }
                    animationController.onTouchEvent(ev)
                    return true
                }

                val dx = abs(ev.x - rvTouchStartX)
                val dy = abs(ev.y - rvTouchStartY)
                val dt = (ev.eventTime - rvTouchDownTime).coerceAtLeast(0L)
                val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

                if (dx > touchSlop || dy > touchSlop) {
                    rvHasMoved = true
                    removeCallbacks(rvImageLongPressRunnable)
                    rvPendingImageLongPress = null
                }

                bookmarkPullTracker.move(ev.rawX, ev.rawY)?.let { update ->
                    if (update.justClaimed) {
                        rvHasMoved = true
                        val cancelEvent = MotionEvent.obtain(ev).apply {
                            action = MotionEvent.ACTION_CANCEL
                        }
                        super.dispatchTouchEvent(cancelEvent)
                        cancelEvent.recycle()
                        clearCurrentSelection()
                        callbacks?.onBookmarkPullStart()
                    }
                    if (update.crossedThreshold) {
                        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    callbacks?.onBookmarkPullProgress(update.distancePx, update.armed)
                    return true
                }

                // 滚动模式沿 Y 轴，其余模式沿 X 轴。卷曲一旦达到
                // touch slop 就持续跟手；非卷曲模式仍保留 500ms 选择窗口。
                val pageSwipeIntent = when (animationController) {
                    is ScrollPageAnim -> dy > touchSlop && dy > dx
                    is CurlPageAnim -> isCurlPageSwipeIntent(
                        ev.x - rvTouchStartX,
                        ev.y - rvTouchStartY,
                        touchSlop
                    )
                    else -> dx > touchSlop && dx > dy
                }
                if (rvSystemBackGestureCandidate &&
                    isSystemBackGestureSwipe(
                        ev.x - rvTouchStartX,
                        ev.y - rvTouchStartY
                    )
                ) {
                    // Keep the whole edge stream out of the page classifier so
                    // Android's back gesture can claim it. Mark it moved to
                    // prevent an UP at the edge from being treated as a tap.
                rvSystemBackGestureCandidate = false
                rvSystemBackGestureSuppressed = true
                rvHasMoved = true
                removeCallbacks(rvImageLongPressRunnable)
                rvPendingImageLongPress = null
                val bookmarkFinish = bookmarkPullTracker.finish(cancelled = true)
                if (bookmarkFinish.wasActive) {
                    callbacks?.onBookmarkPullFinished(false)
                }
                return dispatchTouchToChildren(ev)
                }
                // Curl is a direct-manipulation gesture: once the finger has
                // moved far enough, it must keep following the pointer even
                // when the user pauses longer than the text-selection window.
                // Other transitions retain the short-window guard so a slow
                // drag can still become a TextView selection.
                val withinPageGestureWindow =
                    animationController is CurlPageAnim || dt < 500L
                if (withinPageGestureWindow && pageSwipeIntent) {
                    cancelPendingReaderTap()
                    rvSentenceJumpGate.reset()
                    bookmarkPullTracker.reset()
                    Log.d(TAG, "Handle page swipe at dx=$dx dy=$dy dt=$dt")
                    removeCallbacks(rvImageLongPressRunnable)
                    rvPendingImageLongPress = null
                    // Let the old settle continue under the initial touch. Commit it
                    // only after this stream is confirmed as a new page turn.
                    val pageDirection = directionForPageSwipe(
                        deltaX = ev.x - rvTouchStartX,
                        deltaY = ev.y - rvTouchStartY
                    )
                    if (animationController !is CurlPageAnim) {
                        finishRunningPageTurnForNewInput()
                    }
                    if (isPageTurnBlockedAtBoundary(pageDirection)) {
                        if (pageDirection == PageAnimationController.Direction.NEXT && canOpenFinishPage()) {
                            rvBookEndPullVertical = animationController is ScrollPageAnim
                            val delta = if (rvBookEndPullVertical) ev.y - rvTouchStartY else ev.x - rvTouchStartX
                            rvBookEndPullSign = if (delta < 0f) -1f else 1f
                            rvBookEndPulling = true
                            callbacks?.onBookEndPull(bookEndPullDistance(ev))
                        }
                        rvBoundaryGestureSuppressed = true
                        rvHasMoved = true
                        val cancelEvent = MotionEvent.obtain(ev).apply {
                            action = MotionEvent.ACTION_CANCEL
                        }
                        super.dispatchTouchEvent(cancelEvent)
                        cancelEvent.recycle()
                        return true
                    }

                    rvIsHandlingPageGesture = true
                    // 记录"这次触摸是滑动翻页"，只用于阻止收尾 UP 再打开中央菜单。
                    rvSwipeTurnClaimed = true
                    clearCurrentSelection()
                    if (animationController is CurlPageAnim &&
                        !prepareCurlSwipe(pageDirection)
                    ) {
                        rvDeferredCurlGesture = true
                        rvDeferredCurlDirection = pageDirection
                        updateDeferredCurlEvent(ev)
                    }

                    // 先取消子 TextView 的原生触摸序列，再把完整序列交给动画控制器。
                    val cancelEvent = MotionEvent.obtain(ev)
                    cancelEvent.action = MotionEvent.ACTION_CANCEL
                    super.dispatchTouchEvent(cancelEvent)
                    cancelEvent.recycle()

                    if (rvDeferredCurlGesture) return true

                    val downEvent = MotionEvent.obtain(
                        ev.downTime,
                        ev.downTime,
                        MotionEvent.ACTION_DOWN,
                        rvTouchStartX,
                        rvTouchStartY,
                        ev.metaState
                    )
                    animationController.onTouchEvent(downEvent)
                    downEvent.recycle()
                    animationController.confirmPageGesture()
                    animationController.onTouchEvent(ev)
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(rvImageLongPressRunnable)
                rvPendingImageLongPress = null
                val bookmarkFinish = bookmarkPullTracker.finish(
                    cancelled = ev.actionMasked == MotionEvent.ACTION_CANCEL
                )
                if (bookmarkFinish.wasActive) {
                    callbacks?.onBookmarkPullFinished(bookmarkFinish.commit)
                    return true
                }
                if (rvImageLongPressHandled) {
                    rvImageLongPressHandled = false
                    return true
                }
                if (rvIsHandlingPageGesture) {
                    if (rvDeferredCurlGesture) {
                        updateDeferredCurlEvent(ev)
                        if (ev.actionMasked == MotionEvent.ACTION_UP &&
                            resumeDeferredCurlGestureIfReady()
                        ) {
                            rvIsHandlingPageGesture = false
                            animationController.onTouchEvent(ev)
                            return true
                        }
                        if (ev.actionMasked == MotionEvent.ACTION_CANCEL ||
                            !deferredCurlGestureCommits(ev)
                        ) {
                            curlTurnSequencer.cancelNewest(rvDeferredCurlDirection)
                        }
                        rvDeferredCurlGesture = false
                        rvDeferredCurlDirection = PageAnimationController.Direction.NONE
                        // prepareCurlSwipe() deliberately withholds DOWN/MOVE
                        // while a short cross-chapter target is loading. In
                        // that case any remaining dragging flag belongs to a
                        // previous stream, not this deferred gesture. Clear
                        // it before replaying the queued intent so the curl
                        // overlay cannot remain frozen between chapters.
                        if (animationController is CurlPageAnim &&
                            animationController.isDragging &&
                            !animationController.isRunning
                        ) {
                            Log.d(TAG, "Clearing stale deferred curl drag")
                            animationController.abortAnim()
                        }
                        // A target may have become ready while the finger was
                        // still down. Wait until this stream ends before
                        // starting the queued tap animation; otherwise the
                        // remaining MOVE events can mutate its snapshots.
                        post(::drainPendingCurlTurns)
                    } else {
                        animationController.onTouchEvent(ev)
                    }
                    rvIsHandlingPageGesture = false
                    return true
                }
                if (ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                    rvDeferredCurlGesture = false
                    rvDeferredCurlDirection = PageAnimationController.Direction.NONE
                    rvIsHandlingPageGesture = false
                    rvBoundaryGestureSuppressed = false
                    cancelBookEndPull()
                }
                if (ev.actionMasked == MotionEvent.ACTION_UP &&
                    !rvHasMoved &&
                    (ev.eventTime - rvTouchDownTime).coerceAtLeast(0L) < 300L
                ) {
                    // 双击判定必须发生在子视图之前：系统选词会吞掉第二次点击的 UP。
                    if (handleShortTapGesture(ev)) return true
                }
            }
        }
        return dispatchTouchToChildren(ev)
    }

    /**
     * 把手势派发给子 View，并在本次派发里发生「越界交接」时同帧完成接管。
     *
     * 关键：交接是在子 View 的 onTouchEvent 里触发的，所有转发给子 View 的出口都必须
     * 走这里；否则接管要等到下一个 DOWN 才发生，表现为翻页后手柄停在第一个字。
     */
    private fun dispatchTouchToChildren(ev: MotionEvent): Boolean {
        val handled = super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP) finishInitialSelectionExtension()
        if (contentSelectionHandoffPending) {
            beginContentSelectionTakeover(ev)
        }
        return handled
    }

    /**
     * 短按手势统一入口。听书进行中把单击动作延后一个双击超时，用于区分双击跳句；
     * 所有短按在这里消费，不能依赖子视图是否接受 DOWN 或允许父层拦截。
     */
    private fun handleShortTapGesture(ev: MotionEvent): Boolean {
        val x = rvTouchStartX
        val y = rvTouchStartY
        // Snapshot before cancelling the child stream: TextView may clear its
        // native selection on ACTION_CANCEL while the selection menu is still
        // visible or Compose has not yet synchronized its visibility flag.
        val dismissSelection = selectionMenuVisible || hasActiveTextSelection() || contentSelection != null
        val action = captureShortTapAction(x, y, dismissSelection)
        abortChildTouchStream(ev)
        if (!ttsSentenceJumpEnabled) {
            rvSentenceJumpGate.reset()
            action()
            return true
        }
        return when (rvSentenceJumpGate.classify(ev.eventTime, x, y)) {
            SentenceJumpDoubleTapGate.TapDecision.DOUBLE -> {
                cancelPendingReaderTap()
                handleTtsSentenceDoubleTap(x, y)
                true
            }
            SentenceJumpDoubleTapGate.TapDecision.SINGLE -> {
                scheduleReaderTap(action)
                true
            }
        }
    }

    /** 中止子视图的原生触摸序列，避免系统把第二次点击当成选词双击。 */
    private fun abortChildTouchStream(ev: MotionEvent) {
        val cancel = MotionEvent.obtain(ev)
        cancel.action = MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        // An overlapping page can receive DOWN and then have its text replaced
        // before the long press fires. Keep this entire stream with ReadView.
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && rvTouchStartedDuringPageTurn) return true
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && currentTwoPageSpread) {
            val page = pageViewAt(ev.x, ev.y)
            val slot = slotManager.getCurSlot()
            if (page != null && slot.isLoaded && page.chapterStartOffset >= 0) {
                focusedSpreadAnchor = ReaderTextAnchor(chapterIndexForSpreadView(slot, page), page.chapterStartOffset)
            }
        }
        return false
    }

    /** 短按（未移动）的既有行为：链接、图片、边缘翻页、中间切换菜单。 */
    private fun captureShortTapAction(
        x: Float,
        y: Float,
        dismissSelection: Boolean
    ): () -> Unit {
        val location = getCurrentLocation()
        val edgeTouch = rvIsEdgeTouch
        val hitView = pageViewAt(x, y) ?: curPageView
        val link = hitView.getLinkAt(x - hitView.left, y - hitView.top)
        val image = hitView.getImageAt(x - hitView.left, y - hitView.top)
        val annotation = annotationSelectionAt(x, y)
        val noteMarkerText = hitView.noteMarkerAt(x - hitView.left, y - hitView.top)
            ?.let { noteTextForMarker(hitView, it) }
        return tap@{
            // Deferred TTS single taps belong to the page and hit geometry at UP.
            if (getCurrentLocation() != location) return@tap
            if (dismissSelection || selectionMenuVisible || hasActiveTextSelection() || contentSelection != null) {
                callbacks?.onSelectionMenuDismiss()
                return@tap
            }
            if (noteMarkerText != null) {
                clearCurrentSelection()
                callbacks?.onNoteMarkerClick(noteMarkerText, x, y)
                return@tap
            }
            if (annotation != null) {
                clearCurrentSelection()
                callbacks?.onReaderSelectionChanged(annotation.copy(annotationOnly = true))
                return@tap
            }
            if (applyContentSelectionTapTarget(x, y)) return@tap
            val href = link ?: image?.link
            if (href != null) {
                clearCurrentSelection()
                callbacks?.onLinkClick(href, x, y)
                return@tap
            }
            Log.d(TAG, "tap layout=reader transition=$currentPageTransition center=${!edgeTouch} " +
                "image=${image != null} x=$x y=$y width=$width height=$height page=$location")
            if (com.huangder.lumibooks.ui.reader.ReaderTapZoneHook.active && !(edgeTouch && image?.hasAction == true)) {
                clearCurrentSelection()
                dispatchTapZone(x, y)
                return@tap
            }
            if (!edgeTouch) {
                clearCurrentSelection()
                callbacks?.onMenuToggle()
                return@tap
            }
            if (image?.hasAction == true) return@tap
            clearCurrentSelection()
            if (x / width < 0.3f) {
                animationController.onTapLeft?.invoke()
            } else {
                animationController.onTapRight?.invoke()
            }
        }
    }

    /**
     * Resolve a short tap inside a saved highlight/underline to the complete
     * annotation range. The returned bounds are clipped to the visible page,
     * while startPosition/endPosition retain the chapter-level full range.
     */
    private fun annotationSelectionAt(x: Float, y: Float): SelectionInfo? {
        val pageView = pageViewAt(x, y) ?: return null
        val offset = pageView.characterOffsetAt(x - pageView.left, y - pageView.top) ?: return null
        val slot = slotManager.getSlotForView(pageView) ?: return null
        val chapterIndex = chapterIndexForSpreadView(slot, pageView)
        val note = savedNotes
            .asSequence()
            .filter { it.chapterIndex == chapterIndex && (it.isNoteEntry || it.type == "highlight" || it.type == "underline") }
            .filter { offset >= it.startPosition && offset < it.endPosition }
            .minByOrNull { it.endPosition - it.startPosition }
            ?: return null
        val text = pageView.textView.text ?: return null
        val localStart = (note.startPosition - pageView.chapterStartOffset).coerceIn(0, text.length)
        val localEnd = (note.endPosition - pageView.chapterStartOffset).coerceIn(0, text.length)
        if (localEnd <= localStart) return null
        val layout = pageView.textView.layout ?: return null
        if (currentWritingMode.isVertical) {
            return SelectionInfo(
                selectedText = note.selectedText,
                chapterIndex = chapterIndex,
                chapterStartOffset = pageView.chapterStartOffset,
                pageStart = localStart,
                pageEnd = localEnd,
                selTopY = y - 1f,
                selBottomY = y + 1f,
                selStartX = x - 1f,
                selEndX = x + 1f,
                startPosition = note.startPosition,
                endPosition = note.endPosition,
                annotation = note
            )
        }
        val startLine = layout.getLineForOffset(localStart)
        val endLine = layout.getLineForOffset((localEnd - 1).coerceAtLeast(localStart))
        val topY = (pageView.top + pageView.textView.top + pageView.textView.paddingTop +
            layout.getLineTop(startLine)).toFloat()
        val bottomY = (pageView.top + pageView.textView.top + pageView.textView.paddingTop +
            layout.getLineBottom(endLine)).toFloat()
        val startHorizontal = (pageView.textView as? RoundedHighlightTextView)
            ?.readerHorizontalPosition(localStart) ?: layout.getPrimaryHorizontal(localStart)
        val endHorizontal = (pageView.textView as? RoundedHighlightTextView)
            ?.readerHorizontalPosition(localEnd, trailing = true)
            ?: layout.getPrimaryHorizontal(localEnd.coerceAtMost(text.length - 1))
        val viewOffsetX = pageView.left.toFloat()
        val startX = pageView.textView.left + pageView.textView.paddingLeft + startHorizontal + viewOffsetX
        val endX = pageView.textView.left + pageView.textView.paddingLeft + endHorizontal + viewOffsetX
        return SelectionInfo(
            selectedText = note.selectedText,
            chapterIndex = chapterIndex,
            chapterStartOffset = pageView.chapterStartOffset,
            pageStart = localStart,
            pageEnd = localEnd,
            selTopY = topY,
            selBottomY = bottomY,
            selStartX = minOf(startX, endX),
            selEndX = maxOf(startX, endX),
            startPosition = note.startPosition,
            endPosition = note.endPosition,
            annotation = note
        )
    }

    private fun scheduleReaderTap(action: () -> Unit) {
        cancelPendingReaderTap()
        val runnable = Runnable {
            rvPendingTapAction = null
            action()
        }
        rvPendingTapAction = runnable
        postDelayed(runnable, rvSentenceJumpGate.timeout)
    }

    private fun cancelPendingReaderTap() {
        rvPendingTapAction?.let { removeCallbacks(it) }
        rvPendingTapAction = null
    }

    /** 双击正文：把点击位置换算成章节字符偏移，交给上层跳转朗读。 */
    private fun handleTtsSentenceDoubleTap(x: Float, y: Float) {
        val hitView = pageViewAt(x, y) ?: curPageView
        val slot = slotManager.getSlotForView(hitView) ?: return
        val chapterOffset = hitView.characterOffsetAt(x - hitView.left, y - hitView.top) ?: return
        clearCurrentSelection()
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        callbacks?.onTtsSentenceDoubleTap(chapterIndexForSpreadView(slot, hitView), chapterOffset)
    }

    /** 双页对开时右半页可能属于下一章，章节索引必须按实际命中的半边解析。 */
    private fun chapterIndexForSpreadView(slot: SlotState, view: PageContentView): Int =
        if (slot.rightContentView === view && slot.rightIsLoaded && slot.rightChapterIndex >= 0) {
            slot.rightChapterIndex
        } else {
            slot.chapterIndex
        }

    private fun handlePendingImageLongPress() {
        val image = rvPendingImageLongPress ?: return
        if (rvHasMoved || rvIsHandlingPageGesture) return
        cancelPendingReaderTap()
        rvSentenceJumpGate.reset()
        rvPendingImageLongPress = null
        rvImageLongPressHandled = true

        val cancelEvent = MotionEvent.obtain(
            rvTouchDownTime,
            SystemClock.uptimeMillis(),
            MotionEvent.ACTION_CANCEL,
            rvTouchStartX,
            rvTouchStartY,
            0
        )
        super.dispatchTouchEvent(cancelEvent)
        cancelEvent.recycle()

        clearCurrentSelection()
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        val location = IntArray(2)
        val imageView = rvPendingImageView ?: curPageView
        imageView.getLocationOnScreen(location)
        callbacks?.onImageLongPress(
            slotManager.getCurSlot().chapterIndex.coerceAtLeast(0),
            image.copy(
                leftPx = image.leftPx + location[0],
                topPx = image.topPx + location[1],
                rightPx = image.rightPx + location[0],
                bottomPx = image.bottomPx + location[1]
            )
        )
    }

    /**
     * 🔥 忽略非卷曲触摸开始 500ms 内的 disallow 请求。
     *
     * setTextIsSelectable(true) 的 TextView 可能在触摸后很快通过 Editor
     * 调用 requestDisallowInterceptTouchEvent(true)，阻止父 View 拦截滑动。
     * 我们在 500ms 窗口内忽略此请求，确保滑动翻页正常；
     * 500ms 后（长按已触发），允许 disallow 以支持选择拖拽。
     */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (disallowIntercept && (isVerticalSelectionHandleDragActive() || hasActiveTextSelection())) {
            super.requestDisallowInterceptTouchEvent(true)
            return
        }
        if (disallowIntercept) {
            val dt = SystemClock.uptimeMillis() - rvTouchDownTime
            if (dt < 500L) {
                // 忽略早期的 disallow 请求（插入点光标控制器可能触发）
                return
            }
        }
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    private fun isVerticalSelectionHandleDragActive(): Boolean =
        prevPageView.isVerticalSelectionHandleDragActive() ||
            curPageView.isVerticalSelectionHandleDragActive() ||
            nextPageView.isVerticalSelectionHandleDragActive() ||
            prevPageRightView.isVerticalSelectionHandleDragActive() ||
            curPageRightView.isVerticalSelectionHandleDragActive() ||
            nextPageRightView.isVerticalSelectionHandleDragActive()

    private fun isReaderSelectionHandleDragActive(): Boolean =
        prevPageView.isReaderSelectionHandleDragActive() ||
            curPageView.isReaderSelectionHandleDragActive() ||
            nextPageView.isReaderSelectionHandleDragActive() ||
            prevPageRightView.isReaderSelectionHandleDragActive() ||
            curPageRightView.isReaderSelectionHandleDragActive() ||
            nextPageRightView.isReaderSelectionHandleDragActive()

    private fun hasActiveTextSelection(): Boolean = listOf(
        prevPageView, curPageView, nextPageView,
        prevPageRightView, curPageRightView, nextPageRightView
    ).any { it.getSelectionRange() != null }

    /** 返回触摸位置所在的当前页半页视图（双页模式按 x 命中左/右半页）。 */
    private fun pageViewAt(x: Float, y: Float): PageContentView? {
        if (!currentTwoPageSpread) return curPageView
        val cur = slotManager.getCurSlot()
        val left = cur.contentView
        val right = cur.rightContentView
        val midX = left.left + left.width.toFloat()
        return if (x < midX) left else right ?: left
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (contentSelectionDragActive) return handleContentSelectionDragTouch(event)
        // Keep a stream even when a full-page image has no clickable children.
        // Only dispatchTouchEvent may hand a confirmed swipe to the controller.
        return true
    }

    override fun computeScroll() {
        if (animationController.computeScroll()) {
            postInvalidateOnAnimation()
        }
    }

    // ── 绘制 ──

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        if (currentTwoPageSpread && spreadBackground.hasImage && animationController is FadePageAnim) {
            spreadBackground.draw(canvas, width, height)
        }
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        if (animationController.drawsDirectlyOnCanvas &&
            (animationController.isRunning || animationController.isDragging ||
                animationController.isCompletingTurn)
        ) {
            // 仿真翻页活动期完全由稳定快照绘制，避免实时子 View 从裁剪路径中漏出。
            animationController.onDraw(canvas)
            ReaderPageTurnPerformance.markFirstFrame()
        } else {
            // 先设置子 View 的 translationX/Y（翻页动画位置）
            animationController.onDraw(canvas)
            // 绘制子 View（PageContentView 包含的 TextView）
            super.dispatchDraw(canvas)
            // 再绘制阴影叠加层（在子 View 之上）
            when (val ctrl = animationController) {
                is SlidePageAnim -> ctrl.drawOverlay(canvas)
                is ScrollPageAnim -> ctrl.drawOverlay(canvas)
                is FadePageAnim -> ctrl.drawOverlay(canvas)
                is CurlPageAnim -> ctrl.drawOverlay(canvas)
            }
            ReaderPageTurnPerformance.markFirstFrame()
        }
        // 自持跨页选区的手柄画在所有页面内容之上
        drawContentSelectionHandles(canvas)
        if (slotManager.getCurSlot().isLoaded) {
            rotationTrace.ready(); rotationTrace.drawn(layoutEngine.layoutBuildCount)
        }
        if (lineGuideEnabled) {
            drawLineGuide(canvas)
        }
    }

    private fun drawLineGuide(canvas: android.graphics.Canvas) {
        val (themeBackground, _, _) = getThemeColors(currentTheme)
        val shadeColor = readerGuideShadeColor(currentReaderBackgroundColor ?: themeBackground,
            lineGuideDimLevel)
        if (animationController.isRunning || animationController.isDragging) {
            canvas.drawColor(shadeColor)
            return
        }
        val lines = guideTargets()
        val selected = selectedGuideIndex(lines)
        if (selected < 0) return
        val target = lines[selected]
        lineGuideAnchor = target.chapter to target.line.startOffset
        drawReaderGuideOverlay(canvas, width.toFloat(), height.toFloat(), target.line.bounds,
            shadeColor, resources.displayMetrics.density)
    }

    // ── 生命周期 ──

    /** Prepare nearby content at the opposite viewport without changing foreground state. */
    private fun prepareOtherOrientation() {
        if (!isAttachedToWindow || !slotManager.backgroundPreparationEnabled) return
        val target = viewportPredictor.observe(this, width, height) ?: return
        val chapter = slotManager.getCurSlot().chapterIndex
        val texts = listOf(chapter - 1, chapter + 1, chapter).mapNotNull { index ->
            slotManager.cachedChapterText(index)?.let { index to it }
        }
        if (texts.isEmpty()) return
        val stamp = layoutEngine.bookPages.value.generation
        val density = resources.displayMetrics.density
        val spread = currentTwoPageSpreadEnabled && target.width >= 600f * density &&
            isLandscapeOrNearSquare(target.width, target.height)
        val pageWidth = if (spread) ((target.width - (16f * density).toInt()) / 2).coerceAtLeast(1) else target.width
        val right = if (spread) (minOf(currentMarginLeftDp, currentMarginRightDp) / 2f).coerceAtLeast(12f) * density else currentMarginRightDp * density
        val margins = if (currentWritingMode.isVertical) ReaderVerticalMargins(
            ((currentMarginTopDp + currentTopOverlayInsetDp) * density).toInt(),
            ((currentMarginBottomDp + currentBottomOverlayInsetDp) * density).toInt())
        else resolveReaderVerticalMargins(target.height,
            (currentMarginTopDp + currentTopOverlayInsetDp) * density,
            (currentMarginBottomDp + currentBottomOverlayInsetDp) * density,
            currentFontSizePx, currentLineHeightMult, readerLineSpacingExtraPx(),
            curPageView.textView.typeface, currentBottomOverlayInsetDp * density,
            bottomAligned = currentPageBottomAligned)
        val prepared = layoutEngine.forViewport(pageWidth, target.height, right,
            margins.topPx.toFloat(), margins.bottomPx.toFloat())
        orientationPreparation.schedule {
            try {
                for ((index, text) in texts) {
                    currentCoroutineContext().ensureActive()
                    val hasImages = text is android.text.Spanned && text.getSpans(0, text.length, android.text.style.ImageSpan::class.java).isNotEmpty()
                    val targetText = if (hasImages) orientationContentProvider?.invoke(index, prepared.visibleWidth, prepared.visibleHeight)
                        ?.let { BionicReadingFormatter.format(it, currentBionicReadingEnabled) } else text
                    if (targetText != null) prepared.layout(index, targetText)
                    yield()
                }
                layoutEngine.retainPrepared(prepared, stamp)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { Log.d(TAG, "Orientation preparation skipped", error) }
        }
    }

    fun preloadForExit() {
        slotManager.preloadCurrentChapter()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        context.registerComponentCallbacks(memoryCallbacks)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        context.unregisterComponentCallbacks(memoryCallbacks)
        orientationPreparation.cancel()
        orientationScope.cancel()
        layoutEngine.trimAlternate()
        spreadBackground.release()
        // 退出阅读页时兜底收起所有分页上的选区放大镜；宿主 View 的 detach 回调
        // 不一定会先于窗口销毁执行，显式清一次避免浮动窗口残留。
        prevPageView.endSelectionMagnifier()
        curPageView.endSelectionMagnifier()
        nextPageView.endSelectionMagnifier()
        prevPageRightView.endSelectionMagnifier()
        curPageRightView.endSelectionMagnifier()
        nextPageRightView.endSelectionMagnifier()
        contentSelection = null
        contentSelectionDragActive = false
        contentSelectionHandoffPending = false
        pendingContentSelectionTurn = null
        bookmarkPullTracker.reset()
        rvPointerStreamActive = false
        rvBoundaryGestureSuppressed = false
        cancelBookEndPull()
        rvSystemBackGestureCandidate = false
        rvSystemBackGestureSuppressed = false
        ReaderPageTurnPerformance.cancel()
        jumpTimeoutRunnable?.let(::removeCallbacks)
        jumpTimeoutRunnable = null
        jumpGenerationGate.clear()
        animationController.abortAnim()
        (animationController as? CurlPageAnim)?.destroy()
        curlTurnSequencer.destroy()
        slotManager.destroy()
        // 只有自己创建的 engine 才清缓存；外部传入的由 ViewModel 保活，供重入命中
        if (ownsLayoutEngine) layoutEngine.invalidateAll()
    }

    // ── 内部方法 ──

    private fun startTapAnimation(dir: PageAnimationController.Direction) {
        if (isJumpSettling) return
        finishRunningPageTurnForNewInput()
        when (val ctrl = animationController) {
            is SlidePageAnim -> ctrl.startFromTap(dir)
            is ScrollPageAnim -> ctrl.startFromTap(dir)
            is FadePageAnim -> ctrl.startFromTap(dir)
            is CurlPageAnim -> ctrl.startFromTap(dir)
            is WavePageAnim -> ctrl.startFromTap(dir)
            is NoPageAnim -> ctrl.startFromTap(dir)
        }
    }

    /** Non-curl animations finalize a committed turn before accepting new input. */
    private fun finishRunningPageTurnForNewInput() {
        val controller = animationController
        if (controller.isRunning) {
            controller.completeRunningFlipForNewInput()
        }
    }

    private fun updateDeferredCurlEvent(event: MotionEvent) {
        rvDeferredCurlLatestX = event.x
        rvDeferredCurlLatestY = event.y
        rvDeferredCurlLatestTime = event.eventTime
        rvDeferredCurlMetaState = event.metaState
    }

    private fun resumeDeferredCurlGestureIfReady(): Boolean {
        val controller = animationController as? CurlPageAnim ?: return false
        if (!rvDeferredCurlGesture || !rvIsHandlingPageGesture || isJumpSettling ||
            controller.isRunning || controller.isDragging
        ) return false
        val direction = rvDeferredCurlDirection
        val pendingDirection = when {
            curlTurnSequencer.pendingSteps > 0 -> PageAnimationController.Direction.NEXT
            curlTurnSequencer.pendingSteps < 0 -> PageAnimationController.Direction.PREV
            else -> PageAnimationController.Direction.NONE
        }
        if (direction == PageAnimationController.Direction.NONE || pendingDirection != direction ||
            !isCurlTargetReady(direction)
        ) return false

        val turn = curlTurnSequencer.pollTurn()
        if (turn.input != CurlTurnInput.SWIPE || turn.direction != direction) {
            curlTurnSequencer.restore(turn)
            return false
        }

        clearCurrentSelection()
        rvDeferredCurlGesture = false
        rvDeferredCurlDirection = PageAnimationController.Direction.NONE
        val down = MotionEvent.obtain(
            rvTouchDownTime,
            rvTouchDownTime,
            MotionEvent.ACTION_DOWN,
            rvTouchStartX,
            rvTouchStartY,
            rvDeferredCurlMetaState
        )
        val move = MotionEvent.obtain(
            rvTouchDownTime,
            rvDeferredCurlLatestTime.coerceAtLeast(rvTouchDownTime),
            MotionEvent.ACTION_MOVE,
            rvDeferredCurlLatestX,
            rvDeferredCurlLatestY,
            rvDeferredCurlMetaState
        )
        try {
            controller.onTouchEvent(down)
            controller.onTouchEvent(move)
        } finally {
            down.recycle()
            move.recycle()
        }
        return true
    }

    private fun deferredCurlGestureCommits(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_UP) return false
        return shouldCommitDeferredCurlGesture(
            deltaX = event.x - rvTouchStartX,
            elapsedMillis = event.eventTime - rvTouchDownTime,
            widthPx = width,
            density = resources.displayMetrics.density,
            direction = rvDeferredCurlDirection,
            reversed = currentWritingMode.isVertical
        )
    }

    private fun requestCurlTurn(direction: PageAnimationController.Direction): Boolean {
        val controller = animationController as? CurlPageAnim ?: return false
        if (direction == PageAnimationController.Direction.NONE) return false
        releaseEndedCurlGestureForProgrammaticTurn(controller)

        if (isJumpSettling) {
            curlTurnSequencer.offerWhileWaiting(
                direction = direction,
                expedited = curlTurnSequencer.pendingSteps != 0,
                pageGeneration = curlPageGeneration
            )
            return true
        }

        if (handoffRunningCurlInput(controller, direction, gestureStartY = null)) return true

        if (curlTurnSequencer.pendingSteps != 0) {
            curlTurnSequencer.offerWhileWaiting(
                direction = direction,
                expedited = true,
                pageGeneration = curlPageGeneration
            )
            drainPendingCurlTurns()
            return true
        }
        if (isCurlTargetReady(direction)) {
            clearCurrentSelection()
            if (controller.startFromTap(direction)) {
                curlTurnSequencer.settling()
                recordCurlTurnIntent(direction, preloaded = true)
                ReaderPageTurnPerformance.markVisualStarted()
                return true
            }
            return retryCurlTurnAfterStartFailure(QueuedCurlTurn(direction))
        }
        if (hasCurlTarget(direction)) {
            recordCurlTurnIntent(direction, preloaded = false)
            curlTurnSequencer.offerWhileWaiting(
                direction = direction,
                pageGeneration = curlPageGeneration
            )
            return true
        }

        curlTurnSequencer.clear()
        return false
    }

    private fun releaseEndedCurlGestureForProgrammaticTurn(controller: CurlPageAnim) {
        if (rvPointerStreamActive) return
        if (rvDeferredCurlGesture) {
            // Its terminal event was routed to another owner; this is an
            // uncommitted swipe, not an accepted keyboard/tap request.
            curlTurnSequencer.cancelNewest(rvDeferredCurlDirection)
        }
        rvIsHandlingPageGesture = false
        rvDeferredCurlGesture = false
        rvDeferredCurlDirection = PageAnimationController.Direction.NONE
        if (controller.isDragging && !controller.isRunning) controller.abortAnim()
    }

    private fun prepareCurlSwipe(direction: PageAnimationController.Direction): Boolean {
        val controller = animationController as? CurlPageAnim ?: return true
        if (direction == PageAnimationController.Direction.NONE) return false
        val gestureStartY = rvTouchStartY
        // A live drag is the newest direct-manipulation intent. Old queued
        // turns must not keep auto-playing after this pointer stream ends.
        curlTurnSequencer.clear()
        if (isJumpSettling) {
            curlTurnSequencer.offerWhileWaiting(
                direction = direction,
                gestureStartY = gestureStartY,
                input = CurlTurnInput.SWIPE,
                expedited = curlTurnSequencer.pendingSteps != 0,
                pageGeneration = curlPageGeneration
            )
            return false
        }
        if (handoffRunningCurlInput(controller, direction, gestureStartY)) {
            return false
        }

        if (curlTurnSequencer.pendingSteps != 0) {
            curlTurnSequencer.offerWhileWaiting(
                direction = direction,
                gestureStartY = gestureStartY,
                input = CurlTurnInput.SWIPE,
                expedited = true,
                pageGeneration = curlPageGeneration
            )
            drainPendingCurlTurns()
            return false
        }
        if (isCurlTargetReady(direction)) {
            curlTurnSequencer.dragging()
            return true
        }
        if (hasCurlTarget(direction)) {
            curlTurnSequencer.offerWhileWaiting(
                direction = direction,
                gestureStartY = gestureStartY,
                input = CurlTurnInput.SWIPE,
                pageGeneration = curlPageGeneration
            )
        } else {
            curlTurnSequencer.clear()
        }
        return false
    }

    /** Returns true when the incoming turn was queued behind an in-flight curl. */
    private fun handoffRunningCurlInput(
        controller: CurlPageAnim,
        direction: PageAnimationController.Direction,
        gestureStartY: Float?
    ): Boolean {
        if (!controller.isRunning) {
            if (controller.isDragging) controller.abortAnim()
            return false
        }
        return when (
            curlRunningInputDisposition(
                if (gestureStartY != null) {
                    controller.completeRunningFlipForGestureHandoff()
                } else {
                    controller.completeRunningFlipForNewInput()
                }
            )
        ) {
            CurlRunningInputDisposition.QUEUE -> {
                curlTurnSequencer.offer(
                    direction = direction,
                    gestureStartY = gestureStartY,
                    input = if (gestureStartY == null) CurlTurnInput.TAP else CurlTurnInput.SWIPE,
                    expedited = true,
                    pageGeneration = curlPageGeneration
                )
                true
            }
            CurlRunningInputDisposition.REEVALUATE -> false
            CurlRunningInputDisposition.ABORT_AND_REEVALUATE -> {
                controller.abortAnim()
                false
            }
        }
    }

    private fun retryCurlTurnAfterStartFailure(
        turn: QueuedCurlTurn
    ): Boolean {
        val direction = turn.direction
        if (hasCurlTarget(direction)) {
            curlTurnSequencer.restore(turn)
            // The target slot may have just been populated and still needs its
            // first layout pass before it can be captured into a curl frame.
            postOnAnimation { drainPendingCurlTurns() }
            return true
        }
        curlTurnSequencer.clear()
        return false
    }

    private fun drainPendingCurlTurns() {
        val controller = animationController as? CurlPageAnim ?: return
        if (isJumpSettling || rvIsHandlingPageGesture || rvDeferredCurlGesture ||
            controller.isRunning || controller.isDragging
        ) return
        val turn = curlTurnSequencer.pollTurn()
        val direction = turn.direction
        if (direction == PageAnimationController.Direction.NONE) {
            curlTurnSequencer.idle()
            return
        }
        if (isCurlTargetReady(direction)) {
            clearCurrentSelection()
            val expedited = turn.expedited || curlTurnSequencer.pendingSteps != 0
            if (controller.startFromTap(direction, turn.gestureStartY, expedited)) {
                curlTurnSequencer.settling()
                recordCurlTurnIntent(direction, preloaded = true)
                ReaderPageTurnPerformance.markVisualStarted()
                return
            }
            retryCurlTurnAfterStartFailure(turn)
            return
        }
        if (hasCurlTarget(direction)) {
            curlTurnSequencer.restore(turn)
        } else {
            curlTurnSequencer.clear()
        }
    }

    private fun isCurlTargetReady(direction: PageAnimationController.Direction): Boolean =
        when (direction) {
            PageAnimationController.Direction.NEXT -> slotManager.getNextSlot().isLoaded
            PageAnimationController.Direction.PREV -> {
                val current = slotManager.getCurSlot()
                !(current.chapterIndex == 0 && current.pageIndex == 0) &&
                    slotManager.getPrevSlot().isLoaded
            }
            PageAnimationController.Direction.NONE -> false
        }

    private fun hasCurlTarget(direction: PageAnimationController.Direction): Boolean =
        when (direction) {
            // A chapter boundary may not have a known page count yet. Keep
            // the curl intent queued while PageSlotManager prepares the next
            // non-empty chapter instead of dropping the gesture as a book end.
            PageAnimationController.Direction.NEXT -> slotManager.hasPotentialNextPage()
            PageAnimationController.Direction.PREV -> {
                val current = slotManager.getCurSlot()
                current.pageIndex > 0 || current.chapterIndex > 0
            }
            PageAnimationController.Direction.NONE -> false
        }

    private fun recordCurlTurnIntent(
        direction: PageAnimationController.Direction,
        preloaded: Boolean
    ) {
        val current = slotManager.getCurSlot()
        val target = when (direction) {
            PageAnimationController.Direction.NEXT -> slotManager.getNextSlot()
            PageAnimationController.Direction.PREV -> slotManager.getPrevSlot()
            PageAnimationController.Direction.NONE -> return
        }
        ReaderPageTurnPerformance.beginIntent(
            preloaded = preloaded,
            crossChapter = target.chapterIndex != current.chapterIndex
        )
    }

    private fun directionForCurlSwipe(deltaX: Float): PageAnimationController.Direction {
        val physicalNext = deltaX < 0f
        val logicalNext = if (currentWritingMode.isVertical) !physicalNext else physicalNext
        return if (logicalNext) {
            PageAnimationController.Direction.NEXT
        } else {
            PageAnimationController.Direction.PREV
        }
    }

    /** Replays a non-curl turn that was accepted while NEXT was still loading. */
    private fun drainPendingPageTurn() {
        if (animationController is CurlPageAnim) return
        val direction = pendingPageTurns.peek()
        if (direction == PageAnimationController.Direction.NONE) return
        if (isJumpSettling) return
        if (animationController.isRunning || animationController.isDragging) {
            // A slot can finish while a rejected gesture is still bouncing
            // back. Re-check on the next frame so the queued turn is not lost
            // when the one-shot slot-ready callback arrives too early.
            postOnAnimation(::drainPendingPageTurn)
            return
        }
        val ready = when (direction) {
            PageAnimationController.Direction.NEXT -> slotManager.getNextSlot().isLoaded
            PageAnimationController.Direction.PREV -> slotManager.getPrevSlot().isLoaded
            PageAnimationController.Direction.NONE -> false
        }
        if (!ready) {
            if (direction == PageAnimationController.Direction.NEXT &&
                slotManager.hasPotentialNextPage()
            ) {
                return
            }
            pendingPageTurns.clear()
            return
        }
        pendingPageTurns.poll()
        if (isPageTurnBlockedAtBoundary(direction)) return
        clearCurrentSelection()
        val target = if (direction == PageAnimationController.Direction.NEXT) {
            slotManager.getNextSlot()
        } else {
            slotManager.getPrevSlot()
        }
        val current = slotManager.getCurSlot()
        ReaderPageTurnPerformance.beginIntent(
            preloaded = true,
            crossChapter = target.chapterIndex != current.chapterIndex
        )
        ReaderPageTurnPerformance.markVisualStarted()
        startTapAnimation(direction)
    }

    private fun directionForPageSwipe(
        deltaX: Float,
        deltaY: Float
    ): PageAnimationController.Direction {
        if (animationController is ScrollPageAnim) {
            return when {
                deltaY < 0f -> PageAnimationController.Direction.NEXT
                deltaY > 0f -> PageAnimationController.Direction.PREV
                else -> PageAnimationController.Direction.NONE
            }
        }
        return directionForCurlSwipe(deltaX)
    }

    /** Only a settled final page opens the finish page; a running turn is still moving there. */
    private fun canOpenFinishPage(): Boolean {
        if (isJumpSettling) return false
        // Curl keeps its controller alive between turns; other animations must have settled.
        if (animationController !is CurlPageAnim && animationController.isRunning) return false
        return slotManager.isAtBookEnd()
    }

    private fun notifyForwardPastBookEnd() {
        if (canOpenFinishPage()) callbacks?.onForwardPastBookEnd()
    }

    private fun cancelBookEndPull() {
        if (!rvBookEndPulling) return
        rvBookEndPulling = false
        callbacks?.onBookEndPullEnd(true)
    }

    private fun bookEndPullDistance(ev: MotionEvent): Float {
        val delta = if (rvBookEndPullVertical) ev.y - rvTouchStartY else ev.x - rvTouchStartX
        return (delta * rvBookEndPullSign).coerceAtLeast(0f)
    }

    private fun isPageTurnBlockedAtBoundary(
        direction: PageAnimationController.Direction
    ): Boolean {
        val curl = animationController as? CurlPageAnim
        if (curl?.isRunning == true &&
            curl.currentDirection != PageAnimationController.Direction.NONE &&
            curl.currentDirection != direction
        ) {
            // Resolve the request against the page that the committed curl is
            // about to expose. This keeps reverse input usable at either book edge.
            return false
        }
        return when (direction) {
            PageAnimationController.Direction.PREV -> slotManager.isAtBookStart()
            PageAnimationController.Direction.NEXT -> slotManager.isAtBookEnd()
            PageAnimationController.Direction.NONE -> false
        }
    }

    private fun clearCurlTurnIntent() {
        curlTurnSequencer.clear()
        pendingPageTurns.clear()
        rvDeferredCurlGesture = false
        rvIsHandlingPageGesture = false
        rvBoundaryGestureSuppressed = false
        cancelBookEndPull()
    }

    private fun beginJumpSettling(): Long {
        val generation = jumpGenerationGate.begin()
        jumpTimeoutRunnable?.let(::removeCallbacks)
        jumpTimeoutRunnable = Runnable {
            finishJumpSettling(generation, result = null)
        }.also { postDelayed(it, JUMP_SETTLE_TIMEOUT_MS) }
        return generation
    }

    private fun finishJumpSettling(
        generation: Long,
        result: PageSlotManager.CurrentSlotLoadResult?
    ) {
        if (!jumpGenerationGate.resolve(generation)) return
        jumpTimeoutRunnable?.let(::removeCallbacks)
        jumpTimeoutRunnable = null
        val currentSlotReady = slotManager.getCurSlot().isLoaded
        if (!shouldResumeQueuedCurlAfterJump(result, currentSlotReady)) {
            clearCurlTurnIntent()
            animationController.abortAnim()
            return
        }
        // A curl swipe can be queued while the target chapter is settling. The
        // slot-ready callback may have run before this generation was resolved,
        // so explicitly retry the queue after unlocking page turns.
        post(::drainPendingCurlTurns)
    }

    private fun startSearchHighlightAnimationIfReady(chapterIndex: Int) {
        val highlight = searchHighlight ?: return
        if (highlight.chapterIndex != chapterIndex || searchHighlightAnimator?.isRunning == true) return

        searchHighlightAnimator = ValueAnimator.ofInt(0, 180, 0, 180, 0).apply {
            duration = com.huangder.lumibooks.ui.animation.VisualMotion.durationMillis(2_000L)
            addUpdateListener { animator ->
                val alpha = animator.animatedValue as Int
                listOf(
                    prevPageView, curPageView, nextPageView,
                    prevPageRightView, curPageRightView, nextPageRightView
                ).forEach {
                    it.setSearchHighlightAlpha(alpha)
                }
            }
            doOnEnd {
                if (!it.isRunning) {
                    searchHighlight = null
                    slotManager.refreshCurrentHighlights()
                }
            }
            start()
        }
    }

    /** @return Triple(backgroundColor, textColor, accentColor) */
    private fun getThemeColors(theme: String): Triple<Int, Int, Int> {
        return when (theme) {
            "night" -> Triple(0xFF1a1a1a.toInt(), 0xFFCCCCCC.toInt(), 0xFF4A90D9.toInt())
            "sepia_dark" -> Triple(0xFF2b2118.toInt(), 0xFFE8D5BC.toInt(), 0xFFC77826.toInt())
            "green_dark" -> Triple(0xFF142a1a.toInt(), 0xFFC8E6C9.toInt(), 0xFF2E7D32.toInt())
            "sepia" -> Triple(0xFFf5e6d3.toInt(), 0xFF4a3728.toInt(), 0xFFC77826.toInt())
            "green" -> Triple(0xFFe8f5e9.toInt(), 0xFF2e7d32.toInt(), 0xFF2E7D32.toInt())
            else   -> Triple(0xFFFBFBFC.toInt(), 0xFF333333.toInt(), 0xFF007AFF.toInt())
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val layoutWidth = measuredWidth
        val layoutHeight = measuredHeight
        if (currentChapterCount > 0 &&
            (
                !isConfigured ||
                    configuredWidth != layoutWidth ||
                    configuredHeight != layoutHeight ||
                    (currentTwoPageSpreadEnabled && layoutWidth >= 600f * resources.displayMetrics.density && isLandscapeOrNearSquare(layoutWidth, layoutHeight)) != currentTwoPageSpread
                )
        ) {
            configure(
                fontSizePx = currentFontSizePx,
                theme = currentTheme,
                chapterCount = currentChapterCount,
                startChapter = pendingStartChapter,
                startPage = pendingStartPage,
                lineHeightMult = currentLineHeightMult,
                letterSpacingDp = currentLetterSpacingDp,
                textAlignment = currentTextAlignment,
                fontType = currentFontType,
                customFontPath = currentCustomFontPath,
                marginLeftDp = currentMarginLeftDp,
                marginRightDp = currentMarginRightDp,
                marginTopDp = currentMarginTopDp,
                marginBottomDp = currentMarginBottomDp,
                topOverlayInsetDp = currentTopOverlayInsetDp,
                bottomOverlayInsetDp = currentBottomOverlayInsetDp,
                paragraphSpacingDp = currentParagraphSpacingDp,
                firstLineIndent = currentFirstLineIndent,
                bodyFontWeight = currentBodyFontWeight,
                bionicReadingEnabled = currentBionicReadingEnabled,
                pageBottomAligned = currentPageBottomAligned,
                useDisplayDensityForSpans = currentUseDisplayDensityForSpans,
                writingMode = currentWritingMode,
                twoPageSpread = currentTwoPageSpreadEnabled,
                width = layoutWidth,
                height = layoutHeight,
                previewTypography = typographyPreviewActive
            )
            // configure updates the half-page LayoutParams. Measure them in this
            // pass: requesting another layout from onLayout can be swallowed by
            // AndroidView, leaving full-width left pages and zero-width right pages.
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    // ── 选区工具方法 ──

    /**
     * 获取当前页选区的完整信息（供 Compose 层自定义菜单使用）。
     * @return null 表示当前无选区
     */
    fun getSelectionInfo(sourceView: PageContentView? = null): SelectionInfo? {
        // 跨页选区由 ReadView 自持，优先返回它；与系统选区互斥。
        if (contentSelection != null) return buildOwnedSelectionInfo()
        val pageView = sourceView ?: slotManager.getPrimaryContentView()
        val tv = pageView.textView
        val spannable = tv.text as? android.text.Spannable ?: return null
        val selStart = android.text.Selection.getSelectionStart(spannable)
        val selEnd = android.text.Selection.getSelectionEnd(spannable)
        if (selStart < 0 || selEnd <= selStart) return null

        val text = spannable.toString().substring(selStart, selEnd)
        val slot = slotManager.getSlotForView(pageView) ?: return null
        val chapterIdx = slot.chapterIndex
        val chapterStartOffset = pageView.chapterStartOffset
        if (currentWritingMode.isVertical) {
            val (firstBounds, lastBounds) = pageView.getVerticalSelectionBounds() ?: return null
            return SelectionInfo(
                selectedText = text,
                chapterIndex = chapterIdx,
                chapterStartOffset = chapterStartOffset,
                pageStart = selStart,
                pageEnd = selEnd,
                selTopY = minOf(firstBounds.top, lastBounds.top),
                selBottomY = maxOf(firstBounds.bottom, lastBounds.bottom),
                selStartX = firstBounds.centerX,
                selEndX = lastBounds.centerX
            )
        }
        val layout = tv.layout ?: return null
        val startLine = layout.getLineForOffset(selStart)
        val endLine = layout.getLineForOffset(selEnd.coerceAtMost(spannable.length - 1))
        val pageOffsetY = pageView.getPageVerticalOffset()
        val topY = (tv.top + tv.paddingTop + layout.getLineTop(startLine)).toFloat() + pageOffsetY
        val bottomY = (tv.top + tv.paddingTop + layout.getLineBottom(endLine)).toFloat() + pageOffsetY
        // 双页模式下右半页视图位于父容器右半区，需要加上半页偏移，
        // 选区菜单/手柄坐标才能对齐屏幕。
        val viewOffsetX = pageView.left.toFloat()
        val startHorizontal = (tv as? RoundedHighlightTextView)?.readerHorizontalPosition(selStart)
            ?: layout.getPrimaryHorizontal(selStart)
        val endHorizontal = (tv as? RoundedHighlightTextView)?.readerHorizontalPosition(selEnd, trailing = true)
            ?: layout.getPrimaryHorizontal(selEnd)
        val startX = tv.left + tv.paddingLeft + startHorizontal + viewOffsetX
        val endX = tv.left + tv.paddingLeft + endHorizontal + viewOffsetX

        return SelectionInfo(
            selectedText = text,
            chapterIndex = chapterIdx,
            chapterStartOffset = chapterStartOffset,
            pageStart = selStart,
            pageEnd = selEnd,
            selTopY = topY,
            selBottomY = bottomY,
            selStartX = startX,
            selEndX = endX
        )
    }

    /** 清除当前页的选区与自持跨页选区 */
    private fun clearCurrentSelection() {
        curPageView.clearSelection()
        curPageRightView.clearSelection()
        clearReaderSelection()
    }

    // ── 跨页自持选区 ──

    /** 是否存在由 ReadView 自持的跨页选区（此时系统选区已退场）。 */
    fun hasActiveReaderSelection(): Boolean = contentSelection?.isEmpty == false

    /** 清除自持跨页选区（含瞬态高亮），并通知上层收起选区菜单。 */
    fun clearReaderSelection() {
        initialSelectionExtension = null
        if (contentSelection == null && !contentSelectionHandoffPending && !contentSelectionDragActive) {
            pendingContentSelectionTurn = null
            return
        }
        contentSelection = null
        contentSelectionDragActive = false
        contentSelectionHandoffPending = false
        contentSelectionEdgeArmed = true
        contentSelectionNoTargetNotified = false
        pendingContentSelectionTurn = null
        applyReaderSelectionToPages()
        callbacks?.onReaderSelectionCleared()
        invalidate()
    }

    /** Clear native text selections on every page slot and any cross-page selection. */
    fun clearActiveTextSelection() {
        clearReaderSelection()
        contentSelectionViews().forEach(PageContentView::clearSelection)
        invalidate()
    }

    /**
     * 回退入口：不改用手柄越界触发时，由选择菜单的「继续选到下一页/上一页」调用。
     * 与边缘触发共用同一套自持选区内核。
     */
    fun beginReaderSelectionExtension(direction: ReaderSelectionDirection): Boolean {
        if (contentSelection != null || contentSelectionHandoffPending || isJumpSettling) return false
        if (!isContentSelectionSupported()) return false
        val view = contentSelectionViews().firstOrNull { it.getSelectionRange() != null } ?: return false
        val slot = slotManager.getSlotForView(view) ?: return false
        val chapterIndex = chapterIndexForSpreadView(slot, view)
        val range = view.getSelectionRange() ?: return false
        val chapterText = slotManager.cachedChapterText(chapterIndex) ?: return false
        val selectionStart = view.chapterStartOffset + range.first
        val selectionEnd = view.chapterStartOffset + range.second
        val targetSlot = contentSelectionTargetSlot(direction)
        if (!ReaderContentSelectionRules.canExtendWithinChapter(targetSlot.chapterIndex, chapterIndex) ||
            !targetSlot.isLoaded
        ) {
            notifyContentSelectionBoundaryReached()
            return false
        }

        endNativeSelectionOnAllPages()
        contentSelection = ReaderContentSelection(
            chapterIndex = chapterIndex,
            chapterLength = chapterText.length,
            anchor = if (direction == ReaderSelectionDirection.NEXT) selectionStart else selectionEnd,
            focus = if (direction == ReaderSelectionDirection.NEXT) selectionEnd else selectionStart
        )
        if (!performContentSelectionTurn(direction)) {
            contentSelection = null
            applyReaderSelectionToPages()
            return false
        }
        contentSelectionDragActive = false
        applyReaderSelectionToPages()
        callbacks?.onReaderSelectionCrossPageExtended()
        notifyReaderSelectionChanged()
        invalidate()
        return true
    }

    private fun isContentSelectionSupported(): Boolean =
        !currentTwoPageSpread && !currentWritingMode.isVertical

    private fun contentSelectionViews(): List<PageContentView> = listOf(
        prevPageView, curPageView, nextPageView,
        prevPageRightView, curPageRightView, nextPageRightView
    )

    private fun endNativeSelectionOnAllPages() {
        // 只处理真正持有选区的页面，避免向没有手势的 TextView 派发多余的 CANCEL。
        contentSelectionViews().forEach { view ->
            if (view.getSelectionRange() != null) view.endNativeSelection()
        }
    }

    private fun contentSelectionTargetSlot(direction: ReaderSelectionDirection): SlotState =
        if (direction == ReaderSelectionDirection.NEXT) {
            slotManager.getNextSlot()
        } else {
            slotManager.getPrevSlot()
        }

    /**
     * 系统选区手柄被拖出页边界：让系统选区安全退场，把选区所有权交回 ReadView，
     * 再无动画翻页并在新页延续选区。
     *
     * 顺序至关重要：旧方案在系统手柄仍挂在旧页 TextView 上时翻页，槽位轮转后
     * 手柄会用失效 Layout 计算偏移，写出越界选区并崩溃。
     */
    private fun handleHandleDragBeyondEdge(direction: Int, draggingStartHandle: Boolean) {
        if (contentSelection != null || contentSelectionHandoffPending) return
        if (isJumpSettling || !isContentSelectionSupported()) return
        val target =
            if (direction > 0) ReaderSelectionDirection.NEXT else ReaderSelectionDirection.PREV
        val view = contentSelectionViews().firstOrNull { it.getSelectionRange() != null } ?: return
        val slot = slotManager.getSlotForView(view) ?: return
        val chapterIndex = chapterIndexForSpreadView(slot, view)
        val range = view.getSelectionRange() ?: return
        val chapterText = slotManager.cachedChapterText(chapterIndex) ?: return
        val targetSlot = contentSelectionTargetSlot(target)
        if (!ReaderContentSelectionRules.canExtendWithinChapter(targetSlot.chapterIndex, chapterIndex) ||
            !targetSlot.isLoaded
        ) {
            // 章边界（限单章）或目标页未就绪：不动选区，让系统选区停在原处。
            notifyContentSelectionBoundaryReached()
            return
        }

        val selectionStart = view.chapterStartOffset + range.first
        val selectionEnd = view.chapterStartOffset + range.second
        // anchor 固定不动，focus 是被手指拖动的另一端
        contentSelection = ReaderContentSelection(
            chapterIndex = chapterIndex,
            chapterLength = chapterText.length,
            anchor = if (draggingStartHandle) selectionEnd else selectionStart,
            focus = if (draggingStartHandle) selectionStart else selectionEnd
        )
        contentSelectionHandoffStartHandle = draggingStartHandle
        contentSelectionHandoffPending = true
        contentSelectionDragActive = true
        contentSelectionNoTargetNotified = false

        // 1) 先把系统选区/手柄彻底收掉，避免它在轮转后的页面上继续写选区
        endNativeSelectionOnAllPages()
        // 2) 无动画翻页，并把焦点吸附到新页对应端（新页首个字符）
        if (!performContentSelectionTurn(target)) {
            // 极端情况（翻页前目标页被回收）：整体退回，不进入自持选区
            contentSelection = null
            contentSelectionHandoffPending = false
            contentSelectionDragActive = false
            applyReaderSelectionToPages()
            return
        }
        // 3) 立即渲染瞬态选区：上一页保留属于自己的那一段，新页接上
        applyReaderSelectionToPages()
        // 4) 下一帧把触摸流交回 ReadView：清掉 disallow，让 onInterceptTouchEvent 生效
        super.requestDisallowInterceptTouchEvent(false)
        contentSelectionEdgeArmed = false
        callbacks?.onReaderSelectionCrossPageExtended()
        invalidate()
    }

    private fun notifyContentSelectionBoundaryReached() {
        if (contentSelectionNoTargetNotified) return
        contentSelectionNoTargetNotified = true
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
    }

    /**
     * 无动画翻页到相邻页，并把选区焦点吸附到目标页对应端。
     * 限单章：目标页不在同一章时返回 false，选区停在章边界。
     */
    private fun performContentSelectionTurn(direction: ReaderSelectionDirection): Boolean {
        val selection = contentSelection ?: return false
        val target = contentSelectionTargetSlot(direction)
        if (!ReaderContentSelectionRules.canExtendWithinChapter(target.chapterIndex, selection.chapterIndex)) {
            return false
        }
        if (!target.isLoaded) {
            pendingContentSelectionTurn = direction
            return false
        }
        pendingPageChangeOrigin = TtsPageChangeOrigin.USER
        when (direction) {
            ReaderSelectionDirection.NEXT -> slotManager.shiftForward()
            ReaderSelectionDirection.PREV -> slotManager.shiftBackward()
        }
        val pageView = slotManager.getPrimaryContentView()
        val pageStart = pageView.chapterStartOffset
        val pageEnd = pageStart + (pageView.textView.text?.length ?: 0)
        val focus = ReaderContentSelectionRules.focusOffsetForDirection(
            direction = direction,
            targetPageStart = pageStart,
            targetPageEnd = pageEnd
        )
        contentSelection = selection.moveFocus(focus)
        return true
    }

    /** 目标页在翻页前未就绪：等它就绪后补翻一次（不做乐观翻页）。 */
    private fun drainPendingContentSelectionTurn() {
        val direction = pendingContentSelectionTurn ?: return
        val selection = contentSelection ?: run {
            pendingContentSelectionTurn = null
            return
        }
        val target = contentSelectionTargetSlot(direction)
        if (!ReaderContentSelectionRules.canExtendWithinChapter(target.chapterIndex, selection.chapterIndex)) {
            pendingContentSelectionTurn = null
            return
        }
        if (!target.isLoaded) return
        pendingContentSelectionTurn = null
        if (performContentSelectionTurn(direction)) {
            applyReaderSelectionToPages()
            if (!contentSelectionDragActive) notifyReaderSelectionChanged()
            invalidate()
        }
    }

    /** 手指移动时更新选区焦点（章节级偏移）。 */
    private fun updateContentSelectionFocus(x: Float, y: Float) {
        val selection = contentSelection ?: return
        val pageView = slotManager.getPrimaryContentView()
        // 只在手指落回正文里时跟随；手指停在页底留白/页外时不自动延伸到页尾，
        // 终点交给用户单击指定（见 applyContentSelectionTapTarget）。
        val offset = pageView.characterOffsetAt(x - pageView.left, y - pageView.top) ?: return
        if (offset == selection.focus) return
        contentSelection = selection.moveFocus(offset)
    }

    /**
     * 自持跨页选区期间单击指定选区终点。
     *
     * 这是翻页后的主要交互：翻到新页后不必去抓手柄，直接点目标结尾即可。
     * 点在本页留白/页底时钳制到本页末尾。
     *
     * @return true 表示这一下点击已被选区消费（不再切菜单、不再翻页）
     */
    private fun applyContentSelectionTapTarget(x: Float, y: Float): Boolean {
        val selection = contentSelection ?: return false
        val pageView = slotManager.getPrimaryContentView()
        val offset = pageView.clampedCharacterOffsetAt(x - pageView.left, y - pageView.top)
            ?: return false
        contentSelection = selection.moveFocus(offset)
        contentSelectionEdgeArmed = false
        applyReaderSelectionToPages()
        notifyReaderSelectionChanged()
        invalidate()
        return true
    }

    /**
     * 手指越出正文区时翻页继续选择。
     * 每翻一页后需要手指先回到正文区（带滞后余量）才允许再次触发，避免连翻。
     */
    private fun maybeTurnContentSelectionAtEdge(y: Float) {
        val selection = contentSelection ?: return
        if (isJumpSettling) return
        val pageView = slotManager.getPrimaryContentView()
        val tv = pageView.textView
        val density = resources.displayMetrics.density
        val threshold = CONTENT_SELECTION_EDGE_THRESHOLD_DP * density
        val contentTop = pageView.top + tv.top + tv.totalPaddingTop.toFloat()
        val contentBottom =
            pageView.top + tv.top + tv.height - tv.totalPaddingBottom.toFloat()
        val beyondTop = y < contentTop - threshold
        val beyondBottom = y > contentBottom + threshold
        val rearmMargin = CONTENT_SELECTION_EDGE_REARM_DP * density
        if (!beyondTop && !beyondBottom) {
            // 手指回到正文里：允许再次拖到页边翻下一页。
            if (y > contentTop + rearmMargin && y < contentBottom - rearmMargin) {
                contentSelectionEdgeArmed = true
            }
            return
        }
        // 翻过一页后必须先回正文再拖出去，避免手指停在页边时连翻；
        // 新页的终点也可以直接单击指定（见 applyContentSelectionTapTarget）。
        if (!contentSelectionEdgeArmed) return
        val direction = ReaderContentSelectionRules.directionForEdge(beyondTop, beyondBottom) ?: return
        val target = contentSelectionTargetSlot(direction)
        if (!ReaderContentSelectionRules.canExtendWithinChapter(target.chapterIndex, selection.chapterIndex) ||
            !target.isLoaded
        ) {
            notifyContentSelectionBoundaryReached()
            return
        }
        if (performContentSelectionTurn(direction)) {
            contentSelectionEdgeArmed = false
        }
    }

    /** 自持选区期间 ReadView 独占手势流。 */
    private fun handleContentSelectionDragTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                contentSelectionEdgeArmed = true
                contentSelectionNoTargetNotified = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                updateContentSelectionFocus(event.x, event.y)
                maybeTurnContentSelectionAtEdge(event.y)
                applyReaderSelectionToPages()
                postInvalidateOnAnimation()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                finishContentSelectionDrag()
                return true
            }
        }
        return true
    }

    /** 抓手柄：被抓住的那一端成为"焦点端"（随手指移动），另一端作锚点。 */
    private fun grabContentSelectionHandle(isStartHandle: Boolean) {
        contentSelection = contentSelection?.let { selection ->
            if (isStartHandle) {
                selection.copy(anchor = selection.end, focus = selection.start)
            } else {
                selection.copy(anchor = selection.start, focus = selection.end)
            }
        }
        contentSelectionEdgeArmed = true
        // 拖拽期间选区矩形每帧都在变，先让上层把菜单收起来，松手后再按新坐标弹出。
        callbacks?.onReaderSelectionDragStarted()
    }

    /**
     * 越界交接当帧完成接管：把手指位置立刻映射到新页，手柄就此跟手。
     *
     * @return true 表示这一帧是抬手/取消，拖拽已经在内部收尾
     */
    private fun beginContentSelectionTakeover(ev: MotionEvent): Boolean {
        contentSelectionHandoffPending = false
        contentSelectionDragActive = true
        if (ev.actionMasked == MotionEvent.ACTION_UP ||
            ev.actionMasked == MotionEvent.ACTION_CANCEL
        ) {
            finishContentSelectionDrag()
            return true
        }
        updateContentSelectionFocus(ev.x, ev.y)
        applyReaderSelectionToPages()
        postInvalidateOnAnimation()
        return false
    }

    /** 拖拽收尾：通知上层刷新选区菜单（此时选区仍保留，等用户点按或提交标注）。 */
    private fun finishContentSelectionDrag() {
        contentSelectionDragActive = false
        contentSelectionHandoffPending = false
        contentSelectionEdgeArmed = true
        contentSelectionNoTargetNotified = false
        // 把两端拖到一起（零长度选区）时视为取消，避免菜单停在一个已失效的范围上。
        if (contentSelection?.isEmpty == true) {
            clearReaderSelection()
            return
        }
        applyReaderSelectionToPages()
        notifyReaderSelectionChanged()
        invalidate()
    }

    /** 把当前自持选区（若与某页相交）原位写入各页的瞬态高亮 span。 */
    private fun applyReaderSelectionToPages() {
        val selection = contentSelection
        for (view in contentSelectionViews()) {
            val slot = slotManager.getSlotForView(view) ?: continue
            val chapterIndex = chapterIndexForSpreadView(slot, view)
            val range = contentSelectionRangeOnView(view, chapterIndex, selection)
            view.updateReaderSelection(range?.first, range?.second, contentSelectionColor)
        }
    }

    /** 返回自持选区在本页上的**章节级**偏移区间；无交集时返回 null。 */
    private fun contentSelectionRangeOnView(
        view: PageContentView,
        chapterIndex: Int,
        selection: ReaderContentSelection?
    ): Pair<Int, Int>? {
        if (selection == null || selection.isEmpty || chapterIndex != selection.chapterIndex) return null
        val length = view.textView.text?.length ?: 0
        if (length <= 0) return null
        val pageStart = view.chapterStartOffset
        val pageEnd = pageStart + length
        val start = maxOf(selection.start, pageStart)
        val end = minOf(selection.end, pageEnd)
        return if (end > start) start to end else null
    }

    private fun notifyReaderSelectionChanged() {
        val info = buildOwnedSelectionInfo() ?: return
        callbacks?.onReaderSelectionChanged(info)
    }

    /** 自持选区的完整快照（章节级范围 + 当前可见页的选区矩形）。 */
    private fun buildOwnedSelectionInfo(): SelectionInfo? {
        val selection = contentSelection?.takeIf { !it.isEmpty } ?: return null
        val chapterText = slotManager.cachedChapterText(selection.chapterIndex) ?: return null
        val rawText = selection.selectedText(chapterText)
        val selectedText = if (currentChineseMode == "original") {
            rawText
        } else {
            ChineseConverter.convert(rawText, currentChineseMode)
        }
        val rect = contentSelectionRect(selection)
        return SelectionInfo(
            selectedText = selectedText,
            chapterIndex = selection.chapterIndex,
            // 自持选区的 pageStart/pageEnd 直接是章节偏移；调用方应使用 startPosition/endPosition。
            chapterStartOffset = 0,
            pageStart = selection.start,
            pageEnd = selection.end,
            selTopY = rect.first,
            selBottomY = rect.second,
            selStartX = rect.third,
            selEndX = rect.fourth,
            startPosition = selection.start,
            endPosition = selection.end,
            owned = true
        )
    }

    /** 当前可见页上的选区矩形（px），用于选区菜单定位；选区不在当前页时退回页面中部。 */
    private fun contentSelectionRect(selection: ReaderContentSelection): Quadruple<Float, Float, Float, Float> {
        val pageView = slotManager.getPrimaryContentView()
        val tv = pageView.textView
        val length = tv.text?.length ?: 0
        val layout = tv.layout
        val localStart = (selection.start - pageView.chapterStartOffset).coerceIn(0, length)
        val localEnd = (selection.end - pageView.chapterStartOffset).coerceIn(0, length)
        if (layout == null || length <= 0 || localEnd <= localStart) {
            val centerY = pageView.top + height * 0.3f
            return Quadruple(centerY, centerY + height * 0.1f, width * 0.2f, width * 0.8f)
        }
        val pageOffsetY = pageView.getPageVerticalOffset()
        val topY = (pageView.top + tv.top + tv.totalPaddingTop + layout.getLineTop(
            layout.getLineForOffset(localStart)
        )).toFloat() + pageOffsetY
        val bottomY = (pageView.top + tv.top + tv.totalPaddingTop + layout.getLineBottom(
            layout.getLineForOffset((localEnd - 1).coerceAtLeast(0))
        )).toFloat() + pageOffsetY
        val viewOffsetX = pageView.left.toFloat()
        val startHorizontal = (tv as? RoundedHighlightTextView)?.readerHorizontalPosition(localStart)
            ?: layout.getPrimaryHorizontal(localStart)
        val endHorizontal = (tv as? RoundedHighlightTextView)
            ?.readerHorizontalPosition(localEnd.coerceAtMost(length), trailing = true)
            ?: layout.getPrimaryHorizontal(localEnd.coerceAtMost(length - 1))
        val startX = tv.left + tv.totalPaddingLeft + startHorizontal + viewOffsetX
        val endX = tv.left + tv.totalPaddingLeft + endHorizontal + viewOffsetX
        return Quadruple(topY, bottomY, minOf(startX, endX), maxOf(startX, endX))
    }

    /**
     * 自持选区手柄的屏幕坐标：只绘制/命中落在当前可见页上的端点。
     * start 端用 trailing=false，end 端用 trailing=true，与系统手柄几何一致。
     */
    private fun contentSelectionHandlePositions(
        selection: ReaderContentSelection
    ): List<Pair<Boolean, PointF>> {
        val result = mutableListOf<Pair<Boolean, PointF>>()
        val pageView = slotManager.getPrimaryContentView()
        if (pageView.textView.text.isNullOrEmpty()) return result
        fun add(endpoint: Int, trailing: Boolean, isStart: Boolean) {
            val point = pageView.readerSelectionHandlePosition(endpoint, trailing) ?: return
            result += isStart to PointF(pageView.left + point.x, pageView.top + point.y)
        }
        add(selection.start, false, true)
        add(selection.end, true, false)
        return result
    }

    /** @return true=起始手柄，false=结束手柄，null=没有命中手柄 */
    private fun contentSelectionHandleHit(x: Float, y: Float): Boolean? {
        val selection = contentSelection ?: return null
        val radius = CONTENT_SELECTION_HANDLE_HIT_RADIUS_DP * resources.displayMetrics.density
        contentSelectionHandlePositions(selection).forEach { (isStart, point) ->
            if (abs(x - point.x) <= radius && abs(y - point.y) <= radius) return isStart
        }
        return null
    }

    private fun drawContentSelectionHandles(canvas: android.graphics.Canvas) {
        val selection = contentSelection ?: return
        if (contentSelectionHandleColor ushr 24 == 0) return
        val positions = contentSelectionHandlePositions(selection)
        if (positions.isEmpty()) return
        val density = resources.displayMetrics.density
        val radius = 8f * density
        contentSelectionHandlePaint.color = contentSelectionHandleColor
        positions.forEach { (_, point) ->
            canvas.drawRect(
                point.x - 1.5f,
                point.y - radius + 2f * density,
                point.x + 1.5f,
                point.y,
                contentSelectionHandlePaint
            )
            canvas.drawCircle(point.x, point.y, radius, contentSelectionHandlePaint)
        }
    }

    /**
     * 在每次文本设置后注册 SpanWatcher，检测选区变化。
     * 因为 setPageContent 创建新的 SpannableStringBuilder，旧 watcher 会丢失。
     */
    private fun setupSelectionWatcher(pageView: PageContentView) {
        var installedWatcher: android.text.SpanWatcher? = null
        pageView.onTextSet = { sp ->
            installedWatcher?.let { old ->
                sp.getSpans(0, sp.length, android.text.SpanWatcher::class.java)
                    .filter { it === old }
                    .forEach(sp::removeSpan)
            }
            val watcher = object : android.text.SpanWatcher {
                private fun checkSelection(s: android.text.Spannable) {
                    val start = android.text.Selection.getSelectionStart(s)
                    val end = android.text.Selection.getSelectionEnd(s)
                    if (start >= 0 && end > start) {
                        // 新的系统选区意味着用户重新开始选词：自持跨页选区让位。
                        if (contentSelection != null) clearReaderSelection()
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            callbacks?.onSelectionStarted(pageView)
                        }
                    }
                }
                override fun onSpanChanged(s: android.text.Spannable, what: Any, ostart: Int, oend: Int, nstart: Int, nend: Int) {
                    if (what === android.text.Selection.SELECTION_START || what === android.text.Selection.SELECTION_END) {
                        checkSelection(s)
                    }
                }
                override fun onSpanAdded(s: android.text.Spannable, what: Any, start: Int, end: Int) {
                    if (what === android.text.Selection.SELECTION_START || what === android.text.Selection.SELECTION_END) {
                        checkSelection(s)
                    }
                }
                override fun onSpanRemoved(s: android.text.Spannable, what: Any, start: Int, end: Int) {}
            }
            installedWatcher = watcher
            sp.setSpan(watcher, 0, sp.length, android.text.Spannable.SPAN_INCLUSIVE_INCLUSIVE)
        }
    }

}

/** 简单的四元组（避免依赖 kotlin Pair 的三元组包装） */
data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
