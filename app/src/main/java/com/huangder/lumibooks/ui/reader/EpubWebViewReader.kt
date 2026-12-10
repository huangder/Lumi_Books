package com.huangder.lumibooks.ui.reader
import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import com.huangder.lumibooks.domain.model.LongPressSelectionRange

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.ActionMode
import android.view.ContextMenu
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import android.webkit.WebResourceResponse
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import com.huangder.lumibooks.ui.animation.VisualMotion
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.huangder.lumibooks.util.ChineseConverter
import com.huangder.lumibooks.util.epub.BookRenderSession
import com.huangder.lumibooks.util.epub.EpubRenderSession
import com.huangder.lumibooks.util.epub.EpubPageProgressionDirection
import com.huangder.lumibooks.util.epub.EpubLocator
import com.huangder.lumibooks.util.epub.EpubRenditionLayout
import com.huangder.lumibooks.util.diagnostics.DiagnosticLevel
import com.huangder.lumibooks.util.diagnostics.DiagnosticLoggerRegistry
import com.huangder.lumibooks.util.performance.EpubTurnTrace
import org.json.JSONArray
import org.json.JSONObject
import com.huangder.lumibooks.domain.model.Note
import com.huangder.lumibooks.domain.model.HighlightRule
import com.huangder.lumibooks.domain.model.ReaderControl
import com.huangder.lumibooks.domain.model.ReaderEdgeTapAction
import com.huangder.lumibooks.domain.model.ReaderEdgeTapMode
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.domain.model.ReaderPunctuationWidth
import com.huangder.lumibooks.domain.model.ReaderThemeSettings
import com.huangder.lumibooks.ui.reader.engine.ReaderAnnotationStyle
import com.huangder.lumibooks.ui.reader.engine.TtsHighlightAppearance
import com.huangder.lumibooks.tts.TtsHighlightStyle
import com.huangder.lumibooks.highlight.RuleStyleJson
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume
import kotlin.math.abs

private const val EPUB_ALLOWED_ORIGIN = "https://appassets.androidplatform.net"
private const val EPUB_INITIAL_PAGE_READY_TIMEOUT_MS = 8_000L
/** 50 ms apart: the speculative page stops waiting after about three seconds. */
private const val EPUB_WARM_RETRY_LIMIT = 60

internal class EpubContentWebView(context: android.content.Context) : WebView(context) {
    private val readerSelectionHandles = WebViewSelectionHandles(this) { start, x, y ->
        evaluateJavascript("window.LumiReader&&window.LumiReader.moveSelectionHandle($start,$x,$y)", null)
    }

    internal fun updateReaderSelectionHandles(payload: JSONObject) {
        readerSelectionHandles.update(payload.optJSONObject("handles"),
            payload.optDouble("pixelRatio", resources.displayMetrics.density.toDouble()).toFloat().coerceAtLeast(1f))
    }

    internal fun handleReaderSelectionTouch(event: android.view.MotionEvent): Boolean =
        readerSelectionHandles.onTouch(event)

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean =
        handleReaderSelectionTouch(event) || super.onTouchEvent(event)

    var pageIndexSignature: String = ""
    var footnotePopoverVisible = false
    // Debug-only EpubTurnTrace identity and load clock.
    val traceId = nextTraceId.incrementAndGet()
    var traceLoadStartedAt = 0L
        private set
    @Volatile var traceSubresourceCount = 0
    @Volatile var traceSubresourceNanos = 0L
    var released = false
        private set
    var destroyed = false
        private set
    var configurationFailureReason = EpubInitialLoadFailureReason.READER_SCRIPT_MISSING
    private val configurationUpdates = EpubConfigurationUpdates { script, callback ->
        evaluateJavascript(script) { callback(it) }
    }

    fun evaluateConfiguration(script: String, replaceable: Boolean, callback: (String) -> Unit) {
        if (!released) configurationUpdates.submit(script, replaceable, callback)
    }

    fun beginRelease() {
        if (released) return
        dismissSelectionUi()
        released = true
        pendingRuleHighlights?.cancel()
        footnotePopoverVisible = false
        configurationUpdates.reset()
        documentLifecycle.beginDocument()
        cancelRecoverableLoad()
        pendingDrawCallbacks.clear()
        onInitialLoadTimeout = null
        onAppearanceChanged = null
        animate().cancel()
    }

    override fun destroy() {
        if (destroyed) return
        beginRelease()
        (parent as? android.view.ViewGroup)?.removeView(this)
        super.stopLoading()
        destroyed = true
        super.destroy()
    }

    override fun evaluateJavascript(script: String, resultCallback: android.webkit.ValueCallback<String>?) {
        if (released) return
        super.evaluateJavascript(script) { if (!released) resultCallback?.onReceiveValue(it) }
    }

    override fun stopLoading() {
        pendingRuleHighlights?.cancel()
        if (!released) super.stopLoading()
    }

    private var pendingRuleHighlights: Job? = null

    fun deferForRuleHighlights(
        scope: CoroutineScope,
        rules: State<EpubRuleHighlightCache?>,
        chapter: Int,
        onReady: () -> Unit
    ): Boolean {
        pendingRuleHighlights?.cancel()
        pendingRuleHighlights = null
        val cache = rules.value ?: return false
        if (cache.notes(chapter) != null) return false
        pendingRuleHighlights = scope.launch {
            rules.awaitChapter(chapter)
            pendingRuleHighlights = null
            if (!released) onReady()
        }
        return true
    }

    override fun postVisualStateCallback(requestId: Long, callback: VisualStateCallback) {
        if (released) return
        super.postVisualStateCallback(requestId, object : VisualStateCallback() {
            override fun onComplete(requestId: Long) {
                if (!released) callback.onComplete(requestId)
            }
        })
    }
    var appearanceVersion = 0L
        private set
    var onAppearanceChanged: (() -> Unit)? = null
    private val visualCommands = mutableMapOf<String, String>()

    fun evaluateVisualUpdate(key: String, script: String) {
        if (released || visualCommands[key] == script) return
        visualCommands[key] = script
        appearanceVersion++
        evaluateJavascript(script, null)
        onAppearanceChanged?.invoke()
    }

    val documentLifecycle = EpubDocumentLifecycle()
    val initialLoadRecovery = EpubInitialLoadRecovery()
    var documentLoadStartedAt = 0L
    var onInitialLoadTimeout: ((EpubInitialLoadAttempt) -> Unit)? = null
    private var initialLoadTimeout: Runnable? = null
    private var startedInitialLoadAttempt: EpubInitialLoadAttempt? = null
    private var selectionActionMode: ActionMode? = null
    private val hideSelectionToolbar = object : Runnable {
        override fun run() {
            val mode = selectionActionMode ?: return
            mode.hide(2_000L)
            postDelayed(this, 1_000L)
        }
    }
    private data class PendingDrawCallback(
        var remainingDraws: Int,
        val callback: () -> Unit
    )

    private val pendingDrawCallbacks = mutableListOf<PendingDrawCallback>()
    val hasPendingDrawCallbacks: Boolean get() = pendingDrawCallbacks.isNotEmpty()

    override fun loadUrl(url: String) {
        if (released) return
        pendingRuleHighlights?.cancel()
        if (EpubTurnTrace.enabled) {
            traceLoadStartedAt = SystemClock.uptimeMillis()
            traceSubresourceCount = 0
            traceSubresourceNanos = 0L
        }
        readerSelectionHandles.clear()
        footnotePopoverVisible = false
        configurationUpdates.reset()
        // Invalidate queued compositor callbacks immediately, before onPageStarted.
        documentLifecycle.beginDocument()
        pendingDrawCallbacks.clear()
        visualCommands.clear()
        appearanceVersion++
        super.loadUrl(url)
    }

    fun beginRecoverableLoad(chapterIndex: Int, url: String) {
        val attempt = initialLoadRecovery.begin(chapterIndex)
        startedInitialLoadAttempt = null
        loadUrl(url)
        scheduleInitialLoadTimeout(attempt)
    }

    fun retryRecoverableLoad(attempt: EpubInitialLoadAttempt, url: String) {
        if (!initialLoadRecovery.isCurrent(attempt)) return
        startedInitialLoadAttempt = null
        loadUrl(url)
        scheduleInitialLoadTimeout(attempt)
    }

    fun markRecoverableLoadStarted() {
        startedInitialLoadAttempt = initialLoadRecovery.current()
    }

    fun currentStartedRecoverableLoad(chapterIndex: Int? = null): EpubInitialLoadAttempt? =
        startedInitialLoadAttempt?.takeIf { attempt ->
            initialLoadRecovery.isCurrent(attempt) &&
                (chapterIndex == null || attempt.chapterIndex == chapterIndex)
        }

    fun consumeInitialLoadFailure(
        attempt: EpubInitialLoadAttempt
    ): EpubInitialLoadRecoveryAction {
        val action = initialLoadRecovery.fail(attempt)
        if (action !is EpubInitialLoadRecoveryAction.Ignore) clearInitialLoadTimeout()
        return action
    }

    fun markRecoverableLoadReady(chapterIndex: Int): Boolean {
        val attempt = currentStartedRecoverableLoad(chapterIndex) ?: return false
        if (!initialLoadRecovery.complete(attempt)) return false
        startedInitialLoadAttempt = null
        clearInitialLoadTimeout()
        return true
    }

    fun cancelRecoverableLoad() {
        initialLoadRecovery.cancel()
        startedInitialLoadAttempt = null
        clearInitialLoadTimeout()
    }

    private fun scheduleInitialLoadTimeout(attempt: EpubInitialLoadAttempt) {
        clearInitialLoadTimeout()
        val timeout = Runnable {
            initialLoadTimeout = null
            if (initialLoadRecovery.isCurrent(attempt)) onInitialLoadTimeout?.invoke(attempt)
        }
        initialLoadTimeout = timeout
        postDelayed(timeout, EPUB_INITIAL_PAGE_READY_TIMEOUT_MS)
    }

    private fun clearInitialLoadTimeout() {
        initialLoadTimeout?.let(::removeCallbacks)
        initialLoadTimeout = null
    }

    fun runAfterNextDraw(callback: () -> Unit) {
        runAfterDraws(1, callback)
    }

    fun runAfterDraws(drawCount: Int, callback: () -> Unit) {
        if (released) return
        pendingDrawCallbacks += PendingDrawCallback(drawCount.coerceAtLeast(1), callback)
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        if (released) return
        super.onDraw(canvas)
        readerSelectionHandles.draw(canvas)
        if (pendingDrawCallbacks.isEmpty()) return

        val completed = mutableListOf<() -> Unit>()
        val iterator = pendingDrawCallbacks.iterator()
        while (iterator.hasNext()) {
            val pending = iterator.next()
            pending.remainingDraws -= 1
            if (pending.remainingDraws <= 0) {
                completed += pending.callback
                iterator.remove()
            }
        }
        if (pendingDrawCallbacks.isNotEmpty()) postInvalidateOnAnimation()
        if (completed.isNotEmpty()) post {
            if (!released && isAttachedToWindow) completed.forEach { it() }
        }
    }

    override fun onDetachedFromWindow() {
        readerSelectionHandles.clear()
        pendingDrawCallbacks.clear()
        cancelRecoverableLoad()
        super.onDetachedFromWindow()
    }

    fun hasSelectionUi(): Boolean = selectionActionMode != null || readerSelectionHandles.isVisible

    fun clearTextSelection() {
        dismissSelectionUi()
        clearDocumentSelection(attempt = 0)
    }

    private fun clearDocumentSelection(attempt: Int) {
        if (!isAttachedToWindow) return
        val preservedScrollX = scrollX
        val preservedScrollY = scrollY
        evaluateJavascript(
            "(function(){var wx=window.pageXOffset||0,wy=window.pageYOffset||0;" +
                "var root=document.scrollingElement||document.documentElement||document.body;" +
                "var rx=root?root.scrollLeft:0,ry=root?root.scrollTop:0;" +
                "var s=window.getSelection&&window.getSelection();" +
                "var had=!!(s&&s.rangeCount>0&&!s.isCollapsed);" +
                "if(had){if(s.removeAllRanges)s.removeAllRanges();else if(s.empty)s.empty();}" +
                "var a=document.activeElement;if(a&&a.blur)a.blur();" +
                "var restore=function(){if(root){root.scrollLeft=rx;root.scrollTop=ry;}" +
                "if(window.scrollTo)window.scrollTo(wx,wy);};restore();" +
                "if(window.requestAnimationFrame)window.requestAnimationFrame(restore);return had;})()"
        ) { result ->
            scrollTo(preservedScrollX, preservedScrollY)
            dismissSelectionUi()
            if (result == "true" && attempt < 2) {
                postDelayed({ clearDocumentSelection(attempt + 1) }, if (attempt == 0) 32L else 96L)
            }
        }
    }

    fun dismissSelectionUi() {
        readerSelectionHandles.clear()
        removeCallbacks(hideSelectionToolbar)
        selectionActionMode?.finish()
        selectionActionMode = null
        clearFocus()
        invalidate()
    }

    override fun startActionMode(callback: ActionMode.Callback): ActionMode? =
        super.startActionMode(hiddenSelectionActionMode(callback), ActionMode.TYPE_PRIMARY)

    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? =
        super.startActionMode(hiddenSelectionActionMode(callback), type)

    override fun showContextMenu(): Boolean = false

    override fun showContextMenu(x: Float, y: Float): Boolean = false

    override fun onCreateContextMenu(menu: ContextMenu) = Unit

    private fun hiddenSelectionActionMode(delegate: ActionMode.Callback) =
        object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                val created = delegate.onCreateActionMode(mode, menu)
                menu.clear()
                if (created) {
                    selectionActionMode = mode
                    // Android caps hide duration. Renew it while keeping selection handles.
                    mode.hide(2_000L)
                    removeCallbacks(hideSelectionToolbar)
                    post(hideSelectionToolbar)
                }
                return created
            }

            override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
                delegate.onPrepareActionMode(mode, menu)
                menu.clear()
                mode.hide(2_000L)
                return true
            }

            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean = false

            override fun onDestroyActionMode(mode: ActionMode) {
                if (selectionActionMode === mode) {
                    selectionActionMode = null
                    removeCallbacks(hideSelectionToolbar)
                }
                delegate.onDestroyActionMode(mode)
            }
        }

    companion object {
        private val nextTraceId = java.util.concurrent.atomic.AtomicInteger()
    }
}

/** Debug trace for every chapter document load, tagged with the page role it fills. */
private fun traceDocumentLoad(
    view: EpubContentWebView,
    role: Any?,
    chapterIndex: Int,
    reason: String,
    pageIndex: Int? = null
) = EpubTurnTrace.log("doc_load", "wv" to view.traceId, "role" to role, "chapter" to chapterIndex,
    "page" to pageIndex?.let { if (it == Int.MAX_VALUE) "end" else it }, "why" to reason)

/** `key:value,...` with no spaces, so a JS timing object stays one trace token. */
private fun JSONObject.traceToken(): String = keys().asSequence().joinToString(",") { key ->
    "$key:${opt(key)}"
}

internal data class EpubSearchRequest(
    val token: Int,
    val chapterIndex: Int,
    val locator: EpubLocator
)

internal data class EpubLocatorRequest(
    val token: Int,
    val chapterIndex: Int,
    val locatorJson: String
)

internal data class EpubPageRequest(
    val token: Int,
    val chapterIndex: Int,
    val pageIndex: Int,
    val chapterFraction: Float? = null
)

internal fun epubPageTargetMatchesPayload(
    requested: EpubPageTarget,
    actualPageIndex: Int,
    actualPageCount: Int
): Boolean {
    val pageIndex = actualPageIndex.coerceAtLeast(0)
    val pageCount = actualPageCount.coerceAtLeast(1)
    val expectedPage = if (requested.pageIndex == Int.MAX_VALUE) {
        pageCount - 1
    } else {
        requested.pageIndex.coerceAtLeast(0)
    }
    return pageIndex == expectedPage
}

internal fun isEpubPageNotificationCurrent(
    notificationSerial: Long,
    minimumSerial: Long?
): Boolean = minimumSerial == null ||
    (notificationSerial >= 0L && notificationSerial >= minimumSerial)

internal data class EpubSelectionInfo(
    val text: String,
    val startPosition: Int,
    val endPosition: Int,
    val startLocatorJson: String,
    val endLocatorJson: String,
    val centerX: Float,
    val centerY: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val annotationOnly: Boolean = false,
    val chapterIndex: Int? = null,
    val pageIndex: Int? = null
)

internal data class EpubDictionarySelection(
    val startLocatorJson: String,
    val endLocatorJson: String,
    val exact: String
)

private data class EpubPreloadRequest(
    val target: EpubPageTarget,
    val generation: Int,
    val configurationKey: String,
    var retries: Int = 0
) {
    var reportedLayout: Pair<Long, Long>? = null
    var reportedPageCount: Int = 0
}

private data class EpubPreparedPage(
    val requestedTarget: EpubPageTarget,
    val generation: Int,
    val configurationGeneration: Long,
    val layoutRevision: Long,
    val actualTarget: EpubPageTarget,
    val pageCount: Int,
    val pageSerial: Long,
    val locatorJson: String?,
    val reverseAxis: Boolean
)

private data class EpubNavigationInFlight(
    val request: EpubNavigationRequest,
    val view: EpubContentWebView,
    val slot: EpubPageTurnHost.PreloadSlot?,
    val generation: Int,
    val requestedTarget: EpubPageTarget,
    val expectedDocumentUrl: String,
    val startedAtMs: Long,
    var sawReady: Boolean,
    var configurationSubmitted: Boolean = false,
    var destinationApplied: Boolean = false,
    var commitPending: Boolean = false
)

internal data class EpubPageText(
    val chapterIndex: Int,
    val pageIndex: Int,
    val pageCount: Int,
    val text: String,
    val chapterText: String,
    val startCharacterOffset: Int,
    val endCharacterOffset: Int
)

/** Return only annotations belonging to the chapter rendered by a WebView. */
internal fun epubNotesForChapter(
    notes: List<Note>,
    chapterIndex: Int
): List<Note> = notes.filter { it.chapterIndex == chapterIndex }

