package com.huangder.lumibooks.ui.reader

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.huangder.lumibooks.tts.TtsPageChangeOrigin
import com.huangder.lumibooks.ui.reader.engine.ReadView
import com.huangder.lumibooks.ui.reader.engine.ReadViewCallbacks
import com.huangder.lumibooks.ui.reader.engine.ReaderImageHit
import com.huangder.lumibooks.ui.reader.engine.ResolvedReaderTypeface
import com.huangder.lumibooks.ui.reader.engine.SelectionInfo
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.util.parser.EpubParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.huangder.lumibooks.data.local.dao.BookDao
import com.huangder.lumibooks.data.local.dataStore
import com.huangder.lumibooks.data.local.entity.BookEntity
import com.huangder.lumibooks.domain.model.BookFormat
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import com.huangder.lumibooks.domain.model.LongPressSelectionRange
import com.huangder.lumibooks.domain.model.ReaderPageAnimationSettings
import com.huangder.lumibooks.domain.model.ReaderPageTransition
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.util.epub.BookRenderSession
import com.huangder.lumibooks.util.epub.BookRenderSource
import com.huangder.lumibooks.util.epub.EpubRenderSession
import com.huangder.lumibooks.util.parser.BookParserFactory
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Debug-only fixture runner: reads library rows and preferences, never writes them; no test APK. */
class EpubPerformanceActivity : ComponentActivity() {
    private var session: BookRenderSession? = null
    private var readerParser: EpubParser? = null
    private var releaseReader: (((() -> Unit)) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (intent.getBooleanExtra("landscape", false)) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        val engine = intent.getStringExtra("engine") ?: "epub"
        val transition = intent.getStringExtra("transition") ?: "slide"
        val theme = intent.getStringExtra("theme") ?: "day"
        val publisher = intent.getBooleanExtra("publisher", false)
        val turns = intent.getIntExtra("turns", 0).coerceIn(0, 300)
        val fixture = intent.getStringExtra("fixture") ?: "text"
        // Optional local file placed in this debug app's private cache by the developer.
        // No library imports, saved reading positions or settings are changed.
        val sample = engine == "native" && fixture == "reader_epub"
        val suiteCycles = intent.getIntExtra("suite_cycles", 0).coerceIn(0, 30)
        val typographyCycles = intent.getIntExtra("typography_cycles", 0).coerceIn(0, 30)
        // Fast cross-chapter runs: interval between inputs, and api | tap | swipe input.
        val intervalMs = intent.getLongExtra("interval_ms", 700L).coerceIn(50L, 5_000L)
        val input = intent.getStringExtra("input") ?: "api"
        val burstDirection = if (intent.getIntExtra("direction", 1) < 0) -1 else 1
        // "user" for transition/long_press reads the saved reader settings.
        val longPressKey = intent.getStringExtra("long_press")
        // A library book by percent-encoded title, opened in this process only.
        val bookTitle = intent.getStringExtra("book_title")?.let { android.net.Uri.decode(it) }
        if (android.os.Build.VERSION.SDK_INT >= 27 && bookTitle == null && !sample && intent.getBooleanExtra("locked_fixture", false)) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        val chapters = List(40) { chapter ->
            val paragraphs = when {
                fixture == "frontmatter" && chapter < 12 -> 1
                chapter % 3 == 2 -> 3
                else -> 40
            }
            List(paragraphs) { paragraph ->
                "第 ${chapter + 1} 章，第 ${paragraph + 1} 段。清晨的阳光照在书页上，阅读应该流畅而安静。".repeat(3)
            }.joinToString("\n\n")
        }
        setContent {
            var renderSession by remember { mutableStateOf<BookRenderSession?>(null) }
            var reader by remember { mutableStateOf<EpubParser?>(null) }
            var preview by remember { mutableStateOf<EpubImagePreviewRequest?>(null) }
            val scope = rememberCoroutineScope()
            val showImage: (Int, ReaderImageHit) -> Unit = { index, hit ->
                scope.launch {
                    val url = withContext(Dispatchers.IO) { renderSession?.imageUrl(index, hit.source) }
                    if (url != null) {
                        preview = EpubImagePreviewRequest(url, "", hit.leftPx, hit.topPx,
                            hit.rightPx, hit.bottomPx, hit.naturalWidth, hit.naturalHeight)
                        Log.d("EpubPerfFixture", "IMAGE_PREVIEW chapter=$index")
                    }
                }
            }
            var chapter by remember { mutableIntStateOf(intent.getIntExtra("chapter", 0).coerceAtLeast(0)) }
            var page by remember { mutableIntStateOf(0) }
            var count by remember { mutableIntStateOf(1) }
            var navigation by remember { mutableStateOf<EpubNavigationRequest?>(null) }
            var navigationId by remember { mutableLongStateOf(0L) }
            var ready by remember { mutableStateOf(false) }
            var fontSize by remember { mutableFloatStateOf(18f) }
            var fontWeight by remember { mutableIntStateOf(400) }
            var typographyPreview by remember { mutableStateOf(false) }
            var committedTurns by remember { mutableIntStateOf(0) }
            var turn by remember { mutableStateOf<((Int) -> Boolean)?>(null) }
            var activeTheme by remember { mutableStateOf(theme) }
            var publisherPaint by remember { mutableStateOf(publisher) }
            var activeTransition by remember { mutableStateOf(transition) }
            var activeDurationMs by remember { mutableIntStateOf(260) }
            var activeLongPress by remember { mutableStateOf(LongPressSelectionRange.fromKey(longPressKey)) }
            var bookFormat by remember { mutableStateOf("EPUB") }
            fun position(c: Int, p: Int, n: Int) {
                if (c != chapter || p != page) committedTurns++
                chapter = c; page = p; count = n; ready = true
                Log.d("EpubPerfFixture", "position engine=$engine transition=$activeTransition chapter=$c page=$p count=$n")
            }
            LaunchedEffect(Unit) {
                if (transition == "user" || longPressKey == "user") {
                    val preferences = dataStore.data.first()
                    if (transition == "user") {
                        activeTransition = ReaderPageTransition.normalizeKey(
                            preferences[stringPreferencesKey("page_transition")])
                        activeDurationMs = VisualMotion.durationMillis(
                            preferences[intPreferencesKey("page_transition_${activeTransition}_duration_ms")]
                                ?: ReaderPageAnimationSettings.defaultFor(activeTransition))
                    }
                    if (longPressKey == "user") activeLongPress = LongPressSelectionRange.fromKey(
                        preferences[stringPreferencesKey("long_press_selection_range")])
                }
                if (sample) {
                    val file = File(cacheDir, "reader-performance.epub")
                    if (!file.isFile) {
                        Log.e("EpubPerfFixture", "Missing local reader fixture")
                        return@LaunchedEffect
                    }
                    val parser = EpubParser(applicationContext)
                    readerParser = parser
                    renderSession = withContext(Dispatchers.IO) {
                        parser.firstLineIndentChars = 2f
                        parser.paragraphSpacingDp = 2f
                        parser.preserveEpubBackground = intent.getBooleanExtra("background", true)
                        parser.parse(file.absolutePath)
                        parser.openRenderSession().also { session = it }
                    }
                    reader = parser
                }
                if (engine != "native") renderSession = withContext(Dispatchers.IO) {
                    if (bookTitle != null) {
                        val books = EntryPointAccessors.fromApplication(
                            applicationContext, PerformanceFixtureEntryPoint::class.java).bookDao().getAllBooksSnapshot()
                        val entity = libraryBookMatching(bookTitle, books)
                        if (entity == null) {
                            val series = bookTitle.trimEnd { it.isDigit() }
                            Log.e("EpubPerfFixture", "BOOK_MISSING title=$bookTitle candidates=" +
                                books.map { it.title }.filter { series.isNotBlank() && it.contains(series) }.take(8))
                            return@withContext null
                        }
                        val format = runCatching { BookFormat.valueOf(entity.format) }.getOrNull()
                        val parser = format?.let { BookParserFactory.createParser(it, applicationContext) }
                        if (parser !is BookRenderSource) {
                            Log.e("EpubPerfFixture", "BOOK_UNSUPPORTED title=${entity.title} format=${entity.format}")
                            return@withContext null
                        }
                        parser.parse(entity.filePath)
                        bookFormat = entity.format
                        parser.openRenderSession().also {
                            session = it
                            Log.d("EpubPerfFixture", "BOOK title=${entity.title} format=${entity.format} " +
                                "chapters=${it.chapterCount}")
                        }
                    } else {
                        val book = if (fixture == "tutorial") {
                            File(cacheDir, "epub-performance-tutorial.epub").also { file ->
                                assets.open("builtin/lumi/guide_zh-CN.epub").use { input -> file.outputStream().use(input::copyTo) }
                            }
                        } else createFixture(chapters, fixture == "images")
                        EpubRenderSession.open(book.path).also { session = it }
                    }
                }
                if (engine != "native" && renderSession == null) return@LaunchedEffect
                while (!ready || turn == null) delay(50)
                delay(1500)
                if (typographyCycles > 0 && engine == "epub") {
                    repeat(typographyCycles) { cycle ->
                        typographyPreview = true
                        for (step in 0..3) {
                            ready = false
                            fontSize = listOf(18f, 30f, 22f, if (cycle % 2 == 0) 26f else 20f)[step]
                            fontWeight = listOf(400, 900, 500, if (cycle % 2 == 0) 800 else 600)[step]
                            delay(35)
                        }
                        typographyPreview = false
                        val releasedAt = android.os.SystemClock.uptimeMillis()
                        var elapsed = 0
                        while (!ready && elapsed < 8_000) { delay(10); elapsed += 10 }
                        if (!ready) {
                            Log.e("EpubPerfFixture", "TYPOGRAPHY_FAIL cycle=$cycle stage=pagination")
                            return@LaunchedEffect
                        }
                        val sourceChapter = chapter
                        val sourcePage = page
                        val startedAt = android.os.SystemClock.uptimeMillis()
                        Log.d("EpubPerfFixture", "TYPOGRAPHY_TURN cycle=$cycle from=$chapter/$page count=$count " +
                            "paginationMs=${startedAt - releasedAt} size=$fontSize weight=$fontWeight")
                        if (input == "swipe") injectSwipe(vertical = activeTransition == "scroll")
                        else turn?.invoke(1)
                        elapsed = 0
                        while (chapter == sourceChapter && page == sourcePage && elapsed < 8_000) {
                            delay(10); elapsed += 10
                        }
                        if (chapter == sourceChapter && page == sourcePage) {
                            Log.e("EpubPerfFixture", "TYPOGRAPHY_FAIL cycle=$cycle stage=turn")
                            return@LaunchedEffect
                        }
                        Log.d("EpubPerfFixture", "TYPOGRAPHY_PASS cycle=$cycle to=$chapter/$page " +
                            "turnMs=${android.os.SystemClock.uptimeMillis() - startedAt}")
                        delay(100)
                    }
                    Log.d("EpubPerfFixture", "TYPOGRAPHY_DONE cycles=$typographyCycles transition=$activeTransition input=$input")
                }
                if (suiteCycles > 0 && engine == "epub") {
                    repeat(suiteCycles) { cycle ->
                        for (step in 0..2) {
                            activeTheme = listOf("night", "sepia_dark", "day")[step]
                            publisherPaint = step == 2
                            delay(35)
                        }
                        delay(550)
                        val sourceChapter = chapter
                        val sourcePage = page
                        Log.d("EpubPerfFixture", "SUITE_TURN cycle=$cycle from=$sourceChapter/$sourcePage")
                        turn?.invoke(1)
                        var elapsed = 0
                        while (chapter == sourceChapter && page == sourcePage && elapsed < 8_000) {
                            delay(100)
                            elapsed += 100
                        }
                        if (chapter == sourceChapter && page == sourcePage) {
                            Log.e("EpubPerfFixture", "SUITE_FAIL cycle=$cycle chapter=$chapter page=$page")
                            return@LaunchedEffect
                        }
                        Log.d("EpubPerfFixture", "SUITE_PASS cycle=$cycle to=$chapter/$page latencyMs=$elapsed")
                        delay(300)
                    }
                    Log.d("EpubPerfFixture", "SUITE_DONE cycles=$suiteCycles transition=$transition")
                }
                Log.d("EpubPerfFixture", "START engine=$engine transition=$activeTransition fixture=$fixture turns=$turns " +
                    "input=$input intervalMs=$intervalMs direction=$burstDirection " +
                    "longPress=${activeLongPress.storageKey} durationMs=$activeDurationMs")
                val burstChapter = chapter
                val burstPage = page
                val burstCommitted = committedTurns
                repeat(turns) { index ->
                    val startedAt = android.os.SystemClock.uptimeMillis()
                    Log.d("EpubPerfFixture", "intent=$index chapter=$chapter page=$page count=$count")
                    when (input) {
                        "drag_probe" -> injectHeldDrag()
                        "swipe", "swipe_diagonal" -> injectSwipe(
                            vertical = activeTransition == "scroll" || activeTransition == "continuous",
                            direction = burstDirection,
                            diagonal = input == "swipe_diagonal"
                        )
                        "tap" -> injectTap(burstDirection)
                        else -> turn?.invoke(burstDirection)
                    }
                    // interval_ms is the period between input starts, so 166 means six per second.
                    delay((intervalMs - (android.os.SystemClock.uptimeMillis() - startedAt)).coerceAtLeast(0L))
                }
                var drainMs = 0
                while (committedTurns - burstCommitted < turns && drainMs < 8_000) {
                    delay(20); drainMs += 20
                }
                val expectedChapter = burstChapter + burstDirection * turns
                if (fixture == "frontmatter" && engine == "epub" && input != "drag_probe" &&
                    burstChapter in 0..11 && expectedChapter in 0..11 && burstPage == 0) {
                    if (chapter == expectedChapter && page == 0 && committedTurns - burstCommitted == turns) {
                        Log.d("EpubPerfFixture", "BURST_PASS from=$burstChapter/0 to=$chapter/$page turns=$turns drainMs=$drainMs")
                    } else {
                        Log.e("EpubPerfFixture", "BURST_FAIL expected=$expectedChapter/0 actual=$chapter/$page " +
                            "turns=${committedTurns - burstCommitted}/$turns drainMs=$drainMs")
                    }
                }
                Log.d("EpubPerfFixture", "DONE engine=$engine transition=$activeTransition chapter=$chapter page=$page " +
                    "observedTurns=${committedTurns - burstCommitted} drainMs=$drainMs")
            }
            val parser = reader
            if (sample && parser == null) return@setContent
            if (parser != null && activeTransition == "continuous") {
                ReaderScrollFixture(parser, chapter, activeTheme == "night", showImage) { index ->
                    position(index, 0, 1)
                    turn = { true }
                }
            } else if (engine == "native") {
                AndroidView(factory = { context ->
                    ReadView(context).apply {
                        val size = if (parser == null) 18f * resources.displayMetrics.scaledDensity
                            else intent.getFloatExtra("font_dp", 16f).coerceIn(10f, 48f) * resources.displayMetrics.density
                        val alignment = if (parser == null) ReaderTextAlignment.NATURAL else ReaderTextAlignment.JUSTIFY
                        setContentProvider { index ->
                            if (parser == null) chapters.getOrNull(index) else withContext(Dispatchers.IO) {
                                val aligned = applyReaderTextAlignment(parser.getChapterContent(index, layoutEngine.visibleWidth,
                                    layoutEngine.visibleHeight, size), alignment)
                                if (intent.getBooleanExtra("reader_punctuation", false))
                                    com.huangder.lumibooks.ui.reader.engine.applyReaderPunctuationCompression(
                                        prepareReaderEnglishHyphenation(aligned))
                                else aligned
                            }
                        }
                        setCallbacks(object : ReadViewCallbacks {
                            override fun onPageChanged(globalPage: Int, chapterIndex: Int, pageInChapter: Int,
                                chapterTotalPages: Int, origin: TtsPageChangeOrigin) = position(chapterIndex, pageInChapter, chapterTotalPages)
                            override fun onMenuToggle() = Unit
                            override fun onImageLongPress(chapterIndex: Int, image: ReaderImageHit) =
                                showImage(chapterIndex, image)
                            override fun onReaderSelectionChanged(info: SelectionInfo) {
                                Log.d("EpubPerfFixture", "SELECTION chapter=${info.chapterIndex} length=${info.selectedText.length}")
                            }
                            override fun onLoadingChanged(isLoading: Boolean) = Unit
                        })
                        turn = { direction -> if (direction > 0) turnToNextPage() else turnToPreviousPage(); true }
                        post {
                            if (parser == null) configure(size, theme, chapters.size, 0, 0,
                                marginLeftDp = 20f, marginRightDp = 20f, marginTopDp = 24f, marginBottomDp = 24f)
                            else configure(size, theme, parser.getChapterCount(), chapter, 0,
                                textAlignment = alignment, twoPageSpread = intent.getBooleanExtra("spread", false))
                            setPageTransitionTiming(transition, 260)
                            setPageTransition(transition)
                        }
                    }
                }, modifier = Modifier.fillMaxSize())
            } else renderSession?.let { book ->
                val continuous = activeTransition == "continuous" || intent.getBooleanExtra("continuous", false)
                val reader: @Composable (
                    (com.huangder.lumibooks.ui.components.GlassSnapshotProvider?) -> Unit,
                    () -> Unit
                ) -> Unit = { snapshotProvider, centerTap ->
                EpubWebViewReader(
                    session = book, chapterIndex = chapter, fontSizeSp = fontSize, fontType = "system",
                    bodyFontWeight = fontWeight.toFloat(), layoutPreviewActive = typographyPreview,
                    twoPageSpread = intent.getBooleanExtra("spread", false) && !continuous && bookFormat == "EPUB",
                    fontFilePath = null, textColorOverride = null, theme = activeTheme, coverBackgroundColor = null,
                    publisherPaintOnly = publisherPaint, restoreLocatorJson = null, restoreProgression = 0f,
                    pageTransition = if (continuous) "none" else activeTransition, pageTransitionDurationMs = activeDurationMs,
                    marginLeftDp = 20f, marginRightDp = 20f, marginTopDp = 24f, marginBottomDp = 24f,
                    longPressSelectionRange = activeLongPress, bookFormat = bookFormat,
                    continuousScroll = continuous,
                    onPageTextProviderReady = {}, onPageTurnHandlerReady = { turn = it },
                    onReleaseHandlerReady = { releaseReader = it }, onPageChanged = { c, p, n, _ -> position(c, p, n) },
                    onGlassSnapshotProviderReady = snapshotProvider,
                    onCenterTap = centerTap, onImagePreviewOpen = {},
                    navigationRequest = navigation,
                    onNavigationResult = { result ->
                        if (result.operationId == navigation?.operationId) {
                            Log.d("EpubPerfFixture", "navigation=$result")
                            navigation = null
                        }
                    },
                    onChapterTurn = { direction ->
                        val target = chapter + direction
                        val destination = EpubNavigationDestination.Page(if (direction < 0) Int.MAX_VALUE else 0)
                        if (target in 0 until book.chapterCount && navigation?.coalescesPageTurn(
                                EpubNavigationOrigin.PAGE_TURN, chapter, target, destination
                            ) != true
                        ) {
                            navigation = EpubNavigationRequest(++navigationId, EpubNavigationOrigin.PAGE_TURN,
                                chapter, page, target, destination, false)
                        }
                    },
                    onInternalLink = { c, _ -> chapter = c }, onExternalLink = {}, onSelection = {},
                    onSelectionCleared = {}, onSearchResolved = { _, _ -> },
                    onRenderUnavailable = { Log.e("EpubPerfFixture", "render failure: $it") }
                )
                }
                if (intent.getBooleanExtra("glass", false)) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.huangder.lumibooks.ui.theme.LocalLiquidGlassSamplingQuality provides
                            com.huangder.lumibooks.domain.model.LiquidGlassSamplingQuality
                                .fromStoredValue(intent.getStringExtra("samplingQuality"))
                    ) {
                        EpubGlassPreview(chapter, page, ready, reader)
                    }
                } else reader({}, {})
            }
            preview?.let { request ->
                renderSession?.let { book ->
                    EpubImagePreviewOverlay(book, request = request, progress = 1f, onDismissRequest = { preview = null })
                }
            }
        }
    }

    @Composable
    private fun ReaderScrollFixture(
        parser: EpubParser, chapter: Int, night: Boolean, showImage: (Int, ReaderImageHit) -> Unit,
        visible: (Int) -> Unit
    ) {
        val size = intent.getFloatExtra("font_dp", 16f).coerceIn(10f, 48f)
        val px = size * resources.displayMetrics.density
        val initial = remember { chapter }
        ContinuousScrollReaderContent(
            chapterCount = parser.getChapterCount(), currentChapter = initial,
            initialChapterFraction = 0f, initialCharacterOffset = intent.getIntExtra("offset", 0),
            fontSize = size, lineHeight = 1.5f, letterSpacingDp = 0f,
            textAlignment = ReaderTextAlignment.JUSTIFY,
            readerTypeface = ResolvedReaderTypeface(android.graphics.Typeface.DEFAULT, false),
            textColor = if (night) 0xffcccccc.toInt() else 0xff333333.toInt(),
            backgroundColor = if (night) 0xff1a1a1a.toInt() else 0xfffbfbfc.toInt(),
            backgroundImagePath = null, backgroundImageOpacity = 1f, backgroundImageBlurDp = 0f,
            marginLeft = 38f, marginRight = 38f, marginTop = 64f, marginBottom = 64f,
            paragraphSpacing = 2f, firstLineIndent = 2f, bionicReadingEnabled = false, contentRevision = 0L,
            loadChapterText = { index, width ->
                applyReaderTextAlignment(parser.getChapterContent(index, width ?: 0, 0, px),
                    ReaderTextAlignment.JUSTIFY)
            },
            onContentSizeChanged = { _, _ -> }, notes = emptyList(), searchHighlight = null,
            scrollRequests = remember { MutableStateFlow<ContinuousScrollRequest?>(null) },
            onSearchHighlightFinished = {}, onMenuToggle = {}, onLinkClick = { _, _, _, _ -> },
            onImageLongPress = showImage, selectionController = remember { ContinuousSelectionController() },
            onSelectionChanging = {}, onSelection = { index, selected ->
                Log.d("EpubPerfFixture", "SELECTION chapter=$index length=" + selected.selectedText.length)
            },
            onChapterVisible = { index, _, _ -> visible(index) }, onRestoreComplete = { visible(initial) },
            onSentenceDoubleTap = { _, _ -> }, ttsSentenceJumpEnabled = false
        )
    }

    /** A real touch stream through the decor view, so the host's swipe paths run as in reading. */
    /** A debug-only held pointer lets device QA capture the frame before ACTION_UP. */
    private suspend fun injectHeldDrag() {
        val view = window.decorView
        val down = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, fraction: Float) {
            val event = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action,
                view.width * fraction, view.height * .55f, 0)
            event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            view.dispatchTouchEvent(event)
            event.recycle()
        }
        send(android.view.MotionEvent.ACTION_DOWN, .8f)
        for (step in 1..12) {
            delay(16)
            send(android.view.MotionEvent.ACTION_MOVE, .8f - step * .025f)
        }
        Log.d("EpubPerfFixture", "DRAG_HELD transition=${intent.getStringExtra("transition")}")
        delay(2200)
        send(if (intent.getBooleanExtra("drag_cancel", false)) android.view.MotionEvent.ACTION_CANCEL
            else android.view.MotionEvent.ACTION_UP, .5f)
        Log.d("EpubPerfFixture", "DRAG_RELEASED")
    }

    private suspend fun injectSwipe(vertical: Boolean = false, direction: Int = 1, diagonal: Boolean = false) {
        val root = window.decorView
        // Next page: leftward swipe, or upward for vertical paging and scrolling.
        val forwardStart = if (vertical) root.width * 0.5f to root.height * 0.75f else root.width * 0.8f to root.height * 0.5f
        val forwardEnd = if (vertical) root.width * 0.5f to root.height * 0.25f else root.width * 0.2f to root.height * 0.5f
        val startX = if (direction < 0) forwardEnd.first else forwardStart.first
        val endX = if (direction < 0) forwardStart.first else forwardEnd.first
        val startY = if (direction < 0) forwardEnd.second else forwardStart.second
        val endY = if (direction < 0) forwardStart.second else forwardEnd.second
        val start = startX to if (diagonal && !vertical) root.height * .84f else startY
        val end = endX to if (diagonal && !vertical) root.height * .58f else endY
        val downTime = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, point: Pair<Float, Float>, time: Long) {
            val event = android.view.MotionEvent.obtain(downTime, time, action, point.first, point.second, 0)
            event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            root.dispatchTouchEvent(event)
            event.recycle()
        }
        send(android.view.MotionEvent.ACTION_DOWN, start, downTime)
        val steps = 6
        for (step in 1..steps) {
            delay(16)
            val fraction = step / steps.toFloat()
            send(android.view.MotionEvent.ACTION_MOVE,
                start.first + (end.first - start.first) * fraction to start.second + (end.second - start.second) * fraction,
                android.os.SystemClock.uptimeMillis())
        }
        send(android.view.MotionEvent.ACTION_UP, end, android.os.SystemClock.uptimeMillis())
    }

    private fun injectTap(direction: Int = 1) {
        val root = window.decorView
        val x = root.width * if (direction < 0) 0.15f else 0.85f
        val y = root.height * 0.5f
        val downTime = android.os.SystemClock.uptimeMillis()
        listOf(android.view.MotionEvent.ACTION_DOWN to downTime,
            android.view.MotionEvent.ACTION_UP to downTime + 40L).forEach { (action, time) ->
            val event = android.view.MotionEvent.obtain(downTime, time, action, x, y, 0)
            event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            root.dispatchTouchEvent(event)
            event.recycle()
        }
    }

    private fun createFixture(chapters: List<String>, images: Boolean): File {
        val file = File(cacheDir, "epub-performance-fixture.epub")
        ZipOutputStream(file.outputStream()).use { zip ->
            fun entry(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
            }
            entry("mimetype", "application/epub+zip")
            entry("META-INF/container.xml", """<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""")
            entry("book.opf", """<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">lumi-performance</dc:identifier><dc:title>Performance fixture</dc:title><dc:language>zh</dc:language></metadata><manifest>${chapters.indices.joinToString("") { "<item id=\"c$it\" href=\"c$it.xhtml\" media-type=\"application/xhtml+xml\"/>" }}</manifest><spine>${chapters.indices.joinToString("") { "<itemref idref=\"c$it\"/>" }}</spine></package>""")
            chapters.forEachIndexed { index, content ->
                val picture = if (images) """<svg xmlns="http://www.w3.org/2000/svg" width="240" height="160"><rect width="240" height="160" fill="#c46c40"/></svg>""" else ""
                entry("c$index.xhtml", """<html xmlns="http://www.w3.org/1999/xhtml"><head><title>Chapter $index</title><style>body{background:#fff;color:#333;font-size:18px;line-height:1.5}p{margin:0 0 12px}</style></head><body><h1>第 ${index + 1} 章</h1>$picture${content.split("\n\n").joinToString("") { "<p>$it</p>" }}</body></html>""")
            }
        }
        return file
    }

    override fun onDestroy() {
        val book = session
        releaseReader?.invoke { book?.close() } ?: book?.close()
        readerParser?.close()
        super.onDestroy()
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PerformanceFixtureEntryPoint {
    fun bookDao(): BookDao
}

/** Exact title first; otherwise the series volume whose trailing number matches, so "1" never picks "10". */
private fun libraryBookMatching(query: String, books: List<BookEntity>): BookEntity? {
    fun normalized(text: String) = text.filterNot(Char::isWhitespace).lowercase()
    val wanted = normalized(query)
    books.firstOrNull { normalized(it.title) == wanted }?.let { return it }
    val volume = wanted.takeLastWhile(Char::isDigit)
    val series = wanted.dropLast(volume.length)
    if (series.isEmpty()) return null
    val inSeries = books.filter { normalized(it.title).contains(series) }
    if (volume.isEmpty()) return inSeries.singleOrNull()
    val volumePattern = Regex(Regex.escape(series) + "\\D{0,3}0*" + volume.trimStart('0') + "(?!\\d)")
    return inSeries.filter { volumePattern.containsMatchIn(normalized(it.title)) }.singleOrNull()
        ?: inSeries.singleOrNull()
}
