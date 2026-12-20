@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.huangder.lumibooks.ui.home

import com.huangder.lumibooks.ui.animation.pagePushToolbarItem
import com.huangder.lumibooks.ui.theme.usesFlatLumiChrome
import com.huangder.lumibooks.ui.icons.ControlIcon
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.draw.drawWithContent

import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import com.huangder.lumibooks.ui.components.lumiCardSurface
import com.huangder.lumibooks.ui.components.liquidGlassMenuAnchor
import com.huangder.lumibooks.ui.icons.AppIcons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.components.LiquidGlassAlertDialog
import com.huangder.lumibooks.ui.components.LiquidGlassTextButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.huangder.lumibooks.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookDeleteMode
import com.huangder.lumibooks.data.sync.BookDownloadState
import com.huangder.lumibooks.ui.animation.OverscrollBounce
import com.huangder.lumibooks.ui.animation.OverscrollBounceState
import com.huangder.lumibooks.ui.animation.cardPressEffect
import com.huangder.lumibooks.ui.components.LocalMainNavigationInsets
import com.huangder.lumibooks.ui.components.BookCoverStatusBadge
import com.huangder.lumibooks.ui.components.BookProgressStatus
import com.huangder.lumibooks.ui.components.CloudAwareBookDeleteDialog
import com.huangder.lumibooks.ui.components.LiquidGlassMenuItem
import com.huangder.lumibooks.ui.components.LiquidGlassMenuSpec
import com.huangder.lumibooks.ui.components.LocalLiquidGlassMenuHost
import com.huangder.lumibooks.ui.components.LiquidGlassIconButton
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import com.huangder.lumibooks.ui.components.LocalLiquidGlassBackdrop
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppFeaturedCard
import com.huangder.lumibooks.ui.theme.AppRadius
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.cardOutline
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.LocalUseMaterial3Theme
import com.huangder.lumibooks.ui.theme.SansSerif
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily
import com.huangder.lumibooks.ui.animation.mainTabEntrance
import com.huangder.lumibooks.ui.animation.BookCoverTitleColor
import com.huangder.lumibooks.ui.animation.BookCoverTitleStyle
import com.huangder.lumibooks.ui.animation.bookCoverMemoryCacheKey
import com.huangder.lumibooks.ui.animation.bookCoverTransitionAnchor
import com.huangder.lumibooks.ui.layout.currentAdaptiveWindowInfo
import com.huangder.lumibooks.util.TimeUtils
import com.huangder.lumibooks.util.ReaderBackgroundBlurTransformation
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.huangder.lumibooks.ui.components.AppDropdownMenu
import com.huangder.lumibooks.ui.components.AmbientGlow
import com.huangder.lumibooks.ui.navigation.LocalMainTabBackground
import com.huangder.lumibooks.ui.components.MainTabHeader
import com.huangder.lumibooks.ui.components.MainTabTitle
import com.huangder.lumibooks.ui.components.rememberCoverColors
import com.huangder.lumibooks.ui.statistics.insightsCardSurface
import com.huangder.lumibooks.ui.statistics.insightsDate
import com.huangder.lumibooks.ui.statistics.insightsDuration
import com.huangder.lumibooks.ui.statistics.insightsMotion
import com.huangder.lumibooks.ui.statistics.styledFigure

