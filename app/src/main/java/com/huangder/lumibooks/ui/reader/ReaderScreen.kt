package com.huangder.lumibooks.ui.reader

import com.huangder.lumibooks.ui.components.LumiMorphText
import androidx.compose.ui.focus.onFocusChanged
import com.huangder.lumibooks.util.readerLetterSpacingEm
import com.huangder.lumibooks.util.parser.ReaderArt
import androidx.compose.runtime.key

import com.huangder.lumibooks.ui.icons.ControlIcon

import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.domain.model.ReaderBar
import com.huangder.lumibooks.domain.model.ReaderBarLayout
import com.huangder.lumibooks.domain.model.ReaderControl
import com.huangder.lumibooks.domain.model.ReaderKind
import com.huangder.lumibooks.domain.model.placeReaderControls

import com.huangder.lumibooks.ui.components.AppDialogAction
import com.huangder.lumibooks.ui.components.AppDialogActionRole

import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import com.huangder.lumibooks.domain.model.SelectionMenuAction
import com.huangder.lumibooks.domain.model.SelectionMenuSettings
import com.huangder.lumibooks.ui.components.SelectionMenuSettingsDialog
import com.huangder.lumibooks.ui.components.labelRes
import com.huangder.lumibooks.domain.model.ReaderImageAdjustments
import com.huangder.lumibooks.domain.model.ReaderPageCorner
import com.huangder.lumibooks.BuildConfig
import com.huangder.lumibooks.ui.icons.AppIcons

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import androidx.compose.foundation.systemGestureExclusion
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.provider.Settings
import android.text.Selection
import android.text.SpanWatcher
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ClickableSpan
import android.text.style.ImageSpan
import android.text.style.URLSpan
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.MotionEvent
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import androidx.compose.animation.core.snap
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import com.huangder.lumibooks.ui.animation.VisualMotion.delayMillis
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Constraints
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.ui.theme.drawAppShape
import androidx.compose.ui.draw.blur
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import com.huangder.lumibooks.ui.components.AnnotationTagSheet
import com.huangder.lumibooks.ui.components.AnnotationTagChips
import com.huangder.lumibooks.ui.components.AnnotationListFilters
import com.huangder.lumibooks.ui.bookshelf.ReadingMarkFilter
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlin.math.roundToInt
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.Canvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.huangder.lumibooks.ui.theme.LocalAppBaseDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.viewinterop.AndroidView
import com.huangder.lumibooks.domain.model.resolveImageSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import android.app.Activity
import com.huangder.lumibooks.ui.navigation.Screen
import androidx.core.graphics.ColorUtils
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.LocalConfiguration
import com.huangder.lumibooks.ui.animation.AppEasing
import com.huangder.lumibooks.ui.animation.LumiMotion
import com.huangder.lumibooks.ui.animation.cardPressEffect
import com.huangder.lumibooks.ui.components.ConfigurableBackHandler
import com.huangder.lumibooks.ui.components.ConfigurableBottomSheetBackHandler
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import com.huangder.lumibooks.ui.components.LumiTextField
import androidx.compose.ui.text.font.FontFamily
import com.huangder.lumibooks.ui.components.LocalLiquidGlassContrastEnabled
import com.huangder.lumibooks.ui.components.LiquidGlassMenuItem
import com.huangder.lumibooks.ui.components.LiquidGlassMenuSpec
import com.huangder.lumibooks.ui.components.LocalLiquidGlassMenuHost
import com.huangder.lumibooks.ui.components.liquidGlassMenuAnchor
import com.huangder.lumibooks.ui.components.LiquidGlassMenuHost
import com.huangder.lumibooks.ui.components.LiquidMenuCloseStyle
import com.huangder.lumibooks.ui.components.icon
import com.huangder.lumibooks.ui.icons.directionalIcon
import com.huangder.lumibooks.ui.components.LiquidGlassAlertDialog
import com.huangder.lumibooks.ui.reader.finish.BookFinishActions
import com.huangder.lumibooks.ui.reader.finish.BookFinishColors
import com.huangder.lumibooks.ui.reader.finish.BookFinishEntrance
import com.huangder.lumibooks.ui.reader.finish.BookFinishInlinePage
import com.huangder.lumibooks.ui.reader.finish.BookFinishOverlay
import com.huangder.lumibooks.ui.reader.finish.BookFinishPullState
import com.huangder.lumibooks.ui.components.LiquidGlassDialog
import com.huangder.lumibooks.ui.components.EditInputDialog
import com.huangder.lumibooks.ui.excerpt.ExcerptRequest
import com.huangder.lumibooks.ui.excerpt.ExcerptSheet
import com.huangder.lumibooks.ui.components.SwipeRevealItem
import com.huangder.lumibooks.ui.components.lumiCardSurface
import com.huangder.lumibooks.ui.components.LiquidGlassButton
import com.huangder.lumibooks.ui.components.LiquidGlassIconButton
import com.huangder.lumibooks.ui.components.LiquidGlassTextButton
import com.huangder.lumibooks.ui.components.LiquidGlassSegmentedControl
import com.huangder.lumibooks.ui.components.ProvideLiquidGlassBackdrop
import com.huangder.lumibooks.ui.components.animateBottomSheetIn
import com.huangder.lumibooks.ui.components.animateBottomSheetOut
import com.huangder.lumibooks.ui.components.LiquidGlassColumnSheetContainer
import com.huangder.lumibooks.ui.components.LiquidGlassSheetContainer
import com.huangder.lumibooks.ui.components.materialBottomSheetMotion
import com.huangder.lumibooks.ui.components.adaptiveSheetFrame
import com.huangder.lumibooks.ui.components.ReaderSystemBarStyle
import com.huangder.lumibooks.ui.components.LocalReaderStatusBarVisible
import com.huangder.lumibooks.ui.components.readerStatusBarPadding
import com.huangder.lumibooks.ui.reader.engine.ReadView
import com.huangder.lumibooks.ui.reader.engine.ReaderNoteMarkerSpan
import com.huangder.lumibooks.ui.reader.engine.hasReaderNoteMarker
import com.huangder.lumibooks.ui.reader.engine.readerNoteMarkerEnd
import com.huangder.lumibooks.ui.bookshelf.CoverSearchEngine
import com.huangder.lumibooks.ui.reader.engine.ReadViewCallbacks
import com.huangder.lumibooks.ui.reader.engine.BookmarkPullGestureTracker
import com.huangder.lumibooks.ui.reader.engine.resolveReaderTypeface
import com.huangder.lumibooks.ui.reader.engine.ResolvedReaderTypeface
import com.huangder.lumibooks.ui.reader.engine.ReaderImageHit
import com.huangder.lumibooks.ui.reader.engine.floatHit
import com.huangder.lumibooks.ui.reader.engine.layoutReaderIllustrations
import com.huangder.lumibooks.ui.reader.engine.ReaderHighlightSpan
import com.huangder.lumibooks.ui.reader.engine.ReaderSearchHighlightSpan
import com.huangder.lumibooks.ui.reader.engine.TtsHighlightRange
import com.huangder.lumibooks.ui.reader.engine.TtsSentenceHighlightSpan
import com.huangder.lumibooks.ui.reader.engine.TtsHighlightAppearance
import com.huangder.lumibooks.tts.TtsHighlightStyle
import com.huangder.lumibooks.ui.reader.engine.WaveUnderlineSpan
import com.huangder.lumibooks.ui.reader.engine.RoundedHighlightTextView
import com.huangder.lumibooks.ui.reader.engine.SentenceJumpDoubleTapGate
import com.huangder.lumibooks.ui.reader.engine.ReaderLineGeometry
import com.huangder.lumibooks.ui.reader.engine.ReaderGuideLine
import com.huangder.lumibooks.ui.reader.engine.readableGuideLines
import com.huangder.lumibooks.ui.reader.engine.readerGuideShadeColor
import com.huangder.lumibooks.ui.reader.engine.readerGuideStepIndex
import com.huangder.lumibooks.ui.reader.engine.readerGuideScrollDistance
import com.huangder.lumibooks.ui.reader.engine.readerGuideFocusedIndex
import com.huangder.lumibooks.ui.reader.engine.drawReaderGuideOverlay
import com.huangder.lumibooks.ui.reader.engine.ReaderBackgroundConfig
import com.huangder.lumibooks.ui.reader.engine.ReaderLayoutConfig
import com.huangder.lumibooks.ui.reader.engine.ReaderRenderConfig
import com.huangder.lumibooks.util.performance.ReaderOpenPerformance
import com.huangder.lumibooks.util.performance.tracePerformance
import com.huangder.lumibooks.util.performance.ReaderOpenStage
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppRadius
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.util.parser.TxtTocRule
import com.huangder.lumibooks.util.parser.TxtTocRuleBuiltIns
import com.huangder.lumibooks.util.parser.TxtTocRuleCompiler
import com.huangder.lumibooks.util.parser.TxtTocRuleDiagnostics
import com.huangder.lumibooks.MainActivity
import com.huangder.lumibooks.domain.model.ReaderVolumeKeyAction
import com.huangder.lumibooks.domain.model.CatalogProgressScope
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.ReaderBackgroundType
import com.huangder.lumibooks.domain.model.ReaderThemeSuites
import com.huangder.lumibooks.domain.model.ReaderCornerContent
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.domain.model.ReaderWritingMode
import com.huangder.lumibooks.domain.model.HighlightRule
import com.huangder.lumibooks.domain.model.RuleStyle
import com.huangder.lumibooks.highlight.RuleStyleJson
import com.huangder.lumibooks.util.DownloadedFonts
import com.huangder.lumibooks.util.epub.BookRenderSession
import com.huangder.lumibooks.util.epub.EpubRenderMode
import com.huangder.lumibooks.util.parser.TxtEncoding
import com.huangder.lumibooks.util.parser.TxtIndexState
import com.huangder.lumibooks.tts.TtsPlaybackState
import com.huangder.lumibooks.tts.TtsPageChangeOrigin
import com.huangder.lumibooks.tts.TtsPageTurnRequest
import com.kyant.backdrop.Backdrop
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import coil.load
import android.text.Spanned
import androidx.compose.ui.layout.ContentScale
import com.huangder.lumibooks.ui.components.AppSheetHeader
import com.huangder.lumibooks.ui.theme.AppPresentation

private data class ReaderLinkLocation(
    val chapterIndex: Int,
    val pageIndex: Int,
    val chapterFraction: Float? = null,
    val characterOffset: Int? = null,
    val locatorJson: String? = null,
    val paginationKey: Any? = null,
    val isListeningReadingReturn: Boolean = false
)

internal data class ContinuousScrollRequest(
    val chapterIndex: Int,
    val chapterFraction: Float = 0f,
    val origin: TtsPageChangeOrigin = TtsPageChangeOrigin.USER,
    val characterOffset: Int? = null,
    val requestId: Long = System.nanoTime(),
    val lineViewportTop: Int = 0
)

private data class ReaderMenuSnapshot(
    val chapterIndex: Int,
    val chapterTitle: String,
    val pageIndex: Int,
    val pageCount: Int,
    val bookProgressPercent: Float,
    val rightPageIndex: Int? = null,
    val rightChapterIndex: Int? = null
)

private data class ReaderBookmarkPageKey(
    val chapterIndex: Int,
    val pageIndex: Int,
    val characterOffset: Int?
)

private enum class BookmarkPullSettleMode {
    ADD_COMMIT,
    ADD_CANCEL,
    REMOVE_COMMIT,
    REMOVE_CANCEL
}

private fun formatReaderPageLabel(
    currentPage: Int,
    rightPageIndex: Int?,
    chapterPageCount: Int,
    rightChapterIndex: Int? = null,
    currentChapterIndex: Int? = null
): String {
    val total = chapterPageCount.coerceAtLeast(1)
    return if (rightPageIndex != null && rightPageIndex >= 0) {
        if (rightChapterIndex != null && currentChapterIndex != null &&
            rightChapterIndex >= 0 && rightChapterIndex != currentChapterIndex
        ) {
            "$currentPage / $total · 第${rightChapterIndex + 1}章 ${rightPageIndex + 1}"
        } else {
            "$currentPage–${rightPageIndex + 1} / $total"
        }
    } else {
        "$currentPage / $total"
    }
}

internal data class ContinuousSearchHighlight(
    val chapterIndex: Int,
    val start: Int,
    val end: Int
)

internal data class ContinuousTextSelection(
    val start: Int,
    val end: Int,
    val selectedText: String,
    val startX: Float,
    val endX: Float,
    val topY: Float,
    val bottomY: Float,
    val annotationOnly: Boolean = false
)

internal fun shouldClearSelectionAfterMenuDismiss(
    isBookLayout: Boolean,
    annotationOnly: Boolean
): Boolean = !isBookLayout || !annotationOnly

internal fun handleContinuousReaderSurfaceTap(
    selectionMenuVisible: Boolean,
    dismissSelectionMenu: () -> Unit,
    toggleReaderMenu: () -> Unit
) {
    if (selectionMenuVisible) dismissSelectionMenu() else toggleReaderMenu()
}

internal class ContinuousMenuTapGate(
    private val duplicateWindowMillis: Long = 80L
) {
    private var lastDispatchMillis = Long.MIN_VALUE

    fun dispatch(nowMillis: Long, action: () -> Unit): Boolean {
        val elapsed = if (lastDispatchMillis == Long.MIN_VALUE) {
            Long.MAX_VALUE
        } else {
            nowMillis - lastDispatchMillis
        }
        if (elapsed in 0..duplicateWindowMillis) return false
        lastDispatchMillis = nowMillis
        action()
        return true
    }
}

internal fun isContinuousSingleImageChapter(
    text: CharSequence,
    imageSpanCount: Int
): Boolean = imageSpanCount == 1 && text.all { character ->
    character.isWhitespace() || character == '\uFFFC'
}

/** Canvas 引擎注释气泡状态：注释正文 + 锚点在窗口中的坐标（像素）。 */
internal data class ReaderFootnoteBubble(
    val text: String,
    val entries: List<com.huangder.lumibooks.domain.model.Note> = emptyList(),
    val anchorWindowX: Float,
    val anchorWindowY: Float
)

internal enum class AnnotationColorTarget(val noteType: String) {
    HIGHLIGHT("highlight"),
    UNDERLINE("underline")
}

internal class ContinuousSelectionController {
    var activeView: ContinuousSelectableTextView? = null
    var selection: com.huangder.lumibooks.ui.reader.engine.ReaderContentSelection? = null
        private set

    fun update(view: ContinuousSelectableTextView, chapter: Int, start: Int, end: Int) {
        if (activeView !== view) clear()
        activeView = view
        selection = com.huangder.lumibooks.ui.reader.engine.ReaderContentSelection(
            chapter, view.text.length, minOf(start, end), maxOf(start, end)
        )
    }

    fun currentSelection(): com.huangder.lumibooks.ui.reader.engine.ReaderContentSelection? {
        val owner = activeView?.takeIf { it.isAttachedToWindow } ?: return null
        val saved = selection ?: return null
        val start = Selection.getSelectionStart(owner.text)
        val end = Selection.getSelectionEnd(owner.text)
        if (start < 0 || end < 0 || start == end || maxOf(start, end) > owner.text.length) return null
        return saved.copy(chapterLength = owner.text.length, anchor = start, focus = end)
    }

    fun released(view: ContinuousSelectableTextView) {
        if (activeView !== view) return
        activeView = null
        selection = null
    }

    fun clear() {
        val previous = activeView
        previous?.clearReaderSelection()
        activeView = null
        selection = null
    }
}

internal class ContinuousSelectableTextView(context: Context) : RoundedHighlightTextView(context) {
    var onReaderContentDrawn: (() -> Unit)? = null
    public override var readerImageBleed: Boolean = false
        set(value) { if (field != value) { field = value; invalidate() } }
    private val drawingWindow = ContinuousReaderDrawingWindow()
    private val drawingViewport = android.graphics.Rect()
    private var drawingGeometry: ReaderLineGeometry? = null
    private var drawingLayout: android.text.Layout? = null
    private var drawingLayoutWidth = -1
    private var drawingPaint: android.text.TextPaint? = null
    private var drawingJustification = -1
    private var drawingForceLastLine = false
    private val drawingGeometryWatcher = object : android.text.SpanWatcher, android.text.NoCopySpan {
        private fun changed(span: Any) {
            if (span is android.text.style.MetricAffectingSpan || span is android.text.style.ParagraphStyle) {
                drawingGeometry = null
            }
        }
        override fun onSpanAdded(text: Spannable, what: Any, start: Int, end: Int) = changed(what)
        override fun onSpanRemoved(text: Spannable, what: Any, start: Int, end: Int) = changed(what)
        override fun onSpanChanged(text: Spannable, what: Any, oldStart: Int, oldEnd: Int,
            newStart: Int, newEnd: Int) = changed(what)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // LazyColumn can measure this chapter on every scroll. Geometry is
        // invalidated by text/metric changes below and by layout/paint checks.
        tracePerformance("Lumi.scroll.chapter_measure") { super.onMeasure(widthMeasureSpec, heightMeasureSpec) }
    }

    override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
        drawingGeometry = null
        super.onTextChanged(text, start, before, count)
    }

    override fun readerDrawingGeometry(textLayout: android.text.Layout, spanned: Spanned): ReaderLineGeometry {
        if (spanned is Spannable && spanned.getSpanStart(drawingGeometryWatcher) < 0) {
            spanned.setSpan(drawingGeometryWatcher, 0, spanned.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        }
        val samePaint = android.os.Build.VERSION.SDK_INT >= 28 &&
            drawingPaint?.equalsForTextMeasurement(textLayout.paint) == true
        if (drawingGeometry == null || drawingLayout !== textLayout ||
            drawingLayoutWidth != textLayout.width || !samePaint ||
            drawingJustification != readerJustificationMode ||
            drawingForceLastLine != readerForceLastLineJustification) {
            drawingGeometry = super.readerDrawingGeometry(textLayout, spanned)
            drawingLayout = textLayout
            drawingLayoutWidth = textLayout.width
            drawingPaint = android.text.TextPaint(textLayout.paint)
            drawingJustification = readerJustificationMode
            drawingForceLastLine = readerForceLastLineJustification
        }
        return checkNotNull(drawingGeometry)
    }

    /** Compose placement can move this chapter without invalidating its RenderNode. */
    internal fun updateReaderDrawingViewport() {
        val viewport = onSelectionViewport ?: return
        if (!viewport(drawingViewport)) drawingViewport.setEmpty()
        if (drawingWindow.update(drawingViewport, width, height)) invalidate()
    }

    override fun onDraw(canvas: android.graphics.Canvas) = tracePerformance("Lumi.scroll.chapter_draw") {
        if (onSelectionViewport == null) {
            super.onDraw(canvas)
            return
        }
        updateReaderDrawingViewport()
        if (drawingWindow.bounds.isEmpty) return
        // A hardware RecordingCanvas is sized to this entire chapter; its clip
        // does not inherit LazyColumn's viewport. Limit recording explicitly.
        val saved = canvas.save()
        try {
            canvas.clipRect(drawingWindow.bounds)
            super.onDraw(canvas)
        } finally {
            canvas.restoreToCount(saved)
        }
        if (text.isNotEmpty()) {
            onReaderContentDrawn?.let { callback ->
                onReaderContentDrawn = null
                post(callback)
            }
        }
    }

    var lineGuideMode: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value) clearReaderSelection()
        }
    var onReaderTap: (() -> Unit)? = null
    var savedAnnotations: List<com.huangder.lumibooks.domain.model.Note> = emptyList()
    var onLinkTap: ((String, Float, Float) -> Unit)? = null
    /** 点击笔记句末消息图标：笔记文本 + View 内坐标。 */
    var onNoteMarkerTap: ((String, Float, Float) -> Unit)? = null
    /** 听书进行中双击正文：回调章节级字符偏移，交由上层跳转朗读。 */
    var onSentenceDoubleTap: ((Int) -> Unit)? = null
    /** 听书进行中为区分双击，单击动作需延后一个双击超时。 */
    var ttsJumpEnabled: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            sentenceJumpGate.reset()
            if (!value) cancelPendingTapAction()
        }
    var onImageLongPress: ((ReaderImageHit) -> Unit)? = null
    var onSelectionChanging: (() -> Unit)? = null
    var onReaderSelection: ((ContinuousTextSelection) -> Unit)? = null
    var onReaderSelectionRangeChanged: ((Int, Int) -> Unit)? = null
    var onReaderSelectionCleared: (() -> Unit)? = null
    var onExplicitReveal: ((android.graphics.Rect) -> Boolean)? = null
    var onManualScrollStarted: (() -> Unit)? = null
    var onAccessibilityScroll: ((Boolean) -> Boolean)? = null
    var onSelectionEdgeScroll: ((Float) -> Unit)? = null
    var onSelectionViewport: ((android.graphics.Rect) -> Boolean)? = null
    private var selectionEdgeDirection = 0
    private var selectionPointerWindowX = 0f
    private var selectionPointerWindowY = 0f
    private var explicitReveal = false
    private var annotationKey: Any? = null

    private var sourceText: CharSequence? = null
    private var replacingText = false
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var tapDownX = 0f
    private var tapDownY = 0f
    private var tapDownTime = 0L
    private var tapMoved = false
    private var manualScrollReported = false
    private var tapHadSelection = false
    private var clickDispatched = false
    private var annotationTapHandled = false
    private var readerTapCandidate = false
    private val tapSlopPx =
        android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val tapDurationLimitMs =
        android.view.ViewConfiguration.getLongPressTimeout().toLong()
    private var pendingTapAction: Runnable? = null
    private val sentenceJumpGate = SentenceJumpDoubleTapGate(
        timeoutMs = android.view.ViewConfiguration.getDoubleTapTimeout().toLong(),
        slopPx = android.view.ViewConfiguration.get(context).scaledDoubleTapSlop.toFloat()
    )
    private val selectionDispatch = Runnable { dispatchReaderSelection() }
    private val selectionClearDispatch = Runnable {
        if (!replacingText && readerDraggingStartHandle == null && !hasReaderSelection()) {
            endReaderSelectionSession()
            onReaderSelectionCleared?.invoke()
        }
    }
    private val selectionEdgeScroll = object : Runnable {
        override fun run() {
            if (readerDraggingStartHandle == null || !isAttachedToWindow) return
            val visible = android.graphics.Rect()
            if (!selectionVisibleRect(visible)) return
            val direction = selectionDirectionAtPointer(visible)
            selectionEdgeDirection = direction
            if (direction == 0 || !updateSelectionAtPointer(visible)) return
            // Keep the selection in its owning chapter and stop at its actual edge.
            val remaining = if (direction < 0) visible.top else height - visible.bottom
            if (remaining <= 0) return
            val scroll = onSelectionEdgeScroll ?: return
            scroll(direction * minOf(12f * resources.displayMetrics.density, remaining.toFloat()))
            postDelayed(this, 16L)
        }
    }

    private fun selectionVisibleRect(out: android.graphics.Rect): Boolean =
        (onSelectionViewport?.invoke(out) ?: getLocalVisibleRect(out)) && out.height() > 1

    private fun selectionDirectionAtPointer(visible: android.graphics.Rect): Int {
        val location = IntArray(2).also(::getLocationInWindow)
        val y = selectionPointerWindowY - location[1]
        val edge = minOf(24f * resources.displayMetrics.density, visible.height() / 2f)
        return when {
            y < visible.top + edge -> -1
            y > visible.bottom - edge -> 1
            else -> 0
        }
    }

    private fun updateSelectionAtPointer(visible: android.graphics.Rect): Boolean {
        val location = IntArray(2).also(::getLocationInWindow)
        // Keep a stationary finger in window coordinates while LazyColumn moves
        // the chapter underneath it. Native and custom selection share geometry.
        return updateReaderSelectionHandlePosition(
            selectionPointerWindowX - location[0],
            selectionPointerWindowY - location[1],
            visible
        )
    }

    init {
        includeFontPadding = false
        gravity = android.view.Gravity.TOP
        // TextView's default factory converts the chapter to SpannableString,
        // whose span queries scan every word in the chapter. Keep an indexed
        // buffer for dense bionic spans, with an independent copy for selection
        // and live annotations (never mutate the cached chapter).
        setSpannableFactory(object : Spannable.Factory() {
            override fun newSpannable(source: CharSequence): Spannable = SpannableStringBuilder(source)
        })
        setTextIsSelectable(true)
        readerLongPressSelectionDragEnabled = true
        readerSelectionColor = 0x40007AFF
        highlightColor = android.graphics.Color.TRANSPARENT
        configureReaderSelectionHandles(0xFF448AFF.toInt())
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP)
        }
        setOnClickListener {
            clickDispatched = true
            // 听书进行中，单击/双击统一由 onTouchEvent 的手势判定处理。
            if (ttsJumpEnabled) return@setOnClickListener
            val spannable = text as? Spannable
            val start = spannable?.let(Selection::getSelectionStart) ?: -1
            val end = spannable?.let(Selection::getSelectionEnd) ?: -1
            if (start < 0 || end <= start) {
                performReaderTap(lastTapX, lastTapY)
            }
        }
        setOnLongClickListener {
            val image = readerImageAt(lastTapX, lastTapY)
            if (image != null && image.link == null && !image.hasAction && image.source.isNotBlank()) {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                clearReaderSelection()
                onImageLongPress?.invoke(image)
                true
            } else {
                false
            }
        }
        customSelectionActionModeCallback = hiddenSelectionToolbarCallback()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            customInsertionActionModeCallback = hiddenSelectionToolbarCallback()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (lineGuideMode) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                annotationTapHandled = false
                clickDispatched = false
                tapHadSelection = hasReaderSelection()
                lastTapX = event.x
                lastTapY = event.y
                tapDownX = event.x
                tapDownY = event.y
                tapDownTime = event.eventTime
                tapMoved = false
                manualScrollReported = false
                // Keep a short tap in this TextView until it either becomes a
                // selection gesture or moves far enough to belong to LazyColumn.
                // Physical devices otherwise allow the Compose parent to cancel
                // the AndroidView stream before its click callback is dispatched.
                readerTapCandidate = !ttsJumpEnabled
                if (readerTapCandidate) parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                lastTapX = event.x
                lastTapY = event.y
                if (!manualScrollReported && kotlin.math.abs(event.y - tapDownY) > tapSlopPx) {
                    manualScrollReported = true
                    // The first move still belongs to TextView, before LazyColumn emits Drag.Start.
                    onManualScrollStarted?.invoke()
                }
                if (kotlin.math.abs(event.x - tapDownX) > tapSlopPx ||
                    kotlin.math.abs(event.y - tapDownY) > tapSlopPx
                ) {
                    tapMoved = true
                    if (readerTapCandidate) {
                        readerTapCandidate = false
                        if (readerDraggingStartHandle == null) {
                            parent?.requestDisallowInterceptTouchEvent(false)
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                lastTapX = event.x
                lastTapY = event.y
            }
        }
        if (ttsJumpEnabled && event.actionMasked == MotionEvent.ACTION_UP) {
            val isShortTap = !tapMoved &&
                (event.eventTime - tapDownTime).coerceAtLeast(0L) <= tapDurationLimitMs
            if (isShortTap) {
                val hadSelection = hasReaderSelection()
                when (sentenceJumpGate.classify(event.eventTime, tapDownX, tapDownY)) {
                    SentenceJumpDoubleTapGate.TapDecision.DOUBLE -> {
                        cancelPendingTapAction()
                        handleSentenceDoubleTap(tapDownX, tapDownY)
                        // 中止子视图的原生触摸序列，避免系统把第二次点击当成选词双击。
                        abortNativeTouchStream(event)
                        return true
                    }
                    SentenceJumpDoubleTapGate.TapDecision.SINGLE ->
                        scheduleTapAction {
                            if (!hadSelection) performReaderTap(tapDownX, tapDownY)
                        }
                }
            }
        }
        if (event.actionMasked != MotionEvent.ACTION_CANCEL) {
            val location = IntArray(2).also(::getLocationInWindow)
            selectionPointerWindowX = location[0] + event.x
            selectionPointerWindowY = location[1] + event.y
        }
        if (event.actionMasked == MotionEvent.ACTION_UP && readerDraggingStartHandle != null) {
            val visible = android.graphics.Rect()
            if (selectionVisibleRect(visible)) updateSelectionAtPointer(visible)
        }
        val readerShortTap = event.actionMasked == MotionEvent.ACTION_UP &&
            readerTapCandidate && !tapHadSelection && !tapMoved &&
            (event.eventTime - tapDownTime).coerceAtLeast(0L) <= tapDurationLimitMs &&
            !hasReaderSelection()
        if (readerShortTap) {
            readerTapCandidate = false
            // Do not let selectable TextView process this terminal event. Some OEM
            // editors either lose the click to the Compose parent or focus/reveal
            // the tapped offset before dispatching performClick.
            abortNativeTouchStream(event)
            parent?.requestDisallowInterceptTouchEvent(false)
            performReaderTap(tapDownX, tapDownY)
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            readerTapCandidate = false
            if (readerDraggingStartHandle == null) parent?.requestDisallowInterceptTouchEvent(false)
        }
        val wasDraggingHandle = readerDraggingStartHandle != null
        val handled = super.onTouchEvent(event)
        if (!ttsJumpEnabled && event.actionMasked == MotionEvent.ACTION_UP &&
            !clickDispatched && !tapHadSelection && !tapMoved &&
            (event.eventTime - tapDownTime).coerceAtLeast(0L) <= tapDurationLimitMs &&
            !hasReaderSelection()
        ) {
            // Selectable TextView does not consistently invoke OnClickListener on
            // every OEM. Resolve a confirmed short tap here when the framework did
            // not dispatch the click itself.
            performReaderTap(tapDownX, tapDownY)
        }
        if ((event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_MOVE) &&
            readerDraggingStartHandle != null) {
            removeCallbacks(selectionDispatch)
            if (event.actionMasked == MotionEvent.ACTION_DOWN) onSelectionChanging?.invoke()
            val visible = android.graphics.Rect()
            if (selectionVisibleRect(visible)) {
                selectionEdgeDirection = selectionDirectionAtPointer(visible)
                removeCallbacks(selectionEdgeScroll)
                if (selectionEdgeDirection != 0) post(selectionEdgeScroll)
            }
        } else if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            selectionEdgeDirection = 0
            removeCallbacks(selectionEdgeScroll)
            if (annotationTapHandled) {
                removeCallbacks(selectionClearDispatch)
                annotationTapHandled = false
            } else if (!hasReaderSelection()) post(selectionClearDispatch)
            else if (wasDraggingHandle) post(selectionDispatch)
        }
        return handled
    }

    private fun hasReaderSelection(): Boolean {
        val spannable = text as? Spannable ?: return false
        val start = Selection.getSelectionStart(spannable)
        val end = Selection.getSelectionEnd(spannable)
        return start >= 0 && end >= 0 && end != start
    }

    private fun abortNativeTouchStream(event: MotionEvent) {
        val cancel = MotionEvent.obtain(event)
        cancel.action = MotionEvent.ACTION_CANCEL
        super.onTouchEvent(cancel)
        cancel.recycle()
    }

    /** Linked images retain navigation; ordinary images use the reader menu. */
    private fun performReaderTap(x: Float, y: Float) {
        readerNoteMarkerAt(x, y)?.text?.takeIf { it.isNotEmpty() }?.let { noteText ->
            onNoteMarkerTap?.invoke(noteText, x, y)
            return
        }
        // 右侧为图标预留的边距区不属于正文，不命中句末的高亮或链接。
        if (!readerImageBleed && x > width - paddingRight) {
            onReaderTap?.invoke()
            return
        }
        val annotation = annotationAt(x, y)
        if (annotation != null) {
            annotationTapHandled = true
            removeCallbacks(selectionClearDispatch)
            val location = IntArray(2)
            getLocationOnScreen(location)
            onReaderSelection?.invoke(
                ContinuousTextSelection(
                    start = annotation.startPosition,
                    end = annotation.endPosition,
                    selectedText = annotation.selectedText,
                    startX = location[0] + x - 1f,
                    endX = location[0] + x + 1f,
                    topY = location[1] + y - 1f,
                    bottomY = location[1] + y + 1f,
                    annotationOnly = true
                )
            )
            return
        }
        val image = readerImageAt(x, y)
        when {
            image?.link != null -> onLinkTap?.invoke(image.link, x, y)
            image?.hasAction == true -> Unit
            image != null -> onReaderTap?.invoke()
            else -> readerLinkAt(x, y)
                ?.let { onLinkTap?.invoke(it, x, y) }
                ?: onReaderTap?.invoke()
        }
    }

    private fun annotationAt(x: Float, y: Float): com.huangder.lumibooks.domain.model.Note? {
        val offset = characterOffsetAt(x, y) ?: return null
        return savedAnnotations.firstOrNull { note ->
            (note.isNoteEntry || note.type == "highlight" || note.type == "underline") &&
                offset >= note.startPosition && offset < note.endPosition
        }
    }

    private fun scheduleTapAction(action: () -> Unit) {
        cancelPendingTapAction()
        val runnable = Runnable {
            pendingTapAction = null
            action()
        }
        pendingTapAction = runnable
        postDelayed(runnable, sentenceJumpGate.timeout)
    }

    private fun cancelPendingTapAction() {
        pendingTapAction?.let { removeCallbacks(it) }
        pendingTapAction = null
    }

    private fun handleSentenceDoubleTap(x: Float, y: Float) {
        val offset = characterOffsetAt(x, y) ?: return
        clearReaderSelection()
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        onSentenceDoubleTap?.invoke(offset)
    }

    /** 返回该点对应的章节级字符偏移（与 TTS 淡高亮使用同一坐标空间）。 */
    private fun characterOffsetAt(x: Float, y: Float): Int? {
        val spannable = text as? Spannable ?: return null
        val textLayout = layout ?: return null
        if (spannable.isEmpty()) return null
        val localX = x - totalPaddingLeft + scrollX
        val localY = y - totalPaddingTop + scrollY
        if (localX < 0f || localY < 0f || localY >= textLayout.height) return null
        val line = textLayout.getLineForVertical(localY.toInt())
        return (readerOffsetForHorizontal(line, localX)
            ?: textLayout.getOffsetForHorizontal(line, localX))
            .coerceIn(0, spannable.length - 1)
    }

    private fun readerLinkAt(x: Float, y: Float): String? {
        val spannable = text as? Spannable ?: return null
        val textLayout = layout ?: return null
        if (spannable.isEmpty()) return null
        val localX = x - totalPaddingLeft + scrollX
        val localY = y - totalPaddingTop + scrollY
        if (localX < 0f || localY < 0f || localY >= textLayout.height) return null
        val line = textLayout.getLineForVertical(localY.toInt())
        val offset = (readerOffsetForHorizontal(line, localX)
            ?: textLayout.getOffsetForHorizontal(line, localX))
            .coerceIn(0, spannable.length - 1)
        return spannable.getSpans(offset, (offset + 1).coerceAtMost(spannable.length), URLSpan::class.java)
            .firstOrNull()?.url
    }

    private fun readerImageAt(x: Float, y: Float): ReaderImageHit? {
        val spannable = text as? Spannable ?: return null
        val textLayout = layout ?: return null
        val localY = y - totalPaddingTop + scrollY
        if (localY < 0f || localY >= textLayout.height) return null
        val line = textLayout.getLineForVertical(localY.toInt())
        val lineStart = textLayout.getLineStart(line)
        val lineEnd = textLayout.getLineEnd(line)
        val images = spannable.getSpans(lineStart, lineEnd, ImageSpan::class.java)
        val location = IntArray(2)
        getLocationOnScreen(location)
        spannable.floatHit(textLayout, x - totalPaddingLeft + scrollX, localY,
            (location[0] + totalPaddingLeft - scrollX).toFloat(),
            (location[1] + totalPaddingTop - scrollY).toFloat())?.let { return it }
        if (images.isEmpty()) return null
        for (image in images) {
            val spanStart = spannable.getSpanStart(image).coerceAtLeast(0)
            val spanEnd = spannable.getSpanEnd(image).coerceAtLeast(spanStart + 1)
            val drawable = image.drawable
            val bounds = continuousImageBounds(textLayout, image, readerJustificationMode) ?: continue
            val left = totalPaddingLeft + bounds.left - scrollX
            val width = bounds.width()
            val bottom = totalPaddingTop + bounds.bottom - scrollY
            val top = totalPaddingTop + bounds.top - scrollY
            if (x in left..(left + width) && y in top..bottom) {
                val url = spannable.getSpans(spanStart, spanEnd, URLSpan::class.java)
                    .firstOrNull()?.url
                val hasAction = spannable.getSpans(spanStart, spanEnd, ClickableSpan::class.java)
                    .isNotEmpty()
                return ReaderImageHit(
                    source = image.source.orEmpty(),
                    leftPx = location[0].toFloat() + left,
                    topPx = location[1].toFloat() + top,
                    rightPx = location[0].toFloat() + left + width,
                    bottomPx = location[1].toFloat() + bottom,
                    naturalWidth = drawable.intrinsicWidth.coerceAtLeast(drawable.bounds.width()),
                    naturalHeight = drawable.intrinsicHeight.coerceAtLeast(drawable.bounds.height()),
                    link = url,
                    hasAction = hasAction
                )
            }
        }
        return null
    }

    fun setReaderText(value: CharSequence) {
        if (sourceText === value) return
        val oldStart = Selection.getSelectionStart(text)
        val oldEnd = Selection.getSelectionEnd(text)
        val hadSelection = oldStart >= 0 && oldEnd >= 0 && oldEnd != oldStart
        val preserveSelection = hadSelection &&
            android.text.TextUtils.equals(text, value)
        sourceText = value
        annotationKey = null
        replacingText = true
        try {
            setText(value, TextView.BufferType.SPANNABLE)
            if (preserveSelection) Selection.setSelection(text as Spannable, oldStart, oldEnd)
        } finally {
            replacingText = false
        }
        if (preserveSelection) {
            removeCallbacks(selectionDispatch)
            post(selectionDispatch)
        } else if (hadSelection) {
            clearReaderSelection()
        }
    }

    fun updateReaderAnnotations(key: Any, update: (Spannable) -> Unit) {
        if (annotationKey == key) return
        (text as? Spannable)?.let(update)
        annotationKey = key
        invalidate()
    }

    fun clearReaderSelection() {
        selectionEdgeDirection = 0
        removeCallbacks(selectionEdgeScroll)
        removeCallbacks(selectionDispatch)
        removeCallbacks(selectionClearDispatch)
        replacingText = true
        (text as? Spannable)?.let(Selection::removeSelection)
        replacingText = false
        endReaderSelectionSession()
        clearFocus()
        onReaderSelectionCleared?.invoke()
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (replacingText) return
        removeCallbacks(selectionDispatch)
        removeCallbacks(selectionClearDispatch)
        if (selStart < 0 || selEnd < 0 || selEnd == selStart) {
            if (readerDraggingStartHandle != null) onSelectionChanging?.invoke()
            // The native controller temporarily removes Selection while it replaces its
            // buffer. Observe the completed change, not that intermediate empty range.
            post(selectionClearDispatch)
            return
        }
        onReaderSelectionRangeChanged?.invoke(selStart, selEnd)
        onSelectionChanging?.invoke()
        if (readerDraggingStartHandle == null) postDelayed(selectionDispatch, 240L)
    }

    // A selectable TextView asks its parent to reveal the cursor after focus/setText.
    // LazyColumn owns the viewport; replaying that request can pull it to offset zero.
    override fun bringPointIntoView(offset: Int): Boolean = revealReaderOffset(offset)

    // The entire chapter is measured inside LazyColumn. TextView/Editor must not
    // introduce another (sometimes negative) scroll offset when focus changes.
    override fun scrollTo(x: Int, y: Int) = super.scrollTo(0, 0)

    override fun bringPointIntoView(offset: Int, requestRectWithoutFocus: Boolean): Boolean =
        revealReaderOffset(offset)

    private fun revealReaderOffset(offset: Int): Boolean {
        if (!explicitReveal) return false
        val current = layout ?: return false
        val line = current.getLineForOffset(offset.coerceIn(0, text.length))
        return onExplicitReveal?.invoke(android.graphics.Rect(0, current.getLineTop(line),
            width, current.getLineBottom(line))) == true
    }

    override fun requestRectangleOnScreen(rectangle: android.graphics.Rect, immediate: Boolean): Boolean =
        explicitReveal && onExplicitReveal?.invoke(rectangle) == true

    override fun performAccessibilityAction(action: Int, arguments: android.os.Bundle?): Boolean {
        if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ||
            action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            return onAccessibilityScroll?.invoke(
                action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            ) == true
        }
        explicitReveal = true
        return try { super.performAccessibilityAction(action, arguments) } finally { explicitReveal = false }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(selectionDispatch)
        removeCallbacks(selectionClearDispatch)
        cancelPendingTapAction()
        clearReaderSelection()
        super.onDetachedFromWindow()
    }

    private fun dispatchReaderSelection() {
        if (readerDraggingStartHandle != null) return
        val spannable = text as? Spannable ?: return
        val rawStart = Selection.getSelectionStart(spannable)
        val rawEnd = Selection.getSelectionEnd(spannable)
        val start = minOf(rawStart, rawEnd)
        val end = maxOf(rawStart, rawEnd)
        if (start < 0 || end <= start || end > spannable.length) return
        val textLayout = layout ?: return
        val endOffset = (end - 1).coerceAtLeast(start)
        val startLine = textLayout.getLineForOffset(start)
        val endLine = textLayout.getLineForOffset(endOffset)
        val location = IntArray(2)
        getLocationOnScreen(location)
        val originX = location[0] + totalPaddingLeft
        val originY = location[1] + totalPaddingTop
        onReaderSelection?.invoke(
            ContinuousTextSelection(
                start = start,
                end = end,
                selectedText = spannable.subSequence(start, end).toString(),
                startX = originX + (readerHorizontalPosition(start)
                    ?: textLayout.getPrimaryHorizontal(start)),
                endX = originX + (readerHorizontalPosition(end, trailing = true)
                    ?: textLayout.getPrimaryHorizontal(end)),
                topY = (originY + textLayout.getLineTop(startLine)).toFloat(),
                bottomY = (originY + textLayout.getLineBottom(endLine)).toFloat()
            )
        )
    }

    private fun hiddenSelectionToolbarCallback() = object : android.view.ActionMode.Callback {
        override fun onCreateActionMode(
            mode: android.view.ActionMode?,
            menu: android.view.Menu?
        ): Boolean {
            menu?.clear()
            mode?.hide(Long.MAX_VALUE)
            post {
                menu?.clear()
                mode?.hide(Long.MAX_VALUE)
            }
            return true
        }

        override fun onPrepareActionMode(
            mode: android.view.ActionMode?,
            menu: android.view.Menu?
        ): Boolean {
            menu?.clear()
            mode?.hide(Long.MAX_VALUE)
            post {
                menu?.clear()
                mode?.hide(Long.MAX_VALUE)
            }
            return true
        }

        override fun onActionItemClicked(
            mode: android.view.ActionMode?,
            item: android.view.MenuItem?
        ): Boolean = false

        override fun onDestroyActionMode(mode: android.view.ActionMode?) = Unit
    }
}

/**
 * 这次渲染实际使用的主题。
 *
 * 原排版夜间只压暗整页，保留出版方配色；墨水屏始终使用日间。
 */
internal fun resolveReaderRenderingTheme(
    eInkMode: Boolean,
    publisherPaintSuiteActive: Boolean,
    nightDisplay: Boolean,
    readerTheme: String,
    hasImageBackground: Boolean
): String {
    if (eInkMode) return "day"
    if (publisherPaintSuiteActive) return if (nightDisplay) "publisher_night" else "day"
    if (!nightDisplay || hasImageBackground) return readerTheme
    return when (readerTheme) {
        "day" -> "night"
        "sepia" -> "sepia_dark"
        "green" -> "green_dark"
        else -> readerTheme
    }
}

@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
fun ReaderScreen(
    bookId: String,
    onNavigateBack: () -> Unit,
    onFirstContentDrawn: () -> Unit = {},
    onInteractive: () -> Unit = {},
    onReaderPaperColorChanged: (Int) -> Unit = {},
    readerActive: Boolean = true,
    readingPositionReloadToken: Long = 0L,
    consumeListeningResume: (() -> Boolean)? = null,
    viewModel: ReaderViewModel = hiltViewModel()
) {
    LaunchedEffect(readingPositionReloadToken) {
        if (readingPositionReloadToken != 0L) viewModel.reloadStoredReadingPosition(readingPositionReloadToken)
    }
    // Layout constraints update with rotation and split-screen resizing, even when a
    // locale-wrapped Context still reports the previous Configuration dimensions.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        ReaderScreenContent(
            viewport = DpSize(maxWidth, maxHeight),
            bookId = bookId,
            onNavigateBack = onNavigateBack,
            onFirstContentDrawn = onFirstContentDrawn,
            onInteractive = onInteractive,
            onReaderPaperColorChanged = onReaderPaperColorChanged,
            readerActive = readerActive,
            consumeListeningResume = consumeListeningResume,
            viewModel = viewModel
        )
    }
}

@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
private fun ReaderScreenContent(
    viewport: DpSize,
    bookId: String,
    onNavigateBack: () -> Unit,
    onFirstContentDrawn: () -> Unit,
    onInteractive: () -> Unit,
    onReaderPaperColorChanged: (Int) -> Unit,
    readerActive: Boolean,
    consumeListeningResume: (() -> Boolean)?,
    viewModel: ReaderViewModel
) {
    val backgroundPreparationEnabled = LocalReaderOpeningComplete.current
    val rawUiState by viewModel.uiState.collectAsState()
    val nativeBookPages by viewModel.pageLayoutEngine.bookPages.collectAsState()
    val ttsState by viewModel.ttsState.collectAsState()
    val readerTtsPosition by viewModel.readerTtsPosition.collectAsState(com.huangder.lumibooks.tts.ReaderTtsPosition())
    val floatingSubtitlesEnabled by viewModel.floatingSubtitlesEnabled.collectAsState(true)
    var ttsFooterTop by remember { mutableStateOf<Float?>(null) }
    var ttsCatalogBounds by remember { mutableStateOf<Rect?>(null) }
    var ttsRevealKey by remember(bookId) { mutableIntStateOf(0) }
    val ttsCurrentPage by viewModel.ttsCurrentPage.collectAsState()
    val ttsCurrentSentence by viewModel.ttsSentencePosition.collectAsState()
    val ttsHighlightStyle by viewModel.ttsReaderHighlightStyle.collectAsState(TtsHighlightStyle.TEXT)
    val listeningResumePrompt by viewModel.listeningResumePrompt.collectAsState()
    val listeningResumeJumpRequest by viewModel.listeningResumeJumpRequest.collectAsState()
    val ttsStartPrompt by viewModel.ttsStartPrompt.collectAsState()
    val ttsReaderFollowEnabled by viewModel.ttsReaderFollowEnabled.collectAsState()
    val ttsAutoFollowEnabled = ttsReaderFollowEnabled && ttsState.autoPageTurn
    val manualListeningBrowse by viewModel.manualListeningBrowse.collectAsState()
    val ttsManualResumeSentence by viewModel.ttsManualResumeSentence.collectAsState()
    val eInkMode = rawUiState.eInkModeEnabled
    val motionEnabled = LocalMotionEnabled.current
    val basePageTransition = rawUiState.pageTransition
    val appIsDark = LocalIsDarkTheme.current
    val nightDisplay = if (eInkMode) false else when (rawUiState.readerDisplayMode) {
        "day" -> false
        "night" -> true
        else -> appIsDark
    }
    val uiState = rawUiState.withActiveThemeSettingsForMode(nightDisplay)
    val activeThemeSettings = uiState.activeThemeSettingsForMode(nightDisplay)
    val editorThemeSettings = uiState.activeThemeSettingsForMode(uiState.themeEditingDark)
    val effectiveReaderTheme = if (eInkMode) "day" else activeThemeSettings.backgroundSelection
    val effectiveReaderBackgroundSelection = if (eInkMode) "day" else activeThemeSettings.backgroundSelection
    // 「原排版」套装：阅读器不参与配色，原书自己的底色/背景图/文字颜色照原样渲染。
    // 墨水屏模式保持既有行为（强制日间、不渲染原书背景），不受该套装影响。
    val publisherPaintSuiteActive = uiState.keepsPublisherPaint() && !eInkMode
    val publisherFallbackPaperColor = publisherFallbackPaperColor(nightDisplay)
    val effectivePreserveEpubBackground = when {
        publisherPaintSuiteActive -> true
        eInkMode -> false
        else -> uiState.preserveEpubBackground
    }
    val effectiveBionicReadingEnabled = if (eInkMode) false else uiState.bionicReadingEnabled
    val effectiveReaderTextColor = when {
        publisherPaintSuiteActive -> null
        eInkMode -> 0xFF111111.toInt()
        else -> activeThemeSettings.textColor
    }
    val selectedReaderBackgroundForTheme = uiState.customReaderBackgrounds.firstOrNull {
        it.selectionKey == effectiveReaderBackgroundSelection
    }
    val renderingTheme = resolveReaderRenderingTheme(
        eInkMode = eInkMode,
        publisherPaintSuiteActive = publisherPaintSuiteActive,
        nightDisplay = nightDisplay,
        readerTheme = effectiveReaderTheme,
        hasImageBackground = selectedReaderBackgroundForTheme?.type == ReaderBackgroundType.IMAGE
    )
    val storedNotes by viewModel.notes.collectAsState()
    val latestMarkerNotes = rememberUpdatedState(storedNotes)
    val replacementRules by viewModel.replacementRules.collectAsState()
    val replacementBookLayoutNotes by viewModel.replacementBookLayoutNotes.collectAsState()
    val hasReplacementRules = replacementRules.enabled && replacementRules.rules.any { it.enabled }
    val notes = remember(storedNotes) { storedNotes.filterNot { isEpubComicInk(it.type) } }
    val readerNotes by viewModel.readerNotes.collectAsState()
    val highlightRules by viewModel.highlightRules.collectAsState()
    val highlightSettings by viewModel.highlightSettings.collectAsState()
    val highlightScanState by viewModel.highlightScanState.collectAsState()
    val knownHighlightRuleIds = remember(highlightRules) {
        highlightRules.mapTo(mutableSetOf()) { it.id }
    }
    val activeHighlightPalette = ReaderHighlightPalette
    val renderedNotes = remember(notes, activeHighlightPalette) {
        notes.map { note -> note.copy(color = resolveReaderHighlightColor(note.color)) }
    }
    var currentRulePreviewNotes by remember(
        bookId,
        uiState.currentChapterIndex,
        uiState.contentRevision,
        highlightRules,
        activeHighlightPalette
    ) {
        mutableStateOf(emptyList<com.huangder.lumibooks.domain.model.Note>())
    }
    LaunchedEffect(bookId, uiState.book?.format, uiState.currentChapterIndex,
        uiState.contentRevision, highlightRules, activeHighlightPalette) {
        if (uiState.book?.format?.name == "MARKDOWN") {
            currentRulePreviewNotes = viewModel.highlightRulePreviewNotes(uiState.currentChapterIndex, highlightRules)
                .map { note -> note.copy(color = resolveReaderHighlightColor(note.color)) }
        }
    }
    val savedEpubNotes = remember(renderedNotes, knownHighlightRuleIds, hasReplacementRules, replacementBookLayoutNotes) {
        val currentNotes = if (hasReplacementRules) replacementBookLayoutNotes.map {
            it.copy(color = resolveReaderHighlightColor(it.color))
        } else renderedNotes
        currentNotes.filterNot { note ->
            note.isGeneratedByHighlightRule && note.sourceRuleId in knownHighlightRuleIds
        }
    }
    val storedBookmarks by viewModel.bookmarks.collectAsState()
    val bookmarks = remember(storedBookmarks, uiState.renderMode) {
        storedBookmarks.map { bookmark ->
            com.huangder.lumibooks.util.epub.EpubComicPosition.decode(bookmark.locatorJson)?.let { position ->
                bookmark.copy(chapterIndex = position.chapterIndex, position = 0f,
                    locatorJson = epubTextLocator(position, uiState.renderMode))
            } ?: bookmark
        }
    }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    LaunchedEffect(uiState.markdownSourceMessage) {
        uiState.markdownSourceMessage?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        viewModel.dismissMarkdownSourceMessage()
    }
    var pendingExportThemeId by remember { mutableStateOf<String?>(null) }
    var themeLayoutPreviewActive by remember(bookId) { mutableStateOf(false) }
    var advancedLayoutPreviewActive by remember(bookId) { mutableStateOf(false) }
    var originalTypographyChanged by remember(bookId) { mutableStateOf(false) }
    val exportThemeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val suiteId = pendingExportThemeId
        pendingExportThemeId = null
        if (uri != null && suiteId != null) {
            viewModel.exportReaderThemeBundle(uri, suiteId) { result ->
                Toast.makeText(
                    context,
                    if (result.isSuccess) R.string.theme_bundle_export_success else R.string.theme_bundle_export_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    val importThemeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.importReaderThemeBundle(it) { result ->
                val message = result.fold(
                    onSuccess = { report ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.theme_bundle_import_success, report.importedCount),
                            Toast.LENGTH_LONG
                        ).show()
                        if (report.missingBackgroundImages.isNotEmpty()) {
                            Toast.makeText(
                                context,
                                context.getString(
                                    R.string.theme_bundle_missing_background_fallback,
                                    report.missingBackgroundImages.joinToString("、")
                                ),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        null
                    },
                    onFailure = { error -> context.getString(R.string.theme_bundle_import_failed, error.message ?: "invalid file") }
                )
                message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
            }
        }
    }
    LaunchedEffect(nightDisplay, uiState.readerLayoutTarget(), uiState.activeThemeSuiteIdFor(uiState.readerLayoutTarget())) {
        viewModel.applyReaderThemeMode(nightDisplay)
    }
    val useWideLayout = viewport.width >= 600.dp
    val menuLayout = resolveReaderMenuLayout(
        viewport = viewport,
        preferredRailItemSize = rememberReaderSideRailItemSize(),
        statusBarInset = if (LocalReaderStatusBarVisible.current) 0.dp
            else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    )
    val sideRailItemSize = menuLayout.sideRailItemSize
    val useSideReaderMenu = sideRailItemSize != null
    val sideRailItemWidth = sideRailItemSize?.width
    val density = LocalDensity.current

    // ReadView 引用
    val readViewRef = remember { mutableStateOf<ReadView?>(null) }
    // Canvas 引擎注释气泡 + 根布局在窗口中的位置（用于把窗口坐标换算为气泡偏移）
    var footnoteBubble by remember { mutableStateOf<ReaderFootnoteBubble?>(null) }
    // 实际渲染的气泡：目标为 null 时先播放退出动画再移除
    var renderedFootnote by remember { mutableStateOf<ReaderFootnoteBubble?>(null) }
    val footnoteProgress = remember { Animatable(0f) }
    val readerRootWindowPosition = remember { mutableStateOf(Offset.Zero) }
    val readerRootSize = remember { mutableStateOf(IntSize.Zero) }
    val continuousScrollRequests = remember(bookId) {
        MutableStateFlow<ContinuousScrollRequest?>(null)
    }
    val continuousSelectionController = remember { ContinuousSelectionController() }
    val supportsEpubFeatures = uiState.book?.format?.supportsEpubFeatures == true
    val supportsBookLayout = uiState.book?.format?.supportsBookLayout == true
    val isMarkdownNative = uiState.book?.format?.name == "MARKDOWN"
    // MarkdownNativeReader owns one virtualized continuous surface.  Keeping Markdown in the
    // generic BOOK_LAYOUT state routes TOC/progress drags through EPUB pagination and makes large
    // documents wait for a page index that the native surface does not need.
    val isBookLayout = supportsBookLayout && !isMarkdownNative &&
        uiState.renderMode == EpubRenderMode.BOOK_LAYOUT
    val isVerticalWriting = uiState.readerWritingMode == ReaderWritingMode.VERTICAL_RL &&
        uiState.useNewEngine && !isBookLayout
    // 只判断“是否允许双页”（窗口宽度/设置/模式），实际由 ReadView 按横向或近正方形尺寸决定。
    val twoPageSpreadEligible = uiState.twoPageSpreadEnabled &&
        uiState.useNewEngine && !isBookLayout && !eInkMode &&
        uiState.readerWritingMode == ReaderWritingMode.HORIZONTAL &&
        basePageTransition !in setOf("continuous", "scroll")
    val isBookLayoutContinuousScroll = isBookLayout &&
        uiState.readerWritingMode.usesContinuousScroll(basePageTransition, eInkMode)
    val bookLayoutSpreadEligible = originalEpubSpreadEligible(
        enabled = uiState.twoPageSpreadEnabled,
        isEpub = uiState.book?.format?.name == "EPUB" && isBookLayout,
        widthDp = viewport.width.value.toInt(), heightDp = viewport.height.value.toInt(),
        eInk = eInkMode, transition = basePageTransition
    )
    var originalSpreadState by remember(bookId) { mutableStateOf<EpubSpreadState?>(null) }
    val usesTransactionalEpubNavigation = isBookLayout || isMarkdownNative
    val effectivePageTransition = if (isBookLayout &&
        basePageTransition == "continuous" &&
        !isBookLayoutContinuousScroll
    ) {
        "slide"
    } else if (isVerticalWriting) {
        uiState.readerWritingMode.effectivePageTransition(basePageTransition)
    } else {
        basePageTransition
    }
    // Markdown has one native continuous surface regardless of the persisted page-transition
    // preference.  Treat it as continuous everywhere in the surrounding UI state machine too,
    // otherwise TOC/progress gestures are routed to paged-reader code paths.
    val isContinuousScrollMode = isMarkdownNative ||
        (!isBookLayout && uiState.useNewEngine &&
            uiState.readerWritingMode.usesContinuousScroll(basePageTransition, eInkMode))
    // ── 外文模式：行间释义（Premium）。行距只随开关变化；查新词只重绘，不重新分页。 ──
    val vocabularyViewModel: com.huangder.lumibooks.vocabulary.VocabularyReaderViewModel = hiltViewModel()
    val glossIndex by vocabularyViewModel.glossIndex.collectAsState()
    val vocabularyUnlocked by vocabularyViewModel.unlocked.collectAsState()
    val foreignModeGate = com.huangder.lumibooks.edition.rememberForeignLanguageModeGate()
    val foreignModeSupported = com.huangder.lumibooks.edition.editionHasForeignLanguageMode &&
        uiState.useNewEngine && !isMarkdownNative && !isVerticalWriting && !uiState.epubComicReader &&
        uiState.readerWritingMode == ReaderWritingMode.HORIZONTAL
    val effectiveForeignMode = uiState.foreignLanguageMode && foreignModeSupported && vocabularyUnlocked
    val targetGlossSpacing = if (effectiveForeignMode) 1f else 0f
    val glossSpacing = remember(bookId) { mutableFloatStateOf(targetGlossSpacing) }
    val animateGlossSpacing = !eInkMode && motionEnabled
    val glossSpacingAnimating by remember(glossSpacing, targetGlossSpacing, animateGlossSpacing) {
        derivedStateOf { animateGlossSpacing && glossSpacing.floatValue != targetGlossSpacing }
    }
    val epubLayoutPreviewActive = themeLayoutPreviewActive || advancedLayoutPreviewActive || glossSpacingAnimating
    fun toggleForeignLanguageMode() {
        val enable = !viewModel.uiState.value.foreignLanguageMode
        if (enable && !foreignModeSupported) {
            Toast.makeText(context, R.string.foreign_mode_unsupported, Toast.LENGTH_SHORT).show()
            return
        }
        val apply = {
            viewModel.saveForeignLanguageMode(enable)
            Toast.makeText(context, if (enable) R.string.foreign_mode_on else R.string.foreign_mode_off,
                Toast.LENGTH_SHORT).show()
        }
        if (enable) foreignModeGate(apply) else apply()
    }
    // ── 读完页：翻过最后一页后出现；连续滚动模式则作为列表最后一项 ──
    var finishPageVisible by remember(bookId) { mutableStateOf(false) }
    var finishPageCovering by remember(bookId) { mutableStateOf(false) }
    var finishPageDismissRequest by remember(bookId) { mutableIntStateOf(0) }
    val openFinishPage: () -> Unit = {
        if (!finishPageVisible && !uiState.isLoading && uiState.chapterCount > 0) {
            viewModel.hideMenu()
            finishPageVisible = true
        }
    }
    val latestOpenFinishPage = rememberUpdatedState(openFinishPage)
    val finishPull = remember(bookId) { BookFinishPullState() }
    val onFinishPull: (Float) -> Unit = { distance ->
        finishPull.update(distance)
        if (!finishPageVisible) latestOpenFinishPage.value()
    }
    val onFinishPullEnd: (Boolean) -> Unit = { cancelled -> finishPull.release(cancelled) }
    var rendererBookPages by remember(bookId, isMarkdownNative, isBookLayout, uiState.chapterCount) {
        mutableStateOf(ReaderBookPages(chapterCounts = List(if (isMarkdownNative) 1 else uiState.chapterCount) { null }))
    }
    var originalPaginationSignature by remember(bookId, isBookLayout) { mutableStateOf<String?>(null) }
    // Used only to decide whether a remembered local page is still a valid UI anchor.
    // Persistent indexes use each renderer's actual measured pagination signature.
    val rendererPageKey: Any = if (isBookLayout) originalPaginationSignature.orEmpty() else
        listOf(bookId, uiState.paginationContentKey(), uiState.fontType, uiState.customFontPath,
            uiState.bodyFontWeight, uiState.lineHeight, uiState.letterSpacing,
            uiState.marginLeftDp, uiState.marginRightDp, uiState.marginTopDp, uiState.marginBottomDp,
            LocalConfiguration.current.screenWidthDp, LocalConfiguration.current.screenHeightDp,
            density.density, (LocalAppBaseDensity.current ?: density).fontScale)
    val setOriginalPaginationSignature: (String) -> Unit = { signature ->
        if (originalPaginationSignature != signature) {
            originalPaginationSignature = signature
            rendererBookPages = ReaderBookPages(chapterCounts = List(uiState.chapterCount) { null })
        }
    }
    LaunchedEffect(originalPaginationSignature, isBookLayout) {
        val signature = originalPaginationSignature ?: return@LaunchedEffect
        val book = uiState.book ?: return@LaunchedEffect
        if (!isBookLayout) return@LaunchedEffect
        val cache = ReaderPageIndexCache.open(context, book, signature, uiState.chapterCount)
        if (originalPaginationSignature != signature) { cache.close(); return@LaunchedEffect }
        rendererBookPages = mergeReaderBookPages(cache.restored, rendererBookPages)
        try {
            snapshotFlow { rendererBookPages }.collect { pages -> cache.submit(pages) }
        } finally {
            if (originalPaginationSignature == signature) cache.submit(rendererBookPages)
            cache.close()
        }
    }
    val lineGuideAvailable = (uiState.book?.format?.supportsTextReading == true) &&
        uiState.useNewEngine && !isBookLayout && !isVerticalWriting
    val effectiveLineGuide = lineGuideAvailable && uiState.lineGuideEnabled
    val autoReadingAvailable = !eInkMode && (uiState.useNewEngine || isBookLayout) &&
        (uiState.book?.format?.supportsTextReading == true)
    val autoReadingActive = uiState.autoReadingActive
    var autoReadingPaused by remember(bookId) { mutableStateOf(false) }
    var autoReadingAtChapterEnd by remember(bookId) { mutableStateOf(false) }
    val stopEpubAutoScroll = remember(bookId) { mutableStateOf<(suspend () -> EpubReadingPosition?)?>(null) }
    fun setAutoReading(active: Boolean) {
        val stop = stopEpubAutoScroll.value.takeIf { !active && isBookLayoutContinuousScroll }
        if (stop != null) {
            scope.launch { viewModel.stopEpubAutoReading(stop()) }
        } else {
            val anchor = if (active && !isBookLayout && !isContinuousScrollMode) {
                readViewRef.value?.getCurrentPageTextAnchor()
            } else null
            viewModel.setAutoReadingActive(active, anchor)
        }
    }
    LaunchedEffect(uiState.currentChapterIndex) {
        autoReadingAtChapterEnd = false
    }
    LaunchedEffect(autoReadingActive) {
        if (!autoReadingActive) {
            autoReadingPaused = false
            autoReadingAtChapterEnd = false
        }
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.setAutoReadingActive(false) }
    }
    fun onAutoReadingEnd() {
        autoReadingPaused = true
        autoReadingAtChapterEnd = isBookLayout &&
            uiState.currentChapterIndex < uiState.chapterCount - 1
    }
    LaunchedEffect(autoReadingAvailable) {
        if (!autoReadingAvailable) viewModel.setAutoReadingActive(false)
    }

    val currentBookmarkCharacterOffset = when {
        isBookLayout -> null
        isContinuousScrollMode -> 0
        else -> readViewRef.value?.getCurrentPageStartCharacterOffset()
    }
    val currentBookmarkPageKey = ReaderBookmarkPageKey(
        chapterIndex = uiState.currentChapterIndex,
        pageIndex = uiState.currentPageIndex,
        characterOffset = currentBookmarkCharacterOffset
    )
    val repositoryCurrentPageBookmarked = bookmarks.any { bookmark ->
        bookmark.chapterIndex == currentBookmarkPageKey.chapterIndex &&
            ((currentBookmarkPageKey.characterOffset != null &&
                bookmark.characterOffset == currentBookmarkPageKey.characterOffset) ||
                (bookmark.characterOffset == null &&
                    bookmark.position.toInt() == currentBookmarkPageKey.pageIndex))
    }
    var optimisticBookmark by remember(bookId) {
        mutableStateOf<Pair<ReaderBookmarkPageKey, Boolean>?>(null)
    }
    val isCurrentPageBookmarked = optimisticBookmark
        ?.takeIf { it.first == currentBookmarkPageKey }
        ?.second
        ?: repositoryCurrentPageBookmarked
    var pendingBookmarkRemarkId by remember(bookId) { mutableStateOf<String?>(null) }
    var bookmarkRemarkText by remember(bookId) { mutableStateOf("") }
    var bookmarkRemarkTags by remember(bookId) { mutableStateOf<List<String>>(emptyList()) }
    val annotationTagState = rememberReaderAnnotationTagState(bookId)
    val availableAnnotationTags by viewModel.annotationTags.collectAsState(initial = emptyList())

    LaunchedEffect(
        currentBookmarkPageKey,
        repositoryCurrentPageBookmarked,
        optimisticBookmark
    ) {
        val optimistic = optimisticBookmark ?: return@LaunchedEffect
        if (optimistic.first != currentBookmarkPageKey ||
            optimistic.second == repositoryCurrentPageBookmarked
        ) {
            optimisticBookmark = null
        }
    }

    val toggleBookmarkForCurrentPage: (showToast: Boolean) -> Unit = { showToast ->
        toggleReaderBookmark(
            uiState, bookmarks, readViewRef.value, isBookLayout, isContinuousScrollMode,
            viewModel, context, showToast
        ) { addedId ->
            if (addedId != null) annotationTagState.quickTarget = addedId to true
            if (uiState.bookmarkRemarkPromptEnabled) {
                pendingBookmarkRemarkId = addedId
                bookmarkRemarkText = ""
                bookmarkRemarkTags = emptyList()
            }
        }
    }
    var bookmarkPullActive by remember(bookId) { mutableStateOf(false) }
    var bookmarkPullStartedBookmarked by remember(bookId) { mutableStateOf(false) }
    var bookmarkPullDistancePx by remember(bookId) { mutableFloatStateOf(0f) }
    var bookmarkPullSettleMode by remember(bookId) {
        mutableStateOf<BookmarkPullSettleMode?>(null)
    }
    var bookmarkSettleAnimation by remember(bookId) {
        mutableStateOf<Animatable<Float, AnimationVector1D>?>(null)
    }
    var bookmarkExitAlphaAnimation by remember(bookId) {
        mutableStateOf<Animatable<Float, AnimationVector1D>?>(null)
    }
    var bookmarkExitOffsetAnimation by remember(bookId) {
        mutableStateOf<Animatable<Float, AnimationVector1D>?>(null)
    }
    var bookmarkSettleJob by remember(bookId) { mutableStateOf<Job?>(null) }
    var renderedContinuousScrollMode by remember(bookId) {
        mutableStateOf(isContinuousScrollMode)
    }
    val readerModeTransitionProgress = remember(bookId) { Animatable(1f) }
    var lastPagedChapter by remember(bookId) { mutableIntStateOf(uiState.currentChapterIndex) }
    var lastPagedPage by remember(bookId) { mutableIntStateOf(uiState.currentPageIndex) }
    var lastPagedTransition by remember(bookId) {
        mutableStateOf(effectivePageTransition.takeUnless { it == "continuous" } ?: "slide")
    }
    SideEffect {
        if (uiState.useNewEngine && !isBookLayout && !isContinuousScrollMode) {
            lastPagedChapter = uiState.currentChapterIndex
            lastPagedPage = uiState.currentPageIndex
            if (effectivePageTransition != "continuous") {
                lastPagedTransition = effectivePageTransition
            }
        }
    }
    LaunchedEffect(isContinuousScrollMode, eInkMode, uiState.useNewEngine, isBookLayout) {
        if (renderedContinuousScrollMode == isContinuousScrollMode) {
            readerModeTransitionProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (eInkMode || !uiState.useNewEngine || isBookLayout) {
            renderedContinuousScrollMode = isContinuousScrollMode
            readerModeTransitionProgress.snapTo(1f)
            return@LaunchedEffect
        }

        // Fade and shrink the outgoing reader completely before swapping engines. Keeping only one
        // Android-backed reader composed at a time avoids stale callbacks and texture overlap.
        readerModeTransitionProgress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
        )
        renderedContinuousScrollMode = isContinuousScrollMode
        // Give the incoming reader one frame to attach and measure while it is still transparent.
        withFrameNanos { }
        readerModeTransitionProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
        )
    }
    var epubPageTextProvider by remember(bookId) {
        mutableStateOf<(suspend (Int, Int) -> EpubPageText?)?>(null)
    }
    var epubPageTurnHandler by remember(bookId) { mutableStateOf<((Int) -> Boolean)?>(null) }
    var epubPageRequest by remember(bookId) { mutableStateOf<EpubPageRequest?>(null) }
    var epubPageRequestToken by remember(bookId) { mutableIntStateOf(0) }
    var epubSearchRequest by remember(bookId) { mutableStateOf<EpubSearchRequest?>(null) }
    var epubSearchRequestToken by remember(bookId) { mutableIntStateOf(0) }
    var epubLocatorRequest by remember(bookId) { mutableStateOf<EpubLocatorRequest?>(null) }
    var pendingEpubTtsAnchor by remember(bookId) { mutableStateOf<TtsPageTurnRequest?>(null) }
    var capturedListeningJump by remember(bookId) { mutableStateOf<com.huangder.lumibooks.tts.TtsListeningPosition?>(null) }
    var epubLocatorRequestToken by remember(bookId) { mutableIntStateOf(0) }
    var epubNavigationRequest by remember(bookId) {
        mutableStateOf<EpubNavigationRequest?>(null)
    }
    var linkReturnLocation by remember(bookId) { mutableStateOf<ReaderLinkLocation?>(null) }
    var linkReturnToken by remember(bookId) { mutableStateOf(0) }
    // Keep the rapidly changing viewport as state holders. Read them in effects/events
    // or derived UI state, rather than subscribing this entire screen to every line/pixel.
    val continuousReturnAnchor = remember(bookId) { mutableStateOf<ContinuousViewportAnchor?>(null) }
    val continuousVisibleCharacters = remember(bookId) { mutableStateOf<List<ReaderVisibleCharacters>>(emptyList()) }
    val continuousViewportReady by remember(bookId) {
        derivedStateOf { continuousVisibleCharacters.value.isNotEmpty() }
    }
    var epubManualNavigationPending by remember(bookId) { mutableStateOf(false) }
    var epubBrowseFromPage by remember(bookId) { mutableStateOf<Pair<Int, Int>?>(null) }
    var epubScrollBrowseChapter by remember(bookId) { mutableStateOf<Int?>(null) }
    var epubScrollBrowseAnchor by remember(bookId) { mutableStateOf<Pair<Int, Int>?>(null) }
    var epubTtsVisibility by remember(bookId) { mutableStateOf<Pair<TtsSentencePosition, Boolean>?>(null) }
    fun captureReaderLocation(
        chapter: Int = uiState.currentChapterIndex,
        page: Int = uiState.currentPageIndex,
        locator: String? = uiState.epubLocatorJson,
        chapterFraction: Float? = null
    ): ReaderLinkLocation {
        val renderer = isBookLayout || isMarkdownNative
        val character = if (renderer) readerLocatorCharacter(locator) else if (isContinuousScrollMode)
            continuousReturnAnchor.value?.takeIf { it.chapter == chapter }?.character
        else viewModel.pageLayoutEngine.getPageLayout(chapter, page)?.startCharOffset
        return ReaderLinkLocation(chapter, page,
            chapterFraction = if (isContinuousScrollMode || isBookLayoutContinuousScroll)
                chapterFraction ?: readerScrollChapterFraction(page, uiState.totalPages, locator.takeIf { renderer }) else null,
            characterOffset = character, locatorJson = locator.takeIf { renderer },
            paginationKey = if (renderer) rendererPageKey else nativeBookPages.generation)
    }
    fun beginManualReaderNavigation() {
        epubBrowseFromPage = null
        epubScrollBrowseChapter = null
        epubScrollBrowseAnchor = null
        if (isBookLayout && !isBookLayoutContinuousScroll && !isMarkdownNative) {
            epubManualNavigationPending = true
        }
        if (viewModel.listeningResumePrompt.value != null && linkReturnLocation == null) {
            linkReturnLocation = captureReaderLocation()
            linkReturnToken++
        }
        viewModel.onListeningReaderManualNavigation()
    }
    fun beginManualReaderBrowsing() {
        if (isBookLayout && !isBookLayoutContinuousScroll && !isMarkdownNative) {
            epubManualNavigationPending = true
            epubBrowseFromPage = originalSpreadState?.first?.target?.let { it.chapterIndex to it.pageIndex }
                ?: (uiState.currentChapterIndex to uiState.currentPageIndex)
            // A page gesture can still be cancelled. Detach on commit.
            if (viewModel.isListeningToThisBook()) {
                viewModel.onReadingInteraction()
                return
            }
        }
        if (isBookLayoutContinuousScroll) {
            epubTtsVisibility = null
            epubScrollBrowseChapter = uiState.currentChapterIndex
            epubScrollBrowseAnchor = null
        }
        if (isBookLayoutContinuousScroll || isContinuousScrollMode) {
            viewModel.onListeningReaderBrowseStarted()
        } else {
            viewModel.onListeningReaderPageTurn()
        }
    }
    var epubNavigationStage by remember(bookId) {
        mutableStateOf(EpubNavigationStage.STARTING)
    }
    var failedEpubNavigation by remember(bookId) {
        mutableStateOf<Pair<EpubNavigationRequest, EpubNavigationFailureReason>?>(null)
    }
    var epubNavigationOperationId by remember(bookId) { mutableLongStateOf(0L) }
    var epubRenderFailure by remember(bookId) { mutableStateOf<EpubRenderFailure?>(null) }
    var epubRetryToken by remember(bookId) { mutableIntStateOf(0) }
    var epubNavigationRetryCount by remember(bookId) { mutableIntStateOf(0) }
    var visibleEpubNavigationId by remember(bookId) { mutableStateOf<Long?>(null) }
    LaunchedEffect(epubNavigationRequest?.operationId) {
        visibleEpubNavigationId = null
        val operationId = epubNavigationRequest?.operationId ?: return@LaunchedEffect
        kotlinx.coroutines.delay(250L)
        visibleEpubNavigationId = operationId
    }
    var epubPendingFragment by remember(bookId) { mutableStateOf<String?>(null) }
    var pendingExternalLink by remember(bookId) { mutableStateOf<String?>(null) }
    var epubSelectionClearToken by remember(bookId) { mutableIntStateOf(0) }
    var readerImagePreview by remember(bookId) { mutableStateOf<EpubImagePreviewRequest?>(null) }
    val readerImagePreviewProgress = remember(bookId) { Animatable(0f) }
    var readerImagePreviewJob by remember(bookId) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val submitEpubNavigation: (
        EpubNavigationOrigin,
        Int,
        EpubNavigationDestination,
        Boolean
    ) -> Unit = submit@{ origin, targetChapter, destination, showLoadingPage ->
        // Repeated edge input must not stop/restart the same offscreen chapter load.
        if (epubNavigationRequest?.coalescesPageTurn(
                origin, uiState.currentChapterIndex, targetChapter, destination
            ) == true
        ) return@submit
        epubNavigationOperationId += 1L
        if (origin != EpubNavigationOrigin.SEARCH) {
            epubSearchRequest = null
        }
        epubPendingFragment = null
        epubLocatorRequest = null
        epubPageRequest = null
        failedEpubNavigation = null
        epubRenderFailure = null
        epubNavigationRetryCount = 0
        epubNavigationStage = EpubNavigationStage.STARTING
        epubNavigationRequest = EpubNavigationRequest(
            operationId = epubNavigationOperationId,
            origin = origin,
            sourceChapterIndex = uiState.currentChapterIndex,
            sourcePageIndex = uiState.currentPageIndex,
            targetChapterIndex = targetChapter,
            destination = destination,
            showLoadingPage = showLoadingPage &&
                !(isBookLayoutContinuousScroll && origin == EpubNavigationOrigin.CHAPTER_CONTROL)
        )
    }
    val navigateEpub: (
        EpubNavigationOrigin,
        Int,
        EpubNavigationDestination,
        Boolean
    ) -> Unit = { origin, targetChapter, destination, showLoadingPage ->
        if (origin == EpubNavigationOrigin.PAGE_TURN) {
            beginManualReaderBrowsing()
        } else if (origin != EpubNavigationOrigin.TTS && origin != EpubNavigationOrigin.LISTENING_RESUME &&
            origin != EpubNavigationOrigin.RETURN_TO_SOURCE) {
            beginManualReaderNavigation()
        }
        if (origin != EpubNavigationOrigin.TTS) pendingEpubTtsAnchor = null
        if (usesTransactionalEpubNavigation) {
            submitEpubNavigation(origin, targetChapter, destination, showLoadingPage)
        } else {
            if (origin != EpubNavigationOrigin.SEARCH) {
                epubSearchRequest = null
            }
            when (destination) {
                EpubNavigationDestination.ChapterStart -> {
                    epubPendingFragment = null
                    epubLocatorRequest = null
                    epubPageRequestToken++
                    epubPageRequest = EpubPageRequest(
                        epubPageRequestToken,
                        targetChapter,
                        0
                    )
                }
                is EpubNavigationDestination.Fragment -> {
                    epubPendingFragment = destination.value
                    epubLocatorRequest = null
                    epubPageRequest = null
                }
                is EpubNavigationDestination.Locator -> {
                    epubPendingFragment = null
                    epubPageRequest = null
                    epubLocatorRequestToken++
                    epubLocatorRequest = EpubLocatorRequest(
                        epubLocatorRequestToken,
                        targetChapter,
                        destination.json
                    )
                }
                is EpubNavigationDestination.Page -> {
                    epubPendingFragment = null
                    epubLocatorRequest = null
                    epubPageRequestToken++
                    epubPageRequest = EpubPageRequest(
                        epubPageRequestToken,
                        targetChapter,
                        destination.index,
                        destination.chapterFraction
                    )
                }
            }
            if (targetChapter != uiState.currentChapterIndex) {
                viewModel.setChapter(targetChapter)
            }
        }
    }
    val latestNavigateEpub = rememberUpdatedState(navigateEpub)
    val showReaderImagePreview: (EpubImagePreviewRequest) -> Unit = { request ->
        viewModel.hideMenu()
        readerImagePreviewJob?.cancel()
        readerImagePreview = request
        readerImagePreviewJob = scope.launch {
            readerImagePreviewProgress.snapTo(0f)
            if (eInkMode) {
                readerImagePreviewProgress.snapTo(1f)
            } else {
                readerImagePreviewProgress.animateTo(
                    1f,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                )
            }
        }
    }
    val dismissReaderImagePreview: () -> Unit = {
        readerImagePreviewJob?.cancel()
        readerImagePreviewJob = scope.launch {
            if (eInkMode) {
                readerImagePreviewProgress.snapTo(0f)
            } else {
                readerImagePreviewProgress.animateTo(
                    0f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                )
            }
            readerImagePreview = null
        }
    }
    val clearActiveTextSelection = {
        when {
            // Markdown owns selection ranges inside its native RecyclerView surface.  It shares
            // the clear token with the paged reader so dismissing the Compose menu also clears
            // TextView spans, handles and the native global range.
            isMarkdownNative || isBookLayout -> epubSelectionClearToken++
            isContinuousScrollMode -> continuousSelectionController.clear()
            else -> readViewRef.value?.clearActiveTextSelection()
        }
    }
    fun jumpToContinuousChapter(chapterIndex: Int, chapterFraction: Float = 0f, characterOffset: Int? = null) {
        beginManualReaderNavigation()
        val target = chapterIndex.coerceIn(0, (uiState.chapterCount - 1).coerceAtLeast(0))
        viewModel.setChapter(target)
        continuousScrollRequests.tryEmit(
            ContinuousScrollRequest(target, chapterFraction.coerceIn(0f, 0.9999f), characterOffset = characterOffset)
        )
    }

    LaunchedEffect(isContinuousScrollMode) {
        if (isContinuousScrollMode) {
            // AndroidView is detached in this mode. Do not route later jumps to its stale instance.
            readViewRef.value = null
        }
    }

    val startTtsFromCurrentPage: (Boolean) -> Unit = { restoreSavedPosition ->
        if (isBookLayout) {
            val webProvider = epubPageTextProvider
            if (webProvider == null) {
                Toast.makeText(context, R.string.tts_page_not_ready, Toast.LENGTH_SHORT).show()
            } else {
                val characterOffset = if (isBookLayoutContinuousScroll && !restoreSavedPosition) {
                    epubScrollBrowseAnchor?.takeIf { it.first == uiState.currentChapterIndex }?.second
                        ?: readerLocatorCharacter(uiState.epubLocatorJson)
                } else null
                viewModel.startBookLayoutTts(webProvider, restoreSavedPosition, characterOffset)
            }
        } else {
            viewModel.startTts(restoreSavedPosition)
        }
    }
    val startTtsWithPermission = rememberTtsStartWithNotificationPermission(bookId, startTtsFromCurrentPage)
    val listeningResumeReady = readerActive && !uiState.isLoading && uiState.useNewEngine &&
        (!isBookLayout || epubPageTextProvider != null)
    LaunchedEffect(consumeListeningResume != null, listeningResumeReady) {
        if (listeningResumeReady && consumeListeningResume?.invoke() == true) startTtsWithPermission(true)
    }
    val requestTtsStart: () -> Unit = {
        ttsRevealKey++
        viewModel.hideMenu()
        viewModel.requestTtsStart(startTtsWithPermission)
    }

    val latestTtsUiState = rememberUpdatedState(uiState)
    val latestTtsBookLayout = rememberUpdatedState(isBookLayout)
    val latestTtsBookLayoutScroll = rememberUpdatedState(isBookLayoutContinuousScroll)
    val latestTtsMarkdownNative = rememberUpdatedState(isMarkdownNative)
    val latestTtsContinuousScroll = rememberUpdatedState(isContinuousScrollMode)
    val latestTtsEInkMode = rememberUpdatedState(eInkMode)
    var lastHandledTtsPageRequestId by remember(bookId) { mutableLongStateOf(0L) }
    var lastHandledTtsSessionId by remember(bookId) { mutableLongStateOf(0L) }
    LaunchedEffect(bookId) {
        viewModel.ttsPageTurnRequests.collect { request ->
            val currentUiState = latestTtsUiState.value
            if (!viewModel.ttsReaderFollowEnabled.value) return@collect
            if (request.bookId != bookId ||
                !viewModel.isTtsPageTurnRequestActive(request)
            ) return@collect
            if (request.sessionId < lastHandledTtsSessionId ||
                (request.sessionId == lastHandledTtsSessionId &&
                    request.requestId <= lastHandledTtsPageRequestId)
            ) return@collect
            lastHandledTtsSessionId = request.sessionId
            lastHandledTtsPageRequestId = request.requestId
            val characterOffset = request.characterOffset
            if (latestTtsMarkdownNative.value && characterOffset != null) {
                pendingEpubTtsAnchor = request
                latestNavigateEpub.value(EpubNavigationOrigin.TTS, request.location.chapterIndex,
                    EpubNavigationDestination.Locator(markdownListeningLocator(characterOffset)), false)
                return@collect
            }
            if (latestTtsBookLayout.value) {
                val chapter = request.location.chapterIndex
                if (chapter == currentUiState.currentChapterIndex &&
                    (latestTtsBookLayoutScroll.value ||
                        (characterOffset == null && request.location.pageIndex == currentUiState.currentPageIndex))
                ) {
                    viewModel.acknowledgeTtsPageTurnRequest(request)
                    return@collect
                }
                val locator = characterOffset?.let { offset ->
                    withContext(Dispatchers.IO) {
                        createEpubListeningLocator(viewModel.getRenderSession(), chapter, offset)
                    }
                }
                if (!viewModel.ttsReaderFollowEnabled.value ||
                    !viewModel.isTtsPageTurnRequestActive(request)) return@collect
                epubSearchRequest = null
                epubLocatorRequest = null
                epubPageRequest = null
                pendingEpubTtsAnchor = request.takeIf { locator != null }
                latestNavigateEpub.value(
                    EpubNavigationOrigin.TTS,
                    chapter,
                    locator?.let { EpubNavigationDestination.Locator(it) }
                        ?: EpubNavigationDestination.Page(request.location.pageIndex),
                    false
                )
                return@collect
            }
            if (latestTtsContinuousScroll.value) {
                // The sentence position, not the TTS page estimate, owns scroll placement.
                viewModel.acknowledgeTtsPageTurnRequest(request)
                return@collect
            }
            var readView = readViewRef.value
            while (readView == null && viewModel.ttsReaderFollowEnabled.value &&
                viewModel.isTtsPageTurnRequestActive(request)) {
                kotlinx.coroutines.delay(16L)
                readView = readViewRef.value
            }
            val activeReadView = readView ?: return@collect
            if (!viewModel.ttsReaderFollowEnabled.value ||
                !viewModel.isTtsPageTurnRequestActive(request)) return@collect
            if (characterOffset != null) {
                activeReadView.jumpToCharacter(request.location.chapterIndex, characterOffset, TtsPageChangeOrigin.TTS_FOLLOW)
                viewModel.acknowledgeTtsPageTurnRequest(request)
                return@collect
            }
            val current = activeReadView.getCurrentLocation()
            val target = request.location.chapterIndex to request.location.pageIndex
            if (current == target) {
                viewModel.acknowledgeTtsPageTurnRequest(request)
                return@collect
            }

            if (latestTtsEInkMode.value) {
                activeReadView.jumpToChapter(
                    target.first,
                    target.second,
                    TtsPageChangeOrigin.TTS_FOLLOW
                )
            } else {
                val movedWithAnimation = when (target) {
                    activeReadView.getNextPageLocation() ->
                        activeReadView.turnToNextPage(TtsPageChangeOrigin.TTS_FOLLOW)
                    activeReadView.getPrevPageLocation() ->
                        activeReadView.turnToPreviousPage(TtsPageChangeOrigin.TTS_FOLLOW)
                    else -> false
                }
                if (!movedWithAnimation) {
                    activeReadView.jumpToChapter(
                        target.first,
                        target.second,
                        TtsPageChangeOrigin.TTS_FOLLOW
                    )
                }
            }
        }
    }

    // MainActivity 引用（用于注册 ActionMode 拦截回调）
    val activity = context as? MainActivity

    // TOC 跳转标记（区分用户点击 TOC 和正常翻页带来的章节变化）

    val requestWriteSettingsPermission = rememberReaderWindowLifecycle(uiState, viewModel, readViewRef)

    var firstContentReported by remember(bookId) { mutableStateOf(false) }
    LaunchedEffect(targetGlossSpacing, firstContentReported, eInkMode, motionEnabled) {
        if (!firstContentReported || eInkMode || !motionEnabled) {
            glossSpacing.floatValue = targetGlossSpacing
        } else if (glossSpacing.floatValue != targetGlossSpacing) {
            var lastLayoutAt = 0L
            animate(glossSpacing.floatValue, targetGlossSpacing,
                animationSpec = tween(420, easing = FastOutSlowInEasing)) { fraction, _ ->
                val now = android.os.SystemClock.uptimeMillis()
                // Leave enough time for the preview layout to reach the display.
                if (now - lastLayoutAt >= 28 || fraction == targetGlossSpacing) {
                    glossSpacing.floatValue = fraction
                    lastLayoutAt = now
                }
            }
        }
    }
    val originalTypography = listOf(uiState.fontSize, uiState.letterSpacing, uiState.lineHeight,
        uiState.paragraphSpacing, activeThemeSettings.publisherParagraphSpacingOverride, targetGlossSpacing)
    var initialTypography by remember(bookId) { mutableStateOf<List<Float?>?>(null) }
    LaunchedEffect(originalTypography, firstContentReported) {
        if (firstContentReported) {
            if (initialTypography == null) initialTypography = originalTypography
            else if (originalTypography != initialTypography) originalTypographyChanged = true
        }
    }
    var continuousFirstContentDrawn by remember(bookId) { mutableStateOf(false) }
    // pageReady is emitted after the renderer has populated its current page. Waiting for the
    // following frame makes the navigation transition follow visible content instead of parsing.
    LaunchedEffect(
        uiState.pageReady,
        uiState.isLoading,
        uiState.error,
        uiState.preparingSavedReaderPosition,
        uiState.pendingPageFraction,
        uiState.pendingReaderPosition,
        uiState.currentChapterIndex,
        uiState.currentPageIndex,
        uiState.contentRevision,
        isContinuousScrollMode,
        continuousFirstContentDrawn,
        epubRenderFailure,
        bookId
    ) {
        // pageReady can describe the renderer's first page before the saved locator
        // has been applied. Never reveal that page: it is the chapter opening and
        // causes a visible flash before the real reading position appears.
        if (!firstContentReported && (epubRenderFailure != null ||
            readerFirstContentReady(uiState, isContinuousScrollMode, continuousFirstContentDrawn))
        ) {
            ReaderOpenPerformance.updateState(
                bookId = bookId,
                phase = if (uiState.error == null) "awaiting_first_frame" else "error_surface",
                isLoading = uiState.isLoading,
                pageReady = uiState.pageReady,
                chapterIndex = uiState.currentChapterIndex,
                pageIndex = uiState.currentPageIndex,
                totalPages = uiState.totalPages,
                details = mapOf("hasError" to (uiState.error != null)),
                event = "first_frame_scheduled"
            )
            if (uiState.error != null || epubRenderFailure != null) {
                ReaderOpenPerformance.cancel(bookId, "reader_content_unavailable")
            } else {
                ReaderOpenPerformance.beginStage(bookId, ReaderOpenStage.FIRST_FRAME)
            }
            withFrameNanos { }
            withFrameNanos { }
            firstContentReported = true
            onFirstContentDrawn()
            if (eInkMode) onInteractive()
        }
    }

    LaunchedEffect(ttsState.errorMessage) {
        val message = ttsState.errorMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        viewModel.clearTtsError()
    }

    var rendererVisibleCharacters by remember(rendererPageKey, uiState.currentChapterIndex,
        uiState.currentPageIndex, originalSpreadState?.target) { mutableStateOf<List<ReaderVisibleCharacters>>(emptyList()) }
    LaunchedEffect(rendererPageKey, epubPageTextProvider, uiState.currentChapterIndex,
        uiState.currentPageIndex, uiState.rightChapterIndex, uiState.rightPageIndex, uiState.pageReady,
        originalSpreadState) {
        if ((!isBookLayout && !isMarkdownNative) || !uiState.pageReady) return@LaunchedEffect
        val provider = epubPageTextProvider ?: return@LaunchedEffect
        val visible = mutableListOf<ReaderVisibleCharacters>()
        suspend fun add(chapter: Int, page: Int) {
            provider(chapter, page)?.let {
                visible += ReaderVisibleCharacters(chapter, it.startCharacterOffset, it.endCharacterOffset)
            }
        }
        val spread = originalSpreadState.takeIf { bookLayoutSpreadEligible }
        if (spread != null) {
            add(spread.first.target.chapterIndex, spread.first.target.pageIndex)
            spread.second?.let { add(it.target.chapterIndex, it.target.pageIndex) }
        } else {
            add(uiState.currentChapterIndex, uiState.currentPageIndex)
            uiState.rightPageIndex?.let { add(uiState.rightChapterIndex ?: uiState.currentChapterIndex, it) }
        }
        rendererVisibleCharacters = visible
    }
    val nativeContinuousViewport = isContinuousScrollMode && !isBookLayout && !isMarkdownNative
    val listeningVisibleCharacters = if (nativeContinuousViewport) emptyList() else rendererVisibleCharacters
    val listeningViewportReady = when {
        nativeContinuousViewport -> continuousViewportReady
        isBookLayout || isContinuousScrollMode -> listeningVisibleCharacters.isNotEmpty()
        else -> true
    }
    ObserveListeningResume(viewModel, firstContentReported && listeningViewportReady && uiState.error == null &&
        !uiState.isLoading && uiState.pendingReaderPosition == null && uiState.pendingPageFraction <= 0f,
        readerActive, uiState.currentChapterIndex, uiState.currentPageIndex,
        allowPageFallback = !isBookLayout && !isContinuousScrollMode,
        visibleCharacters = listeningVisibleCharacters,
        visibleCharactersState = continuousVisibleCharacters.takeIf { nativeContinuousViewport })

    LaunchedEffect(nativeBookPages.generation, firstContentReported, readerActive,
        backgroundPreparationEnabled, isBookLayout, isContinuousScrollMode, isMarkdownNative, epubLayoutPreviewActive) {
        if (firstContentReported && readerActive && !epubLayoutPreviewActive &&
            !isBookLayout && !isMarkdownNative && uiState.useNewEngine &&
            nativeBookPages.chapterCounts.size == uiState.chapterCount) {
            viewModel.indexBookPages(nativeBookPages.generation, countMissing = backgroundPreparationEnabled)
        }
    }

    // 恢复阅读进度：精确字符锚点优先，旧记录再按章节比例换算页码。
    LaunchedEffect(
        uiState.pageReady,
        uiState.pendingPageFraction,
        uiState.pendingReaderPosition,
        uiState.currentChapterIndex,
        uiState.totalPages,
        uiState.contentRevision,
        readViewRef.value,
        isBookLayout,
        isContinuousScrollMode
    ) {
        // Continuous scroll owns pendingPageFraction while crossing the mode boundary. Letting the
        // detached paged reader consume it first resets single-chapter TXT books to their first page.
        if (isBookLayout || isContinuousScrollMode || !uiState.pageReady) {
            return@LaunchedEffect
        }
        val readView = readViewRef.value ?: return@LaunchedEffect
        val readerPosition = uiState.pendingReaderPosition
        if (readerPosition != null) {
            if (readerPosition.chapterIndex !in 0 until uiState.chapterCount) {
                viewModel.clearPendingPageFraction()
                return@LaunchedEffect
            }
            val chapterLayout = viewModel.pageLayoutEngine.getChapterLayout(readerPosition.chapterIndex)
                ?: return@LaunchedEffect
            val targetPage = restoredPagedPageIndex(readerPosition, chapterLayout.pages)
                ?: return@LaunchedEffect
            readView.jumpToChapter(readerPosition.chapterIndex, targetPage, TtsPageChangeOrigin.LAYOUT)
            return@LaunchedEffect
        }
        if (uiState.pendingPageFraction <= 0f) return@LaunchedEffect
        val chapter = uiState.currentChapterIndex
        val pages = viewModel.pageLayoutEngine.getChapterLayout(chapter)?.pages ?: return@LaunchedEffect
        val targetPage = uiState.pendingPagedPageIndex(chapter, pages) ?: return@LaunchedEffect
        readView.jumpToChapter(chapter, targetPage, TtsPageChangeOrigin.LAYOUT)
    }

    var showNotesList by remember { mutableStateOf(false) }
    var lastVisibleReaderLocation by remember(bookId) {
        mutableStateOf(ReaderLinkLocation(uiState.currentChapterIndex, uiState.currentPageIndex))
    }
    var catalogDragReturnLocation by remember(bookId) {
        mutableStateOf<ReaderLinkLocation?>(null)
    }
    var linkNavigationJob by remember(bookId) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val ttsSessionActive = ttsState.activeBookId == uiState.book?.id &&
        ttsState.playbackState != TtsPlaybackState.IDLE
    fun rememberTtsReturnLocation(chapterIndex: Int, pageIndex: Int,
        locator: String? = uiState.epubLocatorJson, chapterFraction: Float? = null) {
        val next = captureReaderLocation(chapterIndex, pageIndex, locator, chapterFraction)
        val spoken = ttsCurrentPage?.location
        if (viewModel.listeningResumePrompt.value == null && ttsSessionActive && spoken != null &&
            (spoken.chapterIndex != next.chapterIndex || spoken.pageIndex != next.pageIndex) &&
            lastVisibleReaderLocation != next && linkReturnLocation == null
        ) {
            // Keep the page the user left visible above the reader while they browse away from
            // the page currently being spoken. The existing return capsule owns the interaction.
            linkReturnLocation = lastVisibleReaderLocation
            linkReturnToken += 1
        }
        lastVisibleReaderLocation = next
    }
    fun clearCancelledEpubNavigation(request: EpubNavigationRequest?) {
        when (request?.origin) {
            EpubNavigationOrigin.SEARCH -> {
                epubSearchRequest = null
                linkReturnLocation = null
            }
            EpubNavigationOrigin.INTERNAL_LINK,
            EpubNavigationOrigin.PROGRESS -> linkReturnLocation = null
            EpubNavigationOrigin.LISTENING_RESUME -> {
                if (capturedListeningJump?.let(viewModel::isListeningResumeJumpCurrent) == true) {
                    viewModel.keepReadingPosition()
                    linkReturnLocation = null
                }
            }
            EpubNavigationOrigin.TTS -> pendingEpubTtsAnchor = null
            else -> Unit
        }
        epubNavigationRequest = null
    }
    LaunchedEffect(usesTransactionalEpubNavigation) {
        if (!usesTransactionalEpubNavigation) {
            val request = epubNavigationRequest
            if (request?.origin != EpubNavigationOrigin.LISTENING_RESUME &&
                !(request?.origin == EpubNavigationOrigin.TTS && pendingEpubTtsAnchor != null)) {
                clearCancelledEpubNavigation(request)
            }
            failedEpubNavigation = null
        }
    }

    // 🔥 原生选择 ActionMode 回调 → 等待笔记输入
    var pendingSelection by remember { mutableStateOf<PendingSelection?>(null) }
    var showNoteInput by remember { mutableStateOf(false) }
    var noteInputText by remember { mutableStateOf("") }

    // 自定义选择菜单状态（null = 不显示）
    var copyFeedback by remember { mutableIntStateOf(0) }
    var selectionState by remember { mutableStateOf<SelectionState?>(null) }
    LaunchedEffect(isContinuousScrollMode) {
        if (isContinuousScrollMode) selectionState = null
    }
    // 手柄拖拽中：true → 菜单立即隐藏；false → 以新坐标重新弹出
    var isSelectionDragging by remember { mutableStateOf(false) }
    SideEffect {
        readViewRef.value?.setSelectionMenuVisible(selectionState != null && !isSelectionDragging)
    }
    // 选区是否已经拖到别的页面（跨页选择成立）→ 底部提示改成「单击目标结尾」
    var selectionCrossPage by remember(bookId) { mutableStateOf(false) }
    // 每次拖拽结束后自增，触发 SelectionMenuOverlay 重置入场动画
    var menuReappearKey by remember { mutableStateOf(0) }
    // Dictionary app picker: after tapping Dictionary, switch from action chips to PROCESS_TEXT app chips.
    var choosingHighlight by remember(selectionState) { mutableStateOf(false) }
    var showDictionaryAppPicker by remember { mutableStateOf(false) }
    var dictionaryLookupText by remember { mutableStateOf("") }
    var localDictionaryQuery by remember(bookId) { mutableStateOf<String?>(null) }
    /** Chapter range of the word sent to the dictionary, kept for the vocabulary book. */
    var dictionaryLookupAnchor by remember(bookId) { mutableStateOf<DictionaryLookupAnchor?>(null) }
    var epubDictionarySelection by remember(bookId) { mutableStateOf<EpubDictionarySelection?>(null) }
    var dictionaryAppOptions by remember { mutableStateOf<List<DictionaryAppOption>>(emptyList()) }
    var showMenuSettings by remember { mutableStateOf(false) }
    var showReplaceInput by remember { mutableStateOf(false) }
    var replaceSelection by remember { mutableStateOf<ReplaceSelectionInfo?>(null) }
    fun resetSelectionSubmenus() {
        choosingHighlight = false
        showDictionaryAppPicker = false
        showMenuSettings = false
        dictionaryLookupText = ""
        dictionaryAppOptions = emptyList()
    }
    fun dismissSelectionMenu() {
        val annotationOnly = selectionState?.annotationOnly == true
        selectionState = null
        epubDictionarySelection = null
        isSelectionDragging = false
        resetSelectionSubmenus()
        if (shouldClearSelectionAfterMenuDismiss(isBookLayout, annotationOnly)) {
            clearActiveTextSelection()
        }
    }
    LaunchedEffect(
        selectionState?.chapterIndex,
        selectionState?.charStart,
        selectionState?.charEnd,
        selectionState?.selectedText
    ) {
        resetSelectionSubmenus()
    }
    // 编辑笔记模式：非null时打开 NoteInputSheet 预填原笔记文字
    var editingNote by remember { mutableStateOf<com.huangder.lumibooks.domain.model.Note?>(null) }

    // 拖拽检测：SpanWatcher + 防抖重弹（在 onSelectionStarted 中延迟注册）
    val dragHandler = remember { Handler(Looper.getMainLooper()) }
    var dragHideRunnable by remember { mutableStateOf<Runnable?>(null) }
    var dragWatcher by remember { mutableStateOf<SpanWatcher?>(null) }

    // TOC 跳转：当 currentChapterIndex 变化且是 TOC 触发时，跳转 ReadView
    var showToc by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    // One bottom sheet hosts purification, TOC and highlight rules; null when closed.
    var rulesSheetTab by remember(bookId) { mutableStateOf<ReaderRuleTab?>(null) }
    var editingHighlightRule by remember(bookId) { mutableStateOf<HighlightRule?>(null) }
    val highlightRulesSheetState = if (rulesSheetTab != null) {
        key(bookId) { rememberHighlightRulesSheetState() }
    } else null
    var showAdvancedSheet by remember { mutableStateOf(false) }
    // Keep tab and scroll state with the open sheet, even if the reader overlays are rebuilt.
    val advancedSettingsSession = if (showAdvancedSheet) {
        key(bookId) { rememberSaveableStateHolder() }
    } else null
    var showTxtEncodingDialog by remember(bookId) { mutableStateOf(false) }

    // 搜索状态
    var excerptRequest by remember(bookId) { mutableStateOf<ExcerptRequest?>(null) }
    var showSearch by remember(bookId) { mutableStateOf(false) }
    var showWebSearch by remember(bookId) { mutableStateOf(false) }
    var webSearchQuery by remember(bookId) { mutableStateOf("") }
    // 请求关闭状态（用于触发退出动画）
    var requestCloseNotesList by remember { mutableStateOf(false) }
    var requestCloseNoteInput by remember { mutableStateOf(false) }
    var requestCloseToc by remember { mutableStateOf(false) }
    var requestCloseTheme by remember { mutableStateOf(false) }
    var requestCloseAdvanced by remember { mutableStateOf(false) }

    // 处理返回键：触发退出动画，而不是直接关闭
    val isAnySheetOpen = excerptRequest != null || localDictionaryQuery != null || annotationTagState.editingTarget != null || showNotesList || showNoteInput || pendingBookmarkRemarkId != null || showToc || showThemeSheet || rulesSheetTab != null ||
        showAdvancedSheet || showSearch || showWebSearch || showTxtEncodingDialog || showReplaceInput
    val canShowListeningBrowsePrompt = readerActive && !isAnySheetOpen && !uiState.isMenuVisible
    val spokenTextVisible = if (manualListeningBrowse != null) ttsCurrentSentence?.let { sentence ->
        when {
            isBookLayoutContinuousScroll -> epubTtsVisibility?.takeIf { it.first == sentence }?.second
            isContinuousScrollMode -> continuousVisibleCharacters.value.containsSpeech(sentence)
            isBookLayout -> rendererVisibleCharacters.containsSpeech(sentence)
            else -> {
                val layoutEngine = viewModel.pageLayoutEngine
                val visible = buildList {
                    fun addPage(chapter: Int, page: Int) {
                        layoutEngine.getPageLayout(chapter, page)?.let {
                            add(ReaderVisibleCharacters(chapter, it.startCharOffset, it.endCharOffset))
                        }
                    }
                    addPage(uiState.currentChapterIndex, uiState.currentPageIndex)
                    uiState.rightPageIndex?.let { addPage(uiState.rightChapterIndex ?: uiState.currentChapterIndex, it) }
                }
                visible.containsSpeech(sentence)
            }
        }
    } else null
    LaunchedEffect(manualListeningBrowse?.generation, manualListeningBrowse?.settled, spokenTextVisible,
        canShowListeningBrowsePrompt, readerActive, ttsCurrentSentence, ttsState.activeBookId, ttsState.playbackState) {
        val browse = manualListeningBrowse ?: return@LaunchedEffect
        if (viewModel.ttsSentencePosition.value != ttsCurrentSentence) return@LaunchedEffect
        viewModel.updateManualListeningBrowse(browse.generation, spokenTextVisible.takeIf { readerActive },
            canShowListeningBrowsePrompt, promptWhileBrowsing = isContinuousScrollMode || isBookLayoutContinuousScroll)
    }
    val bookmarkPullSupported = (isBookLayout && !isBookLayoutContinuousScroll) ||
        (uiState.useNewEngine && !renderedContinuousScrollMode && !isVerticalWriting)
    val bookmarkPullEnabled = bookmarkPullSupported &&
        !uiState.isMenuVisible &&
        !isAnySheetOpen &&
        footnoteBubble == null &&
        renderedFootnote == null &&
        selectionState == null &&
        !isSelectionDragging

    val onBookmarkPullStart: () -> Unit = {
        bookmarkSettleJob?.cancel()
        bookmarkSettleAnimation = null
        bookmarkExitAlphaAnimation = null
        bookmarkExitOffsetAnimation = null
        bookmarkPullSettleMode = null
        bookmarkPullStartedBookmarked = isCurrentPageBookmarked
        bookmarkPullDistancePx = 0f
        bookmarkPullActive = true
    }
    val onBookmarkPullProgress: (Float, Boolean) -> Unit = { distancePx, _ ->
        if (bookmarkPullActive) {
            bookmarkPullDistancePx = distancePx
        }
    }
    val onBookmarkPullFinished: (Boolean) -> Unit = finish@{ commit ->
        if (!bookmarkPullActive) return@finish

        val releasedDistance = bookmarkPullDistancePx
        val startedBookmarked = bookmarkPullStartedBookmarked
        val settleMode = when {
            startedBookmarked && commit -> BookmarkPullSettleMode.REMOVE_COMMIT
            startedBookmarked -> BookmarkPullSettleMode.REMOVE_CANCEL
            commit -> BookmarkPullSettleMode.ADD_COMMIT
            else -> BookmarkPullSettleMode.ADD_CANCEL
        }
        bookmarkPullActive = false
        bookmarkPullSettleMode = settleMode

        if (commit) {
            optimisticBookmark = currentBookmarkPageKey to !startedBookmarked
            toggleBookmarkForCurrentPage(false)
        }

        if (eInkMode || !motionEnabled) {
            bookmarkSettleAnimation = null
            bookmarkExitAlphaAnimation = null
            bookmarkExitOffsetAnimation = null
            bookmarkPullSettleMode = null
            bookmarkPullDistancePx = 0f
            return@finish
        }

        val settleAnimation = Animatable(releasedDistance)
        bookmarkSettleAnimation = settleAnimation
        val exitAlpha = if (settleMode == BookmarkPullSettleMode.REMOVE_COMMIT) {
            Animatable(1f)
        } else {
            null
        }
        val exitOffset = if (settleMode == BookmarkPullSettleMode.REMOVE_COMMIT) {
            Animatable(releasedDistance * BOOKMARK_REMOVE_DRAG_RATIO)
        } else {
            null
        }
        bookmarkExitAlphaAnimation = exitAlpha
        bookmarkExitOffsetAnimation = exitOffset

        bookmarkSettleJob?.cancel()
        bookmarkSettleJob = scope.launch {
            coroutineScope {
                launch {
                    settleAnimation.animateTo(0f, LumiMotion.GestureSpring)
                }
                if (exitAlpha != null && exitOffset != null) {
                    launch {
                        exitAlpha.animateTo(0f, tween(LumiMotion.MenuExitMillis))
                    }
                    launch {
                        exitOffset.animateTo(
                            with(density) { (-64).dp.toPx() },
                            tween(
                                LumiMotion.MenuExitMillis,
                                easing = AppEasing.Accelerate
                            )
                        )
                    }
                }
            }
            if (bookmarkSettleAnimation === settleAnimation) {
                bookmarkSettleAnimation = null
                bookmarkExitAlphaAnimation = null
                bookmarkExitOffsetAnimation = null
                bookmarkPullSettleMode = null
                bookmarkPullDistancePx = 0f
            }
        }
    }
    val latestBookmarkPullStart = rememberUpdatedState(onBookmarkPullStart)
    val latestBookmarkPullProgress = rememberUpdatedState(onBookmarkPullProgress)
    val latestBookmarkPullFinished = rememberUpdatedState(onBookmarkPullFinished)
    val bookmarkContentOffsetPx = if (isBookLayout) {
        0f
    } else if (bookmarkPullActive) {
        bookmarkPullDistancePx
    } else {
        bookmarkSettleAnimation?.value ?: 0f
    }

    LaunchedEffect(currentBookmarkPageKey, bookmarkPullEnabled) {
        if (!bookmarkPullEnabled || bookmarkPullSettleMode != null || bookmarkPullActive) {
            bookmarkSettleJob?.cancel()
            bookmarkSettleAnimation = null
            bookmarkExitAlphaAnimation = null
            bookmarkExitOffsetAnimation = null
            bookmarkPullSettleMode = null
            bookmarkPullActive = false
            bookmarkPullDistancePx = 0f
        }
    }
    var exitRequested by remember(bookId) { mutableStateOf(false) }
    var showTtsExitDialog by remember(bookId) { mutableStateOf(false) }
    val completeReaderExit: (Boolean) -> Unit = { keepListening ->
        if (!exitRequested) {
            showTtsExitDialog = false
            exitRequested = true
            viewModel.keepReadingPosition()
            // Retain the rendered page throughout the closing transition. The renderer's
            // AndroidView/onDispose cleanup releases it after the route leaves composition.
            val finishExit = onNavigateBack
            if (keepListening) viewModel.continueTtsOutsideReader(finishExit) else {
                if (viewModel.isListeningToThisBook()) viewModel.stopTts()
                finishExit()
            }
        }
    }
    val exitReader: () -> Unit = {
        viewModel.requestTtsReaderExit(onAsk = { showTtsExitDialog = true }, onExit = completeReaderExit)
    }
    val restartBookFromBeginning: () -> Unit = {
        finishPageVisible = false
        finishPageCovering = false
        beginManualReaderNavigation()
        if (isBookLayout || isMarkdownNative) {
            epubSearchRequest = null
            epubLocatorRequest = null
            epubPageRequest = null
            navigateEpub(
                EpubNavigationOrigin.TOC,
                0,
                EpubNavigationDestination.ChapterStart,
                isBookLayout && !isMarkdownNative
            )
        } else if (isContinuousScrollMode) {
            jumpToContinuousChapter(0)
        } else {
            readViewRef.value?.jumpToChapter(0) ?: viewModel.setChapter(0)
        }
    }
    val finishPageActions = BookFinishActions(
        onBackToLastPage = {
            finishPageVisible = false
            finishPageCovering = false
        },
        onRestart = restartBookFromBeginning,
        onExitReader = exitReader
    )
    ConfigurableBackHandler(
        enabled = epubNavigationRequest != null,
        onBack = { clearCancelledEpubNavigation(epubNavigationRequest) }
    )
    ConfigurableBackHandler(
        enabled = !isAnySheetOpen && epubNavigationRequest == null,
        onBack = exitReader
    )

    // TxtEditor Activity 返回后刷新内容
    val txtEditorLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            continuousReturnAnchor.value = null
            val readingByteOffset = result.data
                ?.getLongExtra(TxtEditorActivity.EXTRA_SOURCE_BYTE_OFFSET, -1L)
                ?.takeIf { it >= 0L }
            viewModel.reloadAfterTxtEdit(readingByteOffset)
        }
    }

    val latestRequestTtsStart by rememberUpdatedState(requestTtsStart)
    val shouldHandleVolumeKeys = readerActive &&
        (uiState.volumeKeyUpAction != ReaderVolumeKeyAction.SYSTEM_VOLUME ||
            uiState.volumeKeyDownAction != ReaderVolumeKeyAction.SYSTEM_VOLUME) &&
        !uiState.isMenuVisible &&
        !isAnySheetOpen &&
        epubNavigationRequest == null &&
        selectionState == null

    DisposableEffect(
        activity,
        shouldHandleVolumeKeys,
        uiState.volumeKeyUpAction,
        uiState.volumeKeyDownAction,
        isBookLayout,
        epubPageTurnHandler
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
            val effectiveAction = resolveReaderVolumeKeyAction(action, supportsFontSize = true)
            if (effectiveAction == ReaderVolumeKeyAction.SYSTEM_VOLUME) {
                false
            } else {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    when (effectiveAction) {
                        ReaderVolumeKeyAction.PREVIOUS_PAGE,
                        ReaderVolumeKeyAction.NEXT_PAGE -> {
                            beginManualReaderBrowsing()
                            val next = action == ReaderVolumeKeyAction.NEXT_PAGE
                            if (finishPageVisible) {
                                // The finish page is the last leaf: "previous" returns to the book.
                                if (!next) finishPageDismissRequest++
                            } else if (isBookLayout) {
                                epubPageTurnHandler?.invoke(if (next) 1 else -1)
                            } else if (next) {
                                readViewRef.value?.turnToNextPage()
                            } else {
                                readViewRef.value?.turnToPreviousPage()
                            }
                        }
                        ReaderVolumeKeyAction.BRIGHTNESS_DOWN,
                        ReaderVolumeKeyAction.BRIGHTNESS_UP -> {
                            viewModel.adjustBrightnessBy(
                                if (effectiveAction == ReaderVolumeKeyAction.BRIGHTNESS_UP) 0.05f else -0.05f
                            )
                        }
                        ReaderVolumeKeyAction.FONT_SIZE_DOWN,
                        ReaderVolumeKeyAction.FONT_SIZE_UP -> {
                            viewModel.adjustFontSizeBy(
                                if (effectiveAction == ReaderVolumeKeyAction.FONT_SIZE_UP) 1 else -1
                            )
                        }
                        ReaderVolumeKeyAction.TOGGLE_BOOKMARK -> toggleBookmarkForCurrentPage(false)
                        ReaderVolumeKeyAction.TOGGLE_TTS_SESSION -> viewModel.toggleTtsSession(latestRequestTtsStart)
                        ReaderVolumeKeyAction.TOGGLE_TTS_PLAY_PAUSE -> viewModel.toggleTtsPlayPause()
                        ReaderVolumeKeyAction.SYSTEM_VOLUME -> Unit
                    }
                }
                true
            }
        }
        activity.readerVolumeKeyHandler = handler
        onDispose {
            if (activity.readerVolumeKeyHandler === handler) {
                activity.readerVolumeKeyHandler = null
            }
        }
    }

    val goToAdjacentChapter: (Int) -> Unit = { delta ->
        val targetChapter = uiState.currentChapterIndex + delta
        if (targetChapter in 0 until uiState.chapterCount) {
            beginManualReaderNavigation()
            when {
                isContinuousScrollMode -> jumpToContinuousChapter(targetChapter)
                isBookLayout -> navigateEpub(
                    EpubNavigationOrigin.CHAPTER_CONTROL,
                    targetChapter,
                    EpubNavigationDestination.ChapterStart,
                    true
                )
                uiState.useNewEngine -> {
                    val readView = readViewRef.value
                    if (readView != null) {
                        readView.jumpToChapter(targetChapter)
                    } else {
                        viewModel.setChapter(targetChapter)
                    }
                }
                else -> viewModel.setChapter(targetChapter)
            }
        }
    }

    val openTxtEditor: () -> Unit = {
        viewModel.hideMenu()
        val pagedAnchor = readViewRef.value?.getCurrentPageTextAnchor()
        val scrollAnchor = continuousReturnAnchor.value.takeIf { isContinuousScrollMode }
        val chapterIndex = scrollAnchor?.chapter ?: pagedAnchor?.chapterIndex ?: uiState.currentChapterIndex
        val readerOffset = scrollAnchor?.character ?: pagedAnchor?.characterOffset
        scope.launch {
            val (charOffset, sourceByteOffset) = withContext(Dispatchers.IO) {
                val offset = readerOffset?.let { viewModel.resolveTxtEditorCharOffset(chapterIndex, it) } ?: 0
                val byte = if (readerOffset != null && uiState.txtIndexState != TxtIndexState.COMPLETE) {
                    viewModel.txtEditorSourceByteOffset(chapterIndex, offset)
                } else null
                offset to byte
            }
            val intent = Intent(context, TxtEditorActivity::class.java).apply {
                putExtra(TxtEditorActivity.EXTRA_BOOK_ID, bookId)
                putExtra(TxtEditorActivity.EXTRA_CHAPTER_INDEX, chapterIndex)
                putExtra(TxtEditorActivity.EXTRA_CHAR_OFFSET, charOffset)
                putExtra(TxtEditorActivity.EXTRA_REVEAL_READING_POSITION, readerOffset != null)
                sourceByteOffset?.let { putExtra(TxtEditorActivity.EXTRA_SOURCE_BYTE_OFFSET, it) }
            }
            runCatching { txtEditorLauncher.launch(intent) }.onFailure { error ->
                Log.w("ReaderScreen", "Failed to open TXT editor", error)
                Toast.makeText(context, R.string.error, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Customizable reader menu; null keeps the built-in menu and taps.
    val readerControlSettings = uiState.readerControlSettings
    val readerControlBinding: ReaderControlBinding? = if (ReaderCustomization.enabled) {
        textReaderControlBinding(
            uiState = uiState,
            viewModel = viewModel,
            context = context,
            nightDisplay = nightDisplay,
            eInkMode = eInkMode,
            isContinuousScrollMode = isContinuousScrollMode,
            lineGuideAvailable = lineGuideAvailable,
            autoReadingAvailable = autoReadingAvailable,
            isTtsActive = ttsState.activeBookId == uiState.book?.id &&
                ttsState.playbackState != TtsPlaybackState.IDLE,
            isBookmarked = isCurrentPageBookmarked,
            perform = { control ->
                when (control) {
                    ReaderControl.PREVIOUS_PAGE, ReaderControl.NEXT_PAGE -> {
                        val next = control == ReaderControl.NEXT_PAGE
                        beginManualReaderBrowsing()
                        if (finishPageVisible) {
                            if (!next) finishPageDismissRequest++
                        } else if (isBookLayout) {
                            epubPageTurnHandler?.invoke(if (next) 1 else -1)
                        } else if (next) {
                            readViewRef.value?.turnToNextPage()
                        } else {
                            readViewRef.value?.turnToPreviousPage()
                        }
                    }
                    ReaderControl.BACK -> exitReader()
                    ReaderControl.PREVIOUS_CHAPTER -> goToAdjacentChapter(-1)
                    ReaderControl.NEXT_CHAPTER -> goToAdjacentChapter(1)
                    ReaderControl.CATALOG -> { viewModel.hideMenu(); showToc = true }
                    ReaderControl.NOTES -> { viewModel.hideMenu(); showNotesList = true }
                    ReaderControl.SEARCH -> { viewModel.hideMenu(); showSearch = true }
                    ReaderControl.THEME -> {
                        viewModel.hideMenu()
                        requestCloseTheme = false
                        showThemeSheet = true
                    }
                    ReaderControl.LISTEN -> requestTtsStart()
                    ReaderControl.TTS_PLAY_PAUSE -> viewModel.playOrPauseTts(requestTtsStart)
                    ReaderControl.BOOKMARK -> toggleBookmarkForCurrentPage(true)
                    ReaderControl.HIGHLIGHT_RULES -> { viewModel.hideMenu(); rulesSheetTab = ReaderRuleTab.HIGHLIGHT }
                    ReaderControl.REPLACEMENT_RULES -> { viewModel.hideMenu(); rulesSheetTab = ReaderRuleTab.REPLACEMENT }
                    ReaderControl.LINE_GUIDE -> {
                        clearActiveTextSelection()
                        viewModel.saveLineGuideEnabled(!viewModel.uiState.value.lineGuideEnabled)
                        viewModel.hideMenu()
                    }
                    ReaderControl.AUTO_READING -> {
                        setAutoReading(!autoReadingActive)
                        viewModel.hideMenu()
                    }
                    ReaderControl.TXT_EDIT -> openTxtEditor()
                    ReaderControl.TXT_ENCODING -> { viewModel.hideMenu(); showTxtEncodingDialog = true }
                    ReaderControl.TXT_TOC_RULE -> { viewModel.hideMenu(); rulesSheetTab = ReaderRuleTab.TOC }
                    ReaderControl.FOREIGN_LANGUAGE_MODE -> toggleForeignLanguageMode()
                    ReaderControl.VOCABULARY -> {
                        viewModel.hideMenu()
                        foreignModeGate { com.huangder.lumibooks.edition.openEditionVocabulary(context, bookId) }
                    }
                    else -> performStatelessReaderControl(control, viewModel, nightDisplay)
                }
            },
            onCustomize = {
                viewModel.hideMenu()
                context.startActivity(ReaderCustomization.intent(context, ReaderKind.TEXT))
            }
        )
    } else null

    // Customized tap zones apply while this reader is open; without them every engine keeps
    // its built-in edge and center taps.
    val customTapZones = readerControlSettings.tapZones?.takeIf { readerControlBinding != null }
    val latestControlBinding by rememberUpdatedState(readerControlBinding)
    DisposableEffect(customTapZones) {
        val token = customTapZones?.let { zones ->
            ReaderTapZoneHook.install(zones) { control ->
                runReaderTapZone(control, latestControlBinding, viewModel::toggleMenu)
            }
        }
        onDispose { token?.let(ReaderTapZoneHook::uninstall) }
    }

    val returnToLinkedSource = {
        viewModel.onListeningReaderManualNavigation()
        linkReturnLocation?.let { source ->
            linkReturnLocation = null
            if (isBookLayout || isMarkdownNative) {
                epubSearchRequest = null
                epubLocatorRequest = null
                epubPageRequest = null
                navigateEpub(
                    EpubNavigationOrigin.RETURN_TO_SOURCE,
                    source.chapterIndex,
                    source.locatorJson?.let { EpubNavigationDestination.Locator(it) }
                        ?: EpubNavigationDestination.Page(source.pageIndex),
                    true
                )
            } else if (isContinuousScrollMode) {
                continuousScrollRequests.value = ContinuousScrollRequest(source.chapterIndex,
                    source.chapterFraction ?: 0f, origin = TtsPageChangeOrigin.LAYOUT,
                    characterOffset = source.characterOffset)
            } else {
                if (source.characterOffset != null) {
                    readViewRef.value?.jumpToCharacter(source.chapterIndex, source.characterOffset, TtsPageChangeOrigin.LAYOUT)
                } else readViewRef.value?.jumpToChapter(source.chapterIndex, source.pageIndex, TtsPageChangeOrigin.LAYOUT)
            }
        }
        Unit
    }
    val returnToTtsProgress = {
        val target = ttsCurrentPage?.location
        val source = target?.let { captureReaderLocation() }
        viewModel.enableListeningReaderFollow()
        if (target != null) {
            linkReturnLocation = source
            linkReturnToken++
            when {
                isContinuousScrollMode -> {
                    continuousScrollRequests.value = ContinuousScrollRequest(
                        target.chapterIndex,
                        viewModel.ttsPageFractionForContinuousScroll(target.chapterIndex, target.pageIndex) ?: 0f,
                        origin = TtsPageChangeOrigin.LAYOUT,
                        characterOffset = ttsCurrentSentence?.takeIf {
                            it.chapterIndex == target.chapterIndex
                        }?.startOffset
                    )
                }
                isBookLayout -> {
                    navigateEpub(
                        EpubNavigationOrigin.RETURN_TO_SOURCE,
                        target.chapterIndex,
                        EpubNavigationDestination.Page(target.pageIndex),
                        true
                    )
                }
                else -> {
                    readViewRef.value?.jumpToChapter(target.chapterIndex, target.pageIndex, TtsPageChangeOrigin.LAYOUT)
                        ?: viewModel.setChapter(target.chapterIndex)
                }
            }
        }
    }
    var searchQuery by remember(bookId) { mutableStateOf("") }
    val searchResults = remember(bookId) { ReaderSearchResults() }
    var isSearching by remember(bookId) { mutableStateOf(false) }
    var hasSearched by remember(bookId) { mutableStateOf(false) }
    var searchResultQuery by remember(bookId) { mutableStateOf("") }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var searchGeneration by remember { mutableIntStateOf(0) }
    val latestSearchJob = rememberUpdatedState(searchJob)
    var continuousSearchHighlight by remember(bookId) {
        mutableStateOf<ContinuousSearchHighlight?>(null)
    }

    val cancelActiveSearch: () -> Unit = {
        searchGeneration++
        searchJob?.cancel()
        searchJob = null
        isSearching = false
    }
    fun resetSearchResults() {
        cancelActiveSearch()
        searchResults.replace()
        searchResultQuery = ""
        hasSearched = false
        continuousSearchHighlight = null
    }
    val submitSearch: (String) -> Unit = submit@{ querySnapshot ->
        resetSearchResults()
        searchResultQuery = querySnapshot
        hasSearched = true
        if (querySnapshot.isBlank()) return@submit
        isSearching = true
        val generation = searchGeneration
        searchJob = scope.launch {
            try {
                val results = viewModel.searchAllChapters(querySnapshot)
                if (generation == searchGeneration && searchResultQuery == querySnapshot) {
                    searchResults.replace(results)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (generation == searchGeneration) {
                    Log.e("ReaderSearch", "Failed to search book", error)
                    Toast.makeText(context, R.string.reader_search_failed, Toast.LENGTH_SHORT).show()
                }
            } finally {
                if (generation == searchGeneration) {
                    isSearching = false
                    searchJob = null
                }
            }
        }
    }
    LaunchedEffect(bookId, uiState.renderMode, uiState.contentRevision, uiState.replacementRevision) {
        resetSearchResults()
        epubSearchRequest = null
    }
    DisposableEffect(bookId) {
        onDispose {
            searchGeneration++
            latestSearchJob.value?.cancel()
        }
    }

    val selectedCustomBackground = if (eInkMode) null else selectedReaderBackgroundForTheme
    val readerBackgroundColorInt = rawUiState.resolveReaderPaperColor(appIsDark)
    SideEffect { onReaderPaperColorChanged(readerBackgroundColorInt) }
    val readerBackgroundImageSource = selectedCustomBackground
        ?.resolveImageSource(uiState.readerBackgroundImageBlurDp)
    val readerBackgroundImagePath =
        if (publisherPaintSuiteActive) null else readerBackgroundImageSource?.path
    val readerBackgroundImageBlurDp = readerBackgroundImageSource?.runtimeBlurDp ?: 0f
    val customBackgroundThemeColorInt = when {
        publisherPaintSuiteActive -> publisherFallbackPaperColor
        nightDisplay && selectedCustomBackground?.type == ReaderBackgroundType.COLOR -> readerBackgroundColorInt
        selectedCustomBackground != null -> selectedCustomBackground.dominantColor ?: readerBackgroundColorInt
        else -> readerBackgroundColorInt
    }
    val automaticReaderTextColorInt = when {
        selectedCustomBackground != null -> {
            if (ColorUtils.calculateLuminance(customBackgroundThemeColorInt) < 0.42) {
                0xFFE8E8EA.toInt()
            } else {
                0xFF333333.toInt()
            }
        }
        effectiveReaderBackgroundSelection in ReaderThemeSuites.THEME_IDS ->
            readerPresetTextColor(effectiveReaderBackgroundSelection, nightDisplay)
        else -> 0xFF333333.toInt()
    }
    val readerTextColorInt = effectiveReaderTextColor ?: automaticReaderTextColorInt
    val fullGlossStyle = com.huangder.lumibooks.ui.reader.engine.ReaderGlossStyle.forBody(
        uiState.fontSize * density.density, density.density, readerTextColorInt
    )
    val glossBandPx by remember(fullGlossStyle.bandPx, glossSpacing, targetGlossSpacing, animateGlossSpacing) {
        derivedStateOf {
            val fraction = if (animateGlossSpacing) glossSpacing.floatValue else targetGlossSpacing
            (fullGlossStyle.bandPx * fraction).roundToInt().toFloat()
        }
    }
    val foreignGlossStyle = if (glossBandPx > 0f) fullGlossStyle.copy(bandPx = glossBandPx)
        else com.huangder.lumibooks.ui.reader.engine.ReaderGlossStyle.NONE
    val activeGlossIndex = if (effectiveForeignMode && !glossSpacingAnimating) glossIndex
        else com.huangder.lumibooks.vocabulary.GlossIndex.EMPTY
    // Publisher-layout WebViews read glosses from the bridge (new chapters) and its flow (live pages).
    SideEffect { ReaderGlossBridge.update(foreignGlossStyle, activeGlossIndex, density.density) }
    DisposableEffect(bookId) {
        onDispose {
            ReaderGlossBridge.update(com.huangder.lumibooks.ui.reader.engine.ReaderGlossStyle.NONE,
                com.huangder.lumibooks.vocabulary.GlossIndex.EMPTY, 1f)
        }
    }

    // The advanced settings preview follows the mode selected inside the sheet,
    // which can differ from the mode currently applied to the reading page.
    val editorSelectedCustomBackground = if (eInkMode) null else uiState.customReaderBackgrounds.firstOrNull {
        it.selectionKey == editorThemeSettings.backgroundSelection
    }
    val editorImageBaseBackground = uiState.customReaderBackgrounds.firstOrNull {
        it.selectionKey == editorThemeSettings.backgroundColorSelection &&
            it.type == ReaderBackgroundType.COLOR
    }
    val editorImageBaseColor = when {
        editorImageBaseBackground != null -> runCatching {
            android.graphics.Color.parseColor(editorImageBaseBackground.value)
        }.getOrDefault(0xFFFBFBFC.toInt())
        editorThemeSettings.backgroundColorSelection == "night" -> 0xFF1a1a1a.toInt()
        editorThemeSettings.backgroundColorSelection == "sepia" -> 0xFFf5e6d3.toInt()
        editorThemeSettings.backgroundColorSelection == "green" -> 0xFFe8f5e9.toInt()
        else -> 0xFFFBFBFC.toInt()
    }
    val editorBackgroundColorInt = when {
        publisherPaintSuiteActive -> publisherFallbackPaperColor
        editorSelectedCustomBackground?.type == ReaderBackgroundType.IMAGE -> editorImageBaseColor
        editorSelectedCustomBackground?.type == ReaderBackgroundType.COLOR -> {
            val base = runCatching {
                android.graphics.Color.parseColor(editorSelectedCustomBackground.value)
            }.getOrDefault(0xFFFBFBFC.toInt())
            if (uiState.themeEditingDark) darkenReaderSolidColor(base) else base
        }
        editorThemeSettings.backgroundSelection in ReaderThemeSuites.THEME_IDS ->
            readerPresetBackgroundColor(editorThemeSettings.backgroundSelection, uiState.themeEditingDark)
        else -> 0xFFFBFBFC.toInt()
    }
    val editorBackgroundImageSource = editorSelectedCustomBackground
        ?.resolveImageSource(editorThemeSettings.backgroundImageBlurDp)
    val editorBackgroundImagePath =
        if (publisherPaintSuiteActive) null else editorBackgroundImageSource?.path
    val editorCustomBackgroundThemeColorInt = when {
        publisherPaintSuiteActive -> publisherFallbackPaperColor
        uiState.themeEditingDark && editorSelectedCustomBackground?.type == ReaderBackgroundType.COLOR ->
            editorBackgroundColorInt
        editorSelectedCustomBackground != null ->
            editorSelectedCustomBackground.dominantColor ?: editorBackgroundColorInt
        else -> editorBackgroundColorInt
    }
    val editorAutomaticTextColorInt = when {
        editorSelectedCustomBackground != null -> {
            if (ColorUtils.calculateLuminance(editorCustomBackgroundThemeColorInt) < 0.42) {
                0xFFE8E8EA.toInt()
            } else {
                0xFF333333.toInt()
            }
        }
        editorThemeSettings.backgroundSelection in ReaderThemeSuites.THEME_IDS ->
            readerPresetTextColor(editorThemeSettings.backgroundSelection, uiState.themeEditingDark)
        else -> 0xFF333333.toInt()
    }
    val menuBgColorInt = customBackgroundThemeColorInt
    val menuBgColor = Color(menuBgColorInt)
    val menuContentColor = if (ColorUtils.calculateLuminance(menuBgColorInt) < 0.4) {
        Color.White
    } else {
        Color(0xFF1C1C1E)
    }
    // 胶囊按钮背景色：基于阅读主题渲染效果而非系统深色模式
    // 自定义背景（尤其背景图）时，胶囊取背景主题色，让菜单和画面同一色调；
    // 亮度按阅读底色明暗调整，保证胶囊上的文字对比度。
    val capsuleBgColor = if (selectedCustomBackground != null) {
        val base = customBackgroundThemeColorInt
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(base, hsl)
        if (hsl[2] < 0.35f) {
            hsl[2] = (hsl[2] + 0.22f).coerceAtMost(0.5f)
        } else {
            hsl[2] = (hsl[2] - 0.12f).coerceAtLeast(0.42f)
        }
        hsl[1] = (hsl[1] * 0.85f).coerceIn(0f, 1f)
        Color(ColorUtils.HSLToColor(hsl))
    } else {
        when (renderingTheme) {
            "publisher_night" -> Color(0xFF303033)
            "night" -> Color(0xFF3A3A3C)
            "sepia_dark" -> Color(0xFF3A312A)
            "green_dark" -> Color(0xFF1E3527)
            "sepia" -> Color(0xFFE8D5C4)
            "green" -> Color(0xFFC8E6C9)
            else -> Color(0xFFEEEEEE)
        }
    }
    val capsuleContentColor = if (ColorUtils.calculateLuminance(capsuleBgColor.toArgb()) < 0.4) {
        Color.White
    } else {
        Color(0xFF1C1C1E)
    }
    // 原排版使用实色胶囊，进度仍跟随应用主题色，与玻璃胶囊保持一致。
    val catalogProgressColor = if (isBookLayout && !isMarkdownNative) {
        AppColors.Accent
    } else when (renderingTheme) {
        "night" -> Color(0xFF555555)
        "sepia_dark" -> Color(0xFF8A6F55)
        "green_dark" -> Color(0xFF5E8F63)
        "sepia" -> Color(0xFFC4A88C)
        "green" -> Color(0xFFA5D6A7)
        else -> Color(0xFFD0D0D0)
    }

    val loadError = uiState.error
    if (!uiState.isLoading && loadError != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.WindowBg),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(if (uiState.book?.isArchived == true) R.string.archived_books_title else R.string.reader_load_failed),
                    fontSize = AppType.Section,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = loadError,
                    fontSize = AppType.BodySmall,
                    color = AppColors.TextSecondary
                )
                Spacer(Modifier.height(16.dp))
                if (uiState.book?.isArchived == true) {
                    TextButton(onClick = {
                        com.huangder.lumibooks.ui.privacy.openArchivedBooks(context)
                        exitReader()
                    }) { Text(stringResource(R.string.archived_books_title), color = AppColors.Accent) }
                }
                TextButton(onClick = exitReader) {
                    Text(stringResource(R.string.back), color = AppColors.Accent)
                }
            }
        }
        return
    }

    // 主题背景色
    val composeBgColor = Color(customBackgroundThemeColorInt)
    fun showExcerpt(text: String, note: String, chapterIndex: Int) {
        val book = uiState.book ?: return
        showNotesList = false
        requestCloseNotesList = false
        showToc = false
        requestCloseToc = false
        excerptRequest = ExcerptRequest(book.title, book.author,
            uiState.chapterTitles.getOrNull(chapterIndex).orEmpty(), text, note, book.coverPath,
            customBackgroundThemeColorInt, readerTextColorInt)
    }
    val coverEdgeColor by produceState<Int?>(
        initialValue = null,
        uiState.book?.coverPath
    ) {
        value = withContext(Dispatchers.IO) {
            extractCoverEdgeColor(uiState.book?.coverPath)
        }
    }
    val epubSessionState = key(uiState.replacementRevision) { produceState<com.huangder.lumibooks.util.epub.BookRenderSession?>(
        initialValue = null,
        bookId,
        supportsBookLayout
    ) {
        value = if (supportsBookLayout) {
            withContext(Dispatchers.IO) { viewModel.getRenderSession() }
        } else {
            null
        }
    } }
    val epubSession = epubSessionState.value
    // Explicit and remembered choices share the same one-shot visual navigation.
    LaunchedEffect(listeningResumeJumpRequest, readerActive, firstContentReported,
        uiState.isLoading, uiState.showEpubLayoutHint, uiState.showMobiLayoutHint,
        uiState.showTxtEncodingHint, isBookLayout, isMarkdownNative, isContinuousScrollMode,
        epubSession, readViewRef.value) {
        val position = listeningResumeJumpRequest ?: return@LaunchedEffect
        if (!viewModel.isListeningResumeJumpCurrent(position)) return@LaunchedEffect
        if (!readerActive || !firstContentReported || uiState.isLoading ||
            uiState.showEpubLayoutHint || uiState.showMobiLayoutHint || uiState.showTxtEncodingHint
        ) return@LaunchedEffect
        fun rememberReadingReturn() {
            // Reattaching a renderer can restart this effect while its jump is in flight.
            // Capture only once so the destination never replaces the original reading anchor.
            if (capturedListeningJump == position) return
            // Catching up a followed page after background keeps no stale "back to reading" chip.
            if (!viewModel.isListeningFollowCatchUp(position)) {
                linkReturnLocation = captureReaderLocation().copy(isListeningReadingReturn = true)
                linkReturnToken++
            }
            capturedListeningJump = position
        }
        when {
            isBookLayout || isMarkdownNative -> {
                if (isBookLayout && epubSession == null) return@LaunchedEffect
                if (capturedListeningJump == position) return@LaunchedEffect
                val json = if (isMarkdownNative) {
                    markdownListeningLocator(position.characterOffset)
                } else withContext(Dispatchers.IO) {
                    createEpubListeningLocator(epubSession, position.chapterIndex, position.characterOffset)
                }
                if (!viewModel.isListeningResumeJumpCurrent(position)) return@LaunchedEffect
                rememberReadingReturn()
                navigateEpub(EpubNavigationOrigin.LISTENING_RESUME, position.chapterIndex,
                    json?.let { EpubNavigationDestination.Locator(it) }
                        ?: EpubNavigationDestination.Page(position.pageIndex), true)
                return@LaunchedEffect
            }
            isContinuousScrollMode -> {
                rememberReadingReturn()
                continuousScrollRequests.value = ContinuousScrollRequest(
                    chapterIndex = position.chapterIndex, characterOffset = position.characterOffset,
                    origin = TtsPageChangeOrigin.LAYOUT)
            }
            else -> {
                val readView = readViewRef.value ?: return@LaunchedEffect
                rememberReadingReturn()
                readView.jumpToCharacter(position.chapterIndex, position.characterOffset, TtsPageChangeOrigin.LAYOUT)
            }
        }
        viewModel.completeListeningResumeJump(position)
    }
    val preparedEpubFont by produceState<PreparedEpubReaderFont?>(
        initialValue = null,
        isBookLayout,
        uiState.fontType,
        uiState.customFontPath
    ) {
        value = if (isBookLayout) {
            PreparedEpubReaderFont(uiState.fontType, uiState.customFontPath,
                prepareEpubReaderFontPath(context.applicationContext, uiState.fontType, uiState.customFontPath))
        } else {
            null
        }
    }
    val epubFontReady = preparedEpubFont?.let {
        it.fontType == uiState.fontType && it.customFontPath == uiState.customFontPath
    } == true
    val epubFontFilePath = preparedEpubFont?.resolvedPath
    var epubInitialFontReady by remember(bookId, isBookLayout) { mutableStateOf(false) }
    SideEffect { if (epubFontReady) epubInitialFontReady = true }
    val continuousTypeface = remember(
        isBookLayout,
        uiState.fontType,
        uiState.customFontPath,
        uiState.bodyFontWeight
    ) {
        if (isBookLayout && uiState.book?.format?.name != "MARKDOWN") com.huangder.lumibooks.ui.reader.engine.ResolvedReaderTypeface(
            android.graphics.Typeface.DEFAULT, false) else resolveReaderTypeface(
            context = context,
            fontType = uiState.fontType,
            customFontPath = uiState.customFontPath,
            weight = uiState.bodyFontWeight
        )
    }
    val scrollPaginationIdentity = viewModel.paginationContentIdentity()
    LaunchedEffect(nativeContinuousViewport, readerRootSize.value, rendererPageKey,
        scrollPaginationIdentity, effectiveBionicReadingEnabled, uiState.paragraphSpacing,
        uiState.firstLineIndent, uiState.chineseMode, uiState.textAlignment, uiState.chapterCount,
        uiState.twoPageSpreadEnabled, useWideLayout, epubLayoutPreviewActive) {
        val size = readerRootSize.value
        if (!nativeContinuousViewport || size.width <= 0 || size.height <= 0 || epubLayoutPreviewActive) return@LaunchedEffect
        configureScrollPagination(context, viewModel.pageLayoutEngine, uiState, size.width, size.height,
            scrollPaginationIdentity, effectiveBionicReadingEnabled, uiState.twoPageSpreadEnabled && useWideLayout)
    }
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !eInkMode
    val readerGlassContentScrim = if (isBookLayout && uiState.book?.format?.name != "MARKDOWN") {
        // Compose cannot reliably sample a WebView into the liquid-glass backdrop. Use a
        // restrained contrast tint so the complete capsule remains visible over book CSS.
        if (ColorUtils.calculateLuminance(menuBgColorInt) < 0.4) {
            Color.White.copy(alpha = 0.10f)
        } else {
            Color.Black.copy(alpha = 0.10f)
        }
    } else {
        menuBgColor.copy(alpha = 0.18f)
    }
    val glassSamplingQuality = com.huangder.lumibooks.ui.theme.LocalLiquidGlassSamplingQuality.current
    val readerGlassBackdrop = rememberLayerBackdrop(onDraw = {
        // The lens must sample the paper as well as the transparent reader content.
        drawRect(composeBgColor)
        drawContent()
    })
    val nativeGlassReader = isBookLayout && !isMarkdownNative
    var nativeGlassProvider by remember(bookId) {
        mutableStateOf<com.huangder.lumibooks.ui.components.GlassSnapshotProvider?>(null)
    }
    val glassView = androidx.compose.ui.platform.LocalView.current
    val glassConfiguration = LocalConfiguration.current
    val freezeGlass = isAnySheetOpen || uiState.isMenuVisible || selectionState != null
    val nativeGlassSnapshot = com.huangder.lumibooks.ui.components.rememberGlassSnapshot(
        enabled = isLiquidGlass && nativeGlassReader && uiState.pageReady && !uiState.isLoading,
        identity = listOf(bookId, uiState.currentChapterIndex, uiState.currentPageIndex,
            glassConfiguration.screenWidthDp, glassConfiguration.screenHeightDp,
            renderingTheme, readerBackgroundColorInt, nativeGlassProvider),
        frozen = freezeGlass
    ) {
        nativeGlassProvider?.invoke(glassSamplingQuality) ?: if (!freezeGlass) {
            com.huangder.lumibooks.ui.components.captureWindowGlassBackdrop(glassView, glassSamplingQuality)
        } else null
    }
    // Keep the newest settled page for the next hero opening. Only an unobstructed, static page
    // qualifies: the next opening shows it until the live reader takes over underneath.
    // Each entry names a reason the page is not a clean, static page right now. Small corner
    // chips (listening resume, link return) may stay in the picture: the live reader draws the
    // same chip at handoff, and a pending listening offer can outlive every visible frame.
    val openingPageBlockers = buildList {
        if (!readerActive) add("inactive")
        if (!firstContentReported) add("firstContent")
        if (!uiState.pageReady) add("pageNotReady")
        if (uiState.isLoading) add("loading")
        if (uiState.error != null || epubRenderFailure != null) add("error")
        if (uiState.pendingReaderPosition != null) add("pendingPosition")
        if (uiState.pendingPageFraction > 0f) add("pendingFraction")
        if (uiState.isMenuVisible) add("menu")
        if (isAnySheetOpen) add("sheet")
        if (selectionState != null || isSelectionDragging) add("selection")
        if (footnoteBubble != null || renderedFootnote != null) add("footnote")
        if (epubNavigationRequest != null) add("navigation")
        if (bookmarkPullActive) add("bookmarkPull")
        if (searchResults.selectedIndex >= 0) add("search")
        if (ttsStartPrompt != null) add("ttsPrompt")
        if (ttsSessionActive) add("tts")
        if (autoReadingActive) add("autoReading")
        if (effectiveLineGuide) add("lineGuide")
        if (isContinuousScrollMode) add("scroll")
        if (uiState.isEpubChapterHandoffInProgress) add("handoff")
        if (uiState.showEpubLayoutHint || uiState.showMobiLayoutHint || uiState.showTxtEncodingHint) add("hint")
        if (uiState.epubComicPreparing || uiState.epubComicConfirmation || uiState.epubComicError != null) {
            add("comic")
        }
    }
    val openingPageUnobstructed = openingPageBlockers.isEmpty()
    ReaderOpeningSnapshotCapture(
        enabled = openingPageUnobstructed && backgroundPreparationEnabled && !exitRequested,
        unobstructed = openingPageUnobstructed,
        blockedReason = (openingPageBlockers +
            listOfNotNull("background".takeUnless { backgroundPreparationEnabled },
                "exit".takeIf { exitRequested })).joinToString("+"),
        position = uiState.openingPosition(),
        identity = listOf(uiState.openingPosition(),
            rendererPageKey, renderingTheme, readerBackgroundColorInt, nightDisplay, isCurrentPageBookmarked,
            renderedNotes.map { it.id to it.updatedAt }, highlightRules,
            glassConfiguration.screenWidthDp, glassConfiguration.screenHeightDp)
    )
    LaunchedEffect(bookId, uiState.currentChapterIndex, uiState.contentRevision, uiState.renderMode,
        uiState.pageReady, readerActive, firstContentReported, backgroundPreparationEnabled) {
        if (readerActive && firstContentReported && backgroundPreparationEnabled && uiState.pageReady &&
            uiState.renderMode == EpubRenderMode.BOOK_LAYOUT) {
            val chapter = uiState.currentChapterIndex
            val revision = uiState.contentRevision
            delay(240)
            viewModel.keepOpeningWebChapter(chapter, revision)
        }
    }
    val liveReaderGlassBackdrop = readerGlassBackdrop.takeIf { isLiquidGlass && !nativeGlassReader }
    val activeReaderGlassBackdrop: Backdrop? = if (nativeGlassReader) nativeGlassSnapshot.backdrop else liveReaderGlassBackdrop
    val forceNativeGlassFallback = nativeGlassReader && activeReaderGlassBackdrop == null
    // NavHost keeps the outgoing reader composed during pop animations; it must not
    // overwrite the home screen's system-bar style after navigation has switched.
    if (readerActive) {
        ReaderSystemBarStyle(
            backgroundColor = composeBgColor,
            useDarkIcons = ColorUtils.calculateLuminance(customBackgroundThemeColorInt) >= 0.42
        )
    }

    // Declare these slots outside the glass hosts so their generated Compose lambdas
    // do not capture all the reader state in one method. ART rejected that release DEX.
    val readerPage: @Composable () -> Unit = {
        // Canvas 引擎（阅读器排版）的注释气泡：进出动画（180ms 进入 / 140ms 退出，见动效规范 7.1）
        LaunchedEffect(footnoteBubble) {
            if (footnoteBubble != null) {
                renderedFootnote = footnoteBubble
                if (motionEnabled) {
                    footnoteProgress.snapTo(0f)
                    footnoteProgress.animateTo(
                        1f,
                        tween(LumiMotion.MenuEnterMillis, easing = AppEasing.Decelerate)
                    )
                } else {
                    footnoteProgress.snapTo(1f)
                }
            } else if (renderedFootnote != null) {
                if (motionEnabled) {
                    footnoteProgress.animateTo(
                        0f,
                        tween(LumiMotion.MenuExitMillis, easing = AppEasing.Accelerate)
                    )
                } else {
                    footnoteProgress.snapTo(0f)
                }
                renderedFootnote = null
            }
        }
        // 章节切换时关闭注释气泡（分页翻页与菜单在各自回调中关闭）
        LaunchedEffect(uiState.currentChapterIndex, uiState.renderMode, renderedContinuousScrollMode) {
            footnoteBubble = null
        }
        // 原排版点按/长按都要用整章文本匹配笔记；提前在后台解码，避免点按时卡住主线程。
        LaunchedEffect(uiState.currentChapterIndex, uiState.renderMode, uiState.contentRevision, backgroundPreparationEnabled) {
            if (backgroundPreparationEnabled && uiState.renderMode == EpubRenderMode.BOOK_LAYOUT) {
                viewModel.prewarmSelectionChapterText(uiState.currentChapterIndex)
            }
        }
        // Derived flags: the animations below run in the layer, so their frames must not
        // recompose the whole reader page.
        val modeTransitionActive = remember(readerModeTransitionProgress) {
            androidx.compose.runtime.derivedStateOf { readerModeTransitionProgress.value < 0.999f }
        }.value
        val imagePreviewBlurAllowed = !eInkMode && !LocalReduceTransparency.current
        val imagePreviewBlurActive = remember(readerImagePreviewProgress, imagePreviewBlurAllowed) {
            androidx.compose.runtime.derivedStateOf {
                imagePreviewBlurAllowed && readerImagePreviewProgress.value > 0.001f
            }
        }.value
        val imagePreviewBlur = remember { com.huangder.lumibooks.ui.animation.QuantizedBlur() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = bookmarkContentOffsetPx
                    // Once the finish page fully covers the book, skip drawing the reader below it.
                    alpha = if (finishPageCovering) 0f else 1f
                }
                .then(
                    if (modeTransitionActive) {
                        Modifier.graphicsLayer {
                            val progress = readerModeTransitionProgress.value
                            alpha = progress
                            val scale = 0.96f + (0.04f * progress)
                            scaleX = scale
                            scaleY = scale
                        }
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (imagePreviewBlurActive) {
                        // Same clamp-and-clip result as Modifier.blur, resolved per frame in the layer.
                        Modifier.graphicsLayer {
                            val effect = imagePreviewBlur.at((12f * readerImagePreviewProgress.value).dp.toPx())
                            renderEffect = effect
                            clip = effect != null
                        }
                    } else {
                        Modifier
                    }
                )
                // Keep the reader capture layer mounted for the whole Canvas/TXT session.
                // Mounting it only after a dialog opens leaves the first glass frame with
                // the app-level theme backdrop, so encoding and TXT TOC dialogs can sample
                // the hidden theme instead of the page that is actually being read.
                .then(
                    liveReaderGlassBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier
                )
        ) {
            // ── 新 Canvas 引擎（TXT/EPUB） ──
            val activeEpubSession = epubSession
            val markdownSource = viewModel.getMarkdownBlockSource()
            if (uiState.book?.format?.name == "MARKDOWN" && markdownSource != null) {
                // Native offsets refer to visible Markdown text, not the old DOM/source positions.
                val markdownNotes = remember(readerNotes, currentRulePreviewNotes, knownHighlightRuleIds, activeHighlightPalette) {
                    readerNotes.filterNot { it.isGeneratedByHighlightRule && it.sourceRuleId in knownHighlightRuleIds }
                        .map { it.copy(color = resolveReaderHighlightColor(it.color)) } + currentRulePreviewNotes
                }
                MarkdownNativeReader(
                    source = markdownSource, state = uiState, typeface = continuousTypeface.typeface,
                    color = readerTextColorInt, paperColor = readerBackgroundColorInt, dark = nightDisplay,
                    continuous = true,
                    navigation = epubNavigationRequest, notes = markdownNotes, ttsSentence = ttsCurrentSentence,
                    ttsHighlightStyle = ttsHighlightStyle,
                    selectionClearToken = epubSelectionClearToken,
                    onPage = { page, count, locator ->
                        viewModel.onEpubPageReady(page, count, locator, epubNavigationRequest?.origin.toTtsPageChangeOrigin())
                    },
                    onPageIndex = { starts ->
                        rendererBookPages = if (starts.isEmpty()) ReaderBookPages(chapterCounts = listOf(null))
                            else rendererBookPages.withChapter(0, starts.size, starts)
                    },
                    onManualNavigation = ::beginManualReaderBrowsing,
                    onManualScrollSettled = { viewModel.onListeningReaderBrowseSettled() },
                    onVisibleCharacters = { continuousVisibleCharacters.value = it },
                    ttsFollowEnabled = ttsAutoFollowEnabled && ttsCurrentSentence != ttsManualResumeSentence,
                    onSelection = { selection ->
                        val overlapping = findOverlappingNotes(readerNotes, 0, selection.startPosition, selection.endPosition, "highlight")
                        selectionState = SelectionState(
                            chapterIndex = 0, pageInChapter = uiState.currentPageIndex,
                            charStart = selection.startPosition, charEnd = selection.endPosition,
                            selectedText = selection.text, touchX = selection.centerX, touchY = selection.centerY,
                            annotationOnly = selection.annotationOnly,
                            overlappingHighlights = overlapping,
                            overlappingUnderlines = findOverlappingNotes(readerNotes, 0, selection.startPosition, selection.endPosition, "underline"),
                            selTopY = selection.top, selBottomY = selection.bottom,
                            selStartX = selection.left, selEndX = selection.right,
                            startLocatorJson = selection.startLocatorJson, endLocatorJson = selection.endLocatorJson)
                        isSelectionDragging = false
                    },
                    onNoteMarker = { noteText, anchorWindowX, anchorWindowY ->
                        footnoteBubble = ReaderFootnoteBubble(
                            text = "",
                            entries = markerEntries(noteText, latestMarkerNotes.value),
                            anchorWindowX = anchorWindowX,
                            anchorWindowY = anchorWindowY
                        )
                    },
                    onLink = { href ->
                        if (isExternalBookLink(href)) pendingExternalLink = href
                        else {
                            linkReturnLocation = captureReaderLocation()
                            linkReturnToken++
                            navigateEpub(EpubNavigationOrigin.INTERNAL_LINK, 0,
                                EpubNavigationDestination.Fragment(href.removePrefix("#")), false)
                        }
                    },
                    onMenu = { if (selectionState != null) dismissSelectionMenu() else viewModel.toggleMenu() },
                    onSelectionCleared = { dismissSelectionMenu() },
                    onSelectionDragging = { isSelectionDragging = it },
                    onNavigation = { result ->
                        val request = epubNavigationRequest
                        if (request?.operationId == result.operationId) {
                            if (request.origin == EpubNavigationOrigin.LISTENING_RESUME) {
                                if (result is EpubNavigationResult.Committed) {
                                    capturedListeningJump?.let(viewModel::completeListeningResumeJump)
                                } else {
                                    clearCancelledEpubNavigation(request)
                                }
                            } else if (request.origin == EpubNavigationOrigin.TTS) {
                                if (result is EpubNavigationResult.Committed) {
                                    pendingEpubTtsAnchor?.let(viewModel::acknowledgeTtsPageTurnRequest)
                                }
                                pendingEpubTtsAnchor = null
                            }
                            epubNavigationRequest = null
                            epubSearchRequest = null
                            epubLocatorRequest = null
                            epubPageRequest = null
                            epubPendingFragment = null
                        }
                    },
                    onTurnReady = { handler -> epubPageTurnHandler = handler?.let { turn -> { direction -> turn(direction); true } } },
                    onTextReady = { epubPageTextProvider = it },
                    onPaginationReady = viewModel::onMarkdownPaginationReady,
                    onError = viewModel::onMarkdownRenderError,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (isBookLayout) {
                // Mount with the real font configuration so the first page is not laid out twice.
                if (activeEpubSession != null && (epubFontReady || epubInitialFontReady)) {
                androidx.compose.runtime.key(epubRetryToken) {
                EpubWebViewReader(
                    onNoteMarker = { ids, x, y ->
                        val entries = markerEntries(ids, storedNotes)
                        if (entries.isNotEmpty()) footnoteBubble = ReaderFootnoteBubble("", entries, x, y)
                    },
                    session = activeEpubSession,
                    twoPageSpread = bookLayoutSpreadEligible,
                    orientationSpreadEnabled = uiState.twoPageSpreadEnabled && !eInkMode,
                    onSpreadChanged = { originalSpreadState = it },
                    onFocusedPageChanged = { page ->
                        originalSpreadState = originalSpreadState?.copy(focused = page)
                        viewModel.onEpubPageCommitted(page.target.chapterIndex, page.target.pageIndex,
                            page.pageCount, page.locatorJson,
                            epubNavigationRequest?.origin.toTtsPageChangeOrigin()
                                ?: viewModel.ttsPageChangeOriginFor(page.target.chapterIndex, page.target.pageIndex))
                    },
                    layoutPreviewActive = epubLayoutPreviewActive,
                    backgroundPaginationRequested = originalTypographyChanged && readerActive &&
                        rendererBookPages.totalPages == null && epubNavigationRequest == null,
                    isChapterIndexed = { chapter -> rendererBookPages.chapterCounts.getOrNull(chapter) != null },
                    onGlassSnapshotProviderReady = { nativeGlassProvider = it },
                    imageAdjustments = uiState.imageAdjustments.forDisplay(eInkMode),
                    chapterIndex = uiState.currentChapterIndex,
                    fontSizeSp = uiState.fontSize,
                    letterSpacingDp = uiState.letterSpacing,
                    textSpacing = EpubTextSpacing(
                        uiState.lineHeight, activeThemeSettings.publisherParagraphSpacingOverride, uiState.firstLineIndent,
                        glossBandDp = foreignGlossStyle.bandPx / density.density,
                        pageBottomAligned = uiState.pageBottomAligned
                    ),
                    fontType = preparedEpubFont?.fontType ?: uiState.fontType,
                    fontFilePath = epubFontFilePath,
                    customFonts = uiState.customFonts,
                    bodyFontWeight = uiState.bodyFontWeight,
                    textColorOverride = effectiveReaderTextColor,
                    theme = renderingTheme,
                    coverBackgroundColor = coverEdgeColor,
                    readerBackgroundColorOverride = if (publisherPaintSuiteActive) {
                        // 只作为翻页快照/透明页的兜底纸色；文档层不会铺这个底色。
                        publisherFallbackPaperColor
                    } else if (selectedCustomBackground != null) {
                        readerBackgroundColorInt
                    } else {
                        null
                    },
                    readerBackgroundImagePath = readerBackgroundImagePath,
                    readerBackgroundImageOpacity = uiState.readerBackgroundImageOpacity,
                    readerBackgroundImageBlurDp = readerBackgroundImageBlurDp,
                    autoTextColor = if (publisherPaintSuiteActive) {
                        null
                    } else if (selectedCustomBackground != null) {
                        automaticReaderTextColorInt
                    } else {
                        null
                    },
                    textAlignment = uiState.textAlignment,
                    preservePublisherBackground = effectivePreserveEpubBackground,
                    imagePageCrop = uiState.pageImageCrop,
                    publisherPaintOnly = publisherPaintSuiteActive,
                    bionicReadingEnabled = effectiveBionicReadingEnabled,
                    chineseMode = uiState.chineseMode,
                    punctuationWidth = uiState.punctuationWidth,
                    restoreLocatorJson = uiState.epubLocatorJson,
                    restoreProgression = uiState.pendingPageFraction,
                    restoreProgressionInclusive =
                        uiState.pendingPageFractionSemantics ==
                            ReaderPageFractionSemantics.INCLUSIVE_PAGE_END,
                    initialFragment = epubPendingFragment,
                    continuousScroll = isBookLayoutContinuousScroll,
                    autoScrollRunning = autoReadingActive && !autoReadingPaused && !uiState.isMenuVisible && !isAnySheetOpen && selectionState == null && isBookLayoutContinuousScroll,
                    autoScrollSpeed = uiState.autoReadingSpeed,
                    onAutoScrollEnd = ::onAutoReadingEnd,
                    onStopAutoScrollReady = { stopEpubAutoScroll.value = it },
                    pageTransition = if (isBookLayoutContinuousScroll) "none" else effectivePageTransition,
                    pageTransitionDurationMs = VisualMotion.durationMillis(
                        uiState.pageAnimationSettings.durationFor(effectivePageTransition)
                    ),
                    marginTopDp = uiState.marginTopDp,
                    marginRightDp = uiState.marginRightDp,
                    marginBottomDp = uiState.marginBottomDp,
                    marginLeftDp = uiState.marginLeftDp,
                    edgeTapMode = uiState.readerEdgeTapMode,
                    longPressSelectionRange = uiState.longPressSelectionRange,
                    annotationStyle = uiState.annotationStyle,
                    notes = savedEpubNotes,
                    highlightRules = highlightRules,
                    ruleHighlightsRevision = uiState.contentRevision,
                    loadRuleHighlights = viewModel::highlightRulePreviewNotes,
                    ttsCurrentSentence = ttsCurrentSentence,
                    ttsHighlight = TtsHighlightAppearance.onPaper(readerBackgroundColorInt, ttsHighlightStyle),
                    ttsFollowEnabled = ttsAutoFollowEnabled,
                    ttsManualResumeSentence = ttsManualResumeSentence,
                    ttsViewportGeneration = manualListeningBrowse?.generation,
                    onTtsVisibility = { generation, sentence, visible ->
                        if (viewModel.manualListeningBrowse.value?.generation == generation) {
                            epubTtsVisibility = sentence to visible
                        }
                    },
                    searchRequest = epubSearchRequest,
                    onManualScrollStarted = {
                        beginManualReaderBrowsing()
                        if (epubNavigationRequest?.origin == EpubNavigationOrigin.TTS) {
                            epubNavigationRequest = null
                        }
                    },
                    onManualScrollSettled = { chapter, offset ->
                        if (epubScrollBrowseChapter == chapter) {
                            epubScrollBrowseChapter = null
                            epubScrollBrowseAnchor = offset?.let { chapter to it }
                            viewModel.onListeningReaderBrowseSettled()
                        }
                    },
                    locatorRequest = epubLocatorRequest,
                    pageRequest = epubPageRequest,
                    navigationRequest = epubNavigationRequest.takeIf {
                        usesTransactionalEpubNavigation
                    },
                    bookFormat = uiState.book?.format?.name ?: "EPUB",
                    selectionClearToken = epubSelectionClearToken,
                    dictionarySelection = epubDictionarySelection,
                    selectionMenuVisible = selectionState != null && !isSelectionDragging,
                    bookmarkPullEnabled = bookmarkPullEnabled,
                    onPageTextProviderReady = { epubPageTextProvider = it },
                    onPageTurnHandlerReady = { epubPageTurnHandler = it },
                    paginationContentIdentity = viewModel.paginationContentIdentity(),
                    onPaginationConfigured = setOriginalPaginationSignature,
                    onPageCountConfirmed = { signature, chapter, count ->
                        if (signature == originalPaginationSignature) {
                            rendererBookPages = rendererBookPages.withChapter(chapter, count)
                        }
                    },
                    onPageChanged = { chapterIndex, pageIndex, pageCount, locatorJson ->
                        val directJump = if (epubNavigationRequest == null) {
                            epubLocatorRequest?.chapterIndex == chapterIndex || epubPageRequest?.chapterIndex == chapterIndex
                        } else false
                        val directResume = capturedListeningJump?.takeIf {
                            directJump && it.chapterIndex == chapterIndex && viewModel.isListeningResumeJumpCurrent(it)
                        }
                        val directTtsAnchor = pendingEpubTtsAnchor?.takeIf {
                            directJump && it.location.chapterIndex == chapterIndex &&
                                viewModel.isTtsPageTurnRequestActive(it)
                        }
                        val pageOrigin = epubNavigationRequest?.origin.toTtsPageChangeOrigin() ?: when {
                            directResume != null -> TtsPageChangeOrigin.LAYOUT
                            directTtsAnchor != null -> TtsPageChangeOrigin.TTS_FOLLOW
                            else -> viewModel.ttsPageChangeOriginFor(chapterIndex, pageIndex)
                        }
                        if (isBookLayoutContinuousScroll) {
                            val count = runCatching { org.json.JSONObject(locatorJson ?: "{}")
                                .optInt("numberingPageCount", 0) }.getOrDefault(0)
                            if (count > 0) rendererBookPages = rendererBookPages.withChapter(chapterIndex, count)
                        }
                        // A page turn invalidates both the custom menu and the
                        // WebView's native selection. Clear them at commit time so
                        // a menu from the previous page cannot linger over the new one.
                        if (selectionState != null || isSelectionDragging || epubDictionarySelection != null) {
                            dismissSelectionMenu()
                        } else {
                            clearActiveTextSelection()
                        }
                        val manualNavigation = epubManualNavigationPending
                        epubManualNavigationPending = false
                        val browseFrom = epubBrowseFromPage
                        epubBrowseFromPage = null
                        val committedPage = originalSpreadState?.first?.target?.takeIf { bookLayoutSpreadEligible }
                            ?.let { it.chapterIndex to it.pageIndex } ?: (chapterIndex to pageIndex)
                        val userPageTurn = browseFrom != null && browseFrom != committedPage &&
                            (epubNavigationRequest == null || epubNavigationRequest?.origin == EpubNavigationOrigin.PAGE_TURN) &&
                            pageOrigin == TtsPageChangeOrigin.USER
                        if (userPageTurn) {
                            viewModel.onListeningReaderBrowseStarted(recordUse = false)
                        }
                        if (manualNavigation &&
                            pageOrigin == TtsPageChangeOrigin.USER) {
                            rememberTtsReturnLocation(chapterIndex, pageIndex, locatorJson)
                        } else {
                            lastVisibleReaderLocation = captureReaderLocation(chapterIndex, pageIndex, locatorJson)
                        }
                        viewModel.onEpubPageCommitted(
                            chapterIndex,
                            pageIndex,
                            pageCount,
                            locatorJson,
                            pageOrigin
                        )
                        directResume?.let(viewModel::completeListeningResumeJump)
                        if (directTtsAnchor != null) {
                            viewModel.acknowledgeTtsPageTurnRequest(directTtsAnchor)
                            pendingEpubTtsAnchor = null
                        }
                        if (userPageTurn || isBookLayoutContinuousScroll &&
                            epubScrollBrowseChapter?.let { it != chapterIndex } == true
                        ) {
                            epubScrollBrowseChapter = null
                            if (isBookLayoutContinuousScroll) {
                                epubScrollBrowseAnchor = readerLocatorCharacter(locatorJson)?.let { chapterIndex to it }
                            }
                            viewModel.onListeningReaderBrowseSettled()
                        }
                        epubPageRequest?.let { request ->
                            val expectedPage = request.chapterFraction?.let { fraction ->
                                pageIndexForChapterFraction(fraction, pageCount)
                            } ?: request.pageIndex
                            if (request.chapterIndex == chapterIndex &&
                                expectedPage == pageIndex
                            ) {
                                epubPageRequest = null
                            }
                        }
                        if (epubLocatorRequest?.chapterIndex == chapterIndex) {
                            epubLocatorRequest = null
                        }
                        epubPendingFragment = null
                    },
                    onBookmarkPullStart = { latestBookmarkPullStart.value() },
                    onBookmarkPullProgress = { distancePx, armed ->
                        latestBookmarkPullProgress.value(distancePx, armed)
                    },
                    onBookmarkPullFinished = { commit ->
                        latestBookmarkPullFinished.value(commit)
                    },
                    onCenterTap = {
                        if (selectionState != null) dismissSelectionMenu() else viewModel.toggleMenu()
                    },
                    onSelectionMenuDismiss = {
                        dismissSelectionMenu()
                    },
                    onImagePreviewOpen = viewModel::hideMenu,
                    onBookEnd = openFinishPage,
                    onBookEndPull = onFinishPull,
                    onBookEndPullEnd = onFinishPullEnd,
                    onChapterTurn = { direction ->
                        if (selectionState != null || isSelectionDragging || epubDictionarySelection != null) {
                            dismissSelectionMenu()
                        } else {
                            clearActiveTextSelection()
                        }
                        epubSearchRequest = null
                        epubLocatorRequest = null
                        epubPageRequest = null
                        run {
                            val targetChapter = uiState.currentChapterIndex + direction
                            if (direction > 0 && targetChapter >= uiState.chapterCount) openFinishPage()
                            if (targetChapter !in 0 until uiState.chapterCount) return@EpubWebViewReader
                            navigateEpub(
                                EpubNavigationOrigin.PAGE_TURN,
                                targetChapter,
                                EpubNavigationDestination.Page(
                                    if (direction < 0) Int.MAX_VALUE else 0
                                ),
                                !isBookLayoutContinuousScroll
                            )
                        }
                    },
                    onInternalLink = { targetChapter, fragment ->
                        // 书内链接跳转前捕获来源位置，用于左上角“返回到刚才页”按钮
                        val source = captureReaderLocation()
                        epubSearchRequest = null
                        epubLocatorRequest = null
                        epubPageRequest = null
                        linkReturnLocation = source
                        linkReturnToken += 1
                        navigateEpub(
                            EpubNavigationOrigin.INTERNAL_LINK,
                            targetChapter,
                            fragment?.takeIf { it.isNotBlank() }?.let {
                                EpubNavigationDestination.Fragment(it)
                            } ?: EpubNavigationDestination.ChapterStart,
                            true
                        )
                    },
                    onExternalLink = { href ->
                        if (isExternalBookLink(href)) pendingExternalLink = href
                    },
                    onSelection = { selection ->
                        if (selection.text.isNotBlank()) {
                            val selectionChapter = selection.chapterIndex ?: uiState.currentChapterIndex
                            val selectionPage = selection.pageIndex ?: uiState.currentPageIndex
                            val isNewSelection = selectionState == null
                            val resolvedSelection = viewModel.resolveAnnotationSelection(
                                chapterIndex = selectionChapter,
                                startPosition = selection.startPosition,
                                endPosition = selection.endPosition,
                                selectedText = selection.text,
                                startLocatorJson = selection.startLocatorJson,
                                endLocatorJson = selection.endLocatorJson
                            ) ?: if (selection.annotationOnly &&
                                selection.endPosition > selection.startPosition
                            ) {
                                // Tapping a saved mark should still open its menu
                                // when the publisher changed whitespace or DOM paths
                                // and the quote resolver cannot reconstruct the range.
                                ResolvedHighlightRange(
                                    selection.startPosition,
                                    selection.endPosition
                                )
                            } else return@EpubWebViewReader
                            val overlapping = viewModel.findOverlappingReaderNotes(
                                chapterIndex = selectionChapter,
                                startPosition = selection.startPosition,
                                endPosition = selection.endPosition,
                                selectedText = selection.text,
                                startLocatorJson = selection.startLocatorJson,
                                endLocatorJson = selection.endLocatorJson
                            )
                            selectionState = SelectionState(
                                chapterIndex = selectionChapter,
                                pageInChapter = selectionPage,
                                charStart = resolvedSelection.start,
                                charEnd = resolvedSelection.end,
                                selectedText = selection.text,
                                touchX = selection.centerX,
                                touchY = selection.centerY,
                                overlappingHighlights = overlapping.filter { it.type != "underline" },
                                overlappingUnderlines = overlapping.filter { it.type == "underline" },
                                selTopY = selection.top,
                                selBottomY = selection.bottom,
                                selStartX = selection.left,
                                selEndX = selection.right,
                                annotationOnly = selection.annotationOnly,
                                startLocatorJson = selection.startLocatorJson,
                                endLocatorJson = selection.endLocatorJson
                            )
                            if (isNewSelection) menuReappearKey++
                        }
                    },
                    onSelectionCleared = {
                        if (epubDictionarySelection == null) {
                            selectionState = null
                        }
                    },
                    onSearchResolved = { token, found ->
                        val request = epubSearchRequest
                        if (request?.token == token &&
                            request.chapterIndex == uiState.currentChapterIndex
                        ) {
                            epubSearchRequest = null
                            if (!found) {
                                Toast.makeText(
                                    context,
                                    R.string.epub_search_location_failed,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    onNavigationStage = { operationId, stage ->
                        if (epubNavigationRequest?.operationId == operationId) {
                            epubNavigationStage = stage
                        }
                    },
                    onNavigationResult = { result ->
                        val request = epubNavigationRequest
                        if (request?.operationId != result.operationId) {
                            return@EpubWebViewReader
                        }
                        when (result) {
                            is EpubNavigationResult.Committed -> {
                                if (request.origin == EpubNavigationOrigin.TTS) {
                                    pendingEpubTtsAnchor?.let(viewModel::acknowledgeTtsPageTurnRequest)
                                    pendingEpubTtsAnchor = null
                                } else if (request.origin == EpubNavigationOrigin.LISTENING_RESUME) {
                                    capturedListeningJump?.let(viewModel::completeListeningResumeJump)
                                }
                                epubNavigationRequest = null
                                failedEpubNavigation = null
                                epubRenderFailure = null
                                epubNavigationRetryCount = 0
                            }
                            is EpubNavigationResult.Cancelled -> {
                                clearCancelledEpubNavigation(request)
                            }
                            is EpubNavigationResult.Failed -> {
                                epubNavigationRequest = null
                                if (epubNavigationRetryCount == 0 && result.reason in setOf(
                                        EpubNavigationFailureReason.TIMEOUT,
                                        EpubNavigationFailureReason.DOCUMENT_ERROR,
                                        EpubNavigationFailureReason.HTTP_ERROR,
                                        EpubNavigationFailureReason.SCRIPT_NOT_READY,
                                        EpubNavigationFailureReason.SCRIPT_EXECUTION_ERROR)) {
                                    epubNavigationRetryCount = 1
                                    epubNavigationOperationId++
                                    epubNavigationRequest = request.copy(operationId = epubNavigationOperationId)
                                } else if (result.reason != EpubNavigationFailureReason.RENDERER_GONE) {
                                    failedEpubNavigation = request to result.reason
                                }
                            }
                        }
                    },
                    onRenderUnavailable = { failure ->
                        cancelActiveSearch()
                        epubSearchRequest = null
                        epubLocatorRequest = null
                        epubPageRequest = null
                        epubNavigationRequest = null
                        linkReturnLocation = null
                        epubRenderFailure = failure
                    },
                    modifier = Modifier.fillMaxSize()
                )
                }
                }
            } else if (uiState.useNewEngine && renderedContinuousScrollMode) {
                key(uiState.txtEditRevision) {
                ContinuousScrollReader(
                    chapterCount = uiState.chapterCount,
                    currentChapter = uiState.currentChapterIndex,
                    initialChapterFraction = uiState.pendingReaderPosition?.chapterFraction
                        ?: uiState.pendingPageFraction.takeIf { it > 0f }
                        ?: (uiState.currentPageIndex.toFloat() / uiState.totalPages.coerceAtLeast(1)),
                    initialCharacterOffset = uiState.pendingReaderPosition?.characterOffset,
                    fontSize = uiState.fontSize,
                    lineHeight = uiState.lineHeight,
                    letterSpacingDp = uiState.letterSpacing,
                    textAlignment = uiState.textAlignment,
                    readerTypeface = continuousTypeface,
                    textColor = readerTextColorInt,
                    backgroundColor = readerBackgroundColorInt,
                    backgroundImagePath = readerBackgroundImagePath,
                    backgroundImageOpacity = uiState.readerBackgroundImageOpacity,
                    backgroundImageBlurDp = readerBackgroundImageBlurDp,
                    marginLeft = uiState.marginLeftDp,
                    marginRight = uiState.marginRightDp,
                    marginTop = uiState.marginTopDp,
                    marginBottom = uiState.marginBottomDp,
                    paragraphSpacing = uiState.paragraphSpacing,
                    paragraphSpacingOverridden = activeThemeSettings.publisherParagraphSpacingOverride != null,
                    firstLineIndent = uiState.firstLineIndent,
                    bionicReadingEnabled = effectiveBionicReadingEnabled,
                    lineGuideEnabled = effectiveLineGuide,
                    lineGuideDimLevel = uiState.lineGuideDimLevel,
                    glossStyle = foreignGlossStyle,
                    glossIndex = activeGlossIndex,
                    glossSpacingAnimating = glossSpacingAnimating,
                    autoScrollRunning = autoReadingActive && !autoReadingPaused && !uiState.isMenuVisible && !isAnySheetOpen && selectionState == null && !isBookLayout,
                    autoScrollSpeed = uiState.autoReadingSpeed,
                    onAutoScrollEnd = ::onAutoReadingEnd,
                    finishPage = { visible ->
                        BookFinishInlinePage(
                            bookId = bookId,
                            colors = BookFinishColors(Color(readerBackgroundColorInt), Color(readerTextColorInt)),
                            actions = finishPageActions,
                            dialogBackdrop = activeReaderGlassBackdrop,
                            visible = visible,
                            modifier = Modifier.fillMaxSize()
                        )
                    },
                    contentRevision = uiState.contentRevision,
                    loadChapterText = viewModel::getFrameworkDrawnChapterText,
                    loadChapterPreviewText = viewModel::getFrameworkDrawnChapterPreview,
                    onContentSizeChanged = { width, height ->
                        if (width > 0) viewModel.updateReaderContentWidth(width)
                        viewModel.updateReaderContentHeight(height)
                    },
                    notes = renderedNotes,
                    searchHighlight = continuousSearchHighlight,
                    scrollRequests = continuousScrollRequests,
                    onSearchHighlightFinished = { continuousSearchHighlight = null },
                    onMenuToggle = {
                        handleContinuousReaderSurfaceTap(
                            selectionMenuVisible = selectionState != null || isSelectionDragging,
                            dismissSelectionMenu = ::dismissSelectionMenu,
                            toggleReaderMenu = viewModel::toggleMenu
                        )
                    },
                    onNoteMarkerClick = { noteText, anchorWindowX, anchorWindowY ->
                        footnoteBubble = ReaderFootnoteBubble(
                            text = "",
                            entries = markerEntries(noteText, latestMarkerNotes.value),
                            anchorWindowX = anchorWindowX,
                            anchorWindowY = anchorWindowY
                        )
                    },
                    onLinkClick = { sourceChapterIndex, href, anchorWindowX, anchorWindowY ->
                        if (isExternalBookLink(href)) {
                            pendingExternalLink = href
                        } else {
                            linkNavigationJob?.cancel()
                            linkNavigationJob = scope.launch {
                                if (viewModel.isFootnoteHref(sourceChapterIndex, href)) {
                                    val noteText = viewModel.resolveFootnoteText(sourceChapterIndex, href)
                                    if (noteText != null) {
                                        footnoteBubble = ReaderFootnoteBubble(
                                            text = noteText,
                                            anchorWindowX = anchorWindowX,
                                            anchorWindowY = anchorWindowY
                                        )
                                        return@launch
                                    }
                                }
                                footnoteBubble = null
                                val target = viewModel.resolveBookLink(sourceChapterIndex, href)
                                    ?: return@launch
                                jumpToContinuousChapter(target.chapterIndex)
                            }
                        }
                    },
                    onImageLongPress = { chapterIndex, image ->
                        epubSessionState.value?.imageUrl(chapterIndex, image.source)?.let { source ->
                            showReaderImagePreview(
                                EpubImagePreviewRequest(
                                    source = source,
                                    altText = "",
                                    leftPx = image.leftPx,
                                    topPx = image.topPx,
                                    rightPx = image.rightPx,
                                    bottomPx = image.bottomPx,
                                    naturalWidth = image.naturalWidth,
                                    naturalHeight = image.naturalHeight
                                )
                            )
                        }
                    },
                    selectionController = continuousSelectionController,
                    onSelectionChanging = {
                        selectionState = null
                        isSelectionDragging = true
                    },
                    onSelectionCleared = {
                        selectionState = null
                        isSelectionDragging = false
                        resetSelectionSubmenus()
                    },
                    onSelection = { chapterIndex, selection ->
                        // 长按选中后菜单马上出现，这里主动收起放大镜，
                        // 否则放大镜会和菜单叠在一起（系统不保证把 ACTION_UP 送进来）。
                        readViewRef.value?.curPageView?.endSelectionMagnifier()
                        val overlappingHighlights = findOverlappingNotes(
                            readerNotes, chapterIndex, selection.start, selection.end, "highlight"
                        )
                        val overlappingUnderlines = findOverlappingNotes(
                            readerNotes, chapterIndex, selection.start, selection.end, "underline"
                        )
                        selectionState = SelectionState(
                            chapterIndex = chapterIndex,
                            pageInChapter = 0,
                            charStart = selection.start,
                            charEnd = selection.end,
                            selectedText = selection.selectedText,
                            touchX = selection.startX,
                            touchY = selection.topY,
                            overlappingHighlights = overlappingHighlights,
                            overlappingUnderlines = overlappingUnderlines,
                            selTopY = selection.topY,
                            selBottomY = selection.bottomY,
                            selStartX = selection.startX,
                            selEndX = selection.endX,
                            annotationOnly = selection.annotationOnly
                        )
                        isSelectionDragging = false
                        menuReappearKey++
                    },
                    onChapterVisible = { chapterIndex, chapterFraction, origin ->
                        val pageCount = viewModel.pageLayoutEngine.getChapterPageCount(chapterIndex)
                        val visibleCharacter = continuousReturnAnchor.value
                            ?.takeIf { it.chapter == chapterIndex }
                            ?.character
                        val visiblePage = readerScrollPageIndex(
                            nativeBookPages,
                            chapterIndex,
                            visibleCharacter,
                            chapterFraction
                        ) ?: if (pageCount > 0) {
                            (chapterFraction.coerceIn(0f, 0.9999f) * pageCount)
                                .toInt()
                                .coerceIn(0, pageCount - 1)
                        } else 0
                        if (origin == TtsPageChangeOrigin.USER) {
                            // The gesture already recorded its source. A late scroll callback
                            // must not supersede a newer listening command.
                            rememberTtsReturnLocation(chapterIndex, visiblePage, chapterFraction = chapterFraction)
                        } else {
                            lastVisibleReaderLocation = captureReaderLocation(chapterIndex, visiblePage,
                                chapterFraction = chapterFraction)
                        }
                        viewModel.onContinuousScrollPosition(
                            chapterIndex, chapterFraction, origin, visibleCharacter
                        )
                        if (origin == TtsPageChangeOrigin.USER) viewModel.onListeningReaderBrowseSettled()
                    },
                    onViewportAnchor = { anchor, position ->
                        continuousReturnAnchor.value = anchor
                        viewModel.onContinuousViewportAnchor(anchor, position)
                        viewModel.onNativeComicAnchor(anchor, uiState.contentRevision)
                    },
                    onVisibleCharacters = { continuousVisibleCharacters.value = it },
                    onRestoreComplete = { viewModel.completeContinuousRestore(uiState.txtEditRevision) },
                    onFirstContentDrawn = { continuousFirstContentDrawn = true },
                    onSentenceDoubleTap = { chapterIndex, characterOffset ->
                        viewModel.seekTtsToSentence(chapterIndex, characterOffset)
                    },
                    ttsSentenceJumpEnabled = ttsState.activeBookId == uiState.book?.id &&
                        ttsState.playbackState != TtsPlaybackState.IDLE,
                    chineseMode = uiState.chineseMode,
                    ttsCurrentSentence = ttsCurrentSentence,
                    ttsHighlightStyle = ttsHighlightStyle,
                    longPressSelectionRange = uiState.longPressSelectionRange,
                    annotationStyle = uiState.annotationStyle,
                    comicModeEnabled = uiState.comicModeEnabled,
                    ttsFollowEnabled = ttsAutoFollowEnabled,
                    ttsManualResumeSentence = ttsManualResumeSentence,
                    onManualScrollStarted = ::beginManualReaderBrowsing,
                    imageAdjustments = uiState.imageAdjustments.forDisplay(eInkMode),
                    bodyFontWeight = uiState.bodyFontWeight
                )
                }
            } else if (uiState.useNewEngine) {
            key(uiState.txtEditRevision) {
            AndroidView(
                factory = { ctx ->
                    ReadView(ctx, viewModel.pageLayoutEngine).apply {
                        slotManager.backgroundPreparationEnabled = backgroundPreparationEnabled
                        setCallbacks(object : ReadViewCallbacks {
                            override fun onReadingTouchStarted() = viewModel.onReadingInteraction()
                            override fun onVisiblePageTextChanged(chapterIndex: Int, offset: Int) {
                                viewModel.onVisiblePagedTextChanged(chapterIndex, offset)
                            }

                            override fun onPageChanged(
                                globalPage: Int,
                                chapterIndex: Int,
                                pageInChapter: Int,
                                chapterTotalPages: Int,
                                origin: TtsPageChangeOrigin
                            ) {
                                if (origin == TtsPageChangeOrigin.USER) {
                                    viewModel.onListeningReaderBrowseStarted(recordUse = false)
                                    rememberTtsReturnLocation(chapterIndex, pageInChapter)
                                } else {
                                    lastVisibleReaderLocation = captureReaderLocation(chapterIndex, pageInChapter)
                                }
                                // 翻页时关闭选择菜单（选区已随页面切换失效）
                                selectionState = null
                                isSelectionDragging = false
                                footnoteBubble = null
                                viewModel.onNewEnginePageChanged(
                                    globalPage, chapterIndex, pageInChapter, chapterTotalPages, origin,
                                    readViewRef.value?.getCurrentPageStartCharacterOffset()
                                )
                                if (origin == TtsPageChangeOrigin.USER) viewModel.onListeningReaderBrowseSettled()
                            }

                            override fun onSpreadPageChanged(
                                rightGlobalPage: Int,
                                rightChapterIndex: Int,
                                rightPageInChapter: Int,
                                rightChapterTotalPages: Int
                            ) {
                                viewModel.onSpreadPageChanged(
                                    rightGlobalPage,
                                    rightChapterIndex,
                                    rightPageInChapter,
                                    rightChapterTotalPages
                                )
                            }

                            override fun onMenuToggle() {
                                // 用户点击屏幕中心区域，关闭选择菜单
                                selectionState = null
                                isSelectionDragging = false
                                footnoteBubble = null
                                viewModel.toggleMenu()
                            }

                            override fun onSelectionMenuDismiss() {
                                dismissSelectionMenu()
                            }

                            override fun onForwardPastBookEnd() {
                                latestOpenFinishPage.value()
                            }

                            override fun onBookEndPull(distancePx: Float) = onFinishPull(distancePx)

                            override fun onBookEndPullEnd(cancelled: Boolean) = onFinishPullEnd(cancelled)

                            override fun onTtsSentenceDoubleTap(
                                chapterIndex: Int,
                                characterOffset: Int
                            ) {
                                viewModel.seekTtsToSentence(chapterIndex, characterOffset)
                            }

                            override fun onBookmarkPullStart() {
                                latestBookmarkPullStart.value()
                            }

                            override fun onBookmarkPullProgress(
                                distancePx: Float,
                                armed: Boolean
                            ) {
                                latestBookmarkPullProgress.value(distancePx, armed)
                            }

                            override fun onBookmarkPullFinished(commit: Boolean) {
                                latestBookmarkPullFinished.value(commit)
                            }

                            override fun onNoteMarkerClick(noteText: String, x: Float, y: Float) {
                                val view = readViewRef.value ?: return
                                val location = IntArray(2)
                                view.getLocationInWindow(location)
                                footnoteBubble = ReaderFootnoteBubble(
                                    text = "",
                                    entries = markerEntries(noteText, latestMarkerNotes.value),
                                    anchorWindowX = location[0] + x,
                                    anchorWindowY = location[1] + y
                                )
                            }

                            override fun onLinkClick(href: String, tapX: Float, tapY: Float) {
                                if (isExternalBookLink(href)) {
                                    pendingExternalLink = href
                                    return
                                }
                                val source = readViewRef.value?.getCurrentLocation()
                                    ?.let { captureReaderLocation(it.first, it.second) }
                                    ?: return
                                val anchorWindow = readViewRef.value?.let { view ->
                                    val location = IntArray(2)
                                    view.getLocationInWindow(location)
                                    Offset(location[0] + tapX, location[1] + tapY)
                                }

                                linkNavigationJob?.cancel()
                                linkNavigationJob = scope.launch {
                                    if (anchorWindow != null &&
                                        viewModel.isFootnoteHref(source.chapterIndex, href)
                                    ) {
                                        val noteText = viewModel.resolveFootnoteText(source.chapterIndex, href)
                                        if (noteText != null) {
                                            footnoteBubble = ReaderFootnoteBubble(
                                                text = noteText,
                                                anchorWindowX = anchorWindow.x,
                                                anchorWindowY = anchorWindow.y
                                            )
                                            return@launch
                                        }
                                    }
                                    footnoteBubble = null
                                    val target = viewModel.resolveBookLink(source.chapterIndex, href)
                                        ?: return@launch
                                    linkReturnLocation = source
                                    linkReturnToken += 1
                                    readViewRef.value?.jumpToCharacter(
                                        target.chapterIndex,
                                        target.characterOffset
                                    )
                                }
                            }

                            override fun onImageLongPress(chapterIndex: Int, image: ReaderImageHit) {
                                epubSessionState.value?.imageUrl(chapterIndex, image.source)?.let { source ->
                                    showReaderImagePreview(
                                        EpubImagePreviewRequest(
                                            source = source,
                                            altText = "",
                                            leftPx = image.leftPx,
                                            topPx = image.topPx,
                                            rightPx = image.rightPx,
                                            bottomPx = image.bottomPx,
                                            naturalWidth = image.naturalWidth,
                                            naturalHeight = image.naturalHeight
                                        )
                                    )
                                }
                            }

                            override fun onLoadingChanged(isLoading: Boolean) {}

                            override fun onSelectionStarted(sourceView: com.huangder.lumibooks.ui.reader.engine.PageContentView?) {
                                // 🔥 拖拽进行中时跳过：primary SpanWatcher 每次 span 变化都触发此回调，
                                // 若不 guard，会取消 dragHideRunnable（300ms 重弹计时器），导致菜单永不重弹
                                if (isSelectionDragging) return
                                selectionCrossPage = false
                                val info = readViewRef.value?.getSelectionInfo(sourceView)
                                    ?: return
                                selectionState = selectionStateForReaderInfo(readerNotes, info)
                                // 延迟注册拖拽检测 SpanWatcher
                                dragHideRunnable?.let { dragHandler.removeCallbacks(it) }
                                dragHandler.postDelayed({
                                    val tv = sourceView?.textView
                                    val sp = tv?.text as? Spannable ?: return@postDelayed
                                    dragWatcher?.let { old ->
                                        sp.getSpans(0, sp.length, SpanWatcher::class.java)
                                            .filter { it === old }
                                            .forEach { sp.removeSpan(it) }
                                    }
                                    val watcher = object : SpanWatcher {
                                        override fun onSpanChanged(s: Spannable, what: Any, ostart: Int, oend: Int, nstart: Int, nend: Int) {
                                            if (what !== Selection.SELECTION_START && what !== Selection.SELECTION_END) return
                                            // 🔥 移除 "if (selectionState == null) return" 保护：
                                            // 拖拽中第一次触发后 selectionState 被清空，后续每次 span 变化都会命中该保护
                                            // 导致防抖计时器无法在持续拖拽时正确重置
                                            if (selectionState != null) selectionState = null
                                            isSelectionDragging = true
                                            dragHideRunnable?.let { dragHandler.removeCallbacks(it) }
                                            val r = Runnable {
                                                val fresh = readViewRef.value?.getSelectionInfo(sourceView)
                                                if (fresh != null) {
                                                    selectionState = selectionStateForReaderInfo(readerNotes, fresh)
                                                    menuReappearKey++
                                                }
                                                isSelectionDragging = false
                                            }
                                            dragHideRunnable = r
                                            dragHandler.postDelayed(r, 300L)
                                        }
                                        override fun onSpanAdded(s: Spannable, what: Any, start: Int, end: Int) {}
                                        override fun onSpanRemoved(s: Spannable, what: Any, start: Int, end: Int) {}
                                    }
                                    dragWatcher = watcher
                                    sp.setSpan(watcher, 0, sp.length, Spannable.SPAN_INCLUSIVE_INCLUSIVE)
                                }, 100L)
                            }

                            override fun onReaderSelectionChanged(
                                info: com.huangder.lumibooks.ui.reader.engine.SelectionInfo
                            ) {
                                // 跨页自持选区：拖拽期间 ReadView 只在落地（松手/吸附）后回调，
                                // 因此这里直接刷新菜单状态并按新坐标重弹。
                                isSelectionDragging = false
                                selectionState = selectionStateForReaderInfo(readerNotes, info)
                                menuReappearKey++
                            }

                            override fun onReaderSelectionCrossPageExtended() {
                                // 已经翻到新页：提示改为「单击目标结尾以完成选择」
                                selectionCrossPage = true
                            }

                            override fun onReaderSelectionCleared() {
                                selectionState = null
                                isSelectionDragging = false
                                selectionCrossPage = false
                            }

                            override fun onReaderSelectionDragStarted() {
                                // 跨页选区手柄被重新抓住：先收起菜单，松手后按新坐标重弹。
                                selectionState = null
                                isSelectionDragging = true
                            }

                            override fun onSelectionAction(
                                action: String,
                                selectedText: String,
                                chapterIndex: Int,
                                startPosition: Int,
                                endPosition: Int,
                                pageStart: Int,
                                pageEnd: Int
                            ) {
                                when (action) {
                                    "highlight" -> {
                                        viewModel.addNote(
                                            selectedText = selectedText,
                                            noteText = "",
                                            chapterIndex = chapterIndex,
                                            startPosition = startPosition,
                                            endPosition = endPosition,
                                            color = readerHighlightColorReference(0, "highlight")
                                        )?.let { annotationTagState.quickTarget = it to false }
                                    }
                                    "note" -> {
                                        // 保存当前选区信息，打开笔记输入
                                        pendingSelection = PendingSelection(
                                            selectedText, chapterIndex, startPosition, endPosition
                                        )
                                        showNoteInput = true
                                    }
                                    "search" -> {
                                        showSearch = true
                                        searchQuery = selectedText
                                        submitSearch(selectedText)
                                    }
                                    "dismiss" -> {
                                        // 选区被清除 → 隐藏自定义菜单
                                        selectionState = null
                                    }
                                }
                            }
                        })
                        orientationContentProvider = viewModel::chapterTextForViewport
                        setContentProvider { chapterIndex ->
                            viewModel.getChapterText(
                                index = chapterIndex,
                                contentWidthPx = viewModel.pageLayoutEngine.visibleWidth,
                                contentHeightPx = viewModel.pageLayoutEngine.visibleHeight
                            )
                        }
                        readViewRef.value = this
                    }
                },
                update = { readView ->
                    val restoringTxtEdit = uiState.txtEditRevision > 0L &&
                        uiState.txtEditRevision == uiState.contentRevision
                    readView.slotManager.openingPageResolver = if ((!firstContentReported || restoringTxtEdit) && !isContinuousScrollMode &&
                        hasPendingReaderRestore(uiState.pendingReaderPosition, uiState.pendingPageFraction)
                    ) {
                        { layout -> uiState.pendingPagedPageIndex(layout.chapterIndex, layout.pages) }
                    } else null
                    readView.slotManager.backgroundPreparationEnabled = backgroundPreparationEnabled && !epubLayoutPreviewActive
                    readView.setLineGuide(effectiveLineGuide && !renderedContinuousScrollMode,
                        uiState.lineGuideDimLevel)
                    readView.setImageAdjustments(uiState.imageAdjustments.forDisplay(eInkMode))
                    readView.setBookmarkPullEnabled(bookmarkPullEnabled)
                    readView.setLongPressSelectionRange(uiState.longPressSelectionRange)
                    readView.setGlossIndex(activeGlossIndex)
                    val fontSizePx = uiState.fontSize * density.density
                    val pageTransition = if (isContinuousScrollMode) lastPagedTransition else effectivePageTransition
                    readView.applyRenderConfig(
                        ReaderRenderConfig(
                            layout = ReaderLayoutConfig(
                                fontSizePx = fontSizePx,
                                theme = renderingTheme,
                                chapterCount = uiState.chapterCount,
                                startChapter = if (isContinuousScrollMode) lastPagedChapter else uiState.currentChapterIndex,
                                startPage = if (isContinuousScrollMode) lastPagedPage else uiState.currentPageIndex,
                                lineHeightMult = uiState.lineHeight,
                                letterSpacingDp = uiState.letterSpacing,
                                textAlignment = uiState.textAlignment,
                                fontType = uiState.fontType,
                                customFontPath = uiState.customFontPath,
                                marginLeftDp = uiState.marginLeftDp,
                                marginRightDp = uiState.marginRightDp,
                                marginTopDp = uiState.marginTopDp,
                                marginBottomDp = uiState.marginBottomDp,
                                paragraphSpacingDp = uiState.paragraphSpacing,
                                firstLineIndent = uiState.firstLineIndent,
                                bodyFontWeight = uiState.bodyFontWeight,
                                bionicReadingEnabled = effectiveBionicReadingEnabled,
                                useDisplayDensityForSpans = uiState.book?.format?.name == "TXT",
                                writingMode = uiState.readerWritingMode,
                                twoPageSpread = twoPageSpreadEligible,
                                pageBottomAligned = uiState.pageBottomAligned,
                                typographyPreviewActive = epubLayoutPreviewActive,
                                glossBandPx = foreignGlossStyle.bandPx
                            ),
                            background = ReaderBackgroundConfig(
                                color = readerBackgroundColorInt,
                                textColor = readerTextColorInt,
                                imagePath = readerBackgroundImagePath,
                                imageOpacity = uiState.readerBackgroundImageOpacity,
                                imageBlurDp = readerBackgroundImageBlurDp
                            ),
                            chineseMode = uiState.chineseMode,
                            pageTransition = pageTransition,
                            pageTransitionDurationMs = VisualMotion.durationMillis(
                                uiState.pageAnimationSettings.durationFor(effectivePageTransition)
                            ),
                            edgeTapMode = uiState.readerEdgeTapMode,
                            paginationContentIdentity = viewModel.paginationContentIdentity(),
                            annotationStyle = uiState.annotationStyle,
                            glossStyle = foreignGlossStyle
                        )
                    )
                    // 正文盒子直接取排版引擎量出来的可见区域（含它对上下边距、角落信息区的调整），
                    // 整页图按这个盒子等比适配，才不会超出一页被拆开或挤到页面下方。
                    viewModel.updateReaderContentSize(
                        widthPx = viewModel.pageLayoutEngine.visibleWidth,
                        heightPx = viewModel.pageLayoutEngine.visibleHeight
                    )
                    // Keep styled annotations in the hit-test list as well. Their visual
                    // spans are already applied by ReaderViewModel, so buildHighlights
                    // skips the duplicate background/underline layer below.
                    readView.setSavedNotes(renderedNotes)
                    readView.ttsHighlightRange = ttsCurrentSentence?.let {
                        TtsHighlightRange(it.chapterIndex, it.startOffset, it.endOffset, ttsHighlightStyle)
                    }
                    readView.setTtsSentenceJumpEnabled(
                        ttsState.activeBookId == uiState.book?.id &&
                            ttsState.playbackState != TtsPlaybackState.IDLE
                    )
                },
                modifier = Modifier.fillMaxSize()
            )

            LaunchedEffect(uiState.contentRevision, readViewRef.value) {
                if (uiState.contentRevision > 0L && uiState.contentRevision != uiState.txtEditRevision) {
                    readViewRef.value?.forceRelayout()
                }
            }
            }
        }

        // ── 旧 WebView 路径（PDF） ──
            if (!uiState.useNewEngine) {
                LegacyWebViewContent(uiState, viewModel, composeBgColor)
            }
        }
    }

    // Keep each sheet outside the menu host lambda: capturing every sheet callback
    // here creates near-limit DEX methods and excessive compiler data-flow analysis.
    val readerCatalogSheet: @Composable () -> Unit = {
    // 目录底部弹出
    TocSheet(
        visible = showToc,
        requestClose = requestCloseToc,
        glassBackdrop = activeReaderGlassBackdrop,
        tocEntries = uiState.tocEntries,
        currentChapter = uiState.currentChapterIndex,
        currentAnchor = uiState.currentTocAnchor,
        bookmarks = bookmarks,
        chapterTitles = uiState.chapterTitles,
        onChapterSelected = { entry ->
            scope.launch {
                val target = viewModel.resolveTocTarget(
                    chapterIndex = entry.chapterIndex,
                    anchor = entry.anchor
                ) ?: return@launch
                beginManualReaderNavigation()
                val readView = readViewRef.value
                if (isMarkdownNative) {
                    epubSearchRequest = null
                    epubLocatorRequest = null
                    epubPageRequest = null
                    navigateEpub(
                        EpubNavigationOrigin.TOC,
                        target.chapterIndex,
                        entry.anchor?.takeIf { it.isNotBlank() }?.let {
                            EpubNavigationDestination.Fragment(it)
                        } ?: EpubNavigationDestination.ChapterStart,
                        false
                    )
                } else if (isContinuousScrollMode) {
                    jumpToContinuousChapter(target.chapterIndex)
                } else if (isBookLayout) {
                    epubSearchRequest = null
                    epubLocatorRequest = null
                    epubPageRequest = null
                    navigateEpub(
                        EpubNavigationOrigin.TOC,
                        target.chapterIndex,
                        entry.anchor?.takeIf { it.isNotBlank() }?.let {
                            EpubNavigationDestination.Fragment(it)
                        } ?: EpubNavigationDestination.ChapterStart,
                        true
                    )
                } else if (!isBookLayout && uiState.useNewEngine && readView != null) {
                    // Reload even when state already reports the selected chapter.
                    if (entry.anchor.isNullOrBlank()) {
                        readView.jumpToChapter(target.chapterIndex)
                    } else {
                        readView.jumpToCharacter(
                            target.chapterIndex,
                            target.characterOffset
                        )
                    }
                } else {
                    viewModel.setChapter(target.chapterIndex)
                }
            }
            showToc = false
            requestCloseToc = false
        },
        onBookmarkClick = bookmarkClick@ { bm ->
            if (bm.isStale) {
                Toast.makeText(context, R.string.markdown_original_changed, Toast.LENGTH_SHORT).show()
                return@bookmarkClick
            }
            scope.launch {
                val displayed = viewModel.displayedBookmark(bm)
                beginManualReaderNavigation()
            if (isBookLayout) {
                val chapterHref = epubSession?.chapterHref(bm.chapterIndex).orEmpty()
                val locatorJson = displayed.locatorJson?.let { json ->
                    if (comicPositionFromLocator(json) != null) JSONObject(json).put("href", chapterHref).toString() else json
                }
                    ?.takeIf { isEpubLocatorForChapter(it, chapterHref) }
                    ?: displayed.characterOffset?.let { characterOffset ->
                        createEpubFallbackLocator(
                            href = chapterHref,
                            charOffset = characterOffset,
                            chapterTextLength = viewModel.getChapterTextLength(bm.chapterIndex).coerceAtLeast(1)
                        )
                    }
                epubSearchRequest = null
                epubLocatorRequest = null
                epubPageRequest = null
                navigateEpub(
                    EpubNavigationOrigin.BOOKMARK,
                    bm.chapterIndex,
                    locatorJson?.let { EpubNavigationDestination.Locator(it) }
                        ?: EpubNavigationDestination.Page(
                            bm.position.toInt().coerceAtLeast(0)
                        ),
                    true
                )
            } else if (isContinuousScrollMode) {
                if (displayed.characterOffset == null) jumpToContinuousChapter(bm.chapterIndex)
                else {
                    viewModel.setChapter(bm.chapterIndex)
                    continuousScrollRequests.tryEmit(ContinuousScrollRequest(bm.chapterIndex,
                        characterOffset = displayed.characterOffset))
                }
            } else {
                displayed.characterOffset?.let { readViewRef.value?.jumpToCharacter(bm.chapterIndex, it) }
                    ?: readViewRef.value?.jumpToChapter(bm.chapterIndex, bm.position.toInt())
            }
            showToc = false
            requestCloseToc = false
        }
        },
        onShareBookmark = { bm -> showExcerpt(bm.title, bm.remark, bm.chapterIndex) },
        onDeleteBookmark = { bm -> viewModel.deleteBookmark(bm) },
        availableTags = availableAnnotationTags,
        onEditBookmarkTags = annotationTagState::editBookmark,
        onEditBookmarkRemark = { bm, remark, tags -> viewModel.updateBookmarkRemarkAndTags(bm.syncId, remark, tags) },
        onCreateTag = viewModel::createAnnotationTag,
        onDismiss = { showToc = false; requestCloseToc = false }
    )
    }

    val readerThemeSheet: @Composable () -> Unit = {
    // 主题设置弹窗
    ThemeSettingsSheet(
        visible = showThemeSheet,
        requestClose = requestCloseTheme,
        currentFontSize = uiState.activeThemeSettingsForMode(uiState.themeEditingDark).fontSize,
        currentFontType = uiState.activeThemeSettingsForMode(uiState.themeEditingDark).fontType,
        currentCustomFontPath = uiState.customFonts.firstOrNull {
            "custom:${it.id}" == uiState.activeThemeSettingsForMode(uiState.themeEditingDark).fontType
        }?.path,
        currentBodyFontWeight = uiState.activeThemeSettingsForMode(uiState.themeEditingDark).bodyFontWeight,
        onBodyFontWeightChange = viewModel::saveBodyFontWeight,
        onBodyFontWeightPreview = viewModel::previewBodyFontWeight,
        currentTheme = uiState.activeThemeSettingsForMode(uiState.themeEditingDark).backgroundSelection,
        currentBackgroundSelection = uiState.activeThemeSettingsForMode(uiState.themeEditingDark).backgroundSelection,
        customBackgrounds = uiState.customReaderBackgrounds,
        readerThemeSuites = uiState.readerThemeSuites,
        activeReaderThemeSuiteId = uiState.activeReaderThemeSuiteId,
        isAppDark = appIsDark,
        readerThemeSuiteBookScoped = uiState.readerThemeSuiteBookScoped,
        readerButtonContrastEnabled = uiState.readerButtonContrastEnabled,
        customFonts = uiState.customFonts,
        currentPreserveEpubBackground = effectivePreserveEpubBackground,
        currentBrightness = uiState.brightness,
        currentDarkMaskOpacity = uiState.activeThemeDarkMaskOpacity(),
        currentOptimizeLayout = uiState.optimizeLayout,
        currentUseEpubCss = uiState.useEpubCss,
        supportsBookLayout = supportsBookLayout && !isMarkdownNative,
        currentRenderMode = uiState.renderMode,
        currentWritingMode = uiState.readerWritingMode,
        supportsWritingMode = uiState.useNewEngine && !isBookLayout,
        currentChineseMode = uiState.chineseMode,
        currentPageTransition = effectivePageTransition,
        supportsChineseConversion = !isMarkdownNative,
        supportsPageTransitions = !isMarkdownNative,
        currentDisplayMode = uiState.readerDisplayMode,
        editingDark = uiState.themeEditingDark,
        onFontSizeChange = { viewModel.saveFontSize(it) },
        onFontSizePreview = viewModel::previewFontSize,
        onLayoutPreviewActiveChange = { themeLayoutPreviewActive = it },
        onThemeChange = { viewModel.saveReaderTheme(it) },
        onModeThemeChange = viewModel::saveReaderThemeForMode,
        onModeChange = viewModel::selectThemeEditMode,
        onExportThemeBundle = { suiteId ->
            pendingExportThemeId = suiteId
            exportThemeLauncher.launch("lumi-theme.lumi-theme.json")
        },
        onImportThemeBundle = { importThemeLauncher.launch(arrayOf("application/json", "application/zip", "text/plain", "application/octet-stream")) },
        onBackgroundSelect = { viewModel.selectReaderBackground(it) },
        onAddBackgroundColor = { color, name -> viewModel.addCustomReaderBackgroundColor(color, name) },
        onAddBackgroundImage = { uri, name -> viewModel.addCustomReaderBackgroundImage(uri, name) },
        onDeleteBackground = { viewModel.deleteCustomReaderBackground(it) },
        onThemeSuiteSelect = viewModel::selectReaderThemeSuite,
        onThemeSuiteCreate = viewModel::createReaderThemeSuite,
        onThemeSuiteDelete = viewModel::deleteReaderThemeSuite,
        onThemeSuitesReorder = viewModel::reorderReaderThemeSuites,
        onThemeSuiteBookScopedChange = viewModel::setApplyThemeSuiteToBook,
        onReaderButtonContrastChange = viewModel::saveReaderButtonContrastEnabled,
        onPreserveEpubBackgroundChange = viewModel::savePreserveEpubBackground,
        onBrightnessChange = { viewModel.saveBrightness(it) },
        onDarkMaskOpacityChange = viewModel::saveReaderDarkMaskOpacity,
        onDarkMaskOpacityPreview = viewModel::previewReaderDarkMaskOpacity,
        onOptimizeLayoutChange = { viewModel.saveOptimizeLayout(it) },
        onUseEpubCssChange = { viewModel.saveUseEpubCss(it) },
        onRenderModeChange = viewModel::saveRenderMode,
        onWritingModeChange = viewModel::saveReaderWritingMode,
        onChineseModeChange = { viewModel.saveChineseMode(it) },
        onPageTransitionChange = { mode ->
            // Capture from the attached page before changing modes detaches it.
            val anchor = if (!isBookLayout && !isContinuousScrollMode) {
                readViewRef.value?.getCurrentPageTextAnchor()
            } else null
            viewModel.savePageTransition(mode, anchor)
        },
        onDisplayModeChange = viewModel::saveReaderDisplayMode,
        onOpenAdvanced = {
            requestCloseTheme = true
            showAdvancedSheet = true
        },
        eInkModeEnabled = eInkMode,
        onDismiss = {
            if (!requestCloseTheme) {
                viewModel.selectThemeEditMode(nightDisplay)
            }
            showThemeSheet = false
            requestCloseTheme = false
        }
    )
    }

    val readerRulesSheet: @Composable () -> Unit = {
    val openTab = rulesSheetTab
    if (openTab != null) {
        val closeRules = {
            rulesSheetTab = null
            editingHighlightRule = null
        }
        val editing = editingHighlightRule
        if (editing != null) {
            // The editor takes the sheet's place and returns to the highlight tab when closed.
            HighlightRuleEditorSheet(
                rule = editing,
                forceFallback = eInkMode,
                backdrop = activeReaderGlassBackdrop,
                customFonts = uiState.customFonts,
                onImportFont = { uri, displayName -> viewModel.importFont(context, uri, displayName) },
                onDismiss = { editingHighlightRule = null },
                onSave = viewModel::saveHighlightRule
            )
        } else {
            ReaderRulesSheet(
                tab = openTab,
                onDismiss = closeRules,
                replacementPane = { modifier, onEditingChange ->
                    ReplacementRulesPane(viewModel, uiState.currentChapterIndex, modifier, onEditingChange)
                },
                tocPane = { modifier, onEditingChange ->
                    TxtTocRulesPane(
                        currentRuleId = uiState.txtTocRuleId,
                        customRules = uiState.txtTocCustomRules,
                        thirdPartyRules = uiState.txtTocThirdPartyRules,
                        diagnostics = uiState.txtTocDiagnostics,
                        isChanging = uiState.isTxtTocChanging,
                        onApply = { ruleId ->
                            closeRules()
                            viewModel.saveTxtTocRuleSelection(ruleId)
                        },
                        onSaveCustom = { rule ->
                            closeRules()
                            viewModel.saveTxtTocRule(rule)
                        },
                        modifier = modifier,
                        onEditingChange = onEditingChange
                    )
                },
                highlightPane = { modifier ->
                    HighlightRulesPane(
                        rules = highlightRules,
                        materializeNotes = highlightSettings.materializeNotes,
                        scanState = highlightScanState,
                        onMaterializeChange = viewModel::setHighlightRulesMaterialized,
                        onAddRule = {
                            editingHighlightRule = HighlightRule(
                                id = java.util.UUID.randomUUID().toString(),
                                name = "",
                                pattern = "",
                                position = (highlightRules.maxOfOrNull(HighlightRule::position) ?: -1) + 1
                            )
                        },
                        onEditRule = { editingHighlightRule = it },
                        onDuplicateRule = viewModel::duplicateHighlightRule,
                        onDeleteRule = viewModel::deleteHighlightRule,
                        onRuleEnabledChange = viewModel::setHighlightRuleEnabled,
                        onMoveRule = viewModel::moveHighlightRule,
                        onCancelScan = viewModel::cancelHighlightRuleScan,
                        onRebuild = viewModel::rebuildHighlightRuleNotes,
                        modifier = modifier,
                        state = highlightRulesSheetState
                    )
                }
            )
        }
    }
    }

    fun closeSearchResults() {
        showSearch = false
        searchQuery = ""
        resetSearchResults()
    }

    fun openSearchResult(index: Int) {
        if (searchResultQuery != searchQuery) return
        searchResults.open(index) { result ->
            val readView = readViewRef.value
            if (!isBookLayout && !isContinuousScrollMode && readView == null) return@open false
            val end = result.charOffset + result.matchLength
            val locatorJson = when {
                isBookLayout -> result.epubLocator?.toJson()?.toString()
                isMarkdownNative -> viewModel.getMarkdownBlockSource()?.document?.text
                    ?.takeIf { result.charOffset in 0 until end && end <= it.length }
                    ?.let { text ->
                        com.huangder.lumibooks.util.markdown.MarkdownLocatorMigration.locator(
                            text, com.huangder.lumibooks.util.markdown.MarkdownLocatorMigration.Match(result.charOffset, end)
                        )
                    }
                else -> null
            }
            if ((isBookLayout || isMarkdownNative) && locatorJson == null) {
                Toast.makeText(context, R.string.epub_search_location_failed, Toast.LENGTH_SHORT).show()
                return@open false
            }
            if (searchResults.selectedIndex < 0) {
                linkReturnLocation = captureReaderLocation()
                linkReturnToken++
            }
            when {
                locatorJson != null -> {
                    epubSearchRequest = result.epubLocator?.takeIf { isBookLayout }?.let { locator ->
                        EpubSearchRequest(++epubSearchRequestToken, result.chapterIndex, locator)
                    }
                    navigateEpub(
                        EpubNavigationOrigin.SEARCH,
                        result.chapterIndex,
                        EpubNavigationDestination.Locator(locatorJson),
                        isBookLayout
                    )
                }
                isContinuousScrollMode -> {
                    continuousSearchHighlight = ContinuousSearchHighlight(result.chapterIndex, result.charOffset, end)
                    val fraction = result.charOffset.toFloat()
                        .div(viewModel.getChapterTextLength(result.chapterIndex).coerceAtLeast(1))
                        .coerceIn(0f, 0.9999f)
                    jumpToContinuousChapter(result.chapterIndex, fraction, characterOffset = result.charOffset)
                }
                else -> readView?.jumpToSearchResult(result.chapterIndex, result.charOffset, result.matchLength)
            }
            showSearch = false
            true
        }
    }

    val readerSearchSheets: @Composable () -> Unit = {
        SearchSheet(
            visible = showSearch,
            query = searchQuery,
            results = searchResults.matches,
            selectedIndex = searchResults.selectedIndex,
            isSearching = isSearching,
            hasSearched = hasSearched,
            onQueryChange = { value ->
                if (value != searchQuery) resetSearchResults()
                searchQuery = value
            },
            onSearch = { submitSearch(searchQuery) },
            onResultClick = ::openSearchResult,
            onDismiss = {
                if (searchResults.selectedIndex >= 0) showSearch = false else closeSearchResults()
            }
        )
        NetworkSearchSheet(
            visible = showWebSearch,
            initialQuery = webSearchQuery,
            onDismiss = {
                showWebSearch = false
                webSearchQuery = ""
            }
        )
    }

    val readerAdvancedSheet: @Composable () -> Unit = {
    // 高级排版设置弹窗。不要在组合阶段同步读取/格式化整章文本：
    // 大型 EPUB 的 getChapterText() 可能需要数十秒，并且会阻塞主线程导致 ANR。
    var previewText by remember(bookId) { mutableStateOf("") }
    var previewImage by remember(bookId) { mutableStateOf<android.graphics.drawable.Drawable?>(null) }
    LaunchedEffect(showAdvancedSheet, uiState.currentChapterIndex, uiState.contentRevision) {
        if (!showAdvancedSheet) {
            previewText = ""
            previewImage = null
            return@LaunchedEffect
        }
        val chapterIndex = uiState.currentChapterIndex
        val (text, image) = withContext(Dispatchers.IO) {
            val chapter = viewModel.getChapterText(chapterIndex)
            val text = chapter?.take(420)?.toString()?.replace('\uFFFC', ' ').orEmpty()
            val image = (chapter as? android.text.Spanned)?.let {
                it.getSpans(0, it.length, ImageSpan::class.java).firstOrNull()?.drawable
            }
            text to image
        }
        previewText = text
        previewImage = image
    }
    AdvancedSettingsSheet(
        visible = showAdvancedSheet,
        requestClose = requestCloseAdvanced,
        previewText = previewText,
        previewImage = previewImage,
        currentLineHeight = editorThemeSettings.lineHeight,
        currentLetterSpacing = editorThemeSettings.letterSpacing,
        currentTextAlignment = editorThemeSettings.textAlignment,
        currentFontType = editorThemeSettings.fontType,
        customFontPath = uiState.customFontPath,
        customFonts = uiState.customFonts,
        currentBackgroundSelection = editorThemeSettings.backgroundSelection,
        customBackgrounds = uiState.customReaderBackgrounds,
        currentPreserveEpubBackground = effectivePreserveEpubBackground,
        showPreserveEpubBackground = supportsBookLayout,
        currentPageImageCrop = uiState.pageImageCrop,
        showPageImageCrop = supportsBookLayout &&
            uiState.renderMode == EpubRenderMode.BOOK_LAYOUT,
        imageAdjustmentsEnabled = uiState.book?.format?.name in setOf("PDF", "CBZ") ||
            (supportsEpubFeatures && (!isBookLayout || uiState.comicModeEnabled ||
                epubSession?.isMediaOnlyPage(uiState.currentChapterIndex) == true)),
        currentImageBrightness = uiState.imageBrightness,
        currentImageContrast = uiState.imageContrast,
        currentImageSharpen = uiState.imageSharpen,
        onImageBrightnessChange = viewModel::saveImageBrightness,
        onImageContrastChange = viewModel::saveImageContrast,
        onImageSharpenChange = viewModel::saveImageSharpen,
        publisherSuiteActive = publisherPaintSuiteActive,
        currentMarginLeft = editorThemeSettings.marginLeft,
        currentMarginRight = editorThemeSettings.marginRight,
        currentMarginTop = editorThemeSettings.marginTop,
        currentMarginBottom = editorThemeSettings.marginBottom,
        currentCornerMargins = uiState.readerCornerMargins,
        currentBgColor = Color(editorBackgroundColorInt),
        currentBackgroundImagePath = editorBackgroundImagePath,
        currentTextColor = Color(editorThemeSettings.textColor ?: editorAutomaticTextColorInt),
        currentTextColorOverride = editorThemeSettings.textColor,
        currentFontSizeSp = editorThemeSettings.fontSize,
        editingDark = uiState.themeEditingDark,
        preservePublisherLayout = isBookLayout,
        currentWritingMode = uiState.readerWritingMode,
        fontDownloadKey = uiState.fontDownloadKey,
        fontDownloadFailed = uiState.fontDownloadFailed,
        onLineHeightChange = { viewModel.saveLineHeight(it) },
        onLineHeightPreview = viewModel::previewLineHeight,
        onLetterSpacingChange = { viewModel.saveLetterSpacing(it) },
        onLetterSpacingPreview = viewModel::previewLetterSpacing,
        onTextAlignmentChange = viewModel::saveTextAlignment,
        onFontTypeChange = { viewModel.saveFontType(it) },
        onImportFont = { uri, displayName ->
            scope.launch {
                val preset = viewModel.importFont(context, uri, displayName)
                if (preset != null) {
                    viewModel.saveCustomFontPath(preset.path)
                    viewModel.saveFontType(preset.fontTypeKey)
                }
            }
        },
        onDeleteCustomFont = { id -> viewModel.deleteCustomFont(id) },
        onBackgroundSelect = viewModel::selectReaderBackground,
        onAddBackgroundColor = viewModel::addCustomReaderBackgroundColor,
        onAddBackgroundImage = viewModel::addCustomReaderBackgroundImage,
        onDeleteBackground = viewModel::deleteCustomReaderBackground,
        onThemeEditModeChange = viewModel::selectThemeEditMode,
        onPreserveEpubBackgroundChange = viewModel::savePreserveEpubBackground,
        onPageImageCropChange = viewModel::savePageImageCrop,
        onMarginLeftChange = { viewModel.saveMarginLeft(it) },
        onMarginRightChange = { viewModel.saveMarginRight(it) },
        onMarginTopChange = { viewModel.saveMarginTop(it) },
        onMarginBottomChange = { viewModel.saveMarginBottom(it) },
        onMarginLeftPreview = viewModel::previewMarginLeft,
        onMarginRightPreview = viewModel::previewMarginRight,
        onMarginTopPreview = viewModel::previewMarginTop,
        onMarginBottomPreview = viewModel::previewMarginBottom,
        onCornerMarginsChange = viewModel::saveReaderCornerMargins,
        onCornerMarginsPreview = viewModel::previewReaderCornerMargins,
        currentParagraphSpacing = editorThemeSettings.paragraphSpacing,
        currentFirstLineIndent = editorThemeSettings.firstLineIndent,
        onParagraphSpacingChange = { viewModel.saveParagraphSpacing(it) },
        onParagraphSpacingPreview = viewModel::previewParagraphSpacing,
        onFirstLineIndentChange = { viewModel.saveFirstLineIndent(it) },
        onFirstLineIndentPreview = viewModel::previewFirstLineIndent,
        onLayoutPreviewActiveChange = { advancedLayoutPreviewActive = it },
        readerTopLeftContent = uiState.readerTopLeftContent,
        readerTopRightContent = uiState.readerTopRightContent,
        readerBottomLeftContent = uiState.readerBottomLeftContent,
        readerBottomRightContent = uiState.readerBottomRightContent,
        volumeKeyUpAction = uiState.volumeKeyUpAction,
        volumeKeyDownAction = uiState.volumeKeyDownAction,
        bookmarkRemarkPromptEnabled = uiState.bookmarkRemarkPromptEnabled,
        bionicReadingEnabled = uiState.bionicReadingEnabled,
        punctuationWidth = uiState.punctuationWidth,
        onPunctuationWidthChange = viewModel::saveReaderPunctuationWidth,
        onShowReaderStatusBarChange = viewModel::saveShowReaderStatusBar,
        foreignLanguageModeEnabled = uiState.foreignLanguageMode.takeIf {
            com.huangder.lumibooks.edition.editionHasForeignLanguageMode &&
                readerFormatSupportsText(uiState.book?.format?.name.orEmpty()) && !isMarkdownNative
        },
        pageBottomAligned = uiState.pageBottomAligned,
        comicModeEnabled = uiState.comicModeEnabled,
        screenSleepTimeoutSeconds = uiState.screenSleepTimeoutSeconds,
        onReaderCornerContentChange = viewModel::saveReaderCornerContent,
        onVolumeKeyActionsChange = { up, down -> viewModel.saveVolumeKeyActions(up, down) },
        onBookmarkRemarkPromptEnabledChange = viewModel::saveBookmarkRemarkPromptEnabled,
        onBionicReadingEnabledChange = viewModel::saveBionicReadingEnabled,
        onForeignLanguageModeChange = { enabled ->
            if (enabled != viewModel.uiState.value.foreignLanguageMode) toggleForeignLanguageMode()
        },
        onPageBottomAlignedChange = viewModel::savePageBottomAligned,
        onComicModeChange = viewModel::saveComicMode,
        onScreenSleepTimeoutChange = { seconds ->
            viewModel.saveScreenSleepTimeoutSeconds(seconds)
            if (seconds != DataStoreManager.SCREEN_SLEEP_TIMEOUT_FOLLOW_SYSTEM &&
                !Settings.System.canWrite(context)
            ) {
                requestWriteSettingsPermission()
            }
        },
        onTextColorChange = { viewModel.saveReaderTextColor(it) },
        onResetSettings = {
            if (isBookLayout) viewModel.resetBookLayoutReaderSettings()
            else viewModel.resetAdvancedReaderSettings()
        },
        eInkModeEnabled = eInkMode,
        onDismiss = {
            viewModel.selectThemeEditMode(nightDisplay)
            showAdvancedSheet = false
            requestCloseAdvanced = false
        }
    )
    }

    val readerOverlays: @Composable BoxScope.() -> Unit = {
        // 底部系统手势排除：正文边距为 0 时最后几行会伸进系统手势导航预留区，
        // 且下滑唤出的临时导航栏显示期间会吃掉该区域的触摸（表现为"最后几行时灵时不灵"）。
        // 此处声明排除（系统上限 200dp），左右边缘不动，保留返回手势。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(200.dp)
                    .systemGestureExclusion()
            )
        }

        val bookmarkCommitThresholdPx = with(density) {
            BookmarkPullGestureTracker.COMMIT_THRESHOLD_DP.dp.toPx()
        }
        val bookmarkAddProgress = when {
            bookmarkPullActive && !bookmarkPullStartedBookmarked ->
                bookmarkPullDistancePx / bookmarkCommitThresholdPx
            bookmarkPullSettleMode == BookmarkPullSettleMode.ADD_CANCEL ->
                (bookmarkSettleAnimation?.value ?: 0f) / bookmarkCommitThresholdPx
            bookmarkPullSettleMode == BookmarkPullSettleMode.ADD_COMMIT -> 1f
            else -> 0f
        }.coerceIn(0f, 1f)
        val bookmarkIndicatorAlpha = when {
            bookmarkPullActive && bookmarkPullStartedBookmarked -> 1f
            bookmarkPullActive -> bookmarkAddProgress
            bookmarkPullSettleMode == BookmarkPullSettleMode.ADD_CANCEL -> bookmarkAddProgress
            bookmarkPullSettleMode == BookmarkPullSettleMode.ADD_COMMIT -> 1f
            bookmarkPullSettleMode == BookmarkPullSettleMode.REMOVE_COMMIT ->
                bookmarkExitAlphaAnimation?.value ?: 0f
            bookmarkPullSettleMode == BookmarkPullSettleMode.REMOVE_CANCEL -> 1f
            isCurrentPageBookmarked -> 1f
            else -> 0f
        }
        val bookmarkIndicatorOffsetPx = when {
            bookmarkPullActive && bookmarkPullStartedBookmarked ->
                bookmarkPullDistancePx * BOOKMARK_REMOVE_DRAG_RATIO
            bookmarkPullActive -> with(density) { (-64).dp.toPx() } *
                (1f - bookmarkAddProgress)
            bookmarkPullSettleMode == BookmarkPullSettleMode.ADD_CANCEL ->
                with(density) { (-64).dp.toPx() } * (1f - bookmarkAddProgress)
            bookmarkPullSettleMode == BookmarkPullSettleMode.REMOVE_COMMIT ->
                bookmarkExitOffsetAnimation?.value ?: with(density) { (-64).dp.toPx() }
            bookmarkPullSettleMode == BookmarkPullSettleMode.REMOVE_CANCEL ->
                (bookmarkSettleAnimation?.value ?: 0f) * BOOKMARK_REMOVE_DRAG_RATIO
            else -> 0f
        }
        val showBookmarkIndicator = bookmarkPullSupported &&
            !uiState.isMenuVisible &&
            (bookmarkPullActive || bookmarkPullSettleMode != null || isCurrentPageBookmarked)
        if (showBookmarkIndicator) {
            Icon(
                imageVector = AppIcons.Bookmark.regular,
                contentDescription = stringResource(R.string.reader_bookmark),
                tint = Color(readerTextColorInt),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 12.dp, end = 20.dp)
                    .size(24.dp)
                    .graphicsLayer {
                        alpha = bookmarkIndicatorAlpha
                        translationY = bookmarkIndicatorOffsetPx
                    }
            )
        }

        // ── Canvas 引擎注释气泡（同窗口覆盖层：玻璃折射对位正确，且无 Popup 窗口首帧闪现） ──
        renderedFootnote?.let { bubble ->
            ReaderFootnoteBubbleOverlay(
                footnote = bubble,
                progress = footnoteProgress.value,
                rootWindowPosition = readerRootWindowPosition.value,
                rootSize = readerRootSize.value,
                isLiquidGlass = isLiquidGlass,
                glassBackdrop = activeReaderGlassBackdrop,
                backgroundColor = menuBgColor,
                contentColor = menuContentColor,
                fontSizeSp = uiState.fontSize,
                onDismiss = { footnoteBubble = null }
            )
        }

        // ── 覆盖层 UI（新旧引擎共享） ──
        com.huangder.lumibooks.ui.components.LiquidGlassMenuHost(
            modifier = Modifier.fillMaxSize(),
            backdrop = activeReaderGlassBackdrop
        ) {
        if (!uiState.isLoading || isAnySheetOpen || uiState.isEpubChapterHandoffInProgress) {
            val menuSpread = originalSpreadState.takeIf { bookLayoutSpreadEligible }
            val menuChapterIndex = menuSpread?.first?.target?.chapterIndex ?: uiState.currentChapterIndex
            // Resolve composable fallbacks unconditionally: a composable call that only runs on
            // some frames shifts every later overlay, and the open settings sheets are rebuilt.
            val fallbackChapterTitle = stringResource(R.string.reader_chapter_fallback, menuChapterIndex + 1)
            val liveChapterTitle = uiState.chapterTitles
                .getOrNull(menuChapterIndex)
                ?.trim()
                .orEmpty()
                .ifBlank { fallbackChapterTitle }
            val liveMenuSnapshot = ReaderMenuSnapshot(
                chapterIndex = menuChapterIndex,
                chapterTitle = liveChapterTitle,
                pageIndex = menuSpread?.first?.target?.pageIndex ?: uiState.currentPageIndex,
                pageCount = menuSpread?.first?.pageCount ?: uiState.totalPages,
                bookProgressPercent = if (isMarkdownNative) {
                    runCatching { org.json.JSONObject(uiState.epubLocatorJson ?: "{}").optDouble("progression", 0.0).toFloat() * 100f }.getOrDefault(0f)
                } else calculateBookProgressPercent(
                    chapterIndex = uiState.currentChapterIndex,
                    chapterCount = uiState.chapterCount,
                    pageIndex = uiState.currentPageIndex,
                    chapterPageCount = uiState.totalPages,
                    rightChapterIndex = uiState.rightChapterIndex,
                    rightPageIndex = uiState.rightPageIndex,
                    rightChapterPageCount = uiState.rightChapterTotalPages,
                    excludeLeadingCover = uiState.excludeLeadingCoverFromProgress,
                    isContinuousScroll = uiState.excludeLeadingCoverFromProgress &&
                        (isContinuousScrollMode || isBookLayoutContinuousScroll)
                ),
                rightPageIndex = menuSpread?.second?.target?.pageIndex ?: uiState.rightPageIndex,
                rightChapterIndex = menuSpread?.second?.target?.chapterIndex ?: uiState.rightChapterIndex
            )
            var lastReadyMenuSnapshot by remember(bookId) {
                mutableStateOf<ReaderMenuSnapshot?>(null)
            }
            SideEffect {
                if (uiState.pageReady && !uiState.isEpubChapterHandoffInProgress) {
                    lastReadyMenuSnapshot = liveMenuSnapshot
                }
            }
            val displayedMenuSnapshot = if (
                isBookLayout && uiState.isEpubChapterHandoffInProgress
            ) {
                lastReadyMenuSnapshot ?: liveMenuSnapshot
            } else {
                liveMenuSnapshot
            }
            val displayedBookPages = when {
                isMarkdownNative || isBookLayout -> rendererBookPages
                else -> nativeBookPages
            }
            val chapterFraction = if (isContinuousScrollMode || isBookLayoutContinuousScroll)
                readerScrollChapterFraction(displayedMenuSnapshot.pageIndex, displayedMenuSnapshot.pageCount,
                    uiState.epubLocatorJson.takeIf { isBookLayout || isMarkdownNative })
                else ((displayedMenuSnapshot.pageIndex + 1).toFloat() /
                    displayedMenuSnapshot.pageCount.coerceAtLeast(1)).coerceIn(0f, 1f)
            val nativeScrollPageIndex by remember(displayedBookPages, displayedMenuSnapshot.chapterIndex, chapterFraction) {
                derivedStateOf {
                    readerScrollPageIndex(displayedBookPages, displayedMenuSnapshot.chapterIndex,
                        continuousReturnAnchor.value?.takeIf { it.chapter == displayedMenuSnapshot.chapterIndex }?.character,
                        chapterFraction)
                }
            }
            val scrollPageIndex = if (nativeContinuousViewport) nativeScrollPageIndex
                else if (isBookLayoutContinuousScroll) runCatching {
                org.json.JSONObject(uiState.epubLocatorJson ?: "{}").optInt("numberingPageIndex", 0)
            }.getOrDefault(0) else null
            val displayCurrentPage = if (nativeContinuousViewport || isBookLayoutContinuousScroll) {
                (scrollPageIndex ?: 0) + 1
            } else {
                displayedMenuSnapshot.pageIndex + 1
            }
            val displayRightPageIndex = if (isContinuousScrollMode || isBookLayoutContinuousScroll) null else {
                displayedMenuSnapshot.rightPageIndex
            }
            val displayRightChapterIndex = if (isContinuousScrollMode || isBookLayoutContinuousScroll) null else {
                displayedMenuSnapshot.rightChapterIndex
            }
            val displayPageCount = if (nativeContinuousViewport || isBookLayoutContinuousScroll) {
                displayedBookPages.chapterCounts.getOrNull(displayedMenuSnapshot.chapterIndex) ?: 0
            } else {
                if (isMarkdownNative && !uiState.markdownPaginationReady) 0 else displayedMenuSnapshot.pageCount
            }

            val scrollPageLabel = readerScrollPageLabel(displayedMenuSnapshot.chapterIndex, chapterFraction)
            val globalPageLabel = readerBookPageLabel(displayedBookPages,
                displayedMenuSnapshot.chapterIndex, scrollPageIndex ?: displayedMenuSnapshot.pageIndex,
                displayRightChapterIndex, displayRightPageIndex)
            val menuControlBinding = readerControlBinding?.withInfo(
                progressPercent = displayedMenuSnapshot.bookProgressPercent,
                pageLabel = globalPageLabel,
                chapterTitle = displayedMenuSnapshot.chapterTitle
            )
            val listeningTarget = listeningResumePrompt.takeIf { linkReturnLocation == null }
            val returnChapter = linkReturnLocation?.chapterIndex ?: listeningTarget?.chapterIndex
            val returnCharacter = linkReturnLocation?.characterOffset ?: listeningTarget?.characterOffset
            val returnPage = linkReturnLocation?.let { source ->
                source.characterOffset?.let { displayedBookPages.pageAtCharacter(source.chapterIndex, it) }
                    ?: source.pageIndex.takeIf { source.paginationKey ==
                        if (isBookLayout || isMarkdownNative) rendererPageKey else nativeBookPages.generation }
            } ?: listeningTarget?.let { displayedBookPages.pageAtCharacter(it.chapterIndex, it.characterOffset) }
            val continuousReturnSide by rememberContinuousReturnSide(
                returnChapter, returnCharacter, uiState.currentChapterIndex,
                continuousReturnAnchor, continuousVisibleCharacters)
            val currentCharacter = if (isBookLayout || isMarkdownNative)
                readerLocatorCharacter(uiState.epubLocatorJson) ?: rendererVisibleCharacters.firstOrNull()?.start
                else if (isContinuousScrollMode) null
                else nativeBookPages.chapterStarts[uiState.currentChapterIndex]?.getOrNull(uiState.currentPageIndex)
            val returnSide = when {
                returnChapter == null -> null
                returnPage != null && !isContinuousScrollMode && !isBookLayoutContinuousScroll -> readerReturnSide(
                    returnChapter, returnPage.toFloat(), uiState.currentChapterIndex, uiState.currentPageIndex.toFloat(),
                    uiState.rightChapterIndex, uiState.rightPageIndex?.toFloat())
                returnCharacter != null && nativeContinuousViewport -> continuousReturnSide
                returnCharacter != null -> readerReturnSideAtCharacter(returnChapter, returnCharacter,
                    uiState.currentChapterIndex, currentCharacter ?: 0,
                    rendererVisibleCharacters)
                else -> readerReturnSide(returnChapter, linkReturnLocation?.chapterFraction ?: 0f,
                    uiState.currentChapterIndex, uiState.currentPageIndex.toFloat() / uiState.totalPages.coerceAtLeast(1))
            }
            val cornerButtonVisible = returnSide != null && readerActive &&
                !uiState.isMenuVisible && !isAnySheetOpen && ttsStartPrompt == null &&
                selectionState == null && !isSelectionDragging
            // While showing a return chip, back exits even if an EPUB jump is still settling.
            ConfigurableBackHandler(
                enabled = cornerButtonVisible && epubNavigationRequest != null,
                onBack = exitReader
            )
            val targetBookPage = if (returnChapter != null && returnPage != null)
                displayedBookPages.pageNumber(returnChapter, returnPage) else null
            // Both scroll and paged reading use the same confirmed pagination index.
            val targetPageLabel = targetBookPage?.toString()
            ListeningResumeHintExpiry(listeningResumePrompt,
                cornerButtonVisible && listeningTarget != null, viewModel::keepReadingPosition)
            ListeningResumeHintExpiry(linkReturnLocation?.let { it to linkReturnToken },
                cornerButtonVisible && linkReturnLocation != null, { linkReturnLocation = null })
            LaunchedEffect(linkReturnLocation) {
                if (linkReturnLocation != null && viewModel.listeningResumePrompt.value != null) {
                    viewModel.keepReadingPosition()
                }
            }

            AnimatedVisibility(
                visible = cornerButtonVisible,
                enter = if (eInkMode) EnterTransition.None else fadeIn(animationSpec = tween(200)),
                exit = if (eInkMode) ExitTransition.None else fadeOut(animationSpec = tween(150)),
                modifier = Modifier
                    .align(if (returnSide == ReaderReturnSide.RIGHT) Alignment.TopEnd else Alignment.TopStart)
                    .padding(
                        start = uiState.readerCornerMargins.resolvedLeftDp(uiState.marginLeftDp).coerceAtLeast(0f).dp,
                        end = uiState.readerCornerMargins.resolvedRightDp(uiState.marginRightDp).coerceAtLeast(0f).dp,
                        top = (uiState.readerCornerMargins.resolvedTopDp() - 10f).coerceAtLeast(0f).dp)
            ) {
                ReaderReturnChip(
                    pageLabel = targetPageLabel,
                    side = returnSide ?: ReaderReturnSide.LEFT,
                    headphones = listeningTarget != null,
                    paperColor = Color(customBackgroundThemeColorInt),
                    contentColor = Color(readerTextColorInt),
                    eInkMode = eInkMode,
                    description = stringResource(when {
                        listeningTarget != null -> R.string.tts_listening_resume_jump
                        linkReturnLocation?.isListeningReadingReturn == true -> R.string.tts_return_reading_progress
                        else -> R.string.reader_link_return
                    }),
                    entryKey = listeningTarget ?: linkReturnToken,
                    onClick = {
                        if (listeningTarget != null) {
                            if (viewModel.listeningResumePrompt.value != null) {
                                val source = captureReaderLocation()
                                viewModel.chooseListeningResume(
                                    com.huangder.lumibooks.tts.TtsReaderResumeChoice.LISTENING_POSITION, false)
                                linkReturnLocation = source
                                linkReturnToken++
                            }
                        } else returnToLinkedSource()
                    }
                )
            }

            if (uiState.isMenuVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = viewModel::hideMenu
                        )
                )
            }

            // 顶部栏
            AnimatedVisibility(
                visible = uiState.isMenuVisible,
                enter = when {
                    eInkMode -> EnterTransition.None
                    !motionEnabled -> fadeIn(animationSpec = tween(120))
                    else -> slideInVertically(
                        initialOffsetY = { -it },
                        animationSpec = tween(LumiMotion.MenuEnterMillis, easing = AppEasing.Smooth)
                    ) + fadeIn(animationSpec = tween(LumiMotion.MenuEnterMillis))
                },
                exit = when {
                    eInkMode -> ExitTransition.None
                    !motionEnabled -> fadeOut(animationSpec = tween(100))
                    else -> slideOutVertically(
                        targetOffsetY = { -it },
                        animationSpec = tween(LumiMotion.MenuExitMillis, easing = AppEasing.Accelerate)
                    ) + fadeOut(animationSpec = tween(LumiMotion.MenuExitMillis))
                },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                val bookTitle = uiState.book?.title ?: ""
                val isTxtBook = uiState.book?.format?.name == "TXT"
                val supportsHighlightRules = uiState.book?.format?.supportsHighlightRules == true
                ReaderTopBar(
                    title = bookTitle,
                    onBack = exitReader,
                    customLayout = readerControlBinding?.let { readerControlSettings.textTop },
                    customBottomLayout = readerControlSettings.textBottom,
                    controlBinding = menuControlBinding,
                    sideRailItemSize = sideRailItemSize,
                    horizontalActions = menuLayout.horizontalTopActions,
                    bgColor = menuBgColor,
                    contentColor = menuContentColor,
                    glassContentScrimColor = readerGlassContentScrim,
                    forceSolidButtons = forceNativeGlassFallback,
                    isTtsActive = ttsState.activeBookId == uiState.book?.id &&
                        ttsState.playbackState != TtsPlaybackState.IDLE,
                    onTtsClick = requestTtsStart,
                    isBookmarked = isCurrentPageBookmarked,
                    onBookmarkToggle = { toggleBookmarkForCurrentPage(true) },
                    supportsHighlightRules = supportsHighlightRules,
                    onHighlightRulesClick = {
                        viewModel.hideMenu()
                        rulesSheetTab = ReaderRuleTab.HIGHLIGHT
                    },
                    onReplacementRulesClick = if (uiState.book?.format.supportsReplacementRules() && !uiState.epubComicReader) {
                        {
                            viewModel.hideMenu()
                            rulesSheetTab = ReaderRuleTab.REPLACEMENT
                        }
                    } else null,
                    isTxtBook = isTxtBook,
                    bookFormat = uiState.book?.format?.name.orEmpty(),
                    lineGuideAvailable = lineGuideAvailable,
                    lineGuideEnabled = uiState.lineGuideEnabled,
                    onLineGuideToggle = {
                        clearActiveTextSelection()
                        viewModel.saveLineGuideEnabled(!viewModel.uiState.value.lineGuideEnabled)
                        viewModel.hideMenu()
                    },
                    autoReadingAvailable = autoReadingAvailable,
                    autoReadingEnabled = autoReadingActive,
                    onAutoReadingToggle = {
                        setAutoReading(!autoReadingActive)
                        viewModel.hideMenu()
                    },
                    bionicReadingEnabled = uiState.bionicReadingEnabled,
                    onBionicReadingToggle = {
                        viewModel.saveBionicReadingEnabled(!viewModel.uiState.value.bionicReadingEnabled)
                    },
                    foreignLanguageModeEnabled = uiState.foreignLanguageMode.takeIf {
                        com.huangder.lumibooks.edition.editionHasForeignLanguageMode &&
                            uiState.book?.format?.supportsTextReading == true &&
                            uiState.book?.format != BookFormat.MARKDOWN
                    },
                    onForeignLanguageModeToggle = ::toggleForeignLanguageMode,
                    comicModeEnabled = uiState.comicModeEnabled,
                    onComicModeToggle = { viewModel.saveComicMode(!viewModel.uiState.value.comicModeEnabled) },
                    onSwitchComicReader = viewModel::requestEpubComicReader,
                    onEditClick = openTxtEditor,
                    onEncodingClick = {
                        viewModel.hideMenu()
                        showTxtEncodingDialog = true
                    },
                    onTocRuleClick = {
                        viewModel.hideMenu()
                        rulesSheetTab = ReaderRuleTab.TOC
                    }
                )
            }

            if (uiState.totalPages > 0 || uiState.useNewEngine ||
                uiState.isEpubChapterHandoffInProgress
            ) {
                val chapterTitle = displayedMenuSnapshot.chapterTitle
                val bookProgressPercent = displayedMenuSnapshot.bookProgressPercent
                val catalogScope by viewModel.catalogProgressScope.collectAsState()
                val catalogChapterIndex = displayedMenuSnapshot.chapterIndex.takeIf {
                    catalogScope == CatalogProgressScope.CHAPTER
                }
                val markdownCatalogPosition = if (isMarkdownNative && catalogChapterIndex != null) {
                    viewModel.markdownCatalogPosition(uiState.epubLocatorJson)
                } else null
                val catalogProgressPercent = when {
                    catalogChapterIndex == null -> bookProgressPercent
                    markdownCatalogPosition != null -> {
                        val (range, offset) = markdownCatalogPosition
                        catalogPageProgressPercent(offset - range.first, range.last - range.first + 1)
                    }
                    isContinuousScrollMode || isBookLayoutContinuousScroll -> chapterFraction * 100f
                    else -> catalogPageProgressPercent(displayedMenuSnapshot.pageIndex, displayedMenuSnapshot.pageCount)
                }

                // 底部渐变遮罩
                val menuAlpha = remember { Animatable(0f) }
                val menuOffset = remember { Animatable(60f) }
                val menuScope = rememberCoroutineScope()
                LaunchedEffect(uiState.isMenuVisible, eInkMode, motionEnabled) {
                    if (eInkMode) {
                        menuAlpha.snapTo(if (uiState.isMenuVisible) 1f else 0f)
                        menuOffset.snapTo(if (uiState.isMenuVisible) 0f else 60f)
                    } else if (!motionEnabled) {
                        menuOffset.snapTo(0f)
                        menuAlpha.animateTo(
                            if (uiState.isMenuVisible) 1f else 0f,
                            tween(if (uiState.isMenuVisible) 120 else 100)
                        )
                    } else if (uiState.isMenuVisible) {
                        menuOffset.snapTo(60f)
                        menuScope.launch { menuAlpha.animateTo(1f, tween(LumiMotion.MenuEnterMillis)) }
                        menuScope.launch { menuOffset.animateTo(0f, tween(LumiMotion.MenuEnterMillis, easing = AppEasing.Smooth)) }
                    } else {
                        menuScope.launch { menuAlpha.animateTo(0f, tween(LumiMotion.MenuExitMillis)) }
                        menuScope.launch { menuOffset.animateTo(60f, tween(LumiMotion.MenuExitMillis, easing = AppEasing.Accelerate)) }
                    }
                }

                if (!isLiquidGlass) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            // 竖向工具栏布局底部只剩一行胶囊，遮罩随之变矮
                            .height(
                                when {
                                    readerControlBinding != null -> maxOf(
                                        220.dp,
                                        readerCustomBottomBarHeight(
                                            placeReaderControls(
                                                readerControlSettings.textBottom.visibleSlots(readerControlBinding),
                                                readerControlSettings.textBottom.columns
                                            ).rowCount,
                                            rememberReaderBarCell(ReaderBar.BOTTOM)
                                        )
                                    )
                                    useSideReaderMenu -> 132.dp
                                    else -> 220.dp
                                }
                            )
                            .align(Alignment.BottomCenter)
                            .graphicsLayer { alpha = menuAlpha.value }
                            .then(
                                if (eInkMode) {
                                    Modifier.background(menuBgColor)
                                } else {
                                    Modifier.background(
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to menuBgColor.copy(alpha = 0f),
                                                0.2f to menuBgColor.copy(alpha = 0.4f),
                                                0.5f to menuBgColor.copy(alpha = 0.8f),
                                                0.8f to menuBgColor.copy(alpha = 0.95f),
                                                1.0f to menuBgColor
                                            )
                                        )
                                    )
                                }
                            )
                    )
                }

                // 胶囊菜单
                Box(modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = menuAlpha.value; translationY = menuOffset.value }
                ) {
                    FloatingReaderMenu(
                        visible = uiState.isMenuVisible,
                        onCatalogBoundsChanged = { bounds ->
                            ttsCatalogBounds = bounds.translate(Offset(0f, -menuOffset.value))
                        },
                        chapterTitle = chapterTitle,
                        chapterTitles = uiState.chapterTitles,
                        chapterCount = uiState.chapterCount,
                        excludeLeadingCover = uiState.excludeLeadingCoverFromProgress,
                        bookProgressPercent = bookProgressPercent,
                        catalogChapterIndex = catalogChapterIndex,
                        catalogProgressPercent = catalogProgressPercent,
                        globalPageLabel = globalPageLabel,
                        currentPage = displayCurrentPage,
                        chapterPageCount = displayPageCount,
                        rightPageIndex = displayRightPageIndex,
                        rightChapterIndex = displayRightChapterIndex,
                        currentChapterIndex = displayedMenuSnapshot.chapterIndex,
                        capsuleBgColor = capsuleBgColor,
                        capsuleContentColor = if (isLiquidGlass && (!isBookLayout || isMarkdownNative)) menuContentColor else capsuleContentColor,
                        catalogProgressColor = catalogProgressColor,
                        glassContentScrimColor = readerGlassContentScrim,
                        forceSolidCapsules = forceNativeGlassFallback,
                        canGoToPreviousChapter = uiState.currentChapterIndex > 0,
                        canGoToNextChapter = uiState.currentChapterIndex < uiState.chapterCount - 1,
                        onCatalogClick = {
                            viewModel.hideMenu()
                            showToc = true
                        },
                        onPreviousChapterClick = { goToAdjacentChapter(-1) },
                        onNextChapterClick = { goToAdjacentChapter(1) },
                        onBookmarkClick = {
                            viewModel.hideMenu()
                            showNotesList = true
                        },
                        onSearchClick = {
                            viewModel.hideMenu()
                            showSearch = true
                        },
                        onThemeClick = {
                            viewModel.hideMenu()
                            requestCloseTheme = false
                            showThemeSheet = true
                        },
                        onCatalogProgressDragStart = {
                            catalogDragReturnLocation = captureReaderLocation()
                        },
                        onCatalogProgressDragEnd = { finalProgress ->
                            val target = mapCatalogProgress(
                                finalProgress, uiState.chapterCount, catalogChapterIndex,
                                uiState.excludeLeadingCoverFromProgress
                            )
                            val source = catalogDragReturnLocation
                            catalogDragReturnLocation = null
                            if (target != null) when {
                                isContinuousScrollMode -> {
                                    beginManualReaderNavigation()
                                    if (source != null) { linkReturnLocation = source; linkReturnToken++ }
                                    if (isMarkdownNative) {
                                        val destination = markdownCatalogPosition?.first?.let { range ->
                                            val offset = range.first + pageIndexForChapterFraction(
                                                target.chapterFraction, range.last - range.first + 1
                                            )
                                            EpubNavigationDestination.Locator(
                                                JSONObject().put("version", 3).put("href", "document.md")
                                                    .put("textPosition", offset).toString()
                                            )
                                        } ?: EpubNavigationDestination.Page(
                                            index = 0, chapterFraction = target.chapterFraction
                                        )
                                        navigateEpub(
                                            EpubNavigationOrigin.PROGRESS,
                                            target.chapterIndex,
                                            destination,
                                            false
                                        )
                                    } else {
                                        continuousScrollRequests.tryEmit(
                                            ContinuousScrollRequest(
                                                target.chapterIndex,
                                                target.chapterFraction
                                            )
                                        )
                                    }
                                }
                                isBookLayout -> {
                                    val expectedPage = if (target.chapterIndex == uiState.currentChapterIndex) {
                                        pageIndexForChapterFraction(
                                            target.chapterFraction,
                                            uiState.totalPages
                                        )
                                    } else {
                                        0
                                    }
                                    val destinationDiffers = source != null &&
                                        (source.chapterIndex != target.chapterIndex ||
                                            source.pageIndex != expectedPage)

                                    epubSearchRequest = null
                                    epubLocatorRequest = null
                                    epubPageRequest = null
                                    navigateEpub(
                                        EpubNavigationOrigin.PROGRESS,
                                        target.chapterIndex,
                                        EpubNavigationDestination.Page(
                                            index = 0,
                                            chapterFraction = target.chapterFraction
                                        ),
                                        true
                                    )
                                    if (destinationDiffers) {
                                        linkReturnLocation = source
                                        linkReturnToken += 1
                                    }
                                }
                                else -> {
                                    beginManualReaderNavigation()
                                    val readView = readViewRef.value
                                    readView?.jumpToChapterFraction(target.chapterIndex, target.chapterFraction)
                                    val destination = readView?.getCurrentLocation()
                                        ?.let { captureReaderLocation(it.first, it.second) }
                                    if (source != null && destination != null && source != destination) {
                                        linkReturnLocation = source
                                        linkReturnToken += 1
                                    }
                                }
                            }
                        },
                        onCatalogProgressDragCancel = {
                            catalogDragReturnLocation = null
                        },
                        sideRailItemSize = sideRailItemSize,
                        customLayout = readerControlBinding?.let { readerControlSettings.textBottom },
                        controlBinding = menuControlBinding,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                // 底部阅读状态
                if (!uiState.isMenuVisible && (!isBookLayout || firstContentReported)) {
                    // 选字过程中的引导提示：开始选字 → 拖到页角翻页；翻到新页 → 单击目标结尾。
                    // 拖拽期间 selectionState 会被清空（菜单收起），所以同时看 isSelectionDragging，
                    // 保证拖动过程中提示常驻。
                    val selectionHintText = when {
                        isBookLayout || isContinuousScrollMode -> null
                        selectionState == null && !isSelectionDragging -> null
                        selectionCrossPage ->
                            stringResource(R.string.reader_selection_hint_tap_target)
                        else -> stringResource(R.string.reader_selection_hint_switch_page)
                    }
                    ReaderPageCornerOverlay(
                        chapterTitle = chapterTitle,
                        bookProgressPercent = bookProgressPercent,
                        globalPageLabel = globalPageLabel,
                        scrollPageLabel = scrollPageLabel,
                        reserveTopCornerSpace = cornerButtonVisible,
                        currentPage = displayCurrentPage,
                        chapterPageCount = displayPageCount,
                        rightPageIndex = displayRightPageIndex,
                        rightChapterIndex = displayRightChapterIndex,
                        currentChapterIndex = displayedMenuSnapshot.chapterIndex,
                        // 四角信息区边距独立可调；未设置过的边沿用正文边距 / 旧版默认位置。
                        leftMarginDp = uiState.readerCornerMargins.resolvedLeftDp(uiState.marginLeftDp),
                        rightMarginDp = uiState.readerCornerMargins.resolvedRightDp(uiState.marginRightDp),
                        topMarginDp = uiState.readerCornerMargins.resolvedTopDp(),
                        bottomMarginDp = uiState.readerCornerMargins.resolvedBottomDp(),
                        topLeft = if (!cornerButtonVisible || returnSide != ReaderReturnSide.LEFT) {
                            uiState.readerTopLeftContent
                        } else {
                            ReaderCornerContent.NONE
                        },
                        topRight = if (cornerButtonVisible && returnSide == ReaderReturnSide.RIGHT)
                            ReaderCornerContent.NONE else uiState.readerTopRightContent,
                        bottomLeft = uiState.readerBottomLeftContent,
                        bottomRight = uiState.readerBottomRightContent,
                        contentColor = Color(readerTextColorInt).copy(alpha = 0.45f),
                        selectionHintText = selectionHintText,
                        onFooterTopChanged = { ttsFooterTop = it },
                        padForNavigationBar = !isBookLayout,
                        modifier = Modifier.fillMaxSize(),
                        bottomControls = if (!isAnySheetOpen && (effectiveLineGuide || autoReadingActive)) {
                            {
                                ReaderAidControls(
                                    viewModel = viewModel,
                                    showLineGuide = effectiveLineGuide,
                                    showAutoReading = autoReadingActive,
                                    autoReadingPaused = autoReadingPaused,
                                    onPauseToggle = { autoReadingPaused = !autoReadingPaused },
                                    onAutoReadingClose = { setAutoReading(false) },
                                    lineGuideLevel = uiState.lineGuideDimLevel,
                                    autoReadingSpeed = uiState.autoReadingSpeed,
                                    backgroundColor = menuBgColor,
                                    contentColor = menuContentColor,
                                    forceSolid = forceNativeGlassFallback
                                )
                            }
                        } else null
                    )
                }
            }

            if (autoReadingAtChapterEnd && isBookLayout && !isAnySheetOpen &&
                uiState.currentChapterIndex < uiState.chapterCount - 1
            ) {
                LiquidGlassSurface(
                    role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
                    controlEdge = true,
                    shape = AppRoundedCornerShape(24.dp),
                    fallbackColor = menuBgColor,
                    onClick = {
                        autoReadingAtChapterEnd = false
                        autoReadingPaused = false
                        viewModel.nextChapter()
                    },
                    forceFallback = forceNativeGlassFallback,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 20.dp, bottom = 18.dp)
                ) {
                    Text(
                        text = stringResource(R.string.auto_reading_next_chapter),
                        color = menuContentColor,
                        fontSize = AppType.BodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                    )
                }
            }

            ReaderTtsFloatingHost(
                visible = ttsState.activeBookId == uiState.book?.id &&
                    ttsState.playbackState != TtsPlaybackState.IDLE &&
                    !isAnySheetOpen,
                readerMenuVisible = uiState.isMenuVisible,
                position = readerTtsPosition,
                onPositionChange = viewModel::saveReaderTtsPosition,
                footerTopInWindow = ttsFooterTop,
                catalogBoundsInWindow = ttsCatalogBounds,
                revealKey = ttsRevealKey,
                horizontalInset = sideRailItemWidth?.plus(32.dp) ?: 24.dp,
                menuEnterMillis = READER_MENU_CAPSULE_ENTER_MILLIS
            ) { placement ->
                val allowConcurrentPlayback by viewModel.ttsAllowConcurrentPlayback.collectAsState(false)
                TtsPlayerPanel(
                    placement = placement,
                    allowConcurrentPlayback = allowConcurrentPlayback,
                    onAllowConcurrentPlaybackChange = viewModel::saveTtsAllowConcurrentPlayback,
                    chapterTitle = ttsCurrentPage?.location?.chapterIndex
                        ?.let { ttsChapter ->
                            uiState.chapterTitles.getOrNull(ttsChapter)
                                ?.trim()
                                ?.takeIf { it.isNotEmpty() }
                        }
                        ?: liveChapterTitle,
                    playbackState = ttsState.playbackState,
                    pauseDuration = ttsState.pauseDuration,
                    onPauseDurationChange = viewModel::setTtsPauseDuration,
                    highlightStyle = ttsHighlightStyle,
                    onHighlightStyleChange = viewModel::saveTtsReaderHighlightStyle,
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
                    onReturnToProgress = returnToTtsProgress,
                    onStartFromCurrentPage = {
                        viewModel.dismissManualListeningBrowsePrompt()
                        startTtsFromCurrentPage(false)
                    },
                    showFromCurrentPage = canShowListeningBrowsePrompt && manualListeningBrowse?.showPrompt == true,
                    canReturnToProgress = when {
                        spokenTextVisible != null -> !spokenTextVisible
                        ttsAutoFollowEnabled && (isContinuousScrollMode || isBookLayoutContinuousScroll) -> false
                        else -> ttsCurrentPage?.location?.let { location ->
                            val left = location.chapterIndex == uiState.currentChapterIndex &&
                                location.pageIndex == uiState.currentPageIndex
                            val right = location.chapterIndex == (uiState.rightChapterIndex ?: uiState.currentChapterIndex) &&
                                location.pageIndex == uiState.rightPageIndex
                            !left && !right
                        } == true
                    },
                    readerMenuVisible = uiState.isMenuVisible,
                    readerBackgroundColor = composeBgColor,
                    readerContentColor = Color(readerTextColorInt),
                    forceSolidSurface = forceNativeGlassFallback
                )
            }

            val darkMaskOpacity = uiState.activeThemeDarkMaskOpacity()
            if (darkMaskOpacity > 0f) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = darkMaskOpacity))
                )
            }

            if (readerActive && firstContentReported && !uiState.isMenuVisible && !isAnySheetOpen &&
                !finishPageVisible && !finishPageCovering && epubRenderFailure == null && failedEpubNavigation == null &&
                ttsStartPrompt == null && selectionState == null && !isSelectionDragging
            ) {
                ReaderSearchNavigation(
                    results = searchResults,
                    backgroundColor = menuBgColor,
                    contentColor = menuContentColor,
                    backdrop = activeReaderGlassBackdrop,
                    contentScrimColor = readerGlassContentScrim,
                    forceSolid = eInkMode || forceNativeGlassFallback,
                    navigationEnabled = epubNavigationRequest == null,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onShowResults = { showSearch = true },
                    onResultClick = ::openSearchResult,
                    onClose = ::closeSearchResults
                )
            }

            readerCatalogSheet()
            readerThemeSheet()
            readerRulesSheet()
            readerSearchSheets()
            advancedSettingsSession?.SaveableStateProvider("advanced-settings", readerAdvancedSheet)

        }

        epubNavigationRequest?.takeIf {
            it.operationId == visibleEpubNavigationId &&
                epubNavigationStage != EpubNavigationStage.ANIMATING &&
                (it.showLoadingPage || isBookLayoutContinuousScroll)
        }?.let { request ->
            EpubNavigationLoadingOverlay(
                chapterTitle = uiState.chapterTitles
                    .getOrNull(request.targetChapterIndex)
                    .orEmpty()
                    .ifBlank {
                        context.getString(
                            R.string.reader_chapter_fallback,
                            request.targetChapterIndex + 1
                        )
                    },
                stage = epubNavigationStage,
                backgroundColor = composeBgColor,
                contentColor = Color(readerTextColorInt),
                onCancel = { clearCancelledEpubNavigation(epubNavigationRequest) },
                compact = isBookLayoutContinuousScroll || request.origin == EpubNavigationOrigin.PAGE_TURN,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        failedEpubNavigation?.let { (request, reason) ->
            EpubNavigationFailureBar(
                reason = reason,
                backgroundColor = composeBgColor,
                contentColor = Color(readerTextColorInt),
                onRetry = {
                    failedEpubNavigation = null
                    if (request.origin != EpubNavigationOrigin.LISTENING_RESUME ||
                        capturedListeningJump?.let(viewModel::isListeningResumeJumpCurrent) == true) {
                        submitEpubNavigation(request.origin, request.targetChapterIndex,
                            request.destination, request.showLoadingPage)
                    }
                },
                onDismiss = {
                    failedEpubNavigation = null
                    clearCancelledEpubNavigation(request)
                },
                onSwitchLayout = {
                    failedEpubNavigation = null
                    if (request.origin == EpubNavigationOrigin.LISTENING_RESUME) {
                        clearCancelledEpubNavigation(request)
                    }
                    viewModel.fallbackFromUnsupportedEpubWebView()
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
        epubRenderFailure?.takeIf { isBookLayout }?.let { failure ->
            EpubRenderFailureOverlay(
                failure = failure,
                backgroundColor = composeBgColor,
                contentColor = Color(readerTextColorInt),
                onRetry = { epubRenderFailure = null; epubRetryToken++ },
                onSwitchLayout = {
                    failure.lastSuccessfulPosition?.let {
                        viewModel.onEpubPageCommitted(it.chapterIndex, it.pageIndex, it.pageCount, it.locatorJson)
                    }
                    epubRenderFailure = null
                    viewModel.fallbackFromUnsupportedEpubWebView()
                },
                onClose = exitReader
            )
        }
    }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalLiquidGlassContrastEnabled provides (uiState.readerButtonContrastEnabled && !eInkMode),
        com.huangder.lumibooks.ui.components.LocalLiquidGlassBackdrop provides activeReaderGlassBackdrop
    ) {
    com.huangder.lumibooks.ui.components.LiquidGlassDialogHost(
        modifier = Modifier.fillMaxSize(), backdrop = activeReaderGlassBackdrop
    ) {
    Box(
        Modifier
            .fillMaxSize()
            .background(composeBgColor)
            .readerStatusBarPadding()
            .semantics { testTagsAsResourceId = true }
            .testTag(
                if (firstContentReported) READER_CONTENT_READY_TAG else READER_CONTENT_LOADING_TAG
            )
            .onGloballyPositioned { coordinates ->
                readerRootWindowPosition.value = coordinates.positionInWindow()
                readerRootSize.value = coordinates.size
            }
    ) {
        readerPage()
        if (!firstContentReported) {
            // Keep the renderer drawing behind the paper so it can finish restoring its viewport.
            Box(Modifier.matchParentSize().background(composeBgColor.copy(alpha = 1f)))
        }
        readerOverlays()

    // ── 笔记/高亮列表 ──
    NotesListSheet(
        visible = showNotesList,
        requestClose = requestCloseNotesList,
        glassBackdrop = activeReaderGlassBackdrop,
        forceSolid = forceNativeGlassFallback,
        notes = viewModel.notes.collectAsState().value.let { all -> remember(all) { all.filterNot { it.isInkStroke } } },
        onNoteClick = noteClick@ { note ->
            if (note.isStale) {
                Toast.makeText(context, R.string.markdown_original_changed, Toast.LENGTH_SHORT).show()
                return@noteClick
            }
            beginManualReaderNavigation()
            if (isBookLayout) {
                scope.launch {
                val displayed = viewModel.displayedEpubNote(note) ?: return@launch
                val chapterTextLength = viewModel.getChapterTextLength(note.chapterIndex).coerceAtLeast(1)
                val chapterHref = epubSession?.chapterHref(note.chapterIndex).orEmpty()
                val locatorJson = displayed.startLocatorJson
                    ?.takeIf { isEpubLocatorForChapter(it, chapterHref) }
                    ?: createEpubFallbackLocator(
                        href = chapterHref,
                        charOffset = displayed.startPosition,
                        chapterTextLength = chapterTextLength,
                        exact = displayed.selectedText,
                        chapterText = viewModel.getChapterText(note.chapterIndex)
                    )
                epubSearchRequest = null
                epubPageRequest = null
                epubLocatorRequest = null
                navigateEpub(
                    EpubNavigationOrigin.NOTE,
                    note.chapterIndex,
                    locatorJson?.let { EpubNavigationDestination.Locator(it) }
                        ?: EpubNavigationDestination.ChapterStart,
                    true
                )
                }
            } else if (isContinuousScrollMode) {
                scope.launch {
                    val resolved = viewModel.resolveReaderNoteForNavigation(note) ?: return@launch
                    continuousScrollRequests.value = ContinuousScrollRequest(
                        resolved.chapterIndex, characterOffset = resolved.startPosition
                    )
                }
            } else {
                scope.launch {
                    val resolved = viewModel.resolveReaderNoteForNavigation(note) ?: return@launch
                    readViewRef.value?.jumpToCharacter(resolved.chapterIndex, resolved.startPosition)
                }
            }
            showNotesList = false
            requestCloseNotesList = false
        },
        onEditTags = annotationTagState::edit,
        onShareNote = { note -> showExcerpt(note.selectedText, note.note, note.chapterIndex) },
        onDeleteNote = { note -> viewModel.deleteNote(note) },
        onDismiss = { showNotesList = false; requestCloseNotesList = false }
    )

    LocalDictionarySheet(
        query = localDictionaryQuery,
        glassBackdrop = activeReaderGlassBackdrop,
        forceSolid = forceNativeGlassFallback || eInkMode,
        onDismiss = {
            localDictionaryQuery = null
            dismissSelectionMenu()
        },
        onExternal = {
            val request = localDictionaryQuery?.let { prepareDictionaryLookup(context, it) }
            if (request == null || request.apps.isEmpty()) {
                Toast.makeText(context, R.string.dictionary_no_app, Toast.LENGTH_SHORT).show()
            } else {
                dictionaryLookupText = request.normalizedText
                dictionaryAppOptions = request.apps
                showDictionaryAppPicker = true
                localDictionaryQuery = null
            }
        },
        onWebSearch = {
            val query = localDictionaryQuery.orEmpty()
            localDictionaryQuery = null
            dismissSelectionMenu()
            webSearchQuery = query
            showWebSearch = true
        },
        vocabulary = if (com.huangder.lumibooks.edition.editionHasForeignLanguageMode) {
            DictionaryVocabularyOptions(
                autoRecord = effectiveForeignMode,
                lookupContext = {
                    val anchor = dictionaryLookupAnchor
                    val sentence = anchor?.takeIf { !isBookLayout && it.chapterIndex >= 0 }?.let { a ->
                        val text = readViewRef.value?.slotManager?.cachedChapterText(a.chapterIndex)
                            ?: if (isContinuousScrollMode) runCatching { viewModel.getChapterText(a.chapterIndex) }.getOrNull()
                            else null
                        text?.let { com.huangder.lumibooks.vocabulary.ContextSentence.extract(it, a.start, a.end) }
                    }
                    com.huangder.lumibooks.vocabulary.VocabularyLookupContext(
                        bookId = bookId,
                        sentence = sentence,
                        chapterIndex = anchor?.chapterIndex ?: -1,
                        charOffset = anchor?.start ?: -1,
                        locatorJson = anchor?.locatorJson
                    )
                },
                requireAccess = foreignModeGate,
                onOpenVocabulary = { com.huangder.lumibooks.edition.openEditionVocabulary(context, bookId) }
            )
        } else null
    )

    // ── 文字选择自定义菜单 ──
    fun selectionForAction(): SelectionState? {
        val menu = selectionState ?: return null
        if (menu.annotationOnly) return menu
        if (!isContinuousScrollMode || isMarkdownNative) return menu
        val current = continuousSelectionController.currentSelection()
        val text = continuousSelectionController.activeView?.text
        if (current == null || text == null || current.chapterIndex != menu.chapterIndex) {
            dismissSelectionMenu()
            return null
        }
        return menu.copy(charStart = current.start, charEnd = current.end,
            selectedText = text.subSequence(current.start, current.end).toString())
    }
    val replaceSelectedAnnotationColor: (String, Int) -> Unit = { type, slot ->
        selectionForAction()?.let { selection ->
            applyAnnotationColor(viewModel, selection, type, slot)
        }
        selectionState = null
        clearActiveTextSelection()
    }
    val removeSelectedAnnotation: (String) -> Unit = { type ->
        selectionForAction()?.let { selection ->
            removeAnnotation(viewModel, selection, type)
        }
        selectionState = null
        clearActiveTextSelection()
    }
    ReaderCopyFeedback(copyFeedback) { copyFeedback = 0 }
    BackHandler(enabled = choosingHighlight) { choosingHighlight = false }
    SelectionMenuOverlay(
        showColorPicker = choosingHighlight,
        onChooseHighlight = { choosingHighlight = true },
        onColorPicked = { slot ->
            selectionForAction()?.let { selection ->
                createSelectionAnnotation(viewModel, selection, "highlight", slot)?.let { annotationTagState.quickTarget = it to false }
            }
            selectionState = null
            resetSelectionSubmenus()
            clearActiveTextSelection()
        },
        state = selectionState.takeIf { localDictionaryQuery == null },
        readerTheme = renderingTheme,
        glassBackdrop = activeReaderGlassBackdrop,
        forceSolidSurface = forceNativeGlassFallback,
        isDragging = isSelectionDragging,
        dismissOnBackgroundTap = !isVerticalWriting,
        reappearKey = menuReappearKey,
        showDictionaryAppPicker = showDictionaryAppPicker,
        showSettings = showMenuSettings,
        dictionaryAppOptions = dictionaryAppOptions,
        isTxtBook = uiState.book?.format?.name == "TXT",
        selectionMenuItems = uiState.selectionMenuItems,
        onDismiss = { dismissSelectionMenu() },
        onHighlight = {
            selectionForAction()?.let { selection ->
                createSelectionAnnotation(viewModel, selection, "highlight")?.let { annotationTagState.quickTarget = it to false }
            }
            selectionState = null
            resetSelectionSubmenus()
            clearActiveTextSelection()
        },
        onUnderline = {
            selectionForAction()?.let { selection ->
                createSelectionAnnotation(viewModel, selection, "underline")?.let { annotationTagState.quickTarget = it to false }
            }
            selectionState = null
            resetSelectionSubmenus()
            clearActiveTextSelection()
        },
        onNote = {
            val fresh = if (isBookLayout || isContinuousScrollMode) null else readViewRef.value?.getSelectionInfo()
            if (fresh != null) {
                pendingSelection = PendingSelection(
                    fresh.selectedText, fresh.chapterIndex,
                    fresh.startPosition,
                    fresh.endPosition
                )
                showNoteInput = true
            } else {
                selectionForAction()?.let { selection ->
                    pendingSelection = PendingSelection(
                        selection.selectedText,
                        selection.chapterIndex,
                        selection.charStart,
                        selection.charEnd,
                        selection.startLocatorJson,
                        selection.endLocatorJson
                    )
                    showNoteInput = true
                }
            }
            selectionState = null
            clearActiveTextSelection()
        },
        onExcerpt = {
            selectionForAction()?.let { selection ->
                val fresh = if (selection.annotationOnly || isBookLayout || isContinuousScrollMode) null
                    else readViewRef.value?.getSelectionInfo()
                showExcerpt(fresh?.selectedText ?: selection.selectedText,
                    selection.existingNote?.note.orEmpty(), fresh?.chapterIndex ?: selection.chapterIndex)
            }
            dismissSelectionMenu()
        },
        onSearch = {
            val query = if (isBookLayout || isContinuousScrollMode) {
                selectionForAction()?.selectedText
            } else {
                readViewRef.value?.getSelectionInfo()?.selectedText ?: selectionForAction()?.selectedText
            }
            if (query != null) {
                showSearch = true
                searchQuery = query
                submitSearch(query)
            }
            selectionState = null
            clearActiveTextSelection()
        },
        onWebSearch = {
            val query = if (isBookLayout || isContinuousScrollMode) {
                selectionForAction()?.selectedText
            } else {
                readViewRef.value?.getSelectionInfo()?.selectedText ?: selectionForAction()?.selectedText
            }
            if (!query.isNullOrBlank()) {
                webSearchQuery = query
                showWebSearch = true
            }
            selectionState = null
            clearActiveTextSelection()
        },
        onDictionary = {
            try {
                val fresh = if (isBookLayout || isContinuousScrollMode) null else readViewRef.value?.getSelectionInfo()
                val text = fresh?.selectedText ?: selectionForAction()?.selectedText
                if (!text.isNullOrBlank()) {
                    dictionaryLookupAnchor = if (fresh != null) {
                        DictionaryLookupAnchor(fresh.chapterIndex, fresh.startPosition, fresh.endPosition, null)
                    } else selectionForAction()?.let {
                        DictionaryLookupAnchor(it.chapterIndex, it.charStart, it.charEnd, it.startLocatorJson)
                    }
                    showDictionaryAppPicker = false
                    epubDictionarySelection = selectionForAction()?.takeIf { isBookLayout }?.let { selection ->
                        val start = selection.startLocatorJson
                        val end = selection.endLocatorJson
                        if (start != null && end != null) {
                            EpubDictionarySelection(start, end, selection.selectedText)
                        } else null
                    }
                    localDictionaryQuery = text
                }
            } catch (throwable: Throwable) {
                Log.w(DICTIONARY_LOOKUP_TAG, "Failed to open dictionary app picker", throwable)
                Toast.makeText(context, R.string.dictionary_no_app, Toast.LENGTH_SHORT).show()
            }
        },
        onDictionaryAppSelected = { appOption ->
            if (selectionForAction() == null) return@SelectionMenuOverlay
            if (launchDictionaryLookup(context, dictionaryLookupText, appOption)) {
                selectionState = null
                resetSelectionSubmenus()
                clearActiveTextSelection()
            }
        },
        onCopy = {
            val fresh = if (isBookLayout || isContinuousScrollMode) null else readViewRef.value?.getSelectionInfo()
            val text = fresh?.selectedText ?: selectionForAction()?.selectedText ?: return@SelectionMenuOverlay
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("selected", text))
            copyFeedback++
            selectionState = null
            clearActiveTextSelection()
        },
        onViewNote = {
            // 🔥 查看/修改笔记：打开 NoteInputSheet 预填原笔记文字
            val existing = selectionForAction()?.existingNote
            if (existing != null) {
                editingNote = storedNotes.firstOrNull { it.syncId == existing.syncId } ?: existing
                noteInputText = existing.note
                showNoteInput = true
            }
            selectionState = null
            clearActiveTextSelection()
        },
        onEditHighlightTags = {
            selectionForAction()?.overlappingHighlights?.firstOrNull()?.syncId?.takeIf { it.isNotEmpty() }?.let { annotationTagState.editingTarget = it to false }
            selectionState = null
        },
        onEditUnderlineTags = {
            selectionForAction()?.overlappingUnderlines?.firstOrNull()?.syncId?.takeIf { it.isNotEmpty() }?.let { annotationTagState.editingTarget = it to false }
            selectionState = null
        },
        onChangeHighlightColor = { slot ->
            replaceSelectedAnnotationColor("highlight", slot)
        },
        onChangeUnderlineColor = { slot ->
            replaceSelectedAnnotationColor("underline", slot)
        },
        onChangeUnderlineStyle = { mode ->
            selectionForAction()?.let { selection ->
                updateUnderlineStyle(viewModel, selection, mode)
            }
            selectionState = null
            clearActiveTextSelection()
        },
        onDeleteHighlight = {
            removeSelectedAnnotation("highlight")
        },
        onDeleteUnderline = {
            removeSelectedAnnotation("underline")
        },
        onReplace = {
            // 替换功能：仅TXT书籍支持
            if (uiState.book?.format?.name != "TXT") {
                Toast.makeText(context, R.string.replace_not_available, Toast.LENGTH_SHORT).show()
                return@SelectionMenuOverlay
            }
            val fresh = if (isBookLayout || isContinuousScrollMode) null else readViewRef.value?.getSelectionInfo()
            val text = fresh?.selectedText ?: selectionForAction()?.selectedText
            if (text != null) {
                val chapterIndex = fresh?.chapterIndex ?: selectionForAction()?.chapterIndex
                val readerStart = fresh?.startPosition ?: selectionForAction()?.charStart
                val readerEnd = fresh?.endPosition ?: selectionForAction()?.charEnd
                val sourceRange = if (chapterIndex != null && readerStart != null && readerEnd != null) {
                    viewModel.resolveTxtSourceRange(chapterIndex, readerStart, readerEnd)
                } else {
                    null
                }
                replaceSelection = ReplaceSelectionInfo(
                    selectedText = text,
                    chapterIndex = chapterIndex,
                    charStart = sourceRange?.start,
                    charEnd = sourceRange?.endExclusive
                )
            }
            selectionState = null
            clearActiveTextSelection()
            if (text != null) {
                scope.launch {
                    // The selection glass must leave the layout tree before the replacement
                    // overlay starts sampling the reader backdrop.
                    withFrameNanos { }
                    withFrameNanos { }
                    showReplaceInput = true
                }
            }
        },
        onMenuSettings = {
            if (selectionForAction() == null) return@SelectionMenuOverlay
            showMenuSettings = true
        }
    )

    // ── 浮动菜单设置 Dialog ──
    excerptRequest?.let { request ->
        ExcerptSheet(request, onClose = { excerptRequest = null }, glassBackdrop = activeReaderGlassBackdrop)
    }

    SelectionMenuSettingsDialog(
        visible = showMenuSettings,
        backdrop = activeReaderGlassBackdrop,
        currentItems = uiState.selectionMenuItems,
        onDismiss = { showMenuSettings = false },
        onSave = { items ->
            viewModel.saveSelectionMenuItems(items)
            showMenuSettings = false
        }
    )

    // ── 替换输入 Sheet ──
    ReaderReplaceInputSheet(
        visible = showReplaceInput,
        glassBackdrop = activeReaderGlassBackdrop,
        selection = replaceSelection,
        viewModel = viewModel,
        onDismiss = {
            showReplaceInput = false
            replaceSelection = null
        }
    )

    ReaderFirstOpenHints(
        epub = uiState.showEpubLayoutHint,
        mobi = uiState.showMobiLayoutHint,
        txtEncoding = uiState.showTxtEncodingHint,
        backdrop = activeReaderGlassBackdrop,
        viewModel = viewModel
    )

    if (!uiState.showEpubLayoutHint && !uiState.showMobiLayoutHint &&
        !uiState.showTxtEncodingHint && readerActive) {
        TtsStartDialog(
            position = ttsStartPrompt,
            chapterTitle = ttsStartPrompt?.let {
                uiState.chapterTitles.getOrNull(it.chapterIndex)?.takeIf(String::isNotBlank)
                    ?: stringResource(R.string.chapter_number, it.chapterIndex + 1)
            }.orEmpty(),
            paperColor = Color(customBackgroundThemeColorInt), contentColor = Color(readerTextColorInt),
            eInkMode = eInkMode, backdrop = activeReaderGlassBackdrop,
            onDismiss = viewModel::dismissTtsStart, onChoose = viewModel::chooseTtsStart
        )
    }

    TtsExitDialog(
        visible = showTtsExitDialog && readerActive,
        floatingSubtitlesEnabled = floatingSubtitlesEnabled,
        paperColor = Color(customBackgroundThemeColorInt), contentColor = Color(readerTextColorInt),
        eInkMode = eInkMode, backdrop = activeReaderGlassBackdrop,
        onDismiss = { showTtsExitDialog = false },
        onExit = { keep, remember -> viewModel.chooseTtsReaderExit(keep, remember, completeReaderExit) }
    )

    ReaderTxtConfigurationDialogs(
        uiState = uiState,
        showEncoding = showTxtEncodingDialog,
        backdrop = activeReaderGlassBackdrop,
        viewModel = viewModel,
        onEncodingDismiss = { showTxtEncodingDialog = false }
    )

    ReaderExternalLinkDialog(
        href = pendingExternalLink,
        backdrop = activeReaderGlassBackdrop,
        onDismiss = { pendingExternalLink = null },
        onOpen = { href ->
            pendingExternalLink = null
            openExternalBookLink(context, href)
        }
    )

    if (uiState.markdownSourceUpdated && !uiState.isLoading) {
        LiquidGlassAlertDialog(
            onDismissRequest = viewModel::dismissMarkdownUpdate,
            backdrop = activeReaderGlassBackdrop,
            titleText = stringResource(R.string.markdown_source_updated),
            text = { Text(stringResource(R.string.markdown_source_updated_body), color = AppColors.TextSecondary, lineHeight = 22.sp) },
            actions = listOf(
                AppDialogAction(
                    text = stringResource(R.string.markdown_source_update),
                    onClick = viewModel::updateMarkdownSource,
                    role = AppDialogActionRole.Primary,
                    tintedColor = AppColors.Accent,
                    contentColor = AppColors.OnAccent
                ),
                AppDialogAction(
                    text = stringResource(R.string.markdown_keep_snapshot),
                    onClick = viewModel::dismissMarkdownUpdate,
                    role = AppDialogActionRole.Cancel,
                    contentColor = AppColors.TextPrimary
                )
            ))
    }

    ReaderSelectionNoteSheet(
        visible = showNoteInput,
        requestClose = requestCloseNoteInput,
        glassBackdrop = activeReaderGlassBackdrop,
        keepReaderViewport = isBookLayout,
        noteText = noteInputText,
        onTextChange = { noteInputText = it },
        editingNote = editingNote,
        availableTags = availableAnnotationTags,
        pendingSelection = pendingSelection,
        viewModel = viewModel,
        onConfirmed = {
            editingNote = null
            pendingSelection = null
            noteInputText = ""
            clearActiveTextSelection()
        },
        onDismissed = {
            showNoteInput = false
            requestCloseNoteInput = false
            pendingSelection = null
            editingNote = null
            noteInputText = ""
        }
    )

    ReaderBookmarkRemarkSheet(
        onCreateTag = viewModel::createAnnotationTag,
        bookmarkId = pendingBookmarkRemarkId,
        text = bookmarkRemarkText,
        backdrop = activeReaderGlassBackdrop,
        keepReaderViewport = isBookLayout,
        onTextChange = { bookmarkRemarkText = it },
        tags = bookmarkRemarkTags,
        availableTags = availableAnnotationTags,
        onTagsChange = { bookmarkRemarkTags = it },
        onConfirm = { id, remark ->
            viewModel.updateBookmarkRemarkAndTags(id, remark, bookmarkRemarkTags)
            annotationTagState.quickTarget = null
        },
        onDismiss = { pendingBookmarkRemarkId = null; bookmarkRemarkText = "" }
    )
    ReaderAnnotationTagControls(
        backdrop = activeReaderGlassBackdrop,
        quickTarget = annotationTagState.quickTarget.takeIf { pendingBookmarkRemarkId == null },
        editingTarget = annotationTagState.editingTarget,
        bookmarks = bookmarks,
        notes = notes,
        availableTags = availableAnnotationTags,
        viewModel = viewModel,
        onQuickClick = annotationTagState::openQuick,
        onEditorDismiss = annotationTagState::dismissEditor
    )

    if (!isBookLayout) {
        val preview = readerImagePreview
        val session = epubSession
        if (preview != null && session != null) {
            EpubImagePreviewOverlay(
                session = session,
                imageAdjustments = uiState.imageAdjustments.forDisplay(eInkMode),
                request = preview,
                progress = readerImagePreviewProgress.value,
                onDismissRequest = dismissReaderImagePreview
            )
        }
    }

    if (finishPageVisible && !isContinuousScrollMode) {
        val lastChapter = (uiState.chapterCount - 1).coerceAtLeast(0)
        val entrance = when {
            isBookLayoutContinuousScroll || effectivePageTransition == "scroll" -> BookFinishEntrance.FROM_BOTTOM
            eInkMode || effectivePageTransition == "fade" || effectivePageTransition == "none" -> BookFinishEntrance.FADE
            isVerticalWriting -> BookFinishEntrance.FROM_LEFT
            isBookLayout && epubSession?.pageProgressionDirection(lastChapter) ==
                com.huangder.lumibooks.util.epub.EpubPageProgressionDirection.RTL -> BookFinishEntrance.FROM_LEFT
            else -> BookFinishEntrance.FROM_RIGHT
        }
        BookFinishOverlay(
            bookId = bookId,
            entrance = entrance,
            colors = BookFinishColors(Color(readerBackgroundColorInt), Color(readerTextColorInt)),
            actions = finishPageActions,
            dialogBackdrop = activeReaderGlassBackdrop,
            pull = finishPull,
            dismissRequest = finishPageDismissRequest,
            onCoveringChanged = { finishPageCovering = it }
        )
    }
}
}
}
}

@Composable
private fun ReaderExternalLinkDialog(
    href: String?,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit
) {
    if (href == null) return
    LiquidGlassAlertDialog(
        onDismissRequest = onDismiss,
        backdrop = backdrop,
        titleText = stringResource(R.string.reader_external_link_title),
        text = { Text(stringResource(R.string.reader_external_link_message, href),
            color = AppColors.TextSecondary, lineHeight = 22.sp,
            modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) },
        actions = listOf(
            AppDialogAction(
                text = stringResource(R.string.reader_external_link_open),
                onClick = { onOpen(href) },
                role = AppDialogActionRole.Primary,
                tintedColor = AppColors.Accent,
                contentColor = AppColors.OnAccent
            ),
            AppDialogAction(
                text = stringResource(R.string.cancel),
                onClick = onDismiss,
                role = AppDialogActionRole.Cancel,
                contentColor = AppColors.TextPrimary
            )
        ))
}

@Composable
private fun ReaderTxtConfigurationDialogs(
    uiState: ReaderUiState,
    showEncoding: Boolean,
    backdrop: Backdrop?,
    viewModel: ReaderViewModel,
    onEncodingDismiss: () -> Unit
) {
    val context = LocalContext.current
    if (showEncoding) {
        TxtEncodingDialog(
            currentEncoding = uiState.txtEncoding,
            activeCharsetName = uiState.txtActiveCharsetName,
            isEncodingChanging = uiState.isTxtEncodingChanging,
            backdrop = backdrop,
            onEncodingSelected = viewModel::saveTxtEncoding,
            onDismiss = onEncodingDismiss
        )
    }
}

@Composable
private fun ReaderPageCornerOverlay(
    chapterTitle: String,
    bookProgressPercent: Float,
    globalPageLabel: String,
    scrollPageLabel: String? = null,
    reserveTopCornerSpace: Boolean = false,
    currentPage: Int,
    chapterPageCount: Int,
    rightPageIndex: Int? = null,
    rightChapterIndex: Int? = null,
    currentChapterIndex: Int? = null,
    leftMarginDp: Float,
    rightMarginDp: Float,
    topMarginDp: Float,
    bottomMarginDp: Float,
    topLeft: ReaderCornerContent,
    topRight: ReaderCornerContent,
    bottomLeft: ReaderCornerContent,
    bottomRight: ReaderCornerContent,
    contentColor: Color,
    /** 选字引导提示：与底部两个角信息同一水平线居中显示；null 表示不显示。 */
    selectionHintText: String? = null,
    onFooterTopChanged: (Float?) -> Unit = {},
    padForNavigationBar: Boolean = true,
    modifier: Modifier = Modifier,
    bottomControls: (@Composable () -> Unit)? = null
) {
    val hasBottomCorners = bottomLeft != ReaderCornerContent.NONE || bottomRight != ReaderCornerContent.NONE
    val hasFooter = hasBottomCorners || selectionHintText != null
    if (!hasFooter) {
        LaunchedEffect(Unit) { onFooterTopChanged(null) }
    }
    Box(modifier = modifier) {
        if (topLeft != ReaderCornerContent.NONE || topRight != ReaderCornerContent.NONE) {
            ReaderCornerStatusRow(
                left = topLeft,
                right = topRight,
                chapterTitle = chapterTitle,
                bookProgressPercent = bookProgressPercent,
                globalPageLabel = globalPageLabel,
                scrollPageLabel = scrollPageLabel,
                reserveCornerSpace = reserveTopCornerSpace,
                currentPage = currentPage,
                chapterPageCount = chapterPageCount,
                rightPageIndex = rightPageIndex,
                rightChapterIndex = rightChapterIndex,
                currentChapterIndex = currentChapterIndex,
                contentColor = contentColor,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        start = leftMarginDp.coerceAtLeast(0f).dp,
                        top = topMarginDp.coerceAtLeast(0f).dp,
                        end = rightMarginDp.coerceAtLeast(0f).dp
                    )
            )
        }
        if (hasFooter || bottomControls != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .then(if (padForNavigationBar) Modifier.navigationBarsPadding() else Modifier)
                    .padding(bottom = if (hasFooter) bottomMarginDp.coerceAtLeast(0f).dp else 18.dp)
            ) {
                if (bottomControls != null) {
                    Box(
                        Modifier.padding(
                            start = leftMarginDp.coerceAtLeast(8f).dp,
                            bottom = if (hasFooter) 8.dp else 0.dp
                        )
                    ) {
                        bottomControls()
                    }
                }
                if (hasFooter) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(
                                start = leftMarginDp.coerceAtLeast(0f).dp,
                                end = rightMarginDp.coerceAtLeast(0f).dp
                            )
                            .onGloballyPositioned { onFooterTopChanged(it.boundsInWindow().top) }
                    ) {
                        if (hasBottomCorners) {
                            ReaderCornerStatusRow(
                                left = bottomLeft,
                                right = bottomRight,
                                chapterTitle = chapterTitle,
                                bookProgressPercent = bookProgressPercent,
                                globalPageLabel = globalPageLabel,
                                scrollPageLabel = scrollPageLabel,
                                currentPage = currentPage,
                                chapterPageCount = chapterPageCount,
                                rightPageIndex = rightPageIndex,
                                rightChapterIndex = rightChapterIndex,
                                currentChapterIndex = currentChapterIndex,
                                contentColor = contentColor,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                        if (selectionHintText != null) {
                            Text(
                                text = selectionHintText,
                                color = contentColor.copy(alpha = 0.75f),
                                fontSize = AppType.Caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderCornerStatusRow(
    left: ReaderCornerContent,
    right: ReaderCornerContent,
    chapterTitle: String,
    bookProgressPercent: Float,
    globalPageLabel: String,
    scrollPageLabel: String? = null,
    reserveCornerSpace: Boolean = false,
    currentPage: Int,
    chapterPageCount: Int,
    rightPageIndex: Int? = null,
    rightChapterIndex: Int? = null,
    currentChapterIndex: Int? = null,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    val leftUsesFullRow = !reserveCornerSpace && readerLeftCornerUsesFullRow(left, right)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            ReaderCornerContentValue(
                content = left,
                chapterTitle = chapterTitle,
                bookProgressPercent = bookProgressPercent,
                globalPageLabel = globalPageLabel,
                scrollPageLabel = scrollPageLabel,
                currentPage = currentPage,
                chapterPageCount = chapterPageCount,
                rightPageIndex = rightPageIndex,
                rightChapterIndex = rightChapterIndex,
                currentChapterIndex = currentChapterIndex,
                contentColor = contentColor,
                alignEnd = false
            )
        }
        if (!leftUsesFullRow) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd
            ) {
                ReaderCornerContentValue(
                    content = right,
                    chapterTitle = chapterTitle,
                    bookProgressPercent = bookProgressPercent,
                    globalPageLabel = globalPageLabel,
                    scrollPageLabel = scrollPageLabel,
                    currentPage = currentPage,
                    chapterPageCount = chapterPageCount,
                    rightPageIndex = rightPageIndex,
                    rightChapterIndex = rightChapterIndex,
                    currentChapterIndex = currentChapterIndex,
                    contentColor = contentColor,
                    alignEnd = true
                )
            }
        }
    }
}

@Composable
internal fun ReaderCornerContentValue(
    content: ReaderCornerContent,
    chapterTitle: String,
    bookProgressPercent: Float,
    globalPageLabel: String,
    scrollPageLabel: String? = null,
    currentPage: Int,
    chapterPageCount: Int,
    rightPageIndex: Int? = null,
    rightChapterIndex: Int? = null,
    currentChapterIndex: Int? = null,
    contentColor: Color,
    alignEnd: Boolean
) {
    val pageLabel = if (chapterPageCount <= 0) "… / …" else formatReaderPageLabel(
        currentPage, rightPageIndex, chapterPageCount, rightChapterIndex, currentChapterIndex
    )
    when (content) {
        ReaderCornerContent.NONE -> Unit
        ReaderCornerContent.BATTERY -> ReaderBatteryStatus(contentColor)
        ReaderCornerContent.TIME -> ReaderTimeStatus(contentColor)
        ReaderCornerContent.TIME_BATTERY -> Row(
            modifier = Modifier.fillMaxWidth().clipToBounds(),
            horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReaderTimeStatus(contentColor, Modifier.weight(1f, fill = false))
            ReaderCornerSeparator(contentColor)
            ReaderBatteryStatus(contentColor)
        }
        ReaderCornerContent.CHAPTER_INFO_PAGE_NUMBER,
        ReaderCornerContent.CHAPTER_INFO_BOOK_PROGRESS -> Row(
            modifier = Modifier.fillMaxWidth().clipToBounds(),
            horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = chapterTitle,
                color = contentColor,
                fontSize = AppType.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            ReaderCornerSeparator(contentColor)
            Text(
                text = if (content == ReaderCornerContent.CHAPTER_INFO_PAGE_NUMBER) pageLabel
                    else formatReadingProgressPercent(bookProgressPercent),
                color = contentColor,
                fontSize = AppType.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        else -> Text(
            text = when (content) {
                ReaderCornerContent.CHAPTER_INFO -> chapterTitle
                ReaderCornerContent.BOOK_PROGRESS -> formatReadingProgressPercent(bookProgressPercent)
                ReaderCornerContent.CHAPTER_PROGRESS -> scrollPageLabel.orEmpty()
                ReaderCornerContent.GLOBAL_PAGE_NUMBER -> globalPageLabel
                ReaderCornerContent.PAGE_NUMBER -> pageLabel
                ReaderCornerContent.PAGE_NUMBER_BOOK_PROGRESS ->
                    "$pageLabel · ${formatReadingProgressPercent(bookProgressPercent)}"
                ReaderCornerContent.GLOBAL_PAGE_NUMBER_BOOK_PROGRESS ->
                    "$globalPageLabel · ${formatReadingProgressPercent(bookProgressPercent)}"
                else -> ""
            },
            color = contentColor,
            fontSize = AppType.Caption,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
            // 章节标题可能很长，角落信息区只留一行，超出部分用省略号而非换行。
            maxLines = readerCornerContentMaxLines(content),
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ReaderCornerSeparator(contentColor: Color) {
    Text(text = " · ", color = contentColor, fontSize = AppType.Caption, maxLines = 1)
}

@Composable
private fun ReaderTimeStatus(contentColor: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var timeText by remember { mutableStateOf(formatReaderClock(context, System.currentTimeMillis())) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            timeText = formatReaderClock(context, now)
            delay(60_000L - now % 60_000L)
        }
    }
    Text(
        text = timeText,
        color = contentColor,
        fontSize = AppType.Caption,
        lineHeight = AppType.Caption,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

internal fun formatReaderClock(context: Context, timestampMillis: Long): String {
    val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "hh:mm a"
    return java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault())
        .format(java.util.Date(timestampMillis))
}

@Composable
internal fun ReaderBatteryStatus(contentColor: Color, modifier: Modifier = Modifier) {
    val batteryPercent = rememberBatteryPercentage()
    val batteryDescription = stringResource(R.string.reader_battery_level, batteryPercent)
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = batteryDescription
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalBatteryIcon(
            batteryPercent = batteryPercent,
            color = contentColor,
            modifier = Modifier
                .alignBy { it.measuredHeight }
                .offset(y = 1.dp)
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = "$batteryPercent%",
            color = contentColor,
            fontSize = AppType.Caption,
            lineHeight = AppType.Caption,
            maxLines = 1,
            modifier = Modifier.alignByBaseline()
        )
    }
}

@Composable
private fun HorizontalBatteryIcon(
    batteryPercent: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    val bodyShape = AppRoundedCornerShape(3.dp)
    val fillShape = AppRoundedCornerShape(1.5.dp)
    val terminalShape = AppRoundedCornerShape(0.75.dp)
    Canvas(modifier = modifier.width(21.dp).height(11.dp)) {
        val strokeWidth = 1.dp.toPx()
        val terminalWidth = 1.5.dp.toPx()
        val terminalGap = 0.75.dp.toPx()
        val bodyWidth = size.width - terminalWidth - terminalGap
        drawAppShape(
            shape = bodyShape,
            color = color.copy(alpha = 0.62f),
            size = Size(bodyWidth, size.height),
            style = Stroke(width = strokeWidth)
        )
        val innerPadding = 1.75.dp.toPx()
        val fillWidth = ((bodyWidth - innerPadding * 2f) *
            (batteryPercent.coerceIn(0, 100) / 100f)).coerceAtLeast(0f)
        if (fillWidth > 0f) {
            drawAppShape(
                shape = fillShape,
                color = if (batteryPercent <= 20) Color(0xFFFF453A) else color,
                topLeft = Offset(innerPadding, innerPadding),
                size = Size(fillWidth, (size.height - innerPadding * 2f).coerceAtLeast(0f))
            )
        }
        drawAppShape(
            shape = terminalShape,
            color = color.copy(alpha = 0.62f),
            topLeft = Offset(bodyWidth + terminalGap, size.height * 0.32f),
            size = Size(terminalWidth, size.height * 0.4f)
        )
    }
}

@Composable
private fun rememberBatteryPercentage(): Int {
    val context = LocalContext.current.applicationContext
    val batteryManager = remember(context) {
        context.getSystemService(BatteryManager::class.java)
    }
    var batteryPercent by remember(context) {
        mutableIntStateOf(
            batteryManager
                ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { it in 0..100 }
                ?: 0
        )
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (level >= 0 && scale > 0) {
                    batteryPercent = ((level * 100f) / scale).toInt().coerceIn(0, 100)
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    return batteryPercent
}

private fun isEpubLocatorForChapter(locatorJson: String, chapterHref: String): Boolean {
    if (chapterHref.isBlank()) return false
    return runCatching { JSONObject(locatorJson).optString("href") == chapterHref }.getOrDefault(false)
}

private fun EpubNavigationOrigin?.toTtsPageChangeOrigin(): TtsPageChangeOrigin? = when (this) {
    EpubNavigationOrigin.TTS -> TtsPageChangeOrigin.TTS_FOLLOW
    EpubNavigationOrigin.LISTENING_RESUME -> TtsPageChangeOrigin.LAYOUT
    else -> null
}

private fun markdownListeningLocator(offset: Int): String = JSONObject()
    .put("version", 3).put("href", "document.md").put("textPosition", offset).toString()

private fun createEpubListeningLocator(session: BookRenderSession?, chapter: Int, offset: Int): String? {
    val href = session?.chapterHref(chapter)?.takeIf { it.isNotBlank() } ?: return null
    val length = runCatching { session.searchText(chapter).length }.getOrDefault(0).coerceAtLeast(offset)
    return JSONObject().put("version", 2).put("href", href)
        .put("listeningAnchor", true).put("textPosition", offset).put("textLength", length)
        .put("progression", offset.toDouble() / length.coerceAtLeast(1)).toString()
}

private fun createEpubFallbackLocator(
    href: String,
    charOffset: Int,
    chapterTextLength: Int,
    exact: String = "",
    chapterText: CharSequence? = null
): String? {
    if (href.isBlank()) return null
    val progression = charOffset.coerceAtLeast(0).toDouble() / chapterTextLength.coerceAtLeast(1).toDouble()
    val safeOffset = charOffset.coerceIn(0, chapterText?.length ?: chapterTextLength)
    val safeEnd = (safeOffset + exact.length).coerceAtMost(chapterText?.length ?: safeOffset)
    return JSONObject()
        .put("version", 2)
        .put("href", href)
        .put("textPosition", safeOffset)
        .put("textLength", chapterText?.length ?: chapterTextLength)
        .put("textOffset", 0)
        .put("exact", exact)
        .put(
            "prefix",
            chapterText?.subSequence(maxOf(0, safeOffset - 32), safeOffset)?.toString().orEmpty()
        )
        .put(
            "suffix",
            chapterText?.subSequence(safeEnd, minOf(chapterText.length, safeEnd + 32))?.toString().orEmpty()
        )
        .put("progression", progression.coerceIn(0.0, 1.0))
        .toString()
}

private fun isExternalBookLink(href: String): Boolean {
    val uri = runCatching { android.net.Uri.parse(href.trim()) }.getOrNull() ?: return false
    return uri.scheme?.lowercase() in setOf("http", "https", "mailto", "tel")
}

private fun openExternalBookLink(context: Context, href: String): Boolean {
    val uri = runCatching { android.net.Uri.parse(href.trim()) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    if (scheme !in setOf("http", "https", "mailto", "tel")) return false

    return runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
    }.isSuccess
}

/**
 * 旧 WebView 路径（PDF 格式保留使用）。
 * 简化版：单 WebView，无跨章 conveyor。
 */
@Composable
private fun LegacyWebViewContent(
    uiState: ReaderUiState,
    viewModel: ReaderViewModel,
    bgColor: Color
) {
    if (uiState.chapterHtml.isEmpty()) return

    val context = LocalContext.current
    val currentFontSize = remember { mutableFloatStateOf(uiState.fontSize) }
    val currentTheme = remember { mutableStateOf(uiState.readerTheme) }
    var prevFontSize by remember { mutableFloatStateOf(uiState.fontSize) }
    var prevTheme by remember { mutableStateOf(uiState.readerTheme) }
    val webViewRef = remember { mutableStateOf<WebView?>(null) }

    // JS bridge for PDF (simplified)
    val bridge = remember {
        object {
            @android.webkit.JavascriptInterface
            fun onPageChanged(page: Int, total: Int) {
                viewModel.onPageChanged(page, total)
            }
            @android.webkit.JavascriptInterface
            fun onCenterTap() { viewModel.toggleMenu() }
            @android.webkit.JavascriptInterface
            fun onPaginationComplete() { viewModel.onPaginationDone() }
            @android.webkit.JavascriptInterface
            fun onPageFlip(dir: Int) {}
            @android.webkit.JavascriptInterface
            fun onChapterFlipReady(dir: Int) {
                if (dir > 0) viewModel.nextChapter() else viewModel.previousChapter()
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.apply {
                    javaScriptEnabled = true
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    builtInZoomControls = false
                    displayZoomControls = false
                }
                addJavascriptInterface(bridge, "AndroidBridge")
                val bgJs = when (uiState.readerTheme) {
                    "night" -> "#1a1a1a"; "sepia" -> "#f5e6d3"; "green" -> "#e8f5e9"; else -> "#ffffff"
                }
                val textJs = when (uiState.readerTheme) {
                    "night" -> "#e0e0e0"; "sepia" -> "#3e2723"; "green" -> "#1b5e20"; else -> "#333333"
                }
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        val fs = currentFontSize.floatValue
                        view?.postDelayed({
                            val js = """
(function(){
var vw=innerWidth,vh=innerHeight;
var b=document.body;b.style.margin='0';b.style.padding='0';b.style.overflow='hidden';
b.style.width=vw+'px';b.style.height=vh+'px';
b.style.visibility='visible';
try{AndroidBridge.onPaginationComplete();}catch(e){}
try{AndroidBridge.onPageChanged(0,1);}catch(e){}
})();
""".trimIndent()
                            view.evaluateJavascript(js) {}
                        }, 300)
                    }
                }
                setBackgroundColor(android.graphics.Color.parseColor(bgJs))
                webViewRef.value = this
            }
        },
        update = { webView ->
            currentFontSize.floatValue = uiState.fontSize
            currentTheme.value = uiState.readerTheme
            val html = viewModel.getChapterHtml(uiState.currentChapterIndex)
            val tag = webView.tag as? String
            if (html.isNotEmpty() && tag != html.hashCode().toString()) {
                webView.tag = html.hashCode().toString()
                webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
            val bgJs = when (uiState.readerTheme) {
                "night" -> "#1a1a1a"; "sepia" -> "#f5e6d3"; "green" -> "#e8f5e9"; else -> "#ffffff"
            }
            val textJs = when (uiState.readerTheme) {
                "night" -> "#e0e0e0"; "sepia" -> "#3e2723"; "green" -> "#1b5e20"; else -> "#333333"
            }
            webView.evaluateJavascript("document.body.style.background='$bgJs';document.body.style.color='$textJs';document.body.style.fontSize='${uiState.fontSize}px';") {}
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun ReaderFirstOpenHintDialog(
    title: String,
    message: String,
    confirmText: String,
    backdrop: Backdrop?,
    onDismissRequest: () -> Unit,
    onConfirm: (doNotShowAgain: Boolean) -> Unit
) {
    var doNotShowAgain by remember(title) { mutableStateOf(false) }

    LiquidGlassAlertDialog(
        onDismissRequest = onDismissRequest,
        backdrop = backdrop,
        contentScrimColor = AppColors.CardBg.copy(alpha = 0.78f),
        backgroundScrimColor = Color.Black.copy(alpha = 0.10f),
        fallbackBlurRadius = 0.dp,
        transparencyOverride = 0.28f,
        titleText = title,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = message,
                    color = AppColors.TextSecondary,
                    lineHeight = 22.sp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { doNotShowAgain = !doNotShowAgain },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = doNotShowAgain,
                        onCheckedChange = null
                    )
                    Text(
                        text = stringResource(R.string.reader_first_open_hint_do_not_show_again),
                        color = AppColors.TextPrimary
                    )
                }
            }
        },
        actions = listOf(
            AppDialogAction(
                text = confirmText,
                onClick = { onConfirm(doNotShowAgain) },
                role = AppDialogActionRole.Primary,
                tintedColor = AppColors.Accent,
                contentColor = AppColors.OnAccent
            )
        ))
}

@Composable
private fun TxtEncodingDialog(
    currentEncoding: TxtEncoding,
    activeCharsetName: String,
    isEncodingChanging: Boolean,
    backdrop: Backdrop?,
    onEncodingSelected: (TxtEncoding) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedEncoding by remember { mutableStateOf(currentEncoding) }
    LaunchedEffect(currentEncoding, isEncodingChanging) {
        if (!isEncodingChanging) selectedEncoding = currentEncoding
    }

    LiquidGlassAlertDialog(
        onDismissRequest = onDismiss,
        backdrop = backdrop,
        contentScrimColor = AppColors.CardBg.copy(alpha = 0.82f),
        backgroundScrimColor = Color.Black.copy(alpha = 0.10f),
        fallbackBlurRadius = 0.dp,
        transparencyOverride = 0.24f,
        titleText = stringResource(R.string.txt_encoding_dialog_title),
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.txt_encoding_dialog_message, activeCharsetName),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Footnote
                    )
                    if (isEncodingChanging) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = AppColors.Accent,
                            strokeWidth = 2.dp
                        )
                    }
                }
                TxtEncoding.entries.chunked(2).forEach { rowEncodings ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowEncodings.forEach { encoding ->
                            TxtEncodingCapsule(
                                encoding = encoding,
                                activeCharsetName = activeCharsetName,
                                selected = encoding == selectedEncoding,
                                enabled = !isEncodingChanging,
                                onClick = {
                                    if (encoding != selectedEncoding) {
                                        selectedEncoding = encoding
                                        onEncodingSelected(encoding)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowEncodings.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        },
        actions = listOf(
            AppDialogAction(
                text = stringResource(R.string.confirm),
                onClick = onDismiss,
                role = AppDialogActionRole.Primary,
                tintedColor = AppColors.Accent,
                contentColor = AppColors.OnAccent
            )
        ))
}

@Composable
private fun TxtEncodingCapsule(
    encoding: TxtEncoding,
    activeCharsetName: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (selected) AppColors.Accent else AppColors.BgGray
    val contentColor = if (selected) AppColors.OnAccent else AppColors.TextPrimary
    val label = when (encoding) {
        TxtEncoding.AUTO -> stringResource(R.string.txt_encoding_auto, activeCharsetName)
        TxtEncoding.UTF_8 -> stringResource(R.string.txt_encoding_utf8)
        TxtEncoding.GB18030 -> stringResource(R.string.txt_encoding_gb18030)
        TxtEncoding.BIG5 -> stringResource(R.string.txt_encoding_big5)
        TxtEncoding.UTF_16LE -> stringResource(R.string.txt_encoding_utf16le)
        TxtEncoding.UTF_16BE -> stringResource(R.string.txt_encoding_utf16be)
        TxtEncoding.SHIFT_JIS -> stringResource(R.string.txt_encoding_shift_jis)
        TxtEncoding.EUC_KR -> stringResource(R.string.txt_encoding_euc_kr)
        TxtEncoding.WINDOWS_1252 -> stringResource(R.string.txt_encoding_windows_1252)
    }

    LiquidGlassSurface(
        role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
        controlEdge = true,
        shape = AppRoundedCornerShape(50),
        fallbackColor = backgroundColor,
        contentScrimColor = backgroundColor.copy(alpha = if (selected) 0.86f else 0.52f),
        transparencyOverride = if (selected) 0.12f else 0.34f,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp),
        onClick = onClick,
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                ControlIcon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = label,
                color = contentColor,
                fontSize = AppType.Caption,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 2,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun ReaderTopBar(
    title: String,
    onBack: () -> Unit,
    customLayout: ReaderBarLayout? = null,
    customBottomLayout: ReaderBarLayout? = null,
    controlBinding: ReaderControlBinding? = null,
    sideRailItemSize: DpSize? = null,
    horizontalActions: Boolean = false,
    bgColor: Color = Color.White,
    contentColor: Color = AppColors.TextPrimary,
    glassContentScrimColor: Color = Color.Transparent,
    forceSolidButtons: Boolean = false,
    isTtsActive: Boolean = false,
    onTtsClick: () -> Unit = {},
    isBookmarked: Boolean = false,
    onBookmarkToggle: () -> Unit = {},
    supportsHighlightRules: Boolean = false,
    onHighlightRulesClick: () -> Unit = {},
    onReplacementRulesClick: (() -> Unit)? = null,
    isTxtBook: Boolean = false,
    bookFormat: String = "",
    lineGuideAvailable: Boolean = false,
    lineGuideEnabled: Boolean = false,
    onLineGuideToggle: () -> Unit = {},
    autoReadingAvailable: Boolean = false,
    autoReadingEnabled: Boolean = false,
    onAutoReadingToggle: () -> Unit = {},
    bionicReadingEnabled: Boolean = false,
    onBionicReadingToggle: () -> Unit = {},
    foreignLanguageModeEnabled: Boolean? = null,
    onForeignLanguageModeToggle: () -> Unit = {},
    comicModeEnabled: Boolean = false,
    onComicModeToggle: () -> Unit = {},
    onSwitchComicReader: () -> Unit = {},
    onEditClick: () -> Unit = {},
    onEncodingClick: () -> Unit = {},
    onTocRuleClick: () -> Unit = {}
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    val controlBackground = if (forceSolidButtons) {
        if (contentColor == Color.White) Color(0xFF3A3A3C) else Color(0xFFF2F2F7)
    } else if (contentColor == Color.White) {
        Color.Black.copy(alpha = 0.28f)
    } else {
        Color(0xFFF2F2F7).copy(alpha = 0.8f)
    }
    if (customLayout != null && customBottomLayout != null && controlBinding != null) {
        ReaderCustomTopBar(
            title = title,
            onBack = onBack,
            layout = customLayout,
            bottomLayout = customBottomLayout,
            binding = controlBinding,
            style = ReaderControlStyle(controlBackground, contentColor, glassContentScrimColor, forceSolidButtons),
            bgColor = bgColor
        )
        return
    }
    val menuHost = LocalLiquidGlassMenuHost.current
    val moreMenuId = remember { Any() }
    val isMoreMenuExpanded = menuHost?.activeMenu?.sourceId == moreMenuId
    val currentLineGuideEnabled by rememberUpdatedState(lineGuideEnabled)
    val currentAutoReadingEnabled by rememberUpdatedState(autoReadingEnabled)
    val currentBionicReadingEnabled by rememberUpdatedState(bionicReadingEnabled)
    val currentForeignLanguageModeEnabled by rememberUpdatedState(foreignLanguageModeEnabled)
    val currentComicModeEnabled by rememberUpdatedState(comicModeEnabled)
    val currentOnLineGuideToggle by rememberUpdatedState(onLineGuideToggle)
    val currentOnAutoReadingToggle by rememberUpdatedState(onAutoReadingToggle)
    val currentOnBionicReadingToggle by rememberUpdatedState(onBionicReadingToggle)
    val currentOnForeignLanguageModeToggle by rememberUpdatedState(onForeignLanguageModeToggle)
    val currentOnComicModeToggle by rememberUpdatedState(onComicModeToggle)
    var moreAnchorBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val moreMenuItems = buildList {
        if (supportsHighlightRules) add(LiquidGlassMenuItem(stringResource(R.string.highlight_rules_title), AppIcons.Code) { onHighlightRulesClick() })
        if (onReplacementRulesClick != null) add(LiquidGlassMenuItem(
            stringResource(R.string.replacement_title), AppIcons.ArrowsLeftRight, onClick = onReplacementRulesClick
        ))
        if (lineGuideAvailable) add(LiquidGlassMenuItem(stringResource(R.string.line_guide), AppIcons.Rows,
            selectedState = { currentLineGuideEnabled }) { currentOnLineGuideToggle() })
        if (autoReadingAvailable) add(LiquidGlassMenuItem(stringResource(R.string.auto_reading), AppIcons.Speedometer,
            selectedState = { currentAutoReadingEnabled }) { currentOnAutoReadingToggle() })
        if (foreignLanguageModeEnabled != null) add(LiquidGlassMenuItem(
            stringResource(ReaderControl.FOREIGN_LANGUAGE_MODE.labelRes()),
            ReaderControl.FOREIGN_LANGUAGE_MODE.icon(active = foreignLanguageModeEnabled),
            selectedState = { currentForeignLanguageModeEnabled == true }
        ) { currentOnForeignLanguageModeToggle() })
        if (readerFormatSupportsBookLayout(bookFormat)) {
            add(LiquidGlassMenuItem(stringResource(R.string.comic_mode), AppIcons.Image,
                selectedState = { currentComicModeEnabled }) { currentOnComicModeToggle() })
        }
        if (readerFormatSupportsEpubFeatures(bookFormat) && BookFormat.fromExtension(bookFormat.orEmpty())?.isWord != true) {
            add(LiquidGlassMenuItem(stringResource(R.string.epub_comic_switch), AppIcons.Image) { onSwitchComicReader() })
        }
        if (readerFormatSupportsText(bookFormat)) {
            add(LiquidGlassMenuItem(stringResource(R.string.bionic_reading), AppIcons.TextB,
                selectedState = { currentBionicReadingEnabled }) { currentOnBionicReadingToggle() })
        }
        if (isTxtBook) {
            add(LiquidGlassMenuItem(stringResource(R.string.reader_edit), AppIcons.PencilSimple) { onEditClick() })
            add(LiquidGlassMenuItem(stringResource(R.string.reader_switch_encoding), AppIcons.TextAa) { onEncodingClick() })
            add(LiquidGlassMenuItem(stringResource(R.string.reader_txt_toc_rule), AppIcons.Gear) { onTocRuleClick() })
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(when {
                horizontalActions -> 112.dp
                sideRailItemSize != null -> 82.dp + sideRailItemSize.height * 3 + 20.dp
                else -> (82 + 3 * 46).dp
            })
    ) {
        if (!isLiquidGlass) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to bgColor,
                                0.3f to bgColor,
                                0.6f to bgColor.copy(alpha = 0.85f),
                                0.85f to bgColor.copy(alpha = 0.3f),
                                1.0f to bgColor.copy(alpha = 0f)
                            )
                        )
                    )
            )
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(start = 28.dp, top = if (horizontalActions) 12.dp else READER_MENU_TOP_PADDING,
                    end = if (sideRailItemSize != null) READER_SIDE_RAIL_EDGE_PADDING else 28.dp,
                    bottom = 0.dp),
            verticalAlignment = Alignment.Top
        ) {
            ReaderTopBarButton(
                icon = AppIcons.CaretLeft,
                contentDescription = stringResource(R.string.reader_back),
                tint = contentColor,
                backgroundColor = controlBackground,
                contentScrimColor = glassContentScrimColor,
                    forceSolid = forceSolidButtons,
                onClick = onBack
            )
            ReaderTitleCapsule(
                title = title,
                contentColor = contentColor.copy(alpha = if (isLiquidGlass && !forceSolidButtons) 0.88f else 1f),
                fallbackColor = controlBackground,
                glassContentScrimColor = glassContentScrimColor,
                isLiquidGlass = isLiquidGlass,
                forceFallback = forceSolidButtons,
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.Top)
                    .padding(horizontal = 8.dp)
            )
            // Short landscape windows keep the header actions in one row.
            Box(
                modifier = Modifier.width(if (horizontalActions) 128.dp else sideRailItemSize?.width ?: 36.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                val actions: @Composable () -> Unit = {
                    ReaderTopBarButton(
                        icon = AppIcons.Headphones,
                        contentDescription = stringResource(R.string.tts_listen),
                        tint = if (isTtsActive) AppColors.Accent else contentColor,
                        backgroundColor = controlBackground,
                        contentScrimColor = glassContentScrimColor,
                        forceSolid = forceSolidButtons,
                        sideRailItemSize = sideRailItemSize,
                        onClick = onTtsClick
                    )
                    ReaderTopBarButton(
                        icon = AppIcons.Bookmark.resolve(isBookmarked),
                        contentDescription = stringResource(R.string.reader_bookmark),
                        tint = if (isBookmarked) AppColors.Accent else contentColor,
                        backgroundColor = controlBackground,
                        contentScrimColor = glassContentScrimColor,
                        forceSolid = forceSolidButtons,
                        sideRailItemSize = sideRailItemSize,
                        onClick = onBookmarkToggle
                    )
                    if (readerFormatSupportsText(bookFormat)) {
                        ReaderTopBarButton(
                            icon = AppIcons.DotsThreeVertical,
                            contentDescription = stringResource(R.string.more_options),
                            tint = if (isMoreMenuExpanded) AppColors.Accent else contentColor,
                            backgroundColor = controlBackground,
                            contentScrimColor = glassContentScrimColor,
                            forceSolid = forceSolidButtons,
                            sideRailItemSize = sideRailItemSize,
                            onClick = {
                                if (menuHost != null && moreAnchorBounds != androidx.compose.ui.geometry.Rect.Zero) {
                                    menuHost.toggle(
                                        LiquidGlassMenuSpec(
                                            anchorBounds = moreAnchorBounds,
                                            sourceId = moreMenuId,
                                            width = 176.dp,
                                            items = moreMenuItems,
                                            anchorCornerRadius = 18.dp,
                                            surfaceColor = bgColor,
                                            contentColor = contentColor,
                                            forceSolid = forceSolidButtons
                                        )
                                    )
                                }
                            },
                            modifier = Modifier
                                .liquidGlassMenuAnchor(moreMenuId)
                                .onGloballyPositioned { moreAnchorBounds = it.boundsInWindow() }
                        )
                    }
                }
                if (horizontalActions) {
                    Row(horizontalArrangement = Arrangement.spacedBy(READER_MENU_ITEM_GAP)) { actions() }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(READER_MENU_ITEM_GAP)
                    ) { actions() }
                }
                // TXT overflow is rendered by the shared LiquidGlassMenuHost.
            }
        }
    }
}

@Composable
private fun ReaderMoreMenu(
    backgroundColor: Color,
    contentColor: Color,
    glassContentScrimColor: Color,
    forceSolid: Boolean,
    items: List<Triple<ImageVector, String, () -> Unit>>,
    onSelect: ((() -> Unit)) -> Unit
) {
    LiquidGlassSurface(
        role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
        controlEdge = true,
        shape = AppRoundedCornerShape(16.dp),
        fallbackColor = backgroundColor,
        contentScrimColor = glassContentScrimColor,
        forceFallback = forceSolid,
        modifier = Modifier
            .widthIn(min = 190.dp, max = 240.dp)
            .padding(top = 44.dp, end = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            items.forEach { (icon, label, action) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(action) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = label,
                        color = contentColor,
                        fontSize = AppType.BodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReaderTopBarButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    backgroundColor: Color,
    contentScrimColor: Color,
    forceSolid: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sideRailItemSize: DpSize? = null
) {
    LiquidGlassSurface(
        role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
        controlEdge = true,
        shape = if (sideRailItemSize != null) RoundedCornerShape(percent = 50) else CircleShape,
        fallbackColor = backgroundColor,
        contentScrimColor = contentScrimColor,
        forceFallback = forceSolid,
        modifier = modifier
            .requiredSize(sideRailItemSize ?: DpSize(36.dp, 36.dp)),
        onClick = onClick,
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ReaderAidControls(
    viewModel: ReaderViewModel,
    showLineGuide: Boolean,
    showAutoReading: Boolean,
    autoReadingPaused: Boolean,
    onPauseToggle: () -> Unit,
    onAutoReadingClose: () -> Unit,
    lineGuideLevel: Int,
    autoReadingSpeed: Float,
    backgroundColor: Color,
    contentColor: Color,
    forceSolid: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showAutoReading) {
            AutoReadingControl(
                speed = autoReadingSpeed,
                paused = autoReadingPaused,
                backgroundColor = backgroundColor,
                contentColor = contentColor,
                forceSolid = forceSolid,
                onSpeedChanged = viewModel::saveAutoReadingSpeed,
                onPauseToggle = onPauseToggle,
                onClose = onAutoReadingClose
            )
        }
        if (showLineGuide) {
            ReaderLineGuideControl(
                level = lineGuideLevel,
                backgroundColor = backgroundColor,
                contentColor = contentColor,
                onLevelSelected = viewModel::saveLineGuideDimLevel,
                onShowAllFeatures = viewModel::showMenu,
                onClose = { viewModel.saveLineGuideEnabled(false) }
            )
        }
    }
}

@Composable
private fun ReaderLineGuideControl(
    level: Int,
    backgroundColor: Color,
    contentColor: Color,
    onLevelSelected: (Int) -> Unit,
    onShowAllFeatures: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val menuHost = LocalLiquidGlassMenuHost.current
    val menuId = remember { Any() }
    var anchorBounds by remember { mutableStateOf(Rect.Zero) }
    val dimTitle = stringResource(R.string.line_guide_dim)
    val dimLabels = listOf(
        stringResource(R.string.line_guide_dim_none),
        stringResource(R.string.line_guide_dim_low),
        stringResource(R.string.line_guide_dim_medium),
        stringResource(R.string.line_guide_dim_high),
        stringResource(R.string.line_guide_dim_very_high)
    )
    val showAllFeaturesLabel = stringResource(R.string.line_guide_show_all_features)
    val closeLabel = stringResource(R.string.line_guide_close)
    Box(modifier = modifier) {
        LiquidGlassSurface(
            role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
            controlEdge = true,
            shape = CircleShape,
            fallbackColor = backgroundColor,
            modifier = Modifier.size(44.dp)
                .liquidGlassMenuAnchor(menuId)
                .onGloballyPositioned { anchorBounds = it.boundsInWindow() },
            onClick = {
                if (anchorBounds != Rect.Zero) {
                    menuHost?.toggle(LiquidGlassMenuSpec(
                        anchorBounds = anchorBounds,
                        sourceId = menuId,
                        width = 180.dp,
                        alignEnd = false,
                        preferAbove = true,
                        anchorCornerRadius = SELECTION_MENU_MIN_ROW_HEIGHT_DP.dp / 2,
                        items = dimLabels.mapIndexed { index, label ->
                            LiquidGlassMenuItem(label, selected = level == index,
                                groupTitle = if (index == 0) dimTitle else null) {
                                onLevelSelected(index)
                            }
                        } + listOf(
                            LiquidGlassMenuItem(showAllFeaturesLabel, AppIcons.SquaresFour,
                                dividerBefore = true, onClick = onShowAllFeatures),
                            LiquidGlassMenuItem(closeLabel, AppIcons.X, onClick = onClose)
                        ),
                        surfaceColor = backgroundColor,
                        contentColor = contentColor
                    ))
                }
            },
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(AppIcons.Rows, contentDescription = stringResource(R.string.line_guide),
                tint = contentColor, modifier = Modifier.size(21.dp))
        }
    }
}

@Composable
private fun AutoReadingControl(
    speed: Float,
    paused: Boolean,
    backgroundColor: Color,
    contentColor: Color,
    onSpeedChanged: (Float) -> Unit,
    onPauseToggle: () -> Unit,
    onClose: () -> Unit,
    forceSolid: Boolean = false,
    modifier: Modifier = Modifier
) {
    val menuHost = LocalLiquidGlassMenuHost.current
    val menuId = remember { Any() }
    var anchorBounds by remember { mutableStateOf(Rect.Zero) }
    var previewSpeed by remember(speed) { mutableFloatStateOf(speed) }
    val speedLabel = stringResource(R.string.auto_reading_speed)
    val pauseLabel = stringResource(if (paused) R.string.auto_reading_resume else R.string.auto_reading_pause)
    val closeLabel = stringResource(R.string.auto_reading_close)
    Box(modifier = modifier) {
        LiquidGlassSurface(
            role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
            controlEdge = true,
            shape = CircleShape,
            fallbackColor = backgroundColor,
            forceFallback = forceSolid,
            modifier = Modifier.size(44.dp)
                .liquidGlassMenuAnchor(menuId)
                .onGloballyPositioned { anchorBounds = it.boundsInWindow() },
            onClick = {
                if (anchorBounds != Rect.Zero) {
                    val menuItems = listOf(
                        LiquidGlassMenuItem(pauseLabel, if (paused) AppIcons.Play else AppIcons.Pause,
                            onClick = onPauseToggle),
                        LiquidGlassMenuItem(closeLabel, AppIcons.X, dividerBefore = true, onClick = onClose)
                    )
                    menuHost?.toggle(LiquidGlassMenuSpec(
                        anchorBounds = anchorBounds,
                        sourceId = menuId,
                        width = 220.dp,
                        alignEnd = false,
                        preferAbove = true,
                        anchorCornerRadius = 22.dp,
                        items = menuItems,
                        surfaceColor = backgroundColor,
                        contentColor = contentColor,
                        forceSolid = forceSolid,
                        content = { enabled, select ->
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(speedLabel, color = contentColor, fontSize = AppType.Footnote,
                                        modifier = Modifier.weight(1f))
                                    LumiMorphText("${"%.2f".format(java.util.Locale.ROOT, previewSpeed)}x",
                                        color = contentColor.copy(alpha = 0.72f), fontSize = AppType.Caption)
                                }
                                com.huangder.lumibooks.ui.components.PillSlider(
                                    value = previewSpeed,
                                    onValueChange = { value ->
                                        previewSpeed = value
                                        onSpeedChanged(value)
                                    },
                                    onDragValueChange = { previewSpeed = it },
                                    valueRange = 0.25f..12f,
                                    step = 0f,
                                    trackHeight = 22.dp,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                )
                                menuItems.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                            .clip(AppRoundedCornerShape(10.dp))
                                            .clickable(enabled = enabled) { select(item.onClick) }
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ControlIcon(item.icon!!, null, tint = contentColor, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(item.label, color = contentColor, fontSize = AppType.Footnote)
                                    }
                                }
                            }
                        }
                    ))
                }
            },
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(AppIcons.Speedometer, contentDescription = stringResource(R.string.auto_reading),
                tint = contentColor, modifier = Modifier.size(21.dp))
        }
    }
}

/** 底部菜单胶囊入场时长（毫秒） */
private const val READER_MENU_CAPSULE_ENTER_MILLIS = 325

/** 底部三个功能胶囊之间的入场错位（毫秒），只做轻微错开，不串行等待 */
private const val READER_MENU_CAPSULE_STAGGER_MILLIS = 45L

/** 右侧所有按钮共用竖胶囊尺寸；按标签测量，为不同语言和字号保留空间。 */
@Composable
private fun rememberReaderSideRailItemSize(): DpSize {
    val labels = listOf(
        stringResource(R.string.reader_notes),
        stringResource(R.string.reader_search),
        stringResource(R.string.reader_theme)
    )
    val textMeasurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.copy(fontSize = AppType.Footnote)
    val density = LocalDensity.current
    val labelSizes = labels.map { label ->
        textMeasurer.measure(label, style, softWrap = false, maxLines = 1).size
    }
    val width = maxOf(48.dp, with(density) { labelSizes.maxOf { it.width }.toDp() } + 16.dp)
    // 高度始终大于宽度，且容纳图标、单行标签、4dp 间距及上下各 10dp 留白。
    val height = maxOf(width + 16.dp, with(density) { labelSizes.maxOf { it.height }.toDp() } + 42.dp)
    return DpSize(width, height)
}

/**
 * 底部菜单单个胶囊入场：淡入与上移同时进行，整体更利落。
 *
 * @param enterDelayMillis 用于胶囊之间的小错位
 */
private suspend fun animateReaderMenuCapsuleIn(
    alpha: Animatable<Float, AnimationVector1D>,
    offset: Animatable<Float, AnimationVector1D>,
    enterDelayMillis: Long = 0L
) {
    if (enterDelayMillis > 0L) delay(delayMillis(enterDelayMillis))
    coroutineScope {
        launch { alpha.animateTo(1f, tween(READER_MENU_CAPSULE_ENTER_MILLIS)) }
        launch {
            offset.animateTo(
                0f,
                tween(READER_MENU_CAPSULE_ENTER_MILLIS, easing = AppEasing.Smooth)
            )
        }
    }
}

@Composable
internal fun FloatingReaderMenu(
    visible: Boolean,
    chapterTitle: String,
    chapterTitles: List<String>,
    chapterCount: Int,
    bookProgressPercent: Float,
    globalPageLabel: String,
    currentPage: Int,
    chapterPageCount: Int,
    rightPageIndex: Int? = null,
    rightChapterIndex: Int? = null,
    currentChapterIndex: Int? = null,
    capsuleBgColor: Color,
    capsuleContentColor: Color,
    catalogProgressColor: Color,
    glassContentScrimColor: Color,
    forceSolidCapsules: Boolean,
    canGoToPreviousChapter: Boolean,
    canGoToNextChapter: Boolean,
    onCatalogClick: () -> Unit,
    onPreviousChapterClick: () -> Unit,
    onNextChapterClick: () -> Unit,
    onCatalogProgressDragStart: (() -> Unit)? = null,
    onCatalogProgressDragEnd: ((Float) -> Unit)? = null,
    onCatalogProgressDragCancel: (() -> Unit)? = null,
    onBookmarkClick: () -> Unit,
    onSearchClick: () -> Unit,
    onThemeClick: () -> Unit,
    /** Landscape tablets share one capsule size with the top actions (null keeps the phone layout). */
    sideRailItemSize: DpSize? = null,
    onCatalogBoundsChanged: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
    excludeLeadingCover: Boolean = false,
    customLayout: ReaderBarLayout? = null,
    controlBinding: ReaderControlBinding? = null,
    catalogChapterIndex: Int? = null,
    catalogProgressPercent: Float = bookProgressPercent
) {
    if (customLayout != null && controlBinding != null) {
        ReaderCustomBottomBar(
            layout = customLayout,
            binding = controlBinding,
            style = ReaderControlStyle(capsuleBgColor, capsuleContentColor, glassContentScrimColor, forceSolidCapsules),
            visible = visible,
            catalogFull = {
                CatalogCapsule(
                    title = chapterTitle,
                    chapterTitles = chapterTitles,
                    chapterCount = chapterCount,
                    excludeLeadingCover = excludeLeadingCover,
                    progress = catalogProgressPercent,
                    chapterIndex = catalogChapterIndex,
                    bgColor = capsuleBgColor,
                    contentColor = capsuleContentColor,
                    progressColor = catalogProgressColor,
                    glassContentScrimColor = glassContentScrimColor,
                    forceSolid = forceSolidCapsules,
                    enabled = visible,
                    canGoToPreviousChapter = canGoToPreviousChapter,
                    canGoToNextChapter = canGoToNextChapter,
                    onClick = onCatalogClick,
                    onPreviousChapterClick = onPreviousChapterClick,
                    onNextChapterClick = onNextChapterClick,
                    onProgressDragStart = onCatalogProgressDragStart,
                    onProgressDragEnd = onCatalogProgressDragEnd,
                    onProgressDragCancel = onCatalogProgressDragCancel
                )
            },
            infoFull = {
                ReaderMenuStatus(
                    chapterTitle = chapterTitle,
                    bookProgressPercent = bookProgressPercent,
                    globalPageLabel = globalPageLabel,
                    currentPage = currentPage,
                    chapterPageCount = chapterPageCount,
                    backgroundColor = capsuleBgColor,
                    contentColor = capsuleContentColor,
                    glassContentScrimColor = glassContentScrimColor,
                    forceSolid = forceSolidCapsules,
                    height = READER_BOTTOM_CAPSULE
                )
            },
            modifier = modifier,
            onBoundsChanged = onCatalogBoundsChanged
        )
        return
    }
    val eInkMode = LocalEInkMode.current
    val alpha0 = remember { Animatable(0f) }
    val offset0 = remember { Animatable(40f) }
    val alpha1 = remember { Animatable(0f) }
    val offset1 = remember { Animatable(40f) }
    val alpha2 = remember { Animatable(0f) }
    val offset2 = remember { Animatable(40f) }
    val alpha3 = remember { Animatable(0f) }
    val offset3 = remember { Animatable(40f) }

    LaunchedEffect(visible, eInkMode) {
        if (eInkMode) {
            val alpha = if (visible) 1f else 0f
            val offset = if (visible) 0f else 40f
            alpha0.snapTo(alpha); offset0.snapTo(offset)
            alpha1.snapTo(alpha); offset1.snapTo(offset)
            alpha2.snapTo(alpha); offset2.snapTo(offset)
            alpha3.snapTo(alpha); offset3.snapTo(offset)
        } else if (visible) {
            alpha0.snapTo(0f); offset0.snapTo(40f)
            alpha1.snapTo(0f); offset1.snapTo(40f)
            alpha2.snapTo(0f); offset2.snapTo(40f)
            alpha3.snapTo(0f); offset3.snapTo(40f)
            // 目录胶囊与底部三个功能胶囊同时起步，只在三个功能胶囊之间留一点错位，
            // 避免"上一个出现完下一个才出现"的串行等待。
            launch { animateReaderMenuCapsuleIn(alpha0, offset0) }
            launch { animateReaderMenuCapsuleIn(alpha1, offset1) }
            launch { animateReaderMenuCapsuleIn(alpha2, offset2, READER_MENU_CAPSULE_STAGGER_MILLIS) }
            launch { animateReaderMenuCapsuleIn(alpha3, offset3, READER_MENU_CAPSULE_STAGGER_MILLIS * 2) }
        } else {
            alpha0.snapTo(0f); offset0.snapTo(40f)
            alpha1.snapTo(0f); offset1.snapTo(40f)
            alpha2.snapTo(0f); offset2.snapTo(40f)
            alpha3.snapTo(0f); offset3.snapTo(40f)
        }
    }

    val notesLabel = stringResource(R.string.reader_notes)
    val searchLabel = stringResource(R.string.reader_search)
    val themeLabel = stringResource(R.string.reader_theme)

    if (sideRailItemSize != null) {
        val sideRailItemWidth = sideRailItemSize.width
        // 横屏平板：高度是稀缺轴，三个功能胶囊竖排在末端边缘（拇指位），
        // 底部只留一行目录进度 + 阅读状态，并给两侧竖栏让出同样的宽度保持居中。
        val railDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
        val bottomReserve = sideRailItemWidth + READER_SIDE_RAIL_EDGE_PADDING + READER_SIDE_RAIL_GAP
        Box(modifier = modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = READER_SIDE_RAIL_EDGE_PADDING,
                        bottom = READER_SIDE_BOTTOM_PADDING + READER_SIDE_BOTTOM_ROW_HEIGHT + READER_SIDE_RAIL_GAP
                    ),
                verticalArrangement = Arrangement.spacedBy(READER_MENU_ITEM_GAP)
            ) {
                listOf(
                    Triple(alpha1, offset1, Triple(AppIcons.Bookmark.filled, notesLabel, onBookmarkClick)),
                    Triple(alpha2, offset2, Triple(AppIcons.MagnifyingGlass, searchLabel, onSearchClick)),
                    Triple(alpha3, offset3, Triple(AppIcons.Gear, themeLabel, onThemeClick))
                ).forEach { (itemAlpha, itemOffset, action) ->
                    val (icon, label, onClick) = action
                    Box(modifier = Modifier.graphicsLayer {
                        alpha = itemAlpha.value
                        // 竖栏从所在边缘滑入，而不是像底部胶囊那样上移
                        translationX = itemOffset.value * railDirection
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    }) {
                        ActionCapsule(icon, label, capsuleBgColor, capsuleContentColor, glassContentScrimColor, forceSolidCapsules,
                            Modifier.size(sideRailItemSize), enabled = visible, onClick, stacked = true)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = bottomReserve)
                    .padding(bottom = READER_SIDE_BOTTOM_PADDING)
                    .widthIn(max = READER_SIDE_BOTTOM_ROW_MAX_WIDTH)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = alpha0.value
                        translationY = offset0.value
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f).onGloballyPositioned {
                    onCatalogBoundsChanged?.invoke(it.boundsInWindow(clipBounds = false).translate(Offset(0f, -offset0.value)))
                }) {
                    CatalogCapsule(
                        title = chapterTitle,
                        chapterTitles = chapterTitles,
                        chapterCount = chapterCount,
                        excludeLeadingCover = excludeLeadingCover,
                        progress = catalogProgressPercent,
                        chapterIndex = catalogChapterIndex,
                        bgColor = capsuleBgColor,
                        contentColor = capsuleContentColor,
                        progressColor = catalogProgressColor,
                        glassContentScrimColor = glassContentScrimColor,
                        forceSolid = forceSolidCapsules,
                        enabled = visible,
                        canGoToPreviousChapter = canGoToPreviousChapter,
                        canGoToNextChapter = canGoToNextChapter,
                        onClick = onCatalogClick,
                        onPreviousChapterClick = onPreviousChapterClick,
                        onNextChapterClick = onNextChapterClick,
                        onProgressDragStart = onCatalogProgressDragStart,
                        onProgressDragEnd = onCatalogProgressDragEnd,
                        onProgressDragCancel = onCatalogProgressDragCancel
                    )
                }
                ReaderMenuStatus(
                    chapterTitle = chapterTitle,
                    bookProgressPercent = bookProgressPercent,
                    globalPageLabel = globalPageLabel,
                    currentPage = currentPage,
                    chapterPageCount = chapterPageCount,
                    rightPageIndex = rightPageIndex,
                    rightChapterIndex = rightChapterIndex,
                    currentChapterIndex = currentChapterIndex,
                    backgroundColor = capsuleBgColor,
                    contentColor = capsuleContentColor,
                    glassContentScrimColor = glassContentScrimColor,
                    forceSolid = forceSolidCapsules,
                    height = READER_SIDE_BOTTOM_ROW_HEIGHT,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .padding(bottom = 24.dp)
            .onGloballyPositioned { onCatalogBoundsChanged?.invoke(it.boundsInWindow(clipBounds = false)) },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.graphicsLayer {
            alpha = alpha0.value
            translationY = offset0.value
            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
        }) {
            CatalogCapsule(
                title = chapterTitle,
                chapterTitles = chapterTitles,
                chapterCount = chapterCount,
                excludeLeadingCover = excludeLeadingCover,
                progress = catalogProgressPercent,
                chapterIndex = catalogChapterIndex,
                bgColor = capsuleBgColor,
                contentColor = capsuleContentColor,
                progressColor = catalogProgressColor,
                glassContentScrimColor = glassContentScrimColor,
                forceSolid = forceSolidCapsules,
                enabled = visible,
                canGoToPreviousChapter = canGoToPreviousChapter,
                canGoToNextChapter = canGoToNextChapter,
                onClick = onCatalogClick,
                onPreviousChapterClick = onPreviousChapterClick,
                onNextChapterClick = onNextChapterClick,
                onProgressDragStart = onCatalogProgressDragStart,
                onProgressDragEnd = onCatalogProgressDragEnd,
                onProgressDragCancel = onCatalogProgressDragCancel
            )
        }
        ReaderMenuStatus(
            chapterTitle = chapterTitle,
            bookProgressPercent = bookProgressPercent,
            globalPageLabel = globalPageLabel,
            currentPage = currentPage,
            chapterPageCount = chapterPageCount,
            rightPageIndex = rightPageIndex,
            rightChapterIndex = rightChapterIndex,
            currentChapterIndex = currentChapterIndex,
            backgroundColor = capsuleBgColor,
            contentColor = capsuleContentColor,
            glassContentScrimColor = glassContentScrimColor,
            forceSolid = forceSolidCapsules
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.weight(1f).graphicsLayer {
                alpha = alpha1.value; translationY = offset1.value
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
            }) {
                ActionCapsule(AppIcons.Bookmark.filled, stringResource(R.string.reader_notes), capsuleBgColor, capsuleContentColor, glassContentScrimColor, forceSolidCapsules, Modifier.fillMaxWidth(), enabled = visible, onBookmarkClick)
            }
            Box(modifier = Modifier.weight(1f).graphicsLayer {
                alpha = alpha2.value; translationY = offset2.value
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
            }) {
                ActionCapsule(AppIcons.MagnifyingGlass, stringResource(R.string.reader_search), capsuleBgColor, capsuleContentColor, glassContentScrimColor, forceSolidCapsules, Modifier.fillMaxWidth(), enabled = visible, onSearchClick)
            }
            Box(modifier = Modifier.weight(1f).graphicsLayer {
                alpha = alpha3.value; translationY = offset3.value
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
            }) {
                ActionCapsule(AppIcons.Gear, stringResource(R.string.reader_theme), capsuleBgColor, capsuleContentColor, glassContentScrimColor, forceSolidCapsules, Modifier.fillMaxWidth(), enabled = visible, onThemeClick)
            }
        }
    }
}

@Composable
internal fun ReaderMenuStatus(
    chapterTitle: String,
    bookProgressPercent: Float,
    globalPageLabel: String,
    currentPage: Int,
    chapterPageCount: Int,
    rightPageIndex: Int? = null,
    rightChapterIndex: Int? = null,
    currentChapterIndex: Int? = null,
    backgroundColor: Color,
    contentColor: Color,
    glassContentScrimColor: Color,
    forceSolid: Boolean,
    height: Dp = 36.dp,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    LiquidGlassSurface(
        role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
        controlEdge = true,
        shape = AppRoundedCornerShape(height / 2),
        fallbackColor = backgroundColor,
        contentScrimColor = glassContentScrimColor,
        forceFallback = forceSolid,
        interactive = false,
        modifier = modifier
            .height(height),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = chapterTitle,
                color = contentColor.copy(alpha = 0.72f),
                fontSize = AppType.Caption2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = formatReadingProgressPercent(bookProgressPercent),
                color = contentColor.copy(alpha = 0.72f),
                fontSize = AppType.Caption2,
                maxLines = 1
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = globalPageLabel,
                color = contentColor.copy(alpha = 0.72f),
                fontSize = AppType.Caption2,
                maxLines = 1
            )
            Spacer(Modifier.width(10.dp))
            ReaderBatteryStatus(contentColor.copy(alpha = 0.72f))
        }
    }
}

@Composable
internal fun CatalogCapsule(
    title: String,
    chapterTitles: List<String>,
    chapterCount: Int,
    excludeLeadingCover: Boolean,
    progress: Float,
    bgColor: Color,
    contentColor: Color,
    progressColor: Color,
    glassContentScrimColor: Color,
    forceSolid: Boolean,
    enabled: Boolean = true,
    canGoToPreviousChapter: Boolean,
    canGoToNextChapter: Boolean,
    onClick: () -> Unit,
    onPreviousChapterClick: () -> Unit,
    onNextChapterClick: () -> Unit,
    onProgressDragStart: (() -> Unit)? = null,
    onProgressDragEnd: ((finalProgress: Float) -> Unit)? = null,
    onProgressDragCancel: (() -> Unit)? = null,
    chapterIndex: Int? = null
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current && !forceSolid
    val density = androidx.compose.ui.platform.LocalDensity.current

    var dragProgress by remember { mutableFloatStateOf(progress) }
    var isDragging by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    val capsuleScale by animateFloatAsState(
        targetValue = if (LocalMotionEnabled.current && isPressed) 0.96f else 1f,
        animationSpec = if (LocalMotionEnabled.current) tween(durationMillis = 90) else snap(),
        label = "catalogCapsulePressScale"
    )
    val dragSession = remember { CatalogProgressDragSession() }
    LaunchedEffect(progress) { if (!isDragging) dragProgress = progress }

    val displayProgress = if (isDragging) dragProgress else progress

    // 关闭 LiquidGlassSurface 内部手势（interactive=false），
    // 统一在外层用 awaitEachGesture 处理：短按→onClick，横向滑动→改进度
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnDragStart by rememberUpdatedState(onProgressDragStart)
    val latestOnDragEnd by rememberUpdatedState(onProgressDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onProgressDragCancel)
    val latestExternalProgress by rememberUpdatedState(progress)

    val previewTarget = mapCatalogProgress(displayProgress, chapterCount, chapterIndex, excludeLeadingCover)
    val previewChapterIndex = previewTarget?.chapterIndex ?: 0
    val previewFallbackTitle = if (previewTarget != null) {
        stringResource(R.string.reader_chapter_fallback, previewChapterIndex + 1)
    } else {
        ""
    }
    val previewChapterTitle = chapterTitles
        .getOrNull(previewChapterIndex)
        ?.trim()
        .orEmpty()
        .ifBlank { previewFallbackTitle }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        AnimatedVisibility(
            visible = isDragging,
            enter = if (LocalMotionEnabled.current) fadeIn(tween(120)) else EnterTransition.None,
            exit = if (LocalMotionEnabled.current) fadeOut(tween(100)) else ExitTransition.None,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-44).dp)
                .widthIn(max = 300.dp)
        ) {
            LiquidGlassSurface(
                role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
                controlEdge = true,
                shape = AppRoundedCornerShape(18.dp),
                fallbackColor = bgColor,
                contentScrimColor = glassContentScrimColor,
                forceFallback = !isLiquidGlass,
                modifier = Modifier.height(36.dp),
                onClick = null,
                interactive = false,
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = previewChapterTitle,
                    color = contentColor,
                    fontSize = AppType.Footnote,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        LiquidGlassSurface(
            role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
            controlEdge = true,
            shape = AppRoundedCornerShape(24.dp),
            fallbackColor = bgColor,
            contentScrimColor = glassContentScrimColor,
            forceFallback = forceSolid,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = capsuleScale
                    scaleY = capsuleScale
                },
            onClick = null,
            interactive = false,
            contentAlignment = Alignment.TopStart
        ) {
            if (isLiquidGlass) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp, vertical = 5.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(contentColor.copy(alpha = 0.10f))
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
                        .fillMaxSize()
                        .clip(AppRoundedCornerShape(24.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((displayProgress / 100f).coerceIn(0f, 1f))
                            .clip(AppRoundedCornerShape(24.dp))
                            .background(progressColor)
                    )
                }
            }
            val leftColor = if (isLiquidGlass) {
                contentColor
            } else if (displayProgress > 5f) {
                Color.White
            } else {
                contentColor
            }
            val rightColor = if (isLiquidGlass) {
                contentColor.copy(alpha = 0.62f)
            } else if (displayProgress > 70f) {
                Color.White.copy(alpha = 0.9f)
            } else {
                contentColor.copy(alpha = 0.5f)
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 64.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ControlIcon(AppIcons.List, contentDescription = null, tint = leftColor, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.reader_toc), fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = leftColor)
                Spacer(Modifier.weight(1f))
                DragPercent(displayProgress, isDragging, rightColor)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp)
                .then(
                    // 菜单隐藏时整个 pointerInput 不挂载：父级用 graphicsLayer alpha=0 淡出，
                    // 但 graphicsLayer 不影响命中测试，挂着的空手势块仍会拦下正文的滑动/长按
                    if (enabled) Modifier.pointerInput(onProgressDragEnd != null, chapterIndex) {
                        if (onProgressDragEnd == null) {
                            detectTapGestures(onTap = { latestOnClick() })
                            return@pointerInput
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            isPressed = true
                            var cumDrag = 0f
                            var dragging = false
                            var committed = false

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val dx = ch.positionChange().x

                                    if (!dragging) {
                                        cumDrag += dx
                                        if (kotlin.math.abs(cumDrag) >= viewConfiguration.touchSlop) {
                                            dragging = true
                                            isDragging = true
                                            dragSession.begin(latestExternalProgress)
                                            latestOnDragStart?.invoke()
                                            val dragDp = with(density) { cumDrag.toDp().value }
                                            dragProgress = dragSession.dragBy(dragDp * 0.25f)
                                            ch.consume()
                                        }
                                    } else {
                                        ch.consume()
                                        val dragDp = with(density) { dx.toDp().value }
                                        dragProgress = dragSession.dragBy(dragDp * 0.25f)
                                    }

                                    if (ch.changedToUpIgnoreConsumed()) {
                                        if (!dragging) {
                                            latestOnClick()
                                        } else {
                                            committed = true
                                            dragSession.finish { latestOnDragEnd?.invoke(it) }
                                        }
                                        break
                                    }
                                    if (!ch.pressed) break
                                }
                            } finally {
                                if (dragging && !committed) {
                                    dragSession.cancel()
                                    latestOnDragCancel?.invoke()
                                }
                                isDragging = false
                                isPressed = false
                            }
                        }
                    } else Modifier
                )
        )

        CatalogChapterButton(
            icon = AppIcons.CaretLeft,
            contentDescription = stringResource(R.string.reader_previous_chapter),
            contentColor = if (isLiquidGlass || displayProgress <= 5f) contentColor else Color.White,
            fallbackColor = contentColor.copy(alpha = 0.14f),
            glassContentScrimColor = glassContentScrimColor,
            forceSolid = !isLiquidGlass,
            enabled = enabled && canGoToPreviousChapter,
            modifier = Modifier.align(Alignment.CenterStart),
            onClick = onPreviousChapterClick,
            detachWhenDisabled = !enabled
        )
        CatalogChapterButton(
            icon = AppIcons.CaretRight,
            contentDescription = stringResource(R.string.reader_next_chapter),
            contentColor = if (isLiquidGlass || displayProgress <= 95f) contentColor else Color.White,
            fallbackColor = contentColor.copy(alpha = 0.14f),
            glassContentScrimColor = glassContentScrimColor,
            forceSolid = !isLiquidGlass,
            enabled = enabled && canGoToNextChapter,
            modifier = Modifier.align(Alignment.CenterEnd),
            onClick = onNextChapterClick,
            detachWhenDisabled = !enabled
        )
    }
}

@Composable
private fun CatalogChapterButton(
    icon: ImageVector,
    contentDescription: String,
    contentColor: Color,
    fallbackColor: Color,
    glassContentScrimColor: Color,
    forceSolid: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    // 菜单隐藏时不挂 clickable（disabled 的 clickable 仍参与命中测试，会挡住正文触摸）
    detachWhenDisabled: Boolean = false
) {
    Box(
        modifier = modifier.size(48.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
            controlEdge = true,
            shape = CircleShape,
            fallbackColor = fallbackColor,
            contentScrimColor = glassContentScrimColor,
            forceFallback = forceSolid,
            onClick = if (enabled || !detachWhenDisabled) onClick else null,
            enabled = enabled,
            modifier = Modifier.size(36.dp)
        ) {
            ControlIcon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor.copy(alpha = if (enabled) 1f else 0.3f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
internal fun ActionCapsule(
    icon: ImageVector,
    label: String,
    bgColor: Color,
    contentColor: Color,
    glassContentScrimColor: Color,
    forceSolid: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
    /** Icon above label regardless of width, so the side rail's items all read the same way. */
    stacked: Boolean = false
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val labelWidth = with(density) {
        textMeasurer.measure(label, LocalTextStyle.current.copy(fontSize = AppType.Footnote), softWrap = false).size.width.toDp()
    }
    LiquidGlassSurface(
        role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
        controlEdge = true,
        shape = if (stacked) RoundedCornerShape(percent = 50) else AppRoundedCornerShape(22.dp),
        fallbackColor = bgColor,
        contentScrimColor = glassContentScrimColor,
        forceFallback = forceSolid,
        modifier = modifier
            .heightIn(min = 44.dp),
        // 菜单隐藏时父级仅用 graphicsLayer alpha=0 淡出，节点仍在命中测试中；
        // 必须卸载 clickable 才能让触摸穿透回正文
        onClick = if (enabled) onClick else null
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)) {
            if (stacked || labelWidth + 24.dp > maxWidth) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ControlIcon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                    Text(label, fontSize = AppType.Footnote, color = contentColor, maxLines = 1,
                        softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center) {
                    ControlIcon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(label, fontSize = AppType.Footnote, color = contentColor, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** 连续滚动列表里章节之间的固定间距（dp）。占位高度要按它换算成正文字高。 */
private const val CONTINUOUS_CHAPTER_GAP_DP = 28f

/** 恢复定位的等待预算：帧预算与时间预算取先到者，避免把列表钉在目标章上。 */
internal const val CONTINUOUS_RESTORE_WAIT_MAX_FRAMES = 45
internal const val CONTINUOUS_RESTORE_WAIT_BUDGET_MS = 1_200L

/** 恢复定位期间允许的补锚次数（目标章被前面变高的章节顶出视口时）。 */
private const val CONTINUOUS_RESTORE_MAX_REANCHORS = 2

/** 判定「量稳了」需要的连续稳定帧数。 */
private const val CONTINUOUS_RESTORE_STABLE_FRAMES = 3

/** 上报当前章节前的稳定等待上限（帧）。 */
private const val CONTINUOUS_REPORT_STABILITY_MAX_FRAMES = 30
private const val CONTINUOUS_REPORT_STABLE_FRAMES = 2

/** 同一章解码失败的重试上限（按章节数 / 排版参数分组，排版变化时重新计数）。 */
private const val CONTINUOUS_CHAPTER_MAX_LOAD_ATTEMPTS = 3

/** 无实测样本时，未解码章节占位高度按视口高度的这个倍数估算。 */
private const val CONTINUOUS_PLACEHOLDER_VIEWPORT_FACTOR = 1.4f
private const val CONTINUOUS_PLACEHOLDER_MIN_VIEWPORT_FACTOR = 0.5f
private const val CONTINUOUS_PLACEHOLDER_MAX_VIEWPORT_FACTOR = 6f

/** 典型章节高度（EMA）的新样本权重，以及写回状态的最小变化量。 */
private const val CONTINUOUS_TYPICAL_HEIGHT_SAMPLE_WEIGHT = 0.35f
private const val CONTINUOUS_TYPICAL_HEIGHT_MIN_DELTA_PX = 24

/**
 * 未解码章节的占位正文高度（不含章间距）。
 *
 * 空条目只有 [CONTINUOUS_CHAPTER_GAP_DP] 高时，一屏能塞下二十多个空章节，任何小幅滚动都会
 * 跨过四五章 —— 章节标题、进度和正文一起乱跳。这里优先用本章上次实测高度（减去章间距），
 * 否则用全书典型高度，再退回按视口高度估算，并做上下限收敛。
 */
internal fun continuousPlaceholderContentHeightPx(
    rememberedTotalHeightPx: Int?,
    typicalChapterHeightPx: Int,
    viewportHeightPx: Int,
    chapterGapPx: Int
): Int {
    val viewport = viewportHeightPx.coerceAtLeast(0)
    if (viewport <= 0) return 0
    val gap = chapterGapPx.coerceAtLeast(0)
    val lowerBound = (viewport * CONTINUOUS_PLACEHOLDER_MIN_VIEWPORT_FACTOR).roundToInt()
    val upperBound = (viewport * CONTINUOUS_PLACEHOLDER_MAX_VIEWPORT_FACTOR).roundToInt()
    val remembered = rememberedTotalHeightPx?.takeIf { it > 0 }?.minus(gap)
    val candidate = when {
        remembered != null && remembered > 0 -> remembered
        typicalChapterHeightPx > 0 -> typicalChapterHeightPx - gap
        else -> (viewport * CONTINUOUS_PLACEHOLDER_VIEWPORT_FACTOR).roundToInt() - gap
    }
    return candidate
        .coerceIn(lowerBound.coerceAtLeast(1), upperBound.coerceAtLeast(lowerBound + 1))
        .coerceAtLeast(1)
}

/** 全书典型章节高度：新实测高度按权重并入，避免单章（整页图）把估算拉跑偏。 */
internal fun continuousTypicalChapterHeight(previousPx: Int, measuredPx: Int): Int {
    if (measuredPx <= 0) return previousPx
    if (previousPx <= 0) return measuredPx
    return (previousPx + (measuredPx - previousPx) * CONTINUOUS_TYPICAL_HEIGHT_SAMPLE_WEIGHT)
        .roundToInt()
}

/** 典型高度写回状态前的最小变化量，避免 ±1 抖动引起无意义的重复重组。 */
internal fun continuousTypicalChapterHeightChangedEnough(previousPx: Int, nextPx: Int): Boolean =
    nextPx != previousPx &&
        kotlin.math.abs(nextPx - previousPx) >= CONTINUOUS_TYPICAL_HEIGHT_MIN_DELTA_PX

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun ContinuousScrollReaderContent(
    onRestoreRequestComplete: (Long, Boolean) -> Unit = { _, _ -> },
    chapterCount: Int,
    currentChapter: Int,
    initialChapterFraction: Float,
    initialCharacterOffset: Int?,
    fontSize: Float,
    lineHeight: Float,
    letterSpacingDp: Float,
    textAlignment: ReaderTextAlignment,
    readerTypeface: ResolvedReaderTypeface,
    textColor: Int,
    backgroundColor: Int,
    backgroundImagePath: String?,
    backgroundImageOpacity: Float,
    backgroundImageBlurDp: Float,
    marginLeft: Float,
    marginRight: Float,
    marginTop: Float,
    marginBottom: Float,
    paragraphSpacing: Float,
    firstLineIndent: Float,
    bionicReadingEnabled: Boolean,
    paragraphSpacingOverridden: Boolean = false,
    lineGuideEnabled: Boolean = false,
    lineGuideDimLevel: Int = 2,
    contentRevision: Long,
    loadChapterText: (Int, Int?) -> CharSequence?,
    loadChapterPreviewText: ((Int, Int?) -> ContinuousChapterPreview?)? = null,
    onContentSizeChanged: (Int, Int) -> Unit,
    notes: List<com.huangder.lumibooks.domain.model.Note>,
    searchHighlight: ContinuousSearchHighlight?,
    scrollRequests: MutableStateFlow<ContinuousScrollRequest?>,
    onSearchHighlightFinished: () -> Unit,
    onMenuToggle: () -> Unit,
    onLinkClick: (chapterIndex: Int, href: String, anchorWindowX: Float, anchorWindowY: Float) -> Unit,
    onNoteMarkerClick: (noteText: String, anchorWindowX: Float, anchorWindowY: Float) -> Unit = { _, _, _ -> },
    onImageLongPress: (chapterIndex: Int, image: ReaderImageHit) -> Unit,
    selectionController: ContinuousSelectionController,
    onSelectionChanging: () -> Unit,
    onSelection: (chapterIndex: Int, selection: ContinuousTextSelection) -> Unit,
    onChapterVisible: (
        chapterIndex: Int,
        chapterFraction: Float,
        origin: TtsPageChangeOrigin
    ) -> Unit,
    onRestoreComplete: () -> Unit,
    onFirstContentDrawn: () -> Unit = {},
    onSentenceDoubleTap: (chapterIndex: Int, characterOffset: Int) -> Unit,
    ttsSentenceJumpEnabled: Boolean,
    longPressSelectionRange: com.huangder.lumibooks.domain.model.LongPressSelectionRange =
        com.huangder.lumibooks.domain.model.LongPressSelectionRange.DEFAULT,
    annotationStyle: com.huangder.lumibooks.ui.reader.engine.ReaderAnnotationStyle =
        com.huangder.lumibooks.ui.reader.engine.ReaderAnnotationStyle.DEFAULT,
    /** Foreign-language mode: gloss band and text; the band is part of the line spacing. */
    glossStyle: com.huangder.lumibooks.ui.reader.engine.ReaderGlossStyle = com.huangder.lumibooks.ui.reader.engine.ReaderGlossStyle.NONE,
    glossIndex: com.huangder.lumibooks.vocabulary.GlossIndex = com.huangder.lumibooks.vocabulary.GlossIndex.EMPTY,
    glossSpacingAnimating: Boolean = false,
    chineseMode: String = "original",
    ttsCurrentSentence: TtsSentencePosition? = null,
    ttsHighlightStyle: TtsHighlightStyle = TtsHighlightStyle.TEXT,
    comicModeEnabled: Boolean = false,
    imageAdjustments: ReaderImageAdjustments = ReaderImageAdjustments(),
    onSelectionCleared: () -> Unit = {},
    onViewportAnchor: (ContinuousViewportAnchor?, ReaderPositionLocator?) -> Unit = { _, _ -> },
    onVisibleCharacters: (List<ReaderVisibleCharacters>) -> Unit = {},
    bodyFontWeight: Float = 400f,
    autoScrollRunning: Boolean = false,
    autoScrollSpeed: Float = 1f,
    onAutoScrollEnd: () -> Unit = {},
    /** Optional last list item shown after the final chapter; receives whether it is mostly visible. */
    finishPage: (@Composable (visible: Boolean) -> Unit)? = null,
    ttsFollowEnabled: Boolean = true,
    ttsManualResumeSentence: TtsSentencePosition? = null,
    onManualScrollStarted: () -> Unit = {},
    listState: androidx.compose.foundation.lazy.LazyListState =
        rememberLazyListState(
            initialFirstVisibleItemIndex = currentChapter.coerceAtLeast(0),
            // Each item is a whole chapter. Item-count prefetch eagerly measures
            // the next chapter on the first drag, even when it is screens away.
            cacheWindow = remember { LazyLayoutCacheWindow(aheadFraction = 0.35f, behindFraction = 0.25f) }
        )
) {
    val currentOnMenuToggle by rememberUpdatedState(onMenuToggle)
    val menuTapGate = remember { ContinuousMenuTapGate() }
    // Last touch-down as fractions of the viewport, for customized tap zones.
    val lastTapRatio = remember { floatArrayOf(0.5f, 0.5f) }
    val dispatchMenuToggle = remember(menuTapGate) {
        {
            menuTapGate.dispatch(android.os.SystemClock.uptimeMillis()) {
                if (!ReaderTapZoneHook.dispatchRatio(lastTapRatio[0], lastTapRatio[1])) currentOnMenuToggle()
            }
            Unit
        }
    }
    if (chapterCount <= 0) return

    var initialRestoreCompleted by remember(chapterCount) { mutableStateOf(false) }
    var isRestoringPosition by remember { mutableStateOf(false) }
    var autoReadingTouchDown by remember { mutableStateOf(false) }
    val autoScrollDensity = LocalDensity.current.density
    val latestAutoScrollEnd by rememberUpdatedState(onAutoScrollEnd)
    LaunchedEffect(listState, autoScrollRunning, autoScrollSpeed, initialRestoreCompleted, isRestoringPosition) {
        if (!autoScrollRunning || !initialRestoreCompleted || isRestoringPosition) return@LaunchedEffect
        var previousFrameNanos = 0L
        val gestureGate = AutoReadingGestureGate()
        while (true) {
            val frameNanos = withFrameNanos { it }
            // Touch and fling only suspend motion; explicit pause belongs to the screen.
            if (!gestureGate.canAdvance(frameNanos / 1_000_000L,
                    autoReadingTouchDown || listState.isScrollInProgress)) {
                previousFrameNanos = 0L
                continue
            }
            if (previousFrameNanos != 0L) {
                val elapsedSeconds = ((frameNanos - previousFrameNanos).coerceAtMost(100_000_000L)) /
                    1_000_000_000f
                val distance = elapsedSeconds * 32f * autoScrollDensity * autoScrollSpeed
                if (distance > 0f) {
                    try {
                        listState.scrollBy(distance)
                    } catch (cancelled: CancellationException) {
                        // A user drag may cancel this individual scroll mutation.
                        // Preserve the loop, but propagate cancellation of the effect itself.
                        kotlinx.coroutines.currentCoroutineContext().let { context ->
                            if (context[kotlinx.coroutines.Job]?.isActive != true) throw cancelled
                        }
                        gestureGate.onInteraction(frameNanos / 1_000_000L)
                        previousFrameNanos = 0L
                        continue
                    }
                }
                if (!listState.canScrollForward &&
                    (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >= chapterCount - 1
                ) {
                    latestAutoScrollEnd()
                    return@LaunchedEffect
                }
            }
            previousFrameNanos = frameNanos
        }
    }

    val searchHighlightAlpha = remember { Animatable(0f) }
    // 漫画开关只允许纯图片章节铺满，不能让同一本书或下一本书的正文也丢失页边距。
    val chapterGap = if (comicModeEnabled) 0.dp else CONTINUOUS_CHAPTER_GAP_DP.dp
    val imageGap = if (comicModeEnabled) 0.dp else 8.dp
    // 连续滚动的章节正文宽度：漫画取完整视口，普通正文减去左右边距。
    // 章节内插图（ImageSpan）按这个宽度排版，否则解析器会退回“整屏减 44dp”的兜底值，
    // 导致拖动左右边距时图片尺寸不跟随、甚至被边距裁切。
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    val selectionViewportBounds = remember { android.graphics.Rect() }
    val readerDensity = LocalDensity.current.density
    // 笔记消息图标可伸入右边距的宽度（不超过页边距本身）。
    val noteMarkerReservePx = (minOf(marginRight, fontSize * 1.4f) * readerDensity)
        .roundToInt().coerceAtLeast(0)
    val contentWidthPx = if (viewportWidthPx <= 0) {
        0
    } else {
        val horizontalMarginPx = if (comicModeEnabled) 0 else
            ((marginLeft + marginRight) * readerDensity).roundToInt()
        (viewportWidthPx - horizontalMarginPx)
            .coerceAtLeast(1)
    }
    LaunchedEffect(contentWidthPx) {
        onContentSizeChanged(contentWidthPx, 0)
    }
    val textContentWidthPx = (viewportWidthPx - with(LocalDensity.current) {
        marginLeft.dp.roundToPx() + marginRight.dp.roundToPx()
    }).coerceAtLeast(1)
    // 原始章节文本缓存：相邻章节提前拉取，衔接处不再出现“只有标题/空白、松手后突然加载”。
    // 连续模式保留独立章节缓存和图片尺寸规则，文字由共享的 ReaderTextPainter 绘制。
    // 解码失败（null / 空）绝不写入缓存：写空串会让该章整场会话都渲染成空条目、且不再重试。
    val rawChapterTextCache = remember(chapterCount) {
        mutableStateMapOf<Int, CharSequence>()
    }
    // Formatting a chapter adds thousands of bionic spans. Publish it together
    // with the decoded source so lazy composition never does that work on Main.
    val preparedChapterTextCache = remember(chapterCount) {
        mutableStateMapOf<Int, CharSequence>()
    }
    // Keep the last rendered text while a setting change asks the parser for the same
    // chapter at a new width. This avoids replacing the visible list with placeholders.
    val chapterTextLayoutKeys = remember(chapterCount) {
        mutableStateMapOf<Int, ContinuousLayoutKey>()
    }
    val chapterTextComplete = remember(chapterCount) {
        mutableStateMapOf<Int, Boolean>()
    }
    fun publishFullChapter(index: Int, source: CharSequence, prepared: CharSequence, layoutKey: ContinuousLayoutKey) {
        rawChapterTextCache[index] = source
        preparedChapterTextCache[index] = prepared
        chapterTextLayoutKeys[index] = layoutKey
        chapterTextComplete[index] = true
    }
    val chapterLayoutKey = ContinuousLayoutKey(contentRevision, contentWidthPx, textContentWidthPx,
        comicModeEnabled, fontSize, bodyFontWeight, lineHeight, letterSpacingDp, paragraphSpacing, firstLineIndent,
        textAlignment, readerTypeface, chineseMode, bionicReadingEnabled, marginTop, marginBottom,
        readerDensity, (LocalAppBaseDensity.current ?: LocalDensity.current).fontScale,
        if (comicModeEnabled) 0 else viewportHeightPx, paragraphSpacingOverridden)
    val currentChapterLayoutKey by rememberUpdatedState(chapterLayoutKey)
    // A decoded chapter waiting for scrolling to stop belongs to the layout that requested it.
    val pendingFullChapterUpgrades = remember(chapterCount, chapterLayoutKey) {
        mutableStateMapOf<Int, Pair<CharSequence, CharSequence>>()
    }
    // Keep the viewport mode stable while the visible chapter is being re-decoded after a
    // setting change. Deriving this directly from a cache that is being rebuilt briefly adds
    // margins, changes the viewport height, and leaves a blank strip until the next scroll.
    var fullBleedViewport by remember { mutableStateOf(false) }
    LaunchedEffect(comicModeEnabled, listState.firstVisibleItemIndex, rawChapterTextCache[listState.firstVisibleItemIndex]) {
        rawChapterTextCache[listState.firstVisibleItemIndex]?.let { text ->
            fullBleedViewport = continuousChapterImages(text).isNotEmpty() &&
                (comicModeEnabled || continuousChapterIsCover(text))
        }
    }
    val chapterTextViews = remember(chapterCount) {
        mutableMapOf<Int, java.lang.ref.WeakReference<ContinuousSelectableTextView>>()
    }
    var guideViewportOrigin by remember { mutableStateOf(Offset.Zero) }
    fun guideTargets(visibleOnly: Boolean): List<Pair<Int, ReaderGuideLine>> {
        val viewport = selectionViewportBounds
        if (viewport.isEmpty) return emptyList()
        return listState.layoutInfo.visibleItemsInfo.flatMap { item ->
            val chapter = item.index
            val view = chapterTextViews[chapter]?.get()?.takeIf { it.isAttachedToWindow }
                ?: return@flatMap emptyList()
            val layout = view.layout ?: return@flatMap emptyList()
            val location = IntArray(2).also(view::getLocationInWindow)
            readableGuideLines(
                view.text, layout,
                location[0] + view.totalPaddingLeft.toFloat(),
                location[0] + view.width - view.totalPaddingRight.toFloat(),
                location[1] + view.totalPaddingTop.toFloat(),
                if (visibleOnly) viewport.top.toFloat() else Float.NEGATIVE_INFINITY,
                if (visibleOnly) viewport.bottom.toFloat() else Float.POSITIVE_INFINITY,
                density = view.resources.displayMetrics.density
            ).map { chapter to it }
        }
    }
    fun focusedGuideLine(): Pair<Int, ReaderGuideLine>? {
        val viewport = selectionViewportBounds
        val anchorY = viewport.top + viewport.height() / 3f
        val lines = guideTargets(true)
        val index = readerGuideFocusedIndex(lines.map { it.second }, anchorY, viewport.height().toFloat())
            ?: return null
        return lines[index]
    }
    // 各章节的实测高度：未解码章节按它预留占位高度，避免空条目只有 28dp 导致一滚跨四五章。
    // 只按章节数重建：改字号 / 改宽度时保留旧高度，列表不会瞬间塌成占位。
    val chapterHeights = remember(chapterCount) { mutableStateMapOf<Int, Int>() }
    var typicalChapterHeightPx by remember(chapterCount) { mutableIntStateOf(0) }
    val chapterGapPx = with(LocalDensity.current) { chapterGap.roundToPx() }
    val imageGapPx = with(LocalDensity.current) { imageGap.roundToPx() }
    val chapterLoadScope = rememberCoroutineScope()
    // EpubParser owns mutable width and ZIP state. Decode requests can be queued in
    // parallel, but the parser call itself must stay serialized so an old width cannot
    // race a new setting and produce a mismatched chapter span.
    val localDecodeMutex = remember { Mutex() }
    val chapterDecodeMutex = LocalOrientationDecodeMutex.current ?: localDecodeMutex
    // ZIP reads are serialized by [chapterDecodeMutex]; cap the surrounding jobs so formatting
    // and cache publication cannot build an unbounded backlog during a fast fling.
    val localDecodePermits = remember { Semaphore(2) }
    val chapterDecodePermits = LocalOrientationDecodePermits.current ?: localDecodePermits
    // 同一章会被「恢复定位 / 预加载 / 条目自身」同时请求；没有去重时 EPUB 会被解析三遍，
    // 先到的那次还可能被 updateReaderContentWidth 清掉解析缓存而返回空章节。
    val inFlightChapterLoads = remember(chapterCount) {
        mutableMapOf<Pair<Int, ContinuousLayoutKey>, Deferred<CharSequence?>>()
    }
    val inFlightChapterUpgrades = remember(chapterCount) {
        mutableMapOf<Pair<Int, ContinuousLayoutKey>, Deferred<Unit>>()
    }
    val failedChapterLoadCounts = remember(chapterCount) {
        mutableMapOf<Pair<Int, ContinuousLayoutKey>, Int>()
    }
    var startFullChapterUpgrade: ((Int, ContinuousLayoutKey) -> Unit)? = null

    /**
     * 解码一章正文并写入缓存，同一 (chapter, 排版参数) 的并发请求共用一次解码。
     *
     * 返回 null 表示这一章暂时没有正文（失败或空章节）；失败次数有上限，
     * 避免不可读的章节在每次视口变化时都重新解码一遍。
     */
    suspend fun loadChapterOnce(index: Int): CharSequence? {
        val layoutKey = chapterLayoutKey
        val requestKey = index to layoutKey
        rawChapterTextCache[index]?.let { cached ->
            if (cached.isNotEmpty() && chapterTextLayoutKeys[index] == layoutKey) {
                if (chapterTextComplete[index] != true) {
                    startFullChapterUpgrade?.invoke(index, layoutKey)
                }
                return cached
            }
        }
        if ((failedChapterLoadCounts[requestKey] ?: 0) >= CONTINUOUS_CHAPTER_MAX_LOAD_ATTEMPTS) return null
        val started = inFlightChapterLoads[requestKey]
            ?: chapterLoadScope.async {
                chapterDecodePermits.withPermit {
                    var returnedPreview = false
                    val loaded = withContext(Dispatchers.IO) {
                        chapterDecodeMutex.withLock {
                            val requestedPreview = loadChapterPreviewText?.invoke(
                                index,
                                contentWidthPx.takeIf { it > 0 }
                            )
                            var loaded = if (requestedPreview != null && requestedPreview.text.isNotEmpty()) {
                                returnedPreview = !requestedPreview.isComplete
                                requestedPreview.text
                            } else {
                                loadChapterText(index, contentWidthPx.takeIf { it > 0 })
                            }
                            // 纯图片仍按整屏宽解码；含正文的插图要按正文列宽重排，避免撑出左右边距。
                            val spanned = loaded as? android.text.Spanned
                            if (comicModeEnabled && textContentWidthPx != contentWidthPx &&
                                spanned != null && continuousChapterImages(spanned).isEmpty() &&
                                spanned.getSpans(0, spanned.length, ImageSpan::class.java).isNotEmpty()
                            ) {
                                val alternatePreview = loadChapterPreviewText?.invoke(index, textContentWidthPx)
                                loaded = if (alternatePreview != null && alternatePreview.text.isNotEmpty()) {
                                    returnedPreview = !alternatePreview.isComplete
                                    alternatePreview.text
                                } else {
                                    loadChapterText(index, textContentWidthPx)
                                }
                            }
                            loaded
                        }
                    }
                    val prepared = loaded?.takeIf { it.isNotEmpty() }?.let { source ->
                        withContext(Dispatchers.Default) {
                            tracePerformance("Lumi.scroll.chapter_prepare") {
                                val converted = com.huangder.lumibooks.util.ChineseConverter
                                    .convertPreservingSpans(source, chineseMode)
                                prepareContinuousIllustrations(converted, layoutKey,
                                    marginLeft, marginRight)
                            }
                        }
                    }
                    // Publication belongs to the shared job, not a lazily composed item that
                    // can be disposed before await() returns. All state writes stay on Main.
                    if (currentChapterLayoutKey == layoutKey) {
                        if (loaded.isNullOrEmpty()) {
                            failedChapterLoadCounts[requestKey] = (failedChapterLoadCounts[requestKey] ?: 0) + 1
                        } else {
                            failedChapterLoadCounts.remove(requestKey)
                            rawChapterTextCache[index] = loaded
                            preparedChapterTextCache[index] = checkNotNull(prepared)
                            chapterTextLayoutKeys[index] = layoutKey
                            chapterTextComplete[index] = !returnedPreview
                        }
                    }
                    if (returnedPreview && !loaded.isNullOrEmpty() && currentChapterLayoutKey == layoutKey) {
                        startFullChapterUpgrade?.invoke(index, layoutKey)
                    }
                    loaded
                }
            }.also { pending ->
                inFlightChapterLoads[requestKey] = pending
                pending.invokeOnCompletion {
                    chapterLoadScope.launch {
                        if (inFlightChapterLoads[requestKey] === pending) inFlightChapterLoads.remove(requestKey)
                    }
                }
            }
        return try { started.await() } finally {
            if (started.isCompleted && inFlightChapterLoads[requestKey] === started) {
                inFlightChapterLoads.remove(requestKey)
            }
        }
    }

    startFullChapterUpgrade = { index, layoutKey ->
        val requestKey = index to layoutKey
        if (inFlightChapterUpgrades[requestKey] == null && index !in pendingFullChapterUpgrades) {
          val pending = chapterLoadScope.async {
            chapterDecodePermits.withPermit {
                val loaded = withContext(Dispatchers.IO) {
                    chapterDecodeMutex.withLock {
                        var text = loadChapterText(index, contentWidthPx.takeIf { it > 0 })
                        val spanned = text as? android.text.Spanned
                        if (comicModeEnabled && textContentWidthPx != contentWidthPx &&
                            spanned != null && continuousChapterImages(spanned).isEmpty() &&
                            spanned.getSpans(0, spanned.length, ImageSpan::class.java).isNotEmpty()
                        ) {
                            text = loadChapterText(index, textContentWidthPx)
                        }
                        text
                    }
                }
                val prepared = loaded?.takeIf { it.isNotEmpty() }?.let { source ->
                    withContext(Dispatchers.Default) {
                        val converted = com.huangder.lumibooks.util.ChineseConverter
                            .convertPreservingSpans(source, chineseMode)
                        prepareContinuousIllustrations(converted, layoutKey,
                                    marginLeft, marginRight)
                    }
                }
                if (currentChapterLayoutKey == layoutKey && !loaded.isNullOrEmpty() && prepared != null) {
                    if (listState.layoutInfo.visibleItemsInfo.any { it.index == index }) {
                        pendingFullChapterUpgrades[index] = loaded to prepared
                    } else {
                        publishFullChapter(index, loaded, prepared, layoutKey)
                    }
                }
            }
          }.also { pending ->
              inFlightChapterUpgrades[requestKey] = pending
              pending.invokeOnCompletion {
                  chapterLoadScope.launch {
                      if (inFlightChapterUpgrades[requestKey] === pending) inFlightChapterUpgrades.remove(requestKey)
                  }
                }
            }
        }
    }

    val restoreTarget = remember(chapterCount) {
        currentChapter.coerceIn(0, chapterCount - 1)
    }
    val restoreFraction = remember(chapterCount) {
        initialChapterFraction.coerceIn(0f, 0.9999f)
    }
    val restoreCharacterOffset = remember(chapterCount) { initialCharacterOffset }

    // Decode the restored chapter first. Starting the neighbors in the same frame lets them
    // occupy the decode permits while the only chapter that can paint the first viewport is
    // still parsing, which makes the reader look empty on a cold open.
    LaunchedEffect(chapterLayoutKey, contentWidthPx, restoreTarget) {
        if (contentWidthPx <= 0) return@LaunchedEffect
        loadChapterOnce(restoreTarget)
        sequenceOf(
            restoreTarget - 1,
            restoreTarget + 1,
            restoreTarget + 2,
        ).filter { it in 0 until chapterCount }.forEach { chapter ->
            chapterLoadScope.launch { loadChapterOnce(chapter) }
        }
    }

    var restoredLayoutKey by remember { mutableStateOf<ContinuousLayoutKey?>(null) }
    var consumedRequestId by remember { mutableStateOf<Long?>(null) }
    var userScrollPending by remember { mutableStateOf(false) }
    // 用户拖动计数（开始 / 结束都计数）：恢复定位一旦发现它变化就让位给用户，
    // 不再把位置拉回去；纯滚动模式下也用它决定是否还允许把位置强拉回恢复点。
    var userScrollGeneration by remember { mutableIntStateOf(0) }
    var userDragging by remember { mutableStateOf(false) }
    var manualScrollBlocksTts by remember { mutableStateOf(false) }
    val latestManualScrollStarted by rememberUpdatedState(onManualScrollStarted)
    val latestTtsFollowEnabled by rememberUpdatedState(ttsFollowEnabled)
    LaunchedEffect(ttsFollowEnabled) {
        if (ttsFollowEnabled) manualScrollBlocksTts = false
    }
    fun beginManualScroll() {
        manualScrollBlocksTts = true
        latestManualScrollStarted()
        userScrollPending = true
        userScrollGeneration++
    }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    selectionController.clear()
                    userDragging = true
                    beginManualScroll()
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    userDragging = false
                    userScrollGeneration++
                }
                else -> Unit
            }
        }
    }
    val requestedPosition by scrollRequests.collectAsState()

    /** 首个跨过视口顶边的章节条目（index, offset, size）。 */
    fun firstVisibleItem(): Triple<Int, Int, Int>? =
        listState.layoutInfo.visibleItemsInfo
            .firstOrNull { item -> item.index < chapterCount && item.offset + item.size > 0 }
            ?.let { item -> Triple(item.index, item.offset, item.size) }

    LaunchedEffect(pendingFullChapterUpgrades.keys.toList(), listState.isScrollInProgress,
        isRestoringPosition, initialRestoreCompleted, chapterLayoutKey) {
        if (!initialRestoreCompleted || isRestoringPosition || listState.isScrollInProgress) return@LaunchedEffect
        val index = pendingFullChapterUpgrades.keys.firstOrNull() ?: return@LaunchedEffect
        val (source, prepared) = pendingFullChapterUpgrades[index] ?: return@LaunchedEffect
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        val view = chapterTextViews[index]?.get()
        val oldText = view?.text ?: rawChapterTextCache[index]
        val anchor = if (item != null && oldText != null) {
            val fullWidth = continuousChapterImages(oldText).isNotEmpty() &&
                (comicModeEnabled || continuousChapterIsCover(oldText))
            captureContinuousViewportAnchor(index, item.offset, oldText, view?.layout,
                if (fullWidth) viewportWidthPx else contentWidthPx, imageGapPx,
                if (comicModeEnabled) 0 else viewportHeightPx)
        } else null
        val scrollGeneration = userScrollGeneration
        publishFullChapter(index, source, prepared, chapterLayoutKey)
        pendingFullChapterUpgrades.remove(index)
        if (anchor != null) {
            repeat(2) { withFrameNanos { } }
            if (scrollGeneration == userScrollGeneration && !listState.isScrollInProgress) {
                val updatedView = chapterTextViews[index]?.get()
                val fullWidth = continuousChapterImages(source).isNotEmpty() &&
                    (comicModeEnabled || continuousChapterIsCover(source))
                val offset = continuousViewportAnchorOffset(anchor, source, updatedView?.layout,
                    if (fullWidth) viewportWidthPx else contentWidthPx, imageGapPx,
                    if (comicModeEnabled) 0 else viewportHeightPx)
                if (offset != null) listState.scrollToItem(index, offset.coerceAtLeast(0))
            }
        }
    }

    val latestOnViewportAnchor by rememberUpdatedState(onViewportAnchor)
    val latestOnVisibleCharacters by rememberUpdatedState(onVisibleCharacters)
    val viewportImageCache = remember(chapterLayoutKey, viewportWidthPx, viewportHeightPx, imageGapPx) {
        ContinuousViewportImageCache(viewportWidthPx, contentWidthPx, imageGapPx,
            if (comicModeEnabled) 0 else viewportHeightPx, comicModeEnabled)
    }
    LaunchedEffect(listState, viewportImageCache) {
        snapshotFlow {
            val viewport = listState.layoutInfo
            viewport.visibleItemsInfo.flatMap { item ->
                val text = rawChapterTextCache[item.index] ?: return@flatMap emptyList()
                continuousVisibleCharacters(item.index, item.offset, text,
                    chapterTextViews[item.index]?.get()?.layout,
                    viewportImageCache.positions(item.index, text),
                    viewport.viewportStartOffset, viewport.viewportEndOffset)
            }
        }.distinctUntilChanged().collect { latestOnVisibleCharacters(it) }
    }
    LaunchedEffect(listState, viewportImageCache) {
        snapshotFlow {
            if (isRestoringPosition || !initialRestoreCompleted) null else firstVisibleItem()?.let { (index, offset, size) ->
                val text = rawChapterTextCache[index] ?: return@let null
                val view = chapterTextViews[index]?.get()
                val anchor = captureContinuousViewportAnchor(index, offset, view?.layout, viewportImageCache.positions(index, text))
                val position = ReaderPositionLocator(
                    chapterIndex = index,
                    chapterFraction = (-offset.toFloat() / size.coerceAtLeast(1)).coerceIn(0f, 0.9999f),
                    flow = ReaderPositionFlow.CONTINUOUS,
                    characterOffset = anchor?.character
                )
                anchor to position
            }
        }.collect { latestOnViewportAnchor(it?.first, it?.second) }
    }

    // Captured during composition, before AndroidView receives the new font/text/width.
    // A setting reflow may only restore this anchor while the user has not moved again.
    val reflowSnapshot = remember(chapterLayoutKey) {
        val anchor = firstVisibleItem()?.let { (index, offset, _) ->
            val view = chapterTextViews[index]?.get()
            val text = view?.text ?: rawChapterTextCache[index] ?: return@let null
            val fullWidth = continuousChapterImages(text).isNotEmpty() &&
                (restoredLayoutKey?.comic == true || continuousChapterIsCover(text))
            captureContinuousViewportAnchor(index, offset, text, view?.layout,
                if (fullWidth) viewportWidthPx else restoredLayoutKey?.imageWidth ?: contentWidthPx,
                if (restoredLayoutKey?.comic == true) 0 else (8 * readerDensity).roundToInt(),
                if (restoredLayoutKey?.comic == true) 0 else viewportHeightPx)
        }
        anchor to userScrollGeneration
    }
    val glossViewportSnapshot = remember(glossSpacingAnimating, glossStyle.bandPx.takeUnless { glossSpacingAnimating }) {
        val anchor = firstVisibleItem()?.let { (chapter, offset, _) ->
            val layout = chapterTextViews[chapter]?.get()?.layout ?: return@let null
            captureContinuousViewportAnchor(chapter, offset, layout, emptyList())
        }
        anchor to userScrollGeneration
    }
    LaunchedEffect(glossStyle.bandPx, glossViewportSnapshot) {
        val anchor = glossViewportSnapshot.first ?: return@LaunchedEffect
        withFrameNanos { }
        if (!initialRestoreCompleted || glossViewportSnapshot.second != userScrollGeneration ||
            listState.isScrollInProgress || requestedPosition != null) return@LaunchedEffect
        val view = chapterTextViews[anchor.chapter]?.get() ?: return@LaunchedEffect
        val layout = view.layout ?: return@LaunchedEffect
        val offset = (continuousCharacterTop(layout, anchor.character) - anchor.lineViewportTop).coerceAtLeast(0)
        if (firstVisibleItem()?.let { it.first == anchor.chapter && it.second == -offset } != true) {
            listState.requestScrollToItem(anchor.chapter, offset)
        }
    }

    /**
     * 等待目标章节量出真实高度。
     *
     * 旧实现在等待期间每帧都 `scrollToItem(target)`，会把列表钉在目标章上最长 300 帧（约 5 秒），
     * 用户表现为“完全滚不动”、松手后又被拉回去。现在是有界等待（帧预算 + 时间预算），
     * 补锚最多两次，且用户一开始拖动就立刻放弃。
     */
    suspend fun awaitStableChapterMeasurement(
        target: Int,
        startUserScrollGeneration: Int
    ): androidx.compose.foundation.lazy.LazyListItemInfo? {
        var lastSize = -1
        var stableFrames = 0
        var reAnchors = 0
        var frames = 0
        val deadlineNanos = System.nanoTime() + CONTINUOUS_RESTORE_WAIT_BUDGET_MS * 1_000_000L
        while (frames < CONTINUOUS_RESTORE_WAIT_MAX_FRAMES && System.nanoTime() < deadlineNanos) {
            withFrameNanos { }
            frames++
            if (userScrollGeneration != startUserScrollGeneration) return null
            val item = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == target && it.size > 0 }
            if (item == null) {
                // Chapters before the target can expand after their placeholders load and push the
                // target out of the viewport. Re-anchor a bounded number of times, and never while
                // the user is dragging — otherwise the list fights the finger.
                if (!userDragging && reAnchors < CONTINUOUS_RESTORE_MAX_REANCHORS) {
                    reAnchors++
                    listState.scrollToItem(target)
                }
                lastSize = -1
                stableFrames = 0
                continue
            }
            // Prefetch and visible items publish into the same cache; no item-local
            // loaded flag may hold up restoration after its producing view was disposed.
            if (rawChapterTextCache[target].isNullOrEmpty()) {
                lastSize = -1
                stableFrames = 0
                continue
            }
            if (item.size == lastSize) {
                stableFrames++
            } else {
                lastSize = item.size
                stableFrames = 1
            }
            val textView = chapterTextViews[target]?.get()
            val textMeasured = textView != null && textView.layout != null && !textView.isLayoutRequested
            val imagesMeasured = rawChapterTextCache[target]?.let { continuousChapterImages(it).isNotEmpty() } == true
            if (stableFrames >= CONTINUOUS_RESTORE_STABLE_FRAMES && (textMeasured || imagesMeasured)) {
                return item
            }
        }
        // Leave the coarse placement alone, but never report an unconfirmed position.
        return null
    }

    /** 把目标章节锚到 TOP，再按字符锚点 / 章内比例落到具体位置，返回落点比例。 */
    suspend fun scrollToPosition(
        target: Int,
        fraction: Float,
        characterOffset: Int?,
        startUserScrollGeneration: Int,
        lineViewportTop: Int = 0
    ): Float? {
        // Decode before waiting for frames: slow chapters must not consume the restore while they
        // still show a placeholder, or lose their load when preceding chapters push them offscreen.
        // 等待仍然有界（帧预算）：解码在共享 scope 里继续跑，稍后照样会落进缓存，
        // 卡住 / 极慢的章节不能把恢复流程挂死。
        if (rawChapterTextCache[target].isNullOrEmpty()) {
            chapterLoadScope.launch { loadChapterOnce(target) }
            var decodeFrames = 0
            while (decodeFrames < CONTINUOUS_RESTORE_WAIT_MAX_FRAMES &&
                rawChapterTextCache[target].isNullOrEmpty()
            ) {
                if (userScrollGeneration != startUserScrollGeneration) return null
                withFrameNanos { }
                decodeFrames++
            }
        }
        // 用户在解码期间自己滚了：立刻让位，不再把位置拉到目标章。
        if (userScrollGeneration != startUserScrollGeneration) return null
        listState.scrollToItem(target)
        val item = awaitStableChapterMeasurement(target, startUserScrollGeneration) ?: return null
        val textOffset = characterOffset?.let { offset ->
            chapterTextViews[target]?.get()?.layout?.let { continuousCharacterTop(it, offset) }
                ?: rawChapterTextCache[target]?.let { text ->
                    continuousImageCharacterTop(text, contentWidthPx, imageGapPx, offset)
                }
        }
        val scrollOffset = (textOffset?.let { it.toFloat() - lineViewportTop } ?: (item.size * fraction))
            .coerceIn(0f, (item.size - 1).coerceAtLeast(0).toFloat())
        // A single absolute placement also works for a target several viewports into a chapter.
        listState.scrollToItem(target, scrollOffset.roundToInt())
        return (scrollOffset / item.size.coerceAtLeast(1)).coerceIn(0f, 0.9999f)
    }

    LaunchedEffect(requestedPosition, chapterCount, contentWidthPx) {
        if (contentWidthPx <= 0) return@LaunchedEffect
        val request = requestedPosition
        if (request != null && request.requestId == consumedRequestId) {
            scrollRequests.compareAndSet(request, null)
            return@LaunchedEffect
        }
        if (request == null && initialRestoreCompleted) return@LaunchedEffect
        if (request != null) consumedRequestId = request.requestId
        val target = (request?.chapterIndex ?: restoreTarget).coerceIn(0, chapterCount - 1)
        // Automatic prefetch retries are bounded; an explicit jump may retry a
        // previously unavailable chapter even if prefetch used that budget.
        if (request != null) failedChapterLoadCounts.remove(target to chapterLayoutKey)
        val fraction = (request?.chapterFraction ?: restoreFraction).coerceIn(0f, 0.9999f)
        // 初始恢复到进度时，用户已经自己滚过就不再强拉回恢复点（改排版、改字号会重跑本 effect）。
        val canForceScroll = request != null || userScrollGeneration == 0
        val startUserScrollGeneration = userScrollGeneration
        var reached: Float? = null
        try {
            if (canForceScroll) {
                isRestoringPosition = true
                reached = scrollToPosition(
                    target,
                    fraction,
                    if (request != null) request.characterOffset else restoreCharacterOffset,
                    startUserScrollGeneration,
                    request?.lineViewportTop ?: 0
                )
            }
            reached?.let { value ->
                onChapterVisible(target, value, request?.origin ?: TtsPageChangeOrigin.LAYOUT)
            }
        } finally {
            isRestoringPosition = false
            if (reached != null) firstVisibleItem()?.let { (index, offset, _) ->
                val text = rawChapterTextCache[index] ?: return@let
                val fullWidth = continuousChapterImages(text).isNotEmpty() &&
                    (comicModeEnabled || continuousChapterIsCover(text))
                latestOnViewportAnchor(captureContinuousViewportAnchor(index, offset, text,
                    chapterTextViews[index]?.get()?.layout,
                    if (fullWidth) viewportWidthPx else contentWidthPx, imageGapPx,
                    if (comicModeEnabled) 0 else viewportHeightPx), null)
            }
            request?.let { onRestoreRequestComplete(it.requestId, reached != null) }
            // Also consume on cancellation (a width change or a newer request), otherwise
            // a stopped navigation can be replayed as an initial restore after finger-up.
            initialRestoreCompleted = true
            restoredLayoutKey = chapterLayoutKey
            onRestoreComplete()
            if (request != null) scrollRequests.compareAndSet(request, null)
        }
    }

    val ttsChapterTextComplete = ttsCurrentSentence?.let { chapterTextComplete[it.chapterIndex] }
    LaunchedEffect(ttsCurrentSentence, ttsFollowEnabled, manualScrollBlocksTts, chapterLayoutKey, viewportHeightPx,
        initialRestoreCompleted, ttsChapterTextComplete, requestedPosition, isRestoringPosition, ttsManualResumeSentence) {
        val scrollGeneration = userScrollGeneration
        fun canFollow() = latestTtsFollowEnabled && !manualScrollBlocksTts &&
            !userDragging && userScrollGeneration == scrollGeneration
        if (!canFollow() || requestedPosition != null || isRestoringPosition) return@LaunchedEffect
        val sentence = ttsCurrentSentence ?: return@LaunchedEffect
        if (sentence == ttsManualResumeSentence) return@LaunchedEffect
        if (!initialRestoreCompleted || viewportHeightPx <= 0 ||
            sentence.chapterIndex !in 0 until chapterCount
        ) return@LaunchedEffect
        val chapter = sentence.chapterIndex
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == chapter }) {
            listState.scrollToItem(chapter)
        }
        repeat(CONTINUOUS_RESTORE_WAIT_MAX_FRAMES) {
            withFrameNanos { }
            if (!canFollow()) return@LaunchedEffect
            if (selectionViewportBounds.isEmpty) return@repeat
            val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == chapter }
                ?: return@repeat
            val view = chapterTextViews[chapter]?.get()?.takeIf {
                it.isAttachedToWindow && !it.isLayoutRequested && it.layout != null
            } ?: return@repeat
            val layout = view.layout ?: return@repeat
            if (sentence.endOffset > layout.text.length && ttsChapterTextComplete != true) {
                return@repeat
            }
            val start = sentence.startOffset.coerceIn(0, layout.text.length)
            val end = (sentence.endOffset - 1).coerceIn(start, layout.text.length)
            val firstLine = layout.getLineForOffset(start)
            val lastLine = layout.getLineForOffset(end)
            val viewY = IntArray(2).also(view::getLocationInWindow)[1]
            val viewportTop = selectionViewportBounds.top
            val lineTop = viewY + view.totalPaddingTop + layout.getLineTop(firstLine)
            val lineBottom = viewY + view.totalPaddingTop + layout.getLineBottom(lastLine)
            val bottom = (selectionViewportBounds.bottom - (104 * readerDensity).roundToInt())
                .coerceAtLeast(viewportTop + 1)
            if (lineBottom > bottom || lineTop < viewportTop) {
                val viewTopInItem = viewY - viewportTop - item.offset
                val visibleHeight = bottom - viewportTop
                val targetLineBottom = if (lineBottom - lineTop > visibleHeight) {
                    layout.getLineBottom(firstLine)
                } else {
                    layout.getLineBottom(lastLine)
                }
                val targetOffset = (viewTopInItem + view.totalPaddingTop +
                    targetLineBottom - visibleHeight).coerceAtLeast(0)
                listState.scrollToItem(chapter, targetOffset)
            }
            val settledItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == chapter }
            if (settledItem != null && settledItem.size > 0) {
                val fraction = (-settledItem.offset).toFloat()
                    .div(settledItem.size).coerceIn(0f, 0.9999f)
                onChapterVisible(chapter, fraction, TtsPageChangeOrigin.LAYOUT)
            }
            return@LaunchedEffect
        }
    }

    val reflowAnchor = reflowSnapshot.first
    LaunchedEffect(chapterLayoutKey, reflowAnchor?.let { chapterTextLayoutKeys[it.chapter] }, initialRestoreCompleted) {
        if (!initialRestoreCompleted || restoredLayoutKey == chapterLayoutKey) return@LaunchedEffect
        val anchor = reflowAnchor ?: return@LaunchedEffect
        if (requestedPosition != null || userScrollGeneration != reflowSnapshot.second || listState.isScrollInProgress) {
            restoredLayoutKey = chapterLayoutKey
            return@LaunchedEffect
        }
        // Keep old pixels and position until this exact layout is decoded. A late result
        // re-enters this effect; the generation check gives any intervening drag priority.
        if (chapterTextLayoutKeys[anchor.chapter] != chapterLayoutKey) return@LaunchedEffect
        isRestoringPosition = true
        try {
            var previousSize = -1
            var stableFrames = 0
            var reAnchors = 0
            for (frame in 0 until CONTINUOUS_RESTORE_WAIT_MAX_FRAMES) {
                withFrameNanos { }
                if (userScrollGeneration != reflowSnapshot.second || requestedPosition != null) return@LaunchedEffect
                val view = chapterTextViews[anchor.chapter]?.get()
                val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == anchor.chapter }
                if (item == null) {
                    // A large font/image shrink can move the anchor's chapter completely
                    // out of view. Compose it again before resolving its character geometry.
                    if (reAnchors >= CONTINUOUS_RESTORE_MAX_REANCHORS) return@LaunchedEffect
                    reAnchors++
                    listState.scrollToItem(anchor.chapter)
                    previousSize = -1
                    stableFrames = 0
                    continue
                }
                if (view?.isLayoutRequested == true || item.size != previousSize) stableFrames = 0 else stableFrames++
                previousSize = item.size
                if (stableFrames < 2) continue
                val text = view?.text ?: rawChapterTextCache[anchor.chapter] ?: return@LaunchedEffect
                val fullWidth = continuousChapterImages(text).isNotEmpty() &&
                    (comicModeEnabled || continuousChapterIsCover(text))
                val offset = continuousViewportAnchorOffset(anchor, text, view?.layout,
                    if (fullWidth) viewportWidthPx else contentWidthPx, imageGapPx, if (comicModeEnabled) 0 else viewportHeightPx)
                    ?: return@LaunchedEffect
                listState.scrollToItem(anchor.chapter, offset.coerceAtLeast(0))
                restoredLayoutKey = chapterLayoutKey
                break
            }
        } finally { isRestoringPosition = false }
    }

    LaunchedEffect(chapterLayoutKey) {
        if (contentWidthPx <= 0) return@LaunchedEffect
        // Decode/format on the existing bounded worker queue while a fling is moving.
        // Waiting for idle makes every newly reached chapter pay the cold-load cost.
        var previousIndex = listState.firstVisibleItemIndex
        var direction = 1
        snapshotFlow { listState.firstVisibleItemIndex to listState.isScrollInProgress }
            .distinctUntilChanged().collectLatest { (index, _) ->
            if (index != previousIndex) {
                direction = if (index < previousIndex) -1 else 1
                previousIndex = index
            }
            // Leave the measured heights in place for jumps and back-scrolling. Never drop a
            // visible item, the adjacent prefetch window or a pending restore/selection.
            if (initialRestoreCompleted && !isRestoringPosition && rawChapterTextCache.size > 12) {
                val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: index
                val nearby = (index - 4)..(last + 4)
                val stale = rawChapterTextCache.keys.filter { chapter ->
                    chapter !in nearby && chapter !in pendingFullChapterUpgrades &&
                        chapterTextViews[chapter]?.get()?.isAttachedToWindow != true &&
                        (chapter to chapterLayoutKey) !in inFlightChapterUpgrades &&
                        (chapter to chapterLayoutKey) !in inFlightChapterLoads
                }
                for (chapter in stale) {
                    preparedChapterTextCache.remove(chapter)
                    rawChapterTextCache.remove(chapter)
                    chapterTextLayoutKeys.remove(chapter)
                    chapterTextComplete.remove(chapter)
                    chapterTextViews.remove(chapter)
                }
            }
            listOf(index, index + direction, index - direction, index + 2 * direction)
                .filter { it in 0 until chapterCount }
                .forEach { neighbor -> loadChapterOnce(neighbor) }
        }
    }

    /**
     * 等视口静下来（首个可见条目连续 [CONTINUOUS_REPORT_STABLE_FRAMES] 帧不变）再取位置。
     * 章节陆续解码时条目高度会跳变，直接上报会把“正在加载的邻居”报成当前章节。
     */
    suspend fun awaitStableViewportItem(): Triple<Int, Int, Int>? {
        var lastIndex = -1
        var lastOffset = Int.MIN_VALUE
        var lastSize = -1
        var stableFrames = 0
        repeat(CONTINUOUS_REPORT_STABILITY_MAX_FRAMES) {
            withFrameNanos { }
            val item = firstVisibleItem()
            if (item == null) {
                lastIndex = -1
                lastOffset = Int.MIN_VALUE
                lastSize = -1
                stableFrames = 0
                return@repeat
            }
            // A finger-up event is emitted before LazyColumn's fling settles. Do not
            // publish a position while the list is still moving, or the outer state can
            // immediately feed the old chapter-start position back into the reader.
            if (listState.isScrollInProgress) {
                lastIndex = item.first
                lastOffset = item.second
                lastSize = item.third
                stableFrames = 0
                return@repeat
            }
            val (index, offset, size) = item
            if (index == lastIndex && offset == lastOffset && size == lastSize) {
                stableFrames++
            } else {
                lastIndex = index
                lastOffset = offset
                lastSize = size
                stableFrames = 1
            }
            if (stableFrames >= CONTINUOUS_REPORT_STABLE_FRAMES) return item
        }
        return null
    }

    LaunchedEffect(listState, chapterCount, contentRevision, contentWidthPx, textContentWidthPx) {
        if (contentWidthPx <= 0) return@LaunchedEffect
        snapshotFlow {
            Triple(
                userDragging,
                isRestoringPosition,
                listState.isScrollInProgress to firstVisibleItem()
            )
        }.distinctUntilChanged().collectLatest { viewport ->
            val (dragging, restoring, scrollingAndItem) = viewport
            val (scrolling, item) = scrollingAndItem
            item ?: return@collectLatest
            if (dragging) {
                userScrollPending = true
                return@collectLatest
            }
            // DragInteraction.Stop arrives before the inertial fling finishes. Keep the
            // pending user scroll alive until LazyColumn reports that scrolling stopped.
            if (scrolling) return@collectLatest
            // 恢复定位还没收尾时不上报：否则恢复过程本身会被记成“用户翻了章节”。
            if (!userScrollPending || restoring) return@collectLatest
            val stable = awaitStableViewportItem() ?: return@collectLatest
            val (stableIndex, stableOffset, stableSize) = stable
            if (stableIndex !in 0 until chapterCount ||
                rawChapterTextCache[stableIndex].isNullOrEmpty() ||
                stableSize <= 0
            ) {
                return@collectLatest
            }
            userScrollPending = false
            val fraction = (-stableOffset).toFloat().div(stableSize).coerceIn(0f, 0.9999f)
            onChapterVisible(stableIndex, fraction, TtsPageChangeOrigin.USER)
        }
    }
    LaunchedEffect(searchHighlight) {
        searchHighlightAlpha.snapTo(0f)
        if (searchHighlight != null) {
            repeat(2) {
                searchHighlightAlpha.animateTo(1f, tween(500))
                searchHighlightAlpha.animateTo(0f, tween(500))
            }
            onSearchHighlightFinished()
        }
    }

    Box(Modifier.fillMaxSize().background(Color(backgroundColor))
        .onGloballyPositioned { guideViewportOrigin = it.positionInWindow() }) {
        if (!backgroundImagePath.isNullOrBlank()) {
            AndroidView(
                factory = { context ->
                    ImageView(context).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        alpha = backgroundImageOpacity.coerceIn(0f, 1f)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val radius = backgroundImageBlurDp.coerceIn(0f, 40f) *
                                resources.displayMetrics.density
                            setRenderEffect(
                                if (radius >= 0.5f) android.graphics.RenderEffect.createBlurEffect(
                                    radius,
                                    radius,
                                    android.graphics.Shader.TileMode.CLAMP
                                ) else null
                            )
                        }
                        load(java.io.File(backgroundImagePath))
                    }
                },
                update = { imageView ->
                    imageView.alpha = backgroundImageOpacity.coerceIn(0f, 1f)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val radius = backgroundImageBlurDp.coerceIn(0f, 40f) *
                            imageView.resources.displayMetrics.density
                        imageView.setRenderEffect(
                            if (radius >= 0.5f) android.graphics.RenderEffect.createBlurEffect(
                                radius,
                                radius,
                                android.graphics.Shader.TileMode.CLAMP
                            ) else null
                        )
                    }
                    imageView.load(java.io.File(backgroundImagePath))
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    viewportWidthPx = size.width
                    viewportHeightPx = size.height
                }
                // 上下边距属于可视区域：contentPadding 只在整份列表的首尾留白，
                // 滚进章节中段后正文仍会覆盖页眉/页脚。缩小并裁剪视口才能始终保留它们。
                .padding(
                    top = if (fullBleedViewport) 0.dp else marginTop.dp,
                    bottom = if (fullBleedViewport) 0.dp else marginBottom.dp
                )
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInWindow()
                    selectionViewportBounds.set(bounds.left.roundToInt(), bounds.top.roundToInt(),
                        bounds.right.roundToInt(), bounds.bottom.roundToInt())
                }
                .clipToBounds()
                .pointerInput(listState) {
                    try {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                autoReadingTouchDown = event.changes.any { it.pressed }
                                event.changes.firstOrNull { it.pressed && !it.previousPressed }?.let { down ->
                                    lastTapRatio[0] = down.position.x / size.width.coerceAtLeast(1)
                                    lastTapRatio[1] = down.position.y / size.height.coerceAtLeast(1)
                                }
                            }
                        }
                    } finally {
                        autoReadingTouchDown = false
                    }
                }
                .pointerInput(lineGuideEnabled) {
                    detectTapGestures(onTap = { tap ->
                        if (!lineGuideEnabled) {
                            dispatchMenuToggle()
                        } else {
                            val current = focusedGuideLine() ?: return@detectTapGestures
                            val all = guideTargets(false)
                            val index = all.indexOfFirst {
                                it.first == current.first &&
                                    it.second.startOffset == current.second.startOffset
                            }
                            val tapWindowY = selectionViewportBounds.top + tap.y
                            val direction = if (tapWindowY < current.second.bounds.centerY()) -1 else 1
                            val next = readerGuideStepIndex(index, all.size, direction)
                                ?.let(all::get)
                            val distance = readerGuideScrollDistance(
                                current.second.bounds.centerY(),
                                next?.second?.bounds?.centerY(),
                                current.second.bounds.height(), direction
                            )
                            beginManualScroll()
                            chapterLoadScope.launch { listState.scrollBy(distance) }
                        }
                    })
                }
        ) {
        items(chapterCount, key = { it }) { chapterIndex ->
            val isLoaded = !preparedChapterTextCache[chapterIndex].isNullOrEmpty()
            LaunchedEffect(chapterIndex, chapterLayoutKey) {
                if (contentWidthPx <= 0) return@LaunchedEffect
                repeat(CONTINUOUS_CHAPTER_MAX_LOAD_ATTEMPTS) { attempt ->
                    if (!loadChapterOnce(chapterIndex).isNullOrEmpty()) return@LaunchedEffect
                    delay(250L * (attempt + 1).coerceAtMost(4))
                }
            }
            // The shared cache is the only display source, including late prefetch results.
            val selectableText = preparedChapterTextCache[chapterIndex] ?: ""
            DisposableEffect(selectableText) {
                onDispose { releaseReaderImages(selectableText) }
            }
            val displayText = remember(selectableText, glossStyle.bandPx) {
                continuousTextWithGlossSpacing(selectableText, glossStyle.bandPx)
            }
            val continuousImages = remember(selectableText) {
                continuousChapterImages(selectableText)
            }
            val coverChapter = continuousImages.isNotEmpty() && continuousChapterIsCover(selectableText)
            val mixedComicChapter = comicModeEnabled && continuousImages.isEmpty() &&
                (selectableText as? Spanned)?.getSpans(0, selectableText.length, ContinuousComicImageSpan::class.java)?.isNotEmpty() == true
            val fullBleedChapter = continuousImages.isNotEmpty() &&
                (comicModeEnabled || coverChapter) || mixedComicChapter
            val itemChapterGap = if (fullBleedChapter) 0.dp else CONTINUOUS_CHAPTER_GAP_DP.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 只记录真正渲染出正文的高度：占位高度不能反过来当成测量结果，否则会自我放大。
                    .onSizeChanged { size ->
                        if (!isLoaded || size.height <= 0) return@onSizeChanged
                        if (chapterHeights[chapterIndex] != size.height) {
                            chapterHeights[chapterIndex] = size.height
                        }
                        val nextTypical = continuousTypicalChapterHeight(
                            previousPx = typicalChapterHeightPx,
                            measuredPx = size.height
                        )
                        if (continuousTypicalChapterHeightChangedEnough(
                                typicalChapterHeightPx,
                                nextTypical
                            )
                        ) {
                            typicalChapterHeightPx = nextTypical
                        }
                    }
                    // 逐章决定左右边距：纯图片接缝保持连续，文字与图文混排遵守正文设置。
                    .padding(
                        start = if (fullBleedChapter) 0.dp else marginLeft.dp,
                        end = if (fullBleedChapter) 0.dp else marginRight.dp,
                        bottom = itemChapterGap
                    )
            ) {
                if (!isLoaded) {
                    // 未解码章节按典型高度占位。空条目只有 28dp 时，一屏能塞下二十多章，
                    // 任何小幅滚动都会跨过四五章：章节标题 / 进度与正文一起乱跳；
                    // 可见区域全是空条目时列表总高度接近视口，还会表现为“完全滚不动”。
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(
                                with(LocalDensity.current) {
                                    continuousPlaceholderContentHeightPx(
                                        rememberedTotalHeightPx = chapterHeights[chapterIndex],
                                        typicalChapterHeightPx = typicalChapterHeightPx,
                                        viewportHeightPx = viewportHeightPx,
                                        chapterGapPx = chapterGapPx
                                    ).toDp()
                                }
                            )
                    )
                } else if (continuousImages.isNotEmpty()) {
                    // Reuse EPUB-resolved drawables, including SVG and failure placeholders.
                    // Never discard novel text merely because comic mode was enabled globally.
                    if (coverChapter && !comicModeEnabled && continuousImages.size == 1 && viewportHeightPx > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(
                                    min = if (chapterIndex == 0) with(LocalDensity.current) { viewportHeightPx.toDp() } else 0.dp,
                                    max = with(LocalDensity.current) { viewportHeightPx.toDp() }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            ContinuousSingleImage(
                                chapterIndex = chapterIndex,
                                imageSpan = continuousImages.single(),
                                imageAdjustments = imageAdjustments,
                                onContentDrawn = if (chapterIndex == restoreTarget) onFirstContentDrawn else null,
                                onReaderTap = { if (!lineGuideEnabled) dispatchMenuToggle() },
                                onImageLongPress = { chapter, image ->
                                    if (!lineGuideEnabled) onImageLongPress(chapter, image)
                                }
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(imageGap)) {
                            continuousImages.forEach { imageSpan ->
                                ContinuousSingleImage(
                                    chapterIndex = chapterIndex,
                                    imageSpan = imageSpan,
                                    imageAdjustments = imageAdjustments,
                                    onContentDrawn = if (chapterIndex == restoreTarget) onFirstContentDrawn else null,
                                    onReaderTap = { if (!lineGuideEnabled) dispatchMenuToggle() },
                                    onImageLongPress = { chapter, image ->
                                        if (!lineGuideEnabled) onImageLongPress(chapter, image)
                                    }
                                )
                            }
                        }
                    }
                } else {
                AndroidView(
                    factory = { context ->
                        ContinuousSelectableTextView(context).apply {
                            breakStrategy = textAlignment.readerBreakStrategy()
                            hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
                        }
                    },
                    update = { textView ->
                        chapterTextViews[chapterIndex] = java.lang.ref.WeakReference(textView)
                        textView.onReaderContentDrawn = if (chapterIndex == restoreTarget) onFirstContentDrawn else null
                        textView.readerImageBleed = mixedComicChapter
                        val textLeft = if (mixedComicChapter) (marginLeft * readerDensity).roundToInt() else 0
                        // 普通章节把右边距让给 View 的 paddingRight（排版宽度不变），
                        // 笔记消息图标才能画进右边距而不被 View 边界裁掉。
                        val textRight = if (mixedComicChapter) (marginRight * readerDensity).roundToInt() else noteMarkerReservePx
                        if (textView.paddingLeft != textLeft || textView.paddingRight != textRight) {
                            textView.setPadding(textLeft, 0, textRight, 0)
                        }
                        textView.lineGuideMode = lineGuideEnabled
                        textView.onReaderTap = dispatchMenuToggle
                        textView.savedAnnotations = notes.filter { it.chapterIndex == chapterIndex }
                        textView.ttsJumpEnabled = ttsSentenceJumpEnabled
                        textView.longPressSelectionRange = longPressSelectionRange
                        textView.annotationStyle = annotationStyle
                        textView.setGloss(glossStyle, glossIndex)
                        textView.onSentenceDoubleTap = { characterOffset ->
                            onSentenceDoubleTap(chapterIndex, characterOffset)
                        }
                        textView.onLinkTap = { href, tapX, tapY ->
                            val location = IntArray(2)
                            textView.getLocationInWindow(location)
                            onLinkClick(chapterIndex, href, location[0] + tapX, location[1] + tapY)
                        }
                        textView.onNoteMarkerTap = { noteText, tapX, tapY ->
                            val location = IntArray(2)
                            textView.getLocationInWindow(location)
                            onNoteMarkerClick(noteText, location[0] + tapX, location[1] + tapY)
                        }
                        textView.onImageLongPress = { image -> onImageLongPress(chapterIndex, image) }
                        textView.onSelectionChanging = onSelectionChanging
                        textView.onReaderSelectionRangeChanged = { start, end ->
                            selectionController.update(textView, chapterIndex, start, end)
                        }
                        textView.onReaderTextReplaced = { replacement ->
                            val start = Selection.getSelectionStart(replacement)
                            val end = Selection.getSelectionEnd(replacement)
                            if (start >= 0 && end >= 0 && start != end) {
                                selectionController.update(textView, chapterIndex, start, end)
                            }
                        }
                        textView.onReaderSelectionCleared = {
                            if (selectionController.activeView === textView) {
                                selectionController.released(textView)
                                onSelectionCleared()
                            }
                        }
                        textView.onExplicitReveal = { rect ->
                            val visible = android.graphics.Rect()
                            if (textView.getLocalVisibleRect(visible)) {
                                val delta = when {
                                    rect.top < visible.top -> rect.top - visible.top
                                    rect.bottom > visible.bottom -> rect.bottom - visible.bottom
                                    else -> 0
                                }
                                if (delta != 0) chapterLoadScope.launch { listState.scrollBy(delta.toFloat()) }
                            }
                            true
                        }
                        textView.onManualScrollStarted = { beginManualScroll() }
                        textView.onAccessibilityScroll = { forward ->
                            beginManualScroll()
                            chapterLoadScope.launch { listState.scrollBy(viewportHeightPx * if (forward) 0.8f else -0.8f) }
                            true
                        }
                        textView.onSelectionEdgeScroll = { delta ->
                            beginManualScroll()
                            chapterLoadScope.launch {
                                if (textView.readerDraggingStartHandle != null) listState.scrollBy(delta)
                            }
                        }
                        textView.onSelectionViewport = { rect ->
                            val location = IntArray(2).also(textView::getLocationInWindow)
                            rect.set(selectionViewportBounds)
                            rect.offset(-location[0], -location[1])
                            rect.intersect(0, 0, textView.width, textView.height)
                        }
                        textView.onReaderSelection = { selection ->
                            selectionController.update(textView, chapterIndex, selection.start, selection.end)
                            onSelection(chapterIndex, selection)
                        }
                        if (textView.currentTextColor != textColor) textView.setTextColor(textColor)
                        if (textView.paint.isFakeBoldText != readerTypeface.fakeBold) {
                            textView.paint.isFakeBoldText = readerTypeface.fakeBold
                            textView.invalidate()
                        }
                        if (textView.lineSpacingMultiplier != 1f || textView.lineSpacingExtra != 0f) {
                            // ContinuousLineHeight applies reader metrics to text rows while keeping
                            // image-only and explicit paragraph-gap rows at their exact heights.
                            textView.setLineSpacing(0f, 1f)
                        }
                        if (textView.typeface != readerTypeface.typeface) textView.typeface = readerTypeface.typeface
                        // Keep continuous TXT at the same reader-size scale as paginated TXT.
                        val fontSizePx = fontSize * textView.resources.displayMetrics.density
                        if (textView.textSize != fontSizePx) {
                            textView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, fontSizePx)
                        }
                        val letterSpacing = readerLetterSpacingEm(
                            letterSpacingDp * textView.resources.displayMetrics.density, fontSizePx
                        ).coerceAtMost(1f)
                        if (textView.letterSpacing != letterSpacing) textView.letterSpacing = letterSpacing
                        val breakStrategy = textAlignment.readerBreakStrategyForText(selectableText)
                        if (textView.breakStrategy != breakStrategy) {
                            textView.breakStrategy = breakStrategy
                        }
                        val hyphenation = readerHyphenationFrequency(selectableText)
                        if (textView.hyphenationFrequency != hyphenation) {
                            textView.hyphenationFrequency = hyphenation
                        }
                        val justification = textAlignment.readerJustificationForText(selectableText)
                        textView.readerJustificationMode = justification
                        textView.setReaderText(displayText)
                        val chapterNotes = notes.filter { it.chapterIndex == chapterIndex }
                        val highlight = searchHighlight?.takeIf { it.chapterIndex == chapterIndex }
                        val sentence = ttsCurrentSentence?.takeIf { it.chapterIndex == chapterIndex }
                        val appearance = sentence?.let { TtsHighlightAppearance.onPaper(backgroundColor, ttsHighlightStyle) }
                        textView.updateReaderAnnotations(listOf(chapterNotes, highlight, searchHighlightAlpha.value, sentence, appearance)) { liveText ->
                            updateContinuousAnnotations(liveText, chapterNotes, highlight, searchHighlightAlpha.value,
                                sentence, appearance)
                        }
                        updateReaderImages(textView.text, imageAdjustments, chapterLoadScope) { textView.invalidate() }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            // 向右伸入页边距 noteMarkerReservePx，与 paddingRight 抵消。
                            val extra = if (mixedComicChapter || !constraints.hasBoundedWidth) 0 else noteMarkerReservePx
                            val placeable = measurable.measure(
                                constraints.copy(
                                    minWidth = constraints.minWidth + extra,
                                    maxWidth = constraints.maxWidth + extra
                                )
                            )
                            layout(placeable.width - extra, placeable.height) {
                                placeable.place(0, 0)
                            }
                        }
                        .onGloballyPositioned {
                            chapterTextViews[chapterIndex]?.get()?.updateReaderDrawingViewport()
                        }
                )
                }
            }
        }
        if (finishPage != null && chapterCount > 0) {
            item(key = "lumi_book_finish_page") {
                // "Visible" means most of the viewport shows the finish page, not a sliver of it.
                val visible by remember(listState, chapterCount) {
                    derivedStateOf {
                        val layout = listState.layoutInfo
                        val info = layout.visibleItemsInfo.firstOrNull { it.index == chapterCount }
                        val viewport = layout.viewportEndOffset - layout.viewportStartOffset
                        if (info == null || viewport <= 0) false else {
                            val shown = minOf(info.offset + info.size, layout.viewportEndOffset) -
                                maxOf(info.offset, layout.viewportStartOffset)
                            shown >= viewport * 0.6f
                        }
                    }
                }
                Box(Modifier.fillParentMaxWidth().fillParentMaxHeight()) {
                    finishPage(visible)
                }
            }
        }
        }
        if (lineGuideEnabled) {
            Canvas(Modifier.fillMaxSize()) {
                val focused = focusedGuideLine() ?: return@Canvas
                val band = focused.second.bounds
                val sideInset = 8.dp.toPx()
                val left = (selectionViewportBounds.left + sideInset - guideViewportOrigin.x)
                    .coerceIn(0f, size.width)
                val right = (selectionViewportBounds.right - sideInset - guideViewportOrigin.x)
                    .coerceIn(left, size.width)
                val top = (band.top - guideViewportOrigin.y).coerceIn(0f, size.height)
                val bottom = (band.bottom - guideViewportOrigin.y).coerceIn(top, size.height)
                drawIntoCanvas { canvas ->
                    drawReaderGuideOverlay(canvas.nativeCanvas, size.width, size.height,
                        android.graphics.RectF(left, top, right, bottom),
                        readerGuideShadeColor(backgroundColor, lineGuideDimLevel), density)
                }
            }
        }
    }
}

/** 单图章节不用 TextView 的一行高度测量，按图片真实宽高比参与连续列表布局。 */
@Composable
private fun ContinuousSingleImage(
    chapterIndex: Int,
    imageSpan: ImageSpan,
    imageAdjustments: ReaderImageAdjustments,
    onContentDrawn: (() -> Unit)? = null,
    onReaderTap: () -> Unit,
    onImageLongPress: (chapterIndex: Int, image: ReaderImageHit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val drawable = remember(imageSpan.drawable) {
        imageSpan.drawable as? AdjustedReaderDrawable ?: AdjustedReaderDrawable(imageSpan.drawable)
    }
    val imageWidth = drawable.bounds.width().takeIf { it > 0 }
        ?: drawable.intrinsicWidth.coerceAtLeast(1)
    val imageHeight = drawable.bounds.height().takeIf { it > 0 }
        ?: drawable.intrinsicHeight.coerceAtLeast(1)
    val ratio = imageWidth.toFloat() / imageHeight.toFloat()

    AndroidView(
        factory = { context ->
            object : ImageView(context) {
                var contentDrawn: (() -> Unit)? = null
                override fun onDraw(canvas: android.graphics.Canvas) {
                    super.onDraw(canvas)
                    if (drawable != null) {
                        contentDrawn?.let { callback ->
                            contentDrawn = null
                            post(callback)
                        }
                    }
                }
            }.apply {
                adjustViewBounds = false
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
        },
        update = { imageView ->
            imageView.contentDrawn = onContentDrawn
            if (imageView.drawable !== drawable) imageView.setImageDrawable(drawable)
            drawable.update(imageAdjustments, scope) { imageView.invalidate() }
            imageView.setOnClickListener { onReaderTap() }
            imageView.setOnLongClickListener {
                val location = IntArray(2)
                imageView.getLocationInWindow(location)
                onImageLongPress(
                    chapterIndex,
                    ReaderImageHit(
                        source = imageSpan.source.orEmpty(),
                        leftPx = location[0].toFloat(),
                        topPx = location[1].toFloat(),
                        rightPx = location[0] + imageView.width.toFloat(),
                        bottomPx = location[1] + imageView.height.toFloat(),
                        naturalWidth = drawable.intrinsicWidth.coerceAtLeast(imageWidth),
                        naturalHeight = drawable.intrinsicHeight.coerceAtLeast(imageHeight),
                        link = null,
                        hasAction = false
                    )
                )
                true
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
    )
}

internal fun prepareContinuousIllustrations(
    text: CharSequence?, key: ContinuousLayoutKey, marginLeft: Float, marginRight: Float
): CharSequence {
    val content = SpannableStringBuilder(
        BionicReadingFormatter.format(prepareReaderEnglishHyphenation(text ?: ""), key.bionic)
    )
    protectContinuousImageHeights(content, key.lineHeight, key.comic, 2.5f * key.density)
    val wrapped = wrapReaderImages(content) ?: content
    if (key.comic) {
        sizeContinuousComicImages(wrapped, key.imageWidth, (marginLeft * key.density).roundToInt(),
            (marginRight * key.density).roundToInt())
        return wrapped
    }
    if (wrapped !is Spanned || key.viewportHeight <= 0 || key.textWidth <= 0 ||
        wrapped.nextSpanTransition(-1, wrapped.length, ReaderArt::class.java) == wrapped.length ||
        continuousChapterIsCover(wrapped)) return wrapped
    val available = (key.viewportHeight - (key.topMargin + key.bottomMargin) * key.density)
        .roundToInt().coerceAtLeast(1)
    val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        density = key.density
        textSize = key.fontSize * density
        typeface = key.typeface.typeface
        isFakeBoldText = key.typeface.fakeBold
        letterSpacing = readerLetterSpacingEm(key.letterSpacing * density, textSize).coerceAtMost(1f)
    }
    // The scroll parser has no fixed page height. Resize only view-owned wrappers.
    wrapped.getSpans(0, wrapped.length, ReaderArt::class.java).forEach { art ->
        if (art.spec.inline) return@forEach
        val drawable = wrapped.getSpans(wrapped.getSpanStart(art), wrapped.getSpanEnd(art),
            ImageSpan::class.java).firstOrNull()?.drawable as? AdjustedReaderDrawable ?: return@forEach
        val box = art.spec.bounds(drawable.intrinsicWidth, drawable.intrinsicHeight, key.textWidth,
            available, key.density, paint.textSize, single = false) ?: return@forEach
        drawable.setBounds(0, 0, box.width, box.height)
    }
    return layoutReaderIllustrations(wrapped, key.textWidth, available, paint, 0f, 1f, continuous = true)
}

internal fun updateContinuousAnnotations(
    content: Spannable,
    notes: List<com.huangder.lumibooks.domain.model.Note>,
    searchHighlight: ContinuousSearchHighlight?,
    searchHighlightAlpha: Float,
    ttsCurrentSentence: TtsSentencePosition? = null,
    ttsHighlight: TtsHighlightAppearance? = null
) {
    content.getSpans(0, content.length, ReaderHighlightSpan::class.java).forEach(content::removeSpan)
    content.getSpans(0, content.length, WaveUnderlineSpan::class.java)
        .filter { it.fromSavedAnnotation }.forEach(content::removeSpan)
    content.getSpans(0, content.length, ReaderSearchHighlightSpan::class.java).forEach(content::removeSpan)
    content.getSpans(0, content.length, TtsSentenceHighlightSpan::class.java).forEach(content::removeSpan)
    content.getSpans(0, content.length, ReaderNoteMarkerSpan::class.java).forEach(content::removeSpan)
    notes.forEach { note ->
        val start = note.startPosition.coerceIn(0, content.length)
        val end = note.endPosition.coerceIn(0, content.length)
        if (start < end && note.hasReaderNoteMarker()) {
            val markerEnd = readerNoteMarkerEnd(content, start, end)
            content.setSpan(ReaderNoteMarkerSpan(note.syncId.ifBlank { if (note.id == 0L) note.note else note.id.toString() }, note.endPosition), markerEnd - 1, markerEnd,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (start < end) {
            if (note.type == "underline") {
                // Rule spans belong to the chapter content; refresh only the saved manual layer.
                if (note.isGeneratedByHighlightRule) return@forEach
                val color = runCatching { android.graphics.Color.parseColor(note.color) }
                    .getOrDefault(0xFF333333.toInt())
                val mode = noteUnderlineMode(note)
                content.setSpan(WaveUnderlineSpan(color, mode, fromSavedAnnotation = true), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                val color = runCatching { android.graphics.Color.parseColor(note.color) }
                    .getOrDefault(0x40FFEB3B)
                content.setSpan(
                    ReaderHighlightSpan(color, frame = note.type == "frame"),
                    start,
                    end,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
    }
    // TTS 当前句淡高亮：低对比度标记，浅色主题比背景稍深，深色主题比背景稍浅
    ttsCurrentSentence?.let { sentence ->
        val start = sentence.startOffset.coerceIn(0, content.length)
        val end = sentence.endOffset.coerceIn(0, content.length)
        if (start < end) {
            content.setSpan(
                TtsSentenceHighlightSpan(ttsHighlight ?: TtsHighlightAppearance.onPaper(0xFFFBFBFC.toInt())),
                start,
                end,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }
    searchHighlight?.let { highlight ->
        val start = highlight.start.coerceIn(0, content.length)
        val end = highlight.end.coerceIn(0, content.length)
        if (start < end) {
            val alpha = (searchHighlightAlpha * 0.7f * 255f).toInt().coerceIn(0, 255)
            content.setSpan(
                ReaderSearchHighlightSpan(alpha),
                start,
                end,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }
}

@Composable
private fun TocSheet(
    visible: Boolean,
    requestClose: Boolean = false,
    tocEntries: List<com.huangder.lumibooks.util.parser.TocEntry>,
    currentChapter: Int,
    currentAnchor: String? = null,
    bookmarks: List<com.huangder.lumibooks.domain.model.Bookmark> = emptyList(),
    chapterTitles: List<String> = emptyList(),
    glassBackdrop: Backdrop? = null,
    onChapterSelected: (com.huangder.lumibooks.util.parser.TocEntry) -> Unit,
    onBookmarkClick: (com.huangder.lumibooks.domain.model.Bookmark) -> Unit = {},
    onShareBookmark: (com.huangder.lumibooks.domain.model.Bookmark) -> Unit = {},
    onDeleteBookmark: (com.huangder.lumibooks.domain.model.Bookmark) -> Unit = {},
    availableTags: List<String> = emptyList(),
    onEditBookmarkRemark: (com.huangder.lumibooks.domain.model.Bookmark, String, List<String>) -> Unit = { _, _, _ -> },
    onCreateTag: (suspend (String) -> Unit)? = null,
    onEditBookmarkTags: (com.huangder.lumibooks.domain.model.Bookmark) -> Unit,
    onDismiss: () -> Unit
) {
    // Keep fold choices while this book's reader remains open, including across sheet reopens.
    var collapsedGroups by remember(tocEntries) { mutableStateOf<Set<Int>>(emptySet()) }

    if (!visible) return

    val sheetOffset = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    val foldGroups = remember(tocEntries) { findTocFoldGroups(tocEntries) }
    val visibleEntries = remember(tocEntries, foldGroups, collapsedGroups) {
        visibleTocEntries(tocEntries, foldGroups, collapsedGroups)
    }
    val currentSourceIndex = remember(tocEntries, currentChapter, currentAnchor) {
        if (currentAnchor != null) tocEntries.indexOfFirst { it.chapterIndex == currentChapter && it.anchor == currentAnchor }
        else tocEntries.indexOfFirst { it.chapterIndex == currentChapter }
    }

    val currentEntryIndex = remember(
        tocEntries,
        visibleEntries,
        foldGroups,
        collapsedGroups,
        currentChapter,
        currentAnchor
    ) {
        currentTocVisibleIndex(
            entries = tocEntries,
            visibleEntries = visibleEntries,
            foldGroups = foldGroups,
            collapsedGroups = collapsedGroups,
            currentChapter = currentChapter,
            currentAnchor = currentAnchor
        )
    }
    val tocListState = rememberLazyListState(
        initialFirstVisibleItemIndex = currentEntryIndex.coerceAtLeast(0)
    )
    val currentDirectVisibleIndex = remember(visibleEntries, currentSourceIndex) {
        visibleEntries.indexOfFirst { it.sourceIndex == currentSourceIndex }
    }
    val bookmarkListState = rememberLazyListState()
    var activeSection by remember { mutableStateOf("toc") }
    var editingRemark by remember { mutableStateOf<com.huangder.lumibooks.domain.model.Bookmark?>(null) }
    var remarkText by remember { mutableStateOf("") }
    var remarkTags by remember { mutableStateOf<List<String>>(emptyList()) }
    val sortedBookmarks = remember(bookmarks) {
        bookmarks.sortedWith(
            compareBy<com.huangder.lumibooks.domain.model.Bookmark> { it.chapterIndex }
                .thenBy { it.position }
        )
    }
    val motionEnabled = LocalMotionEnabled.current
    val showReturnToCurrent by remember(
        tocListState,
        currentSourceIndex,
        currentDirectVisibleIndex,
        activeSection
    ) {
        derivedStateOf {
            if (activeSection != "toc" || currentSourceIndex < 0) return@derivedStateOf false
            val layout = tocListState.layoutInfo
            !isTocItemVisible(
                itemIndex = currentDirectVisibleIndex,
                viewportStartOffset = layout.viewportStartOffset,
                viewportEndOffset = layout.viewportEndOffset,
                visibleItems = layout.visibleItemsInfo.map {
                    TocViewportItem(it.index, it.offset, it.size)
                }
            )
        }
    }

    // Center the reading position only when this sheet instance opens. Folding changes the
    // visible index, but the tapped group header must remain the visual anchor.
    LaunchedEffect(tocListState) {
        if (currentEntryIndex < 0) return@LaunchedEffect
        snapshotFlow { tocListState.layoutInfo.viewportSize.height }
            .first { it > 0 }

        val currentItem = tocListState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == currentEntryIndex }
            ?: return@LaunchedEffect
        val layoutInfo = tocListState.layoutInfo
        val centeredItemOffset = layoutInfo.viewportStartOffset +
            (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset - currentItem.size) / 2
        tocListState.scrollBy((currentItem.offset - centeredItemOffset).toFloat())
    }

    LaunchedEffect(visible) {
        if (visible) {
            sheetOffset.snapTo(1f)
            sheetOffset.animateBottomSheetIn()
        }
    }

    var isClosing by remember { mutableStateOf(false) }
    var pendingJumpEntry by remember { mutableStateOf<com.huangder.lumibooks.util.parser.TocEntry?>(null) }
    var pendingJumpBookmark by remember {
        mutableStateOf<com.huangder.lumibooks.domain.model.Bookmark?>(null)
    }
    val predictiveBackProgress = ConfigurableBottomSheetBackHandler { isClosing = true }

    // 监听 requestClose 状态，触发动画关闭
    LaunchedEffect(requestClose) {
        if (requestClose && !isClosing) {
            isClosing = true
        }
    }

    LaunchedEffect(isClosing) {
        if (isClosing) {
            sheetOffset.animateBottomSheetOut()
            pendingJumpEntry?.let(onChapterSelected)
            pendingJumpEntry = null
            pendingJumpBookmark?.let(onBookmarkClick)
            pendingJumpBookmark = null
            onDismiss()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 遮罩
        Box(
            Modifier.fillMaxSize()
                .background(
                    AppColors.Scrim.copy(
                        alpha = 0.20f * (1f - sheetOffset.value.coerceIn(0f, 1f))
                    )
                )
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { isClosing = true }
        )

        // 底部弹出（70% 屏幕高度）；平板为居中卡片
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
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassIconButton(
                    imageVector = AppIcons.X,
                    contentDescription = stringResource(R.string.reader_close),
                    onClick = { isClosing = true },
                    size = 44.dp,
                    iconSize = 20.dp,
                    contentColor = AppColors.TextPrimary,
                    normalContainerColor = LightBgGray
                )
                Spacer(Modifier.width(AppSpace.sm))
                Text(
                    text = stringResource(R.string.reader_toc),
                    fontSize = AppType.Section,
                    fontWeight = FontWeight.Bold,
                    fontFamily = resolveAppFontFamily(KaiTi),
                    color = if (activeSection == "toc") AppColors.TextPrimary else LightTextSecondary,
                    modifier = Modifier
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                            activeSection = "toc"
                        }
                        .padding(vertical = 4.dp)
                )
                Text(
                    text = "  ",
                    fontSize = AppType.Section,
                    fontFamily = resolveAppFontFamily(KaiTi),
                    color = LightTextSecondary
                )
                Text(
                    text = stringResource(R.string.tab_bookmark),
                    fontSize = AppType.Section,
                    fontWeight = FontWeight.Bold,
                    fontFamily = resolveAppFontFamily(KaiTi),
                    color = if (activeSection == "bookmark") AppColors.TextPrimary else LightTextSecondary,
                    modifier = Modifier
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                            activeSection = "bookmark"
                        }
                        .padding(vertical = 4.dp)
                )
                Spacer(Modifier.weight(1f))
                LiquidGlassIconButton(
                    imageVector = AppIcons.AlignTop,
                    contentDescription = stringResource(R.string.reader_toc_scroll_to_top),
                    onClick = {
                        val target = if (activeSection == "toc") visibleEntries else sortedBookmarks
                        if (target.isNotEmpty()) {
                            val state = if (activeSection == "toc") tocListState else bookmarkListState
                            scope.launch { state.scrollToItem(0) }
                        }
                    },
                    size = 44.dp,
                    iconSize = 20.dp,
                    contentColor = AppColors.TextPrimary,
                    normalContainerColor = LightBgGray,
                    enabled = if (activeSection == "toc") visibleEntries.isNotEmpty() else sortedBookmarks.isNotEmpty()
                )
                Spacer(Modifier.width(8.dp))
                LiquidGlassIconButton(
                    imageVector = AppIcons.AlignBottom,
                    contentDescription = stringResource(R.string.reader_toc_scroll_to_bottom),
                    onClick = {
                        if (activeSection == "toc") {
                            if (visibleEntries.isNotEmpty()) {
                                scope.launch { tocListState.scrollToItem(visibleEntries.lastIndex) }
                            }
                        } else {
                            if (sortedBookmarks.isNotEmpty()) {
                                scope.launch { bookmarkListState.scrollToItem(sortedBookmarks.lastIndex) }
                            }
                        }
                    },
                    size = 44.dp,
                    iconSize = 20.dp,
                    contentColor = AppColors.TextPrimary,
                    normalContainerColor = LightBgGray,
                    enabled = if (activeSection == "toc") visibleEntries.isNotEmpty() else sortedBookmarks.isNotEmpty()
                )
            }

            Spacer(Modifier.height(16.dp))

            if (activeSection == "toc") {
                Box(Modifier.weight(1f)) {
                    // 目录列表（支持层级：可折叠分组标题 + 缩进章节）
                    LazyColumn(
                        state = tocListState,
                        modifier = Modifier
                            .fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        items(
                            count = visibleEntries.size,
                            key = { index -> visibleEntries[index].sourceIndex }
                        ) { index ->
                            val (originalIndex, entry) = visibleEntries[index]

                            if (entry.isGroup || originalIndex in foldGroups) {
                                // 有子级条目的父项：箭头折叠/展开后代条目；
                                // 父项本身指向真实章节时，点标题仍可跳转
                                val isFoldable = originalIndex in foldGroups
                                val collapsed = originalIndex in collapsedGroups
                                val isCurrent =
                                    (entry.chapterIndex >= 0 && originalIndex == currentSourceIndex) ||
                                        (collapsed && currentSourceIndex > originalIndex &&
                                            currentSourceIndex < (foldGroups[originalIndex] ?: originalIndex + 1))
                                val arrowRotation by animateFloatAsState(
                                    targetValue = if (collapsed) -90f else 0f,
                                    animationSpec = tween(160),
                                    label = "tocGroupArrow"
                                )
                                val toggleCollapse = {
                                    collapsedGroups = if (collapsed) collapsedGroups - originalIndex
                                    else collapsedGroups + originalIndex
                                }
                                val groupIndent = ((entry.level - 1).coerceAtLeast(0) * 20).dp
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = tween(180),
                                            placementSpec = tween(220, easing = FastOutSlowInEasing),
                                            fadeOutSpec = tween(140)
                                        )
                                        .clip(AppRoundedCornerShape(8.dp))
                                        .then(
                                            if (entry.chapterIndex >= 0 || isFoldable) {
                                                Modifier.clickable(
                                                    indication = null,
                                                    interactionSource = remember { MutableInteractionSource() }
                                                ) {
                                                    if (entry.chapterIndex >= 0) {
                                                        pendingJumpEntry = entry
                                                        isClosing = true
                                                    } else {
                                                        toggleCollapse()
                                                    }
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(
                                            start = 4.dp + groupIndent,
                                            top = if (index > 0) 16.dp else 4.dp,
                                            bottom = 4.dp,
                                            end = 4.dp
                                        )
                                ) {
                                    if (isFoldable) {
                                        IconButton(
                                            onClick = toggleCollapse,
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            ControlIcon(
                                                imageVector = AppIcons.CaretDown,
                                                contentDescription = if (collapsed) stringResource(R.string.reader_toc_group_expand)
                                                else stringResource(R.string.reader_toc_group_collapse),
                                                tint = LightTextSecondary,
                                                modifier = Modifier.graphicsLayer { rotationZ = arrowRotation }
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.size(40.dp))
                                    }
                                    Text(
                                        text = entry.title,
                                        fontSize = AppType.Subhead,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCurrent) AccentColor else LightTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                // 实际章节：可点击，根据 level 缩进
                                val isCurrent = originalIndex == currentSourceIndex
                                val indent = ((entry.level - 1) * 20).dp

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = tween(180),
                                            placementSpec = tween(220, easing = FastOutSlowInEasing),
                                            fadeOutSpec = tween(140)
                                        )
                                        .padding(start = indent, top = 2.dp, bottom = 2.dp, end = 4.dp)
                                        .clip(AppRoundedCornerShape(12.dp))
                                        .background(if (isCurrent) AccentColor.copy(alpha = 0.1f) else LightBgGray)
                                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                                            if (entry.chapterIndex >= 0) {
                                                pendingJumpEntry = entry
                                                isClosing = true
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Text(
                                        text = entry.title.ifBlank { stringResource(R.string.reader_chapter_fallback, entry.chapterIndex + 1) },
                                        fontSize = AppType.Subhead,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCurrent) AccentColor else AppColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    DraggableScrollbar(
                        listState = tocListState,
                        itemCount = visibleEntries.size,
                        hintText = { fraction ->
                            if (visibleEntries.isEmpty()) return@DraggableScrollbar null
                            val idx = (fraction * (visibleEntries.size - 1))
                                .toInt()
                                .coerceIn(0, visibleEntries.lastIndex)
                            val entry = visibleEntries[idx].entry
                            val title = entry.title.ifBlank {
                                stringResource(R.string.reader_chapter_fallback, entry.chapterIndex + 1)
                            }
                            "$title · ${(fraction * 100).toInt()}%"
                        },
                        modifier = Modifier
                            .fillMaxSize()
                    )

                    TocReturnToCurrentButton(
                        visible = showReturnToCurrent,
                        motionEnabled = motionEnabled,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 24.dp),
                        onClick = {
                            if (currentSourceIndex >= 0) {
                                scope.launch {
                                    val nextCollapsed = collapsedGroups - collapsedTocAncestors(
                                        currentSourceIndex, foldGroups, collapsedGroups
                                    )
                                    collapsedGroups = nextCollapsed
                                    val targetIndex = visibleTocEntries(
                                        tocEntries, foldGroups, nextCollapsed
                                    ).indexOfFirst { it.sourceIndex == currentSourceIndex }
                                    if (targetIndex >= 0) {
                                        withFrameNanos { }
                                        tocListState.scrollToItem(targetIndex)
                                        withFrameNanos { }
                                        val layout = tocListState.layoutInfo
                                        val targetItem = layout.visibleItemsInfo
                                            .firstOrNull { it.index == targetIndex }
                                        if (targetItem != null) {
                                            val centeredOffset = layout.viewportStartOffset +
                                                (layout.viewportEndOffset - layout.viewportStartOffset - targetItem.size) / 2
                                            tocListState.scrollBy(
                                                (targetItem.offset - centeredOffset).toFloat()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
            } else {
                Box(Modifier.weight(1f)) {
                    if (sortedBookmarks.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.no_bookmarks_yet),
                                fontSize = AppType.BodySmall,
                                color = LightTextSecondary
                            )
                        }
                    } else {
                        LazyColumn(
                            state = bookmarkListState,
                            modifier = Modifier
                                .fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(sortedBookmarks.size, key = { sortedBookmarks[it].id }) { idx ->
                                val bm = sortedBookmarks[idx]
                                TocBookmarkItem(
                                    bookmark = bm,
                                    onEditTags = { onEditBookmarkTags(bm) },
                                    chapterTitle = chapterTitles.getOrNull(bm.chapterIndex).orEmpty(),
                                    onClick = {
                                        pendingJumpBookmark = bm
                                        isClosing = true
                                    },
                                    onEditRemark = {
                                        editingRemark = bm
                                        remarkText = bm.remark
                                        remarkTags = bm.tags
                                    },
                                    onShare = { onShareBookmark(bm) },
                                    onDelete = { onDeleteBookmark(bm) }
                                )
                                if (idx < sortedBookmarks.size - 1) {
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                        }

                        DraggableScrollbar(
                            listState = bookmarkListState,
                            itemCount = sortedBookmarks.size,
                            hintText = { fraction ->
                                if (sortedBookmarks.isEmpty()) return@DraggableScrollbar null
                                val idx = (fraction * (sortedBookmarks.size - 1))
                                    .toInt()
                                    .coerceIn(0, sortedBookmarks.lastIndex)
                                val bm = sortedBookmarks[idx]
                                val chapterLabel = chapterTitles
                                    .getOrNull(bm.chapterIndex)
                                    ?.takeIf { it.isNotBlank() }
                                    ?: stringResource(R.string.chapter_number, bm.chapterIndex + 1)
                                "${bm.title} · $chapterLabel · ${(fraction * 100).toInt()}%"
                            },
                            modifier = Modifier
                                .fillMaxSize()
                        )
                    }
                }
            }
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
        onConfirm = { editingRemark?.let { onEditBookmarkRemark(it, remarkText, remarkTags) } },
        onCreateTag = onCreateTag,
        onDismiss = { editingRemark = null; remarkText = "" },
        title = stringResource(R.string.bookmark_remark_title),
        placeholder = stringResource(R.string.bookmark_remark_placeholder)
    )
}

@Composable
internal fun TocReturnToCurrentButton(
    visible: Boolean,
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (motionEnabled) {
            fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.72f)
        } else {
            EnterTransition.None
        },
        exit = if (motionEnabled) {
            fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.72f)
        } else {
            ExitTransition.None
        }
    ) {
        LiquidGlassIconButton(
            imageVector = AppIcons.ArrowClockwise,
            contentDescription = stringResource(R.string.reader_toc_return_to_current),
            onClick = onClick,
            size = 48.dp,
            iconSize = 22.dp,
            contentColor = AppColors.OnAccent,
            normalContainerColor = AppColors.Accent,
            liquidContainerColor = AppColors.Accent,
            liquidScrimColor = AppColors.Accent.copy(alpha = 0.82f)
        )
    }

}

/**
 * TXT chapter rules inside the reader's TOC rule sheet. Picking a rule applies it; a new custom
 * rule is written on its own step (like the purification editor) with Back and Save in the header.
 */
@Composable
internal fun TxtTocRulesPane(
    currentRuleId: String,
    customRules: List<TxtTocRule>,
    thirdPartyRules: List<TxtTocRule>,
    diagnostics: List<TxtTocRuleDiagnostics>,
    isChanging: Boolean,
    onApply: (String?) -> Unit,
    onSaveCustom: (TxtTocRule) -> Unit,
    modifier: Modifier = Modifier,
    onEditingChange: (Boolean) -> Unit = {}
) {
    val discovery = com.huangder.lumibooks.ui.discovery()
    LaunchedEffect(Unit) { discovery.read("toc") }
    val defaultRuleName = stringResource(R.string.txt_toc_rule_default_name)
    val defaultChapterRegex = stringResource(R.string.txt_toc_rule_default_chapter_regex)
    var chapterRegex by remember { mutableStateOf(defaultChapterRegex) }
    var volumeRegex by remember { mutableStateOf("") }
    var titleTemplate by remember { mutableStateOf("") }
    var volumeTemplate by remember { mutableStateOf("") }
    var ruleName by remember { mutableStateOf(defaultRuleName) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    val invalidRuleMessage = stringResource(R.string.txt_toc_rule_invalid)
    LaunchedEffect(editing) { onEditingChange(editing) }
    val closeEditor = {
        editing = false
        error = null
    }
    BackHandler(enabled = editing, onBack = closeEditor)
    val saveCustom = {
        val rule = TxtTocRule(
            id = "custom-${ruleName.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')}-${System.currentTimeMillis()}",
            name = ruleName.trim(),
            chapterRegex = chapterRegex,
            volumeRegex = volumeRegex.trim().takeIf { it.isNotEmpty() },
            chapterTitleTemplate = titleTemplate.takeIf { it.isNotEmpty() },
            volumeTitleTemplate = volumeTemplate.takeIf { it.isNotEmpty() },
            example = "",
            order = 100
        )
        TxtTocRuleCompiler.compile(rule)
            .onSuccess { onSaveCustom(rule) }
            .onFailure { error = it.message ?: invalidRuleMessage }
        Unit
    }

    Column(modifier.fillMaxWidth()) {
        if (editing) {
            AppSheetHeader(
                title = stringResource(R.string.rules_toc_new_custom),
                onClose = closeEditor,
                onBack = closeEditor,
                onConfirm = saveCustom,
                confirmEnabled = !isChanging && ruleName.isNotBlank() && chapterRegex.isNotBlank()
            )
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.txt_toc_rule_custom_help), color = AppColors.TextSecondary,
                    fontSize = AppType.Footnote, modifier = Modifier.padding(horizontal = 4.dp))
                TxtTocRuleExample()
                TocRuleInput(stringResource(R.string.txt_toc_rule_name), ruleName) { ruleName = it }
                TocRuleInput(stringResource(R.string.txt_toc_rule_chapter_regex), chapterRegex, code = true) { chapterRegex = it }
                TocRuleInput(stringResource(R.string.txt_toc_rule_volume_regex), volumeRegex, code = true) { volumeRegex = it }
                TocRuleInput(stringResource(R.string.txt_toc_rule_chapter_template), titleTemplate) { titleTemplate = it }
                TocRuleInput(stringResource(R.string.txt_toc_rule_volume_template), volumeTemplate) { volumeTemplate = it }
                error?.let {
                    Text(it, color = AppColors.Destructive, fontSize = AppType.Footnote,
                        modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
            return@Column
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TxtTocSectionHeader(
                stringResource(R.string.txt_toc_rule_auto_section),
                stringResource(R.string.txt_toc_rule_auto_message)
            )
            TxtTocRuleOption(
                title = stringResource(R.string.txt_toc_rule_auto_title),
                description = diagnostics.singleOrNull { it.accepted }?.ruleName
                    ?: stringResource(R.string.txt_toc_rule_auto_description),
                selected = currentRuleId == "auto",
                enabled = !isChanging,
                onClick = { onApply(null) }
            )
            TxtTocRuleBuiltIns.all.forEach { rule ->
                TxtTocRuleOption(
                    title = txtTocRuleTitle(rule),
                    description = txtTocRuleDescription(rule.id),
                    selected = currentRuleId == rule.id,
                    enabled = !isChanging,
                    onClick = { onApply(rule.id) }
                )
            }
            customRules.forEach { rule ->
                TxtTocRuleOption(
                    title = stringResource(R.string.txt_toc_rule_custom_prefix, rule.name),
                    description = stringResource(R.string.txt_toc_rule_custom_description),
                    selected = currentRuleId == rule.id,
                    enabled = !isChanging,
                    onClick = { onApply(rule.id) }
                )
            }
            diagnostics.firstOrNull { it.ruleId == currentRuleId }?.let { diagnostic ->
                Text(
                    stringResource(
                        R.string.txt_toc_rule_current_matches,
                        diagnostic.chapterMatches + diagnostic.volumeMatches
                    ) + (diagnostic.reason?.let { " · ${stringResource(R.string.txt_toc_rule_match_note)}" } ?: ""),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Footnote,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            if (thirdPartyRules.isNotEmpty()) {
                TxtTocSectionHeader(
                    stringResource(R.string.txt_toc_compat_section_title),
                    stringResource(R.string.txt_toc_compat_description),
                    modifier = Modifier.padding(top = 8.dp)
                )
                thirdPartyRules.forEach { rule ->
                    TxtTocRuleOption(
                        title = stringResource(R.string.txt_toc_rule_compat_prefix, rule.name),
                        description = txtTocThirdPartyDescription(rule),
                        selected = currentRuleId == rule.id,
                        enabled = !isChanging,
                        onClick = { onApply(rule.id) }
                    )
                }
            }
        }
        // Pinned like the purification and highlight add buttons.
        LiquidGlassButton(
            onClick = { editing = true },
            enabled = !isChanging,
            tintedColor = AppColors.Accent,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        ) {
            Icon(AppIcons.Plus, null, Modifier.size(18.dp), tint = AppColors.OnAccent)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.rules_toc_new_custom), color = AppColors.OnAccent,
                fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Section title and hint, inset like the hints in the other rule sheets. */
@Composable
private fun TxtTocSectionHeader(title: String, hint: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = AppColors.TextPrimary, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold)
        Text(hint, color = AppColors.TextSecondary, fontSize = AppType.Footnote)
    }
}

@Composable
private fun txtTocRuleTitle(rule: TxtTocRule): String = when (rule.id) {
    "builtin-multilingual" -> stringResource(R.string.txt_toc_rule_multilingual_title)
    "builtin-decorated" -> stringResource(R.string.txt_toc_rule_decorated_title)
    "builtin-numbered" -> stringResource(R.string.txt_toc_rule_numbered_title)
    "builtin-symbol-prefixed" -> stringResource(R.string.txt_toc_rule_symbol_title)
    else -> rule.name
}

@Composable
private fun txtTocRuleDescription(ruleId: String): String = when (ruleId) {
    "builtin-multilingual" -> stringResource(R.string.txt_toc_rule_multilingual_description)
    "builtin-decorated" -> stringResource(R.string.txt_toc_rule_decorated_description)
    "builtin-numbered" -> stringResource(R.string.txt_toc_rule_numbered_description)
    "builtin-symbol-prefixed" -> stringResource(R.string.txt_toc_rule_symbol_description)
    else -> stringResource(R.string.txt_toc_rule_custom_description)
}

@Composable
private fun txtTocThirdPartyDescription(rule: TxtTocRule): String {
    val scriptBadge = if (rule.hasIgnoredScript) {
        " · " + stringResource(R.string.txt_toc_compat_badge_script)
    } else {
        ""
    }
    return rule.chapterRegex + scriptBadge
}

@Composable
private fun TxtTocRuleOption(
    title: String,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val accent = AppColors.Accent
    val shape = AppRoundedCornerShape(AppRadius.lg)
    val selectedTextColor = Color.White.copy(alpha = if (enabled) 1f else 0.48f)
    val titleColor = if (selected) {
        selectedTextColor
    } else {
        AppColors.TextPrimary.copy(alpha = if (enabled) 1f else 0.48f)
    }
    val descriptionColor = if (selected) {
        Color.White.copy(alpha = if (enabled) 0.86f else 0.42f)
    } else {
        AppColors.TextSecondary.copy(alpha = if (enabled) 1f else 0.48f)
    }
    LiquidGlassSurface(
        shape = shape,
        fallbackColor = if (selected) accent else AppColors.BgGray,
        contentScrimColor = if (selected) accent.copy(alpha = 0.86f) else AppColors.BgGray.copy(alpha = 0.72f),
        tintColor = accent.takeIf { selected },
        transparencyOverride = if (selected) 0.18f else 0.36f,
        enabled = enabled,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = description,
                    color = descriptionColor,
                    fontSize = AppType.Caption,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            // A fixed slot keeps text widths equal whether or not the row is selected.
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                if (selected) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = stringResource(R.string.txt_toc_rule_selected),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TxtTocRuleExample() {
    @Composable
    fun Line(text: String, top: androidx.compose.ui.unit.Dp = 0.dp, title: Boolean = false) = Text(
        text = text,
        color = if (title) AppColors.TextPrimary else AppColors.TextSecondary,
        fontSize = AppType.Caption,
        fontWeight = if (title) FontWeight.SemiBold else null,
        lineHeight = 18.sp,
        modifier = Modifier.padding(top = top)
    )
    Surface(Modifier.fillMaxWidth(), shape = AppRoundedCornerShape(AppRadius.lg), color = AppColors.BgGray) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Line(stringResource(R.string.txt_toc_rule_example_title), title = true)
            Line(stringResource(R.string.txt_toc_rule_example_lines), top = 4.dp)
            Line(stringResource(R.string.txt_toc_rule_example_regex), top = 6.dp)
            Line(stringResource(R.string.txt_toc_rule_example_template))
            Line(stringResource(R.string.txt_toc_rule_example_blank))
            Line(stringResource(R.string.txt_toc_rule_symbol_example_title), top = 10.dp, title = true)
            Line(stringResource(R.string.txt_toc_rule_symbol_example_lines), top = 4.dp)
            Line(stringResource(R.string.txt_toc_rule_symbol_example_regex), top = 6.dp)
        }
    }
}

/** Same field as the purification editor, so the two rule forms look alike. */
@Composable
private fun TocRuleInput(label: String, value: String, code: Boolean = false, onValueChange: (String) -> Unit) {
    LumiTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        textStyle = if (code) TextStyle(fontSize = AppType.BodySmall, fontFamily = FontFamily.Monospace) else null
    )
}

@Composable
private fun TocBookmarkItem(
    bookmark: com.huangder.lumibooks.domain.model.Bookmark,
    chapterTitle: String,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onEditRemark: () -> Unit,
    onEditTags: () -> Unit,
    onDelete: () -> Unit
) {
    val chapterNumber = stringResource(R.string.chapter_number, bookmark.chapterIndex + 1)
    SwipeRevealItem(
        onShare = onShare,
        onEdit = onEditRemark,
        onEditTags = onEditTags,
        onDelete = onDelete,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AppRoundedCornerShape(12.dp))
                .background(LightBgGray)
                .border(1.dp, AppColors.TextSecondary.copy(alpha = 0.24f), AppRoundedCornerShape(12.dp))
                .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                AppIcons.Bookmark.filled,
                contentDescription = stringResource(R.string.reader_bookmark),
                tint = Color(0xFFFFB300),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bookmark.title,
                    fontSize = AppType.BodySmall,
                    color = AppColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (bookmark.isStale) Text(stringResource(R.string.markdown_original_changed), fontSize = AppType.Caption, color = AccentColor)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (chapterTitle.isBlank()) chapterNumber else "$chapterNumber · $chapterTitle",
                    fontSize = AppType.Caption,
                    color = LightTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (bookmark.remark.isNotBlank()) {
                    Text(bookmark.remark, fontSize = AppType.Caption, color = LightTextSecondary)
                }
                AnnotationTagChips(bookmark.tags, modifier = Modifier.padding(top = 4.dp), bleedEnd = 16.dp)
            }
        }
    }
}

/**
 * 简约式右侧滚动条：圆柱形滑块 + 加粗触控区。
 * 拖动时显示当前章节名/进度提示，松手后列表滚动到对应位置。
 */
@Composable
private fun DraggableScrollbar(
    listState: LazyListState,
    itemCount: Int,
    modifier: Modifier = Modifier,
    hintText: @Composable (Float) -> String? = { null }
) {
    if (itemCount <= 0) return

    val density = LocalDensity.current
    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    var dragFraction by remember { mutableFloatStateOf(-1f) }
    val scope = rememberCoroutineScope()
    val minThumbPx = with(density) { 36.dp.toPx() }

    val layoutInfo = listState.layoutInfo
    val visible = layoutInfo.visibleItemsInfo
    val avgItemHeightPx = if (visible.isEmpty()) {
        with(density) { 52.dp.toPx() }
    } else {
        visible.sumOf { it.size.toLong() }.toFloat() / visible.size
    }
    val viewportHeightPx = layoutInfo.viewportSize.height.toFloat()
    val contentHeightPx = avgItemHeightPx * itemCount
    val visibleRatio = if (viewportHeightPx > 0f && contentHeightPx > 0f) {
        (viewportHeightPx / contentHeightPx).coerceAtMost(1f)
    } else {
        1f
    }
    val thumbHeightPx = if (trackHeightPx > 0f) {
        (trackHeightPx * visibleRatio).coerceIn(minThumbPx, trackHeightPx)
    } else {
        minThumbPx
    }

    val total = layoutInfo.totalItemsCount
    val scrollFraction = if (total <= 1) {
        0f
    } else {
        val first = visible.firstOrNull()?.index ?: 0
        val offset = listState.firstVisibleItemScrollOffset
        ((first + offset / avgItemHeightPx) / (total - 1)).coerceIn(0f, 1f)
    }
    val displayFraction = if (dragFraction >= 0f) dragFraction else scrollFraction
    val scrollbarVisible = listState.isScrollInProgress || dragFraction >= 0f
    val scrollbarAlpha by animateFloatAsState(
        targetValue = if (scrollbarVisible) 1f else 0f,
        animationSpec = tween(if (scrollbarVisible) 120 else 420),
        label = "scrollbarVisibility"
    )
    val currentTrackHeightPx by rememberUpdatedState(trackHeightPx)
    val currentThumbHeightPx by rememberUpdatedState(thumbHeightPx)
    val currentContentHeightPx by rememberUpdatedState(contentHeightPx)
    val thumbColor = AppColors.TextSecondary.copy(alpha = 0.38f)

    Box(
        modifier = modifier.graphicsLayer { alpha = scrollbarAlpha }
    ) {
        // 右侧触控条：无轨道，只有圆柱滑块
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(28.dp)
                .fillMaxHeight()
                .offset(x = 20.dp)
                .onSizeChanged { trackHeightPx = it.height.toFloat() }
                .pointerInput(itemCount) {
                    if (currentTrackHeightPx <= 0f || currentThumbHeightPx >= currentTrackHeightPx) {
                        return@pointerInput
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var lastY = down.position.y
                        fun fractionFor(y: Float): Float {
                            val track = currentTrackHeightPx
                            val thumb = currentThumbHeightPx
                            val range = (track - thumb).coerceAtLeast(1f)
                            return ((y - thumb / 2f) / range).coerceIn(0f, 1f)
                        }
                        dragFraction = fractionFor(down.position.y)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (change.changedToUpIgnoreConsumed()) break
                            if (change.positionChange() != Offset.Zero) {
                                change.consume()
                                val y = change.position.y
                                dragFraction = fractionFor(y)
                                val deltaY = y - lastY
                                lastY = y
                                if (deltaY != 0f && currentTrackHeightPx > 0f) {
                                    val scale = currentContentHeightPx / currentTrackHeightPx
                                    scope.launch { listState.scrollBy(deltaY * scale) }
                                }
                            }
                        }
                        val fraction = dragFraction.coerceIn(0f, 1f)
                        val targetIndex = (fraction * (itemCount - 1)).toInt()
                        scope.launch { listState.scrollToItem(targetIndex.coerceIn(0, itemCount - 1)) }
                        dragFraction = -1f
                    }
                }
        ) {
            if (thumbHeightPx < trackHeightPx) {
                val thumbShape = AppRoundedCornerShape(50)
                Canvas(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(5.dp)
                        .fillMaxHeight()
                ) {
                    val top = displayFraction.coerceIn(0f, 1f) * (size.height - thumbHeightPx)
                    drawAppShape(
                        shape = thumbShape,
                        color = thumbColor,
                        topLeft = Offset(0f, top),
                        size = Size(size.width, thumbHeightPx)
                    )
                }
            }
        }

        // 拖动提示：列表区顶部居中的浅色胶囊，显示章节名/进度
        val hint = if (dragFraction >= 0f) hintText(dragFraction.coerceIn(0f, 1f)) else null
        if (hint != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .shadow(4.dp, AppRoundedCornerShape(20.dp))
                    .clip(AppRoundedCornerShape(20.dp))
                    .background(AppColors.CardBg.copy(alpha = 0.96f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = hint,
                    fontSize = AppType.Caption,
                    color = AppColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 全文搜索弹窗——底部弹出，可伸缩高度。
 */
@Composable
internal fun SearchSheet(
    visible: Boolean,
    query: String,
    results: List<ReaderViewModel.SearchResult>,
    selectedIndex: Int = -1,
    isSearching: Boolean,
    hasSearched: Boolean,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onResultClick: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return

    val sheetOffset = remember { Animatable(1f) }
    val hasResults = results.isNotEmpty()
    val resultListState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceAtLeast(0))
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(visible) {
        if (visible) {
            sheetOffset.snapTo(1f)
            sheetOffset.animateBottomSheetIn()
        }
    }

    var isClosing by remember { mutableStateOf(false) }
    val predictiveBackProgress = ConfigurableBottomSheetBackHandler { isClosing = true }

    LaunchedEffect(isClosing) {
        if (isClosing) {
            sheetOffset.animateBottomSheetOut()
            onDismiss()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 遮罩
        Box(
            Modifier.fillMaxSize()
                .background(
                    AppColors.Scrim.copy(
                        alpha = 0.20f * (1f - sheetOffset.value.coerceIn(0f, 1f))
                    )
                )
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { isClosing = true }
        )

        // 底部弹出容器（自适应高度）；平板为居中卡片
        LiquidGlassSheetContainer(
            modifier = adaptiveSheetFrame()
                .materialBottomSheetMotion(sheetOffset.value, predictiveBackProgress),
            contentModifier = Modifier
                .imePadding()
                .navigationBarsPadding()
                .padding(24.dp),
            fallbackColor = AppColors.CardBg,
            shape = AppRoundedCornerShape(topStart = AppPresentation.SheetCorner, topEnd = AppPresentation.SheetCorner)
        ) {
            Column {
                // 标题栏
                AppSheetHeader(title = stringResource(R.string.reader_search), onClose = { isClosing = true })

                Spacer(Modifier.height(16.dp))

                // 搜索输入框 + 按钮
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(AppRoundedCornerShape(26.dp))
                            .background(LightBgGray)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        androidx.compose.material3.TextField(
                            value = query,
                            onValueChange = onQueryChange,
                            placeholder = { Text(stringResource(R.string.search_placeholder), fontSize = AppType.BodySmall, color = LightTextSecondary) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = AppType.BodySmall, color = AppColors.TextPrimary),
                            singleLine = true,
                            colors = androidx.compose.material3.TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(AppRoundedCornerShape(24.dp))
                            .background(if (query.isNotBlank()) AccentColor else LightBgGray)
                            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { if (query.isNotBlank()) onSearch() }
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AppColors.OnAccent)
                        } else {
                            Text(stringResource(R.string.reader_search), fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, color = if (query.isNotBlank()) AppColors.OnAccent else LightTextSecondary)
                        }
                    }
                }

                // 结果区域（有结果时显示，自适应高度）
                if (hasResults) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.search_results_found, results.size),
                        fontSize = AppType.Caption,
                        color = LightTextSecondary
                    )
                    Spacer(Modifier.height(8.dp))

                    // 结果列表
                    LazyColumn(
                        state = resultListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                    ) {
                        items(results.size) { idx ->
                            val r = results[idx]
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(AppRoundedCornerShape(12.dp))
                                    .background(if (idx == selectedIndex) AccentColor.copy(alpha = 0.14f) else LightBgGray)
                                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                                        keyboard?.hide()
                                        onResultClick(idx)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Column {
                                    Text(
                                        text = r.chapterTitle,
                                        fontSize = AppType.Caption,
                                        color = AccentColor,
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = r.context,
                                        fontSize = AppType.BodySmall,
                                        color = AppColors.TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                } else if (!isSearching && hasSearched) {
                    // 已搜索但无结果
                    Spacer(Modifier.height(24.dp))
                    Box(
                        Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(stringResource(R.string.search_no_results), fontSize = AppType.BodySmall, color = LightTextSecondary)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
internal fun NetworkSearchSheet(
    visible: Boolean,
    initialQuery: String,
    onDismiss: () -> Unit
) {
    val animationProgress = remember { Animatable(0f) }
    var isMounted by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            isMounted = true
            animationProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(320, easing = FastOutSlowInEasing)
            )
        } else if (isMounted) {
            animationProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(240, easing = FastOutSlowInEasing)
            )
            isMounted = false
        }
    }
    if (!isMounted) return

    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isDark = LocalIsDarkTheme.current
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var selectedEngine by remember { mutableStateOf(CoverSearchEngine.BING) }
    var pageProgress by remember { mutableIntStateOf(100) }
    var isLoading by remember { mutableStateOf(false) }
    // WebView derives prefers-color-scheme from the Android theme attached to its context.
    // The activity uses a fixed light platform theme, so give this view a matching light/dark
    // wrapper instead of relying on the Compose color scheme alone.
    val webView = remember(context, isDark) {
        val webViewTheme = if (isDark) {
            R.style.Theme_EBookReader_WebView_Dark
        } else {
            R.style.Theme_EBookReader_WebView_Light
        }
        WebView(ContextThemeWrapper(context, webViewTheme)).apply {
            setBackgroundColor(if (isDark) 0xFF000000.toInt() else 0xFFFBFBFC.toInt())
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.defaultTextEncodingName = "UTF-8"
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, isDark)
            } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                @Suppress("DEPRECATION")
                WebSettingsCompat.setForceDark(
                    settings,
                    if (isDark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
                )
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.url.scheme != "http" && request.url.scheme != "https"

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    isLoading = true
                }

                override fun onPageFinished(view: WebView, url: String) {
                    isLoading = false
                    CoverSearchEngine.fromUrl(url)?.let { engine ->
                        selectedEngine = engine
                        engine.queryFromUrl(url)?.let { query = it }
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    pageProgress = newProgress
                }
            }
            loadUrl(selectedEngine.buildWebSearchUrl(initialQuery))
        }
    }
    DisposableEffect(webView) {
        onDispose { webView.destroy() }
    }

    fun submitQuery() {
        val value = query.trim()
        if (value.isBlank()) return
        keyboardController?.hide()
        val hasScheme = value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true)
        val looksLikeHost = value.matches(Regex("^[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(:[0-9]+)?(/.*)?$"))
        val url = when {
            hasScheme -> value
            looksLikeHost -> "https://$value"
            else -> selectedEngine.buildWebSearchUrl(value)
        }
        webView.loadUrl(url)
    }

    fun goBackOrDismiss() {
        if (webView.canGoBack()) webView.goBack() else onDismiss()
    }

    BackHandler(enabled = true) {
        if (visible) goBackOrDismiss()
    }

    val panelShape = AppRoundedCornerShape(28.dp)
    val enterOffsetPx = with(LocalDensity.current) { 24.dp.toPx() }
    val engineLabels = mapOf(
        CoverSearchEngine.BING to stringResource(R.string.cover_search_engine_bing),
        CoverSearchEngine.BAIDU to stringResource(R.string.cover_search_engine_baidu),
        CoverSearchEngine.GOOGLE to stringResource(R.string.cover_search_engine_google)
    )
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = animationProgress.value }
                .background(AppColors.Scrim.copy(alpha = 0.28f))
                .clickable(
                    enabled = visible,
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { onDismiss() }
        )
        LiquidGlassSheetContainer(
            fallbackColor = AppColors.CardBg,
            shape = panelShape,
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.9f)
                .graphicsLayer {
                    val progress = animationProgress.value
                    alpha = progress
                    scaleX = 0.94f + progress * 0.06f
                    scaleY = 0.94f + progress * 0.06f
                    translationY = (1f - progress) * enterOffsetPx
                }
                .imePadding()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { },
            contentModifier = Modifier.fillMaxSize().padding(12.dp),
            forceFallback = true,
            // Already a centered panel; keep its own inset on tablets.
            cardSheet = false
        ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassIconButton(
                            imageVector = AppIcons.X,
                            contentDescription = stringResource(R.string.close),
                            onClick = onDismiss,
                            forceFallback = true
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(AppRoundedCornerShape(24.dp))
                                .background(AppColors.BgGray)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ControlIcon(
                                imageVector = AppIcons.MagnifyingGlass,
                                contentDescription = null,
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = AppType.BodySmall),
                                cursorBrush = SolidColor(AppColors.Accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { submitQuery() }),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        LiquidGlassIconButton(
                            imageVector = AppIcons.ArrowClockwise,
                            contentDescription = stringResource(R.string.reload_page),
                            onClick = { webView.reload() },
                            forceFallback = true
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(AppRoundedCornerShape(18.dp))
                            .background(AppColors.BgGray)
                            .border(1.dp, AppColors.Divider.copy(alpha = 0.65f), AppRoundedCornerShape(18.dp))
                    ) {
                        AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
                        if (isLoading) {
                            LinearProgressIndicator(
                                progress = { pageProgress / 100f },
                                modifier = Modifier.fillMaxWidth().height(2.dp),
                                color = AppColors.Accent,
                                trackColor = Color.Transparent
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CoverSearchEngine.entries.forEach { engine ->
                            val selected = selectedEngine == engine
                            val shape = AppRoundedCornerShape(50)
                            LiquidGlassSurface(
                                shape = shape,
                                fallbackColor = if (selected) AppColors.Accent else AppColors.BgGray,
                                forceFallback = true,
                                onClick = {
                                    selectedEngine = engine
                                    val value = query.trim()
                                    if (value.isNotEmpty()) {
                                        keyboardController?.hide()
                                        webView.loadUrl(engine.buildWebSearchUrl(value))
                                    }
                                },
                                decorationModifier = Modifier.border(
                                    width = 1.dp,
                                    color = if (selected) Color.Transparent else AppColors.Divider.copy(alpha = 0.55f),
                                    shape = shape
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .semantics { this.selected = selected }
                            ) {
                                Text(
                                    text = engineLabels.getValue(engine),
                                    color = if (selected) AppColors.OnAccent else AppColors.TextPrimary,
                                    fontSize = AppType.BodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
        }
    }
}

@Composable
private fun ReaderFirstOpenHints(
    epub: Boolean,
    mobi: Boolean,
    txtEncoding: Boolean,
    backdrop: Backdrop?,
    viewModel: ReaderViewModel
) {
    if (epub) ReaderFirstOpenHintDialog(
        title = stringResource(R.string.epub_layout_first_open_title),
        message = stringResource(R.string.epub_layout_first_open_message),
        confirmText = stringResource(R.string.epub_layout_first_open_confirm),
        backdrop = backdrop,
        onDismissRequest = viewModel::hideEpubLayoutHint,
        onConfirm = viewModel::dismissEpubLayoutHint
    )
    if (mobi) ReaderFirstOpenHintDialog(
        title = stringResource(R.string.mobi_layout_first_open_title),
        message = stringResource(R.string.mobi_layout_first_open_message),
        confirmText = stringResource(R.string.mobi_layout_first_open_confirm),
        backdrop = backdrop,
        onDismissRequest = viewModel::hideMobiLayoutHint,
        onConfirm = viewModel::dismissMobiLayoutHint
    )
    if (txtEncoding) ReaderFirstOpenHintDialog(
        title = stringResource(R.string.txt_encoding_first_open_title),
        message = stringResource(R.string.txt_encoding_first_open_message),
        confirmText = stringResource(R.string.txt_encoding_first_open_confirm),
        backdrop = backdrop,
        onDismissRequest = viewModel::hideTxtEncodingHint,
        onConfirm = viewModel::dismissTxtEncodingHint
    )
}

// ── 文本选择数据 ──

/** 🔥 原生选择 ActionMode 触发的待处理操作 */
private data class PendingSelection(
    val selectedText: String,
    val chapterIndex: Int,
    val startPosition: Int,
    val endPosition: Int,
    val startLocatorJson: String? = null,
    val endLocatorJson: String? = null
)

@Composable
private fun ReaderSelectionNoteSheet(
    visible: Boolean,
    requestClose: Boolean,
    glassBackdrop: Backdrop?,
    keepReaderViewport: Boolean,
    noteText: String,
    onTextChange: (String) -> Unit,
    editingNote: com.huangder.lumibooks.domain.model.Note?,
    availableTags: List<String>,
    pendingSelection: PendingSelection?,
    viewModel: ReaderViewModel,
    onConfirmed: () -> Unit,
    onDismissed: () -> Unit
) {
    var tags by remember(visible, editingNote?.syncId) { mutableStateOf(editingNote?.tags.orEmpty()) }
    NoteInputSheet(
        visible = visible,
        requestClose = requestClose,
        glassBackdrop = glassBackdrop,
        keepReaderViewport = keepReaderViewport,
        initialText = noteText,
        onTextChange = onTextChange,
        tags = tags,
        availableTags = availableTags,
        onTagsChange = { tags = it },
        onCreateTag = viewModel::createAnnotationTag,
        editedNote = editingNote,
        saveDraft = { draft ->
            val note = editingNote ?: checkNotNull(pendingSelection).let { selection ->
                com.huangder.lumibooks.domain.model.Note(
                    bookId = "", chapterIndex = selection.chapterIndex,
                    startPosition = selection.startPosition, endPosition = selection.endPosition,
                    selectedText = selection.selectedText, note = noteText, color = draft.color,
                    startLocatorJson = selection.startLocatorJson, endLocatorJson = selection.endLocatorJson,
                    createdAt = System.currentTimeMillis()
                )
            }
            viewModel.saveEditedNote(draft.update(note, noteText, tags), editingNote == null)
        },
        onConfirm = onConfirmed,
        onDismiss = onDismissed
    )
}

/** Where a dictionary lookup came from (chapter offsets; locator for publisher layout). */
internal data class DictionaryLookupAnchor(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val locatorJson: String?
)

internal data class SelectionState(
    val chapterIndex: Int,
    val pageInChapter: Int,
    val charStart: Int,
    val charEnd: Int,
    val selectedText: String,
    val touchX: Float,
    val touchY: Float,
    val overlappingHighlights: List<com.huangder.lumibooks.domain.model.Note> = emptyList(),
    val overlappingUnderlines: List<com.huangder.lumibooks.domain.model.Note> = emptyList(),
    // 选区边界框（屏幕像素坐标），用于菜单定位
    val selTopY: Float = 0f,
    val selBottomY: Float = 0f,
    val selStartX: Float = 0f,
    val selEndX: Float = 0f,
    /** 普通单击命中已有标注时，仅显示该标注的颜色/删除操作。 */
    val annotationOnly: Boolean = false,
    val startLocatorJson: String? = null,
    val endLocatorJson: String? = null
) {
    val hasHighlight: Boolean get() = overlappingHighlights.any { it.type == "highlight" }
    val hasUnderline: Boolean get() = overlappingUnderlines.isNotEmpty()
    val hasNote: Boolean get() = (overlappingHighlights + overlappingUnderlines).any { it.isNoteEntry }
    val existingNote: com.huangder.lumibooks.domain.model.Note?
        get() = (overlappingHighlights + overlappingUnderlines).let { notes ->
            notes.firstOrNull { it.isNoteEntry } ?: notes.firstOrNull()
        }
}

private fun selectionAnnotationNotes(
    notes: List<com.huangder.lumibooks.domain.model.Note>,
    info: com.huangder.lumibooks.ui.reader.engine.SelectionInfo
): Pair<List<com.huangder.lumibooks.domain.model.Note>, List<com.huangder.lumibooks.domain.model.Note>> {
    val directAnnotation = info.annotation.takeIf { info.annotationOnly }
    if (directAnnotation != null) {
        return when (directAnnotation.type) {
            "frame", "note", "highlight" -> listOf(directAnnotation) to emptyList()
            "underline" -> emptyList<com.huangder.lumibooks.domain.model.Note>() to listOf(directAnnotation)
            else -> emptyList<com.huangder.lumibooks.domain.model.Note>() to emptyList()
        }
    }
    return findOverlappingNotes(
        notes, info.chapterIndex, info.startPosition, info.endPosition, "highlight"
    ) to findOverlappingNotes(
        notes, info.chapterIndex, info.startPosition, info.endPosition, "underline"
    )
}

private fun selectionStateForReaderInfo(
    notes: List<com.huangder.lumibooks.domain.model.Note>,
    info: com.huangder.lumibooks.ui.reader.engine.SelectionInfo
): SelectionState {
    val (overlappingHighlights, overlappingUnderlines) = selectionAnnotationNotes(notes, info)
    return SelectionState(
        chapterIndex = info.chapterIndex,
        pageInChapter = 0,
        charStart = info.startPosition,
        charEnd = info.endPosition,
        selectedText = info.selectedText,
        touchX = info.selStartX,
        touchY = info.selTopY,
        overlappingHighlights = overlappingHighlights,
        overlappingUnderlines = overlappingUnderlines,
        selTopY = info.selTopY,
        selBottomY = info.selBottomY,
        selStartX = info.selStartX,
        selEndX = info.selEndX,
        annotationOnly = info.annotationOnly
    )
}

private fun createSelectionAnnotation(viewModel: ReaderViewModel, selection: SelectionState, type: String, slot: Int = 0): String? {
    return viewModel.addNote(
        selectedText = selection.selectedText,
        noteText = "",
        chapterIndex = selection.chapterIndex,
        startPosition = selection.charStart,
        endPosition = selection.charEnd,
        color = readerHighlightColorReference(slot, type),
        startLocatorJson = selection.startLocatorJson,
        endLocatorJson = selection.endLocatorJson,
        type = type
    )
}

private fun applyAnnotationColor(
    viewModel: ReaderViewModel,
    selection: SelectionState,
    type: String,
    slot: Int
) {
    val target = if (type == "underline") {
        selection.overlappingUnderlines.firstOrNull()
    } else {
        selection.overlappingHighlights.firstOrNull()
    }
    if (target != null) {
        val colorReference = readerHighlightColorReference(slot, type)
        val styleSnapshot = RuleStyleJson.decode(target.styleSnapshotJson)?.let { style ->
            val resolvedColor = runCatching {
                android.graphics.Color.parseColor(resolveReaderHighlightColor(colorReference))
            }.getOrNull()
            RuleStyleJson.encode(annotationStyleAfterColorChange(style, type, resolvedColor))
        }
        viewModel.updateNote(
            target.copy(
                color = colorReference,
                styleSnapshotJson = styleSnapshot ?: target.styleSnapshotJson,
                updatedAt = System.currentTimeMillis()
            )
        )
    } else {
        viewModel.replaceAnnotationRange(
            chapterIndex = selection.chapterIndex,
            startPosition = selection.charStart,
            endPosition = selection.charEnd,
            type = type,
            color = readerHighlightColorReference(slot, type)
        )
    }
}

internal fun annotationStyleAfterColorChange(
    style: RuleStyle,
    type: String,
    resolvedColor: Int?
): RuleStyle = style.copy(highlightColor = resolvedColor ?: style.highlightColor)

internal fun noteUnderlineMode(note: com.huangder.lumibooks.domain.model.Note?): Int =
    RuleStyleJson.decode(note?.styleSnapshotJson)?.underlineMode
        ?.takeIf { it in 1..4 }
        ?: HighlightRule.UNDERLINE_WAVE

internal fun updateUnderlineStyle(
    viewModel: ReaderViewModel,
    selection: SelectionState,
    mode: Int
) {
    val target = selection.overlappingUnderlines.firstOrNull() ?: return
    val current = RuleStyleJson.decode(target.styleSnapshotJson)
    val style = (current ?: RuleStyle(
        textColor = null,
        underlineMode = HighlightRule.UNDERLINE_WAVE,
        underlineOffset = 2f,
        underlineWidth = 1f,
        fontWeight = 400,
        italic = false
    )).copy(
        textColor = null,
        underlineMode = mode,
        highlightMode = if (target.isGeneratedByHighlightRule) {
            current?.highlightMode ?: HighlightRule.HIGHLIGHT_FILLED
        } else HighlightRule.HIGHLIGHT_NONE
    )
    viewModel.updateNote(
        target.copy(
            styleSnapshotJson = RuleStyleJson.encode(style),
            updatedAt = System.currentTimeMillis()
        )
    )
}

private fun removeAnnotation(
    viewModel: ReaderViewModel,
    selection: SelectionState,
    type: String
) {
    val target = if (type == "underline") {
        selection.overlappingUnderlines.firstOrNull()
    } else {
        selection.overlappingHighlights.firstOrNull()
    }
    if (target != null) {
        viewModel.deleteNote(target)
    } else {
        viewModel.removeAnnotationRange(
            chapterIndex = selection.chapterIndex,
            startPosition = selection.charStart,
            endPosition = selection.charEnd,
            type = type
        )
    }
}

/** 查找与选区重叠的标注，按 type 分离高亮和划线。 */
private fun findOverlappingNotes(
    notes: List<com.huangder.lumibooks.domain.model.Note>,
    chapterIndex: Int,
    selStart: Int,
    selEnd: Int,
    type: String
): List<com.huangder.lumibooks.domain.model.Note> = notes.filter { note ->
    note.chapterIndex == chapterIndex && (note.type == type ||
        (type == "highlight" && note.type in listOf("frame", "note"))) &&
        note.startPosition < selEnd && note.endPosition > selStart
}

// ── 选择菜单覆盖层 ──


private const val DICTIONARY_LOOKUP_TAG = "DictionaryLookup"

internal data class DictionaryAppOption(
    val label: String,
    val packageName: String,
    val activityName: String
)

internal data class DictionaryLookupRequest(
    val normalizedText: String,
    val apps: List<DictionaryAppOption>
)

private fun normalizeDictionaryText(selectedText: String): String =
    selectedText.trim().replace(Regex("\\s+"), " ")

private fun buildDictionaryLookupIntent(normalizedText: String): Intent =
    Intent(Intent.ACTION_PROCESS_TEXT).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_PROCESS_TEXT, normalizedText)
        putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
    }

internal fun prepareDictionaryLookup(context: Context, selectedText: String): DictionaryLookupRequest? {
    val normalizedText = normalizeDictionaryText(selectedText)
    if (normalizedText.isBlank()) return null

    val packageManager = context.packageManager
    val apps = try {
        packageManager
            .queryIntentActivities(buildDictionaryLookupIntent(normalizedText), PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { resolveInfo ->
                val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
                val packageName = activityInfo.packageName.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val activityName = activityInfo.name.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                // Only show entries that can actually be launched from Lumibooks. Some OEMs return
                // disabled/hidden PROCESS_TEXT handlers; launching those caused crash-like failures.
                if (!activityInfo.enabled || !activityInfo.exported || !activityInfo.applicationInfo.enabled) {
                    return@mapNotNull null
                }
                if (packageName == context.packageName) return@mapNotNull null
                val label = try {
                    resolveInfo.loadLabel(packageManager).toString().takeIf { it.isNotBlank() }
                        ?: activityInfo.loadLabel(packageManager).toString().takeIf { it.isNotBlank() }
                        ?: packageName
                } catch (throwable: Throwable) {
                    Log.w(DICTIONARY_LOOKUP_TAG, "Failed to load PROCESS_TEXT app label", throwable)
                    packageName
                }
                DictionaryAppOption(
                    label = label,
                    packageName = packageName,
                    activityName = activityName
                )
            }
            .distinctBy { it.packageName to it.activityName }
            .sortedBy { it.label.lowercase() }
    } catch (throwable: Throwable) {
        Log.w(DICTIONARY_LOOKUP_TAG, "Failed to query PROCESS_TEXT apps", throwable)
        emptyList()
    }

    return DictionaryLookupRequest(normalizedText, apps)
}

internal fun launchDictionaryLookup(
    context: Context,
    normalizedText: String,
    appOption: DictionaryAppOption
): Boolean {
    if (normalizedText.isBlank()) return false

    val lookupIntent = buildDictionaryLookupIntent(normalizedText).apply {
        setClassName(appOption.packageName, appOption.activityName)
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    return try {
        context.startActivity(lookupIntent)
        true
    } catch (throwable: ActivityNotFoundException) {
        Log.w(DICTIONARY_LOOKUP_TAG, "PROCESS_TEXT app not found", throwable)
        Toast.makeText(context, R.string.dictionary_no_app, Toast.LENGTH_SHORT).show()
        false
    } catch (throwable: SecurityException) {
        Log.w(DICTIONARY_LOOKUP_TAG, "PROCESS_TEXT app is not accessible", throwable)
        Toast.makeText(context, R.string.dictionary_no_app, Toast.LENGTH_SHORT).show()
        false
    } catch (throwable: Throwable) {
        Log.w(DICTIONARY_LOOKUP_TAG, "Failed to launch PROCESS_TEXT app", throwable)
        Toast.makeText(context, R.string.dictionary_no_app, Toast.LENGTH_SHORT).show()
        false
    }
}
private enum class SelectionMenuMode {
    Actions,
    ColorPicker,
    DictionaryApps,
    Settings
}

/** 多胶囊菜单依次弹出的级联间隔（毫秒） */
private const val SELECTION_PILL_STAGGER_MILLIS = 90L

@Composable
internal fun ReaderCopyFeedback(event: Int, clear: () -> Unit) {
    val motion = LocalMotionEnabled.current
    val visibility = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    LaunchedEffect(event) {
        visibility.targetState = event != 0
        if (event != 0) {
            delay(1150L)
            clear()
        }
    }
    if (event != 0 || visibility.currentState || !visibility.isIdle) {
        Popup(alignment = Alignment.BottomCenter, properties = PopupProperties(focusable = false,
            dismissOnClickOutside = false, dismissOnBackPress = false)) {
            Box(Modifier.navigationBarsPadding().padding(bottom = 32.dp, top = 6.dp, start = 6.dp, end = 6.dp)) {
                AnimatedVisibility(visibleState = visibility,
                    enter = if (motion) fadeIn(tween(175)) + slideInVertically(spring(.79f, 345f)) { it / 2 } +
                        scaleIn(spring(.73f, 365f), initialScale = .72f) else EnterTransition.None,
                    exit = if (motion) fadeOut(tween(210)) + slideOutVertically(tween(235, easing = AppEasing.Accelerate)) { it / 3 } +
                        scaleOut(tween(235, easing = AppEasing.Accelerate), targetScale = .80f) else ExitTransition.None) {
                    Row(Modifier
                        .background(AppColors.CardBg, CircleShape).padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        com.huangder.lumibooks.ui.components.SuccessTick(AppColors.Accent)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.reader_copy_done), color = AppColors.TextPrimary, fontSize = AppType.BodySmall)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SelectionMenuOverlay(
    state: SelectionState?,
    readerTheme: String,
    glassBackdrop: Backdrop? = null,
    forceSolidSurface: Boolean = false,
    isDragging: Boolean,
    dismissOnBackgroundTap: Boolean = true,
    reappearKey: Int,
    showColorPicker: Boolean = false,
    showDictionaryAppPicker: Boolean = false,
    showSettings: Boolean = false,
    dictionaryAppOptions: List<DictionaryAppOption> = emptyList(),
    isTxtBook: Boolean = false,
    selectionMenuItems: SelectionMenuSettings = SelectionMenuSettings(),
    supportedActions: Set<SelectionMenuAction> = SelectionMenuAction.entries.toSet(),
    onDismiss: () -> Unit,
    onHighlight: () -> Unit,
    onUnderline: () -> Unit = {},
    onNote: () -> Unit,
    onExcerpt: () -> Unit,
    onSearch: () -> Unit,
    onWebSearch: () -> Unit,
    onDictionary: () -> Unit,
    onDictionaryAppSelected: (DictionaryAppOption) -> Unit,
    onCopy: () -> Unit,
    onViewNote: () -> Unit,
    onEditHighlightTags: () -> Unit = {},
    onEditUnderlineTags: () -> Unit = {},
    onReplace: () -> Unit = {},
    onMenuSettings: () -> Unit = {},
    onChooseHighlight: (() -> Unit)? = null,
    onColorPicked: (Int) -> Unit = {},
    onChangeHighlightColor: (Int) -> Unit = {},
    onChangeUnderlineColor: (Int) -> Unit = {},
    onChangeUnderlineStyle: (Int) -> Unit = {},
    onDeleteHighlight: () -> Unit = {},
    onDeleteUnderline: () -> Unit = {}
) {
    val visible = state != null && !isDragging
    val animateMenu = LocalMotionEnabled.current
    val presence = remember { Animatable(if (animateMenu) 0f else 1f) }
    var last by remember { mutableStateOf<SelectionState?>(null) }
    if (visible) SideEffect { last = state }
    LaunchedEffect(visible, animateMenu) {
        if (!animateMenu) presence.snapTo(if (visible) 1f else 0f)
        else if (visible) presence.animateTo(1f, spring(.78f, 320f))
        else if (presence.value > 0f) presence.animateTo(0f, tween(LumiMotion.MenuExitMillis, easing = AppEasing.Accelerate))
        if (!visible) last = null
    }
    val state = (if (visible) state else last.takeIf { animateMenu }) ?: return
    val requestedMode = when {
        showDictionaryAppPicker -> SelectionMenuMode.DictionaryApps
        showColorPicker -> SelectionMenuMode.ColorPicker
        showSettings -> SelectionMenuMode.Settings
        else -> SelectionMenuMode.Actions
    }


    var previousMode by remember { mutableStateOf(requestedMode) }
    if (visible) SideEffect { previousMode = requestedMode }
    val menuMode = if (visible) requestedMode else previousMode

    // Match menu colors to the reader background.
    val menuBg = when (readerTheme) {
        "night", "sepia_dark", "green_dark" -> Color.Black
        else -> Color.White
    }
    val menuText = when (readerTheme) {
        "night", "sepia_dark", "green_dark" -> Color.White
        else -> Color.Black
    }
    val dividerColor = menuText.copy(alpha = 0.15f)

    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    val maxMenuWidth = (configuration.screenWidthDp.dp - 24.dp).coerceAtLeast(180.dp)
    val textMeasurer = rememberTextMeasurer()
    val annotationRowCount = (if (state.hasHighlight) 1 else 0) + (if (state.hasUnderline) 1 else 0)
    // A stale or unresolved annotation must never collapse the overlay to 0 x 0.
    val showAnnotationActionsOnly = state.annotationOnly && annotationRowCount > 0 && !state.hasNote
    // 普通行菜单项：隐藏选区已存在的标注类型；带笔记时"笔记"换成"查看笔记"
    val visibleMenuActions = if (showAnnotationActionsOnly) emptyList() else {
        selectionMenuItems.visibleActions(isTxtBook, state.hasHighlight, state.hasUnderline)
            .filter { it in supportedActions }.ifEmpty { listOf(SelectionMenuAction.COPY) }
    }
    val opensExistingNote = { action: SelectionMenuAction -> action == SelectionMenuAction.NOTE && state.hasNote }
    val actionLabels = visibleMenuActions.map { action ->
        stringResource(if (opensExistingNote(action)) R.string.menu_view_note else action.labelRes())
    }
    val actionItems = visibleMenuActions.zip(actionLabels) { action, label ->
        val onClick: () -> Unit = when (action) {
            SelectionMenuAction.NOTE -> if (opensExistingNote(action)) onViewNote else onNote
            SelectionMenuAction.HIGHLIGHT -> onHighlight
            SelectionMenuAction.UNDERLINE -> onUnderline
            SelectionMenuAction.EXCERPT -> onExcerpt
            SelectionMenuAction.DICTIONARY -> onDictionary
            SelectionMenuAction.SEARCH -> onSearch
            SelectionMenuAction.WEB_SEARCH -> onWebSearch
            SelectionMenuAction.REPLACE -> onReplace
            SelectionMenuAction.COPY -> onCopy
        }
        label to onClick
    }
    val actionChipHorizontalPadding = if (isLiquidGlass) 14.dp else 16.dp
    // chip 实际渲染样式（MenuChip 用 fontSize + 继承的 LocalTextStyle），测量时保持一致
    val menuChipTextStyle = LocalTextStyle.current.merge(
        TextStyle(fontSize = SELECTION_MENU_CHIP_FONT_SIZE_SP.sp, fontWeight = FontWeight.Medium)
    )
    fun measuredLabelWidth(label: String): Dp = with(density) {
        textMeasurer.measure(
            text = label,
            style = menuChipTextStyle,
            maxLines = 1
        ).size.width.toDp()
    }
    fun measuredLabelHeight(label: String): Dp = with(density) {
        textMeasurer.measure(
            text = label,
            style = menuChipTextStyle,
            maxLines = 1
        ).size.height.toDp()
    }
    // 普通菜单：按屏宽放下尽量多的文字 chip，放不下的收进末尾「>」展开的竖向菜单。
    // 上方带标注菜单时行尾追加齿轮入口；需要「>」时齿轮改放进展开菜单。
    val hasAnnotationGear = !showAnnotationActionsOnly && (state.hasHighlight || state.hasUnderline)
    // 横条最长 300dp：按实测宽度在布局时决定放几个，胶囊再收窄到实际内容。
    val maxBarWidth = minOf(maxMenuWidth, SELECTION_MENU_MAX_BAR_WIDTH_DP.dp)
    val normalPillWidth = maxBarWidth
    // 「>」展开的竖向菜单：整条胶囊变形成菜单，列出全部可见操作（带图标），
    // 按 标注 / 查找 / 编辑 分组，组内保持用户排序。点外面缩成水滴消失，返回键缩回胶囊。
    val moreMenuId = remember { Any() }
    var vanished by remember(reappearKey) { mutableStateOf(false) }
    val settingsLabel = stringResource(R.string.selection_menu_settings)
    // 是否真的溢出由横条按实测宽度在布局时决定，因此只要有操作就备好展开菜单。
    val moreMenuSpec = if (visibleMenuActions.isEmpty()) null else {
        val groupOf = { action: SelectionMenuAction ->
            when (action) {
                SelectionMenuAction.HIGHLIGHT, SelectionMenuAction.UNDERLINE,
                SelectionMenuAction.NOTE, SelectionMenuAction.EXCERPT -> 0
                SelectionMenuAction.DICTIONARY, SelectionMenuAction.SEARCH,
                SelectionMenuAction.WEB_SEARCH, SelectionMenuAction.COPY -> 1
                SelectionMenuAction.REPLACE -> 2
            }
        }
        val items = buildList {
            var lastGroup = -1
            visibleMenuActions.indices.sortedBy { groupOf(visibleMenuActions[it]) }.forEach { index ->
                val action = visibleMenuActions[index]
                val group = groupOf(action)
                add(LiquidGlassMenuItem(
                    label = actionLabels[index],
                    icon = action.icon(),
                    dividerBefore = lastGroup >= 0 && group != lastGroup,
                    onClick = actionItems[index].second
                ))
                lastGroup = group
            }
            if (hasAnnotationGear) {
                add(LiquidGlassMenuItem(
                    label = settingsLabel,
                    icon = AppIcons.Gear,
                    dividerBefore = lastGroup in 0..1,
                    onClick = onMenuSettings
                ))
            }
        }
        LiquidGlassMenuSpec(
            anchorBounds = Rect.Zero,
            width = 176.dp,
            items = items,
            alignEnd = true,
            maxVisibleItems = 10,
            anchorCornerRadius = 22.dp,
            sourceId = moreMenuId,
            surfaceColor = menuBg,
            contentColor = menuText,
            forceSolid = forceSolidSurface,
            outsideDismissStyle = LiquidMenuCloseStyle.Vanish,
            onVanished = {
                vanished = true
                onDismiss()
            }
        )
    }
    // 标注菜单：划线额外包含直线/波浪线选择，再放颜色点和移除按钮。
    val annotationRemoveLabels = buildList {
        if (state.hasHighlight) add(stringResource(R.string.menu_remove_highlight))
        if (state.hasUnderline) add(stringResource(R.string.menu_remove_underline))
    }
    val annotationPillWidth = if (annotationRemoveLabels.isEmpty()) 0.dp else {
        val maxRemoveChipWidth = annotationRemoveLabels.maxOf { measuredLabelWidth(it) + actionChipHorizontalPadding * 2 }
        val stylePickerWidth = if (state.hasUnderline) 78.dp else 0.dp
        val excerptWidth = if (SelectionMenuAction.EXCERPT in supportedActions && selectionMenuItems.isVisible(SelectionMenuAction.EXCERPT))
            // 摘录 chip 连同它后面的分隔线
            actionChipHorizontalPadding * 2 + measuredLabelWidth(stringResource(R.string.excerpt_title)) + 0.5.dp
        else 0.dp
        val tagsLabelWidth = measuredLabelWidth(stringResource(R.string.annotation_tags))
        // 色点、分隔线与行内边距等不随文字变化的部分
        val fixedPartsWidth = 182.dp + 12.5.dp + 20.dp + 24.dp
        val contentWidth = fixedPartsWidth + stylePickerWidth + excerptWidth + maxRemoveChipWidth + tagsLabelWidth
        contentWidth.coerceAtMost(maxMenuWidth)
    }
    // 菜单行高跟随系统字体缩放：固定 52dp 会把大字体下的 chip 文字裁掉下半截
    val menuChipLabels = buildList {
        addAll(actionLabels)
        addAll(annotationRemoveLabels)
        add(stringResource(R.string.selection_menu_settings))
        dictionaryAppOptions.forEach { add(it.label) }
    }
    val menuRowHeight = selectionMenuRowHeightDp(
        menuChipLabels.maxOf { measuredLabelHeight(it).value }
    ).dp
    val desiredActionMenuWidth = if (showAnnotationActionsOnly) annotationPillWidth else {
        maxOf(normalPillWidth, annotationPillWidth)
    }
    val actionMenuWidth = desiredActionMenuWidth.coerceAtMost(maxMenuWidth)
    val colorPickerWidth = (if (isLiquidGlass) 260.dp else 380.dp).coerceAtMost(maxMenuWidth)
    val dictionaryMenuWidth = when (dictionaryAppOptions.size) {
        0 -> 180.dp
        1 -> 220.dp
        2 -> 320.dp
        else -> 430.dp
    }.coerceAtMost(maxMenuWidth)

    val targetMenuWidth = when (menuMode) {
        SelectionMenuMode.Actions -> actionMenuWidth
        SelectionMenuMode.ColorPicker -> colorPickerWidth
        SelectionMenuMode.DictionaryApps -> dictionaryMenuWidth
        SelectionMenuMode.Settings -> colorPickerWidth
    }

    // Actions 模式由多个独立胶囊菜单堆叠（普通菜单 + 高亮菜单 + 划线菜单），其余模式单胶囊
    val menuPillGap = 8.dp
    val menuRowCount = annotationRowCount + if (showAnnotationActionsOnly) 0 else 1
    val targetMenuHeight = if (menuMode == SelectionMenuMode.Actions) {
        menuRowHeight * menuRowCount + menuPillGap * (menuRowCount - 1)
    } else {
        menuRowHeight
    }

    // Keep the menu within screen bounds; allow horizontal scroll when actions or app names exceed width.
    val animMenuWidthDp by animateDpAsState(
        targetValue = targetMenuWidth,
        animationSpec = VisualMotion.physical(VisualMotion.Feel.Settle, animateMenu),
        label = "menuWidth"
    )
    val animMenuHeightDp by animateDpAsState(
        targetValue = targetMenuHeight,
        animationSpec = VisualMotion.physical(VisualMotion.Feel.Soft, animateMenu),
        label = "menuHeight"
    )

    val screenWidthPx  = with(density) { configuration.screenWidthDp.dp.toPx() }
    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
    val menuWidthPx    = with(density) { animMenuWidthDp.toPx() }
    val menuHeightPx   = with(density) { animMenuHeightDp.toPx() }
    val menuGapPx      = with(density) { 14.dp.toPx() }
    val screenEdgePx   = with(density) { 12.dp.toPx() }

    // Position the menu centered on the selection, above or below based on available space.
    val selCenterX = (state.selStartX + state.selEndX) / 2f
    val menuX = (selCenterX - menuWidthPx / 2f)
        .coerceIn(screenEdgePx, (screenWidthPx - menuWidthPx - screenEdgePx).coerceAtLeast(screenEdgePx))
    val selCenterY = (state.selTopY + state.selBottomY) / 2f
    val aboveY = state.selTopY - menuHeightPx - menuGapPx
    val belowY = state.selBottomY + menuGapPx
    val maxMenuY = (screenHeightPx - menuHeightPx - screenEdgePx).coerceAtLeast(screenEdgePx)
    val finalHeight = with(density) { targetMenuHeight.toPx() }
    val menuY = when {
        state.selTopY - finalHeight - menuGapPx >= screenEdgePx -> aboveY.coerceAtLeast(screenEdgePx)
        belowY + finalHeight <= screenHeightPx - screenEdgePx -> belowY.coerceAtMost(maxMenuY)
        selCenterY > screenHeightPx * 0.5f -> aboveY.coerceIn(screenEdgePx, maxMenuY)
        else -> belowY.coerceIn(screenEdgePx, maxMenuY)
    }

    // 选择菜单在阅读器自身的菜单宿主之外，自带一个宿主承载「>」展开的液态菜单。
    // 宿主平时不拦截触摸；只有展开菜单时才铺一层点外面关闭的触摸层。
    LiquidGlassMenuHost(Modifier.fillMaxSize(), backdrop = glassBackdrop) {
    Box(Modifier.fillMaxSize()) {
        if (dismissOnBackgroundTap) {
            Box(
                Modifier
                    .matchParentSize()
                    .zIndex(-1f)
                    // Do not install a pointer handler here. AndroidView children
                    // can still win/lose hit testing against a negative-z Compose
                    // sibling, which would swallow selection-handle DOWN events.
                    // The reader surface dismisses the menu on an outside tap;
                    // action/menu children below remain interactive.
            )
        }
        val moving by remember { derivedStateOf { presence.value < .99f } }
        val sampling = com.kyant.backdrop.LocalBackdropSamplingScale
        androidx.compose.runtime.CompositionLocalProvider(
            sampling provides if (moving && animateMenu) VisualMotion.MovingGlassScale else sampling.current
        ) {
        AnimatedContent(
            targetState = menuMode,
            transitionSpec = {
                if (!animateMenu) (EnterTransition.None togetherWith ExitTransition.None).using(null)
                else
                (fadeIn(tween(durationMillis = 210, delayMillis = 55)) +
                    scaleIn(
                        initialScale = 0.92f,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 325f)
                    )).togetherWith(
                    fadeOut(tween(durationMillis = 140)) +
                        scaleOut(
                            targetScale = 0.92f,
                            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
                        )
                ).using(null)
            },
            modifier = Modifier
                .offset { IntOffset(menuX.toInt(), menuY.toInt()) }
                .graphicsLayer {
                    val p = presence.value
                    val above = menuY < selCenterY
                    val x = ((selCenterX - menuX) / menuWidthPx.coerceAtLeast(1f)).coerceIn(.08f, .92f)
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(x, if (above) 1f else 0f)
                    scaleX = .48f + .52f * p
                    scaleY = .36f + .64f * p + .36f * p * (1f - p)
                    translationY = (if (above) 19.dp else (-19).dp).toPx() * (1f - p)
                    alpha = (p * 1.55f).coerceIn(0f, 1f)
                }
                .then(if (visible) Modifier else Modifier.clearAndSetSemantics { }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                .changes.forEach { it.consume() }
                        }
                    })
                .width(animMenuWidthDp)
                // 用 heightIn 而不是固定 height：万一实测行高略大于估算值，菜单也能自然撑开
                .heightIn(min = animMenuHeightDp),
            contentAlignment = Alignment.Center,
            label = "selectionMenuMode"
        ) { mode ->
            when (mode) {
                SelectionMenuMode.ColorPicker -> SelectionMenuPill(
                    width = colorPickerWidth,
                    height = menuRowHeight,
                    reappearKey = reappearKey,
                    menuBg = menuBg,
                    glassBackdrop = glassBackdrop,
                    forceSolidSurface = forceSolidSurface
                ) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp)) {
                        HighlightSwatches(null, menuText, onColorPicked, expanded = menuMode == SelectionMenuMode.ColorPicker)
                    }
                }

                SelectionMenuMode.DictionaryApps -> SelectionMenuPill(
                    width = dictionaryMenuWidth,
                    height = menuRowHeight,
                    reappearKey = reappearKey,
                    menuBg = menuBg,
                    glassBackdrop = glassBackdrop,
                    forceSolidSurface = forceSolidSurface
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = SELECTION_MENU_ROW_VERTICAL_PADDING_DP.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        dictionaryAppOptions.forEachIndexed { index, appOption ->
                            if (index > 0) MenuDivider(dividerColor)
                            MenuChip(appOption.label, menuText) { onDictionaryAppSelected(appOption) }
                        }
                    }
                }

                SelectionMenuMode.Settings -> SelectionMenuPill(
                    width = colorPickerWidth,
                    height = menuRowHeight,
                    reappearKey = reappearKey,
                    menuBg = menuBg,
                    glassBackdrop = glassBackdrop,
                    forceSolidSurface = forceSolidSurface
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = SELECTION_MENU_ROW_VERTICAL_PADDING_DP.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MenuChip(stringResource(R.string.selection_menu_settings), menuText) {
                            onMenuSettings()
                        }
                    }
                }

                SelectionMenuMode.Actions -> {
                    // 多个独立胶囊菜单依次弹出：高亮菜单 → 划线菜单 → 普通菜单；无标注时仅普通菜单
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(menuPillGap),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        var pillIndex = 0
                        if (state.hasHighlight) {
                            SelectionMenuPill(
                                width = annotationPillWidth,
                                height = menuRowHeight,
                                reappearKey = reappearKey,
                                enterDelayMillis = pillIndex * SELECTION_PILL_STAGGER_MILLIS,
                                menuBg = menuBg,
                                glassBackdrop = glassBackdrop,
                                forceSolidSurface = forceSolidSurface
                            ) {
                                Row(
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 10.dp, vertical = SELECTION_MENU_ROW_VERTICAL_PADDING_DP.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SelectionAnnotationRow(
                                        currentColor = state.overlappingHighlights.firstOrNull()?.color,
                                        removeLabel = stringResource(R.string.menu_remove_highlight),
                                        menuText = menuText,
                                        dividerColor = dividerColor,
                                        onColorChange = onChangeHighlightColor,
                                        onExcerpt = onExcerpt.takeIf { SelectionMenuAction.EXCERPT in supportedActions && selectionMenuItems.isVisible(SelectionMenuAction.EXCERPT) },
                                        onRemove = onDeleteHighlight
                                    )
                                    MenuChip(stringResource(R.string.annotation_tags), menuText, onClick = onEditHighlightTags)
                                }
                            }
                            pillIndex++
                        }
                        if (state.hasUnderline) {
                            SelectionMenuPill(
                                width = annotationPillWidth,
                                height = menuRowHeight,
                                reappearKey = reappearKey,
                                enterDelayMillis = pillIndex * SELECTION_PILL_STAGGER_MILLIS,
                                menuBg = menuBg,
                                glassBackdrop = glassBackdrop,
                                forceSolidSurface = forceSolidSurface
                            ) {
                                Row(
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 10.dp, vertical = SELECTION_MENU_ROW_VERTICAL_PADDING_DP.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SelectionAnnotationRow(
                                        currentColor = state.overlappingUnderlines.firstOrNull()?.color,
                                        underlineMode = noteUnderlineMode(state.overlappingUnderlines.firstOrNull()),
                                        removeLabel = stringResource(R.string.menu_remove_underline),
                                        menuText = menuText,
                                        dividerColor = dividerColor,
                                        onColorChange = onChangeUnderlineColor,
                                        onUnderlineStyleChange = onChangeUnderlineStyle,
                                        onExcerpt = onExcerpt.takeIf { SelectionMenuAction.EXCERPT in supportedActions && selectionMenuItems.isVisible(SelectionMenuAction.EXCERPT) },
                                        onRemove = onDeleteUnderline
                                    )
                                    MenuChip(stringResource(R.string.annotation_tags), menuText, onClick = onEditUnderlineTags)
                                }
                            }
                            pillIndex++
                        }
                        if (!showAnnotationActionsOnly) {
                            val menuHost = LocalLiquidGlassMenuHost.current
                            SelectionMenuPill(
                                width = normalPillWidth,
                                height = menuRowHeight,
                                reappearKey = reappearKey,
                                enterDelayMillis = pillIndex * SELECTION_PILL_STAGGER_MILLIS,
                                menuBg = menuBg,
                                glassBackdrop = glassBackdrop,
                                forceSolidSurface = forceSolidSurface,
                                hidden = vanished,
                                // 胶囊宽度跟随实际排下的内容，不再用估算宽度留空或挤压
                                wrapWidth = true,
                                // 整条胶囊都是展开菜单的锚点：展开时整条一起变形，而不只是「>」
                                modifier = if (moreMenuSpec != null) {
                                    Modifier.liquidGlassMenuAnchor(moreMenuId, cornerRadius = SELECTION_MENU_MIN_ROW_HEIGHT_DP.dp / 2)
                                } else Modifier
                            ) {
                                SelectionMenuInlineRow(
                                    items = actionItems,
                                    highlightIndex = visibleMenuActions.indexOf(SelectionMenuAction.HIGHLIGHT),
                                    onChooseHighlight = onChooseHighlight,
                                    menuText = menuText,
                                    dividerColor = dividerColor,
                                    showGear = hasAnnotationGear,
                                    onMenuSettings = onMenuSettings,
                                    onMore = { moreMenuSpec?.let { menuHost?.toggle(it) } },
                                    modifier = Modifier.padding(
                                        horizontal = 6.dp,
                                        vertical = SELECTION_MENU_ROW_VERTICAL_PADDING_DP.dp
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
    }
}

private data class ReplaceSelectionInfo(
    val selectedText: String,
    val chapterIndex: Int? = null,
    val charStart: Int? = null,
    val charEnd: Int? = null
)

@Composable
private fun ReaderReplaceInputSheet(
    visible: Boolean,
    glassBackdrop: Backdrop?,
    selection: ReplaceSelectionInfo?,
    viewModel: ReaderViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    ReplaceInputSheet(
        visible = visible,
        glassBackdrop = glassBackdrop,
        selectedText = selection?.selectedText.orEmpty(),
        canReplaceCurrent = selection?.let {
            it.chapterIndex != null && it.charStart != null && it.charEnd != null
        } == true,
        onReplaceAll = { replacement ->
            if (selection != null) {
                viewModel.replaceTxtText(
                    searchText = selection.selectedText,
                    replaceWith = replacement,
                    onResult = { replaced ->
                        Toast.makeText(context,
                            if (replaced) R.string.replace_success else R.string.replace_no_match,
                            Toast.LENGTH_SHORT).show()
                    }
                )
            }
        },
        onReplaceCurrent = { replacement ->
            if (selection?.chapterIndex != null && selection.charStart != null && selection.charEnd != null) {
                viewModel.replaceTxtRange(
                    chapterIndex = selection.chapterIndex,
                    start = selection.charStart,
                    endExclusive = selection.charEnd,
                    replaceWith = replacement,
                    onResult = { replaced ->
                        Toast.makeText(context,
                            if (replaced) R.string.replace_success else R.string.replace_failed,
                            Toast.LENGTH_SHORT).show()
                    }
                )
            }
        },
        onDismiss = onDismiss
    )
}

@Composable
private fun ReplaceInputSheet(
    visible: Boolean,
    requestClose: Boolean = false,
    glassBackdrop: Backdrop? = null,
    selectedText: String,
    canReplaceCurrent: Boolean,
    onReplaceAll: (String) -> Unit,
    onReplaceCurrent: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return

    var replacement by remember { mutableStateOf("") }
    val sheetOffset = remember { Animatable(1f) }
    var isClosing by remember { mutableStateOf(false) }
    val predictiveBackProgress = ConfigurableBottomSheetBackHandler { isClosing = true }

    LaunchedEffect(visible) {
        if (visible) {
            sheetOffset.snapTo(1f)
            sheetOffset.animateBottomSheetIn()
        }
    }

    LaunchedEffect(requestClose) {
        if (requestClose && !isClosing) isClosing = true
    }

    LaunchedEffect(isClosing) {
        if (isClosing) {
            sheetOffset.animateBottomSheetOut()
            onDismiss()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 遮罩
        Box(
            Modifier.fillMaxSize()
                .background(
                    AppColors.Scrim.copy(
                        alpha = 0.20f * (1f - sheetOffset.value.coerceIn(0f, 1f))
                    )
                )
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { isClosing = true }
        )

        // 底部弹出容器（自适应高度）；平板为居中卡片
        LiquidGlassSheetContainer(
            modifier = adaptiveSheetFrame()
                .materialBottomSheetMotion(sheetOffset.value, predictiveBackProgress),
            contentModifier = Modifier
                .imePadding()
                .navigationBarsPadding()
                .padding(24.dp),
            fallbackColor = AppColors.CardBg,
            shape = AppRoundedCornerShape(topStart = AppPresentation.SheetCorner, topEnd = AppPresentation.SheetCorner),
            backdrop = glassBackdrop
        ) {
            val replaceAccent = Color(0xFFFF6268)
            Column {
                // 标题栏
                AppSheetHeader(title = stringResource(R.string.menu_replace), onClose = { isClosing = true })

                Spacer(Modifier.height(18.dp))

                // 原文展示
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = stringResource(R.string.menu_replace),
                        modifier = Modifier.width(64.dp),
                        fontSize = AppType.Subhead,
                        color = AppColors.TextSecondary.copy(alpha = 0.72f)
                    )
                    Text(
                        text = selectedText,
                        modifier = Modifier.weight(1f),
                        fontSize = AppType.Body,
                        color = AppColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(18.dp))

                // 替换为输入框
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.replace_with_label),
                        modifier = Modifier.width(64.dp),
                        fontSize = AppType.Body,
                        fontWeight = FontWeight.Medium,
                        color = replaceAccent
                    )
                    LiquidGlassSurface(
                        controlEdge = true,
                        shape = AppRoundedCornerShape(26.dp),
                        fallbackColor = AppColors.BgGray,
                        contentScrimColor = AppColors.BgGray.copy(alpha = 0.22f),
                        transparencyOverride = 0.78f,
                        interactive = false,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = replacement,
                            onValueChange = { replacement = it },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp),
                            singleLine = true,
                            textStyle = TextStyle(
                                color = AppColors.TextPrimary,
                                fontSize = AppType.Body
                            ),
                            cursorBrush = SolidColor(replaceAccent),
                            decorationBox = { innerTextField ->
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (replacement.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.replace_input_hint),
                                            fontSize = AppType.Subhead,
                                            color = AppColors.TextSecondary.copy(alpha = 0.55f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                // 双确认按钮：替换全部（白）/ 替换本处（主题色）
                val replaceAllTextColor = Color(0xFF262626)
                Row(Modifier.fillMaxWidth()) {
                    LiquidGlassButton(
                        onClick = {
                            onReplaceAll(replacement)
                            isClosing = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        shape = AppRoundedCornerShape(26.dp),
                        tintedColor = Color.White,
                        prominentShadow = true,
                        contentColor = replaceAllTextColor
                    ) {
                        Text(
                            text = stringResource(R.string.replace_all),
                            fontSize = AppType.Body,
                            fontWeight = FontWeight.SemiBold,
                            color = replaceAllTextColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    LiquidGlassButton(
                        onClick = {
                            onReplaceCurrent(replacement)
                            isClosing = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        shape = AppRoundedCornerShape(26.dp),
                        tintedColor = AppColors.Accent,
                        prominentShadow = true,
                        contentColor = AppColors.OnAccent,
                        enabled = canReplaceCurrent
                    ) {
                        Text(
                            text = stringResource(R.string.replace_this),
                            fontSize = AppType.Body,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.OnAccent,
                            maxLines = 1,
                            softWrap = false,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuDivider(color: Color) {
    Box(
        modifier = Modifier
            .width(0.5.dp)
            .height(18.dp)
            .background(color)
    )
}

@Composable
private fun MenuChip(label: String, textColor: Color, onHold: (() -> Unit)? = null, onClick: () -> Unit) {
    val horizontalPadding = if (LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current) 14.dp else 16.dp
    // 字号与 SelectionMenuMetrics 的行高推算共用同一常量，避免菜单高度与文字脱节
    Text(
        text = label,
        fontSize = SELECTION_MENU_CHIP_FONT_SIZE_SP.sp,
        fontWeight = FontWeight.Medium,
        color = textColor,
        modifier = Modifier
            .clip(AppRoundedCornerShape(16.dp))
            .combinedClickable(indication = null, interactionSource = remember { MutableInteractionSource() },
                onLongClick = onHold, onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = SELECTION_MENU_CHIP_VERTICAL_PADDING_DP.dp)
    )
}

/** 独立胶囊菜单：自带入场动画，enterDelayMillis 用于多菜单级联依次弹出 */
@Composable
private fun SelectionMenuPill(
    width: Dp,
    height: Dp,
    reappearKey: Int,
    menuBg: Color,
    glassBackdrop: Backdrop?,
    forceSolidSurface: Boolean,
    enterDelayMillis: Long = 0L,
    /** Hidden after the expanded menu vanished, until the menu is shown again. */
    hidden: Boolean = false,
    /** Applied first, so a liquid menu anchor hands off the whole visible capsule. */
    modifier: Modifier = Modifier,
    /** Shrink to the content, using [width] only as the upper bound. */
    wrapWidth: Boolean = false,
    content: @Composable () -> Unit
) {
    val motionEnabled = LocalMotionEnabled.current
    val enter = remember(reappearKey) { Animatable(if (motionEnabled && enterDelayMillis > 0) 0f else 1f) }
    val pillShape = AppRoundedCornerShape(height / 2)
    LaunchedEffect(reappearKey, motionEnabled) {
        if (!motionEnabled) enter.snapTo(1f)
        else if (enter.value == 0f) {
            delay(delayMillis(enterDelayMillis))
            enter.animateTo(1f, spring(.80f, 370f))
        }
    }
    // A frosted veil (white on light pages, black on dark ones) keeps the page text behind
    // the capsule from competing with the menu labels.
    val veilAlpha = if (menuBg.luminance() < 0.5f) 0.5f else 0.6f
    val lowResolution by remember(reappearKey) { derivedStateOf { enter.value < .99f } }
    val sampling = com.kyant.backdrop.LocalBackdropSamplingScale
    androidx.compose.runtime.CompositionLocalProvider(
        sampling provides if (lowResolution && motionEnabled) VisualMotion.MovingGlassScale else sampling.current
    ) {
        LiquidGlassSurface(
            shape = pillShape,
            fallbackColor = menuBg,
            backdrop = glassBackdrop,
            contentScrimColor = menuBg.copy(alpha = veilAlpha),
            forceFallback = forceSolidSurface,
            modifier = modifier
                .then(if (wrapWidth) Modifier.widthIn(max = width) else Modifier.width(width))
                // 行高按系统字体缩放推导，避免大字体下 chip 文字被固定高度裁掉
                .heightIn(min = height)
                .graphicsLayer {
                    scaleX = .86f + .14f * enter.value
                    scaleY = .74f + .26f * enter.value
                    translationY = 8.dp.toPx() * (1f - enter.value)
                    alpha = if (hidden) 0f else enter.value.coerceIn(0f, 1f)
                    shape = pillShape
                    clip = false
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                }
                .selectionMenuOuterShadow(pillShape, dark = menuBg.luminance() < 0.5f),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

/**
 * 折叠横条：按 chip 的实测宽度决定放几个操作。全部放得下时不显示「>」（有标注时行尾放齿轮）；
 * 放不下时按用户顺序尽量多放，末尾放「>」，且至少保留一个操作。
 * 判断在布局阶段用真实测量完成，避免字体、字重或字形差异让最后一项被挤成竖排。
 */
@Composable
private fun SelectionMenuInlineRow(
    highlightIndex: Int,
    onChooseHighlight: (() -> Unit)?,
    items: List<Pair<String, () -> Unit>>,
    menuText: Color,
    dividerColor: Color,
    showGear: Boolean,
    onMenuSettings: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    Layout(
        modifier = modifier,
        content = {
            items.forEachIndexed { index, (label, action) ->
                MenuChip(label, menuText, if (index == highlightIndex) onChooseHighlight else null, action)
            }
            repeat((items.size - 1).coerceAtLeast(0)) { MenuDivider(dividerColor) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(SELECTION_MENU_MORE_GAP_DP.dp))
                SelectionMenuMoreButton(menuText = menuText, onClick = onMore)
            }
            if (showGear) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(6.dp))
                    MenuDivider(dividerColor)
                    Spacer(Modifier.width(4.dp))
                    SelectionMenuSettingsButton(menuText = menuText, onClick = onMenuSettings)
                }
            }
        }
    ) { measurables, constraints ->
        val loose = Constraints(maxHeight = constraints.maxHeight)
        val chips = measurables.subList(0, items.size).map { it.measure(loose) }
        val dividers = measurables.subList(items.size, items.size + (items.size - 1).coerceAtLeast(0))
            .map { it.measure(loose) }
        val more = measurables[items.size + dividers.size].measure(loose)
        val gear = if (showGear) measurables[items.size + dividers.size + 1].measure(loose) else null
        val available = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else Float.MAX_VALUE
        val chipWidths = chips.map { it.width.toFloat() }
        val dividerWidth = dividers.firstOrNull()?.width?.toFloat() ?: 0f
        val withGear = selectionMenuInlineLayout(
            chipWidths, dividerWidth, available,
            trailingDp = gear?.width?.toFloat() ?: 0f,
            moreButtonDp = more.width.toFloat(), moreGapDp = 0f
        )
        // 需要「>」时齿轮改放进展开菜单，横条腾出位置给操作。
        val fit = if (withGear.showsMore && gear != null) {
            selectionMenuInlineLayout(chipWidths, dividerWidth, available, moreButtonDp = more.width.toFloat(), moreGapDp = 0f)
        } else withGear
        val trailing = when {
            fit.showsMore -> more
            else -> gear
        }
        val shown = chips.take(fit.inlineCount)
        val height = (shown.map { it.height } + listOfNotNull(trailing?.height) + dividers.take(fit.inlineCount - 1).map { it.height })
            .maxOrNull() ?: 0
        val width = kotlin.math.ceil(fit.contentWidthDp).toInt().coerceIn(constraints.minWidth, constraints.maxWidth)
        layout(width, height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var x = 0
            shown.forEachIndexed { index, chip ->
                if (index > 0) {
                    val divider = dividers[index - 1]
                    divider.placeRelative(x, (height - divider.height) / 2)
                    x += divider.width
                }
                chip.placeRelative(x, (height - chip.height) / 2)
                x += chip.width
            }
            trailing?.placeRelative(x, (height - trailing.height) / 2)
        }
    }
}

/** 折叠横条末尾的「>」：点开后整条胶囊变形成竖向菜单 */
@Composable
private fun SelectionMenuMoreButton(
    menuText: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(SELECTION_MENU_MORE_BUTTON_DP.dp)
            .clip(CircleShape)
            .background(menuText.copy(alpha = 0.08f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            directionalIcon(AppIcons.CaretRight, AppIcons.CaretLeft),
            contentDescription = stringResource(R.string.more_options),
            tint = menuText.copy(alpha = 0.85f),
            modifier = Modifier.size(16.dp)
        )
    }
}

/** 标注行：改色色点 + 移除高亮/划线文字按钮 */
@Composable
internal fun SelectionAnnotationRow(
    currentColor: String?,
    underlineMode: Int? = null,
    removeLabel: String,
    menuText: Color,
    dividerColor: Color,
    onColorChange: (Int) -> Unit,
    onUnderlineStyleChange: (Int) -> Unit = {},
    /** Null leaves the excerpt chip out of the row. */
    onExcerpt: (() -> Unit)?,
    onRemove: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (underlineMode != null) {
            listOf(HighlightRule.UNDERLINE_STRAIGHT, HighlightRule.UNDERLINE_DOUBLE,
                HighlightRule.UNDERLINE_WAVE, HighlightRule.UNDERLINE_DASHED).forEach { mode ->
                UnderlineStyleButton(mode, underlineMode == mode, menuText) {
                    onUnderlineStyleChange(mode)
                }
                Spacer(Modifier.width(4.dp))
            }
            Spacer(Modifier.width(8.dp))
            MenuDivider(dividerColor)
            Spacer(Modifier.width(8.dp))
        }
        HighlightSwatches(readerHighlightSlotForColor(currentColor), menuText, onColorChange)
        Spacer(Modifier.width(6.dp))
        MenuDivider(dividerColor)
        Spacer(Modifier.width(6.dp))
        onExcerpt?.let { excerpt ->
            MenuChip(stringResource(R.string.excerpt_title), menuText, onClick = excerpt)
            MenuDivider(dividerColor)
        }
        MenuChip(removeLabel, menuText, onClick = onRemove)
    }
}

@Composable
internal fun UnderlineStyleButton(
    mode: Int,
    selected: Boolean,
    color: Color,
    targetSize: androidx.compose.ui.unit.Dp = 26.dp,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(targetSize)
            .then(if (selected) Modifier.border(1.5.dp, color, AppRoundedCornerShape(6.dp)) else Modifier)
            .clip(AppRoundedCornerShape(6.dp))
            .semantics {
                contentDescription = when (mode) {
                    HighlightRule.UNDERLINE_STRAIGHT -> "Straight underline"
                    HighlightRule.UNDERLINE_DOUBLE -> "Double underline"
                    HighlightRule.UNDERLINE_DASHED -> "Dashed underline"
                    else -> "Wavy underline"
                }
                this.selected = selected
            }
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(width = 17.dp, height = 12.dp)) {
            val stroke = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
            if (mode == HighlightRule.UNDERLINE_STRAIGHT || mode == HighlightRule.UNDERLINE_DOUBLE) {
                drawLine(color, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), stroke.width, StrokeCap.Round)
                if (mode == HighlightRule.UNDERLINE_DOUBLE) {
                    drawLine(color, Offset(0f, size.height / 2f + 3.dp.toPx()),
                        Offset(size.width, size.height / 2f + 3.dp.toPx()), stroke.width, StrokeCap.Round)
                }
            } else if (mode == HighlightRule.UNDERLINE_DASHED) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, size.height / 2f)
                    lineTo(size.width, size.height / 2f)
                }
                drawPath(path, color, style = Stroke(width = stroke.width,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
            } else {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, size.height / 2f)
                    cubicTo(size.width * .2f, 0f, size.width * .3f, size.height, size.width * .5f, size.height / 2f)
                    cubicTo(size.width * .7f, 0f, size.width * .8f, size.height, size.width, size.height / 2f)
                }
                drawPath(path, color, style = stroke)
            }
        }
    }
}

/** 普通行行尾的浮动菜单设置齿轮入口 */
@Composable
private fun SelectionMenuSettingsButton(
    menuText: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            AppIcons.Gear,
            contentDescription = stringResource(R.string.menu_settings),
            tint = menuText.copy(alpha = 0.5f),
            modifier = Modifier.size(16.dp)
        )
    }
}

// ── 笔记输入弹窗 ──

private fun toggleReaderBookmark(
    state: ReaderUiState,
    bookmarks: List<com.huangder.lumibooks.domain.model.Bookmark>,
    readView: ReadView?,
    isBookLayout: Boolean,
    isContinuousScrollMode: Boolean,
    viewModel: ReaderViewModel,
    context: Context,
    showToast: Boolean,
    onAdded: (String?) -> Unit
) {
    val characterOffset = when {
        isBookLayout -> null
        isContinuousScrollMode -> 0
        else -> readView?.getCurrentPageStartCharacterOffset()
    }
    val existing = bookmarks.firstOrNull { bookmark ->
        bookmark.chapterIndex == state.currentChapterIndex &&
            ((characterOffset != null && bookmark.characterOffset == characterOffset) ||
                (bookmark.characterOffset == null && bookmark.position.toInt() == state.currentPageIndex))
    }
    if (existing != null) {
        viewModel.deleteBookmark(existing)
        if (showToast) Toast.makeText(context, R.string.bookmark_removed_toast, Toast.LENGTH_SHORT).show()
    } else {
        val addedId = viewModel.addBookmark(
            characterOffset = characterOffset,
            title = if (isBookLayout) null else readView?.getCurrentPageBookmarkTitle()
        )
        onAdded(addedId)
        if (showToast) Toast.makeText(context, R.string.bookmark_added_toast, Toast.LENGTH_SHORT).show()
    }
}

@Composable
internal fun ReaderBookmarkRemarkSheet(
    bookmarkId: String?,
    text: String,
    tags: List<String> = emptyList(),
    availableTags: List<String> = emptyList(),
    onTagsChange: (List<String>) -> Unit = {},
    onCreateTag: (suspend (String) -> Unit)? = null,
    backdrop: Backdrop? = null,
    keepReaderViewport: Boolean = false,
    onTextChange: (String) -> Unit,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    NoteInputSheet(
        visible = bookmarkId != null,
        glassBackdrop = backdrop,
        keepReaderViewport = keepReaderViewport,
        initialText = text,
        onTextChange = onTextChange,
        tags = tags,
        availableTags = availableTags,
        onTagsChange = onTagsChange,
        onCreateTag = onCreateTag,
        onConfirm = { bookmarkId?.let { onConfirm(it, text) } },
        onDismiss = onDismiss,
        title = stringResource(R.string.bookmark_remark_title),
        placeholder = stringResource(R.string.bookmark_remark_placeholder),
        footer = stringResource(R.string.bookmark_remark_setting_hint)
    )
}

@Composable
internal fun NoteInputSheet(
    visible: Boolean,
    requestClose: Boolean = false,
    glassBackdrop: Backdrop? = null,
    keepReaderViewport: Boolean = false,
    initialText: String,
    onTextChange: (String) -> Unit,
    tags: List<String> = emptyList(),
    availableTags: List<String> = emptyList(),
    onTagsChange: (List<String>) -> Unit = {},
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String? = null,
    placeholder: String? = null,
    footer: String? = null,
    onCreateTag: (suspend (String) -> Unit)? = null,
    editedNote: com.huangder.lumibooks.domain.model.Note? = null,
    saveDraft: (suspend (NoteDraft) -> Unit)? = null
) {
    if (!visible) return

    var windowCloseRequested by remember { mutableStateOf(false) }
    val sheetContent: @Composable () -> Unit = {
        NoteInputSheetContent(
            editedNote = editedNote, saveDraft = saveDraft,
            requestClose = requestClose || windowCloseRequested,
            glassBackdrop = glassBackdrop,
            forceSolid = keepReaderViewport && glassBackdrop == null,
            initialText = initialText,
            onTextChange = onTextChange,
            tags = tags,
            availableTags = availableTags,
            onTagsChange = onTagsChange,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
            title = title,
            placeholder = placeholder,
            footer = footer,
            onCreateTag = onCreateTag
        )
    }
    if (keepReaderViewport) {
        ReaderNoteWindow(onDismissRequest = { windowCloseRequested = true }) {
            sheetContent()
        }
    } else {
        sheetContent()
    }
}

@Composable
private fun NoteInputSheetContent(
    editedNote: com.huangder.lumibooks.domain.model.Note?,
    saveDraft: (suspend (NoteDraft) -> Unit)?,
    requestClose: Boolean,
    glassBackdrop: Backdrop?,
    forceSolid: Boolean,
    initialText: String,
    onTextChange: (String) -> Unit,
    tags: List<String>,
    availableTags: List<String>,
    onTagsChange: (List<String>) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String?,
    placeholder: String?,
    footer: String?,
    onCreateTag: (suspend (String) -> Unit)?
) {
    com.huangder.lumibooks.ui.components.ReconcileAnnotationTagDraft(tags, onTagsChange)
    val sheetOffset = remember { Animatable(1f) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var isClosing by remember { mutableStateOf(false) }
    var showTagSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val draft = remember { saveDraft?.let { NoteDraft(context.applicationContext, editedNote) } }
    DisposableEffect(draft) { onDispose { draft?.discard() } }
    val predictiveBackProgress = ConfigurableBottomSheetBackHandler {
        if (draft?.expanded == true) draft.expanded = false else if (draft?.busy != true) isClosing = true
    }

    LaunchedEffect(Unit) {
        sheetOffset.snapTo(1f)
        sheetOffset.animateBottomSheetIn()
        focusRequester.requestFocus()
        keyboard?.show()
    }

    LaunchedEffect(requestClose, draft?.busy) {
        if (requestClose && !isClosing && draft?.busy != true) isClosing = true
    }

    LaunchedEffect(isClosing) {
        if (isClosing) {
            sheetOffset.animateBottomSheetOut()
            keyboard?.hide()
            onDismiss()
        }
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        Box(
            Modifier.fillMaxSize()
                .background(
                    AppColors.Scrim.copy(
                        alpha = 0.20f * (1f - sheetOffset.value.coerceIn(0f, 1f))
                    )
                )
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { if (draft?.busy != true) isClosing = true }
        )

        LiquidGlassSheetContainer(
            modifier = adaptiveSheetFrame(heightFraction = if (draft == null) 0.9f else null,
                maxHeight = if (draft != null) 560.dp else 420.dp, maxWidth = 600.dp)
                .materialBottomSheetMotion(
                    entryOffset = sheetOffset.value,
                    predictiveBackProgress = predictiveBackProgress
                ),
            contentModifier = Modifier
                .navigationBarsPadding()
                .padding(AppSpace.lg),
            fallbackColor = AppColors.CardBg,
            shape = AppRoundedCornerShape(topStart = AppPresentation.SheetCorner, topEnd = AppPresentation.SheetCorner),
            backdrop = glassBackdrop,
            forceFallback = forceSolid
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    LiquidGlassIconButton(
                        imageVector = AppIcons.X,
                        contentDescription = stringResource(R.string.cancel),
                        onClick = { if (draft?.busy != true) isClosing = true },
                        size = 44.dp,
                        iconSize = 20.dp,
                        contentColor = AppColors.TextPrimary,
                        normalContainerColor = AppColors.BgGray
                    )
                    Text(title ?: stringResource(R.string.reader_notes), fontSize = AppType.Section, fontWeight = FontWeight.Bold, fontFamily = resolveAppFontFamily(KaiTi), color = AppColors.TextPrimary, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                    LiquidGlassIconButton(
                        imageVector = AppIcons.Check,
                        contentDescription = stringResource(R.string.confirm),
                        onClick = {
                            if (draft != null && saveDraft != null) {
                                draft.run(scope) {
                                    draft.commit(saveDraft)
                                    onConfirm()
                                    isClosing = true
                                }
                            } else {
                                onConfirm()
                                isClosing = true
                            }
                        },
                        size = 44.dp,
                        iconSize = 20.dp,
                        contentColor = AppColors.OnAccent,
                        normalContainerColor = AppColors.Accent,
                        liquidContainerColor = AppColors.Accent,
                        liquidScrimColor = AppColors.Accent.copy(alpha = 0.72f)
                    )
                }

                Spacer(Modifier.height(AppSpace.md))

                Column(Modifier.weight(1f, fill = draft == null).verticalScroll(rememberScrollState())) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = initialText,
                        enabled = draft?.busy != true,
                        onValueChange = onTextChange,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = AppType.BodySmall, color = AppColors.TextPrimary),
                        cursorBrush = SolidColor(AppColors.Accent),
                        decorationBox = { inner -> Box {
                            if (initialText.isEmpty()) Text(placeholder ?: stringResource(R.string.note_input_placeholder), fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
                            inner()
                        } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 200.dp)
                            .clip(AppRoundedCornerShape(12.dp)).background(AppColors.BgGray)
                            .padding(14.dp).onFocusChanged { if (it.isFocused) draft?.expanded = false }
                            .focusRequester(focusRequester),
                        maxLines = 10
                    )
                    if (draft != null) NotePhotoStrip(draft.photos, draft)
                    AnnotationTagChips(tags, onEdit = if (draft != null) null else { { keyboard?.hide(); showTagSheet = true } }, modifier = Modifier.padding(top = 8.dp), bleedStart = AppSpace.lg)
                    if (footer != null) {
                        Spacer(Modifier.height(12.dp))
                        Text(footer, fontSize = AppType.Caption, color = AppColors.TextSecondary)
                    }
                }
                if (draft != null) {
                    if (draft.busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth(), color = AppColors.Accent)
                    NoteTools(draft, forceSolid) { showTagSheet = true }
                }
            }
        }
        if (showTagSheet) {
            AnnotationTagSheet(
                selected = tags,
                onCreate = onCreateTag,
                backdrop = glassBackdrop,
                available = availableTags,
                onSave = { onTagsChange(it) },
                onDismiss = { showTagSheet = false }
            )
        }
    }
}

// ── 笔记/高亮列表弹窗（Page5 设计规范）──

// 设计规范颜色
private val AccentColor: Color @Composable get() = AppColors.Accent
private val HighlightYellow = Color(0xFFFFEB3B)
private val HighlightBg = Color(0xFFFFFBF0)
private val LightTextSecondary: Color @Composable get() = AppColors.TextSecondary
private val LightBgGray: Color @Composable get() = AppColors.BgGray
private val LightCardBg: Color @Composable get() = AppColors.CardBg

@Composable
internal fun NotesListSheet(
    visible: Boolean,
    requestClose: Boolean = false,
    glassBackdrop: Backdrop? = null,
    forceSolid: Boolean = false,
    notes: List<com.huangder.lumibooks.domain.model.Note>,
    onNoteClick: (com.huangder.lumibooks.domain.model.Note) -> Unit,
    onShareNote: (com.huangder.lumibooks.domain.model.Note) -> Unit,
    onEditTags: (com.huangder.lumibooks.domain.model.Note) -> Unit,
    onDeleteNote: (com.huangder.lumibooks.domain.model.Note) -> Unit,
    onDismiss: () -> Unit,
    usePageLabels: Boolean = false
) {
    if (!visible) return

    val sheetOffset = remember { Animatable(1f) }

    LaunchedEffect(visible) {
        if (visible) {
            sheetOffset.snapTo(1f)
            sheetOffset.animateBottomSheetIn()
        }
    }

    var isClosing by remember { mutableStateOf(false) }
    var pendingJumpNote by remember { mutableStateOf<com.huangder.lumibooks.domain.model.Note?>(null) }
    val predictiveBackProgress = ConfigurableBottomSheetBackHandler { isClosing = true }

    // 监听 requestClose 状态，触发动画关闭
    LaunchedEffect(requestClose) {
        if (requestClose && !isClosing) {
            isClosing = true
        }
    }

    LaunchedEffect(isClosing) {
        if (isClosing) {
            sheetOffset.animateBottomSheetOut()
            pendingJumpNote?.let { onNoteClick(it) }
            pendingJumpNote = null
            onDismiss()
        }
    }

    var activeTag by remember { mutableStateOf("highlight") }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var selectedColor by remember { mutableStateOf<String?>(null) }
    var selectedLine by remember { mutableStateOf<Int?>(null) }
    val markFilter = ReadingMarkFilter(selectedTag, selectedColor, selectedLine)
    val compactHeight = LocalConfiguration.current.screenHeightDp < 480
    val tabHeight = (40f * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)).dp
    val highlights = notes.filter { !it.isNoteEntry && it.type != "underline" }
    val underlines = notes.filter { !it.isNoteEntry && it.type == "underline" }
    val noteList = notes.filter { it.isNoteEntry }
    // 追踪是否有笔记项处于"已滑开"状态，点空白处时先关闭滑开项而非关闭整个弹窗
    var anyItemRevealed by remember { mutableStateOf(false) }
    var resetRevealedKey by remember { mutableStateOf(0) }

    com.huangder.lumibooks.ui.components.LiquidGlassMenuHost(Modifier.fillMaxSize(), backdrop = glassBackdrop) {
        // 遮罩层：有滑开项时先关闭滑开项，否则关闭整个弹窗
        Box(
            Modifier.fillMaxSize()
                .background(
                    AppColors.Scrim.copy(
                        alpha = 0.20f * (1f - sheetOffset.value.coerceIn(0f, 1f))
                    )
                )
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                    if (anyItemRevealed) resetRevealedKey = resetRevealedKey + 1 else isClosing = true
                }
        )

        // Leave space for tags and filters; use almost all available height in landscape.
        LiquidGlassColumnSheetContainer(
            modifier = adaptiveSheetFrame(heightFraction = if (compactHeight) 0.94f else 0.82f)
                .materialBottomSheetMotion(sheetOffset.value, predictiveBackProgress),
            contentModifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(start = 20.dp, top = if (compactHeight) 12.dp else 20.dp, end = 20.dp),
            fallbackColor = LightCardBg,
            shape = AppRoundedCornerShape(topStart = AppPresentation.SheetCorner, topEnd = AppPresentation.SheetCorner),
            backdrop = glassBackdrop,
            forceFallback = forceSolid
        ) {
            // 标题栏
            AppSheetHeader(title = stringResource(R.string.highlights_notes_title), onClose = { isClosing = true })

            Spacer(Modifier.height(if (compactHeight) 8.dp else 12.dp))

            // Tab 切换器（平滑动画）
            HighlightNoteTabSwitcher(
                activeTag = activeTag,
                onTagChange = { activeTag = it; selectedColor = null; selectedLine = null },
                height = tabHeight
            )
            val unfilteredItems = when (activeTag) {
                "highlight" -> highlights
                "underline" -> underlines
                else -> noteList
            }
            AnnotationListFilters(
                tags = notes.flatMap { it.tags }.distinct().sorted(),
                selectedTag = selectedTag, onTagSelected = { selectedTag = it },
                colors = if (activeTag == "note") emptyList() else unfilteredItems.map { it.color }.distinct(),
                selectedColor = selectedColor, onColorSelected = { selectedColor = it },
                selectedLine = selectedLine, onLineSelected = { selectedLine = it },
                showLines = activeTag == "underline"
            )

            // 列表
            val items = unfilteredItems.filter(markFilter::matches)
            if (items.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(
                            when (activeTag) {
                                "highlight" -> R.string.no_highlights
                                "underline" -> R.string.no_underlines
                                else -> R.string.no_notes
                            }
                        ),
                        fontSize = AppType.BodySmall,
                        color = LightTextSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(items.size, key = { items[it].id }) { idx ->
                        val item = items[idx]
                        HighlightNoteItem(
                            item = item,
                            usePageLabels = usePageLabels,
                            onClick = {
                                pendingJumpNote = item
                                isClosing = true
                            },
                            onShare = { onShareNote(item) },
                            onDelete = { onDeleteNote(item) },
                            onEditTags = { onEditTags(item) },
                            resetRevealedKey = resetRevealedKey,
                            onRevealedChanged = { revealed -> anyItemRevealed = revealed },
                            modifier = Modifier.animateItem(
                                fadeInSpec = spring(stiffness = 400f),
                                placementSpec = spring(stiffness = 400f, visibilityThreshold = IntOffset(1, 1)),
                                fadeOutSpec = spring(stiffness = 400f)
                            )
                        )
                        if (idx < items.size - 1) {
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HighlightNoteTabSwitcher(
    activeTag: String,
    onTagChange: (String) -> Unit,
    height: androidx.compose.ui.unit.Dp = 40.dp
) {
    val tabs = listOf(
        "highlight" to R.string.tab_highlight,
        "underline" to R.string.tab_underline,
        "note" to R.string.tab_note
    )
    if (LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current) {
        val selectedIndex = tabs.indexOfFirst { it.first == activeTag }.coerceAtLeast(0)
        LiquidGlassSegmentedControl(
            itemCount = tabs.size,
            selectedIndex = selectedIndex,
            onSelected = { onTagChange(tabs[it].first) },
            modifier = Modifier.fillMaxWidth(),
            trackHeight = height,
            trackPadding = 2.dp
        ) { index, isSelected ->
            Text(
                text = stringResource(tabs[index].second),
                fontSize = AppType.BodySmall,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) AppColors.TextPrimary.copy(alpha = 0.86f) else LightTextSecondary
            )
        }
        return
    }

    // 动画：白色背景指示器的位置（0=高亮，1=划线，2=笔记）
    val tabIndex = when (activeTag) {
        "highlight" -> 0f
        "underline" -> 1f
        else -> 2f
    }
    val indicatorProgress by animateFloatAsState(
        targetValue = tabIndex,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "tabIndicator"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(AppRoundedCornerShape(20.dp))
            .background(LightBgGray)
            .padding(2.dp)
    ) {
        val tabCount = tabs.size
        val tabWidth = maxWidth / tabCount
        val indicatorOffset = tabWidth * indicatorProgress

        // 白色背景指示器（平滑移动）
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(tabWidth)
                .offset(x = indicatorOffset)
                .clip(AppRoundedCornerShape(18.dp))
                .background(AppColors.CardBg)
        )

        // Tab 文字
        Row(Modifier.fillMaxSize()) {
            tabs.forEach { (tag, labelRes) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onTagChange(tag) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(labelRes),
                        fontSize = AppType.BodySmall,
                        fontWeight = if (activeTag == tag) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (activeTag == tag) AppColors.TextPrimary else LightTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
internal fun HighlightNoteItem(
    item: com.huangder.lumibooks.domain.model.Note,
    onShare: () -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onEditTags: () -> Unit,
    resetRevealedKey: Int = 0,
    onRevealedChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    usePageLabels: Boolean = false
) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    var revealed by remember(item.id) { mutableStateOf(false) }
    val motionEnabled = LocalMotionEnabled.current
    // 从 note.color 解析高亮颜色，生成浅色背景版本
    val activePalette = ReaderHighlightPalette
    val highlightColor = remember(item.color, activePalette) {
        try {
            Color(android.graphics.Color.parseColor(resolveReaderHighlightColor(item.color)))
        } catch (_: Exception) {
            Color(0xFFFFEB3B)
        }
    }
    SwipeRevealItem(
        onShare = onShare,
        onEditTags = onEditTags,
        onDelete = onDelete,
        onClick = { expanded = !expanded },
        resetRevealedKey = resetRevealedKey,
        onRevealedChanged = {
            revealed = it
            onRevealedChanged(it)
        },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .then(
                    if (motionEnabled) Modifier.animateContentSize(
                        animationSpec = spring(stiffness = 400f, visibilityThreshold = IntSize(1, 1))
                    ) else Modifier
                )
                .clip(AppRoundedCornerShape(12.dp))
                .lumiCardSurface(shape = AppRoundedCornerShape(12.dp), showOutline = false)
                .border(1.dp, AppColors.TextSecondary.copy(alpha = 0.24f), AppRoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            // 左侧高亮色竖条
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(AppRoundedCornerShape(2.dp))
                    .background(highlightColor)
            )

            Spacer(Modifier.width(12.dp))

            // 内容
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (expanded) item.selectedText else item.selectedText.replace('\n', ' '),
                    fontSize = AppType.BodySmall,
                    color = AppColors.TextPrimary,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis
                )
                NotePhotoStrip(item.photos)
                if (item.note.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        item.note,
                        fontSize = AppType.Footnote,
                        color = LightTextSecondary,
                        maxLines = if (expanded) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.isStale) Text(stringResource(R.string.markdown_original_changed), fontSize = AppType.Caption, color = AccentColor)
                AnnotationTagChips(item.tags, modifier = Modifier.padding(top = 6.dp), bleedEnd = 16.dp)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    // Keep navigation available while the card itself expands in place.
                    Text(
                        stringResource(if (usePageLabels) R.string.pdf_page_number else R.string.reader_chapter_fallback,
                            item.chapterIndex + 1),
                        fontSize = AppType.Caption,
                        color = AccentColor,
                        modifier = Modifier.clickable(enabled = !revealed, onClick = onClick)
                            .padding(vertical = 6.dp)
                    )
                    Text(
                        java.text.SimpleDateFormat("MM/dd", java.util.Locale.getDefault()).format(java.util.Date(item.createdAt)),
                        fontSize = AppType.Caption,
                        color = AccentColor
                    )
                }
            }
        }
    }
}

private fun parseNoteColor(colorString: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(colorString))
    } catch (_: IllegalArgumentException) {
        Color(0xFFEBB700)
    }
}

// ── 选择手柄 Composable ──

/**
 * 文本选择手柄（圆形，深红棕色 + 白色边框）。
 * 在 Compose 层渲染，通过 [ReadView.moveSelectionHandle] 驱动选择范围变更。
 */
@Composable
private fun SelectionHandle(
    centerX: Float,
    centerY: Float,
    handleColor: Color = Color(0xFF6C231D),
    onDrag: (newCenterX: Float, newCenterY: Float) -> Unit,
    onDragEnd: () -> Unit = {}
) {
    val density = LocalDensity.current
    val handleSizeDp = 24.dp
    val handleRadiusPx = with(density) { handleSizeDp.toPx() / 2f }

    // 🔥 确保 pointerInput 内部捕获最新的值（避免 recompose 后使用旧 lambda）
    val currentCenterX by rememberUpdatedState(centerX)
    val currentCenterY by rememberUpdatedState(centerY)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    Box(
        Modifier
            .offset {
                IntOffset(
                    (currentCenterX - handleRadiusPx).toInt(),
                    (currentCenterY - handleRadiusPx).toInt()
                )
            }
            .size(handleSizeDp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { currentOnDragEnd() },
                    onDragCancel = { },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentOnDrag(
                            currentCenterX + dragAmount.x,
                            currentCenterY + dragAmount.y
                        )
                    }
                )
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension / 2f
            drawCircle(handleColor, r, Offset(cx, cy))
            drawCircle(Color.White, r, Offset(cx, cy), style = Stroke(3.dp.toPx()))
        }
    }
}

/**
 * Canvas 引擎（阅读器排版）的注释气泡（同窗口覆盖层，非 Popup 窗口）：
 * - 避免独立窗口首帧定位造成的闪现；
 * - 与阅读内容同一坐标空间，液态玻璃折射的正是气泡正下方的内容。
 * 锚定在注释链接的点击位置附近，点击外部关闭，正文过长时内部滚动。
 * 进出动画遵循动效规范（进入 180ms Decelerate / 退出 140ms Accelerate），
 * 阴影保持大羽化但有足够对比度以分辨气泡边缘。
 */
@Composable
internal fun ReaderFootnoteBubbleOverlay(
    footnote: ReaderFootnoteBubble,
    progress: Float,
    rootWindowPosition: Offset,
    rootSize: IntSize,
    isLiquidGlass: Boolean,
    glassBackdrop: Backdrop?,
    backgroundColor: Color,
    contentColor: Color,
    fontSizeSp: Float,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    val anchorX = footnote.anchorWindowX - rootWindowPosition.x
    val anchorY = footnote.anchorWindowY - rootWindowPosition.y
    // 首帧用估算尺寸占位，测量后（onSizeChanged）按真实尺寸重新定位
    var bubbleSize by remember { mutableStateOf(IntSize(320, 180)) }
    val gapPx = with(density) { 14.dp.toPx() }
    val edgePx = with(density) { 10.dp.toPx() }
    val maxWidthPx = minOf((rootSize.width * 0.84f).toInt(), with(density) { 300.dp.roundToPx() })
        .coerceAtLeast(200)
    val maxHeightPx = (rootSize.height * 0.4f).toInt().coerceAtLeast(200)
    val maxWidthDp = with(density) { maxWidthPx.toDp() }
    val maxHeightDp = with(density) { maxHeightPx.toDp() }
    val bubbleShape = AppRoundedCornerShape(16.dp)

    val bubbleWidth = bubbleSize.width.coerceIn(200, maxWidthPx)
    val left = (anchorX - bubbleWidth / 2f)
        .roundToInt()
        .coerceIn(edgePx.roundToInt(), (rootSize.width - bubbleWidth - edgePx).roundToInt())
    val placeBelow = anchorY < rootSize.height / 2f
    val top = if (placeBelow) {
        (anchorY + gapPx).roundToInt()
    } else {
        (anchorY - gapPx - bubbleSize.height).roundToInt()
    }.coerceIn(edgePx.roundToInt(), (rootSize.height - bubbleSize.height - edgePx).roundToInt().coerceAtLeast(0))

    Box(modifier = Modifier.fillMaxSize()) {
        // 点击气泡外任意处关闭
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                }
        )
        Box(
            modifier = Modifier
                .offset { IntOffset(left, top) }
                // 真实尺寸测得前保持透明，避免用估算尺寸定位导致的首帧位置闪跳
                .graphicsLayer {
                    alpha = progress
                    val scale = 0.96f + 0.04f * progress
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            val sizeModifier = Modifier.onSizeChanged { bubbleSize = it }
            if (isLiquidGlass) {
                LiquidGlassSurface(
                    shape = bubbleShape,
                    fallbackColor = backgroundColor,
                    modifier = sizeModifier
                        .widthIn(min = 200.dp, max = maxWidthDp)
                        .heightIn(max = maxHeightDp),
                    backdrop = glassBackdrop,
                    contentScrimColor = backgroundColor.copy(alpha = 0.52f)
                ) {
                    FootnoteBubbleText(
                        footnote = footnote,
                        contentColor = contentColor,
                        fontSizeSp = fontSizeSp
                    )
                }
            } else {
                Surface(
                    shape = bubbleShape,
                    color = backgroundColor,
                    tonalElevation = 0.dp,
                    border = BorderStroke(1.dp, contentColor.copy(alpha = 0.16f)),
                    modifier = sizeModifier
                        .shadow(
                            elevation = 20.dp,
                            shape = bubbleShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.14f),
                            spotColor = Color.Black.copy(alpha = 0.20f)
                        )
                        .widthIn(min = 200.dp, max = maxWidthDp)
                        .heightIn(max = maxHeightDp)
                ) {
                    FootnoteBubbleText(
                        footnote = footnote,
                        contentColor = contentColor,
                        fontSizeSp = fontSizeSp
                    )
                }
            }
        }
    }
}

private const val READER_CONTENT_LOADING_TAG = "reader_content_loading"
private const val READER_CONTENT_READY_TAG = "reader_content_ready"
private const val BOOKMARK_REMOVE_DRAG_RATIO = 0.35f

@Composable
private fun FootnoteBubbleText(
    footnote: ReaderFootnoteBubble,
    contentColor: Color,
    fontSizeSp: Float
) {
    // Keep notes readable even when the book uses a small reading font.
    val noteFontSize = (fontSizeSp * 0.92f).coerceAtLeast(16f)
    if (footnote.entries.isNotEmpty()) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            footnote.entries.forEach { entry ->
                if (entry.note.isNotBlank()) Text(entry.note, color = contentColor,
                    fontSize = noteFontSize.sp, lineHeight = (noteFontSize * 1.7f).sp)
                NotePhotoStrip(entry.photos)
                AnnotationTagChips(entry.tags)
            }
        }
        return
    }
    Text(
        text = footnote.text,
        color = contentColor,
        fontSize = noteFontSize.sp,
        lineHeight = (noteFontSize * 1.7f).sp,
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp)
    )
}

// Keep window/lifecycle effects in a separate Compose group: ReaderScreen is near the JVM method size limit.
@Composable
private fun rememberReaderWindowLifecycle(
    uiState: ReaderUiState,
    viewModel: ReaderViewModel,
    readViewRef: androidx.compose.runtime.MutableState<ReadView?>
): () -> Unit {
    val context = LocalContext.current
    val activity = context as? MainActivity
    // 亮度控制：保存系统原始亮度，退出时恢复
    val window = (context as? android.app.Activity)?.window
    val savedBrightness = remember { mutableFloatStateOf(-1f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val screenTimeout = remember(context) {
        ReaderScreenTimeout(
            readTimeoutMs = {
                runCatching {
                    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
                }.getOrNull()
            },
            writeTimeoutMs = { timeoutMs ->
                runCatching {
                    Settings.System.canWrite(context) && Settings.System.putInt(
                        context.contentResolver,
                        Settings.System.SCREEN_OFF_TIMEOUT,
                        timeoutMs
                    )
                }.getOrDefault(false)
            }
        )
    }
    var screenSleepApplyToken by remember { mutableIntStateOf(0) }
    var hasRequestedWriteSettings by remember { mutableStateOf(false) }
    val screenSleepTimeoutSecondsState = rememberUpdatedState(uiState.screenSleepTimeoutSeconds)
    val writeSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        screenSleepApplyToken += 1
        if (!Settings.System.canWrite(context) &&
            screenSleepTimeoutSecondsState.value != DataStoreManager.SCREEN_SLEEP_TIMEOUT_FOLLOW_SYSTEM
        ) {
            Toast.makeText(
                context,
                R.string.screen_sleep_timeout_permission_required,
                Toast.LENGTH_LONG
            ).show()
        }
    }
    val requestWriteSettingsPermission: () -> Unit = {
        hasRequestedWriteSettings = true
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
        runCatching {
            writeSettingsLauncher.launch(intent)
        }.onFailure {
            Toast.makeText(
                context,
                R.string.screen_sleep_timeout_permission_required,
                Toast.LENGTH_LONG
            ).show()
        }
    }
    LaunchedEffect(uiState.screenSleepTimeoutSeconds) {
        if (uiState.screenSleepTimeoutSeconds != DataStoreManager.SCREEN_SLEEP_TIMEOUT_FOLLOW_SYSTEM &&
            !Settings.System.canWrite(context) &&
            !hasRequestedWriteSettings
        ) {
            requestWriteSettingsPermission()
        }
    }

    DisposableEffect(Unit) {
        activity?.isInReaderScreen = true
        // 保存系统原始亮度
        savedBrightness.floatValue = window?.attributes?.screenBrightness ?: -1f
        onDispose {
            activity?.isInReaderScreen = false
            window?.decorView?.keepScreenOn = false
            readViewRef.value?.preloadForExit()  // 退出前预缓存当前章节 layout，供重入直接命中
            viewModel.saveAndPause()
            viewModel.clearError()
            // 恢复系统亮度
            window?.let { w ->
                val attrs = w.attributes
                attrs.screenBrightness = savedBrightness.floatValue
                w.attributes = attrs
            }
        }
    }

    // 只在阅读页处于前台时应用自定义熄屏时间。
    LaunchedEffect(
        lifecycleOwner, screenTimeout, window, uiState.screenSleepTimeoutSeconds, screenSleepApplyToken
    ) {
        window?.decorView?.keepScreenOn = false
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            val seconds = uiState.screenSleepTimeoutSeconds
            if (seconds == DataStoreManager.SCREEN_SLEEP_TIMEOUT_FOLLOW_SYSTEM) {
                screenTimeout.restore()
            } else {
                screenTimeout.applyOverride(seconds * 1_000)
            }
        }
    }

    SideEffect {
        window?.let { w ->
            val targetBrightness = uiState.brightness
            val attrs = w.attributes
            val brightness = if (targetBrightness < 0f) {
                savedBrightness.floatValue  // 跟随系统
            } else {
                targetBrightness.coerceIn(0.01f, 1f)  // 自定义亮度，最低 1% 防全黑
            }
            // setAttributes 每次都会让窗口重新 relayout（跨进程）；亮度没变时不要提交。
            if (attrs.screenBrightness != brightness) {
                attrs.screenBrightness = brightness
                w.attributes = attrs
            }
        }
    }

    // 生命周期感知：进入后台暂停计时，回到前台恢复
    DisposableEffect(lifecycleOwner, screenTimeout) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    screenTimeout.restore()
                    viewModel.onAppBackgrounded()
                }
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.onAppForegrounded()
                    screenSleepApplyToken += 1
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.onAppForegrounded()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            screenTimeout.restore()
        }
    }

    return requestWriteSettingsPermission
}