internal data class EpubTextSpacing(
    val lineHeight: Float = 1.5f,
    val paragraphSpacingDp: Float? = null,
    val firstLineIndent: Float = 2f,
    /** Foreign-language mode: band reserved under every line for glosses (CSS px). */
    val glossBandDp: Float = 0f,
    val pageBottomAligned: Boolean = false
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun EpubWebViewReaderContent(
    session: BookRenderSession,
    twoPageSpread: Boolean = false,
    orientationPrewarm: Boolean = false,
    onSpreadChanged: (EpubSpreadState?) -> Unit = {},
    onFocusedPageChanged: (EpubSpreadPage) -> Unit = {},
    layoutPreviewActive: Boolean = false,
    backgroundPaginationRequested: Boolean = false,
    isChapterIndexed: (Int) -> Boolean = { false },
    imageAdjustments: com.huangder.lumibooks.domain.model.ReaderImageAdjustments = com.huangder.lumibooks.domain.model.ReaderImageAdjustments(),
    chapterIndex: Int,
    nativeCssEnabled: Boolean = false,
    fontSizeSp: Float,
    letterSpacingDp: Float = 0f,
    textSpacing: EpubTextSpacing = EpubTextSpacing(),
    fontType: String,
    fontFilePath: String?,
    customFonts: List<com.huangder.lumibooks.domain.model.CustomFontPreset> = emptyList(),
    bodyFontWeight: Float = 400f,
    textColorOverride: Int?,
    theme: String,
    coverBackgroundColor: Int?,
    /**
     * Base color under the pages when the reader uses its own background
     * (custom preset or custom image). Null keeps the built-in theme colors so
     * day/night/sepia/green stay pixel-identical to before.
     */
    readerBackgroundColorOverride: Int? = null,
    readerBackgroundImagePath: String? = null,
    readerBackgroundImageOpacity: Float = 1f,
    readerBackgroundImageBlurDp: Float = 0f,
    /** Auto-derived text color, applied only where the reader background shows. */
    autoTextColor: Int? = null,
    textAlignment: ReaderTextAlignment = ReaderTextAlignment.NATURAL,
    preservePublisherBackground: Boolean = true,
    /** 整页图片按屏幕比例裁切铺满（默认等比留白）。 */
    imagePageCrop: Boolean = false,
    /** 「原排版」套装：阅读器不参与配色，底色与文字颜色完全交给书籍自己。 */
    publisherPaintOnly: Boolean = false,
    bionicReadingEnabled: Boolean = false,
    chineseMode: String = "original",
    punctuationWidth: ReaderPunctuationWidth = ReaderPunctuationWidth.DEFAULT,
    restoreLocatorJson: String?,
    restoreProgression: Float,
    /** 恢复分数是否为"页尾"语义（书籍原排版按 (pageIndex+1)/totalPages 存档）。 */
    restoreProgressionInclusive: Boolean = false,
    initialFragment: String? = null,
    continuousScroll: Boolean = false,
    pageTransition: String = "slide",
    pageTransitionDurationMs: Int = 260,
    marginTopDp: Float = 0f,
    marginRightDp: Float = 0f,
    marginBottomDp: Float = 0f,
    marginLeftDp: Float = 0f,
    edgeTapMode: ReaderEdgeTapMode = ReaderEdgeTapMode.LEFT_PREVIOUS_RIGHT_NEXT,
    longPressSelectionRange: LongPressSelectionRange = LongPressSelectionRange.DEFAULT,
    annotationStyle: ReaderAnnotationStyle = ReaderAnnotationStyle.DEFAULT,
    notes: List<Note> = emptyList(),
    highlightRules: List<HighlightRule> = emptyList(),
    ruleHighlightsRevision: Long = 0L,
    loadRuleHighlights: suspend (Int, List<HighlightRule>) -> List<Note> = { _, _ -> emptyList() },
    ttsCurrentSentence: TtsSentencePosition? = null,
    ttsFollowEnabled: Boolean = true,
    ttsManualResumeSentence: TtsSentencePosition? = null,
    ttsViewportGeneration: Long? = null,
    onTtsVisibility: (Long, TtsSentencePosition, Boolean) -> Unit = { _, _, _ -> },
    onManualScrollStarted: () -> Unit = {},
    onManualScrollSettled: (Int, Int?) -> Unit = { _, _ -> },
    ttsHighlight: TtsHighlightAppearance = TtsHighlightAppearance.onPaper(Color.WHITE),
    searchRequest: EpubSearchRequest? = null,
    locatorRequest: EpubLocatorRequest? = null,
    pageRequest: EpubPageRequest? = null,
    navigationRequest: EpubNavigationRequest? = null,
    bookFormat: String = "EPUB",
    selectionClearToken: Int = 0,
    dictionarySelection: EpubDictionarySelection? = null,
    selectionMenuVisible: Boolean = false,
    bookmarkPullEnabled: Boolean = true,
    onPageTextProviderReady: ((suspend (chapterIndex: Int, pageIndex: Int) -> EpubPageText?)?) -> Unit,
    onPageTurnHandlerReady: (((direction: Int) -> Boolean)?) -> Unit,
    onReleaseHandlerReady: (((onReleased: () -> Unit) -> Unit)?) -> Unit = {},
    onGlassSnapshotProviderReady: (com.huangder.lumibooks.ui.components.GlassSnapshotProvider?) -> Unit = {},
    onPageChanged: (chapterIndex: Int, pageIndex: Int, pageCount: Int, locatorJson: String?) -> Unit,
    paginationContentIdentity: String = "",
    onPaginationConfigured: (String) -> Unit = {},
    onPageCountConfirmed: (signature: String, chapterIndex: Int, pageCount: Int) -> Unit = { _, _, _ -> },
    onBookmarkPullStart: () -> Unit = {},
    onBookmarkPullProgress: (distancePx: Float, armed: Boolean) -> Unit = { _, _ -> },
    onBookmarkPullFinished: (commit: Boolean) -> Unit = {},
    onCenterTap: () -> Unit,
    onSelectionMenuDismiss: () -> Unit = {},
    onImagePreviewOpen: () -> Unit,
    onChapterTurn: (direction: Int) -> Unit,
    onBookEnd: () -> Unit = {},
    onBookEndPull: (Float) -> Unit = {},
    onBookEndPullEnd: (cancelled: Boolean) -> Unit = {},
    onInternalLink: (chapterIndex: Int, fragment: String?) -> Unit,
    onExternalLink: (href: String) -> Unit,
    onSelection: (EpubSelectionInfo) -> Unit,
    onSelectionCleared: () -> Unit,
    onSearchResolved: (token: Int, found: Boolean) -> Unit,
    onNavigationStage: (operationId: Long, stage: EpubNavigationStage) -> Unit = { _, _ -> },
    onNavigationResult: (EpubNavigationResult) -> Unit = {},
    onRenderUnavailable: (EpubRenderFailure) -> Unit,
    onRendererEngineResolved: (nativeCss: Boolean) -> Unit = {},
    autoScrollRunning: Boolean = false,
    autoScrollSpeed: Float = 1f,
    onAutoScrollEnd: () -> Unit = {},
    onStopAutoScrollReady: ((suspend () -> EpubReadingPosition?)?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ruleScope = rememberCoroutineScope()
    val latestLoadRuleHighlights = rememberUpdatedState(loadRuleHighlights)
    val highlightPalette = ReaderHighlightPalette
    val ruleHighlights = remember(session, highlightRules, ruleHighlightsRevision, customFonts, highlightPalette) {
        val enabled = highlightRules.filter(HighlightRule::enabled)
        if (enabled.isEmpty()) null else EpubRuleHighlightCache(
            scope = ruleScope,
            loadFonts = {
                val fonts = enabled.mapNotNull { it.fontType.takeIf(String::isNotBlank) }.toSet()
                prepareEpubRuleFonts(context, session, fonts, customFonts)
            },
            loadNotes = { chapter ->
                latestLoadRuleHighlights.value(chapter, enabled).map {
                    it.copy(color = resolveReaderHighlightColor(it.color))
                }
            }
        )
    }
    val latestRuleHighlights = rememberUpdatedState(ruleHighlights)
    LaunchedEffect(ruleHighlights, chapterIndex) {
        ruleHighlights?.prepare(chapterIndex)?.await()
        if (chapterIndex + 1 < session.chapterCount) ruleHighlights?.prepare(chapterIndex + 1)
        if (chapterIndex > 0) ruleHighlights?.prepare(chapterIndex - 1)
    }

    val paginationAppearance = EpubSpreadAppearance(
        fontSizeSp, letterSpacingDp, textSpacing, fontType, fontFilePath, customFonts,
        bodyFontWeight, textColorOverride, theme, coverBackgroundColor,
        readerBackgroundColorOverride, readerBackgroundImagePath, readerBackgroundImageOpacity,
        readerBackgroundImageBlurDp, autoTextColor, textAlignment, preservePublisherBackground,
        imagePageCrop, publisherPaintOnly, bionicReadingEnabled, chineseMode,
        marginTopDp, marginRightDp, marginBottomDp, marginLeftDp, longPressSelectionRange, imageAdjustments, punctuationWidth
    )
    if (twoPageSpread && bookFormat == "EPUB" && !continuousScroll) {
        EpubSpreadContent(
            session = session,
            backgroundPreparationEnabled = LocalReaderOpeningComplete.current && !orientationPrewarm,
            layoutPreviewActive = layoutPreviewActive,
            chapterIndex = chapterIndex,
            backgroundPaginationRequested = backgroundPaginationRequested,
            isChapterIndexed = isChapterIndexed,
            appearance = paginationAppearance,
            restoreLocatorJson = restoreLocatorJson,
            restoreProgression = restoreProgression,
            restoreProgressionInclusive = restoreProgressionInclusive,
            initialFragment = initialFragment,
            pageTransition = pageTransition,
            pageTransitionDurationMs = pageTransitionDurationMs,
            edgeTapMode = edgeTapMode,
            notes = notes,
            ruleHighlights = ruleHighlights,
            annotationStyle = annotationStyle,
            ttsCurrentSentence = ttsCurrentSentence,
            ttsHighlight = ttsHighlight,
            ttsFollowEnabled = ttsFollowEnabled,
            searchRequest = searchRequest,
            locatorRequest = locatorRequest,
            pageRequest = pageRequest,
            navigationRequest = navigationRequest,
            selectionClearToken = selectionClearToken,
            dictionarySelection = dictionarySelection,
            selectionMenuVisible = selectionMenuVisible,
            bookmarkPullEnabled = bookmarkPullEnabled,
            paginationContentIdentity = paginationContentIdentity,
            callbacks = EpubSpreadCallbacks(
                onPageChanged, onSpreadChanged, onFocusedPageChanged, onPaginationConfigured,
                onPageCountConfirmed, onNavigationStage, onNavigationResult, onRenderUnavailable,
                onCenterTap, onManualScrollStarted, onSelection, onSelectionCleared,
                onSelectionMenuDismiss, onInternalLink, onExternalLink, onSearchResolved,
                onImagePreviewOpen, onBookmarkPullStart, onBookmarkPullProgress, onBookmarkPullFinished,
                onBookEnd, onBookEndPull, onBookEndPullEnd
            ),
            onPageTextProviderReady = onPageTextProviderReady,
            onPageTurnHandlerReady = onPageTurnHandlerReady,
            onReleaseHandlerReady = onReleaseHandlerReady,
            onGlassSnapshotProviderReady = onGlassSnapshotProviderReady,
            modifier = modifier
        )
        LaunchedEffect(session, chapterIndex) { onRendererEngineResolved(false) }
        return
    }
    val nativeSession = session as? com.huangder.lumibooks.util.epub.EpubRenderSession
    val nativeNotesForChapter = { index: Int -> epubNotesWithRules(notes, ruleHighlights, index) }
    val nativeAllowed = { index: Int ->
        index in 0 until session.chapterCount &&
            nativeEpubDecorationsSupported(nativeNotesForChapter(index), index)
    }
    val nativeRules = rememberUpdatedState(ruleHighlights)
    var promotedNative by remember(session) { mutableStateOf<Pair<Int, com.huangder.lumibooks.util.epub.NativeEpubDocument>?>(null) }
    var nativeHandoff by remember(session) { mutableStateOf<Pair<Int, Bitmap>?>(null) }
    val handedOffChapter = remember(session) { mutableStateOf(-1) }
    val pageTurnHostState = remember(session) { mutableStateOf<EpubPageTurnHost?>(null) }
    LaunchedEffect(session, chapterIndex) {
        if (handedOffChapter.value != chapterIndex) handedOffChapter.value = -1
        if (nativeHandoff?.first != chapterIndex) nativeHandoff = null
        if (promotedNative?.first != chapterIndex) promotedNative = null
    }
    val nativeSettingsSupported = nativeCssEnabled && nativeSession != null && bookFormat == "EPUB" &&
        nativeAllowed(chapterIndex) && (ruleHighlights == null || ruleHighlights.notes(chapterIndex) != null) &&
        handedOffChapter.value != chapterIndex &&
        !continuousScroll && pageTransition in setOf("slide", "curl", "wave", "none") &&
        readerBackgroundImagePath == null && !bionicReadingEnabled && chineseMode == "original" &&
        punctuationWidth == ReaderPunctuationWidth.DEFAULT &&
        textAlignment == ReaderTextAlignment.NATURAL && letterSpacingDp == 0f &&
        !imagePageCrop && imageAdjustments == com.huangder.lumibooks.domain.model.ReaderImageAdjustments()
    LaunchedEffect(session, chapterIndex, nativeCssEnabled, nativeSettingsSupported, continuousScroll, pageTransition,
        readerBackgroundImagePath, bionicReadingEnabled, chineseMode, punctuationWidth, textAlignment, letterSpacingDp, imagePageCrop, imageAdjustments) {
        if (!nativeSettingsSupported) {
            val reasons = buildList {
                if (!nativeCssEnabled) add("experiment disabled")
                if (!nativeEpubDecorationsSupported(epubNotesWithRules(notes, ruleHighlights, chapterIndex), chapterIndex)) add("annotation styles")
                if (nativeSession == null || bookFormat != "EPUB") add("format $bookFormat")
                if (continuousScroll) add("continuous scroll")
                if (pageTransition !in setOf("slide", "curl", "wave", "none")) add("transition $pageTransition")
                if (readerBackgroundImagePath != null) add("background image")
                if (bionicReadingEnabled) add("bionic reading")
                if (chineseMode != "original") add("Chinese conversion $chineseMode")
                if (punctuationWidth != ReaderPunctuationWidth.DEFAULT) add("punctuation width")
                if (textAlignment != ReaderTextAlignment.NATURAL) add("alignment $textAlignment")
                if (letterSpacingDp != 0f) add("letter spacing")
                if (imagePageCrop) add("image crop")
                if (!imageAdjustments.isNeutral) add("image adjustments")
            }
            android.util.Log.i("NativeEpub", "chapter=$chapterIndex engine=WEBVIEW reason=${reasons.joinToString()}")
        }
    }
    val nativeCompilationState by produceState<Pair<Pair<BookRenderSession, Int>, com.huangder.lumibooks.util.epub.NativeEpubCompilation>?>(
        null, session, chapterIndex, nativeSettingsSupported) {
        if (nativeSettingsSupported) value = (session to chapterIndex) to withContext(Dispatchers.IO) {
            val compilation = nativeSession!!.compileNativeChapter(chapterIndex)
                ?: com.huangder.lumibooks.util.epub.NativeEpubCompilation(
                    com.huangder.lumibooks.util.epub.ChapterRenderDecision(com.huangder.lumibooks.util.epub.ChapterRenderEngine.WEBVIEW, "missing source"))
            android.util.Log.i("NativeEpub", "chapter=$chapterIndex engine=${compilation.decision.engine} reason=${compilation.decision.reason ?: "supported"}")
            compilation
        }
    }
    val nativeCompilation = nativeCompilationState?.takeIf { it.first == session to chapterIndex }?.second
    var nativeLayoutFailed by remember(session, chapterIndex) { mutableStateOf(false) }
    val latestRendererEngineResolved = rememberUpdatedState(onRendererEngineResolved)
    val promotedDocument = promotedNative?.takeIf { it.first == chapterIndex }?.second
    val nativeDocument = promotedDocument ?: nativeCompilation?.document
    val nativeRequested = nativeSettingsSupported && nativeDocument != null && !nativeLayoutFailed
    var nativeAttachReady by remember(session, chapterIndex) { mutableStateOf(false) }
    LaunchedEffect(session, chapterIndex, nativeRequested) {
        if (nativeRequested && promotedDocument == null) {
            runCatching { pageTurnHostState.value?.copyVisiblePageForHandoff(chapterIndex) }.getOrNull()?.let { bitmap ->
                nativeHandoff = chapterIndex to bitmap
            }
        }
        nativeAttachReady = nativeRequested
    }
    val nativeRendererActive = nativeRequested && (promotedDocument != null || nativeAttachReady)
    LaunchedEffect(session, chapterIndex, nativeRendererActive) {
        latestRendererEngineResolved.value(nativeRendererActive)
    }
    if (nativeRendererActive && nativeDocument != null) {
        var nativeImagePreview by remember(session, chapterIndex) { mutableStateOf<EpubImagePreviewRequest?>(null) }
        val nativePaper = if (publisherPaintOnly && theme == "publisher_night") {
            Color.rgb(0x11, 0x11, 0x11)
        } else if (publisherPaintOnly) Color.WHITE else readerBackgroundColorOverride ?: when (theme) {
            "night", "dark" -> Color.rgb(0x1C, 0x1C, 0x1E)
            "sepia" -> Color.rgb(0xF5, 0xE6, 0xD3)
            "green" -> Color.rgb(0xE8, 0xF5, 0xE9)
            else -> Color.WHITE
        }
        Box(modifier) {
            NativeEpubReader(nativeSession!!, nativeDocument, chapterIndex,
                NativeEpubReaderStyle(fontSizeSp, fontType, fontFilePath, bodyFontWeight,
                    textColorOverride ?: autoTextColor ?: if (publisherPaintOnly) null else if (theme in setOf("night", "dark")) Color.LTGRAY else null,
                    nativePaper, publisherPaintOnly || preservePublisherBackground, marginTopDp, marginRightDp, marginBottomDp, marginLeftDp,
                    publisherNightShade = publisherPaintOnly && theme == "publisher_night",
                    textSpacing = textSpacing, longPressSelectionRange = longPressSelectionRange),
                pageTransition, pageTransitionDurationMs, edgeTapMode, restoreLocatorJson, restoreProgression, restoreProgressionInclusive, initialFragment,
                navigationRequest, searchRequest, locatorRequest, pageRequest,
                epubNotesWithRules(notes, ruleHighlights, chapterIndex), ttsCurrentSentence, ttsFollowEnabled,
                ttsHighlight, selectionClearToken, bookmarkPullEnabled, paginationContentIdentity,
                NativeEpubCallbacks({ chapter, page, count, locator ->
                    if (nativeHandoff?.first == chapter) nativeHandoff = null
                    onPageChanged(chapter, page, count, locator)
                }, onPageCountConfirmed, onPaginationConfigured, onChapterTurn,
                    { index, source -> promotedNative = index to source },
                    { index, bitmap ->
                        nativeHandoff = index to bitmap
                        handedOffChapter.value = index
                    }, onCenterTap,
                    onManualScrollStarted, onSelection, onSelectionCleared, onInternalLink, onExternalLink, onSearchResolved,
                    onNavigationResult, { nativeLayoutFailed = true }, onBookmarkPullStart, onBookmarkPullProgress, onBookmarkPullFinished,
                    { request -> onImagePreviewOpen(); nativeImagePreview = request }),
                nativeNotesForChapter, nativeAllowed, { nativeRules.awaitChapter(it) }, onPageTurnHandlerReady,
                onPageTextProviderReady, onReleaseHandlerReady, Modifier.fillMaxSize())
            nativeHandoff?.takeIf { it.first == chapterIndex }?.second?.let { bitmap ->
                Image(bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            }
        }
        nativeImagePreview?.let { request -> EpubImagePreviewOverlay(session, request = request, progress = 1f,
            onDismissRequest = { nativeImagePreview = null }) }
        return
    }
    val mediaOnlyPage by produceState<Boolean?>(null, session, chapterIndex) {
        value = withContext(Dispatchers.IO) { session.isMediaOnlyPage(chapterIndex) }
    }
    val openingSnapshotSink = LocalReaderOpeningSnapshotSink.current.takeUnless { orientationPrewarm }
    DisposableEffect(openingSnapshotSink, pageTurnHostState) {
        val pageSettled: (ReaderOpeningPosition) -> Boolean = { position ->
            pageTurnHostState.value?.let { host ->
                host.canPrepareAdjacentPage() &&
                    host.currentPageTarget() == EpubPageTarget(position.chapter, position.page)
            } == true
        }
        openingSnapshotSink?.rendererPageSettled = pageSettled
        onDispose {
            openingSnapshotSink?.let { if (it.rendererPageSettled === pageSettled) it.rendererPageSettled = null }
        }
    }
    val backgroundPreparationEnabled = LocalReaderOpeningComplete.current && !orientationPrewarm
    val latestBackgroundPreparationEnabled = rememberUpdatedState(backgroundPreparationEnabled)
    // The first page owns the renderer during entry. Start adjacent WebViews after the handoff.
    val aheadPreparationEnabled = backgroundPreparationEnabled
    val latestAheadPreparationEnabled = rememberUpdatedState(aheadPreparationEnabled)
    val restorePreloads = remember(session) { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(aheadPreparationEnabled, backgroundPreparationEnabled, restorePreloads.value) {
        if (aheadPreparationEnabled) restorePreloads.value?.invoke()
    }
    val latestImageAdjustments = rememberUpdatedState(imageAdjustments)
    val latestPageChanged = rememberUpdatedState<(Int, Int, Int, String?) -> Unit> { chapter, page, count, locator ->
        if (nativeHandoff?.first == chapter && (handedOffChapter.value == chapter || nativeLayoutFailed)) nativeHandoff = null
        onPageChanged(chapter, page, count, locator)
    }
    val latestPageCountConfirmed = rememberUpdatedState(onPageCountConfirmed)
    val latestManualScrollStarted = rememberUpdatedState(onManualScrollStarted)
    val latestManualScrollSettled = rememberUpdatedState(onManualScrollSettled)
    val latestAutoScrollEnd = rememberUpdatedState(onAutoScrollEnd)
    val latestBookmarkPullStart = rememberUpdatedState(onBookmarkPullStart)
    val latestBookmarkPullProgress = rememberUpdatedState(onBookmarkPullProgress)
    val latestBookmarkPullFinished = rememberUpdatedState(onBookmarkPullFinished)
    val latestCenterTap = rememberUpdatedState(onCenterTap)
    val latestSelectionMenuVisible = rememberUpdatedState(selectionMenuVisible)
    val latestSelectionMenuDismiss = rememberUpdatedState(onSelectionMenuDismiss)
    val latestImagePreviewOpen = rememberUpdatedState(onImagePreviewOpen)
    val latestChapterTurn = rememberUpdatedState(onChapterTurn)
    val latestBookEnd = rememberUpdatedState(onBookEnd)
    val latestBookEndPull = rememberUpdatedState(onBookEndPull)
    val latestBookEndPullEnd = rememberUpdatedState(onBookEndPullEnd)
    val latestReleaseHandlerReady = rememberUpdatedState(onReleaseHandlerReady)
    val latestGlassSnapshotProviderReady = rememberUpdatedState(onGlassSnapshotProviderReady)
    val latestInternalLink = rememberUpdatedState(onInternalLink)
    val latestExternalLink = rememberUpdatedState(onExternalLink)
    val latestSelection = rememberUpdatedState(onSelection)
    val latestSelectionCleared = rememberUpdatedState(onSelectionCleared)
    val latestSearchResolved = rememberUpdatedState(onSearchResolved)
    val latestRenderUnavailable = rememberUpdatedState(onRenderUnavailable)
    val disposed = remember(session) { booleanArrayOf(false) }
    // The chapter parameter seen by the last non-stale update; plain storage so the
    // update block does not observe its own write.
    val lastRequestedChapter = remember(session) { intArrayOf(-1) }
    val lastSuccessfulPosition = remember(session) { mutableStateOf<EpubReadingPosition?>(null) }
    val typographyPosition = remember(session) { mutableStateOf<EpubReadingPosition?>(null) }
    val typographyPaintPending = remember(session) { mutableStateOf(false) }
    val latestChapterIndex = rememberUpdatedState(chapterIndex)
    val latestFontSizeSp = rememberUpdatedState(fontSizeSp)
    val latestLetterSpacingDp = rememberUpdatedState(letterSpacingDp)
    val latestTextSpacing = rememberUpdatedState(textSpacing)
    val latestFontType = rememberUpdatedState(fontType)
    val latestFontFilePath = rememberUpdatedState(fontFilePath)
    val ruleFonts = rememberEpubRuleFonts(session, notes, customFonts)
    val latestRuleFonts = rememberUpdatedState(ruleFonts)
    val latestAnnotationStyle = rememberUpdatedState(annotationStyle)
    val latestBodyFontWeight = rememberUpdatedState(bodyFontWeight)
    val latestTextColorOverride = rememberUpdatedState(textColorOverride)
    val latestTheme = rememberUpdatedState(theme)
    // A scrolling document keeps one reader background across the cover and body.
    val effectiveCoverBackgroundColor = coverBackgroundColor.takeUnless { continuousScroll }
    val latestCoverBackgroundColor = rememberUpdatedState(effectiveCoverBackgroundColor)
    val latestReaderBackgroundColorOverride = rememberUpdatedState(readerBackgroundColorOverride)
    val latestReaderBackgroundImagePath = rememberUpdatedState(readerBackgroundImagePath)
    val latestReaderBackgroundImageOpacity = rememberUpdatedState(readerBackgroundImageOpacity)
    val latestReaderBackgroundImageBlurDp = rememberUpdatedState(readerBackgroundImageBlurDp)
    val latestAutoTextColor = rememberUpdatedState(autoTextColor)
    val latestTextAlignment = rememberUpdatedState(textAlignment)
    val latestPreservePublisherBackground = rememberUpdatedState(preservePublisherBackground)
    val latestImagePageCrop = rememberUpdatedState(imagePageCrop)
    val latestPublisherPaintOnly = rememberUpdatedState(publisherPaintOnly)
    val latestBionicReadingEnabled = rememberUpdatedState(bionicReadingEnabled)
    val latestChineseMode = rememberUpdatedState(chineseMode)
    val latestPunctuationWidth = rememberUpdatedState(punctuationWidth)
    val latestRestoreLocator = rememberUpdatedState(restoreLocatorJson)
    val latestRestoreProgression = rememberUpdatedState(restoreProgression)
    val latestRestoreProgressionInclusive = rememberUpdatedState(restoreProgressionInclusive)
    val latestInitialFragment = rememberUpdatedState(initialFragment)
    val latestContinuousScroll = rememberUpdatedState(continuousScroll)
    val latestPageTransition = rememberUpdatedState(pageTransition)
    val latestPageTransitionDurationMs = rememberUpdatedState(pageTransitionDurationMs)
    val latestMarginTopDp = rememberUpdatedState(marginTopDp)
    val latestMarginRightDp = rememberUpdatedState(marginRightDp)
    val latestMarginBottomDp = rememberUpdatedState(marginBottomDp)
    val latestMarginLeftDp = rememberUpdatedState(marginLeftDp)
    val latestEdgeTapMode = rememberUpdatedState(edgeTapMode)
    val latestLongPressSelectionRange = rememberUpdatedState(longPressSelectionRange)
    val latestNotes = rememberUpdatedState(notes)
    fun notesForChapter(chapter: Int) = epubNotesWithRules(latestNotes.value, latestRuleHighlights.value, chapter)
    fun fontsForHighlights() = latestRuleFonts.value + latestRuleHighlights.value?.fontsByType.orEmpty()
    val latestTtsCurrentSentence = rememberUpdatedState(ttsCurrentSentence)
    val latestTtsFollowEnabled = rememberUpdatedState(ttsFollowEnabled)
    val latestTtsManualResumeSentence = rememberUpdatedState(ttsManualResumeSentence)
    val latestTtsVisibility = rememberUpdatedState(onTtsVisibility)
    val latestTtsViewportGeneration = rememberUpdatedState(ttsViewportGeneration)
    val latestTtsHighlight = rememberUpdatedState(ttsHighlight)
    val latestLayoutPreviewActive = rememberUpdatedState(layoutPreviewActive)
    val latestSearchRequest = rememberUpdatedState(searchRequest)
    val latestLocatorRequest = rememberUpdatedState(locatorRequest)
    val latestPageRequest = rememberUpdatedState(pageRequest)
    val latestBookFormat = rememberUpdatedState(bookFormat)
    val latestNavigationStage = rememberUpdatedState(onNavigationStage)
    val latestNavigationResult = rememberUpdatedState(onNavigationResult)
    val latestPageTextProviderReady = rememberUpdatedState(onPageTextProviderReady)
    val latestStopAutoScrollReady = rememberUpdatedState(onStopAutoScrollReady)
    val latestPageTurnHandlerReady = rememberUpdatedState(onPageTurnHandlerReady)
    val webViewState = remember(session) { mutableStateOf<WebView?>(null) }
    val ttsPageViewByChapter = remember(session) { mutableStateOf<Map<Int, WebView>>(emptyMap()) }
    LaunchedEffect(layoutPreviewActive, pageTurnHostState.value) {
        val host = pageTurnHostState.value ?: return@LaunchedEffect
        if (layoutPreviewActive) host.invalidatePreloads("typography_preview")
        else restorePreloads.value?.invoke()
    }
    LaunchedEffect(orientationPrewarm, pageTurnHostState.value) {
        if (orientationPrewarm) pageTurnHostState.value?.let { host ->
            host.endLayoutPreview()
            host.trimOrientationPreloads()
        }
    }
    LaunchedEffect(pageTurnHostState.value, chapterIndex, continuousScroll, autoScrollRunning, autoScrollSpeed) {
        val host = pageTurnHostState.value ?: return@LaunchedEffect
        val speed = if (continuousScroll && autoScrollRunning) (32f * autoScrollSpeed).coerceAtLeast(1f) else 0f
        repeat(12) {
            val view = host.activeWebView
            view.evaluateJavascript("window.LumiReader&&window.LumiReader.setAutoScrollSpeed($speed);", null)
            kotlinx.coroutines.delay(100)
        }
    }
    val navigationStartHandler = remember(session) {
        mutableStateOf<((EpubNavigationRequest) -> Unit)?>(null)
    }
    val navigationCancelHandler = remember(session) {
        mutableStateOf<((Long?, Boolean) -> Unit)?>(null)
    }
    val loadedChapter = remember(session) { mutableStateOf(-1) }
    val activePageCount = remember(session) { mutableStateOf(1) }
    val configuredKey = remember(session) { mutableStateOf("") }
    val activeDocumentUrl = remember(session) { mutableStateOf("") }
    val chapterLoadPending = remember(session) { mutableStateOf(false) }
    val readyChapter = remember(session) { mutableStateOf(-1) }
    val hostViewportSize = remember(session) { mutableStateOf(0 to 0) }
    val paginationContext = androidx.compose.ui.platform.LocalContext.current
    val displayMetrics = paginationContext.resources.displayMetrics
    val webViewVersion = remember { WebViewCompat.getCurrentWebViewPackage(paginationContext)?.versionName.orEmpty() }
    val paginationSignature = listOf("original", paginationContentIdentity, hostViewportSize.value,
        displayMetrics.density, displayMetrics.scaledDensity, webViewVersion,
        readerPaginationFontKey(paginationContext, fontType, fontFilePath, bodyFontWeight),
        fontFilePath?.let { path -> java.io.File(path).let { listOf(it.length(), it.lastModified()) } },
        fontSizeSp, letterSpacingDp, textSpacing, textAlignment, marginTopDp, marginRightDp,
        marginBottomDp, marginLeftDp, chineseMode, punctuationWidth, bionicReadingEnabled, continuousScroll,
        imagePageCrop, bookFormat).joinToString("|")
    val latestPaginationSignature = rememberUpdatedState(paginationSignature)
    val latestContinuousPagination = rememberUpdatedState(continuousScroll)
    LaunchedEffect(paginationSignature, layoutPreviewActive) {
        if (!layoutPreviewActive && hostViewportSize.value.first > 0 && hostViewportSize.value.second > 0) {
            onPaginationConfigured(paginationSignature)
        }
    }
    val dispatchedSearchToken = remember(session) { mutableStateOf(-1) }
    var imagePreview by remember(session) { mutableStateOf<EpubImagePreviewRequest?>(null) }
    val imagePreviewProgress = remember(session) { Animatable(0f) }
    val imagePreviewBlur = remember { com.huangder.lumibooks.ui.animation.QuantizedBlur() }
    val reduceTransparency = LocalReduceTransparency.current
    val imagePreviewScope = rememberCoroutineScope()
    var imagePreviewAnimationJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val showImagePreview: (EpubImagePreviewRequest) -> Unit = { request ->
        latestImagePreviewOpen.value()
        imagePreviewAnimationJob?.cancel()
        imagePreview = request
        imagePreviewAnimationJob = imagePreviewScope.launch {
            imagePreviewProgress.snapTo(0f)
            imagePreviewProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            )
        }
    }
    val dismissImagePreview: () -> Unit = dismiss@{
        if (imagePreview == null) return@dismiss
        imagePreviewAnimationJob?.cancel()
        imagePreviewAnimationJob = imagePreviewScope.launch {
            imagePreviewProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
            imagePreview = null
        }
    }

    Box(modifier = modifier) {
    AndroidView(
        factory = { context ->
            if ((context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                WebView.setWebContentsDebuggingEnabled(true)
            }
            val initialReaderBackground = if (publisherPaintOnly && theme == "publisher_night") {
                Color.rgb(0x11, 0x11, 0x11)
            } else readerBackgroundColorOverride ?: if (publisherPaintOnly) {
                Color.rgb(0xFB, 0xFB, 0xFC)
            } else when (theme) {
                "night" -> Color.rgb(0x11, 0x11, 0x11)
                "sepia_dark" -> Color.rgb(0x2B, 0x21, 0x18)
                "green_dark" -> Color.rgb(0x14, 0x2A, 0x1A)
                "sepia" -> Color.rgb(0xF5, 0xE6, 0xD3)
                "green" -> Color.rgb(0xE8, 0xF5, 0xE9)
                else -> Color.WHITE
            }
            val initialPageBackground = effectiveCoverBackgroundColor.takeUnless { publisherPaintOnly }
                ?.takeIf { chapterIndex == 0 }
                ?: initialReaderBackground
            EpubPageTurnHost(context, initialPageBackground).apply {
                val pageTurnHost = this
                addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                    hostViewportSize.value = (right - left) to (bottom - top)
                }
                val loadedChapterByView = mutableMapOf<EpubContentWebView, Int>()
                val loadingChapterByView = mutableMapOf<EpubContentWebView, Int>()
                val activeVisualRequestByView = mutableMapOf<EpubContentWebView, Long>()
                val preloadRequestByView = mutableMapOf<EpubContentWebView, EpubPreloadRequest>()
                val preparedPageByView = mutableMapOf<EpubContentWebView, EpubPreparedPage>()
                val minimumActivePageSerialByView = mutableMapOf<EpubContentWebView, Long>()
                val activePageHandoffByView = mutableMapOf<EpubContentWebView, EpubPageHandoff>()
                val preloadConfigurationByView = mutableMapOf<EpubContentWebView, String>()
                val readyTtsPageViewByChapter = mutableMapOf<Int, EpubContentWebView>()
                val navigationTracker = EpubNavigationOperationTracker()
                var navigationInFlight: EpubNavigationInFlight? = null
                var nextPreloadGeneration = 0
                var rendererGoneHandled = false
                var recentTurnDirection = 1
                val recentTurnTimes = ArrayDeque<Long>()
                fun recentTurnCount(): Int {
                    val cutoff = android.os.SystemClock.uptimeMillis() - 1_000L
                    while (recentTurnTimes.isNotEmpty() && recentTurnTimes.first() < cutoff) recentTurnTimes.removeFirst()
                    return recentTurnTimes.size
                }
                var lastPreloadPosition: EpubPageTarget? = null

                fun logNavigation(
                    request: EpubNavigationRequest,
                    event: String,
                    level: DiagnosticLevel = DiagnosticLevel.INFO,
                    result: String? = null,
                    reason: EpubNavigationFailureReason? = null
                ) {
                    val duration = SystemClock.elapsedRealtime()
                        .minus(navigationInFlight?.startedAtMs ?: SystemClock.elapsedRealtime())
                        .coerceAtLeast(0L)
                    EpubTurnTrace.log("nav", "event" to event.removePrefix("epub_navigation_"),
                        "origin" to request.origin.name.lowercase(), "from" to request.sourceChapterIndex,
                        "to" to request.targetChapterIndex, "ms" to duration, "result" to result,
                        "reason" to reason?.name?.lowercase())
                    DiagnosticLoggerRegistry.logger?.log(
                        category = "reader",
                        event = event,
                        level = level,
                        attributes = buildMap {
                            put("origin", request.origin.name.lowercase())
                            put("sourceChapter", request.sourceChapterIndex)
                            put("targetChapter", request.targetChapterIndex)
                            reason?.let { put("reason", it.name.lowercase()) }
                        },
                        operationId = request.operationId.toString(),
                        screen = "ReaderScreen",
                        bookFormat = latestBookFormat.value,
                        durationMs = duration,
                        result = result
                    )
                }

                fun publishTtsPageViews() {
                    ttsPageViewByChapter.value = readyTtsPageViewByChapter.toMap()
                }

                fun forgetTtsPageView(view: EpubContentWebView) {
                    if (readyTtsPageViewByChapter.entries.removeAll { it.value === view }) {
                        publishTtsPageViews()
                    }
                }

                fun chapterForView(view: EpubContentWebView): Int {
                    loadedChapterByView[view]?.let { return it }
                    loadingChapterByView[view]?.let { return it }
                    val documentUrl = view.url.orEmpty().substringBefore('#')
                    val matched = session.chapterIndexForUrl(documentUrl)
                    if (matched != null) loadedChapterByView[view] = matched
                    return matched ?: loadedChapterByView[view] ?: latestChapterIndex.value
                }

                fun applyCurrentTtsHighlight(view: EpubContentWebView, chapter: Int? = null) {
                    val viewChapter = chapter ?: session.chapterIndexForUrl(
                        view.url.orEmpty().substringBefore('#')
                    ) ?: loadedChapterByView[view] ?: return
                    applyTtsHighlight(
                        view = view,
                        viewChapter = viewChapter,
                        sentence = latestTtsCurrentSentence.value,
                        appearance = latestTtsHighlight.value,
                        follow = latestTtsFollowEnabled.value && latestContinuousScroll.value &&
                            latestTtsCurrentSentence.value != latestTtsManualResumeSentence.value &&
                            pageTurnHost.activeWebView === view
                    )
                }

                fun restoreActiveHighlights(view: EpubContentWebView, target: EpubPageTarget) {
                    fun isCurrentActivePage(): Boolean {
                        val expectedUrl = session.chapterUrl(target.chapterIndex).substringBefore('#')
                        return pageTurnHost.activeWebView === view &&
                            pageTurnHost.roleOf(view) == EpubPageTurnHost.WebViewRole.ACTIVE &&
                            view.isAttachedToWindow &&
                            loadedChapterByView[view] == target.chapterIndex &&
                            view.url.orEmpty().substringBefore('#') == expectedUrl
                    }

                    fun redraw() {
                        if (!isCurrentActivePage()) return
                        val rules = latestRuleHighlights.value
                        if (rules == null || rules.notes(target.chapterIndex) != null) {
                            applyHighlights(
                                view, notesForChapter(target.chapterIndex),
                                fontsForHighlights(), latestAnnotationStyle.value
                            )
                        }
                        applyCurrentTtsHighlight(view, target.chapterIndex)
                        view.postInvalidateOnAnimation()
                    }

                    // Restore the DOM immediately, then repeat after a real WebView draw so the
                    // promoted compositor layer cannot retain the outgoing page's visual state.
                    redraw()
                    view.runAfterNextDraw(::redraw)
                }

                fun preloadRequestFor(
                    view: EpubContentWebView
                ): Pair<EpubPageTurnHost.PreloadSlot, EpubPreloadRequest>? {
                    val slot = pageTurnHost.preloadSlotOf(view) ?: return null
                    val request = preloadRequestByView[view] ?: return null
                    return slot to request
                }

                // Every key and configuration must carry the long-press range, or a promoted
                // page differs from the active key and forces reconfigure + invalidateLayout.
                fun preloadConfigurationKey(chapterIndex: Int): String = configKey(
                    longPressSelectionRange = latestLongPressSelectionRange.value,
                    paginationSignature = latestPaginationSignature.value,
                    viewportSize = hostViewportSize.value,
                    chapterIndex = chapterIndex,
                    fontSizeSp = latestFontSizeSp.value,
                    letterSpacingDp = latestLetterSpacingDp.value,
                    textSpacing = latestTextSpacing.value,
                    fontType = latestFontType.value,
                    fontFilePath = latestFontFilePath.value,
                    bodyFontWeight = latestBodyFontWeight.value,
                    textColorOverride = latestTextColorOverride.value,
                    theme = latestTheme.value,
                    coverBackgroundColor = latestCoverBackgroundColor.value?.takeIf { chapterIndex == 0 },
                    readerBackgroundColor = latestReaderBackgroundColorOverride.value,
                    autoTextColor = latestAutoTextColor.value,
                    readerBackgroundHasImage = latestReaderBackgroundImagePath.value != null,
                    readerBackgroundUrl = session.readerBackgroundUrl(latestReaderBackgroundImagePath.value),
                    textAlignment = latestTextAlignment.value,
                    preservePublisherBackground = latestPreservePublisherBackground.value,
                    imagePageCrop = latestImagePageCrop.value,
                    publisherPaintOnly = latestPublisherPaintOnly.value,
                    restoreProgressionInclusive = latestRestoreProgressionInclusive.value,
                    bionicReadingEnabled = latestBionicReadingEnabled.value,
                    chineseMode = latestChineseMode.value,
                    punctuationWidth = latestPunctuationWidth.value,
                    continuousScroll = latestContinuousScroll.value,
                    pageTransition = latestPageTransition.value,
                    pageTransitionDurationMs = latestPageTransitionDurationMs.value,
                    edgeTapMode = latestEdgeTapMode.value,
                    marginTopDp = latestMarginTopDp.value,
                    marginRightDp = latestMarginRightDp.value,
                    marginBottomDp = latestMarginBottomDp.value,
                    marginLeftDp = latestMarginLeftDp.value,
                    initialFragment = null,
                    locatorRequest = null,
                    pageRequest = null
                )

                fun mediaOnlyNativePagingFor(chapterIndex: Int): Boolean =
                    usesMediaOnlyNativeEpubPaging(
                        continuousScroll = latestContinuousScroll.value,
                        transition = latestPageTransition.value,
                        renditionLayout = session.renditionLayout(chapterIndex),
                        mediaOnlyPage = session.isMediaOnlyPage(chapterIndex)
                    )

                fun activeConfigurationKey(chapterIndex: Int): String = configKey(
                    longPressSelectionRange = latestLongPressSelectionRange.value,
                    paginationSignature = latestPaginationSignature.value,
                    viewportSize = hostViewportSize.value,
                    chapterIndex = chapterIndex,
                    fontSizeSp = latestFontSizeSp.value,
                    letterSpacingDp = latestLetterSpacingDp.value,
                    textSpacing = latestTextSpacing.value,
                    fontType = latestFontType.value,
                    fontFilePath = latestFontFilePath.value,
                    bodyFontWeight = latestBodyFontWeight.value,
                    textColorOverride = latestTextColorOverride.value,
                    theme = latestTheme.value,
                    coverBackgroundColor = latestCoverBackgroundColor.value?.takeIf { chapterIndex == 0 },
                    readerBackgroundColor = latestReaderBackgroundColorOverride.value,
                    autoTextColor = latestAutoTextColor.value,
                    readerBackgroundHasImage = latestReaderBackgroundImagePath.value != null,
                    readerBackgroundUrl = session.readerBackgroundUrl(latestReaderBackgroundImagePath.value),
                    textAlignment = latestTextAlignment.value,
                    preservePublisherBackground = latestPreservePublisherBackground.value,
                    imagePageCrop = latestImagePageCrop.value,
                    publisherPaintOnly = latestPublisherPaintOnly.value,
                    restoreProgressionInclusive = latestRestoreProgressionInclusive.value,
                    bionicReadingEnabled = latestBionicReadingEnabled.value,
                    chineseMode = latestChineseMode.value,
                    punctuationWidth = latestPunctuationWidth.value,
                    continuousScroll = latestContinuousScroll.value,
                    pageTransition = effectiveEpubDocumentTransition(
                        requestedTransition = latestPageTransition.value,
                        mediaOnlyNativePaging = mediaOnlyNativePagingFor(chapterIndex)
                    ),
                    pageTransitionDurationMs = latestPageTransitionDurationMs.value,
                    edgeTapMode = latestEdgeTapMode.value,
                    marginTopDp = latestMarginTopDp.value,
                    marginRightDp = latestMarginRightDp.value,
                    marginBottomDp = latestMarginBottomDp.value,
                    marginLeftDp = latestMarginLeftDp.value,
                    initialFragment = null,
                    locatorRequest = null,
                    pageRequest = null
                )

                fun logInitialLoadRecovery(
                    view: EpubContentWebView,
                    attempt: EpubInitialLoadAttempt,
                    reason: EpubInitialLoadFailureReason,
                    event: String,
                    level: DiagnosticLevel,
                    result: String
                ) {
                    val startedAt = view.documentLoadStartedAt
                    DiagnosticLoggerRegistry.logger?.log(
                        category = "reader",
                        event = event,
                        level = level,
                        attributes = mapOf(
                            "chapterIndex" to attempt.chapterIndex,
                            "attempt" to attempt.retryCount + 1,
                            "reason" to reason.name.lowercase()
                        ),
                        screen = "ReaderScreen",
                        bookFormat = latestBookFormat.value,
                        durationMs = if (startedAt > 0L) {
                            (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
                        } else {
                            null
                        },
                        result = result
                    )
                }

                fun handleInitialLoadFailure(
                    view: EpubContentWebView,
                    attempt: EpubInitialLoadAttempt,
                    reason: EpubInitialLoadFailureReason
                ) {
                    if (pageTurnHost.roleOf(view) != EpubPageTurnHost.WebViewRole.ACTIVE ||
                        loadedChapter.value != attempt.chapterIndex ||
                        latestChapterIndex.value != attempt.chapterIndex
                    ) {
                        return
                    }
                    when (val action = view.consumeInitialLoadFailure(attempt)) {
                        EpubInitialLoadRecoveryAction.Ignore -> Unit
                        is EpubInitialLoadRecoveryAction.Retry -> {
                            logInitialLoadRecovery(
                                view = view,
                                attempt = attempt,
                                reason = reason,
                                event = "epub_initial_load_retry",
                                level = DiagnosticLevel.WARN,
                                result = "retrying"
                            )
                            configuredKey.value = ""
                            chapterLoadPending.value = true
                            readyChapter.value = -1
                            activeVisualRequestByView.remove(view)
                            loadedChapterByView.remove(view)
                            loadingChapterByView[view] = attempt.chapterIndex
                            traceDocumentLoad(view, "ACTIVE", attempt.chapterIndex, "initial_retry")
                            view.retryRecoverableLoad(
                                action.attempt,
                                session.chapterUrl(
                                    attempt.chapterIndex,
                                    latestInitialFragment.value
                                )
                            )
                        }
                        is EpubInitialLoadRecoveryAction.Failed -> {
                            logInitialLoadRecovery(
                                view = view,
                                attempt = action.failedAttempt,
                                reason = reason,
                                event = "epub_initial_load_failed",
                                level = DiagnosticLevel.ERROR,
                                result = "kept_original_layout"
                            )
                            chapterLoadPending.value = false
                            readyChapter.value = -1
                            pageTurnHost.release()
                            pageTurnHost.post {
                                if (!disposed[0]) latestRenderUnavailable.value(EpubRenderFailure(
                                    reason, attempt.chapterIndex, lastSuccessfulPosition.value, false
                                ))
                            }
                        }
                    }
                }

                fun retryOrRejectPreload(view: EpubContentWebView, request: EpubPreloadRequest) {
                    if (view.released || preloadRequestByView[view] !== request) return
                    val slot = pageTurnHost.preloadSlotOf(view) ?: return
                    loadedChapterByView.remove(view)
                    loadingChapterByView.remove(view)
                    preloadConfigurationByView.remove(view)
                    if (request.retries++ == 0) {
                        request.reportedLayout = null
                        loadingChapterByView[view] = request.target.chapterIndex
                        traceDocumentLoad(view, slot, request.target.chapterIndex, "preload_retry", request.target.pageIndex)
                        view.loadUrl(session.chapterUrl(request.target.chapterIndex))
                    } else {
                        // Leave the source intact. The next user turn uses transactional navigation.
                        preloadRequestByView.remove(view)
                        preparedPageByView.remove(view)
                        pageTurnHost.markPreloadLoading(slot, null, request.generation)
                    }
                }

                fun configurePreloadReader(view: EpubContentWebView, request: EpubPreloadRequest) {
                    val target = request.target
                    if (view.released || preloadRequestByView[view] !== request ||
                        pageTurnHost.preloadSlotOf(view) == null ||
                        loadedChapterByView[view] != target.chapterIndex ||
                        navigationInFlight?.view === view
                    ) return
                    if (view.deferForRuleHighlights(ruleScope, latestRuleHighlights, target.chapterIndex) {
                            configurePreloadReader(view, request)
                        }
                    ) return
                    val configurationKey = preloadConfigurationKey(target.chapterIndex)
                    if (loadedChapterByView[view] == target.chapterIndex &&
                        preloadConfigurationByView[view] == configurationKey
                    ) {
                        applyHighlights(view, notesForChapter(target.chapterIndex),
                            fontsForHighlights(), latestAnnotationStyle.value)
                        view.evaluateJavascript(
                            "window.LumiReader&&window.LumiReader.preparePage(" +
                                target.pageIndex.coerceAtLeast(0) + "," +
                                request.generation + "," + (latestPageTransition.value == "curl") + ");",
                            null
                        )
                        return
                    }
                    val renditionLayout = session.renditionLayout(target.chapterIndex)
                    val pagingMode = epubDocumentPagingMode(
                        latestContinuousScroll.value,
                        latestPageTransition.value,
                        renditionLayout,
                        session.isMediaOnlyPage(target.chapterIndex)
                    )
                    view.settings.textZoom = epubTextZoom(latestFontSizeSp.value, renditionLayout)
                    configureReader(
                        view = view,
                        paginationSignature = latestPaginationSignature.value,
                        session = session,
                        chapterIndex = target.chapterIndex,
                        fontType = latestFontType.value,
                        fontFilePath = latestFontFilePath.value,
                        letterSpacingDp = latestLetterSpacingDp.value,
                        textSpacing = latestTextSpacing.value,
                        bodyFontWeight = latestBodyFontWeight.value,
                        textColorOverride = latestTextColorOverride.value,
                        theme = latestTheme.value,
                        coverBackgroundColor = latestCoverBackgroundColor.value?.takeIf { target.chapterIndex == 0 },
                        readerBackgroundColor = latestReaderBackgroundColorOverride.value,
                        autoTextColor = latestAutoTextColor.value,
                        readerBackgroundHasImage = latestReaderBackgroundImagePath.value != null,
                        readerBackgroundUrl = session.readerBackgroundUrl(latestReaderBackgroundImagePath.value),
                        textAlignment = latestTextAlignment.value,
                        preservePublisherBackground = latestPreservePublisherBackground.value,
                        imagePageCrop = latestImagePageCrop.value,
                        publisherPaintOnly = latestPublisherPaintOnly.value,
                        restoreProgressionInclusive = latestRestoreProgressionInclusive.value,
                        bionicReadingEnabled = latestBionicReadingEnabled.value,
                        chineseMode = latestChineseMode.value,
                        punctuationWidth = latestPunctuationWidth.value,
                        restoreLocatorJson = null,
                        restoreProgression = if (target.pageIndex == Int.MAX_VALUE) 1f else 0f,
                        longPressSelectionRange = latestLongPressSelectionRange.value,
                        initialFragment = null,
                        continuousScroll = latestContinuousScroll.value,
                        nativePagingEnabled = pagingMode.nativePaging,
                        pageTransition = pagingMode.transition,
                        pageTransitionDurationMs = latestPageTransitionDurationMs.value,
                        edgeTapMode = latestEdgeTapMode.value,
                        marginTopDp = latestMarginTopDp.value,
                        marginRightDp = latestMarginRightDp.value,
                        marginBottomDp = latestMarginBottomDp.value,
                        marginLeftDp = latestMarginLeftDp.value,
                        notes = notesForChapter(target.chapterIndex),
                        ruleFonts = fontsForHighlights(),
                        annotationStyle = latestAnnotationStyle.value,
                        locatorRequest = null,
                        pageRequest = EpubPageRequest(
                            token = request.generation,
                            chapterIndex = target.chapterIndex,
                            pageIndex = target.pageIndex
                        ),
                        preparePageRequest = true,
                        usePreloadVisualFence = latestPageTransition.value == "curl",
                        onConfigured = { configured ->
                            // 文档没跑起阅读器脚本（例如上一次加载被 stopLoading 打断，页面只剩空白），
                            // 这时 preparePage 永远不会有回应；重新加载该章来自愈。
                            if (!configured) {
                                android.util.Log.w(
                                    "EpubWebViewReader",
                                    "preload document missing reader script, reloading chapter " +
                                        target.chapterIndex
                                )
                                retryOrRejectPreload(view, request)
                            }
                        }
                    )
                    preloadConfigurationByView[view] = configurationKey
                }

                fun adoptMatchingWarmPage(slot: EpubPageTurnHost.PreloadSlot, target: EpubPageTarget): Boolean {
                    val warm = pageTurnHost.warmWebView ?: return false
                    return slot != EpubPageTurnHost.PreloadSlot.WARM &&
                        preloadRequestByView[warm]?.configurationKey == preloadConfigurationKey(target.chapterIndex) &&
                        !pageTurnHost.hasPreparedPage(slot, target) && pageTurnHost.adoptWarmPage(slot, target)
                }

                fun updatePreload(
                    slot: EpubPageTurnHost.PreloadSlot,
                    target: EpubPageTarget?
                ) {
                    if (pageTurnHost.released) return
                    if (target != null && adoptMatchingWarmPage(slot, target)) return
                    val view = (if (target == null) pageTurnHost.preloadView(slot)
                        else pageTurnHost.ensurePreloadView(slot)) ?: return
                    if (pageTurnHost.ownsPage(view) || navigationInFlight?.view === view) return
                    val existingRequest = preloadRequestByView[view]
                    val configurationKey = target?.let { preloadConfigurationKey(it.chapterIndex) }
                    // After promotion the old active sheet is already a ready
                    // neighbour. Int.MAX_VALUE denotes that chapter's last page,
                    // not a different page requiring another preparePage call.
                    if (target != null && pageTurnHost.hasPreparedPage(slot, target)) return
                    if (pageTurnHost.preloadTarget(slot) == target &&
                        existingRequest != null && existingRequest.target == target &&
                        existingRequest.configurationKey == configurationKey &&
                        (preparedPageByView[view] == null ||
                            pageTurnHost.hasDeferredWarmSnapshot(view, existingRequest.target, existingRequest.generation))
                    ) return
                    val generation = ++nextPreloadGeneration
                    preparedPageByView.remove(view)
                    minimumActivePageSerialByView.remove(view)
                    activePageHandoffByView.remove(view)
                    forgetTtsPageView(view)
                    if (target == null) {
                        preloadRequestByView.remove(view)
                    } else {
                        preloadRequestByView[view] = EpubPreloadRequest(target, generation, checkNotNull(configurationKey))
                    }
                    val reusedCurrentPage = pageTurnHost.markPreloadLoading(slot, target, generation)
                    if (target == null) {
                        view.stopLoading()
                        // 中断加载后不能再认为这一章已经装好：否则后续对同一目标的预加载
                        // 只会往空白文档上发 preparePage，永远等不到"已准备"。
                        loadedChapterByView.remove(view)
                        loadingChapterByView.remove(view)
                        preloadConfigurationByView.remove(view)
                        return
                    }
                    if (reusedCurrentPage) return
                    val request = preloadRequestByView.getValue(view)
                    if (loadingChapterByView[view] == target.chapterIndex) return
                    if (loadedChapterByView[view] != target.chapterIndex) {
                        loadedChapterByView.remove(view)
                        loadingChapterByView[view] = target.chapterIndex
                        preloadConfigurationByView.remove(view)
                        traceDocumentLoad(view, slot, target.chapterIndex, "preload_cold", target.pageIndex)
                        view.loadUrl(session.chapterUrl(target.chapterIndex))
                    } else {
                        EpubTurnTrace.log("doc_prepare", "wv" to view.traceId, "role" to slot,
                            "target" to target.traceLabel())
                        configurePreloadReader(view, request)
                    }
                }

                /**
                 * The fourth, speculative page. Near a chapter edge it prepares the
                 * neighbouring chapter's edge page. While turning fast it prepares the page
                 * past the ready neighbour when the view that will stage it holds another
                 * chapter: that page would otherwise cold-load right after the crossing.
                 */
                // The neighbour in the reading direction, and the view that stages the page after it.
                fun warmAheadSlot() = if ((pageTurnHost.curlPreloadDirection() ?: recentTurnDirection) < 0) EpubPageTurnHost.PreloadSlot.PREVIOUS
                    else EpubPageTurnHost.PreloadSlot.NEXT
                fun warmStagingChapter(): Int? {
                    val slot = if (recentTurnDirection < 0) EpubPageTurnHost.PreloadSlot.NEXT
                        else EpubPageTurnHost.PreloadSlot.PREVIOUS
                    val view = pageTurnHost.preloadView(slot) ?: return null
                    return loadingChapterByView[view] ?: loadedChapterByView[view]
                }

                fun canReusePreloadDocument(slot: EpubPageTurnHost.PreloadSlot, chapter: Int): Boolean {
                    val view = pageTurnHost.preloadView(slot) ?: return false
                    return loadedChapterByView[view] == chapter && loadingChapterByView[view] == null &&
                        preloadConfigurationByView[view] == preloadConfigurationKey(chapter) &&
                        view.documentLifecycle.let { it.isStable(it.configurationGeneration, it.layoutRevision) }
                }

                fun warmPageTarget(): EpubPageTarget? {
                    val current = pageTurnHost.currentPageTarget()
                    val slots = listOf(EpubPageTurnHost.PreloadSlot.PREVIOUS, EpubPageTurnHost.PreloadSlot.NEXT)
                    if (latestPageTransition.value == "curl" && !latestContinuousScroll.value) {
                        val ahead = warmAheadSlot()
                        val view = pageTurnHost.preloadView(ahead)
                        val request = view?.let(preloadRequestByView::get)
                        val count = request?.reportedLayout?.let { (generation, revision) ->
                            request.reportedPageCount.takeIf {
                                it > 0 && request.target == pageTurnHost.preloadTarget(ahead) &&
                                    request.configurationKey == preloadConfigurationKey(request.target.chapterIndex) &&
                                    view.documentLifecycle.isStable(generation, revision)
                            }
                        }
                        val beyond = pageTurnHost.pageBeyond(ahead, session.chapterCount,
                            useCurrentLayout = true, reportedPageCount = count) ?: return null
                        val forward = ahead == EpubPageTurnHost.PreloadSlot.NEXT
                        val behind = if (forward) EpubPageTurnHost.PreloadSlot.PREVIOUS
                            else EpubPageTurnHost.PreloadSlot.NEXT
                        if (beyond.chapterIndex == current.chapterIndex &&
                            pageTurnHost.preloadTarget(EpubPageTurnHost.PreloadSlot.WARM) != beyond &&
                            canReusePreloadDocument(behind, beyond.chapterIndex)
                        ) {
                            val edgeChapter = current.chapterIndex + if (forward) 1 else -1
                            return edgeChapter.takeIf { it in 0 until session.chapterCount }
                                ?.let { EpubPageTarget(it, if (forward) 0 else Int.MAX_VALUE) }
                        }
                        return beyond
                    }
                    epubWarmChapterTarget(current.chapterIndex, current.pageIndex,
                        pageTurnHost.currentPageCount(), session.chapterCount, recentTurnDirection,
                        latestContinuousScroll.value, epubWarmEdgePages(recentTurnCount())
                    )?.takeIf { edge ->
                        slots.none { pageTurnHost.hasPreparedPage(it, edge) || pageTurnHost.preloadTarget(it) == edge }
                    }?.let { return it }
                    if (latestContinuousScroll.value) return null
                    val beyond = pageTurnHost.pageBeyond(warmAheadSlot(), session.chapterCount) ?: return null
                    return beyond.takeIf { warmStagingChapter() != it.chapterIndex }
                }

                // 预热页与下一页共用同一个渲染线程：下一页画好可翻的快照之前就开始预热，
                // 预热的整章排版会压住下一页的出帧，第一次翻页就跟不上手指。
                fun aheadPagePrepared(slot: EpubPageTurnHost.PreloadSlot): Boolean =
                    pageTurnHost.preloadTarget(slot)?.let { pageTurnHost.hasPreparedPage(slot, it) } == true

                var warmRetries = 0
                val warmWork = object : Runnable {
                    override fun run() {
                        if (pageTurnHost.released || navigationInFlight != null || !latestBackgroundPreparationEnabled.value ||
                            latestLayoutPreviewActive.value) return
                        val curlLookahead = latestPageTransition.value == "curl" && !latestContinuousScroll.value
                        val target = warmPageTarget()
                        val slot = EpubPageTurnHost.PreloadSlot.WARM
                        if (!pageTurnHost.canPrepareWarmPage(warmAheadSlot(),
                                allowUnreadyAhead = curlLookahead && target != null &&
                                    aheadPagePrepared(warmAheadSlot())) ||
                            !pageTurnHost.activeWebView.documentLifecycle.let {
                                it.isStable(it.configurationGeneration, it.layoutRevision) }) {
                            // Keep an in-flight warm document until the new ahead slot is
                            // known: it may be adopted instead of loading the chapter again.
                            // The next commit schedules again, so polling stops after a few seconds.
                            if (warmRetries++ < EPUB_WARM_RETRY_LIMIT) pageTurnHost.postDelayed(this, 50L)
                            return
                        }
                        if (target == null) {
                            pageTurnHost.discardWarmPage()
                            return
                        }
                        if (pageTurnHost.ensureWarmPage()) updatePreload(slot, target)
                    }
                }

                fun scheduleWarmPage() {
                    pageTurnHost.removeCallbacks(warmWork)
                    warmRetries = 0
                    // The fourth view is independent of the animated sheets.
                    // Start ahead as soon as the next page is ready, including
                    // while a prepared automatic cross-chapter turn is moving.
                    pageTurnHost.post(warmWork)
                }

                val adjacentPreloads = EpubPreloadScheduler(
                    post = { work, delay -> if (!pageTurnHost.released) pageTurnHost.postDelayed(work, delay) },
                    remove = { pageTurnHost.removeCallbacks(it) },
                    foregroundReady = {
                        !pageTurnHost.released && navigationInFlight == null &&
                            latestAheadPreparationEnabled.value && !latestLayoutPreviewActive.value &&
                            pageTurnHost.canPrepareAdjacentPage() &&
                            pageTurnHost.activeWebView.documentLifecycle.let {
                                it.isStable(it.configurationGeneration, it.layoutRevision)
                            }
                    },
                    prepared = pageTurnHost::hasPreparedPage,
                    prepare = ::updatePreload,
                    onAheadReady = ::scheduleWarmPage,
                    onIdle = ::scheduleWarmPage
                )

                var webChapterPreparation: Job? = null
                var webChapterPreparationTarget: Int? = null

                fun updateAdjacentPreloads(currentChapter: Int, currentPage: Int, pageCount: Int) {
                    if (!latestAheadPreparationEnabled.value) return
                    if (pageTurnHost.released || navigationInFlight != null || latestLayoutPreviewActive.value) return
                    val fullPreparation = latestBackgroundPreparationEnabled.value
                    val (adjacentPrevious, adjacentNext) = epubAdjacentPreloadTargets(
                        currentChapter, currentPage, pageCount, session.chapterCount,
                        latestContinuousScroll.value
                    )
                    val previous = adjacentPrevious.takeIf { fullPreparation || recentTurnDirection < 0 }
                    val next = adjacentNext.takeIf { fullPreparation || recentTurnDirection >= 0 }
                    val position = EpubPageTarget(currentChapter, currentPage)
                    lastPreloadPosition?.let { old ->
                        val delta = if (old.chapterIndex == currentChapter) currentPage.compareTo(old.pageIndex)
                            else currentChapter.compareTo(old.chapterIndex)
                        if (delta != 0) {
                            recentTurnDirection = delta
                            recentTurnTimes.addLast(android.os.SystemClock.uptimeMillis())
                            if (recentTurnTimes.size > 32) recentTurnTimes.removeFirst()
                        }
                    }
                    lastPreloadPosition = position
                    // Convert the chapters ahead off the main thread for every page animation,
                    // so their WebView request is answered from memory. Two ahead: runs of
                    // one-page chapters are crossed faster than a single conversion.
                    if (!latestContinuousScroll.value && session is EpubRenderSession) {
                        val nextChapter = currentChapter + recentTurnDirection
                        if (nextChapter in 0 until session.chapterCount &&
                            nextChapter != webChapterPreparationTarget
                        ) {
                            webChapterPreparationTarget = nextChapter
                            webChapterPreparation?.cancel()
                            val direction = recentTurnDirection
                            webChapterPreparation = ruleScope.launch(Dispatchers.IO) {
                                session.prepareWebChapter(nextChapter)
                                val beyond = nextChapter + direction
                                if (isActive && beyond in 0 until session.chapterCount) {
                                    session.prepareWebChapter(beyond)
                                }
                            }
                        }
                    }
                    if (latestPageTransition.value == "curl") {
                        val ahead = if (recentTurnDirection < 0) EpubPageTurnHost.PreloadSlot.PREVIOUS
                            else EpubPageTurnHost.PreloadSlot.NEXT
                        val target = if (recentTurnDirection < 0) previous else next
                        target?.let { adoptMatchingWarmPage(ahead, it) }
                    }
                    if (adjacentPrevious == null) updatePreload(EpubPageTurnHost.PreloadSlot.PREVIOUS, null)
                    if (adjacentNext == null) updatePreload(EpubPageTurnHost.PreloadSlot.NEXT, null)
                    adjacentPreloads.update(position, previous, next, recentTurnDirection)
                    if (fullPreparation) scheduleWarmPage()
                }

                fun invalidateAdjacentPreloads() {
                    webChapterPreparation?.cancel()
                    webChapterPreparationTarget = null
                    adjacentPreloads.cancel()
                    EpubTurnTrace.log("preload_reset",
                        "prevLoaded" to pageTurnHost.preloadView(EpubPageTurnHost.PreloadSlot.PREVIOUS)
                            ?.let(loadedChapterByView::get),
                        "nextLoaded" to pageTurnHost.preloadView(EpubPageTurnHost.PreloadSlot.NEXT)
                            ?.let(loadedChapterByView::get),
                        "warm" to if (pageTurnHost.warmWebView != null) 1 else 0)
                    pageTurnHost.removeCallbacks(warmWork)
                    pageTurnHost.discardWarmPage()
                    updatePreload(EpubPageTurnHost.PreloadSlot.PREVIOUS, null)
                    updatePreload(EpubPageTurnHost.PreloadSlot.NEXT, null)
                }

                fun restoreAdjacentPreloads() {
                    val current = pageTurnHost.currentPageTarget()
                    if (current.chapterIndex >= 0) {
                        updateAdjacentPreloads(
                            current.chapterIndex,
                            current.pageIndex,
                            pageTurnHost.currentPageCount()
                        )
                    }
                }

                fun clearNavigationPreparation(inFlight: EpubNavigationInFlight) {
                    if (inFlight.slot != null) {
                        inFlight.view.stopLoading()
                        loadedChapterByView.remove(inFlight.view)
                        loadingChapterByView.remove(inFlight.view)
                        preloadRequestByView.remove(inFlight.view)
                        preparedPageByView.remove(inFlight.view)
                        pageTurnHost.markPreloadFailed(
                            inFlight.slot,
                            inFlight.requestedTarget,
                            inFlight.generation
                        )
                    } else {
                        activeVisualRequestByView[inFlight.view] =
                            (activeVisualRequestByView[inFlight.view] ?: 0L) + 1L
                        if (!inFlight.request.restoreSourceOnCancel || !inFlight.destinationApplied) {
                            activePageHandoffByView.remove(inFlight.view)
                            return
                        }
                        if (inFlight.request.origin == EpubNavigationOrigin.TTS && !latestTtsFollowEnabled.value) {
                            activePageHandoffByView.remove(inFlight.view)
                            return
                        }
                        activePageHandoffByView[inFlight.view] = EpubPageHandoff(
                            EpubPageTarget(inFlight.request.sourceChapterIndex, inFlight.request.sourcePageIndex.coerceAtLeast(0))
                        )
                        inFlight.view.evaluateJavascript(
                            "window.LumiReader&&window.LumiReader.goToPage(" +
                                inFlight.request.sourcePageIndex.coerceAtLeast(0) + ");",
                            null
                        )
                    }
                }

                fun cancelNavigation(operationId: Long?, replaced: Boolean) {
                    val inFlight = navigationInFlight ?: return
                    if (operationId != null && inFlight.request.operationId != operationId) return
                    if (!navigationTracker.finish(inFlight.request.operationId)) return
                    logNavigation(
                        inFlight.request,
                        event = "epub_navigation_cancelled",
                        result = if (replaced) "replaced" else "cancelled"
                    )
                    navigationInFlight = null
                    pageTurnHost.activeWebView.evaluateJavascript(
                        "window.LumiReader&&window.LumiReader.cancelChapterTurn();", null)
                    clearNavigationPreparation(inFlight)
                    restoreAdjacentPreloads()
                    latestNavigationResult.value(
                        EpubNavigationResult.Cancelled(inFlight.request.operationId, replaced)
                    )
                }

                fun failNavigation(
                    inFlight: EpubNavigationInFlight,
                    reason: EpubNavigationFailureReason
                ) {
                    if (navigationInFlight !== inFlight ||
                        !navigationTracker.finish(inFlight.request.operationId)
                    ) return
                    val event = if (reason == EpubNavigationFailureReason.TIMEOUT) {
                        "epub_navigation_timed_out"
                    } else {
                        "epub_navigation_failed"
                    }
                    logNavigation(
                        inFlight.request,
                        event = event,
                        level = DiagnosticLevel.WARN,
                        result = "failed",
                        reason = reason
                    )
                    navigationInFlight = null
                    pageTurnHost.cancelPendingInput("nav_failed")
                    pageTurnHost.activeWebView.evaluateJavascript(
                        "window.LumiReader&&window.LumiReader.cancelChapterTurn();", null)
                    clearNavigationPreparation(inFlight)
                    restoreAdjacentPreloads()
                    latestNavigationResult.value(
                        EpubNavigationResult.Failed(inFlight.request.operationId, reason)
                    )
                }

                fun commitNavigation(
                    inFlight: EpubNavigationInFlight,
                    pageIndex: Int,
                    pageCount: Int,
                    pageSerial: Long,
                    locatorJson: String?,
                    reverseAxis: Boolean
                ) {
                    if (pageTurnHost.released || navigationInFlight !== inFlight ||
                        !navigationTracker.accepts(inFlight.request.operationId) ||
                        inFlight.commitPending ||
                        loadedChapterByView[inFlight.view] !=
                            inFlight.request.targetChapterIndex ||
                        loadingChapterByView[inFlight.view] != null ||
                        !epubDocumentMessageMatches(
                            inFlight.view.url,
                            inFlight.expectedDocumentUrl
                        )
                    ) return
                    inFlight.commitPending = true
                    val generation = inFlight.view.documentLifecycle.configurationGeneration
                    val revision = inFlight.view.documentLifecycle.layoutRevision
                    fun currentLayout(): Boolean = !inFlight.view.released &&
                        inFlight.view.documentLifecycle.isStable(generation, revision) &&
                        navigationInFlight === inFlight
                    val requestId = System.nanoTime()
                    latestNavigationStage.value(
                        inFlight.request.operationId,
                        EpubNavigationStage.WAITING_FOR_FRAME
                    )
                    inFlight.view.postVisualStateCallback(
                        requestId,
                        object : WebView.VisualStateCallback() {
                            override fun onComplete(completedRequestId: Long) {
                                if (!currentLayout()) {
                                    inFlight.commitPending = false
                                    inFlight.destinationApplied = false
                                    if (navigationInFlight === inFlight) inFlight.view.evaluateJavascript(
                                        "window.LumiReader&&window.LumiReader.reportLayoutStatus();", null)
                                    return
                                }
                                if (completedRequestId != requestId ||
                                    navigationInFlight !== inFlight ||
                                    !navigationTracker.accepts(inFlight.request.operationId)
                                ) return
                                inFlight.view.runAfterNextDraw {
                                    if (!currentLayout()) {
                                        inFlight.commitPending = false
                                        inFlight.destinationApplied = false
                                        if (navigationInFlight === inFlight) inFlight.view.evaluateJavascript(
                                            "window.LumiReader&&window.LumiReader.reportLayoutStatus();", null)
                                        return@runAfterNextDraw
                                    }
                                    if (navigationInFlight !== inFlight ||
                                        !navigationTracker.accepts(inFlight.request.operationId) ||
                                        loadedChapterByView[inFlight.view] !=
                                            inFlight.request.targetChapterIndex ||
                                        loadingChapterByView[inFlight.view] != null ||
                                        !epubDocumentMessageMatches(
                                            inFlight.view.url,
                                            inFlight.expectedDocumentUrl
                                        )
                                    ) return@runAfterNextDraw
                                    logNavigation(
                                        inFlight.request,
                                        event = "epub_navigation_first_frame",
                                        result = "ready"
                                    )

                                    val outgoingView = pageTurnHost.activeWebView
                                    fun finishNavigation() {
                                        if (!currentLayout() || pageTurnHost.released ||
                                            !navigationTracker.accepts(inFlight.request.operationId)
                                        ) return
                                        if (inFlight.slot != null) {
                                            pageTurnHost.markPreloadReady(
                                                inFlight.slot,
                                                inFlight.requestedTarget,
                                                inFlight.generation,
                                                pageIndex,
                                                pageCount,
                                                inFlight.view
                                            )
                                            val promoted = pageTurnHost.promotePreparedPage(
                                                inFlight.slot,
                                                EpubPageTarget(
                                                    inFlight.request.targetChapterIndex,
                                                    pageIndex
                                                ),
                                                pageCount
                                            )
                                            if (!promoted) {
                                                failNavigation(
                                                    inFlight,
                                                    EpubNavigationFailureReason.DOCUMENT_ERROR
                                                )
                                                return
                                            }
                                        } else {
                                            pageTurnHost.setCurrentPage(
                                                inFlight.request.targetChapterIndex,
                                                pageIndex,
                                                pageCount
                                            )
                                        }

                                        if (!navigationTracker.finish(inFlight.request.operationId)) {
                                            return
                                        }
                                        logNavigation(
                                            inFlight.request,
                                            event = "epub_navigation_committed",
                                            result = "success"
                                        )
                                        navigationInFlight = null
                                        val activeView = pageTurnHost.activeWebView
                                        pageTurnHost.endLayoutPreview()
                                        if (outgoingView !== activeView && latestContinuousScroll.value) {
                                            outgoingView.evaluateJavascript(
                                                "window.LumiReader&&window.LumiReader.finishChapterTurn();", null)
                                        }
                                        activeView.documentLifecycle.markPresented()
                                        loadedChapter.value = inFlight.request.targetChapterIndex
                                        loadedChapterByView[activeView] = inFlight.request.targetChapterIndex
                                        loadingChapterByView.remove(activeView)
                                        activeDocumentUrl.value = inFlight.expectedDocumentUrl
                                        configuredKey.value = activeConfigurationKey(
                                            inFlight.request.targetChapterIndex
                                        )
                                        chapterLoadPending.value = false
                                        readyChapter.value = inFlight.request.targetChapterIndex
                                        activePageCount.value = pageCount
                                        preparedPageByView.remove(activeView)
                                        preloadRequestByView.remove(activeView)
                                        if (latestContinuousScroll.value) activePageHandoffByView.remove(activeView)
                                        else activePageHandoffByView[activeView] = EpubPageHandoff(
                                            EpubPageTarget(inFlight.request.targetChapterIndex, pageIndex), pageSerial)
                                        pageSerial.takeIf { it >= 0L }?.let {
                                            minimumActivePageSerialByView[activeView] = it
                                        } ?: minimumActivePageSerialByView.remove(activeView)
                                        pageTurnHost.setReverseAxis(reverseAxis)
                                        webViewState.value = activeView
                                        readyTtsPageViewByChapter[inFlight.request.targetChapterIndex] = activeView
                                        publishTtsPageViews()
                                        restoreActiveHighlights(
                                            activeView,
                                            EpubPageTarget(inFlight.request.targetChapterIndex, pageIndex)
                                        )
                                        updateAdjacentPreloads(
                                            inFlight.request.targetChapterIndex,
                                            pageIndex,
                                            pageCount
                                        )
                                        lastSuccessfulPosition.value = EpubReadingPosition(
                                            inFlight.request.targetChapterIndex, pageIndex, pageCount, locatorJson)
                                        if (!latestContinuousPagination.value) latestPageCountConfirmed.value(
                                            activeView.pageIndexSignature, inFlight.request.targetChapterIndex, pageCount)
                                        latestPageChanged.value(
                                            inFlight.request.targetChapterIndex,
                                            pageIndex,
                                            pageCount,
                                            locatorJson
                                        )
                                        latestNavigationResult.value(
                                            EpubNavigationResult.Committed(
                                                inFlight.request.operationId,
                                                inFlight.request.targetChapterIndex,
                                                pageIndex,
                                                pageCount,
                                                locatorJson
                                            )
                                        )
                                    }

                                    if (inFlight.slot != null &&
                                        (latestContinuousScroll.value || latestPageTransition.value == "fade") &&
                                        (inFlight.request.origin == EpubNavigationOrigin.CHAPTER_CONTROL ||
                                            inFlight.request.origin == EpubNavigationOrigin.PAGE_TURN)
                                    ) {
                                        pageTurnHost.markPreloadReady(inFlight.slot,
                                            inFlight.requestedTarget, inFlight.generation,
                                            pageIndex, pageCount, inFlight.view)
                                        latestNavigationStage.value(
                                            inFlight.request.operationId,
                                            EpubNavigationStage.ANIMATING
                                        )
                                        if (!pageTurnHost.fadePreparedChapter(
                                                inFlight.slot,
                                                EpubPageTarget(inFlight.request.targetChapterIndex, pageIndex),
                                                onComplete = ::finishNavigation,
                                                onInvalidated = {
                                                    failNavigation(inFlight, EpubNavigationFailureReason.DOCUMENT_ERROR)
                                                },
                                                verticalMotion = latestContinuousScroll.value,
                                                durationMs = if (latestContinuousScroll.value) VisualMotion.durationMillis(360)
                                                    else latestPageTransitionDurationMs.value
                                            )) {
                                            failNavigation(inFlight, EpubNavigationFailureReason.DOCUMENT_ERROR)
                                        }
                                    } else {
                                        finishNavigation()
                                    }
                                }
                            }
                        }
                    )
                }

                fun applyNavigationDestination(inFlight: EpubNavigationInFlight) {
                    if (navigationInFlight !== inFlight ||
                        !navigationTracker.accepts(inFlight.request.operationId) ||
                        inFlight.destinationApplied
                    ) return
                    inFlight.destinationApplied = true
                    val command = when (val destination = inFlight.request.destination) {
                        EpubNavigationDestination.ChapterStart ->
                            "reader.goToPage(0);"
                        is EpubNavigationDestination.Page -> {
                            destination.chapterFraction?.let { fraction ->
                                "reader.goToProgression(" +
                                    fraction.coerceIn(0f, 1f) + ");"
                            } ?: "reader.goToPage(" +
                                destination.index.coerceAtLeast(0) + ");"
                        }
                        is EpubNavigationDestination.Fragment ->
                            "if(reader.goToFragment(" +
                                JSONObject.quote(destination.value) +
                                ")===false)return JSON.stringify({result:'target_missing'});"
                        is EpubNavigationDestination.Locator -> {
                            val locator = runCatching { JSONObject(destination.json) }.getOrNull()
                            if (locator == null) {
                                failNavigation(
                                    inFlight,
                                    EpubNavigationFailureReason.TARGET_NOT_FOUND
                                )
                                return
                            }
                            "if(reader.restore(" + locator.toString() +
                                ")===false)return JSON.stringify({result:'target_missing'});"
                        }
                    }
                    latestNavigationStage.value(
                        inFlight.request.operationId,
                        EpubNavigationStage.CONFIGURING
                    )
                    inFlight.view.evaluateJavascript(
                        "(function(){var reader=window.LumiReader;" +
                            "if(!reader||!reader.currentPosition)" +
                            "return JSON.stringify({result:'not_ready'});try{" + command +
                            "return JSON.stringify({result:'ok',payload:reader.currentPosition()});}" +
                            "catch(e){return JSON.stringify({result:'execution_error'});}})()"
                    ) { result ->
                        if (navigationInFlight !== inFlight) return@evaluateJavascript
                        val decoded = runCatching {
                            JSONArray("[$result]").optString(0)
                        }.getOrNull()
                        val response = decoded?.let {
                            runCatching { JSONObject(it) }.getOrNull()
                        }
                        when (response?.optString("result")) {
                            "execution_error" -> failNavigation(inFlight, EpubNavigationFailureReason.SCRIPT_EXECUTION_ERROR)
                            "not_ready" -> failNavigation(
                                inFlight,
                                EpubNavigationFailureReason.SCRIPT_NOT_READY
                            )
                            "target_missing" -> failNavigation(
                                inFlight,
                                EpubNavigationFailureReason.TARGET_NOT_FOUND
                            )
                            "ok" -> {
                                val payload = response.optJSONObject("payload")
                                if (payload == null) {
                                    failNavigation(
                                        inFlight,
                                        EpubNavigationFailureReason.SCRIPT_NOT_READY
                                    )
                                    return@evaluateJavascript
                                }
                                val pageIndex = payload.optInt("pageIndex", 0).coerceAtLeast(0)
                                val pageCount = payload.optInt("pageCount", 1).coerceAtLeast(1)
                                val locator = payload.optJSONObject("locator")?.withChapterHref(
                                    session.chapterHref(inFlight.request.targetChapterIndex)
                                )?.toString()
                                val packageRtl = session.pageProgressionDirection(
                                    inFlight.request.targetChapterIndex
                                ) == EpubPageProgressionDirection.RTL
                                commitNavigation(
                                    inFlight,
                                    pageIndex,
                                    pageCount,
                                    payload.optLong("pageSerial", -1L),
                                    locator,
                                    payload.optBoolean("reverseAxis", packageRtl)
                                )
                            }
                            else -> failNavigation(
                                inFlight,
                                EpubNavigationFailureReason.SCRIPT_NOT_READY
                            )
                        }
                    }
                }

                fun handleNavigationMessage(
                    view: EpubContentWebView,
                    type: String,
                    payload: JSONObject,
                    messageDocumentUrl: String
                ): Boolean {
                    val inFlight = navigationInFlight ?: return false
                    if (inFlight.view !== view ||
                        !navigationTracker.accepts(inFlight.request.operationId) ||
                        !epubDocumentMessageMatches(
                            messageDocumentUrl,
                            inFlight.expectedDocumentUrl
                        )
                    ) return false
                    if (type == "layoutStable") {
                        if (inFlight.slot != null && !inFlight.configurationSubmitted) return true
                        inFlight.sawReady = true
                        logNavigation(
                            inFlight.request,
                            event = "epub_navigation_script_ready",
                            result = "ready"
                        )
                        applyNavigationDestination(inFlight)
                        return true
                    }
                    if (type != "page") return inFlight.slot != null
                    if (!inFlight.sawReady) return true
                    return true
                }

                fun configureNavigationView(inFlight: EpubNavigationInFlight) {
                    if (navigationInFlight !== inFlight) return
                    if (inFlight.view.deferForRuleHighlights(ruleScope, latestRuleHighlights,
                            inFlight.request.targetChapterIndex) { configureNavigationView(inFlight) }
                    ) return
                    latestNavigationStage.value(
                        inFlight.request.operationId,
                        EpubNavigationStage.CONFIGURING
                    )
                    inFlight.configurationSubmitted = true
                    val renditionLayout = session.renditionLayout(
                        inFlight.request.targetChapterIndex
                    )
                    val pagingMode = epubDocumentPagingMode(
                        latestContinuousScroll.value,
                        latestPageTransition.value,
                        renditionLayout,
                        session.isMediaOnlyPage(inFlight.request.targetChapterIndex)
                    )
                    inFlight.view.settings.textZoom = epubTextZoom(latestFontSizeSp.value, renditionLayout)
                    configureReader(
                        view = inFlight.view,
                        paginationSignature = latestPaginationSignature.value,
                        session = session,
                        chapterIndex = inFlight.request.targetChapterIndex,
                        fontType = latestFontType.value,
                        fontFilePath = latestFontFilePath.value,
                        letterSpacingDp = latestLetterSpacingDp.value,
                        textSpacing = latestTextSpacing.value,
                        bodyFontWeight = latestBodyFontWeight.value,
                        textColorOverride = latestTextColorOverride.value,
                        theme = latestTheme.value,
                        coverBackgroundColor = latestCoverBackgroundColor.value?.takeIf {
                            inFlight.request.targetChapterIndex == 0
                        },
                        readerBackgroundColor = latestReaderBackgroundColorOverride.value,
                        autoTextColor = latestAutoTextColor.value,
                        readerBackgroundHasImage = latestReaderBackgroundImagePath.value != null,
                        readerBackgroundUrl = session.readerBackgroundUrl(latestReaderBackgroundImagePath.value),
                        textAlignment = latestTextAlignment.value,
                        preservePublisherBackground = latestPreservePublisherBackground.value,
                        imagePageCrop = latestImagePageCrop.value,
                        publisherPaintOnly = latestPublisherPaintOnly.value,
                        restoreProgressionInclusive = latestRestoreProgressionInclusive.value,
                        bionicReadingEnabled = latestBionicReadingEnabled.value,
                        chineseMode = latestChineseMode.value,
                        punctuationWidth = latestPunctuationWidth.value,
                        restoreLocatorJson = null,
                        restoreProgression = 0f,
                        longPressSelectionRange = latestLongPressSelectionRange.value,
                        initialFragment = null,
                        continuousScroll = latestContinuousScroll.value,
                        nativePagingEnabled = pagingMode.nativePaging,
                        pageTransition = pagingMode.transition,
                        pageTransitionDurationMs = latestPageTransitionDurationMs.value,
                        edgeTapMode = latestEdgeTapMode.value,
                        marginTopDp = latestMarginTopDp.value,
                        marginRightDp = latestMarginRightDp.value,
                        marginBottomDp = latestMarginBottomDp.value,
                        marginLeftDp = latestMarginLeftDp.value,
                        notes = notesForChapter(inFlight.request.targetChapterIndex),
                        ruleFonts = fontsForHighlights(),
                        annotationStyle = latestAnnotationStyle.value,
                        locatorRequest = null,
                        pageRequest = null,
                        onConfigured = { configured ->
                            if (!configured && navigationInFlight === inFlight) {
                                failNavigation(
                                    inFlight,
                                    when (inFlight.view.configurationFailureReason) {
                                        EpubInitialLoadFailureReason.SCRIPT_EXECUTION_ERROR -> EpubNavigationFailureReason.SCRIPT_EXECUTION_ERROR
                                        EpubInitialLoadFailureReason.MAIN_FRAME_ERROR -> EpubNavigationFailureReason.DOCUMENT_ERROR
                                        else -> EpubNavigationFailureReason.SCRIPT_NOT_READY
                                    }
                                )
                            }
                        }
                    )
                }

                fun startNavigation(request: EpubNavigationRequest) {
                    if (pageTurnHost.released) return
                    if (navigationInFlight?.request == request) return
                    pageTurnHost.removeCallbacks(warmWork)
                    pageTurnHost.discardWarmPage()
                    pageTurnHost.cancelPendingInput("nav_start")
                    navigationInFlight?.let {
                        cancelNavigation(it.request.operationId, replaced = true)
                    }
                    if (request.targetChapterIndex !in 0 until session.chapterCount) {
                        logNavigation(
                            request,
                            event = "epub_navigation_failed",
                            level = DiagnosticLevel.WARN,
                            result = "failed",
                            reason = EpubNavigationFailureReason.INVALID_TARGET
                        )
                        latestNavigationResult.value(
                            EpubNavigationResult.Failed(
                                request.operationId,
                                EpubNavigationFailureReason.INVALID_TARGET
                            )
                        )
                        return
                    }
                    navigationTracker.begin(request.operationId)
                    val activeView = pageTurnHost.activeWebView
                    val activeLifecycle = activeView.documentLifecycle
                    // loadedChapter is assigned when loading starts, not when the document
                    // and its current configuration are ready. Cold restores must use the
                    // normal staged configuration/ready/frame pipeline.
                    val activeDocumentReady = loadedChapterByView[activeView] == request.targetChapterIndex &&
                        loadingChapterByView[activeView] == null &&
                        !chapterLoadPending.value &&
                        configuredKey.value == activeConfigurationKey(request.targetChapterIndex) &&
                        epubDocumentMessageMatches(activeView.url, session.chapterUrl(request.targetChapterIndex)) &&
                        activeLifecycle.isStable(activeLifecycle.configurationGeneration, activeLifecycle.layoutRevision)
                    val inPlace = !request.requiresStaging(loadedChapter.value, activeDocumentReady)
                    val slot = if (inPlace) {
                        null
                    } else {
                        listOf(
                            EpubPageTurnHost.PreloadSlot.NEXT,
                            EpubPageTurnHost.PreloadSlot.PREVIOUS
                        ).firstOrNull { candidate ->
                            val candidateView = pageTurnHost.preloadView(candidate) ?: return@firstOrNull false
                            (loadedChapterByView[candidateView] == request.targetChapterIndex ||
                                loadingChapterByView[candidateView] == request.targetChapterIndex) &&
                                epubDocumentMessageMatches(
                                    candidateView.url,
                                    session.chapterUrl(request.targetChapterIndex)
                                )
                        } ?: EpubPageTurnHost.PreloadSlot.NEXT
                    }
                    val view = if (slot == null) activeView else pageTurnHost.ensurePreloadView(slot) ?: return
                    val generation = ++nextPreloadGeneration
                    val requestedTarget = EpubPageTarget(
                        request.targetChapterIndex,
                        request.destination.requestedPageIndex()
                    )
                    val expectedUrl = session.chapterUrl(request.targetChapterIndex).substringBefore('#')
                    val inFlight = EpubNavigationInFlight(
                        request = request,
                        view = view,
                        slot = slot,
                        generation = generation,
                        requestedTarget = requestedTarget,
                        expectedDocumentUrl = expectedUrl,
                        startedAtMs = SystemClock.elapsedRealtime(),
                        sawReady = inPlace
                    )
                    navigationInFlight = inFlight
                    latestNavigationStage.value(request.operationId, EpubNavigationStage.STARTING)
                    logNavigation(request, "epub_navigation_started", result = "started")
                    view.postDelayed({
                        if (navigationInFlight === inFlight &&
                            navigationTracker.accepts(request.operationId)
                        ) {
                            failNavigation(inFlight, EpubNavigationFailureReason.TIMEOUT)
                        }
                    }, EPUB_NAVIGATION_TIMEOUT_MS)

                    if (inPlace) {
                        logNavigation(request, "epub_navigation_script_ready", result = "ready")
                        applyNavigationDestination(inFlight)
                        return
                    }

                    val prepared = preparedPageByView[view]
                    val canReusePrepared = request.destination !is EpubNavigationDestination.Fragment &&
                        request.destination !is EpubNavigationDestination.Locator &&
                        prepared != null &&
                        view.documentLifecycle.isStable(prepared.configurationGeneration, prepared.layoutRevision) &&
                        preloadConfigurationByView[view] == preloadConfigurationKey(request.targetChapterIndex) &&
                        slot != null &&
                        pageTurnHost.isPreloadReady(slot) &&
                        pageTurnHost.preloadTarget(slot) == prepared.actualTarget &&
                        prepared.actualTarget.chapterIndex == request.targetChapterIndex &&
                        request.destination.matchesPage(
                            prepared.actualTarget.pageIndex,
                            prepared.pageCount
                        )
                    if (canReusePrepared) {
                        // Adopt the cached layout into this operation's identity. If the
                        // layout changes before drawing, a later ready frame can still commit.
                        pageTurnHost.markPreloadLoading(requireNotNull(slot), requestedTarget, generation)
                        inFlight.sawReady = true
                        inFlight.configurationSubmitted = true
                        inFlight.destinationApplied = true
                        logNavigation(
                            request,
                            "epub_navigation_resource_response",
                            result = "reused"
                        )
                        logNavigation(
                            request,
                            "epub_navigation_page_finished",
                            result = "reused"
                        )
                        logNavigation(request, "epub_navigation_script_ready", result = "ready")
                        commitNavigation(
                            inFlight,
                            prepared.actualTarget.pageIndex,
                            prepared.pageCount,
                            prepared.pageSerial,
                            prepared.locatorJson,
                            prepared.reverseAxis
                        )
                        return
                    }

                    preparedPageByView.remove(view)
                    minimumActivePageSerialByView.remove(view)
                    activePageHandoffByView.remove(view)
                    forgetTtsPageView(view)
                    preloadRequestByView[view] = EpubPreloadRequest(
                        requestedTarget, generation, preloadConfigurationKey(requestedTarget.chapterIndex)
                    )
                    pageTurnHost.markPreloadLoading(
                        requireNotNull(slot),
                        requestedTarget,
                        generation
                    )
                    latestNavigationStage.value(
                        request.operationId,
                        EpubNavigationStage.LOADING_DOCUMENT
                    )
                    if (loadedChapterByView[view] == request.targetChapterIndex &&
                        loadingChapterByView[view] == null &&
                        view.url.orEmpty().substringBefore('#') == expectedUrl
                    ) {
                        logNavigation(
                            request,
                            "epub_navigation_resource_response",
                            result = "reused"
                        )
                        logNavigation(
                            request,
                            "epub_navigation_page_finished",
                            result = "reused"
                        )
                        configureNavigationView(inFlight)
                    } else if (loadingChapterByView[view] == request.targetChapterIndex &&
                        epubDocumentMessageMatches(view.url, expectedUrl)
                    ) {
                        // Keep an in-progress scroll preload. onPageFinished will configure
                        // it for this navigation; reloading would discard useful work.
                    } else {
                        loadedChapterByView.remove(view)
                        loadingChapterByView[view] = request.targetChapterIndex
                        preloadConfigurationByView.remove(view)
                        traceDocumentLoad(view, slot, request.targetChapterIndex,
                            "nav_" + request.origin.name.lowercase())
                        view.loadUrl(session.chapterUrl(request.targetChapterIndex))
                    }
                }

                fun handlePreparedMessage(
                    view: EpubContentWebView,
                    payload: JSONObject,
                    messageDocumentUrl: String
                ) {
                    val request = preloadRequestByView[view] ?: return
                    val configurationGeneration = payload.optLong("configurationGeneration", -1L)
                    val layoutRevision = payload.optLong("layoutRevision", -1L)
                    if (payload.optInt("requestToken", Int.MIN_VALUE) != request.generation) return
                    val target = request.target
                    val expectedUrl = session.chapterUrl(target.chapterIndex).substringBefore('#')
                    if (!epubDocumentMessageMatches(messageDocumentUrl, expectedUrl) ||
                        loadedChapterByView[view] != target.chapterIndex ||
                        loadingChapterByView[view] != null
                    ) return
                    if (view.url.orEmpty().substringBefore('#') != expectedUrl) return
                    val layout = configurationGeneration to layoutRevision
                    if (request.reportedLayout == layout) return
                    val actualPage = payload.optInt("pageIndex", 0).coerceAtLeast(0)
                    val actualCount = payload.optInt("pageCount", 1).coerceAtLeast(1)
                    val pageSerial = payload.optLong("pageSerial", -1L)
                    val actualTarget = EpubPageTarget(target.chapterIndex, actualPage)
                    val locator = payload.optJSONObject("locator")?.withChapterHref(
                        session.chapterHref(target.chapterIndex)
                    )?.toString()
                    val packageRtl = session.pageProgressionDirection(target.chapterIndex) ==
                        EpubPageProgressionDirection.RTL
                    val reverseAxis = payload.optBoolean("reverseAxis", packageRtl)
                    val targetReached = epubPageTargetMatchesPayload(
                        requested = target,
                        actualPageIndex = actualPage,
                        actualPageCount = actualCount
                    )
                    if (!targetReached) return
                    request.reportedLayout = layout
                    request.reportedPageCount = actualCount
                    val curl = latestPageTransition.value == "curl"
                    if (curl && target.chapterIndex != pageTurnHost.currentPageTarget().chapterIndex &&
                        pageTurnHost.preloadSlotOf(view) == warmAheadSlot()
                    ) scheduleWarmPage()
                    if (curl) {
                        val rules = latestRuleHighlights.value
                        if (rules == null || rules.notes(target.chapterIndex) != null) {
                            applyHighlights(view, notesForChapter(target.chapterIndex),
                                fontsForHighlights(), latestAnnotationStyle.value)
                        }
                        applyCurrentTtsHighlight(view, target.chapterIndex)
                    }
                    val visualRequestId = System.nanoTime()
                    val visualRequestedAt = if (EpubTurnTrace.enabled) SystemClock.uptimeMillis() else 0L
                    view.postVisualStateCallback(
                        visualRequestId,
                        object : WebView.VisualStateCallback() {
                            override fun onComplete(requestId: Long) {
                                if (requestId != visualRequestId ||
                                    !view.documentLifecycle.isStable(configurationGeneration, layoutRevision) ||
                                    preloadRequestByView[view] !== request ||
                                    resolvedPreloadSlot(
                                        pageTurnHost.roleOf(view),
                                        request.generation,
                                        preloadRequestByView[view]?.generation
                                    ) == null
                                ) return
                                val visualReadyAt = if (EpubTurnTrace.enabled) SystemClock.uptimeMillis() else 0L
                                val publishPrepared = publish@{
                                    if (!view.documentLifecycle.isStable(configurationGeneration, layoutRevision)) return@publish
                                    if (preloadRequestByView[view] !== request) return@publish
                                    if (!epubDocumentMessageMatches(
                                            messageDocumentUrl,
                                            expectedUrl
                                        ) || loadedChapterByView[view] != target.chapterIndex ||
                                        loadingChapterByView[view] != null
                                    ) {
                                        return@publish
                                    }
                                    val currentSlot = resolvedPreloadSlot(
                                        pageTurnHost.roleOf(view),
                                        request.generation,
                                        preloadRequestByView[view]?.generation
                                    ) ?: return@publish
                                    if (EpubTurnTrace.enabled) {
                                        EpubTurnTrace.log("preload_visual_fence", "wv" to view.traceId,
                                            "slot" to currentSlot, "target" to actualTarget.traceLabel(),
                                            "visualMs" to visualReadyAt - visualRequestedAt,
                                            "drawMs" to SystemClock.uptimeMillis() - visualReadyAt)
                                    }
                                    preparedPageByView[view] = EpubPreparedPage(
                                        requestedTarget = target,
                                        generation = request.generation,
                                        configurationGeneration = configurationGeneration,
                                        layoutRevision = layoutRevision,
                                        actualTarget = actualTarget,
                                        pageCount = actualCount,
                                        pageSerial = pageSerial,
                                        locatorJson = locator,
                                        reverseAxis = reverseAxis
                                    )
                                    pageTurnHost.markPreloadReady(
                                        currentSlot,
                                        target,
                                        request.generation,
                                        actualPage,
                                        actualCount,
                                        view
                                    )
                                    adjacentPreloads.onPrepared()
                                    readyTtsPageViewByChapter[target.chapterIndex] = view
                                    publishTtsPageViews()
                                    if (latestPageTransition.value != "curl") applyCurrentTtsHighlight(view, target.chapterIndex)
                                }
                                view.runAfterNextDraw(publishPrepared)
                            }
                        }
                    )
                }

                fun revealStableDocument(view: EpubContentWebView, generation: Long, revision: Long) {
                    if (pageTurnHost.ownsPage(view)) return
                    if (!view.documentLifecycle.claimReveal(generation, revision)) return
                    if (pageTurnHost.hasPendingPageHandoff()) return
                    view.animate().cancel()
                    pageTurnHost.animate().cancel()
                    pageTurnHost.scaleX = 1f
                    pageTurnHost.scaleY = 1f
                    pageTurnHost.translationY = 0f
                    pageTurnHost.alpha = 1f
                    if (!latestBackgroundPreparationEnabled.value && !orientationPrewarm) {
                        // The reader's opening overlay provides the fade, including page furniture.
                        view.alpha = 1f
                    } else {
                        view.alpha = 0f
                        view.animate().alpha(1f).setDuration(VisualMotion.durationMillis(170L)).start()
                    }
                    if (com.huangder.lumibooks.BuildConfig.DEBUG) {
                        Log.d("EpubLayout", "visible generation=$generation revision=$revision " +
                            "loadToVisibleMs=${SystemClock.elapsedRealtime() - view.documentLoadStartedAt} " +
                            "continuous=${latestContinuousScroll.value}")
                    }
                }

                fun handleActiveMessage(
                    view: EpubContentWebView,
                    type: String,
                    payload: JSONObject,
                    messageChapterIndex: Int,
                    messageDocumentUrl: String
                ) {
                    if (pageTurnHost.roleOf(view) != EpubPageTurnHost.WebViewRole.ACTIVE) return
                    if (loadedChapterByView[view] != messageChapterIndex ||
                        loadingChapterByView[view] != null ||
                        !epubDocumentMessageMatches(
                            messageDocumentUrl,
                            session.chapterUrl(messageChapterIndex)
                        )
                    ) return
                    when (type) {
                        "footnotePopover" -> view.footnotePopoverVisible = payload.optBoolean("visible")
                        "manualScroll" -> latestManualScrollStarted.value()
                        "ttsVisibility" -> {
                            val generation = latestTtsViewportGeneration.value
                            val sentence = latestTtsCurrentSentence.value
                            if (generation != null && sentence != null && pageTurnHost.activeWebView === view &&
                                sentence.chapterIndex == messageChapterIndex &&
                                sentence.startOffset == payload.optInt("start", -1) &&
                                sentence.endOffset == payload.optInt("end", -1) && payload.has("visible")) {
                                latestTtsVisibility.value(generation, sentence, payload.optBoolean("visible"))
                            }
                        }
                        "manualScrollSettled" -> latestManualScrollSettled.value(messageChapterIndex,
                            payload.optInt("characterOffset", -1).takeIf { it >= 0 })
                        "autoScrollEnd" -> latestAutoScrollEnd.value()
                        "layoutStable", "page" -> {
                            val generation = payload.optLong("configurationGeneration", -1L)
                            val revision = payload.optLong("layoutRevision", -1L)
                            if (!view.documentLifecycle.isStable(generation, revision)) return
                            val expectedDocumentUrl = session.chapterUrl(messageChapterIndex)
                                .substringBefore('#')
                            if (view.url.orEmpty().substringBefore('#') != expectedDocumentUrl) return
                            val pageIndex = payload.optInt("pageIndex", 0).coerceAtLeast(0)
                            val pageCount = payload.optInt("pageCount", 1).coerceAtLeast(1)
                            val pageSerial = payload.optLong("pageSerial", -1L)
                            val requestAtReceipt = preloadRequestByView[view]
                            if (requestAtReceipt != null &&
                                !epubPageTargetMatchesPayload(
                                    requested = requestAtReceipt.target,
                                    actualPageIndex = pageIndex,
                                    actualPageCount = pageCount
                                )
                            ) return
                            val minimumPageSerial = minimumActivePageSerialByView[view]
                            if (!isEpubPageNotificationCurrent(pageSerial, minimumPageSerial)) return
                            // A notification for the promotion's serial must confirm that page.
                            // Later serials may describe a new turn on the same document.
                            if (activePageHandoffByView[view]?.accepts(messageChapterIndex, pageIndex, pageSerial) == false) return
                            fun activeCallbackStillCurrent(): Boolean {
                                if (!view.documentLifecycle.isCurrent(generation, revision)) return false
                                if (pageTurnHost.roleOf(view) !=
                                    EpubPageTurnHost.WebViewRole.ACTIVE ||
                                    loadedChapterByView[view] != messageChapterIndex
                                ) return false
                                val currentRequest = preloadRequestByView[view]
                                if (view.released || !isEpubPageNotificationCurrent(
                                        pageSerial, minimumActivePageSerialByView[view])) {
                                    return false
                                }
                                if (activePageHandoffByView[view]?.accepts(messageChapterIndex, pageIndex, pageSerial) == false) return false
                                return if (requestAtReceipt == null) {
                                    currentRequest == null
                                } else {
                                    currentRequest === requestAtReceipt
                                }
                            }
                            if (pageSerial >= 0) minimumActivePageSerialByView[view] = pageSerial
                            activePageCount.value = pageCount
                            val locator = payload.optJSONObject("locator")?.withChapterHref(
                                session.chapterHref(messageChapterIndex)
                            )?.toString()
                            val packageRtl = session.pageProgressionDirection(messageChapterIndex) ==
                                EpubPageProgressionDirection.RTL
                            pageTurnHost.setReverseAxis(
                                payload.optBoolean("reverseAxis", packageRtl)
                            )
                            val visualRequestId =
                                (activeVisualRequestByView[view] ?: 0L) + 1L
                            activeVisualRequestByView[view] = visualRequestId
                            view.postVisualStateCallback(
                                visualRequestId,
                                object : WebView.VisualStateCallback() {
                                    override fun onComplete(requestId: Long) {
                                        if (activeVisualRequestByView[view] != requestId ||
                                            !activeCallbackStillCurrent()
                                        ) return
                                        val commitPage = commit@{
                                            if (activeVisualRequestByView[view] != requestId ||
                                                !activeCallbackStillCurrent()
                                            ) return@commit
                                            pageTurnHost.setCurrentPage(
                                                messageChapterIndex,
                                                pageIndex,
                                                pageCount
                                            ) {
                                                // Reflow can supersede a promoted chapter's delayed
                                                // commit. Adopt its document before the page callback
                                                // updates Compose and asks AndroidView to render it.
                                                if (loadedChapter.value != messageChapterIndex) {
                                                    loadedChapter.value = messageChapterIndex
                                                    activeDocumentUrl.value = expectedDocumentUrl
                                                    configuredKey.value = activeConfigurationKey(messageChapterIndex)
                                                    chapterLoadPending.value = false
                                                    readyChapter.value = messageChapterIndex
                                                }
                                                pageTurnHost.endLayoutPreview()
                                                typographyPaintPending.value = false
                                                activePageHandoffByView.remove(view)
                                                updateAdjacentPreloads(
                                                    messageChapterIndex,
                                                    pageIndex,
                                                    pageCount
                                                )
                                                lastSuccessfulPosition.value = EpubReadingPosition(
                                                    messageChapterIndex, pageIndex, pageCount, locator)
                                                if (!latestLayoutPreviewActive.value) {
                                                    val numbering = payload.optJSONObject("locator")?.optInt("numberingPageCount", 0)
                                                    val count = if (latestContinuousPagination.value) numbering ?: 0 else pageCount
                                                    if (count > 0) latestPageCountConfirmed.value(view.pageIndexSignature, messageChapterIndex, count)
                                                }
                                                latestPageChanged.value(
                                                    messageChapterIndex,
                                                    pageIndex,
                                                    pageCount,
                                                    locator
                                                )
                                            }
                                            restoreActiveHighlights(
                                                view,
                                                EpubPageTarget(messageChapterIndex, pageIndex)
                                            )
                                            view.markRecoverableLoadReady(messageChapterIndex)
                                            revealStableDocument(view, generation, revision)
                                        }
                                        when {
                                            pageTurnHost.isAwaitingPreparedActivePage(
                                                messageChapterIndex,
                                                pageIndex
                                            ) -> Unit
                                            pageTurnHost.hasLayoutPreview() || pageTurnHost.isAwaitingPage(
                                                messageChapterIndex,
                                                pageIndex
                                            ) -> view.runAfterNextDraw(commitPage)
                                            else -> commitPage()
                                        }
                                    }
                                }
                            )
                            if (type == "layoutStable") {
                                readyTtsPageViewByChapter[messageChapterIndex] = view
                                publishTtsPageViews()
                                applyCurrentTtsHighlight(view, messageChapterIndex)
                                readyChapter.value = messageChapterIndex
                                chapterLoadPending.value = false
                            }
                        }
                        "tap" -> when (payload.optString("zone")) {
                            "left" -> {
                                if (latestSelectionMenuVisible.value) {
                                    latestSelectionMenuDismiss.value()
                                } else {
                                    val action = latestEdgeTapMode.value.leftAction
                                    if (action.toEpubTurnDirection() != 0) latestManualScrollStarted.value()
                                    if (!pageTurnHost.turnFromTap(action.toEpubTurnDirection())) {
                                        EpubTurnTrace.log("tap_fallback_js", "zone" to "left", "wv" to view.traceId)
                                        view.turnEpubPage(action)
                                    }
                                }
                            }
                            "right" -> {
                                if (latestSelectionMenuVisible.value) {
                                    latestSelectionMenuDismiss.value()
                                } else {
                                    val action = latestEdgeTapMode.value.rightAction
                                    if (action.toEpubTurnDirection() != 0) latestManualScrollStarted.value()
                                    if (!pageTurnHost.turnFromTap(action.toEpubTurnDirection())) {
                                        EpubTurnTrace.log("tap_fallback_js", "zone" to "right", "wv" to view.traceId)
                                        view.turnEpubPage(action)
                                    }
                                }
                            }
                            "center" -> if (latestSelectionMenuVisible.value) {
                                latestSelectionMenuDismiss.value()
                            } else {
                                latestCenterTap.value()
                            }
                            "custom" -> if (latestSelectionMenuVisible.value) {
                                latestSelectionMenuDismiss.value()
                            } else if (!ReaderTapZoneHook.dispatchRatio(
                                    payload.optDouble("x", 0.5).toFloat(),
                                    payload.optDouble("y", 0.5).toFloat()
                                )
                            ) {
                                latestCenterTap.value()
                            }
                        }
                        "bookEnd" -> {
                            if (messageChapterIndex == session.chapterCount - 1) latestBookEnd.value()
                        }
                        "chapterTurn" -> {
                            val direction = payload.optInt("direction", 0)
                            if (direction == 0) return
                            val targetChapter = messageChapterIndex + direction
                            if (targetChapter !in 0 until session.chapterCount) {
                                view.evaluateJavascript(
                                    "window.LumiReader&&window.LumiReader.cancelChapterTurn();",
                                    null
                                )
                                if (direction > 0 && targetChapter >= session.chapterCount) latestBookEnd.value()
                                return
                            }
                            if (!pageTurnHost.requestTurn(direction)) {
                                EpubTurnTrace.log("chapter_turn_fallback", "dir" to direction,
                                    "from" to messageChapterIndex)
                                latestChapterTurn.value(direction)
                            }
                        }
                        "link" -> {
                            val href = payload.optString("href").trim()
                            if (href.isEmpty()) return
                            val target = session.resolveInternalLink(messageChapterIndex, href)
                            if (target != null) {
                                if (target.first == messageChapterIndex &&
                                    !target.second.isNullOrBlank()
                                ) {
                                    latestInternalLink.value(target.first, target.second)
                                } else if (target.first != messageChapterIndex) {
                                    latestInternalLink.value(target.first, target.second)
                                }
                            } else {
                                if (href.startsWith("https://" + BookRenderSession.ASSET_DOMAIN)) {
                                    view.showMissingLinkTarget()
                                }
                                latestExternalLink.value(href)
                            }
                        }
                        "image" -> {
                            val source = payload.optString("source").trim()
                            if (source.isEmpty()) return
                            val pixelRatio = payload.optDouble(
                                "pixelRatio",
                                view.resources.displayMetrics.density.toDouble()
                            ).toFloat().coerceAtLeast(1f)
                            showImagePreview(
                                EpubImagePreviewRequest(
                                    source,
                                    payload.optString("alt"),
                                    payload.optDouble("left", 0.0).toFloat() * pixelRatio,
                                    payload.optDouble("top", 0.0).toFloat() * pixelRatio,
                                    payload.optDouble("right", 0.0).toFloat() * pixelRatio,
                                    payload.optDouble("bottom", 0.0).toFloat() * pixelRatio,
                                    payload.optInt("naturalWidth", 0).coerceAtLeast(0),
                                    payload.optInt("naturalHeight", 0).coerceAtLeast(0)
                                )
                            )
                        }
                        "selectionCleared" -> {
                            view.dismissSelectionUi()
                            latestSelectionCleared.value()
                        }
                        "selection" -> {
                            view.updateReaderSelectionHandles(payload)
                            val selectedText = payload.optString("text")
                            val start = payload.optJSONObject("start") ?: return
                            val end = payload.optJSONObject("end") ?: return
                            val href = session.chapterHref(messageChapterIndex)
                            val location = IntArray(2)
                            view.getLocationInWindow(location)
                            val pixelRatio = payload.optDouble(
                                "pixelRatio",
                                view.resources.displayMetrics.density.toDouble()
                            ).toFloat().coerceAtLeast(1f)
                            fun windowCoordinate(name: String, fallback: Double): Float =
                                payload.optDouble(name, fallback).toFloat() * pixelRatio
                            latestSelection.value(
                                EpubSelectionInfo(
                                    selectedText,
                                    start.optInt("textPosition", 0).coerceAtLeast(0),
                                    end.optInt("textPosition", selectedText.length)
                                        .coerceAtLeast(start.optInt("textPosition", 0)),
                                    start.withChapterHref(href).toString(),
                                    end.withChapterHref(href).toString(),
                                    location[0] + windowCoordinate("x", 0.0),
                                    location[1] + windowCoordinate("y", 0.0),
                                    location[0] + windowCoordinate(
                                        "left",
                                        payload.optDouble("x", 0.0)
                                    ),
                                    location[1] + windowCoordinate(
                                        "top",
                                        payload.optDouble("y", 0.0)
                                    ),
                                    location[0] + windowCoordinate(
                                        "right",
                                        payload.optDouble("x", 0.0)
                                    ),
                                    location[1] + windowCoordinate(
                                        "bottom",
                                        payload.optDouble("y", 0.0)
                                    ),
                                    payload.optBoolean("annotationOnly", false)
                                )
                            )
                        }
                        "searchResult" -> {
                            val request = latestSearchRequest.value ?: return
                            val token = payload.optInt("requestToken", Int.MIN_VALUE)
                            if (token != request.token ||
                                request.chapterIndex != messageChapterIndex ||
                                loadedChapterByView[view] != messageChapterIndex ||
                                pageTurnHost.roleOf(view) != EpubPageTurnHost.WebViewRole.ACTIVE
                            ) return
                            latestSearchResolved.value(token, payload.optBoolean("found", false))
                        }
                    }
                }

                fun attachWebView(view: EpubContentWebView) {
                    var configureOnDomReady: ((EpubContentWebView, Int, String) -> Unit)? = null
                    configureEpubWebViewSettings(view)
                    view.onAppearanceChanged = { pageTurnHost.refreshAppearanceSnapshot(view) }
                    view.onInitialLoadTimeout = { attempt ->
                        handleInitialLoadFailure(
                            view = view,
                            attempt = attempt,
                            reason = EpubInitialLoadFailureReason.PAGE_READY_TIMEOUT
                        )
                    }
                    if (!WebViewFeature.isFeatureSupported(
                            WebViewFeature.WEB_MESSAGE_LISTENER
                        )
                    ) {
                        view.settings.javaScriptEnabled = false
                        if (pageTurnHost.roleOf(view) ==
                            EpubPageTurnHost.WebViewRole.ACTIVE
                        ) {
                            view.post { if (!disposed[0]) latestRenderUnavailable.value(EpubRenderFailure(
                                EpubInitialLoadFailureReason.READER_SCRIPT_MISSING,
                                latestChapterIndex.value, lastSuccessfulPosition.value, false
                            )) }
                        }
                    } else {
                        WebViewCompat.addWebMessageListener(
                            view,
                            "lumiNative",
                            setOf(EPUB_ALLOWED_ORIGIN),
                            object : WebViewCompat.WebMessageListener {
                                override fun onPostMessage(
                                    sourceView: WebView,
                                    message: WebMessageCompat,
                                    sourceOrigin: Uri,
                                    isMainFrame: Boolean,
                                    replyProxy: JavaScriptReplyProxy
                                ) {
                                    if (!isMainFrame || sourceOrigin.scheme != "https" ||
                                        sourceOrigin.host != BookRenderSession.ASSET_DOMAIN ||
                                        sourceOrigin.port != -1
                                    ) return
                                    val contentView = sourceView as? EpubContentWebView ?: return
                                    if (contentView.released || pageTurnHost.released) return
                                    val root = runCatching {
                                        JSONObject(message.data ?: return)
                                    }.getOrNull() ?: return
                                    val type = root.optString("type")
                                    val payload = root.optJSONObject("payload") ?: JSONObject()
                                    val messageDocumentUrl = root.optString("documentHref")
                                        .takeIf { it.isNotBlank() } ?: return
                                    val messageChapterIndex = session.chapterIndexForUrl(
                                        messageDocumentUrl.substringBefore('#')
                                    ) ?: return
                                    if (type == "documentReady") {
                                        configureOnDomReady?.invoke(contentView, messageChapterIndex, messageDocumentUrl)
                                        return
                                    }
                                    if (type == "highlightDiagnostic") {
                                        DiagnosticLoggerRegistry.logger?.log(category = "reader",
                                            event = "epub_highlight_apply",
                                            level = if (payload.optBoolean("failed")) DiagnosticLevel.WARN else DiagnosticLevel.INFO,
                                            attributes = mapOf("chapterIndex" to messageChapterIndex,
                                                "stage" to payload.optString("stage").take(24),
                                                "count" to payload.optInt("count", 0)),
                                            durationMs = payload.optLong("durationMs", 0).coerceAtLeast(0))
                                        return
                                    }
                                    if (EpubTurnTrace.enabled &&
                                        type in setOf("ready", "layoutStable", "layoutPending", "pagePrepared")
                                    ) {
                                        EpubTurnTrace.log("js_$type", "wv" to contentView.traceId,
                                            "role" to pageTurnHost.roleOf(contentView), "chapter" to messageChapterIndex,
                                            "page" to payload.optInt("pageIndex", -1),
                                            "count" to payload.optInt("pageCount", -1),
                                            "rev" to payload.optLong("layoutRevision", -1L),
                                            "cause" to payload.optString("cause").takeIf { it.isNotEmpty() },
                                            "timing" to payload.optJSONObject("timing")?.traceToken())
                                    }
                                    if (type in setOf("ready", "page", "layoutStable", "layoutPending", "pagePrepared")) {
                                        val newerLayout = payload.optLong("layoutRevision", -1L) >
                                            contentView.documentLifecycle.layoutRevision
                                        if (!pageTurnHost.observeDocumentLayout(
                                                contentView,
                                                payload.optLong("configurationGeneration", -1L),
                                                payload.optLong("layoutRevision", -1L),
                                                stable = type == "layoutStable",
                                                pending = type == "layoutPending"
                                            )) return
                                        if (newerLayout) {
                                            activePageHandoffByView.remove(contentView)
                                            if (pageTurnHost.roleOf(contentView) == EpubPageTurnHost.WebViewRole.ACTIVE) {
                                                // A late font reflow may cancel the promoted page's
                                                // onPageCommit before it consumes these records. They
                                                // must not fence the active document to its old page.
                                                preloadRequestByView.remove(contentView)
                                                preparedPageByView.remove(contentView)
                                            }
                                        }
                                    }
                                    if (type == "pagePrepared") {
                                        handlePreparedMessage(
                                            contentView,
                                            payload,
                                            messageDocumentUrl
                                        )
                                    } else if (type == "layoutStable" &&
                                        pageTurnHost.preloadSlotOf(contentView) != null &&
                                        !pageTurnHost.ownsPage(contentView) &&
                                        navigationInFlight?.view !== contentView
                                    ) {
                                        preloadRequestFor(contentView)?.let { (slot, request) ->
                                            val lifecycle = contentView.documentLifecycle
                                            val reportedLayout = request.reportedLayout
                                            if (reportedLayout != null &&
                                                reportedLayout != (lifecycle.configurationGeneration to lifecycle.layoutRevision) &&
                                                !pageTurnHost.hasPreparedPage(slot, request.target)
                                            ) {
                                                request.reportedLayout = null
                                                preparedPageByView.remove(contentView)
                                                pageTurnHost.markPreloadLoading(
                                                    slot, request.target, request.generation
                                                )
                                                configurePreloadReader(contentView, request)
                                            }
                                        }
                                    } else if (!handleNavigationMessage(
                                            contentView,
                                            type,
                                            payload,
                                            messageDocumentUrl
                                        )
                                    ) {
                                        handleActiveMessage(
                                            contentView,
                                            type,
                                            payload,
                                            messageChapterIndex,
                                            messageDocumentUrl
                                        )
                                    }
                                }
                            }
                        )
                    }

                    val client = object : WebViewClient() {
                        private var earlyConfiguredChapter: Int? = null

                        override fun onPageStarted(sourceView: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                            if (pageTurnHost.released || (sourceView as? EpubContentWebView)?.released == true) return
                            earlyConfiguredChapter = null
                            (sourceView as? EpubContentWebView)?.let { contentView ->
                                contentView.documentLifecycle.beginDocument()
                                minimumActivePageSerialByView.remove(contentView)
                                activePageHandoffByView.remove(contentView)
                                contentView.markRecoverableLoadStarted()
                                contentView.documentLoadStartedAt = SystemClock.elapsedRealtime()
                            }
                        }
                        override fun shouldInterceptRequest(
                            sourceView: WebView?,
                            request: WebResourceRequest
                        ): WebResourceResponse {
                            val startedNanos = if (EpubTurnTrace.enabled) System.nanoTime() else 0L
                            val response = session.assetLoader.shouldInterceptRequest(request.url)
                            if (EpubTurnTrace.enabled) (sourceView as? EpubContentWebView)?.let { traced ->
                                val elapsedNanos = System.nanoTime() - startedNanos
                                if (request.isForMainFrame) {
                                    EpubTurnTrace.log("doc_served", "wv" to traced.traceId,
                                        "ms" to elapsedNanos / 1_000_000,
                                        "bytes" to runCatching { response?.data?.available() }.getOrNull())
                                } else {
                                    traced.traceSubresourceCount++
                                    traced.traceSubresourceNanos += elapsedNanos
                                    EpubTurnTrace.log("resource", "wv" to traced.traceId,
                                        "ext" to request.url.lastPathSegment.orEmpty().substringAfterLast('.', "-").lowercase(),
                                        "ms" to elapsedNanos / 1_000_000,
                                        "bytes" to runCatching { response?.data?.available() }.getOrNull())
                                }
                            }
                            if (request.isForMainFrame) {
                                (sourceView as? EpubContentWebView)?.post {
                                    val inFlight = navigationInFlight
                                    if (inFlight?.view === sourceView &&
                                        navigationTracker.accepts(inFlight.request.operationId)
                                    ) {
                                        logNavigation(
                                            inFlight.request,
                                            event = "epub_navigation_resource_response",
                                            result = if (response != null) "served" else "blocked"
                                        )
                                    }
                                }
                            }
                            return response ?: blockedResponse()
                        }

                        override fun shouldOverrideUrlLoading(
                            sourceView: WebView?,
                            request: WebResourceRequest
                        ): Boolean {
                            val contentView = sourceView as? EpubContentWebView ?: return true
                            if (pageTurnHost.roleOf(contentView) !=
                                EpubPageTurnHost.WebViewRole.ACTIVE
                            ) return true
                            val sourceChapter = chapterForView(contentView)
                            val url = request.url.toString()
                            val internal = session.resolveInternalLink(sourceChapter, url)
                            if (internal != null) {
                                if (internal.first == sourceChapter &&
                                    !internal.second.isNullOrBlank()
                                ) {
                                    latestInternalLink.value(internal.first, internal.second)
                                } else if (internal.first != sourceChapter) {
                                    latestInternalLink.value(internal.first, internal.second)
                                }
                            } else {
                                if (url.startsWith("https://" + BookRenderSession.ASSET_DOMAIN)) {
                                    contentView.showMissingLinkTarget()
                                }
                                latestExternalLink.value(url)
                            }
                            return true
                        }

                        override fun onReceivedError(
                            sourceView: WebView,
                            failedRequest: WebResourceRequest,
                            error: WebResourceError
                        ) {
                            super.onReceivedError(sourceView, failedRequest, error)
                            if (!failedRequest.isForMainFrame) {
                                // 原排版丢图时先分清「资源没读出来」和「读出来了没画」：
                                // 子资源加载失败只记一条日志，不影响翻页流程。
                                logSubresourceFailure(
                                    failedRequest.url?.toString(),
                                    error.description?.toString()
                                )
                                return
                            }
                            val contentView = sourceView as? EpubContentWebView ?: return
                            val navigation = navigationInFlight
                            if (navigation?.view === contentView) {
                                failNavigation(
                                    navigation,
                                    EpubNavigationFailureReason.DOCUMENT_ERROR
                                )
                                return
                            }
                            val activeAttempt = contentView.currentStartedRecoverableLoad()
                            if (activeAttempt != null &&
                                pageTurnHost.roleOf(contentView) ==
                                EpubPageTurnHost.WebViewRole.ACTIVE
                            ) {
                                handleInitialLoadFailure(
                                    view = contentView,
                                    attempt = activeAttempt,
                                    reason = EpubInitialLoadFailureReason.MAIN_FRAME_ERROR
                                )
                                return
                            }
                            val (slot, request) = preloadRequestFor(contentView) ?: return
                            if (preloadRequestByView[contentView] !== request) return
                            retryOrRejectPreload(contentView, request)
                        }

                        override fun onReceivedHttpError(
                            sourceView: WebView,
                            failedRequest: WebResourceRequest,
                            errorResponse: WebResourceResponse
                        ) {
                            super.onReceivedHttpError(
                                sourceView,
                                failedRequest,
                                errorResponse
                            )
                            if (!failedRequest.isForMainFrame) {
                                logSubresourceFailure(
                                    failedRequest.url?.toString(),
                                    "HTTP ${errorResponse.statusCode}"
                                )
                                return
                            }
                            val contentView = sourceView as? EpubContentWebView ?: return
                            val navigation = navigationInFlight
                            if (navigation?.view === contentView) {
                                failNavigation(
                                    navigation,
                                    EpubNavigationFailureReason.HTTP_ERROR
                                )
                                return
                            }
                            val activeAttempt = contentView.currentStartedRecoverableLoad()
                            if (activeAttempt != null &&
                                pageTurnHost.roleOf(contentView) ==
                                EpubPageTurnHost.WebViewRole.ACTIVE
                            ) {
                                handleInitialLoadFailure(
                                    view = contentView,
                                    attempt = activeAttempt,
                                    reason = EpubInitialLoadFailureReason.HTTP_ERROR
                                )
                                return
                            }
                            val (slot, request) = preloadRequestFor(contentView) ?: return
                            if (preloadRequestByView[contentView] !== request) return
                            retryOrRejectPreload(contentView, request)
                        }

                        override fun onRenderProcessGone(
                            sourceView: WebView,
                            detail: RenderProcessGoneDetail
                        ): Boolean {
                            if (pageTurnHost.released) return true
                            if (rendererGoneHandled) return true
                            rendererGoneHandled = true
                            navigationInFlight?.let { navigation ->
                                if (navigationTracker.finish(navigation.request.operationId)) {
                                    logNavigation(
                                        navigation.request,
                                        event = "epub_navigation_failed",
                                        level = DiagnosticLevel.ERROR,
                                        result = "failed",
                                        reason = EpubNavigationFailureReason.RENDERER_GONE
                                    )
                                    latestNavigationResult.value(
                                        EpubNavigationResult.Failed(
                                            navigation.request.operationId,
                                            EpubNavigationFailureReason.RENDERER_GONE
                                        )
                                    )
                                }
                            }
                            navigationInFlight = null
                            chapterLoadPending.value = false
                            readyChapter.value = -1
                            dispatchedSearchToken.value = -1
                            loadedChapterByView.clear()
                            loadingChapterByView.clear()
                            preloadRequestByView.clear()
                            preparedPageByView.clear()
                            minimumActivePageSerialByView.clear()
                            activePageHandoffByView.clear()
                            pageTurnHost.release()
                            if (pageTurnHostState.value === pageTurnHost) {
                                webViewState.value = null
                                pageTurnHostState.value = null
                            }
                            pageTurnHost.post { if (!disposed[0]) latestRenderUnavailable.value(EpubRenderFailure(
                                EpubInitialLoadFailureReason.RENDERER_GONE,
                                latestChapterIndex.value, lastSuccessfulPosition.value, false
                            )) }
                            return true
                        }

                        override fun onPageFinished(sourceView: WebView, url: String?) {
                            if (pageTurnHost.released || (sourceView as? EpubContentWebView)?.released == true) return
                            sourceView.evaluateJavascript(epubImageAdjustmentScript(latestImageAdjustments.value), null)
                            val contentView = sourceView as? EpubContentWebView ?: return
                            EpubTurnTrace.log("doc_finished", "wv" to contentView.traceId,
                                "role" to pageTurnHost.roleOf(contentView),
                                "chapter" to session.chapterIndexForUrl(url.orEmpty().substringBefore('#')),
                                "subresources" to contentView.traceSubresourceCount,
                                "subresourceMs" to contentView.traceSubresourceNanos / 1_000_000)
                            val finishedUrl = url.orEmpty().substringBefore('#')
                            val finishedChapter = session.chapterIndexForUrl(finishedUrl) ?: return
                            val pendingChapter = loadingChapterByView[contentView]
                            if (pendingChapter != null && pendingChapter != finishedChapter) return
                            if (!epubDocumentMessageMatches(
                                    finishedUrl,
                                    session.chapterUrl(finishedChapter)
                                )
                            ) return
                            loadedChapterByView[contentView] = finishedChapter
                            loadingChapterByView.remove(contentView)
                            val navigation = navigationInFlight
                            if (navigation?.view === contentView && navigation.slot != null) {
                                if (url.orEmpty().substringBefore('#') ==
                                    navigation.expectedDocumentUrl
                                ) {
                                    logNavigation(
                                        navigation.request,
                                        event = "epub_navigation_page_finished",
                                        result = "finished"
                                    )
                                    configureNavigationView(navigation)
                                }
                                return
                            }
                            if (pageTurnHost.roleOf(contentView) !=
                                EpubPageTurnHost.WebViewRole.ACTIVE
                            ) {
                                val (_, request) = preloadRequestFor(contentView) ?: return
                                val expectedUrl = session.chapterUrl(
                                    request.target.chapterIndex
                                ).substringBefore('#')
                                if (url.orEmpty().substringBefore('#') == expectedUrl) {
                                    configurePreloadReader(contentView, request)
                                }
                                return
                            }

                            if (earlyConfiguredChapter != finishedChapter) configureActiveChapter(contentView, finishedChapter)
                        }

                        fun configureOpeningDocument(contentView: EpubContentWebView, chapter: Int, messageUrl: String) {
                            val expected = session.chapterUrl(chapter).substringBefore('#')
                            if (earlyConfiguredChapter != null || latestBackgroundPreparationEnabled.value ||
                                navigationInFlight != null || contentView.currentStartedRecoverableLoad(chapter) == null ||
                                pageTurnHost.activeWebView !== contentView || loadedChapter.value != chapter ||
                                loadingChapterByView[contentView] != chapter || contentView.width <= 0 ||
                                !epubDocumentMessageMatches(messageUrl, expected) ||
                                contentView.url.orEmpty().substringBefore('#') != expected
                            ) return
                            earlyConfiguredChapter = chapter
                            loadedChapterByView[contentView] = chapter
                            loadingChapterByView.remove(contentView)
                            contentView.evaluateJavascript(epubImageAdjustmentScript(latestImageAdjustments.value), null)
                            EpubTurnTrace.log("doc_dom_ready", "wv" to contentView.traceId, "chapter" to chapter,
                                "ms" to SystemClock.elapsedRealtime() - contentView.documentLoadStartedAt)
                            configureActiveChapter(contentView, chapter, earlyDocument = true)
                        }

                        private fun configureActiveChapter(
                            contentView: EpubContentWebView,
                            sourceChapter: Int,
                            earlyDocument: Boolean = false
                        ) {
                            val expectedUrl = session.chapterUrl(sourceChapter).substringBefore('#')
                            if (pageTurnHost.released || contentView.released ||
                                pageTurnHost.activeWebView !== contentView ||
                                loadedChapter.value != sourceChapter ||
                                loadedChapterByView[contentView] != sourceChapter ||
                                contentView.url.orEmpty().substringBefore('#') != expectedUrl
                            ) return
                            if (contentView.deferForRuleHighlights(ruleScope, latestRuleHighlights, sourceChapter) {
                                    configureActiveChapter(contentView, sourceChapter, earlyDocument)
                                }
                            ) return
                            chapterLoadPending.value = false
                            readyChapter.value = -1
                            val pagingMode = epubDocumentPagingMode(
                                latestContinuousScroll.value,
                                latestPageTransition.value,
                                session.renditionLayout(sourceChapter),
                                session.isMediaOnlyPage(sourceChapter)
                            )
                            val nativePageTurn = pagingMode.nativePaging
                            val activeLoadAttempt =
                                contentView.currentStartedRecoverableLoad(sourceChapter)
                            contentView.settings.textZoom = epubTextZoom(
                                latestFontSizeSp.value, session.renditionLayout(sourceChapter)
                            )
                            configureReader(
                                view = contentView,
                                paginationSignature = latestPaginationSignature.value,
                                session = session,
                                chapterIndex = sourceChapter,
                                fontType = latestFontType.value,
                                fontFilePath = latestFontFilePath.value,
                                letterSpacingDp = latestLetterSpacingDp.value,
                                textSpacing = latestTextSpacing.value,
                                bodyFontWeight = latestBodyFontWeight.value,
                                textColorOverride = latestTextColorOverride.value,
                                theme = latestTheme.value,
                                coverBackgroundColor = latestCoverBackgroundColor.value?.takeIf {
                                    sourceChapter == 0
                                },
                                readerBackgroundColor = latestReaderBackgroundColorOverride.value,
                                autoTextColor = latestAutoTextColor.value,
                                readerBackgroundHasImage = latestReaderBackgroundImagePath.value != null,
                                readerBackgroundUrl = session.readerBackgroundUrl(latestReaderBackgroundImagePath.value),
                                textAlignment = latestTextAlignment.value,
                                preservePublisherBackground =
                                    latestPreservePublisherBackground.value,
                                    imagePageCrop = latestImagePageCrop.value,
                                    publisherPaintOnly = latestPublisherPaintOnly.value,
                                    restoreProgressionInclusive = latestRestoreProgressionInclusive.value,
                                bionicReadingEnabled = latestBionicReadingEnabled.value,
                                chineseMode = latestChineseMode.value,
                                punctuationWidth = latestPunctuationWidth.value,
                                restoreLocatorJson = latestRestoreLocator.value,
                                restoreProgression = latestRestoreProgression.value,
                                longPressSelectionRange = latestLongPressSelectionRange.value,
                                initialFragment = latestInitialFragment.value,
                                continuousScroll = latestContinuousScroll.value,
                                nativePagingEnabled = nativePageTurn,
                                pageTransition = pagingMode.transition,
                                pageTransitionDurationMs = latestPageTransitionDurationMs.value,
                                edgeTapMode = latestEdgeTapMode.value,
                                marginTopDp = latestMarginTopDp.value,
                                marginRightDp = latestMarginRightDp.value,
                                marginBottomDp = latestMarginBottomDp.value,
                                marginLeftDp = latestMarginLeftDp.value,
                                notes = notesForChapter(sourceChapter),
                                ruleFonts = fontsForHighlights(),
                                annotationStyle = latestAnnotationStyle.value,
                                locatorRequest = latestLocatorRequest.value,
                                pageRequest = latestPageRequest.value,
                                deferOffscreenStartImages = earlyDocument && latestContinuousScroll.value &&
                                    latestRestoreLocator.value == null && latestRestoreProgression.value <= 0f &&
                                    latestInitialFragment.value == null && latestLocatorRequest.value == null &&
                                    latestPageRequest.value == null,
                                onConfigured = { configured ->
                                    if (!configured && activeLoadAttempt != null) {
                                        handleInitialLoadFailure(
                                            view = contentView,
                                            attempt = activeLoadAttempt,
                                            reason = contentView.configurationFailureReason
                                        )
                                    }
                                }
                            )
                            if (nativePageTurn) {
                                preloadConfigurationByView[contentView] =
                                    preloadConfigurationKey(sourceChapter)
                            } else {
                                preloadConfigurationByView.remove(contentView)
                            }
                            // ready triggers Compose updates; remember the submitted configuration
                            // before those updates can schedule a second configure of this document.
                            configuredKey.value = activeConfigurationKey(sourceChapter)
                        }
                    }
                    view.webViewClient = client
                    configureOnDomReady = client::configureOpeningDocument
                }

                pageTurnHost.onPreloadViewCreated = ::attachWebView
                pageTurnHost.onWarmViewReleased = { view ->
                    loadedChapterByView.remove(view)
                    loadingChapterByView.remove(view)
                    activeVisualRequestByView.remove(view)
                    preloadRequestByView.remove(view)
                    preparedPageByView.remove(view)
                    preloadConfigurationByView.remove(view)
                    minimumActivePageSerialByView.remove(view)
                    activePageHandoffByView.remove(view)
                    forgetTtsPageView(view)
                }
                allWebViews().forEach(::attachWebView)

                var capturedTapX = 0f
                var capturedTapY = 0f
                pageTurnHost.onCapturedTapDirection = { x, y ->
                    capturedTapX = x
                    capturedTapY = y
                    val relativeX = if (pageTurnHost.width > 0) {
                        x / pageTurnHost.width.toFloat()
                    } else {
                        0.5f
                    }
                    val zoneControl = ReaderTapZoneHook.controlAt(x, y, pageTurnHost.width, pageTurnHost.height)
                    if (latestSelectionMenuVisible.value &&
                        (relativeX < 0.3f || relativeX > 0.7f)
                    ) {
                        latestSelectionMenuDismiss.value()
                        0
                    } else if (zoneControl != null) {
                        // Page turns stay native so taps during an animation queue like before;
                        // every other zone runs from the captured center tap below.
                        val direction = when (zoneControl) {
                            ReaderControl.NEXT_PAGE -> ReaderEdgeTapAction.NEXT_PAGE.toEpubTurnDirection()
                            ReaderControl.PREVIOUS_PAGE -> ReaderEdgeTapAction.PREVIOUS_PAGE.toEpubTurnDirection()
                            else -> 0
                        }
                        if (direction != 0) latestManualScrollStarted.value()
                        direction
                    } else {
                        val direction = when {
                            relativeX < 0.3f ->
                                latestEdgeTapMode.value.leftAction.toEpubTurnDirection()
                            relativeX > 0.7f ->
                                latestEdgeTapMode.value.rightAction.toEpubTurnDirection()
                            else -> 0
                        }
                        if (direction != 0) latestManualScrollStarted.value()
                        direction
                    }
                }
                pageTurnHost.onManualNavigation = { latestManualScrollStarted.value() }
                pageTurnHost.onCapturedCenterTap = {
                    if (latestSelectionMenuVisible.value) {
                        latestSelectionMenuDismiss.value()
                    } else if (!ReaderTapZoneHook.dispatch(capturedTapX, capturedTapY, pageTurnHost.width, pageTurnHost.height)) {
                        latestCenterTap.value()
                    }
                }
                pageTurnHost.onHasPotentialTurn = { direction, current, pageCount ->
                    hasPotentialEpubPageTurn(
                        current = current,
                        currentPageCount = pageCount,
                        chapterCount = session.chapterCount,
                        direction = direction
                    )
                }
                pageTurnHost.onBookmarkPullStart = {
                    latestBookmarkPullStart.value()
                }
                pageTurnHost.onBookmarkPullProgress = { distancePx, armed ->
                    latestBookmarkPullProgress.value(distancePx, armed)
                }
                pageTurnHost.onBookmarkPullFinished = { commit ->
                    latestBookmarkPullFinished.value(commit)
                }
                pageTurnHost.onPageCommit = { _, target, hostPageCount ->
                    val activeView = pageTurnHost.activeWebView
                    activeView.documentLifecycle.markPresented()
                    val request = preloadRequestByView[activeView]
                    val prepared = preparedPageByView[activeView]
                    val promotedPreparedPage = prepared?.takeIf {
                        pageTurnHost.isAwaitingPreparedActivePage(
                            target.chapterIndex,
                            target.pageIndex
                        ) &&
                            // The role can be rotated by the visual-page
                            // callback before the request bookkeeping is
                            // consumed. The prepared record already carries
                            // its generation and requested target, so a
                            // missing request must not demote a ready page to
                            // the slow chapter-reload path.
                            (request == null ||
                                (request.generation == it.generation &&
                                    request.target == it.requestedTarget)) &&
                            it.actualTarget == target
                    }
                    Log.d(
                        "EpubCurlCommit",
                        "commit target=$target hostCount=$hostPageCount prepared=" +
                            (promotedPreparedPage != null)
                    )
                    val crossesChapter = target.chapterIndex != loadedChapter.value
                    EpubTurnTrace.log("page_commit", "target" to target.traceLabel(),
                        "cross" to if (crossesChapter) 1 else 0,
                        "prepared" to if (promotedPreparedPage != null) 1 else 0, "wv" to activeView.traceId)
                    if (crossesChapter) {
                        loadedChapter.value = target.chapterIndex
                        activeDocumentUrl.value = session.chapterUrl(target.chapterIndex)
                            .substringBefore('#')
                        configuredKey.value = activeConfigurationKey(target.chapterIndex)
                        chapterLoadPending.value = false
                        readyChapter.value = target.chapterIndex
                    }
                    // The active view has just been promoted from a preload role.
                    // Consume its request and preparation record before accepting
                    // callbacks that may already be queued for the old role.
                    preparedPageByView.remove(activeView)
                    preloadRequestByView.remove(activeView)
                    val committedPageCount = promotedPreparedPage?.pageCount
                        ?: hostPageCount.coerceAtLeast(1)
                    if (promotedPreparedPage != null) {
                        activePageHandoffByView[activeView] = EpubPageHandoff(target, promotedPreparedPage.pageSerial)
                        // Keep the promoted page's notification serial as a
                        // lower bound for callbacks arriving after promotion.
                        promotedPreparedPage.pageSerial.takeIf { it >= 0L }?.let {
                            minimumActivePageSerialByView[activeView] = it
                        } ?: minimumActivePageSerialByView.remove(activeView)
                        pageTurnHost.setReverseAxis(promotedPreparedPage.reverseAxis)
                    } else {
                        // The curl host has already promoted the visual target.
                        // Keep late callbacks from the outgoing page from
                        // overwriting the committed target while WebView catches up.
                        activePageHandoffByView[activeView] = EpubPageHandoff(target)
                    }
                    activePageCount.value = committedPageCount
                    pageTurnHost.setCurrentPage(
                        target.chapterIndex,
                        target.pageIndex,
                        committedPageCount
                    )
                    // The host fences a cross-chapter commit on the target's
                    // first draw. Schedule neighbour work only here, not again
                    // from the role swap during the animation completion frame.
                    restoreActiveHighlights(activeView, target)
                    updateAdjacentPreloads(
                        target.chapterIndex,
                        target.pageIndex,
                        committedPageCount
                    )
                    lastSuccessfulPosition.value = EpubReadingPosition(
                        target.chapterIndex, target.pageIndex, committedPageCount, promotedPreparedPage?.locatorJson)
                    if (!latestContinuousPagination.value) latestPageCountConfirmed.value(
                        activeView.pageIndexSignature, target.chapterIndex, committedPageCount)
                    latestPageChanged.value(
                        target.chapterIndex,
                        target.pageIndex,
                        committedPageCount,
                        promotedPreparedPage?.locatorJson
                    )
                    if (promotedPreparedPage == null) {
                        activeView.evaluateJavascript(
                            "window.LumiReader&&window.LumiReader.goToPage(" +
                                target.pageIndex + ");",
                            null
                        )
                    }
                }
                pageTurnHost.onSlideLookaheadRequested = { slot, target ->
                    adjacentPreloads.cancel()
                    pageTurnHost.removeCallbacks(warmWork)
                    updatePreload(slot, target)
                    scheduleWarmPage()
                }
                pageTurnHost.onBookEnd = { latestBookEnd.value() }
                pageTurnHost.onBookEndPull = { latestBookEndPull.value(it) }
                pageTurnHost.onBookEndPullEnd = { latestBookEndPullEnd.value(it) }
                pageTurnHost.onUnpreparedChapterTurn = { direction ->
                    latestChapterTurn.value(direction)
                }
                pageTurnHost.onSlideVisualPageAdvanced = { target, pageCount ->
                    updateAdjacentPreloads(target.chapterIndex, target.pageIndex, pageCount)
                }
                pageTurnHost.onCurlFollowupRequested = { slot, target ->
                    val warm = EpubPageTurnHost.PreloadSlot.WARM
                    if (navigationInFlight == null && latestBackgroundPreparationEnabled.value &&
                        !latestLayoutPreviewActive.value &&
                        canReusePreloadDocument(slot, target.chapterIndex) &&
                        pageTurnHost.preloadTarget(warm) != target
                    ) updatePreload(slot, target)
                }
                pageTurnHost.onCurlLookahead = ::scheduleWarmPage
                restorePreloads.value = ::restoreAdjacentPreloads
                pageTurnHost.onInvalidatePreloads = ::invalidateAdjacentPreloads
                navigationStartHandler.value = ::startNavigation
                navigationCancelHandler.value = ::cancelNavigation

                webViewState.value = activeWebView
                pageTurnHostState.value = pageTurnHost
            }
        },
        update = { pageTurnHost ->
            if (pageTurnHost.released) return@AndroidView
            val webView = pageTurnHost.activeWebView
            webViewState.value = webView
            if (isStaleEpubChapterParameter(chapterIndex, lastRequestedChapter[0], loadedChapter.value)) {
                // The host committed a chapter turn; the new chapter parameter arrives with
                // the next composition. Reloading or reconfiguring here blanks the new page.
                EpubTurnTrace.log("stale_update", "param" to chapterIndex, "loaded" to loadedChapter.value)
                return@AndroidView
            }
            lastRequestedChapter[0] = chapterIndex
            val activeChapterForNotes = session.chapterIndexForUrl(
                webView.url.orEmpty()
            ) ?: chapterIndex
            val density = pageTurnHost.resources.displayMetrics.density
            pageTurnHost.setScrollViewportInsets(
                topPx = if (continuousScroll) (marginTopDp.coerceAtLeast(0f) * density).roundToInt() else 0,
                bottomPx = if (continuousScroll) (marginBottomDp.coerceAtLeast(0f) * density).roundToInt() else 0,
                contentOnly = continuousScroll
            )
            if (pageTurnHost.paddingLeft != 0 || pageTurnHost.paddingTop != 0 ||
                pageTurnHost.paddingRight != 0 || pageTurnHost.paddingBottom != 0
            ) {
                pageTurnHost.setPadding(0, 0, 0, 0)
                hostViewportSize.value = pageTurnHost.width to pageTurnHost.height
            }
            val pagingMode = epubDocumentPagingMode(
                continuousScroll = continuousScroll,
                transition = pageTransition,
                renditionLayout = session.renditionLayout(chapterIndex),
                mediaOnlyPage = mediaOnlyPage == true
            )
            val nativePageTurn = pagingMode.nativePaging
            val mediaOnlyNativePaging = usesMediaOnlyNativeEpubPaging(
                continuousScroll = continuousScroll,
                transition = pageTransition,
                renditionLayout = session.renditionLayout(chapterIndex),
                mediaOnlyPage = mediaOnlyPage == true
            )
            pageTurnHost.setNativePagingEnabled(nativePageTurn)
            pageTurnHost.setNativeTouchPagingEnabled(nativePageTurn)
            pageTurnHost.setMediaOnlyNativePaging(mediaOnlyNativePaging)
            // Vertical native paging uses downward swipes for PREV turns, so
            // reserve that gesture for paging instead of bookmark pull.
            pageTurnHost.setBookmarkPullEnabled(
                bookmarkPullEnabled && !continuousScroll && pageTransition != "scroll"
            )
            if (nativePageTurn) {
                pageTurnHost.setTransition(pageTransition, latestPageTransitionDurationMs.value)
            }
            val fallbackBackground = when (theme) {
                "night" -> Color.rgb(0x11, 0x11, 0x11)
                "sepia_dark" -> Color.rgb(0x2B, 0x21, 0x18)
                "green_dark" -> Color.rgb(0x14, 0x2A, 0x1A)
                "sepia" -> Color.rgb(0xF5, 0xE6, 0xD3)
                "green" -> Color.rgb(0xE8, 0xF5, 0xE9)
                else -> Color.WHITE
            }
            // The reader background is the base layer; the book's own paint
            // covers it wherever the document defines one.
            val readerBackground = if (publisherPaintOnly && theme == "publisher_night") {
                Color.rgb(0x11, 0x11, 0x11)
            } else readerBackgroundColorOverride ?: if (publisherPaintOnly) {
                if (theme == "publisher_night") Color.rgb(0x11, 0x11, 0x11) else Color.rgb(0xFB, 0xFB, 0xFC)
            } else {
                fallbackBackground
            }
            val pageBackground = effectiveCoverBackgroundColor.takeUnless { publisherPaintOnly }
                ?.takeIf { chapterIndex == 0 }
                ?: readerBackground
            pageTurnHost.setPageBackgroundColor(pageBackground)
            pageTurnHost.setReaderBackgroundImage(
                path = readerBackgroundImagePath.takeUnless { publisherPaintOnly },
                opacity = readerBackgroundImageOpacity,
                blurDp = readerBackgroundImageBlurDp
            )
            val targetTextZoom = epubTextZoom(fontSizeSp, session.renditionLayout(chapterIndex))
            val nextConfigKey = configKey(
                paginationSignature = paginationSignature,
                viewportSize = hostViewportSize.value,
                chapterIndex = chapterIndex,
                fontSizeSp = fontSizeSp,
                letterSpacingDp = letterSpacingDp,
                textSpacing = textSpacing,
                fontType = fontType,
                fontFilePath = fontFilePath,
                bodyFontWeight = bodyFontWeight,
                textColorOverride = textColorOverride,
                theme = theme,
                coverBackgroundColor = effectiveCoverBackgroundColor.takeIf { chapterIndex == 0 },
                readerBackgroundColor = readerBackgroundColorOverride,
                autoTextColor = autoTextColor,
                readerBackgroundHasImage = readerBackgroundImagePath != null,
                readerBackgroundUrl = session.readerBackgroundUrl(readerBackgroundImagePath),
                textAlignment = textAlignment,
                preservePublisherBackground = preservePublisherBackground,
                imagePageCrop = imagePageCrop,
                publisherPaintOnly = publisherPaintOnly,
                restoreProgressionInclusive = restoreProgressionInclusive,
                bionicReadingEnabled = bionicReadingEnabled,
                chineseMode = chineseMode,
                punctuationWidth = punctuationWidth,
                continuousScroll = continuousScroll,
                pageTransition = effectiveEpubDocumentTransition(
                    requestedTransition = pageTransition,
                    mediaOnlyNativePaging = mediaOnlyNativePaging
                ),
                pageTransitionDurationMs = pageTransitionDurationMs,
                edgeTapMode = edgeTapMode,
                longPressSelectionRange = longPressSelectionRange,
                marginTopDp = marginTopDp,
                marginRightDp = marginRightDp,
                marginBottomDp = marginBottomDp,
                marginLeftDp = marginLeftDp,
                initialFragment = initialFragment,
                locatorRequest = locatorRequest,
                pageRequest = pageRequest
            ) + if (layoutPreviewActive) "|typography-preview" else ""
            val waitForPreviewPaint = layoutPreviewActive && typographyPaintPending.value
            if (loadedChapter.value != chapterIndex) {
                typographyPaintPending.value = false
                pageTurnHost.endLayoutPreview()
                webView.settings.textZoom = targetTextZoom
                val firstLoad = loadedChapter.value < 0
                val targetChapter = chapterIndex
                val targetUrl = session.chapterUrl(chapterIndex, initialFragment)
                loadedChapter.value = targetChapter
                configuredKey.value = ""
                chapterLoadPending.value = true
                readyChapter.value = -1
                webView.animate().cancel()
                val loadTarget = Runnable {
                    if (loadedChapter.value == targetChapter) {
                        pageTurnHost.animate().cancel()
                        pageTurnHost.translationY = 0f
                        pageTurnHost.alpha = 1f
                        activeDocumentUrl.value = targetUrl.substringBefore('#')
                        if (pageTurnHost.hasPendingPageHandoff()) {
                            pageTurnHost.keepActiveWebViewCoveredForHandoff()
                        } else {
                            webView.alpha = 0f
                        }
                        (webView as? EpubContentWebView)?.let {
                            traceDocumentLoad(it, "ACTIVE", targetChapter, if (firstLoad) "open" else "chapter_change")
                        }
                        webView.beginRecoverableLoad(targetChapter, targetUrl)
                    }
                }
                if (firstLoad) {
                    webView.alpha = 0f
                    loadTarget.run()
                } else if (pageTurnHost.hasPendingPageHandoff()) {
                    loadTarget.run()
                } else {
                    webView.animate()
                        .alpha(0f)
                        .setDuration(VisualMotion.durationMillis(120L))
                        .withEndAction(loadTarget)
                        .start()
                }
            } else if (!chapterLoadPending.value &&
                (configuredKey.value != nextConfigKey || webView.settings.textZoom != targetTextZoom)
            ) {
                if (waitForPreviewPaint && locatorRequest == null && pageRequest == null &&
                    navigationRequest == null) return@AndroidView
                val currentLifecycle = webView.documentLifecycle
                val textZoomChanged = webView.settings.textZoom != targetTextZoom
                if (layoutPreviewActive && typographyPosition.value == null) {
                    typographyPosition.value = lastSuccessfulPosition.value
                }
                val typographyLocator = (typographyPosition.value ?: lastSuccessfulPosition.value)
                    ?.takeIf { it.chapterIndex == chapterIndex }?.locatorJson
                if (!orientationPrewarm && (latestLayoutPreviewActive.value || textZoomChanged) && currentLifecycle.isStable(
                        currentLifecycle.configurationGeneration,
                        currentLifecycle.layoutRevision
                    )
                ) {
                    pageTurnHost.beginLayoutPreview()
                }
                if (textZoomChanged) {
                    webView.settings.textZoom = targetTextZoom
                }
                val layoutChanged = configureReader(
                    view = webView,
                    paginationSignature = paginationSignature,
                    session = session,
                    chapterIndex = chapterIndex,
                    fontType = fontType,
                    fontFilePath = fontFilePath,
                    letterSpacingDp = letterSpacingDp,
                    textSpacing = textSpacing,
                    bodyFontWeight = bodyFontWeight,
                    textColorOverride = textColorOverride,
                    theme = theme,
                    coverBackgroundColor = effectiveCoverBackgroundColor.takeIf { chapterIndex == 0 },
                    readerBackgroundColor = readerBackgroundColorOverride,
                    autoTextColor = autoTextColor,
                    readerBackgroundHasImage = readerBackgroundImagePath != null,
                    readerBackgroundUrl = session.readerBackgroundUrl(readerBackgroundImagePath),
                    textAlignment = textAlignment,
                    preservePublisherBackground = preservePublisherBackground,
                    imagePageCrop = imagePageCrop,
                    publisherPaintOnly = publisherPaintOnly,
                    restoreProgressionInclusive = restoreProgressionInclusive,
                    bionicReadingEnabled = bionicReadingEnabled,
                    chineseMode = chineseMode,
                    punctuationWidth = punctuationWidth,
                    restoreLocatorJson = restoreLocatorJson,
                    restoreProgression = restoreProgression,
                    initialFragment = initialFragment,
                    continuousScroll = continuousScroll,
                    nativePagingEnabled = nativePageTurn,
                    pageTransition = pagingMode.transition,
                    pageTransitionDurationMs = pageTransitionDurationMs,
                    edgeTapMode = edgeTapMode,
                    longPressSelectionRange = longPressSelectionRange,
                    marginTopDp = marginTopDp,
                    marginRightDp = marginRightDp,
                    marginBottomDp = marginBottomDp,
                    marginLeftDp = marginLeftDp,
                    notes = notesForChapter(activeChapterForNotes).takeIf {
                        ruleHighlights == null || ruleHighlights.notes(activeChapterForNotes) != null
                    },
                    ruleFonts = fontsForHighlights(),
                    annotationStyle = annotationStyle,
                    locatorRequest = locatorRequest,
                    pageRequest = pageRequest,
                    typographyPreview = layoutPreviewActive,
                    typographyLocator = typographyLocator
                )
                if (!layoutPreviewActive) typographyPosition.value = null
                if (EpubTurnTrace.enabled) {
                    EpubTurnTrace.log("reconfigure", "chapter" to chapterIndex,
                        "layoutChanged" to if (layoutChanged) 1 else 0,
                        "diff" to EpubTurnTrace.configKeyDiff(configuredKey.value, nextConfigKey))
                }
                if (layoutChanged) {
                    pageTurnHost.invalidateLayout("reconfigure")
                    if (layoutPreviewActive && !orientationPrewarm) {
                        typographyPaintPending.value = true
                        val generation = currentLifecycle.configurationGeneration
                        webView.postDelayed({
                            if (!webView.released && currentLifecycle.configurationGeneration == generation) {
                                typographyPaintPending.value = false
                            }
                        }, 250L)
                    }
                }
                configuredKey.value = nextConfigKey
            } else {
                pageTurnHost.allWebViews().forEach { view ->
                    val viewChapter = session.chapterIndexForUrl(view.url.orEmpty())
                    if (viewChapter != null) {
                        if (ruleHighlights == null || ruleHighlights.notes(viewChapter) != null) {
                            applyHighlights(view, notesForChapter(viewChapter), fontsForHighlights(), annotationStyle)
                        }
                        applyTtsHighlight(view, viewChapter, ttsCurrentSentence, ttsHighlight,
                            follow = ttsFollowEnabled && continuousScroll && ttsCurrentSentence != ttsManualResumeSentence &&
                                pageTurnHost.activeWebView === view)
                        view.postInvalidateOnAnimation()
                    }
                }
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (reduceTransparency) Modifier
                // Same clamp-and-clip result as Modifier.blur, resolved per frame in the layer
                // so the preview animation does not recompose the reader.
                else Modifier.graphicsLayer {
                    val effect = imagePreviewBlur.at((12f * imagePreviewProgress.value).dp.toPx())
                    renderEffect = effect
                    clip = effect != null
                }
            )
    )

        if (backgroundPaginationRequested && backgroundPreparationEnabled && !layoutPreviewActive &&
            readyChapter.value >= 0
        ) {
            EpubBackgroundPagination(session, paginationSignature, hostViewportSize.value, paginationAppearance,
                chapterIndex, continuousScroll, spread = false, isIndexed = isChapterIndexed,
                idle = { pageTurnHostState.value?.canPrepareAdjacentPage() == true },
                onCount = onPageCountConfirmed)
        }
        nativeHandoff?.second?.let { bitmap ->
            Image(bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
        imagePreview?.let { request ->
            EpubImagePreviewOverlay(
                session = session,
                imageAdjustments = imageAdjustments,
                request = request,
                progress = imagePreviewProgress.value,
                onDismissRequest = dismissImagePreview
            )
        }
    }

    LaunchedEffect(imageAdjustments, pageTurnHostState.value) {
        val host = pageTurnHostState.value ?: return@LaunchedEffect
        host.allWebViews().forEach { it.evaluateVisualUpdate("images", epubImageAdjustmentScript(imageAdjustments)) }
        host.invalidateImageAdjustmentSnapshots()
    }

    LaunchedEffect(selectionClearToken) {
        if (selectionClearToken <= 0) return@LaunchedEffect
        pageTurnHostState.value?.let { host ->
            host.allWebViews().forEach(EpubContentWebView::clearTextSelection)
        }
    }

    val glossScript = ReaderGlossBridge.script.collectAsState().value
    LaunchedEffect(glossScript, pageTurnHostState.value) {
        pageTurnHostState.value?.allWebViews()?.forEach { it.evaluateJavascript(glossScript, null) }
    }

    LaunchedEffect(dictionarySelection, pageTurnHostState.value) {
        val host = pageTurnHostState.value ?: return@LaunchedEffect
        host.allWebViews().forEach { view ->
            val selection = dictionarySelection.takeIf { view === host.activeWebView }
            val script = if (selection == null) {
                "window.LumiReader&&window.LumiReader.setDictionarySelection(null,null,null);"
            } else {
                val start = runCatching { JSONObject(selection.startLocatorJson) }.getOrNull()
                val end = runCatching { JSONObject(selection.endLocatorJson) }.getOrNull()
                if (start == null || end == null) return@forEach
                "window.LumiReader&&window.LumiReader.setDictionarySelection(" +
                    "${start},${end},${JSONObject.quote(selection.exact)});"
            }
            view.evaluateJavascript(script, null)
            if (selection != null) view.dismissSelectionUi()
        }
    }

    LaunchedEffect(navigationRequest?.operationId, pageTurnHostState.value) {
        val request = navigationRequest
        if (request == null) {
            navigationCancelHandler.value?.invoke(null, false)
        } else {
            navigationStartHandler.value?.invoke(request)
        }
    }

    LaunchedEffect(ttsFollowEnabled, pageTurnHostState.value) {
        pageTurnHostState.value?.allWebViews()?.forEach { view ->
            view.evaluateJavascript(
                "window.LumiReader&&window.LumiReader.setTtsFollowEnabled($ttsFollowEnabled);", null)
        }
    }

    LaunchedEffect(
        ttsCurrentSentence,
        ttsFollowEnabled,
        ttsManualResumeSentence,
        ttsHighlight,
        loadedChapter.value,
        readyChapter.value,
        pageTurnHostState.value
    ) {
        val host = pageTurnHostState.value ?: return@LaunchedEffect
        host.allWebViews().forEach { view ->
            val viewChapter = session.chapterIndexForUrl(
                view.url.orEmpty().substringBefore('#')
            ) ?: return@forEach
            applyTtsHighlight(view, viewChapter, ttsCurrentSentence, ttsHighlight,
                follow = ttsFollowEnabled && continuousScroll && ttsCurrentSentence != ttsManualResumeSentence &&
                    host.activeWebView === view)
            view.postInvalidateOnAnimation()
        }
    }

    LaunchedEffect(ttsViewportGeneration, continuousScroll, ttsCurrentSentence, chapterIndex,
        loadedChapter.value, readyChapter.value, pageTurnHostState.value) {
        if (!continuousScroll) return@LaunchedEffect
        val generation = ttsViewportGeneration ?: return@LaunchedEffect
        val sentence = ttsCurrentSentence ?: return@LaunchedEffect
        val host = pageTurnHostState.value ?: return@LaunchedEffect
        val view = host.activeWebView ?: return@LaunchedEffect
        val url = view.url.orEmpty().substringBefore('#')
        val activeChapter = session.chapterIndexForUrl(url) ?: return@LaunchedEffect
        if (activeChapter != chapterIndex) return@LaunchedEffect
        if (activeChapter != sentence.chapterIndex) {
            latestTtsVisibility.value(generation, sentence, false)
            return@LaunchedEffect
        }
        repeat(6) {
            val visible = suspendCancellableCoroutine<Boolean?> { continuation ->
                view.evaluateJavascript(
                    "window.LumiReader&&window.LumiReader.isTtsRangeVisible(${sentence.startOffset},${sentence.endOffset});"
                ) { result ->
                    if (continuation.isActive) continuation.resume(when (result) {
                        "true" -> true
                        "false" -> false
                        else -> null
                    })
                }
            }
            if (host.activeWebView !== view || view.url.orEmpty().substringBefore('#') != url) return@LaunchedEffect
            if (visible != null) {
                latestTtsVisibility.value(generation, sentence, visible)
                return@LaunchedEffect
            }
            withFrameNanos { }
        }
    }

    LaunchedEffect(searchRequest?.token, chapterIndex, readyChapter.value, pageTurnHostState.value) {
        val request = searchRequest ?: return@LaunchedEffect
        if (request.chapterIndex != chapterIndex ||
            loadedChapter.value != chapterIndex ||
            readyChapter.value != chapterIndex ||
            dispatchedSearchToken.value == request.token
        ) return@LaunchedEffect
        val expectedHref = session.chapterHref(chapterIndex)
        if (request.locator.href != expectedHref) {
            dispatchedSearchToken.value = request.token
            latestSearchResolved.value(request.token, false)
            return@LaunchedEffect
        }
        val host = pageTurnHostState.value ?: return@LaunchedEffect
        val view = host.activeWebView
        if (view.url.orEmpty().substringBefore('#') !=
            session.chapterUrl(chapterIndex).substringBefore('#')
        ) return@LaunchedEffect
        dispatchedSearchToken.value = request.token
        host.allWebViews().forEach { candidate ->
            candidate.evaluateJavascript(
                "window.LumiReader&&window.LumiReader.clearSearchHighlight();",
                null
            )
        }
        view.evaluateJavascript(
            "window.LumiReader&&window.LumiReader.findText(" +
                request.locator.toJson().toString() + "," + request.token + ");",
            null
        )
        kotlinx.coroutines.delay(5_000L)
        val pending = latestSearchRequest.value
        if (pending?.token == request.token &&
            pending.chapterIndex == chapterIndex &&
            pageTurnHostState.value?.activeWebView === view
        ) {
            latestSearchResolved.value(request.token, false)
        }
    }

    DisposableEffect(session) {
        latestStopAutoScrollReady.value stop@{
            val host = pageTurnHostState.value ?: return@stop null
            val view = host.activeWebView ?: return@stop null
            val url = view.url.orEmpty().substringBefore('#')
            val chapter = session.chapterIndexForUrl(url) ?: return@stop null
            if (readyChapter.value != chapter) return@stop null
            kotlinx.coroutines.withTimeoutOrNull(500L) {
                suspendCancellableCoroutine { continuation ->
                    view.evaluateJavascript("window.LumiReader && window.LumiReader.stopAutoScroll();") { result ->
                        if (continuation.isActive) {
                            val position = if (host.activeWebView === view &&
                                view.url.orEmpty().substringBefore('#') == url) {
                                runCatching {
                                    val payload = JSONObject(result)
                                    EpubReadingPosition(chapter, payload.getInt("pageIndex"),
                                        payload.getInt("pageCount"), payload.getJSONObject("locator").toString())
                                }.getOrNull()
                            } else null
                            continuation.resume(position)
                        }
                    }
                }
            }
        }
        latestGlassSnapshotProviderReady.value { quality -> pageTurnHostState.value?.captureGlassBackdrop(quality) }
        latestReleaseHandlerReady.value { onReleased ->
            // Closing must quiesce native drawing before Navigation starts its exit animation.
            navigationStartHandler.value = null
            navigationCancelHandler.value = null
            val host = pageTurnHostState.value
            if (host == null) onReleased()
            else host.release { if (!disposed[0]) onReleased() }
        }
        latestPageTextProviderReady.value { requestedChapter, requestedPage ->
            requestPageText(
                view = ttsPageViewByChapter.value[requestedChapter],
                loadedChapter = requestedChapter,
                requestedChapter = requestedChapter,
                requestedPage = requestedPage,
                expectedUrl = session.chapterUrl(requestedChapter).substringBefore('#')
            )
        }
        latestPageTurnHandlerReady.value pageTurn@{ direction ->
            if (direction == 0) return@pageTurn false
            val view = webViewState.value ?: return@pageTurn false
            if (pageTurnHostState.value?.requestTurn(direction) == true) return@pageTurn true
            EpubTurnTrace.log("api_fallback_js", "dir" to direction)
            view.turnEpubPage(
                if (direction > 0) ReaderEdgeTapAction.NEXT_PAGE
                else ReaderEdgeTapAction.PREVIOUS_PAGE
            )
            true
        }
        onDispose {
            disposed[0] = true
            restorePreloads.value = null
            imagePreviewAnimationJob?.cancel()
            navigationCancelHandler.value?.invoke(null, false)
            navigationStartHandler.value = null
            navigationCancelHandler.value = null
            latestPageTextProviderReady.value(null)
            latestStopAutoScrollReady.value(null)
            latestPageTurnHandlerReady.value(null)
            latestReleaseHandlerReady.value(null)
            latestGlassSnapshotProviderReady.value(null)
            pageTurnHostState.value?.release()
            webViewState.value = null
            ttsPageViewByChapter.value = emptyMap()
            pageTurnHostState.value = null
        }
    }
}

internal fun epubFontSizeForDisplay(fontSizeSp: Float, displayDensityDpi: Int, stableDensityDpi: Int): Float =
    if (displayDensityDpi > 0 && stableDensityDpi > 0) fontSizeSp * (stableDensityDpi.toFloat() / displayDensityDpi)
    else fontSizeSp

internal fun epubTextZoom(fontSizeSp: Float, layout: EpubRenditionLayout): Int =
    if (layout == EpubRenditionLayout.PRE_PAGINATED) 100
    else ((fontSizeSp / 16f) * 100f).toInt().coerceIn(50, 300)

internal fun usesNativeEpubPageTurn(
    session: BookRenderSession,
    chapterIndex: Int,
    continuousScroll: Boolean,
    transition: String
): Boolean = usesNativeEpubPageTurn(
    continuousScroll = continuousScroll,
    transition = transition,
    renditionLayout = session.renditionLayout(chapterIndex),
    mediaOnlyPage = session.isMediaOnlyPage(chapterIndex)
)

internal fun usesNativeEpubPageTurn(
    continuousScroll: Boolean,
    transition: String,
    renditionLayout: EpubRenditionLayout,
    mediaOnlyPage: Boolean = false
): Boolean {
    if (continuousScroll) return false
    return when (transition) {
        "scroll", "curl", "wave" -> true
        "slide" -> renditionLayout != EpubRenditionLayout.PRE_PAGINATED || mediaOnlyPage
        else -> false
    }
}

internal data class EpubDocumentPagingMode(val nativePaging: Boolean, val transition: String)

internal fun epubDocumentPagingMode(
    continuousScroll: Boolean,
    transition: String,
    renditionLayout: EpubRenditionLayout,
    mediaOnlyPage: Boolean = false
): EpubDocumentPagingMode {
    val nativePaging = usesNativeEpubPageTurn(
        continuousScroll, transition, renditionLayout, mediaOnlyPage
    )
    return EpubDocumentPagingMode(nativePaging, if (nativePaging) "none" else transition)
}

internal fun usesMediaOnlyNativeEpubPaging(
    continuousScroll: Boolean,
    transition: String,
    renditionLayout: EpubRenditionLayout,
    mediaOnlyPage: Boolean
): Boolean = mediaOnlyPage &&
    renditionLayout == EpubRenditionLayout.PRE_PAGINATED &&
    usesNativeEpubPageTurn(
        continuousScroll = continuousScroll,
        transition = transition,
        renditionLayout = renditionLayout,
        mediaOnlyPage = mediaOnlyPage
    )

internal fun effectiveEpubDocumentTransition(
    requestedTransition: String,
    mediaOnlyNativePaging: Boolean
): String = if (mediaOnlyNativePaging) "none" else requestedTransition

/**
 * 原排版子资源（图片/字体/样式）加载失败最多记 20 条，避免整本书缺图时刷屏，
 * 又能在排查「图没出来」时看到具体是哪个资源。
 */
private val loggedSubresourceFailures = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

private fun logSubresourceFailure(url: String?, reason: String?) {
    val path = url?.takeIf(String::isNotBlank) ?: return
    if (loggedSubresourceFailures.size >= 20) return
    if (!loggedSubresourceFailures.add(path)) return
    android.util.Log.w("EpubWebViewReader", "subresource failed: $path ($reason)")
}

private fun configKey(
    paginationSignature: String,
    viewportSize: Pair<Int, Int> = 0 to 0,
    chapterIndex: Int,
    fontSizeSp: Float,
    letterSpacingDp: Float,
    textSpacing: EpubTextSpacing,
    fontType: String,
    fontFilePath: String?,
    bodyFontWeight: Float,
    textColorOverride: Int?,
    theme: String,
    coverBackgroundColor: Int?,
    readerBackgroundColor: Int?,
    autoTextColor: Int?,
    readerBackgroundHasImage: Boolean,
    readerBackgroundUrl: String?,
    textAlignment: ReaderTextAlignment,
    preservePublisherBackground: Boolean,
    imagePageCrop: Boolean,
    publisherPaintOnly: Boolean,
    restoreProgressionInclusive: Boolean,
    bionicReadingEnabled: Boolean,
    chineseMode: String,
    punctuationWidth: ReaderPunctuationWidth = ReaderPunctuationWidth.DEFAULT,
    continuousScroll: Boolean,
    pageTransition: String,
    pageTransitionDurationMs: Int,
    edgeTapMode: ReaderEdgeTapMode,
    longPressSelectionRange: LongPressSelectionRange = LongPressSelectionRange.DEFAULT,
    marginTopDp: Float,
    marginRightDp: Float,
    marginBottomDp: Float,
    marginLeftDp: Float,
    initialFragment: String?,
    locatorRequest: EpubLocatorRequest?,
    pageRequest: EpubPageRequest?
): String = listOf(
    paginationSignature,
    viewportSize,
    chapterIndex,
    fontSizeSp,
    letterSpacingDp,
    textSpacing,
    fontType,
    fontFilePath.orEmpty(),
    bodyFontWeight,
    textColorOverride ?: -1,
    theme,
    coverBackgroundColor ?: -1,
    readerBackgroundColor ?: -1,
    autoTextColor ?: -1,
    readerBackgroundHasImage,
    readerBackgroundUrl.orEmpty(),
    textAlignment.key,
    preservePublisherBackground,
    imagePageCrop,
    publisherPaintOnly,
    restoreProgressionInclusive,
    bionicReadingEnabled,
    chineseMode,
    punctuationWidth.key,
    continuousScroll,
    pageTransition,
    pageTransitionDurationMs,
    VisualMotion.durationScale,
    edgeTapMode.key,
    longPressSelectionRange.storageKey,
    marginTopDp,
    marginRightDp,
    marginBottomDp,
    marginLeftDp,
    initialFragment.orEmpty(),
    locatorRequest?.token ?: -1,
    pageRequest?.token ?: -1
).joinToString("|")

internal fun configureReader(
    view: EpubContentWebView,
    paginationSignature: String = "",
    session: BookRenderSession,
    chapterIndex: Int,
    fontType: String,
    fontFilePath: String?,
    letterSpacingDp: Float,
    textSpacing: EpubTextSpacing,
    bodyFontWeight: Float,
    textColorOverride: Int?,
    theme: String,
    coverBackgroundColor: Int?,
    readerBackgroundColor: Int?,
    autoTextColor: Int?,
    readerBackgroundHasImage: Boolean,
    readerBackgroundUrl: String?,
    textAlignment: ReaderTextAlignment,
    preservePublisherBackground: Boolean,
    imagePageCrop: Boolean,
    publisherPaintOnly: Boolean,
    bionicReadingEnabled: Boolean,
    chineseMode: String,
    punctuationWidth: ReaderPunctuationWidth = ReaderPunctuationWidth.DEFAULT,
    restoreLocatorJson: String?,
    restoreProgression: Float,
    restoreProgressionInclusive: Boolean,
    initialFragment: String?,
    continuousScroll: Boolean,
    nativePagingEnabled: Boolean,
    pageTransition: String,
    pageTransitionDurationMs: Int,
    edgeTapMode: ReaderEdgeTapMode,
    marginTopDp: Float,
    longPressSelectionRange: LongPressSelectionRange = LongPressSelectionRange.DEFAULT,
    marginRightDp: Float,
    marginBottomDp: Float,
    marginLeftDp: Float,
    notes: List<Note>?,
    ruleFonts: Map<String, EpubRuleFont> = emptyMap(),
    annotationStyle: ReaderAnnotationStyle,
    locatorRequest: EpubLocatorRequest?,
    pageRequest: EpubPageRequest?,
    preparePageRequest: Boolean = false,
    usePreloadVisualFence: Boolean = false,
    backgroundImageOpacity: Float = 1f,
    backgroundImageBlurDp: Float = 0f,
    backgroundInHost: Boolean = false,
    typographyPreview: Boolean = false,
    typographyLocator: String? = null,
    useHostViewport: Boolean = false,
    deferOffscreenStartImages: Boolean = false,
    onConfigured: ((Boolean) -> Unit)? = null
): Boolean {
    val progression = when (session.pageProgressionDirection(chapterIndex)) {
        EpubPageProgressionDirection.RTL -> "rtl"
        else -> "ltr"
    }
    val readerFontUrl = when {
        fontType == "system" -> null
        else -> session.readerFontUrl(fontFilePath)
    }
    val fontFamily = when {
        // Keep publisher CSS for the default reader font. Explicit platform
        // families are mapped to CSS names so WebView does not silently fall
        // back to a document-selected family.
        fontType == "system" -> null
        fontType == "serif" && readerFontUrl == null -> "serif"
        fontType == "sans_serif" -> "sans-serif"
        fontType == "monospace" -> "monospace"
        readerFontUrl != null -> "Lumi Reader Override"
        // A selected bundled/imported font that failed to load must not leave
        // the document's (possibly monospaced) family in control.
        fontType == "fangsong" || fontType == "kaiti" || fontType.startsWith("custom") ->
            "sans-serif"
        else -> null
    }
    val chineseMapping = ChineseConverter.mappingStrings(chineseMode)
    val punctuationMapping = requireNotNull(ReaderPunctuationWidth.HALF.mapping)
    val config = JSONObject()
        .put("textZoom", view.settings.textZoom)
        .put("theme", theme)
        // Zero is the reader default, not an instruction to erase a
        // publisher's letter-spacing rule.
        .putOpt(
            "letterSpacingDp",
            letterSpacingDp.takeIf { abs(it) > 0.001f }?.coerceIn(-8f, 16f)
        )
        .put("textAlignment", textAlignment.key)
        // Unspecified overrides leave publisher typography intact.
        .putOpt("lineHeight", textSpacing.lineHeight.takeIf { abs(it - 1.5f) > 0.001f }?.coerceIn(ReaderThemeSettings.LINE_HEIGHT_RANGE))
        .putOpt("glossBandPx", textSpacing.glossBandDp.takeIf { it > 0.5f }?.toDouble())
        .putOpt("paragraphSpacingDp", textSpacing.paragraphSpacingDp?.coerceIn(0f, 30f))
        .putOpt("firstLineIndent", textSpacing.firstLineIndent.takeIf { abs(it - 2f) > 0.001f }?.coerceIn(0f, 4f))
        .put("pageBottomAligned", textSpacing.pageBottomAligned && !continuousScroll)
        .put("preservePublisherBackground", preservePublisherBackground)
        .put("imagePageCrop", imagePageCrop)
        .put("publisherPaintOnly", publisherPaintOnly)
        .put("bionicReading", bionicReadingEnabled)
        .put("chineseMode", chineseMode)
        .put("chineseSource", chineseMapping?.first.orEmpty())
        .put("chineseTarget", chineseMapping?.second.orEmpty())
        .put("punctuationWidth", punctuationWidth.key)
        .put("fullPunctuation", punctuationMapping.first)
        .put("halfPunctuation", punctuationMapping.second)
        .putOpt("fontFamily", fontFamily)
        .putOpt("fontUrl", readerFontUrl)
        .put("fontWeightDescriptor", epubReaderFontWeightDescriptor(fontFilePath))
        .put("fontSystemSerifFallback", fontType == "serif")
        .putOpt("fontItalicUrl", if (fontType == "serif" && fontFilePath != null)
            session.readerFontUrl(java.io.File(java.io.File(fontFilePath).parentFile,
                "source_serif4_italic_v1.ttf").path) else null)
        .put("bodyFontWeight", bodyFontWeight.coerceIn(100f, 900f).toDouble())
        .putOpt("textColor", textColorOverride?.let { String.format("#%06X", it and 0xFFFFFF) })
        .putOpt(
            "coverBackgroundColor",
            coverBackgroundColor?.takeUnless { continuousScroll }?.let { String.format("#%06X", it and 0xFFFFFF) }
        )
        .putOpt(
            "backgroundColor",
            readerBackgroundColor?.let { String.format("#%06X", it and 0xFFFFFF) }
        )
        .putOpt(
            "autoTextColor",
            autoTextColor?.let { String.format("#%06X", it and 0xFFFFFF) }
        )
        // 图片背景不能在文档层铺底色（会盖住 WebView 下方的图片层）
        .put("backgroundImage", readerBackgroundHasImage)
        .put("backgroundInHost", backgroundInHost)
        .putOpt("backgroundUrl", readerBackgroundUrl)
        .put("backgroundImageOpacity", backgroundImageOpacity.coerceIn(0f, 1f))
        .put("backgroundImageBlurDp", backgroundImageBlurDp.coerceIn(0f, 40f))
        .put("progression", progression)
        .put("progressionValue", restoreProgression.coerceIn(0f, 1f))
        .put("restoreProgressionInclusive", restoreProgressionInclusive)
        .put("flow", if (continuousScroll) "scrolled" else "paginated")
        .put("nativePaging", nativePagingEnabled)
        .put("transition", pageTransition)
        .put("transitionDurationMs", pageTransitionDurationMs.coerceIn(1, 1200))
        .put("visualDurationScale", VisualMotion.durationScale)
        .put("edgeTapLeft", edgeTapMode.leftAction.toEpubTurnDirection())
        .put("edgeTapRight", edgeTapMode.rightAction.toEpubTurnDirection())
        .put("customTapZones", ReaderTapZoneHook.active)
        .put("longPressSelectionRange", longPressSelectionRange.storageKey)
        .put("canTurnPrevious", chapterIndex > 0)
        .put("canTurnNext", chapterIndex + 1 < session.chapterCount)
        .put("scrollViewportInsets", JSONObject()
            .put("top", if (continuousScroll) marginTopDp.coerceAtLeast(0f) else 0f)
            .put("bottom", if (continuousScroll) marginBottomDp.coerceAtLeast(0f) else 0f))
        .put("scrollViewportBackgroundColor", "#" +
            (((view.parent as? EpubPageTurnHost)?.viewportBackgroundColor ?: android.graphics.Color.WHITE)
                and 0x00ffffff).toString(16).padStart(6, '0'))
        .put(
            "insets",
            JSONObject()
                .put("top", if (continuousScroll) 0f else marginTopDp)
                .put("right", marginRightDp)
                .put("bottom", if (continuousScroll) 0f else marginBottomDp)
                .put("left", marginLeftDp)
        )
    if (useHostViewport || session.renditionLayout(chapterIndex) == EpubRenditionLayout.PRE_PAGINATED) {
        val density = view.resources.displayMetrics.density.coerceAtLeast(1f)
        // Insets may have just changed, before Android has laid out the child.
        val host = view.parent as? EpubPageTurnHost
        val margins = view.layoutParams as? android.view.ViewGroup.MarginLayoutParams
        val viewportHeight = if (host != null && host.height > 0) {
            (host.height - (margins?.topMargin ?: 0) - (margins?.bottomMargin ?: 0)).coerceAtLeast(1)
        } else view.height
        config.put("viewport", JSONObject()
            .put("width", view.width / density)
            .put("height", viewportHeight / density))
    }
    val lifecycle = view.documentLifecycle
    config.put("textZoom", view.settings.textZoom)
    config.put("typographyPreview", typographyPreview)
    val layoutKey = JSONObject(config.toString()).apply {
        remove("progressionValue")
        remove("restoreProgressionInclusive")
        put("paginationSignature", paginationSignature)
    }.toString()
    config.put("deferOffscreenStartImages", deferOffscreenStartImages)
    val shouldConfigure = lifecycle.configure(layoutKey)
    view.pageIndexSignature = paginationSignature
    val generation = lifecycle.configurationGeneration
    config.put("configurationGeneration", generation)
    if (typographyLocator != null) {
        config.putOpt("typographyLocator", runCatching { JSONObject(typographyLocator) }.getOrNull())
    }
    val chapterPath = session.chapterHref(chapterIndex)
    val locatorJson = locatorRequest
        ?.takeIf { it.chapterIndex == chapterIndex }
        ?.locatorJson
        ?: restoreLocatorJson
    val locator = locatorJson
        ?.let { runCatching { JSONObject(it) }.getOrNull() }
        ?.takeIf { it.optString("href") == chapterPath }
    var hasNavigationCommand = false
    val script = buildString {
        append("(function(){if(document.querySelector('parsererror'))return 'document_error';if(!window.LumiReader)return 'missing';try{")
        if (shouldConfigure) {
            append("window.LumiReader.configure(")
            append(config.toString())
            append(");")
        }
        if (notes != null) {
            append("window.LumiReader.setHighlights(")
            append(highlightsJson(notes, ruleFonts).toString())
            append(",")
            append(annotationGeometryJson(annotationStyle).toString())
            append(");")
        }
        // Foreign-language glosses; the JS side skips unchanged input.
        append(ReaderGlossBridge.script.value)
        val locatorCommand = locatorRequest?.takeIf { it.chapterIndex == chapterIndex }
            ?.let { "locator:${it.token}" } ?: "initialRestore"
        if (locator != null && lifecycle.issueCommand(locatorCommand)) {
            hasNavigationCommand = true
            append("window.LumiReader.restore(")
            append(locator.toString())
            append(");")
        }
        if (!initialFragment.isNullOrBlank() && lifecycle.issueCommand("fragment:$initialFragment")) {
            hasNavigationCommand = true
            append("window.LumiReader.goToFragment(")
            append(JSONObject.quote(initialFragment))
            append(");")
        }
        if (pageRequest?.chapterIndex == chapterIndex &&
            lifecycle.issueCommand("page:$preparePageRequest:${pageRequest.token}")) {
            hasNavigationCommand = true
            if (preparePageRequest) {
                append("window.LumiReader.preparePage(")
                append(pageRequest.pageIndex.coerceAtLeast(0))
                append(',')
                append(pageRequest.token)
                append(',')
                append(usePreloadVisualFence)
                append(");")
            } else if (pageRequest.chapterFraction != null) {
                append("window.LumiReader.goToProgression(")
                append(pageRequest.chapterFraction.coerceIn(0f, 1f))
                append(");")
            } else {
                append("window.LumiReader.goToPage(")
                append(pageRequest.pageIndex.coerceAtLeast(0))
                append(");")
            }
        }
        append("window.LumiReader.reportLayoutStatus();return 'ok';}catch(e){return 'execution_error';}})();")
    }
    view.evaluateConfiguration(
        script,
        replaceable = shouldConfigure && !hasNavigationCommand && onConfigured == null
    ) { result ->
        if (generation != lifecycle.configurationGeneration) return@evaluateConfiguration
        val success = result == "\"ok\""
        view.configurationFailureReason = when (result) {
            "\"missing\"" -> EpubInitialLoadFailureReason.READER_SCRIPT_MISSING
            "\"document_error\"" -> EpubInitialLoadFailureReason.MAIN_FRAME_ERROR
            else -> EpubInitialLoadFailureReason.SCRIPT_EXECUTION_ERROR
        }
        if (!success) lifecycle.configurationFailed(generation)
        onConfigured?.invoke(success)
    }
    return shouldConfigure
}

private fun ReaderEdgeTapAction.toEpubTurnDirection(): Int = when (this) {
    ReaderEdgeTapAction.PREVIOUS_PAGE -> -1
    ReaderEdgeTapAction.NEXT_PAGE -> 1
}

private fun WebView.turnEpubPage(action: ReaderEdgeTapAction) {
    val command = when (action) {
        ReaderEdgeTapAction.PREVIOUS_PAGE -> "previous"
        ReaderEdgeTapAction.NEXT_PAGE -> "next"
    }
    evaluateJavascript("window.LumiReader&&window.LumiReader.$command();", null)
}

private fun EpubContentWebView.showMissingLinkTarget() {
    android.widget.Toast.makeText(
        context,
        context.getString(com.huangder.lumibooks.R.string.epub_link_target_missing),
        android.widget.Toast.LENGTH_SHORT
    ).show()
}

internal suspend fun requestPageText(
    view: WebView?,
    loadedChapter: Int,
    requestedChapter: Int,
    requestedPage: Int,
    expectedUrl: String
): EpubPageText? {
    if (view == null || loadedChapter != requestedChapter ||
        view.url.orEmpty().substringBefore('#') != expectedUrl
    ) return null
    return suspendCancellableCoroutine { continuation ->
        view.post {
            if (!continuation.isActive) return@post
            view.evaluateJavascript(
                "window.LumiReader?JSON.stringify(window.LumiReader.pageText(" +
                    requestedPage.coerceAtLeast(0) + ")):null"
            ) { encoded ->
                if (!continuation.isActive) return@evaluateJavascript
                if (view.url.orEmpty().substringBefore('#') != expectedUrl) {
                    continuation.resume(null)
                    return@evaluateJavascript
                }
                val decoded = runCatching { JSONArray("[$encoded]").optString(0) }.getOrNull()
                val payload = decoded?.let { runCatching { JSONObject(it) }.getOrNull() }
                continuation.resume(
                    payload?.let {
                        EpubPageText(
                            chapterIndex = requestedChapter,
                            pageIndex = it.optInt("pageIndex", requestedPage).coerceAtLeast(0),
                            pageCount = it.optInt("pageCount", 1).coerceAtLeast(1),
                            text = it.optString("text"),
                            chapterText = it.optString("chapterText"),
                            startCharacterOffset = it.optInt("startCharacterOffset", 0)
                                .coerceAtLeast(0),
                            endCharacterOffset = it.optInt(
                                "endCharacterOffset",
                                it.optString("chapterText").length
                            ).coerceAtLeast(0)
                        )
                    }
                )
            }
        }
    }
}

internal fun applyHighlights(
    view: WebView,
    notes: List<Note>,
    ruleFonts: Map<String, EpubRuleFont>,
    annotationStyle: ReaderAnnotationStyle
) {
    val script = "window.LumiReader&&window.LumiReader.setHighlights(" +
        "${highlightsJson(notes, ruleFonts)},${annotationGeometryJson(annotationStyle)});"
    if (view is EpubContentWebView) view.evaluateVisualUpdate("highlights", script)
    else view.evaluateJavascript(script, null)
}

internal fun applyTtsHighlight(
    view: WebView,
    viewChapter: Int,
    sentence: TtsSentencePosition?,
    appearance: TtsHighlightAppearance,
    follow: Boolean = false
) {
    val command = if (sentence != null && sentence.chapterIndex == viewChapter) {
        "window.LumiReader&&window.LumiReader.setTtsHighlight(" +
            "${sentence.startOffset},${sentence.endOffset}," +
            JSONObject.quote(appearance.color.toCssColor()) + ",$follow,${appearance.style == TtsHighlightStyle.LINE_BAND});"
    } else {
        "window.LumiReader&&window.LumiReader.setTtsHighlight(null,null,null);"
    }
    if (view is EpubContentWebView) view.evaluateVisualUpdate("tts", command)
    else view.evaluateJavascript(command, null)
}

/** 笔记高亮/划线几何（CSS px 与 dp 等价），只用于重绘高亮层，不参与排版 key。 */
internal fun annotationGeometryJson(style: ReaderAnnotationStyle): JSONObject = JSONObject()
    .put("highlightWidth", style.highlightWidthDp.toDouble())
    .put("highlightHeight", style.highlightHeightDp.toDouble())
    .put("highlightOffset", style.highlightOffsetYDp.toDouble())
    .put("underlineThickness", style.underlineThicknessDp.toDouble())
    .put("underlineOffset", style.underlineOffsetYDp.toDouble())

internal fun highlightsJson(
    notes: List<Note>,
    ruleFonts: Map<String, EpubRuleFont> = emptyMap()
): JSONArray = JSONArray().apply {
    notes.filterNot { it.isStale }.forEach { note ->
        val item = JSONObject().put("exact", note.selectedText).put("color", note.color.toCssColor()).put("type", note.type)
            .put("generatedByRule", note.isGeneratedByHighlightRule)
        RuleStyleJson.decode(note.styleSnapshotJson)?.let { decodedStyle ->
            val style = annotationSnapshotStyleForRendering(note, decodedStyle)
            item.put("ruleStyle", JSONObject().apply {
                style.textColor?.let { put("textColor", it.toCssColor()) }
                style.highlightColor?.let { put("highlightColor", it.toCssColor()) }
                put("highlightMode", style.highlightMode)
                put("underlineMode", style.underlineMode)
                put("fontWeight", style.fontWeight)
                put("italic", style.italic)
                val font = ruleFonts[style.fontType]
                val fontFamily = when {
                    style.fontType == "serif" -> if (font != null) "LumiRuleSerif" else "serif"
                    style.fontType == "sans_serif" -> "sans-serif"
                    style.fontType == "monospace" -> "monospace"
                    font == null -> null
                    style.fontType == "fangsong" -> "LumiRuleFangSong"
                    style.fontType == "kaiti" -> "LumiRuleKaiTi"
                    style.fontType.startsWith("custom:") ->
                        "LumiRule_${style.fontType.removePrefix("custom:")}"
                    else -> null
                }
                fontFamily?.let { put("fontFamily", it) }
                if (fontFamily != null && font != null) {
                    put("fontUrl", font.url)
                    put("fontWeightDescriptor", font.weightDescriptor)
                }
            })
        }
        note.startLocatorJson?.let { json ->
            runCatching { JSONObject(json) }.getOrNull()?.let { item.put("start", it) }
        }
        note.endLocatorJson?.let { json ->
            runCatching { JSONObject(json) }.getOrNull()?.let { item.put("end", it) }
        }
        put(item)
    }
}

private fun String.toCssColor(): String {
    if (length == 9 && startsWith("#")) return "#" + substring(3) + substring(1, 3)
    return this
}

private fun Int.toCssColor(): String =
    ("#" + Integer.toHexString(this).padStart(8, '0').takeLast(8)).toCssColor()

internal fun JSONObject.withChapterHref(href: String): JSONObject = apply {
    put("version", optInt("version", 1))
    put("href", href)
}

internal fun EpubLocator.toJson(): JSONObject = JSONObject()
    .put("version", version)
    .put("href", href)
    .put("domPath", JSONArray(domPath))
    .put("textOffset", textOffset)
    .put("textPosition", textPosition)
    .put("textLength", textLength)
    .put("exact", exact)
    .put("prefix", prefix)
    .put("suffix", suffix)
    .put("progression", progression)

@SuppressLint("SetJavaScriptEnabled")
internal fun configureEpubWebViewSettings(view: WebView) {
    view.setBackgroundColor(Color.TRANSPARENT)
    view.isVerticalScrollBarEnabled = false
    view.isHorizontalScrollBarEnabled = false
    view.overScrollMode = WebView.OVER_SCROLL_NEVER
    view.settings.apply {
        javaScriptEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        allowFileAccessFromFileURLs = false
        allowUniversalAccessFromFileURLs = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(false)
        domStorageEnabled = false
        databaseEnabled = false
        builtInZoomControls = false
        displayZoomControls = false
        useWideViewPort = false
        loadWithOverviewMode = false
        setSupportZoom(false)
        mediaPlaybackRequiresUserGesture = true
        loadsImagesAutomatically = true
        // Only three bounded page views exist; raster neighbours before exposing a strip.
        offscreenPreRaster = true
        blockNetworkLoads = true
        safeBrowsingEnabled = true
    }
}

internal fun blockedResponse(): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "UTF-8",
    403,
    "Blocked",
    mapOf("Cache-Control" to "no-store"),
    ByteArrayInputStream(ByteArray(0))
)
