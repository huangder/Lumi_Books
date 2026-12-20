@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.huangder.lumibooks.ui.navigation

import com.huangder.lumibooks.ui.space.LocalSpaceWave
import com.huangder.lumibooks.ui.space.SpaceWave
import com.huangder.lumibooks.ui.space.SpaceWelcome
import com.huangder.lumibooks.ui.space.spaceWaveItem
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn

import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import com.huangder.lumibooks.ui.theme.LumiBackgroundHost
import com.huangder.lumibooks.ui.theme.LumiBackgroundScene
import com.huangder.lumibooks.ui.theme.LocalAppThemeVariant
import com.huangder.lumibooks.ui.theme.LocalLumiBackgroundPresent
import androidx.compose.runtime.saveable.rememberSaveable
import com.huangder.lumibooks.ui.theme.AppColors

import android.net.Uri
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.zIndex
import androidx.navigation.compose.LocalOwnersProvider
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.bookshelf.BookshelfScreen
import com.huangder.lumibooks.ui.components.BookTransitionOverlay
import com.huangder.lumibooks.ui.components.AmbientGlow
import com.huangder.lumibooks.ui.components.rememberCoverColors
import com.huangder.lumibooks.ui.components.FloatingTabBar
import com.huangder.lumibooks.ui.components.FloatingImportButton
import com.huangder.lumibooks.ui.components.currentFloatingBarMaterial
import com.huangder.lumibooks.ui.listening.ListeningMiniPlayer
import com.huangder.lumibooks.ui.listening.ListeningMiniPlayerHeight
import com.huangder.lumibooks.ui.listening.ListeningMiniPlayerViewModel
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.huangder.lumibooks.ui.components.LiquidGlassDialogHost
import com.huangder.lumibooks.ui.components.ImmersiveMode
import com.huangder.lumibooks.ui.components.LocalReaderStatusBarVisible
import com.huangder.lumibooks.ui.components.MainSystemBarStyle
import com.huangder.lumibooks.ui.components.ConfigurableNavigationBack
import com.huangder.lumibooks.ui.components.ConfigurableBackHandler
import com.huangder.lumibooks.ui.components.CloudBookDownloadDialog
import com.huangder.lumibooks.ui.components.LocalPredictiveBackEnabled
import com.huangder.lumibooks.ui.components.LiquidGlassMenuHost
import com.huangder.lumibooks.ui.animation.coverFlowEntranceItem
import com.huangder.lumibooks.ui.animation.LocalCoverFlowEntrance
import com.huangder.lumibooks.ui.home.HomeScreen
import com.huangder.lumibooks.ui.home.ImportBooksActionSheet
import com.huangder.lumibooks.ui.home.ImportBooksConfirmationSheet
import com.huangder.lumibooks.ui.home.AuthorizedFolderBooksActivity
import com.huangder.lumibooks.ui.home.toSelectedImportBook
import com.huangder.lumibooks.ui.home.ImportDestinationSheet
import com.huangder.lumibooks.ui.home.SelectedImportBook
import com.huangder.lumibooks.ui.home.HomeViewModel
import com.huangder.lumibooks.ui.home.needsBackupFile
import com.huangder.lumibooks.ui.bookshelf.BackupFileDialog
import com.huangder.lumibooks.ui.home.ReadingGoalSheet
import com.huangder.lumibooks.ui.animation.VisualMotion.delayMillis
import com.huangder.lumibooks.ui.animation.BookHeroWindowOverlay
import com.huangder.lumibooks.ui.reader.captureReaderWindow
import com.huangder.lumibooks.ui.reader.readerOpeningDisplay
import com.huangder.lumibooks.ui.reader.readerTransitionPaperColor
import com.huangder.lumibooks.ui.reader.traceOpeningSnapshot
import com.huangder.lumibooks.ui.animation.BookReaderAnchorScope
import com.huangder.lumibooks.ui.animation.BookReaderLibraryLayer
import com.huangder.lumibooks.ui.animation.LocalBookReaderAnchorScope
import com.huangder.lumibooks.ui.animation.bookReaderLibraryLayer
import com.huangder.lumibooks.ui.animation.bookReaderWindowClip
import com.huangder.lumibooks.ui.animation.BookReaderTransitionPhase
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.huangder.lumibooks.ui.layout.currentAdaptiveWindowInfo
import com.huangder.lumibooks.ui.components.LocalMainNavigationInsets
import com.huangder.lumibooks.ui.components.MainNavigationInsets
import com.huangder.lumibooks.ui.components.VERTICAL_TAB_RAIL_START_PADDING
import com.huangder.lumibooks.ui.components.verticalTabRailReserve
import com.huangder.lumibooks.ui.animation.rememberBookReaderTransitionState
import com.huangder.lumibooks.ui.reader.EpubComicSwitchDialog
import com.huangder.lumibooks.ui.reader.RasterReaderScreen
import com.huangder.lumibooks.ui.reader.LocalReaderOpeningComplete
import androidx.compose.runtime.rememberUpdatedState
import com.huangder.lumibooks.ui.reader.resolveReaderPaperColor
import com.huangder.lumibooks.ui.reader.ReaderScreen
import com.huangder.lumibooks.ui.reader.ReaderViewModel
import com.huangder.lumibooks.ui.statistics.StatisticsScreen
import com.huangder.lumibooks.ui.statistics.StatisticsViewModel
import com.huangder.lumibooks.edition.rememberEditionStatisticsShortcuts
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalAppAccentHex
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.LocalGlobalFontMode
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassTransparency
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassHdrHighlightEnabled
import com.huangder.lumibooks.ui.theme.LocalReduceMainTabGlassSampling
import com.huangder.lumibooks.domain.model.LiquidGlassSamplingQuality
import com.kyant.backdrop.LocalBackdropSamplingScale
import com.huangder.lumibooks.ui.theme.LocalMotionPreference
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.LocalUseMaterial3Theme
import com.huangder.lumibooks.ui.theme.LocalReaderColors
import com.huangder.lumibooks.ui.theme.ReaderColors
import com.huangder.lumibooks.util.FileUtils
import com.huangder.lumibooks.util.performance.ReaderOpenPerformance
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.hilt.navigation.compose.hiltViewModel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * 根据书籍格式路由：PDF → 竖向滚动，EPUB/TXT → 横向翻页
 */
@Composable
private fun ReaderRouter(
    bookId: String,
    onNavigateBack: (ImageBitmap?) -> Unit,
    readerNavigationScope: CoroutineScope,
    onFirstContentDrawn: () -> Unit,
    onInteractive: () -> Unit,
    onReaderPaperColorChanged: (Int) -> Unit,
    windowReady: Boolean,
    prepareDuringOpening: Boolean,
    openingComplete: Boolean,
    readerActive: Boolean,
    consumeListeningResume: (() -> Boolean)? = null,
    readingPositionReloadToken: Long = 0L,
    openingPaperColor: Color? = null,
    openingSnapshotsEnabled: Boolean = false,
    consumeOpeningMenuTap: () -> Boolean,
    onOpenBook: (String) -> Unit
) {
    val mountReady = rememberReaderMountReady(bookId, windowReady)
    // EPUB preparation can use the opening animation while the renderer waits for its final viewport.
    val viewModel: ReaderViewModel? = if (mountReady || prepareDuringOpening) hiltViewModel() else null
    if (!mountReady || viewModel == null) {
        ReaderOpeningPlaceholder({ onNavigateBack(null) }, openingPaperColor ?: AppColors.PageBg)
        return
    }
    val readerLifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumeListeningWhenVisible = consumeListeningResume.takeIf { readerLifecycleState == Lifecycle.State.RESUMED }
    // Observe before the metadata gate: ReaderScreen first mounts with a non-null book,
    // so forwarding a cold-launch token there would restart this initial load as recovery.
    ObserveReaderPositionReload(
        readerIdentity = viewModel,
        requestToken = readingPositionReloadToken,
        onReload = viewModel::reloadStoredReadingPosition
    )
    val openingSnapshotSink = remember(viewModel) { com.huangder.lumibooks.ui.reader.ReaderOpeningSnapshotSink() }
    androidx.compose.runtime.DisposableEffect(openingSnapshotSink) {
        onDispose(openingSnapshotSink::release)
    }
    val snapshotView = androidx.compose.ui.platform.LocalView.current
    val snapshotDensity = androidx.compose.ui.platform.LocalDensity.current
    val snapshotAppIsDark = LocalIsDarkTheme.current
    val snapshotFontMode = LocalGlobalFontMode.current
    var firstContentDrawn by remember(bookId) { mutableStateOf(false) }
    var exitStarted by remember(bookId) { mutableStateOf(false) }
    val leaveReader: () -> Unit = {
        if (!exitStarted) {
            exitStarted = true
            readerNavigationScope.launch {
                // WebView can still be drawing a page turn while the last committed position
                // points to the old page. Capture after the turn commits and the footer draws.
                val rendererSettled = if (openingSnapshotsEnabled && openingComplete && firstContentDrawn &&
                    !openingSnapshotSink.isRendererPageSettled(viewModel.openingPosition())
                ) {
                    kotlinx.coroutines.withTimeoutOrNull(650) {
                        while (!openingSnapshotSink.isRendererPageSettled(viewModel.openingPosition())) {
                            androidx.compose.runtime.withFrameNanos { }
                        }
                        androidx.compose.runtime.withFrameNanos { }
                        openingSnapshotSink.isRendererPageSettled(viewModel.openingPosition())
                    } == true
                } else true
                val display = readerOpeningDisplay(
                    snapshotView, snapshotDensity.density, snapshotDensity.fontScale,
                    snapshotAppIsDark, snapshotFontMode
                )
                val position = viewModel.openingPosition()
                val canCacheFrame = rendererSettled && openingSnapshotSink.canCaptureOnClose(position)
                val settledPage = if (openingSnapshotsEnabled && display != null) {
                    openingSnapshotSink.takeMatching(display, position)
                } else null
                // A settled bitmap of the exact unobstructed page can start shrinking immediately.
                val currentPage = if (openingSnapshotsEnabled && openingComplete && firstContentDrawn &&
                    (settledPage == null || !canCacheFrame)
                ) {
                    captureReaderWindow(snapshotView).also {
                        traceOpeningSnapshot(if (it == null) "close_capture_miss" else "close_capture_ready")
                    }
                } else null
                val pageToAnimate = currentPage ?: settledPage
                val positionStillSettled = rendererSettled && position == viewModel.openingPosition() &&
                    openingSnapshotSink.isRendererPageSettled(position)
                val pageToCache = if (positionStillSettled) {
                    currentPage.takeIf { canCacheFrame && openingSnapshotSink.canCaptureOnClose(position) }
                        ?: settledPage
                } else null
                if (!positionStillSettled) traceOpeningSnapshot("close_cache_skipped_unsettled")
                else if (pageToCache == null && currentPage != null) traceOpeningSnapshot("close_cache_skipped_obstructed")
                if (settledPage !== pageToAnimate && settledPage !== pageToCache) settledPage?.recycle()
                if (pageToCache != null && display != null) {
                    launch {
                        viewModel.saveOpeningSnapshot(
                            pageToCache, display, position, recycleIfNotStored = pageToCache !== pageToAnimate
                        )
                    }
                }
                onNavigateBack(pageToAnimate?.asImageBitmap())
            }
        }
    }
    var backgroundWorkReady by remember(bookId) { mutableStateOf(false) }
    val activeReader = rememberUpdatedState(readerActive)
    val latestFirstContentCallback = rememberUpdatedState(onFirstContentDrawn)
    val latestConsumeOpeningMenuTap = rememberUpdatedState(consumeOpeningMenuTap)
    // Content drawn while the reader is not yet the active route is held and reported once it
    // becomes active; dropping it would leave the opening overlay waiting forever.
    var firstContentPending by remember(bookId) { mutableStateOf(false) }
    val reportFirstContent = {
        if (!firstContentDrawn) {
            if (activeReader.value) {
                firstContentDrawn = true
                firstContentPending = false
                latestFirstContentCallback.value()
                if (latestConsumeOpeningMenuTap.value()) viewModel.showMenu()
            } else {
                firstContentPending = true
            }
        }
    }
    LaunchedEffect(readerActive, firstContentPending) {
        if (readerActive && firstContentPending && !firstContentDrawn) {
            firstContentDrawn = true
            firstContentPending = false
            latestFirstContentCallback.value()
            if (latestConsumeOpeningMenuTap.value()) viewModel.showMenu()
        }
    }
    LaunchedEffect(firstContentDrawn, openingComplete, readerActive) {
        backgroundWorkReady = false
        if (readerActive) {
            viewModel.resumeOpenDeferredWork()
            if (firstContentDrawn && openingComplete) {
                onInteractive()
                // Let the last animation frame and navigation disposal finish
                // before adjacent-page work invalidates the reader again.
                androidx.compose.runtime.withFrameNanos { }
                androidx.compose.runtime.withFrameNanos { }
                backgroundWorkReady = true
                viewModel.onOpenTransitionComplete()
            }
        } else {
            viewModel.cancelOpenDeferredWork()
        }
    }
    val appIsDark = LocalIsDarkTheme.current
    val paperColor by remember(viewModel, appIsDark) {
        viewModel.uiState.map { it.resolveReaderPaperColor(appIsDark) }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.uiState.value.resolveReaderPaperColor(appIsDark))
    val documentState by viewModel.documentState.collectAsState()
    if (documentState.book != null) {
        androidx.compose.runtime.SideEffect { onReaderPaperColorChanged(paperColor) }
    }
    // Plain holder, not state: it only records that content has been shown for this book.
    val contentMounted = remember(bookId) { booleanArrayOf(false) }
    if (!shouldMountReaderContent(documentState, windowReady = mountReady, alreadyMounted = contentMounted[0])) {
        // The ViewModel loads independently. Avoid constructing the text engine
        // with default settings before the actual book/renderer is known.
        ReaderOpeningPlaceholder({ onNavigateBack(null) }, openingPaperColor ?: AppColors.PageBg)
        return
    }
    contentMounted[0] = true
    // PDF and CBZ share the raster page reader; every other format uses the text engines.
    val isRasterPageFormat = documentState.book?.format?.isRasterPageFormat == true || documentState.epubComicReader
    val isAppDarkTheme = LocalIsDarkTheme.current
    val appTheme = LocalAppThemeVariant.current
    val appAccentColor = LocalAppAccentHex.current
    val liquidGlassTransparency = LocalLiquidGlassTransparency.current
    val liquidGlassHdrHighlightEnabled = LocalLiquidGlassHdrHighlightEnabled.current
    val useMaterial3Theme = LocalUseMaterial3Theme.current
    val eInkMode = LocalEInkMode.current
    val globalFontMode = LocalGlobalFontMode.current
    val motionPreference = LocalMotionPreference.current
    val comicDialogVisible by remember(viewModel) {
        viewModel.uiState.map { it.epubComicPreparing || it.epubComicConfirmation || it.epubComicError != null }
            .distinctUntilChanged()
    }.collectAsState(initial = false)
    // Navigation deliberately stops capturing while reading. Capture the actual reader
    // only while this dialog is visible, including the original-layout WebView.
    val comicDialogBackdrop = rememberLayerBackdrop()
    val activeComicDialogBackdrop = comicDialogBackdrop.takeIf {
        comicDialogVisible && LocalAppTheme.current == "liquid_glass" && !eInkMode
    }

    // 正文颜色由阅读主题控制，弹层和应用级控件继承全局主题。
    EBookReaderTheme(
        darkTheme = isAppDarkTheme,
        dynamicColor = useMaterial3Theme,
        appTheme = appTheme,
        appAccentColor = appAccentColor,
        liquidGlassTransparency = liquidGlassTransparency,
        liquidGlassHdrHighlightEnabled = liquidGlassHdrHighlightEnabled && !eInkMode,
        eInkMode = eInkMode,
        globalFontMode = globalFontMode,
        motionPreference = motionPreference
    ) {
        CompositionLocalProvider(
            LocalReaderColors provides ReaderColors.Light,
            LocalReaderOpeningComplete provides backgroundWorkReady,
            com.huangder.lumibooks.ui.reader.LocalReaderOpeningDisplay provides
                com.huangder.lumibooks.ui.reader.readerOpeningDisplay(snapshotView,
                    snapshotDensity.density, snapshotDensity.fontScale, snapshotAppIsDark, snapshotFontMode),
            com.huangder.lumibooks.ui.reader.LocalReaderOpeningSnapshotSink provides
                openingSnapshotSink.takeIf { openingSnapshotsEnabled }
        ) {
            Box(Modifier.fillMaxSize().then(
                if (com.huangder.lumibooks.BuildConfig.BUILD_TYPE in com.huangder.lumibooks.BENCHMARK_BUILD_TYPES &&
                    firstContentDrawn && openingComplete && readerActive
                ) Modifier.semantics { testTagsAsResourceId = true }.testTag("reader_content_interactive")
                else Modifier
            )) {
            Box(Modifier.fillMaxSize().then(
                activeComicDialogBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier
            )) {
            if (isRasterPageFormat) {
                RasterReaderScreen(
                    bookId = bookId,
                    onNavigateBack = leaveReader,
                    onOpenBook = onOpenBook,
                    onFirstContentDrawn = reportFirstContent,
                    readerActive = readerActive,
                    consumeListeningResume = resumeListeningWhenVisible,
                    viewModel = viewModel
                )
            } else {
                ReaderScreen(
                    bookId = bookId,
                    onNavigateBack = leaveReader,
                    onFirstContentDrawn = reportFirstContent,
                    onInteractive = {},
                    onReaderPaperColorChanged = onReaderPaperColorChanged,
                    readerActive = readerActive,
                    consumeListeningResume = resumeListeningWhenVisible,
                    viewModel = viewModel
                )
            }
            }
            EpubComicSwitchDialog(viewModel, activeComicDialogBackdrop)
            }
        }
    }
}