@Composable
fun HomeScreen(
    spaceHomeEnabled: Boolean?,
    coverPendingSpace: Boolean,
    onNavigateToReader: (book: Book, sourceBounds: Rect?) -> Unit,
    onNavigateToStatistics: () -> Unit,
    onNavigateToBookshelf: () -> Unit,
    onImportClick: () -> Unit,
    onTabBarVisibleChange: (Boolean) -> Unit = {},
    showReadingGoalSheet: Boolean = false,
    onReadingGoalSheetVisibleChange: (Boolean) -> Unit = {},
    renderReadingGoalSheet: Boolean = true,
    viewModel: HomeViewModel = hiltViewModel(),
    listState: LazyListState = rememberLazyListState(),
    onStartupContentDrawn: (() -> Unit)? = null
) {
    val screenState by viewModel.homeScreenState.collectAsStateWithLifecycle()
    val spaceViewModel: com.huangder.lumibooks.ui.space.LumiSpaceViewModel = hiltViewModel()
    val (uiState, readingOverview) = screenState
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    val tabBackdrop = LocalMainTabBackground.current?.backdrop
    val avatarBackdrop = tabBackdrop ?: rememberLayerBackdrop()
    val isMaterial3 = LocalUseMaterial3Theme.current
    val useWideLayout = currentAdaptiveWindowInfo().isMediumWidthOrLarger
    val navigationInsets = LocalMainNavigationInsets.current
    val statusBarTopPadding = WindowInsets.statusBarsIgnoringVisibility
        .asPaddingValues()
        .calculateTopPadding()
    val bottomContentPadding = when {
        // The side rail frees the bottom edge; only the system bar remains.
        !navigationInsets.bottomBar ->
            WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding() + AppSpace.lg
        // Every theme shares the floating tab capsule, so the bottom room no longer depends on it.
        else ->
            WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding() + 96.dp
    } + navigationInsets.bottomAccessory
    val context = LocalContext.current
    // 版本启动提示（官方版：试用结束时弹出一次；OSS 为空实现）
    com.huangder.lumibooks.edition.EditionLaunchNotice()
    var localShowGoalSheet by remember { mutableStateOf(false) }
    val showGoalSheet = if (renderReadingGoalSheet) localShowGoalSheet else showReadingGoalSheet
    val setShowGoalSheet: (Boolean) -> Unit = { visible ->
        if (renderReadingGoalSheet) {
            localShowGoalSheet = visible
        } else {
            onReadingGoalSheetVisibleChange(visible)
        }
    }
    val lastReadBook = readingOverview.lastRead
    val useDefaultCoverGlass = lastReadBook != null && lastReadBook.coverPath == null &&
        com.huangder.lumibooks.ui.theme.LocalLiquidGlassCapability.current.supported &&
        !LocalEInkMode.current && !LocalReduceTransparency.current
    val cardBackdrop = com.huangder.lumibooks.ui.theme.LocalLumiBackgroundBackdrop.current
        ?: com.huangder.lumibooks.ui.theme.LocalProgressiveBlurBackgroundBackdrop.current
        ?: avatarBackdrop
    // The most recent book already headlines the Continue-reading card; don't repeat it here.
    val recentBooks = readingOverview.recent
    val toReadCount = readingOverview.toReadCount
    val openToRead = com.huangder.lumibooks.edition.rememberToReadHomeAction()

    // 顶部下拉「松手继续阅读」：只读取下拉位移，判定与回弹都由 OverscrollBounce 维持原样。
    val bounceState = remember { OverscrollBounceState() }
    val pullToResumeThresholdPx = with(LocalDensity.current) {
        PULL_TO_RESUME_THRESHOLD_DP.dp.toPx()
    }
    val latestNavigateToReader = rememberUpdatedState(onNavigateToReader)
    val latestLastReadBook = rememberUpdatedState(lastReadBook)
    val onTopPullRelease: (Float) -> Unit = { releasedOffsetPx ->
        if (shouldOpenRecentBookOnRelease(releasedOffsetPx, pullToResumeThresholdPx)) {
            latestLastReadBook.value?.let { book ->
                latestNavigateToReader.value(book, null)
            }
        }
    }

    val today = remember { java.time.LocalDate.now() }
    val reportStartupDraw = if (onStartupContentDrawn != null && !uiState.isLoading && spaceHomeEnabled != null) {
        Modifier.drawWithContent {
            drawContent()
            onStartupContentDrawn()
        }
    } else Modifier
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(reportStartupDraw)
            // The pager starts drawing the incoming page before its tab settles.
            // Keep recording it for startup, but cover that first partial swipe.
            .drawWithContent {
                drawContent()
                if (coverPendingSpace) drawRect(Color(0xfffaf9f6))
            }
            .semantics { testTagsAsResourceId = true }
            .testTag(HOME_SCREEN_TAG)
    ) {
        if (tabBackdrop == null) {
            // Sample a sibling background to keep the avatar out of its own capture.
            Box(Modifier.matchParentSize()
                .then(if (isLiquidGlass || useDefaultCoverGlass) Modifier.layerBackdrop(avatarBackdrop) else Modifier)
                .background(AppColors.PageBg)) {
                AmbientGlow(rememberCoverColors(lastReadBook?.coverPath), scrollOffset = {
                    if (listState.firstVisibleItemIndex > 0) Float.MAX_VALUE else listState.firstVisibleItemScrollOffset.toFloat()
                })
            }
        }
        // Inset individual cards, not the scrolling viewport: the book row must reach under
        // the floating rail all the way to the window edge while keeping its initial alignment.
        val availableWidth = (maxWidth - navigationInsets.start).coerceAtLeast(0.dp)
        val contentWidth = if (useWideLayout) minOf(availableWidth, 840.dp) else availableWidth
        val centeredMargin = (availableWidth - contentWidth) / 2
        val contentStart = navigationInsets.start + centeredMargin
        val contentEnd = centeredMargin
        val contentInsets = Modifier.padding(start = contentStart, end = contentEnd)
        if (spaceHomeEnabled == true) {
            val booksById = remember(uiState.books) { uiState.books.associateBy { it.id } }
            val goalMs = uiState.dailyGoal * 60_000L
            val weekRead = remember(uiState.weeklyData, goalMs) {
                uiState.weeklyData.map { if (goalMs > 0L) it.duration >= goalMs else it.duration > 0L }
            }
            val todayIndex = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1
            val hapticsEnabled by spaceViewModel.spaceHapticsEnabled.collectAsStateWithLifecycle(initialValue = false)
            com.huangder.lumibooks.ui.space.SpaceHaptics(hapticsEnabled) {
                com.huangder.lumibooks.ui.space.LumiSpaceHome(
                    lastReadBook = lastReadBook,
                    booksById = booksById,
                    todayReadingTimeMs = uiState.todayReadingTime,
                    dailyGoalMinutes = uiState.dailyGoal,
                    weekRead = weekRead,
                    todayIndex = todayIndex,
                    streakDays = uiState.streakDays,
                    avatarUri = uiState.avatarUri,
                    onOpenBook = { book, bounds -> onNavigateToReader(book, bounds) },
                    onOpenNotes = { book ->
                        context.startActivity(
                            android.content.Intent(context, com.huangder.lumibooks.ui.bookshelf.BookNotesActivity::class.java)
                                .putExtra(com.huangder.lumibooks.ui.bookshelf.BookNotesActivity.EXTRA_BOOK_ID, book.id)
                        )
                    },
                    onImportClick = onImportClick,
                    onOpenGoal = { setShowGoalSheet(true) },
                    onAvatarClick = {
                        context.startActivity(
                            android.content.Intent(context, com.huangder.lumibooks.ui.settings.SettingsActivity::class.java)
                        )
                    },
                    onTabBarVisibleChange = onTabBarVisibleChange,
                    viewModel = spaceViewModel,
                    recentBooks = remember(recentBooks) { recentBooks.filter { it.lastReadTime > 0L } },
                    onOpenDrawer = { com.huangder.lumibooks.ui.bookshelf.AnnotationFeedActivity.start(context) }
                )
            }
        }
        if (spaceHomeEnabled == false) {
        OverscrollBounce(
            modifier = Modifier.fillMaxSize(),
            state = bounceState,
            onTopPullRelease = onTopPullRelease
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                state = listState
            ) {
                item(key = "header") {
                    Box(contentInsets.mainTabEntrance()) {
                        HomeHeader(
                            eyebrow = insightsDate(today, "MMMMdEEEE"),
                            avatarBackdrop = avatarBackdrop,
                            avatarUri = uiState.avatarUri,
                            toReadCount = toReadCount,
                            onToReadClick = openToRead,
                            onAvatarClick = {
                                context.startActivity(
                                    android.content.Intent(context, com.huangder.lumibooks.ui.settings.SettingsActivity::class.java)
                                )
                            }
                        )
                    }
                    Spacer(Modifier.height(AppSpace.lg + AppSpace.sm))
                }

                if (uiState.books.isEmpty()) {
                    item(key = "empty_library") {
                        Box(contentInsets.mainTabEntrance()) {
                            ImportHint(onImportClick = onImportClick)
                        }
                        Spacer(Modifier.height(AppSpace.lg))
                    }
                }

                if (lastReadBook != null) {
                    item(key = "continue_reading") {
                        Box(contentInsets.mainTabEntrance()) {
                            ContinueReadingCard(
                                book = lastReadBook,
                                backgroundBackdrop = cardBackdrop,
                                downloadState = uiState.downloadStates[lastReadBook.id],
                                onClick = { bounds -> onNavigateToReader(lastReadBook, bounds) },
                                onToggleFavorite = { viewModel.updateBook(lastReadBook.copy(isFavorite = !lastReadBook.isFavorite)) },
                                onDelete = { mode -> viewModel.deleteBook(lastReadBook, mode) },
                                modifier = Modifier.padding(horizontal = AppSpace.lg)
                            )
                        }
                        Spacer(Modifier.height(AppSpace.lg))
                    }
                }

                if (recentBooks.isNotEmpty()) {
                    item(key = "recently_read") {
                        Column(Modifier.mainTabEntrance()) {
                            Box(contentInsets) {
                                SectionHeader(stringResource(R.string.section_recently_read))
                            }
                            Spacer(Modifier.height(AppSpace.md))
                            BooksReadGrid(
                                books = recentBooks,
                                downloadStates = uiState.downloadStates,
                                useWideLayout = useWideLayout,
                                contentStartInset = contentStart,
                                contentEndInset = contentEnd,
                                onBookClick = { book, bounds ->
                                    onNavigateToReader(book, bounds)
                                }
                            )
                        }
                        Spacer(Modifier.height(AppSpace.lg))
                    }
                }

                item(key = "reading_goal") {
                    Box(contentInsets.mainTabEntrance()) {
                        ReadingGoalCard(
                            readingTime = uiState.todayReadingTime,
                            dailyGoal = uiState.dailyGoal,
                            weeklyData = uiState.weeklyData,
                            onCardClick = { setShowGoalSheet(true) }
                        )
                    }
                    Spacer(Modifier.height(AppSpace.lg))
                }

                item(key = "bottom_spacing") {
                    Spacer(Modifier.height(bottomContentPadding))
                }
            }
        } // OverscrollBounce 结束

        // 提示绘制在滚动内容之上；无书时整个手势都不可用。
        if (lastReadBook != null) {
            HomePullToResumeHint(
                bounceState = bounceState,
                statusBarTopPadding = statusBarTopPadding
            )
        }
        } // classic home

        if (renderReadingGoalSheet) {
            ReadingGoalSheet(
                visible = showGoalSheet,
                todayReadingTime = uiState.todayReadingTime,
                dailyGoal = uiState.dailyGoal,
                currentBook = lastReadBook,
                weeklyData = uiState.weeklyData,
                streakDays = uiState.streakDays,
                onDismiss = { setShowGoalSheet(false) },
                onSaveGoal = { minutes -> viewModel.saveDailyGoal(minutes) }
            )
        }

    } // 外层 Box 结束
}