@Composable
fun MainNavGraph(
    navController: NavHostController,
    startDestination: String = Screen.Home.route,
    initialBookshelfLayoutMode: Int? = null,
    entranceAnimationsEnabled: Boolean = true,
    bookOpenUsesHeroTransition: Boolean = true,
    predictiveBackEnabled: Boolean = true,
    requestedOpenBookId: String? = null,
    requestedReloadBookId: String? = null,
    readingPositionReloadToken: Long = 0L,
    requestedOpenBookDirect: Boolean = false,
    requestedOpenBookshelf: Boolean = false,
    requestedOpenStatistics: Boolean = false,
    requestedOpenFolderId: String? = null,
    requestedOpenHiddenLibrary: Boolean = false,
    onOpenBookRequestConsumed: () -> Unit = {},
    onOpenBookshelfRequestConsumed: () -> Unit = {},
    onOpenStatisticsRequestConsumed: () -> Unit = {},
    onOpenHiddenLibraryRequestConsumed: () -> Unit = {},
    onStartupContentDrawn: (() -> Unit)? = null,
    precomposeInactiveTabs: Boolean = true,
    prepareStartupTabs: Boolean = false,
    homeViewModel: HomeViewModel = hiltViewModel(),
    reduceTabSamplingInMotion: Boolean = false,
    showReaderStatusBar: Boolean = false,
) {
    val statisticsViewModel: StatisticsViewModel = hiltViewModel()
    var drawnStartupTabs by remember { mutableStateOf(emptySet<Int>()) }
    val startupTabsDrawn = drawnStartupTabs.size == mainTabRoutes.size
    val latestStartupContentDrawn by rememberUpdatedState(onStartupContentDrawn)
    val startupTabsToDraw = if (prepareStartupTabs && onStartupContentDrawn != null) {
        mainTabRoutes.indices.toSet() - drawnStartupTabs
    } else emptySet()
    val startupFinished = onStartupContentDrawn == null && !prepareStartupTabs
    LaunchedEffect(startupFinished) {
        if (startupFinished && drawnStartupTabs.size != mainTabRoutes.size) statisticsViewModel.prepare()
    }
    val shouldPrecomposeInactiveTabs by rememberUpdatedState(precomposeInactiveTabs)
    val mainStartDestination = when (startDestination) {
        Screen.Bookshelf.route -> Screen.Bookshelf.route
        Screen.Statistics.route -> Screen.Statistics.route
        else -> Screen.Home.route
    }
    val lastTabPrefs = LocalContext.current.getSharedPreferences("space_view", 0)
    val mainPagerState = rememberPagerState(
        initialPage = when {
            requestedOpenBookshelf -> 1
            requestedOpenStatistics -> 2
            mainStartDestination == Screen.Home.route -> lastTabPrefs.getInt("tab", 0).coerceIn(0, mainTabRoutes.lastIndex)
            else -> mainTabRoutes.indexOf(mainStartDestination)
        }
    ) { mainTabRoutes.size }
    val selectedTab by remember { derivedStateOf { mainPagerState.settledPage } }
    LaunchedEffect(selectedTab, startupFinished) {
        if (startupFinished) lastTabPrefs.edit().putInt("tab", selectedTab).apply()
    }
    val compactShelf = !currentAdaptiveWindowInfo().usesWideLayout
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val windowWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { screenWidthDp.dp.roundToPx() }
    val startupContext = LocalContext.current
    LaunchedEffect(startupFinished) {
        if (startupFinished && drawnStartupTabs.size != mainTabRoutes.size && compactShelf && selectedTab == 0) {
            homeViewModel.warmInitialGridCovers(windowWidthPx) {
                selectedTab == 0 && !mainPagerState.isScrollInProgress &&
                    navController.currentDestination?.route == mainStartDestination
            }
        }
    }
    val tabNavigationScope = rememberCoroutineScope()
    val mainTabSelection = remember { MainTabSelection() }
    var tabNavigationJob by remember { mutableStateOf<Job?>(null) }
    val reduceTransparency = LocalReduceTransparency.current
    val motionEnabled = LocalMotionEnabled.current
    LaunchedEffect(prepareStartupTabs, startupTabsDrawn) {
        if (!prepareStartupTabs || !startupTabsDrawn) return@LaunchedEffect

        coroutineScope {
            val libraryPreparation = async {
                homeViewModel.prepareForFirstInteraction(
                    windowWidthPx = windowWidthPx,
                    warmBookshelfCovers = compactShelf && selectedTab == 0
                )
            }
            val readerPreparation = async {
                com.huangder.lumibooks.util.performance.ReaderClassWarmup.prepare(startupContext.classLoader)
            }
            libraryPreparation.await()
            readerPreparation.await()
        }
        // The pager has already drawn each tab under the splash. Selecting them here
        // would resume hidden pages and block interaction on three invisible fades.
        latestStartupContentDrawn?.invoke()
    }
    val selectTab: (Int) -> Unit = { index ->
        tabNavigationJob?.cancel()
        tabNavigationJob = tabNavigationScope.launch {
            mainTabSelection.select(mainPagerState, index, motionEnabled)
        }
    }
    val bookReaderTransition = rememberBookReaderTransitionState()
    val readerFade = com.huangder.lumibooks.ui.animation.rememberReaderFadeState()
    val coverFlowEntrance = com.huangder.lumibooks.ui.animation.rememberCoverFlowEntranceState()
    val readerNavigationScope = rememberCoroutineScope()
    var showTransition by remember { mutableStateOf(false) }
    var transitionCover by remember { mutableStateOf<String?>(null) }
    var transitionTitle by remember { mutableStateOf("") }
    var transitionBookId by remember { mutableStateOf<String?>(null) }
    var readerReady by remember { mutableStateOf(false) }
    var pendingBookId by remember { mutableStateOf<String?>(null) }
    // Guards against a second open of the same book while the first is still on its way (a
    // double tap during the async lookups), which would push another reader or restart the
    // loading overlay over a reader already showing text.
    var openingReaderBookId by remember { mutableStateOf<String?>(null) }
    var firstBookWindowOpened by remember { mutableStateOf(false) }
    var waitingForFirstBookWindow by remember { mutableStateOf(false) }
    var pendingListeningResumeBookId by remember { mutableStateOf<String?>(null) }
    var openingReaderAt by remember { mutableStateOf(0L) }
    var tabBarVisible by remember { mutableStateOf(true) }
    // LUMI Space's handbook page asks for the whole screen; route resets above must not undo that.
    var spaceHidesTabBar by remember { mutableStateOf(false) }
    var bookshelfContextMenuVisible by remember { mutableStateOf(false) }
    var useMainReturnTabBarTransition by remember { mutableStateOf(false) }
    var previousRoute by remember { mutableStateOf<String?>(null) }
    var bookshelfOverlayProgress by remember { mutableFloatStateOf(0f) }
    // The progress changes on every frame of a bookshelf menu or search animation; composition
    // only needs to know whether an overlay is up, and the blur reads the value while drawing.
    val bookshelfOverlayActive by remember { derivedStateOf { bookshelfOverlayProgress > 0.01f } }
    val tabBarBlur = remember { com.huangder.lumibooks.ui.animation.QuantizedBlur() }
    var bookshelfSearchActive by remember { mutableStateOf(false) }
    var homeGoalSheetVisible by remember { mutableStateOf(false) }
    var showImportActions by remember { mutableStateOf(false) }
    var showImportConfirmation by remember { mutableStateOf(false) }
    var showImportDestination by remember { mutableStateOf(false) }
    var selectedImportBooks by remember { mutableStateOf(emptyList<SelectedImportBook>()) }
    var selectedImportBookUris by remember { mutableStateOf(emptySet<String>()) }
    var importCopiesIntoApp by remember { mutableStateOf(true) }
    var importRequestFolderId by remember { mutableStateOf<String?>(null) }
    var isPreparingImport by remember { mutableStateOf(false) }
    var importPreparationGeneration by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    var transientMessage by remember { mutableStateOf<String?>(null) }
    var showArchivedNotice by remember { mutableStateOf(false) }
    if (showArchivedNotice) {
        com.huangder.lumibooks.ui.components.LiquidGlassAlertDialog(
            onDismissRequest = { showArchivedNotice = false },
            titleText = stringResource(R.string.archived_books_title),
            text = { Text(stringResource(R.string.archive_reader_message)) },
            actions = listOf(
                com.huangder.lumibooks.ui.components.AppDialogAction(stringResource(R.string.archived_books_title), {
                    showArchivedNotice = false
                    com.huangder.lumibooks.ui.privacy.openArchivedBooks(context)
                }),
                com.huangder.lumibooks.ui.components.AppDialogAction(stringResource(R.string.back),
                    { showArchivedNotice = false }, com.huangder.lumibooks.ui.components.AppDialogActionRole.Cancel)
            )
        )
    }
    var pendingCloudBook by remember { mutableStateOf<Book?>(null) }
    var pendingBackupBook by remember { mutableStateOf<Book?>(null) }
    var pickingBackupBookId by rememberSaveable { mutableStateOf<String?>(null) }
    val backupFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pickingBackupBookId
        pickingBackupBookId = null
        if (uri != null && target != null) readerNavigationScope.launch {
            try {
                if (homeViewModel.attachBackupFile(target, uri)) {
                    transientMessage = context.getString(R.string.backup_file_attached)
                } else transientMessage = context.getString(R.string.backup_file_failed)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                transientMessage = context.getString(R.string.backup_file_failed)
            }
        }
    }
    var autoOpenDownloadedBookId by remember { mutableStateOf<String?>(null) }
    var cloudOpenSource by remember {
        mutableStateOf<Triple<String, Rect?, com.huangder.lumibooks.ui.animation.BookReaderPresentation?>?>(null)
    }
    val notificationBannerState = remember { com.huangder.lumibooks.ui.components.NotificationBannerState() }
    val hazeState = remember { HazeState() }
    val eInkMode = LocalEInkMode.current
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !eInkMode
    val scrollActivity = remember(tabNavigationScope, reduceTabSamplingInMotion, isLiquidGlass, reduceTransparency) {
        if (reduceTabSamplingInMotion && isLiquidGlass && !reduceTransparency) {
            MainTabScrollActivity(tabNavigationScope)
        } else null
    }
    // Landscape windows (where height is scarce) move the tabs to a start-edge rail,
    // following the iPhone Duo landscape layout; portrait tablets keep the bottom capsule.
    val useSideNavigation = currentAdaptiveWindowInfo().usesSideChrome
    val layoutDirection = LocalLayoutDirection.current
    val sideNavigationReserve = if (useSideNavigation) {
        WindowInsets.safeDrawing.asPaddingValues().calculateStartPadding(layoutDirection) +
            verticalTabRailReserve()
    } else {
        0.dp
    }
    // Listening mini player: shown with the main tabs while a book is read aloud. Inside the
    // app it replaces the cross-app subtitle window, which now appears only after leaving the app.
    val listeningMiniPlayerViewModel: ListeningMiniPlayerViewModel = hiltViewModel()
    val currentListeningPlayer by listeningMiniPlayerViewModel.state.collectAsStateWithLifecycle()
    val navigationState = remember(homeViewModel) {
        homeViewModel.uiState.map { it.forNavigation() }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }
    val homeUiState by navigationState.collectAsStateWithLifecycle(initialValue = homeViewModel.uiState.value.forNavigation())
    val hiddenLockViewModel: com.huangder.lumibooks.ui.privacy.HiddenLibraryLockViewModel = hiltViewModel()
    val hiddenUnlocked by hiddenLockViewModel.unlocked.collectAsState()
    val hiddenBookIds = homeUiState.hiddenBookIds
    val listeningPlayer = currentListeningPlayer?.takeIf { hiddenUnlocked || (!it.isHidden && it.bookId !in hiddenBookIds) }
    val homeBarCollapseState = rememberHomeBarCollapseState()
    androidx.compose.runtime.SideEffect { homeBarCollapseState.enabled = listeningPlayer != null && !useSideNavigation }
    // The statistics tab's shortcut menu grows out of the bottom bar.
    val statisticsMenu = com.huangder.lumibooks.ui.components.rememberTabMenuState()
    LaunchedEffect(selectedTab) {
        homeBarCollapseState.expand()
        statisticsMenu.close()
    }
    val listeningPlayerReserve = if (listeningPlayer != null) HomeBarPlayerReserve else 0.dp
    val mainNavigationInsets = if (useSideNavigation) {
        MainNavigationInsets(start = sideNavigationReserve, bottomBar = false, bottomAccessory = listeningPlayerReserve)
    } else {
        MainNavigationInsets(bottomAccessory = listeningPlayerReserve)
    }
    val glassBackdropBackground = AppColors.WindowBg
    val liquidGlassBackdrop = rememberLayerBackdrop(onDraw = {
        drawRect(glassBackdropBackground)
        drawContent()
    })
    val openingAppIsDark = LocalIsDarkTheme.current
    val openingView = androidx.compose.ui.platform.LocalView.current
    val openingDensity = androidx.compose.ui.platform.LocalDensity.current
    val openingFontMode = LocalGlobalFontMode.current
    val openingPaperColor = AppColors.PageBg
    val authorizedStorageManager = remember { com.huangder.lumibooks.util.AuthorizedStorageManager() }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (showImportActions) {
            val candidates = uris.mapNotNull { uri ->
                val name = FileUtils.getBookImportName(context, uri) ?: return@mapNotNull null
                SelectedImportBook(
                    uri = uri,
                    name = name,
                    sourceDocumentKey = authorizedStorageManager.documentKey(uri),
                    sourceLastModified = authorizedStorageManager.queryLastModified(context, uri),
                    sourceSize = com.huangder.lumibooks.util.BookFileAccess.size(context, uri.toString())
                )
            }.distinctBy { it.uri.toString() }
            if (candidates.isNotEmpty()) {
                isPreparingImport = false
                showImportActions = false
                homeViewModel.importBooks(
                    context = context,
                    uris = candidates.map { it.uri },
                    targetFolderId = importRequestFolderId
                )
                importRequestFolderId = null
            }
        }
    }
    val directoryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null && showImportActions) {
            val requestGeneration = importPreparationGeneration + 1
            importPreparationGeneration = requestGeneration
            isPreparingImport = true
            homeViewModel.authorizeBookDirectory(context, uri) { candidates ->
                if (showImportActions && importPreparationGeneration == requestGeneration) {
                    isPreparingImport = false
                    val selected = candidates.map { candidate ->
                        SelectedImportBook(
                            uri = candidate.uri,
                            name = candidate.name,
                            sourceDirectoryUri = candidate.sourceDirectoryUri,
                            sourceDirectoryName = candidate.sourceDirectoryName,
                            sourceRelativeDirectory = candidate.sourceRelativeDirectory,
                            sourceDirectoryDocumentUri = candidate.sourceDirectoryDocumentUri,
                            sourceDocumentKey = candidate.sourceDocumentKey,
                            sourceLastModified = candidate.sourceLastModified,
                            sourceSize = candidate.sourceSize,
                            sourceDirectoryBindings = candidate.sourceDirectoryBindings
                        )
                    }
                    if (selected.isNotEmpty()) {
                        selectedImportBooks = selected
                        selectedImportBookUris = emptySet()
                        importCopiesIntoApp = false
                        showImportActions = false
                        showImportConfirmation = true
                    }
                }
            }
        } else {
            isPreparingImport = false
        }
    }
    val folderBooksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val selectedUris = AuthorizedFolderBooksActivity.selectedUrisFrom(result.data)
        if (result.resultCode == Activity.RESULT_OK && selectedUris.isNotEmpty()) {
            homeViewModel.resolveAuthorizedFolderFiles(selectedUris) { files ->
                if (files.isNotEmpty()) {
                    selectedImportBooks = files.map { it.toSelectedImportBook() }
                    selectedImportBookUris = files.mapTo(linkedSetOf()) { it.uri.toString() }
                    importCopiesIntoApp = false
                    importRequestFolderId = null
                    showImportActions = false
                    showImportDestination = true
                }
            }
        }
    }
    // Keep the import sheet in place underneath the remote page so returning restores the same
    // import choices without an intermediate dismissal.
    val openRemoteLibrary: (com.huangder.lumibooks.data.remote.RemoteSourceType) -> Unit = { type ->
        val folderId = importRequestFolderId
        context.startActivity(
            com.huangder.lumibooks.ui.home.remote.RemoteLibraryActivity.createIntent(context, type, folderId)
        )
    }
    val startAuthorizedRefresh: (Boolean) -> Unit = { keepActionSheet ->
        val requestGeneration = importPreparationGeneration + 1
        importPreparationGeneration = requestGeneration
        isPreparingImport = true
        showImportConfirmation = false
        if (!keepActionSheet) showImportActions = false
        homeViewModel.scanAuthorizedBookDirectories(context) { candidates ->
            if (importPreparationGeneration != requestGeneration) return@scanAuthorizedBookDirectories
            isPreparingImport = false
            val selected = candidates.map { candidate ->
                SelectedImportBook(
                    uri = candidate.uri,
                    name = candidate.name,
                    sourceDirectoryUri = candidate.sourceDirectoryUri,
                    sourceDirectoryName = candidate.sourceDirectoryName,
                    sourceRelativeDirectory = candidate.sourceRelativeDirectory,
                    sourceDirectoryDocumentUri = candidate.sourceDirectoryDocumentUri,
                    sourceDocumentKey = candidate.sourceDocumentKey,
                    sourceLastModified = candidate.sourceLastModified,
                    sourceSize = candidate.sourceSize,
                    sourceDirectoryBindings = candidate.sourceDirectoryBindings
                )
            }
            if (selected.isNotEmpty()) {
                selectedImportBooks = selected
                selectedImportBookUris = emptySet()
                importCopiesIntoApp = false
                showImportActions = false
                showImportConfirmation = true
            }
        }
    }
    suspend fun openCheckedLocalBook(
        book: Book,
        animated: Boolean = true,
        sourceBounds: Rect? = null,
        downloadState: com.huangder.lumibooks.data.sync.BookDownloadState? = null,
        sourcePresentation: com.huangder.lumibooks.ui.animation.BookReaderPresentation? = null,
        fadeOpen: Boolean = false,
        resumeListening: Boolean = false,
        turnstile: Boolean = false,
        requestedAt: Long = android.os.SystemClock.elapsedRealtime()
    ) {
        if (book.isMissing) {
            transientMessage = context.getString(R.string.book_file_unavailable)
            return
        }
        if (waitingForFirstBookWindow) return
        val now = android.os.SystemClock.uptimeMillis()
        val top = navController.currentBackStackEntry
        if (top?.destination?.route == Screen.Reader.route && top.arguments?.getString("bookId") == book.id) return
        if (openingReaderBookId == book.id && now - openingReaderAt < READER_OPEN_GUARD_MS) return
        openingReaderBookId = book.id
        openingReaderAt = now
        pendingListeningResumeBookId = book.id.takeIf { resumeListening }
        ReaderOpenPerformance.start(book.id, requestedAt)
        val supportsOriginalEbook = book.format == BookFormat.EPUB || book.format.isKindle
        fun openingDisplay() = readerOpeningDisplay(
            openingView, openingDensity.density, openingDensity.fontScale, openingAppIsDark, openingFontMode
        )
        val display = openingDisplay().takeUnless { resumeListening }
        val usesAnimatedPreview = animated && !eInkMode && entranceAnimationsEnabled &&
            (fadeOpen || bookOpenUsesHeroTransition)
        val openingAppearance = if (usesAnimatedPreview) {
            try {
                val (paper, key) = homeViewModel.openingAppearance(book, openingAppIsDark, display)
                val page = key?.let { homeViewModel.loadOpeningPage(book.id, it) }
                paper to page
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                traceOpeningSnapshot("open_preview_failed_${error.javaClass.simpleName}")
                null
            }
        } else null
        if (openingReaderBookId != book.id || openingReaderAt != now ||
            navController.currentBackStackEntry?.id != top?.id) return
        val openingPage = openingAppearance?.second?.takeIf {
            openingDisplay() == display
        }?.asImageBitmap()
        val paperColor = openingAppearance?.first

        fun openWithFade(style: com.huangder.lumibooks.ui.animation.ReaderFadeStyle) {
            if (bookReaderTransition.activeBookId != null) bookReaderTransition.fallbackToLibrary()
            transitionBookId = null
            pendingBookId = null
            readerReady = false
            showTransition = false
            ReaderOpenPerformance.recordDiagnosticEvent(book.id, "opening_animation_started",
                attributes = mapOf("style" to style.name))
            readerFade.open(
                bookId = book.id,
                paper = paperColor?.let { Color(readerTransitionPaperColor(it)) } ?: openingPaperColor,
                page = openingPage,
                style = style,
                prepareUnderFade = supportsOriginalEbook
            ) { navController.navigate(Screen.Reader.createRoute(book.id)) }
        }
        if (eInkMode) {
            transitionBookId = book.id
            navController.navigate(Screen.Reader.createRoute(book.id))
        } else if (!animated) {
            transitionBookId = null
            readerReady = false
            showTransition = false
            navController.navigate(Screen.Reader.createRoute(book.id))
        } else if (fadeOpen && entranceAnimationsEnabled) {
            openWithFade(if (turnstile) com.huangder.lumibooks.ui.animation.ReaderFadeStyle.Turnstile
                else com.huangder.lumibooks.ui.animation.ReaderFadeStyle.Fade)
        } else if (entranceAnimationsEnabled && bookOpenUsesHeroTransition) {
            readerReady = false
            showTransition = false
            pendingBookId = null
            val started = bookReaderTransition.startOpen(
                book = book,
                downloadState = downloadState,
                sourceBounds = sourceBounds,
                sourceCornerRadiusDp = 0f,
                sourcePresentation = sourcePresentation,
                initialPaperColorArgb = paperColor,
                openingSnapshot = openingPage,
                holdCoverForReader = supportsOriginalEbook && !book.isHidden
            )
            if (started) {
                ReaderOpenPerformance.recordDiagnosticEvent(book.id, "opening_animation_started",
                    attributes = mapOf("style" to bookReaderTransition.presentation.name))
                if (!firstBookWindowOpened && supportsOriginalEbook && openingPage != null &&
                    bookReaderTransition.presentation == com.huangder.lumibooks.ui.animation.BookReaderPresentation.Window
                ) {
                    // Let the bitmap-only motion finish before cold reader navigation and
                    // ViewModel construction can take frames from it.
                    val session = bookReaderTransition.sessionId
                    waitingForFirstBookWindow = true
                    traceOpeningSnapshot("first_window_motion_started")
                    try {
                        snapshotFlow {
                            bookReaderTransition.windowMotionComplete ||
                                bookReaderTransition.sessionId != session ||
                                bookReaderTransition.activeBookId != book.id
                        }.first { it }
                        if (bookReaderTransition.sessionId != session ||
                            bookReaderTransition.activeBookId != book.id ||
                            navController.currentBackStackEntry?.id != top?.id
                        ) {
                            if (bookReaderTransition.sessionId == session &&
                                bookReaderTransition.activeBookId == book.id) {
                                bookReaderTransition.fallbackToLibrary()
                            }
                            ReaderOpenPerformance.cancel(book.id)
                            return
                        }
                        traceOpeningSnapshot("first_window_motion_complete")
                    } finally {
                        waitingForFirstBookWindow = false
                    }
                }
                firstBookWindowOpened = true
                navController.navigate(Screen.Reader.createRoute(book.id))
            } else if (supportsOriginalEbook) {
                openWithFade(com.huangder.lumibooks.ui.animation.ReaderFadeStyle.Fade)
            } else {
                bookReaderTransition.fallbackToLibrary()
                transitionBookId = book.id
                transitionCover = book.coverPath
                transitionTitle = book.title
                showTransition = true
                pendingBookId = book.id
            }
        } else {
            transitionBookId = book.id
            transitionCover = book.coverPath
            transitionTitle = book.title
            readerReady = false
            showTransition = true
            pendingBookId = book.id
        }
    }

    fun openLocalBook(
        book: Book,
        animated: Boolean = true,
        sourceBounds: Rect? = null,
        downloadState: com.huangder.lumibooks.data.sync.BookDownloadState? = null,
        sourcePresentation: com.huangder.lumibooks.ui.animation.BookReaderPresentation? = null,
        fadeOpen: Boolean = false,
        resumeListening: Boolean = false,
        turnstile: Boolean = false
    ) {
        val requestedAt = android.os.SystemClock.elapsedRealtime()
        readerNavigationScope.launch {
            try {
                val latest = homeViewModel.latestBook(book.id) ?: return@launch
                if (latest.isArchived) showArchivedNotice = true
                else openCheckedLocalBook(latest, animated, sourceBounds, downloadState, sourcePresentation, fadeOpen,
                    resumeListening, turnstile, requestedAt)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
            } catch (error: Exception) { transientMessage = error.message }
        }
    }

    fun openBookRouteWithoutBook(bookId: String) {
        ReaderOpenPerformance.start(bookId)
        transitionBookId = null
        readerReady = false
        showTransition = false
        navController.navigate(Screen.Reader.createRoute(bookId))
    }

    fun requestOpenBook(book: Book, sourceBounds: Rect? = null,
        sourcePresentation: com.huangder.lumibooks.ui.animation.BookReaderPresentation? = null,
        fadeOpen: Boolean = false, turnstile: Boolean = false) {
        val requestedAt = android.os.SystemClock.elapsedRealtime()
        readerNavigationScope.launch {
            try {
                val latest = homeViewModel.latestBook(book.id) ?: return@launch
                if (latest.isArchived) {
                    showArchivedNotice = true
                } else if (latest.needsBackupFile) {
                    pendingBackupBook = latest
                } else if (latest.isCloudOnly) {
                    cloudOpenSource = Triple(latest.id, sourceBounds, sourcePresentation)
                    if (homeViewModel.uiState.value.downloadStates[latest.id] is com.huangder.lumibooks.data.sync.BookDownloadState.Downloading) {
                        autoOpenDownloadedBookId = latest.id
                    } else pendingCloudBook = latest
                } else {
                    openCheckedLocalBook(latest, sourceBounds = sourceBounds,
                        downloadState = homeViewModel.uiState.value.downloadStates[latest.id], sourcePresentation = sourcePresentation,
                        fadeOpen = fadeOpen, turnstile = turnstile, requestedAt = requestedAt)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
            } catch (error: Exception) { transientMessage = error.message }
        }
    }

    fun requestOpenBook(
        bookId: String,
        coverPath: String?,
        title: String,
        sourceBounds: Rect? = null,
        animated: Boolean = true,
        resumeListening: Boolean = false
    ) {
        val requestedAt = android.os.SystemClock.elapsedRealtime()
        readerNavigationScope.launch {
            try {
                // An id from a note, report or shortcut may outlive the shelf snapshot.
                val latest = homeViewModel.latestBook(bookId)
                if (latest?.isArchived == true) {
                    showArchivedNotice = true
                } else if (latest?.needsBackupFile == true) {
                    pendingBackupBook = latest
                } else if (latest?.isCloudOnly == true) {
                    if (homeViewModel.uiState.value.downloadStates[bookId] is com.huangder.lumibooks.data.sync.BookDownloadState.Downloading) {
                        autoOpenDownloadedBookId = bookId
                    } else pendingCloudBook = latest
                } else if (latest != null) {
                    // Hidden-book access is checked by the reader's existing passcode gate.
                    openCheckedLocalBook(latest, animated = animated, sourceBounds = sourceBounds,
                        downloadState = homeViewModel.uiState.value.downloadStates[bookId],
                        resumeListening = resumeListening, requestedAt = requestedAt)
                } else if (!animated) {
                    openBookRouteWithoutBook(bookId)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
            } catch (error: Exception) { transientMessage = error.message }
        }
    }
    val snackbarMessage = transientMessage
        ?: homeUiState.importMessage
        ?: homeUiState.tagMessage
        ?: homeUiState.error
    val homeLastReadBook = homeUiState.lastReadBook
    val recentOriginalBookId = homeLastReadBook?.takeIf { it.format.supportsBookLayout && !it.isHidden }?.id
    LaunchedEffect(startupFinished, recentOriginalBookId, openingView, openingDensity, openingAppIsDark,
        openingFontMode, eInkMode, entranceAnimationsEnabled) {
        if (!startupFinished || recentOriginalBookId == null || eInkMode || !entranceAnimationsEnabled ||
            navController.currentDestination?.route != mainStartDestination) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        val display = readerOpeningDisplay(
            openingView, openingDensity.density, openingDensity.fontScale, openingAppIsDark, openingFontMode
        ) ?: return@LaunchedEffect
        try {
            homeViewModel.warmRecentOpeningPage(recentOriginalBookId, display)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            traceOpeningSnapshot("warm_preview_failed_${error.javaClass.simpleName}")
        }
    }
    fun openHiddenBook(book: Book, sourceBounds: Rect?) {
        requestOpenBook(book, sourceBounds)
    }
    fun openHiddenLibrary() {
        if (navController.currentDestination?.route == mainStartDestination) {
            navController.navigate(Screen.HiddenLibrary.route) { launchSingleTop = true }
        }
    }

    val archiveLocationHint = stringResource(R.string.archive_book_location_hint)
    LaunchedEffect(snackbarMessage) {
        val message = snackbarMessage ?: return@LaunchedEffect
        val archiveNotice = homeUiState.archiveNoticePending && homeUiState.importMessage == message
        if (archiveNotice) homeViewModel.clearArchiveNotice()
        notificationBannerState.show(
            if (archiveNotice) {
                com.huangder.lumibooks.ui.components.BannerMessage(
                    title = message,
                    body = archiveLocationHint,
                    onClick = { com.huangder.lumibooks.ui.privacy.openArchivedBooks(context) },
                    durationMillis = 3_000L
                )
            } else {
                com.huangder.lumibooks.ui.components.BannerMessage(title = message)
            }
        )
        when {
            transientMessage == message -> transientMessage = null
            homeUiState.importMessage == message -> homeViewModel.clearImportMessage()
            homeUiState.tagMessage == message -> homeViewModel.clearTagMessage()
            homeUiState.error == message -> homeViewModel.clearError()
        }
    }

    LaunchedEffect(homeViewModel) {
        homeViewModel.downloadedBooks.collect { book ->
            if (autoOpenDownloadedBookId == book.id) {
                autoOpenDownloadedBookId = null
                pendingCloudBook = null
                val source = cloudOpenSource?.takeIf { it.first == book.id }
                cloudOpenSource = null
                openLocalBook(book, sourceBounds = source?.second, sourcePresentation = source?.third)
            }
        }
    }

    LaunchedEffect(requestedOpenBookId, requestedOpenBookDirect, homeUiState.isLoading) {
        val requestedId = requestedOpenBookId ?: return@LaunchedEffect
        if (showImportActions || showImportConfirmation || showImportDestination) {
            importPreparationGeneration++
            isPreparingImport = false
            showImportActions = false
            showImportConfirmation = false
            showImportDestination = false
            selectedImportBooks = emptyList()
            selectedImportBookUris = emptySet()
        }
        if (homeUiState.isLoading && !requestedOpenBookDirect) return@LaunchedEffect
        val currentReaderBookId = navController.currentBackStackEntry
            ?.arguments
            ?.getString("bookId")
        if (currentReaderBookId != requestedId) {
            val requestedBook = homeViewModel.findBook(requestedId)
            requestOpenBook(
                requestedId,
                requestedBook?.coverPath,
                requestedBook?.title.orEmpty(),
                animated = !requestedOpenBookDirect
            )
        }
        onOpenBookRequestConsumed()
    }

    LaunchedEffect(requestedOpenBookshelf) {
        if (!requestedOpenBookshelf) return@LaunchedEffect
        tabNavigationJob?.cancel()
        mainPagerState.scrollToPage(1)
        if (navController.currentDestination?.route != mainStartDestination) {
            navController.popBackStack(mainStartDestination, inclusive = false)
        }
        if (requestedOpenFolderId == null) onOpenBookshelfRequestConsumed()
    }

    LaunchedEffect(requestedOpenStatistics) {
        if (!requestedOpenStatistics) return@LaunchedEffect
        tabNavigationJob?.cancel()
        mainPagerState.scrollToPage(2)
        if (navController.currentDestination?.route != mainStartDestination) {
            navController.popBackStack(mainStartDestination, inclusive = false)
        }
        onOpenStatisticsRequestConsumed()
    }

    // 监听路由变化，从阅读页/设置页返回时延迟显示 TabBar
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route
    LaunchedEffect(currentRoute) {
        // The reader is on screen: the top-of-stack check takes over from the open guard.
        if (currentRoute == Screen.Reader.route) openingReaderBookId = null
        else pendingListeningResumeBookId = null
    }

    // Leaving the hidden pages for the main tabs locks them again. The first route seen after
    // composition is skipped, so the settings entry (unlock, then navigate here) keeps its unlock.
    var routeBeforeLockCheck by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentRoute) {
        val previous = routeBeforeLockCheck
        routeBeforeLockCheck = currentRoute
        if (currentRoute == mainStartDestination && previous != null && previous != mainStartDestination) {
            hiddenLockViewModel.lockSession()
        }
    }
    LaunchedEffect(requestedOpenHiddenLibrary) {
        if (!requestedOpenHiddenLibrary) return@LaunchedEffect
        tabNavigationJob?.cancel()
        mainPagerState.scrollToPage(1)
        // One navigation, so the back stack never surfaces the main tabs (which would re-lock).
        navController.navigate(Screen.HiddenLibrary.route) {
            popUpTo(mainStartDestination)
            launchSingleTop = true
        }
        onOpenHiddenLibraryRequestConsumed()
    }
    LaunchedEffect(bookReaderTransition.closeNavigationReady) {
        if (bookReaderTransition.consumeCloseNavigation()) {
            navController.popBackStack()
        }
    }
    LaunchedEffect(currentRoute, bookReaderTransition.phase) {
        if (currentRoute != Screen.Reader.route &&
            bookReaderTransition.phase == BookReaderTransitionPhase.Closing
        ) {
            bookReaderTransition.completeCloseAfterNavigation()
        }
    }
    val visibleEntries by navController.visibleEntries.collectAsState()
    val canCaptureNavigationBackdrop = navigationBackdropCaptureAllowed(
        currentRoute, visibleEntries.map { it.destination.route }
    )
    var lastMainRoute by rememberSaveable {
        mutableStateOf(when {
            requestedOpenBookshelf -> Screen.Bookshelf.route
            requestedOpenStatistics -> Screen.Statistics.route
            else -> mainStartDestination
        })
    }
    var bookshelfFolderOpen by rememberSaveable { mutableStateOf(requestedOpenFolderId != null) }
    var bookshelfCurrentFolderId by rememberSaveable { mutableStateOf(requestedOpenFolderId) }
    val windowConfiguration = androidx.compose.ui.platform.LocalConfiguration.current
    var bookshelfHeaderBottom by remember(windowConfiguration.screenWidthDp, windowConfiguration.screenHeightDp, windowConfiguration.fontScale) {
        mutableFloatStateOf(0f)
    }
    val activeMainRoute = mainTabRoutes[selectedTab]
    val backgroundRoute = if (requestedOpenBookshelf) Screen.Bookshelf.route
        else if (requestedOpenStatistics) Screen.Statistics.route
        else if (currentRoute == mainStartDestination) activeMainRoute else lastMainRoute
    androidx.compose.runtime.SideEffect { lastMainRoute = backgroundRoute }
    val backgroundScene = when {
        backgroundRoute != Screen.Bookshelf.route -> LumiBackgroundScene.HOME
        bookshelfFolderOpen -> LumiBackgroundScene.SECONDARY
        else -> LumiBackgroundScene.BOOKSHELF
    }

    if (currentRoute == Screen.Reader.route) {
        // Keep one owner while switching between PDF and parsed TXT reader entries.
        ImmersiveMode(showStatusBar = showReaderStatusBar)
    } else {
        MainSystemBarStyle()
    }
    LaunchedEffect(currentRoute, selectedTab, showTransition) {
        val fullScreenRoutes = setOf(Screen.Reader.route, Screen.HiddenLibrary.route)
        val returningFromReader = previousRoute in fullScreenRoutes &&
            currentRoute != null &&
            currentRoute !in fullScreenRoutes
        if (currentRoute != mainStartDestination || selectedTab != 0) {
            homeGoalSheetVisible = false
        }
        if (currentRoute != mainStartDestination || selectedTab != 1) {
            bookshelfOverlayProgress = 0f
            bookshelfContextMenuVisible = false
        }
        if (currentRoute in fullScreenRoutes || showTransition) {
            tabBarVisible = false
            useMainReturnTabBarTransition = false
        } else if (returningFromReader) {
            useMainReturnTabBarTransition = true
            tabBarVisible = true
        } else {
            if (!eInkMode) {
                delay(delayMillis(800L))
            }
            useMainReturnTabBarTransition = false
            tabBarVisible = true
        }
        previousRoute = currentRoute
    }

    // Navigate immediately so the reader can load behind the original loading page.
    // The overlay intentionally receives no source bounds: there is no connected-cover
    // transition, only the established loading surface.
    LaunchedEffect(showTransition, transitionBookId) {
        // Safety net for the hidden reader above: never keep it hidden indefinitely.
        if (!showTransition) return@LaunchedEffect
        delay(LOADING_PAGE_READY_TIMEOUT_MS)
        if (showTransition && !readerReady) readerReady = true
    }
    LaunchedEffect(pendingBookId) {
        val bookId = pendingBookId ?: return@LaunchedEffect
        if (!showTransition) return@LaunchedEffect
        navController.navigate(Screen.Reader.createRoute(bookId))
        pendingBookId = null
    }

    val themePageGroup = when {
        currentRoute == Screen.Settings.route -> com.huangder.lumibooks.ui.theme.AppPageGroup.SETTINGS
        currentRoute == Screen.HiddenLibrary.route || currentRoute == Screen.Notes.route ->
            com.huangder.lumibooks.ui.theme.AppPageGroup.LIBRARY
        backgroundRoute == Screen.Bookshelf.route -> com.huangder.lumibooks.ui.theme.AppPageGroup.LIBRARY
        backgroundRoute == Screen.Statistics.route -> com.huangder.lumibooks.ui.theme.AppPageGroup.STATISTICS
        backgroundRoute == Screen.Home.route -> com.huangder.lumibooks.ui.theme.AppPageGroup.HOME
        else -> com.huangder.lumibooks.ui.theme.AppPageGroup.GLOBAL
    }
    val spaceChoice by homeViewModel.spaceHomeChoice.collectAsStateWithLifecycle()
    var welcomed by remember { mutableStateOf(lastTabPrefs.getBoolean("entered", false)) }
    // Mount the opaque page under the splash. Only its choreography waits for startup.
    val showWelcome = !welcomed && spaceChoice == true && selectedTab == 0 &&
        (currentRoute == null || currentRoute == mainStartDestination)
    val welcomeWave = remember(showWelcome) { if (showWelcome) SpaceWave() else null }
    CompositionLocalProvider(LocalPredictiveBackEnabled provides predictiveBackEnabled,
        com.huangder.lumibooks.ui.components.LocalSpaceHomeActive provides (spaceChoice == true),
        LocalSpaceWave provides welcomeWave,
        LocalCoverFlowEntrance provides coverFlowEntrance,
        LocalReaderStatusBarVisible provides showReaderStatusBar,
        com.huangder.lumibooks.ui.theme.LocalAppPageGroup provides themePageGroup) {
    LumiBackgroundHost(
        scene = backgroundScene,
        modifier = Modifier.fillMaxSize(),
        bookshelfHeaderBottom = bookshelfHeaderBottom,
        backgroundBackdrop = liquidGlassBackdrop
    ) {
    val hasThemeBackground = LocalLumiBackgroundPresent.current
    val captureThemedNavigation = isLiquidGlass && hasThemeBackground && canCaptureNavigationBackdrop
    // Floating controls are drawn outside the NavHost. Keep this capture private to them
    // so glass controls inside the recorded pages can continue to sample the artwork safely.
    val themedNavigationBackdrop = if (captureThemedNavigation) rememberLayerBackdrop() else null
    val floatingControlsBackdrop = if (themedNavigationBackdrop != null) {
        rememberCombinedBackdrop(liquidGlassBackdrop, themedNavigationBackdrop)
    } else liquidGlassBackdrop
    LiquidGlassMenuHost(
        modifier = Modifier.fillMaxSize(),
        backdrop = liquidGlassBackdrop.takeIf {
            isLiquidGlass && canCaptureNavigationBackdrop
        }
    ) {
        LiquidGlassDialogHost(
            modifier = Modifier.fillMaxSize(),
            backdrop = liquidGlassBackdrop.takeIf {
                isLiquidGlass && canCaptureNavigationBackdrop
            }
        ) {
        com.huangder.lumibooks.ui.components.FullscreenOverlayHost {
        ConfigurableNavigationBack(
            predictiveBackEnabled = predictiveBackEnabled,
            bridgeEnabled = currentRoute != null && (
                navController.previousBackStackEntry != null ||
                    selectedTab != mainTabRoutes.indexOf(mainStartDestination) ||
                    (selectedTab == 1 && bookshelfFolderOpen)
                )
        ) {
            ConfigurableBackHandler(
                enabled = currentRoute == mainStartDestination &&
                    selectedTab != mainTabRoutes.indexOf(mainStartDestination)
            ) {
                selectTab(mainTabRoutes.indexOf(mainStartDestination))
            }
            // 主内容
            // Cover motion is rendered by BookHeroWindowOverlay without resizing library cells.
            // The tab bar samples this box: it holds both the persistent main tabs and NavHost.
            Box(
                Modifier
                    .fillMaxSize()
                    .then(welcomeWave?.incomingLayer ?: Modifier)
                    .then(
                        if (canCaptureNavigationBackdrop && isLiquidGlass && !hasThemeBackground) {
                            Modifier.layerBackdrop(liquidGlassBackdrop)
                        } else if (canCaptureNavigationBackdrop && !eInkMode && !reduceTransparency) {
                            Modifier.haze(hazeState)
                        } else {
                            Modifier
                        }
                    )
                    .then(themedNavigationBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
            ) {
            NavHost(
                navController = navController,
                startDestination = mainStartDestination,
                enterTransition = { fadeIn(tween(700)) },
                exitTransition = { fadeOut(tween(700)) },
                modifier = Modifier.fillMaxSize()
            ) {
            composable(
                route = mainStartDestination,
                enterTransition = { if (eInkMode) EnterTransition.None else null },
                exitTransition = {
                    when {
                        readerFade.libraryHoldMillis > 0 && targetState.destination.route == Screen.Reader.route ->
                            scaleOut(targetScale = 1f, animationSpec = tween(readerFade.libraryHoldMillis))
                        eInkMode || readerFade.visible -> ExitTransition.None
                        // Into the hidden library: the shelf recedes while the vault comes forward.
                        targetState.destination.route == Screen.HiddenLibrary.route ->
                            fadeOut(tween(200, easing = FastOutSlowInEasing)) +
                                scaleOut(targetScale = 0.97f, animationSpec = tween(220, easing = FastOutSlowInEasing))
                        targetState.destination.route == Screen.Reader.route &&
                            bookReaderTransition.usesHeroTransition -> scaleOut(
                            targetScale = 1f,
                            animationSpec = tween(
                                durationMillis =
                                    com.huangder.lumibooks.ui.animation.BookReaderMotion.WINDOW_DURATION_MS,
                                easing = LinearEasing
                            )
                        )
                        else -> null
                    }
                },
                popEnterTransition = {
                    if (eInkMode || readerFade.visible) {
                        EnterTransition.None
                    } else if (initialState.destination.route == Screen.HiddenLibrary.route) {
                        fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                            scaleIn(initialScale = 0.97f, animationSpec = tween(260, easing = FastOutSlowInEasing))
                    } else if (
                        initialState.destination.route == Screen.Reader.route &&
                        bookReaderTransition.usesHeroTransition
                    ) {
                        EnterTransition.None
                    } else if (initialState.destination.route == Screen.Reader.route) {
                        fadeIn(tween(300, easing = FastOutSlowInEasing)) + scaleIn(
                            initialScale = 0.985f,
                            animationSpec = tween(320, easing = FastOutSlowInEasing)
                        )
                    } else {
                        null
                    }
                },
                popExitTransition = { if (eInkMode) ExitTransition.None else null }
            ) {
                // The main tabs are composed once, outside NavHost, below this transparent
                // placeholder; see the persistent layer after NavHost.
            }

            composable(
                route = Screen.HiddenLibrary.route,
                enterTransition = {
                    if (eInkMode) EnterTransition.None
                    else fadeIn(tween(240, delayMillis = 40, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 1.03f, animationSpec = tween(280, easing = FastOutSlowInEasing))
                },
                exitTransition = {
                    if (bookReaderTransition.usesHeroTransition) scaleOut(
                        targetScale = 1f,
                        animationSpec = tween(
                            com.huangder.lumibooks.ui.animation.BookReaderMotion.WINDOW_DURATION_MS,
                            easing = LinearEasing
                        )
                    ) else if (eInkMode) ExitTransition.None else null
                },
                popEnterTransition = {
                    if (eInkMode || bookReaderTransition.usesHeroTransition) EnterTransition.None else null
                },
                popExitTransition = {
                    if (eInkMode) ExitTransition.None
                    else fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                        scaleOut(targetScale = 1.03f, animationSpec = tween(220, easing = FastOutSlowInEasing))
                }
            ) { backStackEntry ->
                val bookAnchorScope = remember(bookReaderTransition) {
                    BookReaderAnchorScope(transitionState = bookReaderTransition)
                }
                CompositionLocalProvider(
                    LocalBookReaderAnchorScope provides bookAnchorScope.takeIf {
                        entranceAnimationsEnabled && !eInkMode
                    }
                ) {
                    BookReaderLibraryLayer(bookReaderTransition, blurEnabled = !eInkMode) {
                        com.huangder.lumibooks.ui.privacy.HiddenLibraryRoute(
                            isCurrent = currentEntry?.id == backStackEntry.id,
                            onBack = {
                                if (navController.currentBackStackEntry?.id == backStackEntry.id) navController.popBackStack()
                            },
                            onOpenBook = ::openHiddenBook,
                            homeViewModel = homeViewModel,
                            lockViewModel = hiddenLockViewModel
                        )
                    }
                }
            }

            composable(
                route = Screen.Reader.route,
                arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
                enterTransition = {
                    if (bookReaderTransition.usesHeroTransition || readerFade.visible) {
                        EnterTransition.None
                    } else {
                        null
                    }
                },
                exitTransition = {
                    if (bookReaderTransition.usesHeroTransition) {
                        scaleOut(
                            targetScale = 1f,
                            animationSpec = tween(
                                durationMillis =
                                    com.huangder.lumibooks.ui.animation.BookReaderMotion.WINDOW_DURATION_MS,
                                easing = LinearEasing
                            )
                        )
                    } else {
                        null
                    }
                },
                popExitTransition = {
                    if (readerFade.visible) {
                        ExitTransition.None
                    } else if (!eInkMode && bookReaderTransition.usesHeroTransition) {
                        scaleOut(
                            targetScale = 1f,
                            animationSpec = tween(
                                durationMillis =
                                    com.huangder.lumibooks.ui.animation.BookReaderMotion.WINDOW_DURATION_MS,
                                easing = LinearEasing
                            )
                        )
                    } else if (!eInkMode && targetState.destination.route != Screen.Reader.route) {
                        fadeOut(tween(240, easing = FastOutSlowInEasing)) + scaleOut(
                            targetScale = 0.985f,
                            animationSpec = tween(280, easing = FastOutSlowInEasing)
                        )
                    } else {
                        null
                    }
                }
            ) { backStackEntry ->
                val bookId = backStackEntry.arguments?.getString("bookId") ?: return@composable
                // Keep this reader's CF layer through the entire Navigation exit. The shared
                // state returns to Library before Navigation disposes its outgoing destination.
                val coverFlowReader = remember(bookId) {
                    bookReaderTransition.activeBookId == bookId && bookReaderTransition.presentation ==
                        com.huangder.lumibooks.ui.animation.BookReaderPresentation.CoverFlow
                }
                val bookAnchorScope = remember(bookReaderTransition) {
                    BookReaderAnchorScope(transitionState = bookReaderTransition)
                }
                val heroReader = remember(backStackEntry.id) {
                    bookReaderTransition.activeBookId == bookId && bookReaderTransition.usesHeroTransition
                }
                val windowPaper = bookReaderTransition.readerPaperColorArgb?.let {
                    Color(com.huangder.lumibooks.ui.reader.readerTransitionPaperColor(it))
                } ?: AppColors.PageBg
                val openingSession = remember(backStackEntry.id) { bookReaderTransition.sessionId }
                var closeRequested by remember(backStackEntry.id) { mutableStateOf(false) }
                val readerActive = currentEntry?.id == backStackEntry.id
                // A hidden book's pages count as hidden content: re-lock over them after the app
                // returns, and keep them out of the recents thumbnail.
                val readingHiddenBook = bookId in hiddenBookIds
                val readerLocked = readingHiddenBook && !hiddenUnlocked && readerActive
                com.huangder.lumibooks.ui.privacy.SecureWindowEffect(enabled = readingHiddenBook)

                CompositionLocalProvider(
                    com.huangder.lumibooks.ui.theme.LocalAppSurfaceCustomization provides null,
                    com.huangder.lumibooks.ui.theme.LocalAppSurfaceBackground provides null,
                    LocalBookReaderAnchorScope provides bookAnchorScope.takeIf {
                        entranceAnimationsEnabled && !eInkMode
                    }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (readerLocked) Modifier.clearAndSetSemantics { } else Modifier)
                                .bookReaderWindowClip(bookReaderTransition)
                                .drawBehind {
                                    if (heroReader && bookReaderTransition.usesHeroTransition &&
                                        bookReaderTransition.transitionPage == null &&
                                        (coverFlowReader || bookReaderTransition.preparesReaderInMotion)) {
                                        drawRect(windowPaper)
                                    }
                                }
                                .then(
                                    // Keep the outgoing page invisible even if an interrupted
                                    // hero finishes before Navigation disposes this entry.
                                    if (heroReader) {
                                        Modifier.graphicsLayer {
                                            alpha = bookReaderTransition.readerLayerAlpha
                                            translationY = 0f
                                            if (coverFlowReader) {
                                                val p = bookReaderTransition.coverFlowProgressSnapshot.value
                                                scaleX = com.huangder.lumibooks.ui.animation.CoverFlowReaderMotion.readerScale(p)
                                                scaleY = scaleX
                                                translationY = 0f
                                            }
                                        }
                                    } else {
                                        // Loading-page open: the reader stays hidden until it
                                        // reports its first real page, the same contract the
                                        // hero uses. Otherwise text drawn while the overlay is
                                        // still transparent shows through, and the overlay then
                                        // fades in on top of it.
                                        Modifier.graphicsLayer {
                                            alpha = if (readerFade.hidesReader(bookId) ||
                                                (showTransition && transitionBookId == bookId && !readerReady)) 0f else 1f
                                        }
                                    }
                                )
                        ) {
                ReaderRouter(
                    bookId = bookId,
                    readerNavigationScope = readerNavigationScope,
                    consumeListeningResume = if (readerActive && !readerLocked && pendingListeningResumeBookId == bookId) {
                        {
                            val pending = pendingListeningResumeBookId == bookId
                            if (pending) pendingListeningResumeBookId = null
                            pending
                        }
                    } else null,
                    readingPositionReloadToken = if (requestedReloadBookId == bookId) readingPositionReloadToken else 0L,
                    openingPaperColor = bookReaderTransition.readerPaperColorArgb?.let { Color(it) },
                    consumeOpeningMenuTap = { readerFade.consumeMenuTap(bookId) },
                    openingSnapshotsEnabled = (homeViewModel.findBook(bookId)?.format?.supportsEpubFeatures == true ||
                        entranceAnimationsEnabled && (bookOpenUsesHeroTransition || readerFade.owns(bookId))) &&
                        !eInkMode && !readingHiddenBook,
                    onNavigateBack = { closingPage ->
                        if (!closeRequested && navController.currentBackStackEntry?.id == backStackEntry.id) {
                            closeRequested = true
                            val fade = readerFade.owns(bookId)
                            val hero = bookReaderTransition.activeBookId == bookId
                            val shot = closingPage
                            if (fade) {
                                if (hero) bookReaderTransition.fallbackToLibrary()
                                readerFade.close(shot) { navController.popBackStack() }
                            } else if (hero) {
                                val hasWindowHero = bookReaderTransition.presentation ==
                                    com.huangder.lumibooks.ui.animation.BookReaderPresentation.Window
                                if (!bookReaderTransition.startClose(shot)) {
                                    bookReaderTransition.fallbackToLibrary()
                                    navController.popBackStack()
                                } else if (!hasWindowHero) {
                                    navController.popBackStack()
                                }
                            } else {
                                navController.popBackStack()
                            }
                            showTransition = false
                            pendingBookId = null
                            ReaderOpenPerformance.cancel(bookId)
                        }
                    },
                    onFirstContentDrawn = {
                        if (readerActive) {
                            ReaderOpenPerformance.markFirstContentDrawn(bookId)
                            readerReady = true
                            readerFade.markReaderDrawn(bookId)
                            if (bookReaderTransition.activeBookId == bookId) {
                                bookReaderTransition.markReaderReady(openingSession)
                            }
                        }
                    },
                    onInteractive = {
                        if (readerActive) ReaderOpenPerformance.markInteractive(bookId)
                    },
                    onReaderPaperColorChanged = { color ->
                        if (readerActive) readerFade.updatePaper(bookId, Color(color))
                        if (readerActive && bookReaderTransition.activeBookId == bookId) {
                            bookReaderTransition.updateReaderPaperColor(color, openingSession)
                        }
                    },
                    windowReady = readerActive && when {
                        !heroReader || bookReaderTransition.activeBookId != bookId -> true
                        bookReaderTransition.openingSnapshot != null -> bookReaderTransition.windowMotionComplete
                        bookReaderTransition.preparesReaderInMotion -> true
                        else -> bookReaderTransition.phase in setOf(
                            BookReaderTransitionPhase.ReaderLoading, BookReaderTransitionPhase.Ready,
                            BookReaderTransitionPhase.Reader
                        )
                    },
                    prepareDuringOpening = readerActive && !readerLocked &&
                        bookReaderTransition.coverBook?.let { it.id == bookId && it.format.supportsEpubFeatures } == true,
                    readerActive = readerActive,
                    openingComplete = if (bookReaderTransition.activeBookId == bookId) {
                        bookReaderTransition.phase == BookReaderTransitionPhase.Reader
                    } else if (readerFade.owns(bookId)) {
                        // The reader's deferred work would take the frames of the reveal fade.
                        !readerFade.visible
                    } else !showTransition,
                    onOpenBook = { targetBookId ->
                        val target = homeViewModel.findBook(targetBookId)
                        requestOpenBook(
                            targetBookId,
                            target?.coverPath,
                            target?.title.orEmpty()
                        )
                    }
                )
                        }
                        // Until the reveal, the window shows a cover, paper or a stored page above
                        // an invisible reader; a tap must not turn that reader's page.
                        if (bookReaderTransition.activeBookId == bookId &&
                            bookReaderTransition.phase in setOf(
                                BookReaderTransitionPhase.Opening,
                                BookReaderTransitionPhase.ReaderLoading
                            )
                        ) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitPointerEvent(PointerEventPass.Initial)
                                                    .changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                            )
                        }
                        // Cancelling goes back to the tabs, not through the hidden library's own gate.
                        com.huangder.lumibooks.ui.privacy.HiddenLibraryGate(
                            visible = readerLocked,
                            purpose = com.huangder.lumibooks.ui.privacy.PasscodeGatePurpose.Unlock,
                            onUnlocked = hiddenLockViewModel::unlockSession,
                            onDismiss = { navController.popBackStack(mainStartDestination, inclusive = false) },
                            opaque = true,
                            viewModel = hiddenLockViewModel
                        )
                    }
                }
            }

            }
            // Main tabs live outside NavHost so opening a book does not dispose them. Rebuilding
            // the whole shelf on the way back cost one long frame right as the close began.
            // The main route's back-stack entry still owns their lifecycle, view models and saved
            // state, so collection and back handlers pause while another route covers them.
            val mainEntry = remember(currentEntry) {
                runCatching { navController.getBackStackEntry(mainStartDestination) }.getOrNull()
            }
            if (mainEntry != null) {
                val mainTabsStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                val mainLayerInteractive = currentRoute == mainStartDestination
                val mainLayerDrawn = mainLayerInteractive || readerFade.visible ||
                    visibleEntries.any { it.id == mainEntry.id } ||
                    (bookReaderTransition.phase != BookReaderTransitionPhase.Library &&
                        bookReaderTransition.phase != BookReaderTransitionPhase.Reader)
                // The shelf recedes behind the hidden library, as its NavHost exit used to.
                val hiddenLibraryAbove = currentEntry != null && runCatching {
                    navController.getBackStackEntry(Screen.HiddenLibrary.route)
                }.isSuccess
                val hiddenLibraryCover by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (hiddenLibraryAbove) 1f else 0f,
                    animationSpec = if (eInkMode) androidx.compose.animation.core.snap()
                        else tween(240, easing = FastOutSlowInEasing),
                    label = "mainTabsHiddenLibrary"
                )
                Box(
                    Modifier
                        .zIndex(-1f)
                        .fillMaxSize()
                        .then(if (mainLayerInteractive) Modifier else Modifier.clearAndSetSemantics { })
                        .graphicsLayer {
                            alpha = 1f - hiddenLibraryCover
                            scaleX = 1f - 0.03f * hiddenLibraryCover
                            scaleY = scaleX
                        }
                        .drawWithContent { if (mainLayerDrawn) drawContent() }
                ) {
                    mainEntry.LocalOwnersProvider(mainTabsStateHolder) {
                        val homeListState = rememberLazyListState()
                        MainTabsPager(
                            state = mainPagerState,
                            modifier = Modifier.nestedScroll(homeBarCollapseState.connection)
                                .then(scrollActivity?.let { Modifier.nestedScroll(it) } ?: Modifier),
                            selection = mainTabSelection,
                            precomposeInactivePages = shouldPrecomposeInactiveTabs,
                            startupPagesToDraw = startupTabsToDraw,
                            background = {
                                AmbientGlow(rememberCoverColors(homeLastReadBook?.coverPath), scrollOffset = {
                                    if (homeListState.firstVisibleItemIndex > 0) Float.MAX_VALUE
                                    else homeListState.firstVisibleItemScrollOffset.toFloat()
                                })
                            },
                            userScrollEnabled = !prepareStartupTabs && !showTransition &&
                                bookReaderTransition.phase == BookReaderTransitionPhase.Library &&
                                !homeGoalSheetVisible && !showImportActions &&
                                !showImportConfirmation && !showImportDestination &&
                                !bookshelfContextMenuVisible && !bookshelfOverlayActive
                        ) { page ->
                            val bookAnchorScope = remember(bookReaderTransition) {
                                BookReaderAnchorScope(transitionState = bookReaderTransition)
                            }
                            val startupDraw = onStartupContentDrawn?.let { onContentDrawn ->
                                when {
                                    page in startupTabsToDraw -> {
                                        {
                                            if (page !in drawnStartupTabs) {
                                                drawnStartupTabs = drawnStartupTabs + page
                                            }
                                        }
                                    }
                                    !prepareStartupTabs && page == selectedTab -> onContentDrawn
                                    else -> null
                                }
                            }
                            CompositionLocalProvider(
                                LocalBookReaderAnchorScope provides bookAnchorScope.takeIf {
                                    page == selectedTab && entranceAnimationsEnabled && !eInkMode
                                },
                                LocalMainNavigationInsets provides mainNavigationInsets
                            ) {
                                BookReaderLibraryLayer(
                                    transition = bookReaderTransition,
                                    blurEnabled = !eInkMode,
                                ) {
                                    when (page) {
                                        0 -> {
                                            HomeScreen(
                                                spaceHomeEnabled = spaceChoice,
                                                coverPendingSpace = !welcomed && spaceChoice == true && welcomeWave == null,
                                                onNavigateToReader = { book, sourceBounds ->
                                                    requestOpenBook(book, sourceBounds)
                                                },
                                                onTabBarVisibleChange = { visible -> spaceHidesTabBar = !visible },
                                                onNavigateToStatistics = { selectTab(2) },
                                                onNavigateToBookshelf = { selectTab(1) },
                                                onImportClick = {
                                                    importRequestFolderId = null
                                                    selectedImportBooks = emptyList()
                                                    selectedImportBookUris = emptySet()
                                                    importCopiesIntoApp = true
                                                    isPreparingImport = false
                                                    importPreparationGeneration++
                                                    showImportActions = true
                                                    showImportConfirmation = false
                                                },
                                                showReadingGoalSheet = homeGoalSheetVisible,
                                                onReadingGoalSheetVisibleChange = { visible -> homeGoalSheetVisible = visible },
                                                renderReadingGoalSheet = false,
                                                viewModel = homeViewModel,
                                                listState = homeListState,
                                                onStartupContentDrawn = startupDraw
                                            )
                                        }
                                        1 -> {
                                            BookshelfScreen(
                                                spineEntranceReady = {
                                                    startupFinished && entranceAnimationsEnabled && mainLayerInteractive &&
                                                        page == selectedTab && !mainTabSelection.running &&
                                                        !mainPagerState.isScrollInProgress && !readerFade.visible &&
                                                        bookReaderTransition.phase == BookReaderTransitionPhase.Library &&
                                                        !showTransition && !showImportActions && !showImportConfirmation &&
                                                        !showImportDestination && !bookshelfOverlayActive
                                                },
                                                onFolderOpenChange = { bookshelfFolderOpen = it },
                                                onCurrentFolderChange = { bookshelfCurrentFolderId = it },
                                                onHeaderBottomChange = { bookshelfHeaderBottom = it },
                                                initialLayoutMode = initialBookshelfLayoutMode,
                                                onNavigateToReader = { book, sourceBounds ->
                                                    requestOpenBook(book, sourceBounds)
                                                },
                                                onNavigateToReaderCoverFlow = { book, sourceBounds ->
                                                    requestOpenBook(book, sourceBounds,
                                                        com.huangder.lumibooks.ui.animation.BookReaderPresentation.CoverFlow)
                                                },
                                                onNavigateToReaderZoom = { book, sourceBounds ->
                                                    // The spine shelf opens with a plain fade.
                                                    requestOpenBook(book, sourceBounds, fadeOpen = true)
                                                },
                                                onNavigateToReaderTurnstile = { book, sourceBounds ->
                                                    // The tile shelf: the page swings in like a start-screen app.
                                                    requestOpenBook(book, sourceBounds, fadeOpen = true, turnstile = true)
                                                },
                                                onAddBook = { folderId ->
                                                    importRequestFolderId = folderId
                                                    selectedImportBooks = emptyList()
                                                    selectedImportBookUris = emptySet()
                                                    importCopiesIntoApp = true
                                                    isPreparingImport = false
                                                    importPreparationGeneration++
                                                    showImportActions = true
                                                    showImportConfirmation = false
                                                },
                                                requestedFolderId = requestedOpenFolderId,
                                                onRequestedFolderConsumed = onOpenBookshelfRequestConsumed,
                                                onMessage = { transientMessage = it },
                                                onRefreshAuthorizedDirectories = { startAuthorizedRefresh(false) },
                                                onOverlayProgressChange = { progress ->
                                                    bookshelfOverlayProgress = progress.coerceIn(0f, 1f)
                                                },
                                                onSearchActiveChange = { bookshelfSearchActive = it },
                                                onContextMenuVisibleChange = { visible ->
                                                    bookshelfContextMenuVisible = visible
                                                },
                                                onEnterCoverFlow = { commit ->
                                                    if (eInkMode) commit() else coverFlowEntrance.enter(entranceAnimationsEnabled, commit)
                                                },
                                                onOpenHiddenLibrary = { openHiddenLibrary() },
                                                viewModel = homeViewModel,
                                                onStartupContentDrawn = startupDraw
                                            )
                                        }
                                        else -> {
                                            StatisticsScreen(
                                                viewModel = statisticsViewModel,
                                                onStartupContentDrawn = startupDraw,
                                                onMessage = { transientMessage = it }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!mainLayerInteractive) {
                        // Blank areas of the route above must not reach the shelf underneath.
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent(PointerEventPass.Initial)
                                                .changes.forEach { it.consume() }
                                        }
                                    }
                                }
                        )
                    }
                }
            }
            }
        }


        val heroTabTransition = bookReaderTransition.usesHeroTransition
        val heroBackdropVisible = heroTabTransition &&
            bookReaderTransition.phase != BookReaderTransitionPhase.Reader
        // Keep the bar in the same full-screen backdrop transform; the moving window occludes it.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .spaceWaveItem(weight = .42f, anchorY = .92f)
                .bookReaderWindowClip(bookReaderTransition, outside = true)
                .bookReaderLibraryLayer(bookReaderTransition, blurEnabled = !eInkMode)
                .graphicsLayer {
                    if (bookReaderTransition.presentation == com.huangder.lumibooks.ui.animation.BookReaderPresentation.CoverFlow) {
                        alpha = 1f - com.huangder.lumibooks.ui.animation.CoverFlowReaderMotion.readerAlpha(
                            bookReaderTransition.coverFlowProgressSnapshot.value)
                    }
                    renderEffect = if (
                        !eInkMode && (!reduceTransparency || bookshelfSearchActive) &&
                        bookshelfOverlayProgress > 0.01f
                    ) {
                        tabBarBlur.at(20f * bookshelfOverlayProgress)
                    } else {
                        null
                    }
                }
        ) {
        // Keep the transition host composed so the bar animates out for context menus
        // and animates back in after the menu returns to Idle.
        // The side rail slides in from its start edge instead of rising from the bottom.
        val railSlideDirection = if (layoutDirection == LayoutDirection.Rtl) 1 else -1
        // Opening from the mini player follows the notification's open-book path, so the reader
        // re-attaches to the running listening session instead of starting a new one.
        val openListeningBook: (String) -> Unit = { bookId ->
            val book = homeViewModel.findBook(bookId)
            requestOpenBook(bookId, book?.coverPath, book?.title.orEmpty(), animated = true)
        }
        val toggleListeningPlayback: () -> Unit = {
            listeningMiniPlayerViewModel.togglePlayPause { bookId ->
                requestOpenBook(bookId, null, "", animated = false, resumeListening = true)
            }
        }
        val spaceHandbookOpen = spaceHidesTabBar && selectedTab == 0
        val homeBarShown = (heroBackdropVisible || tabBarVisible) &&
            !bookshelfContextMenuVisible && !bookshelfOverlayActive && !spaceHandbookOpen
        LaunchedEffect(homeBarShown, useSideNavigation) {
            if (!homeBarShown || useSideNavigation) statisticsMenu.close()
        }
        if (statisticsMenu.isOpen) {
            androidx.activity.compose.BackHandler { statisticsMenu.close() }
            // While the menu is open, a touch anywhere outside it only closes it.
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(statisticsMenu) {
                        awaitEachGesture {
                            awaitFirstDown(pass = PointerEventPass.Initial).consume()
                            statisticsMenu.close()
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    }
            )
        }
        AnimatedVisibility(
            visible = homeBarShown,
            enter = if (eInkMode || heroTabTransition) {
                EnterTransition.None
            } else if (useMainReturnTabBarTransition) {
                fadeIn(animationSpec = tween(300, easing = FastOutSlowInEasing)) +
                    if (useSideNavigation) {
                        slideInHorizontally(
                            animationSpec = tween(300, easing = FastOutSlowInEasing),
                            initialOffsetX = { railSlideDirection * it / 3 }
                        )
                    } else {
                        slideInVertically(
                            animationSpec = tween(300, easing = FastOutSlowInEasing),
                            initialOffsetY = { it / 3 }
                        )
                    }
            } else {
                fadeIn(animationSpec = tween(400)) +
                    if (useSideNavigation) {
                        slideInHorizontally(
                            animationSpec = tween(400, easing = FastOutSlowInEasing),
                            initialOffsetX = { railSlideDirection * it / 3 }
                        )
                    } else {
                        slideInVertically(
                            animationSpec = tween(400, easing = FastOutSlowInEasing),
                            initialOffsetY = { it / 3 }
                        )
                    }
            },
            exit = if (eInkMode || heroTabTransition) {
                ExitTransition.None
            } else {
                fadeOut(animationSpec = tween(300)) +
                    if (useSideNavigation) {
                        slideOutHorizontally(
                            animationSpec = tween(300, easing = FastOutSlowInEasing),
                            targetOffsetX = { railSlideDirection * it / 3 }
                        )
                    } else {
                        slideOutVertically(
                            animationSpec = tween(300, easing = FastOutSlowInEasing),
                            targetOffsetY = { it / 3 }
                        )
                    }
            },
            modifier = Modifier
                .align(if (useSideNavigation) Alignment.CenterStart else Alignment.BottomCenter)
                .coverFlowEntranceItem(6)
                .then(if (heroTabTransition) Modifier.clearAndSetSemantics { } else Modifier)
                .then(
                    // The floating rail's shadow room overlaps the page beside it, so the rail
                    // only swallows touches there while the hero transition owns the screen.
                    if (heroTabTransition || !useSideNavigation) {
                        Modifier.pointerInput(heroTabTransition) {
                            if (heroTabTransition) awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            val requestImport = {
                importRequestFolderId = bookshelfCurrentFolderId.takeIf { selectedTab == 1 }
                selectedImportBooks = emptyList()
                selectedImportBookUris = emptySet()
                importCopiesIntoApp = true
                isPreparingImport = false
                importPreparationGeneration++
                showImportActions = true
                showImportConfirmation = false
            }
            val reduceSampling = isLiquidGlass && !reduceTransparency && !statisticsMenu.isOpen &&
                (scrollActivity?.scrolling == true || mainPagerState.isScrollInProgress || mainTabSelection.running)
            val samplingScale = if (reduceSampling) com.huangder.lumibooks.ui.animation.VisualMotion.MovingGlassScale
                else LocalBackdropSamplingScale.current
            CompositionLocalProvider(
                LocalReduceMainTabGlassSampling provides reduceSampling,
                LocalBackdropSamplingScale provides samplingScale
            ) {
                // Every theme uses the floating capsule layout; only the surface material differs.
                if (useSideNavigation) {
                    // Vertical capsule on the start edge with the import button at its top end;
                    // the padding leaves room for the capsule's drop shadow, as the bottom bar does.
                    Column(
                        modifier = Modifier
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)
                            )
                            .padding(start = VERTICAL_TAB_RAIL_START_PADDING, top = 32.dp, end = 32.dp, bottom = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FloatingImportButton(
                            onClick = requestImport,
                            liquidGlassBackdrop = floatingControlsBackdrop,
                            hazeState = hazeState
                        )
                        FloatingTabBar(
                            selectedIndex = selectedTab,
                            hazeState = hazeState,
                            liquidGlassBackdrop = floatingControlsBackdrop,
                            onTabSelected = selectTab,
                            vertical = true
                        )
                    }
                } else {
                    val statisticsShortcuts = rememberEditionStatisticsShortcuts {
                        statisticsViewModel.selectedReportPeriod()
                    }
                    HomeBottomBar(
                        statisticsShortcuts = statisticsShortcuts,
                        statisticsMenu = statisticsMenu,
                        selectedTab = selectedTab,
                        onTabSelected = selectTab,
                        onImportClick = requestImport,
                        collapseState = homeBarCollapseState,
                        player = listeningPlayer,
                        onOpenPlayer = openListeningBook,
                        onTogglePlay = toggleListeningPlayback,
                        onClosePlayer = listeningMiniPlayerViewModel::stop,
                        hazeState = hazeState,
                        liquidGlassBackdrop = floatingControlsBackdrop
                    )
                }
            }
        }

        // Landscape: the rail holds the tabs, so the listening capsule floats at the bottom end.
        val sidePlayer = listeningPlayer
        if (useSideNavigation && sidePlayer != null && (heroBackdropVisible || tabBarVisible) &&
            !bookshelfContextMenuVisible && !bookshelfOverlayActive && !heroTabTransition && !spaceHandbookOpen
        ) {
            ListeningMiniPlayer(
                state = sidePlayer,
                material = currentFloatingBarMaterial(),
                liquidGlassBackdrop = floatingControlsBackdrop,
                hazeState = hazeState,
                compact = false,
                onOpen = { openListeningBook(sidePlayer.bookId) },
                onTogglePlay = toggleListeningPlayback,
                onClose = listeningMiniPlayerViewModel::stop,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.End))
                    .padding(end = 24.dp, bottom = 16.dp)
                    .widthIn(max = 360.dp)
                    .fillMaxWidth(0.45f)
                    .height(ListeningMiniPlayerHeight)
            )
        }

        }
        if (showImportActions) {
            ImportBooksActionSheet(
                isPreparing = isPreparingImport,
                authorizedDirectoryUris = homeUiState.authorizedBookDirectories,
                onDismiss = {
                    importPreparationGeneration++
                    isPreparingImport = false
                    selectedImportBooks = emptyList()
                    selectedImportBookUris = emptySet()
                    showImportActions = false
                },
                onSelectFiles = {
                    runCatching {
                        importLauncher.launch(arrayOf("*/*"))
                    }.onFailure { error ->
                        transientMessage = context.getString(
                            R.string.import_failed,
                            error.message.orEmpty()
                        )
                    }
                },
                onAuthorizeDirectory = {
                    runCatching {
                        directoryLauncher.launch(null)
                    }.onFailure { error ->
                        transientMessage = context.getString(
                            R.string.import_failed,
                            error.message.orEmpty()
                        )
                    }
                },
                onOpenFolderBooks = {
                    if (homeUiState.authorizedBookDirectories.isEmpty()) {
                        transientMessage = context.getString(R.string.import_no_authorized_directory)
                    } else {
                        folderBooksLauncher.launch(
                            AuthorizedFolderBooksActivity.createIntent(context)
                        )
                    }
                },
                onImportWebdav = { openRemoteLibrary(com.huangder.lumibooks.data.remote.RemoteSourceType.WEBDAV) },
                onImportOpds = { openRemoteLibrary(com.huangder.lumibooks.data.remote.RemoteSourceType.OPDS) }
            )
        }

        if (showImportConfirmation) {
            ImportBooksConfirmationSheet(
                selectedBooks = selectedImportBooks,
                selectedBookUris = selectedImportBookUris,
                layoutMode = homeUiState.importBooksLayoutMode,
                onLayoutModeChange = homeViewModel::setImportBooksLayoutMode,
                onBookSelectionToggle = { book ->
                    val uriKey = book.uri.toString()
                    selectedImportBookUris = if (uriKey in selectedImportBookUris) {
                        selectedImportBookUris - uriKey
                    } else {
                        selectedImportBookUris + uriKey
                    }
                },
                onSelectAll = {
                    val allUris = selectedImportBooks
                        .mapTo(linkedSetOf()) { it.uri.toString() }
                    selectedImportBookUris = if (selectedImportBookUris.containsAll(allUris)) {
                        emptySet()
                    } else {
                        allUris
                    }
                },
                onDismiss = {
                    importPreparationGeneration++
                    isPreparingImport = false
                    selectedImportBooks = emptyList()
                    selectedImportBookUris = emptySet()
                    showImportConfirmation = false
                },
                onConfirmImport = {
                    val selected = selectedImportBooks
                        .filter { it.uri.toString() in selectedImportBookUris }
                    if (selected.isNotEmpty()) {
                        importPreparationGeneration++
                        isPreparingImport = false
                        showImportConfirmation = false
                        if (!importCopiesIntoApp || importRequestFolderId != null) {
                            showImportDestination = true
                        } else {
                            homeViewModel.importBooks(context, selected.map { it.uri })
                            selectedImportBooks = emptyList()
                            selectedImportBookUris = emptySet()
                        }
                    }
                }
            )
        }

        pendingBackupBook?.let { book ->
            BackupFileDialog(book, onDismiss = { pendingBackupBook = null }, onChoose = {
                pendingBackupBook = null
                pickingBackupBookId = book.id
                try {
                    backupFilePicker.launch(arrayOf("*/*"))
                } catch (_: android.content.ActivityNotFoundException) {
                    pickingBackupBookId = null
                    transientMessage = context.getString(R.string.backup_file_failed)
                }
            })
        }

        pendingCloudBook?.let { book ->
            CloudBookDownloadDialog(
                book = book,
                onDismiss = { pendingCloudBook = null },
                onDownload = {
                    autoOpenDownloadedBookId = book.id
                    pendingCloudBook = null
                    homeViewModel.downloadCloudBook(book.id)
                }
            )
        }

        if (showImportDestination) {
            val selected = selectedImportBooks
                .filter { it.uri.toString() in selectedImportBookUris }
            val sourceNames = selected.mapNotNull { it.sourceDirectoryName }.distinct()
            val currentFolderName = importRequestFolderId
                ?.let { id -> homeUiState.folderNames[id] }
            val primaryLabel = if (importCopiesIntoApp) {
                context.getString(
                    R.string.import_to_current_folder,
                    currentFolderName ?: context.getString(R.string.bookshelf_title)
                )
            } else if (sourceNames.size == 1) {
                context.getString(R.string.import_to_authorized_folder, sourceNames.first())
            } else {
                context.getString(R.string.import_group_authorized_folders)
            }
            val primaryDetail = if (!importCopiesIntoApp && sourceNames.size > 1) {
                context.getString(
                    R.string.import_group_authorized_folders_detail,
                    sourceNames.joinToString("、")
                )
            } else {
                null
            }
            val clearPendingImport = {
                selectedImportBooks = emptyList()
                selectedImportBookUris = emptySet()
                showImportDestination = false
                importRequestFolderId = null
            }
            ImportDestinationSheet(
                primaryLabel = primaryLabel,
                primaryDetail = primaryDetail,
                onPrimary = {
                    if (importCopiesIntoApp) {
                        homeViewModel.importBooks(
                            context,
                            selected.map { it.uri },
                            importRequestFolderId
                        )
                    } else {
                        homeViewModel.importAuthorizedBooks(
                            context,
                            selected.map { book ->
                                com.huangder.lumibooks.ui.home.BookImportCandidate(
                                    uri = book.uri,
                                    name = book.name,
                                    sourceDirectoryUri = book.sourceDirectoryUri,
                                    sourceDirectoryName = book.sourceDirectoryName,
                                    sourceRelativeDirectory = book.sourceRelativeDirectory,
                                    sourceDirectoryDocumentUri = book.sourceDirectoryDocumentUri,
                                    sourceDocumentKey = book.sourceDocumentKey,
                                    sourceLastModified = book.sourceLastModified,
                                    sourceSize = book.sourceSize,
                                    sourceDirectoryBindings = book.sourceDirectoryBindings
                                )
                            },
                            groupBySourceFolder = true
                        )
                    }
                    clearPendingImport()
                },
                onRoot = {
                    if (importCopiesIntoApp) {
                        homeViewModel.importBooks(context, selected.map { it.uri })
                    } else {
                        homeViewModel.importAuthorizedBooks(
                            context,
                            selected.map { book ->
                                com.huangder.lumibooks.ui.home.BookImportCandidate(
                                    uri = book.uri,
                                    name = book.name,
                                    sourceDirectoryUri = book.sourceDirectoryUri,
                                    sourceDirectoryName = book.sourceDirectoryName,
                                    sourceRelativeDirectory = book.sourceRelativeDirectory,
                                    sourceDirectoryDocumentUri = book.sourceDirectoryDocumentUri,
                                    sourceDocumentKey = book.sourceDocumentKey,
                                    sourceLastModified = book.sourceLastModified,
                                    sourceSize = book.sourceSize,
                                    sourceDirectoryBindings = book.sourceDirectoryBindings
                                )
                            },
                            groupBySourceFolder = false
                        )
                    }
                    clearPendingImport()
                },
                onDismiss = clearPendingImport
            )
        }

        ReadingGoalSheet(
            visible = homeGoalSheetVisible && currentRoute == mainStartDestination && selectedTab == 0,
            todayReadingTime = homeUiState.todayReadingTime,
            dailyGoal = homeUiState.dailyGoal,
            currentBook = homeLastReadBook,
            weeklyData = homeUiState.weeklyData,
            streakDays = homeUiState.streakDays,
            onDismiss = { homeGoalSheetVisible = false },
            onSaveGoal = { minutes -> homeViewModel.saveDailyGoal(minutes) }
        )

        com.huangder.lumibooks.ui.components.NotificationBannerHost(
            state = notificationBannerState,
            liquidGlassBackdrop = liquidGlassBackdrop.takeIf {
                isLiquidGlass && canCaptureNavigationBackdrop
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                // The side rail occupies the start edge in landscape.
                .padding(start = 12.dp + sideNavigationReserve, end = 12.dp)
        )

        // The hero is above navigation, so the destination's passcode gate cannot cover it.
        // Stop drawing hidden cover/title content as soon as the session locks.
        if (bookReaderTransition.activeBookId !in hiddenBookIds || hiddenUnlocked) {
            BookHeroWindowOverlay(
                transition = bookReaderTransition,
                modifier = Modifier.fillMaxSize()
            )
        }
        com.huangder.lumibooks.ui.animation.CoverFlowEntranceOverlay(coverFlowEntrance)

        com.huangder.lumibooks.ui.animation.ReaderFadeOverlay(readerFade)
        ConfigurableBackHandler(enabled = waitingForFirstBookWindow) {
            openingReaderBookId = null
            pendingListeningResumeBookId = null
            bookReaderTransition.fallbackToLibrary()
        }

        if (showTransition && !eInkMode) {
            BookTransitionOverlay(
                title = transitionTitle,
                coverPath = transitionCover,
                isReady = readerReady,
                onBackNavigationStarted = {
                    pendingBookId = null
                    readerReady = false
                    transitionBookId?.let(ReaderOpenPerformance::cancel)
                    transitionBookId = null
                    if (navController.currentDestination?.route == Screen.Reader.route) {
                        navController.popBackStack()
                    }
                },
                onBack = { showTransition = false },
                onTransitionComplete = {
                    showTransition = false
                    transitionBookId = null
                }
            )
        }

        if (welcomeWave != null) {
            SpaceWelcome(
                wave = welcomeWave,
                ready = startupFinished && currentRoute == mainStartDestination,
                motion = motionEnabled && !eInkMode
            ) {
                lastTabPrefs.edit().putBoolean("entered", true).apply()
                welcomed = true
            }
        }
        }
    }
    }
    }
    }
}

/** How long a pending open of one book blocks a repeated open of the same book. */
private const val READER_OPEN_GUARD_MS = 3_000L

/** Longest the loading-page overlay keeps the reader hidden while waiting for its first page. */
private const val LOADING_PAGE_READY_TIMEOUT_MS = 10_000L