// ─── Header ──────────────────────────────────────────────────────

@Composable
private fun HomeHeader(
    eyebrow: String?,
    avatarBackdrop: Backdrop,
    avatarUri: String? = null,
    toReadCount: Int = 0,
    /** Null in editions without a to-read page; the button is then left out. */
    onToReadClick: (() -> Unit)? = null,
    onAvatarClick: () -> Unit = {}
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    val avatarSize = if (isLiquidGlass) 32.dp else 36.dp
    val isDark = LocalIsDarkTheme.current
    MainTabHeader(eyebrow = eyebrow, title = { MainTabTitle(stringResource(R.string.home_page)) }, trailing = {
        if (onToReadClick != null) {
            Box(Modifier.pagePushToolbarItem()) {
                LiquidGlassSurface(
                    shape = CircleShape,
                    backdrop = avatarBackdrop,
                    fallbackColor = if (isLiquidGlass) AppColors.CardBg else AppColors.BgGray,
                    contentScrimColor = if (isLiquidGlass) {
                        AppColors.CardBg.copy(alpha = if (isDark) 0.60f else 0.72f)
                    } else Color.Transparent,
                    forceFallback = !isLiquidGlass,
                    controlEdge = isLiquidGlass,
                    interactive = isLiquidGlass,
                    pressFeedbackEnabled = isLiquidGlass,
                    onClick = onToReadClick,
                    modifier = Modifier.size(if (isLiquidGlass) 40.dp else 36.dp)
                ) {
                    ControlIcon(
                        imageVector = AppIcons.ListBullets,
                        contentDescription = stringResource(R.string.section_to_read),
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (toReadCount > 0) {
                    Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp)
                            .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                            .clip(CircleShape).background(AppColors.Accent).padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (toReadCount > 99) "99+" else toReadCount.toString(),
                            color = AppColors.OnAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
        }
        // 头像（点击进入设置页）
        LiquidGlassSurface(
            shape = CircleShape,
            backdrop = avatarBackdrop,
            fallbackColor = if (isLiquidGlass) AppColors.CardBg else AppColors.BgGray,
            contentScrimColor = if (isLiquidGlass) {
                AppColors.CardBg.copy(alpha = if (isDark) 0.60f else 0.72f)
            } else Color.Transparent,
            forceFallback = !isLiquidGlass,
            controlEdge = isLiquidGlass,
            interactive = isLiquidGlass,
            pressFeedbackEnabled = isLiquidGlass,
            onClick = onAvatarClick,
            modifier = Modifier.pagePushToolbarItem().size(if (isLiquidGlass) 40.dp else 36.dp)
        ) {
            if (avatarUri != null) {
                AsyncImage(
                    model = java.io.File(avatarUri),
                    contentDescription = stringResource(R.string.avatar),
                    modifier = Modifier
                        .size(avatarSize)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                ControlIcon(
                    imageVector = AppIcons.UserCircle,
                    contentDescription = stringResource(R.string.settings),
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(avatarSize)
                )
            }
        }
    })
}

// ─── 空书库 ────────────────────────────────────────────────────

@Composable
private fun ImportHint(onImportClick: () -> Unit) {
    val shape = AppRoundedCornerShape(AppRadius.md)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpace.lg)
            .clip(shape)
            .background(AppColors.BgGray)
            .cardOutline(shape, includeLiquidGlass = true)
            .clickable(onClick = onImportClick)
            .padding(horizontal = AppSpace.lg, vertical = AppSpace.xl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            AppIcons.Book,
            contentDescription = null,
            tint = AppColors.TextSecondary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(AppSpace.sm))
        Text(
            text = stringResource(R.string.home_manage_hint),
            fontSize = AppType.BodySmall,
            color = AppColors.TextSecondary,
            fontFamily = SansSerif,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(AppSpace.md))
        Text(
            text = stringResource(R.string.import_books),
            fontSize = AppType.Body,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.Accent
        )
    }
}

// ─── 继续阅读卡片 ──────────────────────────────────────────────

@Composable
private fun ContinueReadingCard(
    book: Book,
    backgroundBackdrop: Backdrop,
    downloadState: BookDownloadState?,
    onClick: (Rect?) -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: (BookDeleteMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var menuAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val liquidMenuHost = LocalLiquidGlassMenuHost.current
    val favoriteMenuLabel = if (book.isFavorite) {
        stringResource(R.string.remove_favorite)
    } else {
        stringResource(R.string.add_favorite)
    }
    val deleteMenuLabel = stringResource(R.string.delete_book)
    val coverBounds = remember { java.util.concurrent.atomic.AtomicReference(Rect.Zero) }
    val context = LocalContext.current
    val blurRadiusPx = with(LocalDensity.current) { 24.dp.roundToPx() }
    val expressive = LocalUseMaterial3Theme.current
    val flat = usesFlatLumiChrome()
    val useCoverBackground = !expressive && !flat && book.coverPath != null && !LocalEInkMode.current &&
        !LocalReduceTransparency.current &&
        !com.huangder.lumibooks.ui.theme.LocalLumiBackgroundPresent.current
    val primaryContentColor = when {
        expressive -> MaterialTheme.colorScheme.onPrimaryContainer
        useCoverBackground -> Color.White
        else -> AppColors.TextPrimary
    }
    val secondaryContentColor = when {
        expressive -> primaryContentColor.copy(alpha = 0.84f)
        useCoverBackground -> Color.White.copy(alpha = 0.78f)
        else -> AppColors.TextSecondary
    }
    val blurredCoverRequest = remember(book.id, book.coverPath, blurRadiusPx, useCoverBackground) {
        book.coverPath?.takeIf { useCoverBackground }?.let { coverPath ->
            ImageRequest.Builder(context)
                .data(coverPath)
                .allowHardware(false)
                .memoryCacheKey(
                    "${bookCoverMemoryCacheKey(book.id, coverPath)}:home-card-blur-v1:$blurRadiusPx"
                )
                .transformations(ReaderBackgroundBlurTransformation(blurRadiusPx))
                .build()
        }
    }

    ContinueReadingCardFrame(
        modifier = modifier,
        // Sample only the sibling page background, never the page layer containing this card.
        frostedBackdrop = backgroundBackdrop.takeIf { book.coverPath == null },
        onClick = { onClick(coverBounds.get().takeUnless { it == Rect.Zero }) }
    ) {
        if (useCoverBackground && blurredCoverRequest != null) {
            AsyncImage(
                model = blurredCoverRequest,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.30f))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpace.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
        // 封面（3:4 比例）
        Box(
            modifier = Modifier
                .width(72.dp)
                .aspectRatio(0.75f)
                .onGloballyPositioned { coverBounds.set(it.boundsInRoot()) }
                .bookCoverTransitionAnchor(
                    bookId = book.id,
                    anchorId = "home-continue-${book.id}",
                    cornerRadiusDp = AppRadius.sm.value,
                    titleStyle = BookCoverTitleStyle(
                        fontSizeSp = AppType.Caption.value,
                        maxLines = 3,
                        paddingDp = AppSpace.sm.value,
                        color = BookCoverTitleColor.Primary,
                        useKaiTi = true,
                        textAlignCenter = true
                    ),
                    showReadingProgress = com.huangder.lumibooks.ui.theme.LocalCoverReadingProgressEnabled.current
                )
                .clip(AppRoundedCornerShape(AppRadius.sm))
                .background(AppColors.BgGray)
        ) {
            if (book.coverPath == null) {
                DefaultBookCoverTitle(
                    title = book.title,
                    fontSize = AppType.Caption,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(book.coverPath)
                        .memoryCacheKey(
                            bookCoverMemoryCacheKey(book.id, book.coverPath)
                        )
                        .build(),
                    contentDescription = book.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            BookCoverStatusBadge(
                book = book,
                compact = true
            )
        }
        Spacer(Modifier.width(AppSpace.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = book.title,
                fontSize = if (expressive || flat) AppType.Section else AppType.Body,
                fontWeight = if (expressive) FontWeight.Bold else FontWeight.SemiBold,
                fontFamily = resolveAppFontFamily(if (expressive) SansSerif else KaiTi),
                color = primaryContentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(AppSpace.xs))
            Text(
                text = book.author,
                fontSize = AppType.BodySmall,
                color = secondaryContentColor,
                maxLines = 1
            )
            if (book.isMissing) {
                Text(
                    text = stringResource(R.string.book_file_unavailable),
                    fontSize = AppType.Caption,
                    color = AppColors.Destructive,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(AppSpace.xs))
            BookProgressStatus(
                book = book,
                downloadState = downloadState,
                color = secondaryContentColor,
                progressColor = secondaryContentColor
            )
        }
        Box {
            // A button instead of a bare icon, so the anchored menu has a trigger
            // control of its own to morph out of (matches the bookshelf bar).
            //
            // It deliberately runs on the material fallback: the page backdrop
            // captures this very card, and a surface that samples its own capture
            // makes the render tree reference itself (native HWUI crash). The
            // fallback still draws the glass gradient, outline and shadow, and the
            // pressed stretch/highlight keeps working; only refraction is dropped.
            CompositionLocalProvider(LocalLiquidGlassBackdrop provides null) {
                LiquidGlassIconButton(
                imageVector = AppIcons.DotsThreeVertical,
                contentDescription = stringResource(R.string.more_options),
                onClick = {
                    if (liquidMenuHost != null && menuAnchorBounds != Rect.Zero) {
                        liquidMenuHost.toggle(
                            LiquidGlassMenuSpec(
                                anchorBounds = menuAnchorBounds,
                                width = 132.dp,
                                items = listOf(
                                    LiquidGlassMenuItem(
                                        label = favoriteMenuLabel,
                                        icon = AppIcons.Heart.regular,
                                        onClick = onToggleFavorite
                                    ),
                                    LiquidGlassMenuItem(
                                        label = deleteMenuLabel,
                                        icon = AppIcons.Trash,
                                        destructive = true,
                                        onClick = { showDeleteConfirm = true }
                                    )
                                )
                            )
                        )
                    } else {
                        menuExpanded = true
                    }
                },
                size = 32.dp,
                iconSize = 18.dp,
                contentColor = secondaryContentColor,
                liquidContainerColor = if (useCoverBackground) Color.Black.copy(alpha = 0.18f) else AppColors.CardBg,
                liquidScrimColor = if (useCoverBackground) Color.Black.copy(alpha = 0.22f) else AppColors.CardBg.copy(alpha = 0.58f),
                modifier = Modifier.liquidGlassMenuAnchor().onGloballyPositioned { menuAnchorBounds = it.boundsInRoot() }
            )
            }
            AppDropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.width(116.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(AppRoundedCornerShape(AppRadius.lg))
                        .clickable {
                        menuExpanded = false
                        onToggleFavorite()
                    },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(AppIcons.Heart.regular, null, modifier = Modifier.size(17.dp), tint = AppColors.TextSecondary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (book.isFavorite) stringResource(R.string.remove_favorite) else stringResource(R.string.add_favorite),
                        fontSize = AppType.BodySmall,
                        color = AppColors.TextPrimary
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(AppRoundedCornerShape(AppRadius.lg))
                        .clickable {
                        menuExpanded = false
                        showDeleteConfirm = true
                    },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(AppIcons.Trash, null, modifier = Modifier.size(17.dp), tint = AppColors.Accent)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.delete_book), fontSize = AppType.BodySmall, color = AppColors.Accent)
                }
            }
        }
        }
    }

    // 删除确认弹窗
    if (showDeleteConfirm) {
        CloudAwareBookDeleteDialog(
            bookCount = 1,
            hasRemoteBooks = book.remoteFileName != null,
            hasLocalCopies = !book.isCloudOnly,
            onDismiss = { showDeleteConfirm = false },
            onDelete = { mode ->
                showDeleteConfirm = false
                onDelete(mode)
            }
        )
    }
}

// ─── 区块标题 ──────────────────────────────────────────────────

@Composable
private fun SectionHeader(title: String) {
    val expressive = LocalUseMaterial3Theme.current
    Text(
        text = title,
        fontSize = AppType.Section,
        fontWeight = FontWeight.Bold,
        fontFamily = resolveAppFontFamily(if (expressive) SansSerif else KaiTi),
        color = AppColors.TextPrimary,
        modifier = Modifier.padding(horizontal = AppSpace.lg)
    )
}

// ─── 阅读目标卡片 ──────────────────────────────────────────────

@Composable
private fun ReadingGoalCard(
    readingTime: Long,
    dailyGoal: Int,
    weeklyData: List<DailyReading> = emptyList(),
    onCardClick: () -> Unit
) {
    val hasGoal = dailyGoal > 0
    val goalMs = if (hasGoal) dailyGoal * 60 * 1000L else 0L
    val progress = if (hasGoal) (readingTime.toFloat() / goalMs).coerceIn(0f, 1f) else 0f
    val hasReadToday = readingTime > 0L
    val todayStatusText = stringResource(
        if (hasReadToday) R.string.today_read_status_done else R.string.today_read_status_empty
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpace.lg)
            .cardPressEffect()
            .insightsCardSurface(featured = AppFeaturedCard.ReadingGoal)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onCardClick)
            .padding(AppSpace.lg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 半圆弧进度条
        if (hasGoal) {
        ArcProgressBar(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        )

        Spacer(Modifier.height(AppSpace.sm))

        // 大数字
        Text(styledFigure(insightsDuration(readingTime), AppType.Huge, 16.sp), maxLines = 1)
        Text(
            text = stringResource(R.string.goal_label, dailyGoal),
            fontSize = AppType.Caption,
            color = AppColors.TextSecondary
        )
        } else {
            Spacer(Modifier.height(AppSpace.sm))
            val tileColor = if (LocalEInkMode.current) Color.Black else AppColors.Accent
            Box(
                Modifier.size(56.dp).clip(CircleShape)
                    .background(tileColor.copy(alpha = if (LocalEInkMode.current) 1f else .14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(if (hasReadToday) AppIcons.BookOpen else AppIcons.MoonStars, null,
                    tint = if (LocalEInkMode.current) Color.White else tileColor, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(AppSpace.sm))
            Text(
                text = todayStatusText,
                fontSize = AppType.Section,
                fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary
            )
            Text(
                text = stringResource(
                    if (hasReadToday) R.string.today_read_message_done else R.string.today_read_message_empty
                ),
                fontSize = AppType.Caption,
                color = AppColors.TextSecondary
            )
        }

        if (hasGoal) {
            Text(stringResource(R.string.activity_includes_listening), fontSize = AppType.Caption,
                color = AppColors.TextSecondary)
        }
        Spacer(Modifier.height(AppSpace.lg))

        // 星期打卡
        WeeklyCheckIn(weeklyData = weeklyData, dailyGoal = dailyGoal)
    }
}

// ─── 半圆弧进度条 ──────────────────────────────────────────────

@Composable
private fun ArcProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val accentColor = AppColors.Accent
    val trackColor = AppColors.BgGray
    val animated by androidx.compose.animation.core.animateFloatAsState(progress,
        if (insightsMotion()) androidx.compose.animation.core.spring(dampingRatio = .85f, stiffness = 140f)
        else androidx.compose.animation.core.snap(), label = "goalArc")
    Canvas(modifier = modifier) {
        val stroke = 10.dp.toPx()
        val radius = (minOf(size.width, size.height * 2) - stroke) / 2
        val diameter = radius * 2
        val cx = size.width / 2
        // 圆心下移，让半圆弧更靠底部
        val cy = size.height + radius * 0.15f
        val topLeft = Offset(cx - radius, cy - radius)

        drawArc(
            color = trackColor,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = topLeft,
            size = Size(diameter, diameter),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawArc(
            color = accentColor,
            startAngle = 180f,
            sweepAngle = 180f * animated,
            useCenter = false,
            topLeft = topLeft,
            size = Size(diameter, diameter),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
}

// ─── 星期打卡 ──────────────────────────────────────────────────

@Composable
private fun WeeklyCheckIn(weeklyData: List<DailyReading> = emptyList(), dailyGoal: Int = 30) {
    // weeklyData 是固定日历周 [日, 一, 二, 三, 四, 五, 六]
    // todayIndex 基于今天是星期几
    val todayIndex = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1  // 0=周日
    val hasGoal = dailyGoal > 0
    val goalMs = dailyGoal * 60 * 1000L
    val accentColor = AppColors.Accent

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        weeklyData.forEachIndexed { index, data ->
            val isPast = index < todayIndex
            val isToday = index == todayIndex
            val isFuture = index > todayIndex
            val goalMet = if (hasGoal) data.duration >= goalMs else data.duration > 0L

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPast || isToday) {
                        if (goalMet || (hasGoal && isToday)) {
                            // 达标或今天：实心圆
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (isToday) accentColor else accentColor.copy(alpha = 0.8f))
                            )
                        } else {
                            // 未达标：空心圆
                            Canvas(modifier = Modifier.size(30.dp)) {
                                val stroke = 1.5.dp.toPx()
                                val r = (size.minDimension - stroke) / 2
                                drawCircle(
                                    color = accentColor.copy(alpha = 0.4f),
                                    radius = r,
                                    style = Stroke(width = stroke)
                                )
                            }
                        }
                    }
                    Text(
                        text = data.dayLabel,
                        fontSize = AppType.Caption2,
                        color = when {
                            isToday -> Color.White
                            goalMet && (isPast || !hasGoal) -> Color.White
                            isPast -> AppColors.TextSecondary
                            else -> AppColors.TextSecondary
                        },
                        fontWeight = if ((goalMet && (isPast || !hasGoal)) || (hasGoal && isToday)) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

// ─── 最近读过的图书 ────────────────────────────────────────────

@Composable
private fun BooksReadGrid(
    books: List<Book>,
    downloadStates: Map<String, BookDownloadState>,
    modifier: Modifier = Modifier,
    useWideLayout: Boolean = false,
    contentStartInset: Dp = 0.dp,
    contentEndInset: Dp = 0.dp,
    onBookClick: (Book, Rect?) -> Unit
) {
    val coverShape = AppRoundedCornerShape(
        if (LocalAppTheme.current == "liquid_glass") 16.dp else AppRadius.md
    )
    val coverRadiusDp = if (LocalAppTheme.current == "liquid_glass") {
        16f
    } else {
        AppRadius.md.value
    }
    val bookBounds = remember { mutableMapOf<String, Rect>() }
    RecentBooksRow(
        itemWidth = if (useWideLayout) 120.dp else 96.dp,
        modifier = modifier,
        startUnderlap = LocalMainNavigationInsets.current.start,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = contentStartInset + AppSpace.lg,
            end = contentEndInset + AppSpace.lg
        )
    ) {
        items(books, key = { it.id }) { book ->
            Column(
                modifier = Modifier
                    .width(if (useWideLayout) 120.dp else 96.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.75f)
                        .bookCoverTransitionAnchor(
                            bookId = book.id,
                            anchorId = "home-recent-${book.id}",
                            cornerRadiusDp = coverRadiusDp,
                            titleStyle = BookCoverTitleStyle(
                                fontSizeSp = AppType.BodySmall.value,
                                maxLines = 3,
                                paddingDp = AppSpace.sm.value,
                                color = BookCoverTitleColor.Primary,
                                useKaiTi = true,
                                textAlignCenter = true
                            )
                        )
                        .shadow(
                            elevation = 8.dp,
                            shape = coverShape,
                            ambientColor = AppColors.CardShadow,
                            spotColor = AppColors.CardShadow
                        )
                        .clip(coverShape)
                        .background(AppColors.BgGray)
                        .border(1.dp, AppColors.Divider, coverShape)
                        .cardPressEffect()
                        .onGloballyPositioned { coordinates ->
                            bookBounds[book.id] = coordinates.boundsInRoot()
                        }
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { onBookClick(book, bookBounds[book.id]) },
                    contentAlignment = Alignment.Center
                ) {
                    if (book.coverPath == null) {
                        DefaultBookCoverTitle(
                            title = book.title,
                            fontSize = AppType.BodySmall
                        )
                    } else {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(book.coverPath)
                                .memoryCacheKey(
                                    bookCoverMemoryCacheKey(book.id, book.coverPath)
                                )
                                .build(),
                            contentDescription = book.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    BookCoverStatusBadge(
                        book = book,
                        compact = true
                    )
                }
                Spacer(Modifier.height(AppSpace.xs))
                Text(
                    text = book.title,
                    fontSize = AppType.Caption,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = book.author,
                    fontSize = 10.sp,
                    color = AppColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    BookProgressStatus(
                        book = book,
                        downloadState = downloadStates[book.id],
                        compact = true,
                        color = AppColors.TextSecondary,
                        progressColor = AppColors.Accent
                    )
                }
            }
        }
    }
}

private const val HOME_SCREEN_TAG = "home_screen"

@Composable
private fun DefaultBookCoverTitle(
    title: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        modifier = modifier.padding(AppSpace.sm),
        fontSize = fontSize,
        fontWeight = FontWeight.SemiBold,
        fontFamily = resolveAppFontFamily(KaiTi),
        color = AppColors.TextPrimary,
        textAlign = TextAlign.Center,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis
    )
}
